package hafazan.core

import kotlin.math.abs

enum class PortionSize(val parts: Int) { THIRD(3), HALF(2), FULL(1) }

/** One day's part of a page: words [first] until [end]. */
data class Portion(val page: Int, val part: Int, val parts: Int, val first: Int, val end: Int)

/** How far a division may move, in lines, to reach the end of an ayah. */
private const val REACH = 2.0

/**
 * Divides a page into equal shares of its text lines. Each division moves to the nearest ayah end
 * within two lines, or stays at the line end when there is none.
 */
fun portionsOf(page: Int, size: PortionSize, meta: QuranMeta): List<Portion> {
    val lines = meta.page(page).filterIsInstance<Line.Text>()
    val first = lines.first().first; val end = lines.last().end
    // The two opening pages are short, so each is one portion.
    val parts = if (page <= 2) 1 else size.parts
    val ayahEnds = lines.flatMapIndexed { i, l ->
        (l.first until l.end).filter(meta::isLastWordOfAyah).map { it + 1 to i + (it + 1.0 - l.first) / (l.end - l.first) }
    }
    val cuts = ArrayList<Int>()
    for (k in 1 until parts) {
        val line = Math.round(lines.size * k / parts.toDouble()).toInt()
        val after = cuts.lastOrNull() ?: first
        val cut = ayahEnds.filter { (word, at) -> word > after && word < end && abs(at - line) <= REACH }.minByOrNull { abs(it.second - line) }?.first
            ?: lines.getOrNull(line - 1)?.end
        if (cut != null && cut > after && cut < end) cuts += cut
    }
    val edges = listOf(first) + cuts + end
    return edges.zipWithNext().mapIndexed { i, (a, b) -> Portion(page, i + 1, edges.size - 1, a, b) }
}
