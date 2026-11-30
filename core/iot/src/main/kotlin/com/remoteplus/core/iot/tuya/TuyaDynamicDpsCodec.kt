package com.remoteplus.core.iot.tuya

import com.remoteplus.core.iot.catalog.IotEntitySchema
import com.remoteplus.core.iot.catalog.UnifiedIotCatalogRepository
import com.remoteplus.core.model.SmartDevice
import com.remoteplus.core.model.SmartDeviceState
import com.remoteplus.core.model.StateConfirmationSource
import com.remoteplus.core.model.UniversalActionType
import com.remoteplus.core.model.UniversalCommand
import kotlin.math.roundToInt
import kotlinx.serialization.json.Json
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
 * Schema-driven Tuya DPS encoder/decoder driven by `device.schemaJson` (arbitrary DP IDs,
 * integer scaling factors, min/max bounds, enum validation, and read-only checks).
 * Falls back cleanly to legacy [TuyaDpsMapper] when `schemaJson` is empty.
 */
object TuyaDynamicDpsCodec {
    private val json = Json { ignoreUnknownKeys = true }

    fun encodeCommandDps(device: SmartDevice, command: UniversalCommand): JsonObject? {
        if (device.schemaJson.isBlank()) {
            return TuyaDpsMapper.encodeCommandDps(device, command)
        }
        val entities = UnifiedIotCatalogRepository.parseEntitiesFromSchemaJson(device.schemaJson)
        if (entities.isEmpty()) {
            return TuyaDpsMapper.encodeCommandDps(device, command)
        }

        if (command.action == UniversalActionType.SET_CUSTOM_DP) {
            val dpId = command.intParam ?: return null
            val spec = entities.firstOrNull { it.dpId == dpId } ?: return null
            if (spec.accessMode == "ro") return null
            return encodeValueForSpec(spec, command.boolParam, command.intParam, command.strParam)
        }

        val matchingSpec = findMatchingSpec(entities, command.action) ?: return TuyaDpsMapper.encodeCommandDps(device, command)
        if (matchingSpec.accessMode == "ro") return null
        return encodeValueForSpec(matchingSpec, command.boolParam, command.intParam, command.strParam, command.action)
    }

