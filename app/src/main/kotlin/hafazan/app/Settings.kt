package hafazan.app

import hafazan.core.Passage
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import hafazan.core.PAGE_COUNT

enum class Script { TAJWID, UTHMANI, INDOPAK;
    val label get() = when (this) { TAJWID -> say("Uthmani with colour tajwid", "Uthmani dengan tajwid berwarna"); UTHMANI -> "Uthmani"; INDOPAK -> "IndoPak" }
}
enum class Translation { MALAY, ENGLISH, BOTH, HIDDEN;
    val label get() = when (this) { MALAY -> say("Malay", "Bahasa Melayu"); ENGLISH -> say("English", "Bahasa Inggeris"); BOTH -> say("Malay and English", "Melayu dan Inggeris"); HIDDEN -> say("Hidden", "Sembunyikan") }
}

/** Light or dark pages, whatever the phone does or as the phone does. */
enum class Shade { PHONE, LIGHT, DARK;
    val label get() = when (this) { PHONE -> say("Follow the phone", "Ikut tetapan telefon"); LIGHT -> say("Light", "Cerah"); DARK -> say("Dark", "Gelap") }
}

val TEXT_SIZES = 80..200 step 20

val SPEEDS = listOf(75, 100, 125, 150)
private const val PHONE = "PHONE"
val LISTEN_TIMES = listOf(1, 3, 5, hafazan.core.ENDLESS)

/** Display choices and the last page, kept on the phone. */
class Settings(context: Context) {
    private val prefs = context.getSharedPreferences("display", Context.MODE_PRIVATE)

    private val phone = phoneLanguage(context)
    /** The language the user chose for the controls, or null to follow the phone. */
    var chosenLanguage by mutableStateOf(prefs.getString("language", null)?.let { l -> Language.entries.find { it.name == l } }); private set
    init { language = chosenLanguage ?: phone }
    fun use(l: Language?) { chosenLanguage = l; language = l ?: phone; prefs.edit { putString("language", l?.name ?: PHONE) } }

    var page by mutableStateOf(prefs.getInt("page", 1).coerceIn(1, PAGE_COUNT)); private set
    var script by mutableStateOf(read("script", Script.TAJWID)); private set
    var translation by mutableStateOf(read("translation", Translation.MALAY)); private set
    var shade by mutableStateOf(read("shade", Shade.PHONE)); private set
    fun use(l: Shade) { shade = l; prefs.edit { putString("shade", l.name) } }
    /** Size of the Quran text in ayah view, in percent. */
    var textSize by mutableIntStateOf(prefs.getInt("textSize", 100).coerceIn(TEXT_SIZES.first, TEXT_SIZES.last)); private set
    var mobileDownloads by mutableStateOf(prefs.getBoolean("mobileDownloads", false)); private set
    private var wantsPage by mutableStateOf(prefs.getBoolean("pageView", true))

    /** IndoPak mushafs break their lines elsewhere, so that script has no page view. */
    val pageView get() = wantsPage && script != Script.INDOPAK

    /** What is played in the mushaf, or null for the page that is open. How often each ayah and how often all of it, each one of [LISTEN_TIMES]. */
    var listen by mutableStateOf<Passage?>(null); private set
    var listenTimes by mutableIntStateOf(1); private set
    var listenAgain by mutableIntStateOf(1); private set
    init { prefs.getString("listen", null)?.let(::readListen) }
    private fun readListen(text: String) {
        // Until version 1.1: two pages and the repeat of an ayah.
        val old = text.split(' ').map { it.toIntOrNull() }; val p = if (old.size == 3 && null !in old) listOf("PAGE ${old[0]} ${old[1]}", "${old[2]}", "1") else text.split('/')
        val times = p.getOrNull(1)?.toIntOrNull(); val again = p.getOrNull(2)?.toIntOrNull()
        if (times !in LISTEN_TIMES || again !in LISTEN_TIMES) return
        listen = Passage.parse(p[0]); listenTimes = times!!; listenAgain = again!!
    }
    fun listen(what: Passage?, times: Int = listenTimes, again: Int = listenAgain) { listen = what; listenTimes = times; listenAgain = again; prefs.edit { putString("listen", listenText()) } }
    private fun listenText() = "${listen ?: ""}/$listenTimes/$listenAgain"

    /** How fast the qari recites, in percent, one of [SPEEDS]. */
    var speed by mutableIntStateOf(prefs.getInt("speed", 100).takeIf { it in SPEEDS } ?: 100); private set
    fun useSpeed(s: Int) { speed = s; prefs.edit { putInt("speed", s) } }

    /** Everything here as text, for a backup. */
    fun export(): Map<String, String> = mapOf(
        "script" to script.name, "translation" to translation.name, "textSize" to "$textSize", "pageView" to "$wantsPage",
        "mobileDownloads" to "$mobileDownloads", "page" to "$page", "listen" to listenText(), "speed" to "$speed", "meanings" to "$wantsMeanings", "language" to (chosenLanguage?.name ?: PHONE), "shade" to shade.name)

    /** Takes over what is valid and leaves the rest as it is. */
    fun import(from: Map<String, String>) {
        from["language"]?.let { l -> if (l == PHONE) use(null as Language?) else Language.entries.find { it.name == l }?.let(::use) }
        Shade.entries.find { it.name == from["shade"] }?.let(::use)
        Script.entries.find { it.name == from["script"] }?.let(::use)
        Translation.entries.find { it.name == from["translation"] }?.let(::use)
        from["meanings"]?.toBooleanStrictOrNull()?.let(::showMeanings)
        from["textSize"]?.toIntOrNull()?.takeIf { it in TEXT_SIZES }?.let(::useTextSize)
        from["pageView"]?.toBooleanStrictOrNull()?.let(::usePageView)
        from["mobileDownloads"]?.toBooleanStrictOrNull()?.let(::allowMobileDownloads)
        from["page"]?.toIntOrNull()?.takeIf { it in 1..PAGE_COUNT }?.let(::showPage)
        from["listen"]?.let(::readListen); listen(listen)
        from["speed"]?.toIntOrNull()?.takeIf { it in SPEEDS }?.let(::useSpeed)
    }

    fun showPage(p: Int) { page = p; prefs.edit { putInt("page", p) } }
    fun use(s: Script) { script = s; prefs.edit { putString("script", s.name) } }
    fun use(t: Translation) { if (t != Translation.HIDDEN) showMeanings(true); translation = t; prefs.edit { putString("translation", t.name) } }

    private var wantsMeanings by mutableStateOf(prefs.getBoolean("meanings", true))
    /** Whether ayah view has the translation under each ayah. A tapped ayah tells its meaning either way. */
    val meanings get() = wantsMeanings && translation != Translation.HIDDEN
    fun showMeanings(on: Boolean) { wantsMeanings = on; prefs.edit { putBoolean("meanings", on) } }
    fun switchMeanings() = if (meanings) showMeanings(false) else if (translation == Translation.HIDDEN) use(Translation.MALAY) else showMeanings(true)
    fun useTextSize(percent: Int) { textSize = percent.coerceIn(TEXT_SIZES.first, TEXT_SIZES.last); prefs.edit { putInt("textSize", textSize) } }
    fun allowMobileDownloads(on: Boolean) { mobileDownloads = on; prefs.edit { putBoolean("mobileDownloads", on) } }
    fun usePageView(on: Boolean) { wantsPage = on; prefs.edit { putBoolean("pageView", on) } }

    private inline fun <reified T : Enum<T>> read(key: String, default: T): T =
        enumValues<T>().find { it.name == prefs.getString(key, null) } ?: default
}
