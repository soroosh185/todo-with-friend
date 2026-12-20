package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// Default seed palette & member slot identity colors
val SlotTeal = Color(0xFF0F766E)
val SlotBlue = Color(0xFF2563EB)
val SlotAmber = Color(0xFFD97706)
val SlotViolet = Color(0xFF7C3AED)
val SlotPink = Color(0xFFDB2777)

val MemberSlotColors = listOf(SlotTeal, SlotBlue, SlotAmber, SlotViolet, SlotPink)

fun memberSlotColor(slot: Int): Color {
    val idx = (slot - 1).coerceIn(0, MemberSlotColors.lastIndex)
    return MemberSlotColors[idx]
}

fun parseHexColor(hex: String?, fallback: Color = SlotTeal): Color {
    if (hex.isNullOrBlank()) return fallback
    val cleaned = hex.trim().removePrefix("#")
    return try {
        when (cleaned.length) {
            6 -> Color(("FF$cleaned").toLong(16))
            8 -> Color(cleaned.toLong(16))
            else -> fallback
        }
    } catch (_: Exception) {
        fallback
    }
}

val Purple80 = Color(0xFFD0BCFF)
val PurpleGrey80 = Color(0xFFCCC2DC)
val Pink80 = Color(0xFFEFB8C8)
val Purple40 = Color(0xFF6650a4)
val PurpleGrey40 = Color(0xFF625b71)
val Pink40 = Color(0xFF7D5260)
