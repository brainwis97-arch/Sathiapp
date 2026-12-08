package com.example.sathi

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.service.voice.VoiceInteractionService
import android.service.voice.VoiceInteractionSession
import android.service.voice.VoiceInteractionSessionService
import android.speech.RecognitionService
import android.speech.SpeechRecognizer

/** Lets Sathi be picked as the phone's default digital assistant (power-button hold / gesture, also on lock screen). */
class SathiVoiceService : VoiceInteractionService()

class SathiSessionService : VoiceInteractionSessionService() {
    override fun onNewSession(args: Bundle?): VoiceInteractionSession = SathiSession(this)
}

class SathiSession(ctx: Context) : VoiceInteractionSession(ctx) {
    override fun onShow(args: Bundle?, showFlags: Int) {
        super.onShow(args, showFlags)
        startAssistantActivity(Intent(context, MainActivity::class.java).putExtra("auto", true))
    }
}

/** Android requires an assistant to declare a recognition service; Sathi uses the system one in the activity. */
class StubRecognitionService : RecognitionService() {
    override fun onStartListening(recognizerIntent: Intent?, listener: Callback) { listener.error(SpeechRecognizer.ERROR_CLIENT) }
    override fun onCancel(listener: Callback) {}
    override fun onStopListening(listener: Callback) {}
}
