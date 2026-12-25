package ir.hashoom.saman.ui

import ir.hashoom.saman.core.Priority
import ir.hashoom.saman.data.Task
import java.time.LocalDate

/** A view over the tasks. Encoded as a string so it survives process death. */
sealed interface View {
    data object All : View
    data object MyDay : View
    data object Completed : View
    data object Delegated : View
    data object Archived : View
    data object Inbox : View
    data class ByPriority(val priority: Priority) : View
    data class ByList(val listId: Long) : View

    fun encode(): String = when (this) {
        All -> "all"
        MyDay -> "myday"
        Completed -> "done"
        Delegated -> "delegated"
        Archived -> "archived"
        Inbox -> "inbox"
        is ByPriority -> "p:${priority.name}"
        is ByList -> "l:$listId"
    }

    fun matches(task: Task): Boolean {
        if (this == Archived) return task.archivedAt != null
        if (task.archivedAt != null) return false
        return when (this) {
            All -> true
            MyDay -> task.myDay == LocalDate.now().toEpochDay()
            Completed -> task.completedAt != null
            Delegated -> task.delegatedTo.isNotBlank()
            is ByPriority -> task.priority == this.priority
            is ByList -> task.listId == this.listId
            Archived -> false
            Inbox -> task.inbox
        }
    }

    companion object {
        fun decode(value: String): View = when {
            value == "myday" -> MyDay
            value == "done" -> Completed
            value == "delegated" -> Delegated
            value == "archived" -> Archived
            value == "inbox" -> Inbox
            value.startsWith("p:") -> ByPriority(Priority.valueOf(value.drop(2)))
            value.startsWith("l:") -> ByList(value.drop(2).toLong())
            else -> All
        }
    }
}
