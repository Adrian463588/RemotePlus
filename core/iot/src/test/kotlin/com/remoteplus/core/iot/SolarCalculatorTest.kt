package com.remoteplus.core.iot

import com.remoteplus.core.iot.automation.SolarCalculator
import com.remoteplus.core.model.SolarEvent
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SolarCalculatorTest {
    @Test
    fun `jakarta sunrise and sunset match realistic equatorial solar window offline`() {
        val zone = ZoneId.of("Asia/Jakarta")
        val date = LocalDate.of(2026, 6, 21)
        val sunrise = SolarCalculator.computeSolarTime(date, -6.2088, 106.8456, zone, SolarEvent.SUNRISE)
        val sunset = SolarCalculator.computeSolarTime(date, -6.2088, 106.8456, zone, SolarEvent.SUNSET)

        assertNotNull(sunrise)
        assertNotNull(sunset)
        assertTrue("Expected Jakarta sunrise 05:30..06:30, got $sunrise", sunrise!!.hour in 5..6)
        assertTrue("Expected Jakarta sunset 17:30..18:30, got $sunset", sunset!!.hour in 17..18)
        assertTrue(sunset.isAfter(sunrise))
    }

    @Test
    fun `polar solstice returns null gracefully without exception`() {
        val zone = ZoneId.of("UTC")
        val polarMidnightSun = SolarCalculator.computeSolarTime(
            date = LocalDate.of(2026, 6, 21),
            latitude = 78.22,
            longitude = 15.65,
            zoneId = zone,
            event = SolarEvent.SUNSET,
        )
        assertNull(polarMidnightSun)
    }
}
