package com.friday.assistant

import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

object GeminiClient {

    // Yahan apni Gemini API key lagani hai
    private const val API_KEY = "YAHAN_APNI_API_KEY_LAGA"

    private const val MODEL = "gemini-2.5-flash"

    private val executor = Executors.newSingleThreadExecutor()

    fun ask(
        userText: String,
        screenText: String,
        onResult: (String) -> Unit,
        onError: (String) -> Unit
    ) {
        executor.execute {
            try {
                val prompt = """
                    Tum Friday ho, aik Android voice assistant.
                    User Roman Urdu ya Urdu mein baat karega, tum bhi waisi hi
                    asaan Roman Urdu mein chota sa jawab do.

                    Agar phone par koi kaam karna ho to jawab ke aakhir mein
                    sirf aik action likho, in mein se:
                    [ACTION:BACK]
                    [ACTION:HOME]
                    [ACTION:RECENTS]
                    [ACTION:NOTIFICATIONS]
                    [ACTION:LOCK]
                    [ACTION:SCREENSHOT]
                    [ACTION:SCROLL_DOWN]
                    [ACTION:SCROLL_UP]
                    [ACTION:CLICK:button ka naam]
                    [ACTION:TYPE:likhne wala text]

                    Agar koi kaam nahi karna, to koi action mat likho.

                    Screen par is
