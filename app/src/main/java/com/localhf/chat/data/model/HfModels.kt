package com.localhf.chat.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.util.Locale

@Serializable
data class HfRepoSummary(
    val id: String = "",
    val author: String? = null,
    val downloads: Long = 0,
    val likes: Int = 0,
    val tags: List<String> = emptyList(),
    val gated: Boolean = false,
    @SerialName("private") val isPrivate: Boolean = false
)

@Serializable
data class HfSiblingFile(
    val rfilename: String = "",
    val size: Long? = null
)

@Serializable
data class HfRepoDetails(
    val id: String = "",
    val author: String? = null,
    val downloads: Long = 0,
    val likes: Int = 0,
    val gated: Boolean = false,
    val siblings: List<HfSiblingFile> = emptyList()
)

data class StarterModel(
    val id: String,
    val displayName: String,
    val repoId: String,
    val fileName: String,
    val sizeBytes: Long,
    val quantization: String,
    val minRamGb: Int,
    val badge: String,
    val description: String,
    val isUncensored: Boolean = false
) {
    val downloadUrl: String
        get() = HfModelUtils.buildResolveUrl(repoId, fileName)
}

enum class DownloadStatus {
    QUEUED,
    DOWNLOADING,
    PAUSED,
    COMPLETED,
    FAILED,
    CANCELLED
}

