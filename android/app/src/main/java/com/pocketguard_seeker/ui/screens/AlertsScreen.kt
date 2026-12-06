package com.pocketguard_seeker.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import com.pocketguard_seeker.ui.components.CoinGeckoAttributionBar
import com.pocketguard_seeker.ui.components.StatusTag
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
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(PgColors.BgCanvas),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text("Drain Alerts & Exits", style = MaterialTheme.typography.titleLarge)
                    Text(
                        "Real-time SSE monitor · 1-tap MWA USDC exits",
                        style = MaterialTheme.typography.bodySmall,
                        color = PgColors.TextSecondary,
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    StatusTag(
                        label = if (isServiceRunning) streamState.label else "STANDBY",
                        color = if (isServiceRunning && streamState == StreamState.LIVE_SSE) PgColors.SeekerMint else PgColors.WatchAmber,
                    )
                    IconButton(onClick = onRefreshAlerts) {
                        Icon(Icons.Outlined.Refresh, contentDescription = "Refresh", tint = PgColors.TextSecondary, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }

        if (!drillBanner.isNullOrBlank()) {
            item(key = "drill_banner") {
                Text(drillBanner, style = MonoCodeStyle.copy(fontSize = 11.sp, color = PgColors.SeekerMint))
            }
        }

        // Active Guard Rules section
        if (rules.isNotEmpty()) {
            item(key = "rules_card") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(PgColors.Surface)
                        .border(1.dp, PgColors.Border, RoundedCornerShape(10.dp)),
                ) {
                    Text(
                        text = "ARMED GUARD RULES (${rules.size})",
                        modifier = Modifier.padding(12.dp),
                        style = MonoCodeStyle.copy(fontSize = 10.sp, color = PgColors.TextMuted),
                    )
                    HorizontalDivider(color = PgColors.Divider)
                    rules.forEachIndexed { idx, rule ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(rule.symbol, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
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
                        .clip(RoundedCornerShape(10.dp))
                        .background(PgColors.Surface)
                        .border(1.dp, PgColors.Border, RoundedCornerShape(10.dp))
                        .padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(Icons.Outlined.NotificationsActive, contentDescription = null, tint = PgColors.TextMuted, modifier = Modifier.size(32.dp))
                    Text("All Watched Pools Stable", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "No liquidity drain breaches recorded yet. Run a live-quoted Lock-Screen Drain Drill to verify lock-screen alerts and MWA Emergency Exit to USDC.",
                        style = MaterialTheme.typography.bodySmall,
                        color = PgColors.TextSecondary,
                    )
                    Button(
                        onClick = onRunDrainDrill,
                        enabled = !isRunningDrill,
                        shape = RoundedCornerShape(8.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = PgColors.CriticalRed, contentColor = PgColors.TextPrimary),
                    ) {
                        Icon(Icons.Outlined.Bolt, contentDescription = null, modifier = Modifier.size(17.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Run Lock-Screen Drain Drill", fontWeight = FontWeight.Bold)
                    }
                }
            }
        } else {
            items(alerts, key = { it.alertId }) { alert ->
                AlertTimelineCard(
                    alert = alert,
                    onEmergencyExit = { onEmergencyExit(alert) },
                )
            }

            item(key = "drill_again") {
                OutlinedButton(
                    onClick = onRunDrainDrill,
                    enabled = !isRunningDrill,
                    modifier = Modifier.fillMaxWidth().height(42.dp),
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, PgColors.CriticalRed.copy(alpha = 0.5f)),
                ) {
                    Icon(Icons.Outlined.Bolt, contentDescription = null, tint = PgColors.CriticalRed, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Trigger Another Live Drain Drill", color = PgColors.CriticalRed, fontWeight = FontWeight.SemiBold)
                }
            }
        }

        item(key = "attribution") {
            CoinGeckoAttributionBar(
                proofCount = proofs.size,
                onOpenProofs = { onOpenProofs(proofs) },
            )
        }
    }
}

@Composable
private fun AlertTimelineCard(
    alert: GuardAlert,
    onEmergencyExit: () -> Unit,
) {
    val accent = PgColors.forGrade(alert.severity)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(PgColors.Surface)
            .border(1.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                StatusTag(label = alert.severity.name, color = accent)
                if (alert.isTestDrill) {
                    StatusTag(label = "TEST DRILL", color = PgColors.WatchAmber)
                } else {
                    StatusTag(label = "LIVE RULE", color = PgColors.CriticalRed)
                }
                if (alert.deliverySource == "SSE") {
                    StatusTag(label = "LIVE SSE", color = PgColors.SeekerMint)
                }
                Text(alert.symbol, style = MonoCodeStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold, color = PgColors.TextPrimary))
            }
            Text(
                text = Formatters.formatShortTime(alert.createdAt),
                style = MonoCodeStyle.copy(fontSize = 10.sp, color = PgColors.TextMuted),
            )
        }

        Text(
            text = alert.title,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            color = PgColors.TextPrimary,
        )

        if (alert.body.isNotBlank()) {
            Text(
                text = alert.body,
                style = MaterialTheme.typography.bodySmall,
                color = PgColors.TextSecondary,
            )
        }

        val provenanceLine = buildString {
            alert.poolAddress?.takeIf { it.isNotBlank() }?.let {
                append("Pool ${SolanaTxUtils.truncateAddress(it, 4, 4)} · ")
            }
            append("ID ${alert.alertId}")
        }
        Text(
            text = provenanceLine,
            style = MonoCodeStyle.copy(fontSize = 10.sp, color = PgColors.TextMuted),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )

        // Metrics strip (context-aware for liquidity floor, whale sell, drawdown, or drill)
        val (midLabel, midValue, midColor) = when (alert.type) {
            "LIQUIDITY_THRESHOLD_BREACH" -> Triple(
                "FLOOR",
                alert.metrics.thresholdLiquidityUsd?.let { Formatters.formatCompactUsd(it) } ?: "--",
                PgColors.WatchAmber,
            )
            "WHALE_SELL_BREACH" -> Triple(
                "WHALE SELL",
                alert.metrics.whaleSellUsd?.let { Formatters.formatCompactUsd(it) } ?: "--",
                PgColors.CriticalRed,
            )
            else -> {
                val pct = alert.metrics.simulatedDropPct ?: alert.metrics.change5mPct
                Triple(
                    if (alert.isTestDrill) "SIM 5M DRAIN" else "5M CHANGE",
                    pct?.let { Formatters.formatPct(it) } ?: "--",
                    PgColors.CriticalRed,
                )
            }
        }
        val quoteLabel = alert.metrics.quoteOutUsdc
            ?.takeIf { it > 0.0 }
            ?.let { String.format(Locale.US, "$%.2f USDC", it) }
            ?: "Live on tap"

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(6.dp))
                .background(PgColors.BgCanvas)
                .border(1.dp, PgColors.Border, RoundedCornerShape(6.dp))
                .padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            AlertStat("POOL DEPTH", Formatters.formatCompactUsd(alert.metrics.liveLiquidityUsd))
            AlertStat(midLabel, midValue, midColor)
            AlertStat("JUPITER EST.", quoteLabel, PgColors.SafeGreen)
        }

        Button(
            onClick = onEmergencyExit,
            modifier = Modifier.fillMaxWidth().height(42.dp),
            shape = RoundedCornerShape(8.dp),
            colors = ButtonDefaults.buttonColors(containerColor = PgColors.CriticalRed, contentColor = PgColors.TextPrimary),
        ) {
            Icon(Icons.Outlined.SwapHoriz, contentDescription = null, modifier = Modifier.size(17.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Emergency Exit to USDC", fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun AlertStat(label: String, value: String, color: androidx.compose.ui.graphics.Color = PgColors.TextPrimary) {
    Column {
        Text(label, style = MonoCodeStyle.copy(fontSize = 9.sp, color = PgColors.TextMuted))
        Text(value, style = TabularNumberStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = color))
    }
}
