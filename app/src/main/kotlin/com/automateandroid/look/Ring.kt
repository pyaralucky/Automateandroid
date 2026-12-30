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
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import com.automateandroid.R
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private const val TURN = 2 * PI.toFloat()

// Parts of the ring's full size, so that it also fits a small or turned screen.
private const val SPHERE_RADIUS = 0.33f
private const val LAST_WAVE = 0.455f
private const val HALO_RADIUS = 0.46f
private const val HALO_BALLS = 0.42f

private const val WAVES = 4
private const val WAVE_POINTS = 120
private const val VOICE_BALLS = 8

/** The ring's size on a screen this big. The same on every screen, so it stays put between them. */
fun ringSize(width: Dp, height: Dp): Dp = minOf(width, height * 0.45f, 340.dp)

/** Goes from 0 to one full turn, again and again. */
@Composable
private fun rememberTurn(millis: Int): State<Float> = rememberInfiniteTransition(label = "turning")
    .animateFloat(0f, TURN, infiniteRepeatable(tween(millis, easing = LinearEasing)), label = "turn")

/** The sphere, with glass waves that leave it. They bend with [loudness], from 0 to 1, and always move a little to show that it listens. */
@Composable
fun VoiceRing(size: Dp, loudness: () -> Float, content: @Composable () -> Unit) {
    val loud by animateFloatAsState(loudness().coerceIn(0f, 1f), tween(90), label = "loudness")
    val turn by rememberTurn(4_000)
    val orb = ImageBitmap.imageResource(R.drawable.orb)
    val ball = ImageBitmap.imageResource(R.drawable.ball_next)
    Round(size, inside = 0.22f, content) {
        for (wave in 0 until WAVES) drawWave((turn / TURN + wave / WAVES.toFloat()) % 1, loud, turn, wave)
        val full = this.size.minDimension
        drawRound(orb, center, full * SPHERE_RADIUS)
        for (index in 0 until VOICE_BALLS) {
            val angle = index * TURN / VOICE_BALLS + turn / VOICE_BALLS
            val reach = (0.5f + 0.5f * sin(turn * 2 + index * 2.1f)) * (0.15f + 0.85f * loud)
            val away = SPHERE_RADIUS + 0.03f + (LAST_WAVE - SPHERE_RADIUS) * reach
            drawRound(ball, center + Offset(cos(angle), sin(angle)) * (full * away), full * (0.012f + 0.02f * reach))
        }
    }
}

/** One wave, [progress] from the sphere (0) to where it fades (1). */
private fun DrawScope.drawWave(progress: Float, loud: Float, turn: Float, wave: Int) {
    val full = size.minDimension
    // Thin and faint where a wave starts and ends, so that none of them jumps.
    val strength = sin(progress * PI.toFloat())
    val radius = SPHERE_RADIUS + (LAST_WAVE - SPHERE_RADIUS) * progress
    val bend = 0.032f * strength * (0.12f + 0.88f * loud)
    val path = Path()
    for (point in 0 until WAVE_POINTS) {
        // Whole bends around the ring, so that its ends meet.
        val angle = point * TURN / WAVE_POINTS
        val away = radius + bend * sin(angle * 6 + turn + wave) * sin(angle * 2 - turn)
        val place = center + Offset(cos(angle), sin(angle)) * (full * away)
        if (point == 0) path.moveTo(place.x, place.y) else path.lineTo(place.x, place.y)
    }
    path.close()
    val width = full * (0.004f + 0.022f * strength * (0.35f + 0.65f * loud))
    // A dim edge, a clear body and a thin light on it look like a tube of glass.
    drawPath(path, GlassLine, 0.75f * strength, Stroke(width))
    drawPath(path, Color(0xFF3FA9A9), 0.8f * strength, Stroke(width * 0.72f))
    drawPath(path, Color.White, 0.8f * strength, Stroke(width * 0.22f))
}

/** A closed ring of glass that waits for a yes. It is still for a tap, and its balls go around while the answer can be spoken. */
@Composable
fun AnswerRing(size: Dp, listening: Boolean, loudness: () -> Float, content: @Composable () -> Unit) {
    if (listening) {
        val loud by animateFloatAsState(loudness().coerceIn(0f, 1f), tween(90), label = "loudness")
        val turn by rememberTurn(8_000)
        Halo(size, { turn }, { loud }, content)
    } else {
        Halo(size, { 0f }, { 0f }, content)
    }
}

@Composable
private fun Halo(size: Dp, turn: () -> Float, loud: () -> Float, content: @Composable () -> Unit) {
    val halo = ImageBitmap.imageResource(R.drawable.halo)
    val first = ImageBitmap.imageResource(R.drawable.ball_next)
    val others = ImageBitmap.imageResource(R.drawable.ball_later)
    Round(size, inside = 0.14f, content) {
        val full = this.size.minDimension
        drawRound(halo, center, full * HALO_RADIUS)
        for (index in 0 until 3) {
            val angle = turn() + index * TURN / 3
            val place = center + Offset(cos(angle), sin(angle)) * (full * HALO_BALLS)
            drawRound(if (index == 0) first else others, place, full * (0.034f + 0.02f * loud()))
        }
    }
}

/** A round place with [draw] behind [content], which keeps [inside] of the size free on each side. */
@Composable
private fun Round(size: Dp, inside: Float, content: @Composable () -> Unit, draw: DrawScope.() -> Unit) =
    Box(Modifier.size(size).drawBehind(draw), Alignment.Center) {
        Column(Modifier.padding(horizontal = size * inside), Arrangement.Center, Alignment.CenterHorizontally) { content() }
    }

/** Words inside a ring of [ringSize]. Longer ones are written smaller. */
@Composable
fun RingWords(words: String, ringSize: Dp, modifier: Modifier = Modifier, color: Color = Color.Unspecified) {
    val part = when {
        words.length <= 18 -> 0.095f
        words.length <= 45 -> 0.066f
        else -> 0.05f
    }
    val size = with(LocalDensity.current) { (ringSize * part).toSp() }
    Text(
        words,
        modifier,
        color = color,
        textAlign = TextAlign.Center,
        maxLines = 6,
        overflow = TextOverflow.Ellipsis,
        style = MaterialTheme.typography.headlineLarge.merge(
            TextStyle(fontSize = size, lineHeight = 1.15.em, letterSpacing = (-0.03).em, fontWeight = FontWeight.Medium),
        ),
    )
}