    fun decodeStateFromJson(
        device: SmartDevice,
        rawJson: String,
        previousState: SmartDeviceState?,
        nowEpochMs: Long,
        confirmation: StateConfirmationSource,
    ): SmartDeviceState? {
        if (device.schemaJson.isBlank()) {
            return TuyaDpsMapper.decodeStateFromJson(device, rawJson, previousState, nowEpochMs, confirmation)
        }
        val entities = UnifiedIotCatalogRepository.parseEntitiesFromSchemaJson(device.schemaJson)
        if (entities.isEmpty()) {
            return TuyaDpsMapper.decodeStateFromJson(device, rawJson, previousState, nowEpochMs, confirmation)
        }
        val root = runCatching { json.parseToJsonElement(rawJson) as? JsonObject }.getOrNull() ?: return null
        val dpsObj = (root["dps"] as? JsonObject)
            ?: (root["data"]?.jsonObject?.get("dps") as? JsonObject)
            ?: return null

        var next = (previousState ?: SmartDeviceState(deviceId = device.id)).copy(
            online = true,
            confirmationSource = confirmation,
            lastSeenEpochMs = nowEpochMs,
            lastError = null,
        )

        val dpById = entities.mapNotNull { spec -> spec.dpId?.let { it.toString() to spec } }.toMap()
        val dynMap = LinkedHashMap<String, JsonPrimitive>()
        for ((k, elem) in dpsObj) {
            val prim = elem as? JsonPrimitive ?: continue
            dynMap[k] = prim
            val spec = dpById[k] ?: continue
            val keyLower = spec.entityKey.lowercase()
            when {
                prim.booleanOrNull != null && (spec.entityType in setOf("switch", "outlet", "light", "lock", "fan", "humidifier", "valve") || "switch" in keyLower || "power" in keyLower) -> {
                    if ("child_lock" in keyLower) next = next.copy(physicalChildLock = prim.booleanOrNull!!)
                    else next = next.copy(powerOn = prim.booleanOrNull)
                }
                prim.booleanOrNull != null && ("motion" in keyLower || "presence" in keyLower) ->
                    next = next.copy(motionDetected = prim.booleanOrNull)
                prim.booleanOrNull != null && ("contact" in keyLower || "door" in keyLower) ->
                    next = next.copy(contactOpen = prim.booleanOrNull)
                prim.doubleOrNull != null -> {
                    val rawVal = prim.doubleOrNull!!
                    val scaled = if (spec.scaleFactor > 0.0 && spec.scaleFactor != 1.0) rawVal / spec.scaleFactor else rawVal
                    when {
                        spec.unit == "W" || "cur_power" in keyLower -> next = next.copy(activePowerW = scaled)
                        spec.unit == "V" || "voltage" in keyLower -> next = next.copy(voltageV = scaled)
                        spec.unit in setOf("mA", "A") || "current" in keyLower -> {
                            val ma = if (spec.unit == "A") scaled * 1000.0 else scaled
                            next = next.copy(currentMa = ma)
                        }
                        spec.unit in setOf("kWh", "Wh") || "energy" in keyLower -> {
                            val kwh = if (spec.unit == "Wh") scaled / 1000.0 else scaled
                            next = next.copy(cumulativeKwh = kwh)
                        }
                        "bright" in keyLower -> {
                            val maxB = spec.maxValue ?: 1000.0
                            val pct = ((rawVal / maxB.coerceAtLeast(1.0)) * 100.0).roundToInt().coerceIn(1, 100)
                            next = next.copy(brightnessPct = pct)
                        }
                        "color_temp" in keyLower -> {
                            val maxT = spec.maxValue ?: 1000.0
                            val kelvin = (2700 + ((rawVal / maxT.coerceAtLeast(1.0)) * 3800.0)).roundToInt().coerceIn(2700, 6500)
                            next = next.copy(colorTempKelvin = kelvin)
                        }
                        spec.entityType == "cover" || "position" in keyLower ->
                            next = next.copy(coverPositionPct = scaled.roundToInt().coerceIn(0, 100))
                        "temp" in keyLower -> next = next.copy(temperatureC = scaled)
                        "humidity" in keyLower -> next = next.copy(humidityPct = scaled)
                    }
                }
            }
        }
        return next.copy(dynamicDpValuesJson = buildJsonObject { dynMap.forEach { (k, v) -> put(k, v) } }.toString())
    }

    private fun findMatchingSpec(entities: List<IotEntitySchema>, action: UniversalActionType): IotEntitySchema? =
        when (action) {
            UniversalActionType.POWER_ON, UniversalActionType.POWER_OFF ->
                entities.firstOrNull {
                    it.dpId != null && it.accessMode == "rw" &&
                        (it.entityType in setOf("switch", "outlet", "light", "fan", "humidifier", "valve") || "switch" in it.entityKey.lowercase())
                }
            UniversalActionType.SET_BRIGHTNESS ->
                entities.firstOrNull { it.dpId != null && "bright" in it.entityKey.lowercase() }
            UniversalActionType.SET_COLOR_TEMP ->
                entities.firstOrNull { it.dpId != null && "color_temp" in it.entityKey.lowercase() }
            UniversalActionType.SET_RGB ->
                entities.firstOrNull { it.dpId != null && ("rgb" in it.entityKey.lowercase() || "colour" in it.entityKey.lowercase()) }
            UniversalActionType.SET_CURTAIN_POSITION,
            UniversalActionType.OPEN_COVER,
            UniversalActionType.CLOSE_COVER,
            UniversalActionType.STOP_COVER ->
                entities.firstOrNull { it.dpId != null && (it.entityType == "cover" || "position" in it.entityKey.lowercase() || "control" in it.entityKey.lowercase()) }
            UniversalActionType.LOCK_DEVICE, UniversalActionType.UNLOCK_DEVICE ->
                entities.firstOrNull { it.dpId != null && (it.entityType == "lock" || "lock" in it.entityKey.lowercase()) }
            UniversalActionType.SET_PHYSICAL_CHILD_LOCK ->
                entities.firstOrNull { it.dpId != null && "child_lock" in it.entityKey.lowercase() }
            UniversalActionType.SET_COUNTDOWN ->
                entities.firstOrNull { it.dpId != null && ("countdown" in it.entityKey.lowercase() || "timer" in it.entityKey.lowercase()) }
            else -> null
        }

