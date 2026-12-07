package com.localhf.chat.data.files

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class IncomingShareItem(
    val uri: Uri? = null,
    val displayName: String,
    val mimeType: String,
    val sharedText: String? = null
) {
    val isGguf: Boolean get() = displayName.endsWith(".gguf", ignoreCase = true)
}

/**
 * Holds content shared into PocketHF from other Android apps (ACTION_SEND / ACTION_VIEW)
 * until the user routes it to Chat, Workspace, or GGUF Model Import.
 */
object IncomingShare {
    private val _pending = MutableStateFlow<IncomingShareItem?>(null)
    val pending: StateFlow<IncomingShareItem?> = _pending.asStateFlow()

    fun clear() {
        _pending.value = null
    }

    fun inspectIntent(context: Context, intent: Intent?): IncomingShareItem? {
        if (intent == null) return null
        val action = intent.action ?: return null
        if (action != Intent.ACTION_SEND && action != Intent.ACTION_VIEW) return null

        val plainText = intent.getStringExtra(Intent.EXTRA_TEXT)
        val subject = intent.getStringExtra(Intent.EXTRA_SUBJECT)
        val uri: Uri? = when (action) {
            Intent.ACTION_VIEW -> intent.data
            Intent.ACTION_SEND -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
            } else {
                @Suppress("DEPRECATION")
                intent.getParcelableExtra(Intent.EXTRA_STREAM)
            }
            else -> null
        }

        if (uri != null) {
            var name: String? = null
            if (uri.scheme == "content") {
                runCatching {
                    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                        if (c.moveToFirst()) {
                            val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                            if (idx >= 0) name = c.getString(idx)
                        }
                    }
                }
            }
            val finalName = (name ?: uri.lastPathSegment?.substringAfterLast('/') ?: "shared_file")
                .replace('/', '_')
            val mime = context.contentResolver.getType(uri) ?: intent.type ?: "application/octet-stream"
            return IncomingShareItem(uri = uri, displayName = finalName, mimeType = mime, sharedText = plainText)
        }

        if (!plainText.isNullOrBlank()) {
            return IncomingShareItem(
                displayName = subject?.take(40)?.ifBlank { "Shared Snippet" } ?: "Shared Snippet",
                mimeType = intent.type ?: "text/plain",
                sharedText = plainText
            )
        }
        return null
    }

    fun offerFromIntent(context: Context, intent: Intent?) {
        inspectIntent(context, intent)?.let { _pending.value = it }
    }
}
