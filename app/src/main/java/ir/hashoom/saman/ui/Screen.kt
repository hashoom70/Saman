package ir.hashoom.saman.ui

import ir.hashoom.saman.core.Priority
import ir.hashoom.saman.data.Task
import ir.hashoom.saman.data.TaskList
import java.time.LocalDate

/** A view over the tasks. Encoded as a string so it survives process death. */
sealed interface View {
    data object All : View
    data object MyDay : View
    data object Completed : View
    data object Archived : View
    data object Inbox : View
    data class ByPriority(val priority: Priority) : View
    data class ByList(val listId: Long) : View

    fun encode(): String = when (this) {
        All -> "all"
        MyDay -> "myday"
        Completed -> "done"
        Archived -> "archived"
        Inbox -> "inbox"
        is ByPriority -> "p:${priority.name}"
        is ByList -> "l:$listId"
    }

    /** [lists] is needed so that a list also shows the tasks of its subgroups. */
    fun matches(task: Task, lists: List<TaskList>): Boolean {
        if (this == Archived) return task.archivedAt != null
        if (task.archivedAt != null) return false
        return when (this) {
            All -> true
            MyDay -> task.myDay == LocalDate.now().toEpochDay()
            Completed -> task.completedAt != null
            is ByPriority -> task.priority == this.priority
            is ByList -> task.listId == this.listId || lists.any { it.id == task.listId && it.parentId == this.listId }
            Archived -> false
            Inbox -> task.inbox
        }
    }

    companion object {
        fun decode(value: String): View = when {
            value == "myday" -> MyDay
            value == "done" -> Completed
            value == "archived" -> Archived
            value == "inbox" -> Inbox
            value.startsWith("p:") -> ByPriority(Priority.valueOf(value.drop(2)))
            value.startsWith("l:") -> ByList(value.drop(2).toLong())
            else -> All
        }
    }
}

/** "parent / subgroup" for a subgroup. */
fun listLabel(list: TaskList, lists: List<TaskList>): String {
    val parent = lists.firstOrNull { it.id == list.parentId }
    return if (parent == null) "${list.icon} ${list.name}".trim() else "${parent.name} / ${list.name}"
}

/** Each list followed by its subgroups. */
fun ordered(lists: List<TaskList>): List<TaskList> =
    lists.filter { list -> list.parentId == null || lists.none { it.id == list.parentId } }
        .flatMap { parent -> listOf(parent) + lists.filter { it.parentId == parent.id } }
