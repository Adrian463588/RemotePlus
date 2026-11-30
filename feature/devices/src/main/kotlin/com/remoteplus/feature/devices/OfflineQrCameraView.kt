package com.remoteplus.feature.devices

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.ImageFormat
import android.graphics.SurfaceTexture
import android.hardware.camera2.CameraAccessException
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraManager
import android.media.ImageReader
import android.os.Handler
import android.os.HandlerThread
import android.view.Surface
import android.view.TextureView
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.zxing.BinaryBitmap
import com.google.zxing.MultiFormatReader
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.common.HybridBinarizer
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Offline Camera2 + ZXing QR code scanner view.
 * Guards CAMERA permission, lifecycle pause/stop release, and YUV plane padding bounds.
 */
@Composable
fun OfflineQrCameraView(
    onQrDetected: (String) -> Unit,
    onError: (String) -> Unit,
    onLifecyclePaused: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val latestOnDetected = rememberUpdatedState(onQrDetected)
    val latestOnError = rememberUpdatedState(onError)
    val latestOnPaused = rememberUpdatedState(onLifecyclePaused)
    val textureView = remember { TextureView(context) }

    DisposableEffect(context, lifecycleOwner) {
        val handlerThread = HandlerThread("RemotePlusQrCamera").apply { start() }
        val bgHandler = Handler(handlerThread.looper)
        val mainHandler = Handler(context.mainLooper)
        val decodedOnce = AtomicBoolean(false)
        val isDisposed = AtomicBoolean(false)
        val reader = MultiFormatReader()

        var cameraDevice: CameraDevice? = null
        var captureSession: CameraCaptureSession? = null
        var imageReader: ImageReader? = null
        var previewSurface: Surface? = null

        fun postError(msg: String) {
            if (!isDisposed.get()) mainHandler.post { latestOnError.value(msg) }
        }

        fun closeCameraResources() {
            runCatching { captureSession?.close() }
            captureSession = null
            runCatching { cameraDevice?.close() }
            cameraDevice = null
            runCatching { imageReader?.close() }
            imageReader = null
            runCatching { previewSurface?.release() }
            previewSurface = null
        }

        fun cleanup() {
            if (!isDisposed.compareAndSet(false, true)) return
            textureView.surfaceTextureListener = null
            closeCameraResources()
            handlerThread.quitSafely()
        }

        val lifecycleObserver = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                closeCameraResources()
                mainHandler.post { latestOnPaused.value() }
            }
        }
        lifecycleOwner.lifecycle.addObserver(lifecycleObserver)

        fun openCameraWhenReady(surfaceTexture: SurfaceTexture) {
            if (isDisposed.get()) return
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
                postError("Camera permission revoked.")
                return
            }
            val manager = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager
            if (manager == null) {
                postError("Camera service unavailable on this device.")
                return
            }
            val cameraId = runCatching {
                manager.cameraIdList.firstOrNull { id ->
                    manager.getCameraCharacteristics(id)
                        .get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK
                } ?: manager.cameraIdList.firstOrNull()
            }.getOrNull()
            if (cameraId == null) {
                postError("No camera lens detected; paste QR payload manually below.")
                return
            }

            surfaceTexture.setDefaultBufferSize(640, 480)
            val surface = Surface(surfaceTexture).also { previewSurface = it }
            val readerSurface = ImageReader.newInstance(640, 480, ImageFormat.YUV_420_888, 2).also { ir ->
                imageReader = ir
                ir.setOnImageAvailableListener({ r ->
                    val image = runCatching { r.acquireLatestImage() }.getOrNull() ?: return@setOnImageAvailableListener
                    try {
                        if (isDisposed.get() || decodedOnce.get()) return@setOnImageAvailableListener
                        val yPlane = image.planes.firstOrNull() ?: return@setOnImageAvailableListener
                        val text = decodeQrFromYPlane(
                            yPlane = yPlane,
                            width = image.width,
                            height = image.height,
                            reader = reader,
                        )
                        if (!text.isNullOrBlank() && decodedOnce.compareAndSet(false, true)) {
                            mainHandler.post {
                                if (!isDisposed.get()) latestOnDetected.value(text)
                            }
                        }
                    } catch (_: Throwable) {
                        // Never crash background analyzer thread on transient YUV buffer issues.
                    } finally {
                        runCatching { image.close() }
                    }
                }, bgHandler)
            }

            try {
                manager.openCamera(
                    cameraId,
                    object : CameraDevice.StateCallback() {
                        override fun onOpened(camera: CameraDevice) {
                            if (isDisposed.get() || !surface.isValid) {
                                runCatching { camera.close() }
                                return
                            }
                            cameraDevice = camera
                            val targets = listOf(surface, readerSurface.surface)
                            runCatching {
                                @Suppress("DEPRECATION")
                                camera.createCaptureSession(
                                    targets,
                                    object : CameraCaptureSession.StateCallback() {
                                        override fun onConfigured(session: CameraCaptureSession) {
                                            if (isDisposed.get() || !surface.isValid) {
                                                runCatching { session.close() }
                                                return
                                            }
                                            captureSession = session
                                            runCatching {
                                                val req = camera.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW).apply {
                                                    addTarget(surface)
                                                    addTarget(readerSurface.surface)
                                                }.build()
                                                session.setRepeatingRequest(req, null, bgHandler)
                                            }.onFailure { err ->
                                                postError(err.message ?: "Camera preview failed.")
                                            }
                                        }

                                        override fun onConfigureFailed(session: CameraCaptureSession) {
                                            postError("Failed to start camera preview session.")
                                        }
                                    },
                                    bgHandler,
                                )
                            }.onFailure { err ->
                                postError(err.message ?: "Camera preview init failed.")
                            }
                        }

                        override fun onDisconnected(camera: CameraDevice) {
                            runCatching { camera.close() }
                            cameraDevice = null
                            postError("Camera disconnected; paste QR payload manually or tap Start.")
                        }

                        override fun onError(camera: CameraDevice, error: Int) {
                            runCatching { camera.close() }
                            cameraDevice = null
                            val msg = when (error) {
                                ERROR_CAMERA_IN_USE, ERROR_MAX_CAMERAS_IN_USE -> "Camera is currently in use by another app."
                                ERROR_CAMERA_DISABLED -> "Camera is disabled by device policy."
                                else -> "Camera hardware error ($error)."
                            }
                            postError(msg)
                        }
                    },
                    bgHandler,
                )
            } catch (_: SecurityException) {
                postError("Camera permission missing; grant permission to scan QR codes.")
            } catch (err: CameraAccessException) {
                postError(err.message ?: "Unable to access camera hardware.")
            } catch (err: Throwable) {
                postError(err.message ?: "Unable to open camera.")
            }
        }

        if (textureView.isAvailable) {
            textureView.surfaceTexture?.let(::openCameraWhenReady)
        } else {
            textureView.surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                override fun onSurfaceTextureAvailable(surface: SurfaceTexture, width: Int, height: Int) {
                    openCameraWhenReady(surface)
                }

                override fun onSurfaceTextureSizeChanged(surface: SurfaceTexture, width: Int, height: Int) {}
                override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean {
                    closeCameraResources()
                    return true
                }

                override fun onSurfaceTextureUpdated(surface: SurfaceTexture) {}
            }
        }

        onDispose {
            lifecycleOwner.lifecycle.removeObserver(lifecycleObserver)
            cleanup()
        }
    }

    AndroidView(
        factory = { textureView },
        modifier = modifier.fillMaxSize(),
    )
}

