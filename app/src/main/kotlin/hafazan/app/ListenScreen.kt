package hafazan.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import hafazan.core.ENDLESS
import hafazan.core.PAGE_COUNT
import hafazan.core.Qari
import hafazan.core.QuranMeta
import hafazan.core.listeningClips
import hafazan.core.pagesOfJuz
import hafazan.core.parsePage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private fun speedText(percent: Int) = "${(percent / 100.0).toString().removeSuffix(".0")}×"

/** How often to repeat, out of [choices], and how fast the qari recites. */
@Composable
fun RepeatAndSpeed(choices: List<Int>, chosen: Int, settings: Settings, onRepeat: (Int) -> Unit) = Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
    Text("Repeat", Modifier.weight(1f).padding(start = 4.dp), style = MaterialTheme.typography.bodyMedium, maxLines = 1)
    choices.forEach { n ->
        val said = when (n) { ENDLESS -> "Repeat until stopped"; 1 -> "Play once"; else -> "Repeat $n times" }
        FilterChip(chosen == n, { onRepeat(n) }, { Text(if (n == ENDLESS) "∞" else "$n", style = MaterialTheme.typography.titleMedium) }, Modifier.heightIn(min = 44.dp).testTag("repeat-$n").semantics { contentDescription = said })
    }
    Box {
        var open by remember { mutableStateOf(false) }
        TextButton({ open = true }, Modifier.heightIn(min = 44.dp).testTag("speed").semantics { contentDescription = "Speed ${speedText(settings.speed)}" }, contentPadding = PaddingValues(horizontal = 8.dp)) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) { Text("Speed", style = MaterialTheme.typography.labelSmall); Text(speedText(settings.speed)) }
        }
        DropdownMenu(open, { open = false }) {
            SPEEDS.forEach { s -> DropdownMenuItem({ Text(speedText(s) + if (s == settings.speed) "  ✓" else "") }, { open = false; settings.useSpeed(s) }, Modifier.testTag("speed-$s")) }
        }
    }
}

