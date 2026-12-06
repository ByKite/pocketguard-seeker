package com.pocketguard_seeker.ui.components

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.ui.platform.LocalContext
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pocketguard_seeker.data.ApiProof
import com.pocketguard_seeker.data.EmergencyQuote
import com.pocketguard_seeker.data.EmergencyTxResponse
import com.pocketguard_seeker.data.ExitRequest
import com.pocketguard_seeker.data.Formatters
import com.pocketguard_seeker.data.GuardRule
import com.pocketguard_seeker.data.PocketGuardConstants
import com.pocketguard_seeker.data.SeekerProfile
import com.pocketguard_seeker.data.VerifiedExitReceipt
import com.pocketguard_seeker.ui.theme.MonoCodeStyle
import com.pocketguard_seeker.ui.theme.PgColors
import com.pocketguard_seeker.ui.theme.TabularNumberStyle
import com.pocketguard_seeker.wallet.SolanaTxUtils
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToLong

private val SheetCornerShape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LiveProofSheet(
    proofs: List<ApiProof>,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = SheetCornerShape,
        containerColor = PgColors.Surface,
        contentColor = PgColors.TextPrimary,
        dragHandle = { SheetDragHandle() },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 18.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Live Data Provenance", style = MaterialTheme.typography.titleLarge)
                    Text(
                        "Server-side proxy logs · Zero API keys in APK",
                        style = MaterialTheme.typography.bodySmall,
                        color = PgColors.TextSecondary,
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Outlined.Close, contentDescription = "Close", tint = PgColors.TextSecondary)
                }
            }

            if (proofs.isEmpty()) {
                Text(
                    "No telemetry proof entries yet. Refresh the watchlist or open a token audit.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = PgColors.TextSecondary,
                )
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(PgColors.SurfaceSubtle)
                        .border(1.dp, PgColors.Border, RoundedCornerShape(10.dp)),
                ) {
                    proofs.forEachIndexed { idx, proof ->
                        val isOk = proof.status in 200..299
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 13.dp, vertical = 11.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = proof.provider,
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = PgColors.TextPrimary,
                                )
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    if (isOk) {
                                        Text(
                                            text = "HTTP ${proof.status}",
                                            style = MonoCodeStyle.copy(fontSize = 10.5.sp, color = PgColors.TextSecondary),
                                        )
                                    } else {
                                        StatusTag(label = "HTTP ${proof.status}", color = PgColors.CriticalRed)
                                    }
                                    Text(
                                        text = if (proof.cached) "Cached" else "${proof.latencyMs}ms",
                                        style = MonoCodeStyle.copy(fontSize = 10.5.sp, color = PgColors.TextMuted),
                                    )
                                }
                            }
                            Text(
                                text = proof.endpoint,
                                style = MonoCodeStyle.copy(fontSize = 11.sp, color = PgColors.TextSecondary),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (proof.fetchedAt.isNotBlank()) {
                                Text(
                                    text = "Fetched ${Formatters.formatShortTime(proof.fetchedAt)}",
                                    style = MonoCodeStyle.copy(fontSize = 10.sp, color = PgColors.TextMuted),
                                )
                            }
                        }
                        if (idx < proofs.lastIndex) {
                            HorizontalDivider(color = PgColors.Divider, thickness = 1.dp)
                        }
                    }
                }
            }

            CoinGeckoAttributionBar()
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WalletProfileSheet(
    walletAddress: String,
    profile: SeekerProfile?,
    isLoading: Boolean,
    isVerifyingOwnership: Boolean,
    readOnlyProfile: SeekerProfile?,
    isInspectingReadOnly: Boolean,
    readOnlyError: String?,
    onVerifyOwnership: () -> Unit,
    onInspectReadOnlyWallet: (String) -> Unit,
    onClearReadOnlyInspection: () -> Unit,
    onRefresh: () -> Unit,
    onDisconnect: () -> Unit,
    onDismiss: () -> Unit,
) {
    val pubkeyCopy = rememberCopyFeedback(walletAddress)
    var inspectorExpanded by remember { mutableStateOf(false) }
    var inspectInput by remember { mutableStateOf("") }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = SheetCornerShape,
        containerColor = PgColors.Surface,
        contentColor = PgColors.TextPrimary,
        dragHandle = { SheetDragHandle() },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 18.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Seeker Wallet & SGT Shield", style = MaterialTheme.typography.titleLarge)
                    Text(
                        "Solana Mainnet · Mobile Wallet Adapter",
                        style = MaterialTheme.typography.bodySmall,
                        color = PgColors.TextSecondary,
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Outlined.Close, contentDescription = "Close", tint = PgColors.TextSecondary)
                }
            }

            // Connected Pubkey Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(PgColors.SurfaceSubtle)
                    .border(
                        1.dp,
                        if (pubkeyCopy.copied) PgColors.SeekerMint.copy(alpha = 0.45f) else PgColors.Border,
                        RoundedCornerShape(10.dp),
                    )
                    .pgClickable(targetScale = 0.99f, haptic = false) {
                        pubkeyCopy.copy("Wallet address", walletAddress)
                    }
                    .padding(horizontal = 13.dp, vertical = 11.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Connected pubkey", style = MaterialTheme.typography.labelMedium, color = PgColors.TextMuted)
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = walletAddress,
                        style = MonoCodeStyle.copy(fontSize = 11.5.sp, color = PgColors.TextPrimary),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                CopyFeedbackBadge(copied = pubkeyCopy.copied)
            }

            // SGT & MWA Ownership Verification Block (neutral hairline border)
            val verifiedTier = profile?.takeUnless { it.isRpcVerificationUnavailable }?.tier
            val isSgt = verifiedTier != null && verifiedTier != "UNVERIFIED" && profile.isSeekerGenesisHolder == true
            val isOwned = profile?.ownershipVerified == true
            val isPriorityActive = isOwned && profile.priorityPollingSec <= 10
            val statusColor = when {
                isPriorityActive || isOwned -> PgColors.SeekerMintText
                else -> PgColors.WatchAmber
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .pgAnimateContentSize()
                    .clip(RoundedCornerShape(10.dp))
                    .background(PgColors.SurfaceSubtle)
                    .border(1.dp, PgColors.Border, RoundedCornerShape(10.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.VerifiedUser,
                            contentDescription = null,
                            tint = statusColor,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = if (isPriorityActive) "10s Priority Shield" else "SGT & MWA Ownership",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = PgColors.TextPrimary,
                        )
                    }
                    StatusTag(
                        label = when {
                            isPriorityActive -> "MWA VERIFIED · 10S"
                            isOwned -> "MWA VERIFIED · 30S"
                            verifiedTier == "SEEKER_GENESIS_PRIORITY" -> "SGT · SIGN"
                            verifiedTier == "SKR_HOLDER_PRIORITY" -> "SKR · SIGN"
                            verifiedTier == null || verifiedTier == "UNVERIFIED" -> "UNVERIFIED"
                            else -> "READ-ONLY"
                        },
                        color = statusColor,
                    )
                }
                Text(
                    text = when {
                        profile == null -> if (isLoading) "Checking SGT on Solana Mainnet…" else "SGT verification unavailable"
                        profile.isRpcVerificationUnavailable -> "RPC degraded · On-chain SGT status unavailable"
                        isPriorityActive -> "Ed25519 wallet ownership verified via MWA for this device. Priority 10s liquidity polling is active."
                        isOwned -> "Ed25519 wallet ownership verified via MWA. 0 Token-2022 SGT NFTs and 0 \$SKR found — standard 30s polling active."
                        isSgt -> "Seeker Genesis Token (Token-2022 Group) detected on-chain. Sign an off-chain Ed25519 challenge via MWA to unlock 10s priority polling."
                        verifiedTier == "SKR_HOLDER_PRIORITY" -> "\$SKR balance detected on-chain. Sign an off-chain Ed25519 challenge via MWA to unlock 10s priority polling."
                        else -> "Read-only RPC check: 0 SGT NFTs in Group ${SolanaTxUtils.truncateAddress(profile.sgtGroupAddress, 6, 4)}. Verify wallet ownership via MWA to bind this device."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = PgColors.TextSecondary,
                )
                Text(
                    text = "SGT Group · ${profile?.sgtGroupAddress ?: PocketGuardConstants.SGT_GROUP_ADDRESS}",
                    style = MonoCodeStyle.copy(fontSize = 10.sp, color = PgColors.TextMuted),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )

                if (!isOwned) {
                    PgSolidButton(
                        onClick = onVerifyOwnership,
                        enabled = !isVerifyingOwnership,
                        modifier = Modifier.fillMaxWidth().height(42.dp),
                        containerColor = PgColors.TextPrimary,
                        contentColor = PgColors.BgCanvas,
                    ) {
                        if (isVerifyingOwnership) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(15.dp),
                                color = PgColors.BgCanvas,
                                strokeWidth = 2.dp,
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Signing MWA Challenge…", fontWeight = FontWeight.SemiBold)
                        } else {
                            Icon(Icons.Outlined.VerifiedUser, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Verify Ownership via MWA", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }

            // Balances Row
            if (isLoading && profile == null) {
                Box(modifier = Modifier.fillMaxWidth().padding(14.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), color = PgColors.TextSecondary, strokeWidth = 2.dp)
                }
            } else if (profile != null) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(PgColors.SurfaceSubtle)
                        .border(1.dp, PgColors.Border, RoundedCornerShape(10.dp))
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        MetricCol("SOL", profile.solBalance?.let { String.format(Locale.US, "%.4f", it) } ?: "--")
                        MetricCol("USDC", profile.usdcBalance?.let { String.format(Locale.US, "$%.2f", it) } ?: "--")
                        MetricCol("SKR", profile.skrBalance?.let { String.format(Locale.US, "%.1f", it) } ?: "--")
                    }
                    if (profile.portfolioTotalUsd != null || profile.holdings.isNotEmpty()) {
                        HorizontalDivider(color = PgColors.Divider)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("Tracked SPL/Token-2022", style = MaterialTheme.typography.labelMedium, color = PgColors.TextMuted)
                            Text(
                                text = profile.portfolioTotalUsd?.let {
                                    "${profile.holdings.size} bags · ${Formatters.formatCompactUsd(it)}"
                                } ?: "${profile.holdings.size} bags",
                                style = MonoCodeStyle.copy(fontSize = 11.sp, color = PgColors.TextPrimary),
                            )
                        }
                    }
                }
            }

            // Collapsible Read-Only SGT Inspector (for judges / users testing any Solana pubkey without MWA unlock)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .pgAnimateContentSize()
                    .clip(RoundedCornerShape(10.dp))
                    .background(PgColors.SurfaceSubtle)
                    .border(1.dp, PgColors.Border, RoundedCornerShape(10.dp)),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .pgClickable(targetScale = 0.99f) { inspectorExpanded = !inspectorExpanded }
                        .padding(horizontal = 13.dp, vertical = 11.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                    ) {
                        Icon(Icons.Outlined.Search, contentDescription = null, tint = PgColors.TextSecondary, modifier = Modifier.size(15.dp))
                        Text(
                            text = "Inspect any pubkey (Read-Only SGT Check)",
                            style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.sp, color = PgColors.TextPrimary),
                        )
                    }
                    Icon(
                        imageVector = if (inspectorExpanded) Icons.Outlined.KeyboardArrowUp else Icons.Outlined.KeyboardArrowDown,
                        contentDescription = null,
                        tint = PgColors.TextSecondary,
                        modifier = Modifier.size(18.dp),
                    )
                }

                if (inspectorExpanded) {
                    HorizontalDivider(color = PgColors.Divider)
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(13.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = "Read-only Solana RPC + CoinGecko lookup. Does not bind this device or unlock 10s priority polling without an MWA Ed25519 signature.",
                            style = MaterialTheme.typography.bodySmall,
                            color = PgColors.TextMuted,
                        )
                        val inspectFieldColors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = PgColors.BorderStrong,
                            unfocusedBorderColor = PgColors.Border,
                            focusedContainerColor = PgColors.Surface,
                            unfocusedContainerColor = PgColors.Surface,
                            focusedTextColor = PgColors.TextPrimary,
                            unfocusedTextColor = PgColors.TextPrimary,
                        )
                        OutlinedTextField(
                            value = inspectInput,
                            onValueChange = { inspectInput = it.trim() },
                            label = { Text("Solana Wallet Pubkey", color = PgColors.TextSecondary) },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            shape = RoundedCornerShape(8.dp),
                            colors = inspectFieldColors,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            PgSolidButton(
                                onClick = { onInspectReadOnlyWallet(inspectInput) },
                                enabled = !isInspectingReadOnly && inspectInput.length >= 32,
                                modifier = Modifier.weight(1f).height(38.dp),
                                containerColor = PgColors.TextPrimary,
                                contentColor = PgColors.BgCanvas,
                            ) {
                                if (isInspectingReadOnly) {
                                    CircularProgressIndicator(modifier = Modifier.size(14.dp), color = PgColors.BgCanvas, strokeWidth = 2.dp)
                                } else {
                                    Text("Check SGT & Bags", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                            if (readOnlyProfile != null) {
                                PgOutlineButton(
                                    onClick = {
                                        inspectInput = ""
                                        onClearReadOnlyInspection()
                                    },
                                    modifier = Modifier.height(38.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                ) {
                                    Text("Clear", fontSize = 11.5.sp)
                                }
                            }
                        }
                        if (!readOnlyError.isNullOrBlank()) {
                            Text(readOnlyError, style = MaterialTheme.typography.bodySmall, color = PgColors.CriticalRed)
                        }
                        if (readOnlyProfile != null) {
                            val roSgt = readOnlyProfile.isSeekerGenesisHolder == true
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(PgColors.Surface)
                                    .border(1.dp, PgColors.Border, RoundedCornerShape(8.dp))
                                    .padding(11.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = SolanaTxUtils.truncateAddress(readOnlyProfile.pubkey, 6, 4),
                                        style = MonoCodeStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = PgColors.TextPrimary),
                                    )
                                    StatusTag(
                                        label = if (roSgt) "SGT FOUND · READ-ONLY" else "NO SGT · READ-ONLY",
                                        color = if (roSgt) PgColors.SeekerMintText else PgColors.TextSecondary,
                                    )
                                }
                                ReceiptRow(
                                    "Balances",
                                    "SOL ${readOnlyProfile.solBalance?.let { String.format(Locale.US, "%.2f", it) } ?: "--"} · SKR ${readOnlyProfile.skrBalance?.let { Formatters.formatTokenAmount(it) } ?: "--"}",
                                )
                                ReceiptRow(
                                    "SPL / T-2022 Bags",
                                    "${readOnlyProfile.holdings.size}" + (readOnlyProfile.portfolioTotalUsd?.let { " · ${Formatters.formatCompactUsd(it)}" } ?: ""),
                                )
                                if (!readOnlyProfile.sgtMint.isNullOrBlank()) {
                                    ReceiptRow("SGT Mint", SolanaTxUtils.truncateAddress(readOnlyProfile.sgtMint, 6, 4))
                                }
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                PgOutlineButton(
                    onClick = onRefresh,
                    modifier = Modifier.weight(1f).height(42.dp),
                    borderColor = PgColors.Border,
                ) {
                    Text("Re-Verify RPC", color = PgColors.TextPrimary, fontWeight = FontWeight.Medium)
                }
                PgOutlineButton(
                    onClick = {
                        onDisconnect()
                        onDismiss()
                    },
                    modifier = Modifier.weight(1f).height(42.dp),
                    borderColor = PgColors.Border,
                    containerColor = PgColors.SurfaceSubtle,
                ) {
                    Text("Disconnect", color = PgColors.CriticalRed, fontWeight = FontWeight.Medium)
                }
            }

            CoinGeckoAttributionBar()
        }
    }
}

