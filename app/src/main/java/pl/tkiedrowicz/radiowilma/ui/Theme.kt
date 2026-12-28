// Radio Wilma Android - author: Sir Williams, license GNU GPL v3.
// The code was written with the help of an AI assistant (Claude, Anthropic).
package pl.tkiedrowicz.radiowilma.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import pl.tkiedrowicz.radiowilma.Prefs

/** Colours of the screen, the same set of themes as in the web panel of the Radio Wilma devices. */
data class WilmaPalette(
    val name: String,
    val clock: Color,
    val accent: Color,
    val station: Color,
    val title: Color,
    val label: Color,
    val artist: Color,
    val frame: Color,
    val divider: Color,
    val eqLow: Color,
    val eqMid: Color,
    val eqHigh: Color,
    /** Screen background, main text and the softer text (city, info line). Fixed in the ready-made themes. */
    val background: Color = Color(0xFF000000),
    val text: Color = Color(0xFFF5F7FA),
    val textSoft: Color = Color(0xFFDEE2E8),
)

private fun c(hex: Long) = Color(0xFF000000 or hex)

/**
 * The palette that is on the screen now. It is a snapshot state, so every composable that reads
 * [Background], [TextPrimary] or [TextCity] is redrawn when the colours change.
 */
object LiveTheme {
    var palette: WilmaPalette by mutableStateOf(WilmaPalette(
        name = "Niebieski",
        clock = Color(0xFFF5F7FA), accent = Color(0xFF16A8F0), station = Color(0xFF16A8F0), title = Color(0xFF28BAEE),
        label = Color(0xFF969CA6), artist = Color(0xFFF5F7FA), frame = Color(0xFF1678B4), divider = Color(0xFF3A404C),
        eqLow = Color(0xFF2ECC40), eqMid = Color(0xFFFACC15), eqHigh = Color(0xFFEF4444),
    ))
}

val TextPrimary: Color get() = LiveTheme.palette.text
val TextCity: Color get() = LiveTheme.palette.textSoft
val Background: Color get() = LiveTheme.palette.background
val PanelDark: Color
    get() {
        val bg = LiveTheme.palette.background
        return if (bg == Color(0xFF000000)) Color(0xFF0B141B) else lerp(bg, Color.White, 0.07f)
    }

val Themes: List<WilmaPalette> = listOf(
    WilmaPalette(
        name = "Niebieski",
        clock = c(0xF5F7FA), accent = c(0x16A8F0), station = c(0x16A8F0), title = c(0x28BAEE),
        label = c(0x969CA6), artist = c(0xF5F7FA), frame = c(0x1678B4), divider = c(0x3A404C),
        eqLow = c(0x2ECC40), eqMid = c(0xFACC15), eqHigh = c(0xEF4444),
    ),
    WilmaPalette(
        name = "Bursztynowy",
        clock = c(0xF5F7FA), accent = c(0xFFB300), station = c(0xFFB300), title = c(0xFFC94D),
        label = c(0xA89A84), artist = c(0xF5F7FA), frame = c(0x8A6420), divider = c(0x4A3D24),
        eqLow = c(0xFFB300), eqMid = c(0xFF8F00), eqHigh = c(0xFF5A1F),
    ),
    WilmaPalette(
        name = "Zielony retro",
        clock = c(0x7DFF6B), accent = c(0x3DDC84), station = c(0x3DDC84), title = c(0x7DFF6B),
        label = c(0x6F9A6A), artist = c(0xD8FFD2), frame = c(0x2F7A3A), divider = c(0x244A2A),
        eqLow = c(0x3DDC84), eqMid = c(0xB6F542), eqHigh = c(0xF5E642),
    ),
    WilmaPalette(
        name = "Biało-szary",
        clock = c(0xF5F7FA), accent = c(0xCFD3D9), station = c(0xFFFFFF), title = c(0xCFD3D9),
        label = c(0x8A8F98), artist = c(0xF5F7FA), frame = c(0x6A6E75), divider = c(0x3A3D42),
        eqLow = c(0xE6E8EB), eqMid = c(0xB9BDC3), eqHigh = c(0xFFFFFF),
    ),
    WilmaPalette(
        name = "Czerwony",
        clock = c(0xF5F7FA), accent = c(0xFF4D4D), station = c(0xFF4D4D), title = c(0xFF8080),
        label = c(0xA08A8A), artist = c(0xF5F7FA), frame = c(0x8A2F2F), divider = c(0x4A2626),
        eqLow = c(0xFF8080), eqMid = c(0xFF4D4D), eqHigh = c(0xFFFFFF),
    ),
)

fun paletteByName(name: String): WilmaPalette = Themes.firstOrNull { it.name == name } ?: Themes[0]

val LocalPalette = staticCompositionLocalOf { Themes[0] }

// ----- the "Własny" (custom) theme -----

const val CUSTOM_THEME = "Własny"
private const val CODE_PREFIX = "WILMA1"
const val CUSTOM_COLORS = 14

/** The editable colours in the order of the editor and of the theme code. */
fun WilmaPalette.colorList(): List<Color> =
    listOf(background, text, textSoft, clock, accent, station, title, label, artist, frame, divider, eqLow, eqMid, eqHigh)

fun paletteFromColors(name: String, c: List<Color>): WilmaPalette = WilmaPalette(
    name = name,
    background = c[0], text = c[1], textSoft = c[2], clock = c[3], accent = c[4], station = c[5], title = c[6],
    label = c[7], artist = c[8], frame = c[9], divider = c[10], eqLow = c[11], eqMid = c[12], eqHigh = c[13],
)

fun WilmaPalette.withColor(index: Int, color: Color): WilmaPalette {
    val list = colorList().toMutableList()
    list[index] = color
    return paletteFromColors(name, list)
}

fun colorHex(c: Color): String = String.format(java.util.Locale.US, "%06X", c.toArgb() and 0xFFFFFF)

/** "#RRGGBB" or "RRGGBB" (any case) -> colour, otherwise null. */
fun parseHexColor(text: String): Color? {
    val t = text.trim().removePrefix("#")
    if (t.length != 6 || !t.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }) return null
    return Color(0xFF000000 or t.toLong(16))
}

/** The whole theme as one line of text: WILMA1-RRGGBB-... (14 colours). */
fun WilmaPalette.toCode(): String = (listOf(CODE_PREFIX) + colorList().map { colorHex(it) }).joinToString("-")

/** Reads a code made by [toCode]; null when it is not a valid code. */
fun parseThemeCode(text: String): WilmaPalette? {
    val tokens = text.trim().split('-', ' ', '\n', '\r', '\t').filter { it.isNotEmpty() }
    if (tokens.size != CUSTOM_COLORS + 1 || !tokens[0].equals(CODE_PREFIX, ignoreCase = true)) return null
    val colors = tokens.drop(1).map { parseHexColor(it) ?: return null }
    return paletteFromColors(CUSTOM_THEME, colors)
}

/** WCAG contrast ratio of two colours, 1 (the same) .. 21 (black on white). */
fun contrastRatio(a: Color, b: Color): Float {
    val la = a.luminance()
    val lb = b.luminance()
    return (maxOf(la, lb) + 0.05f) / (minOf(la, lb) + 0.05f)
}

/** The palette to show: the ready-made one by name or the user's own theme. */
fun resolvePalette(prefs: Prefs): WilmaPalette =
    if (prefs.themeName == CUSTOM_THEME) prefs.customPalette else paletteByName(prefs.themeName)
