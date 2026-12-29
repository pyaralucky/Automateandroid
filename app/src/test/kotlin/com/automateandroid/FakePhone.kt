package com.automateandroid

import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import com.automateandroid.home.app
import com.automateandroid.phone.InstalledApp
import com.automateandroid.phone.PhoneControl
import com.automateandroid.phone.PhoneEntry
import com.automateandroid.phone.SmsResult
import com.automateandroid.phone.WhatsAppResult
import com.automateandroid.phone.matchContacts
import com.automateandroid.phone.similarContacts
import kotlinx.coroutines.flow.MutableStateFlow

/** Records what it was told to do in [log]. */
class FakePhone(private val contacts: List<PhoneEntry> = emptyList()) : PhoneControl {
    val apps = MutableStateFlow(listOf(app("Camera"), app("Maps")))
    val log = mutableListOf<String>()
    var home = false

    override fun installedApps() = apps
    override fun icon(app: InstalledApp) = ColorDrawable(Color.RED)
    override fun open(app: InstalledApp) = log.add("open ${app.label}")
    override fun openAppInfo(app: InstalledApp) = log.add("info ${app.label}")
    override fun openOwnAppInfo() = log.add("own info")
    override suspend fun findContacts(name: String) = matchContacts(contacts, name)
    override suspend fun findSimilarContacts(name: String) = similarContacts(contacts, name)
    override fun call(number: String) = log.add("call $number")
    override var canSendSms = true
    var smsResult = SmsResult.Sent
    var whatsAppResult = WhatsAppResult.Opened

    override suspend fun sendSms(number: String, text: String): SmsResult {
        log.add("sms $number: $text")
        return smsResult
    }

    override fun openSms(number: String, text: String) = log.add("messages app $number: $text")

    override fun openWhatsApp(number: String, text: String): WhatsAppResult {
        log.add("whatsapp $number: $text")
        return whatsAppResult
    }

    override fun setAlarm(hour: Int, minute: Int) = log.add("alarm %d:%02d".format(hour, minute))
    override fun navigate(place: String) = log.add("navigate $place")
    override fun isDefaultHome() = home
    override fun openHomeAppSettings() = log.add("home settings")
}
