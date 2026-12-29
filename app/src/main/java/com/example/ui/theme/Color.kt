package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// CodeMate Graphite-Obsidian Dark Palette (Mature Studio IDE)
val ObsidianBackground = Color(0xFF090C11)
val ObsidianSurface = Color(0xFF10141C)
val ObsidianSurfaceHigh = Color(0xFF161C27)
val ObsidianSurfaceHighest = Color(0xFF1E2634)
val ObsidianOutline = Color(0xFF283244)
val ObsidianOutlineVariant = Color(0xFF1C2432)
val ObsidianTextPrimary = Color(0xFFEDF2F7)
val ObsidianTextSecondary = Color(0xFF8B98AC)

val ElectricCyan = Color(0xFF38BDF8)
val ElectricCyanContainer = Color(0xFF0C2E42)
val MintEmerald = Color(0xFF10B981)
val MintEmeraldContainer = Color(0xFF0B2F24)
val VioletPulse = Color(0xFF8B5CF6)
val VioletPulseContainer = Color(0xFF231942)

val ErrorCoral = Color(0xFFFB7185)
val ErrorCoralContainer = Color(0xFF36161F)
val WarningAmber = Color(0xFFF59E0B)
val WarningAmberContainer = Color(0xFF33230C)

// CodeMate Daylight Paper Light Palette
val DaylightBackground = Color(0xFFF5F7FA)
val DaylightSurface = Color(0xFFFFFFFF)
val DaylightSurfaceHigh = Color(0xFFEDF1F7)
val DaylightSurfaceHighest = Color(0xFFE2E8F0)
val DaylightOutline = Color(0xFFCBD5E1)
val DaylightOutlineVariant = Color(0xFFE2E8F0)
val DaylightTextPrimary = Color(0xFF0F172A)
val DaylightTextSecondary = Color(0xFF475569)

val DaylightCyan = Color(0xFF0284C7)
val DaylightCyanContainer = Color(0xFFE0F2FE)
val DaylightEmerald = Color(0xFF059669)
val DaylightEmeraldContainer = Color(0xFFD1FAE5)
val DaylightViolet = Color(0xFF7C3AED)
val DaylightVioletContainer = Color(0xFFEDE9FE)

val DaylightError = Color(0xFFE11D48)
val DaylightErrorContainer = Color(0xFFFFE4E6)
val DaylightWarning = Color(0xFFD97706)
val DaylightWarningContainer = Color(0xFFFEF3C7)

// Language badge colors
val LangHtmlColor = Color(0xFFFB7185)
val LangCssColor = Color(0xFF38BDF8)
val LangJsColor = Color(0xFFFACC15)
val LangPythonColor = Color(0xFF10B981)
val LangJsonColor = Color(0xFFA78BFA)
val LangTextColor = Color(0xFF94A3B8)

data class SyntaxPalette(
    val plain: Color,
    val keyword: Color,
    val string: Color,
    val number: Color,
    val comment: Color,
    val function: Color,
    val tag: Color,
    val attribute: Color,
    val operator: Color,
    val lineNumber: Color,
    val activeLineBg: Color,
    val errorLineBg: Color,
    val warningLineBg: Color,
    val errorUnderline: Color,
    val warningUnderline: Color,
    val diffAddedBg: Color,
    val diffAddedText: Color,
    val diffRemovedBg: Color,
    val diffRemovedText: Color,
    val warning: Color,
    val warningContainer: Color,
    val success: Color,
    val successContainer: Color,
    val aiAccent: Color,
    val aiAccentContainer: Color,
    val editorBg: Color,
    val gutterBg: Color,
)

val DarkSyntaxPalette = SyntaxPalette(
    plain = Color(0xFFD8E1EC),
    keyword = Color(0xFFC4A1FF),
    string = Color(0xFF7EE2B8),
    number = Color(0xFFF89B75),
    comment = Color(0xFF607087),
    function = Color(0xFF78C2FF),
    tag = Color(0xFFFB7B8E),
    attribute = Color(0xFFFFCA6D),
    operator = Color(0xFF7CE8FF),
    lineNumber = Color(0xFF4F5D73),
    activeLineBg = Color(0xFF141B26),
    errorLineBg = Color(0x30FB7185),
    warningLineBg = Color(0x26F59E0B),
    errorUnderline = Color(0xFFFB7185),
    warningUnderline = Color(0xFFF59E0B),
    diffAddedBg = Color(0x2910B981),
    diffAddedText = Color(0xFF6EE7B7),
    diffRemovedBg = Color(0x29FB7185),
    diffRemovedText = Color(0xFFFDA4AF),
    warning = WarningAmber,
    warningContainer = WarningAmberContainer,
    success = MintEmerald,
    successContainer = MintEmeraldContainer,
    aiAccent = Color(0xFFA78BFA),
    aiAccentContainer = VioletPulseContainer,
    editorBg = Color(0xFF090C11),
    gutterBg = Color(0xFF0D121A),
)

val LightSyntaxPalette = SyntaxPalette(
    plain = Color(0xFF1E293B),
    keyword = Color(0xFF7C3AED),
    string = Color(0xFF047857),
    number = Color(0xFFC2410C),
    comment = Color(0xFF64748B),
    function = Color(0xFF0369A1),
    tag = Color(0xFFBE123C),
    attribute = Color(0xFFB45309),
    operator = Color(0xFF0284C7),
    lineNumber = Color(0xFF94A3B8),
    activeLineBg = Color(0xFFF1F5F9),
    errorLineBg = Color(0x1FE11D48),
    warningLineBg = Color(0x20D97706),
    errorUnderline = Color(0xFFE11D48),
    warningUnderline = Color(0xFFD97706),
    diffAddedBg = Color(0x20059669),
    diffAddedText = Color(0xFF065F46),
    diffRemovedBg = Color(0x20E11D48),
    diffRemovedText = Color(0xFF9F1239),
    warning = DaylightWarning,
    warningContainer = DaylightWarningContainer,
    success = DaylightEmerald,
    successContainer = DaylightEmeraldContainer,
    aiAccent = DaylightViolet,
    aiAccentContainer = DaylightVioletContainer,
    editorBg = Color(0xFFFFFFFF),
    gutterBg = Color(0xFFF8FAFC),
)
