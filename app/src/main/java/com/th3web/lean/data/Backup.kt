package com.th3web.lean.data

import android.util.Base64
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.Transient
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import com.th3web.lean.BuildConfig
import java.security.SecureRandom
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

@Serializable
data class BackupPayload(
    val version: Int = 1,
    val platform: String = "android",
    val appVersion: String = "",
    val createdAt: String = "",
    val store: StoreData = StoreData(),
    val settings: Settings? = null,
    @Transient val settingsFields: Set<String>? = null,
)

@Serializable
private data class EncryptedWrapper(
    val leanBackup: Int? = null,
    val mode: String = "password",
    val iterations: Int? = null,
    val salt: String = "",
    val iv: String = "",
    val data: String = "",
)

object Backup {
    class WrongPassword : Exception()

    class NotALeanBackup : Exception()

    class Corrupt : Exception()

    class TooNew : Exception()

    private const val MAGIC_V1 = 1
    private const val MAGIC_V2 = 2
    private const val MAGIC = MAGIC_V2
    private const val PBKDF2_ITERATIONS = 600_000
    private const val LEGACY_PBKDF2_ITERATIONS = 100_000
    private const val PAYLOAD_VERSION = 1
    private const val KEY_BITS = 256
    private const val GCM_TAG_BITS = 128
    private const val SALT_BYTES = 16
    private const val IV_BYTES = 12

    fun export(store: StoreData, settings: Settings, password: String): String {
        require(password.isNotEmpty()) { "backup password must not be empty" }
        val payload = BackupPayload(
            version = 1,
            platform = "android",
            appVersion = BuildConfig.VERSION_NAME,
            createdAt = isoNowUtc(),
            store = store,
            settings = settings,
        )
        val plaintext = Serialization.json.encodeToString(payload).toByteArray(Charsets.UTF_8)
        val random = SecureRandom()
        val salt = ByteArray(SALT_BYTES).also(random::nextBytes)
        val iv = ByteArray(IV_BYTES).also(random::nextBytes)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, deriveKey(password, salt, PBKDF2_ITERATIONS), GCMParameterSpec(GCM_TAG_BITS, iv))
        val encrypted = cipher.doFinal(plaintext)
        val wrapper = EncryptedWrapper(
            leanBackup = MAGIC,
            mode = "password",
            iterations = PBKDF2_ITERATIONS,
            salt = b64(salt),
            iv = b64(iv),
            data = b64(encrypted),
        )
        return Serialization.json.encodeToString(wrapper)
    }

    fun import(wrapperJson: String, password: String): BackupPayload {
        require(password.isNotEmpty()) { "backup password must not be empty" }
        val wrapper = runCatching {
            Serialization.json.decodeFromString<EncryptedWrapper>(wrapperJson)
        }.getOrElse { throw NotALeanBackup() }
        if (wrapper.leanBackup != MAGIC_V1 && wrapper.leanBackup != MAGIC_V2) throw NotALeanBackup()
        if (wrapper.mode != "password") throw Corrupt()
        val salt = b64d(wrapper.salt) ?: throw Corrupt()
        val iv = b64d(wrapper.iv) ?: throw Corrupt()
        val data = b64d(wrapper.data) ?: throw Corrupt()
        val plaintext = try {
            val iterations = wrapper.iterations ?: LEGACY_PBKDF2_ITERATIONS
            if (iterations < 1) throw Corrupt()
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, deriveKey(password, salt, iterations), GCMParameterSpec(GCM_TAG_BITS, iv))
            cipher.doFinal(data)
        } catch (e: AEADBadTagException) {
            throw WrongPassword()
        } catch (e: Exception) {
            throw Corrupt()
        }
        val payload = try {
            val root = Serialization.json.parseToJsonElement(
                String(plaintext, Charsets.UTF_8),
            ) as? JsonObject ?: throw SerializationException("payload root is not an object")
            val decoded = Serialization.json.decodeFromJsonElement<BackupPayload>(root)
            decoded.copy(settingsFields = (root["settings"] as? JsonObject)?.keys)
        } catch (e: SerializationException) {
            throw Corrupt()
        }
        if (payload.version > PAYLOAD_VERSION) throw TooNew()
        return payload
    }

    fun suggestedFileName(): String =
        "lean-backup-${utcFormat("yyyy-MM-dd-HHmm").format(Date())}.json"

    private fun deriveKey(password: String, salt: ByteArray, iterations: Int): SecretKeySpec {
        val spec = PBEKeySpec(password.toCharArray(), salt, iterations, KEY_BITS)
        val keyBytes = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            .generateSecret(spec).encoded
        spec.clearPassword()
        return SecretKeySpec(keyBytes, "AES").also { java.util.Arrays.fill(keyBytes, 0) }
    }

    private fun isoNowUtc(): String = utcFormat("yyyy-MM-dd'T'HH:mm:ss'Z'").format(Date())

    private fun utcFormat(pattern: String): SimpleDateFormat =
        SimpleDateFormat(pattern, Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }

    private fun b64(bytes: ByteArray): String = Base64.encodeToString(bytes, Base64.NO_WRAP)

    private fun b64d(s: String): ByteArray? =
        runCatching { Base64.decode(s, Base64.NO_WRAP) }.getOrNull()?.takeIf { it.isNotEmpty() }
}
