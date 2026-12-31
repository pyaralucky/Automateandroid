package com.automateandroid.phone

import android.Manifest
import android.app.Application
import android.content.ComponentName
import android.content.Intent
import android.telecom.PhoneAccount
import android.telecom.PhoneAccountHandle
import android.telecom.TelecomManager
import android.telephony.SubscriptionManager
import android.telephony.TelephonyManager
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowSubscriptionManager.SubscriptionInfoBuilder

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

    /** SIM 1 has the number 7 inside the phone, and SIM 2 has 3. */
    private fun insertSims(vararg slots: Int): Map<Int, PhoneAccountHandle> {
        val ids = mapOf(1 to 7, 2 to 3)
        shadowOf(app.getSystemService(SubscriptionManager::class.java)).setActiveSubscriptionInfoList(
            slots.map { SubscriptionInfoBuilder.newBuilder().setId(ids.getValue(it)).setSimSlotIndex(it - 1).buildSubscriptionInfo() },
        )
        return slots.sortedDescending().associateWith { slot ->
            PhoneAccountHandle(ComponentName("com.android.phone", "Calls"), "sim$slot").also {
                val account = PhoneAccount.builder(it, "SIM $slot").setCapabilities(PhoneAccount.CAPABILITY_CALL_PROVIDER).build()
                // Only the phone itself can switch an account on.
                PhoneAccount::class.java.getMethod("setIsEnabled", Boolean::class.java).invoke(account, true)
                app.getSystemService(TelecomManager::class.java).registerPhoneAccount(account)
                shadowOf(app.getSystemService(TelephonyManager::class.java)).setPhoneAccountHandleSubscriptionId(it, ids.getValue(slot))
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun Intent.sim(): PhoneAccountHandle? = getParcelableExtra(TelecomManager.EXTRA_PHONE_ACCOUNT_HANDLE)

    @Test fun `calls go through SIM 1 until another is chosen`() {
        shadowOf(app).grantPermissions(Manifest.permission.CALL_PHONE, Manifest.permission.READ_PHONE_STATE)
        val sims = insertSims(1, 2)
        assertEquals(sims[1], startedBy("111").sim())
        AndroidPhoneControl(app).callSim = 2
        assertEquals(sims[2], startedBy("111").sim())
        AndroidPhoneControl(app).callSim = PHONE_DECIDES
        assertNull(startedBy("111").sim())
    }

    @Test fun `with an empty slot or without access the phone decides, and still calls`() {
        shadowOf(app).grantPermissions(Manifest.permission.CALL_PHONE)
        insertSims(1, 2)
        assertNull(startedBy("111").sim())
        shadowOf(app).grantPermissions(Manifest.permission.READ_PHONE_STATE)
        insertSims(2)
        val call = startedBy("111")
        assertNull(call.sim())
        assertEquals(Intent.ACTION_CALL, call.action)
    }
}
