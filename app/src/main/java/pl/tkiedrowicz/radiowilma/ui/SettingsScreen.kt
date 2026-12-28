// Radio Wilma Android - author: Sir Williams, license GNU GPL v3.
// The code was written with the help of an AI assistant (Claude, Anthropic).
package pl.tkiedrowicz.radiowilma.ui

import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.Image
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import kotlin.math.floor
import androidx.compose.ui.res.painterResource
import pl.tkiedrowicz.radiowilma.R
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import pl.tkiedrowicz.radiowilma.BuildConfig
import pl.tkiedrowicz.radiowilma.MainViewModel
import pl.tkiedrowicz.radiowilma.UpdateApi
import androidx.compose.ui.platform.LocalUriHandler
import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import pl.tkiedrowicz.radiowilma.GeoTools

enum class SettingsPage { LOOK, WEATHER, SLEEP, ALARM, LANGUAGE, ABOUT }

@Composable
fun SettingsScreen(vm: MainViewModel, page: SettingsPage?, onExit: () -> Unit, onPage: (SettingsPage?) -> Unit) {
    when (page) {
        null -> SettingsHome(onPage, onExit)
        SettingsPage.LOOK -> SubScreen(stringResource(R.string.page_look), stringResource(R.string.tile_look_sub), onBack = { onPage(null) }) { LookContent(vm) }
        SettingsPage.WEATHER -> SubScreen(stringResource(R.string.page_weather), stringResource(R.string.page_weather_sub), onBack = { onPage(null) }) { WeatherContent(vm) }
        SettingsPage.SLEEP -> SubScreen(stringResource(R.string.page_sleep), stringResource(R.string.tile_sleep_sub), onBack = { onPage(null) }) { SleepContent(vm) }
        SettingsPage.ALARM -> SubScreen(stringResource(R.string.page_alarm), stringResource(R.string.tile_alarm_sub), onBack = { onPage(null) }) { AlarmContent(vm) }
        SettingsPage.LANGUAGE -> SubScreen(stringResource(R.string.page_language), stringResource(R.string.page_language_sub), onBack = { onPage(null) }) { LanguageContent(vm) }
        SettingsPage.ABOUT -> SubScreen(stringResource(R.string.page_about), "Radio Wilma", onBack = { onPage(null) }) { AboutContent(vm) }
    }
}

@Composable
private fun SettingsHome(onPage: (SettingsPage?) -> Unit, onExit: () -> Unit) {
    val p = LocalPalette.current
    Column(Modifier.fillMaxSize().background(Background).padding(horizontal = 16.dp).verticalScroll(rememberScrollState())) {
        ScreenTitle(stringResource(R.string.settings_title), "Radio Wilma", Modifier.padding(top = 14.dp, bottom = 12.dp))
        val tiles = listOf(
            Triple(SettingsPage.LOOK, stringResource(R.string.tile_look), stringResource(R.string.tile_look_sub)),
            Triple(SettingsPage.WEATHER, stringResource(R.string.tile_weather), stringResource(R.string.tile_weather_sub)),
            Triple(SettingsPage.SLEEP, stringResource(R.string.tile_sleep), stringResource(R.string.tile_sleep_sub)),
            Triple(SettingsPage.ALARM, stringResource(R.string.tile_alarm), stringResource(R.string.tile_alarm_sub)),
            Triple(SettingsPage.LANGUAGE, stringResource(R.string.tile_language), stringResource(R.string.tile_language_sub)),
            Triple(SettingsPage.ABOUT, stringResource(R.string.tile_about), stringResource(R.string.tile_about_sub)),
        )
        for (t in tiles) {
            val shape = RoundedCornerShape(14.dp)
            Column(
                Modifier
                    .padding(bottom = 10.dp)
                    .fillMaxWidth()
                    .clip(shape)
                    .border(1.5.dp, p.frame, shape)
                    .clickable(role = Role.Button) { onPage(t.first) }
                    .padding(16.dp),
            ) {
                Text(t.second, color = TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Medium)
                Text(t.third, color = p.label, fontSize = 13.sp)
            }
        }
        ActionButton(stringResource(R.string.btn_exit_stop), onExit, filled = true, modifier = Modifier.fillMaxWidth().padding(top = 4.dp))
        Text(
            stringResource(R.string.settings_planned),
            color = p.label, fontSize = 12.sp, modifier = Modifier.padding(top = 12.dp, bottom = 16.dp),
        )
    }
}

