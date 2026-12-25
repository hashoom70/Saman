package ir.hashoom.saman.data

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import ir.hashoom.saman.core.ImportTask
import ir.hashoom.saman.core.Jalali
import ir.hashoom.saman.core.Mapping
import ir.hashoom.saman.core.Parsed
import ir.hashoom.saman.core.Priority
import ir.hashoom.saman.core.Repeat
import ir.hashoom.saman.core.Transfer
import ir.hashoom.saman.reminder.Reminders
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.time.LocalDate
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

enum class ExportFormat(val extension: String, val mime: String) {
    JSON("json", "application/json"), CSV("csv", "text/csv"), ZIP("zip", "application/zip")
}

data class Preview(
    val fileName: String,
    val parsed: Parsed,
    val backup: JSONObject? = null,
    /** Attachment contents of a ZIP backup, by uuid. */
    val files: Map<String, ByteArray> = emptyMap(),
    /** The decoded file, kept so that it can be read again with other columns. */
    val text: String = "",
    val mapping: Mapping = Mapping(),
    val total: Int,
    val lists: Int,
    val completed: Int,
    val duplicates: Int,
)

private const val FORMAT = "saman-backup"
private const val LIMIT = 100 * 1024 * 1024

class Transfers(context: Context) {
    private val app = context.applicationContext
    private val db = AppDatabase.get(app)
    private val dao = db.dao()

    // region export

    /** [listId] limits CSV and JSON to one list; a ZIP is always a complete backup. */
    suspend fun export(uri: Uri, format: ExportFormat, listId: Long? = null) = withContext(Dispatchers.IO) {
        val output = requireNotNull(app.contentResolver.openOutputStream(uri, "wt"))
        output.use { stream ->
            when (format) {
                ExportFormat.JSON -> stream.write(backup(listId).toString(2).toByteArray())
                ExportFormat.CSV -> stream.write(csv(listId).toByteArray())
                ExportFormat.ZIP -> ZipOutputStream(stream).use { zip ->
                    zip.putNextEntry(ZipEntry("backup.json"))
                    zip.write(backup(null).toString().toByteArray())
                    zip.closeEntry()
                    dao.allAttachments().forEach { item ->
                        val file = Files.of(app, item.uuid)
                        if (file.exists()) {
                            zip.putNextEntry(ZipEntry("files/${item.uuid}"))
                            file.inputStream().use { it.copyTo(zip) }
                            zip.closeEntry()
                        }
                    }
                }
            }
        }
    }

    /** A list together with its subgroups, or null for everything. */
    private suspend fun scope(listId: Long?): Set<Long>? =
        listId?.let { id -> dao.allLists().filter { it.id == id || it.parentId == id }.map { it.id }.toSet() }

    private suspend fun csv(listId: Long?): String {
        val lists = dao.allLists().associateBy { it.id }
        val scope = scope(listId)
        val header = listOf(
            "Title", "List", "Matrix", "Status", "Completed Date", "Due Date", "Jalali Due",
            "Importance", "DelegatedTo", "Notes", "Id",
        )
        val rows = dao.allTasks().filter { scope == null || it.listId in scope }.map { task ->
            listOf(
                task.title, lists[task.listId]?.name ?: task.sourceList, task.priority.name,
                if (task.completedAt != null) "Completed" else "NotStarted",
                task.completedAt?.let { java.time.Instant.ofEpochMilli(it).toString() }.orEmpty(),
                task.dueDay?.let { LocalDate.ofEpochDay(it).toString() }.orEmpty(),
                task.dueDay?.let { Jalali.fromEpochDay(it) }?.let { "${it.year}/${it.month}/${it.day}" }.orEmpty(),
                if (task.important) "High" else "Normal", task.delegatedTo, task.note, task.uuid,
            )
        }
        return "\uFEFF" + (listOf(header) + rows).joinToString("\r\n") { row -> row.joinToString(",", transform = Transfer::csvCell) }
    }

