package com.automateandroid.look

import android.animation.ValueAnimator
import android.content.Context
import android.os.PowerManager
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.withInfiniteAnimationFrameMillis
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.FloatState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.automateandroid.R
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt
import kotlinx.coroutines.delay

/** The width of [SolarSystem] for each part of its height. */
const val SOLAR_SYSTEM_SHAPE = 1.68f

private const val TURN = 2 * PI.toFloat()

// Distances are in units: about the size of the resting sun.
private const val HALF_WIDTH = 2.92f
private const val HALF_HEIGHT = 1.62f
private const val SUN = 1.05f
private const val SPEAKING_SUN = 1.36f
private const val NEAREST = 1.6f
private const val FARTHEST_PLAN = 2.28f
private const val BETWEEN_PLANS = 0.42f
private const val OUTER_ORBIT = 2.68f

/** The orbits are seen from a little above, and lean to one side. */
private const val FLATNESS = 0.34f
private const val LEAN = -11.5f

private const val FAR_AWAY_HOURS = 12f
private const val FLAMES = 5
private const val FLAME_POINTS = 160
private const val STARS = 46

/** About 30 pictures a second look smooth at this speed and cost less battery than the screen's full rate. */
private const val REST_BETWEEN_PICTURES = 22L
private const val LONGEST_STEP_MILLIS = 100L

private val OrbitLine = Color(0xFFC6F5F3)
private val RingColor = Color(0xCCFFD6BE)
private val FlameColors = listOf(Color(0xFFFF6E46), Color(0xFFFF7846), Color(0xFFFF9650), Color(0xFFFFB464), Color(0xFFFFD68C))

private class Planet(val globe: Globe, val orbit: Float, val radius: Float, val speed: Float, val start: Float, val ringed: Boolean = false)

/** How far from the sun the plans are that start in [hours], soonest first: the sooner, the closer. */
internal fun planOrbits(hours: List<Float>): List<Float> {
    var last = NEAREST - BETWEEN_PLANS
    return hours.mapIndexed { index, it ->
        val own = NEAREST + (FARTHEST_PLAN - NEAREST) * sqrt((it / FAR_AWAY_HOURS).coerceIn(0f, 1f))
        val roomForLater = FARTHEST_PLAN - BETWEEN_PLANS * (hours.lastIndex - index)
        own.coerceAtMost(roomForLater).coerceAtLeast(last + BETWEEN_PLANS).also { last = it }
    }
}

/**
 * A burning sun with a planet for each plan, given as the [hours] until it starts: the first in coral, the second with a ring.
 * Two small planets far out are only there to look at. The sun flares while it is [pressed].
 */
@Composable
fun SolarSystem(hours: List<Float>, pressed: Boolean, modifier: Modifier = Modifier) {
    val flare by animateFloatAsState(if (pressed) 0.8f else 0f, tween(160), label = "flare")
    Space(hours, SUN, speed = 1f, { flare }, modifier)
}

/** The sun while Jarvis listens: it is larger, and flares with [loudness], from 0 to 1. */
@Composable
fun VoiceSun(size: Dp, loudness: () -> Float) {
    val loud by animateFloatAsState(loudness().coerceIn(0f, 1f), tween(90), label = "loudness")
    Space(listOf(0f, FAR_AWAY_HOURS), SPEAKING_SUN, speed = 2.2f, { 0.12f + 0.88f * loud }, Modifier.size(size, size * 0.82f))
}

