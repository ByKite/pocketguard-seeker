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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import com.pocketguard_seeker.data.AuditFinding
import com.pocketguard_seeker.data.Formatters
import com.pocketguard_seeker.data.GuardRule
import com.pocketguard_seeker.data.OhlcvCandle
import com.pocketguard_seeker.data.OhlcvPeriod
import com.pocketguard_seeker.data.RecentTrade
import com.pocketguard_seeker.data.RiskGrade
import com.pocketguard_seeker.data.TokenAudit
import com.pocketguard_seeker.ui.components.CopyFeedbackBadge
import com.pocketguard_seeker.ui.components.OhlcvChartCanvas
import com.pocketguard_seeker.ui.components.PgOutlineButton
import com.pocketguard_seeker.ui.components.PgSolidButton
import com.pocketguard_seeker.ui.components.PinnedAttributionFooter
import com.pocketguard_seeker.ui.components.PoolDepthBadge
import com.pocketguard_seeker.ui.components.RiskScoreRing
import com.pocketguard_seeker.ui.components.ShimmerBox
import com.pocketguard_seeker.ui.components.StatusTag
import com.pocketguard_seeker.ui.components.TokenAvatar
import com.pocketguard_seeker.ui.components.pgClickable
import com.pocketguard_seeker.ui.components.rememberCopyFeedback
import com.pocketguard_seeker.ui.theme.MonoCodeStyle
import com.pocketguard_seeker.ui.theme.PgColors
import com.pocketguard_seeker.ui.theme.TabularNumberStyle
import com.pocketguard_seeker.wallet.SolanaTxUtils
import java.util.Locale

data class TokenDetailPreview(
    val symbol: String,
    val name: String,
    val priceUsd: Double,
    val change24hPct: Double = 0.0,
    val liquidityUsd: Double = 0.0,
    val dex: String = "",
    val pairLabel: String = "",
    val imageUrl: String? = null,
    val isSeekerNative: Boolean = false,
    val poolHealthScore: Int? = null,
    val poolHealthGrade: RiskGrade? = null,
)

data class TokenDetailUiState(
    val mint: String,
    val preview: TokenDetailPreview? = null,
    val isLoading: Boolean = true,
    val audit: TokenAudit? = null,
    val candles: List<OhlcvCandle> = emptyList(),
    val ohlcvPeriod: OhlcvPeriod = OhlcvPeriod.M5,
    val isLoadingOhlcv: Boolean = false,
    val proofs: List<ApiProof> = emptyList(),
    val error: String? = null,
)

