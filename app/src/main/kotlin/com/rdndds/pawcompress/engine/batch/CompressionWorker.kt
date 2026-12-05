package com.rdndds.pawcompress.engine.batch

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.rdndds.pawcompress.engine.photo.PhotoCompressionConfig
import com.rdndds.pawcompress.engine.photo.PhotoCompressor
import com.rdndds.pawcompress.engine.video.VideoCompressionConfig
import com.rdndds.pawcompress.engine.video.VideoCompressor
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

enum class OperationMode {
  SERIAL,
  PARALLEL,
}

class CompressionWorker(
  appContext: Context,
  params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

  override suspend fun doWork(): Result {
    val photoUris = inputData.getStringArray(KEY_PHOTO_URIS)?.toList().orEmpty()
    val videoUris = inputData.getStringArray(KEY_VIDEO_URIS)?.toList().orEmpty()
    val modeName = inputData.getString(KEY_OPERATION_MODE) ?: OperationMode.SERIAL.name
    val mode = runCatching { OperationMode.valueOf(modeName) }.getOrDefault(OperationMode.SERIAL)

    val total = photoUris.size + videoUris.size
    if (total == 0) return Result.success()

    setForeground(createForegroundInfo(0, total))

    val photoCompressor = PhotoCompressor(applicationContext)
    val videoCompressor = VideoCompressor(applicationContext)
    val completed = AtomicInteger(0)

    try {
      // Photos: support PARALLEL (bounded by Semaphore to prevent OOM) or SERIAL
      if (mode == OperationMode.PARALLEL && photoUris.size > 1) {
        val semaphore = Semaphore(permits = 2)
        coroutineScope {
          photoUris.map { uri ->
            async {
              semaphore.withPermit {
                photoCompressor.compress(uri, PhotoCompressionConfig())
                reportProgress(completed.incrementAndGet(), total)
              }
            }
          }.awaitAll()
        }
      } else {
        for (uri in photoUris) {
          photoCompressor.compress(uri, PhotoCompressionConfig())
          reportProgress(completed.incrementAndGet(), total)
        }
      }

      // Videos: always SERIAL so hardware MediaCodec encoder is not contended
      for (uri in videoUris) {
        videoCompressor.compress(uri, VideoCompressionConfig()) { _ -> }
        reportProgress(completed.incrementAndGet(), total)
      }

      return Result.success(workDataOf(KEY_COMPLETED to completed.get(), KEY_TOTAL to total))
    } catch (e: CancellationException) {
      throw e
    } catch (t: Throwable) {
      return Result.failure(workDataOf(KEY_ERROR to (t.message ?: "Batch compression failed")))
    }
  }

  private suspend fun reportProgress(completed: Int, total: Int) {
    setProgress(workDataOf(KEY_COMPLETED to completed, KEY_TOTAL to total))
    setForeground(createForegroundInfo(completed, total))
  }

  private fun createForegroundInfo(completed: Int, total: Int): ForegroundInfo {
    ensureNotificationChannel()
    val cancelIntent = WorkManager.getInstance(applicationContext).createCancelPendingIntent(id)
    val notification =
      NotificationCompat.Builder(applicationContext, CHANNEL_ID)
        .setSmallIcon(android.R.drawable.stat_sys_download)
        .setContentTitle("Pawcompress Batch")
        .setContentText("Compressing $completed / $total items")
        .setOngoing(true)
        .setProgress(total, completed, false)
        .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Cancel", cancelIntent)
        .build()

    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      ForegroundInfo(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
    } else {
      ForegroundInfo(NOTIFICATION_ID, notification)
    }
  }

  private fun ensureNotificationChannel() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      val manager = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
      val channel =
        NotificationChannel(
          CHANNEL_ID,
          "Batch Compression",
          NotificationManager.IMPORTANCE_LOW,
        )
      manager.createNotificationChannel(channel)
    }
  }

  companion object {
    const val TAG_BATCH = "paw_batch"
    const val KEY_PHOTO_URIS = "photo_uris"
    const val KEY_VIDEO_URIS = "video_uris"
    const val KEY_OPERATION_MODE = "operation_mode"
    const val KEY_COMPLETED = "completed"
    const val KEY_TOTAL = "total"
    const val KEY_ERROR = "error"
    private const val CHANNEL_ID = "pawcompress_batch_channel"
    private const val NOTIFICATION_ID = 4041
  }
}
