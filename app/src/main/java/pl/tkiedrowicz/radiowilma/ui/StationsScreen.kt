// Radio Wilma Android - author: Sir Williams, license GNU GPL v3.
// The code was written with the help of an AI assistant (Claude, Anthropic).
package pl.tkiedrowicz.radiowilma.ui

import androidx.compose.ui.platform.LocalContext
import pl.tkiedrowicz.radiowilma.R
import androidx.compose.ui.res.stringResource
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.window.Dialog
import pl.tkiedrowicz.radiowilma.Station
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import pl.tkiedrowicz.radiowilma.MainViewModel
import pl.tkiedrowicz.radiowilma.LogoPick
import pl.tkiedrowicz.radiowilma.CsvRow
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun StationsScreen(vm: MainViewModel, onSearch: () -> Unit, onPlayed: () -> Unit) {
    val p = LocalPalette.current
    val favorites by vm.favorites.collectAsState()
    val state by vm.playerState.collectAsState()
    val current = state.station
    val logos by vm.logos.collectAsState()
    var dialogId by rememberSaveable { mutableStateOf<String?>(null) }
    var pickId by rememberSaveable { mutableStateOf<String?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        val st = favorites.firstOrNull { it.id == pickId }
        pickId = null
        if (uri != null && st != null) vm.setLogo(st, uri)
    }

    var bulk by remember { mutableStateOf<List<LogoPick>?>(null) }
    val multiPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetMultipleContents()) { uris ->
        if (uris.isNotEmpty()) vm.matchLogoFiles(uris) { bulk = it }
    }

    var addOpen by rememberSaveable { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var info by remember { mutableStateOf("") }
    val ctx = LocalContext.current

    var csvMenu by remember { mutableStateOf(false) }
    var pasteOpen by remember { mutableStateOf(false) }
    if (pasteOpen) {
        PasteLinkDialog(
            onLoad = { text ->
                pasteOpen = false
                vm.importFromLink(android.net.Uri.parse(text.trim()), strict = true)
            },
            onDismiss = { pasteOpen = false },
        )
    }
    var clearAsk by remember { mutableStateOf(false) }
    if (clearAsk) {
        ClearListDialog(
            count = favorites.size,
            onConfirm = {
                clearAsk = false
                vm.clearFavorites()
                info = ctx.getString(R.string.csv_cleared)
            },
            onDismiss = { clearAsk = false },
        )
    }
    var csvRows by remember { mutableStateOf<List<CsvRow>?>(null) }
    val csvSaver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) vm.csvSave(uri) { ok -> info = ctx.getString(if (ok) R.string.csv_saved else R.string.csv_save_fail) }
    }
    val csvOpener = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.csvLoad(uri) { rows ->
            if (rows.isNullOrEmpty()) info = ctx.getString(R.string.csv_empty) else csvRows = rows
        }
    }
    if (csvMenu) {
        CsvMenuDialog(
            backupCount = vm.csvBackupCount(),
            onSave = {
                csvMenu = false
                if (favorites.isEmpty()) info = ctx.getString(R.string.csv_nothing) else csvSaver.launch("playlist.csv")
            },
            onShare = {
                csvMenu = false
                val f = if (favorites.isEmpty()) null else vm.csvShareFile()
                if (f == null) {
                    info = ctx.getString(if (favorites.isEmpty()) R.string.csv_nothing else R.string.csv_save_fail)
                } else {
                    val uri = androidx.core.content.FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f)
                    val send = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                        type = "text/csv"
                        putExtra(android.content.Intent.EXTRA_STREAM, uri)
                        putExtra(android.content.Intent.EXTRA_SUBJECT, ctx.getString(R.string.csv_share_title))
                        addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    ctx.startActivity(android.content.Intent.createChooser(send, ctx.getString(R.string.csv_share)))
                }
            },
            onImport = {
                csvMenu = false
                csvOpener.launch(arrayOf("*/*"))
            },
            onScan = {
                csvMenu = false
                val options = com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions.Builder()
                    .setBarcodeFormats(com.google.mlkit.vision.barcode.common.Barcode.FORMAT_QR_CODE)
                    .build()
                com.google.mlkit.vision.codescanner.GmsBarcodeScanning.getClient(ctx, options).startScan()
                    .addOnSuccessListener { code ->
                        val text = code.rawValue
                        if (text != null) vm.importFromLink(android.net.Uri.parse(text.trim()), strict = true)
                    }
                    .addOnFailureListener { info = ctx.getString(R.string.csv_scan_fail) }
            },
            onPasteLink = {
                csvMenu = false
                pasteOpen = true
            },
            onRestore = {
                csvMenu = false
                vm.csvLoadBackup { rows -> if (rows.isNullOrEmpty()) info = ctx.getString(R.string.csv_empty) else csvRows = rows }
            },
            onClear = if (favorites.isEmpty()) null else ({ csvMenu = false; clearAsk = true }),
            onDismiss = { csvMenu = false },
        )
    }
    val csvPending = csvRows
    if (csvPending != null) {
        CsvImportDialog(
            parsed = csvPending,
            existing = favorites,
            onApply = { rows, append ->
                val n = vm.csvApply(rows, append)
                info = ctx.getString(R.string.csv_done, n)
                csvRows = null
            },
            onDismiss = { csvRows = null },
        )
    }
    if (addOpen) {
        AddStationDialog(
            onAdd = { name, url ->
                vm.addFavorite(Station(id = "url:" + url, name = name, url = url))
                addOpen = false
            },
            onDismiss = { addOpen = false },
        )
    }

    val bulkPicks = bulk
    if (bulkPicks != null) {
        BulkLogoDialog(
            vm = vm,
            picks = bulkPicks,
            stations = favorites,
            onPicks = { bulk = it },
            onSave = {
                vm.saveLogoPicks(bulkPicks) { n ->
                    info = if (n > 0) ctx.getString(R.string.logos_saved, n) else ctx.getString(R.string.logo_read_fail)
                }
                bulk = null
            },
            onDismiss = { bulk = null },
        )
    }

    val dialogStation = favorites.firstOrNull { it.id == dialogId }
    if (dialogStation != null) {
        LogoDialog(
            vm = vm,
            station = dialogStation,
            hasLogo = logos.containsKey(dialogStation.id),
            busy = busy,
            info = info,
            onFetch = {
                busy = true
                info = ""
                vm.fetchLogo(dialogStation) { ok ->
                    busy = false
                    if (ok) dialogId = null else info = ctx.getString(R.string.logo_not_found)
                }
            },
            onPick = {
                pickId = dialogStation.id
                dialogId = null
                info = ""
                picker.launch("image/*")
            },
            onRemove = {
                vm.removeLogo(dialogStation)
                dialogId = null
            },
            onDismiss = { dialogId = null; info = "" },
        )
    }

    Column(Modifier.fillMaxSize().background(Background).padding(horizontal = 16.dp)) {
        ScreenTitle(stringResource(R.string.stations_title), stringResource(R.string.stations_sub, favorites.size), Modifier.padding(top = 14.dp, bottom = if (favorites.isEmpty()) 12.dp else 4.dp))
        ActionButton(stringResource(R.string.btn_add_url), { addOpen = true }, modifier = Modifier.fillMaxWidth())
        ActionButton(stringResource(R.string.csv_btn), { csvMenu = true }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
        if (favorites.isEmpty() && info.isNotEmpty()) Text(info, color = p.label, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
        if (favorites.isNotEmpty()) {
            Text(stringResource(R.string.hint_tap_circle), color = p.label, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp, bottom = 6.dp))
            ActionButton(
                if (busy) stringResource(R.string.fetching_logos) else stringResource(R.string.btn_fetch_missing),
                {
                    if (!busy) {
                        busy = true
                        info = ""
                        vm.fetchMissingLogos { found, tried ->
                            busy = false
                            info = if (tried == 0) ctx.getString(R.string.logos_all) else ctx.getString(R.string.logos_found, found, tried)
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            )
            ActionButton(stringResource(R.string.btn_logo_bulk), { multiPicker.launch("image/*") }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
            if (info.isNotEmpty() && dialogId == null) Text(info, color = p.label, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
        }

        if (favorites.isEmpty()) {
            Column(
                Modifier.fillMaxWidth().weight(1f),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(stringResource(R.string.none_fav), color = TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center)
                Text(stringResource(R.string.none_fav_hint), color = p.label, fontSize = 13.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 6.dp, bottom = 16.dp))
                ActionButton(stringResource(R.string.btn_search_stations), onSearch, filled = true)
            }
        } else {
            LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(favorites, key = { it.id }) { s ->
                    val active = s.id == current?.id
                    val shape = RoundedCornerShape(14.dp)
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(shape)
                            .background(if (active) p.accent.copy(alpha = 0.10f) else Background)
                            .border(1.5.dp, if (active) p.frame else p.divider, shape)
                            .clickable(role = Role.Button) {
                                vm.play(s)
                                onPlayed()
                            }
                            .padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        StationAvatar(s.initials, active, logo = logos[s.id], modifier = Modifier.clickable(role = Role.Button) { dialogId = s.id })
                        Column(Modifier.weight(1f)) {
                            Text(s.name, color = if (active) p.station else TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(s.meta, color = p.label, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        RoundButton(stringResource(R.string.cd_move_up), { vm.moveFavorite(s, -1) }, size = 40.dp) {
                            Icon(Icons.Filled.KeyboardArrowUp, contentDescription = null, tint = p.label)
                        }
                        RoundButton(stringResource(R.string.cd_move_down), { vm.moveFavorite(s, 1) }, size = 40.dp) {
                            Icon(Icons.Filled.KeyboardArrowDown, contentDescription = null, tint = p.label)
                        }
                        RoundButton(stringResource(R.string.cd_remove_fav), { vm.removeFavorite(s) }, size = 40.dp) {
                            Icon(Icons.Filled.Close, contentDescription = null, tint = p.label)
                        }
                    }
                }
            }
        }
    }
}

/** Pop-up for one station: choose a logo from the phone or remove the current one. */
@Composable
private fun LogoDialog(vm: MainViewModel, station: Station, hasLogo: Boolean, busy: Boolean, info: String, onFetch: () -> Unit, onPick: () -> Unit, onRemove: () -> Unit, onDismiss: () -> Unit) {
    val p = LocalPalette.current
    val shape = RoundedCornerShape(18.dp)
    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(Background)
                .border(1.5.dp, p.frame, shape)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(stringResource(R.string.dlg_logo_title), color = p.accent, fontSize = 13.sp, fontWeight = FontWeight.Bold, letterSpacing = 3.sp)
            Text(station.name, color = TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(stringResource(R.string.dlg_logo_note), color = p.label, fontSize = 12.sp)
            FitModeRow(vm)
            ActionButton(if (busy) stringResource(R.string.downloading) else stringResource(R.string.btn_logo_fetch), { if (!busy) onFetch() }, filled = true, modifier = Modifier.fillMaxWidth())
            if (info.isNotEmpty()) Text(info, color = p.accent, fontSize = 12.sp)
            ActionButton(stringResource(R.string.btn_logo_pick), onPick, modifier = Modifier.fillMaxWidth())
            if (hasLogo) ActionButton(stringResource(R.string.btn_logo_remove), onRemove, modifier = Modifier.fillMaxWidth())
            ActionButton(stringResource(R.string.btn_cancel), onDismiss, modifier = Modifier.fillMaxWidth())
        }
    }
}

/** "Whole logo" / "Fill the square": how a picked image is put into the square logo (kept for the next logos too). */
@Composable
private fun FitModeRow(vm: MainViewModel) {
    val p = LocalPalette.current
    var fill by remember { mutableStateOf(vm.logoFill()) }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(stringResource(R.string.logo_mode_label), color = p.label, fontSize = 11.sp, letterSpacing = 3.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip(stringResource(R.string.logo_mode_fit), !fill, { fill = false; vm.setLogoFill(false) })
            Chip(stringResource(R.string.logo_mode_fill), fill, { fill = true; vm.setLogoFill(true) })
        }
    }
}

/** Pop-up with the picked files: each file with the station it was matched to (changeable) and a preview. */
@Composable
private fun BulkLogoDialog(
    vm: MainViewModel,
    picks: List<LogoPick>,
    stations: List<Station>,
    onPicks: (List<LogoPick>) -> Unit,
    onSave: () -> Unit,
    onDismiss: () -> Unit,
) {
    val p = LocalPalette.current
    val shape = RoundedCornerShape(18.dp)
    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(Background)
                .border(1.5.dp, p.frame, shape)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(stringResource(R.string.dlg_bulk_title), color = p.accent, fontSize = 13.sp, fontWeight = FontWeight.Bold, letterSpacing = 3.sp)
            Text(stringResource(R.string.dlg_bulk_note), color = p.label, fontSize = 12.sp)
            FitModeRow(vm)
            LazyColumn(Modifier.fillMaxWidth().heightIn(max = 340.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(picks.size) { i ->
                    val pick = picks[i]
                    var menu by remember { mutableStateOf(false) }
                    val preview by produceState<ImageBitmap?>(null, pick.uri) {
                        value = withContext(Dispatchers.IO) { vm.previewLogo(pick.uri)?.asImageBitmap() }
                    }
                    val chosen = stations.firstOrNull { it.id == pick.stationId }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(Modifier.size(52.dp).clip(RoundedCornerShape(10.dp)).background(p.divider), contentAlignment = Alignment.Center) {
                            val bmp = preview
                            if (bmp != null) Image(bmp, contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.size(52.dp))
                        }
                        Column(Modifier.weight(1f)) {
                            Text(pick.fileName, color = p.label, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Box {
                                Chip(chosen?.name ?: stringResource(R.string.logo_skip), chosen != null, { menu = true })
                                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.logo_skip)) },
                                        onClick = {
                                            onPicks(picks.mapIndexed { k, x -> if (k == i) x.copy(stationId = null) else x })
                                            menu = false
                                        },
                                    )
                                    for (st in stations) {
                                        DropdownMenuItem(
                                            text = { Text(st.name) },
                                            onClick = {
                                                onPicks(picks.mapIndexed { k, x -> if (k == i) x.copy(stationId = st.id) else x })
                                                menu = false
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
            ActionButton(stringResource(R.string.btn_logo_save_all), onSave, filled = true, enabled = picks.any { it.stationId != null }, modifier = Modifier.fillMaxWidth())
            ActionButton(stringResource(R.string.btn_cancel), onDismiss, modifier = Modifier.fillMaxWidth())
        }
    }
}

/** Pop-up for adding a station by hand: a name and the stream address (e.g. the one used in Radio Wilma 4.0). */
@Composable
private fun AddStationDialog(onAdd: (String, String) -> Unit, onDismiss: () -> Unit) {
    val p = LocalPalette.current
    val shape = RoundedCornerShape(18.dp)
    var name by rememberSaveable { mutableStateOf("") }
    var url by rememberSaveable { mutableStateOf("") }
    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedTextColor = TextPrimary,
        unfocusedTextColor = TextPrimary,
        cursorColor = p.accent,
        focusedBorderColor = p.accent,
        unfocusedBorderColor = p.frame,
    )
    val address = url.trim()
    val valid = name.isNotBlank() && (address.startsWith("http://") || address.startsWith("https://"))
    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(Background)
                .border(1.5.dp, p.frame, shape)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(stringResource(R.string.dlg_new_title), color = p.accent, fontSize = 13.sp, fontWeight = FontWeight.Bold, letterSpacing = 3.sp)
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                placeholder = { Text(stringResource(R.string.hint_name), color = p.label) },
                shape = RoundedCornerShape(14.dp),
                colors = fieldColors,
            )
            OutlinedTextField(
                value = url,
                onValueChange = { url = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                placeholder = { Text(stringResource(R.string.hint_url), color = p.label) },
                shape = RoundedCornerShape(14.dp),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                colors = fieldColors,
            )
            ActionButton(stringResource(R.string.add_fav), { if (valid) onAdd(name.trim(), address) }, filled = true, modifier = Modifier.fillMaxWidth(), enabled = valid)
            ActionButton(stringResource(R.string.btn_cancel), onDismiss, modifier = Modifier.fillMaxWidth())
        }
    }
}

/** A text field for a link copied from the web page (a fallback for the QR scanner). */
@Composable
private fun PasteLinkDialog(onLoad: (String) -> Unit, onDismiss: () -> Unit) {
    val p = LocalPalette.current
    val shape = RoundedCornerShape(18.dp)
    var text by rememberSaveable { mutableStateOf("") }
    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedTextColor = TextPrimary,
        unfocusedTextColor = TextPrimary,
        cursorColor = p.accent,
        focusedBorderColor = p.accent,
        unfocusedBorderColor = p.frame,
    )
    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier.fillMaxWidth().clip(shape).background(Background).border(1.5.dp, p.frame, shape).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(stringResource(R.string.link_paste_title), color = p.accent, fontSize = 13.sp, fontWeight = FontWeight.Bold, letterSpacing = 3.sp)
            Text(stringResource(R.string.link_paste_hint), color = p.label, fontSize = 12.sp)
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                modifier = Modifier.fillMaxWidth(),
                maxLines = 4,
                shape = RoundedCornerShape(14.dp),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                colors = fieldColors,
            )
            ActionButton(stringResource(R.string.link_paste_ok), { if (text.isNotBlank()) onLoad(text) }, filled = true, modifier = Modifier.fillMaxWidth(), enabled = text.isNotBlank())
            ActionButton(stringResource(R.string.btn_cancel), onDismiss, modifier = Modifier.fillMaxWidth())
        }
    }
}
