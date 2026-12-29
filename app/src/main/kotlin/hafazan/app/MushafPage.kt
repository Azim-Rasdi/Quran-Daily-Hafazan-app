package hafazan.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import hafazan.core.GlyphPack
import hafazan.core.Line
import hafazan.core.QuranMeta
import hafazan.core.justify
import kotlin.math.roundToInt

/** A word, basmalah or marker placed on the page, in pixels. */
class Placed(val run: GlyphPack.Run, val x: Float, val baseline: Float, val scaleX: Float, val ayah: Int?, val isMarker: Boolean, val word: Int)
class PlacedHeading(val surah: Int, val box: Rect)
class PageGeometry(val scale: Float, val pitch: Float, val height: Float, val words: List<Placed>, val headings: List<PlacedHeading>) {
    fun box(p: Placed): Rect = Rect(p.x, p.baseline - pitch * BASELINE, p.x + p.run.advance * p.scaleX, p.baseline + pitch * (1 - BASELINE))
    fun ayahAt(at: Offset): Int? = words.filter { it.ayah != null && at.y in box(it).top..box(it).bottom }
        .minByOrNull { box(it).let { b -> maxOf(b.left - at.x, at.x - b.right, 0f) } }?.ayah
}

private const val BASELINE = 0.62f
private const val LINES = 15
/** Least and greatest distance between lines, in ems. */
private const val TIGHT = 1.68f
private const val LOOSE = 2.3f

fun layoutPage(page: Int, width: Float, height: Float, margin: Float, pack: GlyphPack, meta: QuranMeta): PageGeometry {
    val lines = meta.page(page)
    val scale = (width - 2 * margin) / pack.lineWidth
    val em = pack.upem * scale
    val pitch = (height / LINES).coerceIn(em * TIGHT, em * LOOSE)
    val full = maxOf(height, pitch * LINES)
    val top = (full - pitch * lines.size) / 2
    val words = ArrayList<Placed>(); val headings = ArrayList<PlacedHeading>()
    lines.forEachIndexed { i, line ->
        val y = top + i * pitch; val baseline = y + pitch * BASELINE
        val items = when (line) {
            is Line.Heading -> { headings += PlacedHeading(line.surah, Rect(margin, y + pitch * .1f, width - margin, y + pitch * .9f)); return@forEachIndexed }
            is Line.Basmalah -> pack.wordsOfAyah(0).map { GlyphPack.Item(pack.word(it), 0, it) }
            is Line.Text -> pack.itemsOfLine(line, meta)
        }
        val widths = FloatArray(items.size) { items[it].run.advance.toFloat() }
        // The two opening pages are centred in print; elsewhere only short lines are.
        val centre = page <= 2 || line is Line.Basmalah
        val natural = widths.sum() + pack.minGap * (widths.size - 1)
        val span = if (centre) minOf(natural, pack.lineWidth) else pack.lineWidth
        val placed = justify(widths, span, pack.minGap)
        val left = margin + (pack.lineWidth - span) / 2 * scale
        items.forEachIndexed { k, item ->
            words += Placed(item.run, left + placed.xs[k] * scale, baseline, scale * placed.scale, item.ayah.takeIf { line is Line.Text }, item.word == null, when {
                line is Line.Basmalah -> meta.wordsOfSurah(line.surah).first
                else -> item.word ?: words.last().word // a marker goes with the word before it
            })
        }
    }
    return PageGeometry(scale, pitch, full, words, headings)
}

