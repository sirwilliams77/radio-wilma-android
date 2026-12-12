package pl.tkiedrowicz.radiowilma

/**
 * Station list in the yoRadio / Radio Wilma (ESP32) text format:
 * one station per line, columns separated by a TAB: name, address, volume offset (always 0 here).
 * The reader is tolerant, like the one in the radio's web panel: it also understands ; and , separators,
 * quotes, a UTF-8 BOM, invisible characters and a bare address.
 */
data class CsvRow(
    val name: String,
    val url: String,
    /** 0 = ok, 1 = no name, 2 = bad address. */
    val err: Int = 0,
    /** 0 = none, 1 = same address already in the list, 2 = repeated in the file, 3 = a station with this name is already in the list (other address). */
    val dup: Int = 0,
    val hls: Boolean = false,
    val playlist: Boolean = false,
    val spaceFixed: Boolean = false,
    val selected: Boolean = false,
)

object StationCsv {
    private val ZW = Regex("[​-‍⁠﻿ ]")
    private val BREAKS = Regex("[\t\r\n]+")
    private val SEMI_WITH_VOLUME = Regex("^(.*?)[;,]\\s*\"?(https?://.*?)\"?[;,]\\s*-?\\d+\\s*$", RegexOption.IGNORE_CASE)
    private val SEMI = Regex("^(.*?)[;,]\\s*\"?(https?://.*?)\"?\\s*$", RegexOption.IGNORE_CASE)
    private val HTTP = Regex("^https?://.+", RegexOption.IGNORE_CASE)

    private fun clean(s: String?): String = (s ?: "").replace(ZW, "").replace(BREAKS, " ").trim()

    /** The file content for the given stations. */
    fun write(stations: List<Station>): String =
        stations.joinToString(separator = "\n", postfix = "\n") { clean(it.name) + "\t" + clean(it.url) + "\t0" }
            .let { if (stations.isEmpty()) "" else it }

    fun parse(text: String): List<CsvRow> {
        val rows = ArrayList<CsvRow>()
        for (raw in text.removePrefix("﻿").lines()) {
            val line = raw.replace(ZW, "")
            if (line.isBlank()) continue
            var name: String
            var url: String
            val cols = line.split('\t')
            if (cols.size >= 2) {
                name = cols[0]
                url = cols[1]
            } else {
                val m = SEMI_WITH_VOLUME.find(line) ?: SEMI.find(line)
                if (m != null) {
                    name = m.groupValues[1]
                    url = m.groupValues[2]
                } else if (HTTP.matches(line.trim())) {
                    url = line.trim()
                    name = hostOf(url)
                } else {
                    name = line
                    url = ""
                }
            }
            name = clean(name).trim('"').trim()
            url = clean(url).trim('"')
            // Junk left by some exporters, e.g.  http://host:8000/";  -> a quote ends the address.
            url = url.substringBefore('"').trimEnd(';', ',').trim()
            var spaceFixed = false
            if (url.contains(' ')) {
                url = url.replace(" ", "%20")
                spaceFixed = true
            }
            val err = when {
                name.isEmpty() -> 1
                !HTTP.matches(url) -> 2
                else -> 0
            }
            val low = url.lowercase()
            rows.add(
                CsvRow(
                    name = name,
                    url = url,
                    err = err,
                    hls = err == 0 && Regex("\\.m3u8(\\?|$)").containsMatchIn(low),
                    playlist = err == 0 && Regex("\\.(m3u|pls)(\\?|$)").containsMatchIn(low),
                    spaceFixed = spaceFixed && err == 0,
                ),
            )
        }
        return rows
    }

    private fun hostOf(url: String): String =
        url.substringAfter("://").substringBefore('/').substringBefore('?').substringBefore(':').ifBlank { url }

    /** Address without the parts that do not change the stream: scheme, default port, trailing slash, case. */
    fun urlKey(url: String): String =
        url.trim().lowercase().removePrefix("https://").removePrefix("http://")
            .replaceFirst(":80/", "/").replaceFirst(":443/", "/").removeSuffix(":80").removeSuffix(":443").trimEnd('/')

    /** Name reduced to letters and digits, so "Radio ZET" and "RADIO-ZET" match. */
    fun nameKey(name: String): String = name.lowercase().filter { it.isLetterOrDigit() }

    /**
     * Marks duplicates (by address, ignoring case) and the rows that are ticked by default.
     * In "add" mode the stations already on the list are skipped; in "replace" mode only repeats inside the file.
     */
    fun prepare(rows: List<CsvRow>, existing: List<Station>, append: Boolean): List<CsvRow> {
        val have = if (append) existing.map { urlKey(it.url) }.toHashSet() else HashSet<String>()
        val haveNames = if (append) existing.map { nameKey(it.name) }.toHashSet() else HashSet<String>()
        val seen = HashSet<String>()
        return rows.map { r ->
            if (r.err != 0) return@map r.copy(dup = 0, selected = false)
            val k = urlKey(r.url)
            val dup = when {
                k in have -> 1
                k in seen -> 2
                nameKey(r.name) in haveNames -> 3
                else -> 0
            }
            seen.add(k)
            r.copy(dup = dup, selected = dup == 0)
        }
    }

    /** Builds the new list. Stations that keep their address keep their id (and so their logo). */
    fun build(selected: List<CsvRow>, existing: List<Station>, append: Boolean): List<Station> {
        val byUrl = existing.associateBy { urlKey(it.url) }
        val used = HashSet<String>()
        val result = ArrayList<Station>()
        if (append) {
            result.addAll(existing)
            existing.forEach { used.add(it.id) }
        }
        for (r in selected) {
            val old = byUrl[urlKey(r.url)]
            val id = old?.id ?: ("url:" + r.url)
            if (!used.add(id)) continue
            result.add(
                old?.copy(name = r.name) ?: Station(id = id, name = r.name, url = r.url),
            )
        }
        return result
    }
}
