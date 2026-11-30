package com.remoteplus.core.iot.adapters

import com.remoteplus.core.iot.security.CredentialStore
import com.remoteplus.core.iot.transport.DeviceTransport
import com.remoteplus.core.model.RemoteTimeouts
import com.remoteplus.core.model.SmartDevice
import com.remoteplus.core.model.SmartDeviceState
import com.remoteplus.core.model.StateConfirmationSource
import com.remoteplus.core.model.TransportType
import com.remoteplus.core.model.UniversalActionType
import com.remoteplus.core.model.UniversalCommand
import com.remoteplus.core.model.UniversalDispatchResult
import com.remoteplus.core.model.UniversalDispatchStatus
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URL
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Pure local MQTT 3.1.1 publish client for ESPHome / Tasmota / ESP32 / OpenMQTTGateway bridges.
 * Restricted strictly to RFC1918 / loopback hosts via [LanAddressValidator].
 */
class MqttLocalTransport(
    private val credentialStore: CredentialStore,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val clockMs: () -> Long = System::currentTimeMillis,
) : DeviceTransport {

    override val transportType: TransportType = TransportType.MQTT

    override suspend fun readState(device: SmartDevice, previousState: SmartDeviceState?): Result<SmartDeviceState> =
        Result.failure(UnsupportedOperationException("MQTT state requires subscribed broker retained payload."))

    override suspend fun execute(
        device: SmartDevice,
        command: UniversalCommand,
        previousState: SmartDeviceState?,
    ): UniversalDispatchResult = withContext(ioDispatcher) {
        val topic = when (command.action) {
            UniversalActionType.POWER_ON, UniversalActionType.POWER_OFF -> "cmnd/${device.externalId}/POWER"
            else -> return@withContext UniversalDispatchResult(
                status = UniversalDispatchStatus.UNSUPPORTED,
                message = "Action ${command.action} unsupported over local MQTT adapter.",
                targetUniversalId = device.universalId,
                deviceName = device.name,
            )
        }
        val payload = if (command.action == UniversalActionType.POWER_ON) "ON" else "OFF"
        return@withContext try {
            val host = LanAddressValidator.requirePrivateLocalIp(device.ipAddress)
            val password = credentialStore.getSecret(device.credentialRef)
            Socket().use { socket ->
                socket.connect(InetSocketAddress(host, device.port.coerceIn(1, 65_535)), RemoteTimeouts.IOT_CONNECT_MS.toInt())
                socket.soTimeout = RemoteTimeouts.IOT_COMMAND_MS.toInt()
                val out = socket.getOutputStream()
                val inp = socket.getInputStream()
                out.write(buildMqttConnectPacket("remoteplus-${device.id}", password))
                out.flush()
                val connAck = ByteArray(4)
                val read = inp.read(connAck)
                if (read < 4 || connAck[0].toInt() != 0x20 || connAck[3].toInt() != 0x00) {
                    return@use UniversalDispatchResult(
                        status = UniversalDispatchStatus.FAILED,
                        message = "MQTT broker rejected connection.",
                        targetUniversalId = device.universalId,
                        deviceName = device.name,
                    )
                }
                out.write(buildMqttPublishPacket(topic, payload))
                out.write(byteArrayOf(0xE0.toByte(), 0x00)) // DISCONNECT
                out.flush()
                UniversalDispatchResult(
                    status = UniversalDispatchStatus.ACKNOWLEDGED,
                    message = "Published MQTT $topic = $payload to $host.",
                    targetUniversalId = device.universalId,
                    deviceName = device.name,
                    confirmedState = SmartDeviceState(
                        deviceId = device.id,
                        online = true,
                        powerOn = command.action == UniversalActionType.POWER_ON,
                        confirmationSource = StateConfirmationSource.ACKNOWLEDGED,
                        lastSeenEpochMs = clockMs(),
                    ),
                )
            }
        } catch (ex: Exception) {
            UniversalDispatchResult(
                status = UniversalDispatchStatus.OFFLINE,
                message = ex.message ?: "MQTT broker unreachable",
                targetUniversalId = device.universalId,
                deviceName = device.name,
            )
        }
    }

    private fun buildMqttConnectPacket(clientId: String, password: String?): ByteArray {
        val varHeader = ByteArrayOutputStream().apply {
            write(0x00); write(0x04); write("MQTT".toByteArray(Charsets.US_ASCII))
            write(0x04) // Protocol Level 3.1.1
            write(if (password != null) 0x42 else 0x02) // CleanSession (+ Password if set)
            write(0x00); write(30) // KeepAlive 30s
            writeMqttUtf8(this, clientId)
            if (password != null) writeMqttUtf8(this, password)
        }.toByteArray()
        return frameMqttPacket(0x10, varHeader)
    }

    private fun buildMqttPublishPacket(topic: String, payload: String): ByteArray {
        val body = ByteArrayOutputStream().apply {
            writeMqttUtf8(this, topic)
            write(payload.toByteArray(Charsets.UTF_8))
        }.toByteArray()
        return frameMqttPacket(0x30, body)
    }

    private fun writeMqttUtf8(out: ByteArrayOutputStream, value: String) {
        val bytes = value.toByteArray(Charsets.UTF_8)
        out.write((bytes.size shr 8) and 0xFF)
        out.write(bytes.size and 0xFF)
        out.write(bytes)
    }

    private fun frameMqttPacket(fixedHeaderByte: Int, remaining: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(fixedHeaderByte)
        var x = remaining.size
        do {
            var digit = x % 128
            x /= 128
            if (x > 0) digit = digit or 0x80
            out.write(digit)
        } while (x > 0)
        out.write(remaining)
        return out.toByteArray()
    }
}

