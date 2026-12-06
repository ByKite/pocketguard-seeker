package com.pocketguard_seeker.ui.screens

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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import com.pocketguard_seeker.data.GuardRule
import com.pocketguard_seeker.data.PoolItem
import com.pocketguard_seeker.data.SeekerProfile
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.widget.Toast
import androidx.compose.ui.platform.LocalContext
import com.pocketguard_seeker.data.StreamState
import com.pocketguard_seeker.widget.PocketGuardWidgetReceiver
import com.pocketguard_seeker.ui.components.CoinGeckoAttributionBar
import com.pocketguard_seeker.ui.components.PoolDepthBadge
import com.pocketguard_seeker.ui.components.StatusTag
import com.pocketguard_seeker.ui.components.TokenAvatar
import com.pocketguard_seeker.ui.theme.MonoCodeStyle
import com.pocketguard_seeker.ui.theme.PgColors
import com.pocketguard_seeker.ui.theme.TabularNumberStyle
import com.pocketguard_seeker.wallet.SolanaTxUtils

private enum class PoolFilter(val label: String) {
    ALL("All Pools"),
    LONG_TAIL("Long-Tail"),
    GUARDED("Guarded"),
}

@Composable
fun ShieldScreen(
    walletAddress: String?,
    seekerProfile: SeekerProfile?,
    isWalletBusy: Boolean,
    isServiceRunning: Boolean,
    streamState: StreamState,
    watchlist: List<PoolItem>,
    searchQuery: String,
    searchResults: List<PoolItem>?,
    isSearching: Boolean,
    isLoadingWatchlist: Boolean,
    watchlistError: String?,
    rules: List<GuardRule>,
    proofs: List<ApiProof>,
    isRunningDrill: Boolean,
    drillBanner: String?,
    onConnectWallet: () -> Unit,
    onOpenWalletProfile: () -> Unit,
    onToggleGuardService: (Boolean) -> Unit,
    onRunDrainDrill: () -> Unit,
    onRefreshWatchlist: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onSelectPool: (PoolItem) -> Unit,
    onConfigureRule: (PoolItem) -> Unit,
    onOpenExitForPool: (PoolItem) -> Unit,
    onOpenProofs: (List<ApiProof>) -> Unit,
) {
    var filter by remember { mutableStateOf(PoolFilter.ALL) }
    val context = LocalContext.current
    val ruleByMint = remember(rules) { rules.associateBy { it.tokenMint } }
    val skrPool = remember(watchlist) { watchlist.firstOrNull { it.isSeekerNative } }

    val listSource = if (searchQuery.isNotBlank() && searchResults != null) {
        searchResults
    } else {
        watchlist.filterNot { it.isSeekerNative && filter == PoolFilter.ALL }
    }

    val filteredPools = remember(listSource, filter, ruleByMint) {
        when (filter) {
            PoolFilter.ALL -> listSource
            PoolFilter.LONG_TAIL -> listSource.filter { it.category == "LONG_TAIL_WATCH" || it.liquidityUsd < 250_000.0 }
            PoolFilter.GUARDED -> watchlist.filter { ruleByMint.containsKey(it.tokenMint) }
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(PgColors.BgCanvas),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // 1. Tactical Top Bar: Brand + MWA Wallet Capsule
        item(key = "top_bar") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(PgColors.SeekerMintBg)
                            .border(1.dp, PgColors.SeekerMint.copy(alpha = 0.45f), RoundedCornerShape(8.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Shield,
                            contentDescription = null,
                            tint = PgColors.SeekerMint,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    Column {
                        Text(
                            text = "PocketGuard",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = PgColors.TextPrimary,
                        )
                        Text(
                            text = "SEEKER SHIELD · SOLANA",
                            style = MonoCodeStyle.copy(fontSize = 9.sp, color = PgColors.TextMuted),
                        )
                    }
                }

                WalletCapsule(
                    walletAddress = walletAddress,
                    profile = seekerProfile,
                    isBusy = isWalletBusy,
                    onConnect = onConnectWallet,
                    onOpenProfile = onOpenWalletProfile,
                )
            }
        }

        // 2. Background Foreground Guard Service Toggle Strip
        item(key = "guard_bar") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(PgColors.Surface)
                    .border(
                        1.dp,
                        if (isServiceRunning) PgColors.SeekerMint.copy(alpha = 0.35f) else PgColors.Border,
                        RoundedCornerShape(10.dp),
                    )
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    val dotColor = when {
                        !isServiceRunning -> PgColors.TextMuted
                        streamState == StreamState.LIVE_SSE -> PgColors.SeekerMint
                        else -> PgColors.WatchAmber
                    }
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(dotColor),
                    )
                    Column {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = "Background Drain Guard",
                                style = MaterialTheme.typography.titleSmall,
                                color = PgColors.TextPrimary,
                            )
                            StatusTag(
                                label = if (isServiceRunning) streamState.label else "OFF",
                                color = dotColor,
                            )
                        }
                        Text(
                            text = if (isServiceRunning) {
                                "Foreground SSE active · ${rules.size} rule(s) armed"
                            } else {
                                "Enable for persistent lock-screen drain alerts"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = PgColors.TextSecondary,
                        )
                    }
                }
                Switch(
                    checked = isServiceRunning,
                    onCheckedChange = onToggleGuardService,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = PgColors.BgCanvas,
                        checkedTrackColor = PgColors.SeekerMint,
                        uncheckedThumbColor = PgColors.TextSecondary,
                        uncheckedTrackColor = PgColors.BgCanvas,
                        uncheckedBorderColor = PgColors.Border,
                    ),
                )
            }
        }

        // 3. Pinned Seeker ($SKR) Native Shield Card
        if (skrPool != null) {
            item(key = "skr_card") {
                SeekerNativeShieldCard(
                    pool = skrPool,
                    rule = ruleByMint[skrPool.tokenMint],
                    onInspect = { onSelectPool(skrPool) },
                    onConfigureRule = { onConfigureRule(skrPool) },
                    onQuickExit = { onOpenExitForPool(skrPool) },
                )
            }
        }

        // 4. Phone-Native Highlight CTA: Run Lock-Screen Drain Drill
        item(key = "drill_cta") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(PgColors.Surface)
                    .border(1.dp, PgColors.CriticalRed.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Lock-Screen Emergency Drill",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = PgColors.TextPrimary,
                        )
                        Text(
                            text = "Fires live-quoted red alert notification + vibration + MWA USDC exit.",
                            style = MaterialTheme.typography.bodySmall,
                            color = PgColors.TextSecondary,
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Icon(
                        imageVector = Icons.Outlined.NotificationsActive,
                        contentDescription = null,
                        tint = PgColors.CriticalRed,
                        modifier = Modifier.size(20.dp),
                    )
                }

                Button(
                    onClick = onRunDrainDrill,
                    enabled = !isRunningDrill,
                    modifier = Modifier.fillMaxWidth().height(44.dp),
                    shape = RoundedCornerShape(8.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = PgColors.CriticalRed,
                        contentColor = PgColors.TextPrimary,
                    ),
                ) {
                    if (isRunningDrill) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), color = PgColors.TextPrimary, strokeWidth = 2.dp)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Triggering Live CoinGecko Drill…", fontWeight = FontWeight.SemiBold)
                    } else {
                        Icon(Icons.Outlined.Bolt, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Run Lock-Screen Drain Drill", fontWeight = FontWeight.Bold)
                    }
                }

                if (!drillBanner.isNullOrBlank()) {
                    Text(
                        text = drillBanner,
                        style = MonoCodeStyle.copy(fontSize = 11.sp, color = PgColors.SeekerMint),
                    )
                }
            }
        }

        // 4b. Above-the-fold CoinGecko Attribution + Live Proof + Pin Widget
        item(key = "attribution_top") {
            CoinGeckoAttributionBar(
                proofCount = proofs.size,
                onOpenProofs = { onOpenProofs(proofs) },
            )
        }

        // 5. Search & Filter Header
        item(key = "search_filter") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = onSearchQueryChange,
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    placeholder = {
                        Text("Search any Solana token or mint…", color = PgColors.TextMuted, fontSize = 13.sp)
                    },
                    leadingIcon = {
                        Icon(Icons.Outlined.Search, contentDescription = null, tint = PgColors.TextSecondary, modifier = Modifier.size(18.dp))
                    },
                    trailingIcon = {
                        if (searchQuery.isNotBlank()) {
                            IconButton(onClick = { onSearchQueryChange("") }) {
                                Icon(Icons.Outlined.Close, contentDescription = "Clear", tint = PgColors.TextSecondary, modifier = Modifier.size(16.dp))
                            }
                        } else {
                            IconButton(onClick = onRefreshWatchlist) {
                                Icon(Icons.Outlined.Refresh, contentDescription = "Refresh", tint = PgColors.TextSecondary, modifier = Modifier.size(18.dp))
                            }
                        }
                    },
                    shape = RoundedCornerShape(8.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = PgColors.SeekerMint,
                        unfocusedBorderColor = PgColors.Border,
                        focusedContainerColor = PgColors.Surface,
                        unfocusedContainerColor = PgColors.Surface,
                        focusedTextColor = PgColors.TextPrimary,
                        unfocusedTextColor = PgColors.TextPrimary,
                    ),
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        PoolFilter.entries.forEach { tab ->
                            val selected = filter == tab
                            Surface(
                                modifier = Modifier.clickable { filter = tab },
                                color = if (selected) PgColors.SurfaceElevated else PgColors.BgCanvas,
                                shape = RoundedCornerShape(6.dp),
                                border = BorderStroke(1.dp, if (selected) PgColors.SeekerMint.copy(alpha = 0.6f) else PgColors.Border),
                            ) {
                                Text(
                                    text = if (tab == PoolFilter.GUARDED) "${tab.label} (${rules.size})" else tab.label,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        color = if (selected) PgColors.TextPrimary else PgColors.TextSecondary,
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                    ),
                                )
                            }
                        }
                    }
                    Text(
                        text = "${filteredPools.size} POOLS",
                        style = MonoCodeStyle.copy(fontSize = 10.sp, color = PgColors.TextMuted),
                    )
                }
            }
        }

        // 6. Pool Watchlist Rows
        if ((isLoadingWatchlist && watchlist.isEmpty()) || isSearching) {
            item(key = "loading") {
                Box(modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = PgColors.SeekerMint, strokeWidth = 2.dp)
                }
            }
        } else if (!watchlistError.isNullOrBlank() && watchlist.isEmpty()) {
            item(key = "error") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(PgColors.Surface)
                        .border(1.dp, PgColors.Border, RoundedCornerShape(8.dp))
                        .padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(watchlistError, style = MaterialTheme.typography.bodySmall, color = PgColors.CriticalRed)
                    OutlinedButton(onClick = onRefreshWatchlist) {
                        Text("Retry Live Feed")
                    }
                }
            }
        } else if (filteredPools.isEmpty()) {
            item(key = "empty") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(PgColors.Surface)
                        .border(1.dp, PgColors.Border, RoundedCornerShape(8.dp))
                        .padding(20.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = if (filter == PoolFilter.GUARDED) {
                            "No custom drain rules yet. Tap any token or \$SKR to set a liquidity floor."
                        } else {
                            "No matching Solana pools found."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = PgColors.TextSecondary,
                    )
                }
            }
        } else {
            item(key = "pool_list_container_top") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(PgColors.Surface)
                        .border(1.dp, PgColors.Border, RoundedCornerShape(10.dp)),
                ) {
                    filteredPools.forEachIndexed { idx, pool ->
                        PoolRow(
                            pool = pool,
                            hasRule = ruleByMint.containsKey(pool.tokenMint),
                            onClick = { onSelectPool(pool) },
                        )
                        if (idx < filteredPools.lastIndex) {
                            HorizontalDivider(color = PgColors.Divider, thickness = 1.dp)
                        }
                    }
                }
            }
        }

        // 7. Pin Glance 4x2 Desktop Widget Strip + Attribution Footer
        item(key = "pin_widget") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(PgColors.Surface)
                    .border(1.dp, PgColors.Border, RoundedCornerShape(8.dp))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("4×2 Home-Screen Shield Widget", style = MaterialTheme.typography.titleSmall)
                    Text(
                        "Live SKR / SOL / JUP / BONK status on your phone desktop.",
                        style = MaterialTheme.typography.bodySmall,
                        color = PgColors.TextSecondary,
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                OutlinedButton(
                    onClick = {
                        val mgr = AppWidgetManager.getInstance(context)
                        val provider = ComponentName(context, PocketGuardWidgetReceiver::class.java)
                        if (mgr.isRequestPinAppWidgetSupported) {
                            mgr.requestPinAppWidget(provider, null, null)
                        } else {
                            Toast.makeText(context, "Add PocketGuard Shield from launcher Widgets", Toast.LENGTH_SHORT).show()
                        }
                    },
                    shape = RoundedCornerShape(6.dp),
                    border = BorderStroke(1.dp, PgColors.SeekerMint.copy(alpha = 0.6f)),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                ) {
                    Text("Pin Widget", style = MonoCodeStyle.copy(fontSize = 11.sp, color = PgColors.SeekerMint, fontWeight = FontWeight.SemiBold))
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
private fun WalletCapsule(
    walletAddress: String?,
    profile: SeekerProfile?,
    isBusy: Boolean,
    onConnect: () -> Unit,
    onOpenProfile: () -> Unit,
) {
    if (walletAddress == null) {
        Surface(
            modifier = Modifier.clickable(enabled = !isBusy, onClick = onConnect),
            color = PgColors.SurfaceElevated,
            shape = RoundedCornerShape(8.dp),
            border = BorderStroke(1.dp, PgColors.SeekerMint.copy(alpha = 0.55f)),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (isBusy) {
                    CircularProgressIndicator(modifier = Modifier.size(14.dp), color = PgColors.SeekerMint, strokeWidth = 2.dp)
                } else {
                    Icon(Icons.Outlined.AccountBalanceWallet, contentDescription = null, tint = PgColors.SeekerMint, modifier = Modifier.size(15.dp))
                }
                Text(
                    text = "Connect MWA",
                    style = MaterialTheme.typography.labelLarge.copy(color = PgColors.SeekerMint),
                )
            }
        }
    } else {
        val verifiedTier = profile?.takeUnless { it.isRpcVerificationUnavailable }?.tier
        val isOwned = profile?.ownershipVerified == true
        val isPriorityActive = isOwned && profile.priorityPollingSec <= 10
        val badgeText = when {
            profile?.isRpcVerificationUnavailable == true -> "RPC DEGRADED"
            isPriorityActive -> if (verifiedTier == "SEEKER_GENESIS_PRIORITY") "SGT · 10S" else "SKR · 10S"
            isOwned -> "MWA · 30S"
            verifiedTier == "SEEKER_GENESIS_PRIORITY" -> "SGT · VERIFY"
            verifiedTier == "SKR_HOLDER_PRIORITY" -> "SKR · VERIFY"
            verifiedTier == null || verifiedTier == "UNVERIFIED" -> "VERIFY MWA"
            else -> "VERIFY MWA"
        }
        val badgeColor = when {
            isPriorityActive -> PgColors.SeekerMint
            isOwned -> PgColors.SafeGreen
            verifiedTier == "SEEKER_GENESIS_PRIORITY" -> PgColors.SeekerMint
            verifiedTier == "SKR_HOLDER_PRIORITY" -> PgColors.SafeGreen
            else -> PgColors.WatchAmber
        }
        Surface(
            modifier = Modifier.clickable(onClick = onOpenProfile),
            color = PgColors.Surface,
            shape = RoundedCornerShape(8.dp),
            border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.45f)),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(Icons.Outlined.VerifiedUser, contentDescription = null, tint = badgeColor, modifier = Modifier.size(14.dp))
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = SolanaTxUtils.truncateAddress(walletAddress, 4, 4),
                        style = MonoCodeStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = PgColors.TextPrimary),
                    )
                    Text(
                        text = badgeText,
                        style = MonoCodeStyle.copy(fontSize = 9.sp, fontWeight = FontWeight.Bold, color = badgeColor),
                    )
                }
            }
        }
    }
}

