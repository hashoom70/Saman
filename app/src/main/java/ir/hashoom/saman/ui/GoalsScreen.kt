package ir.hashoom.saman.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import ir.hashoom.saman.core.Jalali
import ir.hashoom.saman.core.Period
import ir.hashoom.saman.data.Goal
import ir.hashoom.saman.data.GoalLog
import ir.hashoom.saman.data.GoalType
import ir.hashoom.saman.data.Stage
import java.time.LocalDate

private fun number(text: String) =
    text.map { if (it in '۰'..'۹') '0' + (it - '۰') else it }.joinToString("").trim().toIntOrNull()

@Composable
fun GoalsScreen(model: AppViewModel, data: Data, onBack: () -> Unit) {
    var adding by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<Goal?>(null) }

    PageFrame("اهداف", onBack) {
        Button({ adding = true }, Modifier.fillMaxWidth()) { Text("هدف جدید") }
        data.goals.forEach { goal ->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    val parent = data.goals.firstOrNull { it.id == goal.parentId }
                    Text("${goal.title} (${goal.type.title})" + (parent?.let { " - زیرمجموعه ${it.title}" } ?: ""))
                    Text("شروع: ${Jalali.format(goal.startDay)}" + (goal.endDay?.let { "، پایان: ${Jalali.format(it)}" } ?: ""))
                    GoalProgress(model, data, goal)
                    TextButton({ deleting = goal }) { Text("حذف هدف") }
                }
            }
        }
    }
    if (adding) NewGoalDialog(data, { adding = false }, model::addGoal)
    deleting?.let { goal ->
        ConfirmDialog("هدف «${goal.title}» و سابقه آن حذف شود؟ وظایف باقی می‌مانند.", { deleting = null }) { model.deleteGoal(goal) }
    }
}

@Composable
private fun GoalProgress(model: AppViewModel, data: Data, goal: Goal) {
    val today = LocalDate.now().toEpochDay()
    val logs = data.logs.filter { it.goalId == goal.id }
    val stages = data.stages.filter { it.goalId == goal.id }
    val linked = data.tasks.filter { it.goalId == goal.id }
    var minutes by rememberSaveable(goal.id) { mutableStateOf("") }
    var stage by rememberSaveable(goal.id) { mutableStateOf("") }
    var weight by rememberSaveable(goal.id) { mutableStateOf("1") }

    fun bar(part: Int, whole: Int) = if (whole <= 0) 0f else (part.toFloat() / whole).coerceIn(0f, 1f)

    if (goal.type == GoalType.ROUTINE) {
        val week = Period.of(Period.Kind.WEEK, today)
        val done = logs.filter { it.day in week }.sumOf { it.amount }
        // Adherence over the days since the goal started, up to today or its end day.
        val days = (minOf(today, goal.endDay ?: today) - goal.startDay + 1).coerceAtLeast(0)
        val expected = (days * goal.target / 7).toInt()
        val all = logs.sumOf { it.amount }
        Text(Jalali.digits("این هفته $done از ${goal.target}"))
        LinearProgressIndicator({ bar(done, goal.target) }, Modifier.fillMaxWidth())
        if (expected > 0) {
            Text(Jalali.digits("پایبندی از شروع: ${minOf(100, all * 100 / expected)}٪، ازدست‌رفته: ${maxOf(0, expected - all)}"))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton({ model.addLog(GoalLog(goalId = goal.id, day = today, amount = 1)) }) { Text("امروز انجام شد") }
            logs.lastOrNull()?.let { TextButton({ model.deleteLog(it) }) { Text("برگشت آخرین ثبت") } }
        }
    }
    if (goal.type == GoalType.SKILL) {
        val total = logs.sumOf { it.amount }
        Text(Jalali.digits("تمرین: ${total / 60} ساعت و ${total % 60} دقیقه از ${goal.target} ساعت، ${logs.size} جلسه"))
        LinearProgressIndicator({ bar(total, goal.target * 60) }, Modifier.fillMaxWidth())
        OutlinedTextField(minutes, { minutes = it }, Modifier.fillMaxWidth(), label = { Text("دقیقه تمرین امروز") }, singleLine = true)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                { model.addLog(GoalLog(goalId = goal.id, day = today, amount = number(minutes)!!)); minutes = "" },
                enabled = (number(minutes) ?: 0) in 1..1440,
            ) { Text("ثبت جلسه") }
            logs.lastOrNull()?.let { TextButton({ model.deleteLog(it) }) { Text("برگشت آخرین ثبت") } }
        }
    }
    if (goal.type != GoalType.ROUTINE) {
        if (stages.isNotEmpty()) {
            val done = stages.filter { it.done }.sumOf { it.weight }
            val total = stages.sumOf { it.weight }
            Text(Jalali.digits("پیشرفت مرحله‌ای ${done * 100 / total}٪، ${stages.count { !it.done }} مرحله مانده"))
            LinearProgressIndicator({ bar(done, total) }, Modifier.fillMaxWidth())
        }
        stages.forEach { item ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(item.done, { model.updateStage(item.copy(done = it)) })
                Text(Jalali.digits("${item.title} (وزن ${item.weight})"), Modifier.weight(1f))
                TextButton({ model.deleteStage(item) }) { Text("حذف") }
            }
        }
        OutlinedTextField(stage, { stage = it }, Modifier.fillMaxWidth(), label = { Text("مرحله جدید") }, singleLine = true)
        OutlinedTextField(weight, { weight = it }, Modifier.fillMaxWidth(), label = { Text("وزن مرحله") }, singleLine = true)
        OutlinedButton(
            { model.addStage(Stage(goalId = goal.id, title = stage.trim(), weight = number(weight)!!)); stage = "" },
            enabled = stage.isNotBlank() && (number(weight) ?: 0) in 1..1000,
        ) { Text("افزودن مرحله") }
    }
    if (linked.isNotEmpty()) {
        Text(Jalali.digits("وظایف متصل: ${linked.count { it.completedAt != null }} از ${linked.size} تکمیل"))
    }
    // Activity in the last six Jalali months.
    var month = Period.of(Period.Kind.MONTH, today)
    repeat(6) {
        val inMonth = logs.filter { it.day in month }.sumOf { it.amount }
        if (inMonth > 0) {
            val value = if (goal.type == GoalType.SKILL) "${inMonth / 60} ساعت و ${inMonth % 60} دقیقه" else "$inMonth بار"
            Text(Jalali.digits("${month.title}: $value"))
        }
        month = Period.of(Period.Kind.MONTH, month.start - 1)
    }
}

