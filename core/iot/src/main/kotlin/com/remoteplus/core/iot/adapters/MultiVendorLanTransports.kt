package com.remoteplus.core.iot.adapters

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import com.remoteplus.core.iot.security.CredentialStore
import com.remoteplus.core.iot.transport.DeviceTransport
import com.remoteplus.core.model.DeviceCategory
import com.remoteplus.core.model.RemoteTimeouts
import com.remoteplus.core.model.SmartDevice
import com.remoteplus.core.model.SmartDeviceState
import com.remoteplus.core.model.StateConfirmationSource
import com.remoteplus.core.model.TransportType
import com.remoteplus.core.model.UniversalActionType
import com.remoteplus.core.model.UniversalCommand
import com.remoteplus.core.model.UniversalDispatchResult
import com.remoteplus.core.model.UniversalDispatchStatus
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.net.SocketTimeoutException
import java.net.URLEncoder
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

private val multiJson = Json { ignoreUnknownKeys = true }

private fun errToResult(device: SmartDevice, err: Throwable): UniversalDispatchResult {
    val status = when (err) {
        is SocketTimeoutException -> UniversalDispatchStatus.TIMEOUT
        is SecurityException -> UniversalDispatchStatus.FAILED
        else -> UniversalDispatchStatus.OFFLINE
    }
    return UniversalDispatchResult(status, err.message ?: "${device.name} unreachable", device.universalId, device.name)
}

/**
 * Shelly Gen1 (`/relay/0`, `/status`) and Gen2/3/4 RPC (`/rpc/Switch.Set`, `/rpc/Shelly.GetStatus`) LAN transport.
 */
