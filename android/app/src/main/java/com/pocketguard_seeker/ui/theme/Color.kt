package com.pocketguard_seeker.ui.theme

import androidx.compose.ui.graphics.Color
import com.pocketguard_seeker.data.RiskGrade

object PgColors {
    val BgCanvas = Color(0xFF080B0F)
    val Surface = Color(0xFF11161F)
    val SurfaceElevated = Color(0xFF161D29)
    val Border = Color(0xFF1E2736)
    val Divider = Color(0xFF171F2C)

    val TextPrimary = Color(0xFFF1F5F9)
    val TextSecondary = Color(0xFF8B98AB)
    val TextMuted = Color(0xFF5C697C)

    val SafeGreen = Color(0xFF22C55E)
    val SafeBg = Color(0x1A22C55E)

    val WatchAmber = Color(0xFFF59E0B)
    val WatchBg = Color(0x1AF59E0B)

    val CriticalRed = Color(0xFFEF4444)
    val CriticalBg = Color(0x1FEF4444)

    val SeekerMint = Color(0xFF14F195)
    val SeekerMintBg = Color(0x1A14F195)

    fun forGrade(grade: RiskGrade): Color = when (grade) {
        RiskGrade.SAFE -> SafeGreen
        RiskGrade.WATCH, RiskGrade.DEGRADED -> WatchAmber
        RiskGrade.CRITICAL, RiskGrade.ALERT_ACTIVE -> CriticalRed
        RiskGrade.UNKNOWN -> TextSecondary
    }

    fun bgForGrade(grade: RiskGrade): Color = when (grade) {
        RiskGrade.SAFE -> SafeBg
        RiskGrade.WATCH, RiskGrade.DEGRADED -> WatchBg
        RiskGrade.CRITICAL, RiskGrade.ALERT_ACTIVE -> CriticalBg
        RiskGrade.UNKNOWN -> TextSecondary.copy(alpha = 0.10f)
    }
}
