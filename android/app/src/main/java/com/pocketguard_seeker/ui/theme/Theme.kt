package com.pocketguard_seeker.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val PocketGuardColorScheme = darkColorScheme(
    primary = PgColors.TextPrimary,
    onPrimary = PgColors.BgCanvas,
    secondary = PgColors.SeekerMint,
    onSecondary = PgColors.BgCanvas,
    tertiary = PgColors.WatchAmber,
    background = PgColors.BgCanvas,
    onBackground = PgColors.TextPrimary,
    surface = PgColors.Surface,
    onSurface = PgColors.TextPrimary,
    surfaceVariant = PgColors.SurfaceElevated,
    onSurfaceVariant = PgColors.TextSecondary,
    outline = PgColors.Border,
    outlineVariant = PgColors.Divider,
    error = PgColors.CriticalRed,
    onError = PgColors.TextPrimary,
)

@Composable
fun PocketguardSeekerTheme(
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = PocketGuardColorScheme,
        typography = PgTypography,
        content = content,
    )
}
