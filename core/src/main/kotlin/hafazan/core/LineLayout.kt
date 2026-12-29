package hafazan.core

/** Left edge of each word on the finished line. Draw each word at [scale] horizontally. */
class PlacedLine(val xs: FloatArray, val scale: Float, val centred: Boolean)

private const val SHORT_LINE = 0.7f

/** Spreads words across [lineWidth]; centres a short line and narrows one that is too wide. */
fun justify(widths: FloatArray, lineWidth: Float, minGap: Float): PlacedLine {
    val words = widths.sum()
    val natural = words + minGap * (widths.size - 1)
    val centred = natural < lineWidth * SHORT_LINE || widths.size == 1
    val scale = minOf(1f, lineWidth / natural)
    val gap = if (centred || scale < 1f) minGap else (lineWidth - words) / (widths.size - 1)
    var right = if (centred && scale == 1f) (lineWidth + natural) / 2 else lineWidth / scale
    val xs = FloatArray(widths.size) { i -> (right - widths[i]).also { right = it - gap } }
    return PlacedLine(xs.also { a -> a.indices.forEach { a[it] = a[it] * scale } }, scale, centred)
}

/**
 * Breaks words into lines of at most [lineWidth], keeping their order. [keepLastTwo] keeps the
 * last word and the ayah marker after it on one line.
 */
fun flow(widths: FloatArray, lineWidth: Float, gap: Float, keepLastTwo: Boolean = false): List<IntRange> {
    val lines = ArrayList<IntRange>(); var first = 0; var used = 0f
    for (i in widths.indices) {
        val needed = if (keepLastTwo && i == widths.lastIndex - 1) widths[i] + gap + widths[i + 1] else widths[i]
        val glued = keepLastTwo && i == widths.lastIndex && i > 0
        if (i > first && !glued && used + gap + needed > lineWidth) { lines += first until i; first = i; used = widths[i] }
        else used += widths[i] + if (i > first) gap else 0f
    }
    if (widths.isNotEmpty()) lines += first..widths.lastIndex
    return lines
}
