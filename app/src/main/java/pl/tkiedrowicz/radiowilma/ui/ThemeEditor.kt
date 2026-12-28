// Radio Wilma Android - author: Sir Williams, license GNU GPL v3.
// The code was written with the help of an AI assistant (Claude, Anthropic).
package pl.tkiedrowicz.radiowilma.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import pl.tkiedrowicz.radiowilma.MainViewModel
import pl.tkiedrowicz.radiowilma.R

private val ElementNames = listOf(
    R.string.ce_bg, R.string.ce_text, R.string.ce_text2, R.string.ce_clock, R.string.ce_accent,
    R.string.ce_station, R.string.ce_title, R.string.ce_label, R.string.ce_artist, R.string.ce_frame,
    R.string.ce_divider, R.string.ce_eq_low, R.string.ce_eq_mid, R.string.ce_eq_high,
)

/** Indexes (as in [colorList]) of elements that are text or lines on the background and should be visible on it. */
private val MustBeVisible = listOf(1, 2, 3, 4, 5, 6, 8)

/** The editor of the custom theme: a list of colours, a picker, reset, copy and paste of the theme code. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CustomThemeEditor(vm: MainViewModel) {
    val p = LocalPalette.current
    val context = LocalContext.current
    val custom by vm.customPalette.collectAsState()
    val base by vm.customBase.collectAsState()
    var open by rememberSaveable { mutableStateOf(-1) }
    var pasted by remember { mutableStateOf<WilmaPalette?>(null) }
    val names = ElementNames.map { stringResource(it) }
    val colors = custom.colorList()
    val bg = custom.background
    val weak = MustBeVisible.filter { contrastRatio(colors[it], bg) < 2.5f } +
        (if (contrastRatio(custom.label, bg) < 1.8f) listOf(7) else emptyList())

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(stringResource(R.string.label_custom), color = p.label, fontSize = 11.sp, letterSpacing = 3.sp)
        Text(stringResource(R.string.ce_note), color = p.label, fontSize = 12.sp)
        Text(stringResource(R.string.ce_start), color = p.label, fontSize = 12.sp)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            for (t in Themes) {
                Chip(themeLabel(t.name), t.name == base, { vm.setCustomBase(t.name) })
            }
        }
        val shape = RoundedCornerShape(12.dp)
        Column(Modifier.fillMaxWidth().clip(shape).border(1.dp, p.divider, shape)) {
            colors.forEachIndexed { i, c ->
                val selected = open == i
                Row(
                    Modifier
                        .fillMaxWidth()
                        .background(if (selected) p.accent.copy(alpha = 0.10f) else Color.Transparent)
                        .clickable(role = Role.Button) { open = if (selected) -1 else i }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(Modifier.size(26.dp).clip(RoundedCornerShape(7.dp)).background(c).border(1.dp, p.label, RoundedCornerShape(7.dp)))
                    Text(names[i], color = TextPrimary, fontSize = 15.sp, modifier = Modifier.weight(1f))
                    Text("#" + colorHex(c), color = p.label, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
                }
                if (selected) {
                    ColorPicker(c, { vm.setCustomColor(i, it) })
                }
                if (i < colors.size - 1) Box(Modifier.fillMaxWidth().height(1.dp).background(p.divider))
            }
        }
        if (weak.isNotEmpty()) {
            Text(
                stringResource(R.string.ce_low_contrast, weak.joinToString(", ") { names[it] }),
                color = Color(0xFFEF4444), fontSize = 12.sp,
            )
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            ActionButton(stringResource(R.string.ce_reset), { vm.resetCustom() })
            ActionButton(stringResource(R.string.ce_copy), {
                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("Radio Wilma", vm.customCode()))
                Toast.makeText(context, context.getString(R.string.ce_copied), Toast.LENGTH_SHORT).show()
            })
            ActionButton(stringResource(R.string.ce_paste), {
                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                val text = cm.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
                val parsed = parseThemeCode(text)
                if (parsed == null) {
                    Toast.makeText(context, context.getString(R.string.ce_bad_code), Toast.LENGTH_LONG).show()
                } else {
                    pasted = parsed
                }
            })
        }
        Text(custom.toCode(), color = p.label, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
    }

    val toApply = pasted
    if (toApply != null) {
        PasteThemeDialog(
            palette = toApply,
            onApply = {
                vm.applyCustomCode(toApply.toCode())
                pasted = null
            },
            onDismiss = { pasted = null },
        )
    }
}

/** Colour picker: hue / saturation / brightness sliders and a field with the #RRGGBB code. */
@Composable
private fun ColorPicker(color: Color, onChange: (Color) -> Unit) {
    val p = LocalPalette.current
    val init = FloatArray(3).also { android.graphics.Color.colorToHSV(color.toArgb(), it) }
    var h by remember { mutableFloatStateOf(init[0]) }
    var s by remember { mutableFloatStateOf(init[1]) }
    var v by remember { mutableFloatStateOf(init[2]) }
    var hexText by remember { mutableStateOf("#" + colorHex(color)) }

    // the colour changed from outside (reset, a ready-made theme): read it again
    LaunchedEffect(color.toArgb()) {
        val mine = android.graphics.Color.HSVToColor(floatArrayOf(h, s, v))
        if (mine != color.toArgb()) {
            val a = FloatArray(3)
            android.graphics.Color.colorToHSV(color.toArgb(), a)
            h = a[0]; s = a[1]; v = a[2]
        }
        hexText = "#" + colorHex(color)
    }

    fun emit() {
        onChange(Color(android.graphics.Color.HSVToColor(floatArrayOf(h, s, v))))
    }

    val sliderColors = SliderDefaults.colors(
        thumbColor = p.accent,
        activeTrackColor = p.accent,
        inactiveTrackColor = p.divider,
    )
    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp).padding(bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        PickerRow(stringResource(R.string.ce_hue)) {
            Slider(value = h, onValueChange = { h = it; emit() }, valueRange = 0f..359f, colors = sliderColors)
        }
        PickerRow(stringResource(R.string.ce_sat)) {
            Slider(value = s, onValueChange = { s = it; emit() }, valueRange = 0f..1f, colors = sliderColors)
        }
        PickerRow(stringResource(R.string.ce_val)) {
            Slider(value = v, onValueChange = { v = it; emit() }, valueRange = 0f..1f, colors = sliderColors)
        }
        val parsedOk = parseHexColor(hexText) != null
        OutlinedTextField(
            value = hexText,
            onValueChange = { t ->
                hexText = t.uppercase().take(7)
                val c = parseHexColor(hexText)
                if (c != null) {
                    val a = FloatArray(3)
                    android.graphics.Color.colorToHSV(c.toArgb(), a)
                    h = a[0]; s = a[1]; v = a[2]
                    onChange(c)
                }
            },
            modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
            singleLine = true,
            isError = !parsedOk,
            label = { Text(stringResource(R.string.ce_hex), color = p.label) },
            shape = RoundedCornerShape(14.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = TextPrimary,
                unfocusedTextColor = TextPrimary,
                cursorColor = p.accent,
                focusedBorderColor = p.accent,
                unfocusedBorderColor = p.frame,
                focusedLabelColor = p.accent,
            ),
        )
    }
}