@Composable
private fun SeekerNativeShieldCard(
    pool: PoolItem,
    rule: GuardRule?,
    onInspect: () -> Unit,
    onConfigureRule: () -> Unit,
    onQuickExit: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(PgColors.Surface)
            .border(1.dp, PgColors.SeekerMint.copy(alpha = 0.42f), RoundedCornerShape(10.dp))
            .clickable(onClick = onInspect)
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
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                TokenAvatar(symbol = pool.symbol, imageUrl = pool.imageUrl, isSeekerNative = true, size = 40.dp)
                Column {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = "Seeker (\$SKR)",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = PgColors.TextPrimary,
                        )
                        StatusTag(label = "SEEKER NATIVE", color = PgColors.SeekerMint)
                    }
                    Text(
                        text = "${pool.pairLabel} · ${pool.dex.uppercase()}",
                        style = MonoCodeStyle.copy(fontSize = 11.sp, color = PgColors.TextSecondary),
                    )
                }
            }
            PoolDepthBadge(score = pool.riskScore, grade = pool.riskGrade)
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column {
                Text("LIVE PRICE", style = MonoCodeStyle.copy(fontSize = 10.sp, color = PgColors.TextMuted))
                Text(
                    text = Formatters.formatPrice(pool.priceUsd),
                    style = TabularNumberStyle.copy(fontSize = 18.sp, fontWeight = FontWeight.Bold, color = PgColors.TextPrimary),
                )
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("POOL DEPTH", style = MonoCodeStyle.copy(fontSize = 10.sp, color = PgColors.TextMuted))
                Text(
                    text = Formatters.formatCompactUsd(pool.liquidityUsd),
                    style = TabularNumberStyle.copy(fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = PgColors.TextPrimary),
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text("24H", style = MonoCodeStyle.copy(fontSize = 10.sp, color = PgColors.TextMuted))
                Text(
                    text = Formatters.formatPct(pool.change24hPct),
                    style = TabularNumberStyle.copy(
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (pool.change24hPct >= 0) PgColors.SafeGreen else PgColors.CriticalRed,
                    ),
                )
            }
        }

        Text(
            text = buildString {
                append("Pool depth snapshot · Tap for 4-point RPC & holder audit")
                if (rule != null) {
                    append(" · Floor ${Formatters.formatCompactUsd(rule.minLiquidityUsd)}")
                }
            },
            style = MaterialTheme.typography.bodySmall,
            color = PgColors.TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedButton(
                onClick = onConfigureRule,
                modifier = Modifier.weight(1f).height(38.dp),
                shape = RoundedCornerShape(8.dp),
                border = BorderStroke(1.dp, if (rule != null) PgColors.SeekerMint else PgColors.Border),
                contentPadding = PaddingValues(horizontal = 8.dp),
            ) {
                Icon(Icons.Outlined.Tune, contentDescription = null, tint = PgColors.SeekerMint, modifier = Modifier.size(15.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (rule != null) "Edit \$SKR Guard" else "Set \$SKR Guard",
                    style = MaterialTheme.typography.labelLarge.copy(color = PgColors.TextPrimary),
                )
            }
            OutlinedButton(
                onClick = onQuickExit,
                modifier = Modifier.weight(1f).height(38.dp),
                shape = RoundedCornerShape(8.dp),
                border = BorderStroke(1.dp, PgColors.Border),
                contentPadding = PaddingValues(horizontal = 8.dp),
            ) {
                Text(
                    text = "Exit to USDC",
                    style = MaterialTheme.typography.labelLarge.copy(color = PgColors.WatchAmber),
                )
            }
        }
    }
}

