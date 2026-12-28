package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.example.data.ThemeMode

private val BareedakLightColorScheme = lightColorScheme(
    primary = EmeraldPrimaryLight,
    onPrimary = Color.White,
    primaryContainer = EmeraldSoftContainerLight,
    onPrimaryContainer = EmeraldOnSoftContainerLight,
    secondary = EmeraldDeepLight,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE3F2EE),
    onSecondaryContainer = EmeraldDeepLight,
    tertiary = EmeraldBright,
    onTertiary = Color(0xFF04382E),
    background = BackgroundLight,
    onBackground = TextPrimaryLight,
    surface = SurfaceLight,
    onSurface = TextPrimaryLight,
    surfaceVariant = SurfaceVariantLight,
    onSurfaceVariant = TextSecondaryLight,
    outline = OutlineLight,
    outlineVariant = Color(0xFFE4ECE9),
    error = ErrorLight,
    onError = Color.White,
    errorContainer = ErrorContainerLight,
    onErrorContainer = Color(0xFF410002),
)

private val BareedakDarkColorScheme = darkColorScheme(
    primary = EmeraldPrimaryDark,
    onPrimary = Color(0xFF042B22),
    primaryContainer = EmeraldSoftContainerDark,
    onPrimaryContainer = EmeraldOnSoftContainerDark,
    secondary = EmeraldDeepDark,
    onSecondary = Color(0xFFE9EDEF),
    secondaryContainer = Color(0xFF1A2F2A),
    onSecondaryContainer = EmeraldOnSoftContainerDark,
    tertiary = EmeraldBright,
    onTertiary = Color(0xFF042B22),
    background = BackgroundDark,
    onBackground = TextPrimaryDark,
    surface = SurfaceDark,
    onSurface = TextPrimaryDark,
    surfaceVariant = SurfaceVariantDark,
    onSurfaceVariant = TextSecondaryDark,
    outline = OutlineDark,
    outlineVariant = Color(0xFF23313A),
    error = ErrorDark,
    onError = Color(0xFF690005),
    errorContainer = ErrorContainerDark,
    onErrorContainer = Color(0xFFFFDAD6),
)

@Immutable
data class BareedakChatColors(
    val outgoingBubble: Color,
    val incomingBubble: Color,
    val chatCanvas: Color,
    val chatPatternTint: Color,
    val headerContainer: Color,
    val onHeaderContainer: Color,
    val readTick: Color,
    val unreadBadge: Color,
    val onUnreadBadge: Color,
    val subtleDivider: Color,
    val reactionChip: Color,
    val reactionChipSelected: Color,
)

private val LightChatColors = BareedakChatColors(
    outgoingBubble = OutgoingBubbleLight,
    incomingBubble = IncomingBubbleLight,
    chatCanvas = ChatCanvasLight,
    chatPatternTint = Color(0x0D075E54),
    headerContainer = EmeraldDeepLight,
    onHeaderContainer = Color.White,
    readTick = ReadTickLight,
    unreadBadge = EmeraldBright,
    onUnreadBadge = Color.White,
    subtleDivider = Color(0xFFE6ECEA),
    reactionChip = Color(0xFFF3F6F5),
    reactionChipSelected = Color(0xFFC8F5DD),
)

private val DarkChatColors = BareedakChatColors(
    outgoingBubble = OutgoingBubbleDark,
    incomingBubble = IncomingBubbleDark,
    chatCanvas = ChatCanvasDark,
    chatPatternTint = Color(0x1000A884),
    headerContainer = SurfaceDark,
    onHeaderContainer = TextPrimaryDark,
    readTick = ReadTickDark,
    unreadBadge = EmeraldPrimaryDark,
    onUnreadBadge = Color(0xFF0B141A),
    subtleDivider = Color(0xFF222E35),
    reactionChip = Color(0xFF233138),
    reactionChipSelected = Color(0xFF0A4D3F),
)

val LocalChatColors = staticCompositionLocalOf { LightChatColors }

private val BareedakShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun BareedakTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    content: @Composable () -> Unit,
) {
    val darkTheme = when (themeMode) {
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    val colorScheme = if (darkTheme) BareedakDarkColorScheme else BareedakLightColorScheme
    val chatColors = if (darkTheme) DarkChatColors else LightChatColors

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            val insetsController = WindowCompat.getInsetsController(window, view)
            insetsController.isAppearanceLightStatusBars = false
            insetsController.isAppearanceLightNavigationBars = !darkTheme
        }
    }

    CompositionLocalProvider(LocalChatColors provides chatColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = BareedakTypography,
            shapes = BareedakShapes,
            content = content,
        )
    }
}
