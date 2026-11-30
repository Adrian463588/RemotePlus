package com.remoteplus.feature.settings

import com.remoteplus.core.model.AppLanguage
import com.remoteplus.core.model.AppThemePreference
import org.junit.Assert.assertEquals
import org.junit.Test

class ToolsSettingsContractTest {
    @Test
    fun `settings enum defaults map to English and System theme safely`() {
        val state = ToolsSettingsUiState()
        assertEquals(AppLanguage.ENGLISH, state.preferences.language)
        assertEquals(AppThemePreference.SYSTEM, state.preferences.theme)
    }
}
