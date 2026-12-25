package ir.hashoom.saman.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
import ir.hashoom.saman.core.Repeat
import ir.hashoom.saman.data.Files
import ir.hashoom.saman.data.Goal
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import ir.hashoom.saman.core.Jalali
import ir.hashoom.saman.data.Task
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

private fun formatMoment(millis: Long): String {
    val time = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).toLocalDateTime()
    val clock = "%02d:%02d".format(java.util.Locale.US, time.hour, time.minute)
    return Jalali.format(time.toLocalDate().toEpochDay()) + "، " + Jalali.digits(clock)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DetailScreen(model: AppViewModel, data: Data, task: Task, onBack: () -> Unit) = key(task.id) {
    // Local text state keeps the cursor stable; every keystroke is also written to the database.
    var title by rememberSaveable { mutableStateOf(task.title) }
    var note by rememberSaveable { mutableStateOf(task.note) }
    var delegate by rememberSaveable { mutableStateOf(task.delegatedTo) }
    var step by rememberSaveable { mutableStateOf("") }
    var pickList by remember { mutableStateOf(false) }
    var pickPriority by remember { mutableStateOf(false) }
    var pickDue by remember { mutableStateOf(false) }
    var pickReminderDay by remember { mutableStateOf(false) }
    var reminderDay by rememberSaveable { mutableLongStateOf(Long.MIN_VALUE) }
    var confirmDelete by remember { mutableStateOf(false) }
    val today = LocalDate.now().toEpochDay()
    var pickRepeat by remember { mutableStateOf(false) }
    var pickGoal by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val attach = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) model.addAttachment(task.id, uri)
    }

    fun edit(change: (Task) -> Task) = model.edit(task.id, change)

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("جزئیات وظیفه") },
                navigationIcon = { IconButton(onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "بازگشت") } },
            )
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(task.completedAt != null, { model.setDone(task, it) })
                OutlinedTextField(
                    title,
                    { value -> title = value; if (value.isNotBlank()) edit { it.copy(title = value) } },
                    Modifier.fillMaxWidth(),
                    label = { Text("عنوان") },
                )
            }

            data.steps.filter { it.taskId == task.id }.forEach { item ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(item.done, { model.updateStep(item.copy(done = it)) })
                    Text(item.title, Modifier.weight(1f))
                    IconButton({ model.deleteStep(item) }) { Icon(Icons.Default.Close, "حذف زیرکار") }
                }
            }
            OutlinedTextField(
                step, { step = it },
                Modifier.fillMaxWidth(),
                label = { Text("افزودن زیرکار") },
                singleLine = true,
                trailingIcon = {
                    IconButton({ if (step.isNotBlank()) { model.addStep(task.id, step.trim()); step = "" } }) {
                        Icon(Icons.Default.Add, "افزودن")
                    }
                },
            )

            OutlinedButton({ pickPriority = true }, Modifier.fillMaxWidth()) {
                Dot(task.priority)
                Text("  اولویت: ${task.priority.title}")
            }
            OutlinedButton({ pickList = true }, Modifier.fillMaxWidth()) {
                Text("فهرست: ${data.lists.firstOrNull { it.id == task.listId }?.name ?: "بدون فهرست"}")
            }
            OutlinedButton(
                { edit { it.copy(myDay = if (it.myDay == today) null else today) } },
                Modifier.fillMaxWidth(),
            ) { Text(if (task.myDay == today) "حذف از امروز من" else "افزودن به امروز من") }

            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton({ pickDue = true }, Modifier.weight(1f)) {
                    Text("سررسید: ${task.dueDay?.let(Jalali::format) ?: "ندارد"}")
                }
                if (task.dueDay != null) {
                    IconButton({ edit { it.copy(dueDay = null) } }) { Icon(Icons.Default.Close, "حذف سررسید") }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton({ pickReminderDay = true }, Modifier.weight(1f)) {
                    Text("یادآور: ${task.reminderAt?.let(::formatMoment) ?: "ندارد"}")
                }
                if (task.reminderAt != null) {
                    IconButton({ edit { it.copy(reminderAt = null) } }) { Icon(Icons.Default.Close, "حذف یادآور") }
                }
            }

            OutlinedButton({ pickRepeat = true }, Modifier.fillMaxWidth()) { Text("تکرار: ${task.repeat.title}") }
            if (data.goals.isNotEmpty()) {
                OutlinedButton({ pickGoal = true }, Modifier.fillMaxWidth()) {
                    Text("هدف: ${data.goals.firstOrNull { it.id == task.goalId }?.title ?: "ندارد"}")
                }
            }

            data.attachments.filter { it.taskId == task.id }.forEach { item ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton({
                        val uri = FileProvider.getUriForFile(context, context.packageName + ".files", Files.of(context, item.uuid), item.name)
                        val open = Intent(Intent.ACTION_VIEW).setDataAndType(uri, item.mime).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        try {
                            context.startActivity(open)
                        } catch (e: ActivityNotFoundException) {
                            model.message = "برنامه‌ای برای باز کردن این فایل نیست"
                        }
                    }, Modifier.weight(1f)) { Text(item.name) }
                    IconButton({ model.deleteAttachment(item) }) { Icon(Icons.Default.Close, "حذف پیوست") }
                }
            }
            OutlinedButton({ attach.launch(arrayOf("*/*")) }, Modifier.fillMaxWidth()) { Text("افزودن عکس، فایل یا صوت") }
            if (task.sourceList.isNotEmpty()) Text("فهرست مبدأ: ${task.sourceList}")
            if (task.important) Text("در Microsoft To Do مهم علامت خورده بود")

            OutlinedTextField(
                delegate,
                { value -> delegate = value; edit { it.copy(delegatedTo = value) } },
                Modifier.fillMaxWidth(),
                label = { Text("واگذار شده به") },
                singleLine = true,
            )
            OutlinedTextField(
                note,
                { value -> note = value; edit { it.copy(note = value) } },
                Modifier.fillMaxWidth(),
                label = { Text("یادداشت و لینک‌ها") },
                minLines = 4,
            )

            Text("ایجاد: ${formatMoment(task.createdAt)}")
            task.completedAt?.let { Text("تکمیل: ${formatMoment(it)}") }

            Row {
                TextButton({
                    edit { it.copy(archivedAt = if (it.archivedAt == null) System.currentTimeMillis() else null) }
                    onBack()
                }) { Text(if (task.archivedAt == null) "بایگانی" else "بازیابی") }
                TextButton({ confirmDelete = true }) { Text("حذف وظیفه") }
            }
        }
    }

    if (pickRepeat) {
        PickDialog("تکرار", Repeat.entries, { it.title }, { pickRepeat = false }, { r -> edit { it.copy(repeat = r, repeatAnchor = 0) } })
    }
    if (pickGoal) {
        PickDialog("هدف", listOf<Goal?>(null) + data.goals, { it?.title ?: "ندارد" }, { pickGoal = false }, { g -> edit { it.copy(goalId = g?.id) } })
    }
    if (pickList) ListDialog(data.lists, { pickList = false }) { id -> edit { it.copy(listId = id) } }
    if (pickPriority) PriorityDialog({ pickPriority = false }) { p -> edit { it.copy(priority = p) } }
    if (pickDue) JalaliDatePicker(task.dueDay, { pickDue = false }) { day -> edit { it.copy(dueDay = day) } }
    if (pickReminderDay) {
        JalaliDatePicker(task.dueDay, { pickReminderDay = false }) { reminderDay = it }
    }
    if (reminderDay != Long.MIN_VALUE) {
        val time = rememberTimePickerState(initialHour = 9, initialMinute = 0, is24Hour = true)
        val moment = LocalDateTime.of(LocalDate.ofEpochDay(reminderDay), LocalTime.of(time.hour, time.minute))
            .atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val future = moment > System.currentTimeMillis()
        AlertDialog(
            onDismissRequest = { reminderDay = Long.MIN_VALUE },
            title = { Text(if (future) "ساعت یادآوری" else "این زمان گذشته است") },
            text = { TimePicker(time) },
            confirmButton = {
                TextButton(enabled = future, onClick = {
                    edit { it.copy(reminderAt = moment) }
                    reminderDay = Long.MIN_VALUE
                }) { Text("ثبت") }
            },
            dismissButton = { TextButton({ reminderDay = Long.MIN_VALUE }) { Text("انصراف") } },
        )
    }
    if (confirmDelete) {
        ConfirmDialog("این وظیفه برای همیشه حذف شود؟", { confirmDelete = false }) {
            model.delete(setOf(task.id))
            onBack()
        }
    }
}
