package ir.hashoom.saman.ui

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReminderTimeDialog(day: Long, defaultHour: Int, onDismiss: () -> Unit, onPick: (Long) -> Unit) {
    val time = rememberTimePickerState(initialHour = defaultHour, initialMinute = 0, is24Hour = true)
    val moment = LocalDate.ofEpochDay(day).atTime(LocalTime.of(time.hour, time.minute))
        .atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    val future = moment > System.currentTimeMillis()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (future) "ساعت یادآوری" else "این زمان گذشته است") },
        text = { TimePicker(time) },
        confirmButton = { TextButton(enabled = future, onClick = { onPick(moment); onDismiss() }) { Text("ثبت") } },
        dismissButton = { TextButton(onDismiss) { Text("انصراف") } },
    )
}