@Composable
fun TokenDetailScreen(
    state: TokenDetailUiState,
    existingRule: GuardRule?,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onSelectOhlcvPeriod: (OhlcvPeriod) -> Unit,
    onConfigureRule: (TokenAudit) -> Unit,
    onOpenExit: (TokenAudit) -> Unit,
    onOpenProofs: (List<ApiProof>) -> Unit,
) {
    val mintCopy = rememberCopyFeedback(state.mint)
    val displaySymbol = state.audit?.symbol ?: state.preview?.symbol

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
                        text = displaySymbol?.let { "$it Risk Audit" } ?: "Token Risk Audit",
                        style = MaterialTheme.typography.titleMedium,
                        color = PgColors.TextPrimary,
                    )
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .pgClickable(targetScale = 0.97f, haptic = false) {
                                mintCopy.copy("Mint", state.mint)
                            }
                            .padding(vertical = 1.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Text(
                            text = SolanaTxUtils.truncateAddress(state.mint, 6, 6),
                            style = MonoCodeStyle.copy(fontSize = 11.sp, color = PgColors.TextSecondary),
                        )
                        CopyFeedbackBadge(copied = mintCopy.copied)
                    }
                }
            }
        }

        // Instant First-Frame Preview Skeleton (zero blank white/empty wait when entering from Shield/Scan)
        if (state.isLoading && state.audit == null) {
            val preview = state.preview
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                item(key = "preview_hero") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(PgColors.Surface)
                            .border(1.dp, PgColors.Border, RoundedCornerShape(12.dp))
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        if (preview != null) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Row(
                                    modifier = Modifier.weight(1f),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    TokenAvatar(
                                        symbol = preview.symbol,
                                        imageUrl = preview.imageUrl,
                                        mint = state.mint,
                                        isSeekerNative = preview.isSeekerNative,
                                        size = 38.dp,
                                    )
                                    Column {
                                        Text(
                                            text = preview.name,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = PgColors.TextPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        val dexSuffix = preview.dex.takeIf { it.isNotBlank() }?.let {
                                            " · ${Formatters.formatDexName(it)}"
                                        }.orEmpty()
                                        Text(
                                            text = "${preview.pairLabel.ifBlank { preview.symbol }}$dexSuffix",
                                            style = MonoCodeStyle.copy(fontSize = 10.sp, color = PgColors.TextMuted),
                                            maxLines = 1,
                                        )
                                    }
                                }
                                if (preview.poolHealthScore != null && preview.poolHealthGrade != null) {
                                    PoolDepthBadge(
                                        score = preview.poolHealthScore,
                                        grade = preview.poolHealthGrade,
                                        prefix = "Pool ",
                                    )
                                }
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Text(
                                    text = Formatters.formatPrice(preview.priceUsd),
                                    style = TabularNumberStyle.copy(fontSize = 24.sp, fontWeight = FontWeight.Bold, color = PgColors.TextPrimary),
                                )
                                DeltaPill("24h", preview.change24hPct)
                            }
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    ShimmerBox(modifier = Modifier.size(38.dp), shape = CircleShape)
                                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        ShimmerBox(modifier = Modifier.width(120.dp).height(14.dp))
                                        ShimmerBox(modifier = Modifier.width(90.dp).height(10.dp))
                                    }
                                }
                                ShimmerBox(modifier = Modifier.size(72.dp), shape = CircleShape)
                            }
                            ShimmerBox(modifier = Modifier.width(140.dp).height(22.dp))
                        }
                        Text(
                            text = "Running 4-point CoinGecko & Solana RPC audit…",
                            style = MonoCodeStyle.copy(fontSize = 10.5.sp, color = PgColors.TextMuted),
                        )
                    }
                }
                item(key = "preview_chart_skeleton") {
                    ShimmerBox(modifier = Modifier.fillMaxWidth().height(186.dp), shape = RoundedCornerShape(12.dp))
                }
                item(key = "preview_matrix_skeleton") {
                    ShimmerBox(modifier = Modifier.fillMaxWidth().height(152.dp), shape = RoundedCornerShape(12.dp))
                }
            }
            PinnedAttributionFooter(proofCount = state.proofs.size, onOpenProofs = { onOpenProofs(state.proofs) })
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

        val poolHealthScore = audit.primaryPool?.riskScore ?: state.preview?.poolHealthScore

        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (!audit.resolvedFromPool.isNullOrBlank()) {
                item(key = "resolved_from_pool") {
                    Surface(
                        color = PgColors.Surface,
                        shape = RoundedCornerShape(9.dp),
                        border = BorderStroke(1.dp, PgColors.SeekerMint.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = "Resolved ${audit.symbol} token mint from Solana pool ${SolanaTxUtils.truncateAddress(audit.resolvedFromPool, 6, 4)}",
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            style = MonoCodeStyle.copy(fontSize = 10.5.sp, color = PgColors.SeekerMintText),
                        )
                    }
                }
            }

            // Unified Hero Price + 4-Point Audit Ring + Pool Health Cross-Reference + Integrated Verdict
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
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                                TokenAvatar(
                                    symbol = audit.symbol,
                                    imageUrl = audit.imageUrl ?: state.preview?.imageUrl,
                                    mint = audit.mint,
                                    isSeekerNative = audit.isSeekerNative,
                                    size = 38.dp,
                                )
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
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            RiskScoreRing(score = audit.riskScore, grade = audit.riskGrade, size = 82.dp)
                            Text(
                                text = "4-Point Audit",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = PgColors.TextSecondary,
                                ),
                            )
                            if (poolHealthScore != null && poolHealthScore > 0) {
                                Text(
                                    text = "Pool Health $poolHealthScore",
                                    style = MonoCodeStyle.copy(
                                        fontSize = 9.sp,
                                        color = PgColors.TextMuted,
                                    ),
                                )
                            }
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

            // Interactive Multi-Timeframe OHLCV Chart (5m / 15m / 1h + monotone curve + crosshair)
            item(key = "ohlcv") {
                OhlcvChartCanvas(
                    candles = state.candles,
                    selectedPeriod = state.ohlcvPeriod,
                    isLoadingPeriod = state.isLoadingOhlcv,
                    onSelectPeriod = onSelectOhlcvPeriod,
                )
            }

            // Consolidated 2x2 Hairline Audit Matrix
            item(key = "dimensions") {
                AuditDimensionsGrid(audit = audit)
            }

            // Live Buy/Sell Pressure Bar + Whale Tape (CoinGecko On-Chain Trades)
            if (audit.flow.available && (audit.flow.recentTrades.isNotEmpty() || audit.flow.sellVolumeRatio != null)) {
                item(key = "order_flow_tape") {
                    OrderFlowAndWhaleTapePanel(
                        buyVolUsd = audit.flow.recentBuyVolUsd,
                        sellVolUsd = audit.flow.recentSellVolUsd,
                        recentBuys = audit.flow.recentBuys,
                        recentSells = audit.flow.recentSells,
                        sellVolumeRatio = audit.flow.sellVolumeRatio,
                        recentTrades = audit.flow.recentTrades,
                    )
                }
            }

            // Single-Layer Risk Checklist (flat sectioned list with 1dp internal dividers)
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

/**
 * Flat single-layer Risk Checklist (eliminates outer boxed card stacking so the detail page
 * breathes cleanly with hairline section dividers).
 */
