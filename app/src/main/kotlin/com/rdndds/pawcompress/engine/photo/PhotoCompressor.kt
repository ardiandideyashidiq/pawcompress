package com.rdndds.pawcompress.engine.photo

import android.content.ContentResolver
import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.heifwriter.HeifWriter
import com.rdndds.pawcompress.data.repository.SavingsRepository
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class PhotoCompressor(private val context: Context) {
  private val contentResolver: ContentResolver = context.contentResolver

  suspend fun compress(
    sourceUriString: String,
    config: PhotoCompressionConfig,
  ): PhotoCompressionResult =
    withContext(Dispatchers.IO) {
      val sourceUri = Uri.parse(sourceUriString)
      val originalBytes = queryFileSize(sourceUri)
      val exifRotation = PhotoMetadataManager.readOrientationDegrees(contentResolver, sourceUri)

      // Fast path: Rust SIMD (fast_image_resize + imagequant lossy PNG + lossless WebP)
      // Route WEBP_LOSSY and HEIF to Android platform encoders (Rust image-webp is lossless-only)
      val useRust =
        RustPhotoBridge.isAvailable &&
          config.format != PhotoOutputFormat.HEIF &&
          config.format != PhotoOutputFormat.WEBP_LOSSY &&
          config.format != PhotoOutputFormat.PNG_LOSSLESS &&
          !(config.mode == PhotoCompressionMode.TARGET_SIZE && config.format == PhotoOutputFormat.WEBP_LOSSLESS)
      if (useRust) {
        val rustResult = tryCompressWithRust(sourceUri, sourceUriString, originalBytes, exifRotation, config)
        if (rustResult != null) {
          SavingsRepository.recordSavings(
            context = context,
            sourceUri = rustResult.sourceUri,
            outputUri = rustResult.outputUri,
            isVideo = false,
            originalBytes = rustResult.originalBytes,
            compressedBytes = rustResult.compressedBytes,
          )
          return@withContext rustResult
        }
      }

      val scalePercent =
        when (config.mode) {
          PhotoCompressionMode.AUTO -> config.autoPreset.scalePercent
          PhotoCompressionMode.RES_QUALITY -> config.scalePercent
          PhotoCompressionMode.TARGET_SIZE -> 100
        }

      val (decoded, inSampleSize) = decodeSampledBitmap(sourceUri, scalePercent)
      val remainingScale = ((scalePercent.coerceIn(10, 100) / 100f) * inSampleSize).coerceAtMost(1f)
      val transformed = applyTransform(decoded, exifRotation, config.edit, remainingScale)
      if (transformed !== decoded) decoded.recycle()

      val tempFile = File.createTempFile("paw_photo_", ".${config.format.extension}", context.cacheDir)
      var finalFormat = config.format
      var finalWidth = transformed.width
      var finalHeight = transformed.height

      try {
        when (config.mode) {
          PhotoCompressionMode.TARGET_SIZE -> {
            val targetBytes = config.targetSizeKb.coerceAtLeast(10) * 1024L
            val solved = encodeToTargetSize(transformed, targetBytes, config.format, tempFile)
            finalFormat = solved.format
            finalWidth = solved.width
            finalHeight = solved.height
          }
          else -> {
            val quality =
              if (config.mode == PhotoCompressionMode.AUTO) config.autoPreset.quality
              else config.quality.coerceIn(1, 100)
            finalFormat = encodeBitmap(transformed, config.format, quality, tempFile)
          }
        }

        if (config.keepExif && (finalFormat == PhotoOutputFormat.JPEG || finalFormat == PhotoOutputFormat.WEBP_LOSSY)) {
          PhotoMetadataManager.copyExifToFile(contentResolver, sourceUri, tempFile)
        }

        val outputUri = saveToMediaStore(tempFile, finalFormat)
        val compressedBytes = tempFile.length()
        SavingsRepository.recordSavings(
          context = context,
          sourceUri = sourceUriString,
          outputUri = outputUri.toString(),
          isVideo = false,
          originalBytes = originalBytes,
          compressedBytes = compressedBytes,
        )

        PhotoCompressionResult(
          sourceUri = sourceUriString,
          outputUri = outputUri.toString(),
          originalBytes = originalBytes,
          compressedBytes = compressedBytes,
          outputWidth = finalWidth,
          outputHeight = finalHeight,
          usedFormat = finalFormat,
        )
      } finally {
        transformed.recycle()
        tempFile.delete()
      }
    }

  private fun tryCompressWithRust(
    sourceUri: Uri,
    sourceUriString: String,
    originalBytes: Long,
    exifRotation: Int,
    config: PhotoCompressionConfig,
  ): PhotoCompressionResult? {
    val inputBytes =
      contentResolver.openInputStream(sourceUri)?.use { it.readBytes() } ?: return null
    val totalRotation = (exifRotation + config.edit.rotationDegrees) % 360
    val formatCode =
      when (config.format) {
        PhotoOutputFormat.JPEG -> RustPhotoBridge.FORMAT_JPEG
        PhotoOutputFormat.WEBP_LOSSLESS -> RustPhotoBridge.FORMAT_WEBP
        PhotoOutputFormat.PNG -> RustPhotoBridge.FORMAT_PNG_LOSSY
        PhotoOutputFormat.WEBP_LOSSY, PhotoOutputFormat.PNG_LOSSLESS, PhotoOutputFormat.HEIF -> return null
      }

    val outputBytes =
      when (config.mode) {
        PhotoCompressionMode.TARGET_SIZE -> {
          val targetBytes = config.targetSizeKb.coerceAtLeast(10) * 1024L
          RustPhotoBridge.nativeCompressToTargetSize(
            input = inputBytes,
            targetBytes = targetBytes,
            formatCode = formatCode,
            rotationDegrees = totalRotation,
            flipH = config.edit.flipHorizontal,
            flipV = config.edit.flipVertical,
          )
        }
        else -> {
          val scalePercent =
            if (config.mode == PhotoCompressionMode.AUTO) config.autoPreset.scalePercent
            else config.scalePercent
          val quality =
            if (config.mode == PhotoCompressionMode.AUTO) config.autoPreset.quality
            else config.quality.coerceIn(5, 100)
          RustPhotoBridge.nativeCompressPhoto(
            input = inputBytes,
            scalePercent = scalePercent,
            quality = quality,
            formatCode = formatCode,
            rotationDegrees = totalRotation,
            flipH = config.edit.flipHorizontal,
            flipV = config.edit.flipVertical,
          )
        }
      }

    if (outputBytes.isEmpty()) return null

    val tempFile = File.createTempFile("paw_rust_", ".${config.format.extension}", context.cacheDir)
    return try {
      FileOutputStream(tempFile).use { it.write(outputBytes) }
      if (config.keepExif && (config.format == PhotoOutputFormat.JPEG || config.format == PhotoOutputFormat.WEBP_LOSSY)) {
        PhotoMetadataManager.copyExifToFile(contentResolver, sourceUri, tempFile)
      }
      val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
      BitmapFactory.decodeFile(tempFile.absolutePath, bounds)
      val outputUri = saveToMediaStore(tempFile, config.format)
      PhotoCompressionResult(
        sourceUri = sourceUriString,
        outputUri = outputUri.toString(),
        originalBytes = originalBytes,
        compressedBytes = tempFile.length(),
        outputWidth = bounds.outWidth.coerceAtLeast(0),
        outputHeight = bounds.outHeight.coerceAtLeast(0),
        usedFormat = config.format,
      )
    } finally {
      tempFile.delete()
    }
  }

  private data class TargetSizeOutcome(
    val format: PhotoOutputFormat,
    val width: Int,
    val height: Int,
  )

  private fun encodeToTargetSize(
    source: Bitmap,
    targetBytes: Long,
    requestedFormat: PhotoOutputFormat,
    outputFile: File,
  ): TargetSizeOutcome {
    // PNG is lossless, so fallback to JPEG/WebP for target file size mode
    val effectiveFormat =
      if (requestedFormat == PhotoOutputFormat.PNG) PhotoOutputFormat.JPEG else requestedFormat

    var currentBitmap = source
    var scaleFactor = 1.0f

    repeat(5) { attempt ->
      if (attempt > 0) {
        scaleFactor *= 0.78f
        val newW = (source.width * scaleFactor).toInt().coerceAtLeast(64)
        val newH = (source.height * scaleFactor).toInt().coerceAtLeast(64)
        val next = Bitmap.createScaledBitmap(source, newW, newH, true)
        if (currentBitmap !== source) currentBitmap.recycle()
        currentBitmap = next
      }

      var low = 10
      var high = 95
      var bestBytes: ByteArray? = null

      while (low <= high) {
        val mid = (low + high) / 2
        val bytes = compressToMemory(currentBitmap, effectiveFormat, mid)
        if (bytes.size <= targetBytes) {
          bestBytes = bytes
          // Within 5% tolerance is good enough — stop early
          if (bytes.size >= (targetBytes * 0.95).toLong()) break
          low = mid + 1
        } else {
          high = mid - 1
        }
      }

      if (bestBytes != null) {
        FileOutputStream(outputFile).use { it.write(bestBytes) }
        val w = currentBitmap.width
        val h = currentBitmap.height
        if (currentBitmap !== source) currentBitmap.recycle()
        return TargetSizeOutcome(effectiveFormat, w, h)
      }
    }

    // Fallback: write smallest possible attempt
    val finalFormat = encodeBitmap(currentBitmap, effectiveFormat, 15, outputFile)
    val w = currentBitmap.width
    val h = currentBitmap.height
    if (currentBitmap !== source) currentBitmap.recycle()
    return TargetSizeOutcome(finalFormat, w, h)
  }

  private fun compressToMemory(
    bitmap: Bitmap,
    format: PhotoOutputFormat,
    quality: Int,
  ): ByteArray {
    val stream = ByteArrayOutputStream()
    val compressFormat =
      when (format) {
        PhotoOutputFormat.JPEG, PhotoOutputFormat.HEIF -> Bitmap.CompressFormat.JPEG
        PhotoOutputFormat.WEBP_LOSSY ->
          if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) Bitmap.CompressFormat.WEBP_LOSSY
          else @Suppress("DEPRECATION") Bitmap.CompressFormat.WEBP
        PhotoOutputFormat.WEBP_LOSSLESS ->
          if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) Bitmap.CompressFormat.WEBP_LOSSLESS
          else @Suppress("DEPRECATION") Bitmap.CompressFormat.WEBP
        PhotoOutputFormat.PNG, PhotoOutputFormat.PNG_LOSSLESS -> Bitmap.CompressFormat.PNG
      }
    bitmap.compress(compressFormat, quality, stream)
    return stream.toByteArray()
  }

  private fun encodeBitmap(
    bitmap: Bitmap,
    format: PhotoOutputFormat,
    quality: Int,
    outputFile: File,
  ): PhotoOutputFormat {
    if (format == PhotoOutputFormat.HEIF && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
      val heifOk =
        runCatching {
          HeifWriter.Builder(outputFile.absolutePath, bitmap.width, bitmap.height, HeifWriter.INPUT_MODE_BITMAP)
            .setQuality(quality)
            .setMaxImages(1)
            .build()
            .use { writer ->
              writer.start()
              writer.addBitmap(bitmap)
              writer.stop(5_000L)
            }
          true
        }.getOrDefault(false)
      if (heifOk && outputFile.length() > 0L) return PhotoOutputFormat.HEIF
    }

    val fallbackFormat = if (format == PhotoOutputFormat.HEIF) PhotoOutputFormat.WEBP_LOSSY else format
    val compressFormat =
      when (fallbackFormat) {
        PhotoOutputFormat.JPEG -> Bitmap.CompressFormat.JPEG
        PhotoOutputFormat.WEBP_LOSSY ->
          if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) Bitmap.CompressFormat.WEBP_LOSSY
          else @Suppress("DEPRECATION") Bitmap.CompressFormat.WEBP
        PhotoOutputFormat.WEBP_LOSSLESS ->
          if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) Bitmap.CompressFormat.WEBP_LOSSLESS
          else @Suppress("DEPRECATION") Bitmap.CompressFormat.WEBP
        PhotoOutputFormat.PNG, PhotoOutputFormat.PNG_LOSSLESS -> Bitmap.CompressFormat.PNG
        PhotoOutputFormat.HEIF -> Bitmap.CompressFormat.JPEG
      }

    FileOutputStream(outputFile).use { out ->
      bitmap.compress(compressFormat, quality, out)
    }
    return fallbackFormat
  }

  private fun decodeSampledBitmap(sourceUri: Uri, scalePercent: Int): Pair<Bitmap, Int> {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    contentResolver.openInputStream(sourceUri)?.use { BitmapFactory.decodeStream(it, null, bounds) }

    val targetMaxDim = ((maxOf(bounds.outWidth, bounds.outHeight) * scalePercent) / 100).coerceAtLeast(256)
    var inSampleSize = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / (inSampleSize * 2) >= targetMaxDim) {
      inSampleSize *= 2
    }

    val decodeOptions = BitmapFactory.Options().apply { this.inSampleSize = inSampleSize }
    val bitmap =
      contentResolver.openInputStream(sourceUri)?.use {
        BitmapFactory.decodeStream(it, null, decodeOptions)
      } ?: error("Failed to decode bitmap from $sourceUri")
    return bitmap to inSampleSize
  }

  private fun applyTransform(
    bitmap: Bitmap,
    exifRotation: Int,
    edit: PhotoEditOptions,
    scale: Float,
  ): Bitmap {
    val totalRotation = (exifRotation + edit.rotationDegrees) % 360
    val clampedScale = scale.coerceIn(0.1f, 1f)
    val needsTransform =
      totalRotation != 0 || edit.flipHorizontal || edit.flipVertical || clampedScale < 0.99f
    if (!needsTransform) return bitmap

    val matrix = Matrix()
    val sx = if (edit.flipHorizontal) -clampedScale else clampedScale
    val sy = if (edit.flipVertical) -clampedScale else clampedScale
    matrix.postScale(sx, sy)
    if (totalRotation != 0) {
      matrix.postRotate(totalRotation.toFloat())
    }
    return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
  }

  private fun queryFileSize(uri: Uri): Long =
    runCatching {
      contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length } ?: 0L
    }.getOrDefault(0L)

  private fun saveToMediaStore(file: File, format: PhotoOutputFormat): Uri {
    val fileName = "PAW_${System.currentTimeMillis()}.${format.extension}"
    val values =
      ContentValues().apply {
        put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
        put(MediaStore.Images.Media.MIME_TYPE, format.mimeType)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
          put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/Pawcompress")
          put(MediaStore.Images.Media.IS_PENDING, 1)
        }
      }

    val uri =
      contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
        ?: error("Failed to create MediaStore entry")

    contentResolver.openOutputStream(uri)?.use { out ->
      file.inputStream().use { input -> input.copyTo(out) }
    }

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      values.clear()
      values.put(MediaStore.Images.Media.IS_PENDING, 0)
      contentResolver.update(uri, values, null, null)
    }
    return uri
  }
}
