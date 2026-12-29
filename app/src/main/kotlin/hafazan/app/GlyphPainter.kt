package hafazan.app

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import hafazan.core.GlyphPack

/** Ink and tajwid colours for the current theme. */
class Inks(val ink: Int, val tajwid: IntArray?) {
    /** The same colours, faint, for text outside the portion. */
    val dimmed: Inks by lazy { Inks(faint(ink), tajwid?.let { t -> IntArray(t.size) { faint(t[it]) } }) }
    private fun faint(c: Int) = (c and 0xFFFFFF) or (0x55 shl 24)
}

/** How a word is shown. A hidden word leaves a mark in its place. */
enum class Look { SHOWN, DIMMED, HIDDEN }

/** Draws pre-shaped words. Text is never shaped on the phone, so it looks the same on all of them. */
class GlyphPainter(val pack: GlyphPack) {
    private val paths = arrayOfNulls<Path>(pack.outlineCount)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    private fun path(id: Int) = paths[id] ?: Path().also { p ->
        val o = pack.outline(id); val v = o.points; var i = 0
        fun next() = v[i++].toFloat()
        for (op in o.ops) when (op.toInt()) {
            0 -> p.moveTo(next(), next())
            1 -> p.lineTo(next(), next())
            2 -> p.quadTo(next(), next(), next(), next())
            3 -> p.cubicTo(next(), next(), next(), next(), next(), next())
            else -> p.close()
        }
        paths[id] = p
    }

    fun draw(canvas: Canvas, run: GlyphPack.Run, x: Float, y: Float, scaleX: Float, scaleY: Float, inks: Inks, look: Look): Unit = when (look) {
        Look.SHOWN -> draw(canvas, run, x, y, scaleX, scaleY, inks)
        Look.DIMMED -> draw(canvas, run, x, y, scaleX, scaleY, inks.dimmed)
        Look.HIDDEN -> {
            val h = pack.upem * scaleY; paint.color = inks.dimmed.ink
            canvas.drawRoundRect(x, y - h * .06f, x + run.advance * scaleX, y + h * .02f, h * .04f, h * .04f, paint)
        }
    }

    /** Draws [run] with its left edge at [x] and baseline at [y], both in pixels. */
    fun draw(canvas: Canvas, run: GlyphPack.Run, x: Float, y: Float, scaleX: Float, scaleY: Float, inks: Inks) {
        canvas.save()
        canvas.translate(x, y); canvas.scale(scaleX, -scaleY)
        for (i in 0 until run.size) {
            val tint = run.tint(i)
            paint.color = if (tint > 0 && inks.tajwid != null) inks.tajwid[tint - 1] else inks.ink
            val dx = run.x(i).toFloat(); val dy = run.y(i).toFloat()
            canvas.translate(dx, dy); canvas.drawPath(path(run.outlineId(i)), paint); canvas.translate(-dx, -dy)
        }
        canvas.restore()
    }
}
