package com.pocketguard_seeker

import android.app.Application
import android.content.Intent
import androidx.activity.ComponentActivity
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewModelScope
import com.pocketguard_seeker.data.AlertBus
import com.pocketguard_seeker.data.ApiProof
import com.pocketguard_seeker.data.DeviceIdStore
import com.pocketguard_seeker.data.ExitRequest
import com.pocketguard_seeker.data.Formatters
import com.pocketguard_seeker.data.GuardAlert
import com.pocketguard_seeker.data.GuardRule
import com.pocketguard_seeker.data.OhlcvPeriod
import com.pocketguard_seeker.data.PocketGuardApi
import com.pocketguard_seeker.data.PocketGuardConstants
import com.pocketguard_seeker.data.PoolItem
import com.pocketguard_seeker.data.SeekerProfile
import com.pocketguard_seeker.data.StreamState
import com.pocketguard_seeker.data.TokenAvatarBitmapCache
import com.pocketguard_seeker.data.WalletHolding
import com.pocketguard_seeker.service.DrainGuardService
import com.pocketguard_seeker.service.GuardNotifications
import com.pocketguard_seeker.ui.components.ExitSheetState
import com.pocketguard_seeker.ui.screens.ScanUiState
import com.pocketguard_seeker.ui.screens.TokenDetailPreview
import com.pocketguard_seeker.ui.screens.TokenDetailUiState
import com.pocketguard_seeker.wallet.PocketGuardWallet
import com.pocketguard_seeker.widget.PocketGuardWidget
import com.solanamobile.seekerconnect.SeekerConnectException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class MainTab {
    SHIELD,
    SCAN,
    ALERTS,
}

data class RuleEditorTarget(
    val tokenMint: String,
    val symbol: String,
    val currentLiquidityUsd: Double,
    val decimals: Int = Formatters.inferKnownDecimals(tokenMint),
    val referencePriceUsd: Double = 0.0,
    val walletBalanceUi: Double? = null,
)

