package com.remoteplus.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AcAndManualModelsTest {
    @Test
    fun `ac protocols include all 16 native Rust ids and distinct LG variants mapping`() {
        val entries = AcProtocol.entries
        assertEquals(16, entries.size)
        assertEquals((0..15).toList(), entries.map { it.nativeId }.sorted())

        assertEquals(AcProtocol.LG2_DUAL_28BIT, AcProtocol.fromProfileId("lg2-dual-inverter"))
        assertEquals(AcProtocol.LG2_DUAL_28BIT, AcProtocol.fromProfileId("ac_lg_dual_inverter"))
        assertEquals(AcProtocol.LG_ESAVER_28BIT, AcProtocol.fromProfileId("ac-lg-esaver-28"))
        assertEquals(AcProtocol.LG_28BIT, AcProtocol.fromProfileId("lg-split-28"))
        assertEquals(AcProtocol.COOLIX_24BIT, AcProtocol.fromProfileId("ac-midea-coolix"))
        assertEquals(AcProtocol.MIDEA_48, AcProtocol.fromProfileId("midea-kaysun-ac"))
        assertEquals(AcProtocol.HAIER_AC, AcProtocol.fromProfileId("haier-aqua-ac"))
        assertEquals(AcProtocol.TOSHIBA_AC, AcProtocol.fromProfileId("toshiba-ras-ac"))
        assertEquals(AcProtocol.FUJITSU_AC, AcProtocol.fromProfileId("fujitsu-ogeneral-ac"))
        assertEquals(AcProtocol.KELVINATOR_64, AcProtocol.fromProfileId("kelvinator-ac"))
    }

    @Test
    fun `ac protocol capability flags restrict unsupported controls honestly`() {
        assertFalse(AcProtocol.COOLIX_24BIT.capabilities.supportsEco)
        assertFalse(AcProtocol.MIDEA_48.capabilities.supportsHorizontalSwing)
        assertFalse(AcProtocol.SHARP_AC.capabilities.supportsHorizontalSwing)
        assertTrue(AcProtocol.DAIKIN_ARC.capabilities.supportsHorizontalSwing)
        assertTrue(AcProtocol.LG_28BIT.capabilities.supportsEco)
        assertTrue(AcProtocol.LG_28BIT.capabilities.supportsQuiet)
        assertTrue(AcProtocol.LG2_DUAL_28BIT.capabilities.supportsTurbo)
        assertTrue(AcProtocol.LG2_DUAL_28BIT.capabilities.supportsEco)
        assertTrue(AcProtocol.LG_ESAVER_28BIT.capabilities.supportsEco)
        assertTrue(AcProtocol.FUJITSU_AC.capabilities.supportsEco)
    }

    @Test
    fun `manual protocols cover all 17 native Rust protocol ids`() {
        assertEquals(17, ManualProtocol.entries.size)
        assertEquals((0..16).toList(), ManualProtocol.entries.map { it.nativeId }.sorted())
        assertEquals(ManualProtocol.NEC42, ManualProtocol.fromName("NEC42"))
        assertEquals(ManualProtocol.NEC42_EXT, ManualProtocol.fromName("NEC42ext"))
        assertEquals(ManualProtocol.RC5X, ManualProtocol.fromName("RC5X"))
        assertEquals(ManualProtocol.RCA, ManualProtocol.fromName("RCA"))
        assertEquals(ManualProtocol.PIONEER, ManualProtocol.fromName("Pioneer"))
        assertEquals(ManualProtocol.RC5_TOGGLE, ManualProtocol.fromName("RC5_TOGGLE"))
        assertEquals(ManualProtocol.RC6_TOGGLE, ManualProtocol.fromName("RC6_TOGGLE"))
    }
}
