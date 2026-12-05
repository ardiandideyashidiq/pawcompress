package com.rdndds.pawcompress.ui.photo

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
import androidx.compose.material.icons.automirrored.rounded.RotateRight
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Compare
import androidx.compose.material.icons.rounded.Compress
import androidx.compose.material.icons.rounded.Flip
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
import com.rdndds.pawcompress.engine.photo.AutoPhotoPreset
import com.rdndds.pawcompress.engine.photo.PhotoCompressionMode
import com.rdndds.pawcompress.engine.photo.PhotoOutputFormat
import com.rdndds.pawcompress.ui.components.CompressionProgressDialog
import com.rdndds.pawcompress.ui.components.CompressionResultBanner

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PhotoConfigScreen(
  uris: List<String>,
  onBack: () -> Unit,
  onCompare: (originalUri: String, compressedUri: String) -> Unit,
  modifier: Modifier = Modifier,
  viewModel: PhotoConfigViewModel = viewModel(),
) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val motionScheme = MaterialTheme.motionScheme

  LaunchedEffect(uris) {
    viewModel.setUris(uris)
  }

  if (uiState.isCompressing) {
    val total = uiState.sourceUris.size.coerceAtLeast(1)
    val current = (uiState.completedCount + 1).coerceAtMost(total)
    val progress = uiState.completedCount.toFloat() / total.toFloat()
    CompressionProgressDialog(
      title = "Compressing Photos",
      currentItemLabel = "Compressing $current of $total...",
      progress = progress,
      subtitle = "Tuning quality & encoding ${uiState.config.format.label}...",
    )
  }

  Scaffold(
    modifier = modifier.fillMaxSize(),
    topBar = {
      TopAppBar(
        title = {
          Column {
            Text("Photo Compressor", style = MaterialTheme.typography.titleLarge)
            Text(
              text = "${uiState.sourceUris.size} photo(s) selected",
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
      Surface(
        tonalElevation = 3.dp,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Box(
          modifier = Modifier.navigationBarsPadding().padding(horizontal = 20.dp, vertical = 14.dp),
        ) {
          Button(
            onClick = viewModel::startCompression,
            enabled = !uiState.isCompressing && uiState.sourceUris.isNotEmpty(),
            shape = CircleShape,
            modifier = Modifier.fillMaxWidth().height(56.dp),
          ) {
            if (uiState.isCompressing) {
              LoadingIndicator(modifier = Modifier.size(24.dp))
              Spacer(Modifier.width(12.dp))
              Text("Compressing ${uiState.completedCount}/${uiState.sourceUris.size}...", fontWeight = FontWeight.SemiBold)
            } else {
              Icon(Icons.Rounded.Compress, contentDescription = null)
              Spacer(Modifier.width(8.dp))
              Text("Compress ${uiState.sourceUris.size} Photo(s)", fontWeight = FontWeight.Bold)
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
      // Selected photos preview strip
      if (uiState.sourceUris.isNotEmpty()) {
        item(key = "preview-strip") {
          LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items(uiState.sourceUris, key = { it }) { uri ->
              AsyncImage(
                model = uri,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier =
                  Modifier
                    .size(88.dp)
                    .clip(MaterialTheme.shapes.medium)
                    .graphicsLayer {
                      rotationZ = uiState.config.edit.rotationDegrees.toFloat()
                      scaleX = if (uiState.config.edit.flipHorizontal) -1f else 1f
                    },
              )
            }
          }
        }
      }

      // Compression Result Banner
      if (uiState.results.isNotEmpty() && !uiState.isCompressing) {
        item(key = "result-summary") {
          val first = uiState.results.first()
          CompressionResultBanner(
            savedPercent = uiState.totalSavedPercent,
            originalBytes = uiState.totalOriginalBytes,
            compressedBytes = uiState.totalCompressedBytes,
            destinationLabel = "Pictures/Pawcompress",
            onCompare = { onCompare(first.sourceUri, first.outputUri) },
          )
        }
      }

      // Mode Selector
      item(key = "mode-selector") {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text("Compression Mode", style = MaterialTheme.typography.titleMedium)
          val modes = PhotoCompressionMode.entries
          SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            modes.forEachIndexed { index, mode ->
              SegmentedButton(
                selected = uiState.config.mode == mode,
                onClick = { viewModel.setMode(mode) },
                shape = SegmentedButtonDefaults.itemShape(index = index, count = modes.size),
              ) {
                Text(
                  when (mode) {
                    PhotoCompressionMode.AUTO -> "Auto"
                    PhotoCompressionMode.TARGET_SIZE -> "File Size"
                    PhotoCompressionMode.RES_QUALITY -> "Custom"
                  },
                )
              }
            }
          }
        }
      }

      // Mode-specific controls with M3 Expressive transitions
      item(key = "mode-controls") {
        AnimatedContent(
          targetState = uiState.config.mode,
          transitionSpec = {
            fadeIn(motionScheme.defaultEffectsSpec()) togetherWith fadeOut(motionScheme.fastEffectsSpec())
          },
          label = "photo-mode-content",
        ) { mode ->
          when (mode) {
            PhotoCompressionMode.AUTO -> {
              Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                AutoPhotoPreset.entries.forEach { preset ->
                  val selected = uiState.config.autoPreset == preset
                  val interactionSource = remember { MutableInteractionSource() }
                  val isPressed by interactionSource.collectIsPressedAsState()
                  val scale by animateFloatAsState(
                    targetValue = if (isPressed) 0.97f else 1f,
                    animationSpec = motionScheme.fastSpatialSpec(),
                    label = "preset-scale",
                  )
                  val corner by animateDpAsState(
                    targetValue = if (selected) 24.dp else 14.dp,
                    animationSpec = motionScheme.defaultSpatialSpec(),
                    label = "preset-corner",
                  )
                  OutlinedCard(
                    onClick = { viewModel.setAutoPreset(preset) },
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
                      Modifier.fillMaxWidth().graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                      },
                  ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                      Text(preset.label, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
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

            PhotoCompressionMode.TARGET_SIZE -> {
              Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
              ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                  Text(
                    text = "Target Size: ${uiState.config.targetSizeKb} KB",
                    style = MaterialTheme.typography.titleMedium,
                  )
                  Text(
                    text = "Binary search solver (±5% tolerance) automatically tunes quality & scale.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                  Slider(
                    value = uiState.config.targetSizeKb.toFloat(),
                    onValueChange = { viewModel.setTargetSizeKb(it.toInt()) },
                    valueRange = 50f..2000f,
                  )
                  LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(listOf(100, 250, 500, 1024), key = { it }) { kb ->
                      FilterChip(
                        selected = uiState.config.targetSizeKb == kb,
                        onClick = { viewModel.setTargetSizeKb(kb) },
                        label = { Text(if (kb >= 1024) "1 MB" else "$kb KB") },
                      )
                    }
                  }
                }
              }
            }

            PhotoCompressionMode.RES_QUALITY -> {
              Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
              ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                  Text("Resolution Scale: ${uiState.config.scalePercent}%", style = MaterialTheme.typography.titleSmall)
                  Slider(
                    value = uiState.config.scalePercent.toFloat(),
                    onValueChange = { viewModel.setScalePercent(it.toInt()) },
                    valueRange = 20f..100f,
                  )
                  Text("Quality: ${uiState.config.quality}%", style = MaterialTheme.typography.titleSmall)
                  Slider(
                    value = uiState.config.quality.toFloat(),
                    onValueChange = { viewModel.setQuality(it.toInt()) },
                    valueRange = 10f..100f,
                  )
                }
              }
            }
          }
        }
      }

      // Format & Quick Edit
      item(key = "format-and-edit") {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
          Text("Output Format", style = MaterialTheme.typography.titleMedium)
          LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(PhotoOutputFormat.entries, key = { it.name }) { format ->
              FilterChip(
                selected = uiState.config.format == format,
                onClick = { viewModel.setFormat(format) },
                label = { Text(format.label) },
              )
            }
          }

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            FilledTonalButton(onClick = viewModel::rotateRight, modifier = Modifier.weight(1f)) {
              Icon(Icons.AutoMirrored.Rounded.RotateRight, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(Modifier.width(6.dp))
              Text("Rotate ${uiState.config.edit.rotationDegrees}°")
            }
            FilledTonalButton(onClick = viewModel::toggleFlipHorizontal, modifier = Modifier.weight(1f)) {
              Icon(Icons.Rounded.Flip, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(Modifier.width(6.dp))
              Text(if (uiState.config.edit.flipHorizontal) "Flipped" else "Flip H")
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
                Text("Preserve EXIF Metadata", style = MaterialTheme.typography.titleSmall)
                Text(
                  "Keep camera info, date & GPS (turn off for privacy)",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              Switch(
                checked = uiState.config.keepExif,
                onCheckedChange = viewModel::setKeepExif,
              )
            }
          }
        }
      }
    }
  }
}