@Composable
private fun PoolRow(
    pool: PoolItem,
    hasRule: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 11.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            TokenAvatar(
                symbol = pool.symbol,
                imageUrl = pool.imageUrl,
                isSeekerNative = pool.isSeekerNative,
                size = 34.dp,
            )
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Text(
                        text = pool.symbol,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = PgColors.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (hasRule) {
                        StatusTag(label = "GUARDED", color = PgColors.SeekerMint)
                    } else if (pool.category == "LONG_TAIL_WATCH") {
                        StatusTag(label = "THIN", color = PgColors.WatchAmber)
                    }
                }
                Text(
                    text = "${pool.dex} · Liq ${Formatters.formatCompactUsd(pool.liquidityUsd)} · ${Formatters.formatPoolAge(pool.poolAgeHours)}",
                    style = MonoCodeStyle.copy(fontSize = 10.sp, color = PgColors.TextSecondary),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Spacer(modifier = Modifier.width(8.dp))

        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = Formatters.formatPrice(pool.priceUsd),
                style = TabularNumberStyle.copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = PgColors.TextPrimary),
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = Formatters.formatPct(pool.change24hPct),
                    style = TabularNumberStyle.copy(
                        fontSize = 11.sp,
                        color = if (pool.change24hPct >= 0) PgColors.SafeGreen else PgColors.CriticalRed,
                    ),
                )
                PoolDepthBadge(score = pool.riskScore, grade = pool.riskGrade)
            }
        }
    }
}
