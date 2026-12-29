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
import com.automateandroid.R

private val Ink = Color(0xFF090F16)
private val Panel = Color(0xFF16212C)
private val Words = Color(0xFFEDF4F7)
private val Quiet = Color(0xFF94A6B1)
private val Ice = Color(0xFF79E0F2)

/** Only for "yes, do it": the ring and the button that starts a call. */
val Go = Color(0xFF5BE0A0)
val OnGo = Color(0xFF06150E)

private val Colors = darkColorScheme(
    primary = Ice,
    onPrimary = Ink,
    primaryContainer = Color(0xFF1D4652),
    onPrimaryContainer = Words,
    secondary = Ice,
    onSecondary = Ink,
    secondaryContainer = Color(0xFF1D4652),
    onSecondaryContainer = Words,
    background = Ink,
    onBackground = Words,
    surface = Ink,
    onSurface = Words,
    surfaceVariant = Panel,
    onSurfaceVariant = Quiet,
    surfaceContainerLowest = Ink,
    surfaceContainerLow = Panel,
    surfaceContainer = Panel,
    surfaceContainerHigh = Panel,
    surfaceContainerHighest = Color(0xFF223140),
    outline = Color(0xFF667D8D),
    outlineVariant = Color(0xFF22313D),
)

@OptIn(ExperimentalTextApi::class)
private val Sora = FontFamily(
    listOf(FontWeight.Normal, FontWeight.Medium, FontWeight.SemiBold).map {
        Font(R.font.sora, it, variationSettings = FontVariation.Settings(FontVariation.weight(it.weight)))
    },
)

private fun TextStyle.sora(weight: FontWeight = FontWeight.Normal) = copy(fontFamily = Sora, fontWeight = weight)

private val Type = Typography().run {
    Typography(
        displayLarge = displayLarge.sora(FontWeight.SemiBold),
        displayMedium = displayMedium.sora(FontWeight.SemiBold),
        displaySmall = displaySmall.sora(FontWeight.SemiBold),
        headlineLarge = headlineLarge.sora(FontWeight.SemiBold),
        headlineMedium = headlineMedium.sora(FontWeight.SemiBold),
        headlineSmall = headlineSmall.sora(FontWeight.SemiBold),
        titleLarge = titleLarge.sora(FontWeight.Medium),
        titleMedium = titleMedium.sora(FontWeight.Medium),
        titleSmall = titleSmall.sora(FontWeight.SemiBold),
        bodyLarge = bodyLarge.sora(),
        bodyMedium = bodyMedium.sora(),
        bodySmall = bodySmall.sora(),
        labelLarge = labelLarge.sora(FontWeight.SemiBold),
        labelMedium = labelMedium.sora(FontWeight.Medium),
        labelSmall = labelSmall.sora(FontWeight.Medium),
    )
}

/** The look Laxman chose: dark, with one ring for the time, the voice and the confirming. */
@Composable
fun JarvisTheme(content: @Composable () -> Unit) = MaterialTheme(Colors, typography = Type, content = content)
