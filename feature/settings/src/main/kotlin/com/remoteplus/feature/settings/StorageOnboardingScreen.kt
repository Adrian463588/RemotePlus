package com.remoteplus.feature.settings

import android.content.res.Configuration
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.remoteplus.core.database.AppPreferencesRepository
import com.remoteplus.core.database.SafWorkspaceManager
import com.remoteplus.core.designsystem.ReceiptBanner
import com.remoteplus.core.designsystem.RemotePlusLayout as Layout
import com.remoteplus.core.designsystem.RemotePlusTheme
import com.remoteplus.core.designsystem.RemoteSketch
import com.remoteplus.core.designsystem.rememberSafeLauncher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun StorageOnboardingRoute(
    safWorkspaceManager: SafWorkspaceManager,
    preferencesRepository: AppPreferencesRepository,
    onRefreshModelStorage: suspend () -> Unit,
    onCompleted: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var isBusy by remember { mutableStateOf(false) }
    var statusBanner by remember { mutableStateOf<String?>(null) }

    val launchTreePicker = rememberSafeLauncher(
        contract = ActivityResultContracts.OpenDocumentTree(),
        onLaunchError = { msg -> statusBanner = msg },
    ) { uri ->
        if (uri == null) return@rememberSafeLauncher
        scope.launch(Dispatchers.Main) {
            isBusy = true
            statusBanner = null
            val res = safWorkspaceManager.attachWorkspaceFolder(uri)
            if (res.success || res.warnings.isEmpty()) {
                preferencesRepository.markStorageOnboardingCompleted()
                onRefreshModelStorage()
                withContext(Dispatchers.Main) {
                    isBusy = false
                    onCompleted()
                }
            } else {
                withContext(Dispatchers.Main) {
                    isBusy = false
                    statusBanner = res.summary
                }
            }
        }
    }

    StorageOnboardingScreen(
        isBusy = isBusy,
        errorMessage = statusBanner,
        onSelectFolder = {
            statusBanner = null
            launchTreePicker(null)
        },
        onUseAppPrivateStorage = {
            scope.launch(Dispatchers.Main) {
                isBusy = true
                safWorkspaceManager.useAppPrivateOnly()
                preferencesRepository.markStorageOnboardingCompleted()
                onRefreshModelStorage()
                withContext(Dispatchers.Main) {
                    isBusy = false
                    onCompleted()
                }
            }
        },
    )
}

@Composable
fun StorageOnboardingScreen(
    isBusy: Boolean = false,
    errorMessage: String? = null,
    onSelectFolder: () -> Unit = {},
    onUseAppPrivateStorage: () -> Unit = {},
) {
    val colors = MaterialTheme.colorScheme
    val typography = MaterialTheme.typography

    Scaffold(contentWindowInsets = WindowInsets.safeDrawing) { insets ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(insets),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = Layout.maxContentWidth)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = Layout.screenPadding, vertical = Layout.space24),
                verticalArrangement = Arrangement.spacedBy(Layout.space16),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                RemoteSketch(modifier = Modifier.size(64.dp))
                Text(
                    text = "Choose Workspace Folder",
                    style = typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.semantics { heading() },
                )
                Text(
                    text = "Keep your devices, remotes, automations, AI chats, and downloaded offline model safe in a RemotePlus folder across app updates or reinstalls.",
                    style = typography.bodyMedium,
                    color = colors.onSurfaceVariant,
                )

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    color = colors.surface,
                    border = BorderStroke(1.dp, colors.outline),
                ) {
                    Column(
                        modifier = Modifier.padding(Layout.space16),
                        verticalArrangement = Arrangement.spacedBy(Layout.space8),
                    ) {
                        Text(
                            text = "Structured RemotePlus/ Layout",
                            style = typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = "• models/, devices/, profiles/, automation/, energy/, ai/sessions/, backups/\n" +
                                "• Sensitive Wi-Fi keys and tokens stay encrypted in Android Keystore and are never written in plaintext.\n" +
                                "• You can change or reconnect your workspace folder anytime in Settings.",
                            style = typography.bodySmall,
                            color = colors.onSurfaceVariant,
                        )
                    }
                }

                errorMessage?.let { msg ->
                    ReceiptBanner(
                        title = "Workspace Storage",
                        detail = msg,
                        isPositive = false,
                    )
                }

                if (isBusy) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }

                Button(
                    onClick = onSelectFolder,
                    enabled = !isBusy,
                    modifier = Modifier.fillMaxWidth().heightIn(min = Layout.minTouch),
                ) {
                    Text("Select Storage Folder")
                }

                OutlinedButton(
                    onClick = onUseAppPrivateStorage,
                    enabled = !isBusy,
                    modifier = Modifier.fillMaxWidth().heightIn(min = Layout.minTouch),
                ) {
                    Text("Use App-Private Storage")
                }

                Spacer(modifier = Modifier.height(Layout.space8))
            }
        }
    }
}

@Preview(showBackground = true)
@Preview(uiMode = Configuration.UI_MODE_NIGHT_YES, showBackground = true)
@Composable
private fun StorageOnboardingPreview() {
    RemotePlusTheme {
        StorageOnboardingScreen()
    }
}