    private suspend fun backup(listId: Long?): JSONObject {
        val lists = dao.allLists()
        val listUuid = lists.associate { it.id to it.uuid }
        val scope = scope(listId)
        val tasks = dao.allTasks().filter { scope == null || it.listId in scope }
        val taskUuid = tasks.associate { it.id to it.uuid }
        val goals = if (listId == null) dao.allGoals() else emptyList()
        val goalUuid = goals.associate { it.id to it.uuid }
        fun <T> array(items: List<T>, write: JSONObject.(T) -> Unit) =
            JSONArray().also { a -> items.forEach { a.put(JSONObject().apply { write(it) }) } }

        return JSONObject()
            .put("format", FORMAT)
            .put("version", 1)
            .put("lists", array(lists.filter { scope == null || it.id in scope }) {
                put("uuid", it.uuid); put("name", it.name); put("position", it.position)
                put("icon", it.icon); put("color", it.color); put("sort", it.sort); put("parent", listUuid[it.parentId])
            })
            .put("tasks", array(tasks) {
                put("uuid", it.uuid); put("title", it.title); put("note", it.note)
                put("list", listUuid[it.listId]); put("priority", it.priority.name)
                put("dueDay", it.dueDay); put("reminderAt", it.reminderAt); put("myDay", it.myDay)
                put("delegatedTo", it.delegatedTo); put("completedAt", it.completedAt)
                put("archivedAt", it.archivedAt); put("createdAt", it.createdAt); put("updatedAt", it.updatedAt)
                put("sourceList", it.sourceList); put("sourceId", it.sourceId); put("fingerprint", it.fingerprint)
                put("inbox", it.inbox); put("important", it.important); put("repeat", it.repeat.name)
                put("repeatAnchor", it.repeatAnchor); put("goal", goalUuid[it.goalId])
            })
            .put("steps", array(dao.allSteps().filter { it.taskId in taskUuid }) {
                put("task", taskUuid[it.taskId]); put("title", it.title); put("done", it.done)
            })
            .put("changes", array(dao.allChanges().filter { it.taskId in taskUuid }) {
                put("task", taskUuid[it.taskId]); put("field", it.field); put("at", it.at)
                val list = it.field == "list"
                put("old", if (list) listUuid[it.oldValue?.toLongOrNull()] else it.oldValue)
                put("new", if (list) listUuid[it.newValue?.toLongOrNull()] else it.newValue)
            })
            .put("attachments", array(dao.allAttachments().filter { it.taskId in taskUuid }) {
                put("uuid", it.uuid); put("task", taskUuid[it.taskId]); put("name", it.name); put("mime", it.mime)
            })
            .put("goals", array(goals) {
                put("uuid", it.uuid); put("type", it.type.name); put("title", it.title); put("target", it.target)
                put("startDay", it.startDay); put("endDay", it.endDay); put("parent", goalUuid[it.parentId])
            })
            .put("stages", array(dao.allStages().filter { it.goalId in goalUuid }) {
                put("goal", goalUuid[it.goalId]); put("title", it.title); put("weight", it.weight); put("done", it.done)
            })
            .put("goalLogs", array(dao.allGoalLogs().filter { it.goalId in goalUuid }) {
                put("goal", goalUuid[it.goalId]); put("day", it.day); put("amount", it.amount)
            })
    }

    // endregion
    // region import

    private fun InputStream.readLimited(limit: Int): ByteArray {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        while (true) {
            val n = read(buffer)
            if (n < 0) return out.toByteArray()
            require(out.size() + n <= limit) { "فایل بیش از حد بزرگ است" }
            out.write(buffer, 0, n)
        }
    }

    suspend fun preview(uri: Uri): Preview = withContext(Dispatchers.IO) {
        val name = app.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { if (it.moveToFirst()) it.getString(0) else null } ?: "import"
        var bytes = requireNotNull(app.contentResolver.openInputStream(uri)).use { it.readLimited(LIMIT) }
        val files = mutableMapOf<String, ByteArray>()
        if (bytes.size > 1 && bytes[0] == 'P'.code.toByte() && bytes[1] == 'K'.code.toByte()) {
            var json: ByteArray? = null
            var size = 0
            ZipInputStream(bytes.inputStream()).use { zip ->
                while (true) {
                    val entry = zip.nextEntry ?: break
                    if (entry.isDirectory) continue
                    val data = zip.readLimited(LIMIT - size)
                    size += data.size
                    if (entry.name == "backup.json") json = data
                    else if (entry.name.startsWith("files/")) files[entry.name.removePrefix("files/")] = data
                }
            }
            bytes = requireNotNull(json) { "این ZIP پشتیبان سامان نیست" }
        }
        val text = Transfer.decode(bytes)
        val backup = runCatching { JSONObject(text.removePrefix("\uFEFF")) }.getOrNull()
            ?.takeIf { it.optString("format") == FORMAT }
        val existing = dao.allTasks()

        if (backup != null) {
            val tasks = backup.getJSONArray("tasks").objects()
            val known = existing.map { it.uuid }.toSet()
            Preview(
                name, Parsed(emptyList(), emptyList()), backup, files,
                total = tasks.size,
                lists = backup.getJSONArray("lists").length(),
                completed = tasks.count { !it.isNull("completedAt") },
                duplicates = tasks.count { it.getString("uuid") in known },
            )
        } else {
            val parsed = Transfer.parse(text, name)
            Preview(
                name, parsed,
                total = parsed.tasks.size,
                lists = parsed.tasks.map { it.sourceList }.distinct().size,
                completed = parsed.tasks.count { it.completedAt != null },
                duplicates = parsed.tasks.size - fresh(parsed.tasks, existing).size,
                text = text,
            )
        }
    }

