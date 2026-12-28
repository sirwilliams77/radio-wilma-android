// Radio Wilma Android - author: Sir Williams, license GNU GPL v3.
// The code was written with the help of an AI assistant (Claude, Anthropic).
package pl.tkiedrowicz.radiowilma.ui

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import pl.tkiedrowicz.radiowilma.SpectrumBus
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

/** Number of drawing styles; the numbers are the same as in the Radio Wilma devices (web panel: Wygląd, Styl equalizera). */
const val EQ_STYLE_COUNT = 7
const val EQ_STYLE_DEFAULT = 3

private const val BANDS = SpectrumBus.BANDS

private class EqState {
    val levels = FloatArray(BANDS)
    val peaks = FloatArray(BANDS)
    val hold = IntArray(BANDS)
    var tick by mutableStateOf(0)
}

/**
 * The analyser. The levels come from the real sound of the station (SpectrumProcessor in the player). Only when the
 * stream has a format that cannot be analysed the bars are animated for decoration.
 * Styles: 0 segments, 1 smooth bars, 2 thin needles, 3 mirror, 4 dots, 5 wave, 6 segments in the accent colour.
 */
@Composable
fun Equalizer(style: Int, playing: Boolean, modifier: Modifier = Modifier) {
    val p = LocalPalette.current
    val st = remember { EqState() }
    val playingNow by rememberUpdatedState(playing)
    LaunchedEffect(Unit) {
        val zero = FloatArray(BANDS)
        val fake = FloatArray(BANDS) { 0.1f }
        var frame = 0
        while (true) {
            val target: FloatArray = when {
                !playingNow -> zero
                SpectrumBus.isLive() -> SpectrumBus.bands
                !SpectrumBus.supported -> {
                    if (frame % 3 == 0) for (i in fake.indices) fake[i] = 0.1f + Random.nextFloat() * 0.9f
                    fake
                }
                else -> zero
            }
            frame++
            var changed = false
            for (i in 0 until BANDS) {
                val t = if (i < target.size) target[i] else 0f
                var v = st.levels[i]
                v += (t - v) * (if (t > v) 0.7f else 0.16f)
                if (v < 0.004f) v = 0f
                if (v != st.levels[i]) changed = true
                st.levels[i] = v
                if (v >= st.peaks[i]) {
                    st.peaks[i] = v
                    st.hold[i] = 14
                } else if (st.hold[i] > 0) {
                    st.hold[i]--
                } else {
                    val np = max(v, st.peaks[i] - 0.025f)
                    if (np != st.peaks[i]) changed = true
                    st.peaks[i] = np
                }
            }
            if (changed) st.tick++
            delay(33)
        }
    }
    Canvas(modifier) {
        st.tick // reading it here redraws the canvas after every update
        drawEqualizer(style, st.levels, st.peaks, p)
    }
}

private fun DrawScope.drawEqualizer(style: Int, lv: FloatArray, pk: FloatArray, p: WilmaPalette) {
    if (size.width <= 0f || size.height <= 0f) return
    when (style) {
        1 -> drawBars(lv, pk, p)
        2 -> drawNeedles(lv, pk, p)
        3 -> drawMirror(lv, p)
        4 -> drawDots(lv, pk, p)
        5 -> drawWave(lv, p)
        6 -> drawSegments(lv, pk, p, true)
        else -> drawSegments(lv, pk, p, false)
    }
}

private fun gradAt(f: Float, p: WilmaPalette): Color =
    if (f < 0.5f) lerp(p.eqLow, p.eqMid, (f * 2f).coerceIn(0f, 1f)) else lerp(p.eqMid, p.eqHigh, ((f - 0.5f) * 2f).coerceIn(0f, 1f))

private fun DrawScope.barGeometry(): Pair<Float, Float> {
    val gapF = 0.35f
    val bw = size.width / (BANDS + (BANDS - 1) * gapF)
    return bw to bw * gapF
}

private fun DrawScope.baseLine(p: WilmaPalette): Float {
    val base = size.height - 4.dp.toPx()
    drawRect(p.divider, Offset(0f, base + 2.dp.toPx()), Size(size.width, 1.dp.toPx()))
    return base
}

private fun DrawScope.drawSegments(lv: FloatArray, pk: FloatArray, p: WilmaPalette, accent: Boolean) {
    val base = baseLine(p)
    val (bw, gap) = barGeometry()
    val units = 11
    val step = base / units
    val sh = step * 0.78f
    val acc = p.accent
    val accTop = lerp(acc, Color.White, 0.43f)
    val accPeak = lerp(acc, Color.White, 0.67f)
    for (b in 0 until BANDS) {
        val x = b * (bw + gap)
        val n = (lv[b] * units + 0.5f).toInt().coerceIn(0, units)
        val pn = max(n, (pk[b] * units + 0.5f).toInt().coerceIn(0, units))
        for (s in 0 until n) {
            val color = if (accent) (if (s == n - 1) accTop else acc)
            else if (s >= units - 2) p.eqHigh else if (s >= units - 5) p.eqMid else p.eqLow
            drawRect(color, Offset(x, base - s * step - sh), Size(bw, sh))
        }
        if (pn > 0) {
            val y = max(0f, base - (pn - 1) * step - sh - 3.dp.toPx())
            val color = if (accent) accPeak else if (pn - 1 >= units - 2) p.eqHigh else if (pn - 1 >= units - 5) p.eqMid else p.eqLow
            drawRect(color, Offset(x, y), Size(bw, 2.dp.toPx()))
        }
    }
}

