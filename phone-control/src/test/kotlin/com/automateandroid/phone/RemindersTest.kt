package com.automateandroid.phone

import android.Manifest
import android.app.AlarmManager
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Intent
import android.content.IntentFilter
import android.os.Looper
import android.os.Vibrator
import androidx.test.core.app.ApplicationProvider
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowAlarmManager

@RunWith(RobolectricTestRunner::class)
class RemindersTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val phone = AndroidPhoneControl(app)
    private val alarms = shadowOf(app.getSystemService(AlarmManager::class.java))
    private val notifications = shadowOf(app.getSystemService(NotificationManager::class.java))
    private val later = System.currentTimeMillis() + 60_000

    @Before fun allow() {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        phone.remindersRing = false
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
    }

    private fun receive(intent: Intent) = ReminderReceiver().onReceive(app, intent)

    /** What the phone does when the time has come. */
    private fun ring(alarm: ShadowAlarmManager.ScheduledAlarm = alarms.scheduledAlarms.first()) {
        val intent = shadowOf(alarm.operation).savedIntent
        // One that has gone off is no longer set.
        app.getSystemService(AlarmManager::class.java).cancel(alarm.operation!!)
        receive(intent)
    }

    @Test fun `each reminder gets its own exact alarm and is shown once`() {
        phone.addReminder("call Ravi", later)
        phone.addReminder("pay rent", later + 1)
        assertEquals(listOf(later, later + 1), alarms.scheduledAlarms.map { it.triggerAtMs })
        assertTrue(alarms.scheduledAlarms.all { it.alarmClockInfo != null })
        val first = alarms.scheduledAlarms.first()
        ring(first)
        assertEquals("call Ravi", notifications.allNotifications.single().extras.getString(Notification.EXTRA_TITLE))
        assertEquals(listOf("pay rent"), phone.reminders().map { it.text })
        ring(first)
        assertEquals(1, notifications.allNotifications.size)
    }

    @Test fun `restored reminders replace the others and ring again`() {
        val hour = 3_600_000L
        val now = System.currentTimeMillis()
        phone.addReminder("missed", now - hour)
        phone.addReminder("walk", now - hour, Repeat.Daily, group = "health")
        phone.addReminder("call Ravi", later)
        val saved = phone.exportReminders()
        phone.reminders().forEach { phone.deleteReminder(it.id) }
        phone.addReminder("newer", later)
        phone.remindersRing = true
        phone.restoreReminders(saved)
        assertEquals(listOf("call Ravi", "walk"), phone.reminders().map { it.text })
        assertEquals(phone.reminders().map { it.time }, alarms.scheduledAlarms.map { it.triggerAtMs }.sorted())
        assertEquals("health", phone.reminders().last().group)
        assertFalse(phone.remindersRing)
        phone.restoreReminders("damaged")
        assertEquals(2, phone.reminders().size)
    }

    private fun day(text: String) = LocalDateTime.parse(text).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    @Test fun `a repeating reminder comes back, also when it could not be shown`() {
        phone.addReminder("walk", later, Repeat.Daily)
        ring()
        assertEquals("walk", notifications.allNotifications.single().extras.getString(Notification.EXTRA_TITLE))
        val next = phone.reminders().single()
        assertTrue(next.time > later)
        assertEquals(next.time, alarms.scheduledAlarms.last().triggerAtMs)
        notifications.setNotificationsEnabled(false)
        ring()
        assertEquals(1, phone.reminders().size)
        receive(shadowOf(notifications.allNotifications.single().actions.single().actionIntent).savedIntent)
        assertEquals(listOf(null, Repeat.Daily), phone.reminders().map { it.repeat })
    }

    @Test fun `each kind of repeat keeps its day`() {
        fun after(start: String, repeat: Repeat?, moment: String) =
            Reminder(1, "x", day(start), repeat).after(day(moment))?.let { LocalDateTime.ofInstant(Instant.ofEpochMilli(it), ZoneId.systemDefault()).toString() }
        assertEquals("2027-01-01T09:00", after("2027-01-01T09:00", null, "2026-12-29T09:00"))
        assertEquals(null, after("2027-01-01T09:00", null, "2027-01-01T09:00"))
        assertEquals("2027-01-02T09:00", after("2027-01-01T09:00", Repeat.Daily, "2027-01-01T09:00"))
        assertEquals("2027-01-04T09:00", after("2027-01-01T09:00", Repeat.Weekdays, "2027-01-01T09:00"))
        assertEquals("2027-01-15T09:00", after("2027-01-01T09:00", Repeat.Weekly, "2027-01-08T10:00"))
        assertEquals("2027-02-28T09:00", after("2027-01-31T09:00", Repeat.Monthly, "2027-01-31T09:00"))
        assertEquals("2027-03-31T09:00", after("2027-01-31T09:00", Repeat.Monthly, "2027-02-28T09:00"))
        assertEquals("2032-02-29T09:00", after("2028-02-29T09:00", Repeat.Yearly, "2031-03-01T09:00"))
        val weekly = Reminder(1, "x", day("2027-01-01T09:00"), Repeat.Weekly)
        assertEquals(day("2027-01-08T09:00"), weekly.timeOn(LocalDate.parse("2027-01-08")))
        assertEquals(null, weekly.timeOn(LocalDate.parse("2027-01-07")))
    }

    @Test fun `its buttons open the app with their command, also after ten minutes`() {
        val launcher = ComponentName(app, "Main")
        shadowOf(app.packageManager).addActivityIfNotPresent(launcher)
        shadowOf(app.packageManager).addIntentFilterForActivity(launcher, IntentFilter(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_LAUNCHER) })
        phone.addReminder("call Ravi", later, buttons = listOf(ReminderButton("Call", "call Ravi"), ReminderButton("Wish", "whatsapp Ravi: hi")))
        repeat(2) {
            ring(alarms.scheduledAlarms.last())
            val actions = notifications.allNotifications.single().actions
            assertEquals(listOf("Call", "Wish", "In 10 minutes"), actions.map { it.title.toString() })
            val opened = actions.take(2).map { shadowOf(it.actionIntent).savedIntent }
            assertEquals(listOf("call Ravi", "whatsapp Ravi: hi"), opened.map { it.getStringExtra("command") })
            assertTrue(opened.all { it.action == RUN_REMINDER_COMMAND && it.component == launcher })
            receive(shadowOf(actions.last().actionIntent).savedIntent)
        }
    }

    @Test fun `reminders saved by an older version are kept`() {
        app.getSharedPreferences("reminders", 0).edit().putString("reminders", """[{"id":1,"text":"pay rent","time":$later}]""").commit()
        assertEquals(listOf(Reminder(1, "pay rent", later)), phone.reminders())
    }

    @Test fun `a deleted reminder does not ring`() {
        phone.addReminder("call Ravi", later)
        phone.deleteReminder(phone.reminders().single().id)
        assertTrue(alarms.scheduledAlarms.isEmpty())
    }

    @Test fun `after a restart the alarms are set again`() {
        phone.addReminder("call Ravi", later)
        app.getSystemService(AlarmManager::class.java).cancel(alarms.scheduledAlarms.single().operation!!)
        assertTrue(alarms.scheduledAlarms.isEmpty())
        receive(Intent(Intent.ACTION_BOOT_COMPLETED))
        assertEquals(later, alarms.scheduledAlarms.single().triggerAtMs)
    }

    @Test fun `it can come back in ten minutes`() {
        phone.addReminder("call Ravi", later)
        ring()
        receive(shadowOf(notifications.allNotifications.single().actions.single().actionIntent).savedIntent)
        assertTrue(notifications.allNotifications.isEmpty())
        val again = phone.reminders().single()
        assertEquals("call Ravi", again.text)
        assertTrue(again.time - System.currentTimeMillis() in 590_000..600_000)
    }

    @Test fun `a reminder that cannot be shown is kept`() {
        phone.addReminder("call Ravi", later)
        notifications.setNotificationsEnabled(false)
        ring()
        assertEquals(1, phone.reminders().size)
    }

    private fun shown() = notifications.allNotifications.map { it.extras.getString(Notification.EXTRA_TITLE) }

    @Test fun `medicine comes back until it is done`() {
        phone.addReminder("BP tablet", later, Repeat.Daily, style = ReminderStyle.UntilDone)
        ring()
        assertEquals(listOf("Done"), actions())
        val (again, tomorrow) = phone.reminders()
        assertTrue(again.time - System.currentTimeMillis() in 590_000..600_000)
        assertEquals(Repeat.Daily, tomorrow.repeat)
        ring(alarms.scheduledAlarms.single { it.triggerAtMs == again.time })
        assertEquals("one notification, not two", listOf("BP tablet"), shown())
        assertEquals(listOf(2, 0), phone.reminders().map { it.tries })
        receive(shadowOf(notifications.allNotifications.single().actions.single().actionIntent).savedIntent)
        assertEquals(listOf(tomorrow), phone.reminders())
        assertEquals(listOf(tomorrow.time), alarms.scheduledAlarms.map { it.triggerAtMs })
        assertTrue(notifications.allNotifications.isEmpty())
    }

    @Test fun `medicine stops coming back after an hour, or when it is deleted`() {
        phone.addReminder("BP tablet", later, style = ReminderStyle.UntilDone)
        repeat(7) { ring() }
        assertTrue(phone.reminders().isEmpty())
        assertEquals(listOf("BP tablet"), shown())
        phone.addReminder("Vitamin", later, Repeat.Daily, style = ReminderStyle.UntilDone)
        ring()
        phone.deleteReminder(phone.reminders().last().id)
        assertTrue(phone.reminders().isEmpty())
        assertTrue(alarms.scheduledAlarms.isEmpty())
    }

    @Test fun `a quiet one never rings, and is left out when it is late`() {
        phone.remindersRing = true
        phone.addReminder("water", later, style = ReminderStyle.Quiet)
        ring()
        assertEquals(null, shadowOf(app).nextStartedService)
        assertEquals(listOf("water"), shown())
        phone.addReminder("old water", later - 3_600_000, Repeat.Daily, style = ReminderStyle.Quiet)
        ring()
        assertEquals(listOf("water"), shown())
        assertEquals(1, phone.reminders().size)
    }

    /** Starts the service the way the phone does after a reminder has asked for it. */
    private fun ringAloud(text: String) = Robolectric.buildService(RingService::class.java, run {
        phone.remindersRing = true
        phone.addReminder(text, later)
        ring()
        shadowOf(app).nextStartedService
    }).create().startCommand(0, 1)

    private fun actions() = notifications.allNotifications.single().actions.map { it.title.toString() }

    @Test fun `it rings on the alarm volume until it is stopped`() {
        val service = ringAloud("call Ravi").get()
        assertEquals("call Ravi", shadowOf(service).lastForegroundNotification.extras.getString(Notification.EXTRA_TITLE))
        assertEquals(listOf("Stop", "In 10 minutes"), actions())
        assertTrue(shadowOf(app.getSystemService(Vibrator::class.java)).isVibrating)
        receive(shadowOf(notifications.allNotifications.single().actions.first().actionIntent).savedIntent)
        assertTrue(shadowOf(service).isStoppedBySelf)
        assertFalse(shadowOf(app.getSystemService(Vibrator::class.java)).isVibrating)
        assertTrue(notifications.allNotifications.isEmpty())
    }

    @Test fun `after 30 seconds, or when the app is opened, it is quiet but can still be read`() {
        for (end in listOf({ shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(31)) }, { phone.silenceReminder() })) {
            val service = ringAloud("call Ravi")
            end()
            assertTrue(shadowOf(service.get()).isStoppedBySelf)
            assertFalse(shadowOf(app.getSystemService(Vibrator::class.java)).isVibrating)
            assertEquals(listOf("In 10 minutes"), actions())
            service.destroy()
            app.getSystemService(NotificationManager::class.java).cancelAll()
        }
    }

    @Test fun `asking for ten more minutes stops the sound`() {
        val service = ringAloud("call Ravi")
        receive(shadowOf(notifications.allNotifications.single().actions.last().actionIntent).savedIntent)
        assertTrue(shadowOf(service.get()).isStoppedBySelf)
        assertTrue(notifications.allNotifications.isEmpty())
        assertEquals(listOf("call Ravi"), phone.reminders().map { it.text })
    }
}
