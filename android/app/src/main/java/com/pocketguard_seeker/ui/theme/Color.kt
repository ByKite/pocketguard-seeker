package com.pocketguard_seeker.ui.theme

import androidx.compose.ui.graphics.Color
import com.pocketguard_seeker.data.RiskGrade

/**
 * PocketGuard Operate-mode 90/9/1 color system.
 * 90% neutral charcoal canvas & surfaces, 9% structural typography & 1dp hairlines,
 * <=1% restrained semantic accents reserved for real anomalies and primary emergency actions.
 */
object PgColors {
    val BgCanvas = Color(0xFF090B0E)
    val Surface = Color(0xFF111419)
    val SurfaceElevated = Color(0xFF181C23)
    val SurfaceSubtle = Color(0xFF0D1014)
    val Border = Color(0xFF21262F)
    val BorderStrong = Color(0xFF303744)
    val Divider = Color(0xFF1A1E26)

    val TextPrimary = Color(0xFFF3F5F7)
    val TextSecondary = Color(0xFF949EA9)
    val TextMuted = Color(0xFF626C78)

    val SafeGreen = Color(0xFF22C55E)
    val SafeBg = Color(0x1422C55E)

    val WatchAmber = Color(0xFFF59E0B)
    val WatchBg = Color(0x17F59E0B)

    val CriticalRed = Color(0xFFEF4444)
    val CriticalBg = Color(0x1AEF4444)
    val CriticalSurface = Color(0xFF1A1114)

    // Restrained Signal Emerald aligned with the web console DESIGN.md
    val SeekerMint = Color(0xFF10B981)
    val SeekerMintText = Color(0xFF34D399)
    val SeekerMintBg = Color(0x1410B981)

    fun forGrade(grade: RiskGrade): Color = when (grade) {
        RiskGrade.SAFE -> SafeGreen
        RiskGrade.WATCH, RiskGrade.DEGRADED -> WatchAmber
        RiskGrade.CRITICAL, RiskGrade.ALERT_ACTIVE -> CriticalRed
        RiskGrade.UNKNOWN -> TextSecondary
    }

    /**
     * 90/9/1 quiet variant: healthy/normal states recede into neutral gray so
     * WATCH and CRITICAL anomalies stand out immediately during scanning.
     */
    fun quietForGrade(grade: RiskGrade): Color = when (grade) {
        RiskGrade.SAFE, RiskGrade.UNKNOWN -> TextSecondary
        RiskGrade.WATCH, RiskGrade.DEGRADED -> WatchAmber
        RiskGrade.CRITICAL, RiskGrade.ALERT_ACTIVE -> CriticalRed
    }

    fun bgForGrade(grade: RiskGrade): Color = when (grade) {
        RiskGrade.SAFE -> SafeBg
        RiskGrade.WATCH, RiskGrade.DEGRADED -> WatchBg
        RiskGrade.CRITICAL, RiskGrade.ALERT_ACTIVE -> CriticalBg
        RiskGrade.UNKNOWN -> SurfaceElevated
    }
}