@Composable
fun MushafPage(page: Int, repo: QuranRepository, script: Script, highlight: IntRange?, onTap: (Int) -> Unit, onZoomed: (Boolean) -> Unit, modifier: Modifier = Modifier, focus: IntRange? = highlight, look: (Int) -> Look = { Look.SHOWN }) {
    val painter = repo.uthmani; val inks = inksFor(painter.pack, script); val marker = markerInks()
    val glow = MaterialTheme.colorScheme.primaryContainer; val frame = MaterialTheme.colorScheme.tertiary
    val margin = with(LocalDensity.current) { 14.dp.toPx() }
    var zoom by remember { mutableFloatStateOf(1f) }
    var pan by remember { mutableStateOf(Offset.Zero) }
    val tap by rememberUpdatedState(onTap)
    fun reset() { zoom = 1f; pan = Offset.Zero; onZoomed(false) }

    BoxWithConstraints(modifier.clipToBounds()) {
        val w = constraints.maxWidth.toFloat(); val h = constraints.maxHeight.toFloat()
        val geometry = remember(page, w, h) { layoutPage(page, w, h, margin, painter.pack, repo.meta) }
        val description = remember(page) { repo.meta.ayatOnPage(page).joinToString(" ") { repo.text[it] } }
        val hides = geometry.words.any { it.ayah != null && look(it.word) == Look.HIDDEN }
        val scroll = rememberScrollState()
        // Keep the chosen words in view when the controls below take room from the page.
        LaunchedEffect(focus, geometry, scroll.maxValue) {
            val chosen = geometry.words.filter { it.ayah != null && focus != null && it.word in focus }.map(geometry::box)
            if (chosen.isEmpty() || zoom > 1f) return@LaunchedEffect
            val top = chosen.minOf { it.top }; val bottom = chosen.maxOf { it.bottom }
            if (bottom > scroll.value + h) scroll.scrollTo(minOf(bottom - h, top).roundToInt())
            else if (top < scroll.value) scroll.scrollTo(top.roundToInt())
        }
        Canvas(
            Modifier.verticalScroll(scroll, enabled = zoom == 1f)
                .fillMaxWidth().height(with(LocalDensity.current) { geometry.height.toDp() })
                .semantics { contentDescription = if (hides) say("Page $page. Text hidden.", "Halaman $page. Teks disembunyikan.") else say("Page $page. $description", "Halaman $page. $description") }
                .pointerInput(geometry) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false)
                        do {
                            val event = awaitPointerEvent()
                            val fingers = event.changes.count { it.pressed }
                            if (fingers >= 2 || (zoom > 1f && fingers == 1)) {
                                val next = (zoom * event.calculateZoom()).coerceIn(1f, 3f)
                                val centre = event.calculateCentroid().takeIf { it != Offset.Unspecified } ?: Offset.Zero
                                val moved = (pan - centre) * (next / zoom) + centre + event.calculatePan()
                                pan = Offset(moved.x.coerceIn(w * (1 - next), 0f), moved.y.coerceIn(geometry.height * (1 - next), 0f))
                                if ((next > 1f) != (zoom > 1f)) onZoomed(next > 1f)
                                zoom = next
                                event.changes.forEach { if (it.positionChanged()) it.consume() }
                            }
                        } while (event.changes.any { it.pressed })
                    }
                }
                .pointerInput(geometry) {
                    detectTapGestures(onDoubleTap = { reset() }) { at -> geometry.ayahAt((at - pan) / zoom)?.let(tap) }
                }
                .graphicsLayer { scaleX = zoom; scaleY = zoom; translationX = pan.x; translationY = pan.y; transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0f) }
        ) {
            for (word in geometry.words) if (word.ayah != null && highlight != null && word.word in highlight) {
                val b = geometry.box(word); val side = painter.pack.minGap * geometry.scale
                drawRect(glow, Offset(b.left - side, b.top), Size(b.width + 2 * side, b.height))
            }
            geometry.headings.forEach {
                // A heading and its basmalah go with the first ayah of the surah.
                val shown = look(repo.meta.wordsOfSurah(it.surah).first) != Look.DIMMED
                drawHeading(it.surah, it.box, painter, if (shown) inks else inks.dimmed, geometry.scale, if (shown) frame else frame.copy(alpha = .4f))
            }
            drawIntoCanvas { c -> geometry.words.forEach {
                val seen = look(it.word)
                // The marker stays when its ayah is hidden, to show where the ayah ends.
                val how = if (seen == Look.HIDDEN && (it.isMarker || it.ayah == null)) Look.SHOWN else seen
                painter.draw(c.nativeCanvas, it.run, it.x, it.baseline, it.scaleX, geometry.scale, if (it.isMarker) marker else inks, how)
            } }
        }
    }
}

fun DrawScope.drawHeading(surah: Int, box: Rect, painter: GlyphPainter, inks: Inks, scale: Float, frame: androidx.compose.ui.graphics.Color) {
    val r = CornerRadius(box.height / 2)
    drawRoundRect(frame.copy(alpha = .08f), box.topLeft, box.size, r)
    drawRoundRect(frame.copy(alpha = .55f), box.topLeft, box.size, r, Stroke(1.dp.toPx()))
    val run = painter.pack.name(surah)
    drawIntoCanvas { painter.draw(it.nativeCanvas, run, box.center.x - run.advance * scale / 2, box.top + box.height * .64f, scale, scale, inks) }
}
