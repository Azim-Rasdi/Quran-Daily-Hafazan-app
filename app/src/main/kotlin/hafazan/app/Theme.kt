package hafazan.app

import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Shapes
import androidx.compose.material3.Text
import androidx.compose.material3.Typography
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import hafazan.core.GlyphPack

// Off-white paper ruled with fine lines, graphite buttons, and violet only for what is active.
internal val Light = lightColorScheme(
    primary = Color(0xFF1F2023), onPrimary = Color.White, primaryContainer = Color(0xFFE9E3FF), onPrimaryContainer = Color(0xFF2E1F7A),
    secondary = Color(0xFF4D4D4D), secondaryContainer = Color(0xFFE9E3FF), onSecondaryContainer = Color(0xFF4B2FC4),
    tertiary = Color(0xFF6A46E8), onTertiary = Color.White,
    background = Color(0xFFFAFAF8), onBackground = Color(0xFF1C1C1E), surface = Color(0xFFFAFAF8), onSurface = Color(0xFF1C1C1E),
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color.White, surfaceContainer = Color.White, surfaceContainerHigh = Color.White, surfaceContainerHighest = Color(0xFFEDEDED),
    onSurfaceVariant = Color(0xFF4D4D4D), outline = Color(0xFF85858A), outlineVariant = Color(0xFFE3E2DF), surfaceTint = Color.White,
)
// The same on deep indigo, where graphite would vanish: the leading button is white.
internal val Dark = darkColorScheme(
    primary = Color(0xFFF4F2FF), onPrimary = Color(0xFF1E1A38), primaryContainer = Color(0xFF342B66), onPrimaryContainer = Color(0xFFE9E3FF),
    secondary = Color(0xFFC3BEDA), secondaryContainer = Color(0xFF342B66), onSecondaryContainer = Color(0xFFDAD0FF),
    tertiary = Color(0xFFB8A6FF), onTertiary = Color(0xFF1E1A38),
    background = Color(0xFF14121F), onBackground = Color(0xFFEFEDF7), surface = Color(0xFF14121F), onSurface = Color(0xFFEFEDF7),
    surfaceContainerLowest = Color(0xFF14121F), surfaceContainerLow = Color(0xFF1C1930), surfaceContainer = Color(0xFF1C1930), surfaceContainerHigh = Color(0xFF211D3A), surfaceContainerHighest = Color(0xFF312C4E),
    onSurfaceVariant = Color(0xFFBDB8D0), outline = Color(0xFF8A85A3), outlineVariant = Color(0xFF353050), surfaceTint = Color(0xFF1C1930),
)

private val Sans = FontFamily(Font(R.font.instrument_sans_regular), Font(R.font.instrument_sans_medium, FontWeight.Medium))
private fun type(size: Int, line: Int, spacing: Double, medium: Boolean = false) =
    TextStyle(fontFamily = Sans, fontWeight = if (medium) FontWeight.Medium else FontWeight.Normal, fontSize = size.sp, lineHeight = line.sp, letterSpacing = spacing.sp)
/** Large sizes are set a little tight and small ones a little wide. Nothing is heavier than medium. */
private val Type = Typography().run {
    Typography(
        displayLarge.copy(fontFamily = Sans), displayMedium.copy(fontFamily = Sans), displaySmall.copy(fontFamily = Sans), headlineLarge.copy(fontFamily = Sans), headlineMedium.copy(fontFamily = Sans),
        headlineSmall = type(28, 34, -.28, true), titleLarge = type(22, 27, -.1, true), titleMedium = type(16, 22, .1, true), titleSmall = type(14, 20, .1, true),
        bodyLarge = type(16, 25, .2), bodyMedium = type(14, 21, .2), bodySmall = type(12, 17, .24),
        labelLarge = type(14, 20, .1, true), labelMedium = type(12, 16, .24, true), labelSmall = type(11, 16, .2, true),
    )
}
private val Corners = Shapes(RoundedCornerShape(8.dp), RoundedCornerShape(8.dp), RoundedCornerShape(12.dp), RoundedCornerShape(16.dp), RoundedCornerShape(24.dp))

