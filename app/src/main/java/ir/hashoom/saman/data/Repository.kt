package ir.hashoom.saman.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.room.withTransaction
import ir.hashoom.saman.core.Jalali
import ir.hashoom.saman.core.Repeat
import ir.hashoom.saman.reminder.Reminders
import ir.hashoom.saman.widget.Widgets
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object Files {
    fun of(context: Context, uuid: String): File =
        File(File(context.filesDir, "attachments").apply { mkdirs() }, uuid)
}

/** Every write goes through here so that history and alarms stay consistent with the data. */
class Repository(context: Context) {
    val app: Context = context.applicationContext
    private val db = AppDatabase.get(app)
    private val dao = db.dao()

    val lists = dao.lists()
    val tasks = dao.tasks()
    val steps = dao.steps()
    val changes = dao.changes()
    val batches = dao.batches()
    val attachments = dao.attachments()
    val goals = dao.goals()
    val stages = dao.stages()
    val goalLogs = dao.goalLogs()

    suspend fun add(task: Task): Long {
        val id = dao.insert(task)
        Reminders.sync(app, task.copy(id = id))
        Widgets.refresh(app)
        return id
    }

    /** Applies [change] to the stored version of each task, so concurrent edits are not lost. */
    suspend fun edit(ids: Collection<Long>, change: (Task) -> Task) {
        val spawned = mutableListOf<Task>()
        val changed = db.withTransaction {
            ids.mapNotNull { id ->
                val old = dao.task(id) ?: return@mapNotNull null
                var new = change(old)
                if (new == old) return@mapNotNull null
                if (old.completedAt == null && new.completedAt != null && new.repeat != Repeat.NONE) {
                    spawned.add(spawnNext(new))
                    // The series moves to the new task, so completing this one again adds nothing.
                    new = new.copy(repeat = Repeat.NONE)
                }
                val stamped = new.copy(updatedAt = System.currentTimeMillis())
                dao.update(stamped)
                if (old.priority != new.priority) {
                    dao.insert(Change(taskId = id, field = "priority", oldValue = old.priority.name, newValue = new.priority.name))
                }
                if (old.listId != new.listId) {
                    dao.insert(Change(taskId = id, field = "list", oldValue = old.listId?.toString(), newValue = new.listId?.toString()))
                }
                stamped
            }
        }
        (changed + spawned).forEach { Reminders.sync(app, it) }
        Widgets.refresh(app)
    }

    private suspend fun spawnNext(done: Task): Task {
        val today = LocalDate.now().toEpochDay()
        val base = done.dueDay ?: today
        val anchor = done.repeatAnchor.takeIf { it > 0 } ?: Jalali.fromEpochDay(base).day
        var due = done.repeat.next(base, anchor)
        while (due <= today) due = done.repeat.next(due, anchor)
        val reminder = done.reminderAt?.let {
            val zone = ZoneId.systemDefault()
            val time = Instant.ofEpochMilli(it).atZone(zone)
            time.plusDays(due - base).toInstant().toEpochMilli()
        }
        val next = done.copy(
            id = 0, uuid = UUID.randomUUID().toString(), dueDay = due, reminderAt = reminder,
            completedAt = null, myDay = null, repeatAnchor = anchor, sourceId = "", fingerprint = "",
            batchId = null, inbox = false, createdAt = System.currentTimeMillis(),
        )
        val id = dao.insert(next)
        dao.allSteps().filter { it.taskId == done.id }.forEach {
            dao.insert(Step(taskId = id, title = it.title))
        }
        return next.copy(id = id)
    }

    suspend fun delete(ids: Collection<Long>) {
        val files = mutableListOf<Attachment>()
        val removed = db.withTransaction {
            ids.mapNotNull { id ->
                dao.task(id)?.also { files.addAll(dao.attachmentsOf(id)); dao.delete(it) }
            }
        }
        removed.forEach { Reminders.cancel(app, it.id) }
        Widgets.refresh(app)
        files.forEach { Files.of(app, it.uuid).delete() }
    }

    suspend fun addAttachment(taskId: Long, uri: Uri) = withContext(Dispatchers.IO) {
        val resolver = app.contentResolver
        val name = resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0) else null
        } ?: "file"
        val item = Attachment(taskId = taskId, name = name, mime = resolver.getType(uri) ?: "application/octet-stream")
        val file = Files.of(app, item.uuid)
        try {
            requireNotNull(resolver.openInputStream(uri)).use { input -> file.outputStream().use(input::copyTo) }
            dao.insert(item)
        } catch (e: Exception) {
            file.delete()
            throw e
        }
    }

    suspend fun addRecording(taskId: Long, recording: File, name: String) = withContext(Dispatchers.IO) {
        val item = Attachment(taskId = taskId, name = name, mime = "audio/mp4")
        val file = Files.of(app, item.uuid)
        recording.copyTo(file)
        recording.delete()
        dao.insert(item)
    }

    suspend fun deleteAttachment(item: Attachment) {
        dao.delete(item)
        Files.of(app, item.uuid).delete()
    }

    suspend fun addGoal(goal: Goal) { dao.insert(goal) }
    suspend fun deleteGoal(goal: Goal) = db.withTransaction {
        dao.unlinkGoal(goal.id)
        dao.unlinkChildren(goal.id)
        dao.delete(goal)
    }
    suspend fun addStage(stage: Stage) { dao.insert(stage) }
    suspend fun updateStage(stage: Stage) = dao.update(stage)
    suspend fun deleteStage(stage: Stage) = dao.delete(stage)
    suspend fun addLog(log: GoalLog) { dao.insert(log) }
    suspend fun deleteLog(log: GoalLog) = dao.delete(log)

    suspend fun undoImport(batchId: Long) {
        delete(dao.tasksOfBatch(batchId))
        dao.deleteBatch(batchId)
    }

    suspend fun addList(name: String, icon: String, color: Long, parentId: Long? = null) {
        dao.insert(TaskList(name = name, position = dao.nextPosition(), icon = icon, color = color, parentId = parentId))
        Widgets.refresh(app)
    }

    suspend fun listId(name: String): Long =
        dao.allLists().firstOrNull { it.name == name && it.parentId == null }?.id ?: dao.insert(TaskList(name = name, position = dao.nextPosition()))

    suspend fun updateList(list: TaskList) = dao.update(list)

    /**
     * Tasks of a deleted list are kept. Those of a subgroup move to its parent; deleting a parent
     * removes its subgroups too.
     */
    suspend fun deleteList(list: TaskList) {
        db.withTransaction {
            val removed = listOf(list) + dao.allLists().filter { it.parentId == list.id }
            removed.forEach { item ->
                edit(dao.tasksIn(item.id).map { it.id }) { it.copy(listId = list.parentId) }
                dao.delete(item)
            }
        }
        Widgets.refresh(app)
    }

    suspend fun addStep(taskId: Long, title: String) { dao.insert(Step(taskId = taskId, title = title)) }
    suspend fun updateStep(step: Step) = dao.update(step)
    suspend fun deleteStep(step: Step) = dao.delete(step)
}
