// Radio Wilma Android - author: Sir Williams, license GNU GPL v3.
// The code was written with the help of an AI assistant (Claude, Anthropic).
package pl.tkiedrowicz.radiowilma

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.height
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.delay
import pl.tkiedrowicz.radiowilma.ui.Background
import pl.tkiedrowicz.radiowilma.ui.LocalPalette
import pl.tkiedrowicz.radiowilma.ui.TextPrimary
import pl.tkiedrowicz.radiowilma.ui.LiveTheme
import pl.tkiedrowicz.radiowilma.ui.resolvePalette

/**
 * The screen shown when an alarm rings: over the lock screen, turns the display on, big clock and the buttons
 * "Snooze" and "Stop". It closes by itself when the alarm ends (also when it was turned off from the notification).
 */
class AlarmActivity : ComponentActivity() {
    private val ended = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            finish()
        }
    }

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(Lang.localized(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON)
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        ContextCompat.registerReceiver(this, ended, IntentFilter(ACTION_ENDED), ContextCompat.RECEIVER_NOT_EXPORTED)

        val id = intent.getIntExtra(AlarmScheduler.EXTRA_ID, AlarmScheduler.TEST_ID)
        val station = intent.getStringExtra(EXTRA_STATION).orEmpty()
        val prefs = Prefs(this)
        val palette = resolvePalette(prefs)
        LiveTheme.palette = palette
        val snooze = prefs.alarmSettings.snoozeMinutes
        setContent {
            CompositionLocalProvider(LocalPalette provides palette) {
                MaterialTheme(colorScheme = darkColorScheme(primary = palette.accent, background = palette.background, surface = palette.background)) {
                    var now by remember { mutableStateOf(System.currentTimeMillis()) }
                    LaunchedEffect(Unit) {
                        while (true) {
                            now = System.currentTimeMillis()
                            delay(1000)
                        }
                    }
                    val cal = java.util.Calendar.getInstance().apply { timeInMillis = now }
                    Column(
                        Modifier.fillMaxSize().background(Background).systemBarsPadding().padding(24.dp),
                        verticalArrangement = Arrangement.SpaceBetween,
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Column(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                String.format(java.util.Locale.US, "%02d:%02d", cal.get(java.util.Calendar.HOUR_OF_DAY), cal.get(java.util.Calendar.MINUTE)),
                                color = palette.clock, fontSize = 88.sp, fontWeight = FontWeight.Bold,
                            )
                            Text(stringResource(R.string.alarm_notif_title), color = palette.label, fontSize = 14.sp, letterSpacing = 4.sp, modifier = Modifier.padding(top = 8.dp))
                            if (station.isNotEmpty()) {
                                Text(station, color = TextPrimary, fontSize = 22.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 20.dp))
                            }
                        }
                        // Big buttons with a wide gap between them, so the wrong one is not hit half asleep.
                        Column(Modifier.fillMaxWidth().padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(48.dp)) {
                            BigButton(stringResource(R.string.btn_alarm_snooze, snooze), false) { send(AlarmService.ACTION_SNOOZE, id) }
                            BigButton(stringResource(R.string.btn_alarm_stop), true) { send(AlarmService.ACTION_STOP, id) }
                        }
                    }
                }
            }
        }
    }

    @androidx.compose.runtime.Composable
    private fun BigButton(text: String, filled: Boolean, onClick: () -> Unit) {
        val p = LocalPalette.current
        val shape = androidx.compose.foundation.shape.RoundedCornerShape(20.dp)
        androidx.compose.foundation.layout.Box(
            Modifier
                .fillMaxWidth()
                .height(96.dp)
                .clip(shape)
                .background(if (filled) p.accent else Background)
                .border(2.dp, p.accent, shape)
                .clickable(onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            Text(text, color = if (filled) Color.Black else p.accent, fontSize = 26.sp, fontWeight = FontWeight.Bold)
        }
    }

    private fun send(action: String, id: Int) {
        startService(Intent(this, AlarmService::class.java).setAction(action).putExtra(AlarmScheduler.EXTRA_ID, id))
        finish()
    }

    override fun onDestroy() {
        try {
            unregisterReceiver(ended)
        } catch (e: Exception) {
            // already removed
        }
        super.onDestroy()
    }

    companion object {
        const val ACTION_ENDED = "pl.tkiedrowicz.radiowilma.ALARM_ENDED"
        const val EXTRA_STATION = "station"

        fun intent(context: Context, id: Int, station: String): Intent =
            Intent(context, AlarmActivity::class.java)
                .putExtra(AlarmScheduler.EXTRA_ID, id)
                .putExtra(EXTRA_STATION, station)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_USER_ACTION or Intent.FLAG_ACTIVITY_CLEAR_TOP)
    }
}
