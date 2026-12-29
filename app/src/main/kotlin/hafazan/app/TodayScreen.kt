package hafazan.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import hafazan.core.Journey
import hafazan.core.Piece
import hafazan.core.Progress
import hafazan.core.Step
import kotlinx.coroutines.delay

/** Today's day number, kept right while the app stays open over midnight. */
@Composable
private fun currentDay(): Long {
    var day by remember { mutableLongStateOf(today()) }
    LaunchedEffect(Unit) { while (true) { delay(20_000); day = today() } }
    return day
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TodayScreen(repo: QuranRepository, settings: Settings, store: ProgressStore, reciter: Reciter, onOpenPage: (Int) -> Unit) {
    val progress = store.progress; val meta = repo.meta; val day = currentDay()
    val journey = remember(progress) { Journey(meta, progress) }
    val scope = rememberCoroutineScope(); val snackbar = remember { SnackbarHostState() }
    var sheet by rememberSaveable { mutableStateOf<Sheet?>(null) }
    val portion = journey.portion; val done = progress.isDone(day)
    val working = progress.begun && portion != null && !done

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                title = {
                    if (working) Column(Modifier.testTag("today")) {
                        Text(meta.surahs[meta.ayahs[journey.pieces.first().ayah].s - 1].en, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("Page ${portion.page} · Part ${portion.part} of ${portion.parts}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else Text("Today", Modifier.testTag("today"))
                },
                actions = {
                    if (working) ViewSwitch(settings, snackbar, scope)
                    TextButton({ sheet = Sheet.PLAN }) { Text("Settings") }
                },
            )
        },
    ) { inner ->
        Column(Modifier.padding(inner).fillMaxSize()) {
            when {
                done -> DoneToday(repo, journey, day, store, onOpenPage)
                portion == null -> Message("Alhamdulillah", "Every page of the Quran is marked as memorised. Keep it with regular revision.")
                !progress.begun -> Welcome(repo, store) { sheet = Sheet.TICK }
                else -> Session(repo, settings, journey, day, store, reciter, Modifier.weight(1f))
            }
        }
    }
    CommonSheets(sheet, repo, settings, store, reciter) { sheet = it }
}

@Composable
private fun Message(title: String, text: String) = Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Text(title, style = MaterialTheme.typography.headlineSmall)
    Text(text, style = MaterialTheme.typography.bodyLarge)
}

@Composable
private fun Welcome(repo: QuranRepository, store: ProgressStore, onTick: () -> Unit) = Column(Modifier.verticalScroll(rememberScrollState())) {
    Message("Assalamu'alaikum", "Choose how much to memorise each day. You can change it at any time without losing progress.")
    SizeChoices(repo.meta, store)
    Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Hafazan starts at Juz 30. Tick what you have already memorised, and the app will skip it.", style = MaterialTheme.typography.bodyLarge)
        OutlinedButton(onTick, Modifier.fillMaxWidth()) { Text("Tick memorised surahs") }
        Button({ store.save(store.progress.copy(begun = true)) }, Modifier.fillMaxWidth().testTag("begin")) { Text("Begin") }
    }
}

