package id.trackit.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import id.trackit.R

/**
 * Colours Material has no role for. The interface itself is ink on paper: the only bright colours on screen are the
 * banknote colours, so they always mean "how much".
 */
@Immutable
internal data class TrackitColors(
    /** The header field. Dark in both themes, so the notes on it always use [notesOnInk]. */
    val ink: Color,
    val onInk: Color,
    val onInkMuted: Color,
    /** Fine security-print lines on [ink]. */
    val inkLine: Color,
    val notes: Map<Note, Color>,
    /** Text and line work on a solid note from [notes]. */
    val onNote: Color,
    val notesOnInk: Map<Note, Color>,
    val pie: List<Color>,
)

private val darkNotes = mapOf(
    Note.Rp100K to Color(0xFFF5797D), Note.Rp50K to Color(0xFF76ACF9), Note.Rp20K to Color(0xFF53C692),
    Note.Rp10K to Color(0xFFBE94EF), Note.Rp5K to Color(0xFFE49A5C), Note.Rp2K to Color(0xFF929DAD),
    Note.Rp1K to Color(0xFFC4CD60),
)

private val lightExtras = TrackitColors(
    ink = Color(0xFF18213D), onInk = Color(0xFFF6F7FC), onInkMuted = Color(0xFFB4BDD6), inkLine = Color(0xFF3A4870),
    notes = mapOf(
        Note.Rp100K to Color(0xFFD4444F), Note.Rp50K to Color(0xFF3472C6), Note.Rp20K to Color(0xFF198259),
        Note.Rp10K to Color(0xFF8852B7), Note.Rp5K to Color(0xFFB36124), Note.Rp2K to Color(0xFF76808C),
        Note.Rp1K to Color(0xFF83920B),
    ),
    onNote = Color.White,
    notesOnInk = darkNotes,
    pie = listOf(
        Color(0xFF18213D), Color(0xFF46547F), Color(0xFF7482AE),
        Color(0xFFA3AECE), Color(0xFFC6CFE4), Color(0xFFDDE3F0),
    ),
)

private val darkExtras = TrackitColors(
    ink = Color(0xFF1C2645), onInk = Color(0xFFF1F3F8), onInkMuted = Color(0xFFAFB9D3), inkLine = Color(0xFF3B4974),
    notes = darkNotes, onNote = Color(0xFF10141F), notesOnInk = darkNotes,
    pie = listOf(
        Color(0xFFD5DDF6), Color(0xFFA5B1D6), Color(0xFF7A88B5),
        Color(0xFF56638E), Color(0xFF414D78), Color(0xFF303A5C),
    ),
)

private val lightScheme = lightColorScheme(
    primary = Color(0xFF18213D), onPrimary = Color.White,
    primaryContainer = Color(0xFFE3E7F3), onPrimaryContainer = Color(0xFF18213D),
    secondary = Color(0xFF4A5674), onSecondary = Color.White,
    secondaryContainer = Color(0xFFE3E7F3), onSecondaryContainer = Color(0xFF18213D),
    background = Color(0xFFFAFBFD), onBackground = Color(0xFF151B2B),
    surface = Color(0xFFFAFBFD), onSurface = Color(0xFF151B2B), onSurfaceVariant = Color(0xFF566074),
    surfaceContainerLow = Color(0xFFF2F4F9), surfaceContainer = Color(0xFFEEF1F7),
    surfaceContainerHigh = Color(0xFFE8ECF4), surfaceContainerHighest = Color(0xFFE1E6F0),
    outline = Color(0xFF7A849A), outlineVariant = Color(0xFFDCE1EB),
    error = Color(0xFFB3261E), onError = Color.White,
)

private val darkScheme = darkColorScheme(
    primary = Color(0xFFD5DDF6), onPrimary = Color(0xFF18213D),
    primaryContainer = Color(0xFF2B365A), onPrimaryContainer = Color(0xFFE6EBFB),
    secondary = Color(0xFFB4BDD6), onSecondary = Color(0xFF18213D),
    secondaryContainer = Color(0xFF2B365A), onSecondaryContainer = Color(0xFFE6EBFB),
    background = Color(0xFF10141F), onBackground = Color(0xFFF1F3F8),
    surface = Color(0xFF10141F), onSurface = Color(0xFFF1F3F8), onSurfaceVariant = Color(0xFFAAB3C6),
    surfaceContainerLow = Color(0xFF161B29), surfaceContainer = Color(0xFF1A2030),
    surfaceContainerHigh = Color(0xFF212839), surfaceContainerHighest = Color(0xFF293145),
    outline = Color(0xFF7E889E), outlineVariant = Color(0xFF2A3246),
    error = Color(0xFFFFB4AB), onError = Color(0xFF690005),
)

// Commissioned for the city of Jakarta. Bundled, because the app cannot download fonts.
@OptIn(ExperimentalTextApi::class)
private val jakarta = FontFamily(
    listOf(400, 500, 600, 700, 800).map { weight ->
        Font(
            R.font.plus_jakarta_sans, FontWeight(weight),
            variationSettings = FontVariation.Settings(FontVariation.weight(weight)),
        )
    },
)

private fun style(size: Int, line: Int, weight: Int, tracking: Float = 0f) = TextStyle(
    fontFamily = jakarta, fontSize = size.sp, lineHeight = line.sp, fontWeight = FontWeight(weight),
    letterSpacing = tracking.em,
)

private val typography = Typography(
    displayLarge = style(46, 52, 800, -0.035f),
    displayMedium = style(38, 44, 800, -0.03f),
    displaySmall = style(32, 38, 800, -0.025f),
    headlineLarge = style(30, 36, 800, -0.02f),
    headlineMedium = style(26, 32, 800, -0.02f),
    headlineSmall = style(22, 28, 700, -0.015f),
    titleLarge = style(20, 26, 700, -0.01f),
    titleMedium = style(16, 22, 600, -0.005f),
    titleSmall = style(14, 20, 700),
    bodyLarge = style(16, 24, 400),
    bodyMedium = style(14, 20, 400),
    bodySmall = style(13, 18, 500),
    labelLarge = style(14, 20, 600),
    labelMedium = style(12, 16, 600),
    labelSmall = style(11, 14, 600),
)

/** Digits of equal width, so amounts line up in a column and do not jitter while they change. */
internal val TextStyle.tabular: TextStyle get() = copy(fontFeatureSettings = "tnum")

private val shapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp), small = RoundedCornerShape(6.dp), medium = RoundedCornerShape(10.dp),
    large = RoundedCornerShape(14.dp), extraLarge = RoundedCornerShape(20.dp),
)

private val LocalTrackitColors = staticCompositionLocalOf { lightExtras }

internal val MaterialTheme.trackit: TrackitColors
    @Composable get() = LocalTrackitColors.current

@Composable
internal fun TrackitTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    CompositionLocalProvider(LocalTrackitColors provides if (dark) darkExtras else lightExtras) {
        MaterialTheme(if (dark) darkScheme else lightScheme, shapes = shapes, typography = typography, content = content)
    }
}
