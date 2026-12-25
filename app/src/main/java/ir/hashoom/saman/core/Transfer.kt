package ir.hashoom.saman.core

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import org.json.JSONArray
import org.json.JSONObject

data class ImportTask(
    val title: String,
    val note: String = "",
    val sourceList: String = "",
    val sourceId: String = "",
    val dueDay: Long? = null,
    val reminderAt: Long? = null,
    val completedAt: Long? = null,
    val createdAt: Long? = null,
    val important: Boolean = false,
    val priority: Priority = Priority.UNPRIORITIZED,
    val delegatedTo: String = "",
    val steps: List<Pair<String, Boolean>> = emptyList(),
) {
    /** Identifies a task that has no source id. */
    val fingerprint: String
        get() = listOf(title.trim(), sourceList.trim(), dueDay?.toString().orEmpty(), note.trim())
            .joinToString("\u001F").lowercase()
}

data class Parsed(val tasks: List<ImportTask>, val errors: List<String>)

/** Adapters for CSV (including Outlook task exports) and JSON (generic or Microsoft Graph shaped). */
object Transfer {
    fun parse(text: String, fileName: String, zone: ZoneId = ZoneId.systemDefault()): Parsed {
        val body = text.removePrefix("\uFEFF").trim()
        return if (body.startsWith("{") || body.startsWith("[")) json(body, zone)
        else csv(body, fileName.substringBeforeLast('.'), zone)
    }