@Composable
private fun Space(hours: List<Float>, sunSize: Float, speed: Float, flare: () -> Float, modifier: Modifier) {
    val sun = rememberGlobe(R.drawable.sun)
    val next = rememberGlobe(R.drawable.planet_next)
    val later = rememberGlobe(R.drawable.planet_later)
    val teal = rememberGlobe(R.drawable.planet_teal)
    val gold = rememberGlobe(R.drawable.planet_gold)
    val planets = remember(hours, next, later, teal, gold) {
        planOrbits(hours).mapIndexed { index, orbit ->
            if (index == 0) {
                Planet(next, orbit, radius = 0.25f, speed = 0.42f, start = 0.35f)
            } else {
                Planet(later, orbit, radius = 0.26f, speed = -0.27f, start = 3.1f, ringed = true)
            }
        } + listOf(
            Planet(teal, OUTER_ORBIT, radius = 0.17f, speed = 0.2f, start = 2.45f),
            Planet(gold, OUTER_ORBIT, radius = 0.13f, speed = 0.2f, start = 5.4f),
        )
    }
    val seconds = rememberSeconds()
    Canvas(modifier) {
        val unit = minOf(size.width / 2 / HALF_WIDTH, size.height / 2 / HALF_HEIGHT)
        val time = seconds.floatValue
        val heat = flare()
        drawStars(time)
        drawOrbits(planets, unit, front = false)
        planets.forEach { drawPlanet(it, unit, time * speed, front = false) }
        drawSun(sun, sunSize * unit * (1 + heat * 0.1f), time, heat)
        drawOrbits(planets, unit, front = true)
        planets.forEach { drawPlanet(it, unit, time * speed, front = true) }
    }
}

/**
 * Seconds that pass only while this window is in use, so that nothing moves behind another screen or while the phone's is off.
 * They also stand still in battery saver, and when animations are turned off in the phone's settings.
 */
@Composable
private fun rememberSeconds(): FloatState {
    val seconds = remember { mutableFloatStateOf(0f) }
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val inUse = LocalWindowInfo.current.isWindowFocused
    LaunchedEffect(lifecycle, inUse) {
        if (inUse) {
            lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                var last = 0L
                while (context.allowsMovement()) {
                    withInfiniteAnimationFrameMillis {
                        if (last != 0L) seconds.floatValue += (it - last).coerceAtMost(LONGEST_STEP_MILLIS) / 1000f
                        last = it
                    }
                    delay(REST_BETWEEN_PICTURES)
                }
            }
        }
    }
    return seconds
}

private fun Context.allowsMovement() =
    ValueAnimator.areAnimatorsEnabled() && !getSystemService(PowerManager::class.java).isPowerSaveMode

/** Faint stars around the system, also a little outside its own place. */
private fun DrawScope.drawStars(time: Float) {
    val around = 24.dp.toPx()
    val area = Size(size.width + 2 * around, size.height + 2 * around)
    for (star in 0 until STARS) {
        val place = Offset(chance(star, 1) * area.width - around, chance(star, 2) * area.height - around)
        val twinkle = 0.5f + 0.5f * sin(time * (0.6f + chance(star, 4)) + star)
        drawCircle(Color(0xFFE4FBF9), (0.4f + 0.9f * chance(star, 3)).dp.toPx(), place, alpha = 0.2f + 0.45f * twinkle)
    }
}

private fun DrawScope.drawOrbits(planets: List<Planet>, unit: Float, front: Boolean) = rotate(LEAN) {
    planets.map { it.orbit }.distinct().forEach { orbit ->
        val half = Size(orbit * unit, orbit * unit * FLATNESS)
        drawArc(
            OrbitLine,
            startAngle = if (front) 0f else 180f,
            sweepAngle = 180f,
            useCenter = false,
            topLeft = center - Offset(half.width, half.height),
            size = half * 2f,
            alpha = (if (front) 0.8f else 0.4f) - (orbit - NEAREST) * 0.2f,
            style = Stroke(1.2.dp.toPx()),
        )
    }
}

private fun DrawScope.drawPlanet(planet: Planet, unit: Float, time: Float, front: Boolean) {
    val angle = planet.start + time * planet.speed
    // From 1, nearest to us, to -1, behind the sun.
    val nearness = sin(angle)
    if (nearness >= 0 != front) return
    val x = planet.orbit * cos(angle)
    val y = planet.orbit * nearness * FLATNESS
    val lean = LEAN * PI.toFloat() / 180
    val place = center + Offset(x * cos(lean) - y * sin(lean), x * sin(lean) + y * cos(lean)) * unit
    val radius = planet.radius * unit * (1 + nearness * 0.14f)
    if (planet.ringed) drawPlanetRing(place, radius, front = false)
    planet.globe.draw(this, place, radius, turns = time * 0.09f, lean = 20f)
    // Bright on the side of the sun, dark on the other.
    val toSun = (center - place).let { it / hypot(it.x, it.y) }
    drawCircle(
        Brush.radialGradient(
            0f to Color(0x00001A20),
            0.45f to Color(0x26001A20),
            1f to Color(0xD9001A20),
            center = place + toSun * (radius * 0.55f) - Offset(0f, radius * 0.25f),
            radius = radius * 1.75f,
        ),
        radius,
        place,
    )
    // Its thin air also hides the corners of the globe.
    drawCircle(OrbitLine, radius, place, alpha = 0.35f, style = Stroke(1.dp.toPx()))
    if (planet.ringed) drawPlanetRing(place, radius, front = true)
}

