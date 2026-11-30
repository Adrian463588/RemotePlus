package com.remoteplus.core.iot.adapters

import java.net.Inet4Address
import java.net.InetAddress

/**
 * Guards every outbound LAN transport against accidental public-internet / SSRF requests.
 * Only RFC1918 private LAN, IPv4 link-local (169.254.0.0/16), or IPv4 loopback (tests) are allowed.
 */
object LanAddressValidator {
    fun isAllowedLocalHost(host: String): Boolean {
        val cleaned = host.trim()
        if (cleaned.isEmpty()) return false
        if (cleaned.contains("://") || cleaned.contains("/") || cleaned.contains("?")) return false

        val addr = try {
            InetAddress.getByName(cleaned)
        } catch (_: Exception) {
            return false
        }
        return addr is Inet4Address && (addr.isSiteLocalAddress || addr.isLinkLocalAddress || addr.isLoopbackAddress)
    }

    fun requirePrivateLocalIp(ip: String): String {
        val cleaned = ip.trim()
        require(isAllowedLocalHost(cleaned)) {
            "Host '$cleaned' is outside allowed private LAN / loopback ranges."
        }
        return cleaned
    }
}