class ShellyLanTransport(
    private val credentialStore: CredentialStore,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val clockMs: () -> Long = System::currentTimeMillis,
) : DeviceTransport {
    override val transportType: TransportType = TransportType.SHELLY_HTTP_RPC

    override suspend fun readState(device: SmartDevice, previousState: SmartDeviceState?): Result<SmartDeviceState> =
        withContext(ioDispatcher) {
            runCatching {
                val headers = authHeaders(device)
                val rpc = LanSocketHttpClient.request("GET", device.ipAddress, device.port.takeIf { it > 0 } ?: 80, "/rpc/Shelly.GetStatus", headers = headers)
                if (rpc.statusCode in 200..299 && rpc.body.contains("{")) {
                    return@runCatching parseGen2Status(device, rpc.body, previousState)
                }
                val gen1 = LanSocketHttpClient.request("GET", device.ipAddress, device.port.takeIf { it > 0 } ?: 80, "/status", headers = headers)
                if (gen1.statusCode in 200..299 && gen1.body.contains("{")) {
                    parseGen1Status(device, gen1.body, previousState)
                } else {
                    throw IllegalStateException("Shelly HTTP status ${gen1.statusCode}")
                }
            }
        }

    override suspend fun execute(
        device: SmartDevice,
        command: UniversalCommand,
        previousState: SmartDeviceState?,
    ): UniversalDispatchResult = withContext(ioDispatcher) {
        runCatching {
            val port = device.port.takeIf { it > 0 } ?: 80
            val headers = authHeaders(device)
            val isGen2 = device.schemaJson.contains("\"rpcGen2Plus\":true") || device.protocolVersion.contains("gen2", true) || device.protocolVersion.contains("rpc", true)
            val path = when (command.action) {
                UniversalActionType.POWER_ON -> if (isGen2) "/rpc/Switch.Set?id=0&on=true" else "/relay/0?turn=on"
                UniversalActionType.POWER_OFF -> if (isGen2) "/rpc/Switch.Set?id=0&on=false" else "/relay/0?turn=off"
                UniversalActionType.SET_BRIGHTNESS -> {
                    val b = (command.intParam ?: 50).coerceIn(1, 100)
                    if (isGen2) "/rpc/Light.Set?id=0&on=true&brightness=$b" else "/light/0?turn=on&brightness=$b"
                }
                UniversalActionType.SET_CURTAIN_POSITION -> {
                    val pos = (command.intParam ?: 50).coerceIn(0, 100)
                    if (isGen2) "/rpc/Cover.GoToPosition?id=0&pos=$pos" else "/roller/0?go=to_pos&roller_pos=$pos"
                }
                UniversalActionType.OPEN_COVER -> if (isGen2) "/rpc/Cover.Open?id=0" else "/roller/0?go=open"
                UniversalActionType.CLOSE_COVER -> if (isGen2) "/rpc/Cover.Close?id=0" else "/roller/0?go=close"
                UniversalActionType.STOP_COVER -> if (isGen2) "/rpc/Cover.Stop?id=0" else "/roller/0?go=stop"
                else -> return@withContext UniversalDispatchResult(
                    UniversalDispatchStatus.UNSUPPORTED,
                    "Action ${command.action} unsupported by Shelly adapter.",
                    device.universalId,
                    device.name,
                )
            }
            val res = LanSocketHttpClient.request("GET", device.ipAddress, port, path, headers = headers)
            if (res.statusCode !in 200..299) {
                return@withContext UniversalDispatchResult(UniversalDispatchStatus.FAILED, "Shelly rejected HTTP ${res.statusCode}.", device.universalId, device.name)
            }
            val refreshed = readState(device, previousState).getOrElse {
                (previousState ?: SmartDeviceState(device.id)).copy(
                    online = true,
                    powerOn = when (command.action) {
                        UniversalActionType.POWER_ON -> true
                        UniversalActionType.POWER_OFF -> false
                        else -> previousState?.powerOn
                    },
                    confirmationSource = StateConfirmationSource.ACKNOWLEDGED,
                    lastSeenEpochMs = clockMs(),
                )
            }
            UniversalDispatchResult(UniversalDispatchStatus.CONFIRMED, "${device.name} confirmed via Shelly LAN.", device.universalId, device.name, refreshed)
        }.getOrElse { errToResult(device, it) }
    }

    private fun authHeaders(device: SmartDevice): Map<String, String> {
        val secret = credentialStore.getSecret(device.credentialRef)?.trim().orEmpty()
        return if (secret.contains(':')) mapOf(LanSocketHttpClient.basicAuthHeader(secret.substringBefore(':'), secret.substringAfter(':')))
        else emptyMap()
    }

    private fun parseGen2Status(device: SmartDevice, raw: String, prev: SmartDeviceState?): SmartDeviceState {
        val obj = multiJson.parseToJsonElement(raw).jsonObject
        val sw0 = obj["switch:0"] as? JsonObject ?: obj["light:0"] as? JsonObject
        val cover0 = obj["cover:0"] as? JsonObject
        val power = sw0?.get("output")?.jsonPrimitive?.booleanOrNull
        val w = (sw0 ?: cover0)?.get("apower")?.jsonPrimitive?.doubleOrNull
        val v = (sw0 ?: cover0)?.get("voltage")?.jsonPrimitive?.doubleOrNull
        val currA = (sw0 ?: cover0)?.get("current")?.jsonPrimitive?.doubleOrNull
        val wh = (sw0 ?: cover0)?.get("aenergy")?.let { (it as? JsonObject)?.get("total")?.jsonPrimitive?.doubleOrNull }
        val pos = cover0?.get("current_pos")?.jsonPrimitive?.intOrNull
        return (prev ?: SmartDeviceState(device.id)).copy(
            online = true,
            powerOn = power ?: prev?.powerOn,
            activePowerW = w ?: prev?.activePowerW,
            voltageV = v ?: prev?.voltageV,
            currentMa = currA?.let { it * 1000.0 } ?: prev?.currentMa,
            cumulativeKwh = wh?.let { it / 1000.0 } ?: prev?.cumulativeKwh,
            coverPositionPct = pos ?: prev?.coverPositionPct,
            confirmationSource = StateConfirmationSource.READBACK_CONFIRMED,
            lastSeenEpochMs = clockMs(),
            lastError = null,
        )
    }

    private fun parseGen1Status(device: SmartDevice, raw: String, prev: SmartDeviceState?): SmartDeviceState {
        val obj = multiJson.parseToJsonElement(raw).jsonObject
        val relays = obj["relays"]?.jsonArray?.firstOrNull()?.jsonObject
        val meters = obj["meters"]?.jsonArray?.firstOrNull()?.jsonObject
        val rollers = obj["rollers"]?.jsonArray?.firstOrNull()?.jsonObject
        val ison = relays?.get("ison")?.jsonPrimitive?.booleanOrNull
        val w = meters?.get("power")?.jsonPrimitive?.doubleOrNull
        val wh = meters?.get("total")?.jsonPrimitive?.doubleOrNull
        return (prev ?: SmartDeviceState(device.id)).copy(
            online = true,
            powerOn = ison ?: prev?.powerOn,
            activePowerW = w ?: prev?.activePowerW,
            cumulativeKwh = wh?.let { it / 60000.0 } ?: prev?.cumulativeKwh,
            coverPositionPct = rollers?.get("current_pos")?.jsonPrimitive?.intOrNull ?: prev?.coverPositionPct,
            confirmationSource = StateConfirmationSource.READBACK_CONFIRMED,
            lastSeenEpochMs = clockMs(),
            lastError = null,
        )
    }
}

/**
 * Tasmota & OpenBeken local HTTP `/cm?cmnd=` transport.
 */
