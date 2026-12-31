package com.automateandroid.phone

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.telecom.PhoneAccountHandle
import android.telecom.TelecomManager
import android.telephony.SubscriptionManager
import android.telephony.TelephonyManager

/** For [PhoneControl.callSim]: the phone uses its own setting, or asks. */
const val PHONE_DECIDES = 0

/** Remembers which SIM calls go through. SIM 1 unless the user picks another. */
internal class Sims(private val context: Context) {
    private val store = context.getSharedPreferences("calls", Context.MODE_PRIVATE)

    var chosen: Int
        get() = store.getInt("sim", 1)
        set(value) = store.edit().putInt("sim", value).apply()

    /** The chosen SIM as the phone's call service knows it. Null leaves the choice to the phone, for example when that slot is empty. */
    @SuppressLint("MissingPermission")
    fun account(): PhoneAccountHandle? {
        val allowed = context.checkSelfPermission(Manifest.permission.READ_PHONE_STATE) == PackageManager.PERMISSION_GRANTED
        if (chosen == PHONE_DECIDES || !allowed) return null
        return try {
            val sim = context.getSystemService(SubscriptionManager::class.java).getActiveSubscriptionInfoForSimSlotIndex(chosen - 1) ?: return null
            val phone = context.getSystemService(TelephonyManager::class.java)
            context.getSystemService(TelecomManager::class.java).callCapablePhoneAccounts.find { phone.getSubscriptionId(it) == sim.subscriptionId }
        } catch (_: SecurityException) {
            null
        } catch (_: UnsupportedOperationException) {
            // A device without a SIM.
            null
        }
    }
}
