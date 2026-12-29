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
import androidx.compose.material3.SwitchDefaults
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
fun PlayButton(reciter: Reciter, qari: Qari, clips: List<Clip>) {
    val mine = reciter.now != null && reciter.now in clips
    FilledTonalIconButton({ if (!mine) reciter.play(qari, clips) else if (reciter.playing) reciter.pause() else reciter.resume() }, Modifier.size(CONTROL).testTag("play")) {
        val on = mine && reciter.playing
        Icon(painterResource(if (on) R.drawable.pause else R.drawable.play), if (on) say("Pause ${qari.said}", "Jeda ${qari.said}") else say("Play ${qari.said}", "Dengar ${qari.said}"))
    }
}

/** The recordings' names are in core; only the teaching one has words to translate. */
val Qari.said get() = if (this == Qari.HUSARY_MUALLIM) say(label, "al-Husary, bacaan mengajar (Muallim)") else label

private fun whyText(why: String?) = when (why?.substringBefore(' ')) {
    NO_SPACE -> say("Not enough space on the phone", "Ruang telefon tidak cukup")
    NOT_THERE -> why.substringAfter(' ').let { say("Not on the server: $it", "Tiada pada pelayan: $it") }
    else -> ""
}

private class JuzAudio(val juz: Int, val missing: Int, val all: Int, val left: Long)

@Composable
fun AudioSheet(meta: QuranMeta, settings: Settings, store: ProgressStore, reciter: Reciter, onClose: () -> Unit) = Panel(say("Qari and downloads", "Qari dan muat turun"), onClose) {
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
        items(Qari.entries, key = { it.name }) { q -> Choice(q.said, q == chosen, say("Whole Quran ${sizeText(files.sizes.total(q, 0..6235))}", "Seluruh al-Quran ${sizeText(files.sizes.total(q, 0..6235))}")) { if (reciter.now?.listening == true) reciter.stop(); store.save(p.copy(plan = p.plan.copy(qari = q.name))) } }
        if (journey.qari != chosen && p.session != null) item {
            Column(Modifier.padding(horizontal = 24.dp, vertical = 8.dp)) {
                Text(say("${journey.qari.said} stays until this portion is memorised. ${chosen.said} begins with the next one.", "${journey.qari.said} kekal hingga bahagian ini dihafal. ${chosen.said} bermula pada bahagian seterusnya."), style = MaterialTheme.typography.bodyMedium)
                TextButton({ reciter.stop(); store.save(journey.restart()) }, Modifier.testTag("restart")) { Text(say("Use now and start this portion again", "Guna sekarang dan mulakan semula bahagian ini")) }
            }
        }
        item { Label(say("Downloads for ${chosen.said}", "Muat turun bagi ${chosen.said}")) }
        item {
            Row(Modifier.fillMaxWidth().toggleable(settings.mobileDownloads, role = Role.Switch) { settings.allowMobileDownloads(it) }.padding(horizontal = 24.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { Text(say("Download on mobile data too", "Muat turun juga dengan data mudah alih"), style = MaterialTheme.typography.bodyLarge); Text(say("Otherwise downloads wait for Wi-Fi", "Jika tidak, muat turun menunggu Wi-Fi"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                Switch(settings.mobileDownloads, null, colors = SwitchDefaults.colors(checkedTrackColor = MaterialTheme.colorScheme.tertiary))
            }
        }
        if (full) item { Text(say("There is not enough free space on the phone for this.", "Ruang kosong pada telefon tidak cukup untuk ini."), Modifier.padding(horizontal = 24.dp, vertical = 8.dp), color = MaterialTheme.colorScheme.error) }
        list?.let { all ->
            val left = all.sumOf { it.left }; val held = files.bytesHeld(chosen)
            item {
                AudioRow(say("Whole Quran", "Seluruh al-Quran"), if (left == 0L) say("Downloaded, ${sizeText(held)}", "Sudah dimuat turun, ${sizeText(held)}") else say("${sizeText(left)} to download", "${sizeText(left)} untuk dimuat turun") + if (held > 0) say(", ${sizeText(held)} on the phone", ", ${sizeText(held)} pada telefon") else "", "all",
                    if (active.values.any { it.state != DownloadState.FAILED }) say("Stop all", "Henti semua") to { downloads.cancelAll() }
                    else if (left > 0) say("Download", "Muat turun") to { download(all) }
                    else say("Delete", "Padam") to { ask(say("Delete all recordings of ${chosen.said} from the phone?", "Padam semua rakaman ${chosen.said} daripada telefon?")) { reciter.stop(); files.delete(chosen, null) } })
            }
            items(all, key = { it.juz }) { j ->
                val d = active[j.juz]?.takeIf { j.missing > 0 }; val got = j.all - j.missing
                val started = say("$got of ${j.all} recordings", "$got daripada ${j.all} rakaman")
                val detail = when {
                    j.missing == 0 -> say("Downloaded", "Sudah dimuat turun")
                    d?.state == DownloadState.RUNNING -> say("$started · downloading", "$started · sedang dimuat turun")
                    d?.state == DownloadState.WAITING -> if (settings.mobileDownloads) say("$started · waiting for the internet", "$started · menunggu internet") else say("$started · waiting for Wi-Fi", "$started · menunggu Wi-Fi")
                    d?.state == DownloadState.FAILED -> say("$started · stopped. ${whyText(d.why)}", "$started · terhenti. ${whyText(d.why)}")
                    got > 1 -> say("$started · ${sizeText(j.left)} left", "$started · baki ${sizeText(j.left)}")
                    else -> sizeText(j.left)
                }
                AudioRow("Juz ${j.juz}", detail, "${j.juz}", when {
                    j.missing == 0 -> say("Delete", "Padam") to { ask(say("Delete the recordings of Juz ${j.juz} by ${chosen.said}?", "Padam rakaman Juz ${j.juz} oleh ${chosen.said}?")) { reciter.stop(); files.delete(chosen, j.juz) } }
                    d != null && d.state != DownloadState.FAILED -> say("Stop", "Henti") to { downloads.cancel(chosen, j.juz) }
                    else -> say("Download", "Muat turun") to { download(listOf(j)) }
                })
            }
        }
    }
    asking?.let { action ->
        AlertDialog({ asking = null }, { TextButton({ action(); asking = null }) { Text(say("Delete", "Padam")) } }, dismissButton = { TextButton({ asking = null }) { Text(say("Keep", "Kekalkan")) } }, title = { Text(question) }, text = { Text(say("You can download them again. Your progress is not affected.", "Anda boleh memuat turunnya semula. Kemajuan anda tidak terjejas.")) })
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
