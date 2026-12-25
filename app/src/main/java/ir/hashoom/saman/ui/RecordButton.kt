package ir.hashoom.saman.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.MediaRecorder
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import ir.hashoom.saman.core.Jalali
import java.io.File
import java.time.LocalDate

private class Recording(val recorder: MediaRecorder, val file: File)

private fun start(context: Context): Recording {
    val file = File.createTempFile("voice", ".m4a", context.cacheDir)
    @Suppress("DEPRECATION")
    val recorder = if (Build.VERSION.SDK_INT >= 31) MediaRecorder(context) else MediaRecorder()
    try {
        recorder.setAudioSource(MediaRecorder.AudioSource.MIC)
        recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
        recorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
        recorder.setOutputFile(file.path)
        recorder.prepare()
        recorder.start()
    } catch (e: Exception) {
        recorder.release()
        file.delete()
        throw e
    }
    return Recording(recorder, file)
}

/** Records into a task attachment. Leaving the screen stops and saves the recording. */
@Composable
fun RecordButton(model: AppViewModel, taskId: Long) {
    val context = LocalContext.current
    var recording by remember { mutableStateOf<Recording?>(null) }

    fun begin() {
        try {
            recording = start(context)
        } catch (e: Exception) {
            model.message = "ضبط صدا ممکن نشد"
        }
    }

    fun finish() {
        val current = recording ?: return
        recording = null
        // stop() throws when nothing was captured.
        val ok = runCatching { current.recorder.stop() }.isSuccess
        current.recorder.release()
        if (ok) model.addRecording(taskId, current.file, "صدا ${Jalali.format(LocalDate.now().toEpochDay())}.m4a")
        else current.file.delete()
    }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) begin() else model.message = "برای ضبط، اجازه میکروفون لازم است"
    }
    DisposableEffect(taskId) { onDispose { finish() } }

    OutlinedButton(
        {
            when {
                recording != null -> finish()
                context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED -> begin()
                else -> permission.launch(Manifest.permission.RECORD_AUDIO)
            }
        },
        Modifier.fillMaxWidth(),
    ) { Text(if (recording == null) "🎙 ضبط صدا" else "⏹ پایان ضبط") }
}
