package hafazan.app

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import hafazan.core.GlyphPack

private val Light = lightColorScheme(
    primary = Color(0xFF17514F), onPrimary = Color.White, primaryContainer = Color(0xFFD8E8E3), onPrimaryContainer = Color(0xFF0C3533),
    secondaryContainer = Color(0xFFD8E8E3), onSecondaryContainer = Color(0xFF0C3533),
    background = Color(0xFFFFFDF7), onBackground = Color(0xFF1C1B18), surface = Color(0xFFFFFDF7), onSurface = Color(0xFF1C1B18),
    surfaceContainerLow = Color(0xFFFBF8EF), surfaceContainerHigh = Color(0xFFF3EFE4), surfaceContainer = Color(0xFFF7F4EA),
    onSurfaceVariant = Color(0xFF56534A), outline = Color(0xFF8A867A), outlineVariant = Color(0xFFD9D4C5),
)
private val Dark = darkColorScheme(
    primary = Color(0xFF93CFC7), onPrimary = Color(0xFF05302E), primaryContainer = Color(0xFF1D4442), onPrimaryContainer = Color(0xFFCBE9E3),
    secondaryContainer = Color(0xFF1D4442), onSecondaryContainer = Color(0xFFCBE9E3),
    background = Color(0xFF11171A), onBackground = Color(0xFFEDE8DC), surface = Color(0xFF11171A), onSurface = Color(0xFFEDE8DC),
    surfaceContainerLow = Color(0xFF172024), surfaceContainerHigh = Color(0xFF212C31), surfaceContainer = Color(0xFF1B2529),
    onSurfaceVariant = Color(0xFFB9B5A9), outline = Color(0xFF87857C), outlineVariant = Color(0xFF38434A),
)

@Composable fun HafazanTheme(content: @Composable () -> Unit) =
    MaterialTheme(if (isSystemInDarkTheme()) Dark else Light, content = content)

/** The printed colours, lightened on a dark page so that every letter stays readable. */
fun onPage(colour: Color, dark: Boolean) = if (dark) lerp(colour, Color.White, 0.38f) else colour

/** Ayah markers take the theme's accent, so the eye can find the end of an ayah. */
@Composable fun markerInks(): Inks { val c = MaterialTheme.colorScheme.primary; return remember(c) { Inks(c.toArgb(), null) } }

@Composable fun inksFor(pack: GlyphPack, script: Script): Inks {
    val ink = MaterialTheme.colorScheme.onBackground; val dark = isSystemInDarkTheme()
    return remember(pack, script, ink, dark) {
        Inks(ink.toArgb(), if (script != Script.TAJWID) null else IntArray(pack.colours.size) { onPage(Color(pack.colours[it]), dark).toArgb() })
    }
}
