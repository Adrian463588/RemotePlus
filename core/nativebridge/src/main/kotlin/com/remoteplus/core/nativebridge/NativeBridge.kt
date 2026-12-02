package com.remoteplus.core.nativebridge

import com.remoteplus.core.model.AcFanSpeed
import com.remoteplus.core.model.AcMode
import com.remoteplus.core.model.AcProtocol
import com.remoteplus.core.model.DesiredAcState
import com.remoteplus.core.model.IrFrame
import com.remoteplus.core.model.ManualProtocol
import java.util.Locale

private const val EXPECTED_ABI_VERSION = 1
private const val MAX_PROFILE_BYTES = 524_288
private const val MAX_SIGNALS = 256
private const val MAX_SIGNAL_NAME_LEN = 64

sealed interface NativeBridgeStatus {
    data class Ready(val abiVersion: Int) : NativeBridgeStatus
    data object LibraryUnavailable : NativeBridgeStatus
    data object SymbolUnavailable : NativeBridgeStatus
    data class IncompatibleAbi(val actualVersion: Int) : NativeBridgeStatus
    data object AccessDenied : NativeBridgeStatus
    data object CheckTimedOut : NativeBridgeStatus
}

data class DecodedIrSignal(
    val name: String,
    val frame: IrFrame,
)

sealed interface IrProfileDecodeResult {
    data class Ready(val signals: List<DecodedIrSignal>) : IrProfileDecodeResult
    data object Rejected : IrProfileDecodeResult
    data object BridgeUnavailable : IrProfileDecodeResult
}

sealed interface NativeEncodeResult {
    data class Ready(val frame: IrFrame, val packetWord: Int? = null) : NativeEncodeResult
    data object Rejected : NativeEncodeResult
    data object BridgeUnavailable : NativeEncodeResult
}

object NativeBridge {
    @Volatile
    private var loaded: Boolean = false

    fun check(): NativeBridgeStatus = checkNativeBridge(
        loadLibrary = ::ensureLoaded,
        readAbiVersion = ::nativeAbiVersion,
    )

    fun decodeIrProfile(bytes: ByteArray): IrProfileDecodeResult = decodeIrProfileWith(
        bytes = bytes,
        loadLibrary = ::ensureLoaded,
        readAbiVersion = ::nativeAbiVersion,
        decodeNative = ::nativeDecodeIrProfile,
    )

    fun encodeManualSignal(
        protocol: ManualProtocol,
        carrierHz: Int,
        address: Int,
        command: Int,
        rawTimingsUs: IntArray = intArrayOf(),
    ): NativeEncodeResult = encodeManualSignalWith(
        protocol = protocol,
        carrierHz = carrierHz,
        address = address,
        command = command,
        rawTimingsUs = rawTimingsUs,
        loadLibrary = ::ensureLoaded,
        readAbiVersion = ::nativeAbiVersion,
        encodeNative = ::nativeEncodeManualSignal,
    )

    fun encodeProntoHex(pronto: String): NativeEncodeResult = encodeProntoHexWith(
        pronto = pronto,
        loadLibrary = ::ensureLoaded,
        readAbiVersion = ::nativeAbiVersion,
        encodeNative = ::nativeEncodeProntoHex,
    )

    fun encodeAcState(protocol: AcProtocol, state: DesiredAcState): NativeEncodeResult = encodeAcStateV2With(
        protocol = protocol,
        state = state,
        loadLibrary = ::ensureLoaded,
        readAbiVersion = ::nativeAbiVersion,
        encodeNative = ::nativeEncodeAcStateV2,
    )

    fun tuyaCrc32(bytes: ByteArray): Int? = tuyaCrc32With(
        bytes = bytes,
        loadLibrary = ::ensureLoaded,
        readAbiVersion = ::nativeAbiVersion,
        computeCrc = ::nativeTuyaCrc32,
    )

    fun validateTuya55aaFrame(frame: ByteArray): Tuya55aaHeader? = validateTuya55aaFrameWith(
        frame = frame,
        loadLibrary = ::ensureLoaded,
        readAbiVersion = ::nativeAbiVersion,
        validateNative = ::nativeValidateTuya55aaFrame,
    )

