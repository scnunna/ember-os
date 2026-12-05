package com.nunna.ambercompanion.ui

import kotlin.math.pow

/** WCAG 2.x contrast helpers (pure Kotlin, ARGB ints, alpha ignored). */
object Contrast {
    private fun lin(c: Int): Double { val s = c / 255.0; return if (s <= 0.03928) s / 12.92 else ((s + 0.055) / 1.055).pow(2.4) }
    fun luminance(argb: Int): Double =
        0.2126 * lin((argb shr 16) and 255) + 0.7152 * lin((argb shr 8) and 255) + 0.0722 * lin(argb and 255)
    fun ratio(a: Int, b: Int): Double {
        val x = luminance(a); val y = luminance(b)
        return (maxOf(x, y) + 0.05) / (minOf(x, y) + 0.05)
    }
    const val AA_NORMAL = 4.5
    const val AA_LARGE = 3.0
}

/** Amber colour roles (ARGB). Every text/background pair below is checked >= 4.5:1 in ContrastTest. */
object AmberPalette {
    // light
    const val LIGHT_PRIMARY = 0xFFB23A12.toInt(); const val LIGHT_ON_PRIMARY = 0xFFFFFFFF.toInt()
    const val LIGHT_SURFACE = 0xFFFFFBFF.toInt(); const val LIGHT_ON_SURFACE = 0xFF201A18.toInt()
    const val LIGHT_SECONDARY_CONTAINER = 0xFFFFDBCF.toInt(); const val LIGHT_ON_SECONDARY_CONTAINER = 0xFF3A1100.toInt()
    const val LIGHT_SURFACE_VARIANT = 0xFFEDE3DF.toInt(); const val LIGHT_ON_SURFACE_VARIANT = 0xFF2B2420.toInt()
    const val LIGHT_ERROR_CONTAINER = 0xFFFFDAD6.toInt(); const val LIGHT_ON_ERROR_CONTAINER = 0xFF410002.toInt()
    const val LIGHT_SUBTLE = 0xFF5A4E49.toInt(); const val LIGHT_OK = 0xFF1B6B2F.toInt()
    const val LIGHT_WAIT = 0xFF8A5A00.toInt(); const val LIGHT_ERROR = 0xFFBA1A1A.toInt()
    // dark
    const val DARK_PRIMARY = 0xFFFF8A5C.toInt(); const val DARK_ON_PRIMARY = 0xFF2A0C00.toInt()
    const val DARK_SURFACE = 0xFF181210.toInt(); const val DARK_ON_SURFACE = 0xFFEDE0DB.toInt()
    const val DARK_SECONDARY_CONTAINER = 0xFF5A2A18.toInt(); const val DARK_ON_SECONDARY_CONTAINER = 0xFFFFDBCF.toInt()
    const val DARK_SURFACE_VARIANT = 0xFF3A312E.toInt(); const val DARK_ON_SURFACE_VARIANT = 0xFFEDE0DB.toInt()
    const val DARK_ERROR_CONTAINER = 0xFF93000A.toInt(); const val DARK_ON_ERROR_CONTAINER = 0xFFFFDAD6.toInt()
    const val DARK_SUBTLE = 0xFFC4B4AD.toInt(); const val DARK_OK = 0xFF7FD98F.toInt()
    const val DARK_WAIT = 0xFFF2B84B.toInt(); const val DARK_ERROR = 0xFFFFB4AB.toInt()

    /** (name, foreground, background) for every pair the app draws text on. */
    val pairs: List<Triple<String, Int, Int>> = listOf(
        Triple("light onPrimary/primary (RECORD, SEND)", LIGHT_ON_PRIMARY, LIGHT_PRIMARY),
        Triple("light primary on surface (outlined, tonal text)", LIGHT_PRIMARY, LIGHT_SURFACE),
        Triple("light onSurface/surface", LIGHT_ON_SURFACE, LIGHT_SURFACE),
        Triple("light amber bubble", LIGHT_ON_SECONDARY_CONTAINER, LIGHT_SECONDARY_CONTAINER),
        Triple("light you bubble", LIGHT_ON_SURFACE_VARIANT, LIGHT_SURFACE_VARIANT),
        Triple("light error card", LIGHT_ON_ERROR_CONTAINER, LIGHT_ERROR_CONTAINER),
        Triple("light subtle text", LIGHT_SUBTLE, LIGHT_SURFACE_VARIANT),
        Triple("light status answered", LIGHT_OK, LIGHT_SURFACE_VARIANT),
        Triple("light status waiting", LIGHT_WAIT, LIGHT_SURFACE_VARIANT),
        Triple("light status failed", LIGHT_ERROR, LIGHT_SURFACE_VARIANT),
        Triple("dark onPrimary/primary (RECORD, SEND)", DARK_ON_PRIMARY, DARK_PRIMARY),
        Triple("dark primary on surface", DARK_PRIMARY, DARK_SURFACE),
        Triple("dark onSurface/surface", DARK_ON_SURFACE, DARK_SURFACE),
        Triple("dark amber bubble", DARK_ON_SECONDARY_CONTAINER, DARK_SECONDARY_CONTAINER),
        Triple("dark you bubble", DARK_ON_SURFACE_VARIANT, DARK_SURFACE_VARIANT),
        Triple("dark error card", DARK_ON_ERROR_CONTAINER, DARK_ERROR_CONTAINER),
        Triple("dark subtle text", DARK_SUBTLE, DARK_SURFACE_VARIANT),
        Triple("dark status answered", DARK_OK, DARK_SURFACE_VARIANT),
        Triple("dark status waiting", DARK_WAIT, DARK_SURFACE_VARIANT),
        Triple("dark status failed", DARK_ERROR, DARK_SURFACE_VARIANT),
    )
}
