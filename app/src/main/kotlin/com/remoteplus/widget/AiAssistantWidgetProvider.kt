package com.remoteplus.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews
import androidx.core.content.ContextCompat
import com.remoteplus.R
import com.remoteplus.RemotePlusContainer
import com.remoteplus.core.model.AppLanguage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Home Screen AI Chatbot widget supporting one-tap inline device commands as well as tap-to-prompt
 * voice or text input routed through [com.remoteplus.core.ai.AssistantIntentRouter] -> real IR/LAN transports.
 */
class AiAssistantWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        val pendingResult = goAsync()
        val appContext = context.applicationContext
        ioScope.launch {
            try {
                withTimeoutOrNull(WIDGET_OP_TIMEOUT_MS) {
                    refreshWidgetIds(appContext, appWidgetManager, appWidgetIds)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action != ACTION_AI_QUICK_COMMAND) return

        val appWidgetId = intent.getIntExtra(EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        val prompt = intent.getStringExtra(EXTRA_AI_PROMPT).orEmpty().trim()
        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID || prompt.isEmpty()) return

        val pendingResult = goAsync()
        val appContext = context.applicationContext
        ioScope.launch {
            try {
                withTimeoutOrNull(WIDGET_OP_TIMEOUT_MS) {
                    val container = RemotePlusContainer.getInstance(appContext)
                    val isId = runCatching { container.preferencesRepository.preferences.first().language }
                        .getOrDefault(AppLanguage.ENGLISH) == AppLanguage.INDONESIAN
                    val executor = DeviceRemoteWidgetProvider.buildExecutor(container)
                    val result = executor.executeAiPrompt(prompt, isIdPreferred = isId)
                    val store = WidgetPreferencesStore(appContext)
                    store.setAiFeedback(appWidgetId, prompt, result.statusText, result.isSuccess)
                    refreshWidgetIds(appContext, AppWidgetManager.getInstance(appContext), intArrayOf(appWidgetId))
                    result.affectedUniversalId?.let { targetId ->
                        DeviceRemoteWidgetProvider.refreshWidgetsForTarget(appContext, targetId)
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        val store = WidgetPreferencesStore(context.applicationContext)
        appWidgetIds.forEach(store::clearWidget)
    }

    companion object {
        const val ACTION_AI_QUICK_COMMAND = "com.remoteplus.widget.ACTION_AI_QUICK_COMMAND"
        const val EXTRA_APPWIDGET_ID = AppWidgetManager.EXTRA_APPWIDGET_ID
        const val EXTRA_AI_PROMPT = "com.remoteplus.widget.EXTRA_AI_PROMPT"
        private const val WIDGET_OP_TIMEOUT_MS = 8_500L
        private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        suspend fun refreshAll(context: Context) {
            val appContext = context.applicationContext
            val manager = AppWidgetManager.getInstance(appContext)
            val ids = manager.getAppWidgetIds(ComponentName(appContext, AiAssistantWidgetProvider::class.java))
            if (ids.isEmpty()) return
            refreshWidgetIds(appContext, manager, ids)
        }

        suspend fun refreshWidget(context: Context, appWidgetId: Int) {
            val appContext = context.applicationContext
            refreshWidgetIds(appContext, AppWidgetManager.getInstance(appContext), intArrayOf(appWidgetId))
        }

        private suspend fun refreshWidgetIds(
            context: Context,
            manager: AppWidgetManager,
            appWidgetIds: IntArray,
        ) {
            val container = RemotePlusContainer.getInstance(context)
            val isId = runCatching { container.preferencesRepository.preferences.first().language }
                .getOrDefault(AppLanguage.ENGLISH) == AppLanguage.INDONESIAN
            val executor = DeviceRemoteWidgetProvider.buildExecutor(container)
            val quickPrompts = executor.buildQuickPrompts(isIdPreferred = isId)
            val store = WidgetPreferencesStore(context)

            for (widgetId in appWidgetIds) {
                val views = RemoteViews(context.packageName, R.layout.widget_ai_assistant)
                val promptIntent = Intent(context, AiWidgetPromptActivity::class.java).apply {
                    putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                val promptPending = PendingIntent.getActivity(
                    context,
                    widgetId * 100 + 1,
                    promptIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )
                views.setOnClickPendingIntent(R.id.widget_ai_prompt_trigger, promptPending)

                bindQuickButton(context, views, R.id.btn_ai_quick_1, widgetId, 10, quickPrompts.getOrNull(0))
                bindQuickButton(context, views, R.id.btn_ai_quick_2, widgetId, 11, quickPrompts.getOrNull(1))

                val (_, reply, ok) = store.getAiFeedback(widgetId)
                if (reply != null) {
                    views.setTextViewText(R.id.widget_ai_status, reply)
                    val colorRes = if (ok) R.color.widget_primary else R.color.widget_error_text
                    views.setTextColor(R.id.widget_ai_status, ContextCompat.getColor(context, colorRes))
                } else {
                    views.setTextViewText(R.id.widget_ai_status, context.getString(R.string.widget_ai_ready_hint))
                    views.setTextColor(R.id.widget_ai_status, ContextCompat.getColor(context, R.color.widget_primary))
                }

                manager.updateAppWidget(widgetId, views)
            }
        }

        private fun bindQuickButton(
            context: Context,
            views: RemoteViews,
            viewId: Int,
            appWidgetId: Int,
            slotOffset: Int,
            promptText: String?,
        ) {
            if (promptText.isNullOrBlank()) {
                views.setViewVisibility(viewId, View.GONE)
                return
            }
            views.setViewVisibility(viewId, View.VISIBLE)
            views.setTextViewText(viewId, promptText)
            val quickIntent = Intent(context, AiAssistantWidgetProvider::class.java).apply {
                action = ACTION_AI_QUICK_COMMAND
                putExtra(EXTRA_APPWIDGET_ID, appWidgetId)
                putExtra(EXTRA_AI_PROMPT, promptText)
            }
            val pending = PendingIntent.getBroadcast(
                context,
                appWidgetId * 100 + slotOffset,
                quickIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            views.setOnClickPendingIntent(viewId, pending)
        }
    }
}
