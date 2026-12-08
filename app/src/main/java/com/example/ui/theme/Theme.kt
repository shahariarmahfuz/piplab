package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

@Immutable
data class IdeExtendedColors(
    val editorBackground: Color,
    val gutterBackground: Color,
    val terminalBackground: Color,
    val activeLineHighlight: Color,
    val symbolKeyBackground: Color,
    val runAmber: Color,
    val onRunAmber: Color,
    val readyGreen: Color,
    val cyanAccent: Color
)

val LocalIdeColors = staticCompositionLocalOf {
    IdeExtendedColors(
        editorBackground = OneDarkEditorBg,
        gutterBackground = OneDarkGutterBg,
        terminalBackground = OneDarkTerminalBg,
        activeLineHighlight = Color(0xFF2C313C),
        symbolKeyBackground = OneDarkSurfaceElevated,
        runAmber = AmberRun,
        onRunAmber = OnAmberRun,
        readyGreen = EmeraldReady,
        cyanAccent = CyanAccent
    )
}

private val OneDarkColorScheme = darkColorScheme(
    primary = ElectricBlue,
    onPrimary = Color(0xFF0A1929),
    primaryContainer = Color(0xFF1F354D),
    onPrimaryContainer = Color(0xFFD6E9FF),
    secondary = AmberRun,
    onSecondary = OnAmberRun,
    secondaryContainer = Color(0xFF3E3007),
    onSecondaryContainer = Color(0xFFFFE082),
    tertiary = CyanAccent,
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
    outlineVariant = Color(0xFF313744),
    error = CoralError,
    onError = Color(0xFF2D0A0E),
    errorContainer = ErrorContainerDark,
    onErrorContainer = Color(0xFFFFDAD9)
)

private val AmoledColorScheme = darkColorScheme(
    primary = ElectricBlue,
    onPrimary = Color(0xFF0A1929),
    primaryContainer = Color(0xFF15273B),
    onPrimaryContainer = Color(0xFFD6E9FF),
    secondary = AmberRun,
    onSecondary = OnAmberRun,
    secondaryContainer = Color(0xFF362904),
    onSecondaryContainer = Color(0xFFFFE082),
    tertiary = CyanAccent,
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
    outlineVariant = Color(0xFF1A1F29),
    error = CoralError,
    onError = Color(0xFF2D0A0E),
    errorContainer = ErrorContainerDark,
    onErrorContainer = Color(0xFFFFDAD9)
)

@Composable
fun PyCraftTheme(
    amoledBlack: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = if (amoledBlack) AmoledColorScheme else OneDarkColorScheme
    val ideColors = if (amoledBlack) {
        IdeExtendedColors(
            editorBackground = AmoledEditorBg,
            gutterBackground = AmoledGutterBg,
            terminalBackground = AmoledTerminalBg,
            activeLineHighlight = Color(0xFF12161E),
            symbolKeyBackground = AmoledSurfaceElevated,
            runAmber = AmberRun,
            onRunAmber = OnAmberRun,
            readyGreen = EmeraldReady,
            cyanAccent = CyanAccent
        )
    } else {
        IdeExtendedColors(
            editorBackground = OneDarkEditorBg,
            gutterBackground = OneDarkGutterBg,
            terminalBackground = OneDarkTerminalBg,
            activeLineHighlight = Color(0xFF2C313C),
            symbolKeyBackground = OneDarkSurfaceElevated,
            runAmber = AmberRun,
            onRunAmber = OnAmberRun,
            readyGreen = EmeraldReady,
            cyanAccent = CyanAccent
        )
    }

    CompositionLocalProvider(LocalIdeColors provides ideColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            content = content
        )
    }
}
