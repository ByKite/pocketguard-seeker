package com.pocketguard_seeker.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pocketguard_seeker.data.ApiProof
import com.pocketguard_seeker.data.AuditFinding
import com.pocketguard_seeker.data.Formatters
import com.pocketguard_seeker.data.GuardRule
import com.pocketguard_seeker.data.OhlcvCandle
import com.pocketguard_seeker.data.RiskGrade
import com.pocketguard_seeker.data.TokenAudit
import com.pocketguard_seeker.ui.components.OhlcvChartCanvas
import com.pocketguard_seeker.ui.components.PgOutlineButton
import com.pocketguard_seeker.ui.components.PgSolidButton
import com.pocketguard_seeker.ui.components.PinnedAttributionFooter
import com.pocketguard_seeker.ui.components.RiskScoreRing
import com.pocketguard_seeker.ui.components.StatusTag
import com.pocketguard_seeker.ui.components.TokenAvatar
import com.pocketguard_seeker.ui.components.pgClickable
import com.pocketguard_seeker.ui.theme.MonoCodeStyle
import com.pocketguard_seeker.ui.theme.PgColors
import com.pocketguard_seeker.ui.theme.TabularNumberStyle
import com.pocketguard_seeker.wallet.SolanaTxUtils
import java.util.Locale

data class TokenDetailUiState(
    val mint: String,
    val isLoading: Boolean = true,
    val audit: TokenAudit? = null,
    val candles: List<OhlcvCandle> = emptyList(),
    val proofs: List<ApiProof> = emptyList(),
    val error: String? = null,
)

