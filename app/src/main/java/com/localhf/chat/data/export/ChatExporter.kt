package com.localhf.chat.data.export

import com.localhf.chat.data.local.ConversationEntity
import com.localhf.chat.data.local.MessageEntity
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Serializable
data class ExportedMessage(
    val role: String,
    val content: String,
    val modelName: String? = null,
    val tokensPerSec: Float? = null,
    val createdAt: Long
)

@Serializable
data class ExportedConversation(
    val title: String,
    val exportedAt: Long,
    val messageCount: Int,
    val messages: List<ExportedMessage>
)

/**
 * Formats PocketHF chats to clean Markdown or structured JSON, and estimates prompt/context token load.
 */
object ChatExporter {
    private val json = Json { prettyPrint = true; encodeDefaults = true }

    fun estimateTokens(text: String): Int = if (text.isBlank()) 0 else ((text.length + 3) / 4).coerceAtLeast(1)

    fun estimateConversationTokens(messages: List<MessageEntity>): Int =
        messages.sumOf { estimateTokens(it.content) + 4 }

    fun toMarkdown(conversation: ConversationEntity?, messages: List<MessageEntity>): String {
        val df = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
        val title = conversation?.title?.ifBlank { "PocketHF Conversation" } ?: "PocketHF Conversation"
        return buildString {
            appendLine("# $title")
            appendLine("_Exported ${df.format(Date())} • ${messages.size} messages_")
            appendLine()
            messages.forEach { msg ->
                val speaker = if (msg.role == "user") "User" else msg.modelName ?: "Assistant"
                val speed = msg.tokensPerSec?.let { String.format(Locale.US, " (%.1f tok/s)", it) } ?: ""
                appendLine("### $speaker$speed")
                appendLine(msg.content)
                appendLine()
            }
        }
    }

    fun toJson(conversation: ConversationEntity?, messages: List<MessageEntity>): String {
        val payload = ExportedConversation(
            title = conversation?.title ?: "PocketHF Conversation",
            exportedAt = System.currentTimeMillis(),
            messageCount = messages.size,
            messages = messages.map {
                ExportedMessage(
                    role = it.role,
                    content = it.content,
                    modelName = it.modelName,
                    tokensPerSec = it.tokensPerSec,
                    createdAt = it.createdAt
                )
            }
        )
        return json.encodeToString(payload)
    }
}
