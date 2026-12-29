package com.automateandroid.phone

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flowOn

private const val DOWNLOAD_REQUEST_MILLIS = 60_000L
private const val SILENCE_MILLIS = 2_000L

/** [namesToExpect] makes those names easier to recognise. They are given only to offline speech. */
class AndroidSpeechInput(
    context: Context,
    private val namesToExpect: suspend () -> List<String> = { emptyList() },
) : SpeechInput {
    private val context = context.applicationContext

    override val offlineAvailable get() = SpeechRecognizer.isOnDeviceRecognitionAvailable(context)
    override val onlineAvailable get() = SpeechRecognizer.isRecognitionAvailable(context)
    override val canDownloadOffline
        get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && offlineAvailable

    override fun listen(offline: Boolean, language: String): Flow<SpeechEvent> = callbackFlow {
        val request = request(language)
            .putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, offline)
            // Leaves time to think of a name in the middle of a sentence. Some services ignore these.
            .putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, SILENCE_MILLIS)
            .putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, SILENCE_MILLIS)
        if (offline && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            request.putStringArrayListExtra(RecognizerIntent.EXTRA_BIASING_STRINGS, ArrayList(namesToExpect()))
        }
        val recognizer = if (offline) {
            SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
        } else {
            SpeechRecognizer.createSpeechRecognizer(context)
        }
        recognizer.setRecognitionListener(object : RecognitionListener {
            override fun onPartialResults(partialResults: Bundle) {
                partialResults.sentences().firstOrNull()?.let { trySend(SpeechEvent.Partial(it)) }
            }

            override fun onResults(results: Bundle) {
                val heard = results.sentences()
                trySend(if (heard.isEmpty()) SpeechEvent.Failed(SpeechProblem.NothingHeard) else SpeechEvent.Heard(heard))
                close()
            }

            override fun onError(error: Int) {
                trySend(SpeechEvent.Failed(speechProblem(error, offline)))
                close()
            }

            override fun onReadyForSpeech(params: Bundle?) {
                trySend(SpeechEvent.Ready)
            }

            override fun onRmsChanged(rmsdB: Float) {
                trySend(SpeechEvent.Level(loudness(rmsdB)))
            }

            override fun onBeginningOfSpeech() = Unit
            override fun onBufferReceived(buffer: ByteArray?) = Unit
            override fun onEndOfSpeech() = Unit
            override fun onEvent(eventType: Int, params: Bundle?) = Unit
        })
        recognizer.startListening(request)
        awaitClose { recognizer.destroy() }
    }.flowOn(Dispatchers.Main.immediate) // The recognizer may only be used on the main thread.

    override fun downloadOffline(language: String) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        val recognizer = SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
        recognizer.triggerModelDownload(request(language))
        // Closing it straight away would drop the request before the service has received it.
        Handler(Looper.getMainLooper()).postDelayed(recognizer::destroy, DOWNLOAD_REQUEST_MILLIS)
    }

    private fun request(language: String) = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
        .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        .putExtra(RecognizerIntent.EXTRA_LANGUAGE, language)
        .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 10)

    private fun Bundle.sentences() =
        getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty().filter { it.isNotBlank() }
}

/** Speech services report about -2 for silence and 10 for a loud voice. */
internal fun loudness(decibels: Float) = ((decibels + 2) / 12).coerceIn(0f, 1f)

/** [error] is one of the SpeechRecognizer error numbers. */
internal fun speechProblem(error: Int, offline: Boolean): SpeechProblem = when (error) {
    SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> SpeechProblem.NothingHeard
    SpeechRecognizer.ERROR_AUDIO,
    SpeechRecognizer.ERROR_RECOGNIZER_BUSY,
    SpeechRecognizer.ERROR_TOO_MANY_REQUESTS,
    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS,
    -> SpeechProblem.Unavailable
    // Phones report a missing offline language in several ways, so anything else means that.
    else -> when {
        offline -> SpeechProblem.OfflineNotReady
        error == SpeechRecognizer.ERROR_NETWORK || error == SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
            SpeechProblem.NoConnection
        else -> SpeechProblem.Unavailable
    }
}
