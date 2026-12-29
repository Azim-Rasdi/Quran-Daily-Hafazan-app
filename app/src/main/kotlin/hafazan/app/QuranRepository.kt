package hafazan.app

import android.content.Context
import hafazan.core.GlyphPack
import hafazan.core.QuranMeta
import org.json.JSONArray

/** The Quran data bundled with the app. Everything is read from the APK; nothing from a network. */
class QuranRepository(context: Context) {
    private val assets = context.applicationContext.assets
    private fun bytes(name: String) = assets.open("quran/$name").use { it.readBytes() }
    private fun lines(name: String) = JSONArray(String(bytes(name))).let { a -> List(a.length(), a::getString) }

    val meta = QuranMeta.parse(String(bytes("meta.json")))
    val uthmani = GlyphPainter(GlyphPack.read(bytes("uthmani.bin")))
    val indopak by lazy { GlyphPainter(GlyphPack.read(bytes("indopak.bin"))) }
    val text by lazy { lines("text.json") }
    val malay by lazy { lines("ms.json") }
    val english by lazy { lines("en.json") }

    fun painter(script: Script) = if (script == Script.INDOPAK) indopak else uthmani

    fun reference(ayah: Int) = meta.ayahs[ayah].let { "${meta.surahs[it.s - 1].en} ${it.s}:${it.a}" }

    companion object {
        @Volatile private var instance: QuranRepository? = null
        fun get(context: Context) = instance ?: synchronized(this) { instance ?: QuranRepository(context).also { instance = it } }
    }
}
