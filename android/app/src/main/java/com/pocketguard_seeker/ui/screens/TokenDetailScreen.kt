package com.pocketguard_seeker.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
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
import com.pocketguard_seeker.ui.components.CoinGeckoAttributionBar
import com.pocketguard_seeker.ui.components.OhlcvChartCanvas
import com.pocketguard_seeker.ui.components.RiskScoreRing
import com.pocketguard_seeker.ui.components.StatusTag
import com.pocketguard_seeker.ui.components.TokenAvatar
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
                        modifier = Modifier.clickable {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(ClipData.newPlainText("Mint", state.mint))
                            Toast.makeText(context, "Mint copied", Toast.LENGTH_SHORT).show()
                        },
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
            if (state.proofs.isNotEmpty()) {
                Surface(
                    modifier = Modifier
                        .padding(end = 8.dp)
                        .clickable { onOpenProofs(state.proofs) },
                    color = PgColors.Surface,
                    shape = RoundedCornerShape(6.dp),
                    border = BorderStroke(1.dp, PgColors.Border),
                ) {
                    Text(
                        text = "PROOFS (${state.proofs.size})",
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                        style = MonoCodeStyle.copy(fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = PgColors.SeekerMint),
                    )
                }
            }
        }

        if (state.isLoading && state.audit == null) {
            Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    CircularProgressIndicator(color = PgColors.SeekerMint, strokeWidth = 2.dp)
                    Text("Auditing CoinGecko pools + Solana RPC authorities…", style = MaterialTheme.typography.bodySmall, color = PgColors.TextSecondary)
                }
            }
            return
        }

        val audit = state.audit
        if (audit == null) {
            Box(modifier = Modifier.weight(1f).fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(state.error ?: "Unable to load token audit.", style = MaterialTheme.typography.bodyMedium, color = PgColors.CriticalRed)
                    OutlinedButton(onClick = onRetry) { Text("Retry") }
                }
            }
            return
        }

        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Hero Price + Score Ring
            item(key = "hero") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(PgColors.Surface)
                        .border(1.dp, PgColors.Border, RoundedCornerShape(10.dp))
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TokenAvatar(symbol = audit.symbol, imageUrl = audit.imageUrl, isSeekerNative = audit.isSeekerNative, size = 34.dp)
                            Column {
                                Text(audit.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    "${audit.primaryPool?.pairLabel ?: audit.symbol} · ${audit.poolsCount} pools",
                                    style = MonoCodeStyle.copy(fontSize = 10.sp, color = PgColors.TextSecondary),
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = Formatters.formatPrice(audit.priceUsd),
                            style = TabularNumberStyle.copy(fontSize = 24.sp, fontWeight = FontWeight.Bold, color = PgColors.TextPrimary),
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            DeltaPill("5M", audit.change5mPct)
                            DeltaPill("1H", audit.change1hPct)
                            DeltaPill("24H", audit.change24hPct)
                        }
                    }
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        RiskScoreRing(score = audit.riskScore, grade = audit.riskGrade, size = 84.dp)
                        Text(
                            text = "4-POINT AUDIT",
                            style = MonoCodeStyle.copy(fontSize = 8.5.sp, color = PgColors.TextMuted),
                        )
                    }
                }
            }

            // Recommended action banner
            if (audit.recommendedAction.isNotBlank()) {
                item(key = "verdict") {
                    val c = PgColors.forGrade(audit.riskGrade)
                    Surface(
                        color = PgColors.bgForGrade(audit.riskGrade),
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, c.copy(alpha = 0.4f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = audit.recommendedAction,
                            modifier = Modifier.padding(12.dp),
                            style = MaterialTheme.typography.bodySmall.copy(color = PgColors.TextPrimary),
                        )
                    }
                }
            }

            // Native Canvas OHLCV Chart
            item(key = "ohlcv") {
                OhlcvChartCanvas(candles = state.candles)
            }

            // Four-dimension summary grid (Depth, Top-10, Authorities, Flow)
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
                            .clip(RoundedCornerShape(10.dp))
                            .background(PgColors.Surface)
                            .border(1.dp, PgColors.Border, RoundedCornerShape(10.dp)),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text("TOP HOLDERS (ON-CHAIN)", style = MonoCodeStyle.copy(fontSize = 10.sp, color = PgColors.TextMuted))
                            Text(
                                audit.holders.top10Pct?.let {
                                    "Top 10: ${String.format(Locale.US, "%.1f%%", it)}"
                                } ?: "Top 10: --",
                                style = MonoCodeStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = PgColors.TextPrimary),
                            )
                        }
                        HorizontalDivider(color = PgColors.Divider)
                        audit.holders.topHolders.take(5).forEachIndexed { idx, holder ->
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 9.dp),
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

            item(key = "attribution") {
                CoinGeckoAttributionBar(
                    proofCount = state.proofs.size,
                    onOpenProofs = { onOpenProofs(state.proofs) },
                )
            }
        }

        // Pinned Dual Action Footer
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(PgColors.Surface)
                .border(1.dp, PgColors.Border)
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            OutlinedButton(
                onClick = { onConfigureRule(audit) },
                modifier = Modifier.weight(1f).height(46.dp),
                shape = RoundedCornerShape(8.dp),
                border = BorderStroke(1.dp, PgColors.SeekerMint.copy(alpha = 0.6f)),
            ) {
                Icon(Icons.Outlined.Shield, contentDescription = null, tint = PgColors.SeekerMint, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (existingRule != null) "Edit Guard" else "Add Drain Guard",
                    color = PgColors.SeekerMint,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                )
            }
            Button(
                onClick = { onOpenExit(audit) },
                modifier = Modifier.weight(1f).height(46.dp),
                shape = RoundedCornerShape(8.dp),
                colors = ButtonDefaults.buttonColors(containerColor = PgColors.CriticalRed, contentColor = PgColors.TextPrimary),
            ) {
                Icon(Icons.Outlined.SwapHoriz, contentDescription = null, modifier = Modifier.size(17.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Swap via MWA", fontWeight = FontWeight.Bold, maxLines = 1)
            }
        }
    }
}

