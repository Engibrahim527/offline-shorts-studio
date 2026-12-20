package com.offlineshorts.studio.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import com.offlineshorts.studio.engine.VideoKind

val LocalStrings = staticCompositionLocalOf { Strings.of("en") }

private val Scheme = darkColorScheme(
    primary = Color(0xFFFF4D8D),
    onPrimary = Color.White,
    secondary = Color(0xFFFFD43B),
    onSecondary = Color(0xFF1B1B1F),
    tertiary = Color(0xFF4DABF7),
    background = Color(0xFF0E0F18),
    onBackground = Color(0xFFEDEDF4),
    surface = Color(0xFF171926),
    onSurface = Color(0xFFEDEDF4),
    surfaceVariant = Color(0xFF232637),
    onSurfaceVariant = Color(0xFFB8BBD0),
    surfaceContainer = Color(0xFF1C1F2E),
    surfaceContainerHigh = Color(0xFF232637),
    outline = Color(0xFF3B3F55),
    error = Color(0xFFFF6B6B),
)

fun kindColor(k: VideoKind) = when (k) {
    VideoKind.COMEDY -> Color(0xFFFF8A1F)
    VideoKind.MONEY -> Color(0xFF40C057)
    VideoKind.PARKING -> Color(0xFF4DABF7)
}

@Composable
fun StudioTheme(lang: String, content: @Composable () -> Unit) {
    CompositionLocalProvider(
        LocalStrings provides Strings.of(lang),
        LocalLayoutDirection provides if (lang == "ar") LayoutDirection.Rtl else LayoutDirection.Ltr,
    ) {
        MaterialTheme(colorScheme = Scheme, content = content)
    }
}