    private fun ensureLoaded() {
        if (!loaded) {
            System.loadLibrary("remoteplus_ir")
            loaded = true
        }
    }

    private external fun nativeAbiVersion(): Int
    private external fun nativeDecodeIrProfile(bytes: ByteArray): IntArray?
    private external fun nativeEncodeManualSignal(
        protocolId: Int,
        carrierHz: Int,
        address: Int,
        command: Int,
        rawTimings: IntArray?,
    ): IntArray?
    private external fun nativeEncodeAcState(
        protocolId: Int,
        power: Boolean,
        tempC: Int,
        modeId: Int,
        fanId: Int,
        swing: Boolean,
    ): IntArray?
    private external fun nativeEncodeAcStateV2(
        protocolId: Int,
        power: Boolean,
        tempC: Int,
        modeId: Int,
        fanId: Int,
        flags: Int,
        airflowId: Int,
        timerMinutes: Int,
        triggerId: Int,
    ): IntArray?
    private external fun nativeTuyaCrc32(data: ByteArray): Int
    private external fun nativeValidateTuya55aaFrame(frame: ByteArray): IntArray?
    private external fun nativeEncodeProntoHex(prontoUtf8: ByteArray): IntArray?
}

data class Tuya55aaHeader(
    val sequence: Int,
    val command: Int,
    val returnCode: Int,
    val payloadOffset: Int,
    val payloadLen: Int,
)

internal fun checkNativeBridge(
    loadLibrary: () -> Unit,
    readAbiVersion: () -> Int,
): NativeBridgeStatus {
    try {
        loadLibrary()
    } catch (_: UnsatisfiedLinkError) {
        return NativeBridgeStatus.LibraryUnavailable
    } catch (_: SecurityException) {
        return NativeBridgeStatus.AccessDenied
    }

    return try {
        val version = readAbiVersion()
        if (version == EXPECTED_ABI_VERSION) {
            NativeBridgeStatus.Ready(version)
        } else {
            NativeBridgeStatus.IncompatibleAbi(version)
        }
    } catch (_: UnsatisfiedLinkError) {
        NativeBridgeStatus.SymbolUnavailable
    } catch (_: SecurityException) {
        NativeBridgeStatus.AccessDenied
    }
}

internal fun decodeIrProfileWith(
    bytes: ByteArray,
    loadLibrary: () -> Unit,
    readAbiVersion: () -> Int,
    decodeNative: (ByteArray) -> IntArray?,
): IrProfileDecodeResult {
    if (bytes.isEmpty() || bytes.size > MAX_PROFILE_BYTES) {
        return IrProfileDecodeResult.Rejected
    }
    if (checkNativeBridge(loadLibrary, readAbiVersion) !is NativeBridgeStatus.Ready) {
        return IrProfileDecodeResult.BridgeUnavailable
    }
    val rawOutput = try {
        decodeNative(bytes)
    } catch (_: UnsatisfiedLinkError) {
        return IrProfileDecodeResult.BridgeUnavailable
    } catch (_: SecurityException) {
        return IrProfileDecodeResult.BridgeUnavailable
    } ?: return IrProfileDecodeResult.Rejected

    val signals = decodeIrProfileOutput(rawOutput) ?: return IrProfileDecodeResult.Rejected
    return IrProfileDecodeResult.Ready(signals)
}

