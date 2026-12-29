package hafazan.app

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import hafazan.core.PAGE_COUNT

enum class Script(val label: String) { TAJWID("Uthmani with colour tajwid"), UTHMANI("Uthmani"), INDOPAK("IndoPak") }
enum class Translation(val label: String) { MALAY("Malay"), ENGLISH("English"), BOTH("Malay and English"), HIDDEN("Hidden") }

val TEXT_SIZES = 80..200 step 20

/** Display choices and the last page, kept on the phone. */
class Settings(context: Context) {
    private val prefs = context.getSharedPreferences("display", Context.MODE_PRIVATE)

    var page by mutableStateOf(prefs.getInt("page", 1).coerceIn(1, PAGE_COUNT)); private set
    var script by mutableStateOf(read("script", Script.TAJWID)); private set
    var translation by mutableStateOf(read("translation", Translation.MALAY)); private set
    /** Size of the Quran text in ayah view, in percent. */
    var textSize by mutableIntStateOf(prefs.getInt("textSize", 100).coerceIn(TEXT_SIZES.first, TEXT_SIZES.last)); private set
    var mobileDownloads by mutableStateOf(prefs.getBoolean("mobileDownloads", false)); private set
    private var wantsPage by mutableStateOf(prefs.getBoolean("pageView", true))

    /** IndoPak mushafs break their lines elsewhere, so that script has no page view. */
    val pageView get() = wantsPage && script != Script.INDOPAK

    fun showPage(p: Int) { page = p; prefs.edit { putInt("page", p) } }
    fun use(s: Script) { script = s; prefs.edit { putString("script", s.name) } }
    fun use(t: Translation) { translation = t; prefs.edit { putString("translation", t.name) } }
    fun useTextSize(percent: Int) { textSize = percent.coerceIn(TEXT_SIZES.first, TEXT_SIZES.last); prefs.edit { putInt("textSize", textSize) } }
    fun allowMobileDownloads(on: Boolean) { mobileDownloads = on; prefs.edit { putBoolean("mobileDownloads", on) } }
    fun usePageView(on: Boolean) { wantsPage = on; prefs.edit { putBoolean("pageView", on) } }

    private inline fun <reified T : Enum<T>> read(key: String, default: T): T =
        enumValues<T>().find { it.name == prefs.getString(key, null) } ?: default
}
