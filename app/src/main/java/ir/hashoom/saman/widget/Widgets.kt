package ir.hashoom.saman.widget

import android.app.Activity
import android.app.AlertDialog
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.RemoteViews
import android.widget.RemoteViewsService
import ir.hashoom.saman.EXTRA_ADD
import ir.hashoom.saman.EXTRA_TASK
import ir.hashoom.saman.EXTRA_VIEW
import ir.hashoom.saman.MainActivity
import ir.hashoom.saman.R
import ir.hashoom.saman.core.Jalali
import ir.hashoom.saman.core.Priority
import ir.hashoom.saman.data.AppDatabase
import ir.hashoom.saman.data.Repository
import ir.hashoom.saman.data.SettingsStore
import ir.hashoom.saman.data.Task
import ir.hashoom.saman.data.TaskList
import ir.hashoom.saman.ui.listLabel
import ir.hashoom.saman.ui.ordered
import ir.hashoom.saman.ui.View
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext

private const val EXTRA_COMPLETE = "complete"

private fun viewTitle(code: String, lists: List<TaskList>) = when (val view = View.decode(code)) {
    View.MyDay -> "امروز من"
    is View.ByPriority -> view.priority.title
    is View.ByList -> lists.firstOrNull { it.id == view.listId }?.let { listLabel(it, lists) } ?: "فهرست حذف‌شده"
    else -> "همه وظایف"
}

private fun choices(context: Context) = context.getSharedPreferences("widgets", Context.MODE_PRIVATE)

/** An intent to open the app. The data makes intents with different extras distinct. */
private fun open(context: Context, key: String, fill: Intent.() -> Unit): PendingIntent = PendingIntent.getActivity(
    context, 0,
    Intent(context, MainActivity::class.java)
        .setData(Uri.parse("saman://widget/$key"))
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        .apply(fill),
    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
)

object Widgets {
    fun refresh(context: Context) {
        val app = context.applicationContext
        CoroutineScope(Dispatchers.IO).launch { draw(app) }
    }

    suspend fun draw(context: Context) {
        val manager = AppWidgetManager.getInstance(context) ?: return
        fun ids(type: Class<*>) = manager.getAppWidgetIds(ComponentName(context, type))
        val fallback = SettingsStore(context).current().widgetView
        val lists = AppDatabase.get(context).dao().allLists()

        ids(TasksWidget::class.java).forEach { id ->
            val code = choices(context).getString("$id", null) ?: fallback
            val views = RemoteViews(context.packageName, R.layout.widget_tasks)
            views.setTextViewText(R.id.title, viewTitle(code, lists) + "  ▾")
            views.setOnClickPendingIntent(
                R.id.title,
                PendingIntent.getActivity(
                    context, id,
                    Intent(context, WidgetPickActivity::class.java)
                        .setData(Uri.parse("saman://pick/$id"))
                        .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                ),
            )
            views.setOnClickPendingIntent(R.id.add, open(context, "add$id") { putExtra(EXTRA_VIEW, code); putExtra(EXTRA_ADD, true) })
            val service = Intent(context, TasksWidgetService::class.java)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
                .setData(Uri.parse("saman://rows/$id"))
            @Suppress("DEPRECATION")
            views.setRemoteAdapter(R.id.rows, service)
            views.setEmptyView(R.id.rows, R.id.empty)
            // Mutable so that each row can fill in which task was tapped.
            views.setPendingIntentTemplate(
                R.id.rows,
                PendingIntent.getActivity(
                    context, 1, Intent(context, WidgetActionActivity::class.java),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE,
                ),
            )
            manager.updateAppWidget(id, views)
            @Suppress("DEPRECATION")
            manager.notifyAppWidgetViewDataChanged(id, R.id.rows)
        }

        val matrix = ids(MatrixWidget::class.java)
        if (matrix.isNotEmpty()) {
            val tasks = AppDatabase.get(context).dao().allTasks().filter { it.completedAt == null && it.archivedAt == null }
            val cells = listOf(R.id.q1, R.id.q2, R.id.q3, R.id.q4, R.id.q5)
            val views = RemoteViews(context.packageName, R.layout.widget_matrix)
            Priority.entries.zip(cells).forEach { (priority, cell) ->
                val count = tasks.count { it.priority == priority }
                views.setTextViewText(cell, Jalali.digits("$count\n${priority.title}"))
                views.setOnClickPendingIntent(cell, open(context, priority.name) { putExtra(EXTRA_VIEW, "p:${priority.name}") })
            }
            matrix.forEach { manager.updateAppWidget(it, views) }
        }

        ids(AddWidget::class.java).forEach { id ->
            val views = RemoteViews(context.packageName, R.layout.widget_add)
            views.setOnClickPendingIntent(R.id.add, open(context, "quick") { putExtra(EXTRA_VIEW, "all"); putExtra(EXTRA_ADD, true) })
            manager.updateAppWidget(id, views)
        }
    }
}

