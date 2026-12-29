package com.automateandroid.phone

import android.content.Context
import android.hardware.camera2.CameraAccessException
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.os.BatteryManager
import android.provider.Settings
import android.view.KeyEvent
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.roundToInt
import kotlin.math.sqrt

private const val FULL_BRIGHTNESS = 255

/** The torch, volume, brightness, music keys and battery. */
internal class Switches(private val context: Context) {
    private val audio = context.getSystemService(AudioManager::class.java)
    private val cameras = context.getSystemService(CameraManager::class.java)

    fun setTorch(on: Boolean): Boolean = try {
        val lights = cameras.cameraIdList.filter { cameras.getCameraCharacteristics(it)[CameraCharacteristics.FLASH_INFO_AVAILABLE] == true }
        val back = lights.find { cameras.getCameraCharacteristics(it)[CameraCharacteristics.LENS_FACING] == CameraCharacteristics.LENS_FACING_BACK }
        (back ?: lights.firstOrNull())?.let { cameras.setTorchMode(it, on) } != null
    } catch (_: CameraAccessException) {
        false
    } catch (_: IllegalArgumentException) {
        // The camera went away in between.
        false
    }

    var volume: Int
        get() = (audio.getStreamVolume(AudioManager.STREAM_MUSIC) * 100f / audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)).roundToInt()
        set(percent) {
            val step = (percent * audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC) / 100f).roundToInt()
            audio.setStreamVolume(AudioManager.STREAM_MUSIC, step, AudioManager.FLAG_SHOW_UI)
        }

    fun mute(on: Boolean) = audio.adjustStreamVolume(
        AudioManager.STREAM_MUSIC,
        if (on) AudioManager.ADJUST_MUTE else AudioManager.ADJUST_UNMUTE,
        AudioManager.FLAG_SHOW_UI,
    )

    var brightness: Int
        get() = sliderPercent(Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, FULL_BRIGHTNESS))
        set(percent) {
            val settings = context.contentResolver
            Settings.System.putInt(settings, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL)
            Settings.System.putInt(settings, Settings.System.SCREEN_BRIGHTNESS, brightnessFor(percent))
        }

    fun press(key: MediaKey) {
        val code = when (key) {
            MediaKey.Play -> KeyEvent.KEYCODE_MEDIA_PLAY
            MediaKey.Pause -> KeyEvent.KEYCODE_MEDIA_PAUSE
            MediaKey.Next -> KeyEvent.KEYCODE_MEDIA_NEXT
            MediaKey.Previous -> KeyEvent.KEYCODE_MEDIA_PREVIOUS
        }
        audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
        audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
    }

    fun battery(): BatteryState? {
        val battery = context.getSystemService(BatteryManager::class.java)
        val percent = battery.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
        return if (percent in 0..100) BatteryState(percent, battery.isCharging) else null
    }
}

// Android's own slider follows how bright a screen looks, not how much light it gives: halfway is
// about a twelfth of the light. These are its formulas, so that 50 percent here is halfway there.
private const val A = 0.17883277
private const val B = 0.28466892
private const val C = 0.55991073

internal fun brightnessFor(percent: Int): Int {
    val slider = percent.coerceIn(0, 100) / 100.0
    val light = if (slider <= 0.5) (slider / 0.5) * (slider / 0.5) else exp((slider - C) / A) + B
    return (1 + light.coerceIn(0.0, 12.0) / 12 * (FULL_BRIGHTNESS - 1)).roundToInt()
}

internal fun sliderPercent(brightness: Int): Int {
    val light = (brightness.coerceIn(1, FULL_BRIGHTNESS) - 1) / (FULL_BRIGHTNESS - 1.0) * 12
    return ((if (light <= 1) sqrt(light) * 0.5 else A * ln(light - B) + C) * 100).roundToInt().coerceIn(0, 100)
}
