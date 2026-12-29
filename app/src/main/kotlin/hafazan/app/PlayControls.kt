package hafazan.app

import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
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
import androidx.compose.material3.IconButton
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.height
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.HorizontalDivider
import hafazan.core.Clip
import hafazan.core.ENDLESS
import hafazan.core.ROUNDS
import hafazan.core.PAGE_COUNT
import hafazan.core.Plan
import hafazan.core.Qari
import hafazan.core.QuranMeta
import hafazan.core.listeningClips
import hafazan.core.pagesOfJuz
import hafazan.core.parsePage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** [play] between one ayah back and one ayah on. A null step is not possible now. */
@Composable
fun Transport(back: (() -> Unit)?, on: (() -> Unit)?, play: @Composable () -> Unit) = Row(verticalAlignment = Alignment.CenterVertically) {
    IconButton({ back?.invoke() }, Modifier.size(40.dp).testTag("previous-ayah"), enabled = back != null) { Icon(painterResource(R.drawable.previous), say("Previous ayah", "Ayat sebelumnya")) }
    play()
    IconButton({ on?.invoke() }, Modifier.size(40.dp).testTag("next-ayah"), enabled = on != null) { Icon(painterResource(R.drawable.next), say("Next ayah", "Ayat seterusnya")) }
}

private fun speedText(percent: Int) = "${(percent / 100.0).toString().removeSuffix(".0")}×"

private fun repeatText(n: Int) = if (n == ENDLESS) "∞" else "$n"
private fun repeatSaid(n: Int) = when (n) { ENDLESS -> say("Repeat each ayah until I go on", "Ulang setiap ayat hingga saya teruskan"); 1 -> say("Each ayah once", "Setiap ayat sekali"); else -> say("Repeat each ayah $n times", "Ulang setiap ayat $n kali") }

/** A small button that shows [value] under its [name] and opens the [choices]. */
@Composable
private fun Picker(name: String, value: String, choices: List<Pair<String, () -> Unit>>, tag: String, modifier: Modifier = Modifier) = Box(modifier, Alignment.Center) {
    var open by remember { mutableStateOf(false) }
    TextButton({ open = true }, Modifier.heightIn(min = 40.dp).testTag(tag).semantics { contentDescription = "$name $value" }, contentPadding = PaddingValues(horizontal = 4.dp)) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) { Text(name, textAlign = TextAlign.Center, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant); Text(value, style = MaterialTheme.typography.titleSmall) }
    }
    DropdownMenu(open, { open = false }) { choices.forEachIndexed { i, (text, choose) -> DropdownMenuItem({ Text(text) }, { open = false; choose() }, Modifier.testTag("$tag-$i")) } }
}

@Composable
private fun SpeedPicker(settings: Settings, modifier: Modifier = Modifier) = Picker(say("Speed", "Laju"), speedText(settings.speed), SPEEDS.map { s -> speedText(s) + (if (s == settings.speed) "  ✓" else "") to { settings.useSpeed(s) } }, "speed", modifier)

private fun portionSaid(n: Int) = when (n) { ENDLESS -> say("Repeat the portion until I stop", "Ulang bahagian hingga saya hentikan"); 1 -> say("The portion once", "Bahagian ini sekali"); else -> say("Repeat the portion $n times", "Ulang bahagian $n kali") }

/** How often to repeat each ayah and the whole portion, and how fast the qari recites, in hafazan. */
@Composable
fun RepeatAndSpeed(plan: Plan, settings: Settings, onPlan: (Plan) -> Unit) = Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
    fun choices(chosen: Int, said: (Int) -> String, use: (Int) -> Plan) = ROUNDS.map { n -> said(n) + (if (n == chosen) "  ✓" else "") to { onPlan(use(n)) } }
    Picker(say("Repeat ayah", "Ulang ayat"), repeatText(plan.listen), choices(plan.listen, ::repeatSaid) { plan.copy(listen = it) }, "repeat-ayah", Modifier.weight(1.25f))
    VerticalDivider()
    Picker(say("Repeat portion", "Ulang bahagian"), repeatText(plan.again), choices(plan.again, ::portionSaid) { plan.copy(again = it) }, "repeat-portion", Modifier.weight(1.75f))
    VerticalDivider()
    SpeedPicker(settings, Modifier.weight(.8f))
}

