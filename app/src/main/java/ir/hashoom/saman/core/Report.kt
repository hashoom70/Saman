package ir.hashoom.saman.core

/** A recorded change of the priority or list of a task. */
data class Edit(val at: Long, val field: String, val old: String?)

data class ReportTask(
    val priority: Priority,
    val listId: Long?,
    val dueDay: Long?,
    val completedAt: Long?,
    val completedDay: Long?,
    val edits: List<Edit> = emptyList(),
) {
    /** The value a field had at [moment]: the old value of the first change made after it. */
    private fun at(field: String, moment: Long): Edit? =
        edits.filter { it.field == field && it.at > moment }.minByOrNull { it.at }

    fun priorityAt(moment: Long): Priority =
        at("priority", moment)?.old?.let { Priority.valueOf(it) } ?: priority

    fun listAt(moment: Long): Long? {
        val edit = at("list", moment) ?: return listId
        return edit.old?.toLong()
    }
}

/**
 * planned = due inside the period; done = planned and completed; remaining = planned and open;
 * overdue = remaining with a due day before today; completed = everything finished in the period.
 */
data class Counts(
    val planned: Int = 0,
    val done: Int = 0,
    val remaining: Int = 0,
    val overdue: Int = 0,
    val completed: Int = 0,
) {
    val percent: Int? get() = if (planned == 0) null else done * 100 / planned
}

data class Row(val priority: Priority, val total: Counts, val byList: Map<Long?, Counts>)

data class Report(val rows: List<Row>, val undatedOpen: Int, val undatedCompleted: Int)

/** [periodEndMillis] is the last instant of the period, used to read history for open tasks. */
fun report(tasks: List<ReportTask>, period: Period, today: Long, periodEndMillis: Long): Report {
    data class Item(val priority: Priority, val list: Long?, val counts: Counts)

    val items = tasks.mapNotNull { task ->
        val planned = task.dueDay != null && task.dueDay in period
        val completed = task.completedDay != null && task.completedDay in period
        if (!planned && !completed) return@mapNotNull null
        val moment = if (task.completedAt != null) minOf(task.completedAt, periodEndMillis) else periodEndMillis
        val open = task.completedAt == null
        Item(
            task.priorityAt(moment), task.listAt(moment),
            Counts(
                planned = if (planned) 1 else 0,
                done = if (planned && !open) 1 else 0,
                remaining = if (planned && open) 1 else 0,
                overdue = if (planned && open && task.dueDay!! < today) 1 else 0,
                completed = if (completed) 1 else 0,
            ),
        )
    }

    fun sum(list: List<Item>) = list.fold(Counts()) { a, item ->
        val b = item.counts
        Counts(a.planned + b.planned, a.done + b.done, a.remaining + b.remaining, a.overdue + b.overdue, a.completed + b.completed)
    }

    return Report(
        rows = Priority.entries.map { priority ->
            val own = items.filter { it.priority == priority }
            Row(priority, sum(own), own.groupBy { it.list }.mapValues { sum(it.value) })
        },
        undatedOpen = tasks.count { it.dueDay == null && it.completedAt == null },
        undatedCompleted = tasks.count { it.dueDay == null && it.completedDay != null && it.completedDay in period },
    )
}
