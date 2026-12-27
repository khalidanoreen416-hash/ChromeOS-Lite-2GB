package com.friday.assistant

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat

class MainActivity : AppCompatActivity() {

    private lateinit var keyInput: EditText
    private lateinit var statusText: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val prefs = getSharedPreferences("friday", MODE_PRIVATE)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(60, 80, 60, 60)
            setBackgroundColor(Color.parseColor("#05070D"))
        }

        val title = TextView(this).apply {
            text = "F R I D A Y"
            textSize = 34f
            setTextColor(Color.parseColor("#4DD8FF"))
            gravity = Gravity.CENTER
            letterSpacing = 0.3f
        }
        root.addView(title)

        val subTitle = TextView(this).apply {
            text = "Your AI Assistant"
            textSize = 14f
            setTextColor(Color.parseColor("#8A94A6"))
            gravity = Gravity.CENTER
            setPadding(0, 10, 0, 50)
        }
        root.addView(subTitle)

        val circle = TextView(this).apply {
            text = "●"
            textSize = 90f
            setTextColor(Color.parseColor("#4DD8FF"))
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#0A1626"))
                setStroke(4, Color.parseColor("#4DD8FF"))
            }
            layoutParams = LinearLayout.LayoutParams(320, 320)
        }
        root.addView(circle)

        statusText = TextView(this).apply {
            text = "Friday tayyar hai"
            textSize = 16f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setPadding(0, 40, 0, 40)
        }
        root.addView(statusText)

        keyInput = EditText(this).apply {
            hint = "Gemini API Key yahan dalo"
            setHintTextColor(Color.parseColor("#8A94A6"))
            setTextColor(Color.WHITE)
            setText(prefs.getString("gemini_key", ""))
            background = GradientDrawable().apply {
                cornerRadius = 30f
                setColor(Color.parseColor("#0E1420"))
                setStroke(2, Color.parseColor("#22304A"))
            }
            setPadding(40, 35, 40, 35)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }
        root.addView(keyInput)

        root.addView(makeButton("Key Save Karo") {
            val key = keyInput.text.toString().trim()
            if (key.isEmpty()) {
                Toast.makeText(this, "Pehle key dalo bhai", Toast.LENGTH_SHORT).show()
            } else {
                prefs.edit().putString("gemini_key", key).apply()
                statusText.text = "Key save ho gayi"
                Toast.makeText(this, "Friday ka dimagh jud gaya", Toast.LENGTH_SHORT).show()
            }
        })

        root.addView(makeButton("Friday Ko Jagao") {
            askPermissions()
            val intent = Intent(this, FridayVoiceService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                startForegroundService(intent)
            } else {
                startService(intent)
            }
            statusText.text = "Friday sun rahi hai..."
        })

        root.addView(makeButton("Phone Control On Karo") {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            Toast.makeText(this, "Friday Control ko on karo", Toast.LENGTH_LONG).show()
        })

        root.addView(makeButton("Upar Button Ki Ijazat Do") {
            val intent = Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:$packageName")
            )
            startActivity(intent)
        })

        setContentView(root)
        askPermissions()
    }

    private fun makeButton(text: String, action: () -> Unit): Button {
        return Button(this).apply {
            this.text = text
            textSize = 16f
            setTextColor(Color.parseColor("#05070D"))
            isAllCaps = false
            background = GradientDrawable().apply {
                cornerRadius = 40f
                setColor(Color.parseColor("#4DD8FF"))
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(0, 25, 0, 0) }
            setOnClickListener { action() }
        }
    }

    private fun askPermissions() {
        val needed = mutableListOf(
            Manifest.permission.RECORD_AUDIO,
            Manifest.permission.CALL_PHONE,
            Manifest.permission.READ_CONTACTS
        )
        if (Build.VERSION.SDK_INT >= 33) {
            needed.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        val missing = needed.filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }
        if (missing.isNotEmpty()) {
            ActivityCompat.requestPermissions(this, missing.toTypedArray(), 101)
        }
    }
}
