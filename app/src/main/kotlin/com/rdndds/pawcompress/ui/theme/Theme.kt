package com.rdndds.pawcompress.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

private val LightColorScheme = lightColorScheme(
  primary = PawPrimaryLight,
  onPrimary = PawOnPrimaryLight,
  primaryContainer = PawPrimaryContainerLight,
  onPrimaryContainer = PawOnPrimaryContainerLight,
  secondary = PawSecondaryLight,
  onSecondary = PawOnSecondaryLight,
  secondaryContainer = PawSecondaryContainerLight,
  onSecondaryContainer = PawOnSecondaryContainerLight,
  tertiary = PawTertiaryLight,
  onTertiary = PawOnTertiaryLight,
  tertiaryContainer = PawTertiaryContainerLight,
  onTertiaryContainer = PawOnTertiaryContainerLight,
  surface = PawSurfaceLight,
  surfaceContainer = PawSurfaceContainerLight,
  surfaceContainerHigh = PawSurfaceContainerHighLight,
  onSurface = PawOnSurfaceLight,
  onSurfaceVariant = PawOnSurfaceVariantLight,
)

private val DarkColorScheme = darkColorScheme(
  primary = PawPrimaryDark,
  onPrimary = PawOnPrimaryDark,
  primaryContainer = PawPrimaryContainerDark,
  onPrimaryContainer = PawOnPrimaryContainerDark,
  secondary = PawSecondaryDark,
  onSecondary = PawOnSecondaryDark,
  secondaryContainer = PawSecondaryContainerDark,
  onSecondaryContainer = PawOnSecondaryContainerDark,
  tertiary = PawTertiaryDark,
  onTertiary = PawOnTertiaryDark,
  tertiaryContainer = PawTertiaryContainerDark,
  onTertiaryContainer = PawOnTertiaryContainerDark,
  surface = PawSurfaceDark,
  surfaceContainer = PawSurfaceContainerDark,
  surfaceContainerHigh = PawSurfaceContainerHighDark,
  onSurface = PawOnSurfaceDark,
  onSurfaceVariant = PawOnSurfaceVariantDark,
)

val PawShapes = Shapes(
  extraSmall = RoundedCornerShape(8.dp),
  small = RoundedCornerShape(12.dp),
  medium = RoundedCornerShape(18.dp),
  large = RoundedCornerShape(24.dp),
  extraLarge = RoundedCornerShape(32.dp),
)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PawcompressTheme(
  darkTheme: Boolean = isSystemInDarkTheme(),
  dynamicColor: Boolean = true,
  content: @Composable () -> Unit,
) {
  val colorScheme = when {
    dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
      val context = LocalContext.current
      if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    }
    darkTheme -> DarkColorScheme
    else -> LightColorScheme
  }

  MaterialExpressiveTheme(
    colorScheme = colorScheme,
    motionScheme = MotionScheme.expressive(),
    typography = PawTypography,
    shapes = PawShapes,
    content = content,
  )
}
