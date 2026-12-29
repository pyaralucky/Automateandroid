package com.automateandroid

import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import com.automateandroid.home.app
import com.automateandroid.phone.CalendarEvent
import com.automateandroid.phone.InstalledApp
import com.automateandroid.phone.PhoneControl
import com.automateandroid.phone.PhoneEntry
import com.automateandroid.phone.Reminder
import com.automateandroid.phone.SmsResult
import com.automateandroid.phone.WhatsAppResult
import com.automateandroid.phone.matchContacts
import com.automateandroid.phone.similarContacts
import java.time.LocalDate
import kotlinx.coroutines.flow.MutableStateFlow

/** Records what it was told to do in [log]. */
class FakePhone(private val contacts: List<PhoneEntry> = emptyList()) : PhoneControl {
    val apps = MutableStateFlow(listOf(app("Camera"), app("Maps")))
    val log = mutableListOf<String>()
    var home = false

    override fun installedApps() = apps
    override suspend fun icon(app: InstalledApp) = ColorDrawable(Color.RED)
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
    val reminders = mutableListOf<Reminder>()
    var showsReminders = true
    val events = mutableMapOf<LocalDate, List<CalendarEvent>>()

    override fun reminders() = reminders.sortedBy { it.time }
    override fun addReminder(text: String, time: Long) {
        reminders += Reminder(reminders.size + 1L, text, time)
    }
    override fun deleteReminder(id: Long) {
        reminders.removeAll { it.id == id }
    }
    override var remindersRing = true
    override fun silenceReminder() = Unit
    override fun canShowReminders() = showsReminders
    override suspend fun calendarEvents(day: LocalDate) = events[day].orEmpty()
    var assistant = false
    override fun isAssistant() = assistant
    override fun openAssistantSettings() = log.add("assistant settings")
    override fun isDefaultHome() = home
    override fun openHomeAppSettings() = log.add("home settings")
}
