package com.remoteplus.core.iot.tuya

import com.remoteplus.core.model.DeviceCapability
import com.remoteplus.core.model.LedIndicatorMode
import com.remoteplus.core.model.RelayRestoreMode
import com.remoteplus.core.model.SmartDevice
import com.remoteplus.core.model.SmartDeviceState
import com.remoteplus.core.model.StateConfirmationSource
import com.remoteplus.core.model.TuyaDpsProfile
import com.remoteplus.core.model.UniversalActionType
import com.remoteplus.core.model.UniversalCommand
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

/**
 * Profile-specific DPS scaling and command encoding based on TinyTuya / tuya-local schemas.
 * Never invents measurements for plugs without metering DPS registers.
 */
object TuyaDpsMapper {
    private val json = Json { ignoreUnknownKeys = true }

    fun encodeCommandDps(device: SmartDevice, command: UniversalCommand): JsonObject? {
        val profile = device.dpsProfile
        return when (command.action) {
            UniversalActionType.POWER_ON -> buildJsonObject {
                val dpKey = if (profile == TuyaDpsProfile.TUYA_BULB_RGBCW) "20" else "1"
                put(dpKey, true)
            }
            UniversalActionType.POWER_OFF -> buildJsonObject {
                val dpKey = if (profile == TuyaDpsProfile.TUYA_BULB_RGBCW) "20" else "1"
                put(dpKey, false)
            }
            UniversalActionType.SET_BRIGHTNESS -> {
                if (DeviceCapability.BRIGHTNESS !in device.capabilities) return null
                val pct = (command.intParam ?: return null).coerceIn(1, 100)
                val scaled = (pct * 10).coerceIn(10, 1000)
                buildJsonObject {
                    put("20", true)
                    put("21", "white")
                    put("22", scaled)
                }
            }
            UniversalActionType.SET_COLOR_TEMP -> {
                if (DeviceCapability.COLOR_TEMP !in device.capabilities) return null
                val kelvin = (command.intParam ?: return null).coerceIn(2700, 6500)
                val scaled = ((kelvin - 2700) * 1000 / 3800).coerceIn(0, 1000)
                buildJsonObject {
                    put("20", true)
                    put("21", "white")
                    put("23", scaled)
                }
            }
            UniversalActionType.SET_RGB -> {
                if (DeviceCapability.RGB_COLOR !in device.capabilities) return null
                val hsvHex = command.strParam?.takeIf { it.length == 12 } ?: "000003e803e8"
                buildJsonObject {
                    put("20", true)
                    put("21", "colour")
                    put("24", hsvHex)
                }
            }
            UniversalActionType.SET_PHYSICAL_CHILD_LOCK -> {
                if (DeviceCapability.PHYSICAL_CHILD_LOCK !in device.capabilities) return null
                val locked = command.boolParam ?: false
                buildJsonObject { put("41", locked) }
            }
            UniversalActionType.SET_RELAY_RESTORE -> {
                if (DeviceCapability.RELAY_RESTORE !in device.capabilities) return null
                val wire = RelayRestoreMode.entries.firstOrNull { it.name == command.strParam }?.wireValue
                    ?: command.strParam ?: "2"
                buildJsonObject { put("38", wire) }
            }
            UniversalActionType.SET_LED_MODE -> {
                if (DeviceCapability.LED_MODE !in device.capabilities) return null
                val wire = LedIndicatorMode.entries.firstOrNull { it.name == command.strParam }?.wireValue
                    ?: command.strParam ?: "relay"
                buildJsonObject { put("40", wire) }
            }
            UniversalActionType.SET_COUNTDOWN -> {
                if (DeviceCapability.NATIVE_COUNTDOWN !in device.capabilities) return null
                val seconds = (command.intParam ?: 0).coerceIn(0, 86_400)
                buildJsonObject { put("9", seconds) }
            }
            UniversalActionType.SET_INCHING -> {
                if (DeviceCapability.INCHING !in device.capabilities) return null
                val seconds = (command.intParam ?: 60).coerceIn(2, 3_600)
                val enabled = command.boolParam ?: true
                buildJsonObject { put("44", if (enabled) seconds else 0) }
            }
            UniversalActionType.SET_CURTAIN_POSITION -> {
                if (DeviceCapability.CURTAIN_POSITION !in device.capabilities) return null
                val pct = (command.intParam ?: return null).coerceIn(0, 100)
                buildJsonObject { put("2", pct) }
            }
            UniversalActionType.CLEAR_ENERGY_HARDWARE -> {
                if (DeviceCapability.ENERGY_CLEAR_HARDWARE !in device.capabilities) return null
                buildJsonObject { put("25", true) }
            }
            else -> null
        }
    }