    suspend fun remap(preview: Preview, mapping: Mapping): Preview = withContext(Dispatchers.IO) {
        val parsed = Transfer.parse(preview.text, preview.fileName, mapping = mapping)
        preview.copy(
            parsed = parsed, mapping = mapping, total = parsed.tasks.size,
            lists = parsed.tasks.map { it.sourceList }.distinct().size,
            completed = parsed.tasks.count { it.completedAt != null },
            duplicates = parsed.tasks.size - fresh(parsed.tasks, dao.allTasks()).size,
        )
    }

    /**
     * Tasks not yet stored. A task with a source id is matched by it. Otherwise it is matched by
     * fingerprint and counted, so identical tasks inside one file are all kept.
     */
    private fun fresh(incoming: List<ImportTask>, existing: List<Task>): List<ImportTask> {
        val ids = existing.flatMap { listOf(it.sourceId, it.uuid) }.filter { it.isNotEmpty() }.toMutableSet()
        val stored = existing.groupingBy {
            it.fingerprint.ifEmpty { ImportTask(it.title, it.note, it.sourceList, dueDay = it.dueDay).fingerprint }
        }.eachCount().toMutableMap()
        return incoming.filter { task ->
            if (task.sourceId.isNotEmpty()) ids.add(task.sourceId)
            else {
                val left = stored[task.fingerprint] ?: 0
                if (left > 0) stored[task.fingerprint] = left - 1
                left == 0
            }
        }
    }

    /** Runs in one transaction: either everything is imported or nothing. Never overwrites. */
    suspend fun import(preview: Preview): Int = withContext(Dispatchers.IO) {
        val written = mutableListOf<String>()
        try {
            val added = db.withTransaction {
                preview.backup?.let { restore(it, preview.files, written) } ?: addImported(preview)
            }
            dao.tasksWithReminder().forEach { Reminders.sync(app, it) }
            added
        } catch (e: Exception) {
            written.forEach { Files.of(app, it).delete() }
            throw e
        }
    }

    private suspend fun addImported(preview: Preview): Int {
        val tasks = fresh(preview.parsed.tasks, dao.allTasks())
        if (tasks.isEmpty()) return 0
        val batch = dao.insert(Batch(name = preview.fileName, added = tasks.size, skipped = preview.parsed.tasks.size - tasks.size))
        tasks.forEach { task ->
            val id = dao.insert(
                Task(
                    title = task.title, note = task.note, priority = task.priority, dueDay = task.dueDay,
                    reminderAt = task.reminderAt, completedAt = task.completedAt, delegatedTo = task.delegatedTo,
                    createdAt = task.createdAt ?: System.currentTimeMillis(), sourceList = task.sourceList,
                    sourceId = task.sourceId, fingerprint = task.fingerprint, batchId = batch,
                    inbox = true, important = task.important,
                ),
            )
            task.steps.forEach { (title, done) -> dao.insert(Step(taskId = id, title = title, done = done)) }
        }
        return tasks.size
    }

    private fun JSONArray.objects() = (0 until length()).map { getJSONObject(it) }
    private fun JSONObject.long(key: String) = if (isNull(key)) null else getLong(key)
    private fun JSONObject.text(key: String) = if (isNull(key)) null else getString(key)