@Composable
fun AuditFindingsPanel(findings: List<AuditFinding>) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = "RISK CHECKLIST",
            modifier = Modifier.padding(horizontal = 2.dp, vertical = 6.dp),
            style = MonoCodeStyle.copy(
                fontSize = 10.5.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.8.sp,
                color = PgColors.TextMuted,
            ),
        )
        HorizontalDivider(color = PgColors.Divider, thickness = 1.dp)
        findings.forEachIndexed { idx, f ->
            val isAnomaly = f.severity == RiskGrade.WATCH || f.severity == RiskGrade.DEGRADED ||
                f.severity == RiskGrade.CRITICAL || f.severity == RiskGrade.ALERT_ACTIVE
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 2.dp, vertical = 12.dp),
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
                HorizontalDivider(color = PgColors.Divider, thickness = 1.dp)
            }
        }
    }
}

@Composable
private fun OrderFlowAndWhaleTapePanel(
    buyVolUsd: Double,
    sellVolUsd: Double,
    recentBuys: Int,
    recentSells: Int,
    sellVolumeRatio: Double?,
    recentTrades: List<RecentTrade>,
) {
    val totalVol = buyVolUsd + sellVolUsd
    val buyFraction = when {
        totalVol > 0.0 -> (buyVolUsd / totalVol).toFloat().coerceIn(0.05f, 0.95f)
        sellVolumeRatio != null -> (1.0 - sellVolumeRatio).toFloat().coerceIn(0.05f, 0.95f)
        else -> 0.5f
    }
    val sellFraction = (1f - buyFraction).coerceAtLeast(0.05f)
    val buyPct = ((1.0 - (sellVolumeRatio ?: (1.0 - buyFraction))) * 100.0).coerceIn(0.0, 100.0)
    val sellPct = (100.0 - buyPct).coerceIn(0.0, 100.0)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(PgColors.Surface)
            .border(1.dp, PgColors.Border, RoundedCornerShape(12.dp)),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Live Order Flow & Whale Tape",
                    style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.sp, color = PgColors.TextSecondary),
                )
                Text(
                    text = "${recentBuys}B / ${recentSells}S",
                    style = MonoCodeStyle.copy(fontSize = 10.5.sp, color = PgColors.TextMuted),
                )
            }

            // Dual Buy / Sell Volume Ratio Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(PgColors.SurfaceElevated),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Box(
                    modifier = Modifier
                        .weight(buyFraction)
                        .fillMaxHeight()
                        .background(PgColors.SafeGreen),
                )
                Box(
                    modifier = Modifier
                        .weight(sellFraction)
                        .fillMaxHeight()
                        .background(PgColors.CriticalRed),
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "Buys ${Formatters.formatCompactUsd(buyVolUsd)} (${String.format(Locale.US, "%.0f%%", buyPct)})",
                    style = MonoCodeStyle.copy(fontSize = 10.sp, color = PgColors.SafeGreen),
                )
                Text(
                    text = "Sells ${Formatters.formatCompactUsd(sellVolUsd)} (${String.format(Locale.US, "%.0f%%", sellPct)})",
                    style = MonoCodeStyle.copy(fontSize = 10.sp, color = PgColors.CriticalRed),
                )
            }
        }

        if (recentTrades.isNotEmpty()) {
            HorizontalDivider(color = PgColors.Divider)
            recentTrades.take(5).forEachIndexed { idx, trade ->
                val isBuy = trade.side.equals("BUY", ignoreCase = true)
                val sideColor = if (isBuy) PgColors.SafeGreen else PgColors.CriticalRed
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 9.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        StatusTag(
                            label = if (isBuy) "BUY" else "SELL",
                            color = sideColor,
                            background = if (isBuy) PgColors.SafeBg else PgColors.CriticalBg,
                        )
                        val volText = if (trade.volumeUsd > 0.0 && trade.volumeUsd < 1.0) {
                            String.format(Locale.US, "$%.2f", trade.volumeUsd)
                        } else {
                            Formatters.formatCompactUsd(trade.volumeUsd)
                        }
                        Text(
                            text = volText,
                            style = TabularNumberStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = PgColors.TextPrimary),
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (trade.priceUsd > 0.0) {
                            Text(
                                text = Formatters.formatPrice(trade.priceUsd),
                                style = MonoCodeStyle.copy(fontSize = 10.5.sp, color = PgColors.TextSecondary),
                            )
                        }
                        if (trade.timestamp.isNotBlank()) {
                            Text(
                                text = Formatters.formatShortTime(trade.timestamp).removeSuffix(" UTC"),
                                style = MonoCodeStyle.copy(fontSize = 10.sp, color = PgColors.TextMuted),
                            )
                        }
                    }
                }
                if (idx < minOf(4, recentTrades.lastIndex)) {
                    HorizontalDivider(color = PgColors.Divider)
                }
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