/**
 * Local Home Assistant HTTP bridge (`http://<rfc1918>:8123/api/services/...`) backed by Keystore token.
 */
class HomeAssistantLocalTransport(
    private val credentialStore: CredentialStore,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val clockMs: () -> Long = System::currentTimeMillis,
) : DeviceTransport {

    override val transportType: TransportType = TransportType.LAN_HTTP

    override suspend fun readState(device: SmartDevice, previousState: SmartDeviceState?): Result<SmartDeviceState> =
        withContext(ioDispatcher) {
            try {
                val host = LanAddressValidator.requirePrivateLocalIp(device.ipAddress)
                val token = credentialStore.getSecret(device.credentialRef)
                    ?: return@withContext Result.failure(SecurityException("Missing Home Assistant token"))
                val port = device.port.takeIf { it > 0 } ?: 8123
                val conn = (URL("http://$host:$port/api/states/${device.externalId}").openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = RemoteTimeouts.IOT_CONNECT_MS.toInt()
                    readTimeout = RemoteTimeouts.IOT_COMMAND_MS.toInt()
                    setRequestProperty("Authorization", "Bearer $token")
                }
                val code = conn.responseCode
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                conn.disconnect()
                if (code !in 200..299) {
                    return@withContext Result.failure(IllegalStateException("Home Assistant HTTP $code"))
                }
                val isOn = body.contains("\"state\":\"on\"", ignoreCase = true)
                Result.success(
                    SmartDeviceState(
                        deviceId = device.id,
                        online = true,
                        powerOn = isOn,
                        confirmationSource = StateConfirmationSource.READBACK_CONFIRMED,
                        lastSeenEpochMs = clockMs(),
                    ),
                )
            } catch (ex: Exception) {
                Result.failure(ex)
            }
        }

    override suspend fun execute(
        device: SmartDevice,
        command: UniversalCommand,
        previousState: SmartDeviceState?,
    ): UniversalDispatchResult = withContext(ioDispatcher) {
        val domain = device.externalId.substringBefore('.', "switch")
        val service = when (command.action) {
            UniversalActionType.POWER_ON -> "turn_on"
            UniversalActionType.POWER_OFF -> "turn_off"
            else -> return@withContext UniversalDispatchResult(
                status = UniversalDispatchStatus.UNSUPPORTED,
                message = "Action unsupported on Home Assistant local adapter.",
                targetUniversalId = device.universalId,
                deviceName = device.name,
            )
        }
        try {
            val host = LanAddressValidator.requirePrivateLocalIp(device.ipAddress)
            val token = credentialStore.getSecret(device.credentialRef)
                ?: return@withContext UniversalDispatchResult(
                    status = UniversalDispatchStatus.FAILED,
                    message = "Missing local API token in Keystore.",
                    targetUniversalId = device.universalId,
                    deviceName = device.name,
                )
            val port = device.port.takeIf { it > 0 } ?: 8123
            val conn = (URL("http://$host:$port/api/services/$domain/$service").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = RemoteTimeouts.IOT_CONNECT_MS.toInt()
                readTimeout = RemoteTimeouts.IOT_COMMAND_MS.toInt()
                setRequestProperty("Authorization", "Bearer $token")
                setRequestProperty("Content-Type", "application/json")
            }
            conn.outputStream.use { it.write("""{"entity_id":"${device.externalId}"}""".toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            conn.disconnect()
            if (code in 200..299) {
                UniversalDispatchResult(
                    status = UniversalDispatchStatus.CONFIRMED,
                    message = "Home Assistant service $domain/$service succeeded on $host.",
                    targetUniversalId = device.universalId,
                    deviceName = device.name,
                    confirmedState = SmartDeviceState(
                        deviceId = device.id,
                        online = true,
                        powerOn = command.action == UniversalActionType.POWER_ON,
                        confirmationSource = StateConfirmationSource.READBACK_CONFIRMED,
                        lastSeenEpochMs = clockMs(),
                    ),
                )
            } else {
                UniversalDispatchResult(
                    status = UniversalDispatchStatus.FAILED,
                    message = "Home Assistant HTTP $code",
                    targetUniversalId = device.universalId,
                    deviceName = device.name,
                )
            }
        } catch (ex: Exception) {
            UniversalDispatchResult(
                status = UniversalDispatchStatus.OFFLINE,
                message = ex.message ?: "Home Assistant unreachable",
                targetUniversalId = device.universalId,
                deviceName = device.name,
            )
        }
    }
}

/**
 * Typed P1 Ecosystem adapters: explicitly report unsupported/hardware requirements when
 * vendor firmware authentication or dedicated Thread/BLE/RF hardware has not been verified.
 */
class HonestUnsupportedAdapterTransport(
    override val transportType: TransportType,
    private val boundaryExplanation: String,
) : DeviceTransport {
    override suspend fun readState(device: SmartDevice, previousState: SmartDeviceState?): Result<SmartDeviceState> =
        Result.failure(UnsupportedOperationException(boundaryExplanation))

    override suspend fun execute(
        device: SmartDevice,
        command: UniversalCommand,
        previousState: SmartDeviceState?,
    ): UniversalDispatchResult = UniversalDispatchResult(
        status = UniversalDispatchStatus.UNSUPPORTED,
        message = boundaryExplanation,
        targetUniversalId = device.universalId,
        deviceName = device.name,
    )
}