    private suspend fun restore(json: JSONObject, files: Map<String, ByteArray>, written: MutableList<String>): Int {
        fun rows(key: String) = json.optJSONArray(key)?.objects().orEmpty()

        val listIds = mutableMapOf<String, Long>()
        val lists = dao.allLists()
        rows("lists").forEach { item ->
            val uuid = item.getString("uuid")
            val name = item.getString("name")
            val parent = item.text("parent")?.let { listIds[it] }
            listIds[uuid] = (lists.firstOrNull { it.uuid == uuid } ?: lists.firstOrNull { it.name == name && it.parentId == parent })?.id
                ?: dao.insert(
                    TaskList(
                        uuid = uuid, name = name, position = dao.nextPosition(),
                        icon = item.optString("icon"), color = item.optLong("color"),
                        parentId = parent, sort = item.optString("sort"),
                    ),
                )
        }

        val goals = dao.allGoals().associate { it.uuid to it.id }.toMutableMap()
        val newGoals = mutableSetOf<String>()
        // Parents are saved before their children because they were created first.
        rows("goals").forEach { item ->
            val uuid = item.getString("uuid")
            if (uuid !in goals) {
                goals[uuid] = dao.insert(
                    Goal(
                        uuid = uuid, type = GoalType.valueOf(item.getString("type")), title = item.getString("title"),
                        target = item.getInt("target"), startDay = item.getLong("startDay"), endDay = item.long("endDay"),
                        parentId = item.text("parent")?.let { goals[it] },
                    ),
                )
                newGoals.add(uuid)
            }
        }
        rows("stages").filter { it.getString("goal") in newGoals }.forEach {
            dao.insert(Stage(goalId = goals.getValue(it.getString("goal")), title = it.getString("title"), weight = it.getInt("weight"), done = it.getBoolean("done")))
        }
        rows("goalLogs").filter { it.getString("goal") in newGoals }.forEach {
            dao.insert(GoalLog(goalId = goals.getValue(it.getString("goal")), day = it.getLong("day"), amount = it.getInt("amount")))
        }

        val known = dao.allTasks().map { it.uuid }.toSet()
        val added = mutableMapOf<String, Long>()
        rows("tasks").filter { it.getString("uuid") !in known }.forEach { item ->
            val uuid = item.getString("uuid")
            added[uuid] = dao.insert(
                Task(
                    uuid = uuid, title = item.getString("title"), note = item.optString("note"),
                    listId = item.text("list")?.let { listIds[it] },
                    priority = Priority.valueOf(item.getString("priority")),
                    dueDay = item.long("dueDay"), reminderAt = item.long("reminderAt"), myDay = item.long("myDay"),
                    delegatedTo = item.optString("delegatedTo"), completedAt = item.long("completedAt"),
                    archivedAt = item.long("archivedAt"), createdAt = item.getLong("createdAt"),
                    updatedAt = item.getLong("updatedAt"), sourceList = item.optString("sourceList"),
                    sourceId = item.optString("sourceId"), fingerprint = item.optString("fingerprint"),
                    inbox = item.optBoolean("inbox"), important = item.optBoolean("important"),
                    repeat = Repeat.valueOf(item.optString("repeat", "NONE")),
                    repeatAnchor = item.optInt("repeatAnchor"), goalId = item.text("goal")?.let { goals[it] },
                ),
            )
        }
        rows("steps").forEach { item ->
            added[item.getString("task")]?.let { dao.insert(Step(taskId = it, title = item.getString("title"), done = item.getBoolean("done"))) }
        }
        rows("changes").forEach { item ->
            val task = added[item.getString("task")] ?: return@forEach
            val field = item.getString("field")
            fun value(key: String) = item.text(key)?.let { if (field == "list") listIds[it]?.toString() else it }
            dao.insert(Change(taskId = task, field = field, oldValue = value("old"), newValue = value("new"), at = item.getLong("at")))
        }
        rows("attachments").forEach { item ->
            val task = added[item.getString("task")] ?: return@forEach
            val data = files[item.getString("uuid")] ?: return@forEach
            // A new local name: the uuid in the file is not trusted as a path.
            val local = UUID.randomUUID().toString()
            Files.of(app, local).writeBytes(data)
            written.add(local)
            dao.insert(Attachment(uuid = local, taskId = task, name = item.getString("name"), mime = item.getString("mime")))
        }
        return added.size
    }

    // endregion
}
