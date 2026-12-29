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
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.RadioButton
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
fun JumpSheet(meta: QuranMeta, onClose: () -> Unit, onPage: (Int) -> Unit) = Panel("Go to", onClose) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    PrimaryTabRow(tab, containerColor = Color.Transparent) {
        listOf("Surah", "Juz", "Page").forEachIndexed { i, t -> Tab(tab == i, { tab = i }, text = { Text(t) }) }
    }
    when (tab) {
        0 -> LazyColumn(Modifier.heightIn(max = 480.dp).testTag("surahs")) {
            items(meta.surahs, key = { it.n }) { Destination("${it.n}. ${it.en}", "Page ${it.page} · ${it.ayahCount} ayat") { onPage(it.page) } }
        }
        1 -> LazyColumn(Modifier.heightIn(max = 480.dp)) {
            items(meta.juz, key = { it.n }) { j -> Destination("Juz ${j.n}", "Page ${j.page} · from ${meta.surahs[meta.ayahs[j.ayah].s - 1].en} ${meta.ayahs[j.ayah].a}") { onPage(j.page) } }
        }
        else -> Row(Modifier.padding(24.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Top) {
            var typed by rememberSaveable { mutableStateOf("") }
            var refused by rememberSaveable { mutableStateOf(false) }
            fun go() { parsePage(typed)?.let(onPage) ?: run { refused = true } }
            OutlinedTextField(typed, { typed = it; refused = false }, Modifier.weight(1f).testTag("pageField"), label = { Text("Page") }, singleLine = true, isError = refused,
                supportingText = { Text("Enter a page from 1 to 604") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Go), keyboardActions = KeyboardActions(onGo = { go() }))
            Button({ go() }, Modifier.padding(top = 12.dp).testTag("go")) { Text("Go") }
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
fun DisplaySheet(repo: QuranRepository, settings: Settings, onClose: () -> Unit, onOpen: (Sheet) -> Unit) = Panel("Display", onClose) {
    Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 16.dp)) {
        Label("Script")
        Script.entries.forEach { s -> Choice(s.label, settings.script == s, if (s == Script.INDOPAK) "Ayah view only" else null) { settings.use(s) } }
        Label("Text size in ayah view")
        Stepper("Quran text", "${settings.textSize}%", settings.textSize > TEXT_SIZES.first, settings.textSize < TEXT_SIZES.last, "size") { settings.useTextSize(settings.textSize + it * TEXT_SIZES.step) }
        Box(Modifier.padding(horizontal = 24.dp)) { SizeSample(repo, settings.script, settings.textSize) }
        Label("Translation")
        Translation.entries.forEach { t -> Choice(t.label, settings.translation == t) { settings.use(t) } }
        TextButton({ onOpen(Sheet.GUIDE) }, Modifier.padding(start = 12.dp, top = 12.dp)) { Text("Tajwid colour guide") }
        TextButton({ onOpen(Sheet.SOURCES) }, Modifier.padding(start = 12.dp)) { Text("Sources and licences") }
    }
}

@Composable
fun Label(text: String) = Text(text, Modifier.padding(horizontal = 24.dp).padding(top = 12.dp, bottom = 4.dp), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)

@Composable
fun Choice(text: String, chosen: Boolean, detail: String? = null, onClick: () -> Unit) =
    Row(Modifier.fillMaxWidth().selectable(chosen, role = Role.RadioButton, onClick = onClick).heightIn(min = 48.dp).padding(horizontal = 24.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        RadioButton(chosen, null)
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
        OutlinedButton({ onChange(-1) }, Modifier.testTag("$tag-").semantics { contentDescription = "$name: less" }, canLower) { Text("−", style = MaterialTheme.typography.titleLarge) }
        Text(value, Modifier.widthIn(min = 64.dp).testTag("$tag="), textAlign = TextAlign.Center, style = MaterialTheme.typography.titleMedium)
        OutlinedButton({ onChange(1) }, Modifier.testTag("$tag+").semantics { contentDescription = "$name: more" }, canRaise) { Text("+", style = MaterialTheme.typography.titleLarge) }
    }

@Composable
fun TajwidGuide(meta: QuranMeta, onClose: () -> Unit) = Panel("Tajwid colour guide", onClose) {
    val dark = isSystemInDarkTheme()
    Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        meta.legend.forEach { entry ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(20.dp).clip(CircleShape).background(onPage(Color(android.graphics.Color.parseColor(entry.color)), dark)))
                Text(entry.en, Modifier.padding(start = 16.dp), style = MaterialTheme.typography.bodyLarge)
            }
        }
        Text("Colours follow the Dar al-Ma'rifah tajwid mushaf. They are a guide for reading. Learn the sounds from a teacher.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

private val SOURCES = listOf(
    "Uthmani text, page lines and font" to "King Fahd Glorious Qur'an Printing Complex, Hafs v3, through @quran.ws/text (CC BY 4.0). Checked against the Quranic Universal Library text.",
    "Tajwid rules and colours" to "quran.ws tajweed (CC BY 4.0), after the Dar al-Ma'rifah mushaf. Checked against Quran.com.",
    "IndoPak text and font" to "Quran Madina HTML, Waqf General Public License 2.0.",
    "Recitations" to "EveryAyah.com, played or downloaded from there when you ask.",
    "Malay translation" to "Abdullah Muhammad Basmeih, through Tanzil.net.",
    "English translation" to "Saheeh International, through Tanzil.net and the quran-json package (CC BY 4.0).",
)

@Composable
fun Sources(onClose: () -> Unit) = Panel("Sources and licences", onClose) {
    Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        SOURCES.forEach { (what, from) -> Column { Text(what, style = MaterialTheme.typography.titleSmall); Text(from, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) } }
        Text("The Quran text and translations are shown exactly as these publishers released them.", style = MaterialTheme.typography.bodyMedium)
    }
}
