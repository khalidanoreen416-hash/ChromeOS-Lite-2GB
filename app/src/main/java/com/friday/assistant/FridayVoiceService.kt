package com.friday.assistant

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.core.app.NotificationCompat
import java.util.Locale

const val ACTION_START_LISTENING = "com.friday.assistant.START_LISTENING"

class FridayVoiceService : Service(), TextToSpeech.OnInitListener {
    private var recognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var listening = false
    private val handler = Handler(Looper.getMainLooper())

    override fun onCreate() {
        super.onCreate()
        showNotification()
        tts = TextToSpeech(this, this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_START_LISTENING) startListening()
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            ttsReady = true
            tts?.language = Locale("ur", "PK")
            tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(id: String?) {}
                override fun onDone(id: String?) { handler.post { startListening() } }
                override fun onError(id: String?) { handler.post { startListening() } }
            })
            speak("Friday hazir hai bhai, bolo kya karna hai")
        }
    }

    private fun speak(text: String) {
        if (ttsReady) tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "friday")
    }

    private fun showNotification() {
        val channelId = "friday_channel"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(channelId, "Friday", NotificationManager.IMPORTANCE_LOW)
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
        val pending = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val notification = NotificationCompat.Builder(this, channelId)
            .setContentTitle("Friday chal raha hai")
            .setContentText("Bolne ke liye app kholo")
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentIntent(pending)
            .setOngoing(true)
            .build()
        startForeground(1, notification)
    }

    private fun startListening() {
        if (listening) return
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            speak("Bhai voice recognition nahi hai")
            return
        }
        handler.post {
            recognizer?.destroy()
            recognizer = SpeechRecognizer.createSpeechRecognizer(this)
            recognizer?.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(p: Bundle?) { listening = true }
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(r: Float) {}
                override fun onBufferReceived(b: ByteArray?) {}
                override fun onEndOfSpeech() { listening = false }
                override fun onError(e: Int) {
                    listening = false
                    handler.postDelayed({ startListening() }, 1500)
                }
                override fun onResults(results: Bundle?) {
                    listening = false
                    val spoken = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull() ?: ""
                    if (spoken.isNotBlank()) handleCommand(spoken) else startListening()
                }
                override fun onPartialResults(p: Bundle?) {}
                override fun onEvent(t: Int, p: Bundle?) {}
            })
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ur-PK")
            recognizer?.startListening(intent)
        }
    }

    private fun handleCommand(spoken: String) {
        val screenText = FridayAccessibilityService.instance?.getScreenText() ?: ""
        GeminiClient.ask(spoken, screenText,
            onResult = { reply ->
                handler.post {
                    doAction(reply)
                    val clean = reply.replace(Regex("\\[ACTION:[^]]+]"), "").trim()
                    if (clean.isNotBlank()) speak(clean) else startListening()
                }
            },
            onError = { error -> handler.post { speak(error) } }
        )
    }

    private fun doAction(reply: String) {
        val match = Regex("\\[ACTION:([^]]+)]").find(reply) ?: return
        val action: String = match.groupValues[1].trim()
        val hands = FridayAccessibilityService.instance ?: return
        if (action == "BACK") hands.back()
        else if (action == "HOME") hands.home()
        else if (action == "RECENTS") hands.recents()
        else if (action == "NOTIFICATIONS") hands.notifications()
        else if (action == "LOCK") hands.lockScreen()
        else if (action == "SCREENSHOT") hands.screenshot()
        else if (action == "SCROLL_DOWN") hands.scrollDown()
        else if (action == "SCROLL_UP") hands.scrollUp()
        else if (action.startsWith("CLICK:")) hands.clickByText(action.removePrefix("CLICK:").trim())
        else if (action.startsWith("TYPE:")) hands.typeText(action.removePrefix("TYPE:").trim())
    }

    override fun onDestroy() {
        recognizer?.destroy()
        tts?.stop()
        tts?.shutdown()
        super.onDestroy()
    }
}
