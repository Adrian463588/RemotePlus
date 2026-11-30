package com.remoteplus.core.ai

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build

data class EdgeGalleryStatus(
    val isInstalled: Boolean,
    val versionName: String? = null,
    val packageName: String = EDGE_GALLERY_PACKAGE,
    val canLaunch: Boolean = false,
) {
    companion object {
        const val EDGE_GALLERY_PACKAGE = "com.google.ai.edge.gallery"
    }
}

/**
 * Compliant Android `<queries>` integration with Google AI Edge Gallery (`com.google.ai.edge.gallery`).
 * Never bypasses Scoped Storage `/Android/data/...`; relies cleanly on user-granted SAF folders/pickers or local API.
 */
object EdgeGalleryIntegration {
    fun inspect(context: Context): EdgeGalleryStatus {
        val pm = context.packageManager
        val info = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(
                    EdgeGalleryStatus.EDGE_GALLERY_PACKAGE,
                    PackageManager.PackageInfoFlags.of(0L),
                )
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(EdgeGalleryStatus.EDGE_GALLERY_PACKAGE, 0)
            }
        }.getOrNull() ?: return EdgeGalleryStatus(isInstalled = false)
        val launchIntent = buildLaunchIntent(pm)
        return EdgeGalleryStatus(
            isInstalled = true,
            versionName = info.versionName,
            canLaunch = launchIntent != null,
        )
    }

    fun buildLaunchIntent(pm: PackageManager): Intent? =
        pm.getLaunchIntentForPackage(EdgeGalleryStatus.EDGE_GALLERY_PACKAGE)?.apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
}