@Composable
private fun DoneToday(repo: QuranRepository, journey: Journey, day: Long, store: ProgressStore, onOpenPage: (Int) -> Unit) = Column(Modifier.verticalScroll(rememberScrollState())) {
    val meta = repo.meta; val done = journey.progress.done ?: return@Column
    val from = meta.ayahOfWord(done.first); val to = meta.ayahOfWord(done.end - 1); val page = (1..604).first { meta.wordsOfPage(it).second > done.first }
    val part = if (from == to) repo.reference(from) else "${repo.reference(from)} to ${meta.ayahs[to].s}:${meta.ayahs[to].a}"
    Message("Alhamdulillah, done for today", "$part, page $page. Recite it in your prayers today to make it firm.")
    Column(Modifier.padding(horizontal = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        JuzProgress(repo, journey, day)
        OutlinedButton({ onOpenPage(page) }, Modifier.fillMaxWidth()) { Text("Open page $page") }
        if (journey.portion != null) OutlinedButton({ store.save(journey.progress.continueToday()) }, Modifier.fillMaxWidth().testTag("early")) { Text("Begin the next portion now") }
        TextButton({ store.save(journey.progress.undo()) }, Modifier.testTag("undo")) { Text("Undo: not memorised yet") }
    }
}

@Composable
private fun JuzProgress(repo: QuranRepository, journey: Journey, day: Long) {
    val juz = journey.juz ?: return; val (known, all) = remember(journey) { journey.juzPages(juz) }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        LinearProgressIndicator({ known / all.toFloat() }, Modifier.fillMaxWidth())
        Text("Juz $juz: $known of $all pages. At one portion a day, finished around ${dateOf(journey.finishDay(day, journey.remainingInJuz))}, in shaa Allah.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun Session(repo: QuranRepository, settings: Settings, journey: Journey, day: Long, store: ProgressStore, reciter: Reciter, modifier: Modifier) {
    val portion = journey.portion ?: return; val meta = repo.meta
    val session = journey.session; val pieces = journey.pieces; val piece = pieces[session.piece]
    // Ayat looked at while reciting from memory. They close again at the next recitation.
    var peeked by remember(session) { mutableStateOf(emptySet<Int>()) }
    var translated by rememberSaveable { mutableStateOf<Int?>(null) }
    val hidden: List<Piece> = when (session.step) {
        Step.LISTEN, Step.LOOK -> emptyList()
        Step.HIDE -> listOf(piece)
        Step.JOIN -> pieces.take(session.piece + 1)
        Step.TEST -> pieces
    }
    // Keyed on what they show, so the page is drawn again whenever that changes.
    val look: (Int) -> Look = remember(journey, peeked) {
        { word ->
            val p = pieces.find { word >= it.first && word < it.end }
            if (p == null) Look.DIMMED else if (p in hidden && p.ayah !in peeked) Look.HIDDEN else Look.SHOWN
        }
    }
    val tap: (Int) -> Unit = { ayah ->
        if (hidden.any { it.ayah == ayah }) peeked = if (ayah in peeked) peeked - ayah else peeked + ayah
        else if (settings.pageView && settings.translation != Translation.HIDDEN) translated = ayah
    }
    val heard = reciter.now?.ayah?.let { a -> pieces.filter { it.ayah == a } }?.takeIf { it.isNotEmpty() }
    val now = if (heard != null) heard.first().first until heard.last().end else if (session.step == Step.LOOK || session.step == Step.HIDE) piece.first until piece.end else null

    Column(modifier) {
        if (settings.pageView) MushafPage(portion.page, repo, settings.script, now, tap, {}, Modifier.weight(1f).testTag("page"), focus = (now ?: (pieces.first().first until pieces.last().end)), look = look)
        else {
            val ayat = remember(journey) { (meta.ayahOfWord(portion.first)..meta.ayahOfWord(portion.end - 1)).toList() }
            val list = rememberLazyListState()
            LaunchedEffect(session.step, session.piece, heard) { list.scrollToItem(if (now == null) 0 else ayat.indexOf((heard?.first() ?: piece).ayah).coerceAtLeast(0)) }
            AyahList(ayat, repo, settings.script, settings.translation, settings.textSize, Modifier.weight(1f).testTag("ayat"), list, tap, look, reciter.now?.ayah)
        }
        val files = AudioFiles.get(LocalContext.current)
        Controls(repo, journey, day, reciter) { next ->
            val to = Journey(meta, next)
            if (to.portion != portion || to.session.step != session.step || to.session.piece != session.piece) {
                reciter.stop()
                // Each new ayah begins with the qari, when he is already on the phone.
                val c = to.clips()
                if (to.portion == portion && to.session.step == Step.LOOK && c.all { files.has(to.qari, it.file) }) reciter.play(to.qari, c)
            }
            store.save(next)
        }
    }
    translated?.let { ayah ->
        Panel(repo.reference(ayah), { translated = null }) {
            Column(Modifier.heightIn(max = 400.dp).verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(bottom = 24.dp).testTag("translation")) { TranslationText(ayah, repo, settings.translation) }
        }
    }
}

@Composable
private fun Controls(repo: QuranRepository, journey: Journey, day: Long, reciter: Reciter, save: (Progress) -> Unit) = Surface(color = MaterialTheme.colorScheme.surfaceContainerLow) {
    val s = journey.session; val meta = repo.meta
    fun name(i: Int) = "${meta.ayahs[journey.pieces[i].ayah].a}"
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("Listen" to Step.LISTEN, "Repeat" to Step.LOOK, "Join" to Step.JOIN, "Test" to Step.TEST).forEach { (label, step) ->
                val here = s.step == step || (step == Step.LOOK && s.step == Step.HIDE)
                FilterChip(here, { if (!here) save(journey.goTo(step)) }, { Text(label, Modifier.fillMaxWidth(), textAlign = TextAlign.Center, maxLines = 1) }, Modifier.weight(1f).testTag("step-$label"), enabled = step != Step.JOIN || journey.pieces.size > 1)
            }
        }
        val clip = reciter.now
        if (reciter.problem != null) Text(reciter.problem!!, Modifier.testTag("problem"), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
        else Text(if (clip != null) "${journey.qari.label}: " + (if (clip.file != clip.ayah) "basmalah" else "ayah ${meta.ayahs[clip.ayah].a}") + if (clip.rounds > 1) ", ${clip.round} of ${clip.rounds}" else ""
        else when (s.step) {
            Step.LISTEN -> "Listen to the bright part once and follow it."
            Step.LOOK -> "Ayah ${name(s.piece)}: listen, then recite while looking."
            Step.HIDE -> "Ayah ${name(s.piece)}: recite from memory. Tap its place to check."
            Step.JOIN -> "Ayah ${name(0)} to ${name(s.piece)}: recite together from memory."
            Step.TEST -> "Recite the whole portion from memory. Tap an ayah's place to check it."
        }, Modifier.testTag("todo"), style = MaterialTheme.typography.bodyMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            PlayButton(reciter, journey.qari, journey.clips())
            val main = Modifier.weight(1f).heightIn(min = 52.dp).testTag("main")
            if (s.step == Step.TEST) Button({ save(journey.memorise(day)) }, main) { Text("Memorised") }
            else {
                Button({ save(journey.recited()) }, main) { Text(if (s.step == Step.LISTEN) "Start repeating" else "Recited ${s.count} of ${journey.target}") }
                if (s.step != Step.LISTEN) TextButton({ save(journey.skip()) }, Modifier.testTag("skip")) { Text("Skip") }
            }
        }
        val juz = journey.juz
        if (juz != null) remember(journey.portion, juz) { journey.juzPages(juz) }.let { (known, all) ->
            Text("Juz $juz: $known of $all pages · around ${dateOf(journey.finishDay(day, journey.remainingInJuz))}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
