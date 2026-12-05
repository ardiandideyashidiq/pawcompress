package com.rdndds.pawcompress.ui.picker

import android.app.Application
import androidx.compose.runtime.Immutable
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.rdndds.pawcompress.MediaFilter
import com.rdndds.pawcompress.data.model.MediaItem
import com.rdndds.pawcompress.data.repository.MediaStoreRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class MediaSort {
  DATE_DESC,
  SIZE_DESC,
}

@Immutable
data class PickerUiState(
  val isLoading: Boolean = true,
  val filter: MediaFilter = MediaFilter.ALL,
  val sort: MediaSort = MediaSort.DATE_DESC,
  val selectedBucket: String? = null,
  val allItems: List<MediaItem> = emptyList(),
  val buckets: List<String> = emptyList(),
  val visibleItems: List<MediaItem> = emptyList(),
  val selectedUris: Set<String> = emptySet(),
  val totalSelectedBytes: Long = 0L,
) {
  val selectedItems: List<MediaItem>
    get() = allItems.filter { it.uri in selectedUris }
}

class PickerViewModel(application: Application) : AndroidViewModel(application) {
  private val repository = MediaStoreRepository(application.contentResolver)

  private val _uiState = MutableStateFlow(PickerUiState())
  val uiState: StateFlow<PickerUiState> = _uiState.asStateFlow()

  fun load(filter: MediaFilter) {
    _uiState.update {
      it.copy(
        isLoading = true,
        filter = filter,
        selectedBucket = null,
        selectedUris = emptySet(),
        totalSelectedBytes = 0L,
      )
    }
    viewModelScope.launch {
      val items = repository.loadMedia(filter)
      val buckets = items.map { it.bucketName }.distinct().sorted()
      _uiState.update { state ->
        state.copy(
          isLoading = false,
          allItems = items,
          buckets = buckets,
          visibleItems = computeVisible(items, state.selectedBucket, state.sort),
        )
      }
    }
  }

  fun selectBucket(bucket: String?) {
    _uiState.update { state ->
      state.copy(
        selectedBucket = bucket,
        visibleItems = computeVisible(state.allItems, bucket, state.sort),
      )
    }
  }

  fun toggleSort() {
    _uiState.update { state ->
      val next = if (state.sort == MediaSort.DATE_DESC) MediaSort.SIZE_DESC else MediaSort.DATE_DESC
      state.copy(
        sort = next,
        visibleItems = computeVisible(state.allItems, state.selectedBucket, next),
      )
    }
  }

  fun toggleSelection(uri: String) {
    _uiState.update { state ->
      val next = state.selectedUris.toMutableSet()
      val added = next.add(uri)
      if (!added) next.remove(uri)
      val delta = state.allItems.firstOrNull { it.uri == uri }?.sizeBytes ?: 0L
      val nextBytes = if (added) state.totalSelectedBytes + delta else (state.totalSelectedBytes - delta).coerceAtLeast(0L)
      state.copy(selectedUris = next, totalSelectedBytes = nextBytes)
    }
  }

  fun clearSelection() {
    _uiState.update { it.copy(selectedUris = emptySet(), totalSelectedBytes = 0L) }
  }

  private fun computeVisible(
    items: List<MediaItem>,
    bucket: String?,
    sort: MediaSort,
  ): List<MediaItem> {
    val filtered = if (bucket == null) items else items.filter { it.bucketName == bucket }
    return when (sort) {
      MediaSort.DATE_DESC -> filtered.sortedByDescending { it.dateAddedSec }
      MediaSort.SIZE_DESC -> filtered.sortedByDescending { it.sizeBytes }
    }
  }
}
