package com.rajkiran20.agymeter.ui

import com.intellij.ui.JBColor
import java.awt.Color

object QuotaColorScheme {
    val HEALTHY: Color = JBColor(Color(0x2E, 0x8B, 0x57), Color(0x57, 0xA6, 0x6A))
    val MODERATE: Color = JBColor(Color(0xC9, 0x8A, 0x00), Color(0xE0, 0xAF, 0x3E))
    val LOW: Color = JBColor(Color(0xD9, 0x5F, 0x02), Color(0xE8, 0x7A, 0x2E))
    val CRITICAL: Color = JBColor(Color(0xC6, 0x28, 0x28), Color(0xE0, 0x52, 0x52))
    val UNKNOWN: Color = JBColor(Color(0x88, 0x8C, 0x94), Color(0x72, 0x76, 0x7E))
    val TRACK_BG: Color = JBColor(Color(0xE2, 0xE5, 0xEB), Color(0x3B, 0x3E, 0x45))
    val BADGE_RING: Color = JBColor(Color(0xF2, 0xF2, 0xF2), Color(0x2B, 0x2D, 0x30))
    val MUTED_TEXT: Color = JBColor(Color(0x63, 0x68, 0x73), Color(0x9A, 0x9F, 0xA8))

    fun colorForPercent(percent: Int?): Color = when {
        percent == null -> UNKNOWN
        percent <= 10 -> CRITICAL
        percent <= 20 -> LOW
        percent <= 40 -> MODERATE
        else -> HEALTHY
    }

    /** Returns a corner badge color only when quota is in warning (<= 20%) or critical (<= 10%). */
    fun badgeColorForPercent(percent: Int?): Color? = when {
        percent == null -> null
        percent <= 10 -> CRITICAL
        percent <= 20 -> LOW
        else -> null
    }
}
