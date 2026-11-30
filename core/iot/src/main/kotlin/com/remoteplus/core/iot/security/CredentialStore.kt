package com.remoteplus.core.iot.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import com.remoteplus.core.model.DeviceCategory
import com.remoteplus.core.model.TransportType
import com.remoteplus.core.model.TuyaDpsProfile
import com.remoteplus.core.model.TuyaProtocolVersion
import java.io.File
import java.security.KeyStore
import java.util.concurrent.ConcurrentHashMap
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

interface CredentialStore {
    fun putSecret(ref: String, plaintext: String): Boolean
    fun getSecret(ref: String): String?
    fun removeSecret(ref: String)
    fun hasSecret(ref: String): Boolean
}

class InMemoryCredentialStore : CredentialStore {
    private val map = ConcurrentHashMap<String, String>()

    override fun putSecret(ref: String, plaintext: String): Boolean {
        if (ref.isBlank() || plaintext.isEmpty()) return false
        map[ref] = plaintext
        return true
    }

    override fun getSecret(ref: String): String? = map[ref]

    override fun removeSecret(ref: String) {
        map.remove(ref)
    }

    override fun hasSecret(ref: String): Boolean = map.containsKey(ref)
}

/**
 * Hardware/AndroidKeyStore backed AES-256-GCM encrypted local credential vault stored under `noBackupFilesDir`.
 * Prevents plaintext IoT local keys or gateway tokens from entering Room backups, logs, or SAF exports.
 */
class AndroidKeystoreCredentialStore(context: Context) : CredentialStore {
    private val vaultDir = File(context.applicationContext.noBackupFilesDir, "iot_vault").apply { mkdirs() }
    private val safeNameRegex = Regex("^[A-Za-z0-9_.-]{1,96}$")

    override fun putSecret(ref: String, plaintext: String): Boolean {
        if (!safeNameRegex.matches(ref) || plaintext.isEmpty()) return false
        return try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
            val iv = cipher.iv
            val encrypted = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
            require(iv.size == 12)
            val packed = ByteArray(1 + iv.size + encrypted.size)
            packed[0] = iv.size.toByte()
            System.arraycopy(iv, 0, packed, 1, iv.size)
            System.arraycopy(encrypted, 0, packed, 1 + iv.size, encrypted.size)
            val tmp = File(vaultDir, "$ref.tmp")
            val dst = File(vaultDir, "$ref.enc")
            tmp.writeBytes(packed)
            if (!tmp.renameTo(dst)) {
                dst.writeBytes(packed)
                tmp.delete()
            }
            true
        } catch (_: Exception) {
            false
        }
    }

    override fun getSecret(ref: String): String? {
        if (!safeNameRegex.matches(ref)) return null
        val file = File(vaultDir, "$ref.enc")
        if (!file.exists()) return null
        return try {
            val packed = file.readBytes()
            if (packed.size < 14) return null
            val ivLen = packed[0].toInt() and 0xFF
            if (ivLen != 12 || packed.size <= 1 + ivLen) return null
            val iv = packed.copyOfRange(1, 1 + ivLen)
            val encrypted = packed.copyOfRange(1 + ivLen, packed.size)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(128, iv))
            String(cipher.doFinal(encrypted), Charsets.UTF_8)
        } catch (_: Exception) {
            null
        }
    }

    override fun removeSecret(ref: String) {
        if (!safeNameRegex.matches(ref)) return
        File(vaultDir, "$ref.enc").delete()
    }

    override fun hasSecret(ref: String): Boolean =
        safeNameRegex.matches(ref) && File(vaultDir, "$ref.enc").exists()

    private fun getOrCreateKey(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val existing = ks.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .setRandomizedEncryptionRequired(true)
                .build(),
        )
        return generator.generateKey()
    }

    private companion object {
        const val KEY_ALIAS = "remoteplus_iot_creds_v1"
    }
}

@Serializable
data class ImportedIoTCredentialEntry(
    val deviceId: String,
    val localKey: String,
    val ip: String = "",
    val name: String = "",
    val room: String = "Living Room",
    val version: String = TuyaProtocolVersion.V3_3.wireTag,
    val category: String = DeviceCategory.SMART_PLUG.name,
    val dpsProfile: String = TuyaDpsProfile.TUYA_PLUG_METERING_V1.name,
    val transport: String = TransportType.TUYA_LAN.name,
)

@Serializable
private data class CredentialBundleWrapper(
    val devices: List<ImportedIoTCredentialEntry> = emptyList(),
)

object SafCredentialImportCodec {
    private val json = Json { ignoreUnknownKeys = true }

    fun parseAuthorizedJson(rawJson: String): Result<List<ImportedIoTCredentialEntry>> {
        if (rawJson.length > 262_144) {
            return Result.failure(IllegalArgumentException("Credential file exceeds 256 KB limit."))
        }
        val entries = try {
            val trimmed = rawJson.trim()
            if (trimmed.startsWith("[")) {
                json.decodeFromString<List<ImportedIoTCredentialEntry>>(trimmed)
            } else {
                json.decodeFromString<CredentialBundleWrapper>(trimmed).devices
            }
        } catch (ex: Exception) {
            return Result.failure(IllegalArgumentException("Invalid credential JSON format: ${ex.message}"))
        }
        val valid = entries.filter { entry ->
            entry.deviceId.isNotBlank() &&
                entry.localKey.isNotBlank() &&
                entry.localKey.length in 8..64
        }
        if (valid.isEmpty()) {
            return Result.failure(IllegalArgumentException("No valid deviceId/localKey entries found."))
        }
        return Result.success(valid)
    }
}
