package ir.hashoom.saman.ui

import android.content.Intent
import android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS
import android.provider.Settings.EXTRA_APP_PACKAGE
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import ir.hashoom.saman.core.Jalali
import ir.hashoom.saman.data.Settings
import ir.hashoom.saman.data.ThemeMode

@Composable
private fun Toggle(title: String, value: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f))
        Switch(value, onChange)
    }
}

@Composable
fun SettingsScreen(model: AppViewModel, settings: Settings, onBack: () -> Unit) {
    val context = LocalContext.current
    PageFrame("تنظیمات", onBack) {
        Text("پوسته", style = MaterialTheme.typography.titleMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ThemeMode.entries.forEach { mode ->
                FilterChip(settings.theme == mode, { model.updateSettings { it.copy(theme = mode) } }, { Text(mode.title) })
            }
        }
        Text("رنگ برنامه", style = MaterialTheme.typography.titleMedium)
        ColorRow(settings.accent, palette) { color -> model.updateSettings { it.copy(accent = color) } }

        Text("وظایف", style = MaterialTheme.typography.titleMedium)
        Toggle("وظیفه جدید بالای فهرست", settings.addToTop) { v -> model.updateSettings { it.copy(addToTop = v) } }
        Toggle("نمایش تکمیل‌شده‌ها در فهرست‌ها", settings.showCompleted) { v -> model.updateSettings { it.copy(showCompleted = v) } }
        Toggle("پرسش پیش از حذف گروهی", settings.confirmDelete) { v -> model.updateSettings { it.copy(confirmDelete = v) } }

        Text("یادآور", style = MaterialTheme.typography.titleMedium)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(Jalali.digits("ساعت پیش‌فرض: ${settings.reminderHour}"), Modifier.weight(1f))
            TextButton({ model.updateSettings { it.copy(reminderHour = (it.reminderHour + 23) % 24) } }) { Text("−") }
            TextButton({ model.updateSettings { it.copy(reminderHour = (it.reminderHour + 1) % 24) } }) { Text("+") }
        }
        OutlinedButton(
            { context.startActivity(Intent(ACTION_APP_NOTIFICATION_SETTINGS).putExtra(EXTRA_APP_PACKAGE, context.packageName)) },
            Modifier.fillMaxWidth(),
        ) { Text("تنظیمات اعلان گوشی") }

        Text("ویجت وظایف", style = MaterialTheme.typography.titleMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("myday" to "امروز من", "all" to "همه", "p:IMPORTANT_URGENT" to "مهم و فوری").forEach { (code, title) ->
                FilterChip(settings.widgetView == code, { model.updateSettings { it.copy(widgetView = code) } }, { Text(title) })
            }
        }
        val version = context.packageManager.getPackageInfo(context.packageName, 0).versionName
        Text(Jalali.digits("سامان، نسخه $version"))
    }
}
