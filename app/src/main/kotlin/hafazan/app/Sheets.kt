package hafazan.app

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import hafazan.core.QuranMeta
import hafazan.core.parsePage

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Panel(title: String, onClose: () -> Unit, content: @Composable ColumnScope.() -> Unit) =
    ModalBottomSheet(onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Text(title, Modifier.padding(horizontal = 24.dp).padding(bottom = 12.dp), style = MaterialTheme.typography.titleLarge)
        content()
    }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun JumpSheet(meta: QuranMeta, onClose: () -> Unit, onPage: (Int) -> Unit) = Panel(say("Go to", "Pergi ke"), onClose) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    PrimaryTabRow(tab, containerColor = Color.Transparent, indicator = { TabRowDefaults.PrimaryIndicator(Modifier.tabIndicatorOffset(tab, matchContentSize = true), width = androidx.compose.ui.unit.Dp.Unspecified, color = MaterialTheme.colorScheme.tertiary) }) {
        listOf("Surah", "Juz", say("Page", "Halaman")).forEachIndexed { i, t -> Tab(tab == i, { tab = i }, selectedContentColor = MaterialTheme.colorScheme.tertiary, unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant, text = { Text(t) }) }
    }
    when (tab) {
        0 -> LazyColumn(Modifier.heightIn(max = 480.dp).testTag("surahs")) {
            items(meta.surahs, key = { it.n }) { Destination("${it.n}. ${it.en}", say("Page ${it.page} · ${it.ayahCount} ayat", "Halaman ${it.page} · ${it.ayahCount} ayat")) { onPage(it.page) } }
        }
        1 -> LazyColumn(Modifier.heightIn(max = 480.dp)) {
            items(meta.juz, key = { it.n }) { j -> Destination("Juz ${j.n}", say("Page ${j.page} · from ${meta.surahs[meta.ayahs[j.ayah].s - 1].en} ${meta.ayahs[j.ayah].a}", "Halaman ${j.page} · dari ${meta.surahs[meta.ayahs[j.ayah].s - 1].en} ${meta.ayahs[j.ayah].a}")) { onPage(j.page) } }
        }
        else -> Row(Modifier.padding(24.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Top) {
            var typed by rememberSaveable { mutableStateOf("") }
            var refused by rememberSaveable { mutableStateOf(false) }
            fun go() { parsePage(typed)?.let(onPage) ?: run { refused = true } }
            OutlinedTextField(typed, { typed = it; refused = false }, Modifier.weight(1f).testTag("pageField"), label = { Text(say("Page", "Halaman")) }, singleLine = true, isError = refused,
                supportingText = { Text(say("Enter a page from 1 to 604", "Masukkan halaman 1 hingga 604")) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Go), keyboardActions = KeyboardActions(onGo = { go() }))
            Button({ go() }, Modifier.padding(top = 12.dp).testTag("go")) { Text(say("Go", "Pergi")) }
        }
    }
}

@Composable
private fun Destination(title: String, detail: String, onClick: () -> Unit) =
    Column(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 24.dp, vertical = 12.dp)) {
        Text(title, style = MaterialTheme.typography.bodyLarge)
        Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }

@Composable
fun DisplaySheet(repo: QuranRepository, settings: Settings, onClose: () -> Unit, onOpen: (Sheet) -> Unit) = Panel(say("Display", "Paparan"), onClose) {
    Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 16.dp)) {
        Label(say("Script", "Tulisan"))
        Script.entries.forEach { s -> Choice(s.label, settings.script == s, if (s == Script.INDOPAK) say("Ayah view only", "Mod ayat sahaja") else null) { settings.use(s) } }
        Label(say("Text size in ayah view", "Saiz teks dalam mod ayat"))
        Stepper(say("Quran text", "Teks al-Quran"), "${settings.textSize}%", settings.textSize > TEXT_SIZES.first, settings.textSize < TEXT_SIZES.last, "size") { settings.useTextSize(settings.textSize + it * TEXT_SIZES.step) }
        Box(Modifier.padding(horizontal = 24.dp)) { SizeSample(repo, settings.script, settings.textSize) }
        Label(say("Translation", "Terjemahan"))
        Translation.entries.forEach { t -> Choice(t.label, settings.translation == t) { settings.use(t) } }
        TextButton({ onOpen(Sheet.GUIDE) }, Modifier.padding(start = 12.dp, top = 12.dp)) { Text(say("Tajwid colour guide", "Panduan warna tajwid")) }
        TextButton({ onOpen(Sheet.SOURCES) }, Modifier.padding(start = 12.dp)) { Text(say("Sources and licences", "Sumber dan lesen")) }
    }
}

