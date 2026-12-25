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

/** errors: rows that could not be imported. warnings: rows imported with something adjusted. */
data class Parsed(
    val tasks: List<ImportTask>,
    val errors: List<String>,
    val warnings: List<String> = emptyList(),
    /** Column names of a CSV file, empty for other formats. */
    val headers: List<String> = emptyList(),
)

/** Columns chosen by the user: null is automatic, NONE ignores the field. */
data class Mapping(val title: Int? = null, val note: Int? = null, val due: Int? = null, val status: Int? = null) {
    companion object {
        const val NONE = -1
    }
}

/** Adapters for CSV (including Outlook task exports) and JSON (generic or Microsoft Graph shaped). */
object Transfer {
    /** UTF-8 with or without BOM; older Persian Windows exports fall back to windows-1256. */
    fun decode(bytes: ByteArray): String = try {
        Charsets.UTF_8.newDecoder().decode(java.nio.ByteBuffer.wrap(bytes)).toString()
    } catch (e: java.nio.charset.CharacterCodingException) {
        String(bytes, java.nio.charset.Charset.forName("windows-1256"))
    }

    fun parse(
        text: String,
        fileName: String,
        zone: ZoneId = ZoneId.systemDefault(),
        mapping: Mapping = Mapping(),
    ): Parsed {
        val body = text.removePrefix("\uFEFF").trim()
        return if (body.startsWith("{") || body.startsWith("[")) json(body, zone)
        else csv(body, fileName.substringBeforeLast('.'), zone, mapping)
    }

    fun csvRows(text: String): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        var row = mutableListOf<String>()
        val cell = StringBuilder()
        var quoted = false
        val header = text.lineSequence().firstOrNull().orEmpty()
        val separator = listOf(',', ';', '\t').maxBy { candidate -> header.count { it == candidate } }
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
        "title" to listOf("title", "subject", "name", "task", "task name", "task title", "task subject", "عنوان", "نام وظیفه", "نام", "وظیفه", "عنوان وظیفه"),
        "note" to listOf("note", "notes", "body", "description", "content", "یادداشت", "توضیحات", "متن", "متن وظیفه", "شرح"),
        "list" to listOf("list", "list name", "folder", "folder name", "category", "categories", "فهرست", "دسته", "پوشه"),
        "due" to listOf("due", "due date", "duedate", "due date time", "date", "سررسید", "تاریخ", "تاریخ سررسید"),
        "completed" to listOf("completed", "complete", "completed date", "date completed", "completedat", "is completed"),
        "status" to listOf("status", "وضعیت"),
        "important" to listOf("importance", "important", "starred", "ستاره", "مهم"),
        "priority" to listOf("matrix", "eisenhower"),
        "delegated" to listOf("delegatedto", "delegated to", "assigned to"),
        "id" to listOf("id", "sourceid", "task id"),
        "created" to listOf("created", "createdat", "created date", "created date time"),
    )

    private fun normalize(name: String) =
        name.trim().lowercase().replace('_', ' ').replace('ي', 'ی').replace('ك', 'ک').replace("\u200c", " ").replace(Regex("\\s+"), " ")

    private val doneWords = listOf("completed", "complete", "done", "true", "yes", "1", "تکمیل‌شده", "تکمیل شده", "انجام شده", "انجام‌شده", "بله")

    /** A short title from the first line of a longer text, cut at a word boundary. */
    fun titleFrom(text: String): String {
        val line = text.lineSequence().map { it.trim() }.firstOrNull { it.isNotEmpty() }.orEmpty()
        if (line.length <= 60) return line
        var head = line.take(60)
        head = head.substringBeforeLast(' ', head)
        if (head.isNotEmpty() && head.last().isHighSurrogate()) head = head.dropLast(1)
        return "$head…"
    }

    private fun csv(text: String, defaultList: String, zone: ZoneId, mapping: Mapping): Parsed {
        val rows = csvRows(text)
        if (rows.isEmpty()) return Parsed(emptyList(), listOf("فایل خالی است"))
        val names = rows[0].map(::normalize)
        val columns = headers.mapValues { (_, options) ->
            options.firstNotNullOfOrNull { option -> names.indexOf(normalize(option)).takeIf { it >= 0 } } ?: Mapping.NONE
        }.toMutableMap()
        mapping.title?.let { columns["title"] = it }
        mapping.note?.let { columns["note"] = it }
        mapping.due?.let { columns["due"] = it }
        mapping.status?.let {
            columns["status"] = it
            columns["completed"] = Mapping.NONE
        }
        val tasks = mutableListOf<ImportTask>()
        val errors = mutableListOf<String>()
        val warnings = mutableListOf<String>()
        var untitled = 0
        rows.drop(1).forEachIndexed { index, row ->
            fun cell(key: String) = unguard(row.getOrNull(columns.getValue(key))?.trim().orEmpty())
            val line = index + 2
            var note = cell("note")
            var title = cell("title")
            if (title.isEmpty()) {
                title = titleFrom(note)
                if (title.isEmpty()) title = Jalali.digits("وظیفه بدون عنوان ${++untitled}")
                warnings.add("سطر $line: عنوان ساخته شد")
            }
            val dueText = cell("due")
            val due = day(dueText, zone)
            if (due == null && dueText.isNotEmpty() && dueText.lowercase() != "none") {
                // The value is kept in the note so that nothing from the file is lost.
                note = listOf(note, "تاریخ در فایل: $dueText").filter { it.isNotEmpty() }.joinToString("\n")
                warnings.add("سطر $line: تاریخ خوانده نشد و در یادداشت ماند")
            }
            val completed = cell("completed")
            val status = cell("status")
            val finished = status.lowercase() in doneWords || completed.lowercase() in doneWords ||
                day(completed, zone) != null || day(status, zone) != null
            val completedAt = if (!finished) null else millis(completed, zone)
                ?: (day(completed, zone) ?: day(status, zone) ?: due)?.let { noon(it, zone) }
                ?: System.currentTimeMillis()
            tasks.add(
                ImportTask(
                    title = title,
                    note = note,
                    sourceList = cell("list").ifEmpty { defaultList },
                    sourceId = cell("id"),
                    dueDay = due,
                    completedAt = completedAt,
                    createdAt = millis(cell("created"), zone),
                    important = cell("important").lowercase() in listOf("high", "true", "yes", "1", "بله"),
                    priority = priority(cell("priority")),
                    delegatedTo = cell("delegated"),
                ),
            )
        }
        return Parsed(tasks, errors, warnings, rows[0].map { it.trim() })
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
                var title = item?.let { it.optString("title").ifBlank { it.optString("subject") } }.orEmpty().trim()
                if (item != null && title.isEmpty()) {
                    val content = item.optJSONObject("body")?.optString("content") ?: item.optString("note")
                    title = titleFrom(content).ifEmpty { Jalali.digits("وظیفه بدون عنوان ${tasks.size + 1}") }
                }
                if (item == null) {
                    errors.add("مورد ${i + 1} از «$listName»: قابل خواندن نیست")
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
