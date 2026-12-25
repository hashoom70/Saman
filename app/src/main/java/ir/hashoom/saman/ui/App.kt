package ir.hashoom.saman.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel

@Composable
fun App(model: AppViewModel = viewModel()) {
    val colors = if (isSystemInDarkTheme()) darkColorScheme(primary = Color(0xFF9FA8DA))
    else lightColorScheme(primary = Color(0xFF3F51B5))

    MaterialTheme(colorScheme = colors) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            val data by model.data.collectAsStateWithLifecycle()
            var view by rememberSaveable { mutableStateOf<String?>(null) }
            var taskId by rememberSaveable { mutableLongStateOf(0L) }
            val current = view
            var page by rememberSaveable { mutableStateOf<Page?>(null) }
            val task = data.tasks.firstOrNull { it.id == taskId }

            if (task != null) {
                BackHandler { taskId = 0 }
                DetailScreen(model, data, task, onBack = { taskId = 0 })
            } else if (current != null) {
                BackHandler { view = null }
                TaskScreen(model, data, View.decode(current), onBack = { view = null }, onOpen = { taskId = it })
            } else if (page != null) {
                BackHandler { page = null }
                val back = { page = null }
                when (page) {
                    Page.TRANSFER -> TransferScreen(model, data, back)
                    Page.REPORTS -> ReportScreen(model, data, back)
                    else -> GoalsScreen(model, data, back)
                }
            } else {
                HomeScreen(model, data, onView = { view = it.encode() }, onOpen = { taskId = it }, onPage = { page = it })
            }
            Messages(model)
        }
    }
}
