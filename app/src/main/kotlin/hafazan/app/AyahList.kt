package hafazan.app

import androidx.compose.material3.FilterChip
import androidx.compose.foundation.layout.Row
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import hafazan.core.GlyphPack
import hafazan.core.flow

private const val EM = 27f
private const val PITCH = 1.95f

@Composable
fun AyahList(
    ayat: List<Int>, repo: QuranRepository, script: Script, translation: Translation, textSize: Int, modifier: Modifier = Modifier,
    state: LazyListState = rememberLazyListState(), onTap: ((Int) -> Unit)? = null, look: (Int) -> Look = { Look.SHOWN }, current: Int? = null,
) {
    val painter = repo.painter(script); val pack = painter.pack; val inks = inksFor(pack, script)
    LazyColumn(modifier.fillMaxSize(), state, contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
        items(ayat, key = { it }) { ayah ->
            val at = repo.meta.ayahs[ayah]
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (at.a == 1) {
                    Heading(at.s, painter, inks)
                    if (at.s != 1 && at.s != 9) Words(pack.wordsOfAyah(0).map(pack::word), painter, inks, textSize, centred = true, description = repo.text[0])
                }
                val runs = remember(pack, ayah) { pack.itemsOfAyah(ayah).map { it.run } }
                // IndoPak divides one word differently, so its last words share the last place.
                val (first, end) = repo.meta.wordsOfAyah(ayah)
                val looks = List(runs.size) { k -> if (k == runs.lastIndex) look(end - 1).let { if (it == Look.HIDDEN) Look.SHOWN else it } else look(minOf(first + k, end - 1)) }
                Box((if (ayah == current) Modifier.background(MaterialTheme.colorScheme.secondaryContainer.copy(alpha = .6f), MaterialTheme.shapes.small) else Modifier).then(if (onTap == null) Modifier else Modifier.clickable { onTap(ayah) })) {
                    Words(runs, painter, inks, textSize, centred = false, description = if (Look.HIDDEN in looks) say("Ayah ${at.a}. Text hidden.", "Ayat ${at.a}. Teks disembunyikan.") else repo.text[ayah], looks)
                }
                if (translation != Translation.HIDDEN) Column(Modifier.testTag("meaning"), verticalArrangement = Arrangement.spacedBy(10.dp)) { TranslationText(ayah, repo, translation) }
                HorizontalDivider(Modifier.padding(top = 8.dp), color = MaterialTheme.colorScheme.outlineVariant)
            }
        }
    }
}

/** Above the ayat: hides or shows the translation under them. */
@Composable
fun MeaningsSwitch(settings: Settings) = Compact { Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), horizontalArrangement = Arrangement.End) {
    FilterChip(settings.meanings, settings::switchMeanings, { Text(if (settings.meanings) say("Translation on", "Terjemahan dipapar") else say("Translation off", "Terjemahan disorok")) }, Modifier.testTag("meanings"))
} }

@Composable
fun TranslationText(ayah: Int, repo: QuranRepository, translation: Translation) {
    val body = MaterialTheme.typography.bodyLarge.copy(lineHeight = 25.sp)
    if (translation == Translation.MALAY || translation == Translation.BOTH) Text(repo.malay[ayah], style = body)
    if (translation == Translation.ENGLISH || translation == Translation.BOTH) Text(repo.english[ayah], style = body)
}

@Composable
private fun Heading(surah: Int, painter: GlyphPainter, inks: Inks) {
    val frame = MaterialTheme.colorScheme.tertiary
    Canvas(Modifier.fillMaxWidth().height(48.dp)) {
        drawHeading(surah, Rect(Offset.Zero, size), painter, inks, 24.sp.toPx() / painter.pack.upem, frame)
    }
}

/** Reading text that wraps to the width and follows the phone's font size. */
@Composable
private fun Words(runs: List<GlyphPack.Run>, painter: GlyphPainter, inks: Inks, textSize: Int, centred: Boolean, description: String, looks: List<Look>? = null) {
    val marker = markerInks()
    val density = LocalDensity.current; val pack = painter.pack
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val width = constraints.maxWidth.toFloat()
        val em = with(density) { (EM * textSize / 100).sp.toPx() }
        val scale = em / pack.upem; val gap = pack.minGap * 1.6f; val pitch = em * PITCH
        val widths = remember(runs) { FloatArray(runs.size) { runs[it].advance.toFloat() } }
        val lines = remember(runs, width, scale) { flow(widths, width / scale, gap, keepLastTwo = !centred) }
        Canvas(Modifier.fillMaxWidth().height(with(density) { (pitch * lines.size).toDp() }).semantics { contentDescription = description }) {
            drawIntoCanvas { c ->
                lines.forEachIndexed { i, line ->
                    val used = line.sumOf { widths[it].toDouble() }.toFloat() + gap * (line.count() - 1)
                    // A single word wider than the screen is narrowed rather than cut.
                    val fit = minOf(1f, width / (used * scale)); val sx = scale * fit
                    var right = if (centred) (width + used * sx) / 2 else width
                    for (k in line) { right -= widths[k] * sx; painter.draw(c.nativeCanvas, runs[k], right, pitch * (i + .64f), sx, scale, if (!centred && k == runs.lastIndex) marker else inks, looks?.get(k) ?: Look.SHOWN); right -= gap * sx }
                }
            }
        }
    }
}

/** The basmalah at the chosen size, so that a size can be judged before closing the sheet. */
@Composable
fun SizeSample(repo: QuranRepository, script: Script, textSize: Int) {
    val painter = repo.painter(script); val pack = painter.pack
    Words(remember(pack) { pack.wordsOfAyah(0).map(pack::word) }, painter, inksFor(pack, script), textSize, centred = true, description = repo.text[0])
}