internal fun decodeIrProfileOutput(output: IntArray): List<DecodedIrSignal>? {
    if (output.isEmpty()) return null
    val count = output[0]
    if (count !in 1..MAX_SIGNALS) return null

    var cursor = 1
    val seenNames = HashSet<String>(count)
    val signals = ArrayList<DecodedIrSignal>(count)

    repeat(count) {
        if (cursor + 2 > output.size) return null
        val carrierHz = output[cursor++]
        val nameLen = output[cursor++]
        if (nameLen !in 1..MAX_SIGNAL_NAME_LEN || cursor + nameLen + 1 > output.size) return null

        val nameChars = CharArray(nameLen)
        for (i in 0 until nameLen) {
            val code = output[cursor++]
            if (code !in 0x20..0x7E) return null
            nameChars[i] = code.toChar()
        }
        val name = String(nameChars)
        if (name.trim() != name) return null
        if (!seenNames.add(name.lowercase(Locale.ROOT))) return null

        val pulseCount = output[cursor++]
        if (pulseCount !in 1..IrFrame.MAX_TIMINGS || cursor + pulseCount > output.size) return null
        val pulses = IntArray(pulseCount) { output[cursor++] }

        val frame = try {
            IrFrame(carrierHz, pulses)
        } catch (_: IllegalArgumentException) {
            return null
        }
        signals.add(DecodedIrSignal(name, frame))
    }

    if (cursor != output.size) return null
    return signals
}

internal fun encodeManualSignalWith(
    protocol: ManualProtocol,
    carrierHz: Int,
    address: Int,
    command: Int,
    rawTimingsUs: IntArray,
    loadLibrary: () -> Unit,
    readAbiVersion: () -> Int,
    encodeNative: (Int, Int, Int, Int, IntArray?) -> IntArray?,
): NativeEncodeResult {
    if (checkNativeBridge(loadLibrary, readAbiVersion) !is NativeBridgeStatus.Ready) {
        return NativeEncodeResult.BridgeUnavailable
    }
    val rawOutput = try {
        encodeNative(
            protocol.nativeId,
            carrierHz,
            address,
            command,
            if (rawTimingsUs.isEmpty()) null else rawTimingsUs,
        )
    } catch (_: UnsatisfiedLinkError) {
        return NativeEncodeResult.BridgeUnavailable
    } catch (_: SecurityException) {
        return NativeEncodeResult.BridgeUnavailable
    } ?: return NativeEncodeResult.Rejected

    return unpackSingleFrame(rawOutput, hasWord = false) ?: NativeEncodeResult.Rejected
}

internal fun encodeAcStateWith(
    protocol: AcProtocol,
    state: DesiredAcState,
    loadLibrary: () -> Unit,
    readAbiVersion: () -> Int,
    encodeNative: (Int, Boolean, Int, Int, Int, Boolean) -> IntArray?,
): NativeEncodeResult {
    if (checkNativeBridge(loadLibrary, readAbiVersion) !is NativeBridgeStatus.Ready) {
        return NativeEncodeResult.BridgeUnavailable
    }
    val rawOutput = try {
        encodeNative(
            protocol.nativeId,
            state.powerOn,
            state.temperatureC,
            state.mode.nativeId,
            state.fanSpeed.nativeId,
            state.swing,
        )
    } catch (_: UnsatisfiedLinkError) {
        return NativeEncodeResult.BridgeUnavailable
    } catch (_: SecurityException) {
        return NativeEncodeResult.BridgeUnavailable
    } ?: return NativeEncodeResult.Rejected

    return unpackSingleFrame(rawOutput, hasWord = true) ?: NativeEncodeResult.Rejected
}

