// Radio Wilma Android - author: Sir Williams, license GNU GPL v3.
// The code was written with the help of an AI assistant (Claude, Anthropic).
package pl.tkiedrowicz.radiowilma

import android.net.Uri
import java.text.Normalizer
import java.util.Locale

/** A picked image file and the station it was matched to (null = skip). */
data class LogoPick(val uri: Uri, val fileName: String, val stationId: String?)

/** Matches logo file names to station names (the same idea as in the Radio Wilma panel: similarity of the letters). */
object LogoMatch {
    private fun norm(t: String): String {
        val noExt = t.replace(Regex("\\.[A-Za-z0-9]{2,5}$"), "")
        val folded = Normalizer.normalize(noExt.lowercase(Locale.ROOT).replace("ł", "l"), Normalizer.Form.NFD)
            .replace(Regex("\\p{Mn}+"), "")
        return folded.replace(Regex("[^a-z0-9]+"), " ").trim()
    }

    private fun bigrams(t: String): List<String> {
        val s = t.replace(" ", "")
        return (0 until maxOf(0, s.length - 1)).map { s.substring(it, it + 2) }
    }

    fun similarity(a: String, b: String): Double {
        val na = norm(a)
        val nb = norm(b)
        if (na.isEmpty() || nb.isEmpty()) return 0.0
        val sa = na.replace(" ", "")
        val sb = nb.replace(" ", "")
        if (sa == sb) return 1.0
        if (sa.contains(sb) || sb.contains(sa)) return 0.9 * minOf(sa.length, sb.length) / maxOf(sa.length, sb.length) + 0.1
        val x = bigrams(na)
        val y = bigrams(nb).toMutableList()
        if (x.isEmpty() || y.isEmpty()) return 0.0
        var hit = 0
        for (g in x) {
            val k = y.indexOf(g)
            if (k >= 0) {
                hit++
                y.removeAt(k)
            }
        }
        return 2.0 * hit / (x.size + bigrams(nb).size)
    }

    /** Best station for every file; a station is taken by one file only and weak matches are left to the user. */
    fun match(files: List<Pair<Uri, String>>, stations: List<Station>): List<LogoPick> {
        val taken = HashSet<String>()
        return files.map { (uri, name) ->
            var best: Station? = null
            var score = 0.0
            for (s in stations) {
                val v = similarity(name, s.name)
                if (v > score) {
                    score = v
                    best = s
                }
            }
            val chosen = best?.takeIf { score >= 0.35 && it.id !in taken }
            if (chosen != null) taken += chosen.id
            LogoPick(uri, name, chosen?.id)
        }
    }
}
