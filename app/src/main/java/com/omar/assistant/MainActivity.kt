package com.omar.assistant

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import android.widget.Button
import android.widget.EditText
import android.widget.ScrollView
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.omar.assistant.R
import kotlinx.coroutines.launch
import java.util.Locale

class MainActivity : AppCompatActivity() {

    private lateinit var engine: Engine
    private lateinit var tvLog: TextView
    private lateinit var scrollLog: ScrollView
    private lateinit var etCommand: EditText
    private var tts: TextToSpeech? = null
    private var ttsReady = false

    private val audioPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) {
                launchVoiceInput()
            } else {
                appendLog("لم يتم منح صلاحية الميكروفون.")
            }
        }

    private val speechLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            if (result.resultCode == RESULT_OK) {
                val matches = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                val spoken = matches?.firstOrNull().orEmpty()
                if (spoken.isNotBlank()) {
                    etCommand.setText(spoken)
                    submitCommand(spoken)
                }
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        engine = Engine(applicationContext)
        tvLog = findViewById(R.id.tvLog)
        scrollLog = findViewById(R.id.scrollLog)
        etCommand = findViewById(R.id.etCommand)

        val btnSend: Button = findViewById(R.id.btnSend)
        val btnMic: Button = findViewById(R.id.btnMic)

        tts = TextToSpeech(this) { status ->
            if (status == TextToSpeech.SUCCESS) {
                val arabicResult = tts?.setLanguage(Locale("ar"))
                if (arabicResult == TextToSpeech.LANG_MISSING_DATA ||
                    arabicResult == TextToSpeech.LANG_NOT_SUPPORTED
                ) {
                    tts?.language = Locale.getDefault()
                }
                ttsReady = true
            }
        }

        btnSend.setOnClickListener {
            val text = etCommand.text.toString()
            etCommand.text.clear()
            submitCommand(text)
        }

        btnMic.setOnClickListener {
            ensureAudioPermissionAndListen()
        }
    }

    private fun ensureAudioPermissionAndListen() {
        val granted = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED

        if (granted) {
            launchVoiceInput()
        } else {
            audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    private fun launchVoiceInput() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ar-EG")
            putExtra(RecognizerIntent.EXTRA_PROMPT, "تحدث الآن يا عمر...")
        }
        speechLauncher.launch(intent)
    }

    private fun submitCommand(command: String) {
        val trimmed = command.trim()
        if (trimmed.isEmpty()) return

        appendLog("أنت: $trimmed")
        lifecycleScope.launch {
            val reply = engine.handleCommand(trimmed)
            appendLog("مساعد عمر: $reply")
            speak(reply)
        }
    }

    private fun speak(text: String) {
        if (ttsReady) {
            tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "omar_reply")
        }
    }

    private fun appendLog(line: String) {
        tvLog.append("\n\n$line")
        scrollLog.post { scrollLog.fullScroll(ScrollView.FOCUS_DOWN) }
    }

    override fun onDestroy() {
        tts?.stop()
        tts?.shutdown()
        super.onDestroy()
    }
}
