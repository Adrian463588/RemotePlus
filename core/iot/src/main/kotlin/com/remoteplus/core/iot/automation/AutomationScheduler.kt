package com.remoteplus.core.iot.automation

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.remoteplus.core.database.createDeviceRepository
import com.remoteplus.core.database.createSmartHomeRepository
import com.remoteplus.core.iot.adapters.HomeAssistantLocalTransport
import com.remoteplus.core.iot.adapters.MqttLocalTransport
import com.remoteplus.core.iot.energy.EnergyEngine
import com.remoteplus.core.iot.security.AndroidKeystoreCredentialStore
import com.remoteplus.core.iot.transport.UniversalDeviceDispatcher
import com.remoteplus.core.iot.tuya.TuyaLanTransport
import com.remoteplus.core.model.AutomationRule
import com.remoteplus.core.model.AutomationRuleType
import com.remoteplus.core.remote.AndroidIrTransport
import com.remoteplus.core.remote.IrDispatcher
import com.remoteplus.core.remote.UniversalDeviceCatalog
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Coordinates Android AlarmManager + WorkManager scheduling and OS exact-alarm capability reporting.
 * Never claims 24/7 guarantees when execution relies on the smartphone OS (offline/force-stop caveats).
 */
class AutomationScheduler(context: Context) {
    private val appContext = context.applicationContext

    fun canScheduleExactAlarms(): Boolean {
        val alarmManager = appContext.getSystemService(AlarmManager::class.java) ?: return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            alarmManager.canScheduleExactAlarms()
        } else {
            true
        }
    }

    fun syncSchedules(rules: List<AutomationRule>) {
        val alarmManager = appContext.getSystemService(AlarmManager::class.java)
        for (rule in rules) {
            if (rule.ruleType != AutomationRuleType.SCHEDULE && rule.ruleType != AutomationRuleType.COUNTDOWN && rule.ruleType != AutomationRuleType.AUTO_OFF) {
                continue
            }
            val pendingIntent = buildRulePendingIntent(rule.id)
            if (!rule.enabled) {
                alarmManager?.cancel(pendingIntent)
                continue
            }
            val nextTriggerMs = computeNextTriggerEpochMs(rule) ?: continue
            if (alarmManager != null) {
                try {
                    if (canScheduleExactAlarms()) {
                        alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, nextTriggerMs, pendingIntent)
                    } else {
                        alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, nextTriggerMs, pendingIntent)
                    }
                } catch (_: SecurityException) {
                    alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, nextTriggerMs, pendingIntent)
                }
            }
        }

        // Periodic WorkManager fallback reconciliation (minimum 15m interval per Android WorkManager spec).
        val work = PeriodicWorkRequestBuilder<AutomationReconcileWorker>(15, TimeUnit.MINUTES).build()
        WorkManager.getInstance(appContext).enqueueUniquePeriodicWork(
            UNIQUE_RECONCILE_WORK,
            ExistingPeriodicWorkPolicy.KEEP,
            work,
        )
    }

    fun computeNextTriggerEpochMs(rule: AutomationRule, nowZdt: ZonedDateTime = ZonedDateTime.now()): Long? {
        if (rule.ruleType == AutomationRuleType.COUNTDOWN || rule.ruleType == AutomationRuleType.AUTO_OFF) {
            val mins = rule.durationMinutes.coerceAtLeast(1)
            return nowZdt.plusMinutes(mins.toLong()).toInstant().toEpochMilli()
        }
        val zone = runCatching { ZoneId.of(rule.timezoneId) }.getOrDefault(ZoneId.systemDefault())
        val base = nowZdt.withZoneSameInstant(zone)
        for (dayOffset in 0..7) {
            val candidate = base.plusDays(dayOffset.toLong())
                .withHour(rule.hour.coerceIn(0, 23))
                .withMinute(rule.minute.coerceIn(0, 59))
                .withSecond(0)
                .withNano(0)
            if (!candidate.isAfter(base)) continue
            val bit = 1 shl (candidate.dayOfWeek.value - 1)
            if ((rule.daysOfWeekMask and bit) != 0) {
                return candidate.toInstant().toEpochMilli()
            }
        }
        return null
    }

    private fun buildRulePendingIntent(ruleId: Long): PendingIntent {
        val intent = Intent(appContext, AutomationAlarmReceiver::class.java).apply {
            action = ACTION_RUN_RULE
            putExtra(EXTRA_RULE_ID, ruleId)
            putExtra(EXTRA_SCHEDULED_AT_MS, System.currentTimeMillis())
        }
        return PendingIntent.getBroadcast(
            appContext,
            ruleId.toInt(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    companion object {
        const val ACTION_RUN_RULE = "com.remoteplus.action.RUN_AUTOMATION_RULE"
        const val EXTRA_RULE_ID = "rule_id"
        const val EXTRA_SCHEDULED_AT_MS = "scheduled_at_ms"
        private const val UNIQUE_RECONCILE_WORK = "remoteplus_automation_reconcile"
    }
}

object BackgroundAutomationRunner {
    fun buildEngine(context: Context): AutomationEngine {
        val appCtx = context.applicationContext
        val smartRepo = createSmartHomeRepository(appCtx)
        val devRepo = createDeviceRepository(appCtx)
        val creds = AndroidKeystoreCredentialStore(appCtx)
        val energy = EnergyEngine(smartRepo)
        val irDispatcher = IrDispatcher(AndroidIrTransport(appCtx))
        val dispatcher = UniversalDeviceDispatcher(
            smartRepo = smartRepo,
            deviceRepo = devRepo,
            irCatalog = UniversalDeviceCatalog(appCtx),
            irDispatcher = irDispatcher,
            energyEngine = energy,
            transports = listOf(
                TuyaLanTransport(creds),
                MqttLocalTransport(creds),
                HomeAssistantLocalTransport(creds),
            ),
        )
        return AutomationEngine(smartRepo, dispatcher)
    }
}

class AutomationAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val ruleId = intent.getLongExtra(AutomationScheduler.EXTRA_RULE_ID, -1L)
        if (ruleId <= 0L) return
        val scheduledAt = intent.getLongExtra(AutomationScheduler.EXTRA_SCHEDULED_AT_MS, System.currentTimeMillis())
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val repo = createSmartHomeRepository(context)
                val rule = repo.getAutomationRule(ruleId) ?: return@launch
                val engine = BackgroundAutomationRunner.buildEngine(context)
                engine.evaluateScheduleRule(rule, scheduledAt)
                AutomationScheduler(context).syncSchedules(repo.listAutomationRules())
            } finally {
                pending.finish()
            }
        }
    }
}

class BootReconcileReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED &&
            action != Intent.ACTION_TIME_CHANGED &&
            action != Intent.ACTION_TIMEZONE_CHANGED
        ) {
            return
        }
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val repo = createSmartHomeRepository(context)
                AutomationScheduler(context).syncSchedules(repo.listAutomationRules())
            } finally {
                pending.finish()
            }
        }
    }
}

class AutomationReconcileWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val repo = createSmartHomeRepository(applicationContext)
        AutomationScheduler(applicationContext).syncSchedules(repo.listAutomationRules())
        return Result.success()
    }
}
