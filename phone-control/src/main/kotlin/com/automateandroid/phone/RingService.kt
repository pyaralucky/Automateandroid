package com.automateandroid.phone

import android.annotation.SuppressLint
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.Ringtone
import android.media.RingtoneManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

private const val RING_MILLIS = 30_000L

/**
 * Rings for one reminder with the phone's alarm sound and alarm volume. It makes the sound itself
 * because phones often mute the notifications of an app they do not know.
 */
class RingService : Service() {
    private val handler = Handler(Looper.getMainLooper())
    private val asAlarm = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ALARM)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
        .build()
    private var ringing: Reminder? = null
    private var sound: Ringtone? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent, flags: Int, startId: Int): Int {
        // A second reminder takes over the sound, and the first one stays as a notification.
        finish(keep = true)
        current = this
        val reminder = Reminder(intent.getLongExtra("id", 0), intent.getStringExtra("text").orEmpty(), intent.getLongExtra("time", 0))
        val notification = Reminders(applicationContext).notification(reminder, rings = true)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(reminder.id.toInt(), notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SYSTEM_EXEMPTED)
        } else {
            startForeground(reminder.id.toInt(), notification)
        }
        ringing = reminder
        ring()
        handler.postDelayed({ end(keep = true) }, RING_MILLIS)
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        finish(keep = true)
        current = null
    }

    private fun end(keep: Boolean) {
        finish(keep)
        stopSelf()
    }

    private fun ring() {
        val address = listOf(RingtoneManager.TYPE_ALARM, RingtoneManager.TYPE_RINGTONE, RingtoneManager.TYPE_NOTIFICATION)
            .firstNotNullOfOrNull { RingtoneManager.getActualDefaultRingtoneUri(this, it) }
        sound = address?.let { RingtoneManager.getRingtone(this, it) }?.apply {
            audioAttributes = asAlarm
            isLooping = true
            play()
        }
        val pattern = VibrationEffect.createWaveform(longArrayOf(0, 600, 600), 0)
        @Suppress("DEPRECATION") // The newer way does not exist before Android 13.
        vibrator().vibrate(pattern, asAlarm)
    }

    /** Ends the sound. With [keep] the reminder stays as a notification. */
    private fun finish(keep: Boolean) {
        val reminder = ringing ?: return
        ringing = null
        handler.removeCallbacksAndMessages(null)
        sound?.stop()
        sound = null
        vibrator().cancel()
        stopForeground(if (keep) STOP_FOREGROUND_DETACH else STOP_FOREGROUND_REMOVE)
        if (keep) Reminders(applicationContext).keepAfterRinging(reminder)
    }

    private fun vibrator(): Vibrator = getSystemService(VibratorManager::class.java).defaultVibrator

    companion object {
        /** False if the phone does not allow it now. */
        internal fun start(context: Context, reminder: Reminder): Boolean = try {
            context.startForegroundService(
                Intent(context, RingService::class.java)
                    .putExtra("id", reminder.id).putExtra("text", reminder.text).putExtra("time", reminder.time),
            )
            true
        } catch (_: IllegalStateException) {
            false
        }

        /** The one that is running. Used on the main thread only. */
        @SuppressLint("StaticFieldLeak") // Cleared when the service ends.
        private var current: RingService? = null

        /** The user has dealt with the reminder [id]. Another one may go on ringing. */
        internal fun dismiss(id: Long) {
            current?.takeIf { it.ringing?.id == id }?.end(keep = false)
        }

        /** Ends the sound, but leaves the reminder to be read. */
        internal fun silence() {
            current?.end(keep = true)
        }
    }
}
