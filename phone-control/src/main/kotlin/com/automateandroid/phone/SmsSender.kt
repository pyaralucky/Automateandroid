package com.automateandroid.phone

import android.app.Activity
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.telephony.SmsManager
import androidx.core.content.ContextCompat
import java.util.UUID
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.withTimeoutOrNull

private const val ANSWER_TIMEOUT_MILLIS = 60_000L

/** Sends one SMS, in parts if it is long, and waits for the network's answer about every part. */
internal class SmsSender(private val context: Context) {
    suspend fun send(number: String, text: String): SmsResult {
        val answers = Channel<Boolean>(Channel.UNLIMITED)
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                answers.trySend(resultCode == Activity.RESULT_OK)
            }
        }
        // Different for every message, so a late answer about an earlier one is never mixed in.
        val action = "${context.packageName}.SMS_SENT.${UUID.randomUUID()}"
        ContextCompat.registerReceiver(context, receiver, IntentFilter(action), ContextCompat.RECEIVER_NOT_EXPORTED)
        return try {
            val sms = context.getSystemService(SmsManager::class.java)
            val parts = sms.divideMessage(text)
            val answer = Intent(action).setPackage(context.packageName)
            val flags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_ONE_SHOT
            val sent = ArrayList(parts.indices.map { PendingIntent.getBroadcast(context, it, answer, flags) })
            sms.sendMultipartTextMessage(number, null, parts, sent, null)
            withTimeoutOrNull(ANSWER_TIMEOUT_MILLIS) {
                val allSent = parts.map { answers.receive() }.all { it }
                if (allSent) SmsResult.Sent else SmsResult.Failed
            } ?: SmsResult.Unknown
        } catch (_: SecurityException) {
            SmsResult.Failed
        } catch (_: IllegalArgumentException) {
            SmsResult.Failed // The number or the text was empty.
        } catch (_: UnsupportedOperationException) {
            SmsResult.Failed // This device has no SMS.
        } finally {
            context.unregisterReceiver(receiver)
        }
    }
}