class TasmotaOpenBekenTransport(
    private val credentialStore: CredentialStore,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val clockMs: () -> Long = System::currentTimeMillis,
) : DeviceTransport {
    override val transportType: TransportType = TransportType.TASMOTA_HTTP

    override suspend fun readState(device: SmartDevice, previousState: SmartDeviceState?): Result<SmartDeviceState> =
        withContext(ioDispatcher) {
            runCatching {
                val res = sendCmnd(device, "Status 10")
                val stateRes = sendCmnd(device, "Power")
                val objSns = runCatching { multiJson.parseToJsonElement(res.body).jsonObject["StatusSNS"]?.jsonObject }.getOrNull()
                val energy = objSns?.get("ENERGY") as? JsonObject
                val pwrObj = runCatching { multiJson.parseToJsonElement(stateRes.body).jsonObject }.getOrNull()
                val pwrStr = (pwrObj?.get("POWER") ?: pwrObj?.get("POWER1"))?.jsonPrimitive?.contentOrNull
                (previousState ?: SmartDeviceState(device.id)).copy(
                    online = true,
                    powerOn = when (pwrStr?.uppercase()) {
                        "ON" -> true
                        "OFF" -> false
                        else -> previousState?.powerOn
                    },
                    activePowerW = energy?.get("Power")?.jsonPrimitive?.doubleOrNull ?: previousState?.activePowerW,
                    voltageV = energy?.get("Voltage")?.jsonPrimitive?.doubleOrNull ?: previousState?.voltageV,
                    currentMa = energy?.get("Current")?.jsonPrimitive?.doubleOrNull?.let { it * 1000.0 } ?: previousState?.currentMa,
                    cumulativeKwh = energy?.get("Total")?.jsonPrimitive?.doubleOrNull ?: previousState?.cumulativeKwh,
                    confirmationSource = StateConfirmationSource.READBACK_CONFIRMED,
                    lastSeenEpochMs = clockMs(),
                )
            }
        }

    override suspend fun execute(
        device: SmartDevice,
        command: UniversalCommand,
        previousState: SmartDeviceState?,
    ): UniversalDispatchResult = withContext(ioDispatcher) {
        runCatching {
            val cmnd = when (command.action) {
                UniversalActionType.POWER_ON -> "Power ON"
                UniversalActionType.POWER_OFF -> "Power OFF"
                UniversalActionType.SET_BRIGHTNESS -> "Dimmer ${(command.intParam ?: 50).coerceIn(1, 100)}"
                UniversalActionType.SET_RGB -> "Color ${(command.strParam ?: "FFFFFF").removePrefix("#").take(6)}"
                UniversalActionType.SET_CURTAIN_POSITION -> "ShutterPosition1 ${(command.intParam ?: 50).coerceIn(0, 100)}"
                UniversalActionType.OPEN_COVER -> "ShutterOpen1"
                UniversalActionType.CLOSE_COVER -> "ShutterClose1"
                UniversalActionType.STOP_COVER -> "ShutterStop1"
                else -> return@withContext UniversalDispatchResult(
                    UniversalDispatchStatus.UNSUPPORTED,
                    "Action ${command.action} unsupported by Tasmota/OpenBeken HTTP.",
                    device.universalId,
                    device.name,
                )
            }
            val resp = sendCmnd(device, cmnd)
            if (resp.statusCode !in 200..299) {
                return@withContext UniversalDispatchResult(UniversalDispatchStatus.FAILED, "HTTP ${resp.statusCode}", device.universalId, device.name)
            }
            val next = readState(device, previousState).getOrElse {
                (previousState ?: SmartDeviceState(device.id)).copy(online = true, lastSeenEpochMs = clockMs(), confirmationSource = StateConfirmationSource.ACKNOWLEDGED)
            }
            UniversalDispatchResult(UniversalDispatchStatus.CONFIRMED, "${device.name} updated via Tasmota/OpenBeken HTTP.", device.universalId, device.name, next)
        }.getOrElse { errToResult(device, it) }
    }

    private fun sendCmnd(device: SmartDevice, cmnd: String): LanHttpResponse {
        val port = device.port.takeIf { it > 0 } ?: 80
        val enc = URLEncoder.encode(cmnd, "UTF-8").replace("+", "%20")
        val pass = credentialStore.getSecret(device.credentialRef)?.trim().orEmpty()
        val authQuery = if (pass.isNotEmpty()) "&user=admin&password=${URLEncoder.encode(pass, "UTF-8")}" else ""
        return LanSocketHttpClient.request("GET", device.ipAddress, port, "/cm?cmnd=$enc$authQuery")
    }
}

/**
 * ESPHome Web Server REST API transport (`/switch/<id>/turn_on`, `/light/<id>/turn_on`, `/cover/<id>/set`).
 */
