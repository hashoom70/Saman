package ir.hashoom.saman.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import ir.hashoom.saman.core.Jalali
import ir.hashoom.saman.core.Priority
import ir.hashoom.saman.data.Settings

private val shortTitles = mapOf(
    Priority.IMPORTANT_URGENT to "مهم فوری",
    Priority.IMPORTANT_NOT_URGENT to "مهم غیرفوری",
    Priority.NOT_IMPORTANT_URGENT to "غیرمهم فوری",
    Priority.NOT_IMPORTANT_NOT_URGENT to "غیرمهم غیرفوری",
    Priority.UNPRIORITIZED to "بدون اولویت",
)

@Composable
fun HomeScreen(
    model: AppViewModel,
    data: Data,
    settings: Settings,
    onView: (View) -> Unit,
    onOpen: (Long) -> Unit,
    onPage: (Page) -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    var searching by rememberSaveable { mutableStateOf(false) }
    var adding by rememberSaveable { mutableStateOf(false) }
    var expanded by rememberSaveable { mutableStateOf(listOf<Long>()) }

    fun open(view: View) =
        data.tasks.count { view.matches(it, data.lists) && (view == View.Completed || it.completedAt == null) }
    fun shown(key: String) = "home:$key" !in settings.hidden

    Scaffold(
        topBar = {
            Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 16.dp, vertical = 4.dp)) {
                Text("سامان", Modifier.weight(1f).padding(top = 12.dp), style = MaterialTheme.typography.headlineSmall)
                @Composable
                fun action(icon: String, label: String, onClick: () -> Unit) {
                    Column(
                        Modifier.clickable(onClick = onClick).padding(horizontal = 7.dp, vertical = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(icon, style = MaterialTheme.typography.titleLarge)
                        Text(label, style = MaterialTheme.typography.labelSmall)
                    }
                }
                action("🔍", "جست‌وجو") { searching = !searching; query = "" }
                action("📊", "گزارش") { onPage(Page.REPORTS) }
                if (shown("goals")) action("🎯", "اهداف") { onPage(Page.GOALS) }
                action("⚙️", "تنظیمات") { onPage(Page.SETTINGS) }
            }
        },
        bottomBar = {
            if (shown("matrix")) {
                Row(
                    Modifier.fillMaxWidth().navigationBarsPadding().padding(6.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Priority.entries.forEach { priority ->
                        Card({ onView(View.ByPriority(priority)) }, Modifier.weight(1f)) {
                            Column(Modifier.fillMaxWidth().padding(4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                Dot(priority)
                                Text(
                                    shortTitles.getValue(priority),
                                    style = MaterialTheme.typography.labelSmall,
                                    textAlign = TextAlign.Center, minLines = 2, maxLines = 2,
                                )
                                Text(Jalali.digits("${open(View.ByPriority(priority))}"))
                            }
                        }
                    }
                }
            }
        },
    ) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp)) {
            if (searching) {
                item {
                    OutlinedTextField(
                        query, { query = it },
                        Modifier.fillMaxWidth(),
                        placeholder = { Text("جست‌وجو در وظایف") },
                        singleLine = true,
                    )
                }
                if (query.isNotBlank()) {
                    val found = data.tasks.filter {
                        it.title.contains(query.trim(), true) || it.note.contains(query.trim(), true)
                    }
                    if (found.isEmpty()) item { Text("چیزی پیدا نشد", Modifier.padding(16.dp)) }
                    items(found, key = { it.id }) { task ->
                        TaskRow(model, data, task, selected = false, onClick = { onOpen(task.id) }, onLongClick = {})
                    }
                    return@LazyColumn
                }
            }
            ordered(data.lists).forEach { list ->
                val parent = list.parentId
                if (parent == null || parent in expanded) {
                    item(key = "list-${list.id}") {
                        val children = data.lists.any { it.parentId == list.id }
                        val icon = list.icon.ifEmpty { "📋" }
                        Entry(
                            "$icon  ${list.name}", open(View.ByList(list.id)),
                            color = list.color, indent = parent != null,
                            onClick = { onView(View.ByList(list.id)) },
                        ) {
                            if (children) {
                                TextButton({
                                    expanded = if (list.id in expanded) expanded - list.id else expanded + list.id
                                }) { Text(if (list.id in expanded) "▾" else "◂") }
                            }
                        }
                    }
                }
            }
            item {
                TextButton({ adding = true }) {
                    Icon(Icons.Default.Add, null, Modifier.size(20.dp))
                    Text("فهرست جدید")
                }
                HorizontalDivider(Modifier.padding(vertical = 4.dp))
            }
            item {
                Column {
                    val inbox = data.tasks.count { it.inbox && it.archivedAt == null }
                    if (inbox > 0) Entry("📥  واردشده - بررسی‌نشده", inbox, onClick = { onView(View.Inbox) })
                    if (shown("myday")) Entry("☀️  امروز من", open(View.MyDay), onClick = { onView(View.MyDay) })
                    if (shown("all")) Entry("🗂  همه وظایف", open(View.All), onClick = { onView(View.All) })
                    if (shown("done")) Entry("✅  تکمیل‌شده‌ها", open(View.Completed), onClick = { onView(View.Completed) })
                    if (shown("archived")) {
                        Entry("🗄  بایگانی", data.tasks.count { it.archivedAt != null }, onClick = { onView(View.Archived) })
                    }
                }
            }
        }
    }

    if (adding) ListEditor(null, { adding = false }) { name, icon, color -> model.addList(name, icon, color) }
}

@Composable
private fun Entry(
    title: String,
    count: Int,
    onClick: () -> Unit,
    color: Long = 0,
    indent: Boolean = false,
    trailing: @Composable () -> Unit = {},
) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(start = if (indent) 28.dp else 0.dp).heightIn(min = 46.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, Modifier.weight(1f), color = if (color == 0L) Color.Unspecified else Color(color))
        if (count > 0) Text(Jalali.digits("$count"), color = MaterialTheme.colorScheme.onSurfaceVariant)
        trailing()
    }
}
