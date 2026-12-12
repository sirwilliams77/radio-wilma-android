// Radio Wilma Android - author: Sir Williams, license GNU GPL v3.
// The code was written with the help of an AI assistant (Claude, Anthropic).
package pl.tkiedrowicz.radiowilma

import java.time.Instant
import java.time.ZoneId

/**
 * One alarm. [days] is a bit mask, bit 0 = Monday ... bit 6 = Sunday; 0 means "once" (the next time the clock shows [hour]:[minute]).
 * [stationId] is a favourite station, or an empty text for the station played last.
 */
data class Alarm(
    val id: Int,
    val hour: Int,
    val minute: Int,
    val days: Int,
    val enabled: Boolean,
    val stationId: String = "",
) {
    /** The next moment (epoch millis) when the alarm should ring after [nowMs], or -1. */
    fun nextTrigger(nowMs: Long): Long {
        val zone = ZoneId.systemDefault()
        val today = Instant.ofEpochMilli(nowMs).atZone(zone).toLocalDate()
        for (add in 0..7) {
            val day = today.plusDays(add.toLong())
            val bit = day.dayOfWeek.value - 1
            if (days != 0 && (days and (1 shl bit)) == 0) continue
            val at = day.atTime(hour, minute).atZone(zone).toInstant().toEpochMilli()
            if (at > nowMs) return at
        }
        return -1L
    }
}

/** Settings shared by all alarms. */
data class AlarmSettings(
    /** The volume grows from silence to full over about a minute. */
    val ramp: Boolean = true,
    /** Length of the snooze in minutes. */
    val snoozeMinutes: Int = 10,
)
