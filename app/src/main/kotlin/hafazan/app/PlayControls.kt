package hafazan.app

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import hafazan.core.By
import hafazan.core.Passage
import hafazan.core.ayahAt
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
    IconButton({ back?.invoke() }, Modifier.size(38.dp).testTag("previous-ayah"), enabled = back != null) { Icon(painterResource(R.drawable.previous), say("Previous ayah", "Ayat sebelumnya")) }
    play()
    IconButton({ on?.invoke() }, Modifier.size(38.dp).testTag("next-ayah"), enabled = on != null) { Icon(painterResource(R.drawable.next), say("Next ayah", "Ayat seterusnya")) }
}

private fun speedText(percent: Int) = "${(percent / 100.0).toString().removeSuffix(".0")}×"

private fun repeatText(n: Int) = if (n == ENDLESS) "∞" else "$n"
private fun repeatSaid(n: Int) = when (n) { ENDLESS -> say("Repeat each ayah until I go on", "Ulang setiap ayat hingga saya teruskan"); 1 -> say("Each ayah once", "Setiap ayat sekali"); else -> say("Repeat each ayah $n times", "Ulang setiap ayat $n kali") }

/** A small button that shows [value] under its [name] and opens the [choices]. */
@Composable
private fun Picker(name: String, value: String, choices: List<Pair<String, () -> Unit>>, tag: String, modifier: Modifier = Modifier) = Box(modifier, Alignment.Center) {
    var open by remember { mutableStateOf(false) }
    Box(Modifier.clip(MaterialTheme.shapes.small).clickable(role = Role.Button) { open = true }.defaultMinSize(40.dp, CONTROL).padding(horizontal = 4.dp).testTag(tag).semantics { contentDescription = "$name $value" }, Alignment.Center) {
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

private fun rangeSaid(n: Int) = when (n) { ENDLESS -> say("Repeat all of it until I stop", "Ulang semuanya hingga saya hentikan"); 1 -> say("All of it once", "Semuanya sekali"); else -> say("Repeat all of it $n times", "Ulang semuanya $n kali") }

/** Under the mushaf: plays what is set. [listening] is what is heard of it now. */
@Composable
fun PlayBar(meta: QuranMeta, settings: Settings, reciter: Reciter, listening: Clip?, onPlay: () -> Unit, back: (() -> Unit)?, on: (() -> Unit)?, onRange: () -> Unit, onRepeat: (Int, Int) -> Unit) = Surface(color = MaterialTheme.colorScheme.surfaceContainerLow) { Compact {
    HorizontalDivider()
    Column(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 1.dp)) {
        reciter.problem?.let { Text(it, Modifier.testTag("problem"), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium) }
        Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
            val heard = listening != null && reciter.playing; val times = settings.listenTimes; val again = settings.listenAgain
            Transport(back, on) { FilledTonalIconButton(onPlay, Modifier.size(CONTROL).testTag("play")) { Icon(painterResource(if (heard) R.drawable.pause else R.drawable.play), if (heard) say("Pause", "Jeda") else say("Play", "Dengar")) } }
            SoftButton(onRange, Modifier.weight(1f).height(CONTROL).testTag("range"), contentPadding = PaddingValues(horizontal = 6.dp)) { Text(spanText(settings.listen, meta), textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelMedium) }
            fun choices(chosen: Int, said: (Int) -> String, use: (Int) -> Unit) = LISTEN_TIMES.map { n -> said(n) + (if (n == chosen) "  ✓" else "") to { use(n) } }
            Picker(say("Ayah", "Ayat"), repeatText(times), choices(times, ::repeatSaid) { onRepeat(it, again) }, "repeat")
            Picker(say("Range", "Julat"), if (listening != null && again > 1) "${listening.pass}/$again" else repeatText(again), choices(again, ::rangeSaid) { onRepeat(times, it) }, "again")
            SpeedPicker(settings)
        }
    }
} }

private fun QuranMeta.name(s: Int) = surahs[s - 1].en

/** In two short lines at most. Ayat of two surahs are told by number, as 93:1. */
private fun spanText(r: Passage?, meta: QuranMeta): String {
    if (r == null) return say("This page", "Halaman ini")
    fun both(a: String, b: String) = if (a == b) a else "$a –\n$b"
    return when (r.by) {
        By.PAGE -> meta.juz.find { pagesOfJuz(it.n, meta) == r.from..r.to }?.let { "Juz ${it.n}" } ?: if (r.from == r.to) say("Page ${r.from}", "Halaman ${r.from}") else say("Pages\n${r.from}–${r.to}", "Halaman\n${r.from}–${r.to}")
        By.SURAH -> both(meta.name(r.from), meta.name(r.to))
        By.JUZ -> "Juz ${r.from}"
        By.AYAH -> { val a = meta.ayahs[r.from]; val b = meta.ayahs[r.to]; if (a.s == b.s) "${meta.name(a.s)}\n${if (a.a == b.a) "${a.a}" else "${a.a}–${b.a}"}" else both("${a.s}:${a.a}", "${b.s}:${b.a}") }
    }
}