@Composable
fun Label(text: String) = Text(text, Modifier.padding(horizontal = 24.dp).padding(top = 12.dp, bottom = 4.dp), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

@Composable
fun Choice(text: String, chosen: Boolean, detail: String? = null, onClick: () -> Unit) =
    Row(Modifier.fillMaxWidth().selectable(chosen, role = Role.RadioButton, onClick = onClick).heightIn(min = 48.dp).padding(horizontal = 24.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        RadioButton(chosen, null, colors = RadioButtonDefaults.colors(MaterialTheme.colorScheme.tertiary))
        Column(Modifier.padding(start = 16.dp)) {
            Text(text, style = MaterialTheme.typography.bodyLarge)
            if (detail != null) Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }

/** A value with smaller and larger buttons. [onChange] receives -1 or 1. */
@Composable
fun Stepper(name: String, value: String, canLower: Boolean, canRaise: Boolean, tag: String, onChange: (Int) -> Unit) =
    Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(name, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        SoftButton({ onChange(-1) }, Modifier.testTag("$tag-").semantics { contentDescription = say("$name: less", "$name: kurangkan") }, canLower) { Text("−", style = MaterialTheme.typography.titleLarge) }
        Text(value, Modifier.widthIn(min = 64.dp).testTag("$tag="), textAlign = TextAlign.Center, style = MaterialTheme.typography.titleMedium)
        SoftButton({ onChange(1) }, Modifier.testTag("$tag+").semantics { contentDescription = say("$name: more", "$name: tambah") }, canRaise) { Text("+", style = MaterialTheme.typography.titleLarge) }
    }

/** By the English names in the data pack. */
internal val tajwidInMalay = mapOf(
    "Necessary madd, 6 counts" to "Mad lazim, 6 harakat",
    "Obligatory madd, 4 or 5 counts" to "Mad wajib, 4 atau 5 harakat",
    "Permissible madd, 2, 4 or 6 counts" to "Mad harus, 2, 4 atau 6 harakat",
    "Madd of 2 counts" to "Mad 2 harakat",
    "Idghām, and letters not pronounced" to "Idgham, dan huruf yang tidak dibaca",
    "Ikhfāʾ and ghunnah (2 counts)" to "Ikhfa’ dan ghunnah (2 harakat)",
    "Heavy rāʾ" to "Ra’ tebal (tafkhim)",
    "Qalqalah" to "Qalqalah",
)

@Composable
fun TajwidGuide(meta: QuranMeta, onClose: () -> Unit) = Panel(say("Tajwid colour guide", "Panduan warna tajwid"), onClose) {
    val dark = isSystemInDarkTheme()
    Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        meta.legend.forEach { entry ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(20.dp).clip(CircleShape).background(onPage(Color(android.graphics.Color.parseColor(entry.color)), dark)))
                Text(if (language == Language.MALAY) tajwidInMalay[entry.en] ?: entry.en else entry.en, Modifier.padding(start = 16.dp), style = MaterialTheme.typography.bodyLarge)
            }
        }
        Text(say("Colours follow the Dar al-Ma'rifah tajwid mushaf. They are a guide for reading. Learn the sounds from a teacher.", "Warna mengikut mushaf tajwid Dar al-Ma'rifah sebagai panduan bacaan. Pelajarilah sebutannya dengan guru."), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

private fun sources() = listOf(
    say("Uthmani text, page lines and font", "Teks Uthmani, baris halaman dan fon") to say("King Fahd Glorious Qur'an Printing Complex, Hafs v3, through @quran.ws/text (CC BY 4.0). Checked against the Quranic Universal Library text.", "King Fahd Glorious Qur'an Printing Complex, Hafs v3, melalui @quran.ws/text (CC BY 4.0). Disemak dengan teks Quranic Universal Library."),
    say("Tajwid rules and colours", "Hukum dan warna tajwid") to say("quran.ws tajweed (CC BY 4.0), after the Dar al-Ma'rifah mushaf. Checked against Quran.com.", "quran.ws tajweed (CC BY 4.0), mengikut mushaf Dar al-Ma'rifah. Disemak dengan Quran.com."),
    say("IndoPak text and font", "Teks dan fon IndoPak") to "Quran Madina HTML, Waqf General Public License 2.0.",
    say("Lettering of the controls", "Fon kawalan") to say("Instrument Sans, SIL Open Font License 1.1, with dots added for letters such as ḥ and ṣ. The licence is inside the app.", "Instrument Sans, SIL Open Font License 1.1, dengan titik ditambah pada huruf seperti ḥ dan ṣ. Lesennya disertakan dalam aplikasi."),
    say("Recitations", "Bacaan") to say("EveryAyah.com, played or downloaded from there when you ask.", "EveryAyah.com, didengar atau dimuat turun dari situ apabila anda memintanya."),
    say("Malay translation", "Terjemahan Bahasa Melayu") to say("Abdullah Muhammad Basmeih, through Tanzil.net.", "Abdullah Muhammad Basmeih, melalui Tanzil.net."),
    say("English translation", "Terjemahan Bahasa Inggeris") to say("Saheeh International, through Tanzil.net and the quran-json package (CC BY 4.0).", "Saheeh International, melalui Tanzil.net dan pakej quran-json (CC BY 4.0)."),
)

@Composable
fun Sources(onClose: () -> Unit) = Panel(say("Sources and licences", "Sumber dan lesen"), onClose) {
    Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        sources().forEach { (what, from) -> Column { Text(what, style = MaterialTheme.typography.titleSmall); Text(from, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) } }
        Text(say("The Quran text and translations are shown exactly as these publishers released them.", "Teks al-Quran dan terjemahan dipaparkan tepat seperti yang diterbitkan oleh penerbit-penerbit ini."), style = MaterialTheme.typography.bodyMedium)
    }
}
