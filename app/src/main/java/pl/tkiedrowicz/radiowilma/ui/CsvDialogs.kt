package pl.tkiedrowicz.radiowilma.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import pl.tkiedrowicz.radiowilma.CsvRow
import pl.tkiedrowicz.radiowilma.R
import pl.tkiedrowicz.radiowilma.Station
import pl.tkiedrowicz.radiowilma.StationCsv

/** Choice window: save the list to a file, share it, load a file, restore the copy. */
@Composable
fun CsvMenuDialog(
    backupCount: Int,
    onSave: () -> Unit,
    onShare: () -> Unit,
    onImport: () -> Unit,
    onScan: () -> Unit,
    onPasteLink: () -> Unit,
    onRestore: () -> Unit,
    onClear: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    val p = LocalPalette.current
    val shape = RoundedCornerShape(18.dp)
    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier.fillMaxWidth().clip(shape).background(Background).border(1.5.dp, p.frame, shape).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(stringResource(R.string.csv_title), color = p.accent, fontSize = 13.sp, fontWeight = FontWeight.Bold, letterSpacing = 3.sp)
            Text(stringResource(R.string.csv_hint), color = p.label, fontSize = 12.sp)
            ActionButton(stringResource(R.string.csv_save), onSave, modifier = Modifier.fillMaxWidth())
            ActionButton(stringResource(R.string.csv_share), onShare, modifier = Modifier.fillMaxWidth())
            ActionButton(stringResource(R.string.csv_import), onImport, modifier = Modifier.fillMaxWidth())
            ActionButton(stringResource(R.string.csv_scan), onScan, filled = true, modifier = Modifier.fillMaxWidth())
            ActionButton(stringResource(R.string.csv_paste), onPasteLink, modifier = Modifier.fillMaxWidth())
            if (backupCount > 0) {
                ActionButton(stringResource(R.string.csv_restore, backupCount), onRestore, modifier = Modifier.fillMaxWidth())
            }
            if (onClear != null) ActionButton(stringResource(R.string.csv_clear), onClear, modifier = Modifier.fillMaxWidth())
            ActionButton(stringResource(R.string.btn_cancel), onDismiss, modifier = Modifier.fillMaxWidth())
        }
    }
}

/** Asks before the whole list is removed. */
@Composable
fun ClearListDialog(count: Int, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    val p = LocalPalette.current
    val shape = RoundedCornerShape(18.dp)
    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier.fillMaxWidth().clip(shape).background(Background).border(1.5.dp, p.frame, shape).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(stringResource(R.string.csv_clear_title), color = p.accent, fontSize = 13.sp, fontWeight = FontWeight.Bold, letterSpacing = 3.sp)
            Text(stringResource(R.string.csv_clear_ask, count), color = TextPrimary, fontSize = 15.sp)
            Text(stringResource(R.string.csv_clear_note), color = p.label, fontSize = 12.sp)
            ActionButton(stringResource(R.string.csv_clear_do), onConfirm, filled = true, modifier = Modifier.fillMaxWidth())
            ActionButton(stringResource(R.string.btn_cancel), onDismiss, modifier = Modifier.fillMaxWidth())
        }
    }
}

/** Preview of a loaded file: tick the stations, choose "add" or "replace". */
@Composable
fun CsvImportDialog(
    parsed: List<CsvRow>,
    existing: List<Station>,
    onApply: (rows: List<CsvRow>, append: Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    val p = LocalPalette.current
    val shape = RoundedCornerShape(18.dp)
    var append by remember { mutableStateOf(existing.isNotEmpty()) }
    var rows by remember { mutableStateOf(StationCsv.prepare(parsed, existing, existing.isNotEmpty())) }
    val usable = rows.count { it.err == 0 }
    val invalid = rows.size - usable
    val chosen = rows.count { it.selected }

    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier.fillMaxWidth().clip(shape).background(Background).border(1.5.dp, p.frame, shape).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(stringResource(R.string.csv_imp_title), color = p.accent, fontSize = 13.sp, fontWeight = FontWeight.Bold, letterSpacing = 3.sp)
            Text(stringResource(R.string.csv_summary, rows.size, usable, invalid), color = p.label, fontSize = 12.sp)
            if (existing.isNotEmpty()) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Chip(stringResource(R.string.csv_mode_add), append, {
                        append = true
                        rows = StationCsv.prepare(rows, existing, true)
                    })
                    Chip(stringResource(R.string.csv_mode_replace), !append, {
                        append = false
                        rows = StationCsv.prepare(rows, existing, false)
                    })
                }
                if (!append) Text(stringResource(R.string.csv_replace_note), color = p.label, fontSize = 11.sp)
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.csv_selected, chosen), color = TextPrimary, fontSize = 13.sp, modifier = Modifier.weight(1f))
                Chip(stringResource(R.string.csv_pick_all), false, { rows = rows.map { it.copy(selected = it.err == 0) } })
                Chip(stringResource(R.string.csv_pick_none), false, { rows = rows.map { it.copy(selected = false) } })
            }
            LazyColumn(Modifier.fillMaxWidth().heightIn(max = 300.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                itemsIndexed(rows) { i, r ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = r.selected,
                            onCheckedChange = { c -> rows = rows.mapIndexed { j, x -> if (j == i) x.copy(selected = c) else x } },
                            enabled = r.err == 0,
                            colors = CheckboxDefaults.colors(checkedColor = p.accent, uncheckedColor = p.frame, checkmarkColor = Background),
                        )
                        Column(Modifier.weight(1f)) {
                            Text(r.name.ifEmpty { "—" }, color = TextPrimary, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(r.url, color = p.label, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            val tags = buildList {
                                when (r.err) {
                                    1 -> add(stringResource(R.string.csv_t_noname))
                                    2 -> add(stringResource(R.string.csv_t_badurl))
                                }
                                when (r.dup) {
                                    1 -> add(stringResource(R.string.csv_t_have))
                                    2 -> add(stringResource(R.string.csv_t_rep))
                                    3 -> add(stringResource(R.string.csv_t_samename))
                                }
                                if (r.hls) add(stringResource(R.string.csv_t_hls))
                                if (r.playlist) add(stringResource(R.string.csv_t_pls))
                                if (r.spaceFixed) add(stringResource(R.string.csv_t_space))
                            }
                            if (tags.isNotEmpty()) {
                                Text(tags.joinToString(" · "), color = if (r.err != 0) p.accent else p.label, fontSize = 11.sp)
                            }
                        }
                    }
                }
            }
            ActionButton(
                if (append) stringResource(R.string.csv_do_add, chosen) else stringResource(R.string.csv_do_replace, chosen),
                { onApply(rows, append) },
                filled = true,
                modifier = Modifier.fillMaxWidth(),
                enabled = chosen > 0,
            )
            ActionButton(stringResource(R.string.btn_cancel), onDismiss, modifier = Modifier.fillMaxWidth())
        }
    }
}