private fun DrawScope.drawBars(lv: FloatArray, pk: FloatArray, p: WilmaPalette) {
    val base = baseLine(p)
    val (bw, gap) = barGeometry()
    val units = 22
    val brush = Brush.verticalGradient(listOf(p.eqHigh, p.eqMid, p.eqLow), startY = 0f, endY = base)
    for (b in 0 until BANDS) {
        val x = b * (bw + gap)
        val h = (lv[b] * units + 0.5f).toInt().coerceIn(0, units) / units.toFloat() * base
        if (h > 0f) drawRect(brush, Offset(x, base - h), Size(bw, h))
        val ph = (pk[b] * units + 0.5f).toInt().coerceIn(0, units) / units.toFloat() * base
        if (ph > 0f) {
            val y = max(0f, base - ph - 3.dp.toPx())
            drawRect(lerp(gradAt(ph / base, p), Color.White, 0.6f), Offset(x, y), Size(bw, 2.dp.toPx()))
        }
    }
}

private fun DrawScope.drawNeedles(lv: FloatArray, pk: FloatArray, p: WilmaPalette) {
    val base = baseLine(p)
    val n = 43
    val gapF = 0.45f
    val nw = size.width / (n + (n - 1) * gapF)
    val ng = nw * gapF
    val acc = p.accent
    val tip = lerp(acc, Color.White, 0.47f)
    val dot = lerp(acc, Color.White, 0.82f)
    for (i in 0 until n) {
        val idx = i / 3
        val nx = min(idx + 1, BANDS - 1)
        val fr = (i % 3) / 3f
        val h = (lv[idx] * (1f - fr) + lv[nx] * fr) * base
        val ph = (pk[idx] * (1f - fr) + pk[nx] * fr) * base
        val x = i * (nw + ng)
        if (h > 0f) {
            drawRect(acc, Offset(x, base - h), Size(nw, h))
            drawRect(tip, Offset(x, base - h), Size(nw, min(h, 2.dp.toPx())))
        }
        if (ph > h + 2.dp.toPx()) drawRect(dot, Offset(x, base - ph - 2.dp.toPx()), Size(nw, 1.5.dp.toPx()))
    }
}

private fun DrawScope.drawMirror(lv: FloatArray, p: WilmaPalette) {
    val (bw, gap) = barGeometry()
    val yc = size.height / 2f
    val half = yc - 2.dp.toPx()
    val units = 10
    val up = Brush.verticalGradient(listOf(p.eqHigh, p.eqMid, p.eqLow), startY = yc - half, endY = yc)
    val down = Brush.verticalGradient(listOf(p.eqLow, p.eqMid, p.eqHigh), startY = yc, endY = yc + half)
    val off = 1.dp.toPx()
    for (b in 0 until BANDS) {
        val x = b * (bw + gap)
        val h = (lv[b] * units + 0.5f).toInt().coerceIn(0, units) / units.toFloat() * half
        if (h > 0f) {
            drawRect(up, Offset(x, yc - off - h), Size(bw, h))
            drawRect(down, Offset(x, yc + off), Size(bw, h), alpha = 0.3f)
        }
    }
    drawRect(p.divider, Offset(0f, yc), Size(size.width, 1.dp.toPx()))
}

private fun DrawScope.drawDots(lv: FloatArray, pk: FloatArray, p: WilmaPalette) {
    val rows = 8
    val cw = size.width / BANDS
    val ch = size.height / rows
    val r = min(cw, ch) * 0.38f
    val off = p.label.copy(alpha = 0.16f)
    for (b in 0 until BANDS) {
        val n = (lv[b] * rows + 0.5f).toInt().coerceIn(0, rows)
        val pn = (pk[b] * rows + 0.5f).toInt().coerceIn(0, rows)
        for (row in 0 until rows) {
            val lit = row < n || (pn > 0 && row + 1 == pn)
            val color = if (lit) (if (row >= 6) p.eqHigh else if (row >= 4) p.eqMid else p.eqLow) else off
            drawCircle(color, r, Offset(cw * (b + 0.5f), size.height - ch * (row + 0.5f)))
        }
    }
}

private fun DrawScope.drawWave(lv: FloatArray, p: WilmaPalette) {
    val base = baseLine(p)
    val steps = (size.width / 3.dp.toPx()).toInt().coerceAtLeast(24)
    val line = Path()
    val area = Path()
    for (k in 0..steps) {
        val x = size.width * k / steps
        val pos = x / size.width * (BANDS - 1)
        val i = min(floor(pos).toInt(), BANDS - 2)
        val t = pos - i
        val sm = t * t * (3f - 2f * t)
        val v = lv[i] + (lv[i + 1] - lv[i]) * sm
        val y = base - v * base
        if (k == 0) {
            line.moveTo(x, y)
            area.moveTo(x, base)
            area.lineTo(x, y)
        } else {
            line.lineTo(x, y)
            area.lineTo(x, y)
        }
    }
    area.lineTo(size.width, base)
    area.close()
    drawPath(area, p.eqLow.copy(alpha = 0.28f))
    drawPath(line, p.eqLow, style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
}
