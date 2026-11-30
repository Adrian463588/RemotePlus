package com.remoteplus.core.designsystem

import android.content.ActivityNotFoundException
import org.junit.Assert.assertTrue
import org.junit.Test

class PermissionAndPickerHelperTest {
    @Test
    fun formatLauncherErrorExplainsMissingPickerAndSecurityErrors() {
        val missingPicker = formatLauncherError(ActivityNotFoundException("no docs"))
        val denied = formatLauncherError(SecurityException("revoked"))
        assertTrue(missingPicker.contains("system picker", ignoreCase = true))
        assertTrue(denied.contains("Permission denied", ignoreCase = true))
    }
}
