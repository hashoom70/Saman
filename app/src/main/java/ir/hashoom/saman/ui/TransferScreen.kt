package ir.hashoom.saman.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import ir.hashoom.saman.core.Jalali
import ir.hashoom.saman.data.Batch
import ir.hashoom.saman.data.ExportFormat
import java.time.LocalDate

@Composable
fun TransferScreen(model: AppViewModel, data: Data, onBack: () -> Unit) {
    var listId by rememberSaveable { mutableLongStateOf(0L) }
    var picking by remember { mutableStateOf(false) }
    var undo by remember { mutableStateOf<Batch?>(null) }
    val selected = listId.takeIf { it != 0L }

    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) model.readPreview(uri)
    }
    val json = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(ExportFormat.JSON.mime)) { uri ->
        if (uri != null) model.export(uri, ExportFormat.JSON, selected)
    }
    val csv = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(ExportFormat.CSV.mime)) { uri ->
        if (uri != null) model.export(uri, ExportFormat.CSV, selected)
    }
    val zip = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(ExportFormat.ZIP.mime)) { uri ->
        if (uri != null) model.export(uri, ExportFormat.ZIP)
    }
    val stamp = Jalali.fromEpochDay(LocalDate.now().toEpochDay()).let { "${it.year}-${it.month}-${it.day}" }

    PageFrame("انتقال اطلاعات", onBack) {
        if (model.busy) CircularProgressIndicator()
        Text("ورود", style = MaterialTheme.typography.titleMedium)
        Text("فایل CSV، JSON یا ZIP پشتیبان. پیش از ورود پیش‌نمایش می‌بینید و چیزی بازنویسی نمی‌شود.")
        Button({ open.launch(arrayOf("*/*")) }, Modifier.fillMaxWidth(), enabled = !model.busy) { Text("انتخاب فایل") }
        HorizontalDivider()
        Text("خروجی", style = MaterialTheme.typography.titleMedium)
        Button({ zip.launch("saman-$stamp.zip") }, Modifier.fillMaxWidth()) { Text("پشتیبان کامل با پیوست‌ها (ZIP)") }
        OutlinedButton({ picking = true }, Modifier.fillMaxWidth()) {
            Text("محدوده JSON و CSV: ${data.lists.firstOrNull { it.id == listId }?.name ?: "همه"}")
        }
        OutlinedButton({ json.launch("saman-$stamp.json") }, Modifier.fillMaxWidth()) { Text("خروجی JSON") }
        OutlinedButton({ csv.launch("saman-$stamp.csv") }, Modifier.fillMaxWidth()) { Text("خروجی CSV برای Excel") }
        if (data.batches.isNotEmpty()) {
            HorizontalDivider()
            Text("ورودهای قبلی", style = MaterialTheme.typography.titleMedium)
            data.batches.forEach { batch ->
                Text(Jalali.digits("${batch.name} - ${batch.added} وظیفه"))
                TextButton({ undo = batch }) { Text("بازگردانی این ورود") }
            }
        }
    }
    if (picking) {
        PickDialog("محدوده", listOf(0L) + ordered(data.lists).map { it.id }, { id -> data.lists.firstOrNull { it.id == id }?.let { listLabel(it, data.lists) } ?: "همه" }, { picking = false }, { listId = it })
    }
    undo?.let { batch ->
        ConfirmDialog("همه وظایف این ورود، حتی ویرایش‌شده‌ها، حذف شوند؟", { undo = null }) { model.undoImport(batch.id) }
    }
}
