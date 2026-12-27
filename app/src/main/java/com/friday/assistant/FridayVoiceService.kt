package com.friday.assistant

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.os.BatteryManager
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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class FridayVoiceService : Service(), TextToSpeech.OnInitListener {

    private var recognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private var speaking = false
    private val handler = Handler(Looper.getMainLooper())
    private val client = OkHttpClient()

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        startForeground(1, makeNotification())
        tts = TextToSpeech(this, this)
        setupRecognizer()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        handler.postDelayed({ listen() }, 600)
        return START_STICKY
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            val result = tts?.setLanguage(Locale("ur", "PK"))
            if (result == TextToSpeech.LANG_MISSING_DATA ||
                result == TextToSpeech.LANG_NOT_SUPPORTED) {
                tts?.language = Locale.US
            }
            tts?.setSpeechRate(1.0f)
            tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(id: String?) { speaking = true }
                override fun onDone(id: String?) {
                    speaking = false
                    handler.postDelayed({ listen() }, 400)
                }
                @Deprecated("Deprecated")
                override fun onError(id: String?) {
                    speaking = false
                    handler.postDelayed({ listen() }, 400)
                }
            })
            speak("Friday hazir hai. Boliye, kya kaam hai?")
        }
    }

    private fun makeNotification(): Notification {
        val channelId = "friday_channel"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId, "Friday", NotificationManager.IMPORTANCE_LOW
            )
            getSystemService(NotificationManager::class.java)
                .createNotificationChannel(channel)
        }
        return NotificationCompat.Builder(this, channelId)
            .setContentTitle("Friday")
            .setContentText("Friday sun rahi hai")
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .build()
    }

    private fun setupRecognizer() {
        recognizer = SpeechRecognizer.createSpeechRecognizer(this)
        recognizer?.setRecognitionListener(object : RecognitionListener {
            override fun onResults(results: Bundle?) {
                val text = results
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                if (!text.isNullOrBlank()) {
                    handleCommand(text)
                } else {
                    handler.postDelayed({ listen() }, 500)
                }
            }
            override fun onError(error: Int) {
                if (!speaking) handler.postDelayed({ listen() }, 1200)
            }
            override fun onReadyForSpeech(params: Bundle?) {}
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onPartialResults(partialResults: Bundle?) {}
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
    }

    private fun listen() {
        if (speaking) return
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ur-PK")
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
        }
        try {
            recognizer?.cancel()
            recognizer?.startListening(intent)
        } catch (e: Exception) {
            handler.postDelayed({ listen() }, 1500)
        }
    }

    private fun speak(text: String) {
        speaking = true
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "friday_voice")
    }

    private fun handleCommand(raw: String) {
        val cmd = raw.lowercase()

        when {
            cmd.contains("torch") && (cmd.contains("on") || cmd.contains("jalao") || cmd.contains("kholo")) -> {
                setTorch(true); speak("Torch jala di")
            }
            cmd.contains("torch") && (cmd.contains("off") || cmd.contains("band") || cmd.contains("bujao")) -> {
                setTorch(false); speak("Torch band kar di")
            }
            cmd.contains("youtube") -> { openApp("com.google.android.youtube"); speak("YouTube khol diya") }
            cmd.contains("whatsapp") -> { openApp("com.whatsapp"); speak("WhatsApp khol diya") }
            cmd.contains("camera") -> { openApp("com.android.camera"); speak("Camera khol diya") }
            cmd.contains("settings") -> {
                startActivity(Intent(android.provider.Settings.ACTION_SETTINGS)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                speak("Settings khol di")
            }
            cmd.contains("time") || cmd.contains("waqt") || cmd.contains("baje") -> {
                val time = SimpleDateFormat("h:mm a", Locale.US).format(Date())
                speak("Abhi $time hue hain")
            }
            cmd.contains("battery") -> speak("Battery ${batteryLevel()} percent hai")
            cmd.contains("volume") && (cmd.contains("barhao") || cmd.contains("up") || cmd.contains("tez")) -> {
                changeVolume(true); speak("Awaz barha di")
            }
            cmd.contains("volume") && (cmd.contains("kam") || cmd.contains("down") || cmd.contains("dheemi")) -> {
                changeVolume(false); speak("Awaz kam kar di")
            }
            cmd.contains("back") || cmd.contains("wapas") -> {
                FridayAccessibilityService.instance?.goBack()
                speak("Wapas kar diya")
            }
            cmd.contains("home") -> {
                FridayAccessibilityService.instance?.goHome()
                speak("Home par aa gaye")
            }
            cmd.contains("scroll") || cmd.contains("neeche") -> {
                FridayAccessibilityService.instance?.scrollDown()
                speak("Neeche kar diya")
            }
            cmd.contains("screenshot") -> {
                FridayAccessibilityService.instance?.takeScreenshot()
                speak("Screenshot le liya")
            }
            else -> askGemini(raw)
        }
    }

    private fun askGemini(question: String) {
        val key = getSharedPreferences("friday", MODE_PRIVATE)
            .getString("gemini_key", "") ?: ""

        if (key.isEmpty()) {
            speak("Pehle app me Gemini key dalo, phir me jawab dungi")
            return
        }

        speak("Soch rahi hoon")

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val prompt = "Tum Friday ho, ek AI voice assistant. " +
                    "User se Roman Urdu me, chhota aur saaf jawab do, " +
                    "zyada se zyada 3 jumlay. Sawal: $question"

                val body = JSONObject().apply {
                    put("contents", JSONArray().put(
                        JSONObject().put("parts", JSONArray().put(
                            JSONObject().put("text", prompt)
                        ))
                    ))
                }

                val request = Request.Builder()
                    .url("https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent")
                    .addHeader("x-goog-api-key", key)
                    .addHeader("Content-Type", "application/json")
                    .post(body.toString().toRequestBody("application/json".toMediaType()))
                    .build()

                val response = client.newCall(request).execute()
                val responseText = response.body?.string() ?: ""

                val answer = JSONObject(responseText)
                    .getJSONArray("candidates")
                    .getJSONObject(0)
                    .getJSONObject("content")
                    .getJSONArray("parts")
                    .getJSONObject(0)
                    .getString("text")

                withContext(Dispatchers.Main) { speak(answer) }

            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    speak("Jawab nahi aa saka. Internet ya key check karo")
                }
            }
        }
    }

    private fun setTorch(on: Boolean) {
        try {
            val manager = getSystemService(Context.CAMERA_SERVICE) as CameraManager
            val id = manager.cameraIdList.firstOrNull() ?: return
            manager.setTorchMode(id, on)
        } catch (e: Exception) { }
    }

    private fun openApp(packageName: String) {
        val intent = packageManager.getLaunchIntentForPackage(packageName)
        if (intent != null) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            startActivity(intent)
        } else {
            speak("Ye app phone me nahi mili")
        }
    }

    private fun batteryLevel(): Int {
        val intent = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        return if (level >= 0) level * 100 / scale else 0
    }

    private fun changeVolume(up: Boolean) {
        val audio = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        audio.adjustStreamVolume(
            AudioManager.STREAM_MUSIC,
            if (up) AudioManager.ADJUST_RAISE else AudioManager.ADJUST_LOWER,
            AudioManager.FLAG_SHOW_UI
        )
    }

    override fun onDestroy() {
        recognizer?.destroy()
        tts?.shutdown()
        super.onDestroy()
    }
}
