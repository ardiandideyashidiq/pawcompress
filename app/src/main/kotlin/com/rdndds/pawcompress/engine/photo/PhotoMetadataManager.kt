package com.rdndds.pawcompress.engine.photo

import android.content.ContentResolver
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import java.io.File

object PhotoMetadataManager {
  private val PRESERVED_TAGS =
    listOf(
      ExifInterface.TAG_DATETIME,
      ExifInterface.TAG_DATETIME_ORIGINAL,
      ExifInterface.TAG_DATETIME_DIGITIZED,
      ExifInterface.TAG_MAKE,
      ExifInterface.TAG_MODEL,
      ExifInterface.TAG_EXPOSURE_TIME,
      ExifInterface.TAG_F_NUMBER,
      ExifInterface.TAG_ISO_SPEED_RATINGS,
      ExifInterface.TAG_FOCAL_LENGTH,
      ExifInterface.TAG_FLASH,
      ExifInterface.TAG_WHITE_BALANCE,
      ExifInterface.TAG_GPS_LATITUDE,
      ExifInterface.TAG_GPS_LATITUDE_REF,
      ExifInterface.TAG_GPS_LONGITUDE,
      ExifInterface.TAG_GPS_LONGITUDE_REF,
      ExifInterface.TAG_GPS_ALTITUDE,
      ExifInterface.TAG_GPS_ALTITUDE_REF,
      ExifInterface.TAG_GPS_TIMESTAMP,
      ExifInterface.TAG_GPS_DATESTAMP,
    )

  fun readOrientationDegrees(contentResolver: ContentResolver, sourceUri: Uri): Int =
    runCatching {
      contentResolver.openInputStream(sourceUri)?.use { stream ->
        val exif = ExifInterface(stream)
        when (exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
          ExifInterface.ORIENTATION_ROTATE_90 -> 90
          ExifInterface.ORIENTATION_ROTATE_180 -> 180
          ExifInterface.ORIENTATION_ROTATE_270 -> 270
          else -> 0
        }
      } ?: 0
    }.getOrDefault(0)

  fun copyExifToFile(contentResolver: ContentResolver, sourceUri: Uri, targetFile: File) {
    runCatching {
      val sourceExif =
        contentResolver.openInputStream(sourceUri)?.use { ExifInterface(it) } ?: return
      val targetExif = ExifInterface(targetFile)
      for (tag in PRESERVED_TAGS) {
        val value = sourceExif.getAttribute(tag)
        if (value != null) {
          targetExif.setAttribute(tag, value)
        }
      }
      // Pixels are already rotated upright during decode/transform
      targetExif.setAttribute(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL.toString())
      targetExif.saveAttributes()
    }
  }
}
