package hafazan.app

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
import hafazan.core.Plan
import hafazan.core.PortionSize
import hafazan.core.Qari
import hafazan.core.QuranMeta
import hafazan.core.REPEATS
import hafazan.core.Surah
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

val PortionSize.label get() = when (this) { PortionSize.THIRD -> "⅓ page"; PortionSize.HALF -> "½ page"; PortionSize.FULL -> "1 page" }
fun dateOf(day: Long): String = LocalDate.ofEpochDay(day).format(DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH))

@Composable
fun SizeChoices(meta: QuranMeta, store: ProgressStore) {
    val p = store.progress; val journey = remember(p) { Journey(meta, p) }
    PortionSize.entries.forEach { size ->
        val minutes = journey.minutes(size).takeIf { it > 0 }?.let { "About $it minutes for the coming portion" }
        Choice(size.label + " a day", p.plan.size == size, minutes) { store.save(p.copy(plan = p.plan.copy(size = size))) }
    }
}

@Composable
fun PlanSheet(meta: QuranMeta, store: ProgressStore, onClose: () -> Unit, onOpen: (Sheet) -> Unit) = Panel("Hafazan settings", onClose) {
    val p = store.progress; val journey = remember(p) { Journey(meta, p) }
    fun change(plan: Plan) = store.save(p.copy(plan = plan))
    Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 16.dp)) {
        Label("Portion")
        SizeChoices(meta, store)
        if (journey.remaining > 0) Text("At one portion a day, the whole Quran is finished around ${dateOf(journey.finishDay(today()))}, in shaa Allah.",
            Modifier.padding(horizontal = 24.dp, vertical = 4.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Label("Order of juz")
        Choice("From Juz 30 back to Juz 1", p.plan.order == JuzOrder.FROM_30) { change(p.plan.copy(order = JuzOrder.FROM_30)) }
        Choice("From Juz 1 to Juz 30", p.plan.order == JuzOrder.FROM_1) { change(p.plan.copy(order = JuzOrder.FROM_1)) }
        p.start?.let { TextButton({ store.save(p.copy(start = null)) }, Modifier.padding(start = 12.dp)) { Text("Started from page $it. Go back to the normal order") } }
        Label("Qari")
        TextButton({ onOpen(Sheet.AUDIO) }, Modifier.padding(start = 12.dp)) { Text("${(Qari.of(p.plan.qari) ?: Qari.ALAFASY).label} · change or download") }
        Label("Recitations of each ayah")
        Stepper("Qari first", "${p.plan.listen}", p.plan.listen > REPEATS.first, p.plan.listen < REPEATS.last, "listen") { change(p.plan.copy(listen = p.plan.listen + it)) }
        Stepper("Looking at the text", "${p.plan.look}", p.plan.look > REPEATS.first, p.plan.look < REPEATS.last, "look") { change(p.plan.copy(look = p.plan.look + it)) }
        Stepper("From memory", "${p.plan.hide}", p.plan.hide > REPEATS.first, p.plan.hide < REPEATS.last, "hide") { change(p.plan.copy(hide = p.plan.hide + it)) }
        Stepper("Joined with the ayat before it", "${p.plan.join}", p.plan.join > REPEATS.first, p.plan.join < REPEATS.last, "join") { change(p.plan.copy(join = p.plan.join + it)) }
        TextButton({ onOpen(Sheet.TICK) }, Modifier.padding(start = 12.dp, top = 12.dp)) { Text("Tick memorised surahs") }
        TextButton({ onOpen(Sheet.DISPLAY) }, Modifier.padding(start = 12.dp)) { Text("Script, text size and translation") }
    }
}

/** Surahs from an-Nas back, because juz 30 is usually known first. */
@Composable
fun TickSheet(meta: QuranMeta, store: ProgressStore, onClose: () -> Unit) = Panel("Already memorised", onClose) {
    var asking by remember { mutableStateOf<Surah?>(null) }
    Text("The app skips what you tick. For part of a surah, open its page in Mushaf and choose More, Page memorised.",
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
                    Text("Juz ${meta.juzOfPage(s.page)} · ${s.ayahCount} ayat" + if (state == ToggleableState.Indeterminate) " · partly memorised" else "", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                TriStateCheckbox(state, null)
            }
        }
    }
    asking?.let { s -> meta.wordsOfSurah(s.n).let { (a, b) -> ForgetDialog(s.en, { asking = null }) { store.save(store.progress.unmark(a, b)) } } }
}
