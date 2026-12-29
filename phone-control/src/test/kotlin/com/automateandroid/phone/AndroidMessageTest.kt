package com.automateandroid.phone

import android.app.Activity
import android.app.Application
import android.content.Intent
import android.os.Looper
import android.telephony.SmsManager
import android.telephony.TelephonyManager
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadows.ShadowSmsManager

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [31], shadows = [SplittingSmsManager::class])
class AndroidMessageTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val phone = AndroidPhoneControl(app)

    @Before fun indianSim() = shadowOf(app.getSystemService(TelephonyManager::class.java)).setSimCountryIso("in")

    private val started: Intent? get() = shadowOf(app).nextStartedActivity

    @Test fun `WhatsApp gets the country code and the exact message`() {
        for (number in listOf("098765 43210", "98765 43210", "+91 98765-43210")) {
            assertEquals(WhatsAppResult.Opened, phone.openWhatsApp(number, "Late & sorry? 100%"))
            val intent = started!!
            assertEquals("com.whatsapp", intent.`package`)
            assertEquals("https://wa.me/919876543210", intent.data.toString().substringBefore("?"))
            assertEquals("Late & sorry? 100%", intent.data!!.getQueryParameter("text"))
        }
    }

    @Test fun `a foreign number keeps its own country code`() {
        phone.openWhatsApp("+44 20 7946 0958", "")
        assertEquals("https://wa.me/442079460958", started!!.data.toString())
    }

    @Test fun `WhatsApp is not opened for a short number`() {
        assertEquals(WhatsAppResult.NumberNotComplete, phone.openWhatsApp("112", "hi"))
        assertNull(started)
    }

    @Test fun `the messages app gets the number and message`() {
        phone.openSms("+91 98765 43210", "hi")
        val intent = started!!
        assertEquals("+91 98765 43210", intent.data!!.schemeSpecificPart)
        assertEquals("hi", intent.getStringExtra("sms_body"))
    }

    /** Sends one message in which the network gives [answers], one for each part. */
    private fun send(text: String, vararg answers: Int): SmsResult = runBlocking {
        // Android gives an installed app this one by itself. The test tool does not.
        shadowOf(app).grantPermissions("${app.packageName}.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION")
        val result = async(Dispatchers.Unconfined, CoroutineStart.UNDISPATCHED) { phone.sendSms("111", text) }
        val sent = shadowOf(app.getSystemService(SmsManager::class.java)).lastSentMultipartTextMessageParams
        assertEquals("111", sent.destinationAddress)
        assertEquals(text, sent.parts.joinToString(""))
        assertEquals(answers.size, sent.sentIntents.size)
        answers.forEachIndexed { i, answer -> sent.sentIntents[i].send(answer) }
        shadowOf(Looper.getMainLooper()).idle()
        yield()
        result.await()
    }

    @Test fun `an accepted SMS is reported as sent`() = assertEquals(SmsResult.Sent, send("hi", Activity.RESULT_OK))

    @Test fun `a long SMS counts as sent only when every part was`() {
        val long = "a".repeat(200)
        assertEquals(SmsResult.Sent, send(long, Activity.RESULT_OK, Activity.RESULT_OK))
        assertEquals(SmsResult.Failed, send(long, Activity.RESULT_OK, SmsManager.RESULT_ERROR_NO_SERVICE))
    }

    @Test fun `a refused SMS is reported as failed`() =
        assertEquals(SmsResult.Failed, send("hi", SmsManager.RESULT_ERROR_NO_SERVICE))

    @Test
    @Config(sdk = [36], shadows = [ShadowSmsManager::class])
    fun `a device that cannot send SMS reports a failure`() {
        // The simulated Android 16 phone has no SMS service.
        assertEquals(SmsResult.Failed, runBlocking { phone.sendSms("111", "hi") })
    }
}

/** The simulated phone cannot split messages by itself. */
@Implements(SmsManager::class)
class SplittingSmsManager : ShadowSmsManager() {
    @Implementation
    fun divideMessage(text: String): ArrayList<String> = ArrayList(text.chunked(160))
}
