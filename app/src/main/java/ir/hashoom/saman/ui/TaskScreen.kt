package ir.hashoom.saman.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import ir.hashoom.saman.core.Jalali
import ir.hashoom.saman.core.Priority
import ir.hashoom.saman.core.Repeat
import ir.hashoom.saman.data.Settings
import ir.hashoom.saman.data.Task
import java.time.LocalDate

private enum class Filter(val title: String) {
    ALL("همه"), NO_LIST("بدون فهرست"), NO_PRIORITY("بدون اولویت"), OVERDUE("عقب‌افتاده"), DUPLICATE("تکراری")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TaskScreen(
    model: AppViewModel,
    data: Data,
    settings: Settings,
    view: View,
    focusAdd: Boolean,
    onBack: () -> Unit,
    onOpen: (Long) -> Unit,
    onView: (View) -> Unit,
) {
    var selected by remember { mutableStateOf(emptySet<Long>()) }
    var filter by rememberSaveable { mutableStateOf(Filter.ALL) }
    var search by rememberSaveable { mutableStateOf("") }
    var searching by rememberSaveable { mutableStateOf(false) }
    var showDone by rememberSaveable { mutableStateOf(settings.showCompleted) }
    var pickList by remember { mutableStateOf(false) }
    var pickPriority by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    var sorting by remember { mutableStateOf(false) }
    var editList by remember { mutableStateOf(false) }
    var addGroup by rememberSaveable { mutableStateOf(false) }
    var removeList by remember { mutableStateOf(false) }
    var removeDone by remember { mutableStateOf(false) }
    var viewSort by rememberSaveable { mutableStateOf("") }
    var folded by rememberSaveable { mutableStateOf(listOf<Long>()) }
    val context = LocalContext.current

    val inView = data.tasks.filter { view.matches(it, data.lists) }
    val today = LocalDate.now().toEpochDay()
    val repeated = inView.groupBy { it.title.trim().lowercase() }.filterValues { it.size > 1 }.keys
    val matching = inView.filter {
        val text = search.trim()
        (text.isEmpty() || it.title.contains(text, true) || it.note.contains(text, true) || it.sourceList.contains(text, true)) && when (filter) {
            Filter.ALL -> true
            Filter.NO_LIST -> it.listId == null
            Filter.NO_PRIORITY -> it.priority == Priority.UNPRIORITIZED
            Filter.OVERDUE -> it.completedAt == null && it.dueDay != null && it.dueDay < today
            Filter.DUPLICATE -> it.title.trim().lowercase() in repeated
        }
    }
    val list = (view as? View.ByList)?.let { v -> data.lists.firstOrNull { it.id == v.listId } }
    val groups = list?.let { parent -> data.lists.filter { it.parentId == parent.id } }.orEmpty()
    val sort = list?.sort ?: viewSort
    val base = if (settings.addToTop) matching else matching.reversed()
    // Sorting is stable, so ties keep the order by creation.
    val tasks = when (sort) {
        "star" -> base.sortedByDescending { it.important }
        "due" -> base.sortedBy { it.dueDay ?: Long.MAX_VALUE }
        "alpha" -> base.sortedBy { it.title }
        "priority" -> base.sortedBy { it.priority.ordinal }
        "myday" -> base.sortedByDescending { it.myDay == today }
        else -> base
    }.sortedByDescending { it.important }
    var moving by rememberSaveable { mutableStateOf(false) }
    val (done, open) = tasks.partition { it.completedAt != null }
    val doneShown = showDone || view == View.Completed
    val shown = if (doneShown) tasks else open
    // Bulk actions only touch tasks that are on screen.
    val visible = selected intersect shown.map { it.id }.toSet()
    val heading = when (view) {
        View.All -> "همه وظایف"
        View.MyDay -> "امروز من"
        View.Completed -> "تکمیل‌شده‌ها"
        View.Archived -> "بایگانی"
        View.Inbox -> "واردشده - بررسی‌نشده"
        is View.ByPriority -> view.priority.title
        is View.ByList -> list?.let { listLabel(it, data.lists) } ?: "فهرست"
    }
    val tint = when {
        list != null && list.color != 0L -> Color(list.color)
        view is View.ByPriority -> Color(view.priority.color)
        else -> MaterialTheme.colorScheme.primary
    }
    val canAdd = view != View.Inbox && view != View.Completed && view != View.Archived

    fun toggle(id: Long) { selected = if (id in selected) selected - id else selected + id }
    fun bulk(change: (Task) -> Task) { model.editAll(visible, change); selected = emptySet() }
    fun delete() { model.delete(visible); selected = emptySet() }

    BackHandler(enabled = selected.isNotEmpty() || moving) { selected = emptySet(); moving = false }

    Scaffold(
        topBar = {
            Column {
                TopAppBar(
                    title = { Text(if (visible.isEmpty()) { if (moving) "وظیفه‌ها را انتخاب کنید" else heading } else Jalali.digits("${visible.size} انتخاب"), color = tint) },
                    navigationIcon = {
                        IconButton({ if (selected.isEmpty() && !moving) onBack() else { selected = emptySet(); moving = false } }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, "بازگشت")
                        }
                    },
                    actions = {
                        IconButton({ searching = !searching; search = ""; filter = Filter.ALL }) {
                            Icon(Icons.Default.Search, "جست‌وجو و فیلتر")
                        }
                        IconButton({ menu = true }) { Icon(Icons.Default.MoreVert, "گزینه‌ها") }
                        DropdownMenu(menu, { menu = false }) {
                            @Composable
                            fun entry(title: String, action: () -> Unit) =
                                DropdownMenuItem({ Text(title) }, { menu = false; action() })
                            if (list != null) entry("✏️ تغییر نام، آیکون و رنگ") { editList = true }
                            if (list != null && list.parentId == null) entry("📁 افزودن زیرگروه") { addGroup = true }
                            entry("↕️ مرتب‌سازی بر اساس") { sorting = true }
                            entry("📂 انتقال وظیفه‌ها") { moving = true }
                            entry("☑️ انتخاب همه") { selected = shown.map { it.id }.toSet() }
                            entry(if (showDone) "🙈 پنهان کردن تکمیل‌شده‌ها" else "👁 نمایش تکمیل‌شده‌ها") { showDone = !showDone }
                            entry("📤 ارسال رونوشت") { shareText(context, heading, open) }
                            entry("🖨 چاپ") { printTasks(context, heading, tasks) }
                            if (done.isNotEmpty() && view != View.Archived) {
                                entry("🗄 بایگانی تکمیل‌شده‌ها") {
                                    model.editAll(done.map { it.id }.toSet()) { it.copy(archivedAt = System.currentTimeMillis()) }
                                }
                                entry("🧹 حذف تکمیل‌شده‌ها") { removeDone = true }
                            }
                            if (list != null) entry("🗑 حذف فهرست") { removeList = true }
                        }
                    },
                )
                if (visible.isNotEmpty()) {
                    Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp)) {
                        TextButton({ selected = shown.map { it.id }.toSet() }) { Text("انتخاب همه") }
                        TextButton({ pickList = true }) { Text("📂 انتقال") }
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
                        TextButton({ if (settings.confirmDelete) confirmDelete = true else delete() }) { Text("حذف") }
                    }
                }
                if (searching) {
                    Row(
                        Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Filter.entries.forEach { FilterChip(filter == it, { filter = it }, { Text(it.title) }) }
                    }
                    OutlinedTextField(
                        search, { search = it },
                        Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                        placeholder = { Text("جست‌وجو در همین صفحه") },
                        singleLine = true,
                    )
                }
            }
        },
        bottomBar = { if (canAdd) QuickAdd(model, data, settings, view, focusAdd) },
    ) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding).padding(horizontal = 8.dp)) {
            if (tasks.isEmpty()) item { Text("وظیفه‌ای نیست", Modifier.padding(16.dp)) }
            val row: @Composable (Task) -> Unit = { task ->
                TaskRow(
                    model, data, task,
                    selected = task.id in visible,
                    onClick = { if (visible.isEmpty() && !moving) onOpen(task.id) else toggle(task.id) },
                    onLongClick = { toggle(task.id) },
                )
            }
            val groupIds = groups.map { it.id }.toSet()
            items(open.filter { it.listId !in groupIds }, key = { it.id }) { row(it) }
            groups.forEach { group ->
                val own = open.filter { it.listId == group.id }
                item(key = "group-${group.id}") {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        TextButton({ folded = if (group.id in folded) folded - group.id else folded + group.id }) {
                            Text(if (group.id in folded) "◂" else "▾")
                        }
                        Text(
                            Jalali.digits("📁 ${group.name}  (${own.size})"),
                            Modifier.weight(1f).clickable { onView(View.ByList(group.id)) }.padding(vertical = 12.dp),
                            style = MaterialTheme.typography.titleSmall,
                        )
                    }
                }
                if (group.id !in folded) items(own, key = { it.id }) { row(it) }
            }
            if (done.isNotEmpty() && view != View.Completed) {
                item(key = "done-header") {
                    TextButton({ showDone = !showDone }) {
                        Text(Jalali.digits("${if (showDone) "▾" else "◂"} تکمیل‌شده ${done.size}"))
                    }
                }
            }
            if (doneShown) items(done, key = { it.id }) { row(it) }
        }
    }

    if (sorting) {
        val options = listOf(
            "" to "تاریخ ایجاد", "star" to "ستاره‌دارها", "due" to "سررسید", "alpha" to "الفبا",
            "priority" to "اولویت", "myday" to "امروز من",
        )
        PickDialog("مرتب‌سازی بر اساس", options, { (if (it.first == sort) "✓ " else "") + it.second }, { sorting = false }, {
            if (list != null) model.updateList(list.copy(sort = it.first)) else viewSort = it.first
        })
    }
    if (editList && list != null) {
        ListEditor(list, { editList = false }) { name, icon, color -> model.updateList(list.copy(name = name, icon = icon, color = color)) }
    }
    if (addGroup && list != null) {
        NameDialog("زیرگروه جدید در ${list.name}", "", { addGroup = false }) { model.addList(it, "📁", list.color, list.id) }
    }
    if (removeList && list != null) {
        val text = if (list.parentId == null) "فهرست «${list.name}» و زیرگروه‌هایش حذف شود؟ وظایف باقی می‌مانند."
        else "زیرگروه «${list.name}» حذف شود؟ وظایف به فهرست اصلی می‌روند."
        ConfirmDialog(text, { removeList = false }) { model.deleteList(list); onBack() }
    }
    if (removeDone) {
        ConfirmDialog(Jalali.digits("${done.size} وظیفه تکمیل‌شده برای همیشه حذف شود؟"), { removeDone = false }) {
            model.delete(done.map { it.id }.toSet())
        }
    }
    if (pickList) ListDialog(data.lists, { pickList = false }) { id -> bulk { it.copy(listId = id) }; moving = false }
    if (pickPriority) PriorityDialog({ pickPriority = false }) { p -> bulk { it.copy(priority = p) } }
    if (confirmDelete) {
        ConfirmDialog(Jalali.digits("${visible.size} وظیفه برای همیشه حذف شود؟"), { confirmDelete = false }) { delete() }
    }
}