@Composable
fun AuditDimensionsGrid(audit: TokenAudit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            DimensionTile(
                title = "POOL DEPTH",
                value = Formatters.formatCompactUsd(audit.liquidityUsd),
                sub = "24h Vol ${Formatters.formatCompactUsd(audit.volume24hUsd)}",
                grade = when {
                    audit.liquidityUsd >= 150_000 -> RiskGrade.SAFE
                    audit.liquidityUsd >= 25_000 -> RiskGrade.WATCH
                    else -> RiskGrade.CRITICAL
                },
                modifier = Modifier.weight(1f),
            )
            val top10Pct = audit.holders.top10Pct
            val holdersAvailable = audit.holders.available && top10Pct != null
            DimensionTile(
                title = "TOP-10 HOLDERS",
                value = if (holdersAvailable) String.format(Locale.US, "%.1f%%", top10Pct) else "Unavailable",
                sub = if (holdersAvailable) {
                    "Top 1: ${audit.holders.top1Pct?.let { String.format(Locale.US, "%.1f%%", it) } ?: "--"}"
                } else {
                    "Holder distribution unverified"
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
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val authAvailable = audit.authorities.available
            val authGrade = when {
                !authAvailable -> RiskGrade.UNKNOWN
                audit.authorities.isMintRevoked && audit.authorities.isFreezeRevoked -> RiskGrade.SAFE
                audit.authorities.isFreezeRevoked -> RiskGrade.WATCH
                else -> RiskGrade.CRITICAL
            }
            DimensionTile(
                title = "SOLANA RPC AUTH",
                value = when {
                    !authAvailable -> "Unverified"
                    audit.authorities.isFreezeRevoked -> "Freeze Off"
                    else -> "Freeze ON"
                },
                sub = if (authAvailable) {
                    (if (audit.authorities.isMintRevoked) "Mint Revoked" else "Mint Active") + " · ${audit.authorities.tokenProgram}"
                } else {
                    "Solana RPC authority check unavailable"
                },
                grade = authGrade,
                modifier = Modifier.weight(1f),
            )
            val sellRatio = audit.flow.sellVolumeRatio
            val flowAvailable = audit.flow.available && sellRatio != null
            val sellPct = (sellRatio ?: 0.0) * 100.0
            DimensionTile(
                title = "SELL PRESSURE",
                value = if (flowAvailable) String.format(Locale.US, "%.0f%% Sells", sellPct) else "Unavailable",
                sub = if (flowAvailable) {
                    "${audit.flow.recentBuys}B / ${audit.flow.recentSells}S · Max ${Formatters.formatCompactUsd(audit.flow.largestSellUsd)}"
                } else {
                    "Recent pool trade flow unverified"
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
private fun DimensionTile(
    title: String,
    value: String,
    sub: String,
    grade: RiskGrade,
    modifier: Modifier = Modifier,
) {
    val accent = PgColors.forGrade(grade)
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(PgColors.Surface)
            .border(1.dp, PgColors.Border, RoundedCornerShape(8.dp))
            .padding(11.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(title, style = MonoCodeStyle.copy(fontSize = 9.sp, color = PgColors.TextMuted))
            StatusTag(label = grade.name, color = accent)
        }
        Text(
            text = value,
            style = TabularNumberStyle.copy(fontSize = 15.sp, fontWeight = FontWeight.Bold, color = PgColors.TextPrimary),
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
            .clip(RoundedCornerShape(10.dp))
            .background(PgColors.Surface)
            .border(1.dp, PgColors.Border, RoundedCornerShape(10.dp)),
    ) {
        Text(
            text = "RISK CHECKLIST",
            modifier = Modifier.padding(12.dp),
            style = MonoCodeStyle.copy(fontSize = 10.sp, color = PgColors.TextMuted),
        )
        HorizontalDivider(color = PgColors.Divider)
        findings.forEachIndexed { idx, f ->
            val accent = PgColors.forGrade(f.severity)
            Column(
                modifier = Modifier.fillMaxWidth().padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = f.title,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = PgColors.TextPrimary,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    StatusTag(label = f.value.ifBlank { f.severity.name }, color = accent)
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
    Row(horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MonoCodeStyle.copy(fontSize = 10.sp, color = PgColors.TextMuted))
        Text(
            text = Formatters.formatPct(pct),
            style = TabularNumberStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = c),
        )
    }
}
