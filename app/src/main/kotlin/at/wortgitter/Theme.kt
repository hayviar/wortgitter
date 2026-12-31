package at.wortgitter

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import at.wortgitter.core.Topic

/** The look follows Vienna's enamel street signs: deep blue, white lettering, a thin white frame. */
val Enamel = Color(0xFF17408B)
val EnamelDark = Color(0xFF12306B)
val SignalYellow = Color(0xFFFFC83D)
val Ink = Color(0xFF14203A)

/** der = blue, die = red, das = green; all dark enough for white text. */
val ArticleColors = mapOf("der" to Enamel, "die" to Color(0xFFB3282D), "das" to Color(0xFF1E6B45))
val NoArticle = Color(0xFF47536B)
fun signColor(article: String?) = article?.let(ArticleColors::get) ?: NoArticle

/** A colour that fits each topic. All are dark enough for white text. */
fun topicColor(t: Topic) = when (t) {
    Topic.MIXED -> Enamel
    Topic.NEWS -> Color(0xFFA32A35)      // the red of a news headline
    Topic.LAW -> Color(0xFF1F3C88)       // police blue
    Topic.EVERYDAY -> Color(0xFF8A4B2A)  // wood and bread
    Topic.WORK -> Color(0xFF0B6E58)      // banknote green
    Topic.TRAVEL -> Color(0xFF0B6FA4)    // sky
    Topic.HEALTH -> Color(0xFFBE2560)
    Topic.NATURE -> Color(0xFF46750F)    // meadow
    Topic.TECH -> Color(0xFF46536F)      // steel
    Topic.SPORT -> Color(0xFFBF430C)     // running track
    Topic.CULTURE -> Color(0xFF7B3FA0)   // theatre
}

private val Light = lightColorScheme(
    primary = Enamel, onPrimary = Color.White, primaryContainer = Enamel, onPrimaryContainer = Color.White,
    secondaryContainer = Color(0xFFD5E0F7), onSecondaryContainer = Ink, tertiary = SignalYellow, onTertiary = Ink,
    background = Color(0xFFEDF1F7), onBackground = Ink, surface = Color(0xFFEDF1F7), onSurface = Ink, onSurfaceVariant = Color(0xFF4B5872),
    surfaceContainer = Color.White, surfaceContainerLow = Color.White, surfaceContainerHigh = Color.White, surfaceContainerHighest = Color(0xFFE1E7F1),
    outline = Color(0xFF7A879F), outlineVariant = Color(0xFFCBD4E3), error = Color(0xFFB3282D),
)
private val Dark = darkColorScheme(
    primary = Color(0xFFA9C2F5), onPrimary = Color(0xFF0B1D42), primaryContainer = EnamelDark, onPrimaryContainer = Color.White,
    secondaryContainer = Color(0xFF29406F), onSecondaryContainer = Color(0xFFE3EAF8), tertiary = SignalYellow, onTertiary = Ink,
    background = Color(0xFF0C1322), onBackground = Color(0xFFE6EBF5), surface = Color(0xFF0C1322), onSurface = Color(0xFFE6EBF5), onSurfaceVariant = Color(0xFFAFBBD1),
    surfaceContainer = Color(0xFF18223A), surfaceContainerLow = Color(0xFF18223A), surfaceContainerHigh = Color(0xFF1F2B47), surfaceContainerHighest = Color(0xFF283555),
    outline = Color(0xFF7C8AA6), outlineVariant = Color(0xFF33415F), error = Color(0xFFFFB3AE),
)

@OptIn(ExperimentalTextApi::class)
private fun sofia(w: FontWeight) = Font(R.font.sofia_sans, w, variationSettings = FontVariation.Settings(FontVariation.weight(w.weight)))
val Sofia = FontFamily(sofia(FontWeight.Normal), sofia(FontWeight.Medium), sofia(FontWeight.Bold))

/**
 * "ss01" gives Cyrillic its standard letter shapes; by default Sofia Sans draws the Bulgarian ones.
 * German text inside the Arabic interface must still run left to right, so direction follows the content.
 */
private fun style(size: Int, line: Int, w: FontWeight) =
    TextStyle(fontFamily = Sofia, fontWeight = w, fontSize = size.sp, lineHeight = line.sp, textDirection = TextDirection.Content, fontFeatureSettings = "ss01")

private val Type = Typography(
    headlineMedium = style(30, 36, FontWeight.Bold), headlineSmall = style(26, 32, FontWeight.Bold),
    titleLarge = style(22, 28, FontWeight.Bold), titleMedium = style(19, 25, FontWeight.Bold), titleSmall = style(17, 23, FontWeight.Bold),
    bodyLarge = style(18, 25, FontWeight.Normal), bodyMedium = style(16, 22, FontWeight.Normal), bodySmall = style(15, 20, FontWeight.Normal),
    labelLarge = style(17, 22, FontWeight.Bold), labelMedium = style(15, 20, FontWeight.Medium), labelSmall = style(14, 18, FontWeight.Medium),
)

@Composable
fun AppTheme(content: @Composable () -> Unit) = MaterialTheme(if (isSystemInDarkTheme()) Dark else Light, typography = Type, content = content)

/** An enamel sign: coloured plate with a thin white frame set in from the edge. */
@Composable
fun Sign(color: Color, modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) = Box(
    modifier.background(color, RoundedCornerShape(8.dp)).padding(4.dp).border(1.5.dp, Color.White, RoundedCornerShape(5.dp)).padding(horizontal = 14.dp, vertical = 8.dp),
    Alignment.CenterStart,
) { CompositionLocalProvider(LocalContentColor provides Color.White) { content() } }