/** Plays a range of pages. It goes on with the screen off and while other parts of the app are used. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ListenScreen(repo: QuranRepository, settings: Settings, store: ProgressStore, reciter: Reciter) {
    val meta = repo.meta; val range = settings.listen; val times = settings.listenTimes
    val qari = Qari.of(store.progress.plan.qari) ?: Qari.ALAFASY
    val snackbar = remember { SnackbarHostState() }; val scope = rememberCoroutineScope()
    var sheet by rememberSaveable { mutableStateOf<Sheet?>(null) }; var choosing by rememberSaveable { mutableStateOf(false) }
    val clips = remember(range, times) { listeningClips(range, times, meta) }
    val now = reciter.now?.takeIf { it.listening }
    // The page stays where he stopped.
    var last by rememberSaveable(range) { mutableStateOf(meta.ayatOnPage(range.first).first) }
    LaunchedEffect(now?.ayah) { now?.let { last = it.ayah } }
    val at = now?.ayah ?: last; val page = remember(at) { meta.pageOfAyah(at) }
    fun play(from: Int, repeat: Int = times) = listeningClips(range, repeat, meta).let { all -> reciter.play(qari, all, repeat != 1, all.indexOfFirst { it.ayah == from }.coerceAtLeast(0)) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                title = {
                    Column {
                        Text(repo.reference(at), Modifier.testTag("heard"), style = MaterialTheme.typography.titleMedium, maxLines = 1)
                        Text("Page $page · Juz ${meta.juzOfPage(page)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                },
                actions = { ViewSwitch(settings, snackbar, scope); TextButton({ sheet = Sheet.AUDIO }, Modifier.testTag("qari")) { Text("Qari") } },
            )
        },
    ) { inner ->
        Column(Modifier.padding(inner).fillMaxSize()) {
            val body = Modifier.weight(1f).fillMaxWidth()
            val tap: (Int) -> Unit = { play(it) }
            if (settings.pageView) MushafPage(page, repo, settings.script, now?.let { meta.wordsOfAyah(it.ayah).let { (a, b) -> a until b } }, tap, {}, body.testTag("page"))
            else {
                val ayat = meta.ayatOnPage(page).toList(); val list = rememberLazyListState()
                LaunchedEffect(at) { list.scrollToItem(ayat.indexOf(at).coerceAtLeast(0)) }
                AyahList(ayat, repo, settings.script, settings.translation, settings.textSize, body.testTag("ayat"), list, tap, current = now?.ayah)
            }
            Surface(color = MaterialTheme.colorScheme.surfaceContainerLow) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    RepeatAndSpeed(LISTEN_TIMES, times, settings) { n -> if (n != times) { settings.listen(range, n); if (now != null) if (reciter.playing) play(now.ayah, n) else reciter.stop() } }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        FilledTonalIconButton({ if (now == null) play(last) else if (reciter.playing) reciter.pause() else reciter.resume() }, Modifier.size(52.dp).testTag("play")) {
                            val on = now != null && reciter.playing
                            Icon(painterResource(if (on) R.drawable.pause else R.drawable.play), if (on) "Pause ${qari.label}" else "Play ${qari.label}")
                        }
                        OutlinedButton({ choosing = true }, Modifier.weight(1f).heightIn(min = 52.dp).testTag("range")) { Text(rangeText(range, meta)) }
                    }
                    val files = remember(qari) { AudioFiles.get(store.context) }; val version by files.version.collectAsState()
                    val missing by produceState<Int?>(null, qari, range, version) { value = withContext(Dispatchers.Default) { clips.map { it.file }.distinct().count { !files.has(qari, it) } } }
                    if (reciter.problem != null) Text(reciter.problem!!, Modifier.testTag("problem"), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                    else Text(when (missing) { null -> ""; 0 -> "${qari.label} · downloaded. Goes on with the screen off."; else -> "${qari.label} · uses the internet. Download in Qari to listen offline." }, Modifier.testTag("source"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
    if (choosing) RangeSheet(meta, range, { choosing = false }) { choosing = false; if (it != range) { reciter.stop(); settings.listen(it, times) } }
    CommonSheets(sheet, repo, settings, store, reciter) { sheet = it }
}

private fun rangeText(r: IntRange, meta: QuranMeta) = meta.juz.find { pagesOfJuz(it.n, meta) == r }?.let { "Juz ${it.n} · pages ${r.first} to ${r.last}" } ?: if (r.first == r.last) "Page ${r.first}" else "Pages ${r.first} to ${r.last}"

@Composable
private fun RangeSheet(meta: QuranMeta, range: IntRange, onClose: () -> Unit, onRange: (IntRange) -> Unit) = Panel("What to listen to", onClose) {
    var from by rememberSaveable { mutableStateOf("${range.first}") }; var to by rememberSaveable { mutableStateOf("${range.last}") }
    val a = parsePage(from); val b = parsePage(to); val good = a != null && b != null && a <= b
    LazyColumn(Modifier.heightIn(max = 620.dp).testTag("ranges")) {
        item {
            Row(Modifier.padding(horizontal = 24.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                val digits = KeyboardOptions(keyboardType = KeyboardType.Number)
                OutlinedTextField(from, { from = it }, Modifier.weight(1f).testTag("from"), label = { Text("From page") }, singleLine = true, isError = a == null, keyboardOptions = digits)
                OutlinedTextField(to, { to = it }, Modifier.weight(1f).testTag("to"), label = { Text("To page") }, singleLine = true, isError = b == null || (a != null && a > b), keyboardOptions = digits)
            }
            if (!good) Text(if (a != null && b != null) "The last page comes before the first." else "Enter pages from 1 to $PAGE_COUNT", Modifier.padding(horizontal = 24.dp, vertical = 4.dp), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            Button({ onRange(a!!..b!!) }, Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp).testTag("set-range"), enabled = good) { Text("Use these pages") }
            Label("Or a whole juz")
        }
        items((1..30).toList(), key = { it }) { j -> pagesOfJuz(j, meta).let { r -> Choice("Juz $j", r == range, "Pages ${r.first} to ${r.last}") { onRange(r) } } }
    }
}