/** Under the mushaf: plays the chosen pages. [listening] is what is heard of them now. */
@Composable
fun PlayBar(meta: QuranMeta, settings: Settings, reciter: Reciter, listening: Clip?, onPlay: () -> Unit, back: (() -> Unit)?, on: (() -> Unit)?, onRange: () -> Unit, onRepeat: (Int) -> Unit) = Surface(color = MaterialTheme.colorScheme.surfaceContainerLow) { Compact {
    HorizontalDivider()
    Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 2.dp)) {
        reciter.problem?.let { Text(it, Modifier.testTag("problem"), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium) }
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
            val heard = listening != null && reciter.playing; val times = settings.listenTimes
            Transport(back, on) { FilledTonalIconButton(onPlay, Modifier.size(CONTROL).testTag("play")) { Icon(painterResource(if (heard) R.drawable.pause else R.drawable.play), if (heard) say("Pause", "Jeda") else say("Play", "Dengar")) } }
            SoftButton(onRange, Modifier.weight(1f).heightIn(min = 40.dp).testTag("range"), contentPadding = PaddingValues(horizontal = 8.dp)) { Text(rangeText(settings.listen, meta), maxLines = 1) }
            Picker(say("Repeat", "Ulang"), repeatText(times), LISTEN_TIMES.map { n -> repeatSaid(n) + (if (n == times) "  ✓" else "") to { onRepeat(n) } }, "repeat")
            SpeedPicker(settings)
        }
    }
} }

private fun rangeText(r: IntRange?, meta: QuranMeta) = when {
    r == null -> say("This page", "Halaman ini")
    r.first == r.last -> say("Page ${r.first}", "Halaman ${r.first}")
    else -> meta.juz.find { pagesOfJuz(it.n, meta) == r }?.let { "Juz ${it.n}" } ?: say("Pages ${r.first}–${r.last}", "Hlm. ${r.first}–${r.last}")
}

@Composable
fun RangeSheet(meta: QuranMeta, range: IntRange?, page: Int, qari: Qari, onClose: () -> Unit, onQari: () -> Unit, onRange: (IntRange?) -> Unit) = Panel(say("What to listen to", "Pilihan bacaan"), onClose) {
    var from by rememberSaveable { mutableStateOf("${range?.first ?: page}") }; var to by rememberSaveable { mutableStateOf("${range?.last ?: page}") }
    val files = AudioFiles.get(LocalContext.current)
    val a = parsePage(from); val b = parsePage(to); val good = a != null && b != null && a <= b
    LazyColumn(Modifier.heightIn(max = 620.dp).testTag("ranges")) {
        item {
            Choice(say("The page that is open", "Halaman yang sedang dibuka"), range == null) { onRange(null) }
            Label(say("From page to page", "Dari halaman ke halaman"))
            Row(Modifier.padding(horizontal = 24.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                val digits = KeyboardOptions(keyboardType = KeyboardType.Number)
                OutlinedTextField(from, { from = it }, Modifier.weight(1f).testTag("from"), label = { Text(say("From page", "Dari halaman")) }, singleLine = true, isError = a == null, keyboardOptions = digits)
                OutlinedTextField(to, { to = it }, Modifier.weight(1f).testTag("to"), label = { Text(say("To page", "Hingga halaman")) }, singleLine = true, isError = b == null || (a != null && a > b), keyboardOptions = digits)
            }
            if (!good) Text(if (a != null && b != null) say("The last page comes before the first.", "Halaman akhir mendahului halaman awal.") else say("Enter pages from 1 to $PAGE_COUNT", "Masukkan halaman 1 hingga $PAGE_COUNT"), Modifier.padding(horizontal = 24.dp, vertical = 4.dp), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            Button({ onRange(a!!..b!!) }, Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp).testTag("set-range"), enabled = good) { Text(say("Use these pages", "Guna halaman ini")) }
            val missing by produceState<Boolean?>(null, qari, a, b) { value = if (good) withContext(Dispatchers.Default) { listeningClips(a!!..b!!, 1, meta).any { !files.has(qari, it.file) } } else null }
            missing?.let { Text(if (it) say("These pages use the internet. Download them to listen offline.", "Halaman ini menggunakan internet. Muat turun untuk mendengar tanpa internet.") else say("These pages are downloaded.", "Halaman ini sudah dimuat turun."), Modifier.padding(horizontal = 24.dp).testTag("source"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            TextButton(onQari, Modifier.padding(start = 12.dp)) { Text(say("${qari.said}: change or download", "${qari.said}: tukar atau muat turun")) }
            Label(say("A whole juz", "Satu juz penuh"))
        }
        items((1..30).toList(), key = { it }) { j -> pagesOfJuz(j, meta).let { r -> Choice("Juz $j", r == range, say("Pages ${r.first} to ${r.last}", "Halaman ${r.first} hingga ${r.last}")) { onRange(r) } } }
    }
}
