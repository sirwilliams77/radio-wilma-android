// Radio Wilma Android - author: Sir Williams, license GNU GPL v3.
// The code was written with the help of an AI assistant (Claude, Anthropic).
package pl.tkiedrowicz.radiowilma

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat

/** The system calls this at the time of an alarm (or of its snooze): starts the ringing service. */
class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getIntExtra(AlarmScheduler.EXTRA_ID, AlarmScheduler.TEST_ID)
        val prefs = Prefs(context)
        if (intent.action == AlarmScheduler.ACTION_FIRE) {
            // A one-time alarm switches itself off; the repeating ones get their next time.
            val list = prefs.loadAlarms()
            val a = list.firstOrNull { it.id == id }
            if (a != null && a.days == 0) prefs.saveAlarms(list.map { if (it.id == id) it.copy(enabled = false) else it })
            AlarmScheduler.rescheduleAll(context)
        }
        try {
            ContextCompat.startForegroundService(context, AlarmService.startIntent(context, id))
        } catch (e: Exception) {
            notifyFailure(context)
        }
    }

    /** The system refused to start the service from the background: leave a notification that opens the app. */
    private fun notifyFailure(context: Context) {
        val text = Lang.localized(context).getString(R.string.alarm_failed_notif)
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= 26) {
            manager.createNotificationChannel(
                NotificationChannel(AlarmService.CHANNEL, Lang.localized(context).getString(R.string.alarm_channel), NotificationManager.IMPORTANCE_HIGH)
            )
        }
        val open = PendingIntent.getActivity(
            context, 0, Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val n = NotificationCompat.Builder(context, AlarmService.CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_radio)
            .setContentTitle(Lang.localized(context).getString(R.string.alarm_notif_title))
            .setContentText(text)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        try {
            manager.notify(AlarmService.NOTIF_ID + 1, n)
        } catch (e: SecurityException) {
            // no notification permission
        }
    }
}

/** After a restart, an update of the app or a change of the time or time zone the alarms are set again. */
class AlarmBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        AlarmScheduler.rescheduleAll(context)
    }
}
