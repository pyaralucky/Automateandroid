package com.automateandroid.home

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import com.automateandroid.claude.StoredClaudeSettings
import com.automateandroid.phone.AndroidPhoneControl
import com.automateandroid.phone.AndroidSpeaker
import com.automateandroid.phone.AndroidSpeechInput

class HomeActivity : ComponentActivity() {
    private val phone by lazy { AndroidPhoneControl(this) }

    private val speaker by lazy { AndroidSpeaker(this) }

    /** Goes up each time the home button is pressed while this screen is already open. */
    private var homePresses by mutableIntStateOf(0)

    /** Goes up each time the app is opened to listen, by the assistant shortcut or the Quick Settings button. */
    private var listenRequests by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val speech = AndroidSpeechInput(this, phone::namesToExpect)
        val claude = StoredClaudeSettings(applicationContext)
        // Not again when the phone only rebuilds the screen, for example after turning it.
        if (savedInstanceState == null && intent.asksToListen()) listenRequests++
        setContent {
            val colors = if (isSystemInDarkTheme()) dynamicDarkColorScheme(this) else dynamicLightColorScheme(this)
            MaterialTheme(colorScheme = colors) {
                HomeScreen(phone, speech, claude, homePresses, listenRequests, speaker)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // Opening the reminder, or unlocking the phone onto this screen, is answer enough.
        phone.silenceReminder()
    }

    override fun onDestroy() {
        speaker.close()
        super.onDestroy()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        homePresses++
        if (intent.asksToListen()) listenRequests++
    }

    private fun Intent.asksToListen() = action == Intent.ACTION_ASSIST || action == ACTION_LISTEN

    companion object {
        private const val ACTION_LISTEN = "com.automateandroid.LISTEN"

        fun listenIntent(context: Context): Intent =
            Intent(ACTION_LISTEN, null, context, HomeActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
}
