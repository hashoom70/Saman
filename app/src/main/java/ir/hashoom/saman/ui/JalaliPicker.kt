package ir.hashoom.saman.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import ir.hashoom.saman.core.Jalali
import java.time.LocalDate

@Composable
fun JalaliDatePicker(initial: Long?, onDismiss: () -> Unit, onPick: (Long) -> Unit) {
    val start = Jalali.fromEpochDay(initial ?: LocalDate.now().toEpochDay())
    var year by rememberSaveable { mutableIntStateOf(start.year) }
    var month by rememberSaveable { mutableIntStateOf(start.month) }
    val first = Jalali.toEpochDay(year, month, 1)
    val blank = Jalali.weekColumn(first)
    val length = Jalali.monthLength(year, month)
    val today = LocalDate.now().toEpochDay()

    fun move(delta: Int) {
        val index = year * 12 + month - 1 + delta
        year = index / 12
        month = index % 12 + 1
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton({ onPick(today); onDismiss() }) { Text("امروز") } },
        dismissButton = { TextButton(onDismiss) { Text("انصراف") } },
        text = {
            Column {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton({ move(-1) }) { Text("قبل") }
                    Text(Jalali.digits("${Jalali.monthNames[month - 1]} $year"))
                    TextButton({ move(1) }) { Text("بعد") }
                }
                Row(Modifier.fillMaxWidth()) {
                    listOf("ش", "ی", "د", "س", "چ", "پ", "ج").forEach {
                        Text(it, Modifier.weight(1f), textAlign = TextAlign.Center)
                    }
                }
                (0 until (blank + length + 6) / 7).forEach { week ->
                    Row(Modifier.fillMaxWidth()) {
                        (0..6).forEach { column ->
                            val day = week * 7 + column - blank + 1
                            val valid = day in 1..length
                            val epoch = first + day - 1
                            val background = when {
                                valid && epoch == initial -> MaterialTheme.colorScheme.primaryContainer
                                valid && epoch == today -> MaterialTheme.colorScheme.surfaceVariant
                                else -> androidx.compose.ui.graphics.Color.Transparent
                            }
                            Box(
                                Modifier.weight(1f).aspectRatio(1f).background(background, CircleShape)
                                    .clickable(enabled = valid) { onPick(epoch); onDismiss() },
                                contentAlignment = Alignment.Center,
                            ) {
                                if (valid) Text(Jalali.digits("$day"))
                            }
                        }
                    }
                }
            }
        },
    )
}
