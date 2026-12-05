package com.rdndds.pawcompress.data.repository

import android.content.ContentResolver
import android.content.ContentUris
import android.provider.MediaStore
import com.rdndds.pawcompress.MediaFilter
import com.rdndds.pawcompress.data.model.MediaItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class MediaStoreRepository(
  private val contentResolver: ContentResolver,
) {
  suspend fun loadMedia(filter: MediaFilter): List<MediaItem> =
    withContext(Dispatchers.IO) {
      val items = mutableListOf<MediaItem>()
      if (filter == MediaFilter.ALL || filter == MediaFilter.PHOTOS) {
        items += queryImages()
      }
      if (filter == MediaFilter.ALL || filter == MediaFilter.VIDEOS) {
        items += queryVideos()
      }
      items.sortByDescending { it.dateAddedSec }
      items
    }

  private fun queryImages(): List<MediaItem> {
    val result = mutableListOf<MediaItem>()
    val projection =
      arrayOf(
        MediaStore.Images.Media._ID,
        MediaStore.Images.Media.DISPLAY_NAME,
        MediaStore.Images.Media.MIME_TYPE,
        MediaStore.Images.Media.SIZE,
        MediaStore.Images.Media.WIDTH,
        MediaStore.Images.Media.HEIGHT,
        MediaStore.Images.Media.BUCKET_DISPLAY_NAME,
        MediaStore.Images.Media.DATE_ADDED,
      )
    val sortOrder = "${MediaStore.Images.Media.DATE_ADDED} DESC"

    contentResolver.query(
      MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
      projection,
      "${MediaStore.Images.Media.SIZE} > 0",
      null,
      sortOrder,
    )?.use { cursor ->
      val idCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
      val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DISPLAY_NAME)
      val mimeCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.MIME_TYPE)
      val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.SIZE)
      val widthCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.WIDTH)
      val heightCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.HEIGHT)
      val bucketCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.BUCKET_DISPLAY_NAME)
      val dateCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_ADDED)

      while (cursor.moveToNext()) {
        val id = cursor.getLong(idCol)
        val uri = ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id)
        result +=
          MediaItem(
            id = id,
            uri = uri.toString(),
            displayName = cursor.getString(nameCol) ?: "IMG_$id",
            mimeType = cursor.getString(mimeCol) ?: "image/jpeg",
            sizeBytes = cursor.getLong(sizeCol),
            width = cursor.getInt(widthCol),
            height = cursor.getInt(heightCol),
            durationMs = 0L,
            bucketName = cursor.getString(bucketCol) ?: "Other",
            dateAddedSec = cursor.getLong(dateCol),
            isVideo = false,
          )
      }
    }
    return result
  }

  private fun queryVideos(): List<MediaItem> {
    val result = mutableListOf<MediaItem>()
    val projection =
      arrayOf(
        MediaStore.Video.Media._ID,
        MediaStore.Video.Media.DISPLAY_NAME,
        MediaStore.Video.Media.MIME_TYPE,
        MediaStore.Video.Media.SIZE,
        MediaStore.Video.Media.WIDTH,
        MediaStore.Video.Media.HEIGHT,
        MediaStore.Video.Media.DURATION,
        MediaStore.Video.Media.BUCKET_DISPLAY_NAME,
        MediaStore.Video.Media.DATE_ADDED,
      )
    val sortOrder = "${MediaStore.Video.Media.DATE_ADDED} DESC"

    contentResolver.query(
      MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
      projection,
      "${MediaStore.Video.Media.SIZE} > 0",
      null,
      sortOrder,
    )?.use { cursor ->
      val idCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
      val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DISPLAY_NAME)
      val mimeCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.MIME_TYPE)
      val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.SIZE)
      val widthCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.WIDTH)
      val heightCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.HEIGHT)
      val durationCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DURATION)
      val bucketCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.BUCKET_DISPLAY_NAME)
      val dateCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DATE_ADDED)

      while (cursor.moveToNext()) {
        val id = cursor.getLong(idCol)
        val uri = ContentUris.withAppendedId(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, id)
        result +=
          MediaItem(
            id = id,
            uri = uri.toString(),
            displayName = cursor.getString(nameCol) ?: "VID_$id",
            mimeType = cursor.getString(mimeCol) ?: "video/mp4",
            sizeBytes = cursor.getLong(sizeCol),
            width = cursor.getInt(widthCol),
            height = cursor.getInt(heightCol),
            durationMs = cursor.getLong(durationCol),
            bucketName = cursor.getString(bucketCol) ?: "Other",
            dateAddedSec = cursor.getLong(dateCol),
            isVideo = true,
          )
      }
    }
    return result
  }
}
