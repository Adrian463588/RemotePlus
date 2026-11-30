package com.remoteplus.core.remote

import android.content.Context
import android.hardware.usb.UsbManager
import com.remoteplus.core.model.ExternalIrReceiverStatus

/** Inspects USB host devices and exposes an honest unsupported gate when no verified IR capture adapter exists. */
class ExternalIrReceiverProbe(private val context: Context) {
    fun probe(): ExternalIrReceiverStatus {
        val usbManager = try {
            context.applicationContext.getSystemService(Context.USB_SERVICE) as? UsbManager
        } catch (_: RuntimeException) {
            null
        } ?: return ExternalIrReceiverStatus.UnsupportedNotAttached

        val devices = try {
            usbManager.deviceList?.values.orEmpty()
        } catch (_: SecurityException) {
            emptyList()
        }
        val firstUsb = devices.firstOrNull()
            ?: return ExternalIrReceiverStatus.UnsupportedNotAttached

        return ExternalIrReceiverStatus.UnsupportedUnverifiedUsb(
            vendorId = firstUsb.vendorId,
            productId = firstUsb.productId,
            deviceName = firstUsb.productName ?: firstUsb.deviceName,
        )
    }
}
