package com.automateandroid.phone

import android.speech.SpeechRecognizer
import org.junit.Assert.assertEquals
import org.junit.Test

class SpeechProblemTest {
    @Test fun `loudness stays between 0 and 1`() {
        assertEquals(listOf(0f, 0.5f, 1f), listOf(-120f, 4f, 30f).map(::loudness))
    }

    @Test fun `silence is the same online and offline`() {
        assertEquals(SpeechProblem.NothingHeard, speechProblem(SpeechRecognizer.ERROR_NO_MATCH, offline = true))
        assertEquals(SpeechProblem.NothingHeard, speechProblem(SpeechRecognizer.ERROR_SPEECH_TIMEOUT, offline = false))
    }

    @Test fun `a missing language means offline speech is not ready`() {
        for (error in listOf(SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE, SpeechRecognizer.ERROR_NETWORK)) {
            assertEquals(SpeechProblem.OfflineNotReady, speechProblem(error, offline = true))
        }
    }

    @Test fun `online speech reports a lost connection`() {
        assertEquals(SpeechProblem.NoConnection, speechProblem(SpeechRecognizer.ERROR_NETWORK, offline = false))
    }

    @Test fun `a busy microphone never leads to online speech`() {
        assertEquals(SpeechProblem.Unavailable, speechProblem(SpeechRecognizer.ERROR_RECOGNIZER_BUSY, offline = true))
    }
}
