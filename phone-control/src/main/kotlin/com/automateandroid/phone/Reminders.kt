package com.automateandroid.phone

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/** For reminders that only notify. The phone plays its usual notification sound. */
private const val QUIET_CHANNEL = "reminders"

/** For reminders that ring. [RingService] makes the sound, so the channel itself has none. */
private const val RING_CHANNEL = "ringing_reminders"
private const val SHOW = "com.automateandroid.SHOW_REMINDER"
private const val SNOOZE = "com.automateandroid.SNOOZE_REMINDER"
private const val STOP = "com.automateandroid.STOP_REMINDER"
private const val SNOOZE_MILLIS = 10 * 60 * 1000L

/** Keeps the reminders on the phone and shows each one as a notification when its time comes. */
internal class Reminders(private val context: Context) {
    private val store = context.getSharedPreferences("reminders", Context.MODE_PRIVATE)
    private val alarms = context.getSystemService(AlarmManager::class.java)
    private val notifications = context.getSystemService(NotificationManager::class.java)

    /** Rings like an alarm, also when the phone is on silent. Otherwise it is an ordinary notification. */
    var ringAloud: Boolean
        get() = store.getBoolean("ring_aloud", true)
        set(value) = store.edit().putBoolean("ring_aloud", value).apply()

    fun all(): List<Reminder> = try {
        val json = JSONArray(store.getString("reminders", null) ?: "[]")
        List(json.length()) { index ->
            json.getJSONObject(index).let { Reminder(it.getLong("id"), it.getString("text"), it.getLong("time")) }
        }
    } catch (_: JSONException) {
        emptyList()
    }

    fun add(text: String, time: Long) {
        // Never used twice, so a reminder cannot replace the notification of an earlier one.
        val id = store.getLong("next_id", 1)
        store.edit().putLong("next_id", id + 1).apply()
        val reminder = Reminder(id, text, time)
        save(all() + reminder)
        schedule(reminder)
    }

    fun delete(id: Long) {
        save(all().filter { it.id != id })
        alarms.cancel(broadcast(SHOW, id))
    }

    fun canShow(): Boolean {
        val channel = if (ringAloud) RING_CHANNEL else QUIET_CHANNEL
        return notifications.areNotificationsEnabled() &&
            notifications.getNotificationChannel(channel)?.importance != NotificationManager.IMPORTANCE_NONE
    }

    /** After a restart the phone has forgotten every alarm. One that is overdue then shows at once. */
    fun scheduleAll() = all().forEach(::schedule)

    fun show(id: Long) {
        val reminder = all().find { it.id == id } ?: return
        // It stays in the list if it cannot be shown, so that it is not lost.
        if (!canShow()) return
        if (!ringAloud || !RingService.start(context, reminder)) {
            notifications.notify(id.toInt(), notification(reminder, rings = false))
        }
        save(all().filter { it.id != id })
    }

    fun snooze(id: Long, text: String) {
        stop(id)
        add(text, System.currentTimeMillis() + SNOOZE_MILLIS)
    }

    fun stop(id: Long) {
        RingService.dismiss(id)
        notifications.cancel(id.toInt())
    }

    /** Puts the reminder back without its Stop button, once it has rung long enough. */
    fun keepAfterRinging(reminder: Reminder) =
        notifications.notify(reminder.id.toInt(), notification(reminder, rings = true, ringing = false))

    fun notification(reminder: Reminder, rings: Boolean, ringing: Boolean = rings): Notification {
        val channel = if (rings) {
            NotificationChannel(RING_CHANNEL, context.getString(R.string.ringing_reminders), NotificationManager.IMPORTANCE_HIGH)
                .apply { setSound(null, null) }
        } else {
            NotificationChannel(QUIET_CHANNEL, context.getString(R.string.reminders), NotificationManager.IMPORTANCE_HIGH)
        }
        notifications.createNotificationChannel(channel)
        val stop = broadcast(STOP, reminder.id)
        val snooze = Notification.Action.Builder(
            null,
            context.getString(R.string.snooze),
            broadcast(SNOOZE, reminder.id, reminder.text),
        ).build()
        return Notification.Builder(context, channel.id)
            .setSmallIcon(R.drawable.ic_reminder)
            .setContentTitle(reminder.text)
            .setContentText(context.getString(R.string.reminder))
            .setStyle(Notification.BigTextStyle().bigText(context.getString(R.string.reminder)))
            .setCategory(Notification.CATEGORY_REMINDER)
            // On a locked phone the user's own setting decides whether the text shows.
            .setVisibility(Notification.VISIBILITY_PRIVATE)
            .setWhen(reminder.time)
            .setShowWhen(true)
            .setAutoCancel(true)
            .setContentIntent(openApp())
            .setOnlyAlertOnce(true)
            .setDeleteIntent(stop)
            .apply {
                if (ringing) addAction(Notification.Action.Builder(null, context.getString(R.string.stop), stop).build())
                // Otherwise the phone may hold it back for ten seconds.
                if (ringing) setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE)
            }
            .addAction(snooze)
            .build()
    }

    private fun schedule(reminder: Reminder) {
        val show = broadcast(SHOW, reminder.id)
        if (alarms.canScheduleExactAlarms()) {
            // The kind clock apps use, which the phone does not delay to save battery.
            alarms.setAlarmClock(AlarmManager.AlarmClockInfo(reminder.time, openApp()), show)
        } else {
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, reminder.time, show)
        }
    }

    private fun save(reminders: List<Reminder>) {
        val json = JSONArray(
            reminders.sortedBy { it.time }.map { JSONObject().put("id", it.id).put("text", it.text).put("time", it.time) },
        )
        store.edit().putString("reminders", json.toString()).apply()
    }

    /** The address makes the request for each reminder a different one. */
    private fun broadcast(action: String, id: Long, text: String? = null): PendingIntent = PendingIntent.getBroadcast(
        context,
        0,
        Intent(action, Uri.parse("reminder:$id"), context, ReminderReceiver::class.java).putExtra("text", text),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun openApp(): PendingIntent? = context.packageManager.getLaunchIntentForPackage(context.packageName)?.let {
        PendingIntent.getActivity(context, 0, it, PendingIntent.FLAG_IMMUTABLE)
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val reminders = Reminders(context.applicationContext)
        val id = intent.data?.schemeSpecificPart?.toLongOrNull()
        when (intent.action) {
            SHOW -> if (id != null) reminders.show(id)
            SNOOZE -> if (id != null) reminders.snooze(id, intent.getStringExtra("text").orEmpty())
            STOP -> if (id != null) reminders.stop(id)
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED -> reminders.scheduleAll()
        }
    }
}
