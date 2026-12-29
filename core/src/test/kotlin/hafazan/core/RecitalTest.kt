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
        val c = Clip(0, 5672, 2, 3); assertEquals(Qari.HUSARY to c, Clip.decode(c.encode(Qari.HUSARY)))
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
        val begun = Journey(meta, Progress()).let { Journey(meta, it.recited()) }; assertEquals(Qari.ALAFASY, begun.qari)
        val changed = begun.progress.copy(plan = begun.progress.plan.copy(qari = Qari.HUSARY.name)); val j = Journey(meta, changed)
        assertEquals(Qari.ALAFASY, j.qari); assertEquals(Qari.ALAFASY, Journey(meta, j.recited()).qari)
        assertEquals(Qari.HUSARY, Journey(meta, j.restart()).qari); assertEquals(Step.LISTEN, Journey(meta, j.restart()).session.step)
        assertEquals(Qari.HUSARY, Journey(meta, j.memorise(1)).qari)
        assertEquals(Qari.HUSARY, Journey(meta, Progress(plan = Plan(qari = "HUSARY"))).qari)
        assertEquals(Qari.ALAFASY, Journey(meta, Progress(plan = Plan(qari = "gone"))).qari)
    }

    @Test fun `each step plays what it is about`() {
        var j = Journey(meta, Progress()); val all = j.pieces.map { it.ayah }.distinct()
        assertEquals(clips(all, 1, meta), j.clips()); j = Journey(meta, j.recited()); assertEquals(clips(all.take(1), 3, meta), j.clips())
        j = Journey(meta, j.skip()); assertEquals(clips(all.take(1), 1, meta), j.clips())
        j = Journey(meta, j.goTo(Step.JOIN)); assertEquals(clips(all.take(2), 1, meta), j.clips())
        j = Journey(meta, j.goTo(Step.TEST)); assertEquals(clips(all, 1, meta), j.clips())
    }

    @Test fun `progress saved before audio opens unchanged`() {
        val old = """{"version":1,"memorised":[{"first":0,"end":29,"day":20000}],"plan":{"size":"HALF","order":"FROM_30","look":5,"hide":5,"join":1},"start":null,"session":{"first":76000,"end":76050,"step":"LOOK","piece":0,"count":2},"done":null,"begun":true}"""
        val p = Progress.parse(old); assertEquals(PortionSize.HALF, p.plan.size); assertEquals(3, p.plan.listen); assertEquals(2, p.session!!.count); assertNull(p.session!!.qari)
    }
}