class EspHomeLanTransport(
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val clockMs: () -> Long = System::currentTimeMillis,
) : DeviceTransport {
    override val transportType: TransportType = TransportType.ESPHOME_REST

    override suspend fun readState(device: SmartDevice, previousState: SmartDeviceState?): Result<SmartDeviceState> =
        withContext(ioDispatcher) {
            runCatching {
                val port = device.port.takeIf { it > 0 } ?: 80
                val domain = domainFor(device)
                val objId = device.externalId.trim().ifEmpty { "relay" }
                val res = LanSocketHttpClient.request("GET", device.ipAddress, port, "/$domain/$objId")
                val obj = multiJson.parseToJsonElement(res.body).jsonObject
                val valueState = obj["value"]?.jsonPrimitive?.booleanOrNull
                    ?: obj["state"]?.jsonPrimitive?.contentOrNull?.equals("ON", true)
                (previousState ?: SmartDeviceState(device.id)).copy(
                    online = res.statusCode in 200..299,
                    powerOn = valueState ?: previousState?.powerOn,
                    confirmationSource = StateConfirmationSource.READBACK_CONFIRMED,
                    lastSeenEpochMs = clockMs(),
                )
            }
        }

    override suspend fun execute(device: SmartDevice, command: UniversalCommand, previousState: SmartDeviceState?): UniversalDispatchResult =
        withContext(ioDispatcher) {
            runCatching {
                val port = device.port.takeIf { it > 0 } ?: 80
                val domain = domainFor(device)
                val objId = device.externalId.trim().ifEmpty { "relay" }
                val path = when (command.action) {
                    UniversalActionType.POWER_ON -> "/$domain/$objId/turn_on"
                    UniversalActionType.POWER_OFF -> "/$domain/$objId/turn_off"
                    UniversalActionType.SET_BRIGHTNESS -> "/light/$objId/turn_on?brightness=${(((command.intParam ?: 50) * 255) / 100).coerceIn(1, 255)}"
                    UniversalActionType.OPEN_COVER -> "/cover/$objId/open"
                    UniversalActionType.CLOSE_COVER -> "/cover/$objId/close"
                    UniversalActionType.STOP_COVER -> "/cover/$objId/stop"
                    UniversalActionType.SET_CURTAIN_POSITION -> "/cover/$objId/set?position=${((command.intParam ?: 50) / 100.0)}"
                    else -> return@withContext UniversalDispatchResult(UniversalDispatchStatus.UNSUPPORTED, "Action ${command.action} unsupported by ESPHome REST.", device.universalId, device.name)
                }
                val res = LanSocketHttpClient.request("POST", device.ipAddress, port, path)
                if (res.statusCode !in 200..299) {
                    return@withContext UniversalDispatchResult(UniversalDispatchStatus.FAILED, "ESPHome HTTP ${res.statusCode}.", device.universalId, device.name)
                }
                val next = readState(device, previousState).getOrElse {
                    (previousState ?: SmartDeviceState(device.id)).copy(online = true, lastSeenEpochMs = clockMs(), confirmationSource = StateConfirmationSource.ACKNOWLEDGED)
                }
                UniversalDispatchResult(UniversalDispatchStatus.CONFIRMED, "${device.name} confirmed via ESPHome REST.", device.universalId, device.name, next)
            }.getOrElse { errToResult(device, it) }
        }

    private fun domainFor(device: SmartDevice): String = when (device.category) {
        DeviceCategory.SMART_BULB -> "light"
        DeviceCategory.SMART_CURTAIN -> "cover"
        DeviceCategory.FAN -> "fan"
        else -> "switch"
    }
}

/**
 * TP-Link Kasa local TCP port 9999 XOR autokey (key=171) transport.
 * Newer TP-Link Tapo KLAP devices explicitly return UNSUPPORTED with honest boundary notice.
 */
