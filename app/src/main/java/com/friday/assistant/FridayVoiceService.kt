package com.friday.assistant

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.MediaStore
import android.provider.Settings
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.util.Base64
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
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
import java.util.concurrent.TimeUnit

class FridayVoiceService : Service(), RecognitionListener, TextToSpeech.OnInitListener {

    private var recognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private var speaking = false
    private val handler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    override fun onCreate() {
        super.onCreate()
        startAsForeground()
        tts = TextToSpeech(this, this)
        recognizer = SpeechRecognizer.createSpeechRecognizer(this)
        recognizer?.setRecognitionListener(this)
        handler.postDelayed({ speak("Friday online hai, boss. Hukum karein.") }, 1200)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        handler.postDelayed({ startListening() }, 600)
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        scope.cancel()
        recognizer?.destroy()
        tts?.shutdown()
        super.onDestroy()
    }

    private fun startAsForeground() {
        val manager = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(
                NotificationChannel("friday", "Friday", NotificationManager.IMPORTANCE_LOW)
            )
        }
        val openIntent = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE
        )
        val notification = Notification.Builder(this, "friday")
            .setContentTitle("Friday sun rahi hai")
            .setContentText("Boliye boss, me hazir hoon")
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentIntent(openIntent)
            .build()
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(1, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
        } else {
            startForeground(1, notification)
        }
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            tts?.language = Locale.UK
            tts?.setPitch(0.8f)
            tts?.setSpeechRate(0.95f)
        }
    }

    private fun startListening() {
        if (speaking) return
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ur-PK")
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
        }
        try {
            recognizer?.startListening(intent)
        } catch (e: Exception) {
            handler.postDelayed({ startListening() }, 1500)
        }
    }

    override fun onResults(results: Bundle?) {
        val text = results
            ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
            ?.firstOrNull()
        if (text.isNullOrBlank()) {
            handler.postDelayed({ startListening() }, 500)
        } else {
            handleCommand(text)
        }
    }

    override fun onError(error: Int) {
        if (!speaking) handler.postDelayed({ startListening() }, 900)
    }

    override fun onReadyForSpeech(params: Bundle?) {}
    override fun onBeginningOfSpeech() {}
    override fun onRmsChanged(rmsdB: Float) {}
    override fun onBufferReceived(buffer: ByteArray?) {}
    override fun onEndOfSpeech() {}
    override fun onPartialResults(partialResults: Bundle?) {}
    override fun onEvent(eventType: Int, params: Bundle?) {}

    private fun handleCommand(raw: String) {
        val text = raw.lowercase()
        when {
            text.contains("torch") && (text.contains("on") || text.contains("jala") || text.contains("kholo")) -> {
                setTorch(true); speak("Torch jala di, boss.")
            }
            text.contains("torch") && (text.contains("off") || text.contains("band") || text.contains("bujha")) -> {
                setTorch(false); speak("Torch band kar di.")
            }
            text.contains("youtube") -> { openApp("com.google.android.youtube"); speak("YouTube khol raha hoon.") }
            text.contains("whatsapp") -> { openApp("com.whatsapp"); speak("WhatsApp khol raha hoon.") }
            text.contains("camera") -> {
                startActivity(Intent(MediaStore.ACTION_IMAGE_CAPTURE).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                speak("Camera hazir hai.")
            }
            text.contains("setting") -> {
                startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                speak("Settings khol di.")
            }
            text.contains("time") || text.contains("waqt") || text.contains("baje") -> {
                val time = SimpleDateFormat("h:mm a", Locale.ENGLISH).format(Date())
                speak("Boss, abhi $time hue hain.")
            }
            text.contains("battery") -> speak("Battery ${batteryLevel()} percent hai, boss.")
            text.contains("volume") && (text.contains("up") || text.contains("barha") || text.contains("tez")) -> {
                changeVolume(true); speak("Awaz barha di.")
            }
            text.contains("volume") && (text.contains("down") || text.contains("kam") || text.contains("halki")) -> {
                changeVolume(false); speak("Awaz kam kar di.")
            }
            text.contains("back") || text.contains("wapas") -> {
                if (FridayAccessibilityService.instance?.back() == true) restartSoon()
                else speak("Boss, pehle phone control on karein.")
            }
            text.contains("home") -> {
                if (FridayAccessibilityService.instance?.home() == true) restartSoon()
                else speak("Boss, pehle phone control on karein.")
            }
            text.contains("scroll") || text.contains("neeche") -> {
                if (FridayAccessibilityService.instance?.scrollDown() == true) restartSoon()
                else speak("Boss, pehle phone control on karein.")
            }
            else -> askGemini(raw)
        }
    }

    private fun restartSoon() {
        handler.postDelayed({ startListening() }, 700)
    }

    private fun openApp(packageName: String) {
        val intent = packageManager.getLaunchIntentForPackage(packageName)
        if (intent != null) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            startActivity(intent)
        } else {
            speak("Boss, ye app phone me nahi mili.")
        }
    }

    private fun setTorch(on: Boolean) {
        try {
            val manager = getSystemService(Context.CAMERA_SERVICE) as CameraManager
            val id = manager.cameraIdList.firstOrNull {
                manager.getCameraCharacteristics(it)
                    .get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            }
            if (id != null) manager.setTorchMode(id, on)
        } catch (e: Exception) {
        }
    }

    private fun batteryLevel(): Int {
        val intent = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        return if (level >= 0 && scale > 0) level * 100 / scale else 0
    }

    private fun changeVolume(up: Boolean) {
        val manager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        manager.adjustStreamVolume(
            AudioManager.STREAM_MUSIC,
            if (up) AudioManager.ADJUST_RAISE else AudioManager.ADJUST_LOWER,
            AudioManager.FLAG_SHOW_UI
        )
    }

    private fun geminiKey(): String {
        return getSharedPreferences("friday", MODE_PRIVATE)
            .getString("gemini_key", "") ?: ""
    }

    private fun askGemini(question: String) {
        val key = geminiKey()
        if (key.isBlank()) {
            speak("Boss, pehle app me Gemini key dal dein.")
            return
        }
        scope.launch {
            val answer = withContext(Dispatchers.IO) {
                try {
                    val prompt = "Tum Friday ho, aik AI assistant. Jawab Roman Urdu me do, " +
                        "short aur saaf, zyada se zyada 3 jumle. User ko boss kaho. " +
                        "Sawal: $question"
                    val body = JSONObject().put(
                        "contents", JSONArray().put(
                            JSONObject().put(
                                "parts", JSONArray().put(JSONObject().put("text", prompt))
                            )
                        )
                    )
                    val request = Request.Builder()
                        .url("https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent")
                        .header("x-goog-api-key", key)
                        .post(body.toString().toRequestBody("application/json".toMediaType()))
                        .build()
                    client.newCall(request).execute().use { response ->
                        val json = JSONObject(response.body?.string() ?: "{}")
                        json.getJSONArray("candidates")
                            .getJSONObject(0)
                            .getJSONObject("content")
                            .getJSONArray("parts")
                            .getJSONObject(0)
                            .getString("text")
                    }
                } catch (e: Exception) {
                    "Boss, Gemini se jawab nahi aya. Net ya key check karein."
                }
            }
            speak(answer)
        }
    }

    private fun speak(text: String) {
        speaking = true
        try { recognizer?.stopListening() } catch (e: Exception) {}
        scope.launch {
            val played = withContext(Dispatchers.IO) {
                try {
                    val pcm = geminiPuckVoice(text)
                    if (pcm != null) {
                        playPcm(pcm)
                        true
                    } else false
                } catch (e: Exception) {
                    false
                }
            }
            if (!played) {
                tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "friday")
                delay((text.length * 75L).coerceIn(1200L, 12000L))
            }
            speaking = false
            startListening()
        }
    }

    private fun geminiPuckVoice(text: String): ByteArray? {
        val key = geminiKey()
        if (key.isBlank()) return null
        val voiceConfig = JSONObject().put(
            "voiceConfig", JSONObject().put(
                "prebuiltVoiceConfig", JSONObject().put("voiceName", "Puck")
            )
        )
        val generationConfig = JSONObject()
            .put("responseModalities", JSONArray().put("AUDIO"))
            .put("speechConfig", voiceConfig)
        val body = JSONObject()
            .put(
                "contents", JSONArray().put(
                    JSONObject().put(
                        "parts", JSONArray().put(
                            JSONObject().put(
                                "text",
                                "Say this in a calm, confident Jarvis-like male voice: $text"
                            )
                        )
                    )
                )
            )
            .put("generationConfig", generationConfig)
        val request = Request.Builder()
            .url("https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash-preview-tts:generateContent")
            .header("x-goog-api-key", key)
            .post(body.toString().toRequestBody("application/json".toMediaType()))
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return null
            val json = JSONObject(response.body?.string() ?: return null)
            val data = json.getJSONArray("candidates")
                .getJSONObject(0)
                .getJSONObject("content")
                .getJSONArray("parts")
                .getJSONObject(0)
                .getJSONObject("inlineData")
                .getString("data")
            return Base64.decode(data, Base64.DEFAULT)
        }
    }

    private suspend fun playPcm(pcm: ByteArray) {
        val sampleRate = 24000
        val minBuffer = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )
        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANT)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setSampleRate(sampleRate)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .build()
            )
            .setBufferSizeInBytes(maxOf(minBuffer, pcm.size))
            .build()
        track.write(pcm, 0, pcm.size)
        track.play()
        delay(pcm.size * 1000L / (sampleRate * 2) + 350)
        track.stop()
        track.release()
    }
}
