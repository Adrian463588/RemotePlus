package com.remoteplus.core.iot.automation

import com.remoteplus.core.database.SmartHomeRepository
import com.remoteplus.core.iot.transport.UniversalDeviceDispatcher
import com.remoteplus.core.model.AutomationAction
import com.remoteplus.core.model.AutomationCondition
import com.remoteplus.core.model.AutomationConditionType
import com.remoteplus.core.model.AutomationRule
import com.remoteplus.core.model.AutomationRuleType
import com.remoteplus.core.model.CommandSource
import com.remoteplus.core.model.ConditionLogic
import com.remoteplus.core.model.ExecutionLog
import com.remoteplus.core.model.MissedRunPolicy
import com.remoteplus.core.model.RemoteTimeouts
import com.remoteplus.core.model.SmartDevice
import com.remoteplus.core.model.SmartDeviceState
import com.remoteplus.core.model.StateConfirmationSource
import com.remoteplus.core.model.UniversalActionType
import com.remoteplus.core.model.UniversalCommand
import com.remoteplus.core.model.UniversalDispatchStatus
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs
import kotlin.random.Random
import kotlinx.coroutines.delay

/**
 * Deterministic automation and scene runner.
 * Enforces idempotency via unique `executionId`, `SKIP_STALE_ON` missed-run guard,
 * overcharge/power threshold hysteresis, cooldowns, and Child Lock respect through [UniversalDeviceDispatcher].
 */
