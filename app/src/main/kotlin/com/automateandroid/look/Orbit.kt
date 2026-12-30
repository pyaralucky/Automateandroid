package com.automateandroid.look

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.imageResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.automateandroid.R
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** The width of [PlanOrbit] for each part of its height. */
const val ORBIT_SHAPE = 1.68f

// In sphere radiuses.
private const val HALF_WIDTH = 1.78f
private const val LINE = 0.022f
private const val STEPS = 120
private const val OVERLAP = 0.12f
private const val TURN_MILLIS = 9_000

internal val GlassLine = Color(0xFFC6F5F3)

/** A tilted circle around the sphere. Angles are in degrees, sizes in sphere radiuses, and [turns] says which way it goes. */
private class Orbit(val radius: Float, tilt: Float, yaw: Float, val start: Float, val turns: Int, val ball: Float) {
    private val tilt = tilt * PI.toFloat() / 180
    private val yaw = yaw * PI.toFloat() / 180

    /** Where [angle] is on the screen, and how far it is to the front. */
    fun at(angle: Float): Pair<Offset, Float> {
        val x = radius * cos(angle)
        val y = radius * sin(angle)
        val depth = y * sin(tilt)
        return Offset(x * cos(yaw) + depth * sin(yaw), -y * cos(tilt)) to (depth * cos(yaw) - x * sin(yaw))
    }
}

private val Orbits = listOf(
    Orbit(radius = 1.42f, tilt = -68f, yaw = 16f, start = 3.7f, turns = 1, ball = 0.17f),
    Orbit(radius = 1.72f, tilt = -62f, yaw = -24f, start = 5.5f, turns = -1, ball = 0.13f),
)

/**
 * The glass sphere, with one ball around it for each of the next [plans], the first in coral.
 * They go around once when the screen comes up and then rest, so that a resting home screen uses no power.
 */
@Composable
fun PlanOrbit(plans: Int, modifier: Modifier = Modifier) {
    val orb = ImageBitmap.imageResource(R.drawable.orb)
    val balls = listOf(ImageBitmap.imageResource(R.drawable.ball_next), ImageBitmap.imageResource(R.drawable.ball_later))
    val turn = remember { Animatable(0f) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            turn.snapTo(0f)
            turn.animateTo(1f, tween(TURN_MILLIS, easing = LinearOutSlowInEasing))
        }
    }
    Canvas(modifier) {
        val unit = size.width / 2 / HALF_WIDTH
        fun half(front: Boolean) = Orbits.forEachIndexed { index, orbit ->
            drawHalf(orbit, unit, front)
            if (index < plans) {
                val (place, depth) = orbit.at(orbit.start + orbit.turns * turn.value * 2 * PI.toFloat())
                // Nearer balls look a little bigger.
                if (depth >= 0 == front) drawRound(balls[index], center + place * unit, orbit.ball * unit * (1 + depth * 0.08f))
            }
        }
        half(front = false)
        drawRound(orb, center, unit)
        half(front = true)
    }
}

private fun DrawScope.drawHalf(orbit: Orbit, unit: Float, front: Boolean) {
    val path = Path()
    var drawing = false
    for (step in 0..STEPS) {
        val (place, depth) = orbit.at(step * 2 * PI.toFloat() / STEPS)
        val point = center + place * unit
        // The halves overlap a little, so that no gap shows between them.
        if (if (front) depth > -OVERLAP else depth < OVERLAP) {
            if (drawing) path.lineTo(point.x, point.y) else path.moveTo(point.x, point.y)
            drawing = true
        } else {
            drawing = false
        }
    }
    drawPath(path, GlassLine, if (front) 0.95f else 0.6f, Stroke(LINE * unit, cap = StrokeCap.Round))
}
