package com.rdndds.pawcompress.engine.video

import android.content.ContentResolver
import android.content.ContentValues
import android.content.Context
import android.media.MediaCodecInfo
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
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
import com.rdndds.pawcompress.data.repository.SavingsRepository
import java.io.File
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext

class VideoCompressor(private val context: Context) {
  private val contentResolver: ContentResolver = context.contentResolver
  private val mainHandler = Handler(Looper.getMainLooper())

  suspend fun readMetadata(sourceUriString: String): VideoMetadata =
    withContext(Dispatchers.IO) {
      val uri = Uri.parse(sourceUriString)
      val sizeBytes = queryFileSize(uri)
      val retriever = MediaMetadataRetriever()
      try {
        retriever.setDataSource(context, uri)
        val rawWidth = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
        val rawHeight = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
        val rotation = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
        val isRotated = rotation == 90 || rotation == 270
        val width = if (isRotated) rawHeight else rawWidth
        val height = if (isRotated) rawWidth else rawHeight
        val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
        VideoMetadata(width = width, height = height, durationMs = durationMs, sizeBytes = sizeBytes)
      } catch (_: Throwable) {
        VideoMetadata(width = 0, height = 0, durationMs = 0L, sizeBytes = sizeBytes)
      } finally {
        retriever.release()
      }
    }

  @OptIn(UnstableApi::class)
  suspend fun compress(
    sourceUriString: String,
    config: VideoCompressionConfig,
    onProgress: (Float) -> Unit,
  ): VideoCompressionResult {
    val meta = readMetadata(sourceUriString)
    val tempFile = withContext(Dispatchers.IO) {
      File.createTempFile("paw_video_", ".mp4", context.cacheDir)
    }

    val effectiveDurationMs =
      if (config.edit.trimEndMs > config.edit.trimStartMs) {
        config.edit.trimEndMs - config.edit.trimStartMs
      } else {
        meta.durationMs.coerceAtLeast(1_000L)
      }

    val shortSide = minOf(meta.width, meta.height).takeIf { it > 0 } ?: meta.height
    val (targetShortSide, targetBitrateBps) =
      VideoBitrateCalculator.resolveTargetParams(shortSide, effectiveDurationMs, config)

    try {
      runTransformer(
        sourceUri = Uri.parse(sourceUriString),
        outputFile = tempFile,
        targetShortSide = targetShortSide,
        targetBitrateBps = targetBitrateBps,
        config = config,
        onProgress = onProgress,
      )

      val outputUri = withContext(Dispatchers.IO) { saveToMediaStore(tempFile) }
      val compressedBytes = tempFile.length()
      SavingsRepository.recordSavings(
        context = context,
        sourceUri = sourceUriString,
        outputUri = outputUri.toString(),
        isVideo = true,
        originalBytes = meta.sizeBytes,
        compressedBytes = compressedBytes,
      )

      return VideoCompressionResult(
        sourceUri = sourceUriString,
        outputUri = outputUri.toString(),
        originalBytes = meta.sizeBytes,
        compressedBytes = compressedBytes,
      )
    } finally {
      tempFile.delete()
    }
  }

  @OptIn(UnstableApi::class)
  private suspend fun runTransformer(
    sourceUri: Uri,
    outputFile: File,
    targetShortSide: Int,
    targetBitrateBps: Int,
    config: VideoCompressionConfig,
    onProgress: (Float) -> Unit,
  ) = suspendCancellableCoroutine<Unit> { continuation ->
    mainHandler.post {
      val mediaItemBuilder = MediaItem.Builder().setUri(sourceUri)
      if (config.edit.trimEndMs > config.edit.trimStartMs) {
        mediaItemBuilder.setClippingConfiguration(
          MediaItem.ClippingConfiguration.Builder()
            .setStartPositionMs(config.edit.trimStartMs)
            .setEndPositionMs(config.edit.trimEndMs)
            .build(),
        )
      }

      val videoEffects =
        if (targetShortSide > 0) {
          listOf(Presentation.createForShortSide(targetShortSide))
        } else {
          emptyList()
        }

      val editedMediaItem =
        EditedMediaItem.Builder(mediaItemBuilder.build())
          .setRemoveAudio(config.edit.removeAudio)
          .setEffects(Effects(emptyList(), videoEffects))
          .build()

      val encoderFactory =
        DefaultEncoderFactory.Builder(context)
          .setRequestedVideoEncoderSettings(
            VideoEncoderSettings.Builder()
              .setBitrate(targetBitrateBps)
              .setBitrateMode(MediaCodecInfo.EncoderCapabilities.BITRATE_MODE_VBR)
              .setiFrameIntervalSeconds(4f)
              .build(),
          )
          .build()

      val progressHolder = ProgressHolder()
      var pollingRunnable: Runnable? = null

      val transformer =
        Transformer.Builder(context)
          .setVideoMimeType(config.codec.mimeType)
          .setEncoderFactory(encoderFactory)
          .addListener(
            object : Transformer.Listener {
              override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                pollingRunnable?.let { mainHandler.removeCallbacks(it) }
                onProgress(1f)
                if (continuation.isActive) continuation.resume(Unit)
              }

              override fun onError(
                composition: Composition,
                exportResult: ExportResult,
                exportException: ExportException,
              ) {
                pollingRunnable?.let { mainHandler.removeCallbacks(it) }
                if (continuation.isActive) continuation.resumeWithException(exportException)
              }
            },
          )
          .build()

      pollingRunnable =
        object : Runnable {
          override fun run() {
            val state = transformer.getProgress(progressHolder)
            if (state == Transformer.PROGRESS_STATE_AVAILABLE) {
              onProgress((progressHolder.progress / 100f).coerceIn(0f, 1f))
            }
            if (state != Transformer.PROGRESS_STATE_NOT_STARTED && continuation.isActive) {
              mainHandler.postDelayed(this, 250L)
            }
          }
        }

      continuation.invokeOnCancellation {
        mainHandler.post {
          pollingRunnable?.let { mainHandler.removeCallbacks(it) }
          transformer.cancel()
        }
      }

      transformer.start(editedMediaItem, outputFile.absolutePath)
      mainHandler.postDelayed(pollingRunnable, 250L)
    }
  }

  private fun queryFileSize(uri: Uri): Long =
    runCatching {
      contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length } ?: 0L
    }.getOrDefault(0L)

  private fun saveToMediaStore(file: File): Uri {
    val fileName = "PAW_VID_${System.currentTimeMillis()}.mp4"
    val values =
      ContentValues().apply {
        put(MediaStore.Video.Media.DISPLAY_NAME, fileName)
        put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
          put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/Pawcompress")
          put(MediaStore.Video.Media.IS_PENDING, 1)
        }
      }

    val uri =
      contentResolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
        ?: error("Failed to create MediaStore video entry")

    contentResolver.openOutputStream(uri)?.use { out ->
      file.inputStream().use { input -> input.copyTo(out) }
    }

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      values.clear()
      values.put(MediaStore.Video.Media.IS_PENDING, 0)
      contentResolver.update(uri, values, null, null)
    }
    return uri
  }
}
