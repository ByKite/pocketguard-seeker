package com.pocketguard_seeker.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import kotlin.coroutines.coroutineContext

object PocketGuardJsonParser {
    fun parseMeta(obj: JSONObject?): ApiMeta {
        if (obj == null) return ApiMeta()
        val proofs = parseProofs(obj.optJSONArray("proofs"))
        return ApiMeta(
            attribution = obj.optString("attribution", PocketGuardConstants.ATTRIBUTION_TEXT),
            attributionUrl = obj.optString("attributionUrl", PocketGuardConstants.ATTRIBUTION_URL),
            proofs = proofs,
            generatedAt = obj.optString("generatedAt", ""),
        )
    }

    fun parseProofs(arr: JSONArray?): List<ApiProof> {
        if (arr == null) return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val p = arr.optJSONObject(i) ?: continue
                add(
                    ApiProof(
                        provider = p.optString("provider", "CoinGecko API"),
                        endpoint = p.optString("endpoint", ""),
                        status = p.optInt("status", 200),
                        latencyMs = p.optLong("latencyMs", 0L),
                        cached = p.optBoolean("cached", false),
                        fetchedAt = p.optString("fetchedAt", ""),
                    )
                )
            }
        }
    }

    fun parsePoolItem(o: JSONObject): PoolItem = PoolItem(
        poolAddress = o.optString("poolAddress", ""),
        tokenMint = o.optString("tokenMint", ""),
        quoteMint = o.optString("quoteMint", PocketGuardConstants.USDC_MINT),
        symbol = o.optString("symbol", "UNKNOWN"),
        name = o.optString("name", o.optString("symbol", "Unknown")),
        pairLabel = o.optString("pairLabel", ""),
        dex = o.optString("dex", "solana"),
        imageUrl = Formatters.sanitizeImageUrl(o.optNullableString("imageUrl")),
        isSeekerNative = o.optBoolean("isSeekerNative", false),
        priceUsd = o.optDouble("priceUsd", 0.0).safeDouble(),
        liquidityUsd = o.optDouble("liquidityUsd", 0.0).safeDouble(),
        volume1hUsd = o.optDouble("volume1hUsd", 0.0).safeDouble(),
        volume24hUsd = o.optDouble("volume24hUsd", 0.0).safeDouble(),
        change5mPct = o.optDouble("change5mPct", 0.0).safeDouble(),
        change1hPct = o.optDouble("change1hPct", 0.0).safeDouble(),
        change24hPct = o.optDouble("change24hPct", 0.0).safeDouble(),
        buys1h = o.optInt("buys1h", 0),
        sells1h = o.optInt("sells1h", 0),
        sellRatio1h = o.optDouble("sellRatio1h", 0.5).safeDouble(),
        poolAgeHours = o.optDouble("poolAgeHours", 0.0).safeDouble(),
        riskScore = o.optInt("riskScore", 50),
        riskGrade = RiskGrade.parse(o.optNullableString("riskGrade")),
        riskSummary = o.optString("riskSummary", ""),
        category = o.optString("category", "LONG_TAIL_WATCH"),
    )

    fun parseWatchlist(root: JSONObject): WatchlistResponse {
        val arr = root.optJSONArray("items") ?: JSONArray()
        val items = buildList {
            for (i in 0 until arr.length()) {
                arr.optJSONObject(i)?.let { add(parsePoolItem(it)) }
            }
        }
        return WatchlistResponse(items = items, meta = parseMeta(root.optJSONObject("meta")))
    }

    fun parseAuditResponse(root: JSONObject): AuditResponse {
        val a = root.getJSONObject("audit")
        val authRaw = a.optJSONObject("authorities")
        val auth = authRaw ?: JSONObject()
        val holdersObj = a.optJSONObject("holders") ?: JSONObject()
        val topArr = holdersObj.optJSONArray("topHolders") ?: JSONArray()
        val topHolders = buildList {
            for (i in 0 until topArr.length()) {
                val h = topArr.optJSONObject(i) ?: continue
                add(
                    TopHolder(
                        rank = h.optInt("rank", i + 1),
                        address = h.optString("address", ""),
                        label = h.optNullableString("label"),
                        percentage = h.optDouble("percentage", 0.0).safeDouble(),
                    )
                )
            }
        }
        val flowObj = a.optJSONObject("flow") ?: JSONObject()
        val whaleArr = flowObj.optJSONArray("whaleSells") ?: JSONArray()
        val whaleSells = buildList {
            for (i in 0 until whaleArr.length()) {
                val w = whaleArr.optJSONObject(i) ?: continue
                add(
                    WhaleSell(
                        txHash = w.optString("txHash", ""),
                        volumeUsd = w.optDouble("volumeUsd", 0.0).safeDouble(),
                        timestamp = w.optString("timestamp", ""),
                    )
                )
            }
        }
        val recentArr = flowObj.optJSONArray("recentTrades") ?: JSONArray()
        val recentTrades = buildList {
            for (i in 0 until recentArr.length()) {
                val t = recentArr.optJSONObject(i) ?: continue
                add(
                    RecentTrade(
                        side = t.optString("side", "SELL").uppercase(),
                        txHash = t.optString("txHash", ""),
                        fromAddress = t.optString("fromAddress", ""),
                        volumeUsd = t.optDouble("volumeUsd", 0.0).safeDouble(),
                        priceUsd = t.optDouble("priceUsd", 0.0).safeDouble(),
                        timestamp = t.optString("timestamp", ""),
                    )
                )
            }
        }
        val findingsArr = a.optJSONArray("findings") ?: JSONArray()
        val findings = buildList {
            for (i in 0 until findingsArr.length()) {
                val f = findingsArr.optJSONObject(i) ?: continue
                add(
                    AuditFinding(
                        code = f.optString("code", ""),
                        severity = RiskGrade.parse(f.optNullableString("severity")),
                        title = f.optString("title", ""),
                        value = f.optString("value", ""),
                        detail = f.optString("detail", ""),
                    )
                )
            }
        }
        val primaryPool = a.optJSONObject("primaryPool")?.let { parsePoolItem(it) }
        val audit = TokenAudit(
            mint = a.optString("mint", ""),
            name = a.optString("name", "Unknown Token"),
            symbol = a.optString("symbol", "TOKEN"),
            decimals = a.optInt("decimals", 6),
            imageUrl = Formatters.sanitizeImageUrl(a.optNullableString("imageUrl")),
            isSeekerNative = a.optBoolean("isSeekerNative", false),
            gtScore = a.optNullableDouble("gtScore"),
            priceUsd = a.optDouble("priceUsd", 0.0).safeDouble(),
            liquidityUsd = a.optDouble("liquidityUsd", 0.0).safeDouble(),
            volume24hUsd = a.optDouble("volume24hUsd", 0.0).safeDouble(),
            change5mPct = a.optDouble("change5mPct", 0.0).safeDouble(),
            change1hPct = a.optDouble("change1hPct", 0.0).safeDouble(),
            change24hPct = a.optDouble("change24hPct", 0.0).safeDouble(),
            poolAgeHours = a.optDouble("poolAgeHours", 0.0).safeDouble(),
            primaryPool = primaryPool,
            poolsCount = a.optInt("poolsCount", 1),
            authorities = TokenAuthorities(
                available = authRaw != null,
                mintAuthority = auth.optNullableString("mintAuthority"),
                freezeAuthority = auth.optNullableString("freezeAuthority"),
                isMintRevoked = auth.optBoolean("isMintRevoked", false),
                isFreezeRevoked = auth.optBoolean("isFreezeRevoked", false),
                tokenProgram = auth.optString("tokenProgram", "SPL Token"),
            ),
            holders = run {
                val top1 = holdersObj.optNullableDouble("top1Pct")
                val top10 = holdersObj.optNullableDouble("top10Pct")
                val holdersAvailable = if (holdersObj.has("available")) {
                    holdersObj.optBoolean("available", false)
                } else {
                    top10 != null || topHolders.isNotEmpty()
                }
                TokenHolders(
                    available = holdersAvailable,
                    top1Pct = top1,
                    top10Pct = top10,
                    sampleSize = holdersObj.optInt("sampleSize", topHolders.size),
                    topHolders = topHolders,
                )
            },
            flow = run {
                val sellRatio = flowObj.optNullableDouble("sellVolumeRatio")
                val flowAvailable = if (flowObj.has("available")) {
                    flowObj.optBoolean("available", false)
                } else {
                    sellRatio != null
                }
                TokenFlow(
                    available = flowAvailable,
                    recentBuys = flowObj.optInt("recentBuys", 0),
                    recentSells = flowObj.optInt("recentSells", 0),
                    recentBuyVolUsd = flowObj.optDouble("recentBuyVolUsd", 0.0).safeDouble(),
                    recentSellVolUsd = flowObj.optDouble("recentSellVolUsd", 0.0).safeDouble(),
                    sellVolumeRatio = sellRatio,
                    largestSellUsd = flowObj.optDouble("largestSellUsd", 0.0).safeDouble(),
                    largestSellToLiqPct = flowObj.optDouble("largestSellToLiqPct", 0.0).safeDouble(),
                    whaleSells = whaleSells,
                    recentTrades = recentTrades,
                )
            },
            riskScore = a.optInt("riskScore", 50),
            riskGrade = RiskGrade.parse(a.optNullableString("riskGrade")),
            recommendedAction = a.optString("recommendedAction", ""),
            findings = findings,
            resolvedFromPool = a.optNullableString("resolvedFromPool"),
        )
        return AuditResponse(audit = audit, meta = parseMeta(root.optJSONObject("meta")))
    }

    fun parseOhlcv(root: JSONObject): OhlcvResponse {
        val arr = root.optJSONArray("candles") ?: JSONArray()
        val candles = buildList {
            for (i in 0 until arr.length()) {
                val c = arr.optJSONObject(i) ?: continue
                add(
                    OhlcvCandle(
                        timestamp = c.optLong("timestamp", 0L),
                        open = c.optDouble("open", 0.0).safeDouble(),
                        high = c.optDouble("high", 0.0).safeDouble(),
                        low = c.optDouble("low", 0.0).safeDouble(),
                        close = c.optDouble("close", 0.0).safeDouble(),
                        volumeUsd = c.optDouble("volumeUsd", 0.0).safeDouble(),
                    )
                )
            }
        }
        return OhlcvResponse(
            mint = root.optNullableString("tokenMint") ?: root.optString("mint", ""),
            poolAddress = root.optString("poolAddress", ""),
            timeframe = root.optString("timeframe", "minute"),
            aggregate = root.optInt("aggregate", 5),
            candles = candles,
            meta = parseMeta(root.optJSONObject("meta")),
            resolvedFromPool = root.optNullableString("resolvedFromPool"),
        )
    }

    fun parseSeekerProfile(root: JSONObject): SeekerProfileResponse {
        val p = root.getJSONObject("profile")
        val hArr = p.optJSONArray("holdings") ?: JSONArray()
        val holdings = buildList {
            for (i in 0 until hArr.length()) {
                val h = hArr.optJSONObject(i) ?: continue
                val mint = h.optString("mint", "")
                val uiAmt = h.optNullableDouble("amountUi") ?: h.optNullableDouble("uiAmount") ?: 0.0
                val rawRiskScore = if (!h.isNull("riskScore") && h.has("riskScore")) h.optInt("riskScore") else null
                add(
                    WalletHolding(
                        mint = mint,
                        symbol = h.optNullableString("symbol") ?: if (mint == PocketGuardConstants.SKR_MINT) "SKR" else "SPL",
                        name = h.optNullableString("name").orEmpty(),
                        imageUrl = Formatters.sanitizeImageUrl(h.optNullableString("imageUrl")),
                        amountUi = uiAmt.safeDouble(),
                        amountAtomic = h.optString("amountAtomic", "0"),
                        decimals = h.optInt("decimals", Formatters.inferKnownDecimals(mint)),
                        priceUsd = (h.optNullableDouble("priceUsd") ?: 0.0).safeDouble(),
                        valueUsd = (h.optNullableDouble("valueUsd") ?: 0.0).safeDouble(),
                        liquidityUsd = (h.optNullableDouble("liquidityUsd") ?: 0.0).safeDouble(),
                        volume24hUsd = (h.optNullableDouble("volume24hUsd") ?: 0.0).safeDouble(),
                        riskScore = rawRiskScore,
                        riskGrade = RiskGrade.parse(h.optNullableString("riskGrade")),
                        program = h.optNullableString("program") ?: "SPL",
                        isSeekerNative = h.optBoolean("isSeekerNative", mint == PocketGuardConstants.SKR_MINT),
                    )
                )
            }
        }
        return SeekerProfileResponse(
            profile = SeekerProfile(
                pubkey = p.optString("pubkey", ""),
                rpcStatus = p.optString("rpcStatus", "LIVE"),
                solBalance = p.optNullableDouble("solBalance"),
                usdcBalance = p.optNullableDouble("usdcBalance"),
                skrBalance = p.optNullableDouble("skrBalance"),
                skrPriceUsd = p.optNullableDouble("skrPriceUsd"),
                skrValueUsd = p.optNullableDouble("skrValueUsd"),
                solValueUsd = p.optNullableDouble("solValueUsd"),
                portfolioTotalUsd = p.optNullableDouble("portfolioTotalUsd"),
                isSeekerGenesisHolder = p.optNullableBoolean("isSeekerGenesisHolder"),
                sgtMint = p.optNullableString("sgtMint"),
                sgtExplorerUrl = p.optNullableString("sgtExplorerUrl"),
                sgtGroupAddress = p.optString("sgtGroupAddress", PocketGuardConstants.SGT_GROUP_ADDRESS),
                token2022Count = p.optInt("token2022Count", 0),
                tier = p.optString("tier", "STANDARD"),
                priorityPollingSec = p.optInt("priorityPollingSec", 30),
                holdings = holdings,
                ownershipVerified = p.optBoolean("ownershipVerified", false),
                entitlementStatus = p.optNullableString("entitlementStatus").orEmpty(),
            ),
            meta = parseMeta(root.optJSONObject("meta")),
        )
    }

    fun parseWalletChallenge(root: JSONObject): WalletChallengeResponse = WalletChallengeResponse(
        challengeId = root.getString("challengeId"),
        message = root.getString("message"),
        expiresAt = root.optString("expiresAt", ""),
    )

    fun parseRule(r: JSONObject): GuardRule = GuardRule(
        id = r.optString("id", ""),
        deviceId = r.optString("deviceId", ""),
        tokenMint = r.optString("tokenMint", ""),
        symbol = r.optString("symbol", "TOKEN"),
        minLiquidityUsd = r.optDouble("minLiquidityUsd", 50000.0).safeDouble(),
        maxDrop5mPct = r.optDouble("maxDrop5mPct", 8.0).safeDouble(),
        maxWhaleSellUsd = r.optDouble("maxWhaleSellUsd", 25000.0).safeDouble(),
        emergencyAmountAtomic = r.optString("emergencyAmountAtomic", "100000000"),
        enabled = r.optBoolean("enabled", true),
        updatedAt = r.optString("updatedAt", ""),
    )

    fun parseAlert(o: JSONObject, deliverySource: String? = null): GuardAlert {
        val m = o.optJSONObject("metrics") ?: JSONObject()
        val act = o.optJSONObject("action") ?: JSONObject()
        return GuardAlert(
            alertId = o.optString("alertId", "alrt_${System.currentTimeMillis()}"),
            deviceId = o.optString("deviceId", ""),
            createdAt = o.optString("createdAt", ""),
            attribution = o.optString("attribution", PocketGuardConstants.ATTRIBUTION_TEXT),
            isTestDrill = o.optBoolean("isTestDrill", false),
            severity = RiskGrade.parse(o.optString("severity", "CRITICAL")),
            type = o.optString("type", "LIQUIDITY_DRAIN"),
            tokenMint = o.optString("tokenMint", PocketGuardConstants.SKR_MINT),
            poolAddress = o.optNullableString("poolAddress"),
            imageUrl = Formatters.sanitizeImageUrl(o.optNullableString("imageUrl")),
            symbol = o.optString("symbol", "SKR"),
            pairLabel = o.optString("pairLabel", ""),
            title = o.optString("title", "Liquidity Drain Alert"),
            body = o.optString("body", ""),
            metrics = AlertMetrics(
                livePriceUsd = m.optDouble("livePriceUsd", 0.0).safeDouble(),
                liveLiquidityUsd = m.optDouble("liveLiquidityUsd", 0.0).safeDouble(),
                simulatedDropPct = m.optNullableDouble("simulatedDropPct") ?: m.optNullableDouble("dropPct"),
                change5mPct = m.optNullableDouble("change5mPct"),
                liqDropPct = m.optNullableDouble("liqDropPct"),
                thresholdLiquidityUsd = m.optNullableDouble("thresholdLiquidityUsd"),
                whaleSellUsd = m.optNullableDouble("whaleSellUsd"),
                quoteOutUsdc = m.optNullableDouble("quoteOutUsdc"),
                priceImpactPct = m.optNullableDouble("priceImpactPct"),
            ),
            action = AlertAction(
                type = act.optString("type", "EMERGENCY_EXIT_USDC"),
                inputMint = act.optString("inputMint", o.optString("tokenMint", PocketGuardConstants.SKR_MINT)),
                outputMint = act.optString("outputMint", PocketGuardConstants.USDC_MINT),
                amountAtomic = act.optString("amountAtomic", "100000000"),
                slippageBps = act.optInt("slippageBps", 150),
            ),
            deliverySource = deliverySource ?: o.optNullableString("deliverySource") ?: "LIVE",
        )
    }

    fun parseQuote(q: JSONObject): EmergencyQuote {
        val routeArr = q.optJSONArray("routeLabels") ?: JSONArray()
        val routes = buildList {
            for (i in 0 until routeArr.length()) {
                add(routeArr.optString(i, ""))
            }
        }.filter { it.isNotBlank() }
        val inputMint = q.optString("inputMint", "")
        val cgRef = (q.optNullableDouble("coingeckoReferencePriceUsd")
            ?: q.optNullableDouble("coingeckoPriceUsd")
            ?: 0.0).safeDouble()
        return EmergencyQuote(
            inputMint = inputMint,
            outputMint = q.optString("outputMint", PocketGuardConstants.USDC_MINT),
            inAmountAtomic = q.optString("inAmountAtomic", "100000000"),
            outAmountAtomic = q.optString("outAmountAtomic", "0"),
            outAmountUsdc = q.optDouble("outAmountUsdc", 0.0).safeDouble(),
            priceImpactPct = q.optDouble("priceImpactPct", 0.0).safeDouble(),
            slippageBps = q.optInt("slippageBps", 150),
            routeLabels = routes,
            coingeckoReferencePriceUsd = cgRef,
            coingeckoPoolLiquidityUsd = q.optDouble("coingeckoPoolLiquidityUsd", 0.0).safeDouble(),
            inputDecimals = q.optInt("inputDecimals", Formatters.inferKnownDecimals(inputMint)),
            inAmountUi = q.optNullableDouble("inAmountUi"),
            effectiveExitPriceUsd = q.optNullableDouble("effectiveExitPriceUsd"),
            coingeckoSpreadPct = q.optNullableDouble("coingeckoSpreadPct"),
        )
    }

    fun parseEmergencyTx(root: JSONObject): EmergencyTxResponse {
        val txMode = root.optNullableString("txMode") ?: "JUPITER_VERSIONED_SWAP"
        val swapTransaction = root.optNullableString("swapTransactionBase64")
        val canBroadcastSwap = root.optNullableBoolean("canBroadcastSwap") ?: false
        val recommendedSignAction = root.optNullableString("recommendedSignAction") ?: when {
            txMode == "SOLANA_MEMO_PREVIEW_ONLY" || swapTransaction == null -> "SIGN_MEMO_PREVIEW_ONLY"
            canBroadcastSwap -> "SIGN_AND_SEND_SWAP"
            else -> "SIGN_SWAP_DRY_RUN"
        }
        return EmergencyTxResponse(
            txMode = txMode,
            canBroadcastSwap = canBroadcastSwap,
            recommendedSignAction = recommendedSignAction,
            fallbackReason = root.optNullableString("fallbackReason"),
            swapTransactionBase64 = swapTransaction,
            memoFallbackTransactionBase64 = root.optNullableString("memoFallbackTransactionBase64"),
            memoText = root.optString("memoText", ""),
            lastValidBlockHeight = root.optLong("lastValidBlockHeight", 0L),
            simulationWarning = root.optNullableString("simulationWarning"),
            quoteSummary = parseQuote(root.optJSONObject("quoteSummary") ?: JSONObject()),
            meta = parseMeta(root.optJSONObject("meta")),
        )
    }

    fun parseWidgetSummary(root: JSONObject): WidgetSummary {
        val arr = root.optJSONArray("tokens") ?: JSONArray()
        val tokens = buildList {
            for (i in 0 until arr.length()) {
                val t = arr.optJSONObject(i) ?: continue
                add(
                    WidgetToken(
                        mint = t.optString("mint", ""),
                        symbol = t.optString("symbol", ""),
                        imageUrl = Formatters.sanitizeImageUrl(t.optNullableString("imageUrl")),
                        priceUsd = t.optDouble("priceUsd", 0.0).safeDouble(),
                        change24hPct = t.optDouble("change24hPct", 0.0).safeDouble(),
                        liquidityUsd = t.optDouble("liquidityUsd", 0.0).safeDouble(),
                        riskScore = t.optInt("riskScore", 50),
                        riskGrade = RiskGrade.parse(t.optNullableString("riskGrade")),
                        isSeekerNative = t.optBoolean("isSeekerNative", false),
                        isGuarded = t.optBoolean("isGuarded", false),
                    )
                )
            }
        }
        val latestAlertObj = root.optJSONObject("latestAlert")
        val latestAlert = latestAlertObj?.let { la ->
            val mint = la.optNullableString("tokenMint") ?: return@let null
            WidgetAlertBanner(
                alertId = la.optString("alertId", ""),
                symbol = la.optString("symbol", "SKR"),
                tokenMint = mint,
                amountAtomic = la.optString("amountAtomic", "100000000"),
                slippageBps = la.optInt("slippageBps", 150),
                title = la.optString("title", root.optNullableString("latestAlertTitle").orEmpty()),
                isTestDrill = la.optBoolean("isTestDrill", false),
            )
        }
        return WidgetSummary(
            shieldStatus = RiskGrade.parse(root.optNullableString("shieldStatus")),
            activeAlertCount = root.optInt("activeAlertCount", 0),
            latestAlertTitle = root.optNullableString("latestAlertTitle") ?: latestAlert?.title,
            tokens = tokens,
            attribution = root.optString("attribution", PocketGuardConstants.ATTRIBUTION_TEXT),
            updatedAt = root.optString("updatedAt", ""),
            dataStatus = root.optNullableString("dataStatus") ?: "LIVE",
            deviceBound = root.optBoolean("deviceBound", false),
            latestAlert = latestAlert,
        )
    }

    private fun JSONObject.optNullableString(key: String): String? =
        (opt(key) as? String)?.takeIf { it.isNotBlank() && it.trim() != "null" }

    private fun JSONObject.optNullableDouble(key: String): Double? =
        if (!isNull(key)) optDouble(key).takeIf { it.isFinite() } else null

    private fun JSONObject.optNullableBoolean(key: String): Boolean? =
        if (!isNull(key)) opt(key) as? Boolean else null

    private fun Double.safeDouble(): Double = if (this.isNaN() || this.isInfinite()) 0.0 else this
}

