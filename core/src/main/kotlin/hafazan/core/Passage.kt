package hafazan.core

/** The ways to say what is listened to in the mushaf. */
enum class By(val count: Int, val lowest: Int = 1) { PAGE(PAGE_COUNT), AYAH(AYAH_COUNT, 0), SURAH(114), JUZ(30) }

/** What is listened to, [from] and [to] included: pages, surahs or juz by their number, ayat counted through the whole Quran, so they may lie in different surahs. */
data class Passage(val by: By, val from: Int, val to: Int) {
    val valid get() = from >= by.lowest && from <= to && to < by.lowest + by.count

    fun ayat(meta: QuranMeta): IntRange = when (by) {
        By.PAGE -> meta.ayatOnPage(from).first..meta.ayatOnPage(to).last
        By.AYAH -> from..to
        By.SURAH -> meta.surahs[from - 1].firstAyah..meta.surahs[to - 1].run { firstAyah + ayahCount - 1 }
        By.JUZ -> ayatOfJuz(from, meta).first..ayatOfJuz(to, meta).last
    }

    override fun toString() = "$by $from $to"

    companion object {
        /** Null when there is no such place in the Quran. */
        fun parse(text: String): Passage? {
            val p = text.split(' '); if (p.size != 3) return null
            return Passage(By.entries.find { it.name == p[0] } ?: return null, p[1].toIntOrNull() ?: return null, p[2].toIntOrNull() ?: return null).takeIf { it.valid }
        }
    }
}

/** Ayah [a] of surah [s] counted through the whole Quran, or null if that surah has no such ayah. */
fun QuranMeta.ayahAt(s: Int, a: Int?): Int? = surahs.getOrNull(s - 1)?.takeIf { a != null && a in 1..it.ayahCount }?.let { it.firstAyah + a!! - 1 }
