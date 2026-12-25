package ir.hashoom.saman.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import ir.hashoom.saman.data.TaskList

val palette = listOf(0xFF3F51B5, 0xFF2564CF, 0xFF00796B, 0xFF498205, 0xFFCA5010, 0xFFD13438, 0xFFC239B3, 0xFF69797E)

private val icons = (
    "📋 📝 ✅ 📌 📎 🗂 📁 📅 ⏰ 🔔 ⭐ 🎯 🚀 💡 🔥 ⚡ " +
        "🛒 🛍 🎁 💰 💳 🏦 🧾 📦 🏠 🛋 🧹 🧺 🍳 🍎 🥗 ☕ " +
        "💼 🏢 💻 📱 🖨 🌐 📧 📞 🤝 👥 👨‍👩‍👧 🧑‍💻 📊 📈 ⚙️ 🔧 " +
        "📚 🎓 ✏️ 📖 🧠 🔬 🗣 🌱 🏃 🏋️ 🚴 🧘 ⚽ 💊 🩺 ❤️ " +
        "✈️ 🚗 🚌 🏖 🗺 ⛰ 🎨 🎵 🎬 📷 🎮 🐾 🌸 🕌 🙏 🔁"
    ).split(" ")

@Composable
fun ColorRow(selected: Long, colors: List<Long>, onPick: (Long) -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        colors.forEach { value ->
            val border = if (value == selected) MaterialTheme.colorScheme.onSurface else Color.Transparent
            Box(
                Modifier.size(36.dp).background(Color(value), CircleShape).border(3.dp, border, CircleShape)
                    .clickable { onPick(value) },
            )
        }
    }
}

@Composable
fun ListEditor(list: TaskList?, onDismiss: () -> Unit, onSave: (String, String, Long) -> Unit) {
    var name by rememberSaveable { mutableStateOf(list?.name ?: "") }
    var icon by rememberSaveable { mutableStateOf(list?.icon?.ifEmpty { null } ?: icons.first()) }
    var color by rememberSaveable { mutableLongStateOf(list?.color?.takeIf { it != 0L } ?: palette.first()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (list == null) "فهرست جدید" else "ویرایش فهرست") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("نام") }, singleLine = true)
                Column(Modifier.heightIn(max = 220.dp).verticalScroll(rememberScrollState())) { icons.chunked(6).forEach { row ->
                    Row {
                        row.forEach { item ->
                            val back = if (item == icon) MaterialTheme.colorScheme.primaryContainer else Color.Transparent
                            Box(
                                Modifier.weight(1f).size(40.dp).background(back, CircleShape).clickable { icon = item },
                                contentAlignment = Alignment.Center,
                            ) { Text(item) }
                        }
                    }
                } }
                ColorRow(color, palette) { color = it }
            }
        },
        confirmButton = {
            TextButton(enabled = name.isNotBlank(), onClick = { onSave(name.trim(), icon, color); onDismiss() }) { Text("ذخیره") }
        },
        dismissButton = { TextButton(onDismiss) { Text("انصراف") } },
    )
}
