package com.example.whisperoverlay

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.EditText
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat

class MainActivity : ComponentActivity() {

    private lateinit var sharedPreferences: SharedPreferences

    private val requestPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted: Boolean ->
        if (isGranted) {
            checkOverlayPermission()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        // Initialize SharedPreferences
        sharedPreferences = getSharedPreferences("WhisperPrefs", Context.MODE_PRIVATE)

        val etApiKey = findViewById<EditText>(R.id.et_api_key)
        val btnSaveStart = findViewById<Button>(R.id.btn_save_start)

        // Load existing key and display it
        val savedKey = sharedPreferences.getString("OPENAI_API_KEY", "")
        if (!savedKey.isNullOrEmpty()) {
            etApiKey.setText(savedKey)
            // Auto-start permission checks if key exists
            checkMicrophonePermission()
        }

        btnSaveStart.setOnClickListener {
            val inputKey = etApiKey.text.toString().trim()
            if (inputKey.isNotEmpty()) {
                // Save key locally
                sharedPreferences.edit().putString("OPENAI_API_KEY", inputKey).apply()
                // Start permission flow
                checkMicrophonePermission()
            }
        }
    }

    override fun onResume() {
        super.onResume()

        // Ensure service only starts if all conditions are met
        val hasKey = !sharedPreferences.getString("OPENAI_API_KEY", "").isNullOrEmpty()
        val hasAudio = ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        val hasOverlay = Settings.canDrawOverlays(this)

        if (hasAudio && hasOverlay && hasKey) {
            val serviceIntent = Intent(this, OverlayService::class.java)
            startForegroundService(serviceIntent)
        }
    }

    private fun checkMicrophonePermission() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            checkOverlayPermission()
        } else {
            requestPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    private fun checkOverlayPermission() {
        if (!Settings.canDrawOverlays(this)) {
            val intent = Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:$packageName")
            )
            startActivity(intent)
        } else {
            promptAccessibilityService()
        }
    }

    private fun promptAccessibilityService() {
        if (!isAccessibilityServiceEnabled()) {
            // Open settings only if the service is not yet enabled
            val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
            startActivity(intent)
        } else {
            // Everything is set up, you can optionally close the main app screen here
            // finish()
        }
    }

    private fun isAccessibilityServiceEnabled(): Boolean {
        val prefString = Settings.Secure.getString(
            contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false

        // Check if our specific service is in the list of enabled services
        return prefString.contains("$packageName/${WhisperAccessibilityService::class.java.name}")
    }
}