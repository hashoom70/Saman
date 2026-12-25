package ir.hashoom.saman.reminder

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.app.Notification
import ir.hashoom.saman.MainActivity
import ir.hashoom.saman.R
import ir.hashoom.saman.data.AppDatabase
import ir.hashoom.saman.data.Task
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

private const val CHANNEL = "reminders"
private const val EXTRA_ID = "taskId"
private const val ACTION_FIRE = "ir.hashoom.saman.REMIND"

object Reminders {
    private fun alarmIntent(context: Context, id: Long): PendingIntent = PendingIntent.getBroadcast(
        context, id.toInt(),
        Intent(context, ReminderReceiver::class.java).setAction(ACTION_FIRE).putExtra(EXTRA_ID, id),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    fun sync(context: Context, task: Task) {
        val at = task.reminderAt
        if (at == null || task.completedAt != null || task.archivedAt != null) {
            cancel(context, task.id)
        } else if (at > System.currentTimeMillis()) {
            schedule(context, task.id, at)
        }
    }

    fun schedule(context: Context, id: Long, at: Long) {
        val alarms = context.getSystemService(AlarmManager::class.java)
        val intent = alarmIntent(context, id)
        if (android.os.Build.VERSION.SDK_INT < 31 || alarms.canScheduleExactAlarms()) {
            alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, intent)
        } else {
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, intent)
        }
    }

    fun cancel(context: Context, id: Long) {
        context.getSystemService(AlarmManager::class.java).cancel(alarmIntent(context, id))
        context.getSystemService(NotificationManager::class.java).cancel(id.toInt())
    }

    fun show(context: Context, task: Task) {
        if (android.os.Build.VERSION.SDK_INT >= 33 &&
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel(CHANNEL, "یادآورها", NotificationManager.IMPORTANCE_HIGH))
        val open = PendingIntent.getActivity(
            context, 0, Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        manager.notify(
            task.id.toInt(),
            Notification.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(task.title)
                .setContentText(task.priority.title)
                .setContentIntent(open)
                .setAutoCancel(true)
                .build(),
        )
    }
}

/** Fires reminders, and restores alarms after reboot, app update or clock change. */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val dao = AppDatabase.get(context).dao()
                if (intent.action == ACTION_FIRE) {
                    val task = dao.task(intent.getLongExtra(EXTRA_ID, -1))
                    if (task != null && task.completedAt == null && task.archivedAt == null) Reminders.show(context, task)
                } else {
                    val now = System.currentTimeMillis()
                    dao.tasksWithReminder().forEach { task ->
                        val at = task.reminderAt ?: return@forEach
                        // A reminder missed while the phone was off is delivered shortly after boot.
                        if (at > now) Reminders.schedule(context, task.id, at)
                        else if (intent.action == Intent.ACTION_BOOT_COMPLETED && now - at < 86_400_000) Reminders.show(context, task)
                    }
                }
            } finally {
                pending.finish()
            }
        }
    }
}