    fun csvRows(text: String): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        var row = mutableListOf<String>()
        val cell = StringBuilder()
        var quoted = false
        val header = text.lineSequence().firstOrNull().orEmpty()
        val separator = if (header.count { it == ';' } > header.count { it == ',' }) ';' else ','
        var i = 0
        fun endRow() {
            row.add(cell.toString()); cell.clear()
            if (row.any { it.isNotBlank() }) rows.add(row)
            row = mutableListOf()
        }
        while (i < text.length) {
            val c = text[i]
            if (quoted) {
                if (c == '"' && text.getOrNull(i + 1) == '"') { cell.append('"'); i++ }
                else if (c == '"') quoted = false
                else cell.append(c)
            } else when (c) {
                '"' -> quoted = true
                separator -> { row.add(cell.toString()); cell.clear() }
                '\n' -> endRow()
                '\r' -> {}
                else -> cell.append(c)
            }
            i++
        }
        require(!quoted) { "گیومه بسته‌نشده در فایل CSV" }
        endRow()
        return rows
    }

    /** Spreadsheet programs run cells that start with these characters as formulas. */
    fun csvCell(value: String): String {
        val safe = if (value.isNotEmpty() && value[0] in "=+-@\t\r'") "'$value" else value
        return "\"" + safe.replace("\"", "\"\"") + "\""
    }

    private fun unguard(value: String) =
        if (value.length > 1 && value[0] == '\'' && value[1] in "=+-@\t\r'") value.drop(1) else value

    private val headers = mapOf(
        "title" to listOf("title", "subject", "task", "name", "عنوان"),
        "note" to listOf("note", "notes", "body", "description", "یادداشت", "توضیحات"),
        "list" to listOf("list", "list name", "folder", "category", "categories", "فهرست"),
        "due" to listOf("due", "due date", "duedate", "سررسید"),
        "completed" to listOf("completed", "complete", "completed date", "date completed", "completedat"),
        "status" to listOf("status", "وضعیت"),
        "important" to listOf("importance", "important"),
        "priority" to listOf("matrix", "eisenhower"),
        "delegated" to listOf("delegatedto", "delegated to", "assigned to"),
        "id" to listOf("id", "sourceid", "task id"),
        "created" to listOf("created", "createdat", "created date"),
    )

    private fun csv(text: String, defaultList: String, zone: ZoneId): Parsed {
        val rows = csvRows(text)
        if (rows.isEmpty()) return Parsed(emptyList(), listOf("فایل خالی است"))
        val names = rows[0].map { it.trim().lowercase() }
        val columns = headers.mapValues { (_, options) -> names.indexOfFirst { it in options } }
        if (columns.getValue("title") < 0) return Parsed(emptyList(), listOf("ستون عنوان (Title یا Subject) پیدا نشد"))
        val tasks = mutableListOf<ImportTask>()
        val errors = mutableListOf<String>()
        rows.drop(1).forEachIndexed { index, row ->
            fun cell(key: String) = unguard(row.getOrNull(columns.getValue(key))?.trim().orEmpty())
            try {
                require(cell("title").isNotBlank()) { "عنوان خالی است" }
                val completed = cell("completed")
                val finished = cell("status").lowercase() in listOf("completed", "done", "تکمیل‌شده") ||
                    completed.lowercase() in listOf("true", "yes", "1", "completed") ||
                    day(completed, zone) != null
                val completedAt = if (!finished) null else millis(completed, zone) ?: day(completed, zone)?.let { noon(it, zone) }
                    ?: day(cell("due"), zone)?.let { noon(it, zone) } ?: System.currentTimeMillis()
                val due = cell("due")
                require(due.isEmpty() || due.lowercase() == "none" || day(due, zone) != null) { "تاریخ نامعتبر: $due" }
                tasks.add(
                    ImportTask(
                        title = cell("title"),
                        note = cell("note"),
                        sourceList = cell("list").ifEmpty { defaultList },
                        sourceId = cell("id"),
                        dueDay = day(due, zone),
                        completedAt = completedAt,
                        createdAt = millis(cell("created"), zone),
                        important = cell("important").lowercase() in listOf("high", "true", "yes", "1"),
                        priority = priority(cell("priority")),
                        delegatedTo = cell("delegated"),
                    ),
                )
            } catch (e: IllegalArgumentException) {
                errors.add("سطر ${index + 2}: ${e.message}")
            }
        }
        return Parsed(tasks, errors)
    }

    private fun priority(value: String) =
        Priority.entries.firstOrNull { it.name == value || it.title == value } ?: Priority.UNPRIORITIZED

    /** Accepts ISO dates, ISO date-times, US dates (Outlook) and Jalali yyyy/mm/dd. */
    fun day(value: String, zone: ZoneId): Long? {
        val v = value.trim().map { if (it in '۰'..'۹') '0' + (it - '۰') else it }.joinToString("")
        if (v.isEmpty()) return null
        return runCatching { LocalDate.parse(v).toEpochDay() }.getOrNull()
            ?: millis(v, zone)?.let { Instant.ofEpochMilli(it).atZone(zone).toLocalDate().toEpochDay() }
            ?: runCatching {
                val (a, b, c) = v.substringBefore(' ').split('/').map { it.toInt() }
                when {
                    a in 1200..1600 -> Jalali.toEpochDay(a, b, c)
                    a > 1600 -> LocalDate.of(a, b, c).toEpochDay()
                    else -> LocalDate.of(c, a, b).toEpochDay()
                }
            }.getOrNull()
    }

    private fun millis(value: String, zone: ZoneId): Long? =
        runCatching { OffsetDateTime.parse(value).toInstant().toEpochMilli() }.getOrNull()
            ?: runCatching { LocalDateTime.parse(value).atZone(zone).toInstant().toEpochMilli() }.getOrNull()

    private fun noon(day: Long, zone: ZoneId) =
        LocalDate.ofEpochDay(day).atTime(12, 0).atZone(zone).toInstant().toEpochMilli()

    /** Graph's dateTimeTimeZone object, or a plain string. */
    private fun moment(value: Any?, zone: ZoneId): Long? = when (value) {
        is JSONObject -> {
            val text = value.optString("dateTime")
            val source = if (value.optString("timeZone", "UTC") == "UTC") ZoneOffset.UTC else zone
            millis(text, source) ?: day(text, zone)?.let { noon(it, zone) }
        }
        is String -> millis(value, zone) ?: day(value, zone)?.let { noon(it, zone) }
        is Number -> value.toLong()
        else -> null
    }

    private fun json(text: String, zone: ZoneId): Parsed {
        val tasks = mutableListOf<ImportTask>()
        val errors = mutableListOf<String>()

        fun read(array: JSONArray, listName: String) {
            for (i in 0 until array.length()) {
                val item = array.optJSONObject(i)
                val title = item?.let { it.optString("title").ifBlank { it.optString("subject") } }.orEmpty().trim()
                if (item == null || title.isEmpty()) {
                    errors.add("مورد ${i + 1} از «$listName»: عنوان ندارد")
                    continue
                }
                val body = item.opt("body")
                val status = item.optString("status")
                val completedAt = moment(item.opt("completedDateTime") ?: item.opt("completedAt"), zone)
                    ?: if (status == "completed" || item.optBoolean("completed")) System.currentTimeMillis() else null
                val dueSource = item.opt("dueDateTime") ?: item.opt("due")
                val due = when (dueSource) {
                    // Graph due dates are calendar days: do not shift them across time zones.
                    is JSONObject -> day(dueSource.optString("dateTime").take(10), zone)
                    is String -> day(dueSource, zone)
                    else -> null
                }
                val checklist = item.optJSONArray("checklistItems") ?: item.optJSONArray("steps")
                tasks.add(
                    ImportTask(
                        title = title,
                        note = when (body) {
                            is JSONObject -> body.optString("content")
                            is String -> body
                            else -> item.optString("note")
                        },
                        sourceList = item.optString("list").ifBlank { listName },
                        sourceId = item.optString("id"),
                        dueDay = due,
                        reminderAt = if (item.has("isReminderOn") && !item.optBoolean("isReminderOn")) null
                        else moment(item.opt("reminderDateTime") ?: item.opt("reminderAt"), zone),
                        completedAt = completedAt,
                        createdAt = moment(item.opt("createdDateTime") ?: item.opt("createdAt"), zone),
                        important = item.optString("importance") == "high",
                        priority = priority(item.optString("priority")),
                        delegatedTo = item.optString("delegatedTo"),
                        steps = (0 until (checklist?.length() ?: 0)).mapNotNull { n ->
                            val step = checklist!!.optJSONObject(n) ?: return@mapNotNull null
                            val name = step.optString("displayName").ifBlank { step.optString("title") }
                            if (name.isBlank()) null else name to (step.optBoolean("isChecked") || step.optBoolean("done"))
                        },
                    ),
                )
            }
        }

        try {
            if (text.startsWith("[")) {
                read(JSONArray(text), "")
            } else {
                val root = JSONObject(text)
                val lists = root.optJSONArray("lists") ?: root.optJSONArray("value")?.takeIf {
                    it.optJSONObject(0)?.has("displayName") == true
                }
                if (lists != null) {
                    for (i in 0 until lists.length()) {
                        val list = lists.optJSONObject(i) ?: continue
                        val name = list.optString("displayName").ifBlank { list.optString("name") }
                        list.optJSONArray("tasks")?.let { read(it, name) }
                    }
                } else {
                    val array = root.optJSONArray("tasks") ?: root.optJSONArray("value")
                    if (array != null) read(array, "") else errors.add("ساختار JSON شناخته نشد")
                }
            }
        } catch (e: org.json.JSONException) {
            errors.add("JSON نامعتبر است: ${e.message}")
        }
        return Parsed(tasks, errors)
    }

    private val keywords = mapOf(
        "خریدها" to listOf("خرید", "بخر", "سفارش"),
        "ملاقات با افراد" to listOf("ملاقات", "دیدار", "جلسه", "تماس", "زنگ"),
        "کارهای اینترنتی" to listOf("سایت", "اینترنت", "ایمیل", "دانلود", "ثبت‌نام", "ثبت نام", "آنلاین"),
        "یادگیری و دغدغه‌ها" to listOf("یادگیری", "مطالعه", "دوره", "آموزش", "کتاب"),
        "تغییر عادت‌ها" to listOf("عادت", "ورزش", "ترک"),
        "تجربیات و آموخته‌ها" to listOf("تجربه", "آموخته"),
        "پروژه‌ها" to listOf("پروژه"),
    )

    /** A list name suggestion from the source list and the text, or null when there is no clear one. */
    fun suggestList(title: String, note: String, sourceList: String, lists: List<String>): String? {
        lists.firstOrNull { it.trim().equals(sourceList.trim(), ignoreCase = true) }?.let { return it }
        val text = "$sourceList $title $note"
        val matches = keywords.filter { (name, words) -> name in lists && words.any { it in text } }.keys
        return matches.singleOrNull()
    }
}
