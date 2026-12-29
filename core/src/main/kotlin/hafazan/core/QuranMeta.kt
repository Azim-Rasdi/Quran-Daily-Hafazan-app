package hafazan.core

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonPrimitive

@Serializable data class Surah(val n: Int, val ar: String, val en: String, val ayahCount: Int, val firstAyah: Int, val page: Int)
@Serializable data class Ayah(val s: Int, val a: Int, val word: Int, val page: Int)
@Serializable data class Juz(val n: Int, val page: Int, val ayah: Int)
@Serializable data class LegendEntry(val en: String, val color: String)

sealed interface Line {
    data class Heading(val surah: Int) : Line
    data class Basmalah(val surah: Int) : Line
    /** Words [first] until [end], not including [end]. */
    data class Text(val first: Int, val end: Int) : Line
}

/** Where every surah, juz, page and line begins. Ayat are numbered 0 to 6235 through the whole Quran. */
class QuranMeta private constructor(raw: Raw) {
    @Serializable
    private class Raw(
        val surahs: List<Surah>, val ayahs: List<Ayah>, val juz: List<Juz>,
        val pages: List<List<JsonArray>>, val legend: List<LegendEntry>, val wordCount: Int,
    )

    val surahs = raw.surahs
    val ayahs = raw.ayahs
    val juz = raw.juz
    val legend = raw.legend
    val wordCount = raw.wordCount
    private val pages = raw.pages.map { page -> page.map(::parseLine) }
    private val ayahWords = IntArray(ayahs.size) { ayahs[it].word }

    fun page(p: Int): List<Line> = pages[p - 1]
    fun pageOfSurah(n: Int) = surahs[n - 1].page
    fun pageOfJuz(n: Int) = juz[n - 1].page
    fun juzOfPage(p: Int) = juz.last { it.page <= p }.n

    fun ayahOfWord(word: Int): Int = ayahWords.binarySearch(word).let { if (it >= 0) it else -it - 2 }
    fun isLastWordOfAyah(word: Int) = word + 1 == wordCount || ayahWords.binarySearch(word + 1) >= 0

    /** First word of [ayah], and the word after its last. */
    fun wordsOfAyah(ayah: Int) = ayahWords[ayah] to if (ayah == ayahs.lastIndex) wordCount else ayahWords[ayah + 1]
    fun wordsOfSurah(n: Int) = surahs[n - 1].let { wordsOfAyah(it.firstAyah).first to wordsOfAyah(it.firstAyah + it.ayahCount - 1).second }
    fun wordsOfPage(p: Int) = page(p).filterIsInstance<Line.Text>().let { it.first().first to it.last().end }

    fun ayatOnPage(p: Int): IntRange {
        val text = page(p).filterIsInstance<Line.Text>()
        return ayahOfWord(text.first().first)..ayahOfWord(text.last().end - 1)
    }

    fun pageOfAyah(ayah: Int): Int = (1..PAGE_COUNT).first { ayah in ayatOnPage(it) }
    fun surahsOnPage(p: Int): List<Surah> = ayatOnPage(p).map { ayahs[it].s }.distinct().map { surahs[it - 1] }

    companion object {
        fun parse(json: String) = QuranMeta(Json.decodeFromString(Raw.serializer(), json))

        private fun parseLine(a: JsonArray): Line {
            fun at(i: Int) = a[i].jsonPrimitive.int
            return when (val kind = a[0].jsonPrimitive.content) {
                "h" -> Line.Heading(at(1))
                "b" -> Line.Basmalah(at(1))
                "t" -> Line.Text(at(1), at(2))
                else -> throw IllegalArgumentException("unknown line $kind")
            }
        }
    }
}
