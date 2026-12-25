package ir.hashoom.saman.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.util.concurrent.TimeUnit

/**
 * Writes a complete ZIP backup to a file the user created, for example in Google Drive. One way
 * only: it never reads the file back.
 */
object Backups {
    private fun prefs(context: Context) = context.getSharedPreferences("backup", Context.MODE_PRIVATE)

    fun target(context: Context): Uri? = prefs(context).getString("uri", null)?.let(Uri::parse)

    fun lastRun(context: Context): Long? = prefs(context).getLong("at", 0).takeIf { it > 0 }

    fun choose(context: Context, uri: Uri?) {
        if (uri != null) {
            context.contentResolver.takePersistableUriPermission(
                uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
            )
        }
        prefs(context).edit().putString("uri", uri?.toString()).remove("at").apply()
        schedule(context)
    }

    fun schedule(context: Context) {
        if (target(context) == null && !Drive.connected(context)) return
        val request = OneTimeWorkRequestBuilder<BackupWorker>().setInitialDelay(10, TimeUnit.SECONDS).build()
        WorkManager.getInstance(context).enqueueUniqueWork("backup", ExistingWorkPolicy.REPLACE, request)
    }

    internal fun done(context: Context) = prefs(context).edit().putLong("at", System.currentTimeMillis()).apply()
}

class BackupWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result {
        val uri = Backups.target(applicationContext)
        // An empty database must not replace a good backup.
        if (AppDatabase.get(applicationContext).dao().allTasks().isEmpty()) return Result.success()
        return try {
            if (uri != null) {
                Transfers(applicationContext).export(uri, ExportFormat.ZIP)
                Backups.done(applicationContext)
            }
            if (Drive.connected(applicationContext)) {
                // No screen can be shown here: if approval is needed again, the next manual save asks.
                Drive.silentToken(applicationContext)?.let { Drive.upload(applicationContext, it) }
            }
            Result.success()
        } catch (e: java.util.concurrent.ExecutionException) {
            Result.failure()
        } catch (e: SecurityException) {
            Result.failure()
        } catch (e: java.io.IOException) {
            if (runAttemptCount < 3) Result.retry() else Result.failure()
        }
    }
}
