package com.remoteplus.widget

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import com.remoteplus.MainActivity
import com.remoteplus.R
import com.remoteplus.RemotePlusContainer
import com.remoteplus.core.designsystem.RemotePlusLayout as Layout
import com.remoteplus.core.designsystem.RemotePlusTheme
import kotlinx.coroutines.launch

/**
 * Widget configuration activity allowing users to bind each pinned [DeviceRemoteWidgetProvider]
 * instance to any saved IR or local LAN/Tuya device.
 */
class DeviceWidgetConfigureActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setResult(Activity.RESULT_CANCELED)

        val appWidgetId = intent?.extras?.getInt(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID,
        ) ?: AppWidgetManager.INVALID_APPWIDGET_ID
        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish()
            return
        }

        val container = RemotePlusContainer.getInstance(applicationContext)
        val executor = DeviceRemoteWidgetProvider.buildExecutor(container)
        val store = WidgetPreferencesStore(applicationContext)

        setContent {
            RemotePlusTheme {
                val colors = MaterialTheme.colorScheme
                val typography = MaterialTheme.typography
                var devices by remember { mutableStateOf<List<WidgetConfigurableDevice>>(emptyList()) }
                var loading by remember { mutableStateOf(true) }
                var saving by remember { mutableStateOf(false) }
                var query by remember { mutableStateOf("") }

                LaunchedEffect(Unit) {
                    devices = executor.listConfigurableDevices()
                    loading = false
                }

                val filtered = remember(devices, query) {
                    val q = query.trim().lowercase()
                    if (q.isEmpty()) devices
                    else devices.filter { d ->
                        d.name.lowercase().contains(q) ||
                            d.room.lowercase().contains(q) ||
                            d.brand.lowercase().contains(q)
                    }
                }

                Scaffold(contentWindowInsets = WindowInsets.safeDrawing) { insets ->
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(insets)
                            .padding(horizontal = Layout.screenPadding, vertical = Layout.space12),
                        verticalArrangement = Arrangement.spacedBy(Layout.space12),
                    ) {
                        Text(
                            text = stringResource(R.string.widget_config_title),
                            style = typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                        )

                        OutlinedTextField(
                            value = query,
                            onValueChange = { query = it },
                            placeholder = { Text(stringResource(R.string.widget_config_search)) },
                            singleLine = true,
                            shape = MaterialTheme.shapes.large,
                            modifier = Modifier.fillMaxWidth(),
                        )

                        if (loading || saving) {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        }

                        if (!loading && filtered.isEmpty()) {
                            Surface(
                                shape = MaterialTheme.shapes.large,
                                color = colors.surfaceVariant,
                                border = BorderStroke(1.dp, colors.outlineVariant),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(
                                    modifier = Modifier.padding(Layout.space16),
                                    verticalArrangement = Arrangement.spacedBy(Layout.space12),
                                ) {
                                    Text(
                                        text = stringResource(R.string.widget_config_empty),
                                        style = typography.bodyMedium,
                                        color = colors.onSurfaceVariant,
                                    )
                                    Button(
                                        onClick = {
                                            startActivity(
                                                Intent(this@DeviceWidgetConfigureActivity, MainActivity::class.java),
                                            )
                                            finish()
                                        },
                                        modifier = Modifier.defaultMinSize(minHeight = Layout.minTouch),
                                    ) {
                                        Text(stringResource(R.string.widget_ai_open_app))
                                    }
                                }
                            }
                        } else {
                            LazyColumn(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(Layout.space8),
                            ) {
                                items(filtered, key = { it.targetUniversalId }) { item ->
                                    Surface(
                                        onClick = {
                                            if (!saving) {
                                                saving = true
                                                lifecycleScope.launch {
                                                    store.setTargetUniversalId(appWidgetId, item.targetUniversalId)
                                                    DeviceRemoteWidgetProvider.refreshWidget(
                                                        applicationContext,
                                                        appWidgetId,
                                                    )
                                                    val ok = Intent().putExtra(
                                                        AppWidgetManager.EXTRA_APPWIDGET_ID,
                                                        appWidgetId,
                                                    )
                                                    setResult(Activity.RESULT_OK, ok)
                                                    finish()
                                                }
                                            }
                                        },
                                        shape = MaterialTheme.shapes.large,
                                        color = colors.surface,
                                        border = BorderStroke(1.dp, colors.outlineVariant),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .defaultMinSize(minHeight = 60.dp),
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(
                                                horizontal = Layout.space16,
                                                vertical = Layout.space12,
                                            ),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(Layout.space12),
                                        ) {
                                            Column(
                                                modifier = Modifier.weight(1f),
                                                verticalArrangement = Arrangement.spacedBy(2.dp),
                                            ) {
                                                Text(
                                                    text = item.name,
                                                    style = typography.titleSmall,
                                                    fontWeight = FontWeight.SemiBold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                                Text(
                                                    text = listOfNotNull(
                                                        item.room.takeIf { it.isNotBlank() },
                                                        item.brand.takeIf { it.isNotBlank() },
                                                        item.category.labelEn,
                                                    ).joinToString(" · "),
                                                    style = typography.bodySmall,
                                                    color = colors.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                            Surface(
                                                shape = MaterialTheme.shapes.small,
                                                color = colors.primaryContainer,
                                                contentColor = colors.onPrimaryContainer,
                                            ) {
                                                Text(
                                                    text = item.transportBadge,
                                                    style = typography.labelMedium,
                                                    fontWeight = FontWeight.SemiBold,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(Layout.space4))
                        OutlinedButton(
                            onClick = { finish() },
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = Layout.minTouch),
                        ) {
                            Text(stringResource(R.string.widget_config_cancel))
                        }
                    }
                }
            }
        }
    }
}
