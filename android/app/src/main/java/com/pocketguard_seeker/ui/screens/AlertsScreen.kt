package com.pocketguard_seeker.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pocketguard_seeker.data.ApiProof
import com.pocketguard_seeker.data.Formatters
import com.pocketguard_seeker.data.GuardAlert
import com.pocketguard_seeker.data.GuardRule
import com.pocketguard_seeker.data.PocketGuardConstants
import com.pocketguard_seeker.data.StreamState
import com.pocketguard_seeker.ui.components.PgOutlineButton
import com.pocketguard_seeker.ui.components.PgSolidButton
import com.pocketguard_seeker.ui.components.PinnedAttributionFooter
import com.pocketguard_seeker.ui.components.StatusTag
import com.pocketguard_seeker.ui.components.TokenAvatar
import com.pocketguard_seeker.ui.components.pgAnimateContentSize
import com.pocketguard_seeker.ui.components.pgClickable
import com.pocketguard_seeker.ui.theme.MonoCodeStyle
import com.pocketguard_seeker.ui.theme.PgColors
import com.pocketguard_seeker.ui.theme.TabularNumberStyle
import com.pocketguard_seeker.wallet.SolanaTxUtils
import java.util.Locale

private enum class AlertFilter(val label: String) {
    ALL("All"),
    LIVE_RULES("Live Rules"),
    DRILLS("Drills"),
}

