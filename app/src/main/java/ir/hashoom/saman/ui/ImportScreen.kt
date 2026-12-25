package ir.hashoom.saman.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import ir.hashoom.saman.core.Jalali
import ir.hashoom.saman.core.Mapping

private enum class Field(val title: String) { TITLE("عنوان"), NOTE("توضیحات"), DUE("تاریخ"), STATUS("وضعیت") }

private fun Mapping.of(field: Field) = when (field) {
    Field.TITLE -> title
    Field.NOTE -> note
    Field.DUE -> due
    Field.STATUS -> status
}

private fun Mapping.with(field: Field, column: Int?) = when (field) {
    Field.TITLE -> copy(title = column)
    Field.NOTE -> copy(note = column)
    Field.DUE -> copy(due = column)
    Field.STATUS -> copy(status = column)
}

/** Everything that will be imported, with the column choice for CSV files, before confirming. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ImportScreen(model: AppViewModel) {
    val preview = model.preview ?: return
    var choosing by remember { mutableStateOf<Field?>(null) }
    val headers = preview.parsed.headers
    fun label(column: Int?) = when (column) {
        null -> "تشخیص خودکار"
        Mapping.NONE -> "هیچ‌کدام"
        else -> headers.getOrNull(column)?.ifBlank { null } ?: Jalali.digits("ستون ${column + 1}")
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (preview.backup != null) "بازیابی پشتیبان" else "پیش‌نمایش ورود") },
                navigationIcon = {
                    IconButton({ model.preview = null }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "بازگشت") }
                },
            )
        },
        bottomBar = {
            Button(
                model::confirmImport,
                Modifier.fillMaxWidth().navigationBarsPadding().padding(12.dp),
                enabled = !model.busy && (preview.total > preview.duplicates || preview.backup != null),
            ) { Text(Jalali.digits("وارد کردن ${preview.total - preview.duplicates} وظیفه")) }
        },
    ) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp)) {
            item {
                Column {
                    if (model.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                    Text(preview.fileName)
                    Text(
                        Jalali.digits(
                            "قابل ورود: ${preview.total - preview.duplicates}\nتکراری (وارد نمی‌شود): ${preview.duplicates}\n" +
                                "خطادار (وارد نمی‌شود): ${preview.parsed.errors.size}\nاصلاح‌شده (وارد می‌شود): ${preview.parsed.warnings.size}\n" +
                                "تکمیل‌شده: ${preview.completed}، فهرست‌ها: ${preview.lists}",
                        ),
                    )
                    if (headers.isNotEmpty()) {
                        Field.entries.forEach { field ->
                            OutlinedButton({ choosing = field }, Modifier.fillMaxWidth(), enabled = !model.busy) {
                                Text("ستون ${field.title}: ${label(preview.mapping.of(field))}")
                            }
                        }
                    }
                    (preview.parsed.errors + preview.parsed.warnings).take(30).forEach {
                        Text(Jalali.digits(it), style = MaterialTheme.typography.bodySmall)
                    }
                    HorizontalDivider(Modifier.padding(vertical = 8.dp))
                }
            }
            itemsIndexed(preview.parsed.tasks) { index, task ->
                Row(Modifier.padding(vertical = 4.dp)) {
                    Text(Jalali.digits("${index + 1}. "))
                    Column {
                        Text((if (task.completedAt != null) "✅ " else "") + task.title)
                        val details = listOfNotNull(
                            task.sourceList.ifBlank { null },
                            task.dueDay?.let(Jalali::format),
                            task.note.lineSequence().firstOrNull()?.ifBlank { null },
                        ).joinToString("  •  ")
                        if (details.isNotEmpty()) Text(details, style = MaterialTheme.typography.bodySmall, maxLines = 2)
                    }
                }
            }
        }
    }
    choosing?.let { field ->
        val options = listOf<Int?>(null, Mapping.NONE) + headers.indices.toList()
        PickDialog("ستون ${field.title}", options, { label(it) }, { choosing = null }, { model.remap(preview.mapping.with(field, it)) })
    }
}
