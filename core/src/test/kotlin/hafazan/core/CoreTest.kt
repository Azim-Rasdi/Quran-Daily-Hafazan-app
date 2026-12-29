package hafazan.core

import java.io.File
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

private val assets = File("../app/src/main/assets/quran")
private val meta by lazy { QuranMeta.parse(File(assets, "meta.json").readText()) }
private val pack by lazy { GlyphPack.read(File(assets, "uthmani.bin").readBytes()) }

class QuranMetaTest {
    @Test fun `juz and surah start pages follow the printed index`() {
        assertEquals(1, meta.pageOfJuz(1)); assertEquals(121, meta.pageOfJuz(7)); assertEquals(582, meta.pageOfJuz(30))
        assertEquals(582, meta.pageOfSurah(78)); assertEquals(604, meta.pageOfSurah(114)); assertEquals(187, meta.pageOfSurah(9))
    }

    @Test fun `each page belongs to one juz`() {
        assertEquals(1, meta.juzOfPage(21)); assertEquals(2, meta.juzOfPage(22)); assertEquals(30, meta.juzOfPage(604))
    }

    @Test fun `lists every surah on a page`() {
        assertEquals(listOf(112, 113, 114), meta.surahsOnPage(604).map { it.n })
        assertEquals(listOf(2), meta.surahsOnPage(48).map { it.n })
    }

    @Test fun `words map to ayat, including the edges`() {
        assertEquals(0, meta.ayahOfWord(0)); assertEquals(0, meta.ayahOfWord(3)); assertEquals(1, meta.ayahOfWord(4))
        assertEquals(6235, meta.ayahOfWord(meta.wordCount - 1))
    }

    @Test fun `page 48 is one ayah`() = assertEquals(1, meta.ayatOnPage(48).count())

    @Test fun `every page lists the ayat its words belong to`() {
        for (p in 1..604) {
            val words = meta.page(p).filterIsInstance<Line.Text>()
            assertEquals(meta.ayahOfWord(words.first().first), meta.ayatOnPage(p).first)
            assertEquals(meta.ayahOfWord(words.last().end - 1), meta.ayatOnPage(p).last)
        }
    }
}

class GlyphPackTest {
    @Test fun `reads every word, marker and name`() {
        assertEquals(meta.wordCount, pack.wordCount); assertEquals(6236, pack.ayahCount)
        assertTrue(pack.word(0).advance > 0); assertTrue(pack.word(pack.wordCount - 1).size > 0)
        assertTrue(pack.marker(6235).size > 0); assertTrue(pack.name(114).size > 0)
        assertEquals(0..3, pack.wordsOfAyah(0)); assertEquals(pack.wordCount - 1, pack.wordsOfAyah(6235).last)
    }

    @Test fun `a truncated or foreign file is refused`() {
        val bytes = File(assets, "uthmani.bin").readBytes()
        assertFailsWith<IllegalArgumentException> { GlyphPack.read(bytes.copyOf(bytes.size / 2)) }
        assertFailsWith<IllegalArgumentException> { GlyphPack.read(ByteArray(64)) }
    }
}

class LineLayoutTest {
    @Test fun `an ordinary line touches both edges, right to left`() {
        val l = justify(floatArrayOf(300f, 300f, 300f), 1000f, 20f)
        assertContentEquals(floatArrayOf(700f, 350f, 0f), l.xs); assertEquals(1f, l.scale); assertEquals(false, l.centred)
    }

    @Test fun `a line too wide is narrowed to fit`() {
        val l = justify(floatArrayOf(600f, 600f), 1000f, 20f)
        assertTrue(l.scale < 1f); assertEquals(1000f, (1220f) * l.scale, 0.01f); assertEquals(0f, l.xs.last(), 0.01f)
    }

    @Test fun `a short line is centred, not stretched`() {
        val l = justify(floatArrayOf(100f, 100f), 1000f, 20f)
        assertTrue(l.centred); assertContentEquals(floatArrayOf(510f, 390f), l.xs)
    }

    @Test fun `every printed line fits without heavy narrowing`() {
        val width = pack.lineWidth
        for (p in 1..604) for (t in meta.page(p).filterIsInstance<Line.Text>()) {
            val w = pack.itemsOfLine(t, meta).map { it.run.advance.toFloat() }.toFloatArray()
            assertTrue(justify(w, width, pack.minGap).scale > 0.75f, "page $p")
        }
    }

    @Test fun `flow keeps every word in order and inside the width`() {
        val w = FloatArray(50) { 100f + it * 7 }
        val lines = flow(w, 1000f, 20f)
        assertEquals(w.indices.toList(), lines.flatten())
        lines.forEach { r -> assertTrue(r.sumOf { w[it].toDouble() } + 20 * (r.count() - 1) <= 1000) }
    }

    @Test fun `the ayah marker never stands alone on a line`() {
        assertEquals(listOf(0..0, 1..2), flow(floatArrayOf(500f, 480f, 100f), 1000f, 10f, keepLastTwo = true))
        assertEquals(listOf(0..1), flow(floatArrayOf(500f, 100f), 1000f, 10f, keepLastTwo = true))
    }

    @Test fun `flow gives an oversized word its own line`() =
        assertEquals(listOf(0..0, 1..1, 2..2), flow(floatArrayOf(10f, 5000f, 10f), 1000f, 20f))
}

class JumpTest {
    @Test fun `only pages 1 to 604 are accepted`() {
        listOf("0", "605", "", " ", "abc", "-3", "99999999999").forEach { assertNull(parsePage(it), it) }
        assertEquals(604, parsePage(" 604 ")); assertEquals(1, parsePage("1"))
    }
}