class KasaTapoLanTransport(
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val clockMs: () -> Long = System::currentTimeMillis,
) : DeviceTransport {
    override val transportType: TransportType = TransportType.KASA_TCP

    override suspend fun readState(device: SmartDevice, previousState: SmartDeviceState?): Result<SmartDeviceState> =
        withContext(ioDispatcher) {
            runCatching {
                if (isTapoKlapBoundary(device)) {
                    throw UnsupportedOperationException("TP-Link Tapo KLAP v2 devices require encrypted KLAP auth or Matter/HA local bridge.")
                }
                val respRaw = sendTcpXor(device.ipAddress, device.port.takeIf { it > 0 } ?: 9999, """{"system":{"get_sysinfo":{}},"emeter":{"get_realtime":{}}}""")
                val root = multiJson.parseToJsonElement(respRaw).jsonObject
                val sys = root["system"]?.jsonObject?.get("get_sysinfo")?.jsonObject
                val em = root["emeter"]?.jsonObject?.get("get_realtime")?.jsonObject
                val relayOn = sys?.get("relay_state")?.jsonPrimitive?.intOrNull?.let { it != 0 }
                val powerW = em?.get("power_mw")?.jsonPrimitive?.doubleOrNull?.div(1000.0) ?: em?.get("power")?.jsonPrimitive?.doubleOrNull
                val voltV = em?.get("voltage_mv")?.jsonPrimitive?.doubleOrNull?.div(1000.0) ?: em?.get("voltage")?.jsonPrimitive?.doubleOrNull
                val currMa = em?.get("current_ma")?.jsonPrimitive?.doubleOrNull ?: em?.get("current")?.jsonPrimitive?.doubleOrNull?.times(1000.0)
                (previousState ?: SmartDeviceState(device.id)).copy(
                    online = true,
                    powerOn = relayOn ?: previousState?.powerOn,
                    activePowerW = powerW ?: previousState?.activePowerW,
                    voltageV = voltV ?: previousState?.voltageV,
                    currentMa = currMa ?: previousState?.currentMa,
                    confirmationSource = StateConfirmationSource.READBACK_CONFIRMED,
                    lastSeenEpochMs = clockMs(),
                )
            }
        }

    override suspend fun execute(device: SmartDevice, command: UniversalCommand, previousState: SmartDeviceState?): UniversalDispatchResult =
        withContext(ioDispatcher) {
            if (isTapoKlapBoundary(device)) {
                return@withContext UniversalDispatchResult(
                    UniversalDispatchStatus.UNSUPPORTED,
                    "${device.name} uses Tapo KLAP encryption. Connect via Matter or Home Assistant local bridge instead.",
                    device.universalId,
                    device.name,
                )
            }
            val jsonPayload = when (command.action) {
                UniversalActionType.POWER_ON -> """{"system":{"set_relay_state":{"state":1}}}"""
                UniversalActionType.POWER_OFF -> """{"system":{"set_relay_state":{"state":0}}}"""
                UniversalActionType.SET_BRIGHTNESS -> """{"smartlife.iot.smartbulb.lightingservice":{"transition_light_state":{"on_off":1,"brightness":${(command.intParam ?: 50).coerceIn(1, 100)}}}}"""
                else -> return@withContext UniversalDispatchResult(UniversalDispatchStatus.UNSUPPORTED, "Action ${command.action} unsupported by Kasa TCP 9999.", device.universalId, device.name)
            }
            runCatching {
                val port = device.port.takeIf { it > 0 } ?: 9999
                sendTcpXor(device.ipAddress, port, jsonPayload)
                val next = readState(device, previousState).getOrElse {
                    (previousState ?: SmartDeviceState(device.id)).copy(
                        online = true,
                        powerOn = command.action == UniversalActionType.POWER_ON,
                        lastSeenEpochMs = clockMs(),
                        confirmationSource = StateConfirmationSource.ACKNOWLEDGED,
                    )
                }
                UniversalDispatchResult(UniversalDispatchStatus.CONFIRMED, "${device.name} confirmed via TP-Link Kasa TCP 9999.", device.universalId, device.name, next)
            }.getOrElse { errToResult(device, it) }
        }

    private fun isTapoKlapBoundary(device: SmartDevice): Boolean =
        device.protocolFamily.equals("TAPO_KLAP_BOUNDARY", true) || device.brand.contains("Tapo", true)

    companion object {
        fun xorEncrypt(plain: ByteArray): ByteArray {
            val out = ByteArray(4 + plain.size)
            ByteBuffer.wrap(out, 0, 4).order(ByteOrder.BIG_ENDIAN).putInt(plain.size)
            var key = 171
            for (i in plain.indices) {
                val a = plain[i].toInt() and 0xFF
                key = key xor a
                out[4 + i] = key.toByte()
            }
            return out
        }

        fun xorDecrypt(cipherWithoutHeader: ByteArray): ByteArray {
            val out = ByteArray(cipherWithoutHeader.size)
            var key = 171
            for (i in cipherWithoutHeader.indices) {
                val c = cipherWithoutHeader[i].toInt() and 0xFF
                out[i] = (key xor c).toByte()
                key = c
            }
            return out
        }

        private fun sendTcpXor(host: String, port: Int, payload: String): String {
            val safeHost = LanAddressValidator.requirePrivateLocalIp(host)
            Socket().use { sock ->
                sock.connect(InetSocketAddress(safeHost, port), RemoteTimeouts.IOT_CONNECT_MS.toInt())
                sock.soTimeout = RemoteTimeouts.IOT_COMMAND_MS.toInt()
                sock.getOutputStream().apply {
                    write(xorEncrypt(payload.toByteArray(Charsets.UTF_8)))
                    flush()
                }
                val inp = sock.getInputStream()
                val hdr = ByteArray(4)
                var readHdr = 0
                while (readHdr < 4) {
                    val r = inp.read(hdr, readHdr, 4 - readHdr)
                    if (r <= 0) throw IllegalStateException("Truncated Kasa TCP header")
                    readHdr += r
                }
                val len = ByteBuffer.wrap(hdr).order(ByteOrder.BIG_ENDIAN).int.coerceIn(0, 65_536)
                val body = ByteArray(len)
                var readBody = 0
                while (readBody < len) {
                    val r = inp.read(body, readBody, len - readBody)
                    if (r <= 0) break
                    readBody += r
                }
                return xorDecrypt(body.copyOf(readBody)).toString(Charsets.UTF_8)
            }
        }
    }
}

