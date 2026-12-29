package com.automateandroid.home

import android.app.Activity
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import com.automateandroid.phone.AssistantService

/** Long enough for the Quick Settings panel to slide away, so that it is not in the picture. */
private const val PANEL_MILLIS = 700L

/**
 * Opened by the Quick Settings button. It shows nothing itself, so the app below stays on the screen
 * while Android takes the picture for the assistant.
 */
class CallUpActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Handler(Looper.getMainLooper()).postDelayed(::callUp, if (AssistantService.isOn(this)) PANEL_MILLIS else 0)
    }

    private fun callUp() {
        if (!AssistantService.callUp()) startActivity(HomeActivity.listenIntent(this))
        finish()
    }
}
