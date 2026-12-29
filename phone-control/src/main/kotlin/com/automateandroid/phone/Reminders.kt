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
/** Opens the app to carry out the command of a reminder's button. */
const val RUN_REMINDER_COMMAND = "com.automateandroid.RUN_COMMAND"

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
        List(json.length()) { json.getJSONObject(it).toReminder() }
    } catch (_: JSONException) {
        emptyList()
    }

    fun add(text: String, time: Long, repeat: Repeat? = null, buttons: List<ReminderButton> = emptyList(), group: String = "") {
        // Never used twice, so a reminder cannot replace the notification of an earlier one.
        val id = store.getLong("next_id", 1)
        store.edit().putLong("next_id", id + 1).apply()
        val reminder = Reminder(id, text, time, repeat, buttons, group)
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
        val next = if (reminder.repeat == null) null else reminder.after(maxOf(System.currentTimeMillis(), reminder.time))?.let { reminder.copy(time = it) }
        // It stays in the list if it cannot be shown, so that it is not lost.
        if (!canShow() && next == null) return
        if (canShow()) present(reminder)
        save(all().filter { it.id != id } + listOfNotNull(next))
        if (next != null) schedule(next)
    }

    private fun present(reminder: Reminder) {
        if (!ringAloud || !RingService.start(context, reminder)) {
            notifications.notify(reminder.id.toInt(), notification(reminder, rings = false))
        }
    }

    /** Shows [reminder] once more. One that repeats also goes on as before. */
    fun snooze(reminder: Reminder) {
        stop(reminder.id)
        add(reminder.text, System.currentTimeMillis() + SNOOZE_MILLIS, buttons = reminder.buttons)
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
            broadcast(SNOOZE, reminder.id, reminder),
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
            // A notification has room for three buttons, so the later ones may be left out.
            .apply {
                reminder.buttons.forEachIndexed { place, button ->
                    addAction(Notification.Action.Builder(null, button.label, run(reminder.id, place, button.command)).build())
                }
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
        val json = JSONArray(reminders.sortedBy { it.time }.map { it.toJson() })
        store.edit().putString("reminders", json.toString()).apply()
    }

    /** The address makes the request for each reminder a different one. */
    private fun broadcast(action: String, id: Long, reminder: Reminder? = null): PendingIntent = PendingIntent.getBroadcast(
        context,
        0,
        Intent(action, Uri.parse("reminder:$id"), context, ReminderReceiver::class.java).putExtra("reminder", reminder?.toJson()?.toString()),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun run(id: Long, place: Int, command: String): PendingIntent? =
        context.packageManager.getLaunchIntentForPackage(context.packageName)?.let {
            it.setAction(RUN_REMINDER_COMMAND).putExtra("command", command).putExtra("id", id)
            // The number makes the request for each button a different one.
            val number = (id * 10 + place).toInt()
            PendingIntent.getActivity(context, number, it, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        }

    private fun openApp(): PendingIntent? = context.packageManager.getLaunchIntentForPackage(context.packageName)?.let {
        PendingIntent.getActivity(context, 0, it, PendingIntent.FLAG_IMMUTABLE)
    }
}

private fun Reminder.toJson(): JSONObject = JSONObject()
    .put("id", id).put("text", text).put("time", time).put("start", start).put("group", group)
    .put("repeat", repeat?.name)
    .put("buttons", JSONArray(buttons.map { JSONObject().put("label", it.label).put("command", it.command) }))

/** Ones saved by an older version have only the first three fields. */
private fun JSONObject.toReminder(): Reminder {
    val buttons = optJSONArray("buttons") ?: JSONArray()
    return Reminder(
        getLong("id"),
        getString("text"),
        getLong("time"),
        Repeat.entries.find { it.name == optString("repeat") },
        List(buttons.length()) { place -> buttons.getJSONObject(place).let { ReminderButton(it.getString("label"), it.getString("command")) } },
        optString("group"),
        optLong("start", getLong("time")),
    )
}

internal fun Intent.putReminder(reminder: Reminder): Intent = putExtra("reminder", reminder.toJson().toString())

internal fun Intent.reminder(): Reminder? = getStringExtra("reminder")?.let { JSONObject(it).toReminder() }

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val reminders = Reminders(context.applicationContext)
        val id = intent.data?.schemeSpecificPart?.toLongOrNull()
        when (intent.action) {
            SHOW -> if (id != null) reminders.show(id)
            SNOOZE -> intent.reminder()?.let(reminders::snooze)
            STOP -> if (id != null) reminders.stop(id)
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED -> reminders.scheduleAll()
        }
    }
}