internal fun encodeAcStateV2With(
    protocol: AcProtocol,
    state: DesiredAcState,
    loadLibrary: () -> Unit,
    readAbiVersion: () -> Int,
    encodeNative: (Int, Boolean, Int, Int, Int, Int, Int, Int, Int) -> IntArray?,
): NativeEncodeResult {
    if (checkNativeBridge(loadLibrary, readAbiVersion) !is NativeBridgeStatus.Ready) {
        return NativeEncodeResult.BridgeUnavailable
    }
    val ecoLevelBits = when {
        !state.ecoMode -> 0
        state.ecoLevelPct == 60 -> 2
        state.ecoLevelPct == 40 -> 3
        else -> 1
    }
    val flags = (if (state.swing) 1 shl 0 else 0) or
        (if (state.horizontalSwing) 1 shl 1 else 0) or
        (if (state.sleepMode) 1 shl 2 else 0) or
        (if (state.turboMode) 1 shl 3 else 0) or
        (if (state.ecoMode) 1 shl 4 else 0) or
        (if (state.quietMode) 1 shl 5 else 0) or
        (if (state.displayLedOn) 1 shl 6 else 0) or
        ((ecoLevelBits and 0x3) shl 8)
    val rawOutput = try {
        encodeNative(
            protocol.nativeId,
            state.powerOn,
            state.temperatureC,
            state.mode.nativeId,
            state.fanSpeed.nativeId,
            flags,
            state.airflowDirection.nativeId,
            state.timerMinutes,
            state.trigger.nativeId,
        )
    } catch (_: UnsatisfiedLinkError) {
        return NativeEncodeResult.BridgeUnavailable
    } catch (_: SecurityException) {
        return NativeEncodeResult.BridgeUnavailable
    } ?: return NativeEncodeResult.Rejected

    return unpackSingleFrame(rawOutput, hasWord = true) ?: NativeEncodeResult.Rejected
}

internal fun encodeProntoHexWith(
    pronto: String,
    loadLibrary: () -> Unit,
    readAbiVersion: () -> Int,
    encodeNative: (ByteArray) -> IntArray?,
): NativeEncodeResult {
    val bytes = pronto.trim().encodeToByteArray()
    if (bytes.isEmpty() || bytes.size > MAX_PROFILE_BYTES) {
        return NativeEncodeResult.Rejected
    }
    if (checkNativeBridge(loadLibrary, readAbiVersion) !is NativeBridgeStatus.Ready) {
        return NativeEncodeResult.BridgeUnavailable
    }
    val rawOutput = try {
        encodeNative(bytes)
    } catch (_: UnsatisfiedLinkError) {
        return NativeEncodeResult.BridgeUnavailable
    } catch (_: SecurityException) {
        return NativeEncodeResult.BridgeUnavailable
    } ?: return NativeEncodeResult.Rejected

    return unpackSingleFrame(rawOutput, hasWord = false) ?: NativeEncodeResult.Rejected
}

private fun unpackSingleFrame(output: IntArray, hasWord: Boolean): NativeEncodeResult.Ready? {
    val headerSize = if (hasWord) 3 else 2
    if (output.size <= headerSize) return null
    var cursor = 0
    val carrierHz = output[cursor++]
    val word = if (hasWord) output[cursor++] else null
    val count = output[cursor++]
    if (count !in 1..IrFrame.MAX_TIMINGS || cursor + count != output.size) return null
    val timings = IntArray(count) { output[cursor++] }
    val frame = try {
        IrFrame(carrierHz, timings)
    } catch (_: IllegalArgumentException) {
        return null
    }
    return NativeEncodeResult.Ready(frame = frame, packetWord = word)
}

internal fun tuyaCrc32With(
    bytes: ByteArray,
    loadLibrary: () -> Unit,
    readAbiVersion: () -> Int,
    computeCrc: (ByteArray) -> Int,
): Int? {
    if (checkNativeBridge(loadLibrary, readAbiVersion) !is NativeBridgeStatus.Ready) return null
    return try {
        computeCrc(bytes)
    } catch (_: UnsatisfiedLinkError) {
        null
    } catch (_: SecurityException) {
        null
    }
}

internal fun validateTuya55aaFrameWith(
    frame: ByteArray,
    loadLibrary: () -> Unit,
    readAbiVersion: () -> Int,
    validateNative: (ByteArray) -> IntArray?,
): Tuya55aaHeader? {
    if (checkNativeBridge(loadLibrary, readAbiVersion) !is NativeBridgeStatus.Ready) return null
    val unpacked = try {
        validateNative(frame)
    } catch (_: UnsatisfiedLinkError) {
        null
    } catch (_: SecurityException) {
        null
    } ?: return null
    if (unpacked.size != 5) return null
    return Tuya55aaHeader(
        sequence = unpacked[0],
        command = unpacked[1],
        returnCode = unpacked[2],
        payloadOffset = unpacked[3],
        payloadLen = unpacked[4],
    )
}