@Composable
fun AlertsScreen(
    alerts: List<GuardAlert>,
    rules: List<GuardRule>,
    tokenImageByMint: Map<String, String>,
    isServiceRunning: Boolean,
    streamState: StreamState,
    isRunningDrill: Boolean,
    drillBanner: String?,
    proofs: List<ApiProof>,
    onRunDrainDrill: () -> Unit,
    onRefreshAlerts: () -> Unit,
    onDeleteRule: (GuardRule) -> Unit,
    onEmergencyExit: (GuardAlert) -> Unit,
    onOpenProofs: (List<ApiProof>) -> Unit,
) {
    var filter by remember { mutableStateOf(AlertFilter.ALL) }
    val liveCount = remember(alerts) { alerts.count { !it.isTestDrill } }
    val drillCount = remember(alerts) { alerts.count { it.isTestDrill } }
    val filteredAlerts = remember(alerts, filter) {
        when (filter) {
            AlertFilter.ALL -> alerts
            AlertFilter.LIVE_RULES -> alerts.filter { !it.isTestDrill }
            AlertFilter.DRILLS -> alerts.filter { it.isTestDrill }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(PgColors.BgCanvas),
    ) {
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // 1. Header
            item(key = "header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Drain Alerts", style = MaterialTheme.typography.titleLarge, color = PgColors.TextPrimary)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            val dotColor = if (isServiceRunning && streamState == StreamState.LIVE_SSE) {
                                PgColors.SeekerMint
                            } else {
                                PgColors.WatchAmber
                            }
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(dotColor),
                            )
                            val streamLabel = if (streamState == StreamState.LIVE_SSE) "Live SSE" else streamState.label
                            Text(
                                text = if (isServiceRunning) "$streamLabel · 1-tap MWA USDC exits" else "Standby · 1-tap MWA USDC exits",
                                style = MaterialTheme.typography.bodySmall,
                                color = PgColors.TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    IconButton(onClick = onRefreshAlerts) {
                        Icon(Icons.Outlined.Refresh, contentDescription = "Refresh", tint = PgColors.TextSecondary, modifier = Modifier.size(18.dp))
                    }
                }
            }

            // 2. Top Filter Capsules (All / Live Rules / Drills)
            item(key = "alert_filters") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        AlertFilter.entries.forEach { tab ->
                            val selected = filter == tab
                            val count = when (tab) {
                                AlertFilter.ALL -> alerts.size
                                AlertFilter.LIVE_RULES -> liveCount
                                AlertFilter.DRILLS -> drillCount
                            }
                            val text = if (count > 0) "${tab.label} ($count)" else tab.label
                            Surface(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .pgClickable(targetScale = 0.96f) { filter = tab },
                                color = if (selected) PgColors.SurfaceElevated else PgColors.BgCanvas,
                                shape = RoundedCornerShape(6.dp),
                                border = BorderStroke(1.dp, if (selected) PgColors.BorderStrong else PgColors.Border),
                            ) {
                                Text(
                                    text = text,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        color = if (selected) PgColors.TextPrimary else PgColors.TextSecondary,
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                    ),
                                )
                            }
                        }
                    }
                }
            }

            if (!drillBanner.isNullOrBlank()) {
                item(key = "drill_banner") {
                    Text(drillBanner, style = MonoCodeStyle.copy(fontSize = 10.5.sp, color = PgColors.SeekerMintText))
                }
            }

            // 3. Armed Guard Rules section (flat hairline container)
            if (rules.isNotEmpty()) {
                item(key = "rules_card") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .pgAnimateContentSize()
                            .clip(RoundedCornerShape(12.dp))
                            .background(PgColors.Surface)
                            .border(1.dp, PgColors.Border, RoundedCornerShape(12.dp)),
                    ) {
                        Text(
                            text = "Armed Guard Rules (${rules.size})",
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.sp, color = PgColors.TextSecondary),
                        )
                        HorizontalDivider(color = PgColors.Divider)
                        rules.forEachIndexed { idx, rule ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 9.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Row(
                                    modifier = Modifier.weight(1f),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(9.dp),
                                ) {
                                    TokenAvatar(
                                        symbol = rule.symbol,
                                        imageUrl = tokenImageByMint[rule.tokenMint],
                                        mint = rule.tokenMint,
                                        isSeekerNative = rule.tokenMint == PocketGuardConstants.SKR_MINT,
                                        size = 28.dp,
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(rule.symbol, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold))
                                        Text(
                                            text = "Floor ${Formatters.formatCompactUsd(rule.minLiquidityUsd)} · Drop >${rule.maxDrop5mPct}% · Whale >${Formatters.formatCompactUsd(rule.maxWhaleSellUsd)}",
                                            style = MonoCodeStyle.copy(fontSize = 10.sp, color = PgColors.TextSecondary),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = { onDeleteRule(rule) },
                                    modifier = Modifier.size(34.dp),
                                ) {
                                    Icon(Icons.Outlined.DeleteOutline, contentDescription = "Remove", tint = PgColors.TextMuted, modifier = Modifier.size(17.dp))
                                }
                            }
                            if (idx < rules.lastIndex) {
                                HorizontalDivider(color = PgColors.Divider)
                            }
                        }
                    }
                }
            }

            // 4. Empty state or Filtered Security Response Timeline
            if (filteredAlerts.isEmpty()) {
                item(key = "empty_alerts") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(PgColors.Surface)
                            .border(1.dp, PgColors.Border, RoundedCornerShape(12.dp))
                            .padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(Icons.Outlined.NotificationsActive, contentDescription = null, tint = PgColors.TextMuted, modifier = Modifier.size(26.dp))
                        Text(
                            text = when (filter) {
                                AlertFilter.ALL -> "All Watched Pools Stable"
                                AlertFilter.LIVE_RULES -> "No Live Rule Breaches"
                                AlertFilter.DRILLS -> "No Drills Logged Yet"
                            },
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Text(
                            text = when (filter) {
                                AlertFilter.LIVE_RULES -> "Your armed liquidity, 5m drop, and whale sell thresholds have not been breached."
                                else -> "Run a live-quoted drill to verify lock-screen notifications and MWA exit signing."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = PgColors.TextSecondary,
                        )
                        PgSolidButton(
                            onClick = onRunDrainDrill,
                            enabled = !isRunningDrill,
                            containerColor = PgColors.CriticalRed,
                            contentColor = PgColors.TextPrimary,
                            modifier = Modifier.height(40.dp),
                        ) {
                            Icon(Icons.Outlined.Bolt, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Run Lock-Screen Drain Drill", fontWeight = FontWeight.SemiBold, fontSize = 12.5.sp)
                        }
                    }
                }
            } else {
                itemsIndexed(filteredAlerts, key = { _, a -> a.alertId }) { index, alert ->
                    val resolvedImage = alert.imageUrl ?: tokenImageByMint[alert.tokenMint]
                    AlertTimelineCard(
                        alert = alert,
                        imageUrl = resolvedImage,
                        isPrimaryFocus = index == 0,
                        onEmergencyExit = { onEmergencyExit(alert) },
                    )
                }

                item(key = "drill_again") {
                    PgOutlineButton(
                        onClick = onRunDrainDrill,
                        enabled = !isRunningDrill,
                        modifier = Modifier.fillMaxWidth().height(40.dp),
                        borderColor = PgColors.Border,
                    ) {
                        Icon(Icons.Outlined.Bolt, contentDescription = null, tint = PgColors.TextSecondary, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Run Another Drain Drill", color = PgColors.TextPrimary, fontWeight = FontWeight.Medium, fontSize = 12.5.sp)
                    }
                }
            }
        }

        PinnedAttributionFooter(
            proofCount = proofs.size,
            onOpenProofs = { onOpenProofs(proofs) },
        )
    }
}