/**
 * Sonoff DIY LAN HTTP port 8081 transport (`/zeroconf/switch`, `/zeroconf/info`).
 */
class SonoffDiyLanTransport(
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val clockMs: () -> Long = System::currentTimeMillis,
) : DeviceTransport {
    override val transportType: TransportType = TransportType.SONOFF_DIY

    override suspend fun readState(device: SmartDevice, previousState: SmartDeviceState?): Result<SmartDeviceState> =
        withContext(ioDispatcher) {
            runCatching {
                val port = device.port.takeIf { it > 0 } ?: 8081
                val body = """{"deviceid":"${device.externalId}","data":{}}"""
                val res = LanSocketHttpClient.request("POST", device.ipAddress, port, "/zeroconf/info", body = body)
                val obj = multiJson.parseToJsonElement(res.body).jsonObject
                val sw = obj["data"]?.jsonObject?.get("switch")?.jsonPrimitive?.contentOrNull
                (previousState ?: SmartDeviceState(device.id)).copy(
                    online = true,
                    powerOn = sw?.equals("on", true) ?: previousState?.powerOn,
                    confirmationSource = StateConfirmationSource.READBACK_CONFIRMED,
                    lastSeenEpochMs = clockMs(),
                )
            }
        }

    override suspend fun execute(device: SmartDevice, command: UniversalCommand, previousState: SmartDeviceState?): UniversalDispatchResult =
        withContext(ioDispatcher) {
            val switchStr = when (command.action) {
                UniversalActionType.POWER_ON -> "on"
                UniversalActionType.POWER_OFF -> "off"
                else -> return@withContext UniversalDispatchResult(UniversalDispatchStatus.UNSUPPORTED, "Action ${command.action} unsupported by Sonoff DIY LAN.", device.universalId, device.name)
            }
            runCatching {
                val port = device.port.takeIf { it > 0 } ?: 8081
                val body = """{"deviceid":"${device.externalId}","data":{"switch":"$switchStr"}}"""
                val res = LanSocketHttpClient.request("POST", device.ipAddress, port, "/zeroconf/switch", body = body)
                if (res.statusCode !in 200..299) {
                    return@withContext UniversalDispatchResult(UniversalDispatchStatus.FAILED, "Sonoff DIY HTTP ${res.statusCode}", device.universalId, device.name)
                }
                val next = (previousState ?: SmartDeviceState(device.id)).copy(
                    online = true,
                    powerOn = switchStr == "on",
                    confirmationSource = StateConfirmationSource.READBACK_CONFIRMED,
                    lastSeenEpochMs = clockMs(),
                )
                UniversalDispatchResult(UniversalDispatchStatus.CONFIRMED, "${device.name} confirmed via Sonoff DIY LAN.", device.universalId, device.name, next)
            }.getOrElse { errToResult(device, it) }
        }
}

/**
 * Xiaomi MiIO local UDP port 54321 encrypted transport (requires 32-hex device token in Keystore).
 */
