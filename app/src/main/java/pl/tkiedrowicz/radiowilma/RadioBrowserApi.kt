// Radio Wilma Android - author: Sir Williams, license GNU GPL v3.
// The code was written with the help of an AI assistant (Claude, Anthropic).
package pl.tkiedrowicz.radiowilma

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.text.Normalizer
import java.io.IOException
import java.util.concurrent.TimeUnit

/** Station search in the community catalogue https://www.radio-browser.info (public API, no key). */
object RadioBrowserApi {
    const val USER_AGENT = "RadioWilmaAndroid/1.0"

    private val client = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .build()

    // Several mirrors: the next one is tried when a server does not answer.
    private val servers = listOf(
        "https://de1.api.radio-browser.info",
        "https://nl1.api.radio-browser.info",
        "https://at1.api.radio-browser.info",
    )

    /**
     * @param name part of the station name (may be empty)
     * @param countryCode e.g. "PL", empty/null = all countries
     * @param tag genre, e.g. "jazz", empty/null = any
     * @param minBitrate 0 = any
     */
    suspend fun search(name: String, countryCode: String?, tag: String?, minBitrate: Int): List<Station> =
        withContext(Dispatchers.IO) {
            var last: Exception? = null
            for (base in servers) {
                try {
                    val url = base.toHttpUrl().newBuilder()
                        .addPathSegments("json/stations/search")
                        .addQueryParameter("limit", "40")
                        .addQueryParameter("hidebroken", "true")
                        .addQueryParameter("lastcheckok", "1")
                        .addQueryParameter("order", "clickcount")
                        .addQueryParameter("reverse", "true")
                    if (name.isNotBlank()) url.addQueryParameter("name", name.trim())
                    if (!countryCode.isNullOrBlank()) url.addQueryParameter("countrycode", countryCode)
                    if (!tag.isNullOrBlank()) url.addQueryParameter("tag", tag)
                    if (minBitrate > 0) url.addQueryParameter("bitrateMin", minBitrate.toString())
                    val request = Request.Builder().url(url.build()).header("User-Agent", USER_AGENT).build()
                    client.newCall(request).execute().use { response ->
                        if (!response.isSuccessful) throw IOException("HTTP " + response.code)
                        val body = response.body?.string() ?: "[]"
                        return@withContext parse(body)
                    }
                } catch (e: Exception) {
                    last = e
                }
            }
            throw last ?: IOException("Brak połączenia z katalogiem stacji")
        }

    /** What the catalogue knows about a station (used to fill the logo and the details of stations added by hand or from a file). */
    data class CatalogInfo(
        val name: String,
        val favicon: String,
        val bitrate: Int,
        val codec: String,
        val country: String,
        val tags: String,
    )

    private fun toInfo(o: JSONObject) = CatalogInfo(
        name = o.optString("name").trim(),
        favicon = o.optString("favicon").trim().let { if (it.startsWith("http")) it else "" },
        bitrate = o.optInt("bitrate"),
        codec = o.optString("codec").trim(),
        country = o.optString("countrycode").trim(),
        tags = o.optString("tags").trim(),
    )