@Composable
private fun SubScreen(title: String, subtitle: String, onBack: () -> Unit, content: @Composable () -> Unit) {
    val p = LocalPalette.current
    Column(Modifier.fillMaxSize().background(Background).padding(horizontal = 16.dp).verticalScroll(rememberScrollState())) {
        Row(Modifier.padding(top = 8.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            RoundButton(stringResource(R.string.cd_back), onBack, size = 44.dp) {
                Icon(Icons.Filled.ArrowBack, contentDescription = null, tint = TextPrimary)
            }
            ScreenTitle(title, subtitle, Modifier.padding(start = 6.dp))
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(p.divider))
        Box(Modifier.padding(top = 14.dp)) { content() }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LookContent(vm: MainViewModel) {
    val p = LocalPalette.current
    val selected by vm.themeName.collectAsState()
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // preview of the selected theme
        Tile(Modifier.fillMaxWidth()) {
            Column(Modifier.fillMaxWidth().padding(16.dp)) {
                Text("12:47", color = p.clock, fontSize = 42.sp, fontWeight = FontWeight.Bold)
                Text(stringResource(R.string.preview_station), color = p.label, fontSize = 10.sp, letterSpacing = 3.sp)
                Text(stringResource(R.string.preview_station_name), color = p.station, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                Text(stringResource(R.string.preview_artist), color = p.artist, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Text(stringResource(R.string.preview_title), color = p.title, fontSize = 14.sp)
                Row(Modifier.padding(top = 8.dp).height(26.dp), horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.Bottom) {
                    val hs = listOf(10, 18, 26, 14, 24, 16, 8, 20)
                    for (h in hs) {
                        val color = when {
                            h < 14 -> p.eqLow
                            h < 22 -> p.eqMid
                            else -> p.eqHigh
                        }
                        Box(Modifier.width(18.dp).height(h.dp).background(color))
                    }
                }
            }
        }
        Text(stringResource(R.string.label_themes), color = p.label, fontSize = 11.sp, letterSpacing = 3.sp)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            for (t in Themes) {
                Chip(themeLabel(t.name), t.name == selected, { vm.setTheme(t.name) })
            }
            Chip(stringResource(R.string.theme_custom), selected == CUSTOM_THEME, { vm.setTheme(CUSTOM_THEME) })
        }
        if (selected == CUSTOM_THEME) CustomThemeEditor(vm)
        Text(
            stringResource(R.string.theme_note),
            color = p.label, fontSize = 12.sp,
        )
        val showVinyl by vm.showVinyl.collectAsState()
        Text(stringResource(R.string.label_vinyl), color = p.label, fontSize = 11.sp, letterSpacing = 3.sp)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip(stringResource(R.string.vinyl_show), showVinyl, { vm.setShowVinyl(true) })
            Chip(stringResource(R.string.vinyl_hide), !showVinyl, { vm.setShowVinyl(false) })
        }
        Text(
            stringResource(R.string.vinyl_note),
            color = p.label, fontSize = 12.sp,
        )
        val eqStyle by vm.eqStyle.collectAsState()
        val eqNames = listOf(R.string.eq_0, R.string.eq_1, R.string.eq_2, R.string.eq_3, R.string.eq_4, R.string.eq_5, R.string.eq_6)
        Text(stringResource(R.string.label_eq), color = p.label, fontSize = 11.sp, letterSpacing = 3.sp)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            eqNames.forEachIndexed { i, id -> Chip(stringResource(id), eqStyle == i, { vm.setEqStyle(i) }) }
        }
        Text(
            stringResource(R.string.eq_note),
            color = p.label, fontSize = 12.sp,
        )
    }
}

@Composable
private fun WeatherContent(vm: MainViewModel) {
    val p = LocalPalette.current
    val ui by vm.weather.collectAsState()
    val context = LocalContext.current
    var city by remember { mutableStateOf(vm.weatherQuery()) }
    var lat by remember { mutableStateOf("") }
    var lon by remember { mutableStateOf("") }
    var label by remember { mutableStateOf("") }
    var pasteNote by remember { mutableStateOf("") }
    val locationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) vm.useMyLocation() else vm.locationDenied()
    }
    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedTextColor = TextPrimary,
        unfocusedTextColor = TextPrimary,
        cursorColor = p.accent,
        focusedBorderColor = p.accent,
        unfocusedBorderColor = p.frame,
        focusedLabelColor = p.accent,
    )
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        OutlinedTextField(
            value = city,
            onValueChange = { city = it },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            label = { Text(stringResource(R.string.weather_city), color = p.label) },
            placeholder = { Text(stringResource(R.string.weather_city_hint), color = p.label) },
            shape = RoundedCornerShape(14.dp),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { vm.setWeatherPlace(city) }),
            colors = fieldColors,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ActionButton(stringResource(R.string.btn_save), { vm.setWeatherPlace(city) }, filled = true, enabled = !ui.busy)
            ActionButton(stringResource(R.string.btn_weather_off), {
                city = ""
                vm.setWeatherPlace("")
            })
        }
        if (ui.places.isNotEmpty()) {
            Text(stringResource(R.string.wx_pick), color = p.accent, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            for (place in ui.places) {
                val shape = RoundedCornerShape(12.dp)
                Text(
                    place.label,
                    color = TextPrimary,
                    fontSize = 15.sp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(shape)
                        .border(1.5.dp, p.frame, shape)
                        .clickable(role = Role.Button) {
                            city = place.name
                            vm.choosePlace(place)
                        }
                        .padding(14.dp),
                )
            }
        }
        val info = ui.info
        if (info != null) {
            Tile(Modifier.fillMaxWidth()) {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    WeatherIcon(info.code, info.isDay, Modifier.size(64.dp))
                    Column {
                        Text(info.temperature.toString() + "°", color = p.clock, fontSize = 32.sp, fontWeight = FontWeight.Bold)
                        Text(info.city, color = TextCity, fontSize = 15.sp)
                    }
                }
            }
        }
        if (ui.message.isNotEmpty()) Text(ui.message, color = p.label, fontSize = 13.sp)

        Text(stringResource(R.string.wx_coords_title), color = p.label, fontSize = 11.sp, letterSpacing = 3.sp, modifier = Modifier.padding(top = 8.dp))
        Text(stringResource(R.string.wx_coords_hint), color = p.label, fontSize = 12.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = lat,
                onValueChange = { lat = it },
                modifier = Modifier.weight(1f),
                singleLine = true,
                label = { Text(stringResource(R.string.wx_lat), color = p.label) },
                shape = RoundedCornerShape(14.dp),
                colors = fieldColors,
            )
            OutlinedTextField(
                value = lon,
                onValueChange = { lon = it },
                modifier = Modifier.weight(1f),
                singleLine = true,
                label = { Text(stringResource(R.string.wx_lon), color = p.label) },
                shape = RoundedCornerShape(14.dp),
                colors = fieldColors,
            )
        }
        OutlinedTextField(
            value = label,
            onValueChange = { label = it },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            label = { Text(stringResource(R.string.wx_label), color = p.label) },
            shape = RoundedCornerShape(14.dp),
            colors = fieldColors,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ActionButton(stringResource(R.string.btn_paste), {
                val clip = (context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager).primaryClip
                val text = clip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
                val pair = GeoTools.parsePair(text)
                if (pair != null) {
                    lat = pair.first.toString()
                    lon = pair.second.toString()
                    pasteNote = ""
                } else {
                    pasteNote = context.getString(R.string.wx_paste_bad)
                }
            })
            ActionButton(stringResource(R.string.btn_save_coords), { vm.setWeatherCoords(lat, lon, label) }, filled = true, enabled = !ui.busy)
        }
        if (pasteNote.isNotEmpty()) Text(pasteNote, color = p.accent, fontSize = 12.sp)

        ActionButton(stringResource(R.string.btn_my_location), {
            val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
            if (granted) vm.useMyLocation() else locationPermission.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
        }, modifier = Modifier.fillMaxWidth(), enabled = !ui.busy)
        Text(stringResource(R.string.wx_loc_note), color = p.label, fontSize = 12.sp)
        Text(
            stringResource(R.string.weather_credit),
            color = p.label, fontSize = 12.sp,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SleepContent(vm: MainViewModel) {
    val p = LocalPalette.current
    val left by vm.sleepLeft.collectAsState()
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        val remaining = left
        if (remaining != null) {
            val m = remaining / 60
            val s = remaining % 60
            Text(stringResource(R.string.sleep_left, m, s), color = p.accent, fontSize = 18.sp, fontWeight = FontWeight.Medium)
            ActionButton(stringResource(R.string.btn_sleep_cancel), { vm.cancelSleepTimer() })
        } else {
            Text(stringResource(R.string.sleep_hint), color = p.label, fontSize = 13.sp)
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            for (min in listOf(15, 30, 45, 60, 90, 120)) {
                Chip(stringResource(R.string.minutes_fmt, min), false, { vm.startSleepTimer(min) })
            }
        }
    }
}