@Composable
private fun PickerRow(label: String, slider: @Composable () -> Unit) {
    val p = LocalPalette.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = p.label, fontSize = 12.sp, modifier = Modifier.width(86.dp))
        Box(Modifier.weight(1f)) { slider() }
    }
}

/** Shows the colours of a pasted theme code and asks before it replaces the custom theme. */
@Composable
private fun PasteThemeDialog(palette: WilmaPalette, onApply: () -> Unit, onDismiss: () -> Unit) {
    val p = LocalPalette.current
    val shape = RoundedCornerShape(18.dp)
    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier.fillMaxWidth().clip(shape).background(Background).border(1.5.dp, p.frame, shape).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(stringResource(R.string.ce_apply_title), color = p.accent, fontSize = 13.sp, fontWeight = FontWeight.Bold, letterSpacing = 3.sp)
            Text(stringResource(R.string.ce_apply_text), color = TextPrimary, fontSize = 14.sp)
            // preview: the pasted colours on their own background
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(palette.background)
                    .border(1.5.dp, palette.frame, RoundedCornerShape(12.dp)).padding(12.dp),
            ) {
                Text("12:47", color = palette.clock, fontSize = 30.sp, fontWeight = FontWeight.Bold)
                Text(stringResource(R.string.preview_station), color = palette.label, fontSize = 10.sp, letterSpacing = 3.sp)
                Text(stringResource(R.string.preview_station_name), color = palette.station, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Text(stringResource(R.string.preview_artist), color = palette.artist, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                Text(stringResource(R.string.preview_title), color = palette.title, fontSize = 13.sp)
                Text(stringResource(R.string.preview_station_name), color = palette.text, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
                Row(Modifier.padding(top = 8.dp).height(22.dp), horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.Bottom) {
                    for (hh in listOf(8, 14, 22, 12, 20, 10)) {
                        val col = when {
                            hh < 12 -> palette.eqLow
                            hh < 18 -> palette.eqMid
                            else -> palette.eqHigh
                        }
                        Box(Modifier.width(16.dp).height(hh.dp).background(col))
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ActionButton(stringResource(R.string.btn_cancel), onDismiss, modifier = Modifier.weight(1f))
                ActionButton(stringResource(R.string.ce_apply), onApply, filled = true, modifier = Modifier.weight(1f))
            }
        }
    }
}
