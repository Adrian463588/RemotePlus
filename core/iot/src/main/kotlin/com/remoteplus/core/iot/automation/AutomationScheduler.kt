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
import com.remoteplus.core.database.AppPreferencesRepository
import com.remoteplus.core.database.createDeviceRepository
import com.remoteplus.core.database.createSmartHomeRepository
import kotlinx.coroutines.flow.first
import com.remoteplus.core.iot.adapters.EspHomeLanTransport
import com.remoteplus.core.iot.adapters.HomeAssistantLocalTransport
import com.remoteplus.core.iot.adapters.KasaTapoLanTransport
import com.remoteplus.core.iot.adapters.MqttLocalTransport
import com.remoteplus.core.iot.adapters.ShellyLanTransport
import com.remoteplus.core.iot.adapters.SonoffDiyLanTransport
import com.remoteplus.core.iot.adapters.TasmotaOpenBekenTransport
import com.remoteplus.core.iot.adapters.XiaomiMiotLanTransport
import com.remoteplus.core.iot.energy.EnergyEngine
import com.remoteplus.core.iot.security.AndroidKeystoreCredentialStore
import com.remoteplus.core.iot.transport.UniversalDeviceDispatcher
import com.remoteplus.core.iot.tuya.TuyaLanTransport
import com.remoteplus.core.model.AutomationRule
import com.remoteplus.core.model.AutomationRuleType
import com.remoteplus.core.model.SolarEvent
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

    fun syncSchedules(
        rules: List<AutomationRule>,
        latitude: Double = -6.2088,
        longitude: Double = 106.8456,
    ) {
        val alarmManager = appContext.getSystemService(AlarmManager::class.java)
        for (rule in rules) {
            if (rule.ruleType != AutomationRuleType.SCHEDULE &&
                rule.ruleType != AutomationRuleType.COUNTDOWN &&
                rule.ruleType != AutomationRuleType.AUTO_OFF &&
                rule.ruleType != AutomationRuleType.CIRCULATE &&
                rule.ruleType != AutomationRuleType.RANDOM &&
                rule.ruleType != AutomationRuleType.ASTRONOMICAL
            ) {
                continue
            }
            val pendingIntent = buildRulePendingIntent(rule.id)
            if (!rule.enabled) {
                alarmManager?.cancel(pendingIntent)
                continue
            }
            val nextTriggerMs = computeNextTriggerEpochMs(rule, latitude = latitude, longitude = longitude) ?: continue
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

    fun computeNextTriggerEpochMs(
        rule: AutomationRule,
        nowZdt: ZonedDateTime = ZonedDateTime.now(),
        latitude: Double = -6.2088,
        longitude: Double = 106.8456,
    ): Long? {
        if (rule.ruleType == AutomationRuleType.COUNTDOWN) {
            val mins = rule.durationMinutes.coerceAtLeast(1)
            return nowZdt.plusMinutes(mins.toLong()).toInstant().toEpochMilli()
        }
        if (rule.ruleType == AutomationRuleType.AUTO_OFF) {
            val secs = rule.inchingSeconds.coerceAtLeast(2)
            return nowZdt.plusSeconds(secs.toLong()).toInstant().toEpochMilli()
        }
        if (rule.ruleType == AutomationRuleType.CIRCULATE) {
            val cycleMin = (rule.circulateOnMinutes + rule.circulateOffMinutes).coerceAtLeast(2)
            return nowZdt.plusMinutes(cycleMin.toLong()).toInstant().toEpochMilli()
        }
        val zone = runCatching { ZoneId.of(rule.timezoneId) }.getOrDefault(ZoneId.systemDefault())
        val base = nowZdt.withZoneSameInstant(zone)
        if (rule.ruleType == AutomationRuleType.SCHEDULE && rule.triggerMetric?.startsWith("ONCE:") == true) {
            val targetDate = runCatching { java.time.LocalDate.parse(rule.triggerMetric!!.removePrefix("ONCE:")) }.getOrNull()
            if (targetDate != null) {
                val oneShot = ZonedDateTime.of(
                    targetDate,
                    java.time.LocalTime.of(rule.hour.coerceIn(0, 23), rule.minute.coerceIn(0, 59)),
                    zone,
                )
                return if (oneShot.isAfter(base)) oneShot.toInstant().toEpochMilli() else null
            }
        }
        for (dayOffset in 0..7) {
            val targetDate = base.toLocalDate().plusDays(dayOffset.toLong())
            val candidate = when (rule.ruleType) {
                AutomationRuleType.ASTRONOMICAL -> {
                    val ev = rule.solarEvent ?: SolarEvent.SUNSET
                    val solarTime = SolarCalculator.computeSolarTime(targetDate, latitude, longitude, zone, ev) ?: continue
                    ZonedDateTime.of(targetDate, solarTime, zone).plusMinutes(rule.solarOffsetMinutes.toLong())
                }
                AutomationRuleType.RANDOM -> {
                    val startMin = rule.hour.coerceIn(0, 23) * 60 + rule.minute.coerceIn(0, 59)
                    val endMin = rule.endHour.coerceIn(0, 23) * 60 + rule.endMinute.coerceIn(0, 59)
                    val span = if (endMin >= startMin) (endMin - startMin).coerceAtLeast(1) else ((1440 - startMin) + endMin).coerceAtLeast(1)
                    val seed = (rule.id * 6364136223846793005L) xor (targetDate.toEpochDay() * 1442695040888963407L)
                    val jitter = kotlin.random.Random(seed).nextInt(span)
                    ZonedDateTime.of(targetDate, java.time.LocalTime.of(rule.hour.coerceIn(0, 23), rule.minute.coerceIn(0, 59)), zone)
                        .plusMinutes(jitter.toLong())
                }
                else -> base.plusDays(dayOffset.toLong())
                    .withHour(rule.hour.coerceIn(0, 23))
                    .withMinute(rule.minute.coerceIn(0, 59))
                    .withSecond(0)
                    .withNano(0)
            }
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
                ShellyLanTransport(creds),
                TasmotaOpenBekenTransport(creds),
                EspHomeLanTransport(),
                KasaTapoLanTransport(),
                SonoffDiyLanTransport(),
                XiaomiMiotLanTransport(creds),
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
                val prefs = runCatching { AppPreferencesRepository(context).preferences.first() }.getOrNull()
                val rule = repo.getAutomationRule(ruleId) ?: return@launch
                val engine = BackgroundAutomationRunner.buildEngine(context)
                engine.evaluateScheduleRule(rule, scheduledAt)
                AutomationScheduler(context).syncSchedules(
                    rules = repo.listAutomationRules(),
                    latitude = prefs?.solarLatitude ?: -6.2088,
                    longitude = prefs?.solarLongitude ?: 106.8456,
                )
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
                val prefs = runCatching { AppPreferencesRepository(context).preferences.first() }.getOrNull()
                AutomationScheduler(context).syncSchedules(
                    rules = repo.listAutomationRules(),
                    latitude = prefs?.solarLatitude ?: -6.2088,
                    longitude = prefs?.solarLongitude ?: 106.8456,
                )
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
        val prefs = runCatching { AppPreferencesRepository(applicationContext).preferences.first() }.getOrNull()
        AutomationScheduler(applicationContext).syncSchedules(
            rules = repo.listAutomationRules(),
            latitude = prefs?.solarLatitude ?: -6.2088,
            longitude = prefs?.solarLongitude ?: 106.8456,
        )
        return Result.success()
    }
}
