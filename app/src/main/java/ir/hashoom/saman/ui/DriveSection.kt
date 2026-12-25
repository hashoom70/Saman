package ir.hashoom.saman.ui

import android.app.Activity
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.ApiException
import ir.hashoom.saman.data.Drive
import java.io.IOException
import kotlinx.coroutines.launch

private fun explain(error: Exception) =
    if (error is ApiException && error.statusCode == 10) "برنامه هنوز در Google Cloud ثبت نشده است (کد ۱۰)."
    else "اتصال به Google Drive ناموفق بود: ${error.message}"

@Composable
fun DriveSection(model: AppViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var connected by remember { mutableStateOf(Drive.connected(context)) }
    var last by remember { mutableStateOf(Drive.lastRun(context)) }
    var working by remember { mutableStateOf(false) }
    var restore by remember { mutableStateOf(false) }

    fun use(token: String) {
        Drive.setConnected(context, true)
        connected = true
        scope.launch {
            try {
                if (restore) {
                    model.readPreview(Uri.fromFile(Drive.download(context, token)))
                } else if (model.data.value.tasks.isEmpty()) {
                    model.message = "وظیفه‌ای نیست؛ پشتیبان قبلی دست نخورد"
                } else {
                    Drive.upload(context, token)
                    last = Drive.lastRun(context)
                    model.message = "در Google Drive ذخیره شد"
                }
            } catch (e: IOException) {
                model.message = e.message ?: "خطای شبکه"
            } finally {
                working = false
            }
        }
    }

    val consent = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        if (result.resultCode != Activity.RESULT_OK) {
            working = false
            return@rememberLauncherForActivityResult
        }
        try {
            val token = Identity.getAuthorizationClient(context).getAuthorizationResultFromIntent(result.data).accessToken
            if (token != null) use(token) else working = false
        } catch (e: ApiException) {
            working = false
            model.message = explain(e)
        }
    }

    fun start(forRestore: Boolean) {
        working = true
        restore = forRestore
        Identity.getAuthorizationClient(context).authorize(Drive.request())
            .addOnSuccessListener { result ->
                val pending = result.pendingIntent
                val token = result.accessToken
                if (result.hasResolution() && pending != null) {
                    consent.launch(IntentSenderRequest.Builder(pending.intentSender).build())
                } else if (token != null) use(token) else working = false
            }
            .addOnFailureListener { working = false; model.message = explain(it) }
    }

    Text("حساب Google Drive", style = MaterialTheme.typography.titleMedium)
    Text(
        if (!connected) "پشتیبان مستقیم در Drive. بار اول حساب گوگل را انتخاب می‌کنید."
        else "متصل. " + (last?.let { "آخرین ذخیره: " + formatMoment(it) } ?: "هنوز ذخیره نشده"),
    )
    Button({ start(false) }, Modifier.fillMaxWidth(), enabled = !working) {
        Text(if (connected) "ذخیره در Drive" else "اتصال به Google Drive و ذخیره")
    }
    OutlinedButton({ start(true) }, Modifier.fillMaxWidth(), enabled = !working) { Text("بازیابی از Drive") }
    if (connected) {
        TextButton({ Drive.setConnected(context, false); connected = false }) { Text("قطع پشتیبان خودکار Drive") }
    }
}
