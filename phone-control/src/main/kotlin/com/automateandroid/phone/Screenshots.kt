package com.automateandroid.phone

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Environment
import android.os.SystemClock
import android.provider.MediaStore
import java.io.IOException
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

private const val KEPT_MILLIS = 2 * 60_000L

/**
 * The picture of the screen that Android gives the assistant when it is called up. It stays in memory
 * for a short time and is only written to the gallery when the user asks for it.
 */
internal object HeldScreen {
    private var picture: Bitmap? = null
    private var since = 0L

    fun hold(screen: Bitmap?) {
        picture = screen
        since = SystemClock.elapsedRealtime()
    }

    fun drop() = hold(null)

    /** Gives the picture away, so that it can be saved only once. */
    fun take(): Bitmap? = picture.takeIf { SystemClock.elapsedRealtime() - since < KEPT_MILLIS }.also { drop() }
}

/** Null if the phone would not store it. */
internal fun saveScreenshot(context: Context, picture: Bitmap): Uri? {
    val name = "Screenshot_" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss", Locale.ROOT)) + "_Jarvis.png"
    val details = ContentValues().apply {
        put(MediaStore.Images.Media.DISPLAY_NAME, name)
        put(MediaStore.Images.Media.MIME_TYPE, "image/png")
        put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/Screenshots")
        // Hidden from the gallery until it is complete.
        put(MediaStore.Images.Media.IS_PENDING, 1)
    }
    val files = context.contentResolver
    var place: Uri? = null
    return try {
        place = files.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, details) ?: return null
        val written = files.openOutputStream(place)?.use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) } ?: false
        if (!written) throw IOException("The picture was not written")
        files.update(place, ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }, null, null)
        place
    } catch (_: IOException) {
        place?.let { files.delete(it, null, null) }
        null
    } catch (_: IllegalStateException) {
        // The phone's storage is not there.
        null
    }
}
