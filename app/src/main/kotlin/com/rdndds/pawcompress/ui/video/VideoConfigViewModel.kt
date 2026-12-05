package com.rdndds.pawcompress.ui.video

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.rdndds.pawcompress.engine.video.VideoCodecOption
import com.rdndds.pawcompress.engine.video.VideoCompressionConfig
import com.rdndds.pawcompress.engine.video.VideoCompressionMode
import com.rdndds.pawcompress.engine.video.VideoCompressionResult
import com.rdndds.pawcompress.engine.video.VideoCompressor
import com.rdndds.pawcompress.engine.video.VideoMetadata
import com.rdndds.pawcompress.engine.video.VideoPreset
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class VideoConfigUiState(
  val sourceUris: List<String> = emptyList(),
  val firstVideoMeta: VideoMetadata? = null,
  val config: VideoCompressionConfig = VideoCompressionConfig(),
  val isCompressing: Boolean = false,
  val currentIndex: Int = 0,
  val currentProgress: Float = 0f,
  val results: List<VideoCompressionResult> = emptyList(),
  val errorMessage: String? = null,
) {
  val totalOriginalBytes: Long get() = results.sumOf { it.originalBytes }
  val totalCompressedBytes: Long get() = results.sumOf { it.compressedBytes }
  val totalSavedPercent: Int
    get() =
      if (totalOriginalBytes <= 0L) 0
      else (((totalOriginalBytes - totalCompressedBytes).coerceAtLeast(0L) * 100L) / totalOriginalBytes).toInt()
}

class VideoConfigViewModel(application: Application) : AndroidViewModel(application) {
  private val compressor = VideoCompressor(application.applicationContext)

  private val _uiState = MutableStateFlow(VideoConfigUiState())
  val uiState: StateFlow<VideoConfigUiState> = _uiState.asStateFlow()

  fun setUris(uris: List<String>) {
    _uiState.update { it.copy(sourceUris = uris, results = emptyList(), errorMessage = null) }
    val first = uris.firstOrNull() ?: return
    viewModelScope.launch {
      val meta = compressor.readMetadata(first)
      _uiState.update { state ->
        state.copy(
          firstVideoMeta = meta,
          config =
            state.config.copy(
              edit = state.config.edit.copy(trimStartMs = 0L, trimEndMs = meta.durationMs),
            ),
        )
      }
    }
  }

  fun setMode(mode: VideoCompressionMode) {
    _uiState.update { it.copy(config = it.config.copy(mode = mode)) }
  }

  fun setPreset(preset: VideoPreset) {
    _uiState.update { it.copy(config = it.config.copy(preset = preset)) }
  }

  fun setTargetSizeMb(mb: Int) {
    _uiState.update { it.copy(config = it.config.copy(targetSizeMb = mb.coerceIn(1, 500))) }
  }

  fun setCustomHeight(height: Int) {
    _uiState.update { it.copy(config = it.config.copy(customHeight = height)) }
  }

  fun setCustomBitrateMbps(mbps: Float) {
    _uiState.update { it.copy(config = it.config.copy(customBitrateMbps = mbps.coerceIn(0.4f, 15f))) }
  }

  fun setCodec(codec: VideoCodecOption) {
    _uiState.update { it.copy(config = it.config.copy(codec = codec)) }
  }

  fun setRemoveAudio(remove: Boolean) {
    _uiState.update {
      it.copy(config = it.config.copy(edit = it.config.edit.copy(removeAudio = remove)))
    }
  }

  fun setTrimRange(startMs: Long, endMs: Long) {
    _uiState.update {
      it.copy(config = it.config.copy(edit = it.config.edit.copy(trimStartMs = startMs, trimEndMs = endMs)))
    }
  }

  fun startCompression() {
    val state = _uiState.value
    if (state.isCompressing || state.sourceUris.isEmpty()) return

    _uiState.update {
      it.copy(
        isCompressing = true,
        currentIndex = 0,
        currentProgress = 0f,
        results = emptyList(),
        errorMessage = null,
      )
    }

    viewModelScope.launch {
      val collected = mutableListOf<VideoCompressionResult>()
      try {
        state.sourceUris.forEachIndexed { index, uri ->
          _uiState.update { it.copy(currentIndex = index + 1, currentProgress = 0f) }
          // Only apply trim range when compressing a single video so multi-video batches aren't truncated
          val itemConfig =
            if (state.sourceUris.size == 1) state.config
            else state.config.copy(edit = state.config.edit.copy(trimStartMs = 0L, trimEndMs = 0L))
          val result =
            compressor.compress(uri, itemConfig) { progress ->
              _uiState.update { it.copy(currentProgress = progress) }
            }
          collected += result
          _uiState.update { it.copy(results = collected.toList()) }
        }
      } catch (e: CancellationException) {
        throw e
      } catch (t: Throwable) {
        _uiState.update { it.copy(errorMessage = t.message ?: "Video compression failed") }
      } finally {
        _uiState.update { it.copy(isCompressing = false) }
      }
    }
  }
}
