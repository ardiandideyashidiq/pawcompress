package com.rdndds.pawcompress.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Compare
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.rdndds.pawcompress.data.model.formatBytes

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun CompressionResultBanner(
  savedPercent: Int,
  originalBytes: Long,
  compressedBytes: Long,
  destinationLabel: String,
  onCompare: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val motionScheme = MaterialTheme.motionScheme
  var animateBars by remember(originalBytes, compressedBytes) { mutableStateOf(false) }
  LaunchedEffect(originalBytes, compressedBytes) { animateBars = true }

  val targetAfterFraction =
    if (originalBytes > 0L) (compressedBytes.toFloat() / originalBytes.toFloat()).coerceIn(0.06f, 1f)
    else 1f

  val beforeFraction by animateFloatAsState(
    targetValue = if (animateBars) 1f else 0.1f,
    animationSpec = motionScheme.defaultSpatialSpec(),
    label = "before-bar-fraction",
  )
  val afterFraction by animateFloatAsState(
    targetValue = if (animateBars) targetAfterFraction else 0.06f,
    animationSpec = motionScheme.slowSpatialSpec(),
    label = "after-bar-fraction",
  )

  Card(
    shape = MaterialTheme.shapes.extraLarge,
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
    modifier = modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier.padding(20.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Box(
            modifier =
              Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.secondary.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center,
          ) {
            Icon(
              imageVector = Icons.Rounded.CheckCircle,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.secondary,
              modifier = Modifier.size(24.dp),
            )
          }
          Spacer(Modifier.width(12.dp))
          Column {
            Text(
              text = "Compression Complete",
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.Bold,
              color = MaterialTheme.colorScheme.onSecondaryContainer,
            )
            Text(
              text = "Saved to $destinationLabel",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.78f),
            )
          }
        }

        Surface(
          shape = CircleShape,
          color = MaterialTheme.colorScheme.secondary,
          contentColor = MaterialTheme.colorScheme.onSecondary,
        ) {
          Text(
            text = "-$savedPercent%",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.ExtraBold,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
          )
        }
      }

      // Before vs After visual comparison bars
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ComparisonBarRow(
          label = "Before",
          sizeText = formatBytes(originalBytes),
          fraction = beforeFraction,
          barColor = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.28f),
        )
        ComparisonBarRow(
          label = "After",
          sizeText = formatBytes(compressedBytes),
          fraction = afterFraction,
          barColor = MaterialTheme.colorScheme.primary,
        )
      }

      Button(
        onClick = onCompare,
        shape = CircleShape,
        colors =
          ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
          ),
        modifier = Modifier.fillMaxWidth().height(48.dp),
      ) {
        Icon(Icons.Rounded.Compare, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text("Compare Before / After", fontWeight = FontWeight.SemiBold)
      }
    }
  }
}

@Composable
private fun ComparisonBarRow(
  label: String,
  sizeText: String,
  fraction: Float,
  barColor: androidx.compose.ui.graphics.Color,
) {
  Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        text = label,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f),
      )
      Text(
        text = sizeText,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSecondaryContainer,
      )
    }
    Box(
      modifier =
        Modifier
          .fillMaxWidth()
          .height(10.dp)
          .clip(CircleShape)
          .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.45f)),
    ) {
      Box(
        modifier =
          Modifier
            .fillMaxWidth(fraction.coerceIn(0.04f, 1f))
            .height(10.dp)
            .clip(CircleShape)
            .background(barColor),
      )
    }
  }
}
