package hafazan.app

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.keepScreenOn
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import hafazan.core.Clip
import hafazan.core.ENDLESS
import hafazan.core.Piece
import hafazan.core.Qari
import hafazan.core.QuranMeta

/**
 * The part of [page] to be recited: [pieces] bright, the rest dimmed. When [hidden], an ayah shows
 * only after a tap. [onPlay] lets the qari recite from the given ayah on.
 */
@Composable
fun Recital(page: Int, first: Int, end: Int, pieces: List<Piece>, hidden: Boolean, repo: QuranRepository, settings: Settings, reciter: Reciter, modifier: Modifier, onPlay: (Int) -> Unit) {
    val meta = repo.meta
    var peeked by remember(pieces, hidden) { mutableStateOf(emptySet<Int>()) }
    var opened by rememberSaveable { mutableStateOf<Int?>(null) }
    // Keyed on what it shows, so the page is drawn again whenever that changes.
    val look: (Int) -> Look = remember(pieces, hidden, peeked) {
        { word ->
            val p = pieces.find { word >= it.first && word < it.end }
            if (p == null) Look.DIMMED else if (hidden && p.ayah !in peeked) Look.HIDDEN else Look.SHOWN
        }
    }
    val tap: (Int) -> Unit = { ayah ->
        if (hidden && pieces.any { it.ayah == ayah }) peeked = if (ayah in peeked) peeked - ayah else peeked + ayah else opened = ayah
    }
    val heard = reciter.now?.takeIf { !it.listening }?.ayah?.let { a -> pieces.filter { it.ayah == a } }?.takeIf { it.isNotEmpty() }
    val now = heard?.let { it.first().first until it.last().end }

    if (settings.pageView) MushafPage(page, repo, settings.script, now, tap, {}, modifier.keepScreenOn().testTag("page"), focus = now ?: (pieces.first().first until pieces.last().end), look = look)
    else {
        val ayat = remember(first, end) { (meta.ayahOfWord(first)..meta.ayahOfWord(end - 1)).toList() }
        val list = rememberLazyListState()
        LaunchedEffect(heard) { if (heard != null) list.scrollToItem(ayat.indexOf(heard.first().ayah).coerceAtLeast(0)) }
        Column(modifier.keepScreenOn()) {
            MeaningsSwitch(settings)
            AyahList(ayat, repo, settings.script, if (settings.meanings) settings.translation else Translation.HIDDEN, settings.textSize, Modifier.weight(1f).testTag("ayat"), list, tap, look, heard?.first()?.ayah)
        }
    }
    opened?.let { ayah ->
        Panel(repo.reference(ayah), { opened = null }) {
            Column(Modifier.padding(horizontal = 24.dp).padding(bottom = 24.dp)) {
                if (settings.translation != Translation.HIDDEN) Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState()).padding(bottom = 16.dp).testTag("translation")) { TranslationText(ayah, repo, settings.translation) }
                if (pieces.any { it.ayah == ayah }) Button({ opened = null; onPlay(ayah) }, Modifier.fillMaxWidth().testTag("from-here")) { Text(say("Play from here", "Dengar dari sini")) }
            }
        }
    }
}

/** What the qari is reciting, why he is not heard, or else [hint]. */
@Composable
fun Heard(reciter: Reciter, qari: Qari, meta: QuranMeta, hint: String) {
    val clip = reciter.now?.takeIf { !it.listening }
    if (reciter.problem != null) Text(reciter.problem!!, Modifier.testTag("problem"), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
    else Row(verticalAlignment = Alignment.CenterVertically) {
        Text(if (clip == null) hint else ("${qari.said}: " + if (clip.file != clip.ayah) "basmalah" else say("ayah ${meta.ayahs[clip.ayah].a}", "ayat ${meta.ayahs[clip.ayah].a}") + if (clip.rounds > 1) say(" · ${clip.round} of ${clip.rounds}", " · ${clip.round} daripada ${clip.rounds}") else if (clip.rounds == ENDLESS) " · ∞" else "") + passText(clip),
            Modifier.weight(1f).testTag("todo"), style = MaterialTheme.typography.bodyMedium)
        if (clip?.rounds == ENDLESS) TextButton(reciter::next, Modifier.testTag("next-ayah")) { Text(say("Next ayah ›", "Ayat seterusnya ›")) }
    }
}

private fun passText(clip: Clip) = when (clip.passes) { 1 -> ""; ENDLESS -> say(" · portion ∞", " · bahagian ∞"); else -> say(" · portion ${clip.pass}/${clip.passes}", " · bahagian ${clip.pass}/${clip.passes}") }
