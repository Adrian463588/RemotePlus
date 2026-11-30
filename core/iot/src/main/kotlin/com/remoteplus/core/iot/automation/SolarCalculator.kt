package com.remoteplus.core.iot.automation

import com.remoteplus.core.model.SolarEvent
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime
import kotlin.math.acos
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.roundToLong
import kotlin.math.sin
import kotlin.math.tan

/**
 * Pure offline NOAA sunrise / sunset calculator without GPS, network calls, or location permissions.
 * Returns null in polar day/night latitudes where official zenith 90.833° does not cross the horizon.
 */
object SolarCalculator {
    private const val OFFICIAL_ZENITH_DEG = 90.833

    fun computeSolarTime(
        date: LocalDate,
        latitude: Double,
        longitude: Double,
        zoneId: ZoneId,
        event: SolarEvent,
    ): LocalTime? {
        if (!latitude.isFinite() || !longitude.isFinite()) return null
        val lat = latitude.coerceIn(-89.9, 89.9)
        val lon = longitude.coerceIn(-180.0, 180.0)

        val dayOfYear = date.dayOfYear.toDouble()
        val lngHour = lon / 15.0
        val t = if (event == SolarEvent.SUNRISE) {
            dayOfYear + ((6.0 - lngHour) / 24.0)
        } else {
            dayOfYear + ((18.0 - lngHour) / 24.0)
        }

        val meanAnomaly = (0.9856 * t) - 3.289
        val meanAnomalyRad = Math.toRadians(meanAnomaly)
        var trueLon = meanAnomaly +
            (1.916 * sin(meanAnomalyRad)) +
            (0.020 * sin(2.0 * meanAnomalyRad)) +
            282.634
        trueLon = normalizeDegrees(trueLon)

        var ra = Math.toDegrees(atan(0.91764 * tan(Math.toRadians(trueLon))))
        ra = normalizeDegrees(ra)

        val lQuadrant = floor(trueLon / 90.0) * 90.0
        val raQuadrant = floor(ra / 90.0) * 90.0
        val raHours = (ra + (lQuadrant - raQuadrant)) / 15.0

        val sinDec = 0.39782 * sin(Math.toRadians(trueLon))
        val cosDec = cos(kotlin.math.asin(sinDec))

        val cosH = (cos(Math.toRadians(OFFICIAL_ZENITH_DEG)) - (sinDec * sin(Math.toRadians(lat)))) /
            (cosDec * cos(Math.toRadians(lat)))

        if (cosH > 1.0 || cosH < -1.0) return null

        val hDeg = if (event == SolarEvent.SUNRISE) {
            360.0 - Math.toDegrees(acos(cosH))
        } else {
            Math.toDegrees(acos(cosH))
        }
        val hHours = hDeg / 15.0
        val localMeanTime = hHours + raHours - (0.06571 * t) - 6.622
        val utcHours = normalizeHours(localMeanTime - lngHour)
        val utcMinutes = (utcHours * 60.0).roundToLong()

        val utcMidnight = ZonedDateTime.of(date, LocalTime.MIDNIGHT, ZoneOffset.UTC)
        return utcMidnight.plusMinutes(utcMinutes).withZoneSameInstant(zoneId).toLocalTime().withSecond(0).withNano(0)
    }

    private fun normalizeDegrees(deg: Double): Double {
        var r = deg % 360.0
        if (r < 0.0) r += 360.0
        return r
    }

    private fun normalizeHours(hours: Double): Double {
        var r = hours % 24.0
        if (r < 0.0) r += 24.0
        return r
    }
}
