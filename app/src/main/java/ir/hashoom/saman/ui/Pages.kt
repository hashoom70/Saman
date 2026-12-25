package ir.hashoom.saman.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import ir.hashoom.saman.core.Jalali

enum class Page { TRANSFER, REPORTS, GOALS, SETTINGS }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PageFrame(title: String, onBack: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(title) },
                navigationIcon = { IconButton(onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "بازگشت") } },
            )
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            content = content,
        )
    }
}

/** Import preview and result messages, shown above any screen. */
@Composable
fun Messages(model: AppViewModel) {
    model.preview?.let { p ->
        AlertDialog(
            onDismissRequest = { model.preview = null },
            title = { Text(if (p.backup != null) "بازیابی پشتیبان" else "پیش‌نمایش ورود") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Text(p.fileName)
                    Text(Jalali.digits("وظایف: ${p.total}\nفهرست‌ها: ${p.lists}\nتکمیل‌شده: ${p.completed}\nتکراری (وارد نمی‌شود): ${p.duplicates}\nخطا: ${p.parsed.errors.size}"))
                    p.parsed.errors.take(20).forEach { Text(Jalali.digits(it)) }
                }
            },
            confirmButton = {
                TextButton(enabled = p.total > p.duplicates || p.backup != null, onClick = model::confirmImport) { Text("وارد کن") }
            },
            dismissButton = { TextButton({ model.preview = null }) { Text("انصراف") } },
        )
    }
    model.message?.let {
        AlertDialog(
            onDismissRequest = { model.message = null },
            text = { Text(it) },
            confirmButton = { TextButton({ model.message = null }) { Text("باشه") } },
        )
    }
}
