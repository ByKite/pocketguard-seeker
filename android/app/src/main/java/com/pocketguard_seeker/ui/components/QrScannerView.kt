package com.pocketguard_seeker.ui.components

import android.util.Size
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.pocketguard_seeker.data.Formatters
import com.pocketguard_seeker.ui.theme.MonoCodeStyle
import com.pocketguard_seeker.ui.theme.PgColors
import java.util.concurrent.Executors

private class CameraPreviewBinding {
    var cameraProvider: ProcessCameraProvider? = null
    var imageAnalysis: ImageAnalysis? = null

    @Volatile
    var isDisposed = false
}

/**
 * Pure CameraX + ZXing QR scanner (zero Google Play Services / ML Kit dependency).
 * Works across Seeker, AOSP, and Android Emulators.
 */
@Composable
fun ZxingCameraPreview(
    onMintScanned: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val executor = remember { Executors.newSingleThreadExecutor() }
    val binding = remember { CameraPreviewBinding() }
    val currentOnMintScanned = rememberUpdatedState(onMintScanned)
    val reader = remember {
        MultiFormatReader().apply {
            setHints(
                mapOf(
                    DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE),
                    DecodeHintType.TRY_HARDER to true,
                )
            )
        }
    }

    DisposableEffect(binding) {
        onDispose {
            binding.isDisposed = true
            runCatching { binding.imageAnalysis?.clearAnalyzer() }
            runCatching { binding.cameraProvider?.unbindAll() }
            executor.shutdown()
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(210.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(PgColors.BgCanvas)
            .border(1.dp, PgColors.Border, RoundedCornerShape(10.dp)),
    ) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                val previewView = PreviewView(ctx).apply {
                    scaleType = PreviewView.ScaleType.FILL_CENTER
                }
                val providerFuture = ProcessCameraProvider.getInstance(ctx)
                providerFuture.addListener(
                    {
                        runCatching {
                            if (binding.isDisposed) return@runCatching
                            val cameraProvider = providerFuture.get()
                            val preview = Preview.Builder().build().also {
                                it.surfaceProvider = previewView.surfaceProvider
                            }
                            @Suppress("DEPRECATION")
                            val analysis = ImageAnalysis.Builder()
                                .setTargetResolution(Size(640, 480))
                                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                                .build()
                            var lastHitMs = 0L
                            analysis.setAnalyzer(executor) analyze@{ proxy ->
                                try {
                                    if (binding.isDisposed) return@analyze
                                    val now = System.currentTimeMillis()
                                    if (now - lastHitMs > 1500L) {
                                        decodeQrFromYPlane(reader, proxy)?.let { raw ->
                                            val mint = Formatters.extractSolanaMint(raw)
                                            if (mint != null) {
                                                lastHitMs = now
                                                ContextCompat.getMainExecutor(ctx).execute {
                                                    if (!binding.isDisposed) currentOnMintScanned.value(mint)
                                                }
                                            }
                                        }
                                    }
                                } finally {
                                    proxy.close()
                                }
                            }
                            cameraProvider.unbindAll()
                            cameraProvider.bindToLifecycle(
                                lifecycleOwner,
                                CameraSelector.DEFAULT_BACK_CAMERA,
                                preview,
                                analysis,
                            )
                            binding.cameraProvider = cameraProvider
                            binding.imageAnalysis = analysis
                        }
                    },
                    ContextCompat.getMainExecutor(ctx),
                )
                previewView
            },
        )

        // Minimalist corner viewfinder reticle
        Canvas(modifier = Modifier.fillMaxSize()) {
            val boxSize = size.minDimension * 0.62f
            val left = (size.width - boxSize) / 2f
            val top = (size.height - boxSize) / 2f
            val right = left + boxSize
            val bottom = top + boxSize
            val corner = 20.dp.toPx()
            val stroke = 2.5.dp.toPx()
            val c = PgColors.SeekerMint

            // Top-left
            drawLine(c, Offset(left, top), Offset(left + corner, top), stroke, StrokeCap.Round)
            drawLine(c, Offset(left, top), Offset(left, top + corner), stroke, StrokeCap.Round)
            // Top-right
            drawLine(c, Offset(right, top), Offset(right - corner, top), stroke, StrokeCap.Round)
            drawLine(c, Offset(right, top), Offset(right, top + corner), stroke, StrokeCap.Round)
            // Bottom-left
            drawLine(c, Offset(left, bottom), Offset(left + corner, bottom), stroke, StrokeCap.Round)
            drawLine(c, Offset(left, bottom), Offset(left, bottom - corner), stroke, StrokeCap.Round)
            // Bottom-right
            drawLine(c, Offset(right, bottom), Offset(right - corner, bottom), stroke, StrokeCap.Round)
            drawLine(c, Offset(right, bottom), Offset(right, bottom - corner), stroke, StrokeCap.Round)
        }

        Text(
            text = "POINT AT SOLANA TOKEN / DEX QR",
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 10.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(PgColors.BgCanvas.copy(alpha = 0.78f))
                .padding(horizontal = 8.dp, vertical = 3.dp),
            style = MonoCodeStyle.copy(fontSize = 10.sp, color = PgColors.SeekerMint),
        )
    }
}

private fun decodeQrFromYPlane(reader: MultiFormatReader, image: ImageProxy): String? {
    return try {
        val plane = image.planes.firstOrNull() ?: return null
        val buffer = plane.buffer
        val data = ByteArray(buffer.remaining())
        buffer.get(data)
        val source = PlanarYUVLuminanceSource(
            data,
            plane.rowStride,
            image.height,
            0,
            0,
            image.width.coerceAtMost(plane.rowStride),
            image.height,
            false,
        )
        val bitmap = BinaryBitmap(HybridBinarizer(source))
        reader.decodeWithState(bitmap).text
    } catch (_: Exception) {
        null
    } finally {
        reader.reset()
    }
}
