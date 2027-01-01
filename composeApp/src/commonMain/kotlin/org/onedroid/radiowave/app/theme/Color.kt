package org.onedroid.radiowave.app.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

val shimmer = Color(0xFFC3C3C3)

val shimmerColors = listOf(
    shimmer.copy(alpha = 0.3f),
    shimmer.copy(alpha = 0.5f),
    shimmer.copy(alpha = 1.0f),
    shimmer.copy(alpha = 0.5f),
    shimmer.copy(alpha = 0.3f),
)

val CustomDarkGray = Color(0xFF1f1f1e)
val CustomLightGreen = Color(0xFF10243A) // Bookingwep navy
val CustomOrange = Color(0xFFC5A059) // Bookingwep gold
val CustomGreen = Color(0xFFC5A059) // Bookingwep gold
val CustomCyan = Color(0xFF6ac9da)

// Bookingwep identity: navy #10243A + gold #C5A059.
// MaterialTheme components (chips, dialogs, buttons) use these schemes,
// so the whole app speaks one visual language instead of the old
// generated blue/purple template palette.
val LightColorScheme = lightColorScheme(
    primary = Color(0xFF10243A),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFD9E4F2),
    onPrimaryContainer = Color(0xFF10243A),
    secondary = Color(0xFF8A6D2F),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFF3E5C3),
    onSecondaryContainer = Color(0xFF4A3A12),
    tertiary = Color(0xFF2E5A73),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFD6EDF2),
    onTertiaryContainer = Color(0xFF0E2E3A),
    error = Color(0xFFBA1A1A),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF93000A),
    background = Color(0xFFF7F5EF),
    onBackground = Color(0xFF1A1F28),
    surface = Color(0xFFFBF9F4),
    onSurface = Color(0xFF1A1F28),
    surfaceVariant = Color(0xFFE6E0D2),
    onSurfaceVariant = Color(0xFF4B463A),
    outline = Color(0xFF7A7466),
    outlineVariant = Color(0xFFCFC8B8),
    scrim = Color(0xFF000000),
    inverseSurface = Color(0xFF232B36),
    inverseOnSurface = Color(0xFFF2EEE3),
    inversePrimary = Color(0xFFE3C888),
    surfaceDim = Color(0xFFE9E4D8),
    surfaceBright = Color(0xFFFBF9F4),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF4F0E6),
    surfaceContainer = Color(0xFFEFE9DB),
    surfaceContainerHigh = Color(0xFFE9E2D2),
    surfaceContainerHighest = Color(0xFFE2D9C6),
)

val DarkColorScheme = darkColorScheme(
    primary = Color(0xFFC5A059),
    onPrimary = Color(0xFF241A05),
    primaryContainer = Color(0xFF3D2F10),
    onPrimaryContainer = Color(0xFFF3E5C3),
    secondary = Color(0xFFA9C0D8),
    onSecondary = Color(0xFF10243A),
    secondaryContainer = Color(0xFF1E3A56),
    onSecondaryContainer = Color(0xFFD9E4F2),
    tertiary = Color(0xFF6AC9DA),
    onTertiary = Color(0xFF06303A),
    tertiaryContainer = Color(0xFF17424D),
    onTertiaryContainer = Color(0xFFD6EDF2),
    error = Color(0xFFF2B8B5),
    onError = Color(0xFF601410),
    errorContainer = Color(0xFF8C1D18),
    onErrorContainer = Color(0xFFF9DEDC),
    background = Color(0xFF0C1622),
    onBackground = Color(0xFFE8E2D4),
    surface = Color(0xFF12283F),
    onSurface = Color(0xFFEDE7D8),
    surfaceVariant = Color(0xFF24344A),
    onSurfaceVariant = Color(0xFFC9CFD8),
    outline = Color(0xFF8A94A3),
    outlineVariant = Color(0xFF3D4A5C),
    scrim = Color(0xFF000000),
    inverseSurface = Color(0xFFE8E2D4),
    inverseOnSurface = Color(0xFF1A2433),
    inversePrimary = Color(0xFF10243A),
    surfaceDim = Color(0xFF0C1622),
    surfaceBright = Color(0xFF2A3F59),
    surfaceContainerLowest = Color(0xFF08111C),
    surfaceContainerLow = Color(0xFF0F1E30),
    surfaceContainer = Color(0xFF142A42),
    surfaceContainerHigh = Color(0xFF1B344F),
    surfaceContainerHighest = Color(0xFF223E5C),
)
