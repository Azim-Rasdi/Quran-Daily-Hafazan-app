package hafazan.core

import java.io.File
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private val meta by lazy { QuranMeta.parse(File("../app/src/main/assets/quran/meta.json").readText()) }
private fun QuranMeta.text(p: Int) = page(p).filterIsInstance<Line.Text>()

class PortionTest {
    @Test fun `every page is covered exactly once at every size`() {
        for (size in PortionSize.entries) {
            var next = 0
            for (p in 1..PAGE_COUNT) {
                val parts = portionsOf(p, size, meta)
                assertTrue(parts.size in 1..size.parts, "page $p")
                parts.forEachIndexed { i, it ->
                    assertEquals(next, it.first, "page $p"); assertTrue(it.end > it.first); next = it.end
                    assertEquals(p, it.page); assertEquals(i + 1, it.part); assertEquals(parts.size, it.parts)
                }
            }
            assertEquals(meta.wordCount, next)
        }
    }

    @Test fun `cuts are ayah ends, or line ends where no ayah ends within two lines`() {
        for (size in PortionSize.entries) for (p in 3..PAGE_COUNT) {
            val lines = meta.text(p); val parts = portionsOf(p, size, meta)
            for (cut in parts.dropLast(1).map { it.end }) if (!meta.isLastWordOfAyah(cut - 1)) {
                val at = lines.indexOfFirst { it.end == cut } + 1
                assertTrue(at > 0, "page $p: cut inside a line")
                val near = lines.subList(maxOf(0, at - 2), minOf(lines.size, at + 2)).flatMap { it.first until it.end }
                assertTrue(near.none { meta.isLastWordOfAyah(it) && it + 1 < lines.last().end && parts.none { q -> q.end == it + 1 } }, "page $p: an ayah ends near line $at")
            }
        }
    }

    @Test fun `known pages`() {
        assertEquals(1, portionsOf(1, PortionSize.THIRD, meta).size); assertEquals(1, portionsOf(2, PortionSize.HALF, meta).size)
        val lines = meta.text(48)
        assertEquals(listOf(lines[4].end, lines[9].end, lines[14].end), portionsOf(48, PortionSize.THIRD, meta).map { it.end })
        val naba = portionsOf(582, PortionSize.THIRD, meta)
        assertEquals(3, naba.size); naba.forEach { assertTrue(meta.isLastWordOfAyah(it.end - 1)) }
    }

    @Test fun `thirds of an ordinary page are near five lines each`() {
        var uneven = 0
        for (p in 3..PAGE_COUNT) { val n = meta.text(p).size; if (n == 15) for (q in portionsOf(p, PortionSize.THIRD, meta)) {
            val lines = meta.text(p).sumOf { l -> (minOf(l.end, q.end) - maxOf(l.first, q.first)).coerceAtLeast(0).toDouble() / (l.end - l.first) }
            if (abs(lines - 5) > 4.01) uneven++
        } }
        assertEquals(0, uneven)
    }

    @Test fun `no ayah runs over a page end`() =
        (1..PAGE_COUNT).forEach { assertTrue(meta.isLastWordOfAyah(meta.text(it).last().end - 1), "page $it") }
}

class ProgressTest {
    private val day = 20_000L
    private fun journey(p: Progress = Progress()) = Journey(meta, p)
    private fun finishAll(j: Journey) = j.memorise(day)
    private fun wordsOfPage(p: Int) = meta.text(p).let { it.first().first to it.last().end }

    @Test fun `starts at juz 30 and goes forward inside it, then to juz 29`() {
        val order = pageOrder(JuzOrder.FROM_30, null, meta)
        assertEquals((582..604).toList(), order.take(23)); assertEquals(562, order[23]); assertEquals((1..604).toList(), order.sorted())
        assertEquals(1, pageOrder(JuzOrder.FROM_1, null, meta).first())
        assertEquals(582, journey().portion!!.page); assertEquals(1, journey().portion!!.part)
    }

    @Test fun `start here runs to the end of the juz, back to its beginning, then on`() {
        val order = pageOrder(JuzOrder.FROM_30, 570, meta)
        assertEquals((570..581).toList() + (562..569) + listOf(542), order.take(21))
        assertEquals(604, order.distinct().size)
    }

    @Test fun `ticking skips what is known and unticking brings it back`() {
        val s = meta.surahs[77]; val (first, end) = meta.wordsOfSurah(78)
        val ticked = Progress().mark(first, end)
        val j = journey(ticked)
        assertEquals(583, j.portion!!.page); assertTrue(j.pieces.all { it.ayah >= s.firstAyah + s.ayahCount })
        assertEquals(582, journey(ticked.unmark(first, end)).portion!!.page)
        assertEquals(Progress().memorised, ticked.unmark(first, end).memorised)
    }

    @Test fun `ticking keeps the date of what was memorised before`() {
        val (a, b) = wordsOfPage(582)
        val p = Progress().mark(a + 5, a + 10, day).mark(a, b)
        assertEquals(listOf(Span(a, a + 5), Span(a + 5, a + 10, day), Span(a + 10, b)), p.memorised)
        assertTrue(p.isMemorised(a, b)); assertTrue(p.hasDates(a, b)); assertFalse(p.hasDates(a, a + 5))
    }

