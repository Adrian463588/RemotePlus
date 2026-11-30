package com.remoteplus.feature.devices

import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.os.Build
import com.remoteplus.core.designsystem.hasAllPermissions
import com.remoteplus.core.designsystem.requiredBluetoothDiscoveryPermissions
import kotlinx.coroutines.delay

data class DiscoveredBleDevice(
    val address: String,
    val name: String,
    val rssi: Int,
)

/**
 * Bounded user-initiated BLE advertisement scan.
 * Requires runtime Bluetooth/Location permissions already granted by the caller.
 */
@SuppressLint("MissingPermission")
suspend fun scanNearbyBleDevices(
    context: Context,
    durationMs: Long = 4_000L,
): Result<List<DiscoveredBleDevice>> {
    val requiredPerms = requiredBluetoothDiscoveryPermissions()
    if (!context.hasAllPermissions(requiredPerms)) {
        return Result.failure(SecurityException("Bluetooth scan permission not granted."))
    }
    val manager = context.getSystemService(BluetoothManager::class.java)
        ?: return Result.failure(IllegalStateException("Bluetooth hardware service is unavailable."))
    val adapter = manager.adapter
        ?: return Result.failure(IllegalStateException("Bluetooth adapter is unavailable on this device."))
    if (!adapter.isEnabled) {
        return Result.failure(IllegalStateException("Turn on Bluetooth in Android Settings to scan nearby BLE peripherals."))
    }
    val scanner = adapter.bluetoothLeScanner
        ?: return Result.failure(IllegalStateException("BLE scanner is unavailable while Bluetooth is turning off."))

    val found = LinkedHashMap<String, DiscoveredBleDevice>()
    val canReadName = Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
        context.hasAllPermissions(listOf(android.Manifest.permission.BLUETOOTH_CONNECT))

    val callback = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            val device = result.device ?: return
            val address = device.address ?: return
            val name = if (canReadName) {
                runCatching { device.name }.getOrNull()?.takeIf { it.isNotBlank() }
            } else {
                null
            } ?: runCatching { result.scanRecord?.deviceName }.getOrNull()?.takeIf { it.isNotBlank() }
                ?: "BLE Peripheral"
            found[address] = DiscoveredBleDevice(
                address = address,
                name = name,
                rssi = result.rssi,
            )
        }
    }

    return try {
        val settings = ScanSettings.Builder()
            .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
            .build()
        scanner.startScan(null, settings, callback)
        delay(durationMs.coerceIn(1_500L, 10_000L))
        Result.success(found.values.sortedByDescending { it.rssi })
    } catch (se: SecurityException) {
        Result.failure(se)
    } catch (t: Throwable) {
        Result.failure(IllegalStateException(t.message ?: "Bluetooth scan failed cleanly."))
    } finally {
        runCatching { scanner.stopScan(callback) }
    }
}
