package com.automateandroid.phone

import android.app.Application
import android.content.ComponentName
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.speech.RecognitionService
import androidx.test.core.app.ApplicationProvider
import java.time.Duration
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowSystemClock

@RunWith(RobolectricTestRunner::class)
class AssistantTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val phone = AndroidPhoneControl(app)
    private val screen = Bitmap.createBitmap(9, 20, Bitmap.Config.ARGB_8888)

    private fun save() = runBlocking { phone.saveScreenshot() }

    @Test fun `the screen is saved once, when asked`() {
        HeldScreen.hold(screen)
        assertEquals(screen, (save() as Screenshot.Saved).picture)
        assertEquals(Screenshot.NotAssistant, save())
    }

    @Test fun `the screen is forgotten when the user moves on or waits`() {
        HeldScreen.hold(screen)
        phone.dropScreenshot()
        assertNull(HeldScreen.take())
        HeldScreen.hold(screen)
        ShadowSystemClock.advanceBy(Duration.ofMinutes(3))
        assertNull(HeldScreen.take())
    }

    @Test fun `speech goes on to the phone's own service, never to this app's`() {
        assertNull(realSpeechService(app))
        val packages = shadowOf(app.packageManager)
        for (name in listOf("com.example.speech", "com.google.android.tts", "com.google.android.googlequicksearchbox", app.packageName)) {
            val service = ComponentName(name, "$name.Speech")
            packages.addServiceIfNotPresent(service)
            packages.addIntentFilterForService(service, IntentFilter(RecognitionService.SERVICE_INTERFACE))
        }
        assertEquals("com.google.android.googlequicksearchbox", realSpeechService(app)?.packageName)
    }

    @Test fun `sharing lets the other app read the picture`() {
        HeldScreen.hold(screen)
        assertTrue(phone.sharePicture((save() as Screenshot.Saved).place))
        val chooser = shadowOf(app).nextStartedActivity
        val send = chooser.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)!!
        assertTrue(send.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
    }
}
