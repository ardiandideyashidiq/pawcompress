package com.rdndds.pawcompress.ui.picker

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import coil3.compose.AsyncImage
import com.rdndds.pawcompress.MediaFilter
import com.rdndds.pawcompress.data.model.MediaItem
import com.rdndds.pawcompress.data.model.formatBytes

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun MediaPickerScreen(
  filter: MediaFilter,
  onBack: () -> Unit,
  onConfirmSelection: (List<MediaItem>) -> Unit,
  modifier: Modifier = Modifier,
  viewModel: PickerViewModel = viewModel(),
) {
  val context = LocalContext.current
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val motionScheme = MaterialTheme.motionScheme

  val requiredPermissions = remember(filter) { requiredMediaPermissions(filter) }
  var hasPermission by remember {
    mutableStateOf(
      requiredPermissions.any {
        ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
      },
    )
  }

  val permissionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { grants ->
      hasPermission = grants.values.any { it }
      if (hasPermission) viewModel.load(filter)
    }

  LaunchedEffect(filter, hasPermission) {
    if (hasPermission) {
      viewModel.load(filter)
    } else {
      permissionLauncher.launch(requiredPermissions)
    }
  }

  val title =
    when (filter) {
      MediaFilter.PHOTOS -> "Select Photos"
      MediaFilter.VIDEOS -> "Select Videos"
      MediaFilter.ALL -> "Select Media"
    }

  Scaffold(
    modifier = modifier.fillMaxSize(),
    topBar = {
      TopAppBar(
        title = {
          Column {
            Text(text = title, style = MaterialTheme.typography.titleLarge)
            Text(
              text = if (uiState.sort == MediaSort.DATE_DESC) "Newest first" else "Largest first",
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
        actions = {
          IconButton(onClick = viewModel::toggleSort) {
            Icon(Icons.AutoMirrored.Rounded.Sort, contentDescription = "Toggle sort")
          }
        },
      )
    },
  ) { innerPadding ->
    Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
      when {
        !hasPermission -> {
          Column(
            modifier = Modifier.fillMaxSize().padding(32.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
          ) {
            Text(
              text = "Media permission required",
              style = MaterialTheme.typography.titleLarge,
            )
            Text(
              text = "Allow access to photos and videos so Pawcompress can list and compress them.",
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.padding(top = 8.dp, bottom = 20.dp),
            )
            Button(onClick = { permissionLauncher.launch(requiredPermissions) }) {
              Text("Grant Permission")
            }
          }
        }

        uiState.isLoading -> {
          Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            LoadingIndicator()
          }
        }

        uiState.allItems.isEmpty() -> {
          Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
              text = "No media found on device",
              style = MaterialTheme.typography.bodyLarge,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }

        else -> {
          Column(modifier = Modifier.fillMaxSize()) {
            if (uiState.buckets.isNotEmpty()) {
              LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                item(key = "all-folders") {
                  FilterChip(
                    selected = uiState.selectedBucket == null,
                    onClick = { viewModel.selectBucket(null) },
                    label = { Text("All (${uiState.allItems.size})") },
                  )
                }
                items(uiState.buckets, key = { it }) { bucket ->
                  FilterChip(
                    selected = uiState.selectedBucket == bucket,
                    onClick = { viewModel.selectBucket(bucket) },
                    label = { Text(bucket) },
                  )
                }
              }
            }

            LazyVerticalGrid(
              columns = GridCells.Adaptive(minSize = 112.dp),
              modifier = Modifier.fillMaxSize(),
              contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 104.dp),
              horizontalArrangement = Arrangement.spacedBy(6.dp),
              verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              items(
                items = uiState.visibleItems,
                key = { it.uri },
                contentType = { if (it.isVideo) "video" else "photo" },
              ) { item ->
                val isSelected = item.uri in uiState.selectedUris
                MediaGridTile(
                  item = item,
                  selected = isSelected,
                  onToggle = { viewModel.toggleSelection(item.uri) },
                )
              }
            }
          }
        }
      }

      // Floating Expressive Selection Bar
      AnimatedVisibility(
        visible = uiState.selectedUris.isNotEmpty(),
        enter =
          slideInVertically(animationSpec = motionScheme.defaultSpatialSpec()) { it } +
            fadeIn(animationSpec = motionScheme.defaultEffectsSpec()),
        exit =
          slideOutVertically(animationSpec = motionScheme.defaultSpatialSpec()) { it } +
            fadeOut(animationSpec = motionScheme.fastEffectsSpec()),
        modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(16.dp),
      ) {
        Surface(
          shape = MaterialTheme.shapes.extraLarge,
          color = MaterialTheme.colorScheme.primaryContainer,
          contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
          tonalElevation = 6.dp,
          shadowElevation = 6.dp,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              IconButton(onClick = viewModel::clearSelection) {
                Icon(Icons.Rounded.Close, contentDescription = "Clear selection")
              }
              Column {
                Text(
                  text = "${uiState.selectedUris.size} selected",
                  style = MaterialTheme.typography.titleMedium,
                  fontWeight = FontWeight.Bold,
                )
                Text(
                  text = formatBytes(uiState.totalSelectedBytes),
                  style = MaterialTheme.typography.labelMedium,
                )
              }
            }

            Button(
              onClick = { onConfirmSelection(uiState.selectedItems) },
              shape = MaterialTheme.shapes.large,
            ) {
              Text("Next")
              Spacer(Modifier.width(6.dp))
              Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null, modifier = Modifier.size(18.dp))
            }
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun MediaGridTile(
  item: MediaItem,
  selected: Boolean,
  onToggle: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val motionScheme = MaterialTheme.motionScheme
  val scale by animateFloatAsState(
    targetValue = if (selected) 0.90f else 1f,
    animationSpec = motionScheme.fastSpatialSpec(),
    label = "tile-scale",
  )
  val corner by animateDpAsState(
    targetValue = if (selected) 20.dp else 10.dp,
    animationSpec = motionScheme.defaultSpatialSpec(),
    label = "tile-corner",
  )

  val shape = RoundedCornerShape(corner)
  Box(
    modifier =
      modifier
        .aspectRatio(1f)
        .graphicsLayer {
          scaleX = scale
          scaleY = scale
        }
        .clip(shape)
        .then(
          if (selected) {
            Modifier.border(3.dp, MaterialTheme.colorScheme.primary, shape)
          } else {
            Modifier
          },
        )
        .clickable(onClick = onToggle),
  ) {
    AsyncImage(
      model = item.uri,
      contentDescription = item.displayName,
      contentScale = ContentScale.Crop,
      modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceContainerHigh),
    )

    // File size pill (bottom-start)
    Surface(
      color = Color.Black.copy(alpha = 0.62f),
      contentColor = Color.White,
      shape = RoundedCornerShape(8.dp),
      modifier = Modifier.align(Alignment.BottomStart).padding(6.dp),
    ) {
      Text(
        text = item.formattedSize,
        style = MaterialTheme.typography.labelSmall,
        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
      )
    }

    // Video duration pill (top-start)
    if (item.isVideo) {
      Surface(
        color = Color.Black.copy(alpha = 0.62f),
        contentColor = Color.White,
        shape = RoundedCornerShape(8.dp),
        modifier = Modifier.align(Alignment.TopStart).padding(6.dp),
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
        ) {
          Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(12.dp))
          Text(
            text = item.formattedDuration,
            style = MaterialTheme.typography.labelSmall,
          )
        }
      }
    }

    // Selection checkmark badge (top-end)
    if (selected) {
      Box(
        modifier =
          Modifier
            .align(Alignment.TopEnd)
            .padding(6.dp)
            .size(24.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.primary),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = Icons.Rounded.Check,
          contentDescription = "Selected",
          tint = MaterialTheme.colorScheme.onPrimary,
          modifier = Modifier.size(16.dp),
        )
      }
    }
  }
}

private fun requiredMediaPermissions(filter: MediaFilter): Array<String> =
  if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
    when (filter) {
      MediaFilter.PHOTOS -> arrayOf(Manifest.permission.READ_MEDIA_IMAGES)
      MediaFilter.VIDEOS -> arrayOf(Manifest.permission.READ_MEDIA_VIDEO)
      MediaFilter.ALL ->
        arrayOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO)
    }
  } else {
    arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
  }
