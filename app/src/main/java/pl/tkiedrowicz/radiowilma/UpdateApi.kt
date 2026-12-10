// Radio Wilma Android - author: Sir Williams, license GNU GPL v3.
// The code was written with the help of an AI assistant (Claude, Anthropic).
package pl.tkiedrowicz.radiowilma

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

/** Checks the newest release of the app on GitHub (public API, no key). Used only when the user taps the button. */
object UpdateApi {
    private const val LATEST_URL = "https://api.github.com/repos/sirwilliams77/radio-wilma-android/releases/latest"

    /** Page with the download and the installation instructions. */
    const val DOWNLOAD_PAGE = "https://tkiedrowicz.pl/projects/wilma-android.html"

    private val client = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build()

    /** Version of the newest release without the leading "v" (e.g. "1.3.1"); throws when it cannot be read. */
    suspend fun latestVersion(): String = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url(LATEST_URL)
            .header("User-Agent", RadioBrowserApi.USER_AGENT)
            .header("Accept", "application/vnd.github+json")
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException("HTTP " + response.code)
            val body = response.body?.string() ?: throw IOException("Empty response")
            JSONObject(body).getString("tag_name").trim().removePrefix("v").removePrefix("V")
        }
    }

    /** True when [latest] is a higher version than [current]; compares the numbers separated by dots. */
    fun isNewer(latest: String, current: String): Boolean {
        fun parts(v: String) = v.split('.').map { p -> p.takeWhile { it.isDigit() }.toIntOrNull() ?: 0 }
        val a = parts(latest)
        val b = parts(current)
        for (i in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrElse(i) { 0 }
            val y = b.getOrElse(i) { 0 }
            if (x != y) return x > y
        }
        return false
    }
}
