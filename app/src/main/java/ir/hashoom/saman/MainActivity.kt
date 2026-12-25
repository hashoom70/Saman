package ir.hashoom.saman

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import ir.hashoom.saman.data.Backups
import ir.hashoom.saman.ui.App
import ir.hashoom.saman.widget.Widgets

/** Where a widget asked the app to go. */
data class LaunchRequest(val view: String? = null, val taskId: Long = 0, val addTask: Boolean = false)

const val EXTRA_VIEW = "view"
const val EXTRA_TASK = "task"
const val EXTRA_ADD = "add"

class MainActivity : ComponentActivity() {
    private val askNotifications = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}
    private var request by mutableStateOf<LaunchRequest?>(null)

    private fun read(intent: Intent) {
        val view = intent.getStringExtra(EXTRA_VIEW)
        val task = intent.getLongExtra(EXTRA_TASK, 0)
        val add = intent.getBooleanExtra(EXTRA_ADD, false)
        if (view != null || task != 0L || add) request = LaunchRequest(view, task, add)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (Build.VERSION.SDK_INT >= 33 && savedInstanceState == null) {
            askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        if (savedInstanceState == null) read(intent)
        setContent { App(request, onHandled = { request = null }) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        read(intent)
    }

    override fun onStop() {
        super.onStop()
        Widgets.refresh(this)
        Backups.schedule(this)
    }
}
