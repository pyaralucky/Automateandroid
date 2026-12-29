package com.automateandroid.phone

import android.Manifest
import android.app.AlarmManager
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.content.Intent
import android.os.Looper
import android.os.Vibrator
import androidx.test.core.app.ApplicationProvider
import java.time.Duration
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
    private fun ring() = receive(shadowOf(alarms.scheduledAlarms.first().operation).savedIntent)

    @Test fun `each reminder gets its own exact alarm and is shown once`() {
        phone.addReminder("call Ravi", later)
        phone.addReminder("pay rent", later + 1)
        assertEquals(listOf(later, later + 1), alarms.scheduledAlarms.map { it.triggerAtMs })
        assertTrue(alarms.scheduledAlarms.all { it.alarmClockInfo != null })
        ring()
        assertEquals("call Ravi", notifications.allNotifications.single().extras.getString(Notification.EXTRA_TITLE))
        assertEquals(listOf("pay rent"), phone.reminders().map { it.text })
        ring()
        assertEquals(1, notifications.allNotifications.size)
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
