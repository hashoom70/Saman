package ir.hashoom.saman.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import android.net.Uri
import ir.hashoom.saman.data.Settings
import ir.hashoom.saman.data.SettingsStore
import ir.hashoom.saman.widget.Widgets
import java.io.File
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import ir.hashoom.saman.core.Jalali
import ir.hashoom.saman.core.Mapping
import ir.hashoom.saman.core.Transfer
import ir.hashoom.saman.data.Attachment
import ir.hashoom.saman.data.Batch
import ir.hashoom.saman.data.Change
import ir.hashoom.saman.data.ExportFormat
import ir.hashoom.saman.data.Goal
import ir.hashoom.saman.data.GoalLog
import ir.hashoom.saman.data.Preview
import ir.hashoom.saman.data.Stage
import ir.hashoom.saman.data.Transfers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import ir.hashoom.saman.data.Repository
import ir.hashoom.saman.data.Step
import ir.hashoom.saman.data.Task
import ir.hashoom.saman.data.TaskList
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class Data(
    val lists: List<TaskList> = emptyList(),
    val tasks: List<Task> = emptyList(),
    val steps: List<Step> = emptyList(),
    val changes: List<Change> = emptyList(),
    val batches: List<Batch> = emptyList(),
    val attachments: List<Attachment> = emptyList(),
    val goals: List<Goal> = emptyList(),
    val stages: List<Stage> = emptyList(),
    val logs: List<GoalLog> = emptyList(),
)

class AppViewModel(application: Application) : AndroidViewModel(application) {
    private val repo = Repository(application)

    private val transfers = Transfers(application)

    /** A short result or error to show the user. */
    var message by mutableStateOf<String?>(null)
    var preview by mutableStateOf<Preview?>(null)
    var busy by mutableStateOf(false)
        private set

    private val base = combine(repo.lists, repo.tasks, repo.steps, repo.changes, repo.batches) { lists, tasks, steps, changes, batches ->
        Data(lists, tasks, steps, changes, batches)
    }
    private val extra = combine(repo.attachments, repo.goals, repo.stages, repo.goalLogs) { attachments, goals, stages, logs ->
        Data(attachments = attachments, goals = goals, stages = stages, logs = logs)
    }
    val data = combine(base, extra) { a, b -> a.copy(attachments = b.attachments, goals = b.goals, stages = b.stages, logs = b.logs) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), Data())

    private fun run(block: suspend Repository.() -> Unit) {
        viewModelScope.launch {
            try {
                repo.block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                message = "انجام نشد: ${e.message}"
            }
        }
    }

    private fun transfer(block: suspend () -> Unit) {
        if (busy) return
        busy = true
        viewModelScope.launch {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                message = "انجام نشد: ${e.message}"
            } finally {
                busy = false
            }
        }
    }

    fun export(uri: Uri, format: ExportFormat, listId: Long? = null) = transfer {
        transfers.export(uri, format, listId)
        message = "خروجی ذخیره شد"
    }

    fun writeText(uri: Uri, text: String) = transfer {
        withContext(Dispatchers.IO) {
            requireNotNull(getApplication<Application>().contentResolver.openOutputStream(uri, "wt")).use { it.write(text.toByteArray()) }
        }
        message = "خروجی ذخیره شد"
    }

    fun readPreview(uri: Uri) = transfer { preview = transfers.preview(uri) }

    fun remap(mapping: Mapping) {
        val current = preview ?: return
        transfer { preview = transfers.remap(current, mapping) }
    }

    fun confirmImport() {
        val current = preview ?: return
        preview = null
        transfer { message = Jalali.digits("${transfers.import(current)} وظیفه اضافه شد") }
    }

    fun undoImport(id: Long): Unit = run { undoImport(id) }
    fun addAttachment(taskId: Long, uri: Uri): Unit = run { addAttachment(taskId, uri) }
    fun addRecording(taskId: Long, file: File, name: String): Unit = run { addRecording(taskId, file, name) }

    private val settingsStore = SettingsStore(application)
    val settings = settingsStore.flow.stateIn(viewModelScope, SharingStarted.Eagerly, Settings())
    fun updateSettings(change: (Settings) -> Settings) {
        viewModelScope.launch {
            settingsStore.update(change)
            Widgets.refresh(getApplication())
        }
    }

    fun deleteAttachment(item: Attachment): Unit = run { deleteAttachment(item) }
    fun addGoal(goal: Goal): Unit = run { addGoal(goal) }
    fun deleteGoal(goal: Goal): Unit = run { deleteGoal(goal) }
    fun addStage(stage: Stage): Unit = run { addStage(stage) }
    fun updateStage(stage: Stage): Unit = run { updateStage(stage) }
    fun deleteStage(stage: Stage): Unit = run { deleteStage(stage) }
    fun addLog(log: GoalLog): Unit = run { addLog(log) }
    fun deleteLog(log: GoalLog): Unit = run { deleteLog(log) }

    /** Assigns inbox tasks to the list suggested for them, or to a list named like their source. */
    fun sortInbox(ids: Set<Long>, fromSource: Boolean): Unit = run {
        var moved = 0
        val names = data.value.lists.filter { it.parentId == null }.map { it.name }
        data.value.tasks.filter { it.id in ids }.groupBy { task ->
            if (fromSource) task.sourceList.trim().ifEmpty { null }
            else Transfer.suggestList(task.title, task.note, task.sourceList, names)
        }.forEach { (name, tasks) ->
            if (name == null) return@forEach
            val listId = listId(name)
            edit(tasks.map { it.id }) { it.copy(listId = listId) }
            moved += tasks.size
        }
        message = Jalali.digits("$moved وظیفه در فهرست قرار گرفت؛ بقیه دست نخورد")
    }

    fun add(task: Task): Unit = run { add(task) }
    fun edit(id: Long, change: (Task) -> Task): Unit = run { edit(listOf(id), change) }
    fun editAll(ids: Set<Long>, change: (Task) -> Task): Unit = run { edit(ids, change) }
    fun delete(ids: Set<Long>): Unit = run { delete(ids) }
    fun setDone(task: Task, done: Boolean) =
        edit(task.id) { it.copy(completedAt = if (done) it.completedAt ?: System.currentTimeMillis() else null) }

    fun addList(name: String, icon: String, color: Long, parentId: Long? = null): Unit = run { addList(name, icon, color, parentId) }
    fun updateList(list: TaskList): Unit = run { updateList(list) }
    fun deleteList(list: TaskList): Unit = run { deleteList(list) }
    fun addStep(taskId: Long, title: String): Unit = run { addStep(taskId, title) }
    fun updateStep(step: Step): Unit = run { updateStep(step) }
    fun deleteStep(step: Step): Unit = run { deleteStep(step) }
}
