package com.automateandroid.phone

import android.graphics.Bitmap
import android.graphics.drawable.Drawable
import android.net.Uri
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.flow.Flow

/** One icon in the app list. [profile] separates a normal app from its work or cloned copy. */
data class InstalledApp(
    val label: String,
    val packageName: String,
    val activityName: String,
    val profile: Long,
)

/** [Unknown] means the network has not answered, so the message may or may not have been sent. */
enum class SmsResult { Sent, Failed, Unknown }

enum class Repeat { Daily, Weekdays, Weekly, Monthly, Yearly }

/**
 * An [UntilDone] one comes back every ten minutes, for an hour at most, until the user taps Done.
 * A [Quiet] one never rings, and goes away by itself.
 */
enum class ReminderStyle { Normal, UntilDone, Quiet }

/** A button on a reminder. It opens this app with [command], which still asks before it calls or sends anything. */
data class ReminderButton(val label: String, val command: String)

/**
 * [time] is when it shows next. A repeating one is counted from [start], so that one for the 31st
 * comes back to the 31st after a shorter month. [group] names the list it was made from, if any.
 */
data class Reminder(
    val id: Long,
    val text: String,
    val time: Long,
    val repeat: Repeat? = null,
    val buttons: List<ReminderButton> = emptyList(),
    val group: String = "",
    val start: Long = time,
    val style: ReminderStyle = ReminderStyle.Normal,
    /** For one that has come back: the reminder it began with, and how often it has come back. */
    val origin: Long = 0,
    val tries: Int = 0,
) {
    /** The same for a reminder and those that came back from it, so that they share one notification. */
    val key: Long get() = if (origin == 0L) id else origin

    /** The first time it shows after [moment], or null if there is none. */
    fun after(moment: Long): Long? {
        if (time > moment) return time
        val zone = ZoneId.systemDefault()
        val first = Instant.ofEpochMilli(start).atZone(zone)
        val times = generateSequence(1L) { it + 1 }.map {
            when (repeat) {
                Repeat.Daily, Repeat.Weekdays -> first.plusDays(it)
                Repeat.Weekly -> first.plusWeeks(it)
                Repeat.Monthly -> first.plusMonths(it)
                Repeat.Yearly -> first.plusYears(it)
                null -> null
            }
        }
        return times.firstOrNull { next ->
            next == null || next.toInstant().toEpochMilli() > moment && (repeat != Repeat.Weekdays || next.dayOfWeek < DayOfWeek.SATURDAY)
        }?.toInstant()?.toEpochMilli()
    }

    /** When it shows on [day], or null if it does not. */
    fun timeOn(day: LocalDate): Long? {
        val zone = ZoneId.systemDefault()
        return after(day.atStartOfDay(zone).toInstant().toEpochMilli() - 1)
            ?.takeIf { Instant.ofEpochMilli(it).atZone(zone).toLocalDate() == day }
    }
}

/** Where the phone was at [time]. [accuracy] is in metres. */
data class Whereabouts(val latitude: Double, val longitude: Double, val accuracy: Float, val time: Long)

/** True for a link that opens a playlist or a song in a music app. */
fun isMusicLink(text: String): Boolean = musicLinks.any { text.startsWith(it, ignoreCase = true) } && text.none(Char::isWhitespace)

private val musicLinks = listOf(
    "https://open.spotify.com/", "https://spotify.link/", "https://music.youtube.com/", "https://www.youtube.com/", "https://youtube.com/", "https://youtu.be/",
)

/** [start] is null for an event that lasts all day. */
data class CalendarEvent(val title: String, val start: Long?, val place: String = "")

enum class WhatsAppResult { Opened, NotInstalled, NumberNotComplete }

sealed interface Screenshot {
    /** It is in the gallery, at [place]. */
    data class Saved(val place: Uri, val picture: Bitmap) : Screenshot

    /** This app was opened by itself, or the user or the app on the screen does not allow pictures. */
    data object NoScreen : Screenshot

    /** Only the phone's assistant is given the screen. */
    data object NotAssistant : Screenshot
    data object Failed : Screenshot
}

data class BatteryState(val percent: Int, val charging: Boolean)

enum class MediaKey { Play, Pause, Next, Previous }

enum class SystemPage { Wifi, Bluetooth, DoNotDisturb }

/**
 * Everything the assistant can do to the phone. The interface and the brain only use this type,
 * so another version, such as one for LineageOS, can replace [AndroidPhoneControl].
 */
interface PhoneControl {
    /** The apps that can be opened, sorted by name. Emits again when apps are added or removed. */
    fun installedApps(): Flow<List<InstalledApp>>

    /** Null if the app has just been removed. */
    suspend fun icon(app: InstalledApp): Drawable?

    /** False if the app could not be opened, for example because it was just removed. */
    fun open(app: InstalledApp): Boolean

    /** Opens the phone's settings page for this app, where it can be uninstalled. */
    fun openAppInfo(app: InstalledApp): Boolean

    /** Opens the settings page of this assistant, where its permissions can be changed. */
    fun openOwnAppInfo(): Boolean

    /** The numbers of every contact that matches [name]. Needs the contacts permission. */
    suspend fun findContacts(name: String): List<PhoneEntry>

    /** Contacts whose names sound like [name], for when none matches. Only guesses, so let the user pick. */
    suspend fun findSimilarContacts(name: String): List<PhoneEntry>

