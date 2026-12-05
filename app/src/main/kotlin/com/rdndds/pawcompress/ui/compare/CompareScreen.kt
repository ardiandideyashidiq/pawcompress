package com.rdndds.pawcompress.ui.compare

import android.content.Intent
import android.net.Uri
import android.view.TextureView
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.CompareArrows
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.exoplayer.ExoPlayer
import coil3.compose.AsyncImage
import com.rdndds.pawcompress.data.model.formatBytes
import com.rdndds.pawcompress.data.model.formatDurationMs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CompareScreen(
  originalUri: String,
  compressedUri: String,
  isVideo: Boolean,
  onBack: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  var originalBytes by remember { mutableLongStateOf(0L) }
  var compressedBytes by remember { mutableLongStateOf(0L) }

  LaunchedEffect(originalUri, compressedUri) {
    withContext(Dispatchers.IO) {
      originalBytes =
        runCatching { context.contentResolver.openAssetFileDescriptor(Uri.parse(originalUri), "r")?.use { it.length } ?: 0L }
          .getOrDefault(0L)
      compressedBytes =
        runCatching { context.contentResolver.openAssetFileDescriptor(Uri.parse(compressedUri), "r")?.use { it.length } ?: 0L }
          .getOrDefault(0L)
    }
  }

  val savedPct =
    if (originalBytes > 0L) (((originalBytes - compressedBytes).coerceAtLeast(0L) * 100L) / originalBytes).toInt()
    else 0

  Scaffold(
    modifier = modifier.fillMaxSize(),
    topBar = {
      TopAppBar(
        title = {
          Column {
            Text(if (isVideo) "Compare Video" else "Compare Photo")
            if (originalBytes > 0L && compressedBytes > 0L) {
              Text(
                text = "${formatBytes(originalBytes)} → ${formatBytes(compressedBytes)} · Saved $savedPct%",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
              )
            }
          }
        },
        navigationIcon = {
          IconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
          }
        },
        actions = {
          IconButton(
            onClick = {
              val shareIntent =
                Intent(Intent.ACTION_SEND).apply {
                  type = if (isVideo) "video/*" else "image/*"
                  putExtra(Intent.EXTRA_STREAM, Uri.parse(compressedUri))
                  addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
              context.startActivity(Intent.createChooser(shareIntent, "Share compressed media"))
            },
          ) {
            Icon(Icons.Rounded.Share, contentDescription = "Share")
          }
        },
      )
    },
  ) { innerPadding ->
    if (isVideo) {
      VideoCompareContent(
        originalUri = originalUri,
        compressedUri = compressedUri,
        modifier = Modifier.fillMaxSize().padding(innerPadding).padding(16.dp),
      )
    } else {
      PhotoCompareContent(
        originalUri = originalUri,
        compressedUri = compressedUri,
        modifier = Modifier.fillMaxSize().padding(innerPadding).padding(16.dp),
      )
    }
  }
}

