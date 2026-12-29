package hafazan.app

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.core.content.res.ResourcesCompat
import android.graphics.Paint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ThemeTest {
    private fun contrast(a: Color, b: Color) = listOf(a.luminance(), b.luminance()).sorted().let { (d, l) -> (l + .05f) / (d + .05f) }

    @Test fun `all text stands out from what is behind it`() {
        fun pairs(c: ColorScheme) = listOf(
            c.onPrimary to c.primary, c.onSurface to c.surfaceContainerHighest, c.onSecondaryContainer to c.secondaryContainer, c.onBackground to c.primaryContainer,
        ) + listOf(c.background, c.surfaceContainerLow, c.surfaceContainerHigh).flatMap { behind -> listOf(c.onSurface, c.onSurfaceVariant, c.primary, c.tertiary, c.error).map { it to behind } }
        for ((name, scheme) in listOf("light" to Light, "dark" to Dark)) pairs(scheme).forEachIndexed { i, (a, b) -> assertTrue("$name $i: ${contrast(a, b)}", contrast(a, b) >= 4.5f) }
    }

    @Test fun `the lettering has every letter of the surah names`() {
        val app = RuntimeEnvironment.getApplication(); val names = QuranRepository.get(app).meta.surahs.joinToString("") { it.en }.toSet() - ' '
        for (font in listOf(R.font.instrument_sans_regular, R.font.instrument_sans_medium)) {
            val bytes = app.resources.openRawResource(font).readBytes(); val covered = letters(bytes)
            assertEquals(emptyList<Char>(), names.filter { it.code !in covered })
            assertTrue(Paint().apply { typeface = ResourcesCompat.getFont(app, font) }.measureText("Al-Fātiḥah") > 0)
        }
    }

    /** The characters a font file covers, from its format 4 table. */
    private fun letters(font: ByteArray): Set<Int> {
        val b = java.nio.ByteBuffer.wrap(font); fun u(at: Int) = b.getShort(at).toInt() and 0xFFFF
        val cmap = (0 until u(4)).map { 12 + it * 16 }.first { String(font, it, 4) == "cmap" }.let { b.getInt(it + 8) }
        val t = (0 until u(cmap + 2)).map { cmap + b.getInt(cmap + 4 + it * 8 + 4) }.first { u(it) == 4 }; val n = u(t + 6) / 2
        return (0 until n).flatMap { i -> (u(t + 16 + n * 2 + i * 2)..u(t + 14 + i * 2)) }.toSet()
    }
}
