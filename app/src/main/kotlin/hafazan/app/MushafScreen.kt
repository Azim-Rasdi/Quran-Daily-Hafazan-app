package hafazan.app

import hafazan.core.ENDLESS
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.keepScreenOn
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import hafazan.core.PAGE_COUNT
import hafazan.core.Qari
import hafazan.core.listeningClips
import androidx.compose.foundation.lazy.rememberLazyListState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

enum class Sheet { JUMP, DISPLAY, GUIDE, SOURCES, TICK, AUDIO, BACKUP }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MushafScreen(repo: QuranRepository, settings: Settings, store: ProgressStore, reciter: Reciter, onStartHere: () -> Unit) {
    val pager = rememberPagerState(settings.page - 1) { PAGE_COUNT }
    val scope = rememberCoroutineScope(); val snackbar = remember { SnackbarHostState() }
    var sheet by rememberSaveable { mutableStateOf<Sheet?>(null) }
    var selected by rememberSaveable { mutableStateOf<Int?>(null) }
    var zoomed by remember { mutableStateOf(false) }
    val page = pager.currentPage + 1
    val (first, end) = remember(page) { repo.meta.wordsOfPage(page) }
    val known = store.progress.isMemorised(first, end)
    var menu by remember { mutableStateOf(false) }
    var asking by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(pager) { snapshotFlow { pager.settledPage }.collect { settings.showPage(it + 1); zoomed = false } }
    LaunchedEffect(settings.pageView) { zoomed = false } // the zoom belongs to the page view that just closed
    val qari = Qari.of(store.progress.plan.qari) ?: Qari.ALAFASY
    val meta = repo.meta; val range = settings.listen; val now = reciter.now?.takeIf { it.listening }
    var choosing by rememberSaveable { mutableStateOf(false) }
    // The last ayah heard. Play goes on there.
    var last by rememberSaveable { mutableStateOf<Int?>(null) }
    LaunchedEffect(now?.ayah) {
        val ayah = now?.ayah ?: return@LaunchedEffect; val before = last; last = ayah
        // Turns the page with him, unless the user is looking at another one.
        if (ayah !in meta.ayatOnPage(page) && (before == null || before in meta.ayatOnPage(page))) pager.scrollToPage(meta.pageOfAyah(ayah) - 1)
    }
    fun show(p: Int) { if (p != page) scope.launch { pager.scrollToPage(p - 1) } }
    val set = remember(range) { range?.ayat(meta) } // null while the open page is played
    fun play(from: Int, ayat: IntRange, pass: Int = 1) {
        val again = settings.listenAgain; val all = listeningClips(ayat, settings.listenTimes, meta, again, if (pass in 1..again) pass else 1)
        reciter.play(qari, all, all.indexOfFirst { it.ayah == from }); last = from; show(meta.pageOfAyah(from))
    }
    /** From [ayah] on in what is set. Elsewhere its own page is played, and nothing stays set. */
    fun playFrom(ayah: Int, pass: Int = 1) {
        selected = null; if (set != null && ayah !in set) settings.listen(null)
        play(ayah, set?.takeIf { ayah in it } ?: meta.ayatOnPage(meta.pageOfAyah(ayah)), pass)
    }
    fun playOrPause() {
        if (now != null && reciter.playing) return reciter.pause()
        val open = meta.ayatOnPage(page); if (now != null && now.ayah in open) return reciter.resume()
        val ayat = set ?: open; val heard = last
        play(when {
            open.last < ayat.first || open.first > ayat.last || heard == ayat.last -> ayat.first
            heard != null && heard in open && heard in ayat -> heard
            else -> maxOf(open.first, ayat.first)
        }, ayat)
    }
    // One ayah back or on, from what is heard, or was heard last on this page: inside what is set, otherwise through the whole Quran.
    val at = now?.ayah ?: last?.takeIf { it in meta.ayatOnPage(page) }
    fun step(by: Int): (() -> Unit)? {
        val to = (at ?: return null) + by; val pass = now?.pass ?: 1
        return when {
            set == null || at !in set -> if (to in meta.ayahs.indices) ({ playFrom(to) }) else null
            to in set -> ({ playFrom(to, pass) })
            // After the last ayah comes the first, if it is to be heard again.
            by > 0 && now != null && (now.passes == ENDLESS || pass < now.passes) -> ({ playFrom(set.first, pass + 1) })
            else -> null
        }
    }
    fun repeat(times: Int, again: Int) {
        if (times == settings.listenTimes && again == settings.listenAgain) return
        settings.listen(range, times, again); if (now == null) return
        // The same ayah begins again with the new counts.
        if (reciter.playing) playFrom(now.ayah, now.pass) else reciter.stop()
    }
    fun choose(ayah: Int?) { selected = ayah }
    LaunchedEffect(page) { if (selected?.let { it !in repo.meta.ayatOnPage(page) } == true) choose(null) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                expandedHeight = BAR,
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                title = {
                    Column(Modifier.clickable(onClickLabel = say("Go to another page", "Pergi ke halaman lain")) { sheet = Sheet.JUMP }.padding(vertical = 4.dp, horizontal = 4.dp).testTag("where")) {
                        Text(repo.meta.surahsOnPage(page).joinToString(", ") { it.en }, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(say("Page $page · Juz ${repo.meta.juzOfPage(page)}${if (known) " · Memorised" else ""}", "Halaman $page · Juz ${repo.meta.juzOfPage(page)}${if (known) " · Dihafal" else ""}"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                },
                actions = {
                    ViewSwitch(settings, snackbar, scope) { choose(null) }
                    Box {
                        TextButton({ menu = true }) { Text(say("More", "Lagi")) }
                        DropdownMenu(menu, { menu = false }) {
                            fun item(name: String, action: () -> Unit): @Composable () -> Unit = { DropdownMenuItem({ Text(name) }, { menu = false; action() }) }
                            item(say("Display", "Paparan")) { sheet = Sheet.DISPLAY }()
                            item(if (known) say("Page not memorised", "Tanda halaman ini belum dihafal") else say("Page memorised", "Tanda halaman ini sudah dihafal")) {
                                if (!known) store.save(store.progress.mark(first, end))
                                else if (store.progress.hasDates(first, end)) asking = true
                                else store.save(store.progress.unmark(first, end))
                            }()
                            item(say("Qari and downloads", "Qari dan muat turun")) { sheet = Sheet.AUDIO }()
                            item(say("Tick memorised surahs", "Tandakan surah yang sudah dihafal")) { sheet = Sheet.TICK }()
                            item(say("Start hafazan here", "Mulakan hafazan di sini")) { store.save(store.progress.copy(start = page, at = null, begun = true)); onStartHere() }()
                        }
                    }
                },
            )
        },
    ) { inner ->
        Column(Modifier.padding(inner).fillMaxSize().keepScreenOn()) {
            if (!settings.pageView) MeaningsSwitch(settings)
            // The mushaf opens from the right: the next page is to the left.
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                HorizontalPager(pager, Modifier.weight(1f), userScrollEnabled = !zoomed) { i ->
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        val lit = (selected ?: now?.ayah)?.takeIf { it in meta.ayatOnPage(i + 1) }
                        if (settings.pageView) MushafPage(i + 1, repo, settings.script, lit?.let { a -> meta.wordsOfAyah(a).let { (x, y) -> x until y } }, { choose(if (selected == it) null else it) }, { zoomed = it }, Modifier.fillMaxSize().testTag("page"))
                        else {
                            val ayat = meta.ayatOnPage(i + 1).toList(); val list = rememberLazyListState()
                            LaunchedEffect(now?.ayah) { ayat.indexOf(now?.ayah).let { if (it >= 0) list.scrollToItem(it) } }
                            AyahList(ayat, repo, settings.script, if (settings.meanings) settings.translation else Translation.HIDDEN, settings.textSize, Modifier.testTag("ayat"), list, { choose(if (selected == it) null else it) }, current = lit)
                        }
                    }
                }
            }
            val shown = selected
            AnimatedVisibility(shown != null) {
                Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                    Column(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, bottom = 16.dp)) {
                        val ayah = shown ?: return@Column
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(repo.reference(ayah), Modifier.weight(1f), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            TextButton({ playFrom(ayah) }, Modifier.testTag("from-here")) { Text(say("Play from here", "Dengar dari sini")) }
                            TextButton({ choose(null) }) { Text(say("Close", "Tutup")) }
                        }
                        if ((settings.pageView || !settings.meanings) && settings.translation != Translation.HIDDEN)
                        Column(Modifier.heightIn(max = 180.dp).verticalScroll(rememberScrollState()).padding(end = 12.dp).testTag("translation")) { TranslationText(ayah, repo, settings.translation) }
                    }
                }
            }
            // Not as ::playOrPause: Compose takes such references for unchanged and would keep an old page and range.
            PlayBar(meta, settings, reciter, now, { playOrPause() }, step(-1), step(1), { choosing = true }, { a, b -> repeat(a, b) })
        }
    }
    if (choosing) RangeSheet(meta, range, page, qari, { choosing = false }, { choosing = false; sheet = Sheet.AUDIO }) { r ->
        choosing = false; if (r != range) { if (now != null) reciter.stop(); settings.listen(r); last = null }
        r?.ayat(meta)?.let { if (meta.ayatOnPage(page).last < it.first || meta.ayatOnPage(page).first > it.last) show(meta.pageOfAyah(it.first)) }
    }
    if (asking) ForgetDialog(say("page $page", "halaman $page"), { asking = false }) { store.save(store.progress.unmark(first, end)) }
    if (sheet == Sheet.JUMP) JumpSheet(repo.meta, { sheet = null }) { p -> sheet = null; scope.launch { pager.scrollToPage(p - 1) } }
    else CommonSheets(sheet, repo, settings, store, reciter) { sheet = it }
}