data class AppUiState(
    val activeTab: MainTab = MainTab.SHIELD,
    val walletAddress: String? = null,
    val isWalletBusy: Boolean = false,
    val isVerifyingOwnership: Boolean = false,
    val seekerProfile: SeekerProfile? = null,
    val isLoadingProfile: Boolean = false,
    val showWalletSheet: Boolean = false,
    val readOnlyInspectedProfile: SeekerProfile? = null,
    val isInspectingReadOnlyWallet: Boolean = false,
    val readOnlyInspectError: String? = null,
    val watchlist: List<PoolItem> = emptyList(),
    val watchlistProofs: List<ApiProof> = emptyList(),
    val isLoadingWatchlist: Boolean = true,
    val isRefreshingWatchlist: Boolean = false,
    val watchlistError: String? = null,
    val searchQuery: String = "",
    val searchResults: List<PoolItem>? = null,
    val isSearching: Boolean = false,
    val rules: List<GuardRule> = emptyList(),
    val ruleEditor: RuleEditorTarget? = null,
    val isSavingRule: Boolean = false,
    val isArmingAllBags: Boolean = false,
    val isRunningDrill: Boolean = false,
    val drillBanner: String? = null,
    val tokenDetail: TokenDetailUiState? = null,
    val scan: ScanUiState = ScanUiState(),
    val exitSheet: ExitSheetState? = null,
    val activeProofsSheet: List<ApiProof>? = null,
    val toastMessage: String? = null,
)

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val appContext = application.applicationContext
    private val store = DeviceIdStore(appContext)
    val wallet = PocketGuardWallet(application)

    private val _uiState = MutableStateFlow(AppUiState())
    val uiState: StateFlow<AppUiState> = _uiState.asStateFlow()

    val alerts: StateFlow<List<GuardAlert>> = AlertBus.alerts
    val serviceRunning: StateFlow<Boolean> = AlertBus.serviceRunning
    val streamState: StateFlow<StreamState> = AlertBus.streamState

    private var searchJob: Job? = null
    private var detailJob: Job? = null
    private var ohlcvJob: Job? = null
    private var scanJob: Job? = null
    private var exitJob: Job? = null

    init {
        wallet.authorization
            .onEach { auth ->
                val addr = auth?.accounts?.firstOrNull()?.address
                val prev = _uiState.value.walletAddress
                _uiState.update { it.copy(walletAddress = addr) }
                if (addr != null && addr != prev) {
                    refreshSeekerProfile(addr)
                    // If Emergency Exit Sheet was open waiting for wallet connect, rebuild tx immediately
                    _uiState.value.exitSheet?.let { currentExit ->
                        if (currentExit.receipt == null) {
                            loadExitQuoteAndTx(currentExit.request, addr)
                        }
                    }
                } else if (addr == null) {
                    _uiState.update { it.copy(seekerProfile = null) }
                }
            }
            .launchIn(viewModelScope)

        viewModelScope.launch {
            runCatching { wallet.restore() }
        }

        viewModelScope.launch {
            runCatching { PocketGuardApi.ensureDeviceCredentials(appContext) }
            refreshRules()
            refreshAlerts()
            if (store.isGuardServiceDesired()) {
                startGuardService()
            }
        }

        refreshWatchlist()
    }

    fun selectTab(tab: MainTab) {
        _uiState.update { it.copy(activeTab = tab, tokenDetail = null) }
    }

    fun clearToast() {
        _uiState.update { it.copy(toastMessage = null) }
    }

    fun openProofs(proofs: List<ApiProof>) {
        val list = proofs.ifEmpty { _uiState.value.watchlistProofs }
        _uiState.update { it.copy(activeProofsSheet = list) }
    }

    fun closeProofs() {
        _uiState.update { it.copy(activeProofsSheet = null) }
    }

    fun openWalletSheet() {
        _uiState.update { it.copy(showWalletSheet = true) }
        _uiState.value.walletAddress?.let { refreshSeekerProfile(it) }
    }

    fun closeWalletSheet() {
        _uiState.update { it.copy(showWalletSheet = false) }
    }

    fun inspectReadOnlyWallet(rawInput: String) {
        val pubkey = Formatters.extractSolanaMint(rawInput)
        if (pubkey == null) {
            _uiState.update {
                it.copy(
                    readOnlyInspectError = "Enter a valid Solana wallet public key (32–44 Base58 chars).",
                    readOnlyInspectedProfile = null,
                )
            }
            return
        }
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isInspectingReadOnlyWallet = true,
                    readOnlyInspectError = null,
                )
            }
            runCatching { PocketGuardApi.inspectAnyWalletProfile(pubkey) }
                .onSuccess { resp ->
                    _uiState.update {
                        it.copy(
                            isInspectingReadOnlyWallet = false,
                            readOnlyInspectedProfile = resp.profile,
                            readOnlyInspectError = null,
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isInspectingReadOnlyWallet = false,
                            readOnlyInspectedProfile = null,
                            readOnlyInspectError = "Read-only lookup failed: ${err.message}",
                        )
                    }
                }
        }
    }

    fun clearReadOnlyInspection() {
        _uiState.update {
            it.copy(
                readOnlyInspectedProfile = null,
                readOnlyInspectError = null,
                isInspectingReadOnlyWallet = false,
            )
        }
    }

    fun connectWallet(host: ComponentActivity) = host.lifecycleScope.launch {
        _uiState.update { it.copy(isWalletBusy = true) }
        try {
            wallet.connect(host)
        } catch (e: SeekerConnectException) {
            _uiState.update { it.copy(toastMessage = "MWA Connect: ${e.code}") }
        } catch (e: Exception) {
            _uiState.update { it.copy(toastMessage = "MWA error: ${e.message}") }
        } finally {
            _uiState.update { it.copy(isWalletBusy = false) }
        }
    }

    fun disconnectWallet() = viewModelScope.launch {
        runCatching { wallet.disconnect() }
        _uiState.update { it.copy(seekerProfile = null, showWalletSheet = false) }
    }

    fun refreshSeekerProfile(pubkey: String) = viewModelScope.launch {
        _uiState.update { it.copy(isLoadingProfile = true) }
        runCatching { PocketGuardApi.getSeekerProfile(appContext, pubkey) }
            .onSuccess { resp ->
                store.setPriorityPollingSec(resp.profile.priorityPollingSec)
                _uiState.update {
                    it.copy(
                        seekerProfile = resp.profile,
                        isLoadingProfile = false,
                    )
                }
            }
            .onFailure {
                _uiState.update { it.copy(isLoadingProfile = false) }
            }
    }

    fun verifyWalletOwnership(host: ComponentActivity) = host.lifecycleScope.launch {
        val pubkey = _uiState.value.walletAddress ?: return@launch
        if (_uiState.value.isVerifyingOwnership) return@launch
        _uiState.update { it.copy(isVerifyingOwnership = true) }
        try {
            val challenge = PocketGuardApi.requestWalletChallenge(appContext, pubkey)
            val signatureBase64 = wallet.signOwnershipMessage(host, pubkey, challenge.message)
            PocketGuardApi.verifyWalletOwnership(appContext, challenge.challengeId, signatureBase64)
            val refreshed = PocketGuardApi.getSeekerProfile(appContext, pubkey)
            store.setPriorityPollingSec(refreshed.profile.priorityPollingSec)
            val msg = if (refreshed.profile.priorityPollingSec <= 10) {
                "✓ Wallet ownership verified · 10s priority polling active"
            } else {
                "✓ Wallet ownership verified via MWA (30s standard tier)"
            }
            _uiState.update {
                it.copy(
                    seekerProfile = refreshed.profile,
                    toastMessage = msg,
                )
            }
        } catch (e: SeekerConnectException) {
            _uiState.update { it.copy(toastMessage = "MWA Sign: ${e.code}") }
        } catch (e: Exception) {
            _uiState.update { it.copy(toastMessage = "Ownership verify failed: ${e.message}") }
        } finally {
            _uiState.update { it.copy(isVerifyingOwnership = false) }
        }
    }

    fun toggleGuardService(enable: Boolean) {
        if (enable) {
            startGuardService()
        } else {
            DrainGuardService.stop(appContext)
            _uiState.update { it.copy(toastMessage = "Background Drain Guard paused") }
        }
    }

    private fun startGuardService() {
        if (!AlertBus.serviceRunning.value && !DrainGuardService.start(appContext)) {
            _uiState.update { it.copy(toastMessage = "Unable to start background guard right now") }
        }
    }

    fun refreshWatchlist(isUserPull: Boolean = false) = viewModelScope.launch {
        _uiState.update {
            it.copy(
                isLoadingWatchlist = !isUserPull && it.watchlist.isEmpty(),
                isRefreshingWatchlist = isUserPull,
                watchlistError = null,
            )
        }
        runCatching { PocketGuardApi.getFeaturedWatchlist() }
            .onSuccess { resp ->
                _uiState.update {
                    it.copy(
                        watchlist = resp.items,
                        watchlistProofs = resp.meta.proofs,
                        isLoadingWatchlist = false,
                        isRefreshingWatchlist = false,
                    )
                }
                viewModelScope.launch { PocketGuardWidget.refreshAll(appContext) }
            }
            .onFailure { err ->
                _uiState.update {
                    it.copy(
                        isLoadingWatchlist = false,
                        isRefreshingWatchlist = false,
                        watchlistError = "Failed to fetch live pools: ${err.message}",
                    )
                }
            }
    }

    fun onSearchQueryChange(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
        searchJob?.cancel()
        if (query.isBlank()) {
            _uiState.update { it.copy(searchResults = null, isSearching = false) }
            return
        }
        searchJob = viewModelScope.launch {
            delay(350)
            _uiState.update { it.copy(isSearching = true) }
            runCatching { PocketGuardApi.searchTokens(query) }
                .onSuccess { resp ->
                    _uiState.update {
                        it.copy(
                            searchResults = resp.items,
                            watchlistProofs = (resp.meta.proofs + it.watchlistProofs).take(12),
                            isSearching = false,
                        )
                    }
                }
                .onFailure {
                    _uiState.update { it.copy(isSearching = false) }
                }
        }
    }

    fun refreshRules() = viewModelScope.launch {
        runCatching { PocketGuardApi.getGuardRules(appContext) }
            .onSuccess { list -> _uiState.update { it.copy(rules = list) } }
    }

    fun refreshAlerts() = viewModelScope.launch {
        runCatching { PocketGuardApi.pollAlerts(appContext) }
            .onSuccess { list -> AlertBus.mergeHistory(appContext, list) }
    }

    private data class ResolvedTokenContext(
        val decimals: Int,
        val referencePriceUsd: Double,
        val walletBalanceUi: Double?,
    )

    private fun resolveTokenContext(mint: String): ResolvedTokenContext {
        val st = _uiState.value
        val holding = st.seekerProfile?.holdings?.firstOrNull { it.mint == mint }
        val pool = (st.searchResults.orEmpty() + st.watchlist).firstOrNull { it.tokenMint == mint }
        val audit = st.tokenDetail?.audit?.takeIf { it.mint == mint }
            ?: st.scan.audit?.takeIf { it.mint == mint }

        val decimals = holding?.decimals
            ?: audit?.decimals
            ?: Formatters.inferKnownDecimals(mint)
        val priceUsd = when {
            (holding?.priceUsd ?: 0.0) > 0.0 -> holding!!.priceUsd
            (audit?.priceUsd ?: 0.0) > 0.0 -> audit!!.priceUsd
            (pool?.priceUsd ?: 0.0) > 0.0 -> pool!!.priceUsd
            mint == PocketGuardConstants.SKR_MINT && (st.seekerProfile?.skrPriceUsd ?: 0.0) > 0.0 ->
                st.seekerProfile!!.skrPriceUsd!!
            else -> 0.0
        }
        val balanceUi = when {
            holding != null -> holding.amountUi
            mint == PocketGuardConstants.SOL_MINT -> st.seekerProfile?.solBalance
            mint == PocketGuardConstants.SKR_MINT -> st.seekerProfile?.skrBalance
            else -> null
        }
        return ResolvedTokenContext(
            decimals = decimals,
            referencePriceUsd = priceUsd,
            walletBalanceUi = balanceUi,
        )
    }

    fun openRuleEditor(
        mint: String,
        symbol: String,
        liquidityUsd: Double,
        decimals: Int? = null,
        referencePriceUsd: Double? = null,
        walletBalanceUi: Double? = null,
    ) {
        val ctx = resolveTokenContext(mint)
        _uiState.update {
            it.copy(
                ruleEditor = RuleEditorTarget(
                    tokenMint = mint,
                    symbol = symbol,
                    currentLiquidityUsd = liquidityUsd,
                    decimals = decimals ?: ctx.decimals,
                    referencePriceUsd = referencePriceUsd ?: ctx.referencePriceUsd,
                    walletBalanceUi = walletBalanceUi ?: ctx.walletBalanceUi,
                )
            )
        }
    }

    fun openRuleEditorForHolding(holding: WalletHolding) {
        openRuleEditor(
            mint = holding.mint,
            symbol = holding.symbol,
            liquidityUsd = holding.liquidityUsd.takeIf { it > 0.0 } ?: 25_000.0,
            decimals = holding.decimals,
            referencePriceUsd = holding.priceUsd,
            walletBalanceUi = holding.amountUi,
        )
    }

    fun armAllHoldings() {
        val profile = _uiState.value.seekerProfile ?: return
        val targets = profile.holdings.filter { h ->
            h.mint.isNotBlank() &&
                h.amountUi > 0.0 &&
                h.mint !in PocketGuardConstants.STABLECOIN_MINTS
        }.take(8)
        if (targets.isEmpty() || _uiState.value.isArmingAllBags) {
            if (targets.isEmpty()) {
                _uiState.update { it.copy(toastMessage = "No non-stablecoin bags found in connected wallet") }
            }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isArmingAllBags = true) }
            var armedCount = 0
            val savedRules = mutableListOf<GuardRule>()
            for (h in targets) {
                val floorLiq = if (h.liquidityUsd > 0.0) {
                    (h.liquidityUsd * 0.70).coerceAtLeast(10_000.0)
                } else {
                    15_000.0
                }
                val atomic = h.amountAtomic.takeIf { it.isNotBlank() && it != "0" }
                    ?: Formatters.uiToAtomic(h.amountUi, h.decimals)
                runCatching {
                    PocketGuardApi.upsertGuardRule(
                        context = appContext,
                        tokenMint = h.mint,
                        symbol = h.symbol.ifBlank { "SPL" },
                        minLiquidityUsd = floorLiq,
                        maxDrop5mPct = 8.0,
                        maxWhaleSellUsd = 25_000.0,
                        emergencyAmountAtomic = atomic,
                    )
                }.onSuccess { rule ->
                    armedCount += 1
                    savedRules.add(rule)
                }
            }
            _uiState.update { st ->
                val savedMints = savedRules.map { it.tokenMint }.toSet()
                val merged = savedRules + st.rules.filterNot { it.tokenMint in savedMints }
                st.copy(
                    rules = merged,
                    isArmingAllBags = false,
                    toastMessage = if (armedCount > 0) {
                        "Armed $armedCount wallet bag${if (armedCount == 1) "" else "s"} at -30% floor"
                    } else {
                        "Could not arm wallet bags right now"
                    },
                )
            }
            if (armedCount > 0) {
                startGuardService()
                PocketGuardWidget.refreshAll(appContext)
            }
        }
    }

    fun closeRuleEditor() {
        _uiState.update { it.copy(ruleEditor = null) }
    }

    fun saveRule(minLiq: Double, maxDrop5m: Double, maxWhaleSell: Double, amountAtomic: String) {
        val target = _uiState.value.ruleEditor ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isSavingRule = true) }
            runCatching {
                PocketGuardApi.upsertGuardRule(
                    context = appContext,
                    tokenMint = target.tokenMint,
                    symbol = target.symbol,
                    minLiquidityUsd = minLiq,
                    maxDrop5mPct = maxDrop5m,
                    maxWhaleSellUsd = maxWhaleSell,
                    emergencyAmountAtomic = amountAtomic,
                )
            }.onSuccess { rule ->
                _uiState.update { st ->
                    val updated = listOf(rule) + st.rules.filterNot { it.tokenMint == rule.tokenMint }
                    st.copy(
                        rules = updated,
                        ruleEditor = null,
                        isSavingRule = false,
                        toastMessage = "${rule.symbol} drain rule saved",
                    )
                }
                startGuardService()
                viewModelScope.launch { PocketGuardWidget.refreshAll(appContext) }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isSavingRule = false,
                        toastMessage = "Failed to save rule: ${err.message}",
                    )
                }
            }
        }
    }

    fun deleteRule(rule: GuardRule) = viewModelScope.launch {
        runCatching { PocketGuardApi.deleteGuardRule(appContext, rule.tokenMint) }
            .onSuccess {
                _uiState.update { st ->
                    st.copy(
                        rules = st.rules.filterNot { it.tokenMint == rule.tokenMint },
                        ruleEditor = null,
                        toastMessage = "Removed ${rule.symbol} drain guard",
                    )
                }
                PocketGuardWidget.refreshAll(appContext)
            }
    }

    fun runDrainDrill() = viewModelScope.launch {
        _uiState.update { it.copy(isRunningDrill = true, drillBanner = null) }
        val firstRule = _uiState.value.rules.firstOrNull()
        val mint = firstRule?.tokenMint ?: PocketGuardConstants.SKR_MINT
        val symbol = firstRule?.symbol ?: "SKR"
        val amount = firstRule?.emergencyAmountAtomic ?: "100000000"

        startGuardService()

        runCatching { PocketGuardApi.triggerTestDrill(appContext, mint, symbol, amount) }
            .onSuccess { alert ->
                var deliveredViaSse = AlertBus.alerts.value.any {
                    it.alertId == alert.alertId && it.deliverySource == "SSE"
                }
                if (!deliveredViaSse && AlertBus.streamState.value == StreamState.LIVE_SSE) {
                    repeat(12) {
                        delay(100)
                        if (AlertBus.alerts.value.any { it.alertId == alert.alertId && it.deliverySource == "SSE" }) {
                            deliveredViaSse = true
                            return@repeat
                        }
                    }
                }

                val posted = if (deliveredViaSse) {
                    true
                } else {
                    AlertBus.publishAlert(appContext, alert)
                    val largeIcon = TokenAvatarBitmapCache.loadOrFetchCircularBitmap(
                        context = appContext,
                        mint = alert.tokenMint,
                        symbol = alert.symbol,
                        imageUrl = alert.imageUrl,
                        isSeekerNative = alert.tokenMint == PocketGuardConstants.SKR_MINT,
                        sizePx = 128,
                    )
                    GuardNotifications.showDrainAlert(appContext, alert, largeIcon = largeIcon)
                }
                _uiState.update {
                    it.copy(
                        isRunningDrill = false,
                        drillBanner = when {
                            deliveredViaSse ->
                                "✓ Red alert delivered via LIVE SSE (${alert.symbol}) · Swipe status bar or open Alerts tab to Emergency Exit."
                            posted ->
                                "✓ Red alert fired (${alert.symbol}) · Swipe status bar or open Alerts tab to Emergency Exit."
                            else ->
                                "Alert logged in Alerts tab (${alert.symbol}) · Check notification settings for lock-screen alerts."
                        },
                    )
                }
                viewModelScope.launch { PocketGuardWidget.refreshAll(appContext) }
            }
            .onFailure { err ->
                _uiState.update {
                    it.copy(
                        isRunningDrill = false,
                        drillBanner = "Drill error: ${err.message}",
                    )
                }
            }
    }

    fun openTokenDetail(mint: String, preview: TokenDetailPreview? = null) {
        val clean = Formatters.extractSolanaMint(mint) ?: mint.trim()
        detailJob?.cancel()
        ohlcvJob?.cancel()

        val resolvedPreview = preview ?: run {
            val st = _uiState.value
            val matchedPool = (st.searchResults.orEmpty() + st.watchlist).firstOrNull { it.tokenMint == clean }
            matchedPool?.let { p ->
                TokenDetailPreview(
                    symbol = p.symbol,
                    name = p.name,
                    priceUsd = p.priceUsd,
                    change24hPct = p.change24hPct,
                    liquidityUsd = p.liquidityUsd,
                    dex = p.dex,
                    pairLabel = p.pairLabel,
                    imageUrl = p.imageUrl,
                    isSeekerNative = p.isSeekerNative,
                    poolHealthScore = p.riskScore,
                    poolHealthGrade = p.riskGrade,
                )
            }
        }

        val initialPeriod = OhlcvPeriod.M5
        _uiState.update {
            it.copy(
                tokenDetail = TokenDetailUiState(
                    mint = clean,
                    preview = resolvedPreview,
                    isLoading = true,
                    ohlcvPeriod = initialPeriod,
                    isLoadingOhlcv = true,
                )
            )
        }
        detailJob = viewModelScope.launch {
            val auditDeferred = async { runCatching { PocketGuardApi.getTokenAudit(clean) } }
            val ohlcvDeferred = async {
                runCatching {
                    PocketGuardApi.getTokenOhlcv(
                        mint = clean,
                        timeframe = initialPeriod.timeframe,
                        aggregate = initialPeriod.aggregate,
                        limit = initialPeriod.limit,
                    )
                }
            }
            val auditRes = auditDeferred.await()
            val ohlcvRes = ohlcvDeferred.await()

            auditRes.onSuccess { a ->
                val ohlcv = ohlcvRes.getOrNull()
                val combinedProofs = (a.meta.proofs + (ohlcv?.meta?.proofs ?: emptyList()))
                val canonicalMint = a.audit.mint.ifBlank { clean }
                _uiState.update {
                    val existingPeriod = it.tokenDetail?.ohlcvPeriod ?: initialPeriod
                    it.copy(
                        tokenDetail = TokenDetailUiState(
                            mint = canonicalMint,
                            preview = resolvedPreview,
                            isLoading = false,
                            audit = a.audit,
                            candles = ohlcv?.candles ?: emptyList(),
                            ohlcvPeriod = existingPeriod,
                            isLoadingOhlcv = false,
                            proofs = combinedProofs,
                        )
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        tokenDetail = TokenDetailUiState(
                            mint = clean,
                            preview = resolvedPreview,
                            isLoading = false,
                            isLoadingOhlcv = false,
                            error = "Audit failed: ${err.message}",
                        )
                    )
                }
            }
        }
    }

    fun selectOhlcvPeriod(period: OhlcvPeriod) {
        val current = _uiState.value.tokenDetail ?: return
        if (current.ohlcvPeriod == period && current.candles.isNotEmpty() && !current.isLoadingOhlcv) return
        ohlcvJob?.cancel()
        _uiState.update { st ->
            val det = st.tokenDetail ?: return@update st
            st.copy(tokenDetail = det.copy(ohlcvPeriod = period, isLoadingOhlcv = true))
        }
        val targetMint = current.mint
        ohlcvJob = viewModelScope.launch {
            runCatching {
                PocketGuardApi.getTokenOhlcv(
                    mint = targetMint,
                    timeframe = period.timeframe,
                    aggregate = period.aggregate,
                    limit = period.limit,
                )
            }.onSuccess { resp ->
                _uiState.update { st ->
                    val det = st.tokenDetail ?: return@update st
                    if (det.mint != targetMint || det.ohlcvPeriod != period) return@update st
                    val mergedProofs = (resp.meta.proofs + det.proofs).distinctBy { it.provider + it.endpoint }
                    st.copy(
                        tokenDetail = det.copy(
                            candles = resp.candles,
                            isLoadingOhlcv = false,
                            proofs = mergedProofs,
                        )
                    )
                }
            }.onFailure {
                _uiState.update { st ->
                    val det = st.tokenDetail ?: return@update st
                    if (det.mint != targetMint) return@update st
                    st.copy(tokenDetail = det.copy(isLoadingOhlcv = false))
                }
            }
        }
    }

    fun closeTokenDetail() {
        detailJob?.cancel()
        ohlcvJob?.cancel()
        _uiState.update { it.copy(tokenDetail = null) }
    }

    fun updateScanInput(text: String) {
        _uiState.update { it.copy(scan = it.scan.copy(inputMint = text, error = null)) }
    }

    fun runScanAudit(rawInput: String, sharedBanner: String? = null) {
        val extracted = Formatters.extractSolanaMint(rawInput)
        if (extracted == null) {
            _uiState.update {
                it.copy(
                    scan = it.scan.copy(
                        inputMint = rawInput,
                        error = "Enter or scan a valid Solana mint address (32–44 Base58 chars).",
                    )
                )
            }
            return
        }
        scanJob?.cancel()
        _uiState.update {
            it.copy(
                scan = it.scan.copy(
                    inputMint = extracted,
                    sharedBanner = sharedBanner ?: it.scan.sharedBanner,
                    isScanning = true,
                    error = null,
                )
            )
        }
        scanJob = viewModelScope.launch {
            runCatching { PocketGuardApi.getTokenAudit(extracted) }
                .onSuccess { resp ->
                    _uiState.update {
                        it.copy(
                            scan = it.scan.copy(
                                isScanning = false,
                                audit = resp.audit,
                                proofs = resp.meta.proofs,
                                error = null,
                            )
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            scan = it.scan.copy(
                                isScanning = false,
                                error = "Could not audit token: ${err.message}",
                            )
                        )
                    }
                }
        }
    }

    fun openEmergencyExit(request: ExitRequest) {
        val ctx = resolveTokenContext(request.inputMint)
        val enriched = request.copy(
            decimals = if (request.decimals > 0) request.decimals else ctx.decimals,
            referencePriceUsd = if (request.referencePriceUsd > 0.0) request.referencePriceUsd else ctx.referencePriceUsd,
            walletBalanceUi = request.walletBalanceUi ?: ctx.walletBalanceUi,
        )
        _uiState.update { it.copy(exitSheet = ExitSheetState(request = enriched, isLoadingQuote = true)) }
        loadExitQuoteAndTx(enriched, _uiState.value.walletAddress)
    }

    fun changeExitSlippage(newSlippageBps: Int) {
        val current = _uiState.value.exitSheet ?: return
        val updatedReq = current.request.copy(slippageBps = newSlippageBps)
        _uiState.update { it.copy(exitSheet = current.copy(request = updatedReq, isLoadingQuote = true, error = null)) }
        loadExitQuoteAndTx(updatedReq, _uiState.value.walletAddress)
    }

    fun changeExitAmountAtomic(newAmountAtomic: String) {
        val current = _uiState.value.exitSheet ?: return
        val cleaned = newAmountAtomic.filter { it.isDigit() }
        if (cleaned.isEmpty() || cleaned == "0" || cleaned == current.request.amountAtomic) return
        val updatedReq = current.request.copy(amountAtomic = cleaned)
        _uiState.update { it.copy(exitSheet = current.copy(request = updatedReq, isLoadingQuote = true, error = null)) }
        loadExitQuoteAndTx(updatedReq, _uiState.value.walletAddress)
    }

    fun closeEmergencyExit() {
        exitJob?.cancel()
        _uiState.update { it.copy(exitSheet = null) }
    }

    private fun loadExitQuoteAndTx(request: ExitRequest, pubkey: String?) {
        exitJob?.cancel()
        exitJob = viewModelScope.launch {
            _uiState.update { st ->
                st.copy(exitSheet = st.exitSheet?.copy(isLoadingQuote = true, error = null))
            }
            val quoteRes = runCatching {
                PocketGuardApi.getEmergencyExitQuote(
                    inputMint = request.inputMint,
                    amountAtomic = request.amountAtomic,
                    slippageBps = request.slippageBps,
                )
            }
            val txRes = if (pubkey != null) {
                runCatching {
                    PocketGuardApi.buildEmergencyExitTx(
                        inputMint = request.inputMint,
                        amountAtomic = request.amountAtomic,
                        slippageBps = request.slippageBps,
                        userPublicKey = pubkey,
                        symbol = request.symbol,
                    )
                }
            } else {
                null
            }

            ensureActive()
            val quoteResp = quoteRes.getOrNull()
            val txResp = txRes?.getOrNull()
            val combinedProofs = ((txResp?.meta?.proofs ?: emptyList()) + (quoteResp?.meta?.proofs ?: emptyList()))
                .distinctBy { it.provider + it.endpoint }
            val error = when {
                txRes?.isFailure == true ->
                    "Failed to prepare exit transaction: ${txRes.exceptionOrNull()?.message}"
                quoteResp == null && txResp == null ->
                    "Failed to quote exit: ${quoteRes.exceptionOrNull()?.message}"
                else -> null
            }

            _uiState.update { st ->
                val cur = st.exitSheet ?: return@update st
                st.copy(
                    exitSheet = cur.copy(
                        isLoadingQuote = false,
                        quote = txResp?.quoteSummary ?: quoteResp?.quote,
                        txResponse = txResp,
                        proofs = combinedProofs,
                        error = error,
                    )
                )
            }
        }
    }

    fun executeMainnetExit(host: ComponentActivity) = host.lifecycleScope.launch {
        val sheet = _uiState.value.exitSheet ?: return@launch
        val tx = sheet.txResponse ?: return@launch
        val pubkey = _uiState.value.walletAddress ?: return@launch

        _uiState.update { it.copy(exitSheet = it.exitSheet?.copy(isSigning = true, error = null)) }
        try {
            val receipt = wallet.signAndSendSwap(host, tx, pubkey, sheet.request.symbol)
            _uiState.update { it.copy(exitSheet = it.exitSheet?.copy(isSigning = false, receipt = receipt)) }
        } catch (e: SeekerConnectException) {
            _uiState.update { it.copy(exitSheet = it.exitSheet?.copy(isSigning = false, error = "MWA ${e.code}: ${e.message ?: "Request declined"}")) }
        } catch (e: Exception) {
            _uiState.update { it.copy(exitSheet = it.exitSheet?.copy(isSigning = false, error = "Swap failed: ${e.message}")) }
        }
    }

    fun executeSafeSignExit(host: ComponentActivity) = host.lifecycleScope.launch {
        val sheet = _uiState.value.exitSheet ?: return@launch
        val tx = sheet.txResponse ?: return@launch
        val pubkey = _uiState.value.walletAddress ?: return@launch

        _uiState.update { it.copy(exitSheet = it.exitSheet?.copy(isSigning = true, error = null)) }
        try {
            val receipt = wallet.safeSignExit(host, tx, pubkey, sheet.request.symbol)
            _uiState.update { it.copy(exitSheet = it.exitSheet?.copy(isSigning = false, receipt = receipt)) }
        } catch (e: SeekerConnectException) {
            _uiState.update { it.copy(exitSheet = it.exitSheet?.copy(isSigning = false, error = "MWA ${e.code}: ${e.message ?: "Request declined"}")) }
        } catch (e: Exception) {
            _uiState.update { it.copy(exitSheet = it.exitSheet?.copy(isSigning = false, error = "Sign failed: ${e.message}")) }
        }
    }

    fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        when (intent.action) {
            Intent.ACTION_SEND -> {
                val sharedText = intent.getStringExtra(Intent.EXTRA_TEXT) ?: return
                _uiState.update { it.copy(activeTab = MainTab.SCAN, tokenDetail = null) }
                runScanAudit(sharedText, sharedBanner = "Received via Android System Share Sheet")
            }
            Intent.ACTION_VIEW -> {
                val uri = intent.data ?: return
                if (uri.scheme != "pocketguard") return
                when (uri.host) {
                    "exit" -> {
                        val mint = uri.getQueryParameter("mint") ?: PocketGuardConstants.SKR_MINT
                        val symbol = uri.getQueryParameter("symbol") ?: "SKR"
                        val amount = uri.getQueryParameter("amount") ?: "100000000"
                        val slippage = uri.getQueryParameter("slippage")?.toIntOrNull() ?: 150
                        val alertId = uri.getQueryParameter("alertId")
                        val title = uri.getQueryParameter("title")
                        _uiState.update { it.copy(activeTab = MainTab.ALERTS, tokenDetail = null) }
                        openEmergencyExit(
                            ExitRequest(
                                inputMint = mint,
                                symbol = symbol,
                                amountAtomic = amount,
                                slippageBps = slippage,
                                alertId = alertId,
                                alertTitle = title,
                            )
                        )
                    }
                    "token" -> {
                        val mint = uri.getQueryParameter("mint") ?: return
                        openTokenDetail(mint)
                    }
                    "alerts" -> {
                        _uiState.update { it.copy(activeTab = MainTab.ALERTS, tokenDetail = null) }
                    }
                    "scan" -> {
                        _uiState.update { it.copy(activeTab = MainTab.SCAN, tokenDetail = null) }
                    }
                    "drill" -> {
                        _uiState.update { it.copy(activeTab = MainTab.ALERTS, tokenDetail = null) }
                        runDrainDrill()
                    }
                }
            }
        }
    }
}
