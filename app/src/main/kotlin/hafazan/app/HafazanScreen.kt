package hafazan.app

import hafazan.core.ENDLESS
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.VerticalDivider
import hafazan.core.Journey
import hafazan.core.Plan
import hafazan.core.Step
import kotlinx.coroutines.delay

/** Today's day number, kept right while the app stays open over midnight. */
@Composable
fun currentDay(): Long {
    var day by remember { mutableLongStateOf(today()) }
    LaunchedEffect(Unit) { while (true) { delay(20_000); day = today() } }
    return day
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HafazanScreen(repo: QuranRepository, settings: Settings, store: ProgressStore, reciter: Reciter) {
    val progress = store.progress; val meta = repo.meta; val day = currentDay()
    val journey = remember(progress) { Journey(meta, progress) }
    val scope = rememberCoroutineScope(); val snackbar = remember { SnackbarHostState() }
    var sheet by rememberSaveable { mutableStateOf<Sheet?>(null) }
    var undo by rememberSaveable { mutableStateOf(false) }
    val portion = journey.portion; val working = progress.begun && portion != null

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                expandedHeight = BAR,
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                title = {
                    if (working) Column(Modifier.testTag("today")) {
                        Text(meta.surahs[meta.ayahs[journey.pieces.first().ayah].s - 1].en, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(say("Page ${portion.page} · Part ${portion.part} of ${portion.parts}", "Hlm. ${portion.page} · Bahagian ${portion.part}/${portion.parts}"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else Text("Hafazan", Modifier.testTag("today"))
                },
                actions = { if (working) ViewSwitch(settings, snackbar, scope) },
            )
        },
    ) { inner ->
        Column(Modifier.padding(inner).fillMaxSize()) {
            UpdateCard()
            when {
                portion == null -> Column { Message("Alhamdulillah", modifier = Modifier.fillMaxWidth().prism().padding(top = 40.dp, bottom = 16.dp), text = say("Every page of the Quran is marked as memorised. Keep it with regular revision.", "Semua halaman al-Quran telah ditanda sebagai sudah dihafal. Jagalah dengan murajaah yang berterusan.")); Previous(journey, reciter, store, Modifier.padding(horizontal = 24.dp)) }
                !progress.begun -> Welcome(repo, store) { sheet = Sheet.TICK }
                else -> Session(repo, settings, journey, store, reciter, Modifier.weight(1f), undo, { undo = false }) {
                    reciter.hush(); val fresh = !journey.known; store.save(journey.next(day))
                    undo = fresh
                }
            }
        }
    }
    CommonSheets(sheet, repo, settings, store, reciter) { sheet = it }
}

@Composable
fun Message(title: String, text: String, modifier: Modifier = Modifier) = Column(modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Text(title, style = MaterialTheme.typography.headlineSmall)
    Text(text, style = MaterialTheme.typography.bodyLarge)
}

@Composable
private fun Welcome(repo: QuranRepository, store: ProgressStore, onTick: () -> Unit) = Column(Modifier.verticalScroll(rememberScrollState())) {
    Message("Assalamu'alaikum", modifier = Modifier.fillMaxWidth().prism().padding(top = 40.dp, bottom = 16.dp), text = say("Choose how much to memorise at a time. You can change it whenever you like without losing progress.", "Pilih kadar hafazan bagi setiap kali. Anda boleh menukarnya pada bila-bila masa tanpa kehilangan kemajuan."))
    HorizontalDivider(Modifier.padding(bottom = 12.dp))
    SizeChoices(repo.meta, store)
    Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(say("Hafazan starts at Juz 30. Tick what you have already memorised, and the app will skip it.", "Hafazan bermula dengan Juz 30. Tandakan yang sudah anda hafal supaya tidak diberi lagi."), style = MaterialTheme.typography.bodyLarge)
        SoftButton(onTick, Modifier.fillMaxWidth()) { Text(say("Tick memorised surahs", "Tandakan surah yang sudah dihafal")) }
        Button({ store.save(store.progress.copy(begun = true)) }, Modifier.fillMaxWidth().testTag("begin")) { Text(say("Begin", "Mula")) }
    }
}

@Composable
private fun Previous(journey: Journey, reciter: Reciter, store: ProgressStore, modifier: Modifier = Modifier, also: () -> Unit = {}) =
    SoftButton({ also(); reciter.hush(); store.save(journey.previous()) }, modifier.heightIn(min = CONTROL).testTag("previous"), enabled = journey.hasPrevious) { Text(say("‹ Previous", "‹ Sebelum")) }

@Composable
private fun Session(repo: QuranRepository, settings: Settings, journey: Journey, store: ProgressStore, reciter: Reciter, modifier: Modifier, canUndo: Boolean, forgetUndo: () -> Unit, onNext: () -> Unit) {
    val portion = journey.portion ?: return; val step = journey.session.step; val meta = repo.meta; val qari = journey.qari
    fun go(to: Step) { if (to != step) { forgetUndo(); reciter.hush(); store.save(journey.goTo(to)) } }
    fun use(plan: Plan) {
        if (plan == journey.progress.plan) return
        val next = journey.progress.copy(plan = plan); store.save(next)
        // Heard at once if he is reciting: the same ayah begins again with the new counts.
        val now = reciter.now?.takeIf { !it.listening }
        if (now != null && reciter.playing) Journey(meta, next).let { reciter.play(it.qari, it.clips(), it.start(now.ayah, now.pass)) } else reciter.hush()
    }
    // One ayah back or on, never out of the portion. After its last ayah comes its first, if it is to be heard again.
    val ayat = journey.pieces.map { it.ayah }.distinct(); val now = reciter.now?.takeIf { it.ayah in ayat && !it.listening }
    fun step(ayah: Int, pass: Int): () -> Unit = { reciter.play(qari, journey.clips(), journey.start(ayah, pass)) }
    val back = now?.let { n -> ayat.getOrNull(ayat.indexOf(n.ayah) - 1)?.let { step(it, n.pass) } }
    val on = now?.let { n -> ayat.getOrNull(ayat.indexOf(n.ayah) + 1)?.let { step(it, n.pass) } ?: if (n.passes == ENDLESS || n.pass < n.passes) step(ayat.first(), n.pass + 1) else null }
    Column(modifier) {
        Recital(portion.page, portion.first, portion.end, journey.pieces, step == Step.TEST, repo, settings, reciter, Modifier.weight(1f)) { reciter.play(qari, journey.clips(), journey.start(it)) }
        Surface(color = MaterialTheme.colorScheme.surfaceContainerLow) { Compact {
            Column(Modifier.fillMaxWidth()) {
                HorizontalDivider()
                Row(Modifier.height(IntrinsicSize.Min)) {
                    listOf(Step.LISTEN, Step.TEST).forEach { s ->
                        val name = if (s == Step.LISTEN) "Listen" else "Test"
                        if (s == Step.TEST) VerticalDivider()
                        RuledTab(if (s == Step.LISTEN) say("Listen", "Dengar") else say("Test", "Uji"), step == s, Modifier.weight(1f).fillMaxHeight().testTag("step-$name")) { go(s) }
                    }
                }
                HorizontalDivider()
            Column(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 3.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Transport(back, on) { PlayButton(reciter, qari, journey.clips()) }
                    if (step == Step.LISTEN) {
                        RepeatAndSpeed(journey.progress.plan, settings) { use(it) }
                    } else Text(say("Recite from memory. Tap a line to check it.", "Baca daripada hafazan. Sentuh tempat ayat untuk menyemak."), Modifier.padding(start = 4.dp), style = MaterialTheme.typography.bodyMedium)
                }
                val juz = journey.juz; val (known, all) = remember(journey) { journey.juzPages(juz ?: 30) }
                if (canUndo && !journey.known && step == Step.LISTEN && reciter.now == null && reciter.problem == null) Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(say("Alhamdulillah, memorised", "Alhamdulillah, sudah dihafal"), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                    TextButton({ forgetUndo(); store.save(store.progress.undo()) }, Modifier.testTag("undo")) { Text(say("Undo", "Batalkan")) }
                } else Heard(reciter, qari, meta, if (journey.known) say("Already memorised", "Sudah dihafal") else say("Juz $juz: $known of $all pages memorised", "Juz $juz: $known daripada $all halaman dihafal"))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Previous(journey, reciter, store, Modifier.weight(1f), forgetUndo)
                    val main = Modifier.weight(1.4f).heightIn(min = CONTROL).testTag("main")
                    if (step == Step.LISTEN) Button({ go(Step.TEST) }, main) { Text(say("Test ›", "Uji ›")) }
                    else Button(onNext, main) { Text(if (journey.known) say("Next ›", "Seterusnya ›") else say("Memorised, next ›", "Hafal, seterusnya ›")) }
                }
                if (journey.known) TextButton({ reciter.hush(); store.save(journey.forget()) }, Modifier.testTag("forget")) { Text(say("Not firm yet: memorise it again", "Belum kukuh: hafal semula")) }
            }
            }
        } }
    }
}
