package com.automateandroid.home

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.automateandroid.look.JarvisTheme
import com.automateandroid.action.People
import com.automateandroid.action.Places
import com.automateandroid.action.Playlists
import com.automateandroid.voice.Lessons
import com.automateandroid.voice.StoredVoiceSettings
import com.automateandroid.claude.StoredClaudeSettings
import com.automateandroid.phone.AndroidPhoneControl
import com.automateandroid.phone.AndroidSpeaker
import com.automateandroid.phone.AndroidSpeechInput
import com.automateandroid.phone.OPEN_CAR_MODE
import com.automateandroid.phone.RUN_REMINDER_COMMAND

class HomeActivity : ComponentActivity() {
    private val phone by lazy { AndroidPhoneControl(this) }

    private val speaker by lazy { AndroidSpeaker(this) }

    /** Goes up each time the home button is pressed while this screen is already open. */
    private var homePresses by mutableIntStateOf(0)

    /** Goes up each time the app is opened to listen, by the assistant shortcut or the Quick Settings button. */
    private var listenRequests by mutableIntStateOf(0)

    /** Goes up each time the notification about the car is tapped. */
    private var carRequests by mutableIntStateOf(0)

    private var fromReminder by mutableStateOf<ReminderRequest?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // The look is always dark, so the clock and battery at the top are always light.
        enableEdgeToEdge(SystemBarStyle.dark(Color.TRANSPARENT), SystemBarStyle.dark(Color.TRANSPARENT))
        val speech = AndroidSpeechInput(this, { StoredVoiceSettings(this).namesOnline }, ::namesToExpect)
        val claude = StoredClaudeSettings(applicationContext)
        // Not again when the phone only rebuilds the screen, for example after turning it.
        if (savedInstanceState == null && intent.asksToListen()) listenRequests++
        if (savedInstanceState == null && intent.action == OPEN_CAR_MODE) carRequests++
        if (savedInstanceState == null) fromReminder = intent.reminderRequest()
        setContent {
            JarvisTheme { HomeScreen(phone, speech, claude, homePresses, listenRequests, speaker, fromReminder, onRestored = ::recreate, carRequests) }
        }
    }

    /** The user's own names come first, because a speech service may read only part of a long list. */
    private suspend fun namesToExpect(): List<String> =
        (People(this).all.map { it.name } + Places(this).all.map { it.name } + Playlists(this).all.map { it.name } +
            Lessons(this).all.map { it.meant } + phone.namesToExpect()).distinct()

    override fun onResume() {
        super.onResume()
        // Opening the reminder, or unlocking the phone onto this screen, is answer enough.
        phone.silenceReminder()
    }

    override fun onStop() {
        super.onStop()
        phone.dropScreenshot()
    }

    override fun onDestroy() {
        speaker.close()
        super.onDestroy()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        homePresses++
        if (intent.asksToListen()) listenRequests++
        if (intent.action == OPEN_CAR_MODE) carRequests++
        fromReminder = intent.reminderRequest()
    }

    private fun Intent.reminderRequest(): ReminderRequest? =
        if (action == RUN_REMINDER_COMMAND) ReminderRequest(getLongExtra("id", 0), getStringExtra("command").orEmpty()) else null

    private fun Intent.asksToListen() = action == Intent.ACTION_ASSIST || action == ACTION_LISTEN

    companion object {
        private const val ACTION_LISTEN = "com.automateandroid.LISTEN"

        fun listenIntent(context: Context): Intent =
            Intent(ACTION_LISTEN, null, context, HomeActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
}