/** Changes between page view and ayah view, or explains why IndoPak has only one. */
@Composable
fun ViewSwitch(settings: Settings, snackbar: SnackbarHostState, scope: CoroutineScope, onSwitch: () -> Unit = {}) = TextButton({
    if (settings.script == Script.INDOPAK) scope.launch {
        val r = snackbar.showSnackbar(say("IndoPak mushafs break their lines differently, so there is no page view for it.", "Mushaf IndoPak membahagikan baris secara berbeza, jadi tiada mod halaman untuknya."), say("Use Uthmani", "Guna Uthmani"), duration = SnackbarDuration.Long)
        if (r == SnackbarResult.ActionPerformed) { settings.use(Script.TAJWID); settings.usePageView(true) }
    } else { settings.usePageView(!settings.pageView); onSwitch() }
}, Modifier.testTag("view")) { Text(if (settings.pageView) say("Ayah view", "Mod ayat") else say("Page view", "Mod halaman")) }

@Composable
fun CommonSheets(sheet: Sheet?, repo: QuranRepository, settings: Settings, store: ProgressStore, reciter: Reciter, open: (Sheet?) -> Unit) = when (sheet) {
    Sheet.DISPLAY -> DisplaySheet(repo, settings, { open(null) }, open)
    Sheet.GUIDE -> TajwidGuide(repo.meta) { open(null) }
    Sheet.SOURCES -> Sources { open(null) }
    Sheet.TICK -> TickSheet(repo.meta, store) { open(null) }
    Sheet.AUDIO -> AudioSheet(repo.meta, settings, store, reciter) { open(null) }
    Sheet.BACKUP -> BackupSheet(repo.meta, settings, store, reciter) { open(null) }
    Sheet.JUMP, null -> Unit
}