@Composable
private fun AlertTimelineCard(
    alert: GuardAlert,
    imageUrl: String?,
    isPrimaryFocus: Boolean,
    onEmergencyExit: () -> Unit,
) {
    val isLiveRule = !alert.isTestDrill
    val severityAccent = if (isLiveRule) PgColors.CriticalRed else PgColors.WatchAmber
    val borderColor = if (isLiveRule && isPrimaryFocus) PgColors.CriticalRed.copy(alpha = 0.36f) else PgColors.Border

    val (midLabel, midValue, midColor) = when (alert.type) {
        "LIQUIDITY_THRESHOLD_BREACH" -> Triple(
            "Floor",
            alert.metrics.thresholdLiquidityUsd?.let { Formatters.formatCompactUsd(it) } ?: "--",
            PgColors.WatchAmber,
        )
        "WHALE_SELL_BREACH" -> Triple(
            "Whale sell",
            alert.metrics.whaleSellUsd?.let { Formatters.formatCompactUsd(it) } ?: "--",
            PgColors.CriticalRed,
        )
        else -> {
            val pct = alert.metrics.simulatedDropPct ?: alert.metrics.change5mPct
            Triple(
                if (alert.isTestDrill) "Sim drain" else "5m drop",
                pct?.let { Formatters.formatPct(it) } ?: "--",
                PgColors.CriticalRed,
            )
        }
    }
    val quoteLabel = alert.metrics.quoteOutUsdc
        ?.takeIf { it > 0.0 }
        ?.let { String.format(Locale.US, "$%.2f USDC", it) }
        ?: "Live on tap"

    val poolShort = alert.poolAddress?.takeIf { it.isNotBlank() }?.let { SolanaTxUtils.truncateAddress(it, 4, 4) }
    val bodyHasPool = poolShort != null && (
        alert.body.contains(poolShort, ignoreCase = true) ||
            alert.body.contains("Pool ", ignoreCase = true)
        )
    val provenanceLine = buildString {
        if (alert.deliverySource == "SSE") append("Live SSE · ")
        if (poolShort != null && !bodyHasPool) append("Pool $poolShort · ")
        append("ID ${alert.alertId}")
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .clip(RoundedCornerShape(12.dp))
            .background(PgColors.Surface)
            .border(1.dp, borderColor, RoundedCornerShape(12.dp)),
    ) {
        // Slim left severity indicator bar (security timeline visual anchor)
        Box(
            modifier = Modifier
                .padding(start = 8.dp, top = 12.dp, bottom = 12.dp)
                .width(3.dp)
                .fillMaxHeight()
                .clip(RoundedCornerShape(2.dp))
                .background(severityAccent.copy(alpha = if (isPrimaryFocus) 0.92f else 0.55f)),
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .padding(start = 10.dp, end = 14.dp, top = 12.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp),
        ) {
            // Row 1: Real Token Avatar + Symbol + Single Severity Tag + Timestamp
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f),
                ) {
                    TokenAvatar(
                        symbol = alert.symbol,
                        imageUrl = imageUrl,
                        mint = alert.tokenMint,
                        isSeekerNative = alert.tokenMint == PocketGuardConstants.SKR_MINT,
                        size = 28.dp,
                    )
                    Text(
                        text = alert.symbol,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = PgColors.TextPrimary,
                        maxLines = 1,
                    )
                    StatusTag(
                        label = if (alert.isTestDrill) "TEST DRILL" else "LIVE RULE",
                        color = severityAccent,
                    )
                }
                Text(
                    text = Formatters.formatShortTime(alert.createdAt),
                    style = MonoCodeStyle.copy(fontSize = 10.sp, color = PgColors.TextMuted),
                )
            }

            // Title & concise body
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = alert.title,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = if (isPrimaryFocus) 15.sp else 14.sp,
                        fontWeight = FontWeight.SemiBold,
                    ),
                    color = PgColors.TextPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (alert.body.isNotBlank()) {
                    Text(
                        text = alert.body,
                        style = MaterialTheme.typography.bodySmall,
                        color = PgColors.TextSecondary,
                        maxLines = if (isPrimaryFocus) 3 else 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            HorizontalDivider(color = PgColors.Divider, thickness = 1.dp)

            // Structured 2-line metrics summary:
            // Line 1: Depth | Breach metric | Jupiter est.
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                AlertStat("Pool depth", Formatters.formatCompactUsd(alert.metrics.liveLiquidityUsd))
                AlertStat(midLabel, midValue, midColor)
                AlertStat("Jupiter est.", quoteLabel, PgColors.TextPrimary)
            }

            // Line 2: Provenance + Action (solid CTA ONLY on newest alert; compact secondary link on history)
            if (isPrimaryFocus) {
                Text(
                    text = provenanceLine,
                    style = MonoCodeStyle.copy(fontSize = 9.5.sp, color = PgColors.TextMuted),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                PgSolidButton(
                    onClick = onEmergencyExit,
                    modifier = Modifier.fillMaxWidth().height(40.dp),
                    containerColor = PgColors.CriticalRed,
                    contentColor = PgColors.TextPrimary,
                ) {
                    Icon(Icons.Outlined.SwapHoriz, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Emergency Exit to USDC", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = provenanceLine,
                        modifier = Modifier.weight(1f),
                        style = MonoCodeStyle.copy(fontSize = 9.5.sp, color = PgColors.TextMuted),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Surface(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .pgClickable(targetScale = 0.96f, onClick = onEmergencyExit),
                        color = PgColors.SurfaceElevated,
                        shape = RoundedCornerShape(6.dp),
                        border = BorderStroke(1.dp, PgColors.BorderStrong),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(Icons.Outlined.SwapHoriz, contentDescription = null, tint = PgColors.TextSecondary, modifier = Modifier.size(13.dp))
                            Text(
                                text = "Exit USDC",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = PgColors.TextPrimary,
                                ),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AlertStat(label: String, value: String, color: androidx.compose.ui.graphics.Color = PgColors.TextPrimary) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, style = MaterialTheme.typography.labelMedium.copy(fontSize = 10.sp), color = PgColors.TextMuted)
        Text(value, style = TabularNumberStyle.copy(fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = color))
    }
}
