package com.pocketguard_seeker.ui.screens

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pocketguard_seeker.data.ApiProof
import com.pocketguard_seeker.data.Formatters
import com.pocketguard_seeker.data.GuardRule
import com.pocketguard_seeker.data.PocketGuardConstants
import com.pocketguard_seeker.data.PoolItem
import com.pocketguard_seeker.data.RiskGrade
import com.pocketguard_seeker.data.SeekerProfile
import com.pocketguard_seeker.data.StreamState
import com.pocketguard_seeker.data.WalletHolding
import com.pocketguard_seeker.ui.components.PgEaseOut
import com.pocketguard_seeker.ui.components.PgOutlineButton
import com.pocketguard_seeker.ui.components.PgSolidButton
import com.pocketguard_seeker.ui.components.PinnedAttributionFooter
import com.pocketguard_seeker.ui.components.PoolDepthBadge
import com.pocketguard_seeker.ui.components.ShieldPoolSkeletonList
import com.pocketguard_seeker.ui.components.StatusTag
import com.pocketguard_seeker.ui.components.TokenAvatar
import com.pocketguard_seeker.ui.components.pgAnimateContentSize
import com.pocketguard_seeker.ui.components.pgClickable
import com.pocketguard_seeker.ui.theme.MonoCodeStyle
import com.pocketguard_seeker.ui.theme.PgColors
import com.pocketguard_seeker.ui.theme.TabularNumberStyle
import com.pocketguard_seeker.wallet.SolanaTxUtils
import com.pocketguard_seeker.widget.PocketGuardWidgetReceiver

private enum class PoolFilter(val label: String) {
    ALL("All"),
    MY_BAGS("My Bags"),
    LONG_TAIL("Long-Tail"),
    GUARDED("Guarded"),
}

