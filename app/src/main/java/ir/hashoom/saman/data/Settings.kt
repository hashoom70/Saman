package ir.hashoom.saman.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

enum class ThemeMode(val title: String) { SYSTEM("مطابق گوشی"), LIGHT("روشن"), DARK("تیره") }

data class Settings(
    val theme: ThemeMode = ThemeMode.SYSTEM,
    val accent: Long = 0xFF3F51B5,
    val showCompleted: Boolean = true,
    val addToTop: Boolean = true,
    val confirmDelete: Boolean = true,
    val reminderHour: Int = 9,
    /** A View code: which tasks the list widget shows. */
    val widgetView: String = "myday",
    /** Keys of home entries and add-bar buttons the user turned off. */
    val hidden: Set<String> = emptySet(),
)

private val Context.store by preferencesDataStore("settings")

class SettingsStore(context: Context) {
    private val app = context.applicationContext
    private val theme = stringPreferencesKey("theme")
    private val accent = longPreferencesKey("accent")
    private val showCompleted = booleanPreferencesKey("showCompleted")
    private val addToTop = booleanPreferencesKey("addToTop")
    private val confirmDelete = booleanPreferencesKey("confirmDelete")
    private val reminderHour = intPreferencesKey("reminderHour")
    private val widgetView = stringPreferencesKey("widgetView")
    private val hidden = stringSetPreferencesKey("hidden")

    val flow = app.store.data.map { p ->
        val d = Settings()
        Settings(
            theme = ThemeMode.entries.firstOrNull { it.name == p[theme] } ?: d.theme,
            accent = p[accent] ?: d.accent,
            showCompleted = p[showCompleted] ?: d.showCompleted,
            addToTop = p[addToTop] ?: d.addToTop,
            confirmDelete = p[confirmDelete] ?: d.confirmDelete,
            reminderHour = p[reminderHour] ?: d.reminderHour,
            widgetView = p[widgetView] ?: d.widgetView,
            hidden = p[hidden] ?: d.hidden,
        )
    }

    suspend fun current(): Settings = flow.first()

    suspend fun update(change: (Settings) -> Settings) {
        val new = change(current())
        app.store.edit { p ->
            p[theme] = new.theme.name
            p[accent] = new.accent
            p[showCompleted] = new.showCompleted
            p[addToTop] = new.addToTop
            p[confirmDelete] = new.confirmDelete
            p[reminderHour] = new.reminderHour
            p[widgetView] = new.widgetView
            p[hidden] = new.hidden
        }
    }
}