@Composable
private fun VideoCompareContent(
  originalUri: String,
  compressedUri: String,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  var showCompressed by remember { mutableStateOf(true) }
  var isPlaying by remember { mutableStateOf(true) }
  var isMuted by remember { mutableStateOf(false) }
  var positionMs by remember { mutableLongStateOf(0L) }
  var durationMs by remember { mutableLongStateOf(1L) }
  var videoAspectRatio by remember { mutableFloatStateOf(16f / 9f) }

  val exoPlayer = remember(context) {
    ExoPlayer.Builder(context).build().apply {
      repeatMode = Player.REPEAT_MODE_ONE
      playWhenReady = true
    }
  }

  DisposableEffect(exoPlayer) {
    val listener =
      object : Player.Listener {
        override fun onVideoSizeChanged(videoSize: VideoSize) {
          if (videoSize.width > 0 && videoSize.height > 0) {
            videoAspectRatio =
              (videoSize.width * videoSize.pixelWidthHeightRatio) / videoSize.height.toFloat()
          }
        }
      }
    exoPlayer.addListener(listener)
    onDispose {
      exoPlayer.removeListener(listener)
      exoPlayer.release()
    }
  }

  // Switch between Original and Compressed at the exact same timestamp
  LaunchedEffect(showCompressed, originalUri, compressedUri) {
    val resumePos = exoPlayer.currentPosition.coerceAtLeast(0L)
    val targetUri = if (showCompressed) compressedUri else originalUri
    exoPlayer.setMediaItem(MediaItem.fromUri(Uri.parse(targetUri)))
    exoPlayer.prepare()
    if (resumePos > 0L) exoPlayer.seekTo(resumePos)
    exoPlayer.playWhenReady = isPlaying
  }

  // Poll playback position smoothly
  LaunchedEffect(exoPlayer) {
    while (true) {
      positionMs = exoPlayer.currentPosition.coerceAtLeast(0L)
      val dur = exoPlayer.duration
      if (dur > 0L) durationMs = dur
      isPlaying = exoPlayer.isPlaying
      delay(100L)
    }
  }

  Column(
    modifier = modifier,
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    // Original vs Compressed instant toggle
    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
      SegmentedButton(
        selected = !showCompressed,
        onClick = { showCompressed = false },
        shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
      ) {
        Text("Original")
      }
      SegmentedButton(
        selected = showCompressed,
        onClick = { showCompressed = true },
        shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
      ) {
        Text("Compressed")
      }
    }

    // Video Player Surface with true native aspect ratio (zero stretching)
    Box(
      contentAlignment = Alignment.Center,
      modifier =
        Modifier
          .fillMaxWidth()
          .weight(1f)
          .clip(MaterialTheme.shapes.extraLarge)
          .background(Color.Black)
          .clickable {
            if (exoPlayer.isPlaying) {
              exoPlayer.pause()
              isPlaying = false
            } else {
              exoPlayer.play()
              isPlaying = true
            }
          },
    ) {
      AndroidView(
        factory = { ctx ->
          TextureView(ctx).also { tv ->
            exoPlayer.setVideoTextureView(tv)
          }
        },
        update = { tv ->
          exoPlayer.setVideoTextureView(tv)
        },
        modifier = Modifier.aspectRatio(videoAspectRatio.coerceIn(0.3f, 3.0f)),
      )

      Surface(
        color =
          if (showCompressed) MaterialTheme.colorScheme.primary.copy(alpha = 0.88f)
          else Color.Black.copy(alpha = 0.65f),
        contentColor = if (showCompressed) MaterialTheme.colorScheme.onPrimary else Color.White,
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.align(Alignment.TopStart).padding(12.dp),
      ) {
        Text(
          text = if (showCompressed) "Compressed" else "Original",
          style = MaterialTheme.typography.labelMedium,
          modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
        )
      }
    }

    // Playback Controls Card
    Surface(
      shape = MaterialTheme.shapes.extraLarge,
      color = MaterialTheme.colorScheme.surfaceContainer,
      modifier = Modifier.fillMaxWidth(),
    ) {
      Column(
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Slider(
          value = positionMs.coerceAtMost(durationMs).toFloat(),
          onValueChange = { newPos ->
            positionMs = newPos.toLong()
            exoPlayer.seekTo(newPos.toLong())
          },
          valueRange = 0f..durationMs.coerceAtLeast(1L).toFloat(),
          modifier = Modifier.fillMaxWidth(),
        )

        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Text(
            text = "${formatDurationMs(positionMs)} / ${formatDurationMs(durationMs)}",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )

          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            IconButton(
              onClick = {
                isMuted = !isMuted
                exoPlayer.volume = if (isMuted) 0f else 1f
              },
            ) {
              Icon(
                imageVector = if (isMuted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                contentDescription = if (isMuted) "Unmute" else "Mute",
              )
            }

            FilledIconButton(
              onClick = {
                if (exoPlayer.isPlaying) {
                  exoPlayer.pause()
                  isPlaying = false
                } else {
                  exoPlayer.play()
                  isPlaying = true
                }
              },
              modifier = Modifier.size(48.dp),
            ) {
              Icon(
                imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                contentDescription = if (isPlaying) "Pause" else "Play",
              )
            }
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun PhotoCompareContent(
  originalUri: String,
  compressedUri: String,
  modifier: Modifier = Modifier,
) {
  var splitFraction by remember { mutableFloatStateOf(0.5f) }
  var containerWidthPx by remember { mutableFloatStateOf(1f) }
  var isDragging by remember { mutableStateOf(false) }
  val density = LocalDensity.current
  val motionScheme = MaterialTheme.motionScheme
  val handleSize = 44.dp
  val handleHalfPx = with(density) { (handleSize / 2).toPx() }
  val handleScale by animateFloatAsState(
    targetValue = if (isDragging) 1.2f else 1f,
    animationSpec = motionScheme.fastSpatialSpec(),
    label = "compare-handle-scale",
  )

  Column(
    modifier = modifier,
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Box(
      modifier =
        Modifier
          .fillMaxWidth()
          .weight(1f)
          .clip(MaterialTheme.shapes.extraLarge)
          .background(MaterialTheme.colorScheme.surfaceContainerHigh)
          .onSizeChanged { containerWidthPx = it.width.toFloat().coerceAtLeast(1f) }
          .pointerInput(Unit) {
            detectHorizontalDragGestures(
              onDragStart = { isDragging = true },
              onDragEnd = { isDragging = false },
              onDragCancel = { isDragging = false },
            ) { change, dragAmount ->
              change.consume()
              splitFraction = (splitFraction + dragAmount / containerWidthPx).coerceIn(0.05f, 0.95f)
            }
          },
    ) {
      // Right layer: Compressed
      AsyncImage(
        model = compressedUri,
        contentDescription = "Compressed",
        contentScale = ContentScale.Fit,
        modifier = Modifier.fillMaxSize(),
      )

      // Left layer: Original clipped in Draw phase + crisp vertical split divider line
      AsyncImage(
        model = originalUri,
        contentDescription = "Original",
        contentScale = ContentScale.Fit,
        modifier =
          Modifier.fillMaxSize().drawWithContent {
            val splitX = size.width * splitFraction
            clipRect(right = splitX) {
              this@drawWithContent.drawContent()
            }
            drawLine(
              color = Color.White,
              start = Offset(splitX, 0f),
              end = Offset(splitX, size.height),
              strokeWidth = 3.dp.toPx(),
            )
          },
      )

      // Crisp shadowed circular drag handle with < > chevrons that springs up while dragging
      Surface(
        shape = CircleShape,
        color = Color.White,
        contentColor = MaterialTheme.colorScheme.primary,
        shadowElevation = if (isDragging) 10.dp else 6.dp,
        modifier =
          Modifier
            .align(Alignment.CenterStart)
            .offset {
              IntOffset(
                x = (containerWidthPx * splitFraction - handleHalfPx).roundToInt(),
                y = 0,
              )
            }
            .size(handleSize)
            .graphicsLayer {
              scaleX = handleScale
              scaleY = handleScale
            },
      ) {
        Box(contentAlignment = Alignment.Center) {
          Icon(
            imageVector = Icons.AutoMirrored.Rounded.CompareArrows,
            contentDescription = "Drag to compare",
            modifier = Modifier.size(24.dp),
          )
        }
      }

      Surface(
        color = Color.Black.copy(alpha = 0.65f),
        contentColor = Color.White,
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.align(Alignment.TopStart).padding(12.dp),
      ) {
        Text("Original", style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp))
      }

      Surface(
        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.88f),
        contentColor = MaterialTheme.colorScheme.onPrimary,
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.align(Alignment.TopEnd).padding(12.dp),
      ) {
        Text("Compressed", style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp))
      }

      Surface(
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        shape = CircleShape,
        shadowElevation = 4.dp,
        modifier = Modifier.align(Alignment.BottomCenter).padding(14.dp),
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
        ) {
          Icon(Icons.AutoMirrored.Rounded.CompareArrows, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(6.dp))
          Text("Drag horizontally to compare", style = MaterialTheme.typography.labelMedium)
        }
      }
    }
  }
}