@Composable
fun TokenDetailScreen(
    state: TokenDetailUiState,
    existingRule: GuardRule?,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onConfigureRule: (TokenAudit) -> Unit,
    onOpenExit: (TokenAudit) -> Unit,
    onOpenProofs: (List<ApiProof>) -> Unit,
) {
    val context = LocalContext.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(PgColors.BgCanvas),
    ) {
        // Top App Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back", tint = PgColors.TextPrimary)
                }
                Column {
                    Text(
                        text = state.audit?.let { "${it.symbol} Risk Audit" } ?: "Token Risk Audit",
                        style = MaterialTheme.typography.titleMedium,
                        color = PgColors.TextPrimary,
                    )
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .pgClickable(targetScale = 0.97f, haptic = false) {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                cm.setPrimaryClip(ClipData.newPlainText("Mint", state.mint))
                                Toast.makeText(context, "Mint copied", Toast.LENGTH_SHORT).show()
                            }
                            .padding(vertical = 1.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = SolanaTxUtils.truncateAddress(state.mint, 6, 6),
                            style = MonoCodeStyle.copy(fontSize = 11.sp, color = PgColors.TextSecondary),
                        )
                        Icon(Icons.Outlined.ContentCopy, contentDescription = "Copy", tint = PgColors.TextMuted, modifier = Modifier.size(11.dp))
                    }
                }
            }
        }

        if (state.isLoading && state.audit == null) {
            Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    CircularProgressIndicator(color = PgColors.TextSecondary, strokeWidth = 2.dp, modifier = Modifier.size(22.dp))
                    Text("Auditing CoinGecko pools and Solana RPC authorities…", style = MaterialTheme.typography.bodySmall, color = PgColors.TextSecondary)
                }
            }
            return
        }

        val audit = state.audit
        if (audit == null) {
            Box(modifier = Modifier.weight(1f).fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(state.error ?: "Unable to load token audit.", style = MaterialTheme.typography.bodyMedium, color = PgColors.CriticalRed)
                    PgOutlineButton(onClick = onRetry, modifier = Modifier.height(38.dp)) {
                        Text("Retry", fontSize = 13.sp)
                    }
                }
            }
            return
        }

        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Unified Hero Price + Score Ring + Integrated Verdict Footer (eliminates redundant red alert box)
            item(key = "hero") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(PgColors.Surface)
                        .border(1.dp, PgColors.Border, RoundedCornerShape(12.dp)),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TokenAvatar(symbol = audit.symbol, imageUrl = audit.imageUrl, isSeekerNative = audit.isSeekerNative, size = 34.dp)
                                Column {
                                    Text(audit.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    val dexSuffix = audit.primaryPool?.dex?.takeIf { it.isNotBlank() }?.let {
                                        " · ${Formatters.formatDexName(it)}"
                                    }.orEmpty()
                                    Text(
                                        "${audit.primaryPool?.pairLabel ?: audit.symbol}$dexSuffix · ${audit.poolsCount} pools",
                                        style = MonoCodeStyle.copy(fontSize = 10.sp, color = PgColors.TextMuted),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = Formatters.formatPrice(audit.priceUsd),
                                style = TabularNumberStyle.copy(fontSize = 24.sp, fontWeight = FontWeight.Bold, color = PgColors.TextPrimary),
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                DeltaPill("5m", audit.change5mPct)
                                DeltaPill("1h", audit.change1hPct)
                                DeltaPill("24h", audit.change24hPct)
                            }
                        }
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            RiskScoreRing(score = audit.riskScore, grade = audit.riskGrade, size = 82.dp)
                            Text(
                                text = "4-Point Audit",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 9.5.sp,
                                    color = PgColors.TextMuted,
                                ),
                            )
                        }
                    }

                    if (audit.recommendedAction.isNotBlank()) {
                        HorizontalDivider(color = PgColors.Divider, thickness = 1.dp)
                        val dotColor = PgColors.quietForGrade(audit.riskGrade)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .padding(top = 5.dp)
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(dotColor),
                            )
                            Text(
                                text = audit.recommendedAction,
                                style = MaterialTheme.typography.bodySmall,
                                color = PgColors.TextSecondary,
                            )
                        }
                    }
                }
            }

            // Native Canvas OHLCV Chart
            item(key = "ohlcv") {
                OhlcvChartCanvas(candles = state.candles)
            }

            // Consolidated 2x2 Hairline Audit Matrix (single clean container, semantic tags only on anomalies)
            item(key = "dimensions") {
                AuditDimensionsGrid(audit = audit)
            }

            // Findings breakdown
            if (audit.findings.isNotEmpty()) {
                item(key = "findings") {
                    AuditFindingsPanel(findings = audit.findings)
                }
            }

            // Top Holders preview
            if (audit.holders.topHolders.isNotEmpty()) {
                item(key = "holders") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(PgColors.Surface)
                            .border(1.dp, PgColors.Border, RoundedCornerShape(12.dp)),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 11.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("Top Holders", style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.sp, color = PgColors.TextSecondary))
                            Text(
                                audit.holders.top10Pct?.let {
                                    "Top 10 · ${String.format(Locale.US, "%.1f%%", it)}"
                                } ?: "Top 10 · --",
                                style = MonoCodeStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.Medium, color = PgColors.TextPrimary),
                            )
                        }
                        HorizontalDivider(color = PgColors.Divider)
                        audit.holders.topHolders.take(5).forEachIndexed { idx, holder ->
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "#${holder.rank}  ${holder.label ?: SolanaTxUtils.truncateAddress(holder.address, 6, 4)}",
                                    style = MonoCodeStyle.copy(fontSize = 11.sp, color = PgColors.TextSecondary),
                                )
                                Text(
                                    text = String.format(Locale.US, "%.2f%%", holder.percentage),
                                    style = TabularNumberStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = PgColors.TextPrimary),
                                )
                            }
                            if (idx < minOf(4, audit.holders.topHolders.lastIndex)) {
                                HorizontalDivider(color = PgColors.Divider)
                            }
                        }
                    }
                }
            }
        }

        // Pinned CoinGecko attribution strip + Dual Action Footer
        PinnedAttributionFooter(
            proofCount = state.proofs.size,
            onOpenProofs = { onOpenProofs(state.proofs) },
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(PgColors.BgCanvas)
                .padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            PgOutlineButton(
                onClick = { onConfigureRule(audit) },
                modifier = Modifier.weight(1f).height(44.dp),
                borderColor = PgColors.BorderStrong,
                contentPadding = PaddingValues(horizontal = 10.dp),
            ) {
                Icon(Icons.Outlined.Shield, contentDescription = null, tint = PgColors.TextSecondary, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (existingRule != null) "Edit Guard" else "Add Guard",
                    color = PgColors.TextPrimary,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                )
            }
            val isUrgent = audit.riskGrade == RiskGrade.CRITICAL || audit.riskGrade == RiskGrade.ALERT_ACTIVE
            PgSolidButton(
                onClick = { onOpenExit(audit) },
                modifier = Modifier.weight(1f).height(44.dp),
                containerColor = if (isUrgent) PgColors.CriticalRed else PgColors.TextPrimary,
                contentColor = if (isUrgent) PgColors.TextPrimary else PgColors.BgCanvas,
                contentPadding = PaddingValues(horizontal = 10.dp),
            ) {
                Icon(Icons.Outlined.SwapHoriz, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Swap via MWA", fontWeight = FontWeight.SemiBold, maxLines = 1)
            }
        }
    }
}

