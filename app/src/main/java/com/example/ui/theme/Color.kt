package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// Brand & Accent Tokens — Crisp High-Contrast IDE Palette (One Dark + Pydroid Amber)
val AmberRun = Color(0xFFFFC107)
val AmberRunPressed = Color(0xFFFFB300)
val OnAmberRun = Color(0xFF141820)

val CyanAccent = Color(0xFF56B6C2)
val ElectricBlue = Color(0xFF61AFEF)
val EmeraldReady = Color(0xFF98C379)
val CoralError = Color(0xFFE06C75)
val ErrorContainerDark = Color(0xFF3D1D22)

// One Dark Surfaces
val OneDarkBg = Color(0xFF1E222A)
val OneDarkEditorBg = Color(0xFF23272F)
val OneDarkSurface = Color(0xFF282C34)
val OneDarkSurfaceElevated = Color(0xFF2F343E)
val OneDarkSurfaceBright = Color(0xFF39404D)
val OneDarkOutline = Color(0xFF3E4451)
val OneDarkTextPrimary = Color(0xFFABB2BF)
val OneDarkTextBright = Color(0xFFE6EDF3)
val OneDarkTextMuted = Color(0xFF636D83)
val OneDarkGutterBg = Color(0xFF1C2027)
val OneDarkTerminalBg = Color(0xFF14171D)

// AMOLED Black Surfaces
val AmoledBg = Color(0xFF000000)
val AmoledEditorBg = Color(0xFF000000)
val AmoledSurface = Color(0xFF0B0D11)
val AmoledSurfaceElevated = Color(0xFF141820)
val AmoledSurfaceBright = Color(0xFF1D222D)
val AmoledOutline = Color(0xFF252B37)
val AmoledGutterBg = Color(0xFF050608)
val AmoledTerminalBg = Color(0xFF000000)

// High-Contrast Sticky Terminal Input Bar Palette
val TerminalInputBarBg = Color(0xFF1E2430)
val TerminalInputFieldBg = Color(0xFF141923)
val TerminalLiveText = Color(0xFFFFFFFF)

// Python Syntax Highlighting Palette (One Dark Pro)
object SyntaxColors {
    val Keyword = Color(0xFFC678DD)      // Purple: def, class, if, for, while, return, import
    val Builtin = Color(0xFF56B6C2)      // Cyan: print, input, len, range, int, str, dict
    val Function = Color(0xFF61AFEF)     // Blue: function/method names
    val String = Color(0xFF98C379)       // Green: string literals & f-strings
    val Number = Color(0xFFD19A66)       // Warm Orange: ints, floats, booleans, None
    val Comment = Color(0xFF6A737D)      // Muted Slate: # comments
    val Decorator = Color(0xFFE5C07B)    // Gold: @decorators & class names
    val Operator = Color(0xFF56B6C2)     // Cyan: operators & punctuation
    val Default = Color(0xFFDFE6F0)      // Crisp off-white code text
}
