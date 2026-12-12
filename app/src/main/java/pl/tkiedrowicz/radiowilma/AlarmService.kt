// Radio Wilma Android - author: Sir Williams, license GNU GPL v3.
// The code was written with the help of an AI assistant (Claude, Anthropic).
package pl.tkiedrowicz.radiowilma

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import androidx.annotation.OptIn
import androidx.core.app.NotificationCompat
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory

/**
 * Rings an alarm: plays the chosen station (on the alarm volume of the phone) and, when the stream cannot be played within
 * [RADIO_WAIT_MS], the alarm sound of the phone. The notification has the "Turn off" and "Snooze" buttons.
 */
@OptIn(UnstableApi::class)
class AlarmService : Service() {
    private val handler = Handler(Looper.getMainLooper())
    private var player: ExoPlayer? = null
    private var ringtone: MediaPlayer? = null
    private var alarmId = AlarmScheduler.TEST_ID
    private var stationName = ""
    private var started = false
    private var rampStart = 0L
    private var rampOn = false

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(Lang.localized(newBase))
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        alarmId = intent?.getIntExtra(AlarmScheduler.EXTRA_ID, alarmId) ?: alarmId
        when (intent?.action) {
            ACTION_STOP -> {
                stopRinging()
            }
            ACTION_SNOOZE -> {
                AlarmScheduler.scheduleSnooze(this, alarmId, Prefs(this).alarmSettings.snoozeMinutes)
                stopRinging()
            }
            else -> startRinging()
        }
        return START_NOT_STICKY
    }

    private fun startRinging() {
        releaseAudio()
        val prefs = Prefs(this)
        val settings = prefs.alarmSettings
        val favorites = prefs.loadFavorites()
        val alarm = prefs.loadAlarms().firstOrNull { it.id == alarmId }
        val station = favorites.firstOrNull { it.id == alarm?.stationId }
            ?: favorites.firstOrNull { it.id == prefs.lastStationId }
            ?: favorites.firstOrNull()
        stationName = station?.name ?: getString(R.string.alarm_notif_ringtone)

        // The notification must appear at once, otherwise the system stops the service.
        val notification = buildNotification(settings.snoozeMinutes, fullScreen = true)
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(NOTIF_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        } else {
            startForeground(NOTIF_ID, notification)
        }
        started = true

        // The radio of the app (if it is playing) gives way to the alarm.
        try {
            PlaybackService.sharedPlayer?.pause()
        } catch (e: Exception) {
            // ignore
        }

        rampOn = settings.ramp
        rampStart = System.currentTimeMillis()
        if (station != null) {
            try {
                startRadio(station)
            } catch (e: Exception) {
                player?.release()
                player = null
                startRingtone()
            }
        } else {
            startRingtone()
        }
        if (rampOn) {
            applyVolume(0f)
            handler.post(rampTick)
        }
        handler.postDelayed({ stopRinging() }, MAX_RING_MS)
    }

    private fun startRadio(station: Station) {
        val http = DefaultHttpDataSource.Factory()
            .setUserAgent(RadioBrowserApi.USER_AGENT)
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(10_000)
            .setReadTimeoutMs(15_000)
        val exo = ExoPlayer.Builder(this)
            .setMediaSourceFactory(DefaultMediaSourceFactory(http))
            .setAudioAttributes(
                AudioAttributes.Builder().setUsage(C.USAGE_ALARM).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(),
                false, // the alarm does not give way to other sounds (automatic focus works only for media and games)
            )
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()
        exo.addListener(object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                handler.post { startRingtone() }
            }
        })
        exo.setMediaItem(MediaItem.fromUri(station.url))
        exo.prepare()
        exo.playWhenReady = true
        player = exo
        handler.postDelayed({
            if (started && ringtone == null && player?.isPlaying != true) startRingtone()
        }, RADIO_WAIT_MS)
    }

    /** The alarm sound of the phone, looped: used when the radio cannot be played. */
    private fun startRingtone() {
        if (ringtone != null) return
        player?.release()
        player = null
        try {
            val uri = RingtoneManager.getActualDefaultRingtoneUri(this, RingtoneManager.TYPE_ALARM)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
            val mp = MediaPlayer()
            mp.setAudioAttributes(
                android.media.AudioAttributes.Builder()
                    .setUsage(android.media.AudioAttributes.USAGE_ALARM)
                    .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
            mp.setDataSource(this, uri)
            mp.isLooping = true
            mp.prepare()
            mp.start()
            ringtone = mp
            stationName = getString(R.string.alarm_notif_ringtone)
            applyVolume(currentRamp())
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            try {
                manager.notify(NOTIF_ID, buildNotification(Prefs(this).alarmSettings.snoozeMinutes))
            } catch (e: Exception) {
                // the notification is only informative here
            }
        } catch (e: Exception) {
            // nothing more can be done
        }
    }

    private fun currentRamp(): Float {
        if (!rampOn) return 1f
        return ((System.currentTimeMillis() - rampStart) / RAMP_MS.toFloat()).coerceIn(0f, 1f)
    }

    private fun applyVolume(v: Float) {
        player?.volume = v
        ringtone?.setVolume(v, v)
    }

    private val rampTick = object : Runnable {
        override fun run() {
            val v = currentRamp()
            applyVolume(v)
            if (v < 1f && started) handler.postDelayed(this, 500)
        }
    }

    private fun time(): String = String.format(java.util.Locale.US, "%02d:%02d",
        java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY),
        java.util.Calendar.getInstance().get(java.util.Calendar.MINUTE))

    private fun buildNotification(snoozeMinutes: Int, fullScreen: Boolean = false) = run {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= 26) {
            val channel = NotificationChannel(CHANNEL, getString(R.string.alarm_channel), NotificationManager.IMPORTANCE_HIGH)
            channel.setSound(null, null)
            channel.enableVibration(false)
            channel.lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
            manager.createNotificationChannel(channel)
        }
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        fun action(code: Int, name: String) = PendingIntent.getService(
            this, code, Intent(this, AlarmService::class.java).setAction(name).putExtra(AlarmScheduler.EXTRA_ID, alarmId), flags,
        )
        val open = PendingIntent.getActivity(this, 3, AlarmActivity.intent(this, alarmId, stationName), flags)
        val builder = NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_radio)
            .setContentTitle(getString(R.string.alarm_notif_title))
            .setContentText(getString(R.string.alarm_notif_text, time(), stationName))
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(open)
            .addAction(0, getString(R.string.btn_alarm_snooze, snoozeMinutes), action(1, ACTION_SNOOZE))
            .addAction(0, getString(R.string.btn_alarm_stop), action(2, ACTION_STOP))
        // The alarm screen opens by itself over the lock screen (a heads-up notification when the phone is in use).
        if (fullScreen) builder.setFullScreenIntent(open, true)
        builder.build()
    }

    private fun releaseAudio() {
        handler.removeCallbacksAndMessages(null)
        player?.release()
        player = null
        ringtone?.let {
            try {
                it.stop()
            } catch (e: Exception) {
                // ignore
            }
            it.release()
        }
        ringtone = null
    }

    private fun stopRinging() {
        started = false
        sendBroadcast(Intent(AlarmActivity.ACTION_ENDED).setPackage(packageName))
        releaseAudio()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        started = false
        releaseAudio()
        super.onDestroy()
    }

    companion object {
        const val CHANNEL = "alarm"
        const val NOTIF_ID = 4711
        const val ACTION_STOP = "pl.tkiedrowicz.radiowilma.ALARM_STOP"
        const val ACTION_SNOOZE = "pl.tkiedrowicz.radiowilma.ALARM_SNOOZE"
        private const val RADIO_WAIT_MS = 25_000L
        private const val RAMP_MS = 60_000L
        private const val MAX_RING_MS = 60 * 60_000L

        fun startIntent(context: Context, id: Int): Intent =
            Intent(context, AlarmService::class.java).putExtra(AlarmScheduler.EXTRA_ID, id)
    }
}
