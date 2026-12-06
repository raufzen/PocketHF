package com.localhf.chat.data.voice

import android.content.Context
import android.media.MediaPlayer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import com.localhf.chat.data.local.SettingsDataStore
import com.localhf.chat.data.local.TtsEngine
import com.localhf.chat.data.remote.GeminiApi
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
    private val geminiApi: GeminiApi,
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

    fun speak(messageId: Long, rawText: String, forceGeminiTtsModel: String? = null) {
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
            val geminiKey = prefs.activeGeminiApiKey

            val modelToUse = forceGeminiTtsModel ?: prefs.geminiTtsModel
            val tryGeminiFirst = !geminiKey.isNullOrBlank() && modelToUse.isNotBlank() && (
                forceGeminiTtsModel != null ||
                    prefs.ttsEngine == TtsEngine.GEMINI ||
                    prefs.ttsEngine == TtsEngine.AUTO
                )

            if (tryGeminiFirst) {
                val keys = prefs.geminiApiKeys
                val ordered = (0 until keys.size).map { (prefs.activeGeminiKeyIndex + it) % keys.size }
                for (idx in ordered) {
                    val ok = trySpeakWithGeminiTts(cleanText, keys[idx], modelToUse, prefs.geminiTtsVoice)
                    if (ok) return@launch
                }
            }

            if (prefs.ttsEngine == TtsEngine.ELEVENLABS && prefs.elevenLabsApiKey.isNotBlank()) {
                val ok = trySpeakWithElevenLabs(cleanText, prefs.elevenLabsApiKey, prefs.elevenLabsVoiceId)
                if (ok) return@launch
            }

            if (prefs.ttsEngine == TtsEngine.AUTO && prefs.elevenLabsApiKey.isNotBlank()) {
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

    private suspend fun trySpeakWithGeminiTts(
        text: String,
        apiKey: String,
        modelId: String,
        voiceName: String
    ): Boolean = runCatching {
        val wavBytes = geminiApi.synthesizeSpeechWav(apiKey, modelId, text, voiceName)
        val wavFile = File(context.cacheDir, "tts_gemini.wav")
        withContext(Dispatchers.IO) {
            FileOutputStream(wavFile).use { it.write(wavBytes) }
        }
        playAudioFile(wavFile)
        true
    }.getOrDefault(false)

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
            playAudioFile(audioFile)
            true
        }.getOrDefault(false)
    }

    private suspend fun playAudioFile(file: File) = withContext(Dispatchers.Main) {
        val player = MediaPlayer().apply {
            setDataSource(file.absolutePath)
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