@OptIn(ExperimentalMaterial3Api::class)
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
    isRefreshingWatchlist: Boolean,
    watchlistError: String?,
    rules: List<GuardRule>,
    proofs: List<ApiProof>,
    isArmingAllBags: Boolean,
    isRunningDrill: Boolean,
    drillBanner: String?,
    onConnectWallet: () -> Unit,
    onOpenWalletProfile: () -> Unit,
    onArmAllBags: () -> Unit,
    onSelectHolding: (WalletHolding) -> Unit,
    onConfigureHoldingRule: (WalletHolding) -> Unit,
    onOpenExitForHolding: (WalletHolding) -> Unit,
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
    var searchExpanded by remember { mutableStateOf(false) }
    var isSearchFocused by remember { mutableStateOf(false) }
    val showSearchBar = searchExpanded || searchQuery.isNotBlank()
    val context = LocalContext.current
    val ruleByMint = remember(rules) { rules.associateBy { it.tokenMint } }
    val skrPool = remember(watchlist) { watchlist.firstOrNull { it.isSeekerNative } }

    val listSource = if (searchQuery.isNotBlank() && searchResults != null) {
        searchResults
    } else {
        watchlist.filterNot { it.isSeekerNative && filter == PoolFilter.ALL }
    }

    val walletBags = remember(seekerProfile) {
        seekerProfile?.holdings
            ?.filter { it.mint.isNotBlank() && it.amountUi > 0.0 && it.mint !in PocketGuardConstants.STABLECOIN_MINTS }
            ?: emptyList()
    }

    val filteredPools = remember(listSource, filter, ruleByMint) {
        when (filter) {
            PoolFilter.ALL -> listSource
            PoolFilter.MY_BAGS -> emptyList()
            PoolFilter.LONG_TAIL -> listSource.filter { it.category == "LONG_TAIL_WATCH" || it.liquidityUsd < 250_000.0 }
            PoolFilter.GUARDED -> watchlist.filter { ruleByMint.containsKey(it.tokenMint) }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(PgColors.BgCanvas),
    ) {
        PullToRefreshBox(
            isRefreshing = isRefreshingWatchlist,
            onRefresh = onRefreshWatchlist,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                // 1. Quiet Top Bar + On-Demand Search Bar (zero permanent height cost above the fold)
                item(key = "top_bar") {
                    Column(modifier = Modifier.fillMaxWidth()) {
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
                                        .size(28.dp)
                                        .clip(RoundedCornerShape(7.dp))
                                        .background(PgColors.SurfaceElevated)
                                        .border(1.dp, PgColors.Border, RoundedCornerShape(7.dp)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Shield,
                                        contentDescription = null,
                                        tint = PgColors.TextPrimary,
                                        modifier = Modifier.size(15.dp),
                                    )
                                }
                                Text(
                                    text = "PocketGuard",
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.SemiBold,
                                    ),
                                    color = PgColors.TextPrimary,
                                )
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Surface(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .pgClickable(targetScale = 0.94f) {
                                            if (showSearchBar) {
                                                searchExpanded = false
                                                if (searchQuery.isNotBlank()) onSearchQueryChange("")
                                            } else {
                                                searchExpanded = true
                                            }
                                        },
                                    color = if (showSearchBar) PgColors.SurfaceElevated else PgColors.Surface,
                                    shape = RoundedCornerShape(8.dp),
                                    border = BorderStroke(
                                        1.dp,
                                        if (showSearchBar) PgColors.BorderStrong else PgColors.Border,
                                    ),
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = if (showSearchBar) Icons.Outlined.Close else Icons.Outlined.Search,
                                            contentDescription = if (showSearchBar) "Close search" else "Search pools",
                                            tint = if (showSearchBar) PgColors.TextPrimary else PgColors.TextSecondary,
                                            modifier = Modifier.size(16.dp),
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

                        AnimatedVisibility(
                            visible = showSearchBar,
                            enter = fadeIn(tween(170, easing = PgEaseOut)) + expandVertically(tween(180, easing = PgEaseOut)),
                            exit = fadeOut(tween(140, easing = PgEaseOut)) + shrinkVertically(tween(160, easing = PgEaseOut)),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 8.dp)
                                    .height(40.dp)
                                    .clip(RoundedCornerShape(9.dp))
                                    .background(PgColors.Surface)
                                    .border(
                                        1.dp,
                                        if (isSearchFocused) PgColors.BorderStrong else PgColors.Border,
                                        RoundedCornerShape(9.dp),
                                    )
                                    .padding(start = 11.dp, end = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                            Icon(
                                imageVector = Icons.Outlined.Search,
                                contentDescription = null,
                                tint = PgColors.TextMuted,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Box(
                                modifier = Modifier.weight(1f),
                                contentAlignment = Alignment.CenterStart,
                            ) {
                                if (searchQuery.isEmpty()) {
                                    Text(
                                        text = "Search Solana token or mint…",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = PgColors.TextMuted,
                                        maxLines = 1,
                                    )
                                }
                                BasicTextField(
                                    value = searchQuery,
                                    onValueChange = onSearchQueryChange,
                                    singleLine = true,
                                    textStyle = MaterialTheme.typography.bodyMedium.copy(color = PgColors.TextPrimary),
                                    cursorBrush = SolidColor(PgColors.TextPrimary),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .onFocusChanged { isSearchFocused = it.isFocused },
                                )
                            }
                            if (searchQuery.isNotBlank()) {
                                IconButton(
                                    onClick = { onSearchQueryChange("") },
                                    modifier = Modifier.size(32.dp),
                                ) {
                                    Icon(
                                        Icons.Outlined.Close,
                                        contentDescription = "Clear",
                                        tint = PgColors.TextSecondary,
                                        modifier = Modifier.size(15.dp),
                                    )
                                }
                            }
                        }
                    }
                }
                }

                // 3. Unified Protection Control Strip: Drain Guard Live Status + Switch + 1-Tap Drain Drill
                item(key = "protection_strip") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .pgAnimateContentSize()
                            .clip(RoundedCornerShape(11.dp))
                            .background(PgColors.Surface)
                            .border(1.dp, PgColors.Border, RoundedCornerShape(11.dp))
                            .padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalArrangement = Arrangement.spacedBy(7.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(7.dp),
                            ) {
                                val dotColor = when {
                                    !isServiceRunning -> PgColors.TextMuted
                                    streamState == StreamState.LIVE_SSE -> PgColors.SeekerMint
                                    else -> PgColors.WatchAmber
                                }
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(dotColor),
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Drain Guard",
                                        style = MaterialTheme.typography.titleSmall.copy(
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                        ),
                                        color = PgColors.TextPrimary,
                                        maxLines = 1,
                                    )
                                    Text(
                                        text = if (isServiceRunning) {
                                            val mode = if (streamState == StreamState.LIVE_SSE) "Live SSE" else streamState.label
                                            "$mode · ${rules.size} armed"
                                        } else {
                                            "Paused · Tap switch to arm"
                                        },
                                        style = MonoCodeStyle.copy(fontSize = 10.sp, color = PgColors.TextSecondary),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Switch(
                                    checked = isServiceRunning,
                                    onCheckedChange = onToggleGuardService,
                                    modifier = Modifier.scale(0.76f),
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = PgColors.BgCanvas,
                                        checkedTrackColor = PgColors.SeekerMint,
                                        uncheckedThumbColor = PgColors.TextSecondary,
                                        uncheckedTrackColor = PgColors.SurfaceElevated,
                                        uncheckedBorderColor = PgColors.Border,
                                    ),
                                )

                                PgSolidButton(
                                    onClick = onRunDrainDrill,
                                    enabled = !isRunningDrill,
                                    containerColor = PgColors.CriticalRed,
                                    contentColor = PgColors.TextPrimary,
                                    modifier = Modifier.height(32.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                ) {
                                    if (isRunningDrill) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(13.dp),
                                            color = PgColors.TextPrimary,
                                            strokeWidth = 2.dp,
                                        )
                                        Spacer(modifier = Modifier.width(5.dp))
                                        Text("Drilling…", fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                                    } else {
                                        Icon(Icons.Outlined.Bolt, contentDescription = null, modifier = Modifier.size(14.dp))
                                        Spacer(modifier = Modifier.width(3.dp))
                                        Text("Drain Drill", fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                            }
                        }

                        if (!drillBanner.isNullOrBlank()) {
                            HorizontalDivider(color = PgColors.Divider, thickness = 1.dp)
                            Text(
                                text = drillBanner,
                                style = MonoCodeStyle.copy(fontSize = 10.5.sp, color = PgColors.SeekerMintText),
                            )
                        }
                    }
                }

                // 4. Focal Asset Terminal Hero Card: Seeker ($SKR)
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

                // 5. Filter Capsules + Explicit "Pool Health" Column Context
                item(key = "filter_header") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            PoolFilter.entries.forEach { tab ->
                                val selected = filter == tab
                                Surface(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .pgClickable(targetScale = 0.96f) { filter = tab },
                                    color = if (selected) PgColors.SurfaceElevated else PgColors.BgCanvas,
                                    shape = RoundedCornerShape(6.dp),
                                    border = BorderStroke(
                                        1.dp,
                                        if (selected) PgColors.BorderStrong else PgColors.Border,
                                    ),
                                ) {
                                    Text(
                                        text = when (tab) {
                                            PoolFilter.GUARDED -> "${tab.label} (${rules.size})"
                                            PoolFilter.MY_BAGS -> if (walletBags.isNotEmpty()) "${tab.label} (${walletBags.size})" else tab.label
                                            else -> tab.label
                                        },
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontSize = 11.sp,
                                            color = if (selected) PgColors.TextPrimary else PgColors.TextSecondary,
                                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                        ),
                                    )
                                }
                            }
                        }
                        Text(
                            text = if (filter == PoolFilter.MY_BAGS) {
                                "Bags · ${walletBags.size}"
                            } else {
                                "Health · ${filteredPools.size}"
                            },
                            style = TabularNumberStyle.copy(fontSize = 10.5.sp, color = PgColors.TextMuted),
                        )
                    }
                }

                // 6. Live Pool Watchlist or My Bags Wallet Holdings
                if (filter == PoolFilter.MY_BAGS) {
                    item(key = "my_bags_panel") {
                        MyBagsPanel(
                            walletAddress = walletAddress,
                            profile = seekerProfile,
                            bags = walletBags,
                            ruleByMint = ruleByMint,
                            isArmingAll = isArmingAllBags,
                            onConnectWallet = onConnectWallet,
                            onOpenWalletProfile = onOpenWalletProfile,
                            onArmAllBags = onArmAllBags,
                            onSelectHolding = onSelectHolding,
                            onConfigureHoldingRule = onConfigureHoldingRule,
                            onOpenExitForHolding = onOpenExitForHolding,
                        )
                    }
                } else if ((isLoadingWatchlist && watchlist.isEmpty()) || isSearching) {
                    item(key = "loading_skeleton") {
                        ShieldPoolSkeletonList(count = 6)
                    }
                } else if (!watchlistError.isNullOrBlank() && watchlist.isEmpty()) {
                    item(key = "error") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(PgColors.Surface)
                                .border(1.dp, PgColors.Border, RoundedCornerShape(12.dp))
                                .padding(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(watchlistError, style = MaterialTheme.typography.bodySmall, color = PgColors.CriticalRed)
                            PgOutlineButton(onClick = onRefreshWatchlist, modifier = Modifier.height(36.dp)) {
                                Text("Retry Live Feed", fontSize = 12.sp)
                            }
                        }
                    }
                } else if (filteredPools.isEmpty()) {
                    item(key = "empty") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(PgColors.Surface)
                                .border(1.dp, PgColors.Border, RoundedCornerShape(12.dp))
                                .padding(20.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = if (filter == PoolFilter.GUARDED) {
                                    "No guard rules armed. Tap any token or \$SKR to set a liquidity floor."
                                } else {
                                    "No matching Solana pools found."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = PgColors.TextSecondary,
                            )
                        }
                    }
                } else {
                    item(key = "pool_list") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .pgAnimateContentSize()
                                .clip(RoundedCornerShape(12.dp))
                                .background(PgColors.Surface)
                                .border(1.dp, PgColors.Border, RoundedCornerShape(12.dp)),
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

                // 7. Compact Home-Screen Widget Pin Row
                item(key = "pin_widget") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(PgColors.Surface)
                            .border(1.dp, PgColors.Border, RoundedCornerShape(12.dp))
                            .padding(horizontal = 14.dp, vertical = 11.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "4×2 Home-Screen Widget",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Medium),
                                color = PgColors.TextPrimary,
                            )
                            Text(
                                "\$SKR + your armed guard tokens on home screen.",
                                style = MaterialTheme.typography.bodySmall,
                                color = PgColors.TextSecondary,
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        PgOutlineButton(
                            onClick = {
                                val mgr = AppWidgetManager.getInstance(context)
                                val provider = ComponentName(context, PocketGuardWidgetReceiver::class.java)
                                if (mgr.isRequestPinAppWidgetSupported) {
                                    mgr.requestPinAppWidget(provider, null, null)
                                } else {
                                    Toast.makeText(context, "Add PocketGuard Shield from launcher Widgets", Toast.LENGTH_SHORT).show()
                                }
                            },
                            modifier = Modifier.height(34.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                        ) {
                            Text("Pin Widget", style = MaterialTheme.typography.labelMedium.copy(color = PgColors.TextPrimary))
                        }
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
private fun WalletCapsule(
    walletAddress: String?,
    profile: SeekerProfile?,
    isBusy: Boolean,
    onConnect: () -> Unit,
    onOpenProfile: () -> Unit,
) {
    if (walletAddress == null) {
        Surface(
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .pgClickable(enabled = !isBusy, targetScale = 0.97f, onClick = onConnect),
            color = PgColors.SurfaceElevated,
            shape = RoundedCornerShape(8.dp),
            border = BorderStroke(1.dp, PgColors.BorderStrong),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (isBusy) {
                    CircularProgressIndicator(modifier = Modifier.size(13.dp), color = PgColors.TextPrimary, strokeWidth = 2.dp)
                } else {
                    Icon(Icons.Outlined.AccountBalanceWallet, contentDescription = null, tint = PgColors.TextPrimary, modifier = Modifier.size(14.dp))
                }
                Text(
                    text = "Connect MWA",
                    style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.sp, color = PgColors.TextPrimary),
                )
            }
        }
    } else {
        val verifiedTier = profile?.takeUnless { it.isRpcVerificationUnavailable }?.tier
        val isOwned = profile?.ownershipVerified == true
        val isPriorityActive = isOwned && profile.priorityPollingSec <= 10
        val badgeText = when {
            profile?.isRpcVerificationUnavailable == true -> "RPC degraded"
            isPriorityActive -> if (verifiedTier == "SEEKER_GENESIS_PRIORITY") "SGT · 10s" else "SKR · 10s"
            isOwned -> "MWA · 30s"
            verifiedTier == "SEEKER_GENESIS_PRIORITY" -> "SGT · Verify"
            verifiedTier == "SKR_HOLDER_PRIORITY" -> "SKR · Verify"
            else -> "Verify MWA"
        }
        val dotColor = when {
            isPriorityActive -> PgColors.SeekerMint
            isOwned -> PgColors.SeekerMint
            profile?.isRpcVerificationUnavailable == true -> PgColors.WatchAmber
            else -> PgColors.WatchAmber
        }
        Surface(
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .pgClickable(targetScale = 0.97f, onClick = onOpenProfile),
            color = PgColors.Surface,
            shape = RoundedCornerShape(8.dp),
            border = BorderStroke(1.dp, PgColors.Border),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(dotColor),
                )
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = SolanaTxUtils.truncateAddress(walletAddress, 4, 4),
                        style = MonoCodeStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = PgColors.TextPrimary),
                    )
                    Text(
                        text = badgeText,
                        style = MonoCodeStyle.copy(
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = if (isOwned) PgColors.TextSecondary else PgColors.WatchAmber,
                        ),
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
    val cardShape = RoundedCornerShape(13.dp)
    val isUp = pool.change24hPct >= 0.0
    val deltaColor = if (isUp) PgColors.SafeGreen else PgColors.CriticalRed
    val deltaBg = if (isUp) PgColors.SafeBg else PgColors.CriticalBg

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .pgAnimateContentSize()
            .clip(cardShape)
            .background(
                brush = Brush.verticalGradient(
                    colors = listOf(Color(0xFF151921), PgColors.Surface),
                ),
            )
            .border(1.dp, PgColors.Border, cardShape)
            .pgClickable(targetScale = 0.988f, onClick = onInspect),
    ) {
        // Subtle 1dp top specular highlight rim (Phantom / Linear asset card finish)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(
                    brush = Brush.horizontalGradient(
                        colors = listOf(
                            Color.Transparent,
                            Color(0xFF3E4859),
                            PgColors.SeekerMint.copy(alpha = 0.45f),
                            Color(0xFF3E4859),
                            Color.Transparent,
                        ),
                    ),
                )
                .align(Alignment.TopCenter),
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // Identity + Pool Health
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
                        symbol = pool.symbol,
                        imageUrl = pool.imageUrl,
                        mint = pool.tokenMint,
                        isSeekerNative = true,
                        size = 38.dp,
                    )
                    Column {
                        Text(
                            text = "Seeker (\$SKR)",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = PgColors.TextPrimary,
                            maxLines = 1,
                        )
                        Text(
                            text = "${pool.pairLabel} · ${Formatters.formatDexName(pool.dex)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = PgColors.TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Spacer(modifier = Modifier.width(8.dp))
                PoolDepthBadge(score = pool.riskScore, grade = pool.riskGrade, prefix = "Pool ")
            }

            // Hero Tabular Price + Inline 24h Delta Micro-Capsule
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = Formatters.formatPrice(pool.priceUsd),
                        style = TabularNumberStyle.copy(
                            fontSize = 25.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-0.5).sp,
                            color = PgColors.TextPrimary,
                        ),
                        maxLines = 1,
                    )
                    Surface(
                        color = deltaBg,
                        shape = RoundedCornerShape(5.dp),
                    ) {
                        Text(
                            text = Formatters.formatPct(pool.change24hPct),
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            style = TabularNumberStyle.copy(
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = deltaColor,
                            ),
                            maxLines = 1,
                        )
                    }
                }

                if (rule != null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(PgColors.SeekerMint),
                        )
                        Text(
                            text = "Floor ${Formatters.formatCompactUsd(rule.minLiquidityUsd)}",
                            style = MonoCodeStyle.copy(fontSize = 10.sp, color = PgColors.SeekerMintText),
                            maxLines = 1,
                        )
                    }
                }
            }

            // Compact Liquidity & Volume Slot
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(PgColors.SurfaceSubtle)
                    .border(1.dp, PgColors.Divider, RoundedCornerShape(8.dp))
                    .padding(horizontal = 11.dp, vertical = 7.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                HeroStatSlot(label = "Pool depth", value = Formatters.formatCompactUsd(pool.liquidityUsd))
                HeroStatSlot(label = "24h vol", value = Formatters.formatCompactUsd(pool.volume24hUsd))
                HeroStatSlot(label = "Pool age", value = Formatters.formatPoolAge(pool.poolAgeHours))
            }

            // Streamlined Actions
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                PgOutlineButton(
                    onClick = onConfigureRule,
                    modifier = Modifier.weight(1f).height(35.dp),
                    borderColor = if (rule != null) PgColors.BorderStrong else PgColors.Border,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                ) {
                    Icon(Icons.Outlined.Tune, contentDescription = null, tint = PgColors.TextSecondary, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (rule != null) "Edit Guard" else "Set Guard",
                        style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.sp, color = PgColors.TextPrimary),
                        maxLines = 1,
                    )
                }
                PgOutlineButton(
                    onClick = onQuickExit,
                    modifier = Modifier.weight(1f).height(35.dp),
                    borderColor = PgColors.Border,
                    containerColor = PgColors.BgCanvas,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                ) {
                    Text(
                        text = "Exit to USDC",
                        style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.sp, color = PgColors.TextPrimary),
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun HeroStatSlot(label: String, value: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, color = PgColors.TextMuted),
            maxLines = 1,
        )
        Text(
            text = value,
            style = TabularNumberStyle.copy(fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = PgColors.TextPrimary),
            maxLines = 1,
        )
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
            .pgClickable(targetScale = 0.99f, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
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
                mint = pool.tokenMint,
                isSeekerNative = pool.isSeekerNative,
                size = 34.dp,
            )
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = pool.symbol,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = PgColors.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (hasRule) {
                        StatusTag(label = "GUARDED", color = PgColors.SeekerMintText, background = PgColors.SeekerMintBg)
                    } else if (pool.category == "LONG_TAIL_WATCH") {
                        StatusTag(label = "THIN", color = PgColors.WatchAmber, background = PgColors.WatchBg)
                    }
                }
                Text(
                    text = "${Formatters.formatDexName(pool.dex)} · ${Formatters.formatCompactUsd(pool.liquidityUsd)} · ${Formatters.formatPoolAge(pool.poolAgeHours)}",
                    style = MonoCodeStyle.copy(fontSize = 10.sp, color = PgColors.TextMuted),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Spacer(modifier = Modifier.width(6.dp))

        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = Formatters.formatPrice(pool.priceUsd),
                style = TabularNumberStyle.copy(fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = PgColors.TextPrimary),
                maxLines = 1,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                Text(
                    text = Formatters.formatPct(pool.change24hPct),
                    style = TabularNumberStyle.copy(
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        color = if (pool.change24hPct >= 0) PgColors.SafeGreen else PgColors.CriticalRed,
                    ),
                    maxLines = 1,
                )
                PoolDepthBadge(score = pool.riskScore, grade = pool.riskGrade)
            }
        }
    }
}

