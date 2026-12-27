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
                val prompt = "Tum Friday ho, aik Android voice assistant. " +
                    "User Roman Urdu mein baat karega, tum bhi asaan Roman Urdu mein chota jawab do. " +
                    "Agar phone par kaam karna ho to jawab ke aakhir mein sirf aik action likho: " +
                    "[ACTION:BACK] [ACTION:HOME] [ACTION:RECENTS] [ACTION:NOTIFICATIONS] " +
                    "[ACTION:LOCK] [ACTION:SCREENSHOT] [ACTION:SCROLL_DOWN] [ACTION:SCROLL_UP] " +
                    "[ACTION:CLICK:button ka naam] [ACTION:TYPE:likhne wala text] " +
                    "Agar kaam nahi karna to koi action mat likho. " +
                    "Screen par ye likha hai: " + screenText +
                    " User ne kaha: " + userText

                val body = JSONObject().apply {
                    put("contents", JSONArray().apply {
                        put(JSONObject().apply {
                            put("parts", JSONArray().apply {
                                put(JSONObject().apply {
                                    put("text", prompt)
                                })
                            })
                        })
                    })
                }

                val url = URL(
                    "https://generativelanguage.googleapis.com/v1beta/models/" +
                    MODEL + ":generateContent?key=" + API_KEY
                )

                val connection = url.openConnection() as HttpURLConnection
                connection.requestMethod = "POST"
                connection.setRequestProperty("Content-Type", "application/json")
                connection.doOutput = true
                connection.connectTimeout = 30000
                connection.readTimeout = 30000

                OutputStreamWriter(connection.outputStream).use {
                    it.write(body.toString())
                }

                val stream = if (connection.responseCode in 200..299) {
                    connection.inputStream
                } else {
                    connection.errorStream
                }

                val response = BufferedReader(InputStreamReader(stream)).use {
                    it.readText()
                }

                if (connection.responseCode !in 200..299) {
                    onError("Gemini error: " + connection.responseCode)
                    return@execute
                }

                val json = JSONObject(response)
                val text = json
                    .getJSONArray("candidates")
                    .getJSONObject(0)
                    .getJSONObject("content")
                    .getJSONArray("parts")
                    .getJSONObject(0)
                    .getString("text")

                onResult(text.trim())

            } catch (e: Exception) {
                onError("Masla aa gaya: " + e.message)
            }
        }
    }
}
