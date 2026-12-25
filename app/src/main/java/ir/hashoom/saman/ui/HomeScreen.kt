package ir.hashoom.saman.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import ir.hashoom.saman.core.Jalali
import ir.hashoom.saman.core.Priority
import ir.hashoom.saman.data.TaskList

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(model: AppViewModel, data: Data, onView: (View) -> Unit, onOpen: (Long) -> Unit, onPage: (Page) -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    var adding by rememberSaveable { mutableStateOf(false) }
    var editing by remember { mutableStateOf<TaskList?>(null) }
    var deleting by remember { mutableStateOf<TaskList?>(null) }

    fun open(view: View) = data.tasks.count { view.matches(it) && (view == View.Completed || it.completedAt == null) }

    Scaffold(topBar = { TopAppBar(title = { Text("سامان") }) }) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp)) {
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
            items(Priority.entries.chunked(2)) { pair ->
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    pair.forEach { priority ->
                        Card({ onView(View.ByPriority(priority)) }, Modifier.weight(1f)) {
                            Column(Modifier.padding(12.dp).heightIn(min = 64.dp)) {
                                Dot(priority)
                                Text(priority.title, Modifier.padding(top = 8.dp))
                                Text(
                                    Jalali.digits("${open(View.ByPriority(priority))}"),
                                    style = MaterialTheme.typography.headlineSmall,
                                )
                            }
                        }
                    }
                }
            }
            item {
                Column(Modifier.padding(top = 8.dp)) {
                    val inbox = data.tasks.count { it.inbox && it.archivedAt == null }
                    if (inbox > 0) Entry("واردشده - بررسی‌نشده", inbox, onClick = { onView(View.Inbox) })
                    Entry("گزارش‌ها", 0, onClick = { onPage(Page.REPORTS) })
                    Entry("اهداف", data.goals.size, onClick = { onPage(Page.GOALS) })
                    Entry("انتقال اطلاعات", 0, onClick = { onPage(Page.TRANSFER) })
                    Entry("⚙️  تنظیمات", 0, onClick = { onPage(Page.SETTINGS) })
                    Entry("امروز من", open(View.MyDay), onClick = { onView(View.MyDay) })
                    Entry("همه وظایف", open(View.All), onClick = { onView(View.All) })
                    Entry("تکمیل‌شده‌ها", open(View.Completed), onClick = { onView(View.Completed) })
                    Entry("واگذارشده‌ها", open(View.Delegated), onClick = { onView(View.Delegated) })
                    Entry("بایگانی", data.tasks.count { it.archivedAt != null }, onClick = { onView(View.Archived) })
                    HorizontalDivider(Modifier.padding(vertical = 8.dp))
                }
            }
            items(data.lists, key = { "list-${it.id}" }) { list ->
                var menu by remember { mutableStateOf(false) }
                Entry("${list.icon.ifEmpty { "📋" }}  ${list.name}", open(View.ByList(list.id)), color = list.color, onClick = { onView(View.ByList(list.id)) }) {
                    IconButton({ menu = true }) { Icon(Icons.Default.MoreVert, "گزینه‌های فهرست") }
                    DropdownMenu(menu, { menu = false }) {
                        DropdownMenuItem({ Text("ویرایش") }, { menu = false; editing = list })
                        DropdownMenuItem({ Text("حذف فهرست") }, { menu = false; deleting = list })
                    }
                }
            }
            item {
                TextButton({ adding = true }) {
                    Icon(Icons.Default.Add, null)
                    Text("فهرست جدید")
                }
            }
        }
    }

    if (adding) ListEditor(null, { adding = false }) { name, icon, color -> model.addList(name, icon, color) }
    editing?.let { list ->
        ListEditor(list, { editing = null }) { name, icon, color -> model.updateList(list.copy(name = name, icon = icon, color = color)) }
    }
    deleting?.let { list ->
        ConfirmDialog("فهرست «${list.name}» حذف شود؟ وظایف آن باقی می‌مانند.", { deleting = null }) { model.deleteList(list) }
    }
}

@Composable
private fun Entry(title: String, count: Int, onClick: () -> Unit, color: Long = 0, trailing: @Composable () -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).heightIn(min = 52.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, Modifier.weight(1f), color = if (color == 0L) Color.Unspecified else Color(color))
        if (count > 0) Text(Jalali.digits("$count"), color = MaterialTheme.colorScheme.onSurfaceVariant)
        trailing()
    }
}
