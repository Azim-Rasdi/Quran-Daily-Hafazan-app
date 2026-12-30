package hafazan.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PassageTest {
    private val names = listOf("PAGE 582 585", "AYAH 0 6235", "SURAH 67 67", "JUZ 30 30")
    @Test fun `a passage is written and read again, and nonsense is refused`() {
        for (t in names) assertEquals(t, Passage.parse(t).toString())
        for (t in listOf("", "PAGE 0 3", "PAGE 5 4", "PAGE 604 605", "AYAH -1 3", "AYAH 3 6236", "SURAH 1 115", "SURAH 0 1", "JUZ 1 31", "HIZB 1 2", "PAGE 1", "PAGE x 2", "1 2 3")) assertNull(Passage.parse(t), t)
    }

    @Test fun `each way gives its ayat, also from one surah into another`() {
        val meta = QuranMeta.parse(java.io.File("../app/src/main/assets/quran/meta.json").readText())
        val mulk = meta.surahs[66]; assertEquals(mulk.firstAyah..mulk.firstAyah + 29, Passage(By.SURAH, 67, 67).ayat(meta))
        assertEquals(meta.ayahAt(93, 1)!!..6235, Passage(By.SURAH, 93, 114).ayat(meta))
        assertEquals(261, meta.ayahAt(2, 255)); assertNull(meta.ayahAt(2, 287)); assertNull(meta.ayahAt(2, 0)); assertNull(meta.ayahAt(2, null)); assertNull(meta.ayahAt(115, 1))
        val cross = Passage(By.AYAH, meta.ayahAt(112, 4)!!, meta.ayahAt(113, 2)!!)
        // The basmalah is heard before the surah that begins inside, and every clip knows the counts.
        val c = listeningClips(cross.ayat(meta), 3, meta, 5, 2); assertEquals(listOf(cross.from, 0, cross.from + 1, cross.to), c.map { it.file })
        assertEquals(Clip(cross.from, cross.from, 1, 3, true, 2, 5), c.first())
        assertEquals(meta.ayatOnPage(582).first..meta.ayatOnPage(585).last, Passage(By.PAGE, 582, 585).ayat(meta)); assertEquals(ayatOfJuz(30, meta), Passage(By.JUZ, 30, 30).ayat(meta))
    }
}
