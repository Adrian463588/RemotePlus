package com.remoteplus.core.iot.automation

import com.remoteplus.core.database.SmartHomeRepository
import com.remoteplus.core.iot.transport.UniversalDeviceDispatcher
import com.remoteplus.core.model.AutomationRule
import com.remoteplus.core.model.AutomationRuleType
import com.remoteplus.core.model.CommandSource
import com.remoteplus.core.model.ExecutionLog
import com.remoteplus.core.model.MissedRunPolicy
import com.remoteplus.core.model.SmartDevice
import com.remoteplus.core.model.SmartDeviceState
import com.remoteplus.core.model.UniversalActionType
import com.remoteplus.core.model.UniversalCommand
import com.remoteplus.core.model.UniversalDispatchStatus
import java.time.Instant
import java.time.ZoneId
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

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
    private val ruleLastTriggeredMs = ConcurrentHashMap<Long, Long>()

    suspend fun runScene(sceneId: Long): List<String> {
        val scene = smartRepo.getScene(sceneId) ?: return listOf("Scene not found")
        val now = clockMs()
        val execId = "scene-${scene.id}-$now-${UUID.randomUUID()}"
        val outcomes = mutableListOf<String>()
        for ((idx, action) in scene.actions.withIndex()) {
            val res = dispatcher.dispatch(
                UniversalCommand(
                    requestId = "$execId-$idx",
                    targetUniversalId = action.targetUniversalId,
                    action = action.action,
                    source = CommandSource.SCENE,
                    intParam = action.intParam,
                    strParam = action.strParam,
                    confirmHighRisk = true,
                ),
            )
            outcomes += "${action.targetDisplayName}: ${res.status.name} (${res.message})"
        }
        smartRepo.saveScene(scene.copy(lastTriggeredEpochMs = now))
        smartRepo.recordExecutionLog(
            ExecutionLog(
                executionId = execId,
                source = CommandSource.SCENE.name,
                targetSummary = scene.name,
                actionSummary = "${scene.actions.size} step(s)",
                status = if (outcomes.any { it.contains("CONFIRMED") || it.contains("ACKNOWLEDGED") || it.contains("SENT_UNVERIFIED") }) {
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
        ruleLastTriggeredMs[rule.id] = nowEpochMs

        val details = mutableListOf<String>()
        var successCount = 0
        for ((idx, action) in rule.actions.withIndex()) {
            val res = dispatcher.dispatch(
                UniversalCommand(
                    requestId = "$executionId-$idx",
                    targetUniversalId = action.targetUniversalId,
                    action = action.action,
                    source = CommandSource.AUTOMATION_SCHEDULE,
                    intParam = action.intParam,
                    strParam = action.strParam,
                    confirmHighRisk = true,
                ),
            )
            if (res.status == UniversalDispatchStatus.CONFIRMED ||
                res.status == UniversalDispatchStatus.ACKNOWLEDGED ||
                res.status == UniversalDispatchStatus.SENT_UNVERIFIED
            ) {
                successCount++
            }
            details += "${action.targetDisplayName}:${res.status.name}"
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
        smartRepo.saveAutomationRule(rule.copy(lastRunEpochMs = nowEpochMs, lastOutcome = outcomeSummary))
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
            return emptyList()
        }
        val triggered = mutableListOf<String>()
        val targetId = device.universalId

        for (rule in rules) {
            if (!rule.enabled) continue
            val appliesToDevice = rule.actions.any { it.targetUniversalId == targetId }
            if (!appliesToDevice) continue

            if (rule.ruleType == AutomationRuleType.OVERCHARGE_CUTOFF) {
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

    private companion object {
        const val MAX_ON_SCHEDULE_LAG_MS = 15 * 60_000L
    }
}