    private fun encodeValueForSpec(
        spec: IotEntitySchema,
        boolParam: Boolean?,
        intParam: Int?,
        strParam: String?,
        action: UniversalActionType = UniversalActionType.SET_CUSTOM_DP,
    ): JsonObject? {
        val key = (spec.dpId ?: return null).toString()
        return when (action) {
            UniversalActionType.POWER_ON, UniversalActionType.LOCK_DEVICE ->
                if (spec.dataType == "boolean") buildJsonObject { put(key, true) } else null
            UniversalActionType.POWER_OFF, UniversalActionType.UNLOCK_DEVICE ->
                if (spec.dataType == "boolean") buildJsonObject { put(key, false) } else null
            UniversalActionType.OPEN_COVER, UniversalActionType.CLOSE_COVER, UniversalActionType.STOP_COVER -> {
                val targetEnum = when (action) {
                    UniversalActionType.OPEN_COVER -> "open"
                    UniversalActionType.CLOSE_COVER -> "close"
                    else -> "stop"
                }
                if (spec.dataType == "string" && (spec.enumValues.isEmpty() || spec.enumValues.any { it.equals(targetEnum, true) })) {
                    buildJsonObject { put(key, targetEnum) }
                } else if (spec.dataType == "integer") {
                    val pos = if (action == UniversalActionType.OPEN_COVER) 100 else 0
                    buildJsonObject { put(key, pos) }
                } else null
            }
            UniversalActionType.SET_CURTAIN_POSITION -> {
                val pct = (intParam ?: return null).coerceIn(0, 100)
                buildJsonObject { put(key, pct) }
            }
            UniversalActionType.SET_BRIGHTNESS -> {
                val pct = (intParam ?: return null).coerceIn(1, 100)
                val minB = spec.minValue ?: 10.0
                val maxB = spec.maxValue ?: 1000.0
                val raw = (minB + (pct / 100.0) * (maxB - minB)).roundToInt()
                buildJsonObject { put(key, raw) }
            }
            UniversalActionType.SET_COLOR_TEMP -> {
                val kelvin = (intParam ?: return null).coerceIn(2700, 6500)
                val minT = spec.minValue ?: 0.0
                val maxT = spec.maxValue ?: 1000.0
                val raw = (minT + ((kelvin - 2700) / 3800.0) * (maxT - minT)).roundToInt()
                buildJsonObject { put(key, raw) }
            }
            UniversalActionType.SET_RGB -> {
                val rawHex = strParam?.trim() ?: return null
                buildJsonObject { put(key, rawHex) }
            }
            UniversalActionType.SET_COUNTDOWN -> {
                val sec = (intParam ?: return null).coerceIn(0, (spec.maxValue ?: 86_400.0).toInt())
                buildJsonObject { put(key, sec) }
            }
            else -> when {
                spec.dataType == "boolean" && boolParam != null -> buildJsonObject { put(key, boolParam) }
                spec.dataType == "integer" && strParam?.toDoubleOrNull() != null -> {
                    val v = strParam.toDouble()
                    if (spec.minValue != null && v < spec.minValue) return null
                    if (spec.maxValue != null && v > spec.maxValue) return null
                    val rawInt = if (spec.scaleFactor > 0.0 && spec.scaleFactor != 1.0) (v * spec.scaleFactor).roundToInt() else v.roundToInt()
                    buildJsonObject { put(key, rawInt) }
                }
                spec.dataType == "string" && strParam != null -> {
                    if (spec.enumValues.isNotEmpty() && spec.enumValues.none { it.equals(strParam, true) }) return null
                    buildJsonObject { put(key, strParam) }
                }
                else -> null
            }
        }
    }
}
