package com.localhf.chat.data.security

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

@Serializable
data class PrivateVaultEntry(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val content: String,
    val category: String = "Note",
    val updatedAt: Long = System.currentTimeMillis()
)

@Serializable
private data class EncryptedVaultEnvelope(
    val saltHex: String,
    val ivHex: String,
    val cipherHex: String,
    val pinVerifierHex: String
)

/**
 * Pure AES-256-GCM + PBKDF2-HMAC-SHA256 encryption helpers for Private Space.
 */
object PrivateSpaceCrypto {
    private const val ITERATIONS = 32_000
    private val rng = SecureRandom()

    fun randomBytes(count: Int): ByteArray = ByteArray(count).also { rng.nextBytes(it) }

    fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }

    fun String.hexToBytes(): ByteArray = chunked(2).map { it.toInt(16).toByte() }.toByteArray()

    fun deriveAesKey(pin: String, salt: ByteArray): SecretKeySpec {
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val spec = PBEKeySpec(pin.toCharArray(), salt, ITERATIONS, 256)
        val raw = factory.generateSecret(spec).encoded
        return SecretKeySpec(raw, "AES")
    }

    fun hashPinVerifier(pin: String, salt: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256")
        digest.update(salt)
        digest.update(pin.toByteArray(Charsets.UTF_8))
        digest.update(":pockethf-vault".toByteArray(Charsets.UTF_8))
        return digest.digest().toHex()
    }

    fun encrypt(plainBytes: ByteArray, pin: String, salt: ByteArray): Pair<ByteArray, ByteArray> {
        val iv = randomBytes(12)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, deriveAesKey(pin, salt), GCMParameterSpec(128, iv))
        return iv to cipher.doFinal(plainBytes)
    }

    fun decrypt(cipherBytes: ByteArray, pin: String, salt: ByteArray, iv: ByteArray): ByteArray {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, deriveAesKey(pin, salt), GCMParameterSpec(128, iv))
        return cipher.doFinal(cipherBytes)
    }
}

/**
 * PIN-locked, AES-256-GCM encrypted Private Space storing sensitive developer notes, prompts, and tokens.
 */
class PrivateSpaceManager(context: Context) {
    private val vaultFile = File(context.filesDir, "private_space/vault.enc")
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    private val _isConfigured = MutableStateFlow(vaultFile.isFile)
    val isConfigured: StateFlow<Boolean> = _isConfigured.asStateFlow()

    private val _isUnlocked = MutableStateFlow(false)
    val isUnlocked: StateFlow<Boolean> = _isUnlocked.asStateFlow()

    private val _entries = MutableStateFlow<List<PrivateVaultEntry>>(emptyList())
    val entries: StateFlow<List<PrivateVaultEntry>> = _entries.asStateFlow()

    private var activePin: String? = null
    private var activeSalt: ByteArray? = null

    fun createVault(pin: String, initialEntries: List<PrivateVaultEntry> = emptyList()): Boolean {
        if (pin.length < 4) return false
        val salt = PrivateSpaceCrypto.randomBytes(16)
        activePin = pin
        activeSalt = salt
        saveEncrypted(initialEntries, pin, salt)
        _entries.value = initialEntries
        _isConfigured.value = true
        _isUnlocked.value = true
        return true
    }

    fun unlock(pin: String): Boolean {
        if (!vaultFile.isFile) return false
        return runCatching {
            val env = json.decodeFromString<EncryptedVaultEnvelope>(vaultFile.readText())
            val salt = with(PrivateSpaceCrypto) { env.saltHex.hexToBytes() }
            val verifier = PrivateSpaceCrypto.hashPinVerifier(pin, salt)
            if (!MessageDigest.isEqual(verifier.toByteArray(), env.pinVerifierHex.toByteArray())) {
                return false
            }
            val iv = with(PrivateSpaceCrypto) { env.ivHex.hexToBytes() }
            val cipher = with(PrivateSpaceCrypto) { env.cipherHex.hexToBytes() }
            val decrypted = PrivateSpaceCrypto.decrypt(cipher, pin, salt, iv)
            val decoded = json.decodeFromString<List<PrivateVaultEntry>>(decrypted.decodeToString())
            activePin = pin
            activeSalt = salt
            _entries.value = decoded
            _isUnlocked.value = true
            true
        }.getOrDefault(false)
    }

    fun lock() {
        activePin = null
        activeSalt = null
        _entries.value = emptyList()
        _isUnlocked.value = false
    }

    fun upsertEntry(title: String, content: String, category: String = "Note", existingId: String? = null) {
        val pin = activePin ?: return
        val salt = activeSalt ?: return
        val cleanTitle = title.trim().ifBlank { "Untitled Secret" }
        val updated = if (existingId == null) {
            listOf(PrivateVaultEntry(title = cleanTitle, content = content, category = category)) + _entries.value
        } else {
            _entries.value.map {
                if (it.id == existingId) it.copy(title = cleanTitle, content = content, category = category, updatedAt = System.currentTimeMillis())
                else it
            }
        }
        saveEncrypted(updated, pin, salt)
        _entries.value = updated
    }

    fun deleteEntry(id: String) {
        val pin = activePin ?: return
        val salt = activeSalt ?: return
        val updated = _entries.value.filterNot { it.id == id }
        saveEncrypted(updated, pin, salt)
        _entries.value = updated
    }

    fun wipeVault() {
        lock()
        vaultFile.delete()
        _isConfigured.value = false
    }

    private fun saveEncrypted(list: List<PrivateVaultEntry>, pin: String, salt: ByteArray) {
        vaultFile.parentFile?.mkdirs()
        val payload = json.encodeToString(list).encodeToByteArray()
        val (iv, cipher) = PrivateSpaceCrypto.encrypt(payload, pin, salt)
        val env = with(PrivateSpaceCrypto) {
            EncryptedVaultEnvelope(
                saltHex = salt.toHex(),
                ivHex = iv.toHex(),
                cipherHex = cipher.toHex(),
                pinVerifierHex = hashPinVerifier(pin, salt)
            )
        }
        vaultFile.writeText(json.encodeToString(env))
    }
}
