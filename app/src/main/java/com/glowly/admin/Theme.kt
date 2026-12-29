package com.glowly.admin

import androidx.compose.material3.Typography
import androidx.compose.ui.graphics.Color

// بالِت ميوز — الأساس من www/index.html، وفوقه وضع ليلي ولون أساسي يختارها المستخدم
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

object Pal {
    var dark by mutableStateOf(false)
    var accent by mutableStateOf(0)
    var fontScale by mutableStateOf(1f)
}

val AccentOptions = listOf(
    0xFFC79A5B to "ذهبي",
    0xFFD98598 to "وردي",
    0xFFA44A63 to "عنابي",
    0xFF6E8B6B to "أخضر"
)

private fun c(light: Long, dark: Long): Color = Color(if (Pal.dark) dark else light)

val Bg        get() = c(0xFFFBF0EA, 0xFF170F14)
val BgMid     get() = c(0xFFF9ECE7, 0xFF1C1319)
val BgBottom  get() = c(0xFFF7E6DE, 0xFF211720)
val Surface   get() = c(0xFFFFFFFF, 0xFF241A21)
val CardTop   get() = c(0xFFFFFFFF, 0xFF241A21)
val CardBottom get() = c(0xFFFFF8F3, 0xFF2A1D25)
val Surface2  get() = c(0xFFF7E3E0, 0xFF2E2028)
val Text1     get() = c(0xFF6E2440, 0xFFF7E6DE)
val Text2     get() = c(0xFF9A5A6E, 0xFFD6B7C0)
val Text3     get() = c(0xFFB98A94, 0xFFAE8E99)
val Faint     get() = c(0xFFC4A3AA, 0xFF8A6E79)
val Accent    get() = Color(AccentOptions[Pal.accent.coerceIn(0, AccentOptions.lastIndex)].first)
val OnAccent  get() = Color(0xFFFFFFFF)
val AccentSoft get() = c(0xFFF3D9D7, 0xFF3A2730)
val Peach     get() = c(0xFFE8B4B8, 0xFFC98B93)
val PeachSoft get() = c(0xFFF7E3E0, 0xFF2E2028)
val Border    get() = c(0xFFF3D9D7, 0xFF3A2730)
val Divider   get() = c(0xFFF3D9D7, 0xFF3A2730)
val Focus     get() = Accent
val RoseSoft  get() = c(0xFFF0CFC8, 0xFF2A1B22)
val PinkBar   get() = c(0xFFE8B4B8, 0xFFC98B93)

// حالات الأوردر
val StNewFg   get() = c(0xFF6E2440, 0xFFF0CBD6)
val StNewBg   get() = c(0xFFF7E3E0, 0xFF3A2730)
val StShipFg  get() = c(0xFF8A5A2B, 0xFFE9C89B)
val StShipBg  get() = c(0xFFF7EBD6, 0xFF3B2E1E)
val StDoneFg  get() = c(0xFFA67C3D, 0xFFE5C892)
val StDoneBg  get() = c(0xFFF3E7CF, 0xFF3A3020)
val StLateFg  get() = c(0xFFA03028, 0xFFF3A9A2)
val StLateBg  get() = c(0xFFFBE0DC, 0xFF3E2220)

// توافق مع الكود القديم
val Cream get() = Bg
val Burgundy get() = Text1
val Gold get() = Accent
val OnCard get() = Text1
val CardSub get() = Text2
val Muted get() = Text3

data class StatusStyle(val label: String, val fg: Color, val bg: Color)

fun statusStyle(s: String): StatusStyle = when (s.lowercase()) {
    "new" -> StatusStyle("جديد", StNewFg, StNewBg)
    "confirmed" -> StatusStyle("مؤكد", StNewFg, StNewBg)
    "transfer" -> StatusStyle("التحويل وصل", StShipFg, StShipBg)
    "packed" -> StatusStyle("اتجهز", StShipFg, StShipBg)
    "shipped" -> StatusStyle("اتشحن", StShipFg, StShipBg)
    "out_for_delivery" -> StatusStyle("مع المندوب", StShipFg, StShipBg)
    "delivered" -> StatusStyle("اتسلم", StDoneFg, StDoneBg)
    "canceled", "cancelled" -> StatusStyle("ملغي", StLateFg, StLateBg)
    else -> StatusStyle(s.ifBlank { "—" }, Text2, Surface2)
}

// IBM Plex Sans Arabic, bundled so the typeface is the same offline.
val GlowlyFontFamily = androidx.compose.ui.text.font.FontFamily(
    androidx.compose.ui.text.font.Font(R.font.rubik_regular, androidx.compose.ui.text.font.FontWeight.Normal),
    androidx.compose.ui.text.font.Font(R.font.rubik_medium, androidx.compose.ui.text.font.FontWeight.Medium),
    androidx.compose.ui.text.font.Font(R.font.rubik_semibold, androidx.compose.ui.text.font.FontWeight.SemiBold),
    androidx.compose.ui.text.font.Font(R.font.rubik_semibold, androidx.compose.ui.text.font.FontWeight.Bold)
)

// Material3 typography re-based on IBM Plex Sans Arabic.
private val baseType = Typography()
val GlowlyTypography = Typography(
    displayLarge = baseType.displayLarge.copy(fontFamily = GlowlyFontFamily),
    displayMedium = baseType.displayMedium.copy(fontFamily = GlowlyFontFamily),
    displaySmall = baseType.displaySmall.copy(fontFamily = GlowlyFontFamily),
    headlineLarge = baseType.headlineLarge.copy(fontFamily = GlowlyFontFamily),
    headlineMedium = baseType.headlineMedium.copy(fontFamily = GlowlyFontFamily),
    headlineSmall = baseType.headlineSmall.copy(fontFamily = GlowlyFontFamily),
    titleLarge = baseType.titleLarge.copy(fontFamily = GlowlyFontFamily),
    titleMedium = baseType.titleMedium.copy(fontFamily = GlowlyFontFamily),
    titleSmall = baseType.titleSmall.copy(fontFamily = GlowlyFontFamily),
    bodyLarge = baseType.bodyLarge.copy(fontFamily = GlowlyFontFamily),
    bodyMedium = baseType.bodyMedium.copy(fontFamily = GlowlyFontFamily),
    bodySmall = baseType.bodySmall.copy(fontFamily = GlowlyFontFamily),
    labelLarge = baseType.labelLarge.copy(fontFamily = GlowlyFontFamily),
    labelMedium = baseType.labelMedium.copy(fontFamily = GlowlyFontFamily),
    labelSmall = baseType.labelSmall.copy(fontFamily = GlowlyFontFamily)
)