object PocketGuardApi {
    private val jsonMedia = "application/json; charset=utf-8".toMediaType()

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .build()

    val sharedHttpClient: OkHttpClient
        get() = client

    private val sseClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.SECONDS)
        .pingInterval(25, TimeUnit.SECONDS)
        .build()

    private val bitmapCache = object : LruCache<String, Bitmap>(24) {}
    private val authMutex = Mutex()

    private class HttpStatusException(val code: Int, message: String) : IOException(message)

    suspend fun ensureDeviceCredentials(context: Context, forceRefresh: Boolean = false): DeviceCredentials =
        authMutex.withLock {
            val store = DeviceIdStore(context)
            if (!forceRefresh) {
                store.loadCredentials()?.let { return@withLock it }
            }
            val resp = postJson("/api/v1/device/register", JSONObject())
            val creds = DeviceCredentials(
                deviceId = resp.getString("deviceId"),
                deviceToken = resp.getString("deviceToken"),
            )
            store.saveCredentials(creds)
            creds
        }

    private suspend fun <T> withDeviceAuth(
        context: Context,
        block: suspend (DeviceCredentials) -> T,
    ): T {
        val creds = ensureDeviceCredentials(context)
        return try {
            block(creds)
        } catch (e: HttpStatusException) {
            if (e.code == 401) {
                val refreshed = ensureDeviceCredentials(context, forceRefresh = true)
                block(refreshed)
            } else {
                throw e
            }
        }
    }

    private suspend fun getJson(pathAndQuery: String, deviceToken: String? = null): JSONObject = withContext(Dispatchers.IO) {
        val req = Request.Builder()
            .url("${PocketGuardConstants.BASE_URL}$pathAndQuery")
            .header("Accept", "application/json")
            .apply { if (!deviceToken.isNullOrBlank()) header("X-Device-Token", deviceToken) }
            .get()
            .build()
        client.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw HttpStatusException(resp.code, "HTTP ${resp.code}: ${body.take(180)}")
            }
            JSONObject(body)
        }
    }

    private suspend fun postJson(pathAndQuery: String, payload: JSONObject, deviceToken: String? = null): JSONObject = withContext(Dispatchers.IO) {
        val req = Request.Builder()
            .url("${PocketGuardConstants.BASE_URL}$pathAndQuery")
            .header("Accept", "application/json")
            .apply { if (!deviceToken.isNullOrBlank()) header("X-Device-Token", deviceToken) }
            .post(payload.toString().toRequestBody(jsonMedia))
            .build()
        client.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw HttpStatusException(resp.code, "HTTP ${resp.code}: ${body.take(180)}")
            }
            JSONObject(body)
        }
    }

    private suspend fun deleteJson(pathAndQuery: String, deviceToken: String? = null): JSONObject = withContext(Dispatchers.IO) {
        val req = Request.Builder()
            .url("${PocketGuardConstants.BASE_URL}$pathAndQuery")
            .header("Accept", "application/json")
            .apply { if (!deviceToken.isNullOrBlank()) header("X-Device-Token", deviceToken) }
            .delete()
            .build()
        client.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw HttpStatusException(resp.code, "HTTP ${resp.code}: ${body.take(180)}")
            }
            JSONObject(body)
        }
    }

    suspend fun getFeaturedWatchlist(): WatchlistResponse =
        PocketGuardJsonParser.parseWatchlist(getJson("/api/v1/watchlist/featured"))

    suspend fun searchTokens(query: String): WatchlistResponse {
        val q = URLEncoder.encode(query.trim(), "UTF-8")
        return PocketGuardJsonParser.parseWatchlist(getJson("/api/v1/search?q=$q"))
    }

    suspend fun getTokenAudit(mint: String): AuditResponse =
        PocketGuardJsonParser.parseAuditResponse(getJson("/api/v1/token/$mint/audit"))

    suspend fun getTokenOhlcv(
        mint: String,
        timeframe: String = "minute",
        aggregate: Int = 5,
        limit: Int = 36,
    ): OhlcvResponse =
        PocketGuardJsonParser.parseOhlcv(
            getJson("/api/v1/token/$mint/ohlcv?timeframe=$timeframe&aggregate=$aggregate&limit=$limit")
        )

    suspend fun getWidgetSummaryRaw(context: Context): Pair<WidgetSummary, String> = withContext(Dispatchers.IO) {
        val creds = runCatching { ensureDeviceCredentials(context) }.getOrNull()
        val url = if (creds != null) {
            val q = URLEncoder.encode(creds.deviceId, "UTF-8")
            "${PocketGuardConstants.BASE_URL}/api/v1/widget/summary?deviceId=$q"
        } else {
            "${PocketGuardConstants.BASE_URL}/api/v1/widget/summary"
        }
        val req = Request.Builder()
            .url(url)
            .header("Accept", "application/json")
            .apply { if (creds != null) header("X-Device-Token", creds.deviceToken) }
            .get()
            .build()
        client.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) throw IOException("HTTP ${resp.code}")
            PocketGuardJsonParser.parseWidgetSummary(JSONObject(body)) to body
        }
    }

    suspend fun getSeekerProfile(context: Context, pubkey: String): SeekerProfileResponse =
        withDeviceAuth(context) { creds ->
            PocketGuardJsonParser.parseSeekerProfile(
                getJson("/api/v1/wallet/$pubkey/seeker-profile", creds.deviceToken)
            )
        }

    /**
     * Strictly read-only SGT & holdings inspection for any Solana public key.
     * Omits X-Device-Token so inspecting a third-party pubkey never alters device polling entitlements.
     */
    suspend fun inspectAnyWalletProfile(pubkey: String): SeekerProfileResponse =
        PocketGuardJsonParser.parseSeekerProfile(
            getJson("/api/v1/wallet/${pubkey.trim()}/seeker-profile", deviceToken = null)
        )

    suspend fun requestWalletChallenge(context: Context, pubkey: String): WalletChallengeResponse =
        withDeviceAuth(context) { creds ->
            val body = JSONObject().put("pubkey", pubkey)
            PocketGuardJsonParser.parseWalletChallenge(
                postJson("/api/v1/wallet/challenge", body, creds.deviceToken)
            )
        }

    suspend fun verifyWalletOwnership(
        context: Context,
        challengeId: String,
        signatureBase64: String,
    ): Boolean = withDeviceAuth(context) { creds ->
        val body = JSONObject().apply {
            put("challengeId", challengeId)
            put("signatureBase64", signatureBase64)
        }
        val root = postJson("/api/v1/wallet/verify-ownership", body, creds.deviceToken)
        root.optBoolean("ok", true)
    }

    suspend fun getGuardRules(context: Context): List<GuardRule> = withDeviceAuth(context) { creds ->
        val q = URLEncoder.encode(creds.deviceId, "UTF-8")
        val root = getJson("/api/v1/guard/rules?deviceId=$q", creds.deviceToken)
        val arr = root.optJSONArray("rules") ?: JSONArray()
        buildList {
            for (i in 0 until arr.length()) {
                arr.optJSONObject(i)?.let { add(PocketGuardJsonParser.parseRule(it)) }
            }
        }
    }

    suspend fun upsertGuardRule(
        context: Context,
        tokenMint: String,
        symbol: String,
        minLiquidityUsd: Double,
        maxDrop5mPct: Double,
        maxWhaleSellUsd: Double,
        emergencyAmountAtomic: String,
    ): GuardRule = withDeviceAuth(context) { creds ->
        val body = JSONObject().apply {
            put("deviceId", creds.deviceId)
            put("tokenMint", tokenMint)
            put("symbol", symbol)
            put("minLiquidityUsd", minLiquidityUsd)
            put("maxDrop5mPct", maxDrop5mPct)
            put("maxWhaleSellUsd", maxWhaleSellUsd)
            put("emergencyAmountAtomic", emergencyAmountAtomic)
        }
        val root = postJson("/api/v1/guard/rules", body, creds.deviceToken)
        PocketGuardJsonParser.parseRule(root.getJSONObject("rule"))
    }

    suspend fun deleteGuardRule(context: Context, tokenMint: String): Boolean = withDeviceAuth(context) { creds ->
        val q = URLEncoder.encode(creds.deviceId, "UTF-8")
        val root = deleteJson("/api/v1/guard/rules/$tokenMint?deviceId=$q", creds.deviceToken)
        root.optBoolean("deleted", true)
    }

    suspend fun pollAlerts(context: Context, sinceIso: String? = null): List<GuardAlert> = withDeviceAuth(context) { creds ->
        val qDev = URLEncoder.encode(creds.deviceId, "UTF-8")
        val suffix = if (!sinceIso.isNullOrBlank()) "&since=${URLEncoder.encode(sinceIso, "UTF-8")}" else ""
        val root = getJson("/api/v1/guard/alerts?deviceId=$qDev$suffix", creds.deviceToken)
        val arr = root.optJSONArray("alerts") ?: JSONArray()
        buildList {
            for (i in 0 until arr.length()) {
                arr.optJSONObject(i)?.let { add(PocketGuardJsonParser.parseAlert(it, deliverySource = "POLL")) }
            }
        }
    }

    suspend fun triggerTestDrill(
        context: Context,
        tokenMint: String = PocketGuardConstants.SKR_MINT,
        symbol: String = "SKR",
        amountAtomic: String = "100000000",
    ): GuardAlert = withDeviceAuth(context) { creds ->
        val body = JSONObject().apply {
            put("deviceId", creds.deviceId)
            put("tokenMint", tokenMint)
            put("symbol", symbol)
            put("amountAtomic", amountAtomic)
        }
        val root = postJson("/api/v1/guard/test-drill", body, creds.deviceToken)
        PocketGuardJsonParser.parseAlert(root.getJSONObject("alert"), deliverySource = "DRILL_HTTP")
    }

    suspend fun getEmergencyExitQuote(
        inputMint: String,
        amountAtomic: String,
        slippageBps: Int,
    ): EmergencyQuoteResponse {
        val body = JSONObject().apply {
            put("inputMint", inputMint)
            put("outputMint", PocketGuardConstants.USDC_MINT)
            put("amountAtomic", amountAtomic)
            put("slippageBps", slippageBps)
        }
        val root = postJson("/api/v1/swap/emergency-exit/quote", body)
        return EmergencyQuoteResponse(
            quote = PocketGuardJsonParser.parseQuote(root.getJSONObject("quote")),
            meta = PocketGuardJsonParser.parseMeta(root.optJSONObject("meta")),
        )
    }

    suspend fun buildEmergencyExitTx(
        inputMint: String,
        amountAtomic: String,
        slippageBps: Int,
        userPublicKey: String,
        symbol: String,
    ): EmergencyTxResponse {
        val body = JSONObject().apply {
            put("inputMint", inputMint)
            put("outputMint", PocketGuardConstants.USDC_MINT)
            put("amountAtomic", amountAtomic)
            put("slippageBps", slippageBps)
            put("userPublicKey", userPublicKey)
            put("symbol", symbol)
        }
        return PocketGuardJsonParser.parseEmergencyTx(postJson("/api/v1/swap/emergency-exit/tx", body))
    }

    suspend fun fetchTokenBitmap(url: String?): Bitmap? {
        val cleanUrl = Formatters.sanitizeImageUrl(url) ?: return null
        bitmapCache.get(cleanUrl)?.let { return it }
        return withContext(Dispatchers.IO) {
            runCatching {
                val req = Request.Builder()
                    .url(cleanUrl)
                    .header("Accept", "image/avif,image/webp,image/png,image/jpeg,image/*,*/*;q=0.8")
                    .header(
                        "User-Agent",
                        "Mozilla/5.0 (Linux; Android 15; Seeker) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36",
                    )
                    .get()
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use null
                    val bytes = resp.body?.bytes() ?: return@use null
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.also {
                        bitmapCache.put(cleanUrl, it)
                    }
                }
            }.getOrNull()
        }
    }

    /**
     * Streams Server-Sent Events from /api/v1/guard/stream until cancelled or disconnected.
     */
    suspend fun streamAlerts(
        context: Context,
        onConnected: () -> Unit,
        onAlert: (GuardAlert) -> Unit,
        onCallCreated: (Call) -> Unit = {},
    ) = withDeviceAuth(context) { creds ->
        withContext(Dispatchers.IO) {
            val q = URLEncoder.encode(creds.deviceId, "UTF-8")
            val req = Request.Builder()
                .url("${PocketGuardConstants.BASE_URL}/api/v1/guard/stream?deviceId=$q")
                .header("Accept", "text/event-stream")
                .header("Cache-Control", "no-cache")
                .header("X-Device-Token", creds.deviceToken)
                .get()
                .build()
            val call = sseClient.newCall(req)
            onCallCreated(call)
            call.execute().use { resp ->
                if (!resp.isSuccessful) {
                    throw HttpStatusException(resp.code, "SSE HTTP ${resp.code}")
                }
                onConnected()
                val reader = resp.body?.charStream()?.buffered() ?: return@use
                var eventType = "message"
                val dataBuf = StringBuilder()
                while (coroutineContext.isActive) {
                    val line = reader.readLine() ?: break
                    when {
                        line.isEmpty() -> {
                            if (dataBuf.isNotEmpty()) {
                                val payload = dataBuf.toString().trim()
                                dataBuf.setLength(0)
                                if (eventType == "alert") {
                                    runCatching {
                                        val json = JSONObject(payload)
                                        val alertObj = json.optJSONObject("alert") ?: json
                                        onAlert(PocketGuardJsonParser.parseAlert(alertObj, deliverySource = "SSE"))
                                    }
                                }
                                eventType = "message"
                            }
                        }
                        line.startsWith("event:") -> {
                            eventType = line.removePrefix("event:").trim()
                        }
                        line.startsWith("data:") -> {
                            dataBuf.append(line.removePrefix("data:").trim()).append('\n')
                        }
                    }
                }
            }
        }
    }
}