abstract class BaseWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                Widgets.draw(context.applicationContext)
            } finally {
                pending.finish()
            }
        }
    }
}

class TasksWidget : BaseWidget()
class MatrixWidget : BaseWidget()
class AddWidget : BaseWidget()

/** The list switcher opened from a widget's title. */
class WidgetPickActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, 0)
        CoroutineScope(Dispatchers.Main).launch {
            val lists = withContext(Dispatchers.IO) { AppDatabase.get(applicationContext).dao().allLists() }
            val codes = listOf("myday", "all") + ordered(lists).map { "l:${it.id}" } +
                Priority.entries.map { "p:${it.name}" }
            if (isFinishing || isDestroyed) return@launch
            AlertDialog.Builder(this@WidgetPickActivity, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle("نمایش در ویجت")
                .setItems(codes.map { viewTitle(it, lists) }.toTypedArray()) { _, index ->
                    choices(applicationContext).edit().putString("$id", codes[index]).apply()
                    Widgets.refresh(applicationContext)
                }
                .setOnDismissListener { finish() }
                .show()
        }
    }
}

/** Handles a tap on a widget row without showing a screen of its own. */
class WidgetActionActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val task = intent.getLongExtra(EXTRA_TASK, 0)
        if (intent.getBooleanExtra(EXTRA_COMPLETE, false)) {
            val repo = Repository(applicationContext)
            CoroutineScope(Dispatchers.IO).launch {
                repo.edit(listOf(task)) { it.copy(completedAt = it.completedAt ?: System.currentTimeMillis()) }
            }
        } else {
            startActivity(
                Intent(this, MainActivity::class.java)
                    .putExtra(EXTRA_TASK, task)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            )
        }
        finish()
    }
}

class TasksWidgetService : RemoteViewsService() {
    override fun onGetViewFactory(intent: Intent): RemoteViewsFactory =
        Factory(applicationContext, intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, 0))

    private class Factory(private val context: Context, private val widgetId: Int) : RemoteViewsFactory {
        private var tasks = emptyList<Task>()

        override fun onCreate() {}

        // Called on a background thread, where blocking is allowed.
        override fun onDataSetChanged() {
            tasks = runBlocking {
                val view = View.decode(
                    choices(context).getString("$widgetId", null) ?: SettingsStore(context).current().widgetView,
                )
                val dao = AppDatabase.get(context).dao()
                val lists = dao.allLists()
                dao.allTasks()
                    .filter { view.matches(it, lists) && it.completedAt == null }
                    .sortedWith(compareByDescending<Task> { it.important }.thenByDescending { it.createdAt })
                    .take(50)
            }
        }

        override fun getViewAt(position: Int): RemoteViews {
            val row = RemoteViews(context.packageName, R.layout.widget_row)
            val task = tasks.getOrNull(position) ?: return row
            row.setTextViewText(R.id.text, task.title)
            row.setTextColor(R.id.check, task.priority.color.toInt())
            row.setOnClickFillInIntent(R.id.check, Intent().putExtra(EXTRA_TASK, task.id).putExtra(EXTRA_COMPLETE, true))
            row.setOnClickFillInIntent(R.id.text, Intent().putExtra(EXTRA_TASK, task.id))
            return row
        }

        override fun getCount() = tasks.size
        override fun getItemId(position: Int) = tasks.getOrNull(position)?.id ?: 0
        override fun getViewTypeCount() = 1
        override fun getLoadingView(): RemoteViews? = null
        override fun hasStableIds() = true
        override fun onDestroy() {}
    }
}