@Composable
private fun MetricCol(label: String, value: String, valueColor: androidx.compose.ui.graphics.Color = PgColors.TextPrimary) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = PgColors.TextMuted)
        Text(
            value,
            style = TabularNumberStyle.copy(fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = valueColor),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ThresholdConfigSheet(
    tokenMint: String,
    symbol: String,
    currentLiquidityUsd: Double,
    decimals: Int,
    referencePriceUsd: Double,
    walletBalanceUi: Double?,
    existingRule: GuardRule?,
    isSaving: Boolean,
    onSave: (minLiq: Double, maxDrop5m: Double, maxWhaleSell: Double, amountAtomic: String) -> Unit,
    onDelete: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    val safeDecimals = decimals.coerceIn(0, 12)
    val defaultLiq = existingRule?.minLiquidityUsd ?: (currentLiquidityUsd * 0.70).coerceAtLeast(10_000.0)
    val initialUiAmount = remember(tokenMint, existingRule, safeDecimals, walletBalanceUi) {
        when {
            existingRule != null -> Formatters.atomicToUi(existingRule.emergencyAmountAtomic, safeDecimals)
            walletBalanceUi != null && walletBalanceUi > 0.0 -> walletBalanceUi * 0.5
            else -> Formatters.atomicToUi("100000000", safeDecimals).takeIf { it > 0.0 } ?: 100.0
        }
    }
    var minLiqText by remember(tokenMint, existingRule) { mutableStateOf(defaultLiq.toLong().toString()) }
    var maxDropText by remember(tokenMint, existingRule) { mutableStateOf((existingRule?.maxDrop5mPct ?: 8.0).toString()) }
    var maxWhaleText by remember(tokenMint, existingRule) { mutableStateOf((existingRule?.maxWhaleSellUsd ?: 25_000.0).toLong().toString()) }
    var amountUiText by remember(tokenMint, existingRule, initialUiAmount) {
        mutableStateOf(Formatters.formatPlainInputAmount(initialUiAmount, safeDecimals))
    }

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = SheetCornerShape,
        containerColor = PgColors.Surface,
        contentColor = PgColors.TextPrimary,
        dragHandle = { SheetDragHandle() },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 18.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Configure $symbol Guard", style = MaterialTheme.typography.titleLarge)
                    Text(
                        "Live pool depth · ${Formatters.formatCompactUsd(currentLiquidityUsd)}",
                        style = TabularNumberStyle.copy(fontSize = 12.sp, color = PgColors.TextSecondary),
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Outlined.Close, contentDescription = "Close", tint = PgColors.TextSecondary)
                }
            }

            val fieldColors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = PgColors.BorderStrong,
                unfocusedBorderColor = PgColors.Border,
                focusedContainerColor = PgColors.SurfaceSubtle,
                unfocusedContainerColor = PgColors.SurfaceSubtle,
                focusedTextColor = PgColors.TextPrimary,
                unfocusedTextColor = PgColors.TextPrimary,
            )

            OutlinedTextField(
                value = minLiqText,
                onValueChange = { minLiqText = it.filter { c -> c.isDigit() || c == '.' } },
                label = { Text("Min Pool Liquidity Floor (USD)", color = PgColors.TextSecondary) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                shape = RoundedCornerShape(8.dp),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                colors = fieldColors,
            )

            // 1-Tap Relative Liquidity Floor Presets (-15% / -30% / -50% of live pool depth)
            if (currentLiquidityUsd > 0.0) {
                val parsedFloor = minLiqText.toDoubleOrNull()
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    listOf(
                        Triple("-15%", 0.85, "Tight"),
                        Triple("-30%", 0.70, "Balanced"),
                        Triple("-50%", 0.50, "Wide"),
                    ).forEach { (pctLabel, factor, modeLabel) ->
                        val presetUsd = (currentLiquidityUsd * factor).coerceAtLeast(1_000.0).roundToLong()
                        val selected = parsedFloor != null && abs(parsedFloor - presetUsd.toDouble()) <= maxOf(50.0, presetUsd * 0.01)
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(7.dp))
                                .pgClickable(targetScale = 0.96f) {
                                    minLiqText = presetUsd.toString()
                                },
                            color = if (selected) PgColors.SurfaceElevated else PgColors.SurfaceSubtle,
                            shape = RoundedCornerShape(7.dp),
                            border = BorderStroke(1.dp, if (selected) PgColors.BorderStrong else PgColors.Border),
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(1.dp),
                            ) {
                                Text(
                                    text = "$pctLabel · $modeLabel",
                                    style = MonoCodeStyle.copy(
                                        fontSize = 10.sp,
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                        color = if (selected) PgColors.TextPrimary else PgColors.TextSecondary,
                                    ),
                                    maxLines = 1,
                                )
                                Text(
                                    text = Formatters.formatCompactUsd(presetUsd.toDouble()),
                                    style = TabularNumberStyle.copy(
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (selected) PgColors.SeekerMintText else PgColors.TextMuted,
                                    ),
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = maxDropText,
                    onValueChange = { maxDropText = it.filter { c -> c.isDigit() || c == '.' } },
                    label = { Text("Max 5m Drop (%)", color = PgColors.TextSecondary) },
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    shape = RoundedCornerShape(8.dp),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    colors = fieldColors,
                )
                OutlinedTextField(
                    value = maxWhaleText,
                    onValueChange = { maxWhaleText = it.filter { c -> c.isDigit() || c == '.' } },
                    label = { Text("Whale Sell ($)", color = PgColors.TextSecondary) },
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    shape = RoundedCornerShape(8.dp),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    colors = fieldColors,
                )
            }

            val parsedAmountUi = amountUiText.toDoubleOrNull()?.takeIf { it > 0.0 } ?: 0.0
            val hasWalletBalance = walletBalanceUi != null && walletBalanceUi > 0.0

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = amountUiText,
                    onValueChange = { raw ->
                        val filtered = raw.filter { c -> c.isDigit() || c == '.' }
                        if (filtered.count { it == '.' } <= 1) amountUiText = filtered
                    },
                    label = { Text("Emergency Exit Amount ($symbol)", color = PgColors.TextSecondary) },
                    supportingText = {
                        val estUsd = if (referencePriceUsd > 0.0 && parsedAmountUi > 0.0) {
                            "≈ ${Formatters.formatCompactUsd(parsedAmountUi * referencePriceUsd)} USD"
                        } else null
                        val balHint = if (hasWalletBalance) {
                            "Wallet: ${Formatters.formatTokenAmount(walletBalanceUi)} $symbol"
                        } else {
                            "Dry-run size (0 $symbol in wallet)"
                        }
                        Text(
                            text = listOfNotNull(estUsd, balHint).joinToString(" · "),
                            style = MonoCodeStyle.copy(fontSize = 10.sp, color = PgColors.TextMuted),
                        )
                    },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    shape = RoundedCornerShape(8.dp),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    colors = fieldColors,
                )

                val presets = if (hasWalletBalance) {
                    listOf(
                        "25%" to (walletBalanceUi * 0.25),
                        "50%" to (walletBalanceUi * 0.50),
                        "MAX" to walletBalanceUi,
                    )
                } else if (referencePriceUsd > 0.0) {
                    listOf(
                        "\$10 Dry-Run" to (10.0 / referencePriceUsd),
                        "\$50 Dry-Run" to (50.0 / referencePriceUsd),
                        "\$100 Dry-Run" to (100.0 / referencePriceUsd),
                    )
                } else {
                    listOf(
                        "100 $symbol" to 100.0,
                        "500 $symbol" to 500.0,
                        "1K $symbol" to 1000.0,
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    presets.forEach { (presetLabel, presetUi) ->
                        val selected = parsedAmountUi > 0.0 && abs(parsedAmountUi - presetUi) <= maxOf(0.0001, presetUi * 0.015)
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(7.dp))
                                .pgClickable(targetScale = 0.96f) {
                                    amountUiText = Formatters.formatPlainInputAmount(presetUi, safeDecimals)
                                },
                            color = if (selected) PgColors.SurfaceElevated else PgColors.SurfaceSubtle,
                            shape = RoundedCornerShape(7.dp),
                            border = BorderStroke(1.dp, if (selected) PgColors.BorderStrong else PgColors.Border),
                        ) {
                            Text(
                                text = presetLabel,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 7.dp),
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                style = MonoCodeStyle.copy(
                                    fontSize = 10.5.sp,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                    color = if (selected) PgColors.TextPrimary else PgColors.TextSecondary,
                                ),
                                maxLines = 1,
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (existingRule != null && onDelete != null) {
                    PgOutlineButton(
                        onClick = onDelete,
                        enabled = !isSaving,
                        modifier = Modifier.height(44.dp),
                        borderColor = PgColors.Border,
                        containerColor = PgColors.SurfaceSubtle,
                    ) {
                        Icon(Icons.Outlined.DeleteOutline, contentDescription = "Delete", tint = PgColors.CriticalRed, modifier = Modifier.size(18.dp))
                    }
                }
                PgSolidButton(
                    onClick = {
                        val uiVal = amountUiText.toDoubleOrNull()?.takeIf { it > 0.0 } ?: initialUiAmount
                        val atomic = Formatters.uiToAtomic(uiVal, safeDecimals)
                            .takeIf { it.isNotBlank() && it != "0" } ?: "100000000"
                        onSave(
                            minLiqText.toDoubleOrNull() ?: defaultLiq,
                            maxDropText.toDoubleOrNull() ?: 8.0,
                            maxWhaleText.toDoubleOrNull() ?: 25_000.0,
                            atomic,
                        )
                    },
                    enabled = !isSaving,
                    modifier = Modifier.weight(1f).height(44.dp),
                    containerColor = PgColors.TextPrimary,
                    contentColor = PgColors.BgCanvas,
                ) {
                    if (isSaving) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), color = PgColors.BgCanvas, strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Outlined.Shield, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Activate Drain Guard", fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            CoinGeckoAttributionBar()
        }
    }
}

