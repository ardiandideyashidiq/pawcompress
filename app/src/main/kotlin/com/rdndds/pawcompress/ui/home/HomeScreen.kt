package com.rdndds.pawcompress.ui.home

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Compare
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Queue
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.NavKey
import androidx.work.WorkInfo
import androidx.work.WorkManager
import coil3.compose.AsyncImage
import com.rdndds.pawcompress.CompareRoute
import com.rdndds.pawcompress.MediaFilter
import com.rdndds.pawcompress.PickerRoute
import com.rdndds.pawcompress.SettingsRoute
import com.rdndds.pawcompress.data.model.formatBytes
import com.rdndds.pawcompress.data.repository.CompressionHistoryEntry
import com.rdndds.pawcompress.data.repository.SavingsRepository
import com.rdndds.pawcompress.data.repository.SavingsStats
import com.rdndds.pawcompress.engine.batch.CompressionWorker
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun HomeScreen(
  onNavigate: (NavKey) -> Unit,
  modifier: Modifier = Modifier,
) {
  val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
  var selectedTab by rememberSaveable { mutableIntStateOf(0) } // 0 = Tools, 1 = Queue, 2 = History
  var showClearHistoryDialog by remember { mutableStateOf(false) }
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val motionScheme = MaterialTheme.motionScheme
  val savingsStats by remember(context) { SavingsRepository.statsFlow(context) }
    .collectAsStateWithLifecycle(initialValue = SavingsStats())

  if (showClearHistoryDialog) {
    AlertDialog(
      onDismissRequest = { showClearHistoryDialog = false },
      title = { Text("Clear History?") },
      text = { Text("This removes your compression history list. Your saved files will not be deleted.") },
      confirmButton = {
        TextButton(
          onClick = {
            showClearHistoryDialog = false
            scope.launch { SavingsRepository.clearHistory(context) }
          },
        ) {
          Text("Clear")
        }
      },
      dismissButton = {
        TextButton(onClick = { showClearHistoryDialog = false }) {
          Text("Cancel")
        }
      },
    )
  }

  Scaffold(
    modifier = modifier.fillMaxSize().nestedScroll(scrollBehavior.nestedScrollConnection),
    topBar = {
      LargeTopAppBar(
        title = {
          Text(
            text =
              when (selectedTab) {
                0 -> "Pawcompress"
                1 -> "Queue"
                else -> "History"
              },
            style = MaterialTheme.typography.headlineLarge,
          )
        },
        actions = {
          IconButton(onClick = { onNavigate(SettingsRoute) }) {
            Icon(Icons.Rounded.Settings, contentDescription = "Settings")
          }
        },
        scrollBehavior = scrollBehavior,
      )
    },
    bottomBar = {
      NavigationBar {
        NavigationBarItem(
          selected = selectedTab == 0,
          onClick = { selectedTab = 0 },
          icon = { Icon(Icons.Rounded.Home, contentDescription = null) },
          label = { Text("Tools") },
        )
        NavigationBarItem(
          selected = selectedTab == 1,
          onClick = { selectedTab = 1 },
          icon = { Icon(Icons.Rounded.Queue, contentDescription = null) },
          label = { Text("Queue") },
        )
        NavigationBarItem(
          selected = selectedTab == 2,
          onClick = { selectedTab = 2 },
          icon = { Icon(Icons.Rounded.History, contentDescription = null) },
          label = { Text("History") },
        )
      }
    },
  ) { innerPadding ->
    AnimatedContent(
      targetState = selectedTab,
      transitionSpec = {
        fadeIn(motionScheme.defaultEffectsSpec()) togetherWith fadeOut(motionScheme.fastEffectsSpec())
      },
      label = "home-tab",
      modifier = Modifier.fillMaxSize(),
    ) { tab ->
      when (tab) {
        0 ->
          ToolsTabContent(
            stats = savingsStats,
            innerPadding = innerPadding,
            onNavigate = onNavigate,
          )
        1 ->
          QueueTabContent(
            innerPadding = innerPadding,
            onStartBatch = { onNavigate(PickerRoute(MediaFilter.ALL)) },
          )
        else ->
          HistoryTabContent(
            history = savingsStats.history,
            innerPadding = innerPadding,
            onOpenCompare = { entry ->
              onNavigate(CompareRoute(entry.sourceUri, entry.outputUri, entry.isVideo))
            },
            onRequestClearHistory = { showClearHistoryDialog = true },
            onStartCompressing = { selectedTab = 0 },
          )
      }
    }
  }
}

