package hafazan.app

import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Scaffold
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.triStateToggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.TriStateCheckbox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.dp
import hafazan.core.Journey
import hafazan.core.JuzOrder
import hafazan.core.PortionSize
import hafazan.core.Qari
import hafazan.core.QuranMeta
import hafazan.core.Surah
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

val PortionSize.label get() = when (this) { PortionSize.THIRD -> say("⅓ page", "⅓ halaman"); PortionSize.HALF -> say("½ page", "½ halaman"); PortionSize.FULL -> say("1 page", "1 halaman") }
fun dateOf(day: Long): String = LocalDate.ofEpochDay(day).format(DateTimeFormatter.ofPattern("d MMM yyyy", if (language == Language.MALAY) Locale.forLanguageTag("ms-MY") else Locale.ENGLISH))

@Composable
fun SizeChoices(meta: QuranMeta, store: ProgressStore) {
    val p = store.progress; val journey = remember(p) { Journey(meta, p) }
    PortionSize.entries.forEach { size ->
        val minutes = journey.minutes(size).takeIf { it > 0 }?.let { if (it == 1) say("About 1 minute to listen to once", "Kira-kira 1 minit untuk didengar sekali") else say("About $it minutes to listen to once", "Kira-kira $it minit untuk didengar sekali") }
        Choice(size.label, p.plan.size == size, minutes) { store.save(p.copy(plan = p.plan.copy(size = size))) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(repo: QuranRepository, settings: Settings, store: ProgressStore, reciter: Reciter) {
    var sheet by rememberSaveable { mutableStateOf<Sheet?>(null) }
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = { TopAppBar({ Text(say("Settings", "Tetapan")) }, colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)) },
    ) { inner -> Choices(repo.meta, settings, store, Modifier.padding(inner)) { sheet = it } }
    CommonSheets(sheet, repo, settings, store, reciter) { sheet = it }
}

@Composable
private fun Choices(meta: QuranMeta, settings: Settings, store: ProgressStore, modifier: Modifier, onOpen: (Sheet) -> Unit) {
    val p = store.progress; val journey = remember(p) { Journey(meta, p) }
    Column(modifier.verticalScroll(rememberScrollState()).padding(bottom = 16.dp)) {
        // First when there is something to do about it, otherwise last.
        val newer = LocalUpdates.current.newer != null
        if (newer) VersionPart()
        Label(say("Portion", "Kadar hafazan"))
        SizeChoices(meta, store)
        if (journey.remaining > 0) Text(say("At one portion a day, the whole Quran is finished around ${dateOf(journey.finishDay(today()))}, in shaa Allah.", "Dengan satu bahagian sehari, seluruh al-Quran dijangka selesai dihafal sekitar ${dateOf(journey.finishDay(today()))}, insya-Allah."),
            Modifier.padding(horizontal = 24.dp, vertical = 4.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Label(say("Order of juz", "Susunan juz"))
        Choice(say("From Juz 30 back to Juz 1", "Dari Juz 30 hingga Juz 1"), p.plan.order == JuzOrder.FROM_30) { store.save(p.copy(plan = p.plan.copy(order = JuzOrder.FROM_30), at = null)) }
        Choice(say("From Juz 1 to Juz 30", "Dari Juz 1 hingga Juz 30"), p.plan.order == JuzOrder.FROM_1) { store.save(p.copy(plan = p.plan.copy(order = JuzOrder.FROM_1), at = null)) }
        p.start?.let { TextButton({ store.save(p.copy(start = null, at = null)) }, Modifier.padding(start = 12.dp)) { Text(say("Started from page $it. Go back to the normal order", "Bermula dari halaman $it. Kembali ke susunan biasa")) } }
        Label("Qari")
        TextButton({ onOpen(Sheet.AUDIO) }, Modifier.padding(start = 12.dp)) { Text(say("${(Qari.of(p.plan.qari) ?: Qari.ALAFASY).label} · change or download", "${(Qari.of(p.plan.qari) ?: Qari.ALAFASY).said} · tukar atau muat turun")) }
        Label(say("Light or dark", "Cerah atau gelap"))
        Shade.entries.forEach { l -> Choice(l.label, settings.shade == l) { settings.use(l) } }
        // In both languages, to be found by whoever cannot read the one that is set.
        Label("Bahasa / Language")
        Choice(say("Same as the phone", "Ikut bahasa telefon"), settings.chosenLanguage == null) { settings.use(null as Language?) }
        Language.entries.forEach { l -> Choice(l.label, settings.chosenLanguage == l) { settings.use(l) } }
        Label(say("More", "Lain-lain"))
        TextButton({ onOpen(Sheet.TICK) }, Modifier.padding(start = 12.dp)) { Text(say("Tick memorised surahs", "Tandakan surah yang sudah dihafal")) }
        TextButton({ onOpen(Sheet.DISPLAY) }, Modifier.padding(start = 12.dp)) { Text(say("Script, text size and translation", "Tulisan, saiz teks dan terjemahan")) }
        TextButton({ onOpen(Sheet.BACKUP) }, Modifier.padding(start = 12.dp)) { Text(say("Backup and restore", "Sandaran dan pemulihan")) }
        if (!newer) VersionPart()
    }
}

/** Surahs from an-Nas back, because juz 30 is usually known first. */
@Composable
fun TickSheet(meta: QuranMeta, store: ProgressStore, onClose: () -> Unit) = Panel(say("Already memorised", "Sudah dihafal"), onClose) {
    var asking by remember { mutableStateOf<Surah?>(null) }
    Text(say("The app skips what you tick. For part of a surah, open its page in Mushaf and choose More, Page memorised.", "Surah yang ditanda tidak akan diberi lagi. Bagi sebahagian surah sahaja, buka halamannya dalam Mushaf, kemudian pilih Lagi, Tanda halaman ini sudah dihafal."),
        Modifier.padding(horizontal = 24.dp).padding(bottom = 8.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    LazyColumn(Modifier.heightIn(max = 520.dp).testTag("ticks")) {
        items(meta.surahs.asReversed(), key = { it.n }) { s ->
            val (first, end) = meta.wordsOfSurah(s.n); val p = store.progress
            val state = when { p.isMemorised(first, end) -> ToggleableState.On; p.hasAny(first, end) -> ToggleableState.Indeterminate; else -> ToggleableState.Off }
            Row(
                Modifier.fillMaxWidth().triStateToggleable(state, role = Role.Checkbox) {
                    if (state != ToggleableState.On) store.save(p.mark(first, end)) else if (p.hasDates(first, end)) asking = s else store.save(p.unmark(first, end))
                }.padding(horizontal = 24.dp, vertical = 10.dp).testTag("tick-${s.n}"),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("${s.n}. ${s.en}", style = MaterialTheme.typography.bodyLarge)
                    Text("Juz ${meta.juzOfPage(s.page)} · ${s.ayahCount} ayat" + if (state == ToggleableState.Indeterminate) say(" · partly memorised", " · dihafal sebahagian") else "", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                TriStateCheckbox(state, null, colors = CheckboxDefaults.colors(MaterialTheme.colorScheme.tertiary))
            }
        }
    }
    asking?.let { s -> meta.wordsOfSurah(s.n).let { (a, b) -> ForgetDialog(s.en, { asking = null }) { store.save(store.progress.unmark(a, b)) } } }
}
