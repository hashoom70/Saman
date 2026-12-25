package ir.hashoom.saman.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import ir.hashoom.saman.core.Jalali
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

@Composable
private fun Wheel(count: Int, selected: Int, onPick: (Int) -> Unit) {
    val state = rememberLazyListState(maxOf(0, selected - 2))
    LazyColumn(Modifier.width(72.dp).height(200.dp), state) {
        items(count) { value ->
            val back = if (value == selected) MaterialTheme.colorScheme.primaryContainer
            else MaterialTheme.colorScheme.surface.copy(alpha = 0f)
            Box(
                Modifier.fillMaxWidth().height(40.dp).background(back, RoundedCornerShape(8.dp)).clickable { onPick(value) },
                contentAlignment = Alignment.Center,
            ) { Text(Jalali.digits(value.toString().padStart(2, '0'))) }
        }
    }
}

/** Hour and minute, each chosen from its own column. */
@Composable
fun ReminderTimeDialog(day: Long, defaultHour: Int, onDismiss: () -> Unit, onPick: (Long) -> Unit) {
    var hour by rememberSaveable { mutableIntStateOf(defaultHour) }
    var minute by rememberSaveable { mutableIntStateOf(0) }
    val moment = LocalDate.ofEpochDay(day).atTime(LocalTime.of(hour, minute))
        .atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    val future = moment > System.currentTimeMillis()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                if (future) Jalali.digits("یادآوری ساعت %02d:%02d".format(java.util.Locale.US, hour, minute))
                else "این زمان گذشته است",
            )
        },
        text = {
            // Clock order: hours on the left, minutes on the right.
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                    Wheel(24, hour) { hour = it }
                    Text("  :  ")
                    Wheel(60, minute) { minute = it }
                }
            }
        },
        confirmButton = { TextButton(enabled = future, onClick = { onPick(moment); onDismiss() }) { Text("ثبت") } },
        dismissButton = { TextButton(onDismiss) { Text("انصراف") } },
    )
}
