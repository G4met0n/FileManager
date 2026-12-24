package com.meatproxy.filemanager.data.tools

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.media.MediaMetadataRetriever
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.Presentation
import androidx.media3.transformer.Composition
import androidx.media3.transformer.DefaultEncoderFactory
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import androidx.media3.transformer.VideoEncoderSettings
import kotlinx.coroutines.CancellableContinuation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import kotlin.coroutines.resume
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

enum class ImageTargetFormat(val label: String, val extension: String) {
    JPG("JPG", "jpg"),
    PNG("PNG", "png"),
    WEBP("WebP", "webp")
}

enum class VideoCompressionPreset(val label: String, val targetHeight: Int?, val bitrateBps: Int?) {
    ORIGINAL("MP4 (Original)", null, null),
    HIGH_1080P("1080p High", 1080, 6_000_000),
    BALANCED_720P("720p Balanced", 720, 2_500_000),
    COMPACT_480P("480p Compact", 480, 1_100_000)
}

data class ConversionResult(
    val outputFile: File,
    val originalBytes: Long,
    val outputBytes: Long
)

object ConversionMath {
    /**
     * Computes target video bitrate (bps) to fit a video of [durationMs] inside [targetBytes].
     */
    fun computeTargetVideoBitrate(durationMs: Long, targetBytes: Long, audioBitrateBps: Int = 128_000): Int {
        val durationSec = (durationMs / 1000.0).coerceAtLeast(1.0)
        // Reserve 6% for MP4 container overhead
        val totalBps = ((targetBytes * 0.94) * 8.0 / durationSec).toLong()
        val videoBps = (totalBps - audioBitrateBps).coerceIn(250_000L, 20_000_000L)
        return videoBps.toInt()
    }

    /**
     * Picks an appropriate max video height for a computed bitrate so low bitrates stay crisp.
     */
    fun recommendedHeightForBitrate(bitrateBps: Int): Int? = when {
        bitrateBps < 900_000 -> 480
        bitrateBps < 2_200_000 -> 720
        bitrateBps < 5_000_000 -> 1080
        else -> null
    }

    fun uniqueOutputFile(parent: File, baseName: String, suffix: String, extension: String): File {
        val cleanBase = baseName.substringBeforeLast('.')
        var candidate = File(parent, "${cleanBase}${suffix}.$extension")
        var counter = 1
        while (candidate.exists()) {
            candidate = File(parent, "${cleanBase}${suffix}_$counter.$extension")
            counter++
        }
        return candidate
    }
}

class MediaConversionEngine(private val context: Context) {

