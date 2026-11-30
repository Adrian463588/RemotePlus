package com.remoteplus.feature.devices

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.ImageFormat
import android.graphics.SurfaceTexture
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
import com.google.zxing.BinaryBitmap
import com.google.zxing.MultiFormatReader
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.common.HybridBinarizer
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Fully offline Camera2 + ZXing QR code scanner view.
 * Must only be composed after the caller verifies [android.Manifest.permission.CAMERA]
 * has been granted on-demand. Releases camera and background handler cleanly on dispose.
 */
@SuppressLint("MissingPermission")
@Composable
fun OfflineQrCameraView(
    onQrDetected: (String) -> Unit,
    onError: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val latestOnDetected = rememberUpdatedState(onQrDetected)
    val latestOnError = rememberUpdatedState(onError)
    val textureView = remember { TextureView(context) }

    DisposableEffect(context) {
        val handlerThread = HandlerThread("RemotePlusQrCamera").apply { start() }
        val bgHandler = Handler(handlerThread.looper)
        val mainHandler = Handler(context.mainLooper)
        val decodedOnce = AtomicBoolean(false)
        val reader = MultiFormatReader()

        var cameraDevice: CameraDevice? = null
        var captureSession: CameraCaptureSession? = null
        var imageReader: ImageReader? = null

        fun cleanup() {
            runCatching { captureSession?.close() }
            captureSession = null
            runCatching { cameraDevice?.close() }
            cameraDevice = null
            runCatching { imageReader?.close() }
            imageReader = null
            handlerThread.quitSafely()
        }

        fun openCameraWhenReady(surfaceTexture: SurfaceTexture) {
            val manager = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager
            if (manager == null) {
                mainHandler.post { latestOnError.value("Camera service unavailable on this device.") }
                return
            }
            val cameraId = runCatching {
                manager.cameraIdList.firstOrNull { id ->
                    manager.getCameraCharacteristics(id)
                        .get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK
                } ?: manager.cameraIdList.firstOrNull()
            }.getOrNull()
            if (cameraId == null) {
                mainHandler.post { latestOnError.value("No camera lens detected; paste QR payload manually below.") }
                return
            }

            surfaceTexture.setDefaultBufferSize(640, 480)
            val previewSurface = Surface(surfaceTexture)
            val readerSurface = ImageReader.newInstance(640, 480, ImageFormat.YUV_420_888, 2).also { ir ->
                imageReader = ir
                ir.setOnImageAvailableListener({ r ->
                    val image = r.acquireLatestImage() ?: return@setOnImageAvailableListener
                    try {
                        if (decodedOnce.get()) return@setOnImageAvailableListener
                        val yPlane = image.planes.firstOrNull() ?: return@setOnImageAvailableListener
                        val buf = yPlane.buffer
                        val data = ByteArray(buf.remaining())
                        buf.get(data)
                        val source = PlanarYUVLuminanceSource(
                            data,
                            yPlane.rowStride,
                            image.height,
                            0,
                            0,
                            image.width.coerceAtMost(yPlane.rowStride),
                            image.height,
                            false,
                        )
                        val result = runCatching { reader.decodeWithState(BinaryBitmap(HybridBinarizer(source))) }.getOrNull()
                        reader.reset()
                        val text = result?.text?.trim().orEmpty()
                        if (text.isNotEmpty() && decodedOnce.compareAndSet(false, true)) {
                            mainHandler.post { latestOnDetected.value(text) }
                        }
                    } finally {
                        image.close()
                    }
                }, bgHandler)
            }

            runCatching {
                manager.openCamera(
                    cameraId,
                    object : CameraDevice.StateCallback() {
                        override fun onOpened(camera: CameraDevice) {
                            cameraDevice = camera
                            val targets = listOf(previewSurface, readerSurface.surface)
                            runCatching {
                                @Suppress("DEPRECATION")
                                camera.createCaptureSession(
                                    targets,
                                    object : CameraCaptureSession.StateCallback() {
                                        override fun onConfigured(session: CameraCaptureSession) {
                                            captureSession = session
                                            val req = camera.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW).apply {
                                                addTarget(previewSurface)
                                                addTarget(readerSurface.surface)
                                            }.build()
                                            runCatching { session.setRepeatingRequest(req, null, bgHandler) }
                                        }

                                        override fun onConfigureFailed(session: CameraCaptureSession) {
                                            mainHandler.post { latestOnError.value("Failed to start camera preview session.") }
                                        }
                                    },
                                    bgHandler,
                                )
                            }.onFailure { err ->
                                mainHandler.post { latestOnError.value(err.message ?: "Camera preview init failed.") }
                            }
                        }

                        override fun onDisconnected(camera: CameraDevice) {
                            camera.close()
                            cameraDevice = null
                        }

                        override fun onError(camera: CameraDevice, error: Int) {
                            camera.close()
                            cameraDevice = null
                            mainHandler.post { latestOnError.value("Camera hardware error ($error).") }
                        }
                    },
                    bgHandler,
                )
            }.onFailure { err ->
                mainHandler.post { latestOnError.value(err.message ?: "Unable to open camera.") }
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
                override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean = true
                override fun onSurfaceTextureUpdated(surface: SurfaceTexture) {}
            }
        }

        onDispose { cleanup() }
    }

    AndroidView(
        factory = { textureView },
        modifier = modifier.fillMaxSize(),
    )
}