@Composable
private fun SmallChip(text: String, active: Boolean, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(8.dp),
        color = if (active) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
    ) {
        Text(text, Modifier.padding(horizontal = 8.dp, vertical = 5.dp), style = MaterialTheme.typography.labelMedium)
    }
}

/** A compact add box with its options in a row under it. */
@Composable
private fun QuickAdd(model: AppViewModel, data: Data, settings: Settings, view: View, focus: Boolean) {
    var title by rememberSaveable { mutableStateOf("") }
    var due by rememberSaveable { mutableStateOf<Long?>(null) }
    var reminder by rememberSaveable { mutableStateOf<Long?>(null) }
    var repeat by rememberSaveable { mutableStateOf(Repeat.NONE) }
    var listId by rememberSaveable { mutableStateOf((view as? View.ByList)?.listId) }
    var priority by rememberSaveable { mutableStateOf((view as? View.ByPriority)?.priority ?: Priority.UNPRIORITIZED) }
    var myDay by rememberSaveable { mutableStateOf(view == View.MyDay) }
    var star by rememberSaveable { mutableStateOf(false) }
    var focused by remember { mutableStateOf(false) }
    var dialog by remember { mutableStateOf("") }
    var reminderDay by rememberSaveable { mutableStateOf<Long?>(null) }
    val requester = remember { FocusRequester() }
    val today = LocalDate.now().toEpochDay()

    LaunchedEffect(focus) { if (focus) requester.requestFocus() }

    fun add() {
        if (title.isBlank()) return
        model.add(
            Task(
                title = title.trim(), priority = priority, listId = listId,
                // A repeating task needs a day to repeat from.
                dueDay = due ?: if (repeat != Repeat.NONE) today else null,
                reminderAt = reminder, repeat = repeat, myDay = if (myDay) today else null, important = star,
            ),
        )
        title = ""; due = null; reminder = null; repeat = Repeat.NONE; star = false
    }

    fun shown(key: String) = "chip:$key" !in settings.hidden

    Surface(tonalElevation = 3.dp) {
        Column(Modifier.navigationBarsPadding().imePadding().padding(horizontal = 8.dp, vertical = 4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (shown("circle")) {
                    Box(Modifier.padding(horizontal = 6.dp).size(20.dp).border(2.dp, MaterialTheme.colorScheme.outline, CircleShape))
                }
                BasicTextField(
                    title, { title = it },
                    Modifier.weight(1f).padding(horizontal = 6.dp, vertical = 10.dp)
                        .focusRequester(requester).onFocusChanged { focused = it.isFocused },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    keyboardActions = KeyboardActions(onDone = { add() }),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    decorationBox = { field ->
                        if (title.isEmpty()) Text("افزودن وظیفه", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        field()
                    },
                )
                Box(
                    Modifier.size(36.dp).background(Gold, CircleShape).clickable(onClick = ::add),
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Default.Check, "افزودن", Modifier.size(20.dp), tint = Color.White) }
            }
            if (focused || title.isNotEmpty()) {
                Row(
                    Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (shown("list")) {
                        val name = data.lists.firstOrNull { it.id == listId }?.let { listLabel(it, data.lists) }
                        SmallChip(name ?: "📋 فهرست", name != null) { dialog = "list" }
                    }
                    if (shown("priority")) {
                        SmallChip(
                            if (priority == Priority.UNPRIORITIZED) "⚑ اولویت" else priority.title,
                            priority != Priority.UNPRIORITIZED,
                        ) { dialog = "priority" }
                    }
                    if (shown("remind")) SmallChip("⏰ " + (reminder?.let(::formatMoment) ?: "یادآور"), reminder != null) { dialog = "remind" }
                    if (shown("repeat")) SmallChip("🔁 " + if (repeat == Repeat.NONE) "تکرار" else repeat.title, repeat != Repeat.NONE) { dialog = "repeat" }
                    if (shown("due")) SmallChip("📅 " + (due?.let(Jalali::format) ?: "سررسید"), due != null) { dialog = "due" }
                    if (shown("myday")) SmallChip("☀️ امروز من", myDay) { myDay = !myDay }
                    if (shown("star")) SmallChip(if (star) "★ ستاره" else "☆ ستاره", star) { star = !star }
                }
            }
        }
    }

    when (dialog) {
        "due" -> JalaliDatePicker(due, { dialog = "" }) { due = it }
        "remind" -> JalaliDatePicker(due, { if (dialog == "remind") dialog = "" }) { reminderDay = it }
        "repeat" -> PickDialog("تکرار", Repeat.entries, { it.title }, { dialog = "" }, { repeat = it })
        "priority" -> PriorityDialog({ dialog = "" }) { priority = it }
        "list" -> ListDialog(data.lists, { dialog = "" }) { listId = it }
    }
    reminderDay?.let { day -> ReminderTimeDialog(day, settings.reminderHour, { reminderDay = null }) { reminder = it } }
}

