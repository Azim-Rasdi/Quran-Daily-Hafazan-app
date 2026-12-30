package hafazan.core

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

private val meta by lazy { QuranMeta.parse(File("../app/src/main/assets/quran/meta.json").readText()) }
private fun ayah(s: Int, a: Int) = meta.surahs[s - 1].firstAyah + a - 1

class RecitalTest {
    @Test fun `file names are surah and ayah`() {
        assertEquals("078001.mp3", fileOf(ayah(78, 1), meta)); assertEquals("002286.mp3", fileOf(ayah(2, 286), meta)); assertEquals("001001.mp3", fileOf(0, meta))
    }

    @Test fun `the basmalah comes before a surah, except al-Fatihah and at-Tawbah`() {
        assertEquals(listOf(Clip(0, ayah(78, 1), 1, 1), Clip(ayah(78, 1), ayah(78, 1), 1, 1), Clip(ayah(78, 2), ayah(78, 2), 1, 1)), clips(listOf(ayah(78, 1), ayah(78, 2)), 1, meta))
        assertEquals(1, clips(listOf(ayah(1, 1)), 1, meta).size); assertEquals(1, clips(listOf(ayah(9, 1)), 1, meta).size)
        assertEquals(1, clips(listOf(ayah(27, 30)), 1, meta).size)
    }

    @Test fun `repeating an ayah plays its basmalah once`() {
        val c = clips(listOf(ayah(112, 1)), 3, meta)
        assertEquals(listOf(0, ayah(112, 1), ayah(112, 1), ayah(112, 1)), c.map { it.file }); assertEquals(listOf(1, 1, 2, 3), c.map { it.round })
        assertTrue(c.all { it.rounds == 3 })
    }

    @Test fun `clips survive being sent to the player as text`() {
        val c = Clip(0, 5672, 2, 3, pass = 2, passes = 3); assertEquals(Qari.HUSARY to c, Clip.decode(c.encode(Qari.HUSARY)))
        for (bad in listOf("", "x", "HUSARY/0/1/1", "NOBODY/0/1/1/1", "HUSARY/9999/1/1/1", "HUSARY/-1/1/1/1", "HUSARY/../1/1/1")) assertNull(Clip.decode(bad), bad)
    }

    @Test fun `every ayah belongs to one juz download, by page`() {
        assertEquals(meta.ayahs.indices.toList(), (1..30).flatMap { ayatOfJuz(it, meta) }); assertEquals(ayah(78, 1), ayatOfJuz(30, meta).first)
    }

    @Test fun `sizes cover every qari`() {
        val sizes = AudioSizes.read(File("../app/src/main/assets/audio/sizes.bin").readBytes())
        for (q in Qari.entries) assertTrue(sizes.total(q, 0..6235) in 400_000_000L..3_000_000_000L, "$q")
        assertEquals(103362, sizes.of(Qari.ALAFASY, ayah(78, 1)))
    }

    @Test fun `a change of qari waits for the next portion, unless restarted`() {
        val begun = Journey(meta, Journey(meta, Progress()).goTo(Step.TEST)); assertEquals(Qari.ALAFASY, begun.qari)
        val changed = begun.progress.copy(plan = begun.progress.plan.copy(qari = Qari.HUSARY.name)); val j = Journey(meta, changed)
        assertEquals(Qari.ALAFASY, j.qari); assertEquals(Qari.ALAFASY, Journey(meta, j.goTo(Step.LISTEN)).qari)
        assertEquals(Qari.HUSARY, Journey(meta, j.restart()).qari); assertEquals(Step.LISTEN, Journey(meta, j.restart()).session.step)
        assertEquals(Qari.HUSARY, Journey(meta, j.next(1)).qari)
        assertEquals(Qari.HUSARY, Journey(meta, Progress(plan = Plan(qari = "HUSARY"))).qari)
        assertEquals(Qari.ALAFASY, Journey(meta, Progress(plan = Plan(qari = "gone"))).qari)
    }

