package com.rdndds.pawcompress

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

@Serializable
enum class MediaFilter {
  ALL,
  PHOTOS,
  VIDEOS,
}

@Serializable data object HomeRoute : NavKey

@Serializable data class PickerRoute(val filter: MediaFilter = MediaFilter.ALL) : NavKey

@Serializable data class PhotoConfigRoute(val uris: List<String> = emptyList()) : NavKey

@Serializable data class VideoConfigRoute(val uris: List<String> = emptyList()) : NavKey

@Serializable data object BatchQueueRoute : NavKey

@Serializable data class CompareRoute(val originalUri: String, val compressedUri: String, val isVideo: Boolean) : NavKey

@Serializable data object SettingsRoute : NavKey