@Composable
private fun AboutContent(vm: MainViewModel) {
    val p = LocalPalette.current
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            OrbitLogo()
        }
        Text(stringResource(R.string.about_title), color = TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Text(stringResource(R.string.about_version, BuildConfig.VERSION_NAME), color = p.label, fontSize = 13.sp)
        val up by vm.update.collectAsState()
        val uriHandler = LocalUriHandler.current
        ActionButton(stringResource(R.string.btn_check_update), { vm.checkUpdate() }, enabled = !up.busy)
        if (up.message.isNotEmpty()) {
            Text(
                up.message,
                color = if (up.newVersion != null) p.accent else p.label,
                fontSize = 14.sp,
                fontWeight = if (up.newVersion != null) FontWeight.Medium else FontWeight.Normal,
            )
        }
        if (up.newVersion != null) {
            ActionButton(stringResource(R.string.btn_download_update), { uriHandler.openUri(UpdateApi.DOWNLOAD_PAGE) }, filled = true)
        }
        Text(stringResource(R.string.up_note), color = p.label, fontSize = 12.sp)
        Text(
            stringResource(R.string.about_author),
            color = TextPrimary, fontSize = 14.sp,
        )
        Text(
            stringResource(R.string.about_ai),
            color = TextPrimary, fontSize = 14.sp,
        )
        Text(
            stringResource(R.string.about_thanks),
            color = TextPrimary, fontSize = 14.sp,
        )
        Text(stringResource(R.string.about_ext_label), color = p.label, fontSize = 11.sp, letterSpacing = 3.sp, modifier = Modifier.padding(top = 6.dp))
        for (line in listOf(
            "AndroidX Media3, Jetpack Compose, Kotlin: Apache-2.0",
            "OkHttp: Apache-2.0",
            stringResource(R.string.about_ext_stations),
            stringResource(R.string.about_ext_weather),
            stringResource(R.string.about_ext_icons),
        )) {
            Text("• " + line, color = p.label, fontSize = 13.sp)
        }
    }
}

