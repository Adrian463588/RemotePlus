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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Multi-instance Home Screen widget controlling any saved IR (AC, TV) or local LAN/Tuya device
 * directly through [RemotePlusContainer.universalDispatcher] without launching the main app UI.
 */
class DeviceRemoteWidgetProvider : AppWidgetProvider() {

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
                    val container = RemotePlusContainer.getInstance(appContext)
                    val executor = buildExecutor(container)
                    val store = WidgetPreferencesStore(appContext)
                    for (widgetId in appWidgetIds) {
                        val target = store.getTargetUniversalId(widgetId)
                        val snapshot = executor.loadDeviceSnapshot(target)
                        updateWidgetUi(appContext, appWidgetManager, store, widgetId, snapshot)
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action != ACTION_WIDGET_CONTROL) return

        val appWidgetId = intent.getIntExtra(EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        val actionName = intent.getStringExtra(EXTRA_WIDGET_ACTION).orEmpty()
        val action = WidgetRemoteAction.entries.firstOrNull { it.name == actionName } ?: return
        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) return

        val pendingResult = goAsync()
        val appContext = context.applicationContext
        ioScope.launch {
            try {
                withTimeoutOrNull(WIDGET_OP_TIMEOUT_MS) {
                    val container = RemotePlusContainer.getInstance(appContext)
                    val executor = buildExecutor(container)
                    val store = WidgetPreferencesStore(appContext)
                    val target = store.getTargetUniversalId(appWidgetId)
                    if (target.isNullOrBlank()) {
                        val unconfigured = executor.loadDeviceSnapshot(null)
                        updateWidgetUi(
                            appContext,
                            AppWidgetManager.getInstance(appContext),
                            store,
                            appWidgetId,
                            unconfigured,
                        )
                        return@withTimeoutOrNull
                    }

                    val outcome = executor.executeRemoteAction(target, action)
                    store.setRemoteFeedback(appWidgetId, outcome.feedbackText, outcome.isSuccess)
                    updateWidgetUi(
                        appContext,
                        AppWidgetManager.getInstance(appContext),
                        store,
                        appWidgetId,
                        outcome.snapshot,
                    )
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
        const val ACTION_WIDGET_CONTROL = "com.remoteplus.widget.ACTION_REMOTE_CONTROL"
        const val EXTRA_APPWIDGET_ID = AppWidgetManager.EXTRA_APPWIDGET_ID
        const val EXTRA_WIDGET_ACTION = "com.remoteplus.widget.EXTRA_ACTION"
        private const val WIDGET_OP_TIMEOUT_MS = 8_500L
        private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        internal fun buildExecutor(container: RemotePlusContainer): WidgetActionExecutor =
            WidgetActionExecutor(
                deviceRepo = container.repository,
                smartRepo = container.smartHomeRepository,
                dispatcher = container.universalDispatcher,
                intentRouter = container.intentRouter,
            )

        suspend fun refreshWidget(context: Context, appWidgetId: Int) {
            val appContext = context.applicationContext
            val manager = AppWidgetManager.getInstance(appContext)
            val store = WidgetPreferencesStore(appContext)
            val executor = buildExecutor(RemotePlusContainer.getInstance(appContext))
            val snapshot = executor.loadDeviceSnapshot(store.getTargetUniversalId(appWidgetId))
            updateWidgetUi(appContext, manager, store, appWidgetId, snapshot)
        }

        suspend fun refreshWidgetsForTarget(context: Context, targetUniversalId: String) {
            val appContext = context.applicationContext
            val manager = AppWidgetManager.getInstance(appContext)
            val allIds = manager.getAppWidgetIds(ComponentName(appContext, DeviceRemoteWidgetProvider::class.java))
            if (allIds.isEmpty()) return
            val store = WidgetPreferencesStore(appContext)
            val boundIds = store.findWidgetIdsForTarget(allIds, targetUniversalId)
            if (boundIds.isEmpty()) return
            val executor = buildExecutor(RemotePlusContainer.getInstance(appContext))
            val snapshot = executor.loadDeviceSnapshot(targetUniversalId)
            boundIds.forEach { widgetId ->
                updateWidgetUi(appContext, manager, store, widgetId, snapshot)
            }
        }

        private fun updateWidgetUi(
            context: Context,
            manager: AppWidgetManager,
            store: WidgetPreferencesStore,
            appWidgetId: Int,
            snapshot: WidgetRemoteSnapshot,
        ) {
            val layoutId = when (snapshot.kind) {
                WidgetDeviceKind.AC -> R.layout.widget_remote_ac
                WidgetDeviceKind.TV -> R.layout.widget_remote_tv
                WidgetDeviceKind.SMART_PLUG -> R.layout.widget_remote_plug
                WidgetDeviceKind.SMART_BULB -> R.layout.widget_remote_bulb
                WidgetDeviceKind.UNAVAILABLE -> R.layout.widget_remote_unconfigured
            }
            val views = RemoteViews(context.packageName, layoutId)
            val configIntent = Intent(context, DeviceWidgetConfigureActivity::class.java).apply {
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
            }
            val configPending = PendingIntent.getActivity(
                context,
                appWidgetId * 100 + 99,
                configIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )

            if (snapshot.kind == WidgetDeviceKind.UNAVAILABLE) {
                views.setTextViewText(R.id.widget_title, snapshot.title)
                views.setTextViewText(R.id.widget_subtitle, snapshot.stateSummary)
                views.setOnClickPendingIntent(R.id.widget_root, configPending)
                manager.updateAppWidget(appWidgetId, views)
                return
            }

            views.setTextViewText(R.id.widget_title, snapshot.title)
            views.setTextViewText(R.id.widget_subtitle, snapshot.subtitle)
            views.setOnClickPendingIntent(R.id.widget_header_tap, configPending)

            when (snapshot.kind) {
                WidgetDeviceKind.AC -> {
                    views.setTextViewText(R.id.widget_state_badge, snapshot.stateSummary)
                    bindActionButton(context, views, R.id.btn_ac_temp_down, appWidgetId, WidgetRemoteAction.AC_TEMP_DOWN)
                    bindActionButton(context, views, R.id.btn_ac_power, appWidgetId, WidgetRemoteAction.AC_POWER_TOGGLE)
                    bindActionButton(context, views, R.id.btn_ac_temp_up, appWidgetId, WidgetRemoteAction.AC_TEMP_UP)
                    bindActionButton(context, views, R.id.btn_ac_mode, appWidgetId, WidgetRemoteAction.AC_MODE_NEXT)
                }
                WidgetDeviceKind.TV -> {
                    bindActionButton(context, views, R.id.btn_tv_power, appWidgetId, WidgetRemoteAction.TV_POWER)
                    bindActionButton(context, views, R.id.btn_tv_mute, appWidgetId, WidgetRemoteAction.TV_MUTE)
                    bindActionButton(context, views, R.id.btn_tv_vol_down, appWidgetId, WidgetRemoteAction.TV_VOL_DOWN)
                    bindActionButton(context, views, R.id.btn_tv_vol_up, appWidgetId, WidgetRemoteAction.TV_VOL_UP)
                    bindActionButton(context, views, R.id.btn_tv_ch_down, appWidgetId, WidgetRemoteAction.TV_CH_DOWN)
                    bindActionButton(context, views, R.id.btn_tv_ch_up, appWidgetId, WidgetRemoteAction.TV_CH_UP)
                }
                WidgetDeviceKind.SMART_PLUG -> {
                    views.setTextViewText(R.id.widget_state_badge, snapshot.stateSummary)
                    bindActionButton(context, views, R.id.btn_plug_power, appWidgetId, WidgetRemoteAction.IOT_POWER_TOGGLE)
                    bindActionButton(context, views, R.id.btn_plug_refresh, appWidgetId, WidgetRemoteAction.IOT_REFRESH)
                }
                WidgetDeviceKind.SMART_BULB -> {
                    views.setTextViewText(R.id.widget_state_badge, snapshot.stateSummary)
                    bindActionButton(context, views, R.id.btn_bulb_power, appWidgetId, WidgetRemoteAction.IOT_POWER_TOGGLE)
                    bindActionButton(context, views, R.id.btn_bulb_25, appWidgetId, WidgetRemoteAction.BULB_BRIGHTNESS_25)
                    bindActionButton(context, views, R.id.btn_bulb_60, appWidgetId, WidgetRemoteAction.BULB_BRIGHTNESS_60)
                    bindActionButton(context, views, R.id.btn_bulb_100, appWidgetId, WidgetRemoteAction.BULB_BRIGHTNESS_100)
                }
                WidgetDeviceKind.UNAVAILABLE -> Unit
            }

            val feedback = store.getRemoteFeedback(appWidgetId)
            if (feedback != null) {
                views.setViewVisibility(R.id.widget_feedback, View.VISIBLE)
                views.setTextViewText(R.id.widget_feedback, feedback.first)
                val colorRes = if (feedback.second) R.color.widget_primary else R.color.widget_error_text
                views.setTextColor(R.id.widget_feedback, ContextCompat.getColor(context, colorRes))
            } else {
                views.setViewVisibility(R.id.widget_feedback, View.GONE)
            }

            manager.updateAppWidget(appWidgetId, views)
        }

        private fun bindActionButton(
            context: Context,
            views: RemoteViews,
            viewId: Int,
            appWidgetId: Int,
            action: WidgetRemoteAction,
        ) {
            val actionIntent = Intent(context, DeviceRemoteWidgetProvider::class.java).apply {
                this.action = ACTION_WIDGET_CONTROL
                putExtra(EXTRA_APPWIDGET_ID, appWidgetId)
                putExtra(EXTRA_WIDGET_ACTION, action.name)
            }
            val pending = PendingIntent.getBroadcast(
                context,
                appWidgetId * 100 + action.ordinal,
                actionIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            views.setOnClickPendingIntent(viewId, pending)
        }
    }
}
