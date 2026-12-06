package com.localhf.chat.data.voice

import android.content.Context
import android.media.MediaPlayer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import com.localhf.chat.data.local.SettingsDataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import java.io.FileOutputStream
import java.util.Locale

class VoiceManager(
    private val context: Context,
    private val okHttpClient: OkHttpClient,
    private val settingsDataStore: SettingsDataStore
) {
    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var mediaPlayer: MediaPlayer? = null
    private var pendingSpeakText: String? = null
    private var pendingMessageId: Long? = null

    private val _speakingMessageId = MutableStateFlow<Long?>(null)
    val speakingMessageId: StateFlow<Long?> = _speakingMessageId.asStateFlow()

    init {
        tts = TextToSpeech(context.applicationContext) { status ->
            ttsReady = status == TextToSpeech.SUCCESS
            if (ttsReady) {
                tts?.language = Locale.getDefault()
                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {}
                    override fun onDone(utteranceId: String?) {
                        _speakingMessageId.value = null
                    }
                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        _speakingMessageId.value = null
                    }
                })
                pendingSpeakText?.let { text ->
                    val id = pendingMessageId
                    pendingSpeakText = null
                    pendingMessageId = null
                    speakWithAndroidTts(id ?: -1L, text)
                }
            }
        }
    }

    fun speak(messageId: Long, rawText: String) {
        val cleanText = sanitizeForSpeech(rawText)
        if (cleanText.isBlank()) return

        if (_speakingMessageId.value == messageId) {
            stop()
            return
        }
        stop()
        _speakingMessageId.value = messageId

        scope.launch {
            val prefs = settingsDataStore.settingsFlow.first()
            if (prefs.elevenLabsApiKey.isNotBlank()) {
                val ok = trySpeakWithElevenLabs(cleanText, prefs.elevenLabsApiKey, prefs.elevenLabsVoiceId)
                if (ok) return@launch
            }
            speakWithAndroidTts(messageId, cleanText)
        }
    }

    fun stop() {
        pendingSpeakText = null
        pendingMessageId = null
        runCatching { tts?.stop() }
        runCatching {
            mediaPlayer?.stop()
            mediaPlayer?.release()
        }
        mediaPlayer = null
        _speakingMessageId.value = null
    }

    private fun speakWithAndroidTts(messageId: Long, text: String) {
        if (!ttsReady) {
            pendingSpeakText = text
            pendingMessageId = messageId
            return
        }
        _speakingMessageId.value = messageId
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "msg_$messageId")
    }

    private suspend fun trySpeakWithElevenLabs(
        text: String,
        apiKey: String,
        voiceId: String
    ): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val url = "https://api.elevenlabs.io/v1/text-to-speech/$voiceId"
            val payload = buildJsonObject {
                put("text", JsonPrimitive(text.take(2500)))
                put("model_id", JsonPrimitive("eleven_multilingual_v2"))
            }.toString()

            val req = Request.Builder()
                .url(url)
                .header("xi-api-key", apiKey.trim())
                .header("Accept", "audio/mpeg")
                .post(payload.toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()

            val audioFile = File(context.cacheDir, "tts_elevenlabs.mp3")
            okHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext false
                val bytes = resp.body?.bytes() ?: return@withContext false
                FileOutputStream(audioFile).use { it.write(bytes) }
            }

            withContext(Dispatchers.Main) {
                val player = MediaPlayer().apply {
                    setDataSource(audioFile.absolutePath)
                    setOnCompletionListener {
                        it.release()
                        mediaPlayer = null
                        _speakingMessageId.value = null
                    }
                    setOnErrorListener { mp, _, _ ->
                        mp.release()
                        mediaPlayer = null
                        _speakingMessageId.value = null
                        true
                    }
                    prepare()
                    start()
                }
                mediaPlayer = player
            }
            true
        }.getOrDefault(false)
    }

    private fun sanitizeForSpeech(raw: String): String {
        return raw
            .replace(Regex("```[\\s\\S]*?```"), " code snippet ")
            .replace("`", "")
            .replace("**", "")
            .replace("#", "")
            .replace(Regex("\\s+"), " ")
            .trim()
    }
}
