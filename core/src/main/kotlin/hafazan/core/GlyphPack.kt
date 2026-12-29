package hafazan.core

import java.nio.BufferUnderflowException
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Drawing commands of one glyph: ops 0 move, 1 line, 2 quadratic, 3 cubic, 4 close. */
class Outline(val ops: ByteArray, val points: ShortArray)

/** Pre-shaped words in font units. See tools/quranpack/packformat.mjs for the file format. */
class GlyphPack private constructor(
    val upem: Int, val ascent: Int, val descent: Int,
    val colours: IntArray, private val outlines: Array<Outline>,
    val wordCount: Int, val ayahCount: Int,
    private val advances: IntArray, private val starts: IntArray,
    private val ids: ShortArray, private val xs: ShortArray, private val ys: ShortArray, private val tints: ByteArray,
    private val ayahStarts: IntArray,
) {
    inner class Run internal constructor(private val index: Int) {
        val advance get() = advances[index]
        val size get() = starts[index + 1] - starts[index]
        fun outlineId(i: Int) = ids[starts[index] + i].toInt() and 0xffff
        fun x(i: Int) = xs[starts[index] + i].toInt()
        fun y(i: Int) = ys[starts[index] + i].toInt()
        /** 0 is ink; n is [colours] entry n - 1. */
        fun tint(i: Int) = tints[starts[index] + i].toInt() and 0xff
    }

    val outlineCount get() = outlines.size
    fun outline(id: Int) = outlines[id]
    fun word(i: Int) = Run(i.also { require(it in 0 until wordCount) })
    fun marker(ayah: Int) = Run(wordCount + ayah)
    fun name(surah: Int) = Run(wordCount + ayahCount + surah - 1)
    fun wordsOfAyah(ayah: Int) = ayahStarts[ayah] until (ayahStarts.getOrNull(ayah + 1) ?: wordCount)

    /** Width of a printed line and the least space between words, in font units. */
    val lineWidth get() = upem * 17.5f
    val minGap get() = upem * 0.12f

    class Item(val run: GlyphPack.Run, val ayah: Int, val word: Int?)

    /** The words of a printed line, with the marker after each word that ends an ayah. */
    fun itemsOfLine(line: Line.Text, meta: QuranMeta): List<Item> = buildList {
        for (w in line.first until line.end) {
            val ayah = meta.ayahOfWord(w)
            add(Item(word(w), ayah, w))
            if (meta.isLastWordOfAyah(w)) add(Item(marker(ayah), ayah, null))
        }
    }

    fun itemsOfAyah(ayah: Int): List<Item> =
        wordsOfAyah(ayah).map { Item(word(it), ayah, it) } + Item(marker(ayah), ayah, null)

    companion object {
        fun read(bytes: ByteArray): GlyphPack = try { parse(ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)) }
        catch (e: BufferUnderflowException) { throw IllegalArgumentException("glyph pack is cut short", e) }

        private fun ByteBuffer.u8() = get().toInt() and 0xff
        private fun ByteBuffer.u16() = short.toInt() and 0xffff
        private val VALUES = intArrayOf(2, 2, 4, 6, 0)

        private fun parse(b: ByteBuffer): GlyphPack {
            require(String(ByteArray(4).also(b::get), Charsets.US_ASCII) == "QPK1") { "not a glyph pack" }
            val upem = b.u16(); val ascent = b.short.toInt(); val descent = b.short.toInt()
            val colours = IntArray(b.u8()) { b.int }
            val outlines = Array(b.int) {
                val end = b.u16() + b.position()
                val ops = ArrayList<Byte>(); val points = ArrayList<Short>()
                while (b.position() < end) { val op = b.get(); ops += op; repeat(VALUES[op.toInt()]) { points += b.short } }
                Outline(ops.toByteArray(), points.toShortArray())
            }
            val words = b.int; val markers = b.int; val names = b.int
            val runs = words + markers + names
            require(runs in 1..b.remaining()) { "bad run count" }
            val advances = IntArray(runs); val starts = IntArray(runs + 1)
            val room = b.remaining() / 7
            val ids = ShortArray(room); val xs = ShortArray(room); val ys = ShortArray(room); val tints = ByteArray(room)
            var n = 0
            for (r in 0 until runs) {
                advances[r] = b.u16(); starts[r] = n
                repeat(b.u8()) { ids[n] = b.short; xs[n] = b.short; ys[n] = b.short; tints[n] = b.get(); n++ }
            }
            starts[runs] = n
            val ayahStarts = IntArray(b.int) { b.int }
            require(!b.hasRemaining() && ayahStarts.size == markers) { "unexpected end of glyph pack" }
            return GlyphPack(upem, ascent, descent, colours, outlines, words, markers, advances, starts,
                ids.copyOf(n), xs.copyOf(n), ys.copyOf(n), tints.copyOf(n), ayahStarts)
        }
    }
}
