package hafazan.app

import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import hafazan.core.Release
import hafazan.core.isNewer
import hafazan.core.releaseOf
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val REPOSITORY = "Azim-Rasdi/Quran-Daily-Hafazan-app"

/** GitHub's answer about the latest release. Nothing about the user or the phone is sent. Replaced in tests. */
internal var askForLatest: () -> String = {
    val http = URL("https://api.github.com/repos/$REPOSITORY/releases/latest").openConnection() as HttpURLConnection
    try {
        http.connectTimeout = 15_000; http.readTimeout = 15_000
        http.setRequestProperty("User-Agent", "daily-hafazan"); http.setRequestProperty("Accept", "application/vnd.github+json")
        when (http.responseCode) { 200 -> http.inputStream.bufferedReader().use { it.readText() }; 404 -> throw NotThere("releases"); else -> throw IOException("server answered ${http.responseCode}") }
    } finally { http.disconnect() }
}

enum class Check { NOT_YET, NOW, LATEST, NO_ANSWER, NOT_PUBLIC }

/** Knows this version of the app and whether a newer one is published. */
class Updates(context: Context) {
    private val prefs = context.getSharedPreferences("updates", Context.MODE_PRIVATE)
    val version: String = context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty()
    var state by mutableStateOf(Check.NOT_YET); private set
    /** Remembered, so that it is still told without internet, until it is installed. */
    var newer by mutableStateOf(prefs.getString("version", null)?.let { v -> prefs.getString("link", null)?.let { Release(v, it) } }?.takeIf { isNewer(it.version, version) }); private set

    /** Once a day, and silent when there is no answer. */
    suspend fun checkDaily() { if (prefs.getLong("day", 0) != today()) ask() }

    suspend fun check() { if (state != Check.NOW) { state = Check.NOW; state = ask() } }

    private suspend fun ask(): Check {
        val answer = try { withContext(Dispatchers.IO) { askForLatest() } } catch (_: NotThere) { return Check.NOT_PUBLIC } catch (_: IOException) { return Check.NO_ANSWER }
        newer = releaseOf(answer, REPOSITORY)?.takeIf { isNewer(it.version, version) }
        prefs.edit { putLong("day", today()); putString("version", newer?.version); putString("link", newer?.link) }
        return Check.LATEST
    }
}

val LocalUpdates = staticCompositionLocalOf<Updates> { error("no updates") }

/** The version of the app, a check for a newer one, and its download. */
@Composable
fun VersionPart() {
    val updates = LocalUpdates.current; val scope = rememberCoroutineScope(); val browser = LocalUriHandler.current; val newer = updates.newer
    Label(say("Version", "Versi"))
    Column(Modifier.padding(horizontal = 24.dp, vertical = 4.dp)) {
        Text("Daily Hafazan ${updates.version}", Modifier.testTag("version"), style = MaterialTheme.typography.bodyLarge)
        val told = when {
            newer != null -> say("Version ${newer.version} is ready. Your progress is kept when you install it.", "Versi ${newer.version} sudah sedia. Kemajuan anda dikekalkan apabila anda memasangnya.")
            updates.state == Check.NOW -> say("Checking…", "Sedang menyemak…")
            updates.state == Check.LATEST -> say("This is the latest version.", "Ini versi terkini.")
            updates.state == Check.NO_ANSWER -> say("Could not check. Try again when there is internet.", "Tidak dapat menyemak. Cuba lagi apabila ada internet.")
            updates.state == Check.NOT_PUBLIC -> say("Could not check. The page with new versions is not open to the public.", "Tidak dapat menyemak. Halaman versi baharu belum dibuka kepada umum.")
            else -> null
        }
        told?.let { Text(it, Modifier.testTag("update-state"), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        // Opens the browser, which downloads the APK and offers to install it.
        if (newer != null) Button({ runCatching { browser.openUri(newer.link) } }, Modifier.fillMaxWidth().padding(top = 8.dp).testTag("update")) { Text(say("Download version ${newer.version}", "Muat turun versi ${newer.version}")) }
    }
    if (newer == null) TextButton({ scope.launch { updates.check() } }, Modifier.padding(start = 12.dp).testTag("check"), enabled = updates.state != Check.NOW) { Text(say("Check for a new version", "Semak versi baharu")) }
}
