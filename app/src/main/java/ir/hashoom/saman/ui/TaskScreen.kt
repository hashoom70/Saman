package ir.hashoom.saman.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import ir.hashoom.saman.core.Jalali
import ir.hashoom.saman.core.Priority
import ir.hashoom.saman.data.Task
import java.time.LocalDate

private enum class Filter(val title: String) {
    ALL("همه"), NO_LIST("بدون فهرست"), NO_PRIORITY("بدون اولویت"), OVERDUE("عقب‌افتاده"), DUPLICATE("تکراری")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TaskScreen(model: AppViewModel, data: Data, view: View, onBack: () -> Unit, onOpen: (Long) -> Unit) {
    var selected by remember { mutableStateOf(emptySet<Long>()) }
    var filter by rememberSaveable { mutableStateOf(Filter.ALL) }
    var title by rememberSaveable { mutableStateOf("") }
    var search by rememberSaveable { mutableStateOf("") }
    var pickList by remember { mutableStateOf(false) }
    var pickPriority by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    val inView = data.tasks.filter(view::matches)
    val today = LocalDate.now().toEpochDay()
    val repeated = inView.groupBy { it.title.trim().lowercase() }.filterValues { it.size > 1 }.keys
    val tasks = inView.filter {
        val text = search.trim()
        (text.isEmpty() || it.title.contains(text, true) || it.note.contains(text, true) || it.sourceList.contains(text, true)) && when (filter) {
            Filter.ALL -> true
            Filter.NO_LIST -> it.listId == null
            Filter.NO_PRIORITY -> it.priority == Priority.UNPRIORITIZED
            Filter.OVERDUE -> it.completedAt == null && it.dueDay != null && it.dueDay < today
            Filter.DUPLICATE -> it.title.trim().lowercase() in repeated
        }
    }
    val (done, open) = tasks.partition { it.completedAt != null }
    val visible = selected intersect tasks.map { it.id }.toSet()
    val heading = when (view) {
        View.All -> "همه وظایف"
        View.MyDay -> "امروز من"
        View.Completed -> "تکمیل‌شده‌ها"
        View.Delegated -> "واگذارشده‌ها"
        View.Archived -> "بایگانی"
        View.Inbox -> "واردشده - بررسی‌نشده"
        is View.ByPriority -> view.priority.title
        is View.ByList -> data.lists.firstOrNull { it.id == view.listId }?.name ?: "فهرست"
    }
    val canAdd = view != View.Inbox && view != View.Completed && view != View.Archived && view != View.Delegated

    fun toggle(id: Long) { selected = if (id in selected) selected - id else selected + id }
    fun bulk(change: (Task) -> Task) { model.editAll(visible, change); selected = emptySet() }

    BackHandler(enabled = selected.isNotEmpty()) { selected = emptySet() }

    Scaffold(
        topBar = {
            Column {
                TopAppBar(
                    title = { Text(if (visible.isEmpty()) heading else Jalali.digits("${visible.size} انتخاب")) },
                    navigationIcon = {
                        IconButton({ if (selected.isEmpty()) onBack() else selected = emptySet() }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, "بازگشت")
                        }
                    },
                )
                Row(
                    Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (visible.isEmpty()) {
                        Filter.entries.forEach { FilterChip(filter == it, { filter = it }, { Text(it.title) }) }
                    } else {
                        TextButton({ selected = tasks.map { it.id }.toSet() }) { Text("انتخاب همه") }
                        TextButton({ pickList = true }) { Text("فهرست") }
                        TextButton({ pickPriority = true }) { Text("اولویت") }
                        if (view == View.Inbox) {
                            TextButton({ model.sortInbox(visible, false) }) { Text("پیشنهاد فهرست") }
                            TextButton({ model.sortInbox(visible, true) }) { Text("فهرست مبدأ") }
                            TextButton({ bulk { it.copy(inbox = false) } }) { Text("بررسی شد") }
                        }
                        TextButton({ bulk { it.copy(completedAt = it.completedAt ?: System.currentTimeMillis()) } }) { Text("تکمیل") }
                        if (view == View.Archived) {
                            TextButton({ bulk { it.copy(archivedAt = null) } }) { Text("بازیابی") }
                        } else {
                            TextButton({ bulk { it.copy(archivedAt = System.currentTimeMillis()) } }) { Text("بایگانی") }
                        }
                        TextButton({ confirmDelete = true }) { Text("حذف") }
                    }
                }
                OutlinedTextField(
                    search, { search = it },
                    Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                    placeholder = { Text("جست‌وجو در همین صفحه") },
                    singleLine = true,
                )
            }
        },
        bottomBar = {
            if (canAdd) {
                fun add() {
                    if (title.isBlank()) return
                    model.add(
                        Task(
                            title = title.trim(),
                            priority = (view as? View.ByPriority)?.priority ?: Priority.UNPRIORITIZED,
                            listId = (view as? View.ByList)?.listId,
                            myDay = if (view == View.MyDay) today else null,
                        ),
                    )
                    title = ""
                }
                OutlinedTextField(
                    title, { title = it },
                    Modifier.fillMaxWidth().navigationBarsPadding().imePadding().padding(8.dp),
                    placeholder = { Text("افزودن وظیفه") },
                    trailingIcon = { IconButton(::add) { Icon(Icons.Default.Add, "افزودن") } },
                    singleLine = true,
                    keyboardActions = androidx.compose.foundation.text.KeyboardActions(onDone = { add() }),
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                        imeAction = androidx.compose.ui.text.input.ImeAction.Done,
                    ),
                )
            }
        },
    ) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding).padding(horizontal = 8.dp)) {
            if (tasks.isEmpty()) item { Text("وظیفه‌ای نیست", Modifier.padding(16.dp)) }
            items(open + done, key = { it.id }) { task ->
                TaskRow(
                    model, data, task,
                    selected = task.id in visible,
                    onClick = { if (visible.isEmpty()) onOpen(task.id) else toggle(task.id) },
                    onLongClick = { toggle(task.id) },
                )
            }
        }
    }

    if (pickList) ListDialog(data.lists, { pickList = false }) { id -> bulk { it.copy(listId = id) } }
    if (pickPriority) PriorityDialog({ pickPriority = false }) { p -> bulk { it.copy(priority = p) } }
    if (confirmDelete) {
        ConfirmDialog(Jalali.digits("${visible.size} وظیفه برای همیشه حذف شود؟"), { confirmDelete = false }) {
            model.delete(visible)
            selected = emptySet()
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TaskRow(model: AppViewModel, data: Data, task: Task, selected: Boolean, onClick: () -> Unit, onLongClick: () -> Unit) {
    val done = task.completedAt != null
    val details = listOfNotNull(
        data.lists.firstOrNull { it.id == task.listId }?.name,
        task.dueDay?.let(Jalali::format),
        task.delegatedTo.takeIf { it.isNotBlank() }?.let { "واگذار به $it" },
    ).joinToString("  •  ")

    Card(
        Modifier.fillMaxWidth().padding(vertical = 2.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (selected) MaterialTheme.colorScheme.primaryContainer
            else MaterialTheme.colorScheme.surfaceContainerLow,
        ),
    ) {
        Row(
            Modifier.fillMaxWidth().combinedClickable(onClick = onClick, onLongClick = onLongClick).padding(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Checkbox(done, { model.setDone(task, it) })
            Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
                Text(task.title, textDecoration = if (done) TextDecoration.LineThrough else null)
                if (details.isNotEmpty()) {
                    Text(details, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Row(Modifier.padding(horizontal = 8.dp)) { Dot(task.priority) }
        }
    }
}
