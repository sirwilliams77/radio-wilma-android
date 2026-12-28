// Radio Wilma Android - author: Sir Williams, license GNU GPL v3.
// The code was written with the help of an AI assistant (Claude, Anthropic).
package pl.tkiedrowicz.radiowilma

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import pl.tkiedrowicz.radiowilma.ui.CUSTOM_THEME
import pl.tkiedrowicz.radiowilma.ui.Themes
import pl.tkiedrowicz.radiowilma.ui.WilmaPalette
import pl.tkiedrowicz.radiowilma.ui.parseThemeCode
import pl.tkiedrowicz.radiowilma.ui.toCode

/** Settings and favourites kept in SharedPreferences. */
class Prefs(context: Context) {
    private val sp = context.getSharedPreferences("wilma", Context.MODE_PRIVATE)

    fun loadFavorites(): List<Station> {
        val raw = sp.getString("favorites", null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                Station(
                    id = o.getString("id"),
                    name = o.getString("name"),
                    url = o.getString("url"),
                    country = o.optString("country"),
                    tags = o.optString("tags"),
                    bitrate = o.optInt("bitrate"),
                    codec = o.optString("codec"),
                )
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun saveFavorites(list: List<Station>) {
        val arr = JSONArray()
        list.forEach { s ->
            arr.put(
                JSONObject()
                    .put("id", s.id)
                    .put("name", s.name)
                    .put("url", s.url)
                    .put("country", s.country)
                    .put("tags", s.tags)
                    .put("bitrate", s.bitrate)
                    .put("codec", s.codec)
            )
        }
        sp.edit().putString("favorites", arr.toString()).apply()
    }

    /** true = a picked logo fills the whole square (cropped), false = the whole logo is visible. */
    var logoFill: Boolean
        get() = sp.getBoolean("logoFill", false)
        set(value) = sp.edit().putBoolean("logoFill", value).apply()

    // ----- alarm clock -----

    fun loadAlarms(): List<Alarm> {
        val raw = sp.getString("alarms", null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                Alarm(
                    id = o.getInt("id"),
                    hour = o.getInt("hour").coerceIn(0, 23),
                    minute = o.getInt("minute").coerceIn(0, 59),
                    days = o.optInt("days", 0),
                    enabled = o.optBoolean("enabled", true),
                    stationId = o.optString("station", ""),
                )
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun saveAlarms(list: List<Alarm>) {
        val arr = JSONArray()
        list.forEach { a ->
            arr.put(
                JSONObject()
                    .put("id", a.id).put("hour", a.hour).put("minute", a.minute)
                    .put("days", a.days).put("enabled", a.enabled).put("station", a.stationId)
            )
        }
        sp.edit().putString("alarms", arr.toString()).apply()
    }

    var alarmSettings: AlarmSettings
        get() = AlarmSettings(sp.getBoolean("alarmRamp", true), sp.getInt("alarmSnooze", 10))
        set(v) = sp.edit().putBoolean("alarmRamp", v.ramp).putInt("alarmSnooze", v.snoozeMinutes).apply()

    var themeName: String
        get() = sp.getString("theme", "Niebieski") ?: "Niebieski"
        set(value) = sp.edit().putString("theme", value).apply()

    /** Colours of the custom theme as a theme code (WILMA1-...). */
    var customCode: String
        get() = sp.getString("custom_theme", null) ?: Themes[0].toCode()
        set(value) = sp.edit().putString("custom_theme", value).apply()

    /** The ready-made theme that the custom one was started from ("Reset" goes back to it). */
    var customBase: String
        get() = sp.getString("custom_base", "Niebieski") ?: "Niebieski"
        set(value) = sp.edit().putString("custom_base", value).apply()

    val customPalette: WilmaPalette
        get() = (parseThemeCode(customCode) ?: Themes[0]).copy(name = CUSTOM_THEME)

    /** Show the vinyl and the equaliser tile on the main screen (off = a bigger station and "now playing"). */
    var showVinyl: Boolean
        get() = sp.getBoolean("show_vinyl", true)
        set(value) = sp.edit().putBoolean("show_vinyl", value).apply()

    /** Equaliser drawing style 0..6 (the same numbers as in the Radio Wilma devices); 3 = mirror. */
    var eqStyle: Int
        get() = sp.getInt("eq_style", 3).coerceIn(0, 6)
        set(value) = sp.edit().putInt("eq_style", value.coerceIn(0, 6)).apply()

    /** App language: "pl" (default), "en", or "" = follow the system language. */
    var language: String
        get() = sp.getString("language", "pl") ?: "pl"
        set(value) = sp.edit().putString("language", value).apply()

    var lastStationId: String
        get() = sp.getString("lastStation", "") ?: ""
        set(value) = sp.edit().putString("lastStation", value).apply()

    /** City typed by the user for the weather tile (empty = weather off). */
    var weatherQuery: String
        get() = sp.getString("weatherQuery", "") ?: ""
        set(value) = sp.edit().putString("weatherQuery", value).apply()

    fun loadGeoPoint(): GeoPoint? {
        val name = sp.getString("geoName", null) ?: return null
        val lat = sp.getString("geoLat", null)?.toDoubleOrNull() ?: return null
        val lon = sp.getString("geoLon", null)?.toDoubleOrNull() ?: return null
        return GeoPoint(name, lat, lon)
    }

    fun saveGeoPoint(p: GeoPoint?) {
        val e = sp.edit()
        if (p == null) {
            e.remove("geoName").remove("geoLat").remove("geoLon")
        } else {
            e.putString("geoName", p.name).putString("geoLat", p.lat.toString()).putString("geoLon", p.lon.toString())
        }
        e.apply()
    }
}
