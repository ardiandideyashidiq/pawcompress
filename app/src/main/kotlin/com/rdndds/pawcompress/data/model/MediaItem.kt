package com.rdndds.pawcompress.data.model

import androidx.compose.runtime.Immutable
import java.util.Locale

@Immutable
data class MediaItem(
  val id: Long,
  val uri: String,
  val displayName: String,
  val mimeType: String,
  val sizeBytes: Long,
  val width: Int,
  val height: Int,
  val durationMs: Long,
  val bucketName: String,
  val dateAddedSec: Long,
  val isVideo: Boolean,
) {
  val formattedSize: String
    get() = formatBytes(sizeBytes)

  val formattedDuration: String
    get() = formatDurationMs(durationMs)
}

fun formatBytes(bytes: Long): String {
  if (bytes <= 0L) return "0 B"
  val kb = bytes / 1024.0
  if (kb < 1024.0) return String.format(Locale.US, "%.0f KB", kb)
  val mb = kb / 1024.0
  if (mb < 1024.0) return String.format(Locale.US, "%.1f MB", mb)
  val gb = mb / 1024.0
  return String.format(Locale.US, "%.2f GB", gb)
}

fun formatDurationMs(durationMs: Long): String {
  if (durationMs <= 0L) return "0:00"
  val totalSeconds = durationMs / 1000L
  val hours = totalSeconds / 3600L
  val minutes = (totalSeconds % 3600L) / 60L
  val seconds = totalSeconds % 60L
  return if (hours > 0L) {
    String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
  } else {
    String.format(Locale.US, "%d:%02d", minutes, seconds)
  }
}
