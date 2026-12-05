package com.rdndds.pawcompress.engine.video

import androidx.compose.runtime.Immutable
import androidx.media3.common.MimeTypes

enum class VideoCompressionMode {
  PRESET,
  TARGET_SIZE,
  CUSTOM,
}

enum class VideoPreset(
  val label: String,
  val subtitle: String,
  val targetHeight: Int,
  val targetBitrateBps: Int,
  val targetSizeMb: Int? = null,
) {
  SMALL_480P("Small (480p)", "Fast & compact · ~0.9 Mbps (HEVC ~0.55)", 480, 900_000),
  MEDIUM_720P("Balanced (720p)", "Sharp HD · ~1.8 Mbps (HEVC ~1.1)", 720, 1_800_000),
  HIGH_1080P("High (1080p)", "Full HD · ~3.0 Mbps (HEVC ~1.8)", 1080, 3_000_000),
  DISCORD_10MB("Discord (10 MB)", "Auto-fit under 10 MB", 720, 1_500_000, targetSizeMb = 10),
  WHATSAPP_16MB("WhatsApp (16 MB)", "Auto-fit under 16 MB", 720, 2_000_000, targetSizeMb = 16),
  EMAIL_25MB("Email / Gmail (25 MB)", "Auto-fit under 25 MB", 720, 2_500_000, targetSizeMb = 25),
}

enum class VideoCodecOption(val label: String, val mimeType: String) {
  H264("H.264 (AVC)", MimeTypes.VIDEO_H264),
  HEVC("H.265 (HEVC)", MimeTypes.VIDEO_H265),
}

@Immutable
data class VideoEditOptions(
  val trimStartMs: Long = 0L,
  val trimEndMs: Long = 0L,
  val removeAudio: Boolean = false,
)

@Immutable
data class VideoCompressionConfig(
  val mode: VideoCompressionMode = VideoCompressionMode.PRESET,
  val preset: VideoPreset = VideoPreset.MEDIUM_720P,
  val targetSizeMb: Int = 15,
  val customHeight: Int = 720,
  val customBitrateMbps: Float = 2.5f,
  val codec: VideoCodecOption = VideoCodecOption.H264,
  val edit: VideoEditOptions = VideoEditOptions(),
)

@Immutable
data class VideoMetadata(
  val width: Int,
  val height: Int,
  val durationMs: Long,
  val sizeBytes: Long,
)

@Immutable
data class VideoCompressionResult(
  val sourceUri: String,
  val outputUri: String,
  val originalBytes: Long,
  val compressedBytes: Long,
) {
  val savedPercent: Int
    get() =
      if (originalBytes <= 0L) 0
      else (((originalBytes - compressedBytes).coerceAtLeast(0L) * 100L) / originalBytes).toInt()
}

object VideoBitrateCalculator {
  private const val HEVC_EFFICIENCY_FACTOR = 0.60f
  private const val AUDIO_BITRATE_BPS = 128_000.0
  private const val CONTAINER_OVERHEAD_FACTOR = 0.95

  fun resolveTargetParams(
    sourceHeight: Int,
    durationMs: Long,
    config: VideoCompressionConfig,
  ): Pair<Int, Int> {
    val safeSourceHeight = sourceHeight.takeIf { it > 0 } ?: 1080
    return when (config.mode) {
      VideoCompressionMode.PRESET -> {
        val targetMb = config.preset.targetSizeMb
        if (targetMb != null) {
          val bitrate = computeTargetSizeBitrate(targetMb, durationMs, config.edit.removeAudio)
          minOf(safeSourceHeight, config.preset.targetHeight) to bitrate
        } else {
          val codecFactor = if (config.codec == VideoCodecOption.HEVC) HEVC_EFFICIENCY_FACTOR else 1.0f
          val adjustedBitrate = (config.preset.targetBitrateBps * codecFactor).toInt().coerceAtLeast(250_000)
          minOf(safeSourceHeight, config.preset.targetHeight) to adjustedBitrate
        }
      }
      VideoCompressionMode.TARGET_SIZE -> {
        val bitrate = computeTargetSizeBitrate(config.targetSizeMb, durationMs, config.edit.removeAudio)
        val height =
          when {
            bitrate < 800_000 -> minOf(safeSourceHeight, 480)
            bitrate < 2_000_000 -> minOf(safeSourceHeight, 720)
            else -> minOf(safeSourceHeight, 1080)
          }
        height to bitrate
      }
      VideoCompressionMode.CUSTOM -> {
        val height = minOf(safeSourceHeight, config.customHeight)
        val bitrate = (config.customBitrateMbps * 1_000_000f).toInt().coerceIn(250_000, 20_000_000)
        height to bitrate
      }
    }
  }

  fun computeTargetSizeBitrate(
    targetSizeMb: Int,
    durationMs: Long,
    removeAudio: Boolean,
  ): Int {
    val durationSec = (durationMs / 1000.0).coerceAtLeast(1.0)
    val totalBits = targetSizeMb.coerceAtLeast(1) * 1024.0 * 1024.0 * 8.0 * CONTAINER_OVERHEAD_FACTOR
    val audioBitrate = if (removeAudio) 0.0 else AUDIO_BITRATE_BPS
    val videoBitrate = (totalBits / durationSec) - audioBitrate
    return videoBitrate.toInt().coerceIn(250_000, 15_000_000)
  }
}
