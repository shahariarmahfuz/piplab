package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.example.model.AppThemeMode

@Immutable
data class IdeExtendedColors(
    val isDark: Boolean,
    val editorBackground: Color,
    val gutterBackground: Color,
    val terminalBackground: Color,
    val terminalInputBarBackground: Color,
    val terminalInputFieldBackground: Color,
    val terminalLiveText: Color,
    val terminalPlaceholderText: Color,
    val activeLineHighlight: Color,
    val errorLineHighlight: Color,
    val jumpLineHighlight: Color,
    val symbolKeyBackground: Color,
    val playGreen: Color,
    val onPlayGreen: Color,
    val stopRed: Color,
    val onStopRed: Color,
    val runAmber: Color,
    val onRunAmber: Color,
    val readyGreen: Color,
    val cyanAccent: Color,
    val syntax: SyntaxPalette
)

val LocalIdeColors = staticCompositionLocalOf {
    darkIdeColors(amoledBlack = false)
}

private fun darkIdeColors(amoledBlack: Boolean) = IdeExtendedColors(
    isDark = true,
    editorBackground = if (amoledBlack) AmoledEditorBg else OneDarkEditorBg,
    gutterBackground = if (amoledBlack) AmoledGutterBg else OneDarkGutterBg,
    terminalBackground = if (amoledBlack) AmoledTerminalBg else OneDarkTerminalBg,
    terminalInputBarBackground = if (amoledBlack) AmoledSurface else OneDarkTerminalInputBar,
    terminalInputFieldBackground = if (amoledBlack) AmoledTerminalBg else OneDarkTerminalInputField,
    terminalLiveText = Color(0xFFFFFFFF),
    terminalPlaceholderText = Color(0xFF9AA5B8),
    activeLineHighlight = if (amoledBlack) AmoledActiveLine else OneDarkActiveLine,
    errorLineHighlight = Color(0x2EE06C75),
    jumpLineHighlight = Color(0x3861AFEF),
    symbolKeyBackground = if (amoledBlack) AmoledSurfaceElevated else OneDarkSurfaceElevated,
    playGreen = PlayGreenDark,
    onPlayGreen = OnPlayGreenDark,
    stopRed = StopRedDark,
    onStopRed = OnStopRedDark,
    runAmber = AmberRun,
    onRunAmber = OnAmberRun,
    readyGreen = EmeraldReadyDark,
    cyanAccent = CyanAccentDark,
    syntax = OneDarkSyntaxPalette
)

private fun lightIdeColors() = IdeExtendedColors(
    isDark = false,
    editorBackground = LightEditorBg,
    gutterBackground = LightGutterBg,
    terminalBackground = LightTerminalBg,
    terminalInputBarBackground = LightTerminalInputBar,
    terminalInputFieldBackground = LightTerminalInputField,
    terminalLiveText = LightTextPrimary,
    terminalPlaceholderText = Color(0xFF6E7781),
    activeLineHighlight = LightActiveLine,
    errorLineHighlight = Color(0x22CF222E),
    jumpLineHighlight = Color(0x2E0969DA),
    symbolKeyBackground = LightEditorBg,
    playGreen = PlayGreenLight,
    onPlayGreen = OnPlayGreenLight,
    stopRed = StopRedLight,
    onStopRed = OnStopRedLight,
    runAmber = AmberLightAccent,
    onRunAmber = Color(0xFFFFFFFF),
    readyGreen = EmeraldReadyLight,
    cyanAccent = CyanAccentLight,
    syntax = LightPlusSyntaxPalette
)

