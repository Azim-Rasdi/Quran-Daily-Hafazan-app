package hafazan.core

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private val meta by lazy { QuranMeta.parse(File("../app/src/main/assets/quran/meta.json").readText()) }

class RevisionTest {
    private val day = 20_000L
    private fun page(n: Int) = meta.wordsOfPage(n)
    private fun Progress.tick(n: Int, on: Long? = null) = page(n).let { (a, b) -> mark(a, b, on) }
    private fun pages(p: Progress, on: Long = day) = revisionOf(p, on, meta).map { it.page to it.last }

    @Test fun `ticked pages never revised come first in mushaf order, then the longest unrevised`() {
        val p = Progress().tick(600).tick(5).tick(590, day - 3).tick(582, day - 9).revised(5, day - 20)
        assertEquals(listOf(600 to null, 5 to day - 20, 582 to day - 9, 590 to day - 3), pages(p))
        assertEquals(listOf(5 to day - 20, 582 to day - 9, 590 to day - 3, 600 to day), pages(p.revised(600, day)))
    }

    @Test fun `a portion becomes revision the day after it was memorised`() {
        val j = Journey(meta, Progress()); val p = j.next(day)
        assertEquals(emptyList(), pages(p)); val r = revisionOf(p, day + 1, meta).single()
        assertEquals(582, r.page); assertEquals(j.portion!!.first until j.portion!!.end, r.pieces.first().first until r.pieces.last().end)
        // The next portion of the page joins it the day after that.
        val next = Journey(meta, p).next(day + 1); assertEquals(r.pieces, revisionOf(next, day + 1, meta).single().pieces)
        assertTrue(revisionOf(next, day + 2, meta).single().pieces.size > r.pieces.size)
    }

    @Test fun `a page is as old as its oldest part`() {
        val (a, b) = page(582); val mid = a + 20
        assertEquals(listOf(582 to null), pages(Progress().mark(a, mid).mark(mid, b, day - 1)))
        assertEquals(listOf(582 to day - 5), pages(Progress().mark(a, mid, day - 9).revised(582, day - 5).mark(mid, b, day - 1)))
    }

    @Test fun `memorising again after removing does not bring back an old date`() {
        val p = Progress().tick(582, day - 50).revised(582, day - 40); val (a, b) = page(582)
        assertEquals(listOf(582 to day - 2), pages(p.unmark(a, b).mark(a, b, day - 2)))
        assertEquals(emptyList(), pages(p.unmark(a, b)))
    }

    @Test fun `dates of revision are saved, and a wrong page is refused`() {
        val p = Progress().tick(582).revised(582, day); assertEquals(p, Progress.parse(p.toJson()))
        assertFailsWith<IllegalArgumentException> { Progress.parse(p.copy(revised = mapOf(605 to day)).toJson()) }
    }
}

class BackupTest {
    private val p = Progress(begun = true).mark(0, 29, 20_000).revised(1, 20_001)
    private val b = Backup(day = 20_002, progress = p, settings = mapOf("script" to "UTHMANI", "textSize" to "140"))

    @Test fun `what is saved comes back`() = assertEquals(b, Backup.parse(b.toJson()))

    @Test fun `a date that no calendar has is refused`() { for (d in listOf(Long.MAX_VALUE, -5L)) assertFailsWith<IllegalArgumentException>("$d") { Backup.parse(b.copy(day = d).toJson()) } }

    @Test fun `other and damaged files are refused`() {
        val bad = listOf("", "hello", "{}", p.toJson(), b.toJson().dropLast(9), b.toJson().replace("daily-hafazan", "other"),
            b.toJson().replace(Regex("\"backup\":\\s*1"), "\"backup\": 2"), b.toJson().replace(Regex("\"end\":\\s*29"), "\"end\": -4"))
        for (t in bad) assertFailsWith<IllegalArgumentException>(t.take(60)) { Backup.parse(t) }
    }
}
