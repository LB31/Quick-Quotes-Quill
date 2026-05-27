# Whisper Overlay Assistant

A native Android application written in Kotlin that provides a system-wide floating overlay button to transcribe voice input using OpenAI's Whisper API and automatically inject the text into any focused input field.

## Features

- **System-Wide Floating UI:** A persistent floating button ("REC" / "STOP") that stays on top of other apps and can be dragged anywhere on the screen.
- **Foreground Service:** Ensures the application continues running reliably in the background without being killed by the Android system.
- **Smart Drag-to-Dismiss:** A "Chat Head" style dismissal zone at the bottom of the screen. Dragging and dropping the button onto the "X" zone safely shuts down the background service.
- **Native Audio Recording:** Uses the `MediaRecorder` API to capture high-quality microphone input into a lightweight compressed audio file format stored in the app cache.
- **Asynchronous Whisper API Integration:** Leverages `OkHttp` to securely upload the audio file to OpenAI's `v1/audio/transcriptions` endpoint in a background thread.
- **Intelligent Text Injection:** Uses an Android `AccessibilityService` to automatically append transcribed text into the currently active text field.
- **Smart Clipboard Fallback:** Includes a robust fallback mechanism with structural timing delay for non-native Android inputs and WebViews (such as WhatsApp placeholder handling and Obsidian editor contexts).
- **Secure Local Storage:** Uses `SharedPreferences` with an obfuscated password input field to store your OpenAI API key safely on the device across restarts.

## Architecture & Components

- `MainActivity.kt`: Handles the initial setup, SharedPreferences key management, and triggers the chain of runtime permission requests (Audio, Overlay, Accessibility).
- `OverlayService.kt`: Manages the foreground lifestyle notification, handles window management for drawing the floating action button, computes dragging mathematics (including Euclidean distance for dismissal), and manages audio capture/network upload.
- `WhisperAccessibilityService.kt`: Intercepts system accessibility states, handles context filtering (such as clearing specific app hint behaviors), and manages cross-application text manipulation.

## Setup & Installation

1. **Clone the Repository:** Clone this project root folder into Android Studio.
2. **Build the Project:** Let Gradle sync and compile the project (Minimum SDK: API 26 / Android 8.0).
3. **Configure the App:**
   - Launch the app on your Android device.
   - Enter your OpenAI API key (`sk-...`) into the input field and tap **Save & Start**.
   - Grant the required system permissions:
     - Microphone / Audio Recording
     - Display over other apps (System Alert Window)
     - Enable the service in **Settings -> Accessibility -> Installed Apps -> Whisper Overlay**.
4. **Usage:** Tap the green `REC` button over any application (e.g., WhatsApp, Chrome, Obsidian) while focused on a text field, speak, and tap `STOP` to auto-type your speech.