    fun decodeStateFromJson(
        device: SmartDevice,
        rawJson: String,
        previousState: SmartDeviceState?,
        nowEpochMs: Long,
        confirmation: StateConfirmationSource = StateConfirmationSource.READBACK_CONFIRMED,
    ): SmartDeviceState? {
        val root = try {
            json.decodeFromString<JsonObject>(rawJson)
        } catch (_: Exception) {
            return null
        }
        val dpsObj = root["dps"]?.jsonObject ?: root["data"]?.jsonObject?.get("dps")?.jsonObject ?: return null
        val prev = previousState ?: SmartDeviceState(deviceId = device.id)

        val powerDp = if (device.dpsProfile == TuyaDpsProfile.TUYA_BULB_RGBCW) dpsObj["20"] else dpsObj["1"]
        val powerOn = powerDp?.primitiveBool() ?: prev.powerOn

        val brightnessPct = if (DeviceCapability.BRIGHTNESS in device.capabilities) {
            dpsObj["22"]?.primitiveInt()?.let { (it / 10).coerceIn(1, 100) } ?: prev.brightnessPct
        } else {
            null
        }
        val colorTempKelvin = if (DeviceCapability.COLOR_TEMP in device.capabilities) {
            dpsObj["23"]?.primitiveInt()?.let { 2700 + (it.coerceIn(0, 1000) * 3800 / 1000) } ?: prev.colorTempKelvin
        } else {
            null
        }
        val rgbHex = if (DeviceCapability.RGB_COLOR in device.capabilities) {
            dpsObj["24"]?.jsonPrimitive?.content ?: prev.rgbHex
        } else {
            null
        }

        val activePowerW = if (DeviceCapability.ENERGY_POWER_W in device.capabilities) {
            dpsObj["19"]?.primitiveDouble()?.let { it / 10.0 } ?: prev.activePowerW
        } else {
            null
        }
        val voltageV = if (DeviceCapability.ENERGY_VOLTAGE_V in device.capabilities) {
            dpsObj["20"]?.takeIf { device.dpsProfile != TuyaDpsProfile.TUYA_BULB_RGBCW }
                ?.primitiveDouble()?.let { it / 10.0 } ?: prev.voltageV
        } else {
            null
        }
        val currentMa = if (DeviceCapability.ENERGY_CURRENT_MA in device.capabilities) {
            dpsObj["18"]?.primitiveDouble() ?: prev.currentMa
        } else {
            null
        }
        val cumulativeKwh = if (DeviceCapability.ENERGY_CUMULATIVE_KWH in device.capabilities) {
            dpsObj["17"]?.primitiveDouble()?.let { it / 100.0 } ?: prev.cumulativeKwh
        } else {
            null
        }
        val childLock = if (DeviceCapability.PHYSICAL_CHILD_LOCK in device.capabilities) {
            dpsObj["41"]?.primitiveBool() ?: prev.physicalChildLock
        } else {
            false
        }
        val countdown = if (DeviceCapability.NATIVE_COUNTDOWN in device.capabilities) {
            dpsObj["9"]?.primitiveInt() ?: prev.activeCountdownSec
        } else {
            0
        }
        val rawPf = if (DeviceCapability.ENERGY_POWER_FACTOR in device.capabilities) {
            dpsObj["29"]?.primitiveDouble()?.let { v -> if (v > 1.0) v / 1000.0 else v }?.coerceIn(0.0, 1.0)
        } else {
            null
        }
        val computedPf = rawPf ?: run {
            if (activePowerW != null && voltageV != null && currentMa != null && voltageV > 0.0 && currentMa > 0.0) {
                (activePowerW / (voltageV * (currentMa / 1000.0))).coerceIn(0.0, 1.0)
            } else {
                prev.powerFactor
            }
        }
        val faultCode = if (DeviceCapability.FAULT_DIAGNOSTICS in device.capabilities) {
            dpsObj["26"]?.primitiveInt() ?: prev.faultCode
        } else {
            prev.faultCode
        }
        val temperatureC = if (DeviceCapability.TEMP_HUMIDITY_SENSOR in device.capabilities) {
            (dpsObj["1"]?.primitiveDouble()?.let { it / 10.0 })
                ?: (dpsObj["101"]?.primitiveDouble()?.let { it / 10.0 })
                ?: prev.temperatureC
        } else {
            prev.temperatureC
        }
        val humidityPct = if (DeviceCapability.TEMP_HUMIDITY_SENSOR in device.capabilities) {
            (dpsObj["2"]?.primitiveDouble())
                ?: (dpsObj["102"]?.primitiveDouble())
                ?: prev.humidityPct
        } else {
            prev.humidityPct
        }
        val motionDetected = if (DeviceCapability.MOTION_SENSOR in device.capabilities) {
            dpsObj["1"]?.primitiveBool()
                ?: dpsObj["1"]?.jsonPrimitive?.content?.equals("pir", true)
                ?: prev.motionDetected
        } else {
            prev.motionDetected
        }
        val contactOpen = if (DeviceCapability.CONTACT_SENSOR in device.capabilities) {
            dpsObj["1"]?.primitiveBool() ?: prev.contactOpen
        } else {
            prev.contactOpen
        }

        return SmartDeviceState(
            deviceId = device.id,
            online = true,
            powerOn = powerOn,
            brightnessPct = brightnessPct,
            colorTempKelvin = colorTempKelvin,
            rgbHex = rgbHex,
            activePowerW = activePowerW,
            voltageV = voltageV,
            currentMa = currentMa,
            cumulativeKwh = cumulativeKwh,
            powerFactor = computedPf,
            temperatureC = temperatureC,
            humidityPct = humidityPct,
            motionDetected = motionDetected,
            contactOpen = contactOpen,
            physicalChildLock = childLock,
            activeCountdownSec = countdown,
            confirmationSource = confirmation,
            lastSeenEpochMs = nowEpochMs,
            lastError = null,
            faultCode = faultCode,
        )
    }

    private fun JsonElement.primitiveBool(): Boolean? = (this as? JsonPrimitive)?.booleanOrNull
    private fun JsonElement.primitiveInt(): Int? = (this as? JsonPrimitive)?.intOrNull
    private fun JsonElement.primitiveDouble(): Double? = (this as? JsonPrimitive)?.doubleOrNull
}
