package com.automateandroid.look

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.automateandroid.R
import kotlin.math.roundToInt

/** The coloured glass of a button: its picture and the colour of the words on it. */
enum class Glass(@param:DrawableRes val image: Int, val words: Color) {
    Dark(R.drawable.glass_dark, Color(0xFFF4FFFE)),
    Light(R.drawable.glass_light, Color(0xFF03262B)),

    /** Only for "yes, do it": the button that starts a call. */
    Go(R.drawable.glass_go, Color(0xFF2B0500)),

    /** Only for the emergency number. */
    Alarm(R.drawable.glass_alarm, Color.White),
}

private val Backdrop = Brush.verticalGradient(
    0f to Color(0xFF1C5F67),
    0.22f to Color(0xFF17727A),
    0.46f to Color(0xFF0B6A72),
    0.62f to Color(0xFF01484F),
    1f to Color(0xFF01272C),
)

/** The teal room that everything stands in. */
fun Modifier.backdrop() = background(Backdrop)

/** Fills this place with a long piece of glass. Its round ends keep their shape at every width. */
@Composable
fun Modifier.glass(glass: Glass = Glass.Dark): Modifier {
    val picture = ImageBitmap.imageResource(glass.image)
    return drawBehind {
        val end = picture.height / 2
        val endWidth = (size.height / 2).coerceAtMost(size.width / 2).roundToInt()
        val height = size.height.roundToInt()
        val width = size.width.roundToInt()
        fun part(from: Int, fromWidth: Int, to: Int, toWidth: Int) = drawImage(
            picture,
            IntOffset(from, 0),
            IntSize(fromWidth, picture.height),
            IntOffset(to, 0),
            IntSize(toWidth, height),
            filterQuality = FilterQuality.Medium,
        )
        part(0, end, 0, endWidth)
        part(end, picture.width - 2 * end, endWidth, width - 2 * endWidth)
        part(picture.width - end, end, width - endWidth, endWidth)
    }
}

/** Fills this square place with a round piece of glass. */
@Composable
fun Modifier.glassBead(): Modifier {
    val picture = ImageBitmap.imageResource(R.drawable.glass_bead)
    return drawBehind { drawRound(picture, center, size.minDimension / 2) }
}

internal fun DrawScope.drawRound(picture: ImageBitmap, center: Offset, radius: Float, alpha: Float = 1f) {
    val corner = center - Offset(radius, radius)
    val side = Size(radius * 2, radius * 2)
    drawImage(
        picture,
        dstOffset = IntOffset(corner.x.roundToInt(), corner.y.roundToInt()),
        dstSize = IntSize(side.width.roundToInt(), side.height.roundToInt()),
        alpha = alpha,
        filterQuality = FilterQuality.Medium,
    )
}

@Composable
fun WideButton(label: String, onClick: () -> Unit, glass: Glass = Glass.Dark, icon: @Composable () -> Unit = {}) = Row(
    Modifier
        .fillMaxWidth()
        .heightIn(min = 60.dp)
        .glass(glass)
        .clip(CircleShape)
        .clickable(role = Role.Button, onClick = onClick)
        .padding(horizontal = 28.dp, vertical = 12.dp),
    Arrangement.Center,
    Alignment.CenterVertically,
) {
    CompositionLocalProvider(LocalContentColor provides glass.words) {
        icon()
        Text(label, textAlign = TextAlign.Center, style = MaterialTheme.typography.titleMedium)
    }
}