/** Whether the pages are dark now. The phone's own setting is only one of the choices, so ask this instead. */
val LocalDark = staticCompositionLocalOf { false }

@Composable fun Shade.dark() = when (this) { Shade.PHONE -> isSystemInDarkTheme(); Shade.LIGHT -> false; Shade.DARK -> true }

@Composable fun HafazanTheme(dark: Boolean, content: @Composable () -> Unit) = CompositionLocalProvider(LocalDark provides dark) { MaterialTheme(if (dark) Dark else Light, Corners, Type, content) }

/** The controls around the Quran are kept small, so that the page gets the room. */
val CONTROL = 42.dp
val BAR = 52.dp

@Composable fun Compact(content: @Composable () -> Unit) = CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides 40.dp, content = content)

/** The soft grey partner of the leading button. */
@Composable
fun SoftButton(onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, contentPadding: PaddingValues = ButtonDefaults.ContentPadding, content: @Composable RowScope.() -> Unit) = Button(
    onClick, modifier, enabled, contentPadding = contentPadding, content = content,
    colors = ButtonDefaults.buttonColors(MaterialTheme.colorScheme.surfaceContainerHighest, MaterialTheme.colorScheme.onSurface, disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = .5f)),
)

/** One cell of a ruled row of choices. The chosen one is violet, with a line under it. */
@Composable
fun RuledTab(text: String, chosen: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    Box(modifier.heightIn(min = 40.dp).background(if (chosen) c.surfaceContainerLow else c.background).drawBehind { if (chosen) drawRect(c.tertiary, Offset(0f, size.height - 2.dp.toPx()), Size(size.width, 2.dp.toPx())) }
        .selectable(chosen, role = Role.Tab, onClick = onClick), Alignment.Center) { Text(text, style = MaterialTheme.typography.labelLarge, color = if (chosen) c.tertiary else c.onSurfaceVariant) }
}

/** Soft upright strips of light, violet to coral, that grow towards the lower edge. Never behind the Quran. */
@Composable
fun Modifier.prism(): Modifier {
    val paper = MaterialTheme.colorScheme.background; val strength = if (LocalDark.current) .38f else .5f
    return drawBehind {
        val light = listOf(Color(0xFF8E6BFF), Color(0xFFC9A6FF), Color(0xFFE79BE0), Color(0xFFFFC9B0), Color(0xFFFFB199), Color(0xFFFF8F78)); val strips = 12; val w = size.width / strips
        drawRect(Brush.horizontalGradient(light), alpha = strength)
        repeat(strips) { i -> drawRect(Brush.horizontalGradient(listOf(Color.White.copy(alpha = .22f), Color.Transparent), i * w, (i + 1) * w), Offset(i * w, 0f), Size(w, size.height)) }
        drawRect(Brush.verticalGradient(listOf(paper, paper.copy(alpha = .75f), paper.copy(alpha = 0f))))
    }
}

/** The printed colours, lightened on a dark page so that every letter stays readable. */
fun onPage(colour: Color, dark: Boolean) = if (dark) lerp(colour, Color.White, 0.38f) else colour

/** Ayah markers take the accent, so the eye can find the end of an ayah. */
@Composable fun markerInks(): Inks { val c = MaterialTheme.colorScheme.tertiary; return remember(c) { Inks(c.toArgb(), null) } }

@Composable fun inksFor(pack: GlyphPack, script: Script): Inks {
    val ink = MaterialTheme.colorScheme.onBackground; val dark = LocalDark.current
    return remember(pack, script, ink, dark) {
        Inks(ink.toArgb(), if (script != Script.TAJWID) null else IntArray(pack.colours.size) { onPage(Color(pack.colours[it]), dark).toArgb() })
    }
}
