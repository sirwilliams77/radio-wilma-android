// Radio Wilma Android - author: Sir Williams, license GNU GPL v3.
// The code was written with the help of an AI assistant (Claude, Anthropic).
package pl.tkiedrowicz.radiowilma

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.media.AudioManager
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import pl.tkiedrowicz.radiowilma.ui.CUSTOM_THEME
import pl.tkiedrowicz.radiowilma.ui.LiveTheme
import pl.tkiedrowicz.radiowilma.ui.WilmaPalette
import pl.tkiedrowicz.radiowilma.ui.Themes
import pl.tkiedrowicz.radiowilma.ui.parseThemeCode
import pl.tkiedrowicz.radiowilma.ui.paletteByName
import pl.tkiedrowicz.radiowilma.ui.resolvePalette
import pl.tkiedrowicz.radiowilma.ui.toCode
import pl.tkiedrowicz.radiowilma.ui.withColor

data class SearchUi(
    val query: String = "",
    val country: String = "PL",
    val tag: String = "",
    val minBitrate: Int = 0,
    val loading: Boolean = false,
    val error: String? = null,
    val results: List<Station> = emptyList(),
    val searched: Boolean = false,
)

data class WeatherUi(
    val info: WeatherInfo? = null,
    val message: String = "",
    val busy: Boolean = false,
    /** Places found for the typed name when there is more than one: the user picks the right one. */
    val places: List<GeoPlace> = emptyList(),
)

data class UpdateUi(
    val busy: Boolean = false,
    val message: String = "",
    val newVersion: String? = null,
)

