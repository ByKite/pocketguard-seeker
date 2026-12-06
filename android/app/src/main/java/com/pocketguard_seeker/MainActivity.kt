package com.pocketguard_seeker

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pocketguard_seeker.data.ExitRequest
import com.pocketguard_seeker.ui.components.EmergencyExitSheet
import com.pocketguard_seeker.ui.components.LiveProofSheet
import com.pocketguard_seeker.ui.components.PgEaseOut
import com.pocketguard_seeker.ui.components.ThresholdConfigSheet
import com.pocketguard_seeker.ui.components.WalletProfileSheet
import com.pocketguard_seeker.ui.screens.AlertsScreen
import com.pocketguard_seeker.ui.screens.ScanScreen
import com.pocketguard_seeker.ui.screens.ShieldScreen
import com.pocketguard_seeker.ui.screens.TokenDetailPreview
import com.pocketguard_seeker.ui.screens.TokenDetailScreen
import com.pocketguard_seeker.ui.theme.PgColors
import com.pocketguard_seeker.ui.theme.PocketguardSeekerTheme
import com.solanamobile.seekerconnect.compose.SeekerConnectDialogs

class MainActivity : ComponentActivity() {
    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(0xFF090B0E.toInt()),
            navigationBarStyle = SystemBarStyle.dark(0xFF090B0E.toInt()),
        )
        viewModel.handleIncomingIntent(intent)

        setContent {
            PocketguardSeekerTheme {
                PocketGuardRoot(
                    activity = this,
                    viewModel = viewModel,
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        viewModel.handleIncomingIntent(intent)
    }
}

@Composable
private fun PocketGuardRoot(
    activity: ComponentActivity,
    viewModel: MainViewModel,
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val alerts by viewModel.alerts.collectAsStateWithLifecycle()
    val serviceRunning by viewModel.serviceRunning.collectAsStateWithLifecycle()
    val streamState by viewModel.streamState.collectAsStateWithLifecycle()

    var pendingNotifAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    val notifPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {
        val action = pendingNotifAction
        pendingNotifAction = null
        action?.invoke()
    }

    fun runWithNotificationPermission(action: () -> Unit) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        ) {
            action()
        } else if (pendingNotifAction == null) {
            pendingNotifAction = action
            notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    LaunchedEffect(uiState.toastMessage) {
        uiState.toastMessage?.let { msg ->
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            viewModel.clearToast()
        }
    }

    BackHandler(enabled = uiState.tokenDetail != null) {
        viewModel.closeTokenDetail()
    }

    val ruleByMint = remember(uiState.rules) { uiState.rules.associateBy { it.tokenMint } }
    val tokenImageByMint = remember(uiState.watchlist, uiState.searchResults) {
        buildMap {
            (uiState.watchlist + uiState.searchResults.orEmpty()).forEach { p ->
                val url = p.imageUrl
                if (!url.isNullOrBlank()) put(p.tokenMint, url)
            }
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize().background(PgColors.BgCanvas),
        containerColor = PgColors.BgCanvas,
        bottomBar = {
            if (uiState.tokenDetail == null) {
                Column {
                    HorizontalDivider(color = PgColors.Border, thickness = 1.dp)
                    NavigationBar(
                        containerColor = PgColors.BgCanvas,
                        tonalElevation = 0.dp,
                    ) {
                        val itemColors = NavigationBarItemDefaults.colors(
                            selectedIconColor = PgColors.TextPrimary,
                            selectedTextColor = PgColors.TextPrimary,
                            unselectedIconColor = PgColors.TextMuted,
                            unselectedTextColor = PgColors.TextMuted,
                            indicatorColor = PgColors.SurfaceElevated,
                        )

                        NavigationBarItem(
                            selected = uiState.activeTab == MainTab.SHIELD,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                viewModel.selectTab(MainTab.SHIELD)
                            },
                            icon = { Icon(Icons.Outlined.Shield, contentDescription = "Shield", modifier = Modifier.size(21.dp)) },
                            label = { Text("Shield", fontSize = 11.sp, fontWeight = FontWeight.Medium) },
                            colors = itemColors,
                        )

                        NavigationBarItem(
                            selected = uiState.activeTab == MainTab.SCAN,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                viewModel.selectTab(MainTab.SCAN)
                            },
                            icon = { Icon(Icons.Outlined.QrCodeScanner, contentDescription = "Scan", modifier = Modifier.size(21.dp)) },
                            label = { Text("Scan", fontSize = 11.sp, fontWeight = FontWeight.Medium) },
                            colors = itemColors,
                        )

                        NavigationBarItem(
                            selected = uiState.activeTab == MainTab.ALERTS,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                viewModel.selectTab(MainTab.ALERTS)
                            },
                            icon = {
                                BadgedBox(
                                    badge = {
                                        if (alerts.isNotEmpty()) {
                                            Badge(
                                                containerColor = PgColors.CriticalRed,
                                                contentColor = PgColors.TextPrimary,
                                            ) {
                                                Text(alerts.size.coerceAtMost(99).toString(), fontSize = 9.sp)
                                            }
                                        }
                                    }
                                ) {
                                    Icon(Icons.Outlined.NotificationsActive, contentDescription = "Alerts", modifier = Modifier.size(21.dp))
                                }
                            },
                            label = { Text("Alerts", fontSize = 11.sp, fontWeight = FontWeight.Medium) },
                            colors = itemColors,
                        )
                    }
                }
            }
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            val showingDetail = uiState.tokenDetail != null
            AnimatedContent(
                targetState = showingDetail,
                transitionSpec = {
                    if (targetState) {
                        (fadeIn(tween(190, easing = PgEaseOut)) +
                            slideInHorizontally(tween(190, easing = PgEaseOut)) { it / 14 }) togetherWith
                            (fadeOut(tween(150, easing = PgEaseOut)) +
                                slideOutHorizontally(tween(150, easing = PgEaseOut)) { -it / 24 })
                    } else {
                        (fadeIn(tween(180, easing = PgEaseOut)) +
                            slideInHorizontally(tween(180, easing = PgEaseOut)) { -it / 18 }) togetherWith
                            (fadeOut(tween(160, easing = PgEaseOut)) +
                                slideOutHorizontally(tween(160, easing = PgEaseOut)) { it / 14 })
                    }
                },
                label = "pg_root_nav",
            ) { isDetail ->
                val detail = uiState.tokenDetail
                if (isDetail && detail != null) {
                    TokenDetailScreen(
                        state = detail,
                        existingRule = ruleByMint[detail.mint],
                        onBack = { viewModel.closeTokenDetail() },
                        onRetry = { viewModel.openTokenDetail(detail.mint, detail.preview) },
                        onSelectOhlcvPeriod = { period -> viewModel.selectOhlcvPeriod(period) },
                        onConfigureRule = { audit ->
                            viewModel.openRuleEditor(
                                mint = audit.mint,
                                symbol = audit.symbol,
                                liquidityUsd = audit.liquidityUsd,
                                decimals = audit.decimals,
                                referencePriceUsd = audit.priceUsd,
                            )
                        },
                        onOpenExit = { audit ->
                            val amount = ruleByMint[audit.mint]?.emergencyAmountAtomic ?: "100000000"
                            viewModel.openEmergencyExit(
                                ExitRequest(
                                    inputMint = audit.mint,
                                    symbol = audit.symbol,
                                    amountAtomic = amount,
                                    decimals = audit.decimals,
                                    referencePriceUsd = audit.priceUsd,
                                )
                            )
                        },
                        onOpenProofs = { viewModel.openProofs(it) },
                    )
                } else {
                    AnimatedContent(
                        targetState = uiState.activeTab,
                        transitionSpec = {
                            val forward = targetState.ordinal >= initialState.ordinal
                            val enterShift = if (forward) 1 else -1
                            (fadeIn(tween(180, easing = PgEaseOut)) +
                                slideInHorizontally(tween(180, easing = PgEaseOut)) { (it / 28) * enterShift }) togetherWith
                                (fadeOut(tween(140, easing = PgEaseOut)) +
                                    slideOutHorizontally(tween(140, easing = PgEaseOut)) { -(it / 32) * enterShift })
                        },
                        label = "pg_tab_switch",
                    ) { tab ->
                        when (tab) {
                            MainTab.SHIELD -> ShieldScreen(
                                walletAddress = uiState.walletAddress,
                                seekerProfile = uiState.seekerProfile,
                                isWalletBusy = uiState.isWalletBusy,
                                isServiceRunning = serviceRunning,
                                streamState = streamState,
                                watchlist = uiState.watchlist,
                                searchQuery = uiState.searchQuery,
                                searchResults = uiState.searchResults,
                                isSearching = uiState.isSearching,
                                isLoadingWatchlist = uiState.isLoadingWatchlist,
                                isRefreshingWatchlist = uiState.isRefreshingWatchlist,
                                watchlistError = uiState.watchlistError,
                                rules = uiState.rules,
                                proofs = uiState.watchlistProofs,
                                isArmingAllBags = uiState.isArmingAllBags,
                                isRunningDrill = uiState.isRunningDrill,
                                drillBanner = uiState.drillBanner,
                                onConnectWallet = { viewModel.connectWallet(activity) },
                                onOpenWalletProfile = { viewModel.openWalletSheet() },
                                onArmAllBags = {
                                    runWithNotificationPermission { viewModel.armAllHoldings() }
                                },
                                onSelectHolding = { holding ->
                                    viewModel.openTokenDetail(
                                        mint = holding.mint,
                                        preview = TokenDetailPreview(
                                            symbol = holding.symbol,
                                            name = holding.name.ifBlank { holding.symbol },
                                            priceUsd = holding.priceUsd,
                                            change24hPct = 0.0,
                                            liquidityUsd = holding.liquidityUsd,
                                            dex = holding.program,
                                            pairLabel = holding.symbol,
                                            imageUrl = holding.imageUrl,
                                            isSeekerNative = holding.isSeekerNative,
                                            poolHealthScore = holding.riskScore,
                                            poolHealthGrade = holding.riskGrade,
                                        ),
                                    )
                                },
                                onConfigureHoldingRule = { holding ->
                                    viewModel.openRuleEditorForHolding(holding)
                                },
                                onOpenExitForHolding = { holding ->
                                    val amount = ruleByMint[holding.mint]?.emergencyAmountAtomic
                                        ?: holding.amountAtomic.takeIf { it.isNotBlank() && it != "0" }
                                        ?: "100000000"
                                    viewModel.openEmergencyExit(
                                        ExitRequest(
                                            inputMint = holding.mint,
                                            symbol = holding.symbol,
                                            amountAtomic = amount,
                                            decimals = holding.decimals,
                                            referencePriceUsd = holding.priceUsd,
                                            walletBalanceUi = holding.amountUi,
                                        )
                                    )
                                },
                                onToggleGuardService = { enable ->
                                    if (enable) {
                                        runWithNotificationPermission { viewModel.toggleGuardService(true) }
                                    } else {
                                        viewModel.toggleGuardService(false)
                                    }
                                },
                                onRunDrainDrill = {
                                    runWithNotificationPermission { viewModel.runDrainDrill() }
                                },
                                onRefreshWatchlist = { viewModel.refreshWatchlist(isUserPull = true) },
                                onSearchQueryChange = { viewModel.onSearchQueryChange(it) },
                                onSelectPool = { pool ->
                                    viewModel.openTokenDetail(
                                        mint = pool.tokenMint,
                                        preview = TokenDetailPreview(
                                            symbol = pool.symbol,
                                            name = pool.name,
                                            priceUsd = pool.priceUsd,
                                            change24hPct = pool.change24hPct,
                                            liquidityUsd = pool.liquidityUsd,
                                            dex = pool.dex,
                                            pairLabel = pool.pairLabel,
                                            imageUrl = pool.imageUrl,
                                            isSeekerNative = pool.isSeekerNative,
                                            poolHealthScore = pool.riskScore,
                                            poolHealthGrade = pool.riskGrade,
                                        ),
                                    )
                                },
                                onConfigureRule = { pool ->
                                    viewModel.openRuleEditor(
                                        mint = pool.tokenMint,
                                        symbol = pool.symbol,
                                        liquidityUsd = pool.liquidityUsd,
                                        referencePriceUsd = pool.priceUsd,
                                    )
                                },
                                onOpenExitForPool = { pool ->
                                    val amount = ruleByMint[pool.tokenMint]?.emergencyAmountAtomic ?: "100000000"
                                    viewModel.openEmergencyExit(
                                        ExitRequest(
                                            inputMint = pool.tokenMint,
                                            symbol = pool.symbol,
                                            amountAtomic = amount,
                                            referencePriceUsd = pool.priceUsd,
                                        )
                                    )
                                },
                                onOpenProofs = { viewModel.openProofs(it) },
                            )

                            MainTab.SCAN -> ScanScreen(
                                state = uiState.scan,
                                onInputChange = { viewModel.updateScanInput(it) },
                                onRunAudit = { viewModel.runScanAudit(it) },
                                onAddGuard = { audit ->
                                    viewModel.openRuleEditor(
                                        mint = audit.mint,
                                        symbol = audit.symbol,
                                        liquidityUsd = audit.liquidityUsd,
                                        decimals = audit.decimals,
                                        referencePriceUsd = audit.priceUsd,
                                    )
                                },
                                onSwapViaMwa = { audit ->
                                    viewModel.openEmergencyExit(
                                        ExitRequest(
                                            inputMint = audit.mint,
                                            symbol = audit.symbol,
                                            decimals = audit.decimals,
                                            referencePriceUsd = audit.priceUsd,
                                        )
                                    )
                                },
                                onOpenFullDetail = { audit ->
                                    viewModel.openTokenDetail(
                                        mint = audit.mint,
                                        preview = TokenDetailPreview(
                                            symbol = audit.symbol,
                                            name = audit.name,
                                            priceUsd = audit.priceUsd,
                                            change24hPct = audit.change24hPct,
                                            liquidityUsd = audit.liquidityUsd,
                                            dex = audit.primaryPool?.dex.orEmpty(),
                                            pairLabel = audit.primaryPool?.pairLabel ?: audit.symbol,
                                            imageUrl = audit.imageUrl,
                                            isSeekerNative = audit.isSeekerNative,
                                            poolHealthScore = audit.primaryPool?.riskScore,
                                            poolHealthGrade = audit.primaryPool?.riskGrade,
                                        ),
                                    )
                                },
                                onOpenProofs = { viewModel.openProofs(it) },
                            )

                            MainTab.ALERTS -> AlertsScreen(
                                alerts = alerts,
                                rules = uiState.rules,
                                tokenImageByMint = tokenImageByMint,
                                isServiceRunning = serviceRunning,
                                streamState = streamState,
                                isRunningDrill = uiState.isRunningDrill,
                                drillBanner = uiState.drillBanner,
                                proofs = uiState.watchlistProofs,
                                onRunDrainDrill = {
                                    runWithNotificationPermission { viewModel.runDrainDrill() }
                                },
                                onRefreshAlerts = {
                                    viewModel.refreshAlerts()
                                    viewModel.refreshRules()
                                },
                                onDeleteRule = { viewModel.deleteRule(it) },
                                onEmergencyExit = { alert ->
                                    viewModel.openEmergencyExit(
                                        ExitRequest(
                                            inputMint = alert.action.inputMint,
                                            symbol = alert.symbol,
                                            amountAtomic = alert.action.amountAtomic,
                                            slippageBps = alert.action.slippageBps,
                                            alertId = alert.alertId,
                                            alertTitle = alert.title,
                                        )
                                    )
                                },
                                onOpenProofs = { viewModel.openProofs(it) },
                            )
                        }
                    }
                }
            }
        }
    }

    // Modal Bottom Sheets
    uiState.activeProofsSheet?.let { proofs ->
        LiveProofSheet(
            proofs = proofs,
            onDismiss = { viewModel.closeProofs() },
        )
    }

    if (uiState.showWalletSheet && uiState.walletAddress != null) {
        WalletProfileSheet(
            walletAddress = uiState.walletAddress!!,
            profile = uiState.seekerProfile,
            isLoading = uiState.isLoadingProfile,
            isVerifyingOwnership = uiState.isVerifyingOwnership,
            readOnlyProfile = uiState.readOnlyInspectedProfile,
            isInspectingReadOnly = uiState.isInspectingReadOnlyWallet,
            readOnlyError = uiState.readOnlyInspectError,
            onVerifyOwnership = { viewModel.verifyWalletOwnership(activity) },
            onInspectReadOnlyWallet = { viewModel.inspectReadOnlyWallet(it) },
            onClearReadOnlyInspection = { viewModel.clearReadOnlyInspection() },
            onRefresh = { uiState.walletAddress?.let { viewModel.refreshSeekerProfile(it) } },
            onDisconnect = { viewModel.disconnectWallet() },
            onDismiss = { viewModel.closeWalletSheet() },
        )
    }

    uiState.ruleEditor?.let { target ->
        val existing = ruleByMint[target.tokenMint]
        ThresholdConfigSheet(
            tokenMint = target.tokenMint,
            symbol = target.symbol,
            currentLiquidityUsd = target.currentLiquidityUsd,
            decimals = target.decimals,
            referencePriceUsd = target.referencePriceUsd,
            walletBalanceUi = target.walletBalanceUi,
            existingRule = existing,
            isSaving = uiState.isSavingRule,
            onSave = { minLiq, maxDrop, maxWhale, amt ->
                runWithNotificationPermission { viewModel.saveRule(minLiq, maxDrop, maxWhale, amt) }
            },
            onDelete = existing?.let { { viewModel.deleteRule(it) } },
            onDismiss = { viewModel.closeRuleEditor() },
        )
    }

    uiState.exitSheet?.let { exitState ->
        EmergencyExitSheet(
            state = exitState,
            walletAddress = uiState.walletAddress,
            onChangeSlippage = { viewModel.changeExitSlippage(it) },
            onChangeAmountAtomic = { viewModel.changeExitAmountAtomic(it) },
            onConnectWallet = { viewModel.connectWallet(activity) },
            onSignAndSendMainnet = { viewModel.executeMainnetExit(activity) },
            onSafeSignExit = { viewModel.executeSafeSignExit(activity) },
            onOpenProofs = { viewModel.openProofs(it) },
            onDismiss = { viewModel.closeEmergencyExit() },
        )
    }

    // Solana Mobile SeekerConnect MWA dialogs
    SeekerConnectDialogs(viewModel.wallet.dialogs)
}
