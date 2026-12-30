package com.automateandroid.look

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.automateandroid.R

private val Deep = Color(0xFF02343B)
private val Panel = Color(0xFF07434C)
private val Words = Color(0xFFF4FFFE)
private val Quiet = Color(0xFFBDE6E3)
private val Aqua = Color(0xFF9CE9E6)
private val OnAqua = Color(0xFF03262B)

/** Coral, only for what comes next: the next plan and the call that waits for a yes. */
val Next = Color(0xFFFFC2B6)

private val Colors = darkColorScheme(
    primary = Aqua,
    onPrimary = OnAqua,
    primaryContainer = Color(0xFF126068),
    onPrimaryContainer = Words,
    secondary = Aqua,
    onSecondary = OnAqua,
    secondaryContainer = Color(0xFF126068),
    onSecondaryContainer = Words,
    background = Deep,
    onBackground = Words,
    surface = Deep,
    onSurface = Words,
    surfaceVariant = Panel,
    onSurfaceVariant = Quiet,
    surfaceContainerLowest = Deep,
    surfaceContainerLow = Panel,
    surfaceContainer = Panel,
    surfaceContainerHigh = Panel,
    surfaceContainerHighest = Color(0xFF0E5660),
    outline = Color(0xFF7FB5B5),
    outlineVariant = Color(0xFF1B6068),
)

@OptIn(ExperimentalTextApi::class)
private val Lexend = FontFamily(
    listOf(FontWeight.Light, FontWeight.Normal, FontWeight.Medium, FontWeight.SemiBold).map {
        Font(R.font.lexend, it, variationSettings = FontVariation.Settings(FontVariation.weight(it.weight)))
    },
)

private fun TextStyle.lexend(weight: FontWeight = FontWeight.Normal) = copy(fontFamily = Lexend, fontWeight = weight, letterSpacing = 0.sp)

private val Type = Typography().run {
    Typography(
        displayLarge = displayLarge.lexend(FontWeight.SemiBold),
        displayMedium = displayMedium.lexend(FontWeight.SemiBold),
        displaySmall = displaySmall.lexend(FontWeight.SemiBold),
        headlineLarge = headlineLarge.lexend(FontWeight.SemiBold),
        headlineMedium = headlineMedium.lexend(FontWeight.SemiBold),
        headlineSmall = headlineSmall.lexend(FontWeight.SemiBold),
        titleLarge = titleLarge.lexend(FontWeight.Medium),
        titleMedium = titleMedium.lexend(FontWeight.Medium),
        titleSmall = titleSmall.lexend(FontWeight.SemiBold),
        bodyLarge = bodyLarge.lexend(),
        bodyMedium = bodyMedium.lexend(),
        bodySmall = bodySmall.lexend(),
        labelLarge = labelLarge.lexend(FontWeight.SemiBold),
        labelMedium = labelMedium.lexend(FontWeight.Medium),
        labelSmall = labelSmall.lexend(FontWeight.Medium),
    )
}

/** The look Laxman chose: glass in a teal room, around a sun with the plans as its planets. */
@Composable
fun JarvisTheme(content: @Composable () -> Unit) = MaterialTheme(Colors, typography = Type, content = content)
