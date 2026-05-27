package com.example.whisperoverlay

import android.accessibilityservice.AccessibilityService
import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.Bundle
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

// Suppress the Play Store policy warning
@SuppressLint("AccessibilityPolicy")
class WhisperAccessibilityService : AccessibilityService() {

    companion object {
        const val ACTION_INJECT_TEXT = "com.example.whisperoverlay.INJECT_TEXT"
        const val EXTRA_TEXT = "extracted_text"
    }

    private val textReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            println("Accessibility: Broadcast received!")
            if (intent?.action == ACTION_INJECT_TEXT) {
                val textToInject = intent.getStringExtra(EXTRA_TEXT)
                if (!textToInject.isNullOrBlank()) {
                    injectTextIntoFocusedField(textToInject)
                }
            }
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        println("Accessibility: Service connected and running!")

        // Register receiver to listen for text from OverlayService
        val filter = IntentFilter(ACTION_INJECT_TEXT)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(textReceiver, filter, RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("UnspecifiedRegisterReceiverFlag")
            registerReceiver(textReceiver, filter)
        }
    }

    private fun injectTextIntoFocusedField(newText: String) {
        val rootNode = rootInActiveWindow ?: return
        val focusedNode = rootNode.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)

        if (focusedNode != null) {
            var currentText = focusedNode.text?.toString() ?: ""
            val hintText = focusedNode.hintText?.toString() ?: ""

            // Handle hint texts
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && focusedNode.isShowingHintText) {
                currentText = ""
            }
            if (currentText.isNotEmpty() && currentText == hintText) {
                currentText = ""
            }
            val knownHints = listOf("Nachricht", "Message", "Suchen", "Search")
            if (knownHints.contains(currentText.trim())) {
                currentText = ""
            }

            val cleanNewText = newText.trim()
            val space = if (currentText.isNotEmpty() && !currentText.endsWith(" ")) " " else ""

            var success = false
            if (focusedNode.isEditable) {
                val combinedText = currentText + space + cleanNewText
                val arguments = Bundle().apply {
                    putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, combinedText)
                }
                success = focusedNode.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, arguments)
            }

            // Fallback für komplexe Apps (WebViews, Obsidian etc.)
            if (!success) {
                println("Accessibility: SET_TEXT failed. Using Clipboard fallback with delay.")
                val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager

                val textToPaste = space + cleanNewText
                val clip = ClipData.newPlainText("Whisper", textToPaste)
                clipboard.setPrimaryClip(clip)

                // Neue Logik: Nach der Pause holen wir uns den aktuellen Knoten FRISCH!
                android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                    val freshRoot = rootInActiveWindow
                    val freshFocusedNode = freshRoot?.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)

                    val pasteSuccess = freshFocusedNode?.performAction(AccessibilityNodeInfo.ACTION_PASTE) ?: false
                    println("Accessibility: Paste result: $pasteSuccess")

                    // Frische Knoten sofort wieder freigeben
                    freshFocusedNode?.recycle()
                    freshRoot?.recycle()
                }, 250)
            } else {
                println("Accessibility: SET_TEXT succeeded.")
            }
        }

        // Ursprüngliche Knoten direkt aufräumen
        focusedNode?.recycle()
        rootNode.recycle()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // We do not need to react to UI events, we only wait for our broadcast
    }

    override fun onInterrupt() {}

    override fun onDestroy() {
        super.onDestroy()
        unregisterReceiver(textReceiver)
    }
}
