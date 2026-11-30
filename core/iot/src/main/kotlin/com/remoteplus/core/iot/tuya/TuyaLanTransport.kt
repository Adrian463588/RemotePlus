package com.remoteplus.core.iot.tuya

import com.remoteplus.core.iot.adapters.LanAddressValidator
import com.remoteplus.core.iot.security.CredentialStore
import com.remoteplus.core.iot.transport.DeviceTransport
import com.remoteplus.core.model.RemoteTimeouts
import com.remoteplus.core.model.SmartDevice
import com.remoteplus.core.model.SmartDeviceState
import com.remoteplus.core.model.StateConfirmationSource
import com.remoteplus.core.model.TransportType
import com.remoteplus.core.model.TuyaProtocolVersion
import com.remoteplus.core.model.UniversalActionType
import com.remoteplus.core.model.UniversalCommand
import com.remoteplus.core.model.UniversalDispatchResult
import com.remoteplus.core.model.UniversalDispatchStatus
import java.io.InputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.net.SocketTimeoutException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.SecureRandom
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

class TuyaLanTransport(
    private val credentialStore: CredentialStore,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val clockMs: () -> Long = System::currentTimeMillis,
) : DeviceTransport {

    override val transportType: TransportType = TransportType.TUYA_LAN
    private val sequenceGen = AtomicInteger(1)

    override suspend fun readState(device: SmartDevice, previousState: SmartDeviceState?): Result<SmartDeviceState> =
        withContext(ioDispatcher) {
            executeSession(device) { socket, version, sessionKey ->
                val out = socket.getOutputStream()
                val inp = socket.getInputStream()
                val reqJson = buildJsonObject {
                    put("gwId", device.externalId)
                    put("devId", device.externalId)
                    put("uid", device.externalId)
                    put("t", (clockMs() / 1000L).toString())
                }.toString()
                val cmd = if (version == TuyaProtocolVersion.V3_4 || version == TuyaProtocolVersion.V3_5) {
                    TuyaCommands.DP_QUERY_NEW
                } else {
                    TuyaCommands.DP_QUERY
                }
                val pkt = TuyaPacketCodec.encodePacket(
                    version = version,
                    sequence = sequenceGen.getAndIncrement(),
                    command = cmd,
                    payloadBytes = reqJson.toByteArray(Charsets.UTF_8),
                    sessionOrLocalKey = sessionKey,
                    includeVersionHeader = false,
                )
                out.write(pkt)
                out.flush()
                val rawResp = readExactPacket(inp)
                    ?: throw IllegalStateException("Empty DP_QUERY response")
                val decoded = TuyaPacketCodec.decodePacket(version, rawResp, sessionKey).getOrThrow()
                TuyaDynamicDpsCodec.decodeStateFromJson(
                    device = device,
                    rawJson = decoded.payloadJson,
                    previousState = previousState,
                    nowEpochMs = clockMs(),
                    confirmation = StateConfirmationSource.READBACK_CONFIRMED,
                ) ?: throw IllegalStateException("Malformed DPS readback payload")
            }
        }

    override suspend fun execute(
        device: SmartDevice,
        command: UniversalCommand,
        previousState: SmartDeviceState?,
    ): UniversalDispatchResult = withContext(ioDispatcher) {
        val dpsObj = TuyaDynamicDpsCodec.encodeCommandDps(device, command)
            ?: return@withContext UniversalDispatchResult(
                status = UniversalDispatchStatus.UNSUPPORTED,
                message = "Action ${command.action} unsupported by ${device.dpsProfile.label}.",
                targetUniversalId = device.universalId,
                deviceName = device.name,
            )

        val result = executeSession(device) { socket, version, sessionKey ->
            val out = socket.getOutputStream()
            val inp = socket.getInputStream()
            val nowSec = (clockMs() / 1000L).toString()
            val payload = if (version == TuyaProtocolVersion.V3_4 || version == TuyaProtocolVersion.V3_5) {
                buildJsonObject {
                    put("protocol", 5)
                    put("t", nowSec.toLong())
                    put("data", buildJsonObject { put("dps", dpsObj) })
                }.toString()
            } else {
                buildJsonObject {
                    put("devId", device.externalId)
                    put("uid", device.externalId)
                    put("t", nowSec)
                    put("dps", dpsObj)
                }.toString()
            }
            val cmdId = if (version == TuyaProtocolVersion.V3_4 || version == TuyaProtocolVersion.V3_5) {
                TuyaCommands.CONTROL_NEW
            } else {
                TuyaCommands.CONTROL
            }
            val pkt = TuyaPacketCodec.encodePacket(
                version = version,
                sequence = sequenceGen.getAndIncrement(),
                command = cmdId,
                payloadBytes = payload.toByteArray(Charsets.UTF_8),
                sessionOrLocalKey = sessionKey,
                includeVersionHeader = true,
            )
            out.write(pkt)
            out.flush()

            // Device may send empty ack first, then STATUS or DP_QUERY readback.
            val resp1 = readExactPacket(inp)
                ?: return@executeSession UniversalDispatchResult(
                    status = UniversalDispatchStatus.UNKNOWN_OUTCOME,
                    message = "No acknowledgement received from ${device.name}; state unknown.",
                    targetUniversalId = device.universalId,
                    deviceName = device.name,
                )
            val dec1 = TuyaPacketCodec.decodePacket(version, resp1, sessionKey).getOrNull()
            var updatedState = dec1?.payloadJson?.takeIf { it.contains("dps") }?.let {
                TuyaDynamicDpsCodec.decodeStateFromJson(device, it, previousState, clockMs(), StateConfirmationSource.READBACK_CONFIRMED)
            }
            if (updatedState == null) {
                val queryJson = buildJsonObject {
                    put("gwId", device.externalId)
                    put("devId", device.externalId)
                }.toString()
                val queryPkt = TuyaPacketCodec.encodePacket(
                    version = version,
                    sequence = sequenceGen.getAndIncrement(),
                    command = if (version == TuyaProtocolVersion.V3_4 || version == TuyaProtocolVersion.V3_5) {
                        TuyaCommands.DP_QUERY_NEW
                    } else {
                        TuyaCommands.DP_QUERY
                    },
                    payloadBytes = queryJson.toByteArray(Charsets.UTF_8),
                    sessionOrLocalKey = sessionKey,
                    includeVersionHeader = false,
                )
                out.write(queryPkt)
                out.flush()
                val resp2 = readExactPacket(inp)
                val dec2 = resp2?.let { TuyaPacketCodec.decodePacket(version, it, sessionKey).getOrNull() }
                updatedState = dec2?.payloadJson?.let {
                    TuyaDynamicDpsCodec.decodeStateFromJson(device, it, previousState, clockMs(), StateConfirmationSource.READBACK_CONFIRMED)
                }
            }

            if (updatedState != null && matchesRequestedState(command, updatedState)) {
                UniversalDispatchResult(
                    status = UniversalDispatchStatus.CONFIRMED,
                    message = "${device.name} confirmed via Tuya LAN ${version.wireTag} readback.",
                    targetUniversalId = device.universalId,
                    deviceName = device.name,
                    confirmedState = updatedState,
                )
            } else if (dec1 != null && dec1.returnCode == 0) {
                UniversalDispatchResult(
                    status = UniversalDispatchStatus.ACKNOWLEDGED,
                    message = "${device.name} acknowledged command (pending readback verification).",
                    targetUniversalId = device.universalId,
                    deviceName = device.name,
                    confirmedState = updatedState,
                )
            } else {
                UniversalDispatchResult(
                    status = UniversalDispatchStatus.UNKNOWN_OUTCOME,
                    message = "Device response was ambiguous or rejected checksum.",
                    targetUniversalId = device.universalId,
                    deviceName = device.name,
                )
            }
        }

        result.getOrElse { err ->
            val status = when (err) {
                is SocketTimeoutException -> UniversalDispatchStatus.TIMEOUT
                is SecurityException -> UniversalDispatchStatus.FAILED
                else -> UniversalDispatchStatus.OFFLINE
            }
            UniversalDispatchResult(
                status = status,
                message = err.message ?: "Tuya LAN error (${status.name})",
                targetUniversalId = device.universalId,
                deviceName = device.name,
            )
        }
    }

    private fun matchesRequestedState(command: UniversalCommand, state: SmartDeviceState): Boolean =
        when (command.action) {
            UniversalActionType.POWER_ON -> state.powerOn == true
            UniversalActionType.POWER_OFF -> state.powerOn == false
            UniversalActionType.SET_PHYSICAL_CHILD_LOCK -> state.physicalChildLock == (command.boolParam ?: false)
            else -> true
        }

    private inline fun <T> executeSession(
        device: SmartDevice,
        block: (socket: Socket, version: TuyaProtocolVersion, sessionKey: ByteArray) -> T,
    ): Result<T> {
        return try {
            val host = LanAddressValidator.requirePrivateLocalIp(device.ipAddress)
            val localKeyStr = credentialStore.getSecret(device.credentialRef)
                ?: return Result.failure(SecurityException("Missing Keystore localKey for ${device.name}"))
            val localKey = localKeyStr.toByteArray(Charsets.UTF_8)
            val version = TuyaProtocolVersion.entries.firstOrNull { it.wireTag == device.protocolVersion }
                ?: TuyaProtocolVersion.V3_3

            Socket().use { socket ->
                socket.connect(InetSocketAddress(host, device.port.coerceIn(1, 65_535)), RemoteTimeouts.IOT_CONNECT_MS.toInt())
                socket.soTimeout = RemoteTimeouts.IOT_COMMAND_MS.toInt()
                val sessionKey = if (version == TuyaProtocolVersion.V3_4 || version == TuyaProtocolVersion.V3_5) {
                    negotiateSessionKey(socket, version, localKey)
                } else {
                    localKey
                }
                Result.success(block(socket, version, sessionKey))
            }
        } catch (ex: Exception) {
            Result.failure(ex)
        }
    }

    private fun negotiateSessionKey(socket: Socket, version: TuyaProtocolVersion, localKey: ByteArray): ByteArray {
        val clientNonce = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val startPkt = TuyaPacketCodec.encodePacket(
            version = version,
            sequence = sequenceGen.getAndIncrement(),
            command = TuyaCommands.SESS_KEY_NEG_START,
            payloadBytes = clientNonce,
            sessionOrLocalKey = localKey,
            includeVersionHeader = false,
        )
        socket.getOutputStream().write(startPkt)
        socket.getOutputStream().flush()
        val respPkt = readExactPacket(socket.getInputStream())
            ?: throw SecurityException("Session handshake rejected by device (verify localKey)")
        val decoded = TuyaPacketCodec.decodePacket(version, respPkt, localKey).getOrElse {
            throw SecurityException("Session handshake authentication failed: ${it.message}", it)
        }
        if (decoded.rawPayload.size < 48) {
            throw IllegalStateException("Invalid v3.4/v3.5 session negotiation response")
        }
        val serverNonce = decoded.rawPayload.copyOfRange(0, 16)
        val serverHmac = decoded.rawPayload.copyOfRange(16, 48)
        val expectedClientNonceHmac = TuyaPacketCodec.hmacSha256(localKey, clientNonce)
        if (!java.security.MessageDigest.isEqual(serverHmac, expectedClientNonceHmac)) {
            throw SecurityException("Device localKey authentication failed during handshake")
        }
        val clientAckHmac = TuyaPacketCodec.hmacSha256(localKey, serverNonce)
        val finishPkt = TuyaPacketCodec.encodePacket(
            version = version,
            sequence = sequenceGen.getAndIncrement(),
            command = TuyaCommands.SESS_KEY_NEG_FINISH,
            payloadBytes = clientAckHmac,
            sessionOrLocalKey = localKey,
            includeVersionHeader = false,
        )
        socket.getOutputStream().write(finishPkt)
        socket.getOutputStream().flush()
        return TuyaPacketCodec.deriveV34SessionKey(localKey, clientNonce, serverNonce)
    }

    private fun readExactPacket(inp: InputStream): ByteArray? {
        val header = ByteArray(16)
        var read = 0
        while (read < 16) {
            val n = inp.read(header, read, 16 - read)
            if (n < 0) return null
            read += n
        }
        val buf = ByteBuffer.wrap(header).order(ByteOrder.BIG_ENDIAN)
        val prefix = buf.int
        return if (prefix == 0x00006699) {
            val extra = ByteArray(2)
            var er = 0
            while (er < 2) {
                val n = inp.read(extra, er, 2 - er)
                if (n < 0) return null
                er += n
            }
            val header18 = header + extra
            val bodyLen = ByteBuffer.wrap(header18, 14, 4).order(ByteOrder.BIG_ENDIAN).int
            if (bodyLen < 16 || bodyLen > 65_536) return null
            val rest = ByteArray(bodyLen + 4)
            var rr = 0
            while (rr < rest.size) {
                val n = inp.read(rest, rr, rest.size - rr)
                if (n < 0) return null
                rr += n
            }
            header18 + rest
        } else {
            val declaredLen = ByteBuffer.wrap(header, 12, 4).order(ByteOrder.BIG_ENDIAN).int
            if (declaredLen < 8 || declaredLen > 65_536) return null
            val rest = ByteArray(declaredLen)
            var rr = 0
            while (rr < declaredLen) {
                val n = inp.read(rest, rr, declaredLen - rr)
                if (n < 0) return null
                rr += n
            }
            header + rest
        }
    }
}