@Composable
private fun NewGoalDialog(data: Data, onDismiss: () -> Unit, onSave: (Goal) -> Unit) {
    var type by rememberSaveable { mutableStateOf(GoalType.ROUTINE) }
    var title by rememberSaveable { mutableStateOf("") }
    var target by rememberSaveable { mutableStateOf("7") }
    var end by remember { mutableStateOf<Long?>(null) }
    var parent by remember { mutableStateOf<Goal?>(null) }
    var pickEnd by remember { mutableStateOf(false) }
    var pickParent by remember { mutableStateOf(false) }
    val count = number(target) ?: 0
    val valid = title.isNotBlank() && when (type) {
        GoalType.ROUTINE -> count in 1..70
        GoalType.SKILL -> count in 1..100000
        GoalType.PROJECT -> true
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("هدف جدید") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    GoalType.entries.forEach { FilterChip(type == it, { type = it }, { Text(it.title) }) }
                }
                OutlinedTextField(title, { title = it }, label = { Text("عنوان") }, singleLine = true)
                if (type != GoalType.PROJECT) {
                    OutlinedTextField(
                        target, { target = it },
                        label = { Text(if (type == GoalType.ROUTINE) "دفعات در هفته" else "هدف به ساعت") },
                        singleLine = true,
                    )
                }
                OutlinedButton({ pickEnd = true }) { Text("پایان: ${end?.let(Jalali::format) ?: "ندارد"}") }
                if (type == GoalType.PROJECT && data.goals.any { it.type == GoalType.PROJECT }) {
                    OutlinedButton({ pickParent = true }) { Text("پروژه اصلی: ${parent?.title ?: "ندارد"}") }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = valid, onClick = {
                onSave(
                    Goal(
                        type = type, title = title.trim(), target = if (type == GoalType.PROJECT) 0 else count,
                        startDay = LocalDate.now().toEpochDay(), endDay = end,
                        parentId = if (type == GoalType.PROJECT) parent?.id else null,
                    ),
                )
                onDismiss()
            }) { Text("ذخیره") }
        },
        dismissButton = { TextButton(onDismiss) { Text("انصراف") } },
    )
    if (pickEnd) JalaliDatePicker(end, { pickEnd = false }) { end = it }
    if (pickParent) {
        PickDialog("پروژه اصلی", listOf<Goal?>(null) + data.goals.filter { it.type == GoalType.PROJECT }, { it?.title ?: "ندارد" }, { pickParent = false }, { parent = it })
    }
}
