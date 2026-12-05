package com.rdndds.pawcompress

import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.unit.IntOffset
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.ui.NavDisplay
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.rdndds.pawcompress.engine.batch.CompressionWorker
import com.rdndds.pawcompress.engine.batch.OperationMode
import com.rdndds.pawcompress.ui.compare.CompareScreen
import com.rdndds.pawcompress.ui.home.HomeScreen
import com.rdndds.pawcompress.ui.photo.PhotoConfigScreen
import com.rdndds.pawcompress.ui.picker.MediaPickerScreen
import com.rdndds.pawcompress.ui.queue.BatchQueueScreen
import com.rdndds.pawcompress.ui.settings.SettingsScreen
import com.rdndds.pawcompress.ui.video.VideoConfigScreen

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun MainNavigation() {
  val backStack = rememberNavBackStack(HomeRoute)
  val motionScheme = MaterialTheme.motionScheme
  val context = LocalContext.current

  val pageSlideSpec =
    spring<IntOffset>(
      dampingRatio = Spring.DampingRatioNoBouncy,
      stiffness = Spring.StiffnessMediumLow,
    )
  val pageScaleSpec =
    spring<Float>(
      dampingRatio = Spring.DampingRatioNoBouncy,
      stiffness = Spring.StiffnessMediumLow,
    )

  NavDisplay(
    backStack = backStack,
    onBack = { backStack.removeLastOrNull() },
    transitionSpec = {
      // Forward: new screen slides in smoothly on top; previous screen subtly recedes
      (slideInHorizontally(animationSpec = pageSlideSpec) { it / 5 } +
        fadeIn(animationSpec = motionScheme.defaultEffectsSpec())) togetherWith
        (scaleOut(animationSpec = pageScaleSpec, targetScale = 0.96f) +
          fadeOut(animationSpec = motionScheme.fastEffectsSpec()))
    },
    popTransitionSpec = {
      // Pop: keep exiting screen ON TOP (targetContentZIndex = -1f) as it slides & fades out
      ContentTransform(
        targetContentEnter =
          scaleIn(animationSpec = pageScaleSpec, initialScale = 0.96f) +
            fadeIn(animationSpec = motionScheme.defaultEffectsSpec()),
        initialContentExit =
          slideOutHorizontally(animationSpec = pageSlideSpec) { it / 4 } +
            fadeOut(animationSpec = motionScheme.fastEffectsSpec()),
        targetContentZIndex = -1f,
      )
    },
    predictivePopTransitionSpec = {
      ContentTransform(
        targetContentEnter =
          scaleIn(animationSpec = pageScaleSpec, initialScale = 0.95f) +
            fadeIn(animationSpec = motionScheme.defaultEffectsSpec()),
        initialContentExit =
          scaleOut(animationSpec = pageScaleSpec, targetScale = 0.92f) +
            fadeOut(animationSpec = motionScheme.fastEffectsSpec()),
        targetContentZIndex = -1f,
      )
    },
    entryProvider =
      entryProvider {
        entry<HomeRoute> {
          HomeScreen(
            onNavigate = { route -> backStack.add(route) },
          )
        }
        entry<PickerRoute> { route ->
          MediaPickerScreen(
            filter = route.filter,
            onBack = { backStack.removeLastOrNull() },
            onConfirmSelection = { selected ->
              val photoUris = selected.filter { !it.isVideo }.map { it.uri }
              val videoUris = selected.filter { it.isVideo }.map { it.uri }
              when {
                videoUris.isNotEmpty() && photoUris.isEmpty() -> backStack.add(VideoConfigRoute(videoUris))
                photoUris.isNotEmpty() && videoUris.isEmpty() -> backStack.add(PhotoConfigRoute(photoUris))
                else -> {
                  val request =
                    OneTimeWorkRequestBuilder<CompressionWorker>()
                      .addTag(CompressionWorker.TAG_BATCH)
                      .setInputData(
                        workDataOf(
                          CompressionWorker.KEY_PHOTO_URIS to photoUris.toTypedArray(),
                          CompressionWorker.KEY_VIDEO_URIS to videoUris.toTypedArray(),
                          CompressionWorker.KEY_OPERATION_MODE to OperationMode.PARALLEL.name,
                        ),
                      )
                      .build()
                  WorkManager.getInstance(context).enqueue(request)
                  backStack.add(BatchQueueRoute)
                }
              }
            },
          )
        }
        entry<PhotoConfigRoute> { route ->
          PhotoConfigScreen(
            uris = route.uris,
            onBack = { backStack.removeLastOrNull() },
            onCompare = { originalUri, compressedUri ->
              backStack.add(CompareRoute(originalUri, compressedUri, isVideo = false))
            },
          )
        }
        entry<VideoConfigRoute> { route ->
          VideoConfigScreen(
            uris = route.uris,
            onBack = { backStack.removeLastOrNull() },
            onCompare = { originalUri, compressedUri ->
              backStack.add(CompareRoute(originalUri, compressedUri, isVideo = true))
            },
          )
        }
        entry<BatchQueueRoute> {
          BatchQueueScreen(
            onBack = { backStack.removeLastOrNull() },
          )
        }
        entry<CompareRoute> { route ->
          CompareScreen(
            originalUri = route.originalUri,
            compressedUri = route.compressedUri,
            isVideo = route.isVideo,
            onBack = { backStack.removeLastOrNull() },
          )
        }
        entry<SettingsRoute> {
          SettingsScreen(
            onBack = { backStack.removeLastOrNull() },
          )
        }
      },
  )
}
