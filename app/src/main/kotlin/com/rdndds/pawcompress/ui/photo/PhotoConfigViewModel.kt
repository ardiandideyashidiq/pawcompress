package com.rdndds.pawcompress.ui.photo

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.rdndds.pawcompress.engine.photo.AutoPhotoPreset
import com.rdndds.pawcompress.engine.photo.PhotoCompressionConfig
import com.rdndds.pawcompress.engine.photo.PhotoCompressionMode
import com.rdndds.pawcompress.engine.photo.PhotoCompressionResult
import com.rdndds.pawcompress.engine.photo.PhotoCompressor
import com.rdndds.pawcompress.engine.photo.PhotoOutputFormat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class PhotoConfigUiState(
  val sourceUris: List<String> = emptyList(),
  val config: PhotoCompressionConfig = PhotoCompressionConfig(),
  val isCompressing: Boolean = false,
  val completedCount: Int = 0,
  val results: List<PhotoCompressionResult> = emptyList(),
  val errorMessage: String? = null,
) {
  val totalOriginalBytes: Long get() = results.sumOf { it.originalBytes }
  val totalCompressedBytes: Long get() = results.sumOf { it.compressedBytes }
  val totalSavedPercent: Int
    get() =
      if (totalOriginalBytes <= 0L) 0
      else (((totalOriginalBytes - totalCompressedBytes).coerceAtLeast(0L) * 100L) / totalOriginalBytes).toInt()
}

class PhotoConfigViewModel(application: Application) : AndroidViewModel(application) {
  private val compressor = PhotoCompressor(application.applicationContext)

  private val _uiState = MutableStateFlow(PhotoConfigUiState())
  val uiState: StateFlow<PhotoConfigUiState> = _uiState.asStateFlow()

  fun setUris(uris: List<String>) {
    _uiState.update { it.copy(sourceUris = uris, results = emptyList(), errorMessage = null) }
  }

  fun setMode(mode: PhotoCompressionMode) {
    _uiState.update { it.copy(config = it.config.copy(mode = mode)) }
  }

  fun setAutoPreset(preset: AutoPhotoPreset) {
    _uiState.update { it.copy(config = it.config.copy(autoPreset = preset)) }
  }

  fun setTargetSizeKb(kb: Int) {
    _uiState.update { it.copy(config = it.config.copy(targetSizeKb = kb.coerceIn(10, 50_000))) }
  }

  fun setScalePercent(percent: Int) {
    _uiState.update { it.copy(config = it.config.copy(scalePercent = percent.coerceIn(10, 100))) }
  }

  fun setQuality(quality: Int) {
    _uiState.update { it.copy(config = it.config.copy(quality = quality.coerceIn(5, 100))) }
  }

  fun setFormat(format: PhotoOutputFormat) {
    _uiState.update { it.copy(config = it.config.copy(format = format)) }
  }

  fun setKeepExif(keep: Boolean) {
    _uiState.update { it.copy(config = it.config.copy(keepExif = keep)) }
  }

  fun rotateRight() {
    _uiState.update { state ->
      val nextRot = (state.config.edit.rotationDegrees + 90) % 360
      state.copy(config = state.config.copy(edit = state.config.edit.copy(rotationDegrees = nextRot)))
    }
  }

  fun toggleFlipHorizontal() {
    _uiState.update { state ->
      state.copy(
        config =
          state.config.copy(
            edit = state.config.edit.copy(flipHorizontal = !state.config.edit.flipHorizontal),
          ),
      )
    }
  }

  fun startCompression() {
    val state = _uiState.value
    if (state.isCompressing || state.sourceUris.isEmpty()) return

    _uiState.update { it.copy(isCompressing = true, completedCount = 0, results = emptyList(), errorMessage = null) }

    viewModelScope.launch {
      val collected = mutableListOf<PhotoCompressionResult>()
      try {
        for (uri in state.sourceUris) {
          val result = compressor.compress(uri, state.config)
          collected += result
          _uiState.update { it.copy(completedCount = collected.size, results = collected.toList()) }
        }
      } catch (t: Throwable) {
        _uiState.update { it.copy(errorMessage = t.message ?: "Compression failed") }
      } finally {
        _uiState.update { it.copy(isCompressing = false) }
      }
    }
  }
}
