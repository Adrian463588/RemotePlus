package com.remoteplus.core.ai

import com.remoteplus.core.model.DeviceCategory
import com.remoteplus.core.model.DeviceGroup
import com.remoteplus.core.model.PairedDevice
import com.remoteplus.core.model.SmartDevice
import java.time.DayOfWeek
import java.time.LocalTime
import java.time.ZonedDateTime
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

data class DeterministicRouteOutcome(
    val replyText: String,
    val toolResult: ToolExecutionResult,
    val requiresClarification: Boolean = false,
)

/**
 * Bilingual (Indonesian & English) deterministic intent router for direct device commands, queries,
 * and schedule proposals. Complex open-ended reasoning falls through to Local Gemma (`null`).
 */
class AssistantIntentRouter(
    private val executor: RemoteToolExecutor,
    private val nowProvider: () -> ZonedDateTime = { ZonedDateTime.now() },
) {
    private sealed class ResolvedTarget {
        data class SingleIr(val device: PairedDevice) : ResolvedTarget()
        data class SingleIot(val device: SmartDevice) : ResolvedTarget()
        data class SingleGroup(val group: DeviceGroup) : ResolvedTarget()
        data class Ambiguous(val options: List<String>) : ResolvedTarget()
        data object None : ResolvedTarget()
    }

    suspend fun tryHandle(
        prompt: String,
        irDevices: List<PairedDevice>,
        iotDevices: List<SmartDevice>,
        groups: List<DeviceGroup>,
        isIdPreferred: Boolean = detectIndonesian(prompt),
    ): DeterministicRouteOutcome? {
        val trimmed = prompt.trim()
        if (trimmed.isEmpty()) return null
        val lower = trimmed.lowercase()

        // Complex analytical questions go to the local LLM.
        if (Regex("""\b(kenapa|mengapa|bagaimana|jelaskan|why|how|explain|compare|bandingkan|saran|rekomendasi|recommend)\b""").containsMatchIn(lower)) {
            return null
        }

        // Direct device list queries.
        if (Regex("""\b(daftar perangkat|list all saved devices|list devices|semua perangkat|perangkat tersimpan|apa saja perangkat)\b""")
                .containsMatchIn(lower)
        ) {
            val res = executor.executeListDevices("{}")
            return DeterministicRouteOutcome(replyText = res.message, toolResult = res)
        }

        // Energy monitoring queries.
        if (Regex("""\b(cek daya|check power|daya|watt|konsumsi|kwh|biaya listrik|energy usage|power usage)\b""").containsMatchIn(lower)) {
            val resolved = resolveTarget(lower, irDevices, iotDevices, groups)
            if (resolved is ResolvedTarget.Ambiguous) {
                return ambiguousOutcome(resolved.options, isIdPreferred)
            }
            val argsJson = when (resolved) {
                is ResolvedTarget.SingleIot -> buildJsonObject { put("device_id", "iot:${resolved.device.id}") }.toString()
                is ResolvedTarget.SingleGroup -> buildJsonObject { put("device_id", "group:${resolved.group.id}") }.toString()
                else -> "{}"
            }
            val res = if (lower.contains("kwh") || lower.contains("biaya") || lower.contains("konsumsi") || lower.contains("energy") || lower.contains("cost")) {
                executor.executeGetEnergyUsage(argsJson)
            } else {
                executor.executeGetCurrentPower(argsJson)
            }
            return DeterministicRouteOutcome(replyText = res.message, toolResult = res)
        }

        // Saved schedule & automation list queries (before schedule creation).
        if (Regex("""\b(daftar jadwal|cek jadwal|lihat jadwal|jadwal saya|list schedules?|show schedules?|my schedules?|saved schedules?|active automations?)\b""")
                .containsMatchIn(lower)
        ) {
            val res = executor.executeGetSchedules("{}")
            val msg = when {
                res.status == "EMPTY" && isIdPreferred -> "Belum ada jadwal atau otomasi tersimpan."
                res.status == "EMPTY" -> "No saved schedules or automations yet."
                isIdPreferred -> "Jadwal tersimpan: ${res.message}"
                else -> "Saved schedules: ${res.message}"
            }
            return DeterministicRouteOutcome(
                replyText = msg,
                toolResult = res.copy(
                    message = msg,
                    navigationRoute = "smart",
                    navigationLabel = if (isIdPreferred) "Buka Smart" else "Open Smart",
                ),
            )
        }

        // Schedule creation / timed actions ("nyalakan lampu jam 7 malam").
        if (hasScheduleCue(lower)) {
            return handleScheduleIntent(lower, irDevices, iotDevices, groups, isIdPreferred)
        }

        // Direct power / AC / TV / IoT control commands.
        return handleControlIntent(lower, irDevices, iotDevices, groups, isIdPreferred)
    }

    private suspend fun handleScheduleIntent(
        lower: String,
        irDevices: List<PairedDevice>,
        iotDevices: List<SmartDevice>,
        groups: List<DeviceGroup>,
        isId: Boolean,
    ): DeterministicRouteOutcome? {
        val parsedAction = parsePowerVerb(lower) ?: "ON"
        val resolved = resolveTarget(lower, irDevices, iotDevices, groups)
        if (resolved is ResolvedTarget.Ambiguous) {
            return ambiguousOutcome(resolved.options, isId)
        }
        val (targetId, targetLabel) = when (resolved) {
            is ResolvedTarget.SingleIot -> "iot:${resolved.device.id}" to resolved.device.name
            is ResolvedTarget.SingleIr -> "ir:${resolved.device.id}" to resolved.device.name
            is ResolvedTarget.SingleGroup -> "group:${resolved.group.id}" to resolved.group.name
            ResolvedTarget.None -> return null
            is ResolvedTarget.Ambiguous -> return ambiguousOutcome(resolved.options, isId)
        }

        val timeParse = parseTimeExpression(lower) ?: return null
        if (timeParse.ambiguousAmPm != null) {
            val h12 = timeParse.ambiguousAmPm
            val morningLabel = if (isId) "%02d.00 (Pagi)".format(if (h12 == 12) 0 else h12) else "$h12:00 AM"
            val eveningLabel = if (isId) "%02d.00 (Malam)".format(if (h12 == 12) 12 else h12 + 12) else "$h12:00 PM"
            val msg = if (isId) {
                "Jam $h12 pagi (%02d.00) atau malam (%02d.00) untuk $targetLabel?".format(if (h12 == 12) 0 else h12, if (h12 == 12) 12 else h12 + 12)
            } else {
                "Did you mean $h12:00 AM or $h12:00 PM for $targetLabel?"
            }
            return DeterministicRouteOutcome(
                replyText = msg,
                toolResult = ToolExecutionResult(
                    status = "CLARIFICATION_REQUIRED",
                    message = msg,
                    deviceName = targetLabel,
                    candidateNames = listOf(morningLabel, eveningLabel),
                    disambiguationOptions = listOf(morningLabel, eveningLabel),
                ),
                requiresClarification = true,
            )
        }

        val now = nowProvider()
        val everyDay = Regex("""\b(setiap hari|tiap hari|every day|daily)\b""").containsMatchIn(lower)
        val explicitTomorrow = Regex("""\b(besok|tomorrow)\b""").containsMatchIn(lower)
        val localTime = LocalTime.of(timeParse.hour24, timeParse.minute)

        val targetDate = when {
            explicitTomorrow -> now.toLocalDate().plusDays(1)
            else -> {
                val todayCandidate = ZonedDateTime.of(now.toLocalDate(), localTime, now.zone)
                if (todayCandidate.isAfter(now)) now.toLocalDate() else now.toLocalDate().plusDays(1)
            }
        }
        val mask = if (everyDay) 127 else (1 shl (targetDate.dayOfWeek.value - 1))
        val actionWord = if (parsedAction == "ON") {
            if (isId) "Nyalakan" else "Turn on"
        } else {
            if (isId) "Matikan" else "Turn off"
        }
        val ruleName = "$targetLabel · $actionWord"

        val paramsJson = buildJsonObject {
            put("device_id", targetId)
            put("action", parsedAction)
            put("hour", timeParse.hour24)
            put("minute", timeParse.minute)
            put("days_of_week_mask", mask)
            put("is_one_time", !everyDay)
            if (!everyDay) put("target_date_iso", targetDate.toString())
            put("timezone_id", now.zone.id)
            put("name", ruleName)
        }.toString()

        val result = executor.executeProposeAutomation(paramsJson, isSchedule = true)
        val timeFormatted = if (isId) "%02d.%02d".format(timeParse.hour24, timeParse.minute) else "%02d:%02d".format(timeParse.hour24, timeParse.minute)
        val dayText = when {
            everyDay -> if (isId) "Setiap hari" else "Every day"
            targetDate == now.toLocalDate() -> if (isId) "Hari ini · Sekali" else "Today · Once"
            else -> if (isId) "Besok · Sekali" else "Tomorrow · Once"
        }
        val reply = if (isId) {
            "Pratinjau jadwal siap: $actionWord $targetLabel pukul $timeFormatted ($dayText)."
        } else {
            "Schedule preview ready: $actionWord $targetLabel at $timeFormatted ($dayText)."
        }
        return DeterministicRouteOutcome(replyText = reply, toolResult = result)
    }

    private suspend fun handleControlIntent(
        lower: String,
        irDevices: List<PairedDevice>,
        iotDevices: List<SmartDevice>,
        groups: List<DeviceGroup>,
        isId: Boolean,
    ): DeterministicRouteOutcome? {
        val ecoIntent = parseAcEco(lower)
        val swingIntent = parseAcSwing(lower)
        val quietIntent = parseOnOffFeature(lower, listOf("quiet", "hening"))
        val turboIntent = parseOnOffFeature(lower, listOf("turbo", "jet"))
        val sleepIntent = parseOnOffFeature(lower, listOf("sleep", "mode tidur"))
        val hasFeatureSubToggle = ecoIntent != null || swingIntent != null ||
            quietIntent != null || turboIntent != null || sleepIntent != null
        val catHint = extractCategoryHint(lower)
        val hasDeviceHint = catHint != null ||
            irDevices.any { matchesDeviceNameOrBrand(lower, it, catHint) } ||
            iotDevices.any { matchesDeviceNameTokens(lower, it.name) } ||
            groups.any { matchesDeviceNameTokens(lower, it.name) }
        val powerVerb = parsePowerVerb(lower, allowBareOnOff = hasDeviceHint && !hasFeatureSubToggle)
        val hasAcHint = catHint == "AC" || irDevices.any { it.category == DeviceCategory.AC && matchesDeviceNameOrBrand(lower, it, catHint) }
        val tempVal = parseTemperature(lower, allowBareAcNumber = hasAcHint && !hasScheduleCue(lower))
        val tempDeltaVal = if (tempVal == null) parseTempDelta(lower) else null
        val modeVal = parseAcMode(lower)
        val fanVal = parseAcFan(lower)
        val brightnessVal = parseBrightness(lower)
        val muteIntent = Regex("""\b(mute|bisukan|senyap)\b""").containsMatchIn(lower)
        val volUp = Regex("""\b(volume up|vol up|naikkan volume|besarkan suara)\b""").containsMatchIn(lower)
        val volDown = Regex("""\b(volume down|vol down|turunkan volume|kecilkan suara)\b""").containsMatchIn(lower)

        val hasAnyControlIntent = powerVerb != null || tempVal != null || tempDeltaVal != null || modeVal != null ||
            fanVal != null || hasFeatureSubToggle ||
            brightnessVal != null || muteIntent || volUp || volDown
        if (!hasAnyControlIntent) return null

        val resolved = resolveTarget(lower, irDevices, iotDevices, groups)
        if (resolved is ResolvedTarget.Ambiguous) {
            return ambiguousOutcome(resolved.options, isId)
        }

        if (resolved is ResolvedTarget.None) {
            // Explicit command mentioning an unknown target should not silently fall back into hallucinated LLM action.
            if (catHint != null) {
                val msg = if (isId) {
                    "Perangkat yang dimaksud belum tersimpan. Tambahkan lewat Tambah Perangkat terlebih dahulu."
                } else {
                    "No matching saved device was found. Add it first via Add Device."
                }
                return DeterministicRouteOutcome(
                    replyText = msg,
                    toolResult = ToolExecutionResult("DEVICE_NOT_FOUND", msg, navigationRoute = "add_device", navigationLabel = if (isId) "Tambah perangkat" else "Add device"),
                )
            }
            return null
        }

        val (targetId, targetName, targetRoom) = when (resolved) {
            is ResolvedTarget.SingleIr -> Triple("ir:${resolved.device.id}", resolved.device.name, resolved.device.room)
            is ResolvedTarget.SingleIot -> Triple("iot:${resolved.device.id}", resolved.device.name, resolved.device.room)
            is ResolvedTarget.SingleGroup -> Triple("group:${resolved.group.id}", resolved.group.name, resolved.group.roomName)
        }

        if (resolved is ResolvedTarget.SingleIr && resolved.device.category != DeviceCategory.AC && (muteIntent || volUp || volDown)) {
            val tvJson = buildJsonObject {
                put("device_id", targetId)
                when {
                    muteIntent -> {
                        put("direction", "mute")
                        put("mute", true)
                    }
                    volUp -> put("direction", "up")
                    else -> put("direction", "down")
                }
            }.toString()
            val res = executor.executeSetTvVolume(tvJson)
            val (enSummary, idSummary) = when {
                muteIntent -> "Muting $targetName" to "Membisukan $targetName"
                volUp -> "Increasing $targetName volume" to "Menaikkan volume $targetName"
                else -> "Decreasing $targetName volume" to "Menurunkan volume $targetName"
            }
            return DeterministicRouteOutcome(
                replyText = formatLocalizedDispatchReply(res, targetName, targetRoom, enSummary, idSummary, isId),
                toolResult = res,
            )
        }

        val controlJson = buildJsonObject {
            put("device_id", targetId)
            when (powerVerb) {
                "ON" -> {
                    put("action", "power_on")
                    put("power_on", true)
                }
                "OFF" -> {
                    put("action", "power_off")
                    put("power_on", false)
                }
            }
            tempVal?.let { put("temp_c", it) }
            tempDeltaVal?.let { put("temp_delta", it) }
            modeVal?.let { put("mode", it) }
            fanVal?.let { put("fan_speed", it) }
            swingIntent?.let { put("swing_v", it) }
            quietIntent?.let { put("quiet", it) }
            turboIntent?.let { put("turbo", it) }
            sleepIntent?.let { put("sleep", it) }
            brightnessVal?.let { put("brightness_pct", it) }
            if (ecoIntent != null) {
                put("eco", ecoIntent.first)
                ecoIntent.second?.let { put("eco_level_pct", it) }
            }
        }.toString()

        val result = executor.executeControlDevice(controlJson)
        val (enSummary, idSummary) = summarizeControlAction(
            targetName = targetName,
            powerVerb = powerVerb,
            tempVal = tempVal,
            tempDeltaVal = tempDeltaVal,
            modeVal = modeVal,
            fanVal = fanVal,
            ecoIntent = ecoIntent,
            swingIntent = swingIntent,
            quietIntent = quietIntent,
            turboIntent = turboIntent,
            sleepIntent = sleepIntent,
        )
        return DeterministicRouteOutcome(
            replyText = formatLocalizedDispatchReply(result, targetName, targetRoom, enSummary, idSummary, isId),
            toolResult = result,
            requiresClarification = result.status == "CLARIFICATION_REQUIRED",
        )
    }

    private fun resolveTarget(
        lower: String,
        irDevices: List<PairedDevice>,
        iotDevices: List<SmartDevice>,
        groups: List<DeviceGroup>,
    ): ResolvedTarget {
        val catHint = extractCategoryHint(lower)
        val compactLower = normalizeSpace(lower)

        // Collect all rooms dynamically present in user's saved home.
        val knownRooms = (irDevices.map { it.room } + iotDevices.map { it.room } + groups.map { it.roomName })
            .map { it.trim().lowercase() }
            .filter { it.isNotEmpty() }
            .distinct()
        val explicitQualifiers = EXPLICIT_ROOM_QUALIFIER_REGEX.findAll(lower).map { it.value }.toList()
        val knownLocations = (knownRooms +
            irDevices.map { it.name.lowercase() } +
            iotDevices.map { it.name.lowercase() } +
            groups.map { it.name.lowercase() })
            .filter { it.isNotBlank() }
        val hasUnknownRoom = explicitQualifiers.any { q ->
            val compactQ = normalizeSpace(q)
            knownLocations.none { loc ->
                val compactLoc = normalizeSpace(loc)
                loc == q || loc.contains(q) || compactLoc == compactQ || compactLoc.contains(compactQ) ||
                    (loc.length >= 4 && q == "ruang $loc")
            }
        }
        val roomMentioned = if (hasUnknownRoom) {
            null
        } else {
            knownRooms.filter { r ->
                val compactRoom = normalizeSpace(r)
                lower.contains(r) || (compactRoom.length >= 4 && compactLower.contains(compactRoom))
            }.maxByOrNull { it.length }
        }

        // Direct exact or token-bag device/group name match wins first.
        val exactGroups = groups.filter { g -> matchesDeviceNameTokens(lower, g.name) }
        if (exactGroups.size == 1 && !hasUnknownRoom &&
            irDevices.none { matchesDeviceNameOrBrand(lower, it, catHint) } &&
            iotDevices.none { matchesDeviceNameTokens(lower, it.name) }
        ) {
            return ResolvedTarget.SingleGroup(exactGroups.single())
        }

        val nameMatchedIr = if (hasUnknownRoom) {
            emptyList()
        } else {
            irDevices.filter { d -> matchesDeviceNameOrBrand(lower, d, catHint) }
        }
        val nameMatchedIot = if (hasUnknownRoom) {
            emptyList()
        } else {
            iotDevices.filter { d -> matchesDeviceNameTokens(lower, d.name) }
        }
        val combinedNameCount = nameMatchedIr.size + nameMatchedIot.size
        if (combinedNameCount == 1) {
            return if (nameMatchedIr.size == 1) ResolvedTarget.SingleIr(nameMatchedIr.single()) else ResolvedTarget.SingleIot(nameMatchedIot.single())
        }
        if (combinedNameCount > 1) {
            val roomFilteredIr = if (roomMentioned != null) nameMatchedIr.filter { it.room.trim().lowercase() == roomMentioned } else nameMatchedIr
            val roomFilteredIot = if (roomMentioned != null) nameMatchedIot.filter { it.room.trim().lowercase() == roomMentioned } else nameMatchedIot
            if (roomFilteredIr.size + roomFilteredIot.size == 1) {
                return if (roomFilteredIr.size == 1) ResolvedTarget.SingleIr(roomFilteredIr.single()) else ResolvedTarget.SingleIot(roomFilteredIot.single())
            }
            return ResolvedTarget.Ambiguous(
                (nameMatchedIot.map { "${it.name} (${it.room})" } + nameMatchedIr.map { "${it.name} (${it.room})" }).distinct(),
            )
        }

        // Category + optional room match fallback (e.g., "nyalakan lampu" -> "Lampu Kamar", "nyalakan ac" -> single AC).
        if (hasUnknownRoom) {
            return ResolvedTarget.None
        }
        if (catHint != null) {
            val catIr = irDevices.filter { matchesCategory(it.category, catHint) && (roomMentioned == null || it.room.trim().lowercase() == roomMentioned) }
            val catIot = iotDevices.filter { matchesCategory(it.category, catHint) && (roomMentioned == null || it.room.trim().lowercase() == roomMentioned) }
            val catTotal = catIr.size + catIot.size
            if (catTotal == 1) {
                return if (catIr.size == 1) ResolvedTarget.SingleIr(catIr.single()) else ResolvedTarget.SingleIot(catIot.single())
            }
            if (catTotal > 1) {
                return ResolvedTarget.Ambiguous(
                    (catIot.map { "${it.name} (${it.room})" } + catIr.map { "${it.name} (${it.room})" }).distinct(),
                )
            }
        }
        return ResolvedTarget.None
    }

    private fun normalizeSpace(text: String): String =
        text.trim().lowercase().replace(Regex("\\s+"), "")

    private fun matchesDeviceNameTokens(lower: String, name: String): Boolean {
        val cleanName = name.trim().lowercase()
        if (cleanName.isBlank()) return false
        if (lower.contains(cleanName)) return true
        val tokens = cleanName.split(Regex("\\s+")).filter { it.length >= 2 }
        if (tokens.size < 2) return false
        val promptWords = Regex("[a-z0-9]+").findAll(lower).map { it.value }.toSet()
        return tokens.all { it in promptWords }
    }

    private fun matchesDeviceNameOrBrand(lower: String, device: PairedDevice, catHint: String?): Boolean {
        if (matchesDeviceNameTokens(lower, device.name)) return true
        val b = device.brand.trim().lowercase()
        return b.isNotBlank() && Regex("""\b${Regex.escape(b)}\b""").containsMatchIn(lower) &&
            (catHint == null || matchesCategory(device.category, catHint))
    }

    private fun extractCategoryHint(lower: String): String? = when {
        Regex("""\b(ac|air conditioner|pendingin)\b""").containsMatchIn(lower) -> "AC"
        Regex("""\b(lampu|lamp|bulb|bohlam)\b""").containsMatchIn(lower) -> "LIGHT"
        Regex("""\b(tv|televisi|television)\b""").containsMatchIn(lower) -> "TV"
        Regex("""\b(pompa|pump|colokan|stopkontak|plug|sakelar|switch)\b""").containsMatchIn(lower) -> "PLUG"
        Regex("""\b(kipas|fan)\b""").containsMatchIn(lower) -> "FAN"
        else -> null
    }

    private fun matchesCategory(category: DeviceCategory, hint: String): Boolean = when (hint) {
        "AC" -> category == DeviceCategory.AC
        "LIGHT" -> category == DeviceCategory.SMART_BULB || category == DeviceCategory.LIGHTING || category == DeviceCategory.SMART_SWITCH
        "TV" -> category == DeviceCategory.TV || category == DeviceCategory.SET_TOP_BOX
        "PLUG" -> category == DeviceCategory.SMART_PLUG || category == DeviceCategory.SMART_PUMP || category == DeviceCategory.SMART_SWITCH
        "FAN" -> category == DeviceCategory.FAN || category == DeviceCategory.AIR_PURIFIER
        else -> false
    }

    private fun ambiguousOutcome(options: List<String>, isId: Boolean): DeterministicRouteOutcome {
        val msg = if (isId) {
            "Ada beberapa perangkat yang cocok. Pilih salah satu:"
        } else {
            "Multiple saved devices match. Please choose one:"
        }
        return DeterministicRouteOutcome(
            replyText = msg,
            toolResult = ToolExecutionResult(
                status = "CLARIFICATION_REQUIRED",
                message = msg,
                candidateNames = options,
                disambiguationOptions = options,
            ),
            requiresClarification = true,
        )
    }

    private fun summarizeControlAction(
        targetName: String,
        powerVerb: String?,
        tempVal: Int?,
        tempDeltaVal: Int?,
        modeVal: String?,
        fanVal: String?,
        ecoIntent: Pair<Boolean, Int?>?,
        swingIntent: Boolean?,
        quietIntent: Boolean?,
        turboIntent: Boolean?,
        sleepIntent: Boolean?,
    ): Pair<String, String> = when {
        powerVerb == "OFF" -> "Turning off $targetName" to "Mematikan $targetName"
        powerVerb == "ON" && tempVal == null && modeVal == null -> "Turning on $targetName" to "Menyalakan $targetName"
        tempVal != null -> "Setting $targetName to ${tempVal}°C" to "Mengatur $targetName ke ${tempVal}°C"
        tempDeltaVal != null -> (
            if (tempDeltaVal > 0) "Raising $targetName temperature" else "Lowering $targetName temperature"
            ) to (
            if (tempDeltaVal > 0) "Menaikkan suhu $targetName" else "Menurunkan suhu $targetName"
            )
        ecoIntent != null -> when {
            !ecoIntent.first -> "Turning off Eco mode on $targetName" to "Menonaktifkan hemat energi $targetName"
            ecoIntent.second != null && ecoIntent.second!! > 0 ->
                "Setting $targetName to Eco ${ecoIntent.second}%" to "Mengatur $targetName ke hemat energi ${ecoIntent.second}%"
            else -> "Turning on Eco mode on $targetName" to "Mengaktifkan hemat energi $targetName"
        }
        modeVal != null -> {
            val lbl = modeVal.lowercase().replaceFirstChar { it.uppercase() }
            "Setting $targetName mode to $lbl" to "Mengatur mode $targetName ke $lbl"
        }
        fanVal != null -> {
            val lbl = fanVal.lowercase().replaceFirstChar { it.uppercase() }
            "Setting $targetName fan to $lbl" to "Mengatur kipas $targetName ke $lbl"
        }
        swingIntent != null -> (
            if (swingIntent) "Turning on swing on $targetName" else "Turning off swing on $targetName"
            ) to (
            if (swingIntent) "Mengaktifkan ayun $targetName" else "Menonaktifkan ayun $targetName"
            )
        quietIntent != null -> (
            if (quietIntent) "Turning on quiet mode on $targetName" else "Turning off quiet mode on $targetName"
            ) to (
            if (quietIntent) "Mengaktifkan mode hening $targetName" else "Menonaktifkan mode hening $targetName"
            )
        turboIntent != null -> (
            if (turboIntent) "Turning on turbo mode on $targetName" else "Turning off turbo mode on $targetName"
            ) to (
            if (turboIntent) "Mengaktifkan mode turbo $targetName" else "Menonaktifkan mode turbo $targetName"
            )
        sleepIntent != null -> (
            if (sleepIntent) "Turning on sleep mode on $targetName" else "Turning off sleep mode on $targetName"
            ) to (
            if (sleepIntent) "Mengaktifkan mode tidur $targetName" else "Menonaktifkan mode tidur $targetName"
            )
        else -> "Updating $targetName" to "Mengatur $targetName"
    }

    private fun formatLocalizedDispatchReply(
        res: ToolExecutionResult,
        targetName: String,
        targetRoom: String,
        actionSummaryEn: String,
        actionSummaryId: String,
        isId: Boolean,
    ): String {
        val roomClean = targetRoom.trim()
        return when (res.status) {
            "DISPATCHED" -> if (res.receiptStatus == "SENT_UNVERIFIED") {
                if (isId) {
                    val where = if (roomClean.isNotBlank()) " di $roomClean" else ""
                    "$actionSummaryId$where — sinyal inframerah terkirim."
                } else {
                    val where = if (roomClean.isNotBlank()) " in $roomClean" else ""
                    "$actionSummaryEn$where — infrared signal sent."
                }
            } else {
                res.message
            }
            "LOCKED" -> if (isId) {
                "${res.deviceName ?: targetName} sedang dikunci Child Lock. Buka kunci dulu di pengaturan perangkat."
            } else {
                res.message
            }
            "INVALID_PARAMETERS" -> if (isId) {
                "Pengaturan di luar rentang yang didukung perangkat (${res.message})."
            } else {
                res.message
            }
            else -> res.message
        }
    }

    private fun hasScheduleCue(lower: String): Boolean =
        Regex("""\b(jam|pukul|besok|tomorrow|setiap hari|tiap hari|every day|jadwal|jadwalkan|schedule|otomatis)\b""")
            .containsMatchIn(lower) ||
            Regex("""\b\d{1,2}[:.]\d{2}\b""").containsMatchIn(lower) ||
            Regex("""\bat\s+\d{1,2}\b""").containsMatchIn(lower)

    private fun parsePowerVerb(lower: String, allowBareOnOff: Boolean = false): String? = when {
        Regex("""\b(matikan|matiin|padamkan|padamin|nonaktifkan|turn off|switch off|power off|shut down)\b""").containsMatchIn(lower) -> "OFF"
        Regex("""\b(nyalakan|nyalain|hidupkan|idupin|aktifkan|turn on|switch on|power on)\b""").containsMatchIn(lower) -> "ON"
        allowBareOnOff && Regex("""\boff\b""").containsMatchIn(lower) -> "OFF"
        allowBareOnOff && Regex("""\bon\b""").containsMatchIn(lower) -> "ON"
        else -> null
    }

    private fun parseTemperature(lower: String, allowBareAcNumber: Boolean = false): Int? {
        Regex("""(?:suhu|temp|ke|to)?\s*(\d{1,2})\s*(?:°c|°|c\b|derajat|deg(?:ree)?s?)\b""").find(lower)?.let {
            return it.groupValues[1].toIntOrNull()
        }
        Regex("""\b(?:suhu|temp|atur|set)\s+(?:ke\s+|to\s+)?(\d{1,2})\b""").find(lower)?.let {
            return it.groupValues[1].toIntOrNull()
        }
        if (allowBareAcNumber) {
            Regex("""\b(1[6-9]|2[0-9]|30)\b(?!\s*%)""").find(lower)?.let {
                return it.groupValues[1].toIntOrNull()
            }
        }
        return null
    }

    private fun parseTempDelta(lower: String): Int? = when {
        Regex("""\b(naikkan suhu|naikin suhu|tingkatkan suhu|hangatkan|panaskan|raise.*temperature|increase.*temperature|temp up|warmer|hotter)\b""")
            .containsMatchIn(lower) -> 1
        Regex("""\b(turunkan suhu|turunin suhu|dinginkan|sejukkan|rendahkan suhu|lower.*temperature|decrease.*temperature|reduce.*temperature|temp down|cooler|colder)\b""")
            .containsMatchIn(lower) -> -1
        else -> null
    }

    private fun parseAcMode(lower: String): String? = when {
        Regex("""\b(mode\s+cool|cool|dingin|sejuk)\b""").containsMatchIn(lower) -> "COOL"
        Regex("""\b(mode\s+dry|dry|kering|dehumidify)\b""").containsMatchIn(lower) -> "DRY"
        Regex("""\b(mode\s+fan|mode\s+kipas)\b""").containsMatchIn(lower) -> "FAN"
        Regex("""\b(mode\s+heat|heat|panas)\b""").containsMatchIn(lower) -> "HEAT"
        Regex("""\b(mode\s+auto|auto)\b""").containsMatchIn(lower) -> "AUTO"
        else -> null
    }

    private fun parseAcFan(lower: String): String? = when {
        Regex("""\b(kipas\s+rendah|kipas\s+pelan|fan\s+low|low\s+fan)\b""").containsMatchIn(lower) -> "LOW"
        Regex("""\b(kipas\s+sedang|fan\s+medium|medium\s+fan)\b""").containsMatchIn(lower) -> "MEDIUM"
        Regex("""\b(kipas\s+tinggi|kipas\s+kencang|fan\s+high|high\s+fan)\b""").containsMatchIn(lower) -> "HIGH"
        Regex("""\b(kipas\s+otomatis|fan\s+auto|auto\s+fan)\b""").containsMatchIn(lower) -> "AUTO"
        else -> null
    }

    private fun parseAcEco(lower: String): Pair<Boolean, Int?>? {
        if (!Regex("""\b(eco|hemat energi|energy control|e-?saver)\b""").containsMatchIn(lower)) return null
        val turnOff = Regex("""\b(matikan|nonaktifkan|off|disable|turn off)\b""").containsMatchIn(lower)
        if (turnOff) return false to 0
        val pct = Regex("""\b(80|60|40)\s*%?""").find(lower)?.groupValues?.get(1)?.toIntOrNull()
        return true to pct
    }

    private fun parseAcSwing(lower: String): Boolean? {
        if (!Regex("""\b(swing|ayun)\b""").containsMatchIn(lower)) return null
        return !Regex("""\b(matikan|nonaktifkan|off|stop)\b""").containsMatchIn(lower)
    }

    private fun parseOnOffFeature(lower: String, tokens: List<String>): Boolean? {
        if (tokens.none { Regex("""\b${Regex.escape(it)}\b""").containsMatchIn(lower) }) return null
        return !Regex("""\b(matikan|nonaktifkan|off|disable)\b""").containsMatchIn(lower)
    }

    private fun parseBrightness(lower: String): Int? {
        val hasBrightnessWord = Regex("""\b(kecerahan|brightness|terang|dim|redup)\b""").containsMatchIn(lower)
        val hasLightWithPercent = Regex("""\b(lampu|lamp|bulb|bohlam)\b""").containsMatchIn(lower) &&
            Regex("""\b(\d{1,3})\s*%""").containsMatchIn(lower)
        if (!hasBrightnessWord && !hasLightWithPercent) return null
        val pctMatch = Regex("""\b(\d{1,3})\s*%""").find(lower) ?: Regex("""\b(\d{1,3})\b""").find(lower)
        return pctMatch?.groupValues?.get(1)?.toIntOrNull()?.coerceIn(1, 100)
    }

    private data class TimeParseResult(
        val hour24: Int,
        val minute: Int,
        val ambiguousAmPm: Int? = null,
    )

    private fun parseTimeExpression(lower: String): TimeParseResult? {
        val matches = Regex(
            """(?:jam|pukul|at)?\s*\b(\d{1,2})(?:[:.](\d{2}))?\s*(pagi|siang|sore|malam|am|pm)?\b""",
        ).findAll(lower).filter { match ->
            val prefix = lower.substring(0, match.range.first).trimEnd()
            prefix.endsWith("jam") || prefix.endsWith("pukul") || prefix.endsWith("at") ||
                match.value.contains("jam") || match.value.contains("pukul") || match.value.contains("at") ||
                match.groupValues[2].isNotEmpty() || match.groupValues[3].isNotEmpty()
        }.mapNotNull { m ->
            val rawHour = m.groupValues[1].toIntOrNull() ?: return@mapNotNull null
            if (rawHour > 23) return@mapNotNull null
            val minute = m.groupValues[2].toIntOrNull()?.coerceIn(0, 59) ?: 0
            val mer = m.groupValues[3].lowercase()
            val explicit24 = rawHour >= 13 || rawHour == 0
            when {
                explicit24 -> TimeParseResult(rawHour, minute)
                mer.isEmpty() -> if (rawHour in 1..12) TimeParseResult(rawHour, minute, ambiguousAmPm = rawHour) else null
                else -> {
                    val hour24 = when (mer) {
                        "pagi", "am" -> if (rawHour == 12) 0 else rawHour
                        "siang" -> when (rawHour) {
                            12 -> 12
                            in 1..4 -> rawHour + 12
                            else -> rawHour
                        }
                        "sore", "malam", "pm" -> when {
                            mer == "malam" && rawHour == 12 -> 0
                            rawHour == 12 -> 12
                            else -> rawHour + 12
                        }
                        else -> rawHour
                    }.coerceIn(0, 23)
                    TimeParseResult(hour24, minute)
                }
            }
        }.toList()

        // Prefer an unambiguous explicit time (e.g. "19:00") over an ambiguous one if both appear.
        return matches.firstOrNull { it.ambiguousAmPm == null } ?: matches.firstOrNull()
    }

    private fun detectIndonesian(prompt: String): Boolean {
        val lower = prompt.lowercase()
        return Regex("""\b(nyalakan|nyalain|matikan|matiin|hidupkan|idupin|atur|suhu|lampu|kamar|jam|pagi|malam|sore|siang|hemat|daya|daftar|perangkat|cek|tolong|dingin|kipas)\b""")
            .containsMatchIn(lower)
    }

    private companion object {
        val EXPLICIT_ROOM_QUALIFIER_REGEX = Regex(
            """\b(garasi|garage|kantor|office|guestroom|guest room|ruang makan|dining room|dapur|kitchen|kamar mandi|bathroom|toilet|restroom|balkon|balcony|patio|gudang|basement|loteng|attic|studio|musala|mushola|teras|terrace|halaman|garden|yard|ruang kerja|study room|kamar tamu|ruang keluarga|family room|living room|ruang tamu)\b""",
        )
    }
}
