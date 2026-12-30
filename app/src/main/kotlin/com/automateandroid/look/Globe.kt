package com.automateandroid.look

import android.graphics.BitmapShader
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Shader
import androidx.annotation.DrawableRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.res.imageResource
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private const val ROWS = 24
private const val COLUMNS = 24

/**
 * A ball with a map wrapped around it, which can turn. The map goes once around the ball from left to right.
 * The phone's graphics chip bends the map over a net of triangles, so turning it costs almost nothing.
 */
class Globe(skin: ImageBitmap) {
    private val places = FloatArray((ROWS + 1) * (COLUMNS + 1) * 2)
    private val onSkin = FloatArray(places.size)
    private val corners = ShortArray(ROWS * COLUMNS * 6)
    private val skinWidth = skin.width.toFloat()
    private val shader = BitmapShader(skin.asAndroidBitmap(), Shader.TileMode.REPEAT, Shader.TileMode.CLAMP)
    private val shift = Matrix()
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG).also { it.shader = shader }
    private val adding = PorterDuffXfermode(PorterDuff.Mode.ADD)

    init {
        var next = 0
        for (row in 0..ROWS) for (column in 0..COLUMNS) {
            val down = row / ROWS.toFloat()
            val across = column / COLUMNS.toFloat()
            // Only the half that faces us: from a quarter turn left to a quarter turn right.
            places[next] = sin(down * PI.toFloat()) * sin((across - 0.5f) * PI.toFloat())
            places[next + 1] = -cos(down * PI.toFloat())
            onSkin[next] = across / 2 * skinWidth
            onSkin[next + 1] = down * skin.height
            next += 2
        }
        next = 0
        for (row in 0 until ROWS) for (column in 0 until COLUMNS) {
            val first = row * (COLUMNS + 1) + column
            val below = first + COLUMNS + 1
            for (corner in intArrayOf(first, first + 1, below, first + 1, below + 1, below)) corners[next++] = corner.toShort()
        }
    }

    /** Draws the ball after [turns] full turns, leaning by [lean] degrees. With [add] its light is added to what is there. */
    fun draw(scope: DrawScope, center: Offset, radius: Float, turns: Float, lean: Float, alpha: Float = 1f, add: Boolean = false) {
        shift.setTranslate((turns % 1) * skinWidth, 0f)
        shader.setLocalMatrix(shift)
        paint.shader = shader
        paint.alpha = (alpha * 255).toInt()
        paint.xfermode = if (add) adding else null
        val canvas = scope.drawContext.canvas.nativeCanvas
        val saved = canvas.save()
        canvas.translate(center.x, center.y)
        canvas.rotate(lean)
        canvas.scale(radius, radius)
        canvas.drawVertices(
            android.graphics.Canvas.VertexMode.TRIANGLES,
            places.size, places, 0, onSkin, 0, null, 0, corners, 0, corners.size, paint,
        )
        canvas.restoreToCount(saved)
    }
}

@Composable
internal fun rememberGlobe(@DrawableRes skin: Int): Globe {
    val picture = ImageBitmap.imageResource(skin)
    return remember(picture) { Globe(picture) }
}
