package com.automateandroid.phone

import android.app.Application
import android.provider.AlarmClock
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class AndroidIntentTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val phone = AndroidPhoneControl(app)

    @Test fun `the clock app gets the time and sets it without asking`() {
        phone.setAlarm(18, 5)
        val intent = shadowOf(app).nextStartedActivity
        assertEquals(AlarmClock.ACTION_SET_ALARM, intent.action)
        assertEquals(18, intent.getIntExtra(AlarmClock.EXTRA_HOUR, -1))
        assertEquals(5, intent.getIntExtra(AlarmClock.EXTRA_MINUTES, -1))
        assertTrue(intent.getBooleanExtra(AlarmClock.EXTRA_SKIP_UI, false))
    }

    @Test fun `the maps app gets the exact place`() {
        phone.navigate("Café & Bar, MG Road #5")
        val intent = shadowOf(app).nextStartedActivity
        assertEquals("com.google.android.apps.maps", intent.`package`)
        assertEquals("Café & Bar, MG Road #5", intent.data!!.getQueryParameter("destination"))
    }

    @Test fun `a saved maps link is opened as it is`() {
        phone.navigate("https://maps.app.goo.gl/abc")
        assertEquals("https://maps.app.goo.gl/abc", shadowOf(app).nextStartedActivity.dataString)
        phone.navigate("https://example.com/abc")
        assertEquals("https://example.com/abc", shadowOf(app).nextStartedActivity.data!!.getQueryParameter("destination"))
    }
}
