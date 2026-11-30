package com.remoteplus.core.iot.discovery

import com.remoteplus.core.iot.adapters.LanAddressValidator
import com.remoteplus.core.model.DeviceCategory
import com.remoteplus.core.model.TransportType
import com.remoteplus.core.model.TuyaDpsProfile
import com.remoteplus.core.model.TuyaProtocolVersion
import java.net.URI
import java.net.URLDecoder
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive

data class QrProvisioningPayload(
    val name: String,
    val ipAddress: String,
    val port: Int,
    val deviceId: String,
    val localSecret: String,
    val transportType: TransportType,
    val protocolVersion: String,
    val category: DeviceCategory,
    val dpsProfile: TuyaDpsProfile,
)

sealed interface QrParseResult {
    data class ValidLanDevice(val payload: QrProvisioningPayload) : QrParseResult
    data class UnsupportedMatter(val rawPayload: String, val reason: String) : QrParseResult
    data class Invalid(val error: String) : QrParseResult
}

/**
 * Parses offline QR provisioning payloads (local JSON or `remoteplus://pair?...` URIs),
 * strictly rejects public internet IP addresses via [LanAddressValidator], and discloses
 * native Matter (`MT:`) payloads honestly without faking commissioning support.
 */
object QrProvisioningParser {
    private val json = Json { ignoreUnknownKeys = true }