    /**
     * Calls [number] at once, so confirm with the user first. Without the phone permission it opens
     * the phone app with the number filled in instead.
     */
    fun call(number: String): Boolean

    /** The SIM that [call] uses: 1, 2 or [PHONE_DECIDES]. Without the phone state permission the phone decides. */
    var callSim: Int

    /** False in a build without the SMS permission. Then only [openSms] can be used. */
    val canSendSms: Boolean

    /**
     * Sends an SMS at once, so confirm with the user first. Needs the SMS permission. Returns when
     * the phone network has accepted or refused it. It never tries again by itself.
     */
    suspend fun sendSms(number: String, text: String): SmsResult

    /** Opens the phone's messages app with the SMS filled in, for the user to send. */
    fun openSms(number: String, text: String): Boolean

    /** Opens the WhatsApp chat with [text] filled in, for the user to send. */
    fun openWhatsApp(number: String, text: String): WhatsAppResult

    /** Sets an alarm in the phone's clock app. It rings the next time the clock shows this time. */
    fun setAlarm(hour: Int, minute: Int): Boolean

    /** Starts a timer in the phone's clock app. False if no clock app offers timers. */
    fun startTimer(seconds: Int): Boolean

    fun showTimers(): Boolean

    /** False if there is no torch, or another app is using the camera. */
    fun setTorch(on: Boolean): Boolean

    /** The volume of music and videos, from 0 to 100. The phone has only some steps, so read it back after a change. */
    var volume: Int

    fun mute(on: Boolean)

    /** The brightness of the screen, from 0 to 100. Setting it turns automatic brightness off and needs [canSetBrightness]. */
    var brightness: Int

    fun canSetBrightness(): Boolean

    /** Opens the phone's screen where the user can let this app change the brightness. */
    fun openBrightnessPermission(): Boolean

    /** Presses a key of the app that played last. Nothing says whether that app reacted. */
    fun pressMediaKey(key: MediaKey)

    /** Asks a music app to find and play [what]. Without [packageName] the phone picks the app or asks the user. */
    fun play(what: String, packageName: String? = null): Boolean

    /** Opens a link for which [isMusicLink] is true. The user may still have to press play. */
    fun openMusicLink(link: String): Boolean

    /** Opens the phone app with [number] filled in. The user starts the call there. */
    fun dial(number: String): Boolean

    /** Needs the location permission. Null if the phone cannot tell. May take some seconds. */
    suspend fun whereabouts(): Whereabouts?

    /** Null if the phone does not say. */
    fun battery(): BatteryState?

    /** Saves the screen that was showing when the user called up the assistant. */
    suspend fun saveScreenshot(): Screenshot

    /** Forgets that screen. For when the user has moved on. */
    fun dropScreenshot()

    /** Lets the user pick an app to send the picture at [place] with. */
    fun sharePicture(place: Uri): Boolean

    /** Opens a switch that Android leaves to the user. */
    fun openSystemPage(page: SystemPage): Boolean

    /** Opens the maps app with directions to [place]. The user starts the trip there. */
    fun navigate(place: String): Boolean

    /** False until the user lets this app see the paired Bluetooth devices. */
    fun canSeePairedDevices(): Boolean

    /** Empty while Bluetooth is off. */
    fun pairedDevices(): List<PairedDevice>

    /** Null if the user has not picked one. */
    fun car(): Car?

    /** When [device] connects, a notification offers car mode. Null ends that. */
    fun chooseCar(device: PairedDevice?)

    /** Reminders still to come, soonest first. */
    fun reminders(): List<Reminder>

    /** Shows [text] as a notification at [time], in milliseconds since 1970. Also works after a restart. */
    fun addReminder(
        text: String,
        time: Long,
        repeat: Repeat? = null,
        buttons: List<ReminderButton> = emptyList(),
        group: String = "",
        style: ReminderStyle = ReminderStyle.Normal,
    )

    /** Also one that came back from it. */
    fun deleteReminder(id: Long)

    /** All reminders as one text, for a backup. */
    fun exportReminders(): String

    /** Puts the reminders from [saved] in place of those on the phone. One-time reminders that have passed are left out. */
    fun restoreReminders(saved: String)

    /** Takes away the sound and the notification of a reminder that the user has dealt with. */
    fun closeReminder(id: Long)

    /** Reminders ring with the alarm sound and volume, also when the phone is on silent or vibrate. */
    var remindersRing: Boolean

    /** Ends the sound of a ringing reminder. It stays as a notification. */
    fun silenceReminder()

    /** False when the user has turned this app's notifications off, or not allowed them yet. */
    fun canShowReminders(): Boolean

    /** What the phone's calendars have for [day], in order. Needs the calendar permission. */
    suspend fun calendarEvents(day: LocalDate): List<CalendarEvent>

    /** The newest missed calls of the phone itself, not of apps such as WhatsApp. Needs the call log permission. */
    suspend fun missedCalls(): List<MissedCall>

    /** Opens the list of calls in the phone app. */
    fun openCallHistory(): Boolean

    /** The phone opens this app when the user calls up the assistant, for example with the power button. */
    fun isAssistant(): Boolean

    /** Opens the phone's own screen for choosing the assistant. */
    fun openAssistantSettings(): Boolean

    fun isDefaultHome(): Boolean

    /** Opens the phone's own screen for choosing the home app. */
    fun openHomeAppSettings(): Boolean
}
