package com.automateandroid.look

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private const val TICKS = 60

// Parts of the ring's full size, so that it also fits a small or turned screen.
private const val INNER_RADIUS = 0.4f
private const val SHORT_TICK = 0.027f
private const val HOUR_TICK = 0.048f
private const val LONGEST_TICK = 0.095f

/** The ring's size on a screen this big. The same on every screen, so it stays put between them. */
fun ringSize(width: Dp, height: Dp): Dp = minOf(width, height * 0.45f, 340.dp)

/** Lights one tick for each minute of the hour. */
@Composable
fun ClockRing(size: Dp, minute: Int, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val lit = MaterialTheme.colorScheme.primary
    val unlit = MaterialTheme.colorScheme.surfaceContainerHighest
    Ring(size, { if (it <= minute) lit else unlit }, { if (it % 5 == 0) HOUR_TICK else SHORT_TICK }, modifier, content)
}

/** The ticks grow with [loudness], from 0 to 1, and always move a little to show that it listens. */
@Composable
fun VoiceRing(
    size: Dp,
    loudness: () -> Float,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.primary,
    content: @Composable () -> Unit,
) {
    val loud by animateFloatAsState(loudness().coerceIn(0f, 1f), tween(90), label = "loudness")
    val turn by rememberInfiniteTransition(label = "listening").animateFloat(
        0f,
        (2 * PI).toFloat(),
        infiniteRepeatable(tween(3_000, easing = LinearEasing)),
        label = "turn",
    )
    Ring(
        size,
        { color },
        { tick ->
            // Whole waves around the ring, so that its ends meet at the top.
            val around = tick * 2 * PI.toFloat() / TICKS
            val wave = (sin(around * 5 + turn) + cos(around * 3 - turn * 2) + 2) / 4
            SHORT_TICK + (LONGEST_TICK - SHORT_TICK) * wave * (0.2f + 0.8f * loud)
        },
        modifier,
        content,
    )
}

/** A closed ring that waits for a yes. It is still for a tap, and moves while the answer can be spoken. */
@Composable
fun AnswerRing(size: Dp, color: Color, listening: Boolean, loudness: () -> Float, content: @Composable () -> Unit) {
    if (listening) {
        VoiceRing(size, loudness, color = color, content = content)
    } else {
        Ring(size, { color }, { SHORT_TICK }, Modifier, content)
    }
}

@Composable
private fun Ring(
    size: Dp,
    color: (tick: Int) -> Color,
    length: (tick: Int) -> Float,
    modifier: Modifier,
    content: @Composable () -> Unit,
) = Box(
    modifier.size(size).drawBehind {
        val full = this.size.minDimension
        val width = full * 0.012f
        for (tick in 0 until TICKS) {
            val angle = tick * 2 * PI.toFloat() / TICKS - PI.toFloat() / 2
            val direction = Offset(cos(angle), sin(angle))
            drawLine(
                color(tick),
                center + direction * (full * INNER_RADIUS),
                center + direction * (full * (INNER_RADIUS + length(tick))),
                width,
                StrokeCap.Round,
            )
        }
    },
    contentAlignment = Alignment.Center,
) {
    Column(Modifier.padding(size * 0.14f), Arrangement.Center, Alignment.CenterHorizontally) { content() }
}

/** Words inside a ring of [ringSize]. Longer ones are written smaller. */
@Composable
fun RingWords(words: String, ringSize: Dp, modifier: Modifier = Modifier, color: Color = Color.Unspecified) {
    val part = when {
        words.length <= 6 -> 0.21f
        words.length <= 18 -> 0.1f
        words.length <= 45 -> 0.07f
        else -> 0.053f
    }
    val size = with(LocalDensity.current) { (ringSize * part).toSp() }
    Text(
        words,
        modifier,
        color = color,
        textAlign = TextAlign.Center,
        maxLines = if (words.length <= 6) 1 else 5,
        overflow = TextOverflow.Ellipsis,
        style = MaterialTheme.typography.headlineLarge.merge(
            TextStyle(fontSize = size, lineHeight = 1.15.em, letterSpacing = (-0.03).em, fontWeight = FontWeight.SemiBold),
        ),
    )
}
