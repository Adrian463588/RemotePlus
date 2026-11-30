package com.remoteplus.core.iot.energy

import com.remoteplus.core.database.SmartHomeRepository
import com.remoteplus.core.model.EnergyBucket
import com.remoteplus.core.model.EnergyDashboardSummary
import com.remoteplus.core.model.EnergyPeriod
import com.remoteplus.core.model.EnergySample
import com.remoteplus.core.model.OperationStats
import com.remoteplus.core.model.RemoteTimeouts
import com.remoteplus.core.model.SmartDevice
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.WeekFields
import kotlin.math.max

data class ComputedEnergyResult(
    val energyKwh: Double,
    val peakWatts: Double,
    val activeSeconds: Long,
    val isEstimated: Boolean,
    val incompleteCoverage: Boolean,
)

/**
 * Pure local energy engine supporting:
 * 1. Cumulative register deltas (handles hardware counter reset gracefully without negative totals).
 * 2. Exact trapezoidal numerical integration `sum((P_i + P_{i+1}) / 2 * dt) / 3_600_000.0` when cumulative kWh is absent.
 * 3. Gap refusal (> maxGapSec): never invents zeroes across disconnected spans.
 * 4. Timezone-aware Day / Week / Month / Year aggregation & parent/submeter non-double-counting.
 */
