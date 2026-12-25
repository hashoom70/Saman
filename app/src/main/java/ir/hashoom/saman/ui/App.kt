package ir.hashoom.saman.ui

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import ir.hashoom.saman.LaunchRequest
import ir.hashoom.saman.data.ThemeMode
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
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
fun App(request: LaunchRequest?, onHandled: () -> Unit, model: AppViewModel = viewModel()) {
    val settings by model.settings.collectAsStateWithLifecycle()
    val dark = when (settings.theme) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val accent = Color(settings.accent)
    val colors = if (dark) darkColorScheme(primary = lerp(accent, Color.White, 0.45f))
    else lightColorScheme(primary = accent)
    val view_ = LocalView.current
    SideEffect {
        val window = (view_.context as? Activity)?.window ?: return@SideEffect
        WindowCompat.getInsetsController(window, view_).apply {
            isAppearanceLightStatusBars = !dark
            isAppearanceLightNavigationBars = !dark
        }
    }

    MaterialTheme(colorScheme = colors) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            val data by model.data.collectAsStateWithLifecycle()
            var view by rememberSaveable { mutableStateOf<String?>(null) }
            var taskId by rememberSaveable { mutableLongStateOf(0L) }
            var page by rememberSaveable { mutableStateOf<Page?>(null) }
            var focusAdd by rememberSaveable { mutableStateOf(false) }
            LaunchedEffect(request) {
                if (request != null) {
                    page = null
                    taskId = request.taskId
                    view = request.view
                    focusAdd = request.addTask
                    onHandled()
                }
            }
            val current = view
            val task = data.tasks.firstOrNull { it.id == taskId }

            if (model.preview != null) {
                BackHandler { model.preview = null }
                ImportScreen(model)
            } else if (task != null) {
                BackHandler { taskId = 0 }
                DetailScreen(model, data, task, settings.reminderHour, onBack = { taskId = 0 })
            } else if (current != null) {
                BackHandler { view = null }
                key(current) { TaskScreen(model, data, settings, View.decode(current), focusAdd, onBack = { view = null; focusAdd = false }, onOpen = { taskId = it }, onView = { view = it.encode() }) }
            } else if (page != null) {
                BackHandler { page = null }
                val back = { page = null }
                when (page) {
                    Page.TRANSFER -> TransferScreen(model, data, back)
                    Page.REPORTS -> ReportScreen(model, data, back)
                    Page.SETTINGS -> SettingsScreen(model, settings, back, onTransfer = { page = Page.TRANSFER })
                    else -> GoalsScreen(model, data, back)
                }
            } else {
                HomeScreen(model, data, settings, onView = { view = it.encode() }, onOpen = { taskId = it }, onPage = { page = it })
            }
            Messages(model)
        }
    }
}
