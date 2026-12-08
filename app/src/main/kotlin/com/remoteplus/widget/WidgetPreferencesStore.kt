package com.remoteplus.widget

import android.content.Context
import android.content.SharedPreferences

/**
 * Isolated per-instance storage for both [DeviceRemoteWidgetProvider] and [AiAssistantWidgetProvider].
 * Backed by SharedPreferences so multiple pinned widgets remain independent across process restarts.
 */
class WidgetPreferencesStore(private val prefs: SharedPreferences) {
    constructor(context: Context) : this(
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE),
    )

    fun getTargetUniversalId(appWidgetId: Int): String? =
        prefs.getString("$KEY_TARGET_PREFIX$appWidgetId", null)?.takeIf { it.isNotBlank() }

    fun setTargetUniversalId(appWidgetId: Int, targetUniversalId: String) {
        prefs.edit()
            .putString("$KEY_TARGET_PREFIX$appWidgetId", targetUniversalId.trim())
            .remove("$KEY_FEEDBACK_PREFIX$appWidgetId")
            .apply()
    }

    fun getRemoteFeedback(appWidgetId: Int): Pair<String, Boolean>? {
        val text = prefs.getString("$KEY_FEEDBACK_PREFIX$appWidgetId", null)?.takeIf { it.isNotBlank() } ?: return null
        val ok = prefs.getBoolean("$KEY_FEEDBACK_OK_PREFIX$appWidgetId", true)
        return text to ok
    }

    fun setRemoteFeedback(appWidgetId: Int, feedback: String, isPositive: Boolean) {
        prefs.edit()
            .putString("$KEY_FEEDBACK_PREFIX$appWidgetId", feedback)
            .putBoolean("$KEY_FEEDBACK_OK_PREFIX$appWidgetId", isPositive)
            .apply()
    }

    fun getAiFeedback(appWidgetId: Int): Triple<String?, String?, Boolean> {
        val prompt = prefs.getString("$KEY_AI_PROMPT_PREFIX$appWidgetId", null)?.takeIf { it.isNotBlank() }
        val reply = prefs.getString("$KEY_AI_REPLY_PREFIX$appWidgetId", null)?.takeIf { it.isNotBlank() }
        val ok = prefs.getBoolean("$KEY_AI_OK_PREFIX$appWidgetId", true)
        return Triple(prompt, reply, ok)
    }

    fun setAiFeedback(appWidgetId: Int, prompt: String, reply: String, isPositive: Boolean) {
        prefs.edit()
            .putString("$KEY_AI_PROMPT_PREFIX$appWidgetId", prompt)
            .putString("$KEY_AI_REPLY_PREFIX$appWidgetId", reply)
            .putBoolean("$KEY_AI_OK_PREFIX$appWidgetId", isPositive)
            .apply()
    }

    fun findWidgetIdsForTarget(appWidgetIds: IntArray, targetUniversalId: String): List<Int> =
        appWidgetIds.filter { id -> getTargetUniversalId(id) == targetUniversalId }

    fun clearWidget(appWidgetId: Int) {
        prefs.edit()
            .remove("$KEY_TARGET_PREFIX$appWidgetId")
            .remove("$KEY_FEEDBACK_PREFIX$appWidgetId")
            .remove("$KEY_FEEDBACK_OK_PREFIX$appWidgetId")
            .remove("$KEY_AI_PROMPT_PREFIX$appWidgetId")
            .remove("$KEY_AI_REPLY_PREFIX$appWidgetId")
            .remove("$KEY_AI_OK_PREFIX$appWidgetId")
            .apply()
    }

    private companion object {
        const val PREFS_NAME = "remoteplus_widgets"
        const val KEY_TARGET_PREFIX = "remote_target_"
        const val KEY_FEEDBACK_PREFIX = "remote_feedback_"
        const val KEY_FEEDBACK_OK_PREFIX = "remote_ok_"
        const val KEY_AI_PROMPT_PREFIX = "ai_prompt_"
        const val KEY_AI_REPLY_PREFIX = "ai_reply_"
        const val KEY_AI_OK_PREFIX = "ai_ok_"
    }
}
