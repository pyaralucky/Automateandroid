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

    @Test fun `offline status understands both ways of writing a language`() {
        fun status(installed: List<String>, pending: List<String> = emptyList(), supported: List<String> = emptyList()) =
            offlineStatus("en-IN", installed, pending, supported)
        assertEquals(OfflineStatus.Ready, status(listOf("en-US", "en_IN")))
        assertEquals(OfflineStatus.Downloading, status(listOf("en-US"), pending = listOf("en-IN")))
        assertEquals(OfflineStatus.NotDownloaded, status(listOf("en-US"), supported = listOf("en-IN")))
        assertEquals(OfflineStatus.NotOffered, status(listOf("en-US")))
        assertEquals(OfflineStatus.Unknown, status(emptyList()))
    }
}
