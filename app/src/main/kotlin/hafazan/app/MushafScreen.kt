package hafazan.app

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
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
import hafazan.core.PAGE_COUNT
import kotlinx.coroutines.launch

enum class Sheet { JUMP, DISPLAY, GUIDE, SOURCES }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MushafScreen(repo: QuranRepository, settings: Settings) {
    val pager = rememberPagerState(settings.page - 1) { PAGE_COUNT }
    val scope = rememberCoroutineScope(); val snackbar = remember { SnackbarHostState() }
    var sheet by rememberSaveable { mutableStateOf<Sheet?>(null) }
    var selected by rememberSaveable { mutableStateOf<Int?>(null) }
    var zoomed by remember { mutableStateOf(false) }
    val page = pager.currentPage + 1

    LaunchedEffect(pager) { snapshotFlow { pager.settledPage }.collect { settings.showPage(it + 1); zoomed = false } }
    LaunchedEffect(settings.pageView) { zoomed = false } // the zoom belongs to the page view that just closed
    LaunchedEffect(page) { if (selected?.let { it !in repo.meta.ayatOnPage(page) } == true) selected = null }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                title = {
                    Column(Modifier.clickable(onClickLabel = "Go to another page") { sheet = Sheet.JUMP }.padding(vertical = 4.dp, horizontal = 4.dp).testTag("where")) {
                        Text(repo.meta.surahsOnPage(page).joinToString(", ") { it.en }, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("Page $page · Juz ${repo.meta.juzOfPage(page)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                },
                actions = {
                    TextButton({
                        if (settings.script == Script.INDOPAK) scope.launch {
                            val r = snackbar.showSnackbar("IndoPak mushafs break their lines differently, so there is no page view for it.", "Use Uthmani", duration = SnackbarDuration.Long)
                            if (r == SnackbarResult.ActionPerformed) { settings.use(Script.TAJWID); settings.usePageView(true) }
                        } else { settings.usePageView(!settings.pageView); selected = null }
                    }, Modifier.testTag("view")) { Text(if (settings.pageView) "Ayah view" else "Page view") }
                    TextButton({ sheet = Sheet.DISPLAY }) { Text("Display") }
                },
            )
        },
    ) { inner ->
        Column(Modifier.padding(inner).fillMaxSize()) {
            // The mushaf opens from the right: the next page is to the left.
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                HorizontalPager(pager, Modifier.weight(1f), userScrollEnabled = !zoomed) { i ->
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        if (settings.pageView) MushafPage(i + 1, repo, settings.script, selected, { selected = if (selected == it) null else it }, { zoomed = it }, Modifier.fillMaxSize().testTag("page"))
                        else AyahList(i + 1, repo, settings.script, settings.translation, Modifier.testTag("ayat"))
                    }
                }
            }
            val shown = selected.takeIf { settings.pageView && settings.translation != Translation.HIDDEN }
            AnimatedVisibility(shown != null) {
                Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                    Column(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, bottom = 16.dp)) {
                        val ayah = shown ?: return@Column
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(repo.reference(ayah), Modifier.weight(1f), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            TextButton({ selected = null }) { Text("Close") }
                        }
                        Column(Modifier.heightIn(max = 180.dp).verticalScroll(rememberScrollState()).padding(end = 12.dp).testTag("translation")) { TranslationText(ayah, repo, settings.translation) }
                    }
                }
            }
        }
    }
    when (sheet) {
        Sheet.JUMP -> JumpSheet(repo.meta, { sheet = null }) { p -> sheet = null; scope.launch { pager.scrollToPage(p - 1) } }
        Sheet.DISPLAY -> DisplaySheet(settings, { sheet = null }) { sheet = it }
        Sheet.GUIDE -> TajwidGuide(repo.meta) { sheet = null }
        Sheet.SOURCES -> Sources { sheet = null }
        null -> Unit
    }
}