    /**
     * Converts or compresses any supported image (.webp, .heic, .png, .jpg, .bmp) offline.
     * Supports quality slider + optional maxDimension OR exact targetBytes budget.
     */
    suspend fun convertImage(
        source: File,
        targetFormat: ImageTargetFormat,
        quality: Int = 85,
        maxDimensionPx: Int? = null,
        targetBytes: Long? = null,
        onProgress: (Float) -> Unit = {}
    ): Result<ConversionResult> = withContext(Dispatchers.IO) {
        runCatching {
            onProgress(0.1f)
            var bitmap = decodeBitmap(source)
                ?: throw IllegalStateException("Could not decode image: ${source.name}")

            if (maxDimensionPx != null && max(bitmap.width, bitmap.height) > maxDimensionPx) {
                bitmap = scaleBitmapToMax(bitmap, maxDimensionPx)
            }
            onProgress(0.35f)

            val compressFormat = when (targetFormat) {
                ImageTargetFormat.JPG -> Bitmap.CompressFormat.JPEG
                ImageTargetFormat.PNG -> Bitmap.CompressFormat.PNG
                ImageTargetFormat.WEBP -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    Bitmap.CompressFormat.WEBP_LOSSY
                } else {
                    @Suppress("DEPRECATION")
                    Bitmap.CompressFormat.WEBP
                }
            }

            val suffix = if (targetBytes != null) "_compressed" else "_converted"
            val parent = source.parentFile ?: context.filesDir
            val outFile = ConversionMath.uniqueOutputFile(parent, source.name, suffix, targetFormat.extension)

            val bytes: ByteArray = if (targetBytes != null && targetBytes > 0L && targetFormat != ImageTargetFormat.PNG) {
                compressToTargetSize(bitmap, compressFormat, targetBytes, onProgress)
            } else {
                val baos = ByteArrayOutputStream()
                bitmap.compress(compressFormat, quality.coerceIn(10, 100), baos)
                baos.toByteArray()
            }

            bitmap.recycle()
            onProgress(0.85f)

            FileOutputStream(outFile).use { it.write(bytes) }
            MediaScannerConnection.scanFile(context, arrayOf(outFile.absolutePath), null, null)
            onProgress(1f)

            ConversionResult(
                outputFile = outFile,
                originalBytes = source.length(),
                outputBytes = outFile.length()
            )
        }
    }

    private fun compressToTargetSize(
        initialBitmap: Bitmap,
        format: Bitmap.CompressFormat,
        targetBytes: Long,
        onProgress: (Float) -> Unit
    ): ByteArray {
        var currentBitmap = initialBitmap
        var bestBytes = ByteArray(0)

        for (scaleAttempt in 0..3) {
            var low = 15
            var high = 95
            var attemptBest: ByteArray? = null

            while (low <= high) {
                val mid = (low + high) / 2
                val baos = ByteArrayOutputStream()
                currentBitmap.compress(format, mid, baos)
                val data = baos.toByteArray()
                if (data.size <= targetBytes) {
                    attemptBest = data
                    low = mid + 1
                } else {
                    high = mid - 1
                }
            }

            onProgress(0.45f + scaleAttempt * 0.1f)
            if (attemptBest != null) {
                if (currentBitmap !== initialBitmap) currentBitmap.recycle()
                return attemptBest
            }

            // Still larger than target even at quality 15 → downscale 75% and retry
            val nextW = (currentBitmap.width * 0.75f).roundToInt().coerceAtLeast(320)
            val nextH = (currentBitmap.height * 0.75f).roundToInt().coerceAtLeast(320)
            val scaled = Bitmap.createScaledBitmap(currentBitmap, nextW, nextH, true)
            if (currentBitmap !== initialBitmap) currentBitmap.recycle()
            currentBitmap = scaled

            val baos = ByteArrayOutputStream()
            currentBitmap.compress(format, 20, baos)
            bestBytes = baos.toByteArray()
        }

        if (currentBitmap !== initialBitmap) currentBitmap.recycle()
        return bestBytes
    }

    private fun decodeBitmap(file: File): Bitmap? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            runCatching {
                val src = ImageDecoder.createSource(file)
                ImageDecoder.decodeBitmap(src) { decoder, _, _ ->
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                }
            }.getOrElse { BitmapFactory.decodeFile(file.absolutePath) }
        } else {
            BitmapFactory.decodeFile(file.absolutePath)
        }
    }

    private fun scaleBitmapToMax(bitmap: Bitmap, maxDim: Int): Bitmap {
        val ratio = min(maxDim.toFloat() / bitmap.width, maxDim.toFloat() / bitmap.height)
        if (ratio >= 1f) return bitmap
        val w = (bitmap.width * ratio).roundToInt().coerceAtLeast(1)
        val h = (bitmap.height * ratio).roundToInt().coerceAtLeast(1)
        val scaled = Bitmap.createScaledBitmap(bitmap, w, h, true)
        if (scaled !== bitmap) bitmap.recycle()
        return scaled
    }

    /**
     * Hardware-accelerated offline video conversion & smart compression using Media3 Transformer.
     */
    @OptIn(UnstableApi::class)
    suspend fun convertOrCompressVideo(
        source: File,
        preset: VideoCompressionPreset,
        customTargetBytes: Long? = null,
        onProgress: (Float) -> Unit = {}
    ): Result<ConversionResult> = runCatching {
        val durationMs = readVideoDurationMs(source)
        val targetBitrate = if (customTargetBytes != null && customTargetBytes > 0L) {
            ConversionMath.computeTargetVideoBitrate(durationMs, customTargetBytes)
        } else {
            preset.bitrateBps
        }
        val targetHeight = if (customTargetBytes != null && customTargetBytes > 0L && targetBitrate != null) {
            ConversionMath.recommendedHeightForBitrate(targetBitrate)
        } else {
            preset.targetHeight
        }

        val suffix = if (customTargetBytes != null || preset != VideoCompressionPreset.ORIGINAL) "_compressed" else "_converted"
        val parent = source.parentFile ?: context.filesDir
        val outFile = ConversionMath.uniqueOutputFile(parent, source.name, suffix, "mp4")

        withContext(Dispatchers.Main) {
            coroutineScope {
                var transformer: Transformer? = null
                val progressJob = launch {
                    val holder = ProgressHolder()
                    while (isActive) {
                        val t = transformer
                        if (t != null) {
                            val state = t.getProgress(holder)
                            if (state == Transformer.PROGRESS_STATE_AVAILABLE) {
                                onProgress((holder.progress / 100f).coerceIn(0f, 0.99f))
                            }
                        }
                        delay(150)
                    }
                }

                try {
                    suspendCancellableCoroutine<Unit> { cont: CancellableContinuation<Unit> ->
                        val builder = Transformer.Builder(context)
                            .setVideoMimeType(MimeTypes.VIDEO_H264)
                            .setAudioMimeType(MimeTypes.AUDIO_AAC)

                        if (targetBitrate != null) {
                            val videoSettings = VideoEncoderSettings.Builder()
                                .setBitrate(targetBitrate)
                                .build()
                            val encoderFactory = DefaultEncoderFactory.Builder(context)
                                .setRequestedVideoEncoderSettings(videoSettings)
                                .build()
                            builder.setEncoderFactory(encoderFactory)
                        }

                        builder.addListener(object : Transformer.Listener {
                            override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                                if (cont.isActive) cont.resume(Unit)
                            }

                            override fun onError(
                                composition: Composition,
                                exportResult: ExportResult,
                                exportException: ExportException
                            ) {
                                outFile.delete()
                                if (cont.isActive) cont.cancel(exportException)
                            }
                        })

                        val t = builder.build()
                        transformer = t

                        val editedBuilder = EditedMediaItem.Builder(MediaItem.fromUri(Uri.fromFile(source)))
                        if (targetHeight != null) {
                            editedBuilder.setEffects(
                                Effects(emptyList(), listOf(Presentation.createForHeight(targetHeight)))
                            )
                        }

                        cont.invokeOnCancellation {
                            t.cancel()
                            outFile.delete()
                        }

                        t.start(editedBuilder.build(), outFile.absolutePath)
                    }
                } finally {
                    progressJob.cancel()
                }
            }
        }

        MediaScannerConnection.scanFile(context, arrayOf(outFile.absolutePath), null, null)
        onProgress(1f)
        ConversionResult(
            outputFile = outFile,
            originalBytes = source.length(),
            outputBytes = outFile.length()
        )
    }

    private fun readVideoDurationMs(file: File): Long {
        val retriever = MediaMetadataRetriever()
        return runCatching {
            retriever.setDataSource(file.absolutePath)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 10_000L
        }.getOrDefault(10_000L).also {
            runCatching { retriever.release() }
        }
    }
}