@Composable
private fun MyBagsPanel(
    walletAddress: String?,
    profile: SeekerProfile?,
    bags: List<WalletHolding>,
    ruleByMint: Map<String, GuardRule>,
    isArmingAll: Boolean,
    onConnectWallet: () -> Unit,
    onOpenWalletProfile: () -> Unit,
    onArmAllBags: () -> Unit,
    onSelectHolding: (WalletHolding) -> Unit,
    onConfigureHoldingRule: (WalletHolding) -> Unit,
    onOpenExitForHolding: (WalletHolding) -> Unit,
) {
    if (walletAddress == null) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(PgColors.Surface)
                .border(1.dp, PgColors.Border, RoundedCornerShape(12.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = "Connect MWA to Guard Your Bags",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = PgColors.TextPrimary,
            )
            Text(
                text = "Reads SPL and Token-2022 holdings via Solana Mainnet RPC, enriches live CoinGecko liquidity, and arms -30% pool floors in 1 tap.",
                style = MaterialTheme.typography.bodySmall,
                color = PgColors.TextSecondary,
            )
            PgSolidButton(
                onClick = onConnectWallet,
                modifier = Modifier.fillMaxWidth().height(40.dp),
                containerColor = PgColors.TextPrimary,
                contentColor = PgColors.BgCanvas,
            ) {
                Icon(Icons.Outlined.AccountBalanceWallet, contentDescription = null, modifier = Modifier.size(15.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Connect Wallet via MWA", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
            }
        }
        return
    }

    if (bags.isEmpty()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(PgColors.Surface)
                .border(1.dp, PgColors.Border, RoundedCornerShape(12.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "0 SPL / Token-2022 Bags",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = PgColors.TextPrimary,
                )
                Text(
                    text = SolanaTxUtils.truncateAddress(walletAddress, 4, 4),
                    style = MonoCodeStyle.copy(fontSize = 10.5.sp, color = PgColors.TextMuted),
                )
            }
            Text(
                text = "This connected wallet has no non-stablecoin token balances on Solana Mainnet. Use the Read-Only SGT Inspector inside Wallet Profile to inspect any funded Seeker wallet, or arm \$SKR above.",
                style = MaterialTheme.typography.bodySmall,
                color = PgColors.TextSecondary,
            )
            PgOutlineButton(
                onClick = onOpenWalletProfile,
                modifier = Modifier.fillMaxWidth().height(38.dp),
                borderColor = PgColors.BorderStrong,
            ) {
                Text("Open Wallet & SGT Inspector", fontSize = 12.sp, fontWeight = FontWeight.Medium)
            }
        }
        return
    }

    val unguardedCount = bags.count { !ruleByMint.containsKey(it.mint) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .pgAnimateContentSize()
            .clip(RoundedCornerShape(12.dp))
            .background(PgColors.Surface)
            .border(1.dp, PgColors.Border, RoundedCornerShape(12.dp)),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 11.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = profile?.portfolioTotalUsd?.let {
                        "Wallet Portfolio · ${Formatters.formatCompactUsd(it)}"
                    } ?: "Wallet Holdings · ${bags.size} tokens",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = PgColors.TextPrimary,
                )
                Text(
                    text = if (unguardedCount > 0) {
                        "$unguardedCount bag${if (unguardedCount == 1) "" else "s"} without a drain floor"
                    } else {
                        "All wallet bags armed with Drain Guard"
                    },
                    style = MonoCodeStyle.copy(fontSize = 10.sp, color = PgColors.TextSecondary),
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            PgSolidButton(
                onClick = onArmAllBags,
                enabled = !isArmingAll,
                modifier = Modifier.height(34.dp),
                containerColor = if (unguardedCount > 0) PgColors.TextPrimary else PgColors.SurfaceElevated,
                contentColor = if (unguardedCount > 0) PgColors.BgCanvas else PgColors.TextPrimary,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
            ) {
                if (isArmingAll) {
                    CircularProgressIndicator(modifier = Modifier.size(13.dp), strokeWidth = 2.dp)
                } else {
                    Icon(Icons.Outlined.Shield, contentDescription = null, modifier = Modifier.size(13.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = if (unguardedCount > 0) "Arm All Bags" else "Re-Arm All",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }

        HorizontalDivider(color = PgColors.Divider, thickness = 1.dp)

        bags.forEachIndexed { idx, holding ->
            val hasRule = ruleByMint.containsKey(holding.mint)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .pgClickable(targetScale = 0.99f) { onSelectHolding(holding) }
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    TokenAvatar(
                        symbol = holding.symbol,
                        imageUrl = holding.imageUrl,
                        mint = holding.mint,
                        isSeekerNative = holding.isSeekerNative,
                        size = 34.dp,
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = holding.symbol,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = PgColors.TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (hasRule) {
                                StatusTag(label = "GUARDED", color = PgColors.SeekerMintText, background = PgColors.SeekerMintBg)
                            }
                        }
                        Text(
                            text = "${Formatters.formatTokenAmount(holding.amountUi)} ${holding.symbol}" +
                                if (holding.liquidityUsd > 0.0) " · Liq ${Formatters.formatCompactUsd(holding.liquidityUsd)}" else "",
                            style = MonoCodeStyle.copy(fontSize = 10.sp, color = PgColors.TextMuted),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Spacer(modifier = Modifier.width(8.dp))
                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = if (holding.valueUsd > 0.0) Formatters.formatCompactUsd(holding.valueUsd) else "--",
                        style = TabularNumberStyle.copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = PgColors.TextPrimary),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        holding.riskScore?.let { sc ->
                            PoolDepthBadge(score = sc, grade = holding.riskGrade)
                        }
                        Surface(
                            modifier = Modifier
                                .clip(RoundedCornerShape(5.dp))
                                .pgClickable(targetScale = 0.94f) {
                                    if (hasRule) onOpenExitForHolding(holding) else onConfigureHoldingRule(holding)
                                },
                            color = PgColors.SurfaceElevated,
                            shape = RoundedCornerShape(5.dp),
                            border = BorderStroke(1.dp, PgColors.BorderStrong),
                        ) {
                            Text(
                                text = if (hasRule) "Exit" else "Guard",
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                style = MonoCodeStyle.copy(fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = PgColors.TextPrimary),
                            )
                        }
                    }
                }
            }
            if (idx < bags.lastIndex) {
                HorizontalDivider(color = PgColors.Divider, thickness = 1.dp)
            }
        }
    }
}