data class ExitSheetState(
    val request: ExitRequest,
    val isLoadingQuote: Boolean = true,
    val quote: EmergencyQuote? = null,
    val txResponse: EmergencyTxResponse? = null,
    val proofs: List<ApiProof> = emptyList(),
    val isSigning: Boolean = false,
    val receipt: VerifiedExitReceipt? = null,
    val error: String? = null,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EmergencyExitSheet(
    state: ExitSheetState,
    walletAddress: String?,
    onChangeSlippage: (Int) -> Unit,
    onChangeAmountAtomic: (String) -> Unit,
    onConnectWallet: () -> Unit,
    onSignAndSendMainnet: () -> Unit,
    onSafeSignExit: () -> Unit,
    onOpenProofs: (List<ApiProof>) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val sigCopy = rememberCopyFeedback(state.receipt?.signatureBase58)
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = SheetCornerShape,
        containerColor = PgColors.Surface,
        contentColor = PgColors.TextPrimary,
        dragHandle = { SheetDragHandle() },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .pgAnimateContentSize()
                .navigationBarsPadding()
                .padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 18.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Outlined.SwapHoriz, contentDescription = null, tint = PgColors.CriticalRed, modifier = Modifier.size(20.dp))
                    Column {
                        Text("Emergency Exit to USDC", style = MaterialTheme.typography.titleLarge)
                        Text(
                            "${state.request.symbol} → USDC · Jupiter + MWA",
                            style = MonoCodeStyle.copy(fontSize = 11.sp, color = PgColors.TextSecondary),
                        )
                    }
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Outlined.Close, contentDescription = "Close", tint = PgColors.TextSecondary)
                }
            }

            if (!state.request.alertTitle.isNullOrBlank()) {
                Surface(
                    color = PgColors.CriticalSurface,
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, PgColors.CriticalRed.copy(alpha = 0.28f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = state.request.alertTitle,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = PgColors.TextPrimary,
                            fontWeight = FontWeight.Medium,
                        ),
                    )
                }
            }

            // Verified MWA Exit Receipt (flat card, no nested bordered box inside a bright green card)
            val receipt = state.receipt
            if (receipt != null) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(PgColors.SurfaceSubtle)
                        .border(1.dp, PgColors.Border, RoundedCornerShape(12.dp)),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(Icons.Outlined.CheckCircle, contentDescription = null, tint = PgColors.SeekerMintText, modifier = Modifier.size(20.dp))
                        Column {
                            Text(
                                "Verified MWA Exit Receipt",
                                style = MaterialTheme.typography.titleMedium.copy(color = PgColors.TextPrimary),
                            )
                            Text(
                                text = if (receipt.broadcastToMainnet) {
                                    "Broadcast to Solana Mainnet"
                                } else {
                                    "Signed via MWA · Not Broadcast (${receipt.executionMode})"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = PgColors.TextSecondary,
                            )
                        }
                    }

                    HorizontalDivider(color = PgColors.Divider)

                    Column(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (receipt.executionMode == "SOLANA_MEMO_PREVIEW_ONLY" ||
                            receipt.executionMode == "SOLANA_MEMO_FALLBACK_SIGNED"
                        ) {
                            ReceiptRow("Preview", "Solana Memo")
                        } else {
                            ReceiptRow("Route", "${receipt.symbol} → USDC · ${String.format(Locale.US, "$%.4f", receipt.outAmountUsdc)} est.")
                            ReceiptRow("Slippage", "${receipt.slippageBps} bps")
                        }
                        ReceiptRow("Signer", SolanaTxUtils.truncateAddress(receipt.signerPubkey, 6, 6))
                        if (receipt.memoText.isNotBlank()) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(3.dp),
                            ) {
                                Text("Memo", style = MaterialTheme.typography.bodySmall, color = PgColors.TextMuted)
                                Text(
                                    text = receipt.memoText,
                                    style = MonoCodeStyle.copy(fontSize = 10.5.sp, color = PgColors.TextSecondary),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }

                    HorizontalDivider(color = PgColors.Divider)

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .pgClickable(targetScale = 0.99f, haptic = false) {
                                sigCopy.copy("MWA Signature", receipt.signatureBase58)
                            }
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("Tx Signature (Base58)", style = MaterialTheme.typography.labelMedium, color = PgColors.TextMuted)
                            CopyFeedbackBadge(copied = sigCopy.copied)
                        }
                        Text(
                            text = receipt.signatureBase58,
                            style = MonoCodeStyle.copy(fontSize = 11.sp, color = PgColors.SeekerMintText),
                        )
                    }
                }

                CoinGeckoAttributionBar(
                    proofCount = state.proofs.size,
                    onOpenProofs = { onOpenProofs(state.proofs) },
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (receipt.broadcastToMainnet) {
                        PgOutlineButton(
                            onClick = {
                                val url = "https://solscan.io/tx/${receipt.signatureBase58}"
                                runCatching {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                                }
                            },
                            modifier = Modifier.weight(1f).height(42.dp),
                            borderColor = PgColors.BorderStrong,
                            contentPadding = PaddingValues(horizontal = 8.dp),
                        ) {
                            Icon(Icons.AutoMirrored.Outlined.OpenInNew, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(5.dp))
                            Text("Open on Solscan", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                    PgOutlineButton(
                        onClick = {
                            val modeNote = if (receipt.broadcastToMainnet) "Solana Mainnet Broadcast" else "MWA Dry-Run (${receipt.executionMode})"
                            val shareText = buildString {
                                append("PocketGuard Emergency Exit Receipt\n")
                                append("Route: ${receipt.symbol} -> USDC (${String.format(Locale.US, "$%.4f", receipt.outAmountUsdc)} est.)\n")
                                append("Mode: $modeNote\n")
                                append("Signer: ${receipt.signerPubkey}\n")
                                append("Signature: ${receipt.signatureBase58}\n")
                                if (receipt.broadcastToMainnet) {
                                    append("Solscan: https://solscan.io/tx/${receipt.signatureBase58}\n")
                                }
                                append(PocketGuardConstants.ATTRIBUTION_TEXT)
                            }
                            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_SUBJECT, "PocketGuard Exit Receipt (${receipt.symbol})")
                                putExtra(Intent.EXTRA_TEXT, shareText)
                            }
                            runCatching {
                                context.startActivity(Intent.createChooser(shareIntent, "Share Exit Receipt"))
                            }
                        },
                        modifier = Modifier.weight(1f).height(42.dp),
                        borderColor = PgColors.BorderStrong,
                        contentPadding = PaddingValues(horizontal = 8.dp),
                    ) {
                        Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(5.dp))
                        Text("Share Receipt", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                }

                PgOutlineButton(
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth().height(44.dp),
                    borderColor = PgColors.Border,
                ) {
                    Text("Done", fontWeight = FontWeight.SemiBold)
                }
                return@Column
            }

            val tx = state.txResponse
            val memoOnly = tx?.isMemoPreviewOnly == true
            val canBroadcast = tx?.canSignAndSendSwap == true

            // Quote Panel
            if (state.isLoadingQuote) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(112.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(PgColors.SurfaceSubtle)
                        .border(1.dp, PgColors.Border, RoundedCornerShape(10.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), color = PgColors.TextSecondary, strokeWidth = 2.dp)
                        Text("Fetching live Jupiter quote & CoinGecko depth…", style = MaterialTheme.typography.bodySmall, color = PgColors.TextSecondary)
                    }
                }
            } else {
                val q = state.quote ?: tx?.quoteSummary
                if (q != null) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(PgColors.SurfaceSubtle)
                            .border(1.dp, PgColors.Border, RoundedCornerShape(10.dp))
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("Estimated USDC out", style = MaterialTheme.typography.labelMedium, color = PgColors.TextMuted)
                            Text(
                                text = if (memoOnly) "--" else String.format(Locale.US, "$%.4f USDC", q.outAmountUsdc),
                                style = TabularNumberStyle.copy(fontSize = 18.sp, fontWeight = FontWeight.Bold, color = PgColors.TextPrimary),
                            )
                        }
                        HorizontalDivider(color = PgColors.Divider)
                        ReceiptRow("Jupiter route", q.routeLabels.joinToString(" → ").ifBlank { "--" })
                        ReceiptRow("Price impact", if (memoOnly) "--" else Formatters.formatPct(q.priceImpactPct))
                        if (q.coingeckoReferencePriceUsd > 0.0) {
                            ReceiptRow("CoinGecko ref price", Formatters.formatPrice(q.coingeckoReferencePriceUsd))
                        }
                        val spreadPct = q.coingeckoSpreadPct ?: run {
                            val eff = q.effectiveExitPriceUsd
                            val cg = q.coingeckoReferencePriceUsd
                            if (eff != null && eff > 0.0 && cg > 0.0) ((eff - cg) / cg) * 100.0 else null
                        }
                        if (spreadPct != null && !memoOnly) {
                            ReceiptRow("Jupiter vs CoinGecko", Formatters.formatPct(spreadPct))
                        }
                        if (q.coingeckoPoolLiquidityUsd > 0.0) {
                            ReceiptRow("CoinGecko pool depth", Formatters.formatCompactUsd(q.coingeckoPoolLiquidityUsd))
                        }
                        val resolvedDecimals = q.inputDecimals.takeIf { it > 0 } ?: state.request.decimals
                        val exitUi = q.inAmountUi ?: Formatters.atomicToUi(q.inAmountAtomic, resolvedDecimals)
                        ReceiptRow("Exit size", "${Formatters.formatTokenAmount(exitUi)} ${state.request.symbol}")
                    }
                }
            }

            // Human-Readable Exit Size Presets (25% / 50% / MAX from wallet, or $10 / $50 / $100 dry-run)
            run {
                val q = state.quote ?: tx?.quoteSummary
                val activeDecimals = (q?.inputDecimals?.takeIf { it > 0 } ?: state.request.decimals).coerceIn(0, 12)
                val refPrice = (q?.coingeckoReferencePriceUsd?.takeIf { it > 0.0 } ?: state.request.referencePriceUsd)
                val currentUi = q?.inAmountUi ?: Formatters.atomicToUi(state.request.amountAtomic, activeDecimals)
                val balUi = state.request.walletBalanceUi
                val hasBalance = balUi != null && balUi > 0.0

                val sizePresets = if (hasBalance) {
                    listOf(
                        "25%" to (balUi * 0.25),
                        "50%" to (balUi * 0.50),
                        "MAX" to balUi,
                    )
                } else if (refPrice > 0.0) {
                    listOf(
                        "\$10" to (10.0 / refPrice),
                        "\$50" to (50.0 / refPrice),
                        "\$100" to (100.0 / refPrice),
                    )
                } else {
                    listOf(
                        "100" to 100.0,
                        "500" to 500.0,
                        "1K" to 1000.0,
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = if (hasBalance) "Exit Size" else "Dry-Run Size",
                        style = MaterialTheme.typography.labelLarge,
                        color = PgColors.TextSecondary,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        sizePresets.forEach { (label, uiVal) ->
                            val selected = currentUi > 0.0 && abs(currentUi - uiVal) <= maxOf(0.0001, uiVal * 0.02)
                            Surface(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .pgClickable(targetScale = 0.95f) {
                                        val atomic = Formatters.uiToAtomic(uiVal, activeDecimals)
                                        onChangeAmountAtomic(atomic)
                                    },
                                color = if (selected) PgColors.SurfaceElevated else PgColors.SurfaceSubtle,
                                shape = RoundedCornerShape(6.dp),
                                border = BorderStroke(1.dp, if (selected) PgColors.BorderStrong else PgColors.Border),
                            ) {
                                Text(
                                    text = label,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                    style = MonoCodeStyle.copy(
                                        fontSize = 11.sp,
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                        color = if (selected) PgColors.TextPrimary else PgColors.TextSecondary,
                                    ),
                                )
                            }
                        }
                    }
                }
            }

            // Slippage Selector
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Max Slippage", style = MaterialTheme.typography.labelLarge, color = PgColors.TextSecondary)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(100, 150, 300).forEach { bps ->
                        val selected = state.request.slippageBps == bps
                        Surface(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .pgClickable(targetScale = 0.95f) { onChangeSlippage(bps) },
                            color = if (selected) PgColors.SurfaceElevated else PgColors.SurfaceSubtle,
                            shape = RoundedCornerShape(6.dp),
                            border = BorderStroke(1.dp, if (selected) PgColors.BorderStrong else PgColors.Border),
                        ) {
                            Text(
                                text = "${bps / 100.0}%",
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                style = MonoCodeStyle.copy(
                                    fontSize = 11.sp,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                    color = if (selected) PgColors.TextPrimary else PgColors.TextSecondary,
                                ),
                            )
                        }
                    }
                }
            }

            if (walletAddress != null && tx != null && !canBroadcast) {
                val warning = if (memoOnly) tx.fallbackReason ?: tx.simulationWarning else tx.simulationWarning
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(PgColors.SurfaceSubtle)
                        .border(1.dp, PgColors.WatchAmber.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Icon(Icons.Outlined.WarningAmber, contentDescription = null, tint = PgColors.WatchAmber, modifier = Modifier.size(17.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            if (memoOnly) "Sign-Only Memo Preview · Not Broadcast" else "Dry-Run Only · Not Broadcast",
                            style = MaterialTheme.typography.labelLarge.copy(color = PgColors.WatchAmber),
                        )
                        warning?.let {
                            Text(it, style = MaterialTheme.typography.bodySmall, color = PgColors.TextSecondary)
                        }
                        if (memoOnly && tx.memoFallbackTransactionBase64.isNullOrBlank()) {
                            Text("Memo preview unavailable", style = MaterialTheme.typography.bodySmall, color = PgColors.TextSecondary)
                        }
                    }
                }
            }

            if (!state.error.isNullOrBlank()) {
                Text(
                    text = state.error,
                    style = MaterialTheme.typography.bodySmall,
                    color = PgColors.CriticalRed,
                )
            }

            // Action Buttons
            if (walletAddress == null) {
                PgSolidButton(
                    onClick = onConnectWallet,
                    modifier = Modifier.fillMaxWidth().height(46.dp),
                    containerColor = PgColors.TextPrimary,
                    contentColor = PgColors.BgCanvas,
                ) {
                    Text("Connect Wallet via MWA", fontWeight = FontWeight.SemiBold)
                }
            } else if (tx != null) {
                val canSign = !state.isLoadingQuote && !state.isSigning
                if (canBroadcast) {
                    PgSolidButton(
                        onClick = onSignAndSendMainnet,
                        enabled = canSign,
                        modifier = Modifier.fillMaxWidth().height(46.dp),
                        containerColor = PgColors.CriticalRed,
                        contentColor = PgColors.TextPrimary,
                    ) {
                        if (state.isSigning) {
                            CircularProgressIndicator(modifier = Modifier.size(17.dp), color = PgColors.TextPrimary, strokeWidth = 2.dp)
                        } else {
                            Text("Sign & Send Swap (Mainnet)", fontWeight = FontWeight.SemiBold)
                        }
                    }
                    PgOutlineButton(
                        onClick = onSafeSignExit,
                        enabled = canSign,
                        modifier = Modifier.fillMaxWidth().height(42.dp),
                        borderColor = PgColors.Border,
                    ) {
                        Text("Sign Preview (Dry-Run)", color = PgColors.TextPrimary, fontWeight = FontWeight.Medium)
                    }
                } else {
                    PgSolidButton(
                        onClick = onSafeSignExit,
                        enabled = canSign && (!memoOnly || !tx.memoFallbackTransactionBase64.isNullOrBlank()),
                        modifier = Modifier.fillMaxWidth().height(46.dp),
                        containerColor = PgColors.WatchAmber,
                        contentColor = PgColors.BgCanvas,
                    ) {
                        if (state.isSigning) {
                            CircularProgressIndicator(modifier = Modifier.size(17.dp), color = PgColors.BgCanvas, strokeWidth = 2.dp)
                        } else {
                            Text(if (memoOnly) "Sign Memo Preview" else "Sign Preview (Dry-Run)", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }

            CoinGeckoAttributionBar(
                proofCount = state.proofs.size,
                onOpenProofs = { onOpenProofs(state.proofs) },
            )
        }
    }
}

@Composable
private fun ReceiptRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = PgColors.TextSecondary)
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = value,
            style = MonoCodeStyle.copy(fontSize = 11.sp, color = PgColors.TextPrimary),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
