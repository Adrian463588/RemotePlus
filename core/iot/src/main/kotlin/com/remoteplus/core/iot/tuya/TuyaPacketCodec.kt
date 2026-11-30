package com.remoteplus.core.iot.tuya

import com.remoteplus.core.model.TuyaProtocolVersion
import com.remoteplus.core.nativebridge.NativeBridge
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

object TuyaCommands {
    const val SESS_KEY_NEG_START = 0x03
    const val SESS_KEY_NEG_RESP = 0x04
    const val SESS_KEY_NEG_FINISH = 0x05
    const val CONTROL = 0x07
    const val STATUS = 0x08
    const val HEART_BEAT = 0x09
    const val DP_QUERY = 0x0A
    const val CONTROL_NEW = 0x0D
    const val DP_QUERY_NEW = 0x10
    const val UPDATEDPS = 0x12
}

data class DecodedTuyaPacket(
    val sequence: Int,
    val command: Int,
    val returnCode: Int,
    val payloadJson: String,
    val rawPayload: ByteArray = byteArrayOf(),
)

/**
 * Pure local Tuya wire codec supporting `0x000055AA` (v3.1 / v3.3 / v3.4) and `0x00006699` (v3.5 AES-GCM).
 * Uses Rust `NativeBridge.tuyaCrc32` when native `.so` is loaded, with identical IEEE CRC-32 fallback for JVM unit tests.
 */
object TuyaPacketCodec {
    private const val PREFIX_55AA = 0x000055AA
    private const val SUFFIX_55AA = 0x0000AA55
    private const val PREFIX_6699 = 0x00006699
    private const val SUFFIX_6699 = 0x00009966

    fun computeCrc32(bytes: ByteArray): Int {
        NativeBridge.tuyaCrc32(bytes)?.let { return it }
        var crc = -1
        for (b in bytes) {
            crc = crc xor (b.toInt() and 0xFF)
            repeat(8) {
                crc = if ((crc and 1) != 0) (crc ushr 1) xor -0x12477ce0 else (crc ushr 1)
            }
        }
        return crc.inv()
    }

