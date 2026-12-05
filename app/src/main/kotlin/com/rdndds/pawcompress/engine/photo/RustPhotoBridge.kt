package com.rdndds.pawcompress.engine.photo

object RustPhotoBridge {
  const val FORMAT_JPEG = 0
  const val FORMAT_WEBP = 1
  const val FORMAT_PNG_LOSSY = 2

  val isAvailable: Boolean =
    runCatching {
      System.loadLibrary("pawcompress_core")
      true
    }.getOrDefault(false)

  external fun nativeCompressPhoto(
    input: ByteArray,
    scalePercent: Int,
    quality: Int,
    formatCode: Int,
    rotationDegrees: Int,
    flipH: Boolean,
    flipV: Boolean,
  ): ByteArray

  external fun nativeCompressToTargetSize(
    input: ByteArray,
    targetBytes: Long,
    formatCode: Int,
    rotationDegrees: Int,
    flipH: Boolean,
    flipV: Boolean,
  ): ByteArray
}
