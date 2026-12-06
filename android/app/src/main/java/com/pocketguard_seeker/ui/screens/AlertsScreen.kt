package com.pocketguard_seeker.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import com.pocketguard_seeker.data.StreamState
import com.pocketguard_seeker.ui.components.PgOutlineButton
import com.pocketguard_seeker.ui.components.PgSolidButton
import com.pocketguard_seeker.ui.components.PinnedAttributionFooter
import com.pocketguard_seeker.ui.components.StatusTag
import com.pocketguard_seeker.ui.components.pgAnimateContentSize
import com.pocketguard_seeker.ui.theme.MonoCodeStyle
import com.pocketguard_seeker.ui.theme.PgColors
import com.pocketguard_seeker.ui.theme.TabularNumberStyle
import com.pocketguard_seeker.wallet.SolanaTxUtils
import java.util.Locale

@Composable
fun AlertsScreen(
    alerts: List<GuardAlert>,
    rules: List<GuardRule>,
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
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(PgColors.BgCanvas),
    ) {
    LazyColumn(
        modifier = Modifier
            .weight(1f)
            .fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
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

        if (!drillBanner.isNullOrBlank()) {
            item(key = "drill_banner") {
                Text(drillBanner, style = MonoCodeStyle.copy(fontSize = 11.sp, color = PgColors.SeekerMintText))
            }
        }

        // Armed Guard Rules section (flat hairline container)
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
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
                        style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.sp, color = PgColors.TextSecondary),
                    )
                    HorizontalDivider(color = PgColors.Divider)
                    rules.forEachIndexed { idx, rule ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(rule.symbol, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold))
                                Text(
                                    text = "Floor ${Formatters.formatCompactUsd(rule.minLiquidityUsd)} · Drop >${rule.maxDrop5mPct}% · Whale >${Formatters.formatCompactUsd(rule.maxWhaleSellUsd)}",
                                    style = MonoCodeStyle.copy(fontSize = 10.sp, color = PgColors.TextSecondary),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            IconButton(onClick = { onDeleteRule(rule) }) {
                                Icon(Icons.Outlined.DeleteOutline, contentDescription = "Remove", tint = PgColors.TextMuted, modifier = Modifier.size(18.dp))
                            }
                        }
                        if (idx < rules.lastIndex) {
                            HorizontalDivider(color = PgColors.Divider)
                        }
                    }
                }
            }
        }

        // Empty state or Alert Feed
        if (alerts.isEmpty()) {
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
                    Icon(Icons.Outlined.NotificationsActive, contentDescription = null, tint = PgColors.TextMuted, modifier = Modifier.size(28.dp))
                    Text("All Watched Pools Stable", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "No liquidity drain breaches recorded yet. Run a live-quoted drill to verify lock-screen notifications and MWA exit signing.",
                        style = MaterialTheme.typography.bodySmall,
                        color = PgColors.TextSecondary,
                    )
                    PgSolidButton(
                        onClick = onRunDrainDrill,
                        enabled = !isRunningDrill,
                        containerColor = PgColors.CriticalRed,
                        contentColor = PgColors.TextPrimary,
                        modifier = Modifier.height(42.dp),
                    ) {
                        Icon(Icons.Outlined.Bolt, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Run Lock-Screen Drain Drill", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        } else {
            itemsIndexed(alerts, key = { _, a -> a.alertId }) { index, alert ->
                AlertTimelineCard(
                    alert = alert,
                    isPrimaryFocus = index == 0,
                    onEmergencyExit = { onEmergencyExit(alert) },
                )
            }

            item(key = "drill_again") {
                PgOutlineButton(
                    onClick = onRunDrainDrill,
                    enabled = !isRunningDrill,
                    modifier = Modifier.fillMaxWidth().height(42.dp),
                    borderColor = PgColors.Border,
                ) {
                    Icon(Icons.Outlined.Bolt, contentDescription = null, tint = PgColors.TextSecondary, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Run Another Drain Drill", color = PgColors.TextPrimary, fontWeight = FontWeight.Medium)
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
    isPrimaryFocus: Boolean,
    onEmergencyExit: () -> Unit,
) {
    val isLiveRule = !alert.isTestDrill
    val borderColor = if (isLiveRule && isPrimaryFocus) PgColors.CriticalRed.copy(alpha = 0.36f) else PgColors.Border

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(PgColors.Surface)
            .border(1.dp, borderColor, RoundedCornerShape(12.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // Consolidated single semantic tag + neutral inline metadata (replaces 3 competing colored pills)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(7.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f),
            ) {
                StatusTag(
                    label = if (alert.isTestDrill) "TEST DRILL" else "LIVE RULE",
                    color = if (alert.isTestDrill) PgColors.WatchAmber else PgColors.CriticalRed,
                )
                val deliverySuffix = if (alert.deliverySource == "SSE") " · Live SSE" else ""
                Text(
                    text = "${alert.symbol}$deliverySuffix",
                    style = MonoCodeStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = PgColors.TextPrimary),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                text = Formatters.formatShortTime(alert.createdAt),
                style = MonoCodeStyle.copy(fontSize = 10.sp, color = PgColors.TextMuted),
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = alert.title,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = PgColors.TextPrimary,
            )
            if (alert.body.isNotBlank()) {
                Text(
                    text = alert.body,
                    style = MaterialTheme.typography.bodySmall,
                    color = PgColors.TextSecondary,
                )
            }
            val poolShort = alert.poolAddress?.takeIf { it.isNotBlank() }?.let { SolanaTxUtils.truncateAddress(it, 4, 4) }
            val bodyHasPool = poolShort != null && (
                alert.body.contains(poolShort, ignoreCase = true) ||
                    alert.body.contains("Pool ", ignoreCase = true)
                )
            val provenanceLine = buildString {
                if (poolShort != null && !bodyHasPool) {
                    append("Pool $poolShort · ")
                }
                append("ID ${alert.alertId}")
            }
            Text(
                text = provenanceLine,
                style = MonoCodeStyle.copy(fontSize = 10.sp, color = PgColors.TextMuted),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        // Flat hairline metrics row (eliminates nested card-inside-card box)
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
                    if (alert.isTestDrill) "Sim 5m drain" else "5m change",
                    pct?.let { Formatters.formatPct(it) } ?: "--",
                    PgColors.CriticalRed,
                )
            }
        }
        val quoteLabel = alert.metrics.quoteOutUsdc
            ?.takeIf { it > 0.0 }
            ?.let { String.format(Locale.US, "$%.2f USDC", it) }
            ?: "Live on tap"

        HorizontalDivider(color = PgColors.Divider, thickness = 1.dp)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            AlertStat("Pool depth", Formatters.formatCompactUsd(alert.metrics.liveLiquidityUsd))
            AlertStat(midLabel, midValue, midColor)
            AlertStat("Jupiter est.", quoteLabel, PgColors.TextPrimary)
        }

        // Single solid high-contrast CTA for top active alert; quiet outline button for older history
        if (isPrimaryFocus) {
            PgSolidButton(
                onClick = onEmergencyExit,
                modifier = Modifier.fillMaxWidth().height(42.dp),
                containerColor = PgColors.CriticalRed,
                contentColor = PgColors.TextPrimary,
            ) {
                Icon(Icons.Outlined.SwapHoriz, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Emergency Exit to USDC", fontWeight = FontWeight.SemiBold)
            }
        } else {
            PgOutlineButton(
                onClick = onEmergencyExit,
                modifier = Modifier.fillMaxWidth().height(40.dp),
                borderColor = PgColors.BorderStrong,
            ) {
                Icon(Icons.Outlined.SwapHoriz, contentDescription = null, tint = PgColors.TextSecondary, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Emergency Exit to USDC", color = PgColors.TextPrimary, fontWeight = FontWeight.Medium)
            }
        }
    }
}

@Composable
private fun AlertStat(label: String, value: String, color: androidx.compose.ui.graphics.Color = PgColors.TextPrimary) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = PgColors.TextMuted)
        Text(value, style = TabularNumberStyle.copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = color))
    }
}
