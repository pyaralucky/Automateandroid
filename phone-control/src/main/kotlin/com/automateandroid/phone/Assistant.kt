package com.automateandroid.phone

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.RemoteException
import android.service.voice.VoiceInteractionService
import android.service.voice.VoiceInteractionSession
import android.service.voice.VoiceInteractionSessionService
import android.speech.RecognitionListener
import android.speech.RecognitionService
import android.speech.SpeechRecognizer

private const val WAIT_FOR_SCREEN_MILLIS = 3_000L

/**
 * What makes this app a full assistant. Android then gives it a picture of the screen each time the
 * user calls it up. It uses neither Accessibility nor access to notifications.
 */
class AssistantService : VoiceInteractionService() {
    override fun onReady() {
        super.onReady()
        running = this
    }

    override fun onShutdown() {
        running = null
        super.onShutdown()
    }

    override fun onDestroy() {
        running = null
        super.onDestroy()
    }

    companion object {
        private var running: AssistantService? = null

        fun isOn(context: Context) = isActiveService(context, ComponentName(context, AssistantService::class.java))

        /** Calls up the assistant as the phone's own button does. False if this app is not the assistant. */
        fun callUp(): Boolean = running?.showSession(Bundle(), WHOLE_SCREEN) != null

        /** Android gives the picture only to an assistant that also asks for the text. This one never reads the text. */
        private const val WHOLE_SCREEN = VoiceInteractionSession.SHOW_WITH_ASSIST or VoiceInteractionSession.SHOW_WITH_SCREENSHOT
    }
}

class AssistantSessionService : VoiceInteractionSessionService() {
    override fun onNewSession(args: Bundle?): VoiceInteractionSession = AssistantSession(this)
}

/** Takes in the picture of the screen, then opens the app itself, listening. */
private class AssistantSession(context: Context) : VoiceInteractionSession(context) {
    private val main = Handler(Looper.getMainLooper())
    private val openAnyway = Runnable(::open)

    override fun onCreate() {
        super.onCreate()
        // The app has its own screen, and anything drawn here could end up in the picture.
        setUiEnabled(false)
    }

    override fun onShow(args: Bundle?, showFlags: Int) {
        super.onShow(args, showFlags)
        HeldScreen.drop()
        // No picture comes when the user has turned "Use screenshot" off for the assistant.
        val wait = if (showFlags and SHOW_WITH_SCREENSHOT != 0) WAIT_FOR_SCREEN_MILLIS else 0
        main.postDelayed(openAnyway, wait)
    }

    override fun onHandleScreenshot(screenshot: Bitmap?) {
        // One that comes too late would show this app.
        if (!main.hasCallbacks(openAnyway)) return
        main.removeCallbacks(openAnyway)
        HeldScreen.hold(screenshot)
        open()
    }

    private fun open() {
        context.startActivity(Intent(Intent.ACTION_ASSIST).setPackage(context.packageName).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        hide()
    }
}

/**
 * Android wants every assistant to bring a speech service, and makes it the one that other apps get.
 * This one passes everything on to the phone's real speech service, so voice typing keeps working.
 */
class PassOnSpeechService : RecognitionService() {
    private var real: SpeechRecognizer? = null

    override fun onStartListening(request: Intent, caller: Callback) {
        stop()
        val service = realSpeechService(this)
        if (service == null) {
            tell { caller.error(SpeechRecognizer.ERROR_CLIENT) }
            return
        }
        real = SpeechRecognizer.createSpeechRecognizer(this, service).apply {
            setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) = tell { caller.readyForSpeech(params ?: Bundle()) }
                override fun onBeginningOfSpeech() = tell { caller.beginningOfSpeech() }
                override fun onRmsChanged(rmsdB: Float) = tell { caller.rmsChanged(rmsdB) }
                override fun onBufferReceived(buffer: ByteArray?) = tell { caller.bufferReceived(buffer ?: ByteArray(0)) }
                override fun onEndOfSpeech() = tell { caller.endOfSpeech() }
                override fun onPartialResults(partialResults: Bundle?) = tell { caller.partialResults(partialResults ?: Bundle()) }
                override fun onEvent(eventType: Int, params: Bundle?) = Unit
                override fun onResults(results: Bundle?) = tell { caller.results(results ?: Bundle()) }
                override fun onError(error: Int) = tell { caller.error(error) }
            })
            startListening(request)
        }
    }

    override fun onStopListening(caller: Callback) {
        real?.stopListening()
    }

    override fun onCancel(caller: Callback) = stop()

    override fun onDestroy() {
        stop()
        super.onDestroy()
    }

    private fun stop() {
        real?.destroy()
        real = null
    }

    private fun tell(news: () -> Unit) = try {
        news()
    } catch (_: RemoteException) {
        // The app that asked is gone.
        stop()
    }
}

// The Google app understands speech online. The other one is mostly for speech on the phone.
private val preferredSpeech = listOf("com.google.android.googlequicksearchbox", "com.google.android.tts")

/** The phone's speech service, leaving out this app's own. Null if there is none. */
internal fun realSpeechService(context: Context): ComponentName? =
    context.packageManager.queryIntentServices(Intent(RecognitionService.SERVICE_INTERFACE), 0)
        .map { ComponentName(it.serviceInfo.packageName, it.serviceInfo.name) }
        .filter { it.packageName != context.packageName }
        .minByOrNull { service -> preferredSpeech.indexOf(service.packageName).let { if (it < 0) preferredSpeech.size else it } }