    @Test fun `listening repeats each ayah the chosen number of times before the next`() {
        fun j(n: Int) = Journey(meta, Progress(plan = Plan(listen = n)))
        val all = j(3).pieces.map { it.ayah }.distinct(); val a = all[0]
        assertEquals(listOf(Clip(0, a, 1, 3), Clip(a, a, 1, 3), Clip(a, a, 2, 3), Clip(a, a, 3, 3), Clip(a + 1, a + 1, 1, 3)), j(3).clips().take(5))
        assertEquals(1 + all.size * 5, j(5).clips().size); assertEquals(clips(all.drop(3), 5, meta), j(5).run { clips().drop(start(all[3])) })
        // Without end: each ayah stands once and says so; the player stays on it.
        assertEquals(clips(all, 1, meta).map { it.copy(rounds = ENDLESS) }, j(ENDLESS).clips())
        assertEquals(clips(all, 1, meta), Journey(meta, j(ENDLESS).goTo(Step.TEST)).clips())
    }

    @Test fun `the whole portion is repeated too, whatever its size`() {
        for (size in PortionSize.entries) {
            fun j(ayah: Int, portion: Int) = Journey(meta, Progress(plan = Plan(size = size, listen = ayah, again = portion)))
            val once = j(3, 1).clips(); val c = j(3, 3).clips(); val a = once.last().ayah
            assertEquals(List(3) { once.map { it.file to it.round } }.flatten(), c.map { it.file to it.round }); assertEquals(listOf(1, 2, 3), c.map { it.pass }.distinct())
            assertEquals(once.map { it.copy(passes = ENDLESS) }, j(3, ENDLESS).clips())
            j(3, 3).run { assertEquals(Clip(a, a, 1, 3, pass = 2, passes = 3), clips()[start(a, 2)]) }
            assertEquals(1, j(3, 1).run { clips()[start(a, 2)].pass }); assertTrue(Journey(meta, j(3, 3).goTo(Step.TEST)).clips().all { it.pass == 1 && it.passes == 1 })
        }
        for ((old, new) in listOf(1 to 1, 3 to 3, 0 to 0, 7 to 1)) assertEquals(new, Progress.parse(Progress(plan = Plan(again = old)).toJson()).plan.again)
    }

    @Test fun `a range of pages is listened to in the order of the mushaf`() {
        val c = listeningClips(meta.ayatOnPage(603).first..meta.ayatOnPage(604).last, 3, meta); assertEquals(clips((meta.ayatOnPage(603).first..meta.ayatOnPage(604).last).toList(), 1, meta).map { it.file }, c.map { it.file })
        assertTrue(c.all { it.listening && it.rounds == 3 && it.round == 1 }); assertEquals(Qari.HUSARY to c[1], Clip.decode(c[1].encode(Qari.HUSARY)))
        assertEquals(582..604, pagesOfJuz(30, meta)); assertEquals(1..21, pagesOfJuz(1, meta)); assertEquals(ayatOfJuz(30, meta).last, listeningClips(ayatOfJuz(30, meta), 1, meta).last().ayah)
    }

    @Test fun `an older count becomes the nearest choice`() {
        assertEquals(listOf(1, 3, ENDLESS), ROUNDS)
        for ((old, new) in listOf(1 to 1, 2 to 3, 3 to 3, 4 to 3, 5 to 3, 20 to 3, 0 to 0)) assertEquals(new, Progress.parse(Progress(plan = Plan(listen = old)).toJson()).plan.listen)
    }

    @Test fun `progress saved before audio opens unchanged`() {
        val old = """{"version":1,"memorised":[{"first":0,"end":29,"day":20000}],"plan":{"size":"HALF","order":"FROM_30","look":5,"hide":5,"join":1},"start":null,"session":{"first":76000,"end":76050,"step":"LOOK","piece":0,"count":2},"done":null,"begun":true}"""
        val p = Progress.parse(old); assertEquals(PortionSize.HALF, p.plan.size); assertEquals(3, p.plan.listen); assertNull(p.session!!.qari)
    }
}