internal fun decodeQrFromYPlane(
    yPlane: android.media.Image.Plane,
    width: Int,
    height: Int,
    reader: MultiFormatReader,
): String? {
    val packed = unpackYPlaneToPackedLuminance(
        buffer = yPlane.buffer,
        width = width,
        height = height,
        rowStride = yPlane.rowStride,
        pixelStride = yPlane.pixelStride,
    ) ?: return null
    return runCatching {
        val source = PlanarYUVLuminanceSource(packed, width, height, 0, 0, width, height, false)
        reader.decodeWithState(BinaryBitmap(HybridBinarizer(source)))?.text?.trim()
    }.also {
        reader.reset()
    }.getOrNull()
}

internal fun unpackYPlaneToPackedLuminance(
    buffer: java.nio.ByteBuffer,
    width: Int,
    height: Int,
    rowStride: Int,
    pixelStride: Int,
): ByteArray? {
    if (width <= 0 || height <= 0) return null
    buffer.rewind()
    val effectiveRowStride = rowStride.coerceAtLeast(width)
    val effectivePixelStride = pixelStride.coerceAtLeast(1)
    val packed = ByteArray(width * height)
    if (effectivePixelStride == 1 && effectiveRowStride == width && buffer.remaining() >= packed.size) {
        buffer.get(packed, 0, packed.size)
        return packed
    }
    val neededRowBytes = (width - 1) * effectivePixelStride + 1
    val rowBuffer = ByteArray(effectiveRowStride)
    for (row in 0 until height) {
        val remaining = buffer.remaining()
        if (remaining < neededRowBytes) return null
        val toRead = remaining.coerceAtMost(effectiveRowStride)
        buffer.get(rowBuffer, 0, toRead)
        if (effectivePixelStride == 1) {
            System.arraycopy(rowBuffer, 0, packed, row * width, width)
        } else {
            for (col in 0 until width) {
                val idx = col * effectivePixelStride
                if (idx < toRead) packed[row * width + col] = rowBuffer[idx]
            }
        }
    }
    return packed
}
