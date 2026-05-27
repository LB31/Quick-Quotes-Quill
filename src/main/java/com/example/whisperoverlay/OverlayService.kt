package com.example.whisperoverlay

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.PixelFormat
import android.media.MediaRecorder
import android.os.Build
import android.os.IBinder
import android.view.Gravity
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.Button
import androidx.core.app.NotificationCompat
import okhttp3.*
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.RequestBody.Companion.asRequestBody
import org.json.JSONObject
import java.io.File
import java.io.IOException

class OverlayService : Service() {

    private lateinit var windowManager: WindowManager
    private lateinit var floatingView: View
    private lateinit var closeView: View // Das neue X-Overlay
    private lateinit var recordButton: Button

    private var mediaRecorder: MediaRecorder? = null
    private var audioFile: File? = null
    private var isRecording = false

    private val client = OkHttpClient()

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        startForegroundNotification()
        setupCloseZone() // Muss vor setupFloatingWindow aufgerufen werden
        setupFloatingWindow()
    }

    private fun startForegroundNotification() {
        val channelId = "WhisperOverlayChannel"
        val channel = NotificationChannel(channelId, "Whisper Overlay", NotificationManager.IMPORTANCE_LOW)
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.createNotificationChannel(channel)
        val notification: Notification = NotificationCompat.Builder(this, channelId)
            .setContentTitle("Whisper Assistent")
            .setContentText("Overlay läuft im Hintergrund")
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .build()
        startForeground(1, notification)
    }

    private fun setupCloseZone() {
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        val inflater = getSystemService(LAYOUT_INFLATER_SERVICE) as LayoutInflater
        closeView = inflater.inflate(R.layout.close_zone_layout, null)

        val closeParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        )

        // Unten in der Mitte platzieren
        closeParams.gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
        closeParams.y = 150 // Abstand vom unteren Bildschirmrand

        // Zunächst verstecken
        closeView.visibility = View.GONE
        windowManager.addView(closeView, closeParams)
    }

    @SuppressLint("ClickableViewsAccessibility")
    private fun setupFloatingWindow() {
        val inflater = getSystemService(LAYOUT_INFLATER_SERVICE) as LayoutInflater
        floatingView = inflater.inflate(R.layout.overlay_layout, null)

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        )

        params.gravity = Gravity.TOP or Gravity.START
        params.x = 100
        params.y = 100

        windowManager.addView(floatingView, params)
        recordButton = floatingView.findViewById(R.id.btn_record)

        var initialX = 0
        var initialY = 0
        var initialTouchX = 0f
        var initialTouchY = 0f
        val clickThreshold = 10f

        recordButton.setOnTouchListener { view, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = params.x
                    initialY = params.y
                    initialTouchX = event.rawX
                    initialTouchY = event.rawY

                    // Schließen-Zone einblenden, wenn der Button berührt wird
                    closeView.visibility = View.VISIBLE
                    true
                }
                MotionEvent.ACTION_UP -> {
                    // Schließen-Zone wieder ausblenden
                    closeView.visibility = View.GONE

                    // Prüfen, ob der Finger über dem X losgelassen wurde
                    val closeLocation = IntArray(2)
                    closeView.getLocationOnScreen(closeLocation)

                    // Mittelpunkt des X berechnen
                    val closeTargetX = closeLocation[0] + (closeView.width / 2)
                    val closeTargetY = closeLocation[1] + (closeView.height / 2)

                    // Distanz zwischen Finger und X berechnen (Pythagoras)
                    val distance = Math.hypot(
                        (event.rawX - closeTargetX).toDouble(),
                        (event.rawY - closeTargetY).toDouble()
                    )

                    // Wenn der Finger näher als 150 Pixel am X ist -> App schließen
                    if (distance < 150) {
                        stopSelf()
                        return@setOnTouchListener true
                    }

                    // Falls nicht geschlossen wurde: Prüfen, ob es ein normaler Klick war
                    val deltaX = Math.abs(event.rawX - initialTouchX)
                    val deltaY = Math.abs(event.rawY - initialTouchY)
                    if (deltaX < clickThreshold && deltaY < clickThreshold) {
                        view.performClick()
                    }
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    // Button verschieben
                    params.x = initialX + (event.rawX - initialTouchX).toInt()
                    params.y = initialY + (event.rawY - initialTouchY).toInt()
                    windowManager.updateViewLayout(floatingView, params)
                    true
                }
                else -> false
            }
        }

        recordButton.setOnClickListener {
            if (isRecording) stopRecording() else startRecording()
        }
    }

    private fun startRecording() {
        audioFile = File(cacheDir, "whisper_audio.m4a")
        mediaRecorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            MediaRecorder(this)
        } else {
            @Suppress("DEPRECATION") MediaRecorder()
        }.apply {
            setAudioSource(MediaRecorder.AudioSource.MIC)
            setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            setOutputFile(audioFile?.absolutePath)
            try {
                prepare()
                start()
                isRecording = true
                recordButton.text = "STOP"
                recordButton.backgroundTintList = ColorStateList.valueOf(Color.parseColor("#F44336"))
            } catch (e: IOException) {
                e.printStackTrace()
            }
        }
    }

    private fun stopRecording() {
        try {
            mediaRecorder?.apply { stop(); release() }
            mediaRecorder = null
            isRecording = false
            recordButton.text = "REC"
            recordButton.backgroundTintList = ColorStateList.valueOf(Color.parseColor("#4CAF50"))
            audioFile?.let { transcribeAudio(it) }
        } catch (e: Exception) { e.printStackTrace() }
    }

    private fun transcribeAudio(file: File) {
        val prefs = getSharedPreferences("WhisperPrefs", Context.MODE_PRIVATE)
        val apiKey = prefs.getString("OPENAI_API_KEY", "")
        if (apiKey.isNullOrEmpty()) return

        val requestBody = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("model", "whisper-1")
            .addFormDataPart("file", file.name, file.asRequestBody("audio/mp4".toMediaTypeOrNull()))
            .build()

        val request = Request.Builder()
            .url("https://api.openai.com/v1/audio/transcriptions")
            .header("Authorization", "Bearer $apiKey")
            .post(requestBody)
            .build()

        client.newCall(request).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {}
            override fun onResponse(call: Call, response: Response) {
                val responseBody = response.body?.string()
                if (response.isSuccessful && responseBody != null) {
                    try {
                        val transcribedText = JSONObject(responseBody).getString("text")
                        val intent = Intent(WhisperAccessibilityService.ACTION_INJECT_TEXT).apply {
                            putExtra(WhisperAccessibilityService.EXTRA_TEXT, transcribedText)
                            setPackage(packageName)
                        }
                        sendBroadcast(intent)
                    } catch (e: Exception) {}
                }
            }
        })
    }

    override fun onDestroy() {
        super.onDestroy()
        // BEIDE Overlays aufräumen, wenn der Service stirbt!
        if (::floatingView.isInitialized) windowManager.removeView(floatingView)
        if (::closeView.isInitialized) windowManager.removeView(closeView)
        mediaRecorder?.release()
        mediaRecorder = null
    }
}