    @Test fun `a session goes listen, look, hide, join, test`() {
        val plan = Plan(look = 2, hide = 1)
        var j = journey(Progress(plan = plan)); val n = j.pieces.size
        assertEquals(Step.LISTEN, j.session.step)
        val seen = ArrayList<Pair<Step, Int>>()
        while (j.session.step != Step.TEST) { seen += j.session.step to j.session.piece; j = journey(j.recited()) }
        val expected = buildList {
            add(Step.LISTEN to 0)
            for (i in 0 until n) { add(Step.LOOK to i); add(Step.LOOK to i); add(Step.HIDE to i); if (i > 0) add(Step.JOIN to i) }
        }
        assertEquals(expected, seen)
        assertEquals(Step.TEST, journey(j.recited()).session.step)
    }

    @Test fun `skipping leaves the rest of a step, and a step can be chosen`() {
        var j = journey(); j = journey(j.recited()); j = journey(j.recited())
        assertEquals(1, j.session.count); j = journey(j.skip())
        assertEquals(Step.HIDE to 0, j.session.step to j.session.count)
        assertEquals(Step.TEST, journey(j.goTo(Step.TEST)).session.step)
        val join = journey(j.goTo(Step.JOIN)).session
        assertEquals(Step.JOIN, join.step); assertEquals(1, join.piece)
    }

    @Test fun `a portion of one ayah has nothing to join`() {
        val j = journey(Progress(start = 48)); assertEquals(1, j.pieces.size)
        assertEquals(Step.TEST, journey(j.goTo(Step.JOIN)).session.step)
    }

    @Test fun `an interrupted session survives saving`() {
        val p = journey(journey().recited()).recited()
        assertEquals(p, Progress.parse(p.toJson())); assertEquals(1, journey(Progress.parse(p.toJson())).session.count)
    }

    @Test fun `memorised waits until tomorrow, can go on early, and can be undone`() {
        val before = journey(journey().goTo(Step.TEST)); val first = before.portion!!
        val after = finishAll(before)
        assertTrue(after.isDone(day)); assertFalse(after.isDone(day + 1)); assertFalse(after.isDone(day + 9))
        val next = journey(after)
        assertEquals(first.end, next.portion!!.first); assertEquals(Step.LISTEN, next.session.step)
        assertFalse(after.continueToday().isDone(day))
        assertTrue(finishAll(journey(after.continueToday())).isDone(day))
        assertEquals(before.progress.memorised, after.undo().memorised)
        assertEquals(before.portion, journey(after.undo()).portion); assertEquals(Step.TEST, journey(after.undo()).session.step)
        assertFalse(after.undo().isDone(day))
    }

    @Test fun `undo does not touch what was ticked before`() {
        val (a, _) = wordsOfPage(582); val ticked = Progress().mark(a, a + 2)
        val after = finishAll(journey(ticked)); assertEquals(ticked.memorised, after.undo().memorised)
    }

    @Test fun `ticking or unticking after finishing changes neither done nor what undo restores`() {
        val (a, b) = meta.wordsOfSurah(114); val (c, d) = meta.wordsOfSurah(113)
        val after = finishAll(journey(Progress().mark(c, d))).mark(a, b).unmark(c, d)
        assertTrue(after.isDone(day))
        assertEquals(listOf(Span(a, b)), after.undo().memorised)
    }

    @Test fun `changing the size keeps progress and re-divides the rest`() {
        val after = finishAll(journey()); val half = after.copy(plan = after.plan.copy(size = PortionSize.HALF))
        val j = journey(half)
        assertEquals(after.memorised, half.memorised)
        assertEquals(582, j.portion!!.page); assertEquals(after.memorised.single().end, j.pieces.first().first)
    }

    @Test fun `every portion is offered once, at each size, until the whole Quran is done`() {
        for (size in PortionSize.entries) {
            var p = Progress(plan = Plan(size = size)); var n = 0; val total = Journey(meta, p).remaining
            while (true) { val j = Journey(meta, p); if (j.portion == null) break; p = j.memorise(day + n).continueToday(); n++ }
            assertEquals(total, n); assertEquals(listOf(0 to meta.wordCount), p.memorised.let { listOf(it.first().first to it.last().end) })
            assertEquals(0, Journey(meta, p).remaining); assertNull(Journey(meta, p).portion)
        }
    }

    @Test fun `estimates count one portion a day`() {
        val j = journey()
        assertEquals(day + j.remaining - 1, j.finishDay(day)); assertTrue(j.remainingInJuz < j.remaining)
        val after = journey(finishAll(j)); assertEquals(day + after.remaining, after.finishDay(day))
        assertEquals(0 to 23, j.juzPages(30)); val (a, b) = wordsOfPage(600)
        assertEquals(1 to 23, journey(Progress().mark(a, b)).juzPages(30))
        assertTrue(j.minutes(PortionSize.THIRD) in 5..25); assertTrue(j.minutes(PortionSize.THIRD) < j.minutes(PortionSize.FULL))
    }

    @Test fun `a file from another text or a damaged file is refused`() {
        assertFailsWith<IllegalArgumentException> { Progress.parse("{\"memorised\":[{\"first\":5") }
        assertFailsWith<IllegalArgumentException> { Progress.parse("") }
        assertFailsWith<IllegalArgumentException> { Progress.parse(Progress().toJson().replace("\"version\":1", "\"version\":9")) }
        assertFailsWith<IllegalArgumentException> { Progress.parse("""{"version":1,"memorised":[{"first":9,"end":4}]}""") }
        assertFailsWith<IllegalArgumentException> { Progress.parse("""{"version":1,"memorised":[{"first":0,"end":99999999}]}""") }
        assertNotNull(Progress.parse(Progress().toJson()))
    }
}
