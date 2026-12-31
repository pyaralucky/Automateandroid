package com.automateandroid

import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.net.Uri
import com.automateandroid.home.app
import com.automateandroid.phone.BatteryState
import com.automateandroid.phone.CalendarEvent
import com.automateandroid.phone.Car
import com.automateandroid.phone.InstalledApp
import com.automateandroid.phone.MediaKey
import com.automateandroid.phone.MissedCall
import com.automateandroid.phone.PHONE_DECIDES
import com.automateandroid.phone.PairedDevice
import com.automateandroid.phone.PhoneControl
import com.automateandroid.phone.PhoneEntry
import com.automateandroid.phone.Reminder
import com.automateandroid.phone.ReminderButton
import com.automateandroid.phone.ReminderStyle
import com.automateandroid.phone.Repeat
import com.automateandroid.phone.Screenshot
import com.automateandroid.phone.SmsResult
import com.automateandroid.phone.SystemPage
import com.automateandroid.phone.WhatsAppResult
import com.automateandroid.phone.Whereabouts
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
    override var callSim = PHONE_DECIDES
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
    var hasTimers = true
    var brightnessAllowed = true
    override fun startTimer(seconds: Int) = hasTimers && log.add("timer $seconds")
    override fun showTimers() = log.add("timers")
    override fun setTorch(on: Boolean) = log.add("torch $on")
    override var volume = 40
    override fun mute(on: Boolean) {
        log.add("mute $on")
    }
    override var brightness = 40
    override fun canSetBrightness() = brightnessAllowed
    override fun openBrightnessPermission() = log.add("brightness permission")
    override fun pressMediaKey(key: MediaKey) {
        log.add("music $key")
    }
    override fun play(what: String, packageName: String?) = log.add("play $what in $packageName")
    override fun openMusicLink(link: String) = log.add("link $link")
    override fun dial(number: String) = log.add("dial $number")
    var place: Whereabouts? = null
    override suspend fun whereabouts() = place
    override fun battery() = BatteryState(64, charging = true)
    var screenshot: Screenshot = Screenshot.NoScreen
    override suspend fun saveScreenshot() = screenshot
    override fun dropScreenshot() = Unit
    override fun sharePicture(place: Uri) = log.add("share $place")
    override fun openSystemPage(page: SystemPage) = log.add("page $page")
    override fun navigate(place: String) = log.add("navigate $place")
    var paired: List<PairedDevice>? = null
    var car: Car? = null
    override fun canSeePairedDevices() = paired != null
    override fun pairedDevices() = paired.orEmpty()
    override fun car() = car
    override fun chooseCar(device: PairedDevice?) {
        car = device?.let { Car(it, connected = false, noticed = 0) }
    }
    val reminders = mutableListOf<Reminder>()
    var showsReminders = true
    val events = mutableMapOf<LocalDate, List<CalendarEvent>>()

    override fun reminders() = reminders.sortedBy { it.time }
    private var lastId = 0L
    override fun addReminder(text: String, time: Long, repeat: Repeat?, buttons: List<ReminderButton>, group: String, style: ReminderStyle) {
        reminders += Reminder(++lastId, text, time, repeat, buttons, group, style = style)
    }
    override fun closeReminder(id: Long) {
        log.add("close reminder $id")
    }
    override fun deleteReminder(id: Long) {
        reminders.removeAll { it.id == id }
    }
    override var remindersRing = true
    var restored: String? = null
    override fun exportReminders() = "all reminders"
    override fun restoreReminders(saved: String) {
        restored = saved
    }
    override fun silenceReminder() = Unit
    override fun canShowReminders() = showsReminders
    override suspend fun calendarEvents(day: LocalDate) = events[day].orEmpty()
    var missed = emptyList<MissedCall>()
    override suspend fun missedCalls() = missed
    override fun openCallHistory() = log.add("call history")
    var assistant = false
    override fun isAssistant() = assistant
    override fun openAssistantSettings() = log.add("assistant settings")
    override fun isDefaultHome() = home
    override fun openHomeAppSettings() = log.add("home settings")
}