class AutomationEngine(
    private val smartRepo: SmartHomeRepository,
    private val dispatcher: UniversalDeviceDispatcher,
    private val clockMs: () -> Long = System::currentTimeMillis,
) {
    private val lowPowerStartedAtMs = ConcurrentHashMap<Long, Long>()
    private val powerOnObservedAtMs = ConcurrentHashMap<Long, Long>()
    private val ruleLastTriggeredMs = ConcurrentHashMap<Long, Long>()

    suspend fun runScene(sceneId: Long, recursionDepth: Int = 0): List<String> {
        if (recursionDepth > MAX_SCENE_DEPTH) {
            return listOf("Scene recursion guard blocked nested chain (> $MAX_SCENE_DEPTH)")
        }
        val scene = smartRepo.getScene(sceneId) ?: return listOf("Scene not found")
        val now = clockMs()
        val execId = "scene-${scene.id}-$now-${UUID.randomUUID()}"
        val outcomes = mutableListOf<String>()
        for ((idx, action) in scene.actions.withIndex()) {
            outcomes += executeSingleAction(execId, idx, action, CommandSource.SCENE, now, recursionDepth)
        }
        smartRepo.saveScene(scene.copy(lastTriggeredEpochMs = now))
        smartRepo.recordExecutionLog(
            ExecutionLog(
                executionId = execId,
                source = CommandSource.SCENE.name,
                targetSummary = scene.name,
                actionSummary = "${scene.actions.size} step(s)",
                status = if (outcomes.any { it.contains("CONFIRMED") || it.contains("ACKNOWLEDGED") || it.contains("SENT_UNVERIFIED") || it.contains("EXECUTED") }) {
                    "EXECUTED"
                } else {
                    "BLOCKED_OR_FAILED"
                },
                detail = outcomes.joinToString("; "),
                timestampEpochMs = now,
            ),
        )
        return outcomes
    }

    suspend fun evaluateScheduleRule(
        rule: AutomationRule,
        scheduledTimeEpochMs: Long,
        nowEpochMs: Long = clockMs(),
    ): String {
        if (!rule.enabled) return "DISABLED"
        val zone = runCatching { ZoneId.of(rule.timezoneId) }.getOrDefault(ZoneId.systemDefault())
        val schedZdt = Instant.ofEpochMilli(scheduledTimeEpochMs).atZone(zone)
        val dayBit = 1 shl (schedZdt.dayOfWeek.value - 1)
        if ((rule.daysOfWeekMask and dayBit) == 0) return "SKIPPED_DAY_MASK"

        val executionId = "rule-${rule.id}-${schedZdt.toLocalDate()}-${rule.hour}-${rule.minute}"
        if (smartRepo.hasExecutionId(executionId)) return "DUPLICATE_SKIPPED"

        val lagMs = nowEpochMs - scheduledTimeEpochMs
        val hasPowerOn = rule.actions.any { it.action == UniversalActionType.POWER_ON }
        if (lagMs > MAX_ON_SCHEDULE_LAG_MS && rule.missedRunPolicy == MissedRunPolicy.SKIP_STALE_ON && hasPowerOn) {
            smartRepo.recordExecutionLog(
                ExecutionLog(
                    executionId = executionId,
                    source = CommandSource.AUTOMATION_SCHEDULE.name,
                    targetSummary = rule.name,
                    actionSummary = rule.ruleType.name,
                    status = "MISSED_SKIPPED",
                    detail = "Skipped stale POWER_ON (>15 min past ${rule.hour}:${"%02d".format(rule.minute)}).",
                    timestampEpochMs = nowEpochMs,
                ),
            )
            smartRepo.saveAutomationRule(rule.copy(lastRunEpochMs = nowEpochMs, lastOutcome = "Skipped stale ON"))
            return "MISSED_SKIPPED"
        }

        val lastRun = ruleLastTriggeredMs[rule.id] ?: rule.lastRunEpochMs
        if (lastRun > 0L && (nowEpochMs - lastRun) < rule.cooldownSeconds * 1000L) {
            return "COOLDOWN_SKIPPED"
        }

        if (rule.conditions.isNotEmpty() && !evaluateConditions(rule, nowEpochMs, zone)) {
            smartRepo.recordExecutionLog(
                ExecutionLog(
                    executionId = executionId,
                    source = CommandSource.AUTOMATION_SCHEDULE.name,
                    targetSummary = rule.name,
                    actionSummary = rule.ruleType.name,
                    status = "CONDITIONS_NOT_MET",
                    detail = "Skipped because ${rule.conditionLogic.labelEn} was false.",
                    timestampEpochMs = nowEpochMs,
                ),
            )
            smartRepo.saveAutomationRule(rule.copy(lastRunEpochMs = nowEpochMs, lastOutcome = "Conditions not met"))
            return "CONDITIONS_NOT_MET"
        }

        ruleLastTriggeredMs[rule.id] = nowEpochMs

        val details = mutableListOf<String>()
        var successCount = 0
        for ((idx, action) in rule.actions.withIndex()) {
            val outcome = executeSingleAction(executionId, idx, action, CommandSource.AUTOMATION_SCHEDULE, nowEpochMs, 0)
            if (outcome.contains("CONFIRMED") ||
                outcome.contains("ACKNOWLEDGED") ||
                outcome.contains("SENT_UNVERIFIED") ||
                outcome.contains("NOTIFIED") ||
                outcome.contains("DELAY") ||
                outcome.contains("SCENE_OK")
            ) {
                successCount++
            }
            details += outcome
        }

        val outcomeSummary = "$successCount/${rule.actions.size} succeeded (${details.joinToString(", ")})"
        smartRepo.recordExecutionLog(
            ExecutionLog(
                executionId = executionId,
                source = CommandSource.AUTOMATION_SCHEDULE.name,
                targetSummary = rule.name,
                actionSummary = rule.ruleType.name,
                status = if (successCount > 0) "EXECUTED" else "BLOCKED_OR_FAILED",
                detail = outcomeSummary,
                timestampEpochMs = nowEpochMs,
            ),
        )
        val isOneTime = rule.ruleType == AutomationRuleType.SCHEDULE && rule.triggerMetric?.startsWith("ONCE:") == true
        smartRepo.saveAutomationRule(
            rule.copy(
                enabled = rule.enabled && !isOneTime,
                lastRunEpochMs = nowEpochMs,
                lastOutcome = outcomeSummary,
            ),
        )
        return outcomeSummary
    }

    /**
     * Evaluates Overcharge Cutoff (`< thresholdW for >= durationMinutes`) and Overload Alert (`> thresholdW`).
     * Software cutoff is best-effort only and explicitly never replaces physical MCB/fuse protection.
     */
    suspend fun evaluateTelemetryTriggers(
        device: SmartDevice,
        state: SmartDeviceState,
        rules: List<AutomationRule>,
        nowEpochMs: Long = clockMs(),
    ): List<String> {
        val power = state.activePowerW ?: return emptyList()
        if (!state.online || state.powerOn != true) {
            lowPowerStartedAtMs.remove(device.id)
            powerOnObservedAtMs.remove(device.id)
            return emptyList()
        }
        val staleTelemetry = state.confirmationSource == StateConfirmationSource.STALE ||
            (state.lastSeenEpochMs > 0L && (nowEpochMs - state.lastSeenEpochMs) > RemoteTimeouts.TELEMETRY_STALE_MS)
        if (staleTelemetry) {
            lowPowerStartedAtMs.remove(device.id)
            return emptyList()
        }
        val onSinceMs = powerOnObservedAtMs.getOrPut(device.id) { nowEpochMs }
        val triggered = mutableListOf<String>()
        val targetId = device.universalId

        for (rule in rules) {
            if (!rule.enabled) continue
            val appliesToDevice = rule.actions.any { it.targetUniversalId == targetId }
            if (!appliesToDevice) continue

            if (rule.ruleType == AutomationRuleType.OVERCHARGE_CUTOFF) {
                val graceMin = rule.durationMinutes.coerceIn(0, 60)
                if ((nowEpochMs - onSinceMs) < graceMin * 60_000L) {
                    lowPowerStartedAtMs.remove(device.id)
                    continue
                }
                val threshold = rule.thresholdWatts ?: device.overchargeCutoffWatts ?: 3.0
                if (power < threshold) {
                    val startMs = lowPowerStartedAtMs.getOrPut(device.id) { nowEpochMs }
                    val elapsedMin = (nowEpochMs - startMs) / 60_000L
                    if (elapsedMin >= rule.belowWattsDurationMinutes.coerceAtLeast(1)) {
                        val execId = "overcharge-${rule.id}-${nowEpochMs / 60_000L}"
                        if (!smartRepo.hasExecutionId(execId)) {
                            val res = dispatcher.dispatch(
                                UniversalCommand(
                                    requestId = execId,
                                    targetUniversalId = targetId,
                                    action = UniversalActionType.POWER_OFF,
                                    source = CommandSource.AUTOMATION_SCHEDULE,
                                ),
                            )
                            smartRepo.recordExecutionLog(
                                ExecutionLog(
                                    executionId = execId,
                                    source = AutomationRuleType.OVERCHARGE_CUTOFF.name,
                                    targetSummary = device.name,
                                    actionSummary = "POWER_OFF (<$threshold W for ${rule.belowWattsDurationMinutes}m)",
                                    status = res.status.name,
                                    detail = res.message,
                                    timestampEpochMs = nowEpochMs,
                                ),
                            )
                            lowPowerStartedAtMs.remove(device.id)
                            triggered += "${rule.name}: ${res.status.name}"
                        }
                    }
                } else {
                    // Hysteresis reset once load climbs comfortably above cutoff threshold.
                    if (power > threshold + 1.0) {
                        lowPowerStartedAtMs.remove(device.id)
                    }
                }
            } else if (rule.ruleType == AutomationRuleType.POWER_THRESHOLD) {
                val maxW = rule.thresholdWatts ?: device.overloadThresholdWatts ?: continue
                if (power > maxW) {
                    val last = ruleLastTriggeredMs[rule.id] ?: 0L
                    if ((nowEpochMs - last) >= rule.cooldownSeconds * 1000L) {
                        ruleLastTriggeredMs[rule.id] = nowEpochMs
                        val execId = "overload-${rule.id}-$nowEpochMs"
                        val msg = "Measured ${"%.1f".format(power)} W exceeded threshold ${"%.1f".format(maxW)} W on ${device.name}."
                        smartRepo.recordExecutionLog(
                            ExecutionLog(
                                executionId = execId,
                                source = AutomationRuleType.POWER_THRESHOLD.name,
                                targetSummary = device.name,
                                actionSummary = "OVERLOAD_ALERT",
                                status = "ALERT",
                                detail = msg,
                                timestampEpochMs = nowEpochMs,
                            ),
                        )
                        triggered += msg
                    }
                }
            }
        }
        return triggered
    }

    private suspend fun executeSingleAction(
        execId: String,
        idx: Int,
        action: AutomationAction,
        source: CommandSource,
        nowEpochMs: Long,
        recursionDepth: Int,
    ): String {
        return when (action.action) {
            UniversalActionType.DELAY_SECONDS -> {
                val secs = (action.intParam ?: 5).coerceIn(1, 60)
                delay(secs * 1_000L)
                "DELAY:${secs}s"
            }
            UniversalActionType.SEND_LOCAL_NOTIFICATION -> {
                val note = action.strParam?.takeIf { it.isNotBlank() } ?: action.targetDisplayName
                smartRepo.recordExecutionLog(
                    ExecutionLog(
                        executionId = "$execId-notify-$idx",
                        source = source.name,
                        targetSummary = action.targetDisplayName,
                        actionSummary = "LOCAL_NOTIFICATION",
                        status = "NOTIFIED",
                        detail = note,
                        timestampEpochMs = nowEpochMs,
                    ),
                )
                "NOTIFIED:$note"
            }
            UniversalActionType.TRIGGER_SCENE -> {
                val sid = action.targetUniversalId.removePrefix("scene:").toLongOrNull()
                    ?: return "${action.targetDisplayName}:INVALID_SCENE"
                val sub = runScene(sid, recursionDepth + 1)
                "SCENE_OK(${sub.size})"
            }
            else -> {
                val res = dispatcher.dispatch(
                    UniversalCommand(
                        requestId = "$execId-$idx",
                        targetUniversalId = action.targetUniversalId,
                        action = action.action,
                        source = source,
                        intParam = action.intParam,
                        strParam = action.strParam,
                        confirmHighRisk = action.allowWhenLocked || source == CommandSource.SCENE || source == CommandSource.AUTOMATION_SCHEDULE,
                    ),
                )
                "${action.targetDisplayName}:${res.status.name}"
            }
        }
    }

    suspend fun evaluateConditions(
        rule: AutomationRule,
        nowEpochMs: Long = clockMs(),
        zone: ZoneId = ZoneId.systemDefault(),
    ): Boolean {
        if (rule.conditions.isEmpty()) return true
        val results = rule.conditions.map { evaluateSingleCondition(it, nowEpochMs, zone) }
        return if (rule.conditionLogic == ConditionLogic.ALL_AND) {
            results.all { it }
        } else {
            results.any { it }
        }
    }

    private suspend fun evaluateSingleCondition(
        c: AutomationCondition,
        nowEpochMs: Long,
        zone: ZoneId,
    ): Boolean {
        return when (c.type) {
            AutomationConditionType.TIME_WINDOW -> {
                val zdt = Instant.ofEpochMilli(nowEpochMs).atZone(zone)
                val nowMin = zdt.hour * 60 + zdt.minute
                val start = c.timeStartMinutes.coerceIn(0, 1439)
                val end = c.timeEndMinutes.coerceIn(0, 1439)
                if (start <= end) {
                    nowMin in start..end
                } else {
                    nowMin >= start || nowMin <= end
                }
            }
            AutomationConditionType.DEVICE_STATE -> {
                val devId = c.deviceUniversalId.removePrefix("iot:").toLongOrNull() ?: return false
                val st = smartRepo.getIotDeviceState(devId) ?: return false
                st.online && st.powerOn == (c.expectedPowerOn ?: true)
            }
            AutomationConditionType.POWER_BELOW -> {
                val devId = c.deviceUniversalId.removePrefix("iot:").toLongOrNull() ?: return false
                val w = smartRepo.getIotDeviceState(devId)?.activePowerW ?: return false
                w < (c.thresholdValue ?: Double.MAX_VALUE)
            }
            AutomationConditionType.POWER_ABOVE -> {
                val devId = c.deviceUniversalId.removePrefix("iot:").toLongOrNull() ?: return false
                val w = smartRepo.getIotDeviceState(devId)?.activePowerW ?: return false
                w > (c.thresholdValue ?: 0.0)
            }
            AutomationConditionType.TEMP_ABOVE -> {
                val devId = c.deviceUniversalId.removePrefix("iot:").toLongOrNull() ?: return false
                val temp = smartRepo.getIotDeviceState(devId)?.temperatureC ?: return false
                temp > (c.thresholdValue ?: 0.0)
            }
            AutomationConditionType.TEMP_BELOW -> {
                val devId = c.deviceUniversalId.removePrefix("iot:").toLongOrNull() ?: return false
                val temp = smartRepo.getIotDeviceState(devId)?.temperatureC ?: return false
                temp < (c.thresholdValue ?: 100.0)
            }
        }
    }

    private companion object {
        const val MAX_ON_SCHEDULE_LAG_MS = 15 * 60_000L
        const val MAX_SCENE_DEPTH = 2

        fun deterministicSeededMinutes(ruleId: Long, dayEpoch: Long, spanMin: Int): Int {
            val seed = (ruleId * 6364136223846793005L) xor (dayEpoch * 1442695040888963407L)
            return Random(seed).nextInt(spanMin.coerceAtLeast(1))
        }
    }

    fun computeRandomScheduledTime(rule: AutomationRule, date: LocalDate, zone: ZoneId): ZonedDateTime {
        val startMin = (rule.hour.coerceIn(0, 23) * 60) + rule.minute.coerceIn(0, 59)
        val endMinRaw = (rule.endHour.coerceIn(0, 23) * 60) + rule.endMinute.coerceIn(0, 59)
        val span = if (endMinRaw >= startMin) (endMinRaw - startMin).coerceAtLeast(1) else ((1440 - startMin) + endMinRaw).coerceAtLeast(1)
        val jitterOffset = deterministicSeededMinutes(rule.id, date.toEpochDay(), span)
        val chosenMin = (startMin + jitterOffset) % 1440
        val dayDelta = if (startMin + jitterOffset >= 1440) 1L else 0L
        return ZonedDateTime.of(
            date.plusDays(dayDelta),
            java.time.LocalTime.of(chosenMin / 60, chosenMin % 60),
            zone,
        )
    }

    fun detectRuleConflicts(candidate: AutomationRule, existing: List<AutomationRule>): List<String> {
        val warnings = mutableListOf<String>()
        for (other in existing) {
            if (other.id == candidate.id && other.id > 0L) continue
            if (!other.enabled) continue
            if ((candidate.daysOfWeekMask and other.daysOfWeekMask) == 0) continue
            if (candidate.ruleType == AutomationRuleType.SCHEDULE && other.ruleType == AutomationRuleType.SCHEDULE) {
                val cMin = candidate.hour * 60 + candidate.minute
                val oMin = other.hour * 60 + other.minute
                if (abs(cMin - oMin) <= 2) {
                    for (ca in candidate.actions) {
                        for (oa in other.actions) {
                            if (ca.targetUniversalId == oa.targetUniversalId &&
                                ((ca.action == UniversalActionType.POWER_ON && oa.action == UniversalActionType.POWER_OFF) ||
                                    (ca.action == UniversalActionType.POWER_OFF && oa.action == UniversalActionType.POWER_ON))
                            ) {
                                warnings += "Conflicts with '${other.name}' (${"%02d:%02d".format(other.hour, other.minute)}) on ${ca.targetDisplayName}."
                            }
                        }
                    }
                }
            }
        }
        return warnings
    }
}
