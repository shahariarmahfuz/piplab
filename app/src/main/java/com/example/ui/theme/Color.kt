package com.example.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

// Brand & Semantic Action Tokens
val PlayGreenDark = Color(0xFF22C55E)
val OnPlayGreenDark = Color(0xFF052E16)
val PlayGreenLight = Color(0xFF15803D)
val OnPlayGreenLight = Color(0xFFFFFFFF)

val StopRedDark = Color(0xFFEF4444)
val OnStopRedDark = Color(0xFFFFFFFF)
val StopRedLight = Color(0xFFDC2626)
val OnStopRedLight = Color(0xFFFFFFFF)

val AmberRun = Color(0xFFFFC107)
val OnAmberRun = Color(0xFF141820)
val AmberLightAccent = Color(0xFFB45309)

val CyanAccentDark = Color(0xFF56B6C2)
val CyanAccentLight = Color(0xFF0E7490)
val ElectricBlueDark = Color(0xFF61AFEF)
val ElectricBlueLight = Color(0xFF0969DA)
val EmeraldReadyDark = Color(0xFF98C379)
val EmeraldReadyLight = Color(0xFF1A7F37)
val CoralErrorDark = Color(0xFFE06C75)
val CoralErrorLight = Color(0xFFCF222E)
val ErrorContainerDark = Color(0xFF3D1D22)
val ErrorContainerLight = Color(0xFFFFEBE9)

// =========================================================
// One Dark Surfaces (Dark Mode)
// =========================================================
val OneDarkBg = Color(0xFF1B1F27)
val OneDarkEditorBg = Color(0xFF21252B)
val OneDarkSurface = Color(0xFF252A33)
val OneDarkSurfaceElevated = Color(0xFF2C323D)
val OneDarkSurfaceBright = Color(0xFF363D4B)
val OneDarkOutline = Color(0xFF3A4150)
val OneDarkHairline = Color(0xFF2E3440)
val OneDarkTextPrimary = Color(0xFFABB2BF)
val OneDarkTextBright = Color(0xFFE6EDF3)
val OneDarkGutterBg = Color(0xFF1C2026)
val OneDarkTerminalBg = Color(0xFF14171D)
val OneDarkTerminalInputBar = Color(0xFF1E2430)
val OneDarkTerminalInputField = Color(0xFF141923)
val OneDarkActiveLine = Color(0xFF2B303B)

// =========================================================
// AMOLED Black Surfaces (Dark Mode + OLED)
// =========================================================
val AmoledBg = Color(0xFF000000)
val AmoledEditorBg = Color(0xFF000000)
val AmoledSurface = Color(0xFF0A0C10)
val AmoledSurfaceElevated = Color(0xFF131720)
val AmoledSurfaceBright = Color(0xFF1C222D)
val AmoledOutline = Color(0xFF242B37)
val AmoledHairline = Color(0xFF191F2A)
val AmoledGutterBg = Color(0xFF050608)
val AmoledTerminalBg = Color(0xFF000000)
val AmoledActiveLine = Color(0xFF11151D)

// =========================================================
// GitHub Light / VS Code Light+ Surfaces (Light Mode)
// =========================================================
val LightBg = Color(0xFFFFFFFF)
val LightEditorBg = Color(0xFFFFFFFF)
val LightSurface = Color(0xFFF6F8FA)
val LightSurfaceElevated = Color(0xFFEAEEF2)
val LightSurfaceBright = Color(0xFFE1E6EC)
val LightOutline = Color(0xFFD0D7DE)
val LightHairline = Color(0xFFD8DEE4)
val LightTextPrimary = Color(0xFF1F2328)
val LightTextSecondary = Color(0xFF57606A)
val LightGutterBg = Color(0xFFF6F8FA)
val LightTerminalBg = Color(0xFFF8FAFC)
val LightTerminalInputBar = Color(0xFFEEF2F6)
val LightTerminalInputField = Color(0xFFFFFFFF)
val LightActiveLine = Color(0xFFEEF4FF)

// Backwards-compatible aliases for terminal live text / dark input surfaces
val TerminalInputBarBg = OneDarkTerminalInputBar
val TerminalInputFieldBg = OneDarkTerminalInputField
val TerminalLiveText = Color(0xFFFFFFFF)

@Immutable
data class SyntaxPalette(
    val keyword: Color,
    val builtin: Color,
    val function: Color,
    val string: Color,
    val number: Color,
    val comment: Color,
    val decorator: Color,
    val operator: Color,
    val defaultText: Color
)

// One Dark Pro Syntax Palette
val OneDarkSyntaxPalette = SyntaxPalette(
    keyword = Color(0xFFC678DD),     // Purple: def, class, if, for, while, return, import
    builtin = Color(0xFF56B6C2),     // Cyan: print, input, len, range, int, str, dict
    function = Color(0xFF61AFEF),    // Blue: function/method names
    string = Color(0xFF98C379),      // Green: string literals & f-strings
    number = Color(0xFFD19A66),      // Warm Orange: ints, floats, booleans, None
    comment = Color(0xFF7F848E),     // Muted Slate: # comments
    decorator = Color(0xFFE5C07B),   // Gold: @decorators & class names
    operator = Color(0xFF56B6C2),    // Cyan: operators & punctuation
    defaultText = Color(0xFFDFE6F0)  // Crisp off-white code text
)

// VS Code Light+ / GitHub Light Syntax Palette (High Contrast >= 4.5:1 on #FFFFFF)
val LightPlusSyntaxPalette = SyntaxPalette(
    keyword = Color(0xFFAF00DB),     // Vivid purple: def, class, if, for, return, import
    builtin = Color(0xFF0E7490),     // Deep teal: print, input, len, range, int, str
    function = Color(0xFF0550AE),    // GitHub cobalt blue: function/method names
    string = Color(0xFFA31515),      // VS Code Light+ crimson: string literals
    number = Color(0xFF098658),      // Forest green: numbers, booleans, None
    comment = Color(0xFF5E6A75),     // Accessible slate gray: # comments
    decorator = Color(0xFF795E26),   // Deep ochre: @decorators & class names
    operator = Color(0xFF0451A5),    // Crisp blue: operators & punctuation
    defaultText = Color(0xFF1F2328)  // GitHub charcoal code text
)

// Legacy helper object pointing to One Dark defaults for previews
object SyntaxColors {
    val Keyword = OneDarkSyntaxPalette.keyword
    val Builtin = OneDarkSyntaxPalette.builtin
    val Function = OneDarkSyntaxPalette.function
    val String = OneDarkSyntaxPalette.string
    val Number = OneDarkSyntaxPalette.number
    val Comment = OneDarkSyntaxPalette.comment
    val Decorator = OneDarkSyntaxPalette.decorator
    val Operator = OneDarkSyntaxPalette.operator
    val Default = OneDarkSyntaxPalette.defaultText
}