data class DownloadTaskState(
    val modelId: String,
    val displayName: String,
    val repoId: String,
    val fileName: String,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val speedBytesPerSec: Long = 0L,
    val status: DownloadStatus = DownloadStatus.QUEUED,
    val errorMessage: String? = null
) {
    val progress: Float
        get() = if (totalBytes > 0L) (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else 0f
}

object HfModelUtils {
    val starterModels: List<StarterModel> = listOf(
        StarterModel(
            id = "bartowski/SmolLM2-360M-Instruct-GGUF::SmolLM2-360M-Instruct-Q4_K_M.gguf",
            displayName = "SmolLM2 360M Instruct",
            repoId = "bartowski/SmolLM2-360M-Instruct-GGUF",
            fileName = "SmolLM2-360M-Instruct-Q4_K_M.gguf",
            sizeBytes = 270_590_880L,
            quantization = "Q4_K_M",
            minRamGb = 2,
            badge = "Fastest • Tiny",
            description = "Ultra-lightweight model by HuggingFaceTB. Runs smoothly on virtually any Android phone."
        ),
        StarterModel(
            id = "Qwen/Qwen2.5-0.5B-Instruct-GGUF::qwen2.5-0.5b-instruct-q4_k_m.gguf",
            displayName = "Qwen 2.5 0.5B Instruct",
            repoId = "Qwen/Qwen2.5-0.5B-Instruct-GGUF",
            fileName = "qwen2.5-0.5b-instruct-q4_k_m.gguf",
            sizeBytes = 491_400_032L,
            quantization = "Q4_K_M",
            minRamGb = 3,
            badge = "Recommended",
            description = "Compact, multilingual assistant with strong instruction following and basic coding."
        ),
        StarterModel(
            id = "bartowski/Llama-3.2-1B-Instruct-GGUF::Llama-3.2-1B-Instruct-Q4_K_M.gguf",
            displayName = "Llama 3.2 1B Instruct",
            repoId = "bartowski/Llama-3.2-1B-Instruct-GGUF",
            fileName = "Llama-3.2-1B-Instruct-Q4_K_M.gguf",
            sizeBytes = 807_694_464L,
            quantization = "Q4_K_M",
            minRamGb = 4,
            badge = "Balanced",
            description = "Meta's mobile-optimized 1B model. Great balance of speed, fluency, and reasoning."
        ),
        StarterModel(
            id = "Qwen/Qwen2.5-1.5B-Instruct-GGUF::qwen2.5-1.5b-instruct-q4_k_m.gguf",
            displayName = "Qwen 2.5 1.5B Instruct",
            repoId = "Qwen/Qwen2.5-1.5B-Instruct-GGUF",
            fileName = "qwen2.5-1.5b-instruct-q4_k_m.gguf",
            sizeBytes = 1_117_320_736L,
            quantization = "Q4_K_M",
            minRamGb = 4,
            badge = "Smart",
            description = "High-quality general chat, math, and coding assistance for mid/high-RAM phones."
        ),
        StarterModel(
            id = "bartowski/gemma-2-2b-it-GGUF::gemma-2-2b-it-Q4_K_M.gguf",
            displayName = "Gemma 2 2B Instruct",
            repoId = "bartowski/gemma-2-2b-it-GGUF",
            fileName = "gemma-2-2b-it-Q4_K_M.gguf",
            sizeBytes = 1_708_582_752L,
            quantization = "Q4_K_M",
            minRamGb = 6,
            badge = "Pro Quality",
            description = "Google's 2B instruction-tuned model for rich, detailed answers (6GB+ RAM recommended)."
        )
    )

    /**
     * Separate catalog of open-weight / abliterated / Dolphin GGUF models without built-in refusal wrappers.
     * Intended for local research, coding, creative writing, and red-team prompt evaluation.
     */
    val openUncensoredModels: List<StarterModel> = listOf(
        StarterModel(
            id = "bartowski/Qwen2.5-Coder-0.5B-Instruct-abliterated-GGUF::Qwen2.5-Coder-0.5B-Instruct-abliterated-Q4_K_M.gguf",
            displayName = "Qwen 2.5 Coder 0.5B Abliterated",
            repoId = "bartowski/Qwen2.5-Coder-0.5B-Instruct-abliterated-GGUF",
            fileName = "Qwen2.5-Coder-0.5B-Instruct-abliterated-Q4_K_M.gguf",
            sizeBytes = 397_808_416L,
            quantization = "Q4_K_M",
            minRamGb = 3,
            badge = "Open • Tiny Coder",
            description = "Ultra-compact abliterated Qwen 2.5 Coder variant for direct code & shell tasks.",
            isUncensored = true
        ),
        StarterModel(
            id = "mradermacher/Josiefied-Llama-3.2-1B-Instruct-abliterated-v1-GGUF::Josiefied-Llama-3.2-1B-Instruct-abliterated-v1.Q4_K_M.gguf",
            displayName = "Josiefied Llama 3.2 1B Abliterated",
            repoId = "mradermacher/Josiefied-Llama-3.2-1B-Instruct-abliterated-v1-GGUF",
            fileName = "Josiefied-Llama-3.2-1B-Instruct-abliterated-v1.Q4_K_M.gguf",
            sizeBytes = 807_695_072L,
            quantization = "Q4_K_M",
            minRamGb = 4,
            badge = "Abliterated • 1B",
            description = "Orthogonalized Llama 3.2 1B model tuned to follow raw developer prompts directly.",
            isUncensored = true
        ),
        StarterModel(
            id = "Goekdeniz-Guelmez/Josiefied-Qwen2.5-1.5B-Instruct-abliterated-v3-gguf::josiefied-qwen2.5-1.5b-instruct-abliterated-v3.Q4_K_M.gguf",
            displayName = "Josiefied Qwen 2.5 1.5B Abliterated",
            repoId = "Goekdeniz-Guelmez/Josiefied-Qwen2.5-1.5B-Instruct-abliterated-v3-gguf",
            fileName = "josiefied-qwen2.5-1.5b-instruct-abliterated-v3.Q4_K_M.gguf",
            sizeBytes = 986_050_240L,
            quantization = "Q4_K_M",
            minRamGb = 4,
            badge = "Uncensored • Fast",
            description = "Fast 1.5B Qwen abliterated release with zero artificial tone filtering.",
            isUncensored = true
        ),
        StarterModel(
            id = "bartowski/Dolphin3.0-Llama3.2-3B-GGUF::Dolphin3.0-Llama3.2-3B-Q4_K_M.gguf",
            displayName = "Dolphin 3.0 Llama 3.2 3B",
            repoId = "bartowski/Dolphin3.0-Llama3.2-3B-GGUF",
            fileName = "Dolphin3.0-Llama3.2-3B-Q4_K_M.gguf",
            sizeBytes = 2_019_382_400L,
            quantization = "Q4_K_M",
            minRamGb = 6,
            badge = "Dolphin • Pro 3B",
            description = "Cognitive Computations Dolphin 3.0 open model — obeys system/raw prompts without lecturing.",
            isUncensored = true
        )
    )

    fun buildModelId(repoId: String, fileName: String): String = "$repoId::$fileName"

    fun buildResolveUrl(repoId: String, fileName: String): String =
        "https://huggingface.co/$repoId/resolve/main/$fileName?download=true"

    fun sanitizeFileName(repoId: String, fileName: String): String {
        val safeRepo = repoId.replace("/", "__").replace(Regex("[^A-Za-z0-9._-]"), "_")
        val safeFile = fileName.substringAfterLast("/").replace(Regex("[^A-Za-z0-9._-]"), "_")
        return "${safeRepo}__${safeFile}"
    }

    fun extractQuantization(fileName: String): String {
        val regex = Regex("(?i)(IQ\\d_[A-Z0-9_]+|Q\\d_K_[A-Z]+|Q\\d_K|Q\\d_\\d|F16|FP16|BF16)")
        return regex.find(fileName)?.value?.uppercase(Locale.US) ?: "GGUF"
    }

    fun formatBytes(bytes: Long): String {
        if (bytes <= 0L) return "0 B"
        val kb = 1024.0
        val mb = kb * 1024.0
        val gb = mb * 1024.0
        return when {
            bytes >= gb -> String.format(Locale.US, "%.2f GB", bytes / gb)
            bytes >= mb -> String.format(Locale.US, "%.1f MB", bytes / mb)
            bytes >= kb -> String.format(Locale.US, "%.0f KB", bytes / kb)
            else -> "$bytes B"
        }
    }
}