@Composable
private fun CircleCheck(checked: Boolean, color: Color, onChange: (Boolean) -> Unit) {
    Box(Modifier.size(44.dp).clickable { onChange(!checked) }, contentAlignment = Alignment.Center) {
        Box(
            Modifier.size(22.dp).background(if (checked) color else Color.Transparent, CircleShape).border(2.dp, color, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            if (checked) Icon(Icons.Default.Check, "تکمیل‌شده", Modifier.size(16.dp), tint = Color.White)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TaskRow(model: AppViewModel, data: Data, task: Task, selected: Boolean, onClick: () -> Unit, onLongClick: () -> Unit) {
    val done = task.completedAt != null
    val today = LocalDate.now().toEpochDay()
    val steps = data.steps.filter { it.taskId == task.id }
    val details = listOfNotNull(
        data.lists.firstOrNull { it.id == task.listId }?.let { listLabel(it, data.lists) },
        if (task.myDay == today) "☀️ امروز من" else null,
        if (steps.isEmpty()) null else Jalali.digits("${steps.count { it.done }} از ${steps.size}"),
        if (task.reminderAt != null) "⏰" else null,
        if (task.repeat != Repeat.NONE) "🔁" else null,
        if (task.note.isNotBlank()) "📝" else null,
        if (data.attachments.any { it.taskId == task.id }) "📎" else null,
    ).joinToString("  •  ")
    val overdue = !done && task.dueDay != null && task.dueDay < today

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
            CircleCheck(done, Color(task.priority.color)) { model.setDone(task, it) }
            Column(Modifier.weight(1f).padding(vertical = 8.dp, horizontal = 4.dp)) {
                Text(task.title, textDecoration = if (done) TextDecoration.LineThrough else null)
                if (details.isNotEmpty()) {
                    Text(details, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                task.dueDay?.let {
                    Text(
                        "📅 " + Jalali.format(it),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (overdue) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Text(
                if (task.important) "★" else "☆",
                Modifier.clickable { model.edit(task.id) { it.copy(important = !it.important) } }.padding(10.dp),
                color = if (task.important) Gold else MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.titleLarge,
            )
        }
    }
}