    /** GET on one of the mirrors (the next one is tried when a server does not answer); null when none answered. */
    private suspend fun getArray(path: String, params: List<Pair<String, String>>): JSONArray? = withContext(Dispatchers.IO) {
        for (base in servers) {
            try {
                val b = base.toHttpUrl().newBuilder().addPathSegments(path)
                params.forEach { b.addQueryParameter(it.first, it.second) }
                val request = Request.Builder().url(b.build()).header("User-Agent", USER_AGENT).build()
                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) throw IOException("HTTP " + response.code)
                    return@withContext JSONArray(response.body?.string() ?: "[]")
                }
            } catch (e: Exception) {
                // try the next mirror
            }
        }
        null
    }

    /** Catalogue record by station UUID. */
    suspend fun infoByUuid(uuid: String): CatalogInfo? {
        val arr = getArray("json/stations/byuuid", listOf("uuids" to uuid)) ?: return null
        return if (arr.length() == 0) null else toInfo(arr.getJSONObject(0))
    }

    /** Catalogue record of the station with the same stream address (the entered or the resolved one). */
    suspend fun infoByUrl(streamUrl: String): CatalogInfo? {
        val key = StationCsv.urlKey(streamUrl)
        val arr = getArray("json/stations/byurl", listOf("url" to streamUrl)) ?: return null
        val hits = (0 until arr.length()).map { arr.getJSONObject(it) }.filter {
            StationCsv.urlKey(it.optString("url")) == key || StationCsv.urlKey(it.optString("url_resolved")) == key
        }
        val best = hits.firstOrNull { it.optString("favicon").startsWith("http") } ?: hits.firstOrNull()
        return best?.let { toInfo(it) }
    }

    private val STOP = setOf("radio", "fm", "pl", "online", "stream", "live", "stacja", "internetowe", "www")

    /** Name reduced to its meaningful words (lower case, no accents, no "radio" / "fm"). */
    private fun coreWords(name: String): Set<String> {
        val plain = Normalizer.normalize(name.lowercase().replace('ł', 'l'), Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "")
        val all = plain.split(Regex("[^a-z0-9]+")).filter { it.isNotEmpty() }
        val core = all.filter { it !in STOP }
        return (if (core.isEmpty()) all else core).toSet()
    }

    private fun nameScore(a: Set<String>, b: Set<String>): Double {
        if (a.isEmpty() || b.isEmpty()) return 0.0
        if (a == b) return 1.0
        return a.intersect(b).size.toDouble() / a.union(b).size
    }

    /**
     * Catalogue record found by the station name: the best match (same meaningful words, or most of them), Polish
     * stations first. Broken streams are included, they still have a logo. The logo comes from the best match that has one.
     * Returns the record with its score (1.0 = same name).
     */
    suspend fun infoByName(name: String): Pair<CatalogInfo, Double>? {
        val want = coreWords(name)
        if (want.isEmpty() || want.all { it.length < 2 }) return null
        val query = name.trim()
        val found = ArrayList<CatalogInfo>()
        for (country in listOf("PL", null)) {
            val params = ArrayList<Pair<String, String>>()
            params += "name" to query
            params += "limit" to "80"
            params += "order" to "clickcount"
            params += "reverse" to "true"
            if (country != null) params += "countrycode" to country
            val arr = getArray("json/stations/search", params) ?: continue
            for (k in 0 until arr.length()) found += toInfo(arr.getJSONObject(k))
            if (found.any { nameScore(want, coreWords(it.name)) >= 1.0 }) break
        }
        val scored = found.map { it to nameScore(want, coreWords(it.name)) }.filter { it.second >= 0.6 }
        if (scored.isEmpty()) return null
        val top = scored.maxOf { it.second }
        val best = scored.first { it.second == top }
        val withLogo = scored.firstOrNull { it.second == top && it.first.favicon.isNotBlank() }
        return (withLogo?.first ?: best.first) to top
    }

    /** Downloads a small image (max 2 MB); http addresses are retried over https when they fail. */
    suspend fun downloadImage(address: String): ByteArray? = withContext(Dispatchers.IO) {
        val candidates = if (address.startsWith("http://")) listOf(address, "https://" + address.removePrefix("http://")) else listOf(address)
        for (u in candidates) {
            try {
                val request = Request.Builder().url(u).header("User-Agent", USER_AGENT).build()
                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) return@use
                    val body = response.body ?: return@use
                    if (body.contentLength() > 2_000_000) return@use
                    val bytes = body.bytes()
                    if (bytes.size in 1..2_000_000) return@withContext bytes
                }
            } catch (e: Exception) {
                // next candidate
            }
        }
        null
    }

    private fun parse(json: String): List<Station> {
        val arr = JSONArray(json)
        val out = ArrayList<Station>()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val resolved = o.optString("url_resolved").ifBlank { o.optString("url") }
            val name = o.optString("name").trim()
            if (resolved.isBlank() || name.isBlank()) continue
            // Same filter as Radio Wilma 4.0: HLS and playlists are skipped (they carry no song titles).
            val low = resolved.lowercase()
            if (o.optInt("hls") != 0 || low.contains(".m3u") || low.contains(".pls") || low.contains(".asx")) continue
            out += Station(
                id = o.optString("stationuuid").ifBlank { resolved },
                name = name,
                url = resolved,
                country = o.optString("countrycode"),
                tags = o.optString("tags"),
                bitrate = o.optInt("bitrate"),
                codec = o.optString("codec"),
                favicon = o.optString("favicon").trim().let { if (it.startsWith("http")) it else "" },
            )
        }
        return out
    }
}
