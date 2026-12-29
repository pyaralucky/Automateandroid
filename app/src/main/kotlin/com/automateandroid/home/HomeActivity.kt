package com.automateandroid.home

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
import com.automateandroid.phone.AndroidSpeechInput

class HomeActivity : ComponentActivity() {
    /** Goes up each time the home button is pressed while this screen is already open. */
    private var homePresses by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val phone = AndroidPhoneControl(this)
        val speech = AndroidSpeechInput(this, phone::namesToExpect)
        val claude = StoredClaudeSettings(applicationContext)
        setContent {
            val colors = if (isSystemInDarkTheme()) dynamicDarkColorScheme(this) else dynamicLightColorScheme(this)
            MaterialTheme(colorScheme = colors) {
                HomeScreen(phone, speech, claude, homePresses)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        homePresses++
    }
}