@Composable
private fun OrbitLogo() {
    val p = LocalPalette.current
    val phrase = "tkiedrowicz.pl     CHOJNICE     "
    val progress by rememberInfiniteTransition(label = "orbit").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(16000, easing = LinearEasing), RepeatMode.Restart),
        label = "orbitProgress",
    )
    Box(Modifier.size(232.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val inset = 22.dp.toPx()
            val radius = 42.dp.toPx()
            val rect = android.graphics.RectF(inset, inset, size.width - inset, size.height - inset)
            val path = android.graphics.Path()
            path.addRoundRect(rect, radius, radius, android.graphics.Path.Direction.CW)
            val measure = android.graphics.PathMeasure(path, false)
            val perimeter = measure.length
            val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
            paint.color = p.accent.toArgb()
            paint.textSize = 18.sp.toPx()
            paint.typeface = android.graphics.Typeface.DEFAULT_BOLD
            paint.textAlign = android.graphics.Paint.Align.CENTER
            val phraseWidth = paint.measureText(phrase)
            val repeats = maxOf(1, floor(perimeter / phraseWidth).toInt())
            val text = phrase.repeat(repeats)
            val widths = FloatArray(text.length) { paint.measureText(text[it].toString()) }
            val total = widths.sum()
            val k = perimeter / total
            paint.textScaleX = k
            val pos = FloatArray(2)
            val tan = FloatArray(2)
            var x = 0f
            drawIntoCanvas { c ->
                val canvas = c.nativeCanvas
                for (i in text.indices) {
                    val w = widths[i] * k
                    val ch = text[i]
                    if (ch != ' ') {
                        var d = (progress * perimeter + x + w / 2f) % perimeter
                        if (d < 0f) d += perimeter
                        measure.getPosTan(d, pos, tan)
                        val angle = Math.toDegrees(Math.atan2(tan[1].toDouble(), tan[0].toDouble())).toFloat()
                        canvas.save()
                        canvas.translate(pos[0], pos[1])
                        canvas.rotate(angle)
                        canvas.drawText(ch.toString(), 0f, 0f, paint)
                        canvas.restore()
                    }
                    x += w
                }
            }
        }
        Image(
            painter = painterResource(R.drawable.logo_radio_wilma),
            contentDescription = "Radio Wilma",
            modifier = Modifier.size(160.dp).clip(RoundedCornerShape(28.dp)),
        )
    }
}

@Composable
fun themeLabel(name: String): String = stringResource(
    when (name) {
        "Bursztynowy" -> R.string.theme_amber
        "Zielony retro" -> R.string.theme_green
        "Biało-szary" -> R.string.theme_white
        "Czerwony" -> R.string.theme_red
        CUSTOM_THEME -> R.string.theme_custom
        else -> R.string.theme_blue
    }
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LanguageContent(vm: MainViewModel) {
    val p = LocalPalette.current
    val context = LocalContext.current
    val current = vm.language()
    val options = listOf(
        "" to stringResource(R.string.language_system),
        "pl" to stringResource(R.string.language_pl),
        "en" to stringResource(R.string.language_en),
    )
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            for ((code, label) in options) {
                Chip(label, code == current, {
                    if (code != current) {
                        vm.setLanguage(code)
                        (context as? android.app.Activity)?.recreate()
                    }
                })
            }
        }
        Text(stringResource(R.string.language_note), color = p.label, fontSize = 12.sp)
    }
}