@Composable
private fun ToolsTabContent(
  stats: SavingsStats,
  innerPadding: PaddingValues,
  onNavigate: (NavKey) -> Unit,
) {
  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding =
      PaddingValues(
        start = 20.dp,
        end = 20.dp,
        top = innerPadding.calculateTopPadding() + 8.dp,
        bottom = innerPadding.calculateBottomPadding() + 24.dp,
      ),
    verticalArrangement = Arrangement.spacedBy(16.dp),
  ) {
    item(key = "hero") {
      SavingsHeroCard(stats = stats)
    }

    item(key = "section-tools") {
      Text(
        text = "Tools",
        style = MaterialTheme.typography.titleLarge,
        modifier = Modifier.padding(top = 4.dp),
      )
    }

    item(key = "row-primary") {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        ExpressiveFeatureCard(
          title = "Photo",
          subtitle = "Auto, Target KB, Lossless & HEIC",
          icon = Icons.Rounded.PhotoLibrary,
          containerColor = MaterialTheme.colorScheme.primaryContainer,
          contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
          onClick = { onNavigate(PickerRoute(MediaFilter.PHOTOS)) },
          modifier = Modifier.weight(1f),
        )
        ExpressiveFeatureCard(
          title = "Video",
          subtitle = "Fast 1080p, HEVC & Social presets",
          icon = Icons.Rounded.VideoLibrary,
          containerColor = MaterialTheme.colorScheme.secondaryContainer,
          contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
          onClick = { onNavigate(PickerRoute(MediaFilter.VIDEOS)) },
          modifier = Modifier.weight(1f),
        )
      }
    }

    item(key = "row-secondary") {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        ExpressiveFeatureCard(
          title = "Batch Mix",
          subtitle = "Compress photos & videos together",
          icon = Icons.Rounded.Layers,
          containerColor = MaterialTheme.colorScheme.tertiaryContainer,
          contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
          onClick = { onNavigate(PickerRoute(MediaFilter.ALL)) },
          modifier = Modifier.weight(1f),
        )
        ExpressiveFeatureCard(
          title = "Trim & Edit",
          subtitle = "Pick a video to trim or mute audio",
          icon = Icons.Rounded.ContentCut,
          containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
          contentColor = MaterialTheme.colorScheme.onSurface,
          onClick = { onNavigate(PickerRoute(MediaFilter.VIDEOS)) },
          modifier = Modifier.weight(1f),
        )
      }
    }
  }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun QueueTabContent(
  innerPadding: PaddingValues,
  onStartBatch: () -> Unit,
) {
  val context = LocalContext.current
  val workManager = remember(context) { WorkManager.getInstance(context) }
  val workInfos by workManager
    .getWorkInfosByTagFlow(CompressionWorker.TAG_BATCH)
    .collectAsStateWithLifecycle(initialValue = emptyList())

  if (workInfos.isEmpty()) {
    Column(
      modifier = Modifier.fillMaxSize().padding(innerPadding).padding(32.dp),
      verticalArrangement = Arrangement.Center,
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Icon(
        imageVector = Icons.Rounded.Queue,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.size(48.dp),
      )
      Spacer(Modifier.height(12.dp))
      Text("No active batch jobs", style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
      Text(
        text = "Select multiple photos or videos to compress them in the background.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = Modifier.padding(top = 6.dp, bottom = 20.dp),
      )
      FilledTonalButton(onClick = onStartBatch, shape = MaterialTheme.shapes.large) {
        Text("Start Batch Mix")
      }
    }
  } else {
    LazyColumn(
      modifier = Modifier.fillMaxSize(),
      contentPadding =
        PaddingValues(
          start = 20.dp,
          end = 20.dp,
          top = innerPadding.calculateTopPadding() + 8.dp,
          bottom = innerPadding.calculateBottomPadding() + 24.dp,
        ),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      item(key = "queue-header") {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text("${workInfos.size} job(s)", style = MaterialTheme.typography.titleMedium)
          TextButton(onClick = { workManager.pruneWork() }) {
            Icon(Icons.Rounded.DeleteSweep, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("Clear Finished")
          }
        }
      }

      items(workInfos, key = { it.id }) { info ->
        val data = if (info.state == WorkInfo.State.SUCCEEDED) info.outputData else info.progress
        val completed = data.getInt(CompressionWorker.KEY_COMPLETED, 0)
        val total = data.getInt(CompressionWorker.KEY_TOTAL, 0)
        val isRunning = info.state == WorkInfo.State.RUNNING || info.state == WorkInfo.State.ENQUEUED
        val statusLabel =
          when (info.state) {
            WorkInfo.State.ENQUEUED -> "Queued"
            WorkInfo.State.RUNNING -> "Compressing..."
            WorkInfo.State.SUCCEEDED -> "Completed"
            WorkInfo.State.FAILED -> "Failed"
            WorkInfo.State.CANCELLED -> "Cancelled"
            WorkInfo.State.BLOCKED -> "Waiting"
          }

        Card(
          shape = MaterialTheme.shapes.extraLarge,
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Row(verticalAlignment = Alignment.CenterVertically) {
                when (info.state) {
                  WorkInfo.State.SUCCEEDED ->
                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                  WorkInfo.State.FAILED, WorkInfo.State.CANCELLED ->
                    Icon(Icons.Rounded.Error, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                  else -> LoadingIndicator(modifier = Modifier.size(24.dp))
                }
                Spacer(Modifier.width(10.dp))
                Text(text = statusLabel, style = MaterialTheme.typography.titleMedium)
              }

              if (isRunning) {
                IconButton(onClick = { workManager.cancelWorkById(info.id) }) {
                  Icon(Icons.Rounded.Cancel, contentDescription = "Cancel")
                }
              }
            }

            if (total > 0) {
              LinearProgressIndicator(
                progress = { (completed.toFloat() / total.toFloat()).coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth(),
              )
              Text(
                text = "$completed of $total items processed",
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

@Composable
private fun HistoryTabContent(
  history: List<CompressionHistoryEntry>,
  innerPadding: PaddingValues,
  onOpenCompare: (CompressionHistoryEntry) -> Unit,
  onRequestClearHistory: () -> Unit,
  onStartCompressing: () -> Unit,
) {
  if (history.isEmpty()) {
    Column(
      modifier = Modifier.fillMaxSize().padding(innerPadding).padding(32.dp),
      verticalArrangement = Arrangement.Center,
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Icon(
        imageVector = Icons.Rounded.History,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.size(48.dp),
      )
      Spacer(Modifier.height(12.dp))
      Text("No compression history yet", style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
      Text(
        text = "Compressed photos and videos will appear here so you can compare them anytime.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = Modifier.padding(top = 6.dp, bottom = 20.dp),
      )
      FilledTonalButton(onClick = onStartCompressing, shape = MaterialTheme.shapes.large) {
        Text("Go to Tools")
      }
    }
  } else {
    val dateFormatter = remember { SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()) }
    LazyColumn(
      modifier = Modifier.fillMaxSize(),
      contentPadding =
        PaddingValues(
          start = 20.dp,
          end = 20.dp,
          top = innerPadding.calculateTopPadding() + 8.dp,
          bottom = innerPadding.calculateBottomPadding() + 24.dp,
        ),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      item(key = "history-header") {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          val label = if (history.size == 1) "1 item" else "${history.size} items"
          Text(label, style = MaterialTheme.typography.titleMedium)
          TextButton(onClick = onRequestClearHistory) {
            Icon(Icons.Rounded.DeleteSweep, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("Clear")
          }
        }
      }

      items(history, key = { it.id }) { entry ->
        val formattedTime = remember(entry.timestampMs) {
          dateFormatter.format(Date(entry.timestampMs))
        }
        HistoryItemCard(
          entry = entry,
          formattedTime = formattedTime,
          onClick = { onOpenCompare(entry) },
        )
      }
    }
  }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun HistoryItemCard(
  entry: CompressionHistoryEntry,
  formattedTime: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val interactionSource = remember { MutableInteractionSource() }
  val isPressed by interactionSource.collectIsPressedAsState()
  val motionScheme = MaterialTheme.motionScheme

  val scale by animateFloatAsState(
    targetValue = if (isPressed) 0.97f else 1f,
    animationSpec = motionScheme.fastSpatialSpec(),
    label = "history-card-scale",
  )

  Surface(
    onClick = onClick,
    interactionSource = interactionSource,
    shape = MaterialTheme.shapes.extraLarge,
    color = MaterialTheme.colorScheme.surfaceContainer,
    modifier =
      modifier.fillMaxWidth().graphicsLayer {
        scaleX = scale
        scaleY = scale
      },
  ) {
    Row(
      modifier = Modifier.padding(14.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      AsyncImage(
        model = entry.outputUri,
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = Modifier.size(64.dp).clip(MaterialTheme.shapes.medium),
      )
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Text(
            text = if (entry.isVideo) "Video" else "Photo",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
          )
          Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
          ) {
            Text(
              text = "-${entry.savedPercent}%",
              style = MaterialTheme.typography.labelSmall,
              fontWeight = FontWeight.ExtraBold,
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            )
          }
        }
        Text(
          text = "${formatBytes(entry.originalBytes)} → ${formatBytes(entry.compressedBytes)}",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
          text = formattedTime,
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f),
        )
      }
      Box(
        modifier =
          Modifier
            .size(38.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = Icons.Rounded.Compare,
          contentDescription = "Compare",
          tint = MaterialTheme.colorScheme.primary,
          modifier = Modifier.size(20.dp),
        )
      }
    }
  }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SavingsHeroCard(
  stats: SavingsStats,
  modifier: Modifier = Modifier,
) {
  val motionScheme = MaterialTheme.motionScheme
  val animatedBytes by animateFloatAsState(
    targetValue = stats.totalSavedBytes.toFloat(),
    animationSpec = motionScheme.slowSpatialSpec(),
    label = "hero-saved-bytes",
  )
  val heroScale by animateFloatAsState(
    targetValue = if (stats.totalSavedBytes > 0L) 1f else 0.98f,
    animationSpec = motionScheme.defaultSpatialSpec(),
    label = "hero-scale",
  )

  Surface(
    modifier =
      modifier.fillMaxWidth().graphicsLayer {
        scaleX = heroScale
        scaleY = heroScale
      },
    shape = MaterialTheme.shapes.extraLarge,
    tonalElevation = 2.dp,
    color = MaterialTheme.colorScheme.surfaceContainerHigh,
  ) {
    Column(
      modifier = Modifier.padding(24.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = "Storage Saved",
          style = MaterialTheme.typography.labelLarge,
          fontWeight = FontWeight.SemiBold,
          color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
        )
        Surface(
          shape = CircleShape,
          color = MaterialTheme.colorScheme.primary,
          contentColor = MaterialTheme.colorScheme.onPrimary,
        ) {
          val badgeLabel =
            when (stats.totalFilesCompressed) {
              0 -> "Ready"
              1 -> "1 file"
              else -> "${stats.totalFilesCompressed} files"
            }
          Text(
            text = badgeLabel,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
          )
        }
      }

      Text(
        text = formatBytes(animatedBytes.toLong().coerceAtLeast(0L)),
        style = MaterialTheme.typography.displayMedium,
        fontWeight = FontWeight.ExtraBold,
        color = MaterialTheme.colorScheme.primary,
      )

      Text(
        text =
          when (stats.totalFilesCompressed) {
            0 -> "Pick photos or videos to start saving storage space."
            1 -> "1 file compressed with Pawcompress."
            else -> "${stats.totalFilesCompressed} files compressed with Pawcompress."
          },
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ExpressiveFeatureCard(
  title: String,
  subtitle: String,
  icon: ImageVector,
  containerColor: Color,
  contentColor: Color,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val interactionSource = remember { MutableInteractionSource() }
  val isPressed by interactionSource.collectIsPressedAsState()
  val motionScheme = MaterialTheme.motionScheme

  val scale by animateFloatAsState(
    targetValue = if (isPressed) 0.95f else 1f,
    animationSpec = motionScheme.fastSpatialSpec(),
    label = "feature-card-scale",
  )
  val cornerRadius by animateDpAsState(
    targetValue = if (isPressed) 16.dp else 28.dp,
    animationSpec = motionScheme.defaultSpatialSpec(),
    label = "feature-card-corner",
  )
  val iconScale by animateFloatAsState(
    targetValue = if (isPressed) 1.14f else 1f,
    animationSpec = motionScheme.fastSpatialSpec(),
    label = "feature-card-icon-scale",
  )
  val iconRotation by animateFloatAsState(
    targetValue = if (isPressed) -7f else 0f,
    animationSpec = motionScheme.fastSpatialSpec(),
    label = "feature-card-icon-rot",
  )
  val animatedContainerColor by animateColorAsState(
    targetValue = containerColor,
    animationSpec = motionScheme.defaultEffectsSpec(),
    label = "feature-card-color",
  )

  Surface(
    onClick = onClick,
    interactionSource = interactionSource,
    shape = RoundedCornerShape(cornerRadius),
    color = animatedContainerColor,
    contentColor = contentColor,
    modifier =
      modifier.height(172.dp).graphicsLayer {
        scaleX = scale
        scaleY = scale
      },
  ) {
    Column(
      modifier = Modifier.fillMaxSize().padding(18.dp),
      verticalArrangement = Arrangement.SpaceBetween,
    ) {
      Box(
        modifier =
          Modifier
            .size(50.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(contentColor.copy(alpha = 0.14f))
            .graphicsLayer {
              scaleX = iconScale
              scaleY = iconScale
              rotationZ = iconRotation
            },
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = icon,
          contentDescription = null,
          modifier = Modifier.size(26.dp),
        )
      }
      Column {
        Text(
          text = title,
          style = MaterialTheme.typography.titleLarge,
          fontWeight = FontWeight.ExtraBold,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
          text = subtitle,
          style = MaterialTheme.typography.bodySmall,
          color = contentColor.copy(alpha = 0.82f),
        )
      }
    }
  }
}