private val OneDarkColorScheme = darkColorScheme(
    primary = ElectricBlueDark,
    onPrimary = Color(0xFF0A1929),
    primaryContainer = Color(0xFF1F354D),
    onPrimaryContainer = Color(0xFFD6E9FF),
    secondary = AmberRun,
    onSecondary = OnAmberRun,
    secondaryContainer = Color(0xFF3E3007),
    onSecondaryContainer = Color(0xFFFFE082),
    tertiary = CyanAccentDark,
    onTertiary = Color(0xFF0A2024),
    background = OneDarkBg,
    onBackground = OneDarkTextBright,
    surface = OneDarkSurface,
    onSurface = OneDarkTextBright,
    surfaceVariant = OneDarkSurfaceElevated,
    onSurfaceVariant = OneDarkTextPrimary,
    surfaceContainerLowest = OneDarkTerminalBg,
    surfaceContainerLow = OneDarkBg,
    surfaceContainer = OneDarkSurface,
    surfaceContainerHigh = OneDarkSurfaceElevated,
    surfaceContainerHighest = OneDarkSurfaceBright,
    outline = OneDarkOutline,
    outlineVariant = OneDarkHairline,
    error = CoralErrorDark,
    onError = Color(0xFF2D0A0E),
    errorContainer = ErrorContainerDark,
    onErrorContainer = Color(0xFFFFDAD9)
)

private val AmoledColorScheme = darkColorScheme(
    primary = ElectricBlueDark,
    onPrimary = Color(0xFF0A1929),
    primaryContainer = Color(0xFF15273B),
    onPrimaryContainer = Color(0xFFD6E9FF),
    secondary = AmberRun,
    onSecondary = OnAmberRun,
    secondaryContainer = Color(0xFF362904),
    onSecondaryContainer = Color(0xFFFFE082),
    tertiary = CyanAccentDark,
    onTertiary = Color(0xFF0A2024),
    background = AmoledBg,
    onBackground = OneDarkTextBright,
    surface = AmoledSurface,
    onSurface = OneDarkTextBright,
    surfaceVariant = AmoledSurfaceElevated,
    onSurfaceVariant = OneDarkTextPrimary,
    surfaceContainerLowest = AmoledTerminalBg,
    surfaceContainerLow = AmoledBg,
    surfaceContainer = AmoledSurface,
    surfaceContainerHigh = AmoledSurfaceElevated,
    surfaceContainerHighest = AmoledSurfaceBright,
    outline = AmoledOutline,
    outlineVariant = AmoledHairline,
    error = CoralErrorDark,
    onError = Color(0xFF2D0A0E),
    errorContainer = ErrorContainerDark,
    onErrorContainer = Color(0xFFFFDAD9)
)

private val LightIdeColorScheme = lightColorScheme(
    primary = ElectricBlueLight,
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFDDF4FF),
    onPrimaryContainer = Color(0xFF0550AE),
    secondary = AmberLightAccent,
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFFFF8C5),
    onSecondaryContainer = Color(0xFF7D4E00),
    tertiary = CyanAccentLight,
    onTertiary = Color(0xFFFFFFFF),
    background = LightBg,
    onBackground = LightTextPrimary,
    surface = LightSurface,
    onSurface = LightTextPrimary,
    surfaceVariant = LightSurfaceElevated,
    onSurfaceVariant = LightTextSecondary,
    surfaceContainerLowest = LightEditorBg,
    surfaceContainerLow = LightSurface,
    surfaceContainer = LightSurface,
    surfaceContainerHigh = LightSurfaceElevated,
    surfaceContainerHighest = LightSurfaceBright,
    outline = LightOutline,
    outlineVariant = LightHairline,
    error = CoralErrorLight,
    onError = Color(0xFFFFFFFF),
    errorContainer = ErrorContainerLight,
    onErrorContainer = Color(0xFF82071E)
)

@Composable
fun resolveDarkTheme(themeMode: AppThemeMode): Boolean = when (themeMode) {
    AppThemeMode.LIGHT -> false
    AppThemeMode.DARK -> true
    AppThemeMode.SYSTEM -> isSystemInDarkTheme()
}

@Composable
fun PyCraftTheme(
    themeMode: AppThemeMode = AppThemeMode.DARK,
    amoledBlack: Boolean = false,
    content: @Composable () -> Unit
) {
    val isDark = resolveDarkTheme(themeMode)
    val colorScheme = when {
        !isDark -> LightIdeColorScheme
        amoledBlack -> AmoledColorScheme
        else -> OneDarkColorScheme
    }
    val ideColors = if (isDark) darkIdeColors(amoledBlack) else lightIdeColors()

    CompositionLocalProvider(LocalIdeColors provides ideColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            content = content
        )
    }
}
