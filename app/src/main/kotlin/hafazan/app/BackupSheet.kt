package hafazan.app

import android.content.ActivityNotFoundException
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import hafazan.core.Backup
import hafazan.core.PAGE_COUNT
import hafazan.core.Progress
import hafazan.core.QuranMeta
import java.io.IOException
import java.time.LocalDate

private const val LARGEST = 5_000_000

@Composable
fun BackupSheet(meta: QuranMeta, settings: Settings, store: ProgressStore, reciter: Reciter, onClose: () -> Unit) = Panel(say("Backup and restore", "Sandaran dan pemulihan"), onClose) {
    val context = LocalContext.current
    var said by remember { mutableStateOf<String?>(null) }; var found by remember { mutableStateOf<Backup?>(null) }
    fun save(to: Uri) {
        val text = Backup(day = today(), progress = store.progress, settings = settings.export()).toJson()
        said = try {
            (context.contentResolver.openOutputStream(to, "wt") ?: throw IOException()).use { it.write(text.toByteArray()) }
            if (context.contentResolver.openInputStream(to)?.use { String(it.readBytes()) } != text) throw IOException()
            say("Backup saved. Keep a copy outside this phone.", "Sandaran disimpan. Simpan satu salinan di luar telefon ini.")
        } catch (_: IOException) { say("The backup could not be saved. Try another folder.", "Sandaran tidak dapat disimpan. Cuba folder lain.") } catch (_: SecurityException) { say("The backup could not be saved. Try another folder.", "Sandaran tidak dapat disimpan. Cuba folder lain.") }
    }
    fun open(from: Uri) {
        said = null
        found = try {
            val bytes = context.contentResolver.openInputStream(from)?.use { s -> val b = ByteArray(LARGEST); var n = 0; while (n < LARGEST) { val k = s.read(b, n, LARGEST - n); if (k < 0) break; n += k }; b.copyOf(n) } ?: throw IOException()
            Backup.parse(String(bytes))
        } catch (_: IOException) { null } catch (_: SecurityException) { null } catch (_: IllegalArgumentException) { null }
        if (found == null) said = say("This is not a complete Daily Hafazan backup. Nothing was changed.", "Ini bukan fail sandaran Daily Hafazan yang lengkap. Tiada apa-apa diubah.")
    }
    val create = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { it?.let(::save) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { it?.let(::open) }
    fun start(action: () -> Unit) = try { action() } catch (_: ActivityNotFoundException) { said = say("This phone has no app for choosing files.", "Telefon ini tiada aplikasi untuk memilih fail.") }

    Column(Modifier.padding(horizontal = 24.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(say("The file holds your memorised ayat, revision dates and settings. Recordings are not in it; download them again on a new phone.", "Fail ini menyimpan ayat yang anda hafal, tarikh murajaah dan tetapan. Rakaman bacaan tidak disertakan; muat turun semula pada telefon baharu."), style = MaterialTheme.typography.bodyMedium)
        Button({ start { create.launch("daily-hafazan-${LocalDate.now()}.json") } }, Modifier.fillMaxWidth().testTag("backup")) { Text(say("Save a backup", "Simpan sandaran")) }
        OutlinedButton({ start { pick.launch(arrayOf("*/*")) } }, Modifier.fillMaxWidth().testTag("restore")) { Text(say("Restore from a backup", "Pulihkan daripada sandaran")) }
        said?.let { Text(it, Modifier.testTag("said"), style = MaterialTheme.typography.bodyLarge) }
    }
    found?.let { b ->
        fun pages(p: Progress) = (1..PAGE_COUNT).count { n -> meta.wordsOfPage(n).let { (x, y) -> p.hasAny(x, y) } }.let { if (it == 1) say("1 page", "1 halaman") else say("$it pages", "$it halaman") }
        AlertDialog({ found = null }, {
            TextButton({
                reciter.stop(); found = null
                said = if (!store.restore(b.progress)) say("There is not enough space to restore safely. Nothing was changed.", "Ruang tidak cukup untuk pemulihan yang selamat. Tiada apa-apa diubah.")
                else { settings.import(b.settings); say("Restored.", "Sudah dipulihkan.") }
            }, Modifier.testTag("replace")) { Text(say("Replace", "Gantikan")) }
        }, dismissButton = { TextButton({ found = null }) { Text(say("Cancel", "Batal")) } }, title = { Text(say("Replace what is on this phone?", "Gantikan data pada telefon ini?")) },
            text = { Text(say("The backup is from ${dateOf(b.day)}, with memorised ayat on ${pages(b.progress)}.\n\nThis phone has memorised ayat on ${pages(store.progress)}. That and your settings will be replaced.", "Sandaran ini bertarikh ${dateOf(b.day)}, dengan ayat yang dihafal pada ${pages(b.progress)}.\n\nTelefon ini mempunyai ayat yang dihafal pada ${pages(store.progress)}. Data itu dan tetapan anda akan digantikan.")) })
    }
}
