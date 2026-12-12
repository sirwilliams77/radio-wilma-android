// Radio Wilma Android - author: Sir Williams, license GNU GPL v3.
// The code was written with the help of an AI assistant (Claude, Anthropic).
package pl.tkiedrowicz.radiowilma.ui

import android.app.TimePickerDialog
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.text.format.DateFormat
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import pl.tkiedrowicz.radiowilma.Alarm
import pl.tkiedrowicz.radiowilma.Lang
import pl.tkiedrowicz.radiowilma.MainViewModel
import pl.tkiedrowicz.radiowilma.R
import pl.tkiedrowicz.radiowilma.Station
import java.time.DayOfWeek
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AlarmContent(vm: MainViewModel) {
    val p = LocalPalette.current
    val context = LocalContext.current
    val alarms by vm.alarms.collectAsState()
    val settings by vm.alarmSettings.collectAsState()
    val favorites by vm.favorites.collectAsState()
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ActionButton(stringResource(R.string.alarm_add), { vm.addAlarm() }, filled = true, modifier = Modifier.fillMaxWidth())
        if (alarms.isEmpty()) Text(stringResource(R.string.alarm_empty), color = p.label, fontSize = 13.sp)
        for (a in alarms) AlarmCard(a, favorites, vm)

        Text(stringResource(R.string.alarm_ramp), color = p.label, fontSize = 11.sp, letterSpacing = 3.sp, modifier = Modifier.padding(top = 6.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip(stringResource(R.string.state_on), settings.ramp, { vm.setAlarmRamp(true) })
            Chip(stringResource(R.string.state_off), !settings.ramp, { vm.setAlarmRamp(false) })
        }
        Text(stringResource(R.string.alarm_ramp_note), color = p.label, fontSize = 12.sp)

        Text(stringResource(R.string.alarm_snooze_label), color = p.label, fontSize = 11.sp, letterSpacing = 3.sp, modifier = Modifier.padding(top = 6.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            for (min in listOf(5, 10, 15)) {
                Chip(stringResource(R.string.minutes_fmt, min), settings.snoozeMinutes == min, { vm.setAlarmSnooze(min) })
            }
        }

        ActionButton(stringResource(R.string.alarm_test), { vm.testAlarm() }, modifier = Modifier.fillMaxWidth().padding(top = 6.dp))
        Text(stringResource(R.string.alarm_perm_note), color = p.label, fontSize = 12.sp)
        Text(stringResource(R.string.alarm_battery_note), color = p.label, fontSize = 12.sp)
        ActionButton(stringResource(R.string.btn_battery), { openBatterySettings(context) }, modifier = Modifier.fillMaxWidth())
    }
}

private fun openBatterySettings(context: Context) {
    try {
        context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (e: Exception) {
        try {
            context.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e2: Exception) {
            // no settings screen to open
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AlarmCard(a: Alarm, favorites: List<Station>, vm: MainViewModel) {
    val p = LocalPalette.current
    val context = LocalContext.current
    val locale = Lang.locale(context)
    val shape = RoundedCornerShape(14.dp)
    var menu by remember { mutableStateOf(false) }
    val stationName = favorites.firstOrNull { it.id == a.stationId }?.name ?: stringResource(R.string.alarm_station_last)
    Column(
        Modifier.fillMaxWidth().clip(shape).border(1.5.dp, p.frame, shape).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                String.format(java.util.Locale.US, "%02d:%02d", a.hour, a.minute),
                color = if (a.enabled) p.clock else p.label,
                fontSize = 38.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f).clickable(role = Role.Button) {
                    TimePickerDialog(
                        context,
                        { _, h, m -> vm.updateAlarm(a.copy(hour = h, minute = m)) },
                        a.hour, a.minute, DateFormat.is24HourFormat(context),
                    ).show()
                },
            )
            Switch(
                checked = a.enabled,
                onCheckedChange = { vm.updateAlarm(a.copy(enabled = it)) },
                colors = SwitchDefaults.colors(checkedTrackColor = p.accent, checkedThumbColor = Color.Black),
            )
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            for (i in 0..6) {
                val bit = 1 shl i
                Chip(
                    DayOfWeek.of(i + 1).getDisplayName(TextStyle.SHORT, locale),
                    (a.days and bit) != 0,
                    { vm.updateAlarm(a.copy(days = a.days xor bit)) },
                )
            }
        }
        if (a.days == 0) Text(stringResource(R.string.alarm_once), color = p.label, fontSize = 12.sp)
        Text(stringResource(R.string.alarm_station_label), color = p.label, fontSize = 11.sp, letterSpacing = 3.sp)
        Box {
            Chip(stationName, true, { menu = true })
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.alarm_station_last)) },
                    onClick = {
                        vm.updateAlarm(a.copy(stationId = ""))
                        menu = false
                    },
                )
                for (s in favorites) {
                    DropdownMenuItem(
                        text = { Text(s.name) },
                        onClick = {
                            vm.updateAlarm(a.copy(stationId = s.id))
                            menu = false
                        },
                    )
                }
            }
        }
        val next = if (a.enabled) a.nextTrigger(System.currentTimeMillis()) else -1L
        val nextText = if (next > 0) {
            stringResource(
                R.string.alarm_next,
                Instant.ofEpochMilli(next).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("EEE d MMM HH:mm", locale)),
            )
        } else stringResource(R.string.alarm_off)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(nextText, color = p.accent, fontSize = 13.sp, modifier = Modifier.weight(1f))
            ActionButton(stringResource(R.string.alarm_delete), { vm.deleteAlarm(a.id) })
        }
    }
}
