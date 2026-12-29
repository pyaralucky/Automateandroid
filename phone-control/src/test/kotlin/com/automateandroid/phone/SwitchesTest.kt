package com.automateandroid.phone

import android.app.Application
import android.app.SearchManager
import android.content.Context
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.os.BatteryManager
import android.provider.AlarmClock
import android.provider.MediaStore
import android.provider.Settings
import android.view.KeyEvent
import androidx.test.core.app.ApplicationProvider
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowCameraCharacteristics

@RunWith(RobolectricTestRunner::class)
class SwitchesTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val phone = AndroidPhoneControl(app)
    private val audio = app.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    private fun camera(id: String, facing: Int, light: Boolean) {
        val about = ShadowCameraCharacteristics.newCameraCharacteristics()
        shadowOf(about).set(CameraCharacteristics.FLASH_INFO_AVAILABLE, light)
        shadowOf(about).set(CameraCharacteristics.LENS_FACING, facing)
        shadowOf(app.getSystemService(CameraManager::class.java)).addCamera(id, about)
    }

    @Test fun `the torch is the light on the back`() {
        assertFalse(phone.setTorch(true))
        camera("0", CameraCharacteristics.LENS_FACING_FRONT, light = true)
        camera("1", CameraCharacteristics.LENS_FACING_BACK, light = true)
        assertTrue(phone.setTorch(true))
        val cameras = shadowOf(app.getSystemService(CameraManager::class.java))
        assertTrue(cameras.getTorchMode("1"))
        assertTrue(phone.setTorch(false))
        assertFalse(cameras.getTorchMode("1"))
    }

    @Test fun `volume is a share of the phone's own steps`() {
        val most = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        phone.volume = 100
        assertEquals(most, audio.getStreamVolume(AudioManager.STREAM_MUSIC))
        phone.volume = 50
        assertTrue(abs(phone.volume - 50) <= 100 / most)
        phone.volume = 0
        assertEquals(0, phone.volume)
    }

    @Test fun `brightness follows Android's slider`() {
        assertEquals(1, brightnessFor(0))
        assertEquals(22, brightnessFor(50))
        assertEquals(255, brightnessFor(100))
        for (percent in 20..100) assertTrue("$percent", abs(sliderPercent(brightnessFor(percent)) - percent) <= 2)
        Settings.System.putInt(app.contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC)
        phone.brightness = 100
        assertEquals(255, Settings.System.getInt(app.contentResolver, Settings.System.SCREEN_BRIGHTNESS))
        assertEquals(Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL, Settings.System.getInt(app.contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE))
    }

    @Test fun `music keys are pressed and let go`() {
        phone.pressMediaKey(MediaKey.Next)
        val keys = shadowOf(audio).dispatchedMediaKeyEvents
        assertEquals(listOf(KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP), keys.map { it.action })
        assertTrue(keys.all { it.keyCode == KeyEvent.KEYCODE_MEDIA_NEXT })
    }

    @Test fun `battery level`() {
        val battery = shadowOf(app.getSystemService(BatteryManager::class.java))
        battery.setIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY, 64)
        battery.setIsCharging(true)
        assertEquals(BatteryState(64, true), phone.battery())
    }

    @Test fun `timers and songs go to other apps`() {
        assertTrue(phone.startTimer(600))
        shadowOf(app).nextStartedActivity.let {
            assertEquals(AlarmClock.ACTION_SET_TIMER, it.action)
            assertEquals(600, it.getIntExtra(AlarmClock.EXTRA_LENGTH, 0))
        }
        assertTrue(phone.play("Arijit Singh", "com.spotify.music"))
        shadowOf(app).nextStartedActivity.let {
            assertEquals(MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH, it.action)
            assertEquals("Arijit Singh", it.getStringExtra(SearchManager.QUERY))
            assertEquals("com.spotify.music", it.`package`)
        }
    }
}