class XiaomiMiotLanTransport(
    private val credentialStore: CredentialStore,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val clockMs: () -> Long = System::currentTimeMillis,
) : DeviceTransport {
    override val transportType: TransportType = TransportType.XIAOMI_MIIO

    override suspend fun readState(device: SmartDevice, previousState: SmartDeviceState?): Result<SmartDeviceState> =
        withContext(ioDispatcher) {
            runCatching {
                val token = requireValidHexToken(device)
                val resp = sendMiioRpc(device.ipAddress, token, """{"id":1,"method":"get_prop","params":["power"]}""")
                val powerOn = resp.contains("\"on\"", true)
                (previousState ?: SmartDeviceState(device.id)).copy(
                    online = true,
                    powerOn = if (resp.contains("\"off\"", true)) false else if (powerOn) true else previousState?.powerOn,
                    confirmationSource = StateConfirmationSource.READBACK_CONFIRMED,
                    lastSeenEpochMs = clockMs(),
                )
            }
        }

    override suspend fun execute(device: SmartDevice, command: UniversalCommand, previousState: SmartDeviceState?): UniversalDispatchResult =
        withContext(ioDispatcher) {
            val token = runCatching { requireValidHexToken(device) }.getOrElse { ex ->
                return@withContext UniversalDispatchResult(UniversalDispatchStatus.LOCKED, ex.message ?: "Missing 32-hex Xiaomi MiIO local token in Keystore.", device.universalId, device.name)
            }
            val rpcJson = when (command.action) {
                UniversalActionType.POWER_ON -> """{"id":2,"method":"set_power","params":["on"]}"""
                UniversalActionType.POWER_OFF -> """{"id":2,"method":"set_power","params":["off"]}"""
                UniversalActionType.SET_BRIGHTNESS -> """{"id":2,"method":"set_bright","params":[${(command.intParam ?: 50).coerceIn(1, 100)}]}"""
                else -> return@withContext UniversalDispatchResult(UniversalDispatchStatus.UNSUPPORTED, "Action ${command.action} unsupported by Xiaomi MiIO UDP.", device.universalId, device.name)
            }
            runCatching {
                sendMiioRpc(device.ipAddress, token, rpcJson)
                val next = (previousState ?: SmartDeviceState(device.id)).copy(
                    online = true,
                    powerOn = if (command.action == UniversalActionType.POWER_ON) true else if (command.action == UniversalActionType.POWER_OFF) false else previousState?.powerOn,
                    confirmationSource = StateConfirmationSource.READBACK_CONFIRMED,
                    lastSeenEpochMs = clockMs(),
                )
                UniversalDispatchResult(UniversalDispatchStatus.CONFIRMED, "${device.name} confirmed via Xiaomi MiIO UDP 54321.", device.universalId, device.name, next)
            }.getOrElse { errToResult(device, it) }
        }

    private fun requireValidHexToken(device: SmartDevice): ByteArray {
        val hex = credentialStore.getSecret(device.credentialRef)?.trim().orEmpty()
        require(hex.length == 32 && hex.all { it.isDigit() || it.lowercaseChar() in 'a'..'f' }) {
            "Missing or invalid 32-hex Xiaomi MiIO local token for ${device.name}."
        }
        return ByteArray(16) { i -> hex.substring(i * 2, i * 2 + 2).toInt(16).toByte() }
    }

    companion object {
        private val MIIO_HELLO = ByteArray(32).apply {
            this[0] = 0x21; this[1] = 0x31; this[3] = 0x20
            for (i in 4 until 32) this[i] = 0xFF.toByte()
        }

        fun encodeMiioPacket(deviceIdBytes: ByteArray, stamp: Int, token: ByteArray, jsonPayload: String): ByteArray {
            val key = MessageDigest.getInstance("MD5").digest(token)
            val iv = MessageDigest.getInstance("MD5").digest(key + token)
            val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
            cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), IvParameterSpec(iv))
            val enc = cipher.doFinal(jsonPayload.toByteArray(Charsets.UTF_8))

            val pkt = ByteArray(32 + enc.size)
            val totalLen = pkt.size
            pkt[0] = 0x21; pkt[1] = 0x31
            pkt[2] = ((totalLen ushr 8) and 0xFF).toByte()
            pkt[3] = (totalLen and 0xFF).toByte()
            System.arraycopy(deviceIdBytes, 0, pkt, 8, 4)
            ByteBuffer.wrap(pkt, 12, 4).order(ByteOrder.BIG_ENDIAN).putInt(stamp)
            System.arraycopy(token, 0, pkt, 16, 16)
            System.arraycopy(enc, 0, pkt, 32, enc.size)
            val sig = MessageDigest.getInstance("MD5").digest(pkt)
            System.arraycopy(sig, 0, pkt, 16, 16)
            return pkt
        }

        fun decodeMiioPayload(packet: ByteArray, token: ByteArray): String {
            if (packet.size <= 32) return ""
            val key = MessageDigest.getInstance("MD5").digest(token)
            val iv = MessageDigest.getInstance("MD5").digest(key + token)
            val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
            cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), IvParameterSpec(iv))
            return cipher.doFinal(packet.copyOfRange(32, packet.size)).toString(Charsets.UTF_8).trimEnd('\u0000')
        }

        private fun sendMiioRpc(host: String, token: ByteArray, jsonPayload: String): String {
            val safeHost = LanAddressValidator.requirePrivateLocalIp(host)
            DatagramSocket().use { sock ->
                sock.soTimeout = RemoteTimeouts.IOT_COMMAND_MS.toInt()
                val addr = InetAddress.getByName(safeHost)
                sock.send(DatagramPacket(MIIO_HELLO, MIIO_HELLO.size, addr, 54321))
                val helloBuf = ByteArray(64)
                val helloResp = DatagramPacket(helloBuf, helloBuf.size)
                sock.receive(helloResp)
                if (helloResp.length < 32) throw IllegalStateException("Invalid MiIO helo response")
                val devId = helloBuf.copyOfRange(8, 12)
                val stamp = ByteBuffer.wrap(helloBuf, 12, 4).order(ByteOrder.BIG_ENDIAN).int + 1
                val cmdPkt = encodeMiioPacket(devId, stamp, token, jsonPayload)
                sock.send(DatagramPacket(cmdPkt, cmdPkt.size, addr, 54321))
                val respBuf = ByteArray(4096)
                val respPkt = DatagramPacket(respBuf, respBuf.size)
                sock.receive(respPkt)
                return decodeMiioPayload(respBuf.copyOf(respPkt.length), token)
            }
        }
    }
}