    fun parse(rawInput: String): QrParseResult {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) {
            return QrParseResult.Invalid("Empty QR payload.")
        }
        if (trimmed.startsWith("MT:", ignoreCase = true)) {
            return QrParseResult.UnsupportedMatter(
                rawPayload = trimmed,
                reason = "Standard Matter QR ('MT:...') detected. Native Matter CHIP commissioning is not bundled in offline LAN mode; use a local LAN QR or Matter bridge endpoint instead.",
            )
        }
        return when {
            trimmed.startsWith("{") -> parseJson(trimmed)
            trimmed.startsWith("remoteplus://", ignoreCase = true) -> parseUri(trimmed)
            else -> QrParseResult.Invalid(
                "Unrecognized QR format. Supply local RemotePlus JSON, 'remoteplus://pair?...' URI, or manual LAN parameters.",
            )
        }
    }

    private fun parseJson(raw: String): QrParseResult {
        val obj = try {
            json.decodeFromString<JsonObject>(raw)
        } catch (_: Exception) {
            return QrParseResult.Invalid("Malformed JSON QR payload.")
        }
        return validateFields(
            ip = obj["ip"]?.jsonPrimitive?.content.orEmpty(),
            port = obj["port"]?.jsonPrimitive?.intOrNull,
            deviceId = obj["deviceId"]?.jsonPrimitive?.content
                ?: obj["device_id"]?.jsonPrimitive?.content.orEmpty(),
            secret = obj["localKey"]?.jsonPrimitive?.content
                ?: obj["local_key"]?.jsonPrimitive?.content
                ?: obj["token"]?.jsonPrimitive?.content.orEmpty(),
            protocolRaw = obj["protocol"]?.jsonPrimitive?.content
                ?: obj["transport"]?.jsonPrimitive?.content ?: "tuya",
            versionRaw = obj["protocolVersion"]?.jsonPrimitive?.content
                ?: obj["version"]?.jsonPrimitive?.content,
            name = obj["name"]?.jsonPrimitive?.content.orEmpty(),
            categoryRaw = obj["category"]?.jsonPrimitive?.content.orEmpty(),
        )
    }

    private fun parseUri(raw: String): QrParseResult {
        val uri = try {
            URI(raw)
        } catch (_: Exception) {
            return QrParseResult.Invalid("Malformed remoteplus:// provisioning URI.")
        }
        val params = uri.rawQuery.orEmpty()
            .split("&")
            .filter { it.contains("=") }
            .associate { pair ->
                val idx = pair.indexOf('=')
                val k = URLDecoder.decode(pair.substring(0, idx), Charsets.UTF_8.name())
                val v = URLDecoder.decode(pair.substring(idx + 1), Charsets.UTF_8.name())
                k to v
            }
        return validateFields(
            ip = params["ip"].orEmpty(),
            port = params["port"]?.toIntOrNull(),
            deviceId = params["deviceId"] ?: params["device_id"].orEmpty(),
            secret = params["localKey"] ?: params["local_key"] ?: params["token"].orEmpty(),
            protocolRaw = params["protocol"] ?: params["transport"] ?: "tuya",
            versionRaw = params["protocolVersion"] ?: params["version"],
            name = params["name"].orEmpty(),
            categoryRaw = params["category"].orEmpty(),
        )
    }

    private fun validateFields(
        ip: String,
        port: Int?,
        deviceId: String,
        secret: String,
        protocolRaw: String,
        versionRaw: String?,
        name: String,
        categoryRaw: String,
    ): QrParseResult {
        val cleanIp = ip.trim()
        if (!LanAddressValidator.isAllowedLocalHost(cleanIp)) {
            return QrParseResult.Invalid(
                "Host '$cleanIp' rejected: only RFC1918 private LAN or loopback hosts are allowed offline.",
            )
        }
        val cleanId = deviceId.trim()
        if (cleanId.isEmpty()) {
            return QrParseResult.Invalid("Missing deviceId / entity_id in QR payload.")
        }
        val transport = when (protocolRaw.trim().lowercase()) {
            "tuya", "tuya_lan", "tuyalocal" -> TransportType.TUYA_LAN
            "mqtt", "tasmota", "esphome" -> TransportType.MQTT
            "ha", "home_assistant", "lan_http" -> TransportType.LAN_HTTP
            else -> return QrParseResult.Invalid("Unsupported local protocol '$protocolRaw' in offline QR.")
        }
        val cleanSecret = secret.trim()
        if (transport == TransportType.TUYA_LAN && cleanSecret.length < 8) {
            return QrParseResult.Invalid("Tuya LAN QR requires an authorized device localKey (>= 8 characters).")
        }
        val category = DeviceCategory.entries.firstOrNull {
            !it.supportsIrCatalog && (it.name.equals(categoryRaw.trim(), true) || it.labelEn.equals(categoryRaw.trim(), true))
        } ?: DeviceCategory.SMART_PLUG

        val defaultPort = when (transport) {
            TransportType.TUYA_LAN -> if (versionRaw == TuyaProtocolVersion.V3_5.wireTag) 6699 else 6668
            TransportType.MQTT -> 1883
            TransportType.LAN_HTTP -> 8123
            else -> 6668
        }
        val profile = when {
            transport == TransportType.MQTT -> TuyaDpsProfile.MQTT_SWITCH_OR_PLUG
            transport == TransportType.LAN_HTTP -> TuyaDpsProfile.HOME_ASSISTANT_ENTITY
            category == DeviceCategory.SMART_PUMP -> TuyaDpsProfile.TUYA_PUMP_PLUG
            category == DeviceCategory.SMART_STRIP -> TuyaDpsProfile.TUYA_POWER_STRIP
            category == DeviceCategory.SMART_CURTAIN -> TuyaDpsProfile.TUYA_CURTAIN
            category == DeviceCategory.SMART_BULB -> TuyaDpsProfile.TUYA_BULB_RGBCW
            category == DeviceCategory.SENSOR_TEMP -> TuyaDpsProfile.TUYA_SENSOR_ENV
            category == DeviceCategory.SENSOR_MOTION || category == DeviceCategory.SENSOR_CONTACT -> TuyaDpsProfile.TUYA_SENSOR_BINARY
            else -> TuyaDpsProfile.TUYA_PLUG_METERING_V1
        }
        return QrParseResult.ValidLanDevice(
            QrProvisioningPayload(
                name = name.trim().ifEmpty { "${category.labelEn} ($cleanIp)" },
                ipAddress = cleanIp,
                port = (port ?: defaultPort).coerceIn(1, 65535),
                deviceId = cleanId,
                localSecret = cleanSecret,
                transportType = transport,
                protocolVersion = versionRaw?.trim()?.takeIf { it.isNotEmpty() } ?: TuyaProtocolVersion.V3_3.wireTag,
                category = category,
                dpsProfile = profile,
            ),
        )
    }
}
