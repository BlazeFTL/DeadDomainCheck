package com.example.ui.theme

import androidx.compose.ui.platform.LocalContext
import androidx.compose.material3.dynamicLightColorScheme
import android.os.Build
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp

/** Light MD3 Expressive-style scheme, every role tinted from the chosen accent. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun MyApplicationTheme(seed: Color, onSeed: Color, tinted: Boolean, dynamic: Boolean, content: @Composable () -> Unit) {
  fun tint(f: Float) = lerp(Color.White, seed, f)
  val ink = lerp(Color(0xFF1B1B21), seed, 0.08f)
  val dark = lerp(onSeed, Color.Black, 0.2f)
  val scheme = lightColorScheme(
    primary = seed, onPrimary = Color.White,
    primaryContainer = tint(0.18f), onPrimaryContainer = dark,
    secondary = onSeed, secondaryContainer = tint(0.18f), onSecondaryContainer = dark,
    background = tint(0.04f), onBackground = ink,
    surface = tint(0.04f), onSurface = ink,
    surfaceVariant = tint(0.09f), onSurfaceVariant = lerp(Color(0xFF55555F), seed, 0.12f),
    surfaceContainerLowest = Color.White, surfaceContainerLow = tint(0.05f),
    surfaceContainer = tint(0.07f), surfaceContainerHigh = tint(0.06f),
    surfaceContainerHighest = tint(0.12f),
    outline = tint(0.45f), outlineVariant = tint(0.20f),
  )
  val shapes = Shapes(
    extraSmall = RoundedCornerShape(12.dp), small = RoundedCornerShape(16.dp),
    medium = RoundedCornerShape(20.dp), large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(36.dp),
  )
  val base = if (dynamic && Build.VERSION.SDK_INT >= 31) dynamicLightColorScheme(LocalContext.current) else scheme
  val final = if (tinted) base else base.copy(
    background = Color(0xFFF3F3F5), surface = Color(0xFFF3F3F5), surfaceVariant = Color(0xFFEDEDF0),
    surfaceContainer = Color(0xFFF3F3F5), surfaceContainerLow = Color(0xFFF7F7F9),
    surfaceContainerHigh = Color(0xFFF7F7F9), surfaceContainerHighest = Color(0xFFECECEF),
    surfaceContainerLowest = Color.White, outlineVariant = Color(0xFFDDDDE2),
  )
  MaterialExpressiveTheme(colorScheme = final, motionScheme = MotionScheme.expressive(), shapes = shapes, typography = Typography, content = content)
}
