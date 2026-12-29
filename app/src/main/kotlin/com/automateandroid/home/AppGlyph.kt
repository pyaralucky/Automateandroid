package com.automateandroid.home

import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.core.graphics.createBitmap
import androidx.core.graphics.drawable.toBitmap
import com.automateandroid.phone.InstalledApp
import com.automateandroid.phone.PhoneControl
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private class Glyph(val image: ImageBitmap, val oneColor: Boolean)

/** The app's own one-colour icon where it has one, and otherwise its normal icon in grey. */
@Composable
fun AppGlyph(app: InstalledApp, phone: PhoneControl, size: Dp) {
    val pixels = with(LocalDensity.current) { size.roundToPx() }
    val glyph by produceState<Glyph?>(null, app, pixels) {
        value = withContext(Dispatchers.IO) { phone.icon(app)?.glyph(pixels) }
    }
    Box(Modifier.size(size), Alignment.Center) {
        glyph?.let {
            Image(
                it.image,
                contentDescription = null,
                if (it.oneColor) Modifier.fillMaxSize() else Modifier.size(size * 0.86f).clip(RoundedCornerShape(size * 0.24f)),
                colorFilter = if (it.oneColor) ColorFilter.tint(MaterialTheme.colorScheme.onSurface) else Grey,
            )
        }
    }
}

private val Grey = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) })

private fun Drawable.glyph(pixels: Int): Glyph {
    val oneColor = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) (this as? AdaptiveIconDrawable)?.monochrome else null
    if (oneColor == null) return Glyph(toBitmap(pixels, pixels).asImageBitmap(), oneColor = false)
    val bitmap = createBitmap(pixels, pixels)
    // The drawing itself fills about half of this layer. The rest is room for the launcher to cut away.
    val extra = (pixels * 0.42f).toInt()
    oneColor.mutate().apply {
        setBounds(-extra, -extra, pixels + extra, pixels + extra)
        draw(android.graphics.Canvas(bitmap))
    }
    return Glyph(bitmap.asImageBitmap(), oneColor = true)
}