    fun hmacSha256(key: ByteArray, data: ByteArray): ByteArray {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(key, "HmacSHA256"))
        return mac.doFinal(data)
    }

    fun aesEcbEncrypt(key: ByteArray, plain: ByteArray): ByteArray {
        val cipher = Cipher.getInstance("AES/ECB/PKCS5Padding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(normalizeAesKey16(key), "AES"))
        return cipher.doFinal(plain)
    }

    fun aesEcbDecrypt(key: ByteArray, encrypted: ByteArray): ByteArray {
        val cipher = Cipher.getInstance("AES/ECB/PKCS5Padding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(normalizeAesKey16(key), "AES"))
        return cipher.doFinal(encrypted)
    }

    fun deriveV34SessionKey(localKey: ByteArray, clientNonce: ByteArray, serverNonce: ByteArray): ByteArray {
        require(clientNonce.size == 16 && serverNonce.size == 16)
        val xored = ByteArray(16) { idx -> (clientNonce[idx].toInt() xor serverNonce[idx].toInt()).toByte() }
        val cipher = Cipher.getInstance("AES/ECB/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(normalizeAesKey16(localKey), "AES"))
        return cipher.doFinal(xored)
    }

    fun encodePacket(
        version: TuyaProtocolVersion,
        sequence: Int,
        command: Int,
        payloadBytes: ByteArray,
        sessionOrLocalKey: ByteArray,
        includeVersionHeader: Boolean = true,
    ): ByteArray = when (version) {
        TuyaProtocolVersion.V3_1 -> encodeV31(sequence, command, payloadBytes, sessionOrLocalKey)
        TuyaProtocolVersion.V3_3 -> encodeV33(sequence, command, payloadBytes, sessionOrLocalKey, includeVersionHeader)
        TuyaProtocolVersion.V3_4 -> encodeV34(sequence, command, payloadBytes, sessionOrLocalKey, includeVersionHeader)
        TuyaProtocolVersion.V3_5 -> encodeV35(sequence, command, payloadBytes, sessionOrLocalKey)
    }

    fun decodePacket(
        version: TuyaProtocolVersion,
        packet: ByteArray,
        sessionOrLocalKey: ByteArray,
    ): Result<DecodedTuyaPacket> {
        if (packet.size < 24) return Result.failure(IllegalArgumentException("Packet too short: ${packet.size}"))
        val buf = ByteBuffer.wrap(packet).order(ByteOrder.BIG_ENDIAN)
        val prefix = buf.int
        return when {
            prefix == PREFIX_6699 || version == TuyaProtocolVersion.V3_5 ->
                decodeV35(packet, sessionOrLocalKey)
            prefix == PREFIX_55AA && version == TuyaProtocolVersion.V3_4 ->
                decodeV34(packet, sessionOrLocalKey)
            prefix == PREFIX_55AA ->
                decodeV31OrV33(version, packet, sessionOrLocalKey)
            else -> Result.failure(IllegalArgumentException("Unsupported packet prefix 0x${prefix.toString(16)}"))
        }
    }

    private fun encodeV31(sequence: Int, command: Int, payload: ByteArray, key: ByteArray): ByteArray {
        val body = if (command == TuyaCommands.CONTROL && payload.isNotEmpty()) {
            val encrypted = aesEcbEncrypt(key, payload)
            val b64 = java.util.Base64.getEncoder().encodeToString(encrypted)
            val sigInput = "data=$b64||lpv=3.1||${String(key, Charsets.UTF_8)}"
            val md5Hex = MessageDigest.getInstance("MD5")
                .digest(sigInput.toByteArray(Charsets.UTF_8))
                .joinToString("") { "%02x".format(it) }
                .substring(8, 24)
            "3.1$md5Hex$b64".toByteArray(Charsets.UTF_8)
        } else {
            payload
        }
        return wrap55aaCrc(sequence, command, body)
    }

    private fun encodeV33(
        sequence: Int,
        command: Int,
        payload: ByteArray,
        key: ByteArray,
        includeHeader: Boolean,
    ): ByteArray {
        val body = if (command != TuyaCommands.DP_QUERY && command != TuyaCommands.HEART_BEAT && payload.isNotEmpty()) {
            val enc = aesEcbEncrypt(key, payload)
            if (includeHeader) {
                ByteArray(15 + enc.size).apply {
                    "3.3".toByteArray(Charsets.US_ASCII).copyInto(this, 0)
                    enc.copyInto(this, 15)
                }
            } else {
                enc
            }
        } else {
            payload
        }
        return wrap55aaCrc(sequence, command, body)
    }

    private fun encodeV34(
        sequence: Int,
        command: Int,
        payload: ByteArray,
        key: ByteArray,
        includeHeader: Boolean,
    ): ByteArray {
        val rawBody = if (
            includeHeader &&
            command != TuyaCommands.SESS_KEY_NEG_START &&
            command != TuyaCommands.SESS_KEY_NEG_FINISH &&
            command != TuyaCommands.DP_QUERY_NEW &&
            command != TuyaCommands.HEART_BEAT
        ) {
            ByteArray(15 + payload.size).apply {
                "3.4".toByteArray(Charsets.US_ASCII).copyInto(this, 0)
                payload.copyInto(this, 15)
            }
        } else {
            payload
        }
        val encryptedBody = aesEcbEncrypt(key, rawBody)
        val declaredLen = encryptedBody.size + 36 // 32 HMAC + 4 suffix
        val headAndBody = ByteBuffer.allocate(16 + encryptedBody.size).order(ByteOrder.BIG_ENDIAN).apply {
            putInt(PREFIX_55AA)
            putInt(sequence)
            putInt(command)
            putInt(declaredLen)
            put(encryptedBody)
        }.array()
        val hmac = hmacSha256(normalizeAesKey16(key), headAndBody)
        return ByteBuffer.allocate(headAndBody.size + 36).order(ByteOrder.BIG_ENDIAN).apply {
            put(headAndBody)
            put(hmac)
            putInt(SUFFIX_55AA)
        }.array()
    }

    private fun encodeV35(sequence: Int, command: Int, payload: ByteArray, key: ByteArray): ByteArray {
        val iv = ByteArray(12).also { SecureRandom().nextBytes(it) }
        val inner = ByteBuffer.allocate(4 + payload.size).order(ByteOrder.BIG_ENDIAN).apply {
            putInt(0)
            put(payload)
        }.array()
        val bodyLen = iv.size + inner.size + 16
        val header = ByteBuffer.allocate(18).order(ByteOrder.BIG_ENDIAN).apply {
            putInt(PREFIX_6699)
            putShort(0)
            putInt(sequence)
            putInt(command)
            putInt(bodyLen)
        }.array()
        val aad = header.copyOfRange(4, 18)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(normalizeAesKey16(key), "AES"), GCMParameterSpec(128, iv))
        cipher.updateAAD(aad)
        val encryptedWithTag = cipher.doFinal(inner)
        return ByteBuffer.allocate(header.size + iv.size + encryptedWithTag.size + 4).order(ByteOrder.BIG_ENDIAN).apply {
            put(header)
            put(iv)
            put(encryptedWithTag)
            putInt(SUFFIX_6699)
        }.array()
    }

    private fun wrap55aaCrc(sequence: Int, command: Int, body: ByteArray): ByteArray {
        val declaredLen = body.size + 8
        val headAndBody = ByteBuffer.allocate(16 + body.size).order(ByteOrder.BIG_ENDIAN).apply {
            putInt(PREFIX_55AA)
            putInt(sequence)
            putInt(command)
            putInt(declaredLen)
            put(body)
        }.array()
        val crc = computeCrc32(headAndBody)
        return ByteBuffer.allocate(headAndBody.size + 8).order(ByteOrder.BIG_ENDIAN).apply {
            put(headAndBody)
            putInt(crc)
            putInt(SUFFIX_55AA)
        }.array()
    }

    private fun decodeV31OrV33(
        version: TuyaProtocolVersion,
        packet: ByteArray,
        key: ByteArray,
    ): Result<DecodedTuyaPacket> {
        val total = packet.size
        val suffix = ByteBuffer.wrap(packet, total - 4, 4).order(ByteOrder.BIG_ENDIAN).int
        if (suffix != SUFFIX_55AA) return Result.failure(IllegalArgumentException("Invalid 55AA suffix"))
        val declaredLen = ByteBuffer.wrap(packet, 12, 4).order(ByteOrder.BIG_ENDIAN).int
        if (declaredLen < 8 || 16 + declaredLen != total) {
            return Result.failure(IllegalArgumentException("55AA length mismatch"))
        }
        val expectedCrc = ByteBuffer.wrap(packet, total - 8, 4).order(ByteOrder.BIG_ENDIAN).int
        val actualCrc = computeCrc32(packet.copyOfRange(0, total - 8))
        if (expectedCrc != actualCrc) return Result.failure(IllegalArgumentException("CRC32 mismatch"))

        val seq = ByteBuffer.wrap(packet, 4, 4).order(ByteOrder.BIG_ENDIAN).int
        val cmd = ByteBuffer.wrap(packet, 8, 4).order(ByteOrder.BIG_ENDIAN).int
        val bodyAfterHeaderLen = total - 8 - 16
        val startsWithKnownHeaderOrJson = packet[16] == '{'.code.toByte() ||
            (bodyAfterHeaderLen >= 3 && String(packet, 16, 3, Charsets.US_ASCII).let { it == "3.1" || it == "3.3" })
        val looksLikeRetCode = !startsWithKnownHeaderOrJson &&
            bodyAfterHeaderLen >= 4 &&
            packet[16] == 0.toByte() &&
            packet[17] == 0.toByte() &&
            packet[18] == 0.toByte() &&
            (packet[19].toInt() and 0xFF) <= 16 &&
            (
                bodyAfterHeaderLen == 4 ||
                    packet[20] == '{'.code.toByte() ||
                    (bodyAfterHeaderLen >= 7 && String(packet, 20, 3, Charsets.US_ASCII).let { it == "3.1" || it == "3.3" }) ||
                    (version == TuyaProtocolVersion.V3_3 && (bodyAfterHeaderLen - 4) % 16 == 0)
                )
        val returnCode = if (looksLikeRetCode) ByteBuffer.wrap(packet, 16, 4).order(ByteOrder.BIG_ENDIAN).int else 0
        val payloadOffset = if (looksLikeRetCode) 20 else 16
        val payloadBytes = packet.copyOfRange(payloadOffset, total - 8)
        if (payloadBytes.isEmpty()) {
            return Result.success(DecodedTuyaPacket(seq, cmd, returnCode, "", payloadBytes))
        }

        val decodedText = try {
            if (version == TuyaProtocolVersion.V3_3 && payloadBytes.size >= 15 &&
                String(payloadBytes, 0, 3, Charsets.US_ASCII) == "3.3"
            ) {
                String(aesEcbDecrypt(key, payloadBytes.copyOfRange(15, payloadBytes.size)), Charsets.UTF_8)
            } else if (version == TuyaProtocolVersion.V3_3 && payloadBytes[0] != '{'.code.toByte()) {
                String(aesEcbDecrypt(key, payloadBytes), Charsets.UTF_8)
            } else if (version == TuyaProtocolVersion.V3_1 && payloadBytes.size > 19 &&
                String(payloadBytes, 0, 3, Charsets.US_ASCII) == "3.1"
            ) {
                val b64 = String(payloadBytes, 19, payloadBytes.size - 19, Charsets.UTF_8)
                String(aesEcbDecrypt(key, java.util.Base64.getDecoder().decode(b64)), Charsets.UTF_8)
            } else {
                String(payloadBytes, Charsets.UTF_8)
            }
        } catch (ex: Exception) {
            return Result.failure(IllegalArgumentException("Failed decrypting Tuya payload: ${ex.message}"))
        }
        return Result.success(DecodedTuyaPacket(seq, cmd, returnCode, decodedText, payloadBytes))
    }

    private fun decodeV34(packet: ByteArray, key: ByteArray): Result<DecodedTuyaPacket> {
        val total = packet.size
        if (total < 16 + 36) return Result.failure(IllegalArgumentException("v3.4 packet too short"))
        val suffix = ByteBuffer.wrap(packet, total - 4, 4).order(ByteOrder.BIG_ENDIAN).int
        if (suffix != SUFFIX_55AA) return Result.failure(IllegalArgumentException("Invalid 55AA suffix"))
        val declaredLen = ByteBuffer.wrap(packet, 12, 4).order(ByteOrder.BIG_ENDIAN).int
        if (16 + declaredLen != total) return Result.failure(IllegalArgumentException("v3.4 length mismatch"))
        val expectedHmac = packet.copyOfRange(total - 36, total - 4)
        val actualHmac = hmacSha256(normalizeAesKey16(key), packet.copyOfRange(0, total - 36))
        if (!MessageDigest.isEqual(expectedHmac, actualHmac)) {
            return Result.failure(IllegalArgumentException("v3.4 HMAC mismatch"))
        }
        val seq = ByteBuffer.wrap(packet, 4, 4).order(ByteOrder.BIG_ENDIAN).int
        val cmd = ByteBuffer.wrap(packet, 8, 4).order(ByteOrder.BIG_ENDIAN).int
        val regionLen = total - 36 - 16
        val hasRetCode = when {
            regionLen == 4 -> true
            regionLen % 16 == 0 -> false
            regionLen >= 20 && (regionLen - 4) % 16 == 0 -> true
            else -> false
        }
        val returnCode = if (hasRetCode) ByteBuffer.wrap(packet, 16, 4).order(ByteOrder.BIG_ENDIAN).int else 0
        val encStart = if (hasRetCode) 20 else 16
        val encBytes = packet.copyOfRange(encStart, total - 36)
        if (encBytes.isEmpty()) return Result.success(DecodedTuyaPacket(seq, cmd, returnCode, "", encBytes))
        val decrypted = try {
            aesEcbDecrypt(key, encBytes)
        } catch (ex: Exception) {
            return Result.failure(IllegalArgumentException("v3.4 AES decrypt failed: ${ex.message}"))
        }
        val cleanBytes = if (decrypted.size >= 15 && String(decrypted, 0, 3, Charsets.US_ASCII) == "3.4") {
            decrypted.copyOfRange(15, decrypted.size)
        } else {
            decrypted
        }
        return Result.success(DecodedTuyaPacket(seq, cmd, returnCode, String(cleanBytes, Charsets.UTF_8), cleanBytes))
    }

    private fun decodeV35(packet: ByteArray, key: ByteArray): Result<DecodedTuyaPacket> {
        val total = packet.size
        if (total < 18 + 12 + 16 + 4) return Result.failure(IllegalArgumentException("v3.5 packet too short"))
        val suffix = ByteBuffer.wrap(packet, total - 4, 4).order(ByteOrder.BIG_ENDIAN).int
        if (suffix != SUFFIX_6699) return Result.failure(IllegalArgumentException("Invalid 6699 suffix"))
        val seq = ByteBuffer.wrap(packet, 6, 4).order(ByteOrder.BIG_ENDIAN).int
        val cmd = ByteBuffer.wrap(packet, 10, 4).order(ByteOrder.BIG_ENDIAN).int
        val aad = packet.copyOfRange(4, 18)
        val iv = packet.copyOfRange(18, 30)
        val cipherAndTag = packet.copyOfRange(30, total - 4)
        return try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(normalizeAesKey16(key), "AES"), GCMParameterSpec(128, iv))
            cipher.updateAAD(aad)
            val plain = cipher.doFinal(cipherAndTag)
            val rc = if (plain.size >= 4) ByteBuffer.wrap(plain, 0, 4).order(ByteOrder.BIG_ENDIAN).int else 0
            val jsonBytes = if (plain.size >= 4) plain.copyOfRange(4, plain.size) else plain
            Result.success(DecodedTuyaPacket(seq, cmd, rc, String(jsonBytes, Charsets.UTF_8), jsonBytes))
        } catch (ex: Exception) {
            Result.failure(IllegalArgumentException("v3.5 GCM decrypt failed: ${ex.message}"))
        }
    }

    private fun normalizeAesKey16(key: ByteArray): ByteArray = when {
        key.size == 16 -> key
        key.size > 16 -> key.copyOfRange(0, 16)
        else -> ByteArray(16).also { key.copyInto(it, 0) }
    }
}