@Composable
fun AuditDimensionsGrid(audit: TokenAudit) {
    val top10Pct = audit.holders.top10Pct
    val holdersAvailable = audit.holders.available && top10Pct != null
    val authAvailable = audit.authorities.available
    val authGrade = when {
        !authAvailable -> RiskGrade.UNKNOWN
        audit.authorities.isMintRevoked && audit.authorities.isFreezeRevoked -> RiskGrade.SAFE
        audit.authorities.isFreezeRevoked -> RiskGrade.WATCH
        else -> RiskGrade.CRITICAL
    }
    val sellRatio = audit.flow.sellVolumeRatio
    val flowAvailable = audit.flow.available && sellRatio != null
    val sellPct = (sellRatio ?: 0.0) * 100.0

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(PgColors.Surface)
            .border(1.dp, PgColors.Border, RoundedCornerShape(12.dp)),
    ) {
        Row(modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
            DimensionCell(
                title = "Pool depth",
                value = Formatters.formatCompactUsd(audit.liquidityUsd),
                sub = "24h vol ${Formatters.formatCompactUsd(audit.volume24hUsd)}",
                grade = when {
                    audit.liquidityUsd >= 150_000 -> RiskGrade.SAFE
                    audit.liquidityUsd >= 25_000 -> RiskGrade.WATCH
                    else -> RiskGrade.CRITICAL
                },
                modifier = Modifier.weight(1f),
            )
            Box(
                modifier = Modifier
                    .width(1.dp)
                    .fillMaxHeight()
                    .background(PgColors.Divider),
            )
            DimensionCell(
                title = "Top-10 holders",
                value = if (holdersAvailable) String.format(Locale.US, "%.1f%%", top10Pct) else "Unavailable",
                sub = if (holdersAvailable) {
                    "Top 1 · ${audit.holders.top1Pct?.let { String.format(Locale.US, "%.1f%%", it) } ?: "--"}"
                } else {
                    "Distribution unverified"
                },
                grade = when {
                    !holdersAvailable -> RiskGrade.UNKNOWN
                    top10Pct <= 35.0 -> RiskGrade.SAFE
                    top10Pct <= 65.0 -> RiskGrade.WATCH
                    else -> RiskGrade.CRITICAL
                },
                modifier = Modifier.weight(1f),
            )
        }
        HorizontalDivider(color = PgColors.Divider, thickness = 1.dp)
        Row(modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
            DimensionCell(
                title = "RPC authorities",
                value = when {
                    !authAvailable -> "Unverified"
                    audit.authorities.isFreezeRevoked -> "Freeze off"
                    else -> "Freeze ON"
                },
                sub = if (authAvailable) {
                    (if (audit.authorities.isMintRevoked) "Mint revoked" else "Mint active") + " · ${audit.authorities.tokenProgram}"
                } else {
                    "Authority check unavailable"
                },
                grade = authGrade,
                modifier = Modifier.weight(1f),
            )
            Box(
                modifier = Modifier
                    .width(1.dp)
                    .fillMaxHeight()
                    .background(PgColors.Divider),
            )
            DimensionCell(
                title = "Sell pressure",
                value = if (flowAvailable) String.format(Locale.US, "%.0f%% sells", sellPct) else "Unavailable",
                sub = if (flowAvailable) {
                    "${audit.flow.recentBuys}B / ${audit.flow.recentSells}S · Max ${Formatters.formatCompactUsd(audit.flow.largestSellUsd)}"
                } else {
                    "Recent trade flow unverified"
                },
                grade = when {
                    !flowAvailable -> RiskGrade.UNKNOWN
                    sellPct <= 58.0 -> RiskGrade.SAFE
                    sellPct <= 72.0 -> RiskGrade.WATCH
                    else -> RiskGrade.CRITICAL
                },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun DimensionCell(
    title: String,
    value: String,
    sub: String,
    grade: RiskGrade,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.padding(13.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                color = PgColors.TextMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Spacer(modifier = Modifier.width(6.dp))
            when (grade) {
                RiskGrade.SAFE -> Text(
                    text = "Safe",
                    style = MaterialTheme.typography.labelMedium.copy(fontSize = 10.sp, color = PgColors.TextSecondary),
                )
                RiskGrade.UNKNOWN -> Text(
                    text = "N/A",
                    style = MaterialTheme.typography.labelMedium.copy(fontSize = 10.sp, color = PgColors.TextMuted),
                )
                else -> StatusTag(
                    label = if (grade == RiskGrade.CRITICAL) "CRITICAL" else grade.name,
                    color = PgColors.forGrade(grade),
                )
            }
        }
        Text(
            text = value,
            style = TabularNumberStyle.copy(fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = PgColors.TextPrimary),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = sub,
            style = MonoCodeStyle.copy(fontSize = 10.sp, color = PgColors.TextSecondary),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun AuditFindingsPanel(findings: List<AuditFinding>) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(PgColors.Surface)
            .border(1.dp, PgColors.Border, RoundedCornerShape(12.dp)),
    ) {
        Text(
            text = "Risk Checklist",
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
            style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.sp, color = PgColors.TextSecondary),
        )
        HorizontalDivider(color = PgColors.Divider)
        findings.forEachIndexed { idx, f ->
            val isAnomaly = f.severity == RiskGrade.WATCH || f.severity == RiskGrade.DEGRADED ||
                f.severity == RiskGrade.CRITICAL || f.severity == RiskGrade.ALERT_ACTIVE
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 11.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = f.title,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Medium),
                        color = PgColors.TextPrimary,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    val metricLabel = f.value.ifBlank { f.severity.name }
                    if (isAnomaly) {
                        StatusTag(label = metricLabel, color = PgColors.forGrade(f.severity))
                    } else {
                        Text(
                            text = metricLabel,
                            style = MonoCodeStyle.copy(fontSize = 11.sp, color = PgColors.TextSecondary),
                        )
                    }
                }
                Text(
                    text = f.detail,
                    style = MaterialTheme.typography.bodySmall,
                    color = PgColors.TextSecondary,
                )
            }
            if (idx < findings.lastIndex) {
                HorizontalDivider(color = PgColors.Divider)
            }
        }
    }
}

@Composable
private fun DeltaPill(label: String, pct: Double) {
    val c = if (pct >= 0) PgColors.SafeGreen else PgColors.CriticalRed
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.labelMedium.copy(color = PgColors.TextMuted))
        Text(
            text = Formatters.formatPct(pct),
            style = TabularNumberStyle.copy(fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = c),
        )
    }
}