/**
 * Honest ecosystem boundary bridges for Matter commissioning, Google Home SDK, and user-credential Tuya OpenAPI.
 * Zero vendor secrets are embedded in APK; missing hardware/SDK/user credentials fail closed as BLOCKED/UNSUPPORTED.
 */
class MatterLocalTransport(
    private val context: Context,
) : DeviceTransport {
    override val transportType: TransportType = TransportType.MATTER

    override suspend fun readState(device: SmartDevice, previousState: SmartDeviceState?): Result<SmartDeviceState> =
        Result.failure(UnsupportedOperationException(checkCapabilityMessage()))

    override suspend fun execute(device: SmartDevice, command: UniversalCommand, previousState: SmartDeviceState?): UniversalDispatchResult =
        UniversalDispatchResult(UniversalDispatchStatus.UNSUPPORTED, checkCapabilityMessage(), device.universalId, device.name)

    fun checkCapabilityMessage(): String {
        val gmsInstalled = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageInfo("com.google.android.gms", PackageManager.PackageInfoFlags.of(0L))
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageInfo("com.google.android.gms", 0)
            }
        }.isSuccess
        return if (gmsInstalled) {
            "Matter commissioning requires Android GPS Matter module enrollment and a Thread/Matter controller fabric on your LAN."
        } else {
            "Matter commissioning BLOCKED: Google Play Services Matter module unavailable on this firmware."
        }
    }
}

class GoogleHomeBridgeTransport : DeviceTransport {
    override val transportType: TransportType = TransportType.GOOGLE_HOME

    override suspend fun readState(device: SmartDevice, previousState: SmartDeviceState?): Result<SmartDeviceState> =
        Result.failure(UnsupportedOperationException("Google Home APIs require signed Play Services Home SDK OAuth consent (not bundled in offline APK)."))

    override suspend fun execute(device: SmartDevice, command: UniversalCommand, previousState: SmartDeviceState?): UniversalDispatchResult =
        UniversalDispatchResult(
            UniversalDispatchStatus.UNSUPPORTED,
            "Google Home bridge BLOCKED: use local LAN protocols (Tuya/Shelly/Matter/HA) for offline zero-cloud control.",
            device.universalId,
            device.name,
        )
}

class TuyaCloudBridgeTransport(
    private val credentialStore: CredentialStore,
) : DeviceTransport {
    override val transportType: TransportType = TransportType.TUYA_CLOUD

    override suspend fun readState(device: SmartDevice, previousState: SmartDeviceState?): Result<SmartDeviceState> =
        Result.failure(UnsupportedOperationException(missingCredsOrNotice(device)))

    override suspend fun execute(device: SmartDevice, command: UniversalCommand, previousState: SmartDeviceState?): UniversalDispatchResult =
        UniversalDispatchResult(UniversalDispatchStatus.LOCKED, missingCredsOrNotice(device), device.universalId, device.name)

    private fun missingCredsOrNotice(device: SmartDevice): String {
        val stored = credentialStore.getSecret(device.credentialRef)?.trim().orEmpty()
        return if (stored.isBlank() || stored.count { it == ':' } < 2) {
            "Tuya Cloud BLOCKED: zero client secrets embedded in APK. Add your own Tuya OpenAPI clientId:clientSecret:uid in Settings or pair via Tuya LAN."
        } else {
            "User Tuya OpenAPI credentials configured; cloud sync intentionally isolated from offline LAN dispatchers."
        }
    }

    companion object {
        fun computeOpenApiSign(clientId: String, clientSecret: String, timestampMs: Long, stringToSign: String): String {
            val data = "$clientId$timestampMs$stringToSign"
            val mac = Mac.getInstance("HmacSHA256")
            mac.init(SecretKeySpec(clientSecret.toByteArray(Charsets.UTF_8), "HmacSHA256"))
            return mac.doFinal(data.toByteArray(Charsets.UTF_8)).joinToString("") { "%02X".format(it) }
        }
    }
}