private fun DrawScope.drawPlanetRing(place: Offset, radius: Float, front: Boolean) = rotate(-24f, place) {
    val half = Size(radius * 1.75f, radius * 0.5f)
    drawArc(
        RingColor,
        startAngle = if (front) 0f else 180f,
        sweepAngle = 180f,
        useCenter = false,
        topLeft = place - Offset(half.width, half.height),
        size = half * 2f,
        style = Stroke(radius * 0.28f),
    )
}

private fun DrawScope.drawSun(sun: Globe, radius: Float, time: Float, heat: Float) {
    val reach = radius * (2.3f + heat * 0.5f)
    val glow = Brush.radialGradient(
        0f to Color(0xBFFF9A50),
        0.4f to Color(0x73FF8248),
        0.62f to Color(0x21FF6E50),
        1f to Color(0x00FF6E50),
        center = center,
        radius = reach,
    )
    drawCircle(glow, reach, center)
    FlameColors.forEachIndexed { index, color -> drawFlames(index, color, radius, time, heat) }
    sun.draw(this, center, radius, turns = time * 0.018f, lean = 8f)
    // The same fire a second time, going the other way, makes the surface boil.
    sun.draw(this, center, radius, turns = 0.4f - time * 0.011f, lean = -14f, alpha = 0.22f + heat * 0.12f, add = true)
    val edge = Brush.radialGradient(
        0f to Color(0x00C8321E),
        0.7f to Color(0x1AC8321E),
        1f to Color(0xA6C8321E),
        center = center,
        radius = radius,
    )
    drawCircle(edge, radius, center, alpha = 1 - heat * 0.5f)
    drawCircle(Color(0xFFFF9A55), radius, center, alpha = 0.8f, style = Stroke(1.5.dp.toPx()))
}

/** One of the layers of flames around the sun. The outer ones reach further. */
private fun DrawScope.drawFlames(layer: Int, color: Color, radius: Float, time: Float, heat: Float) {
    val path = Path()
    val detail = 4f + layer
    for (point in 0 until FLAME_POINTS) {
        val angle = point * TURN / FLAME_POINTS
        val wild = noise(cos(angle) * detail + 9, sin(angle) * detail + 9, time * (0.5f + layer * 0.15f) + layer * 9)
        val away = radius * (0.985f + wild * wild * wild * (0.42f + heat * 0.55f) * (1 - layer * 0.13f))
        val place = center + Offset(cos(angle), sin(angle)) * away
        if (point == 0) path.moveTo(place.x, place.y) else path.lineTo(place.x, place.y)
    }
    path.close()
    drawPath(path, color, alpha = 0.3f)
}

/** A number from 0 to 1 that looks random but is always the same for the same place. */
private fun chance(x: Int, y: Int, z: Int = 0): Float {
    var mixed = x * 374761393 + y * 668265263 + z * 1274126177
    mixed = (mixed xor (mixed ushr 13)) * 1274126177
    return ((mixed xor (mixed ushr 16)) and 0xFFFF) / 65535f
}

/** Like [chance], but it changes smoothly from place to place. */
private fun noise(x: Float, y: Float, z: Float): Float {
    val i = floor(x).toInt()
    val j = floor(y).toInt()
    val k = floor(z).toInt()
    val a = smooth(x - i)
    val b = smooth(y - j)
    fun layer(k: Int) = blend(blend(chance(i, j, k), chance(i + 1, j, k), a), blend(chance(i, j + 1, k), chance(i + 1, j + 1, k), a), b)
    return blend(layer(k), layer(k + 1), smooth(z - k))
}

private fun smooth(part: Float) = part * part * (3 - 2 * part)

private fun blend(from: Float, to: Float, part: Float) = from + (to - from) * part