/** Chooses what to listen to, in one of four ways. */
@Composable
fun RangeSheet(meta: QuranMeta, range: Passage?, page: Int, qari: Qari, onClose: () -> Unit, onQari: () -> Unit, onRange: (Passage?) -> Unit) = Panel(say("What to listen to", "Pilihan bacaan"), onClose) {
    val open = meta.ayatOnPage(page); val ayat = remember { range?.ayat(meta) ?: open }; val first = meta.ayahs[ayat.first]; val end = meta.ayahs[ayat.last]
    var by by rememberSaveable { mutableStateOf(range?.by ?: By.PAGE) }
    var from by rememberSaveable { mutableStateOf("${first.page}") }; var to by rememberSaveable { mutableStateOf("${end.page}") }
    var surah by rememberSaveable { mutableIntStateOf(first.s) }; var toSurah by rememberSaveable { mutableIntStateOf(end.s) }
    var ayah by rememberSaveable { mutableStateOf("${first.a}") }; var toAyah by rememberSaveable { mutableStateOf("${end.a}") }
    /** In the surah way it is one surah alone, unless a last one is chosen too. */
    var several by rememberSaveable { mutableStateOf(range?.by == By.SURAH && range.from < range.to) }
    /** Which end the surah list is open for: 1 the first, 2 the last. */
    var picking by rememberSaveable { mutableIntStateOf(0) }
    fun pick(s: Int) {
        if (picking == 1) { val alone = by == By.SURAH || surah == toSurah; surah = s; ayah = "1"; if (alone || toSurah < s) { toSurah = s; toAyah = "${meta.surahs[s - 1].ayahCount}" } } else { toSurah = s; toAyah = "${meta.surahs[s - 1].ayahCount}" }
        several = by == By.SURAH && picking == 2 && s > surah; picking = 0
    }
    if (picking > 0) {
        val now = if (picking == 1) surah else toSurah
        Row(verticalAlignment = Alignment.CenterVertically) { Label(if (picking == 1) say("From which surah", "Dari surah mana") else say("To which surah", "Hingga surah mana")); Spacer(Modifier.weight(1f)); TextButton({ picking = 0 }, Modifier.padding(end = 12.dp)) { Text(say("Back", "Kembali")) } }
        // The last surah cannot come before the first.
        val all = if (picking == 1) meta.surahs else meta.surahs.drop(surah - 1)
        LazyColumn(Modifier.heightIn(max = 560.dp).testTag("surah-list"), rememberLazyListState((all.indexOfFirst { it.n == now } - 2).coerceAtLeast(0))) {
            items(all, key = { it.n }) { Choice("${it.n}. ${it.en}", it.n == now, "${it.ayahCount} ayat") { pick(it.n) } }
        }
        return@Panel
    }
    Choice(say("The page that is open", "Halaman yang sedang dibuka"), range == null) { onRange(null) }
    Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
        By.entries.forEach { b -> RuledTab(when (b) { By.PAGE -> say("Page", "Halaman"); By.AYAH -> say("Ayah", "Ayat"); By.SURAH -> "Surah"; By.JUZ -> "Juz" }, by == b, Modifier.weight(1f).testTag("by-$b")) { by = b } }
    }
    HorizontalDivider()
    if (by == By.JUZ) {
        LazyColumn(Modifier.heightIn(max = 420.dp).testTag("ranges"), rememberLazyListState((range?.takeIf { it.by == By.JUZ }?.from ?: 1) - 1)) {
            items((1..30).toList(), key = { it }) { j -> pagesOfJuz(j, meta).let { r -> Choice("Juz $j", range == Passage(By.JUZ, j, j), say("Pages ${r.first} to ${r.last}", "Halaman ${r.first} hingga ${r.last}")) { onRange(Passage(By.JUZ, j, j)) } } }
        }
        return@Panel
    }
    @Composable fun number(text: String, onText: (String) -> Unit, name: String, tag: String, wrong: Boolean, modifier: Modifier) =
        OutlinedTextField(text, onText, modifier.testTag(tag), label = { Text(name) }, singleLine = true, isError = wrong, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
    @Composable fun surahButton(s: Int, name: String, n: Int, modifier: Modifier, onOne: (() -> Unit)? = null) =
        SoftButton({ picking = n }, modifier.heightIn(min = 56.dp).testTag(if (n == 1) "from-surah" else "to-surah"), contentPadding = PaddingValues(start = 12.dp, end = if (onOne == null) 12.dp else 2.dp)) {
            Column(Modifier.weight(1f)) { Text(name, style = MaterialTheme.typography.labelSmall); Text("$s. ${meta.name(s)}", maxLines = 1, overflow = TextOverflow.Ellipsis) }
            if (onOne != null) IconButton(onOne, Modifier.size(44.dp).testTag("one-surah")) { Icon(painterResource(R.drawable.close), say("Only ${meta.name(surah)}", "${meta.name(surah)} sahaja"), Modifier.size(18.dp)) }
        }
    /** Stands where the last surah would be, and asks for it. */
    @Composable fun addSurah(modifier: Modifier) {
        val ink = MaterialTheme.colorScheme.onSurfaceVariant; val edge = MaterialTheme.colorScheme.outline
        Column(modifier.heightIn(min = 56.dp).clip(CircleShape).clickable(role = Role.Button) { picking = 2 }.testTag("to-surah").drawBehind {
            val line = 1.dp.toPx(); drawRoundRect(edge, Offset(line, line), Size(size.width - 2 * line, size.height - 2 * line), CornerRadius(size.height / 2), Stroke(line, pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx()))))
        }.padding(horizontal = 16.dp, vertical = 6.dp), Arrangement.Center) {
            Text(say("More than one?", "Lebih daripada satu?"), style = MaterialTheme.typography.labelSmall, color = ink); Text(say("+ Tap to add", "+ Sentuh di sini"), style = MaterialTheme.typography.labelLarge, color = ink)
        }
    }
    Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val a: Int?; val b: Int?; val wrong: String
        when (by) {
            By.PAGE -> {
                a = parsePage(from); b = parsePage(to); wrong = say("Enter pages from 1 to $PAGE_COUNT", "Masukkan halaman 1 hingga $PAGE_COUNT")
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { number(from, { from = it }, say("From page", "Dari halaman"), "from", a == null, Modifier.weight(1f)); number(to, { to = it }, say("To page", "Hingga halaman"), "to", b == null || (a != null && a > b), Modifier.weight(1f)) }
            }
            By.SURAH -> {
                a = surah; b = if (several) toSurah else surah; wrong = ""
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { surahButton(surah, say("From surah", "Dari surah"), 1, Modifier.weight(1f)); 
                    if (several) surahButton(toSurah, say("To surah", "Hingga surah"), 2, Modifier.weight(1f)) { several = false; toSurah = surah; toAyah = "${meta.surahs[surah - 1].ayahCount}" }
                    else if (surah < meta.surahs.size) addSurah(Modifier.weight(1f))
                }
            }
            else -> {
                a = meta.ayahAt(surah, ayah.trim().toIntOrNull()); b = meta.ayahAt(toSurah, toAyah.trim().toIntOrNull())
                wrong = if (a == null) say("${meta.name(surah)} has ayat 1 to ${meta.surahs[surah - 1].ayahCount}", "${meta.name(surah)} mempunyai ayat 1 hingga ${meta.surahs[surah - 1].ayahCount}") else say("${meta.name(toSurah)} has ayat 1 to ${meta.surahs[toSurah - 1].ayahCount}", "${meta.name(toSurah)} mempunyai ayat 1 hingga ${meta.surahs[toSurah - 1].ayahCount}")
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) { surahButton(surah, say("From surah", "Dari surah"), 1, Modifier.weight(1f)); number(ayah, { ayah = it }, say("Ayah", "Ayat"), "from-ayah", a == null, Modifier.width(96.dp)) }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) { surahButton(toSurah, say("To surah", "Hingga surah"), 2, Modifier.weight(1f)); number(toAyah, { toAyah = it }, say("Ayah", "Ayat"), "to-ayah", b == null || (a != null && a > b), Modifier.width(96.dp)) }
            }
        }
        val chosen = if (a != null && b != null && a <= b) Passage(by, a, b) else null
        if (chosen == null) Text(if (a != null && b != null) say("The end comes before the beginning.", "Penghujungnya mendahului permulaannya.") else wrong, Modifier.testTag("wrong"), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        val files = AudioFiles.get(LocalContext.current)
        val missing by produceState<Boolean?>(null, qari, chosen) { value = chosen?.let { c -> withContext(Dispatchers.Default) { listeningClips(c.ayat(meta), 1, meta).any { !files.has(qari, it.file) } } } }
        val told = if (by != By.SURAH) "" else if (several) say("${meta.name(surah)} to ${meta.name(toSurah)} · ${toSurah - surah + 1} surahs · ", "${meta.name(surah)} hingga ${meta.name(toSurah)} · ${toSurah - surah + 1} surah · ") else say("${meta.name(surah)} only · ", "${meta.name(surah)} sahaja · ")
        if (chosen != null) Text("$told${chosen.ayat(meta).count()} ayat. " + when (missing) { true -> say("Uses the internet. Download it to listen offline.", "Menggunakan internet. Muat turun untuk mendengar tanpa internet."); false -> say("Already downloaded.", "Sudah dimuat turun."); null -> "" }, Modifier.testTag("source"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Button({ onRange(chosen) }, Modifier.fillMaxWidth().testTag("set-range"), enabled = chosen != null) { Text(say("Use this", "Guna pilihan ini")) }
        TextButton(onQari) { Text(say("${qari.said}: change or download", "${qari.said}: tukar atau muat turun")) }
    }
}
