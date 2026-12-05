package com.rdndds.pawcompress.engine.photo

import androidx.compose.runtime.Immutable

enum class PhotoCompressionMode {
  AUTO,
  TARGET_SIZE,
  RES_QUALITY,
}

enum class AutoPhotoPreset(val label: String, val subtitle: String, val scalePercent: Int, val quality: Int) {
  SMALL("Small", "Smallest file · 60% scale · Q65", 60, 65),
  MEDIUM("Medium", "Balanced · 80% scale · Q78", 80, 78),
  LARGE("Large", "High quality · 100% scale · Q88", 100, 88),
}

enum class PhotoOutputFormat(val label: String, val extension: String, val mimeType: String) {
  JPEG("JPEG", "jpg", "image/jpeg"),
  WEBP_LOSSY("WebP", "webp", "image/webp"),
  WEBP_LOSSLESS("WebP Lossless", "webp", "image/webp"),
  PNG("PNG", "png", "image/png"),
  PNG_LOSSLESS("PNG Lossless", "png", "image/png"),
  HEIF("HEIC", "heic", "image/heif"),
}

@Immutable
data class PhotoEditOptions(
  val rotationDegrees: Int = 0,
  val flipHorizontal: Boolean = false,
  val flipVertical: Boolean = false,
)

@Immutable
data class PhotoCompressionConfig(
  val mode: PhotoCompressionMode = PhotoCompressionMode.AUTO,
  val autoPreset: AutoPhotoPreset = AutoPhotoPreset.MEDIUM,
  val targetSizeKb: Int = 300,
  val scalePercent: Int = 80,
  val quality: Int = 80,
  val format: PhotoOutputFormat = PhotoOutputFormat.JPEG,
  val keepExif: Boolean = true,
  val edit: PhotoEditOptions = PhotoEditOptions(),
)

@Immutable
data class PhotoCompressionResult(
  val sourceUri: String,
  val outputUri: String,
  val originalBytes: Long,
  val compressedBytes: Long,
  val outputWidth: Int,
  val outputHeight: Int,
  val usedFormat: PhotoOutputFormat,
) {
  val savedPercent: Int
    get() =
      if (originalBytes <= 0L) 0
      else (((originalBytes - compressedBytes).coerceAtLeast(0L) * 100L) / originalBytes).toInt()
}
