// Radio Wilma Android - author: Sir Williams, license GNU GPL v3.
// The code was written with the help of an AI assistant (Claude, Anthropic).
package pl.tkiedrowicz.radiowilma

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat

/**
 * Sets the alarms in the system. AlarmManager.setAlarmClock needs no special permission, shows the alarm icon in the
 * status bar and lets the app start the radio at the exact time (also in the doze mode).
 */
object AlarmScheduler {
    const val ACTION_FIRE = "pl.tkiedrowicz.radiowilma.ALARM_FIRE"
    const val ACTION_SNOOZE_FIRE = "pl.tkiedrowicz.radiowilma.ALARM_SNOOZE_FIRE"
    const val EXTRA_ID = "alarmId"
    /** Id used by "Try it now" in the settings. */
    const val TEST_ID = -1

    private const val REQ_ALARM = 10_000
    private const val REQ_SNOOZE = 20_000
    private const val REQ_SHOW = 30_000

    private fun fireIntent(context: Context, action: String, id: Int): PendingIntent =
        PendingIntent.getBroadcast(
            context,
            (if (action == ACTION_FIRE) REQ_ALARM else REQ_SNOOZE) + id,
            Intent(context, AlarmReceiver::class.java).setAction(action).putExtra(EXTRA_ID, id),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    private fun showIntent(context: Context): PendingIntent =
        PendingIntent.getActivity(
            context,
            REQ_SHOW,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    /**
     * Sets one alarm. Some phones require the exact-alarm permission even for an alarm clock; when the system refuses, the
     * alarm is set in the less exact way (it may ring a few minutes late) instead of crashing the app.
     */
    private fun setClock(context: Context, am: AlarmManager, at: Long, pending: PendingIntent) {
        try {
            am.setAlarmClock(AlarmManager.AlarmClockInfo(at, showIntent(context)), pending)
        } catch (e: SecurityException) {
            try {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending)
            } catch (e2: Exception) {
                // the alarm cannot be set on this phone
            }
        }
    }

    /** Sets the next ring of every enabled alarm and removes the ones that are off or deleted. */
    fun rescheduleAll(context: Context) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val now = System.currentTimeMillis()
        val alarms = Prefs(context).loadAlarms()
        for (a in alarms) {
            val pending = fireIntent(context, ACTION_FIRE, a.id)
            val next = if (a.enabled) a.nextTrigger(now) else -1L
            if (next > 0) {
                setClock(context, am, next, pending)
            } else {
                try {
                    am.cancel(pending)
                } catch (e: Exception) {
                    // nothing to cancel
                }
            }
        }
    }

    /** Removes the system alarm of a deleted alarm. */
    fun cancel(context: Context, id: Int) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        am.cancel(fireIntent(context, ACTION_FIRE, id))
        am.cancel(fireIntent(context, ACTION_SNOOZE_FIRE, id))
    }

    /** Rings the alarm again after [minutes]. */
    fun scheduleSnooze(context: Context, id: Int, minutes: Int) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val at = System.currentTimeMillis() + minutes * 60_000L
        setClock(context, am, at, fireIntent(context, ACTION_SNOOZE_FIRE, id))
    }

    /** Starts the ringing right now ("Try it now"). */
    fun fireNow(context: Context, id: Int = TEST_ID) {
        ContextCompat.startForegroundService(context, AlarmService.startIntent(context, id))
    }
}
