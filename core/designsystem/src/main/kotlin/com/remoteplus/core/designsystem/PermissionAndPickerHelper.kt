package com.remoteplus.core.designsystem

import android.Manifest
import android.app.Activity
import android.bluetooth.BluetoothManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import androidx.activity.compose.ManagedActivityResultLauncher
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContract
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner

enum class PermissionUiState {
    NOT_REQUESTED,
    GRANTED,
    DENIED,
    PERMANENTLY_DENIED,
    HARDWARE_UNAVAILABLE,
}

data class PermissionController(
    val state: PermissionUiState,
    val request: () -> Unit,
    val openSettings: () -> Unit,
)

tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

fun Context.hasAllPermissions(permissions: List<String>): Boolean =
    permissions.all {
        ContextCompat.checkSelfPermission(this, it) == PackageManager.PERMISSION_GRANTED
    }

fun Context.hasCameraHardware(): Boolean =
    packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY)

fun Context.isBluetoothHardwareAvailable(): Boolean =
    packageManager.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH_LE) ||
        getSystemService(BluetoothManager::class.java)?.adapter != null

fun Context.isBluetoothEnabled(): Boolean =
    runCatching { getSystemService(BluetoothManager::class.java)?.adapter?.isEnabled == true }
        .getOrDefault(false)

fun requiredWifiDiscoveryPermissions(): List<String> =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        listOf(Manifest.permission.NEARBY_WIFI_DEVICES)
    } else {
        emptyList()
    }

fun requiredBluetoothDiscoveryPermissions(): List<String> =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        listOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
    } else {
        listOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
    }

fun Context.openAppSettingsSafe(): Boolean {
    val activity = findActivity()
    val intent = Intent(
        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
        Uri.fromParts("package", packageName, null),
    ).apply {
        if (activity == null) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    return runCatching {
        (activity ?: this).startActivity(intent)
        true
    }.getOrDefault(false)
}

fun Context.openExactAlarmSettingsSafe(): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return false
    val activity = findActivity()
    val intent = Intent(
        Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
        Uri.fromParts("package", packageName, null),
    ).apply {
        if (activity == null) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    return runCatching {
        (activity ?: this).startActivity(intent)
        true
    }.getOrDefault(false)
}

fun resolveMultiPermissionState(
    context: Context,
    permissions: List<String>,
    hardwareAvailable: Boolean,
    wasRequested: Boolean,
): PermissionUiState {
    if (!hardwareAvailable) return PermissionUiState.HARDWARE_UNAVAILABLE
    if (permissions.isEmpty() || context.hasAllPermissions(permissions)) {
        return PermissionUiState.GRANTED
    }
    if (!wasRequested) return PermissionUiState.NOT_REQUESTED
    val activity = context.findActivity() ?: return PermissionUiState.DENIED
    val shouldShowRationale = permissions.any { perm ->
        ContextCompat.checkSelfPermission(context, perm) != PackageManager.PERMISSION_GRANTED &&
            ActivityCompat.shouldShowRequestPermissionRationale(activity, perm)
    }
    return if (shouldShowRationale) {
        PermissionUiState.DENIED
    } else {
        PermissionUiState.PERMANENTLY_DENIED
    }
}

@Composable
fun rememberPermissionController(
    permission: String,
    hardwareAvailable: Boolean = true,
    onGranted: () -> Unit = {},
    onDenied: (PermissionUiState) -> Unit = {},
    onLaunchError: (String) -> Unit = {},
): PermissionController = rememberMultiPermissionController(
    permissions = remember(permission) { listOf(permission) },
    hardwareAvailable = hardwareAvailable,
    onGranted = onGranted,
    onDenied = onDenied,
    onLaunchError = onLaunchError,
)

@Composable
fun rememberMultiPermissionController(
    permissions: List<String>,
    hardwareAvailable: Boolean = true,
    onGranted: () -> Unit = {},
    onDenied: (PermissionUiState) -> Unit = {},
    onLaunchError: (String) -> Unit = {},
): PermissionController {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var wasRequested by remember(permissions) { mutableStateOf(false) }
    var state by remember(permissions, hardwareAvailable) {
        mutableStateOf(resolveMultiPermissionState(context, permissions, hardwareAvailable, wasRequested))
    }
    var lastRequestElapsedMs by remember { mutableLongStateOf(0L) }

    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) { result ->
        wasRequested = true
        val allGranted = permissions.all { perm ->
            result[perm] == true ||
                ContextCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED
        }
        val next = if (!hardwareAvailable) {
            PermissionUiState.HARDWARE_UNAVAILABLE
        } else if (allGranted) {
            PermissionUiState.GRANTED
        } else {
            resolveMultiPermissionState(context, permissions, true, wasRequested = true)
        }
        state = next
        if (next == PermissionUiState.GRANTED) {
            onGranted()
        } else {
            onDenied(next)
        }
    }

    DisposableEffect(lifecycleOwner, permissions, hardwareAvailable) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                state = resolveMultiPermissionState(context, permissions, hardwareAvailable, wasRequested)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    return remember(state, permissions, hardwareAvailable) {
        PermissionController(
            state = state,
            request = {
                if (!hardwareAvailable) {
                    state = PermissionUiState.HARDWARE_UNAVAILABLE
                    onDenied(PermissionUiState.HARDWARE_UNAVAILABLE)
                } else if (permissions.isEmpty() || context.hasAllPermissions(permissions)) {
                    state = PermissionUiState.GRANTED
                    onGranted()
                } else {
                    val now = SystemClock.elapsedRealtime()
                    if (now - lastRequestElapsedMs >= 450L) {
                        lastRequestElapsedMs = now
                        runCatching {
                            launcher.launch(permissions.toTypedArray())
                        }.onFailure { err ->
                            onLaunchError(formatLauncherError(err))
                        }
                    }
                }
            },
            openSettings = {
                if (!context.openAppSettingsSafe()) {
                    onLaunchError("Unable to open App Settings screen.")
                }
            },
        )
    }
}

@Composable
fun <I, O> rememberSafeLauncher(
    contract: ActivityResultContract<I, O>,
    cooldownMs: Long = 450L,
    onLaunchError: (String) -> Unit = {},
    onResult: (O) -> Unit,
): (I) -> Boolean {
    val launcher: ManagedActivityResultLauncher<I, O> = rememberLauncherForActivityResult(
        contract = contract,
        onResult = onResult,
    )
    var lastLaunchMs by remember { mutableLongStateOf(0L) }
    return remember(launcher, cooldownMs) {
        { input: I ->
            val now = SystemClock.elapsedRealtime()
            if (now - lastLaunchMs < cooldownMs) {
                false
            } else {
                lastLaunchMs = now
                runCatching {
                    launcher.launch(input)
                    true
                }.getOrElse { err ->
                    onLaunchError(formatLauncherError(err))
                    false
                }
            }
        }
    }
}

fun formatLauncherError(err: Throwable): String = when (err) {
    is ActivityNotFoundException -> "No compatible Android system picker or settings screen was found."
    is SecurityException -> "Permission denied while opening requested Android system component."
    else -> err.message ?: "Unable to launch system dialog."
}
