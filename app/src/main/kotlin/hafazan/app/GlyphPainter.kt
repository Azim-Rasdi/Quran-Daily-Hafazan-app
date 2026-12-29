package hafazan.app

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import hafazan.core.GlyphPack

/** Ink and tajwid colours for the current theme. */
class Inks(val ink: Int, val tajwid: IntArray?)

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
