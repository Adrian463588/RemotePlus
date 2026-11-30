package com.remoteplus.core.iot

import com.remoteplus.core.iot.discovery.QrParseResult
import com.remoteplus.core.iot.discovery.QrProvisioningParser
import com.remoteplus.core.model.DeviceCategory
import com.remoteplus.core.model.TransportType
import com.remoteplus.core.model.TuyaDpsProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class QrProvisioningParserTest {
    @Test
    fun `valid local LAN JSON QR parses smart pump cleanly`() {
        val raw = """
            {
              "ip":"192.168.1.44",
              "deviceId":"bf88aabb11",
              "localKey":"0123456789abcdef",
              "protocol":"tuya",
              "protocolVersion":"3.4",
              "category":"SMART_PUMP",
              "name":"Pompa Air Belakang"
            }
        """.trimIndent()
        val parsed = QrProvisioningParser.parse(raw)
        assertTrue(parsed is QrParseResult.ValidLanDevice)
        val payload = (parsed as QrParseResult.ValidLanDevice).payload
        assertEquals("192.168.1.44", payload.ipAddress)
        assertEquals(6668, payload.port)
        assertEquals(TransportType.TUYA_LAN, payload.transportType)
        assertEquals(DeviceCategory.SMART_PUMP, payload.category)
        assertEquals(TuyaDpsProfile.TUYA_PUMP_PLUG, payload.dpsProfile)
    }

    @Test
    fun `public internet IP and Matter onboarding strings are rejected or disclosed honestly`() {
        val publicIp = QrProvisioningParser.parse(
            """{"ip":"8.8.8.8","deviceId":"abc","localKey":"0123456789abcdef","protocol":"tuya"}""",
        )
        assertTrue(publicIp is QrParseResult.Invalid)
        assertTrue((publicIp as QrParseResult.Invalid).error.contains("RFC1918"))

        val matterQr = QrProvisioningParser.parse("MT:Y.K9042C00KA0648G00")
        assertTrue(matterQr is QrParseResult.UnsupportedMatter)
    }

    @Test
    fun `remoteplus uri format parses mqtt plug offline`() {
        val uri = "remoteplus://pair?ip=10.0.0.25&deviceId=tasmota_living&protocol=mqtt&name=Living%20Plug"
        val res = QrProvisioningParser.parse(uri)
        assertTrue(res is QrParseResult.ValidLanDevice)
        val payload = (res as QrParseResult.ValidLanDevice).payload
        assertEquals(1883, payload.port)
        assertEquals("Living Plug", payload.name)
        assertEquals(TransportType.MQTT, payload.transportType)
    }
}
