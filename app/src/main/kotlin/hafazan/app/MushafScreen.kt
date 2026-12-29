package hafazan.app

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
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalContext
import hafazan.core.PAGE_COUNT
import hafazan.core.Qari
import hafazan.core.clips
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

enum class Sheet { JUMP, DISPLAY, GUIDE, SOURCES, PLAN, TICK, AUDIO, BACKUP }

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
    val files = AudioFiles.get(LocalContext.current)
    fun choose(ayah: Int?) {
        selected = ayah; reciter.hush()
        // A tap plays only what is already on the phone. The Play button also plays online.
        if (ayah != null) clips(listOf(ayah), 1, repo.meta).let { c -> if (c.all { files.has(qari, it.file) }) reciter.play(qari, c) }
    }
    LaunchedEffect(page) { if (selected?.let { it !in repo.meta.ayatOnPage(page) } == true) choose(null) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                title = {
                    Column(Modifier.clickable(onClickLabel = "Go to another page") { sheet = Sheet.JUMP }.padding(vertical = 4.dp, horizontal = 4.dp).testTag("where")) {
                        Text(repo.meta.surahsOnPage(page).joinToString(", ") { it.en }, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("Page $page · Juz ${repo.meta.juzOfPage(page)}${if (known) " · Memorised" else ""}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                },
                actions = {
                    ViewSwitch(settings, snackbar, scope) { choose(null) }
                    Box {
                        TextButton({ menu = true }) { Text("More") }
                        DropdownMenu(menu, { menu = false }) {
                            fun item(name: String, action: () -> Unit): @Composable () -> Unit = { DropdownMenuItem({ Text(name) }, { menu = false; action() }) }
                            item("Display") { sheet = Sheet.DISPLAY }()
                            item(if (known) "Page not memorised" else "Page memorised") {
                                if (!known) store.save(store.progress.mark(first, end))
                                else if (store.progress.hasDates(first, end)) asking = true
                                else store.save(store.progress.unmark(first, end))
                            }()
                            item("Qari and downloads") { sheet = Sheet.AUDIO }()
                            item("Tick memorised surahs") { sheet = Sheet.TICK }()
                            item("Start hafazan here") { store.save(store.progress.copy(start = page, at = null, begun = true)); onStartHere() }()
                        }
                    }
                },
            )
        },
    ) { inner ->
        Column(Modifier.padding(inner).fillMaxSize()) {
            // The mushaf opens from the right: the next page is to the left.
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                HorizontalPager(pager, Modifier.weight(1f), userScrollEnabled = !zoomed) { i ->
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        if (settings.pageView) MushafPage(i + 1, repo, settings.script, selected?.let { a -> repo.meta.wordsOfAyah(a).let { (x, y) -> x until y } }, { choose(if (selected == it) null else it) }, { zoomed = it }, Modifier.fillMaxSize().testTag("page"))
                        else AyahList(repo.meta.ayatOnPage(i + 1).toList(), repo, settings.script, settings.translation, settings.textSize, Modifier.testTag("ayat"), onTap = { choose(if (selected == it) null else it) }, current = selected)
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
                            PlayButton(reciter, qari, clips(listOf(ayah), 1, repo.meta))
                            TextButton({ choose(null) }) { Text("Close") }
                        }
                        reciter.problem?.let { Text(it, Modifier.testTag("problem"), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium) }
                        if (settings.pageView && settings.translation != Translation.HIDDEN)
                        Column(Modifier.heightIn(max = 180.dp).verticalScroll(rememberScrollState()).padding(end = 12.dp).testTag("translation")) { TranslationText(ayah, repo, settings.translation) }
                    }
                }
            }
        }
    }
    if (asking) ForgetDialog("page $page", { asking = false }) { store.save(store.progress.unmark(first, end)) }
    if (sheet == Sheet.JUMP) JumpSheet(repo.meta, { sheet = null }) { p -> sheet = null; scope.launch { pager.scrollToPage(p - 1) } }
    else CommonSheets(sheet, repo, settings, store, reciter) { sheet = it }
}

/** Changes between page view and ayah view, or explains why IndoPak has only one. */
@Composable
fun ViewSwitch(settings: Settings, snackbar: SnackbarHostState, scope: CoroutineScope, onSwitch: () -> Unit = {}) = TextButton({
    if (settings.script == Script.INDOPAK) scope.launch {
        val r = snackbar.showSnackbar("IndoPak mushafs break their lines differently, so there is no page view for it.", "Use Uthmani", duration = SnackbarDuration.Long)
        if (r == SnackbarResult.ActionPerformed) { settings.use(Script.TAJWID); settings.usePageView(true) }
    } else { settings.usePageView(!settings.pageView); onSwitch() }
}, Modifier.testTag("view")) { Text(if (settings.pageView) "Ayah view" else "Page view") }

@Composable
fun CommonSheets(sheet: Sheet?, repo: QuranRepository, settings: Settings, store: ProgressStore, reciter: Reciter, open: (Sheet?) -> Unit) = when (sheet) {
    Sheet.DISPLAY -> DisplaySheet(repo, settings, { open(null) }, open)
    Sheet.GUIDE -> TajwidGuide(repo.meta) { open(null) }
    Sheet.SOURCES -> Sources { open(null) }
    Sheet.PLAN -> PlanSheet(repo.meta, store, { open(null) }, open)
    Sheet.TICK -> TickSheet(repo.meta, store) { open(null) }
    Sheet.AUDIO -> AudioSheet(repo.meta, settings, store, reciter) { open(null) }
    Sheet.BACKUP -> BackupSheet(repo.meta, settings, store, reciter) { open(null) }
    Sheet.JUMP, null -> Unit
}
