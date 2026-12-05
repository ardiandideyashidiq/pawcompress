package com.rdndds.pawcompress.ui.video

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Compare
import androidx.compose.material.icons.rounded.Compress
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import coil3.compose.AsyncImage
import com.rdndds.pawcompress.data.model.formatBytes
import com.rdndds.pawcompress.data.model.formatDurationMs
import com.rdndds.pawcompress.engine.video.VideoCodecOption
import com.rdndds.pawcompress.engine.video.VideoCompressionMode
import com.rdndds.pawcompress.engine.video.VideoPreset
import com.rdndds.pawcompress.ui.components.CompressionProgressDialog
import com.rdndds.pawcompress.ui.components.CompressionResultBanner
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun VideoConfigScreen(
  uris: List<String>,
  onBack: () -> Unit,
  onCompare: (originalUri: String, compressedUri: String) -> Unit,
  modifier: Modifier = Modifier,
  viewModel: VideoConfigViewModel = viewModel(),
) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val motionScheme = MaterialTheme.motionScheme

  LaunchedEffect(uris) {
    viewModel.setUris(uris)
  }

  if (uiState.isCompressing) {
    val total = uiState.sourceUris.size.coerceAtLeast(1)
    val current = uiState.currentIndex.coerceIn(1, total)
    val overallProgress = ((current - 1) + uiState.currentProgress.coerceIn(0f, 1f)) / total.toFloat()
    CompressionProgressDialog(
      title = "Compressing Video",
      currentItemLabel = "Compressing $current of $total...",
      progress = overallProgress,
      subtitle = "Hardware transcoding with Media3 (${uiState.config.codec.label})...",
    )
  }

  Scaffold(
    modifier = modifier.fillMaxSize(),
    topBar = {
      TopAppBar(
        title = {
          Column {
            Text("Video Compressor", style = MaterialTheme.typography.titleLarge)
            val metaText =
              uiState.firstVideoMeta?.let {
                "${uiState.sourceUris.size} video(s) · ${it.width}x${it.height} · ${formatDurationMs(it.durationMs)}"
              } ?: "${uiState.sourceUris.size} video(s) selected"
            Text(
              text = metaText,
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        },
        navigationIcon = {
          IconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
          }
        },
      )
    },
    bottomBar = {
      Surface(tonalElevation = 3.dp, modifier = Modifier.fillMaxWidth()) {
        Box(modifier = Modifier.navigationBarsPadding().padding(horizontal = 20.dp, vertical = 14.dp)) {
          Button(
            onClick = viewModel::startCompression,
            enabled = !uiState.isCompressing && uiState.sourceUris.isNotEmpty(),
            shape = CircleShape,
            modifier = Modifier.fillMaxWidth().height(56.dp),
          ) {
            if (uiState.isCompressing) {
              LoadingIndicator(modifier = Modifier.size(24.dp))
              Spacer(Modifier.width(12.dp))
              val pct = (uiState.currentProgress * 100).toInt()
              Text("Video ${uiState.currentIndex}/${uiState.sourceUris.size} · $pct%", fontWeight = FontWeight.SemiBold)
            } else {
              Icon(Icons.Rounded.Compress, contentDescription = null)
              Spacer(Modifier.width(8.dp))
              Text("Compress ${uiState.sourceUris.size} Video(s)", fontWeight = FontWeight.Bold)
            }
          }
        }
      }
    },
  ) { innerPadding ->
    LazyColumn(
      modifier = Modifier.fillMaxSize(),
      contentPadding =
        PaddingValues(
          start = 20.dp,
          end = 20.dp,
          top = innerPadding.calculateTopPadding() + 8.dp,
          bottom = innerPadding.calculateBottomPadding() + 24.dp,
        ),
      verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
      if (uiState.sourceUris.isNotEmpty()) {
        item(key = "video-strip") {
          if (uiState.sourceUris.size == 1) {
            AsyncImage(
              model = uiState.sourceUris.first(),
              contentDescription = null,
              contentScale = ContentScale.Crop,
              modifier = Modifier.fillMaxWidth().height(168.dp).clip(MaterialTheme.shapes.extraLarge),
            )
          } else {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
              items(uiState.sourceUris, key = { it }) { uri ->
                AsyncImage(
                  model = uri,
                  contentDescription = null,
                  contentScale = ContentScale.Crop,
                  modifier = Modifier.size(width = 128.dp, height = 84.dp).clip(MaterialTheme.shapes.medium),
                )
              }
            }
          }
        }
      }

      if (uiState.errorMessage != null) {
        item(key = "error") {
          Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Text(
              text = uiState.errorMessage ?: "",
              color = MaterialTheme.colorScheme.onErrorContainer,
              modifier = Modifier.padding(16.dp),
            )
          }
        }
      }

      if (uiState.results.isNotEmpty() && !uiState.isCompressing) {
        item(key = "result") {
          val first = uiState.results.first()
          CompressionResultBanner(
            savedPercent = uiState.totalSavedPercent,
            originalBytes = uiState.totalOriginalBytes,
            compressedBytes = uiState.totalCompressedBytes,
            destinationLabel = "Movies/Pawcompress",
            onCompare = { onCompare(first.sourceUri, first.outputUri) },
          )
        }
      }

      // Mode Selector
      item(key = "mode-selector") {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text("Compression Mode", style = MaterialTheme.typography.titleMedium)
          val modes = VideoCompressionMode.entries
          SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            modes.forEachIndexed { index, mode ->
              SegmentedButton(
                selected = uiState.config.mode == mode,
                onClick = { viewModel.setMode(mode) },
                shape = SegmentedButtonDefaults.itemShape(index = index, count = modes.size),
              ) {
                Text(
                  when (mode) {
                    VideoCompressionMode.PRESET -> "Presets"
                    VideoCompressionMode.TARGET_SIZE -> "File Size"
                    VideoCompressionMode.CUSTOM -> "Custom"
                  },
                )
              }
            }
          }
        }
      }

      // Mode Controls
      item(key = "mode-controls") {
        AnimatedContent(
          targetState = uiState.config.mode,
          transitionSpec = {
            fadeIn(motionScheme.defaultEffectsSpec()) togetherWith fadeOut(motionScheme.fastEffectsSpec())
          },
          label = "video-mode-content",
        ) { mode ->
          when (mode) {
            VideoCompressionMode.PRESET -> {
              Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                VideoPreset.entries.chunked(2).forEach { rowPresets ->
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                  ) {
                    rowPresets.forEach { preset ->
                      val selected = uiState.config.preset == preset
                      val interactionSource = remember { MutableInteractionSource() }
                      val isPressed by interactionSource.collectIsPressedAsState()
                      val scale by animateFloatAsState(
                        targetValue = if (isPressed) 0.96f else 1f,
                        animationSpec = motionScheme.fastSpatialSpec(),
                        label = "video-preset-scale",
                      )
                      val corner by animateDpAsState(
                        targetValue = if (selected) 22.dp else 14.dp,
                        animationSpec = motionScheme.defaultSpatialSpec(),
                        label = "video-preset-corner",
                      )
                      OutlinedCard(
                        onClick = { viewModel.setPreset(preset) },
                        interactionSource = interactionSource,
                        shape = RoundedCornerShape(corner),
                        border =
                          BorderStroke(
                            width = if (selected) 2.dp else 1.dp,
                            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                          ),
                        colors =
                          CardDefaults.outlinedCardColors(
                            containerColor =
                              if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                              else MaterialTheme.colorScheme.surface,
                          ),
                        modifier =
                          Modifier.weight(1f).graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                          },
                      ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                          Text(preset.label, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                          Text(
                            preset.subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                          )
                        }
                      }
                    }
                  }
                }
              }
            }

            VideoCompressionMode.TARGET_SIZE -> {
              Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
              ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                  Text("Target Size: ${uiState.config.targetSizeMb} MB", style = MaterialTheme.typography.titleMedium)
                  Text(
                    "Automatically calculates optimal video bitrate & resolution for Media3 hardware encoder.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                  Slider(
                    value = uiState.config.targetSizeMb.toFloat(),
                    onValueChange = { viewModel.setTargetSizeMb(it.toInt()) },
                    valueRange = 2f..100f,
                  )
                  LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(listOf(8, 10, 16, 25, 50), key = { it }) { mb ->
                      FilterChip(
                        selected = uiState.config.targetSizeMb == mb,
                        onClick = { viewModel.setTargetSizeMb(mb) },
                        label = { Text("$mb MB") },
                      )
                    }
                  }
                }
              }
            }

            VideoCompressionMode.CUSTOM -> {
              Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
              ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                  Text("Resolution Height", style = MaterialTheme.typography.titleSmall)
                  Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(360, 480, 720, 1080).forEach { h ->
                      FilterChip(
                        selected = uiState.config.customHeight == h,
                        onClick = { viewModel.setCustomHeight(h) },
                        label = { Text("${h}p") },
                      )
                    }
                  }
                  Text(
                    text = String.format(Locale.US, "Video Bitrate: %.1f Mbps", uiState.config.customBitrateMbps),
                    style = MaterialTheme.typography.titleSmall,
                  )
                  Slider(
                    value = uiState.config.customBitrateMbps,
                    onValueChange = viewModel::setCustomBitrateMbps,
                    valueRange = 0.5f..10.0f,
                  )
                }
              }
            }
          }
        }
      }

      // Trim & Audio Options
      item(key = "trim-and-audio") {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
          val durationMs = uiState.firstVideoMeta?.durationMs ?: 0L
          if (durationMs > 1_000L && uiState.sourceUris.size == 1) {
            Card(
              shape = MaterialTheme.shapes.large,
              colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
            ) {
              Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Trim Video", style = MaterialTheme.typography.titleSmall)
                Text(
                  text = "${formatDurationMs(uiState.config.edit.trimStartMs)} — ${formatDurationMs(uiState.config.edit.trimEndMs)}",
                  style = MaterialTheme.typography.labelMedium,
                  color = MaterialTheme.colorScheme.primary,
                )
                val endVal = uiState.config.edit.trimEndMs.coerceAtMost(durationMs).coerceAtLeast(1L)
                val startVal = uiState.config.edit.trimStartMs.coerceAtMost(endVal)
                RangeSlider(
                  value = startVal.toFloat()..endVal.toFloat(),
                  onValueChange = { range ->
                    viewModel.setTrimRange(range.start.toLong(), range.endInclusive.toLong())
                  },
                  valueRange = 0f..durationMs.toFloat(),
                )
              }
            }
          }

          Text("Codec", style = MaterialTheme.typography.titleMedium)
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            VideoCodecOption.entries.forEach { codec ->
              FilterChip(
                selected = uiState.config.codec == codec,
                onClick = { viewModel.setCodec(codec) },
                label = { Text(codec.label) },
              )
            }
          }

          Surface(
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surfaceContainer,
            modifier = Modifier.fillMaxWidth(),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text("Remove Audio (Mute)", style = MaterialTheme.typography.titleSmall)
                Text(
                  "Strip audio track to save extra space",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              Switch(
                checked = uiState.config.edit.removeAudio,
                onCheckedChange = viewModel::setRemoveAudio,
              )
            }
          }
        }
      }
    }
  }
}
