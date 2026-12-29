package com.automateandroid

import com.automateandroid.phone.Speaker

/** Speaks at once and keeps what it said. */
class FakeSpeaker : Speaker {
    val said = mutableListOf<String>()

    override suspend fun speak(text: String, language: String): Boolean {
        said += text
        return true
    }
}
