package ir.hashoom.saman.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import ir.hashoom.saman.core.Counts
import ir.hashoom.saman.core.Edit
import ir.hashoom.saman.core.Jalali
import ir.hashoom.saman.core.Period
import ir.hashoom.saman.core.Report
import ir.hashoom.saman.core.ReportTask
import ir.hashoom.saman.core.Transfer
import ir.hashoom.saman.core.report
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

private fun build(data: Data, period: Period): Report {
    val zone = ZoneId.systemDefault()
    val edits = data.changes.groupBy { it.taskId }
    val tasks = data.tasks.map { task ->
        ReportTask(
            task.priority, task.listId, task.dueDay, task.completedAt,
            task.completedAt?.let { Instant.ofEpochMilli(it).atZone(zone).toLocalDate().toEpochDay() },
            edits[task.id].orEmpty().map { Edit(it.at, it.field, it.oldValue) },
        )
    }
    val end = LocalDate.ofEpochDay(period.end + 1).atStartOfDay(zone).toInstant().toEpochMilli() - 1
    return report(tasks, period, LocalDate.now().toEpochDay(), end)
}

private fun percent(counts: Counts) = counts.percent?.let { "$it٪" } ?: "—"

@Composable
fun ReportScreen(model: AppViewModel, data: Data, onBack: () -> Unit) {
    var kind by rememberSaveable { mutableStateOf(Period.Kind.MONTH) }
    var day by rememberSaveable { mutableLongStateOf(LocalDate.now().toEpochDay()) }
    val period = Period.of(kind, day)
    val previous = Period.of(kind, period.start - 1)
    val current = build(data, period)
    val before = build(data, previous)
    fun name(id: Long?) = if (id == null) "بدون فهرست" else data.lists.firstOrNull { it.id == id }?.let { listLabel(it, data.lists) } ?: "فهرست حذف‌شده"

    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) {
            val header = listOf("دوره", "اولویت", "فهرست", "برنامه‌ریزی‌شده", "انجام‌شده از برنامه", "باقی‌مانده", "عقب‌افتاده", "تکمیل در دوره", "درصد")
            val rows = current.rows.flatMap { row ->
                (listOf("همه" to row.total) + row.byList.map { name(it.key) to it.value }).map { (list, c) ->
                    listOf(period.title, row.priority.title, list, "${c.planned}", "${c.done}", "${c.remaining}", "${c.overdue}", "${c.completed}", c.percent?.toString().orEmpty())
                }
            }
            model.writeText(uri, "\uFEFF" + (listOf(header) + rows).joinToString("\r\n") { it.joinToString(",", transform = Transfer::csvCell) })
        }
    }

    PageFrame("گزارش ماتریس", onBack) {
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Period.Kind.entries.forEach { FilterChip(kind == it, { kind = it }, { Text(it.title) }) }
        }
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            TextButton({ day = previous.start }) { Text("قبل") }
            Text(period.title)
            TextButton({ day = period.end + 1 }) { Text("بعد") }
        }
        current.rows.forEachIndexed { index, row ->
            val total = row.total
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Dot(row.priority)
                        Text(row.priority.title)
                    }
                    LinearProgressIndicator({ (total.percent ?: 0) / 100f }, Modifier.fillMaxWidth())
                    Text(Jalali.digits("برنامه‌ریزی‌شده ${total.planned}، انجام‌شده ${total.done}، باقی‌مانده ${total.remaining}، عقب‌افتاده ${total.overdue}"))
                    Text(Jalali.digits("درصد تکمیل ${percent(total)} (دوره قبل ${percent(before.rows[index].total)})"))
                    Text(Jalali.digits("کل تکمیل‌شده در این دوره ${total.completed} (دوره قبل ${before.rows[index].total.completed})"))
                    row.byList.forEach { (list, c) ->
                        Text(Jalali.digits("• ${name(list)}: ${c.completed} تکمیل، ${c.remaining} باقی‌مانده"))
                    }
                }
            }
        }
        Text(Jalali.digits("بدون تاریخ (در درصدها حساب نمی‌شود): ${current.undatedOpen} باز، ${current.undatedCompleted} تکمیل در این دوره"))
        OutlinedButton({ save.launch("saman-report.csv") }, Modifier.fillMaxWidth()) { Text("خروجی CSV گزارش") }
    }
}