class EnergyEngine(
    private val smartRepo: SmartHomeRepository,
    private val clockMs: () -> Long = System::currentTimeMillis,
) {
    suspend fun recordSample(sample: EnergySample): Boolean {
        if (sample.powerW != null && (!sample.powerW!!.isFinite() || sample.powerW!! < 0.0)) return false
        if (sample.cumulativeKwh != null && (!sample.cumulativeKwh!!.isFinite() || sample.cumulativeKwh!! < 0.0)) return false
        return smartRepo.recordEnergySample(sample)
    }

    suspend fun computeDeviceSummary(
        deviceId: Long,
        period: EnergyPeriod,
        tariffIdrPerKwh: Double,
        zoneId: ZoneId = ZoneId.systemDefault(),
        periodOffset: Int = 0,
    ): EnergyDashboardSummary {
        val samples = smartRepo.listEnergySamples(deviceId)
        val state = smartRepo.getIotDeviceState(deviceId)
        val livePower = if (state != null && !state.isStale(clockMs())) state.activePowerW ?: 0.0 else 0.0
        return summarizeSamples(
            samples = samples,
            period = period,
            tariffIdrPerKwh = tariffIdrPerKwh,
            currentLoadWatts = livePower,
            zoneId = zoneId,
            periodOffset = periodOffset,
        )
    }

    suspend fun computeHomeSummary(
        devices: List<SmartDevice>,
        period: EnergyPeriod,
        tariffIdrPerKwh: Double,
        zoneId: ZoneId = ZoneId.systemDefault(),
        periodOffset: Int = 0,
    ): EnergyDashboardSummary {
        val hasParentMeter = devices.any { !it.isSubmeter }
        val metered = devices.filter { if (hasParentMeter) !it.isSubmeter else true }
        if (metered.isEmpty()) {
            return EnergyDashboardSummary(0.0, 0.0, 0.0, 0.0, 0.0, isEstimated = false, incompleteCoverage = false, buckets = emptyList())
        }
        val states = smartRepo.observeIotDeviceStates()
        val nowMs = clockMs()
        var currentLoad = 0.0
        val allBucketMaps = linkedMapOf<String, MutableList<EnergyBucket>>()
        var totalKwh = 0.0
        var peakW = 0.0
        var totalActiveSec = 0L
        var anyEstimated = false
        var anyIncomplete = false

        for (dev in metered) {
            val st = smartRepo.getIotDeviceState(dev.id)
            if (st != null && st.online && !st.isStale(nowMs)) {
                currentLoad += (st.activePowerW ?: 0.0)
            }
            val devSamples = smartRepo.listEnergySamples(dev.id)
            val devSummary = summarizeSamples(devSamples, period, tariffIdrPerKwh, 0.0, zoneId, periodOffset = periodOffset)
            totalKwh += devSummary.totalKwh
            peakW = max(peakW, devSummary.peakWatts)
            totalActiveSec += (devSummary.activeHours * 3600.0).toLong()
            if (devSummary.isEstimated) anyEstimated = true
            if (devSummary.incompleteCoverage) anyIncomplete = true
            for (b in devSummary.buckets) {
                allBucketMaps.getOrPut(b.periodKey) { mutableListOf() }.add(b)
            }
        }
        val mergedBuckets = allBucketMaps.entries.sortedBy { it.key }.map { (key, list) ->
            EnergyBucket(
                periodKey = key,
                label = list.first().label,
                energyKwh = list.sumOf { it.energyKwh },
                peakPowerW = list.maxOf { it.peakPowerW },
                activeSeconds = list.sumOf { it.activeSeconds },
                isEstimated = list.any { it.isEstimated },
                incompleteCoverage = list.any { it.incompleteCoverage },
            )
        }
        return EnergyDashboardSummary(
            totalKwh = totalKwh,
            estimatedCostIdr = totalKwh * tariffIdrPerKwh.coerceAtLeast(0.0),
            currentLoadWatts = currentLoad,
            peakWatts = peakW,
            activeHours = totalActiveSec / 3600.0,
            isEstimated = anyEstimated,
            incompleteCoverage = anyIncomplete,
            buckets = mergedBuckets,
        )
    }

    fun summarizeSamples(
        samples: List<EnergySample>,
        period: EnergyPeriod,
        tariffIdrPerKwh: Double,
        currentLoadWatts: Double,
        zoneId: ZoneId = ZoneId.systemDefault(),
        nowEpochMs: Long = clockMs(),
        periodOffset: Int = 0,
    ): EnergyDashboardSummary {
        if (samples.isEmpty()) {
            return EnergyDashboardSummary(
                totalKwh = 0.0,
                estimatedCostIdr = 0.0,
                currentLoadWatts = currentLoadWatts,
                peakWatts = 0.0,
                activeHours = 0.0,
                isEstimated = false,
                incompleteCoverage = false,
                buckets = emptyList(),
            )
        }
        val nowZdt = Instant.ofEpochMilli(nowEpochMs).atZone(zoneId)
        val filtered = samples
            .sortedBy { it.timestampEpochMs }
            .filter { isInPeriodWindow(Instant.ofEpochMilli(it.timestampEpochMs).atZone(zoneId), nowZdt, period, periodOffset) }

        if (filtered.isEmpty()) {
            return EnergyDashboardSummary(0.0, 0.0, currentLoadWatts, 0.0, 0.0, isEstimated = false, incompleteCoverage = false, buckets = emptyList())
        }

        class MutableBucket(val key: String, val label: String) {
            var energyKwh: Double = 0.0
            var peakW: Double = 0.0
            var activeSec: Long = 0L
            var isEstimated: Boolean = false
            var incomplete: Boolean = false
        }

        val bucketMap = linkedMapOf<String, MutableBucket>()
        fun ensureBucket(tsMs: Long): MutableBucket {
            val zdt = Instant.ofEpochMilli(tsMs).atZone(zoneId)
            val (key, label) = bucketKeyAndLabel(zdt, period)
            return bucketMap.getOrPut(key) { MutableBucket(key, label) }
        }

        for (sample in filtered) {
            val b = ensureBucket(sample.timestampEpochMs)
            val w = sample.powerW
            if (w != null && w > b.peakW) b.peakW = w
        }

        val cumulativeSamples = filtered.filter { it.isMeasuredCumulative && it.cumulativeKwh != null }
        if (cumulativeSamples.size >= 2) {
            for (i in 0 until cumulativeSamples.size - 1) {
                val a = cumulativeSamples[i]
                val b = cumulativeSamples[i + 1]
                val dtSec = (b.timestampEpochMs - a.timestampEpochMs) / 1000L
                if (dtSec <= 0L) continue
                val bucket = ensureBucket(b.timestampEpochMs)
                if (dtSec > RemoteTimeouts.ENERGY_MAX_GAP_SEC * 6L) {
                    bucket.incomplete = true
                }
                val ca = a.cumulativeKwh ?: 0.0
                val cb = b.cumulativeKwh ?: 0.0
                val delta = if (cb >= ca) cb - ca else cb
                bucket.energyKwh += delta
                if ((a.powerW ?: 0.0) > 0.5 || (b.powerW ?: 0.0) > 0.5 || delta > 0.0) {
                    bucket.activeSec += dtSec
                }
            }
        } else {
            val powerSamples = filtered.filter { it.powerW != null }
            for (sample in powerSamples) {
                ensureBucket(sample.timestampEpochMs).isEstimated = true
            }
            for (i in 0 until powerSamples.size - 1) {
                val a = powerSamples[i]
                val b = powerSamples[i + 1]
                val dtSec = (b.timestampEpochMs - a.timestampEpochMs) / 1000.0
                if (dtSec <= 0.0) continue
                val bucket = ensureBucket(b.timestampEpochMs)
                bucket.isEstimated = true
                if (dtSec > RemoteTimeouts.ENERGY_MAX_GAP_SEC.toDouble()) {
                    bucket.incomplete = true
                    continue
                }
                val wa = a.powerW ?: 0.0
                val wb = b.powerW ?: 0.0
                bucket.energyKwh += ((wa + wb) / 2.0 * dtSec) / 3_600_000.0
                if (wa > 0.5 || wb > 0.5) {
                    bucket.activeSec += dtSec.toLong()
                }
            }
        }

        val buckets = bucketMap.entries.sortedBy { it.key }.map { (_, mb) ->
            EnergyBucket(
                periodKey = mb.key,
                label = mb.label,
                energyKwh = mb.energyKwh,
                peakPowerW = mb.peakW,
                activeSeconds = mb.activeSec,
                isEstimated = mb.isEstimated,
                incompleteCoverage = mb.incomplete,
            )
        }

        val totalKwh = buckets.sumOf { it.energyKwh }
        val peakWatts = buckets.maxOfOrNull { it.peakPowerW } ?: 0.0
        val activeSeconds = buckets.sumOf { it.activeSeconds }
        return EnergyDashboardSummary(
            totalKwh = totalKwh,
            estimatedCostIdr = totalKwh * tariffIdrPerKwh.coerceAtLeast(0.0),
            currentLoadWatts = currentLoadWatts,
            peakWatts = peakWatts,
            activeHours = activeSeconds / 3600.0,
            isEstimated = buckets.any { it.isEstimated },
            incompleteCoverage = buckets.any { it.incompleteCoverage },
            buckets = buckets,
        )
    }

    /**
     * Computes exact energy from a timestamp-sorted sequence of [EnergySample].
     * Prefers hardware cumulative registers; resets are treated safely without subtraction bugs;
     * trapezoidal integration skips spans exceeding [maxGapSec] without fabricating zeros.
     */
    fun calculateSeriesEnergy(
        rawSamples: List<EnergySample>,
        maxGapSec: Long = RemoteTimeouts.ENERGY_MAX_GAP_SEC,
    ): ComputedEnergyResult {
        if (rawSamples.isEmpty()) return ComputedEnergyResult(0.0, 0.0, 0L, isEstimated = false, incompleteCoverage = false)
        val sorted = rawSamples.sortedBy { it.timestampEpochMs }
        var peakW = 0.0
        for (s in sorted) {
            val w = s.powerW
            if (w != null && w > peakW) peakW = w
        }

        val cumulativeSamples = sorted.filter { it.isMeasuredCumulative && it.cumulativeKwh != null }
        if (cumulativeSamples.size >= 2) {
            var totalKwh = 0.0
            var activeSec = 0L
            var incomplete = false
            for (i in 0 until cumulativeSamples.size - 1) {
                val a = cumulativeSamples[i]
                val b = cumulativeSamples[i + 1]
                val dtSec = (b.timestampEpochMs - a.timestampEpochMs) / 1000L
                if (dtSec <= 0L) continue
                if (dtSec > maxGapSec * 6L) { // wide gap (>1h) signals incomplete monitoring window
                    incomplete = true
                }
                val ca = a.cumulativeKwh ?: 0.0
                val cb = b.cumulativeKwh ?: 0.0
                val delta = if (cb >= ca) {
                    cb - ca
                } else {
                    // Counter reset occurred between a and b: count post-reset increment from 0
                    cb
                }
                totalKwh += delta
                if ((a.powerW ?: 0.0) > 0.5 || (b.powerW ?: 0.0) > 0.5 || delta > 0.0) {
                    activeSec += dtSec
                }
            }
            return ComputedEnergyResult(
                energyKwh = totalKwh,
                peakWatts = peakW,
                activeSeconds = activeSec,
                isEstimated = false,
                incompleteCoverage = incomplete,
            )
        }

        // Fallback: trapezoidal integration on instantaneous W
        val powerSamples = sorted.filter { it.powerW != null }
        if (powerSamples.size < 2) {
            return ComputedEnergyResult(0.0, peakW, 0L, isEstimated = powerSamples.isNotEmpty(), incompleteCoverage = false)
        }
        var totalKwh = 0.0
        var activeSec = 0L
        var incomplete = false
        for (i in 0 until powerSamples.size - 1) {
            val a = powerSamples[i]
            val b = powerSamples[i + 1]
            val dtSec = (b.timestampEpochMs - a.timestampEpochMs) / 1000.0
            if (dtSec <= 0.0) continue
            if (dtSec > maxGapSec.toDouble()) {
                incomplete = true
                continue
            }
            val wa = a.powerW ?: 0.0
            val wb = b.powerW ?: 0.0
            val stepKwh = ((wa + wb) / 2.0 * dtSec) / 3_600_000.0
            totalKwh += stepKwh
            if (wa > 0.5 || wb > 0.5) {
                activeSec += dtSec.toLong()
            }
        }
        return ComputedEnergyResult(
            energyKwh = totalKwh,
            peakWatts = peakW,
            activeSeconds = activeSec,
            isEstimated = true,
            incompleteCoverage = incomplete,
        )
    }

    fun formatPeriodLabel(
        period: EnergyPeriod,
        periodOffset: Int = 0,
        zoneId: ZoneId = ZoneId.systemDefault(),
        nowEpochMs: Long = clockMs(),
    ): String {
        val nowZdt = Instant.ofEpochMilli(nowEpochMs).atZone(zoneId)
        val offset = periodOffset.coerceAtMost(0)
        return when (period) {
            EnergyPeriod.DAY -> nowZdt.plusDays(offset.toLong()).toLocalDate().toString()
            EnergyPeriod.WEEK -> {
                val endDate = nowZdt.toLocalDate().plusWeeks(offset.toLong())
                val startDate = endDate.minusDays(6)
                "%02d/%02d – %02d/%02d".format(startDate.monthValue, startDate.dayOfMonth, endDate.monthValue, endDate.dayOfMonth)
            }
            EnergyPeriod.MONTH -> {
                val target = nowZdt.plusMonths(offset.toLong())
                "${target.month.name.take(3)} ${target.year}"
            }
            EnergyPeriod.YEAR -> nowZdt.plusYears(offset.toLong()).year.toString()
        }
    }

    suspend fun computeOperationStats(
        deviceId: Long,
        windowHours: Int = 24,
        nowEpochMs: Long = clockMs(),
    ): OperationStats {
        val cutoffMs = nowEpochMs - windowHours.coerceAtLeast(1) * 3_600_000L
        val samples = smartRepo.listEnergySamples(deviceId)
            .filter { it.timestampEpochMs >= cutoffMs }
            .sortedBy { it.timestampEpochMs }
        val state = smartRepo.getIotDeviceState(deviceId)
        val wattsSeries = samples.mapNotNull { s -> s.powerW?.let { s.timestampEpochMs to it } }
        val minW = wattsSeries.minOfOrNull { it.second } ?: 0.0
        val maxW = wattsSeries.maxOfOrNull { it.second } ?: 0.0
        val avgW = if (wattsSeries.isNotEmpty()) wattsSeries.sumOf { it.second } / wattsSeries.size else 0.0

        var activeSec = 0L
        for (i in 0 until wattsSeries.size - 1) {
            val (t1, w1) = wattsSeries[i]
            val (t2, w2) = wattsSeries[i + 1]
            val dt = ((t2 - t1) / 1000L).coerceAtLeast(0L)
            if (dt <= RemoteTimeouts.ENERGY_MAX_GAP_SEC && (w1 > 1.0 || w2 > 1.0)) {
                activeSec += dt
            }
        }
        val pf = state?.powerFactor ?: run {
            val w = state?.activePowerW
            val v = state?.voltageV
            val ma = state?.currentMa
            if (w != null && v != null && ma != null && v > 0.0 && ma > 0.0) {
                (w / (v * (ma / 1000.0))).coerceIn(0.0, 1.0)
            } else {
                null
            }
        }
        val step = (wattsSeries.size / 48).coerceAtLeast(1)
        val trend = wattsSeries.filterIndexed { index, _ -> index % step == 0 || index == wattsSeries.lastIndex }
        return OperationStats(
            minWatts = minW,
            maxWatts = maxW,
            avgWatts = avgW,
            activeDurationMinutes = activeSec / 60L,
            sampleCount = samples.size,
            faultCode = state?.faultCode ?: 0,
            powerFactor = pf,
            trendPoints = trend,
        )
    }

    suspend fun clearLocalEnergyAndVerify(deviceId: Long): Int {
        smartRepo.clearEnergyForDevice(deviceId)
        return smartRepo.countEnergySamples(deviceId)
    }

    private fun isInPeriodWindow(
        sampleZdt: ZonedDateTime,
        nowZdt: ZonedDateTime,
        period: EnergyPeriod,
        periodOffset: Int,
    ): Boolean {
        val offset = periodOffset.coerceAtMost(0)
        return when (period) {
            EnergyPeriod.DAY -> sampleZdt.toLocalDate() == nowZdt.toLocalDate().plusDays(offset.toLong())
            EnergyPeriod.WEEK -> {
                val endDay = nowZdt.toLocalDate().plusWeeks(offset.toLong())
                val startDay = endDay.minusDays(6)
                !sampleZdt.toLocalDate().isBefore(startDay) && !sampleZdt.toLocalDate().isAfter(endDay)
            }
            EnergyPeriod.MONTH -> {
                val target = nowZdt.plusMonths(offset.toLong())
                sampleZdt.year == target.year && sampleZdt.monthValue == target.monthValue
            }
            EnergyPeriod.YEAR -> sampleZdt.year == nowZdt.plusYears(offset.toLong()).year
        }
    }

    private fun bucketKeyAndLabel(zdt: ZonedDateTime, period: EnergyPeriod): Pair<String, String> =
        when (period) {
            EnergyPeriod.DAY -> "%02d".format(zdt.hour) to "%02d:00".format(zdt.hour)
            EnergyPeriod.WEEK -> {
                val iso = zdt.toLocalDate().toString()
                iso to "%02d/%02d".format(zdt.monthValue, zdt.dayOfMonth)
            }
            EnergyPeriod.MONTH -> {
                val week = zdt.get(WeekFields.ISO.weekOfMonth())
                "%04d-%02d-W%d".format(zdt.year, zdt.monthValue, week) to "%02d/%02d".format(zdt.monthValue, zdt.dayOfMonth)
            }
            EnergyPeriod.YEAR -> "%04d-%02d".format(zdt.year, zdt.monthValue) to zdt.month.name.take(3)
        }
}

object EnergyCsvExporter {
    private val isoFmt = DateTimeFormatter.ISO_OFFSET_DATE_TIME

    fun toCsv(
        deviceName: String,
        samples: List<EnergySample>,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): String {
        val sb = StringBuilder()
        sb.appendLine("timestamp_utc,timestamp_local,device_name,power_w,voltage_v,current_ma,cumulative_kwh,measured_cumulative")
        val cleanName = deviceName.replace("\"", "\"\"")
        for (s in samples.sortedBy { it.timestampEpochMs }) {
            val inst = Instant.ofEpochMilli(s.timestampEpochMs)
            val utcStr = inst.toString()
            val localStr = isoFmt.format(inst.atZone(zoneId))
            sb.append('"').append(utcStr).append("\",")
            sb.append('"').append(localStr).append("\",")
            sb.append('"').append(cleanName).append("\",")
            sb.append(s.powerW?.toString().orEmpty()).append(',')
            sb.append(s.voltageV?.toString().orEmpty()).append(',')
            sb.append(s.currentMa?.toString().orEmpty()).append(',')
            sb.append(s.cumulativeKwh?.toString().orEmpty()).append(',')
            sb.append(s.isMeasuredCumulative).append('\n')
        }
        return sb.toString()
    }
}
