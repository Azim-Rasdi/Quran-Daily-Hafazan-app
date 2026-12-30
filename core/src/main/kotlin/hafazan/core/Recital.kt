package hafazan.core

import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Recordings on EveryAyah.com, one file for each ayah. The order is also the order in sizes.bin. */
enum class Qari(val folder: String, val label: String) {
    ALAFASY("Alafasy_128kbps", "Mishary Alafasy"),
    HUSARY("Husary_128kbps", "Mahmoud Khalil al-Husary"),
    HUSARY_MUALLIM("Husary_Muallim_128kbps", "al-Husary, teaching (Muallim)"),
    MINSHAWI("Minshawy_Murattal_128kbps", "Muhammad Siddiq al-Minshawi"),
    SUDAIS("Abdurrahmaan_As-Sudais_192kbps", "Abdurrahman as-Sudais"),
    SHURAIM("Saood_ash-Shuraym_128kbps", "Saud ash-Shuraim"),
    MUAIQLY("MaherAlMuaiqly128kbps", "Maher al-Muaiqly"),
    GHAMDI("Ghamadi_40kbps", "Saad al-Ghamdi");

    companion object { fun of(name: String?) = entries.find { it.name == name } }
}

const val AYAH_COUNT = 6236

fun fileOf(ayah: Int, meta: QuranMeta) = meta.ayahs[ayah].let { "%03d%03d.mp3".format(java.util.Locale.ROOT, it.s, it.a) }

/** One recording to play: the file of ayah [file], while [ayah] is shown. They differ for a basmalah. [pass] counts how often the whole portion is heard. */
data class Clip(val file: Int, val ayah: Int, val round: Int, val rounds: Int, val listening: Boolean = false, val pass: Int = 1, val passes: Int = 1) {
    fun encode(qari: Qari) = "${qari.name}/$file/$ayah/$round/$rounds/${if (listening) 1 else 0}/$pass/$passes"

    companion object {
        fun decode(text: String): Pair<Qari, Clip>? {
            val p = text.split('/'); val qari = Qari.of(p[0]); val n = p.drop(1).map { it.toIntOrNull() ?: return null }
            if (qari == null || n.size != 7 || n[0] !in 0 until AYAH_COUNT || n[1] !in 0 until AYAH_COUNT) return null
            return qari to Clip(n[0], n[1], n[2], n[3], n[4] == 1, n[5], n[6])
        }
    }
}

/** [ayat] in order, each [times] times. The basmalah comes once before a surah that has one of its own. */
fun clips(ayat: List<Int>, times: Int, meta: QuranMeta): List<Clip> = ayat.flatMap { ayah ->
    val at = meta.ayahs[ayah]
    val basmalah = if (at.a == 1 && at.s != 1 && at.s != 9) listOf(Clip(0, ayah, 1, times)) else emptyList()
    basmalah + (1..times).map { Clip(ayah, ayah, it, times) }
}

/** [ayat] in the order of the mushaf, each once, as round [pass] of [passes]. The player itself repeats an ayah, [rounds] times or without end, and adds the rounds that follow. */
fun listeningClips(ayat: IntRange, rounds: Int, meta: QuranMeta, passes: Int = 1, pass: Int = 1): List<Clip> =
    clips(ayat.toList(), 1, meta).map { it.copy(rounds = rounds, listening = true, pass = pass, passes = passes) }

fun pagesOfJuz(juz: Int, meta: QuranMeta): IntRange = meta.pageOfJuz(juz)..if (juz == 30) PAGE_COUNT else meta.pageOfJuz(juz + 1) - 1

/** A juz as its pages are listed in the printed index, the same way hafazan counts it. */
fun ayatOfJuz(juz: Int, meta: QuranMeta): IntRange {
    val pages = (1..PAGE_COUNT).filter { meta.juzOfPage(it) == juz }
    return meta.ayatOnPage(pages.first()).first..meta.ayatOnPage(pages.last()).last
}

/** Size in bytes of every recording, measured when the app was built. Used to tell sizes beforehand. */
class AudioSizes private constructor(private val sizes: IntArray) {
    fun of(qari: Qari, ayah: Int) = sizes[qari.ordinal * AYAH_COUNT + ayah]
    fun total(qari: Qari, ayat: IntRange) = ayat.sumOf { of(qari, it).toLong() }

    companion object {
        fun read(bytes: ByteArray): AudioSizes {
            require(bytes.size == Qari.entries.size * AYAH_COUNT * 4) { "wrong size list" }
            return AudioSizes(IntArray(bytes.size / 4).also { ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asIntBuffer().get(it) })
        }
    }
}
