package hafazan.app

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import hafazan.core.Qari
import hafazan.core.RevisionPage
import hafazan.core.clips
import hafazan.core.revisionOf
import kotlinx.coroutines.launch

private fun since(last: Long?, day: Long) = when {
    last == null -> say("Not revised yet", "Belum dimurajaah")
    last >= day -> say("Recited today", "Dibaca hari ini")
    last == day - 1 -> say("Last recited yesterday", "Kali terakhir dibaca semalam")
    else -> say("Last recited ${day - last} days ago", "Kali terakhir dibaca ${day - last} hari lalu")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RevisionScreen(repo: QuranRepository, settings: Settings, store: ProgressStore, reciter: Reciter) {
    val progress = store.progress; val meta = repo.meta; val day = currentDay()
    val pages = remember(progress, day) { revisionOf(progress, day, meta) }
    var open by rememberSaveable { mutableStateOf<Int?>(null) }
    val scope = rememberCoroutineScope(); val snackbar = remember { SnackbarHostState() }
    val shown = pages.find { it.page == open }
    fun name(r: RevisionPage) = r.pieces.map { meta.ayahs[it.ayah].s }.distinct().joinToString(", ") { meta.surahs[it - 1].en }
    fun close() { reciter.hush(); open = null }
    fun recited(page: Int) {
        val before = store.progress.revised[page]; close(); store.save(store.progress.revised(page, day))
        scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            if (snackbar.showSnackbar(say("Page $page recited", "Halaman $page sudah dibaca"), say("Undo", "Batalkan"), duration = SnackbarDuration.Short) == SnackbarResult.ActionPerformed)
                store.save(store.progress.run { copy(revised = if (before == null) revised - page else revised + (page to before)) })
        }
    }
    BackHandler(shown != null) { close() }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                title = {
                    if (shown == null) Text(say("Revision", "Murajaah")) else Column {
                        Text(name(shown), style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(say("Page ${shown.page} · ${since(shown.last, day)}", "Hlm. ${shown.page} · ${since(shown.last, day)}"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                },
                actions = { if (shown != null) { ViewSwitch(settings, snackbar, scope); TextButton({ close() }, Modifier.testTag("close")) { Text(say("Close", "Tutup")) } } },
            )
        },
    ) { inner ->
        Column(Modifier.padding(inner).fillMaxSize()) {
            if (pages.isEmpty()) Message(say("Nothing to revise yet", "Belum ada yang perlu dimurajaah"), say("What you memorise appears here from the next day. Surahs you already know appear once you tick them in Hafazan, Settings.", "Apa yang anda hafal akan muncul di sini mulai keesokan harinya. Surah yang sudah anda hafal akan muncul setelah ditanda dalam Hafazan, Tetapan."))
            else if (shown == null) LazyColumn(Modifier.testTag("revision")) {
                item {
                    Text(say("${pages.size} ${if (pages.size == 1) "page" else "pages"}, longest unrevised first. Recited today: ${pages.count { it.last == day }}.", "${pages.size} halaman, yang paling lama tidak dimurajaah didahulukan. Dibaca hari ini: ${pages.count { it.last == day }}."),
                        Modifier.padding(horizontal = 24.dp, vertical = 8.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                items(pages, key = { it.page }) { r ->
                    Column(Modifier.fillMaxWidth().clickable { reciter.hush(); open = r.page }.padding(horizontal = 24.dp, vertical = 12.dp).testTag("revise-${r.page}")) {
                        Text(name(r), style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(say("Page ${r.page} · Juz ${meta.juzOfPage(r.page)} · ${since(r.last, day)}", "Halaman ${r.page} · Juz ${meta.juzOfPage(r.page)} · ${since(r.last, day)}"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            } else {
                var hidden by rememberSaveable(shown.page) { mutableStateOf(true) }
                val qari = Qari.of(progress.plan.qari) ?: Qari.ALAFASY; val (first, end) = meta.wordsOfPage(shown.page)
                val ayat = shown.pieces.map { it.ayah }.distinct()
                Recital(shown.page, first, end, shown.pieces, hidden, repo, settings, reciter, Modifier.weight(1f)) { reciter.play(qari, clips(ayat.drop(ayat.indexOf(it).coerceAtLeast(0)), 1, meta)) }
                HorizontalDivider()
                Surface(color = MaterialTheme.colorScheme.surfaceContainerLow) {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Heard(reciter, qari, meta, if (hidden) say("Recite from memory. Tap an ayah's place to check it.", "Baca daripada hafazan. Sentuh tempat ayat untuk menyemak.") else say("Recite the bright part.", "Baca bahagian yang terang."))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            PlayButton(reciter, qari, clips(ayat, 1, meta))
                            SoftButton({ hidden = !hidden }, Modifier.heightIn(min = CONTROL).testTag("hide")) { Text(if (hidden) say("Show text", "Papar teks") else say("Hide text", "Sorok teks")) }
                            Button({ recited(shown.page) }, Modifier.weight(1f).heightIn(min = CONTROL).testTag("recited")) { Text(say("Recited", "Sudah dibaca")) }
                        }
                    }
                }
            }
        }
    }
}