class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val prefs = Prefs(app)
    private val player = PlayerController(app)
    private val logoStore = LogoStore(app)
    private val audio = app.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    /** A text in the language chosen in Settings (the ViewModel lives longer than the activity). */
    private fun str(id: Int, vararg args: Any): String = Lang.localized(getApplication<Application>()).getString(id, *args)

    fun language(): String = prefs.language

    /** Stores the language; the screen must be recreated afterwards to pick it up. */
    fun setLanguage(code: String) {
        prefs.language = code
        _update.value = UpdateUi()
        val w = _weather.value
        val info = w.info
        if (info != null) _weather.value = w.copy(message = str(R.string.wx_for, info.city))
        else if (w.message.isNotEmpty() && !w.busy) _weather.value = w.copy(message = "")
    }

    val playerState: StateFlow<PlayerState> = player.state

    private val _favorites = MutableStateFlow(prefs.loadFavorites())
    val favorites: StateFlow<List<Station>> = _favorites.asStateFlow()

    /** Logos chosen by the user, by station id (only the favourites are loaded). */
    private val _logos = MutableStateFlow<Map<String, ImageBitmap>>(emptyMap())
    val logos: StateFlow<Map<String, ImageBitmap>> = _logos.asStateFlow()

    private val _themeName = MutableStateFlow(prefs.themeName)
    val themeName: StateFlow<String> = _themeName.asStateFlow()

    private val _palette = MutableStateFlow(resolvePalette(prefs))
    /** The colours that are on the screen (a ready-made theme or the custom one). */
    val palette: StateFlow<WilmaPalette> = _palette.asStateFlow()

    private val _custom = MutableStateFlow(prefs.customPalette)
    /** Colours of the custom theme "Własny" (edited in Settings > Look). */
    val customPalette: StateFlow<WilmaPalette> = _custom.asStateFlow()

    private val _customBase = MutableStateFlow(prefs.customBase)
    val customBase: StateFlow<String> = _customBase.asStateFlow()

    init {
        LiveTheme.palette = _palette.value
    }

    private val _showVinyl = MutableStateFlow(prefs.showVinyl)
    val showVinyl: StateFlow<Boolean> = _showVinyl.asStateFlow()

    private val _eqStyle = MutableStateFlow(prefs.eqStyle)
    val eqStyle: StateFlow<Int> = _eqStyle.asStateFlow()

    private val _search = MutableStateFlow(SearchUi())
    val search: StateFlow<SearchUi> = _search.asStateFlow()

    private val _weather = MutableStateFlow(WeatherUi())
    val weather: StateFlow<WeatherUi> = _weather.asStateFlow()

    /** Seconds left to the sleep timer, null = timer off. */
    private val _sleepLeft = MutableStateFlow<Int?>(null)
    val sleepLeft: StateFlow<Int?> = _sleepLeft.asStateFlow()
    private var sleepJob: Job? = null

    private var geo: GeoPoint? = prefs.loadGeoPoint()

    init {
        // The last played station is shown (not started) after the app is opened.
        player.onStationChanged = { prefs.lastStationId = it.id }
        // A station added by hand or loaded from a file has no codec / bitrate: they are learned from the stream.
        player.onStreamInfo = { id, codec, kbps ->
            val list = _favorites.value
            val st = list.firstOrNull { it.id == id }
            if (st != null && ((st.codec.isBlank() && codec.isNotEmpty()) || (st.bitrate <= 0 && kbps > 0))) {
                val fixed = st.copy(
                    codec = if (st.codec.isBlank()) codec else st.codec,
                    bitrate = if (st.bitrate <= 0) kbps else st.bitrate,
                )
                val updated = list.map { if (it.id == id) fixed else it }
                _favorites.value = updated
                prefs.saveFavorites(updated)
            }
        }
        loadLogos()
        AlarmScheduler.rescheduleAll(app)
        val last = prefs.lastStationId
        val station = _favorites.value.firstOrNull { it.id == last } ?: _favorites.value.firstOrNull()
        if (station != null) player.prepareSelection(station)
        viewModelScope.launch {
            while (true) {
                refreshWeather()
                delay(20 * 60 * 1000L)
            }
        }
    }

    // ----- playback -----

    fun play(station: Station) {
        prefs.lastStationId = station.id
        player.play(station, _favorites.value)
    }

    fun togglePause() {
        val st = playerState.value.station
        if (st == null) {
            _favorites.value.firstOrNull()?.let { play(it) }
        } else {
            player.togglePause()
        }
    }

    /** Next (+1) or previous (-1) favourite station. */
    fun step(delta: Int) {
        val list = _favorites.value
        if (list.isEmpty()) return
        val current = playerState.value.station
        val index = list.indexOfFirst { it.id == current?.id }
        val next = if (index < 0) 0 else ((index + delta) % list.size + list.size) % list.size
        play(list[next])
    }

    /** Full exit: stops the sound, the timer and the background service. */
    fun exitApp() {
        sleepJob?.cancel()
        _sleepLeft.value = null
        player.exit()
    }

    // ----- volume (system music volume, same as the phone's buttons) -----

    fun maxVolume(): Int = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
    fun volume(): Int = audio.getStreamVolume(AudioManager.STREAM_MUSIC)
    fun setVolume(v: Int) {
        audio.setStreamVolume(AudioManager.STREAM_MUSIC, v.coerceIn(0, maxVolume()), 0)
    }

    // ----- favourites -----

    fun isFavorite(s: Station): Boolean = _favorites.value.any { it.id == s.id }

    fun addFavorite(s: Station) {
        if (isFavorite(s)) return
        updateFavorites(_favorites.value + s.copy(favicon = ""))
        // The logo seen in the search results comes with the station.
        if (s.favicon.isNotBlank()) {
            viewModelScope.launch {
                if (!withContext(Dispatchers.IO) { logoStore.has(s.id) } && fetchLogoNow(s)) {
                    withContext(Dispatchers.IO) { _logos.value = readLogos() }
                    player.syncPlaylist(_favorites.value)
                }
            }
        }
    }

    // ----- list file (CSV, yoRadio format) -----

    private val csvBackup get() = java.io.File(getApplication<Application>().filesDir, "playlist_kopia.csv")

    fun csvText(): String = StationCsv.write(_favorites.value)

    /** Number of stations in the copy made before the last "replace" import, 0 when there is none. */
    fun csvBackupCount(): Int = try {
        if (csvBackup.exists()) csvBackup.readLines().count { it.isNotBlank() } else 0
    } catch (_: Exception) { 0 }

    /** Reads the picked file (null = unreadable). */
    fun csvLoad(uri: android.net.Uri, done: (List<CsvRow>?) -> Unit) {
        viewModelScope.launch {
            val rows = withContext(Dispatchers.IO) {
                try {
                    getApplication<Application>().contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) }
                        ?.let { StationCsv.parse(it) }
                } catch (_: Exception) { null }
            }
            done(rows)
        }
    }

    private val _linkRows = MutableStateFlow<List<CsvRow>?>(null)

    /** A station list that arrived in a link (null = nothing waiting, empty = the link was unreadable). */
    val linkRows: StateFlow<List<CsvRow>?> = _linkRows.asStateFlow()

    fun clearLinkRows() {
        _linkRows.value = null
    }

    /** Reads https://tkiedrowicz.pl/listalista#l=<deflate+base64url> (or #u=<base64url>) sent from the web page. */
    fun importFromLink(uri: android.net.Uri, strict: Boolean = false) {
        val frag = uri.fragment
        if (frag == null || frag.length < 3 || frag[1] != '=') {
            // From a scan or a pasted text the person expects an answer; a plain link opened from outside is ignored.
            if (strict) _linkRows.value = emptyList()
            return
        }
        val kind = frag[0]
        val payload = frag.substring(2)
        viewModelScope.launch {
            val rows = withContext(Dispatchers.IO) {
                try {
                    val bytes = android.util.Base64.decode(payload, android.util.Base64.URL_SAFE or android.util.Base64.NO_WRAP)
                    val data = when (kind) {
                        'l' -> inflateRaw(bytes)
                        'u' -> bytes
                        else -> return@withContext null
                    }
                    StationCsv.parse(data.toString(Charsets.UTF_8))
                } catch (_: Exception) {
                    null
                }
            }
            _linkRows.value = rows ?: emptyList()
        }
    }

    private fun inflateRaw(bytes: ByteArray): ByteArray {
        val inf = java.util.zip.Inflater(true)
        try {
            inf.setInput(bytes)
            val out = java.io.ByteArrayOutputStream()
            val buf = ByteArray(4096)
            while (!inf.finished()) {
                val n = inf.inflate(buf)
                if (n == 0 && (inf.needsInput() || inf.needsDictionary())) break
                out.write(buf, 0, n)
                if (out.size() > 512 * 1024) throw java.io.IOException("too big")
            }
            return out.toByteArray()
        } finally {
            inf.end()
        }
    }

    fun csvLoadBackup(done: (List<CsvRow>?) -> Unit) {
        viewModelScope.launch {
            done(withContext(Dispatchers.IO) { try { StationCsv.parse(csvBackup.readText()) } catch (_: Exception) { null } })
        }
    }

    /** Writes the list to the picked file. */
    fun csvSave(uri: android.net.Uri, done: (Boolean) -> Unit) {
        val text = csvText()
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) {
                try {
                    getApplication<Application>().contentResolver.openOutputStream(uri, "wt")?.use { it.write(text.toByteArray(Charsets.UTF_8)) } != null
                } catch (_: Exception) { false }
            }
            done(ok)
        }
    }

    /** A temporary file for the share sheet. */
    fun csvShareFile(): java.io.File? = try {
        val dir = java.io.File(getApplication<Application>().cacheDir, "share").apply { mkdirs() }
        java.io.File(dir, "playlist.csv").also { it.writeText(csvText(), Charsets.UTF_8) }
    } catch (_: Exception) { null }

    /** Removes all stations. The old list is kept in the same copy that "replace" uses, so it can be restored. */
    fun clearFavorites() {
        if (_favorites.value.isEmpty()) return
        try { csvBackup.writeText(csvText(), Charsets.UTF_8) } catch (_: Exception) {}
        player.pause()
        prefs.lastStationId = ""
        updateFavorites(emptyList())
        viewModelScope.launch(Dispatchers.IO) {
            logoStore.retainOnly(emptyList())
            _logos.value = readLogos()
        }
    }

    /** Adds the ticked rows to the list or replaces the list with them (the old list is kept in a copy first). */
    fun csvApply(rows: List<CsvRow>, append: Boolean): Int {
        val picked = rows.filter { it.selected && it.err == 0 }
        if (picked.isEmpty()) return 0
        if (!append) {
            try { csvBackup.writeText(csvText(), Charsets.UTF_8) } catch (_: Exception) {}
        }
        val before = _favorites.value
        val list = StationCsv.build(picked, before, append)
        updateFavorites(list)
        if (!append) {
            // Logos of stations that left the list (and old leftovers) are not kept.
            viewModelScope.launch(Dispatchers.IO) {
                logoStore.retainOnly(list.map { it.id })
                _logos.value = readLogos()
            }
        }
        return if (append) list.size - before.size else list.size
    }

    // ----- logos in the search results -----

    private val _resultLogos = MutableStateFlow<Map<String, ImageBitmap>>(emptyMap())
    val resultLogos: StateFlow<Map<String, ImageBitmap>> = _resultLogos.asStateFlow()
    private val resultLogoTried = HashSet<String>()
    private val resultLogoGate = kotlinx.coroutines.sync.Semaphore(4)

    /** Loads the catalogue logo of a search result (once per station, a few downloads at a time). */
    fun loadResultLogo(s: Station) {
        if (s.favicon.isBlank() || _resultLogos.value.containsKey(s.id)) return
        if (!resultLogoTried.add(s.id)) return
        viewModelScope.launch {
            val bmp = resultLogoGate.withPermit {
                withContext(Dispatchers.IO) {
                    RadioBrowserApi.downloadImage(s.favicon)?.let { logoStore.thumb(it, logoMode()) }
                }
            }
            if (bmp != null) _resultLogos.value = _resultLogos.value + (s.id to bmp.asImageBitmap())
        }
    }

    fun removeFavorite(s: Station) {
        updateFavorites(_favorites.value.filterNot { it.id == s.id })
    }

    fun moveFavorite(s: Station, delta: Int) {
        val list = _favorites.value.toMutableList()
        val from = list.indexOfFirst { it.id == s.id }
        val to = from + delta
        if (from < 0 || to < 0 || to >= list.size) return
        list.removeAt(from)
        list.add(to, s)
        updateFavorites(list)
    }

    private fun updateFavorites(list: List<Station>) {
        _favorites.value = list
        prefs.saveFavorites(list)
        player.syncPlaylist(list)
        loadLogos()
    }

    // ----- station logos -----

    private fun readLogos(): Map<String, ImageBitmap> {
        val map = HashMap<String, ImageBitmap>()
        for (st in _favorites.value) logoStore.bitmap(st.id)?.let { map[st.id] = it.asImageBitmap() }
        return map
    }

    private fun loadLogos() {
        viewModelScope.launch(Dispatchers.IO) { _logos.value = readLogos() }
    }

    private fun logoMode(): LogoMode = if (prefs.logoFill) LogoMode.FILL else LogoMode.FIT

    fun logoFill(): Boolean = prefs.logoFill
    fun setLogoFill(fill: Boolean) {
        prefs.logoFill = fill
    }

    /** Matches the picked files to favourite stations by name; [onDone] gets one entry per file. */
    fun matchLogoFiles(uris: List<Uri>, onDone: (List<LogoPick>) -> Unit) {
        viewModelScope.launch(Dispatchers.IO) {
            val named = uris.map { it to logoStore.displayName(it) }
            val picks = LogoMatch.match(named, _favorites.value)
            withContext(Dispatchers.Main) { onDone(picks) }
        }
    }

    /** Small preview of a picked image for the list of files (call from a background thread). */
    fun previewLogo(uri: Uri): Bitmap? = logoStore.preview(uri)

    /** Stores every matched file as the logo of its station; [onDone] gets the number of saved logos. */
    fun saveLogoPicks(picks: List<LogoPick>, onDone: (Int) -> Unit) {
        viewModelScope.launch(Dispatchers.IO) {
            val mode = logoMode()
            var saved = 0
            for (pick in picks) {
                val id = pick.stationId ?: continue
                if (logoStore.save(id, pick.uri, mode)) saved++
            }
            if (saved > 0) {
                _logos.value = readLogos()
                withContext(Dispatchers.Main) { player.syncPlaylist(_favorites.value) }
            }
            withContext(Dispatchers.Main) { onDone(saved) }
        }
    }

    /** Stores the picked image as the logo of [s]; the notification playlist is refreshed afterwards. */
    fun setLogo(s: Station, uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            val ok = logoStore.save(s.id, uri, logoMode())
            if (ok) {
                _logos.value = readLogos()
                withContext(Dispatchers.Main) { player.syncPlaylist(_favorites.value) }
            }
        }
    }

    /**
     * The catalogue record of a station and whether it was found only by the name (the less certain way).
     * Stations from the catalogue have a UUID; the ones loaded from a file or added by hand are looked up
     * by their stream address, then by name.
     */
    private suspend fun catalogInfo(s: Station): Pair<RadioBrowserApi.CatalogInfo, Boolean>? {
        if (!s.id.startsWith("url:")) return RadioBrowserApi.infoByUuid(s.id)?.let { it to false }
        RadioBrowserApi.infoByUrl(s.url)?.let { return it to false }
        return RadioBrowserApi.infoByName(s.name)?.let { it.first to true }
    }

    /** Fills the empty details (bitrate, codec, country, genre) of favourites from catalogue records. */
    private fun fillDetails(infos: Map<String, RadioBrowserApi.CatalogInfo>) {
        if (infos.isEmpty()) return
        var changed = false
        val updated = _favorites.value.map { st ->
            val i = infos[st.id] ?: return@map st
            val n = st.copy(
                bitrate = if (st.bitrate <= 0 && i.bitrate > 0) i.bitrate else st.bitrate,
                codec = if (st.codec.isBlank()) i.codec else st.codec,
                country = if (st.country.isBlank()) i.country else st.country,
                tags = if (st.tags.isBlank()) i.tags else st.tags,
            )
            if (n != st) changed = true
            n
        }
        if (changed) {
            _favorites.value = updated
            prefs.saveFavorites(updated)
        }
    }

    private suspend fun fetchLogoNow(s: Station, address: String? = null): Boolean {
        val addr = address ?: s.favicon.ifBlank { catalogInfo(s)?.first?.favicon.orEmpty() }
        if (addr.isBlank()) return false
        val bytes = RadioBrowserApi.downloadImage(addr) ?: return false
        return logoStore.saveBytes(s.id, bytes, logoMode())
    }

    /** Button in the logo dialog: [onDone] gets true on success. */
    fun fetchLogo(s: Station, onDone: (Boolean) -> Unit) {
        viewModelScope.launch {
            val info = if (s.favicon.isBlank()) catalogInfo(s)?.first else null
            if (info != null) fillDetails(mapOf(s.id to info))
            val ok = fetchLogoNow(s, info?.favicon)
            if (ok) {
                withContext(Dispatchers.IO) { _logos.value = readLogos() }
                player.syncPlaylist(_favorites.value)
            }
            onDone(ok)
        }
    }

    /**
     * Looks every favourite without a logo (or without bitrate or codec) up in the catalogue: logos are downloaded and
     * the empty details are filled. [onDone] gets (logos found, stations that had no logo).
     */
    fun fetchMissingLogos(onDone: (Int, Int) -> Unit) {
        viewModelScope.launch {
            val todo = _favorites.value.filter { !logoStore.has(it.id) || it.bitrate <= 0 || it.codec.isBlank() }
            val gate = Semaphore(4)
            val results: List<Pair<Station, Pair<RadioBrowserApi.CatalogInfo, Boolean>?>> = coroutineScope {
                todo.map { st ->
                    async(Dispatchers.IO) { st to gate.withPermit { catalogInfo(st) } }
                }.awaitAll()
            }
            fillDetails(results.mapNotNull { (st, r) -> r?.let { st.id to it.first } }.toMap())
            // The same logo found by name for several stations is a catalogue mix-up: better none than a wrong one.
            val byNameCount = results.mapNotNull { (_, r) -> r?.takeIf { it.second }?.first?.favicon?.ifBlank { null } }
                .groupingBy { it }.eachCount()
            var found = 0
            var tried = 0
            for ((st, r) in results) {
                if (logoStore.has(st.id)) continue
                tried++
                val addr = r?.first?.favicon.orEmpty()
                if (addr.isBlank()) continue
                if (r!!.second && (byNameCount[addr] ?: 0) > 1) continue
                if (fetchLogoNow(st, addr)) found++
            }
            if (found > 0) {
                withContext(Dispatchers.IO) { _logos.value = readLogos() }
                player.syncPlaylist(_favorites.value)
            }
            onDone(found, tried)
        }
    }

    fun removeLogo(s: Station) {
        viewModelScope.launch(Dispatchers.IO) {
            logoStore.remove(s.id)
            _logos.value = readLogos()
            withContext(Dispatchers.Main) { player.syncPlaylist(_favorites.value) }
        }
    }

    // ----- search -----

    fun setQuery(q: String) = _search.update { it.copy(query = q) }

    fun cycleCountry() = _search.update { it.copy(country = if (it.country == "PL") "" else "PL") }

    fun cycleTag() = _search.update {
        val i = TAGS.indexOf(it.tag)
        it.copy(tag = TAGS[(i + 1) % TAGS.size])
    }

    fun cycleBitrate() = _search.update {
        val i = BITRATES.indexOf(it.minBitrate)
        it.copy(minBitrate = BITRATES[(i + 1) % BITRATES.size])
    }

    fun runSearch() {
        val s = _search.value
        _search.update { it.copy(loading = true, error = null) }
        viewModelScope.launch {
            try {
                val found = RadioBrowserApi.search(s.query, s.country.ifBlank { null }, s.tag.ifBlank { null }, s.minBitrate)
                _search.update { it.copy(loading = false, results = found, searched = true) }
            } catch (e: Exception) {
                _search.update { it.copy(loading = false, error = str(R.string.err_search)) }
            }
        }
    }

    // ----- look -----

    fun setShowVinyl(show: Boolean) {
        prefs.showVinyl = show
        _showVinyl.value = show
    }

    fun setEqStyle(style: Int) {
        val v = style.coerceIn(0, 6)
        prefs.eqStyle = v
        _eqStyle.value = v
    }

    fun setTheme(name: String) {
        prefs.themeName = name
        _themeName.value = name
        applyPalette()
    }

    private fun applyPalette() {
        val p = resolvePalette(prefs)
        _palette.value = p
        LiveTheme.palette = p
    }

    private fun saveCustom(p: WilmaPalette) {
        prefs.customCode = p.toCode()
        _custom.value = prefs.customPalette
        applyPalette()
    }

    /** Changes one colour (index as in [WilmaPalette.colorList]) of the custom theme. */
    fun setCustomColor(index: Int, color: androidx.compose.ui.graphics.Color) {
        saveCustom(_custom.value.withColor(index, color))
    }

    /** Starts the custom theme from a ready-made one (its colours are copied). */
    fun setCustomBase(name: String) {
        prefs.customBase = name
        _customBase.value = name
        saveCustom(paletteByName(name))
    }

    /** Goes back to the colours of the theme the custom one was started from. */
    fun resetCustom() = setCustomBase(prefs.customBase)

    fun customCode(): String = _custom.value.toCode()

    /** Applies a theme code; false when the code is not valid. */
    fun applyCustomCode(code: String): Boolean {
        val p = parseThemeCode(code) ?: return false
        saveCustom(p)
        return true
    }

    // ----- weather -----

    fun weatherQuery(): String = prefs.weatherQuery

    /** Searches the typed name; one match is used at once, several matches are listed so that the right one can be chosen. */
    fun setWeatherPlace(query: String) {
        val q = query.trim()
        prefs.weatherQuery = q
        if (q.isEmpty()) {
            geo = null
            prefs.saveGeoPoint(null)
            _weather.value = WeatherUi(message = str(R.string.wx_off))
            return
        }
        _weather.update { it.copy(busy = true, message = str(R.string.wx_searching), places = emptyList()) }
        viewModelScope.launch {
            try {
                val found = WeatherApi.searchPlaces(q, Lang.code(getApplication<Application>()))
                when {
                    found.isEmpty() -> _weather.update { it.copy(busy = false, message = str(R.string.wx_not_found)) }
                    found.size == 1 -> applyPoint(GeoPoint(found[0].name, found[0].lat, found[0].lon))
                    else -> _weather.update { it.copy(busy = false, message = str(R.string.wx_pick), places = found) }
                }
            } catch (e: Exception) {
                _weather.update { it.copy(busy = false, message = str(R.string.wx_no_conn)) }
            }
        }
    }

    /** The user picked one of the listed places. */
    fun choosePlace(place: GeoPlace) {
        _weather.update { it.copy(busy = true, message = str(R.string.wx_searching), places = emptyList()) }
        viewModelScope.launch { applyPoint(GeoPoint(place.name, place.lat, place.lon)) }
    }

    /** Weather for typed coordinates; [name] is only the label on the tile (empty = the coordinates). */
    fun setWeatherCoords(latText: String, lonText: String, name: String) {
        val lat = GeoTools.parseNumber(latText)
        val lon = GeoTools.parseNumber(lonText)
        if (lat == null || lon == null || !GeoTools.valid(lat, lon)) {
            _weather.update { it.copy(message = str(R.string.wx_coords_bad)) }
            return
        }
        val label = name.trim().ifEmpty { GeoTools.coordsLabel(lat, lon) }
        _weather.update { it.copy(busy = true, message = str(R.string.wx_searching), places = emptyList()) }
        viewModelScope.launch { applyPoint(GeoPoint(label, lat, lon)) }
    }

    /** Called after the location permission was granted: reads the position once and uses it. */
    fun useMyLocation() {
        _weather.update { it.copy(busy = true, message = str(R.string.wx_locating), places = emptyList()) }
        GeoTools.locateOnce(getApplication<Application>()) { loc ->
            if (loc == null) {
                _weather.update { it.copy(busy = false, message = str(R.string.wx_loc_failed)) }
            } else {
                viewModelScope.launch {
                    val name = withContext(Dispatchers.IO) {
                        GeoTools.placeName(getApplication<Application>(), loc.latitude, loc.longitude, Lang.code(getApplication<Application>()))
                    } ?: str(R.string.wx_my_place)
                    applyPoint(GeoPoint(name, loc.latitude, loc.longitude))
                }
            }
        }
    }

    fun locationDenied() {
        _weather.update { it.copy(busy = false, message = str(R.string.wx_loc_denied)) }
    }

    private suspend fun applyPoint(point: GeoPoint) {
        geo = point
        prefs.weatherQuery = point.name
        prefs.saveGeoPoint(point)
        refreshWeather()
    }

    private suspend fun refreshWeather() {
        val point = geo ?: return
        try {
            val info = WeatherApi.current(point)
            _weather.value = WeatherUi(info = info, message = str(R.string.wx_for, info.city))
        } catch (e: Exception) {
            _weather.update { it.copy(busy = false, message = str(R.string.wx_failed)) }
        }
    }

    // ----- alarm clock -----

    private val _alarms = MutableStateFlow(prefs.loadAlarms())
    val alarms: StateFlow<List<Alarm>> = _alarms.asStateFlow()

    private val _alarmSettings = MutableStateFlow(prefs.alarmSettings)
    val alarmSettings: StateFlow<AlarmSettings> = _alarmSettings.asStateFlow()

    private fun persistAlarms(list: List<Alarm>) {
        _alarms.value = list
        prefs.saveAlarms(list)
        AlarmScheduler.rescheduleAll(getApplication<Application>())
    }

    /** A new alarm at 7:00 on weekdays. */
    fun addAlarm() {
        val id = (_alarms.value.maxOfOrNull { it.id } ?: 0) + 1
        persistAlarms(_alarms.value + Alarm(id = id, hour = 7, minute = 0, days = 0b0011111, enabled = true))
    }

    fun updateAlarm(alarm: Alarm) {
        persistAlarms(_alarms.value.map { if (it.id == alarm.id) alarm else it })
    }

    fun deleteAlarm(id: Int) {
        AlarmScheduler.cancel(getApplication<Application>(), id)
        persistAlarms(_alarms.value.filterNot { it.id == id })
    }

    fun setAlarmRamp(on: Boolean) {
        _alarmSettings.value = _alarmSettings.value.copy(ramp = on)
        prefs.alarmSettings = _alarmSettings.value
    }

    fun setAlarmSnooze(minutes: Int) {
        _alarmSettings.value = _alarmSettings.value.copy(snoozeMinutes = minutes)
        prefs.alarmSettings = _alarmSettings.value
    }

    /** "Try it now": rings like an alarm with the station played last. */
    fun testAlarm() {
        AlarmScheduler.fireNow(getApplication<Application>())
    }

    // ----- update check -----

    private val _update = MutableStateFlow(UpdateUi())
    val update: StateFlow<UpdateUi> = _update.asStateFlow()

    /** Asks GitHub for the newest release; runs only when the user taps the button. */
    fun checkUpdate() {
        if (_update.value.busy) return
        _update.value = UpdateUi(busy = true, message = str(R.string.up_checking))
        viewModelScope.launch {
            try {
                val latest = UpdateApi.latestVersion()
                _update.value = if (UpdateApi.isNewer(latest, BuildConfig.VERSION_NAME)) {
                    UpdateUi(message = str(R.string.up_available, latest), newVersion = latest)
                } else {
                    UpdateUi(message = str(R.string.up_latest, BuildConfig.VERSION_NAME))
                }
            } catch (e: Exception) {
                _update.value = UpdateUi(message = str(R.string.up_failed))
            }
        }
    }

    // ----- sleep timer -----

    fun startSleepTimer(minutes: Int) {
        sleepJob?.cancel()
        _sleepLeft.value = minutes * 60
        sleepJob = viewModelScope.launch {
            while ((_sleepLeft.value ?: 0) > 0) {
                delay(1000)
                _sleepLeft.update { (it ?: 1) - 1 }
            }
            player.pause()
            _sleepLeft.value = null
        }
    }

    fun cancelSleepTimer() {
        sleepJob?.cancel()
        _sleepLeft.value = null
    }

    companion object {
        val TAGS = listOf("", "pop", "rock", "jazz", "classical", "news", "dance", "hits")
        val BITRATES = listOf(0, 64, 128)
    }
}
