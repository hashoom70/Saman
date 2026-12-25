package ir.hashoom.saman.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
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
)

class AppViewModel(application: Application) : AndroidViewModel(application) {
    private val repo = Repository(application)

    val data = combine(repo.lists, repo.tasks, repo.steps, ::Data)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), Data())

    private fun run(block: suspend Repository.() -> Unit) {
        viewModelScope.launch { repo.block() }
    }

    fun add(task: Task): Unit = run { add(task) }
    fun edit(id: Long, change: (Task) -> Task): Unit = run { edit(listOf(id), change) }
    fun editAll(ids: Set<Long>, change: (Task) -> Task): Unit = run { edit(ids, change) }
    fun delete(ids: Set<Long>): Unit = run { delete(ids) }
    fun setDone(task: Task, done: Boolean) =
        edit(task.id) { it.copy(completedAt = if (done) it.completedAt ?: System.currentTimeMillis() else null) }

    fun addList(name: String): Unit = run { addList(name) }
    fun renameList(list: TaskList, name: String): Unit = run { renameList(list, name) }
    fun deleteList(list: TaskList): Unit = run { deleteList(list) }
    fun addStep(taskId: Long, title: String): Unit = run { addStep(taskId, title) }
    fun updateStep(step: Step): Unit = run { updateStep(step) }
    fun deleteStep(step: Step): Unit = run { deleteStep(step) }
}
