package hafazan.app

import android.content.Context
import hafazan.core.AYAH_COUNT
import hafazan.core.AudioSizes
import hafazan.core.Qari
import hafazan.core.QuranMeta
import hafazan.core.ayatOfJuz
import hafazan.core.fileOf
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

class NotThere(message: String) : IOException(message)

/**
 * Downloaded recordings. They live outside Android's backup, which is small and is needed for
 * progress. A file has its final name only when all of it has arrived.
 */
class AudioFiles(private val dir: File, private val meta: QuranMeta, val sizes: AudioSizes, private val server: String = SERVER) {
    private val changes = MutableStateFlow(0)
    /** Counts up whenever a file is added or removed. */
    val version: StateFlow<Int> = changes
    private val have = HashMap<Qari, MutableSet<Int>>()
    private val ayahOfFile by lazy { HashMap<String, Int>().apply { repeat(AYAH_COUNT) { put(fileOf(it, meta), it) } } }

    private fun known(qari: Qari): MutableSet<Int> = have.getOrPut(qari) {
        // This is the first look, before any download, so a part file here is from a run that was cut short.
        File(dir, qari.folder).list().orEmpty().mapNotNullTo(HashSet()) { name -> if (name.endsWith(PART)) File(dir, "${qari.folder}/$name").delete(); ayahOfFile[name] }
    }

    fun file(qari: Qari, ayah: Int) = File(File(dir, qari.folder), fileOf(ayah, meta))
    fun url(qari: Qari, ayah: Int) = "$server/${qari.folder}/${fileOf(ayah, meta)}"
    @Synchronized fun has(qari: Qari, ayah: Int) = ayah in known(qari)

    /** What a juz needs: its own ayat and the basmalah. */
    fun wanted(juz: Int): List<Int> = ayatOfJuz(juz, meta).let { if (0 in it) it.toList() else listOf(0) + it }
    @Synchronized fun missing(qari: Qari, juz: Int): List<Int> = known(qari).let { k -> wanted(juz).filter { it !in k } }
    fun bytes(qari: Qari, ayat: List<Int>) = ayat.sumOf { sizes.of(qari, it).toLong() }
    @Synchronized fun bytesHeld(qari: Qari) = known(qari).sumOf { sizes.of(qari, it).toLong() }
    val freeSpace: Long get() { dir.mkdirs(); return dir.usableSpace }

    /** Fetches one recording. An interrupted one leaves nothing that could be taken for complete. */
    suspend fun fetch(qari: Qari, ayah: Int) {
        if (has(qari, ayah)) return
        val target = file(qari, ayah); target.parentFile!!.mkdirs()
        val part = File.createTempFile(target.name, PART, target.parentFile) // its own, as two juz may fetch one basmalah
        val http = URL(url(qari, ayah)).openConnection() as HttpURLConnection
        try {
            http.setRequestProperty("Accept-Encoding", "identity") // otherwise the length may be left out
            http.connectTimeout = 20_000; http.readTimeout = 20_000
            if (http.responseCode == 404 || http.responseCode == 410) throw NotThere("${fileOf(ayah, meta)}: ${http.responseCode}")
            if (http.responseCode != 200) throw IOException("server answered ${http.responseCode}")
            val expected = http.contentLengthLong; var got = 0L
            http.inputStream.use { from -> part.outputStream().use { to ->
                val buffer = ByteArray(32 * 1024)
                while (true) { currentCoroutineContext().ensureActive(); val n = from.read(buffer); if (n < 0) break; to.write(buffer, 0, n); got += n }
            } }
            if (expected <= 0 || got != expected) throw IOException("got $got of $expected bytes")
            if (!looksLikeMp3(part)) throw IOException("not a recording")
            if (!part.renameTo(target)) throw IOException("could not keep the file")
        } finally { http.disconnect(); part.delete() }
        synchronized(this) { known(qari) += ayah }
        changes.update { it + 1 }
    }

    /** A Wi-Fi login page also answers "200 OK". */
    private fun looksLikeMp3(f: File) = f.inputStream().use { val b = ByteArray(3); it.read(b) == 3 && (String(b, Charsets.ISO_8859_1) == "ID3" || (b[0].toInt() and 0xff == 0xff && b[1].toInt() and 0xe0 == 0xe0)) }

    /** Removes a juz, or everything of this qari. The basmalah stays while another juz needs it. */
    fun delete(qari: Qari, juz: Int?) {
        synchronized(this) {
            val gone = if (juz == null) known(qari).toList() else ayatOfJuz(juz, meta).toList()
            gone.forEach { file(qari, it).delete() }; known(qari) -= gone.toSet()
            if (known(qari) == setOf(0)) { file(qari, 0).delete(); known(qari).clear() }
        }
        changes.update { it + 1 }
    }

    companion object {
        private const val PART = ".part"
        const val SERVER = "https://everyayah.com/data"
        @Volatile private var instance: AudioFiles? = null
        fun get(context: Context) = instance ?: synchronized(this) {
            instance ?: AudioFiles(File(context.noBackupFilesDir, "audio"), QuranRepository.get(context).meta, AudioSizes.read(context.assets.open("audio/sizes.bin").use { it.readBytes() })).also { instance = it }
        }
        /** For tests. */
        internal fun use(files: AudioFiles?) { instance = files }
    }
}
