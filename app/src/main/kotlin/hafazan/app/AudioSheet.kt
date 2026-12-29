package hafazan.app

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import hafazan.core.Clip
import hafazan.core.Journey
import hafazan.core.Qari
import hafazan.core.QuranMeta
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

fun sizeText(bytes: Long) = if (bytes >= 995_000_000) "%.1f GB".format(Locale.ENGLISH, bytes / 1e9) else "${(bytes + 999_999) / 1_000_000} MB"

/** Plays [clips], or pauses and resumes them when they are the ones playing. */
@Composable
fun PlayButton(reciter: Reciter, qari: Qari, clips: List<Clip>, endless: Boolean = false, tag: String = "play") {
    val mine = reciter.now != null && reciter.now in clips
    FilledTonalIconButton({ if (!mine) reciter.play(qari, clips, endless) else if (reciter.playing) reciter.pause() else reciter.resume() }, Modifier.size(52.dp).testTag(tag)) {
        val on = mine && reciter.playing
        Icon(painterResource(if (on) R.drawable.pause else R.drawable.play), if (on) "Pause ${qari.label}" else "Play ${qari.label}")
    }
}

private class JuzAudio(val juz: Int, val missing: Int, val all: Int, val left: Long)

@Composable
fun AudioSheet(meta: QuranMeta, settings: Settings, store: ProgressStore, reciter: Reciter, onClose: () -> Unit) = Panel("Qari and downloads", onClose) {
    val context = LocalContext.current; val p = store.progress
    val chosen = Qari.of(p.plan.qari) ?: Qari.ALAFASY
    val journey = remember(p) { Journey(meta, p) }
    val files = remember { AudioFiles.get(context) }; val downloads = remember { Downloads(context) }
    val version by files.version.collectAsState()
    val active by remember(chosen) { downloads.of(chosen) }.collectAsState(emptyMap())
    // Kept from the last count while a new one is made, so the list does not jump.
    val list by produceState<List<JuzAudio>?>(null, chosen, version) {
        value = withContext(Dispatchers.IO) { (30 downTo 1).map { j -> files.missing(chosen, j).let { JuzAudio(j, it.size, files.wanted(j).size, files.bytes(chosen, it)) } } }
    }
    var asking by remember { mutableStateOf<(() -> Unit)?>(null) }; var question by remember { mutableStateOf("") }
    var full by remember { mutableStateOf(false) }

    fun download(juz: List<JuzAudio>) {
        if (files.freeSpace < juz.sumOf { it.left } + 200_000_000) { full = true; return }
        full = false; downloads.start(chosen, juz.filter { it.missing > 0 }.map { it.juz }, settings.mobileDownloads)
    }
    fun ask(what: String, action: () -> Unit) { question = what; asking = action }

    LazyColumn(Modifier.heightIn(max = 620.dp).testTag("audio")) {
        item { Label("Qari") }
        items(Qari.entries, key = { it.name }) { q -> Choice(q.label, q == chosen, "Whole Quran ${sizeText(files.sizes.total(q, 0..6235))}") { if (reciter.now?.listening == true) reciter.stop(); store.save(p.copy(plan = p.plan.copy(qari = q.name))) } }
        if (journey.qari != chosen && p.session != null) item {
            Column(Modifier.padding(horizontal = 24.dp, vertical = 8.dp)) {
                Text("${journey.qari.label} stays until this portion is memorised. ${chosen.label} begins with the next one.", style = MaterialTheme.typography.bodyMedium)
                TextButton({ reciter.stop(); store.save(journey.restart()) }, Modifier.testTag("restart")) { Text("Use now and start this portion again") }
            }
        }
        item { Label("Downloads for ${chosen.label}") }
        item {
            Row(Modifier.fillMaxWidth().toggleable(settings.mobileDownloads, role = Role.Switch) { settings.allowMobileDownloads(it) }.padding(horizontal = 24.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { Text("Download on mobile data too", style = MaterialTheme.typography.bodyLarge); Text("Otherwise downloads wait for Wi-Fi", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                Switch(settings.mobileDownloads, null)
            }
        }
        if (full) item { Text("There is not enough free space on the phone for this.", Modifier.padding(horizontal = 24.dp, vertical = 8.dp), color = MaterialTheme.colorScheme.error) }
        list?.let { all ->
            val left = all.sumOf { it.left }; val held = files.bytesHeld(chosen)
            item {
                AudioRow("Whole Quran", if (left == 0L) "Downloaded, ${sizeText(held)}" else "${sizeText(left)} to download" + if (held > 0) ", ${sizeText(held)} on the phone" else "", "all",
                    if (active.values.any { it.state != DownloadState.FAILED }) "Stop all" to { downloads.cancelAll() }
                    else if (left > 0) "Download" to { download(all) }
                    else "Delete" to { ask("Delete all recordings of ${chosen.label} from the phone?") { reciter.stop(); files.delete(chosen, null) } })
            }
            items(all, key = { it.juz }) { j ->
                val d = active[j.juz]?.takeIf { j.missing > 0 }; val got = j.all - j.missing
                val started = "$got of ${j.all} recordings"
                val detail = when {
                    j.missing == 0 -> "Downloaded"
                    d?.state == DownloadState.RUNNING -> "$started · downloading"
                    d?.state == DownloadState.WAITING -> if (settings.mobileDownloads) "$started · waiting for the internet" else "$started · waiting for Wi-Fi"
                    d?.state == DownloadState.FAILED -> "$started · stopped. ${d.why.orEmpty()}"
                    got > 1 -> "$started · ${sizeText(j.left)} left"
                    else -> sizeText(j.left)
                }
                AudioRow("Juz ${j.juz}", detail, "${j.juz}", when {
                    j.missing == 0 -> "Delete" to { ask("Delete the recordings of Juz ${j.juz} by ${chosen.label}?") { reciter.stop(); files.delete(chosen, j.juz) } }
                    d != null && d.state != DownloadState.FAILED -> "Stop" to { downloads.cancel(chosen, j.juz) }
                    else -> "Download" to { download(listOf(j)) }
                })
            }
        }
    }
    asking?.let { action ->
        AlertDialog({ asking = null }, { TextButton({ action(); asking = null }) { Text("Delete") } }, dismissButton = { TextButton({ asking = null }) { Text("Keep") } }, title = { Text(question) }, text = { Text("You can download them again. Your progress is not affected.") })
    }
}

@Composable
private fun AudioRow(name: String, detail: String, tag: String, action: Pair<String, () -> Unit>) = Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 12.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
    Column(Modifier.weight(1f)) {
        Text(name, style = MaterialTheme.typography.bodyLarge)
        Text(detail, Modifier.testTag("audio-$tag"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    TextButton(action.second, Modifier.testTag("get-$tag")) { Text(action.first) }
}
