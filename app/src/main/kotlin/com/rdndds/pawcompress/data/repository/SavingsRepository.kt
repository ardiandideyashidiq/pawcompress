package com.rdndds.pawcompress.data.repository

import android.content.Context
import androidx.compose.runtime.Immutable
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

private val Context.savingsDataStore by preferencesDataStore(name = "pawcompress_savings")

@Immutable
data class CompressionHistoryEntry(
  val id: Long,
  val sourceUri: String,
  val outputUri: String,
  val isVideo: Boolean,
  val originalBytes: Long,
  val compressedBytes: Long,
  val timestampMs: Long,
) {
  val savedPercent: Int
    get() =
      if (originalBytes <= 0L) 0
      else (((originalBytes - compressedBytes).coerceAtLeast(0L) * 100L) / originalBytes).toInt()
}

@Immutable
data class SavingsStats(
  val totalSavedBytes: Long = 0L,
  val totalFilesCompressed: Int = 0,
  val history: List<CompressionHistoryEntry> = emptyList(),
)

@Immutable
data class AppSettings(
  val parallelPhotos: Boolean = true,
  val keepExifByDefault: Boolean = true,
)

object SavingsRepository {
  private val KEY_SAVED_BYTES = longPreferencesKey("total_saved_bytes")
  private val KEY_FILES_COUNT = intPreferencesKey("total_files_compressed")
  private val KEY_HISTORY_JSON = stringPreferencesKey("compression_history_json")
  private val KEY_PARALLEL_PHOTOS = booleanPreferencesKey("parallel_photos")
  private val KEY_KEEP_EXIF_DEFAULT = booleanPreferencesKey("keep_exif_default")

  fun settingsFlow(context: Context): Flow<AppSettings> =
    context.applicationContext.savingsDataStore.data.map { prefs ->
      AppSettings(
        parallelPhotos = prefs[KEY_PARALLEL_PHOTOS] ?: true,
        keepExifByDefault = prefs[KEY_KEEP_EXIF_DEFAULT] ?: true,
      )
    }

  suspend fun setParallelPhotos(context: Context, enabled: Boolean) {
    context.applicationContext.savingsDataStore.edit { it[KEY_PARALLEL_PHOTOS] = enabled }
  }

  suspend fun setKeepExifByDefault(context: Context, enabled: Boolean) {
    context.applicationContext.savingsDataStore.edit { it[KEY_KEEP_EXIF_DEFAULT] = enabled }
  }

  fun statsFlow(context: Context): Flow<SavingsStats> =
    context.applicationContext.savingsDataStore.data.map { prefs ->
      SavingsStats(
        totalSavedBytes = prefs[KEY_SAVED_BYTES] ?: 0L,
        totalFilesCompressed = prefs[KEY_FILES_COUNT] ?: 0,
        history = decodeHistory(prefs[KEY_HISTORY_JSON].orEmpty()),
      )
    }

  suspend fun recordSavings(
    context: Context,
    sourceUri: String,
    outputUri: String,
    isVideo: Boolean,
    originalBytes: Long,
    compressedBytes: Long,
  ) {
    val saved = (originalBytes - compressedBytes).coerceAtLeast(0L)
    val now = System.currentTimeMillis()
    val entry =
      CompressionHistoryEntry(
        id = now,
        sourceUri = sourceUri,
        outputUri = outputUri,
        isVideo = isVideo,
        originalBytes = originalBytes,
        compressedBytes = compressedBytes,
        timestampMs = now,
      )
    context.applicationContext.savingsDataStore.edit { prefs ->
      prefs[KEY_SAVED_BYTES] = (prefs[KEY_SAVED_BYTES] ?: 0L) + saved
      prefs[KEY_FILES_COUNT] = (prefs[KEY_FILES_COUNT] ?: 0) + 1
      val existing = decodeHistory(prefs[KEY_HISTORY_JSON].orEmpty())
      val updated = (listOf(entry) + existing).take(100)
      prefs[KEY_HISTORY_JSON] = encodeHistory(updated)
    }
  }

  suspend fun clearHistory(context: Context) {
    context.applicationContext.savingsDataStore.edit { prefs ->
      prefs.remove(KEY_HISTORY_JSON)
    }
  }

  private fun encodeHistory(entries: List<CompressionHistoryEntry>): String {
    val arr = JSONArray()
    for (e in entries) {
      arr.put(
        JSONObject().apply {
          put("id", e.id)
          put("sourceUri", e.sourceUri)
          put("outputUri", e.outputUri)
          put("isVideo", e.isVideo)
          put("originalBytes", e.originalBytes)
          put("compressedBytes", e.compressedBytes)
          put("timestampMs", e.timestampMs)
        },
      )
    }
    return arr.toString()
  }

  private fun decodeHistory(raw: String): List<CompressionHistoryEntry> {
    if (raw.isBlank()) return emptyList()
    return runCatching {
      val arr = JSONArray(raw)
      buildList(arr.length()) {
        for (i in 0 until arr.length()) {
          val obj = arr.getJSONObject(i)
          add(
            CompressionHistoryEntry(
              id = obj.optLong("id"),
              sourceUri = obj.optString("sourceUri"),
              outputUri = obj.optString("outputUri"),
              isVideo = obj.optBoolean("isVideo"),
              originalBytes = obj.optLong("originalBytes"),
              compressedBytes = obj.optLong("compressedBytes"),
              timestampMs = obj.optLong("timestampMs"),
            ),
          )
        }
      }
    }.getOrDefault(emptyList())
  }
}
