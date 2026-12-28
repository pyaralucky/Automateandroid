package com.automateandroid.phone

import android.Manifest
import android.app.Application
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class AndroidCallTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()

    private fun startedBy(number: String): Intent {
        assertTrue(AndroidPhoneControl(app).call(number))
        return shadowOf(app).nextStartedActivity
    }

    @Test fun `with phone access it calls`() {
        shadowOf(app).grantPermissions(Manifest.permission.CALL_PHONE)
        val intent = startedBy("+91 98765 43210")
        assertEquals(Intent.ACTION_CALL, intent.action)
        assertEquals("+91 98765 43210", intent.data?.schemeSpecificPart)
    }

    @Test fun `without phone access it only opens the phone app`() {
        assertEquals(Intent.ACTION_DIAL, startedBy("111").action)
    }
}
