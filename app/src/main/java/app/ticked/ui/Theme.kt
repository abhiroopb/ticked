package app.ticked.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BeachAccess
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.DownhillSkiing
import androidx.compose.material.icons.rounded.Flight
import androidx.compose.material.icons.rounded.Hiking
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Landscape
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Luggage
import androidx.compose.material.icons.rounded.Pets
import androidx.compose.material.icons.rounded.ShoppingCart
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import app.ticked.R

/** The brand's one accent, from the logo. */
val Tangerine = Color(0xFFFF5B2E)
/** Done. Every tick and every finished thing is this lime, with ink on top. */
val Lime = Color(0xFFC8F542)
val Ink = Color(0xFF111111)
/** The emergency list's tick colour on its black screen. */
val Signal = Color(0xFFFFD60A)
val Alarm = Color(0xFFE5322D)

/** List hues, indexed by Checklist.color. No violet or indigo, on purpose. */
val ListColors = listOf(
    Color(0xFFFF5B2E), // tangerine
    Color(0xFF2D8CFF), // sky
    Color(0xFF12A16B), // green
    Color(0xFFFF4F8B), // pink
    Color(0xFFFFB800), // gold
    Color(0xFF00A3A3), // teal
    Color(0xFFE5322D), // red
)

fun listColor(i: Int): Color = ListColors[i.mod(ListColors.size)]

/** Ink or white, whichever reads on [c]. */
fun onColor(c: Color): Color {
    val l = 0.2126f * c.red + 0.7152f * c.green + 0.0722f * c.blue
    return if (l > 0.5f) Ink else Color.White
}

/** The icons a list can wear, by the key stored in the list. */
val ListIcons: List<Pair<String, ImageVector>> = listOf(
    "luggage" to Icons.Rounded.Luggage,
    "flight" to Icons.Rounded.Flight,
    "mountain" to Icons.Rounded.Landscape,
    "ski" to Icons.Rounded.DownhillSkiing,
    "hike" to Icons.Rounded.Hiking,
    "beach" to Icons.Rounded.BeachAccess,
    "car" to Icons.Rounded.DirectionsCar,
    "home" to Icons.Rounded.Home,
    "fire" to Icons.Rounded.LocalFireDepartment,
    "pets" to Icons.Rounded.Pets,
    "shopping" to Icons.Rounded.ShoppingCart,
    "checklist" to Icons.Rounded.Checklist,
)

fun listIcon(key: String): ImageVector = ListIcons.firstOrNull { it.first == key }?.second ?: Icons.Rounded.Checklist

@OptIn(ExperimentalTextApi::class)
private fun bricolage(weight: Int) = Font(
    R.font.bricolage,
    FontWeight(weight),
    variationSettings = FontVariation.Settings(FontVariation.weight(weight), FontVariation.width(92f)),
)

val Display = FontFamily(bricolage(500), bricolage(600), bricolage(700), bricolage(800))

private val base = Typography()

private fun TextStyle.display(w: Int, track: Double) = copy(fontFamily = Display, fontWeight = FontWeight(w), letterSpacing = track.em)

val TickedType = Typography(
    displayLarge = base.displayLarge.display(800, -0.03),
    displayMedium = base.displayMedium.display(800, -0.03),
    displaySmall = base.displaySmall.display(800, -0.025),
    headlineLarge = base.headlineLarge.display(800, -0.02),
    headlineMedium = base.headlineMedium.display(700, -0.02),
    headlineSmall = base.headlineSmall.display(700, -0.015),
    titleLarge = base.titleLarge.display(700, -0.01),
    titleMedium = base.titleMedium.display(600, 0.0),
    titleSmall = base.titleSmall.display(600, 0.0),
    bodyLarge = base.bodyLarge,
    bodyMedium = base.bodyMedium,
    bodySmall = base.bodySmall,
    labelLarge = base.labelLarge.copy(fontWeight = FontWeight.SemiBold),
    labelMedium = base.labelMedium,
    labelSmall = base.labelSmall,
)

private val Light = lightColorScheme(
    primary = Color(0xFFD13F12),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFDBD0),
    onPrimaryContainer = Color(0xFF3A0B00),
    secondary = Ink,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE8E8E3),
    onSecondaryContainer = Ink,
    tertiary = Color(0xFF3E5200),
    tertiaryContainer = Lime,
    onTertiaryContainer = Ink,
    background = Color(0xFFF6F6F3),
    onBackground = Ink,
    surface = Color(0xFFF6F6F3),
    onSurface = Ink,
    surfaceVariant = Color(0xFFE8E8E3),
    onSurfaceVariant = Color(0xFF4A4A46),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF0F0EC),
    surfaceContainer = Color(0xFFEBEBE6),
    surfaceContainerHigh = Color(0xFFE5E5E0),
    surfaceContainerHighest = Color(0xFFDFDFDA),
    outline = Color(0xFF8A8A84),
    outlineVariant = Color(0xFFD3D3CD),
    error = Alarm,
)

private val Dark = darkColorScheme(
    primary = Color(0xFFFF8A65),
    onPrimary = Color(0xFF3A0B00),
    primaryContainer = Color(0xFF7A2306),
    onPrimaryContainer = Color(0xFFFFDBD0),
    secondary = Color(0xFFF2F2EE),
    onSecondary = Ink,
    secondaryContainer = Color(0xFF2A2A28),
    onSecondaryContainer = Color(0xFFF2F2EE),
    tertiary = Lime,
    tertiaryContainer = Lime,
    onTertiaryContainer = Ink,
    background = Color(0xFF0C0C0C),
    onBackground = Color(0xFFF2F2EE),
    surface = Color(0xFF0C0C0C),
    onSurface = Color(0xFFF2F2EE),
    surfaceVariant = Color(0xFF242422),
    onSurfaceVariant = Color(0xFFB9B9B3),
    surfaceContainerLowest = Color(0xFF080808),
    surfaceContainerLow = Color(0xFF151514),
    surfaceContainer = Color(0xFF1A1A19),
    surfaceContainerHigh = Color(0xFF222221),
    surfaceContainerHighest = Color(0xFF2B2B29),
    outline = Color(0xFF7A7A75),
    outlineVariant = Color(0xFF3A3A37),
    error = Color(0xFFFF6B5E),
)

val TickedShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(36.dp),
)

/** Resting card colour: white on the light ground, one tone step up on the dark one. */
@Composable
fun cardColor(): Color = if (MaterialTheme.colorScheme.background.luminance() < 0.5f) MaterialTheme.colorScheme.surfaceContainerHigh
else MaterialTheme.colorScheme.surfaceContainerLowest

@Composable
fun TickedTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    MaterialExpressiveTheme(
        colorScheme = if (dark) Dark else Light,
        motionScheme = MotionScheme.expressive(),
        shapes = TickedShapes,
        typography = TickedType,
        content = content,
    )
}
