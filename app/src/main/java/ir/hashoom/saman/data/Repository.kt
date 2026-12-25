package ir.hashoom.saman.data

import android.content.Context
import androidx.room.withTransaction
import ir.hashoom.saman.reminder.Reminders

/** Every write goes through here so that history and alarms stay consistent with the data. */
class Repository(context: Context) {
    private val app = context.applicationContext
    private val db = AppDatabase.get(app)
    private val dao = db.dao()

    val lists = dao.lists()
    val tasks = dao.tasks()
    val steps = dao.steps()

    suspend fun add(task: Task): Long {
        val id = dao.insert(task)
        Reminders.sync(app, task.copy(id = id))
        return id
    }

    /** Applies [change] to the stored version of each task, so concurrent edits are not lost. */
    suspend fun edit(ids: Collection<Long>, change: (Task) -> Task) {
        val changed = db.withTransaction {
            ids.mapNotNull { id ->
                val old = dao.task(id) ?: return@mapNotNull null
                val new = change(old)
                if (new == old) return@mapNotNull null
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
        changed.forEach { Reminders.sync(app, it) }
    }

    suspend fun delete(ids: Collection<Long>) {
        val removed = db.withTransaction {
            ids.mapNotNull { id -> dao.task(id)?.also { dao.delete(it) } }
        }
        removed.forEach { Reminders.cancel(app, it.id) }
    }

    suspend fun addList(name: String) {
        dao.insert(TaskList(name = name, position = dao.nextPosition()))
    }

    suspend fun renameList(list: TaskList, name: String) = dao.update(list.copy(name = name))

    /** Tasks of a deleted list are kept, without a list. */
    suspend fun deleteList(list: TaskList) = db.withTransaction {
        edit(dao.tasksIn(list.id).map { it.id }) { it.copy(listId = null) }
        dao.delete(list)
    }

    suspend fun addStep(taskId: Long, title: String) { dao.insert(Step(taskId = taskId, title = title)) }
    suspend fun updateStep(step: Step) = dao.update(step)
    suspend fun deleteStep(step: Step) = dao.delete(step)
}
