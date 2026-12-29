package hafazan.app

import android.content.Context
import android.util.AtomicFile
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import hafazan.core.Progress
import java.io.File
import java.time.LocalDate

fun today(): Long = LocalDate.now().toEpochDay()

/**
 * Hafazan progress, saved after every change. A second copy is refreshed once a day. A file that
 * cannot be read is kept beside them, never overwritten.
 */
class ProgressStore(val context: Context) {
    private val dir = context.filesDir
    private val main = AtomicFile(File(dir, "progress.json"))
    private val copy = AtomicFile(File(dir, "progress.yesterday.json"))

    /** A problem with the file, shown to the user until they close it. */
    var notice by mutableStateOf<String?>(null); private set
    var progress by mutableStateOf(load()); private set

    fun save(p: Progress) {
        if (p == progress) return
        progress = p
        try {
            if (LocalDate.now() != savedOn()) read(main)?.let { write(copy, it) }
            write(main, p)
        } catch (_: java.io.IOException) {
            notice = say("Your last change could not be saved. Free some space on the phone, then make a change again before closing the app.", "Perubahan terakhir anda tidak dapat disimpan. Kosongkan sedikit ruang telefon, kemudian buat perubahan sekali lagi sebelum menutup aplikasi.")
        }
    }

    /** Replaces everything with [p] from a backup. What was here is kept in its own file first; if that fails, nothing changes. */
    fun restore(p: Progress): Boolean {
        try { write(AtomicFile(File(dir, "progress.before-restore.json")), progress) } catch (_: java.io.IOException) { return false }
        save(p); return true
    }

    fun noticeSeen() { notice = null }

    private fun savedOn(): LocalDate? = main.baseFile.takeIf { it.exists() }?.let { java.time.Instant.ofEpochMilli(it.lastModified()).atZone(java.time.ZoneId.systemDefault()).toLocalDate() }

    private fun load(): Progress {
        if (!exists(main) && !exists(copy)) return Progress()
        read(main)?.let { return it }
        if (exists(main)) main.baseFile.renameTo(File(dir, "progress.unreadable-${System.currentTimeMillis()}.json"))
        val saved = read(copy)
        notice = if (saved != null) say("Your progress file could not be read, so the previous day's copy was used. Please check your last portion.", "Fail kemajuan anda tidak dapat dibaca, jadi salinan hari sebelumnya digunakan. Sila semak bahagian terakhir anda.")
            else say("Your progress file could not be read. It has been kept on the phone, and the app has started from the beginning.", "Fail kemajuan anda tidak dapat dibaca. Fail itu masih disimpan pada telefon, dan aplikasi bermula dari awal.")
        return (saved ?: Progress()).also { try { write(main, it) } catch (_: java.io.IOException) { } } // the next save reports it
    }

    private fun exists(f: AtomicFile) = f.baseFile.exists()

    companion object {
        private fun read(f: AtomicFile): Progress? = try { Progress.parse(String(f.readFully())) } catch (_: java.io.IOException) { null } catch (_: IllegalArgumentException) { null }
    }

    private fun write(f: AtomicFile, p: Progress) {
        val out = f.startWrite()
        try { out.write(p.toJson().toByteArray()); f.finishWrite(out) } catch (e: java.io.IOException) { f.failWrite(out); throw e }
        // AtomicFile only logs some failures, so make sure the change really arrived.
        if (read(f) != p) throw java.io.IOException("not saved")
    }
}
