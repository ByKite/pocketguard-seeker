package com.pocketguard_seeker.data

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode
import java.util.Locale
import kotlin.math.abs

object PocketGuardConstants {
    const val BASE_URL = "https://pocketguard.thecode.blog"
    const val ATTRIBUTION_TEXT = "Data by CoinGecko API"
    const val ATTRIBUTION_URL = "https://www.coingecko.com/en/api"
    const val SKR_MINT = "SKRbvo6Gf7GondiT3BbTfuRDPqLWei4j2Qy2NPGZhW3"
    const val SOL_MINT = "So11111111111111111111111111111111111111112"
    const val JUP_MINT = "JUPyiwrYJFskUPiHa7hkeR8VUtAeFoSYbKedZNsDvCN"
    const val BONK_MINT = "DezXAZ8z7PnrnRJjz3wXBoRgixCa6xjnB7YaB1pPB263"
    const val USDC_MINT = "EPjFWdd5AufqSSqeM2qN1xzybapC8G4wEGGkZwyTDt1v"
    const val USDT_MINT = "Es9vMFrzaCERmJfrF4H2FYD4KCoNkY11McCe8BenwNYB"
    const val SGT_GROUP_ADDRESS = "GT22s89nU4iWFkNXj1Bw6uYhJJWDRPpShHt4Bk8f99Te"
    const val DAPP_URI = "https://pocketguard.thecode.blog"
    const val SOLANA_MAINNET_CHAIN = "solana:mainnet"
    val STABLECOIN_MINTS = setOf(
        USDC_MINT,
        USDT_MINT,
        "2u1tszSeqZ3qBWF3uNGPFc8TzMk2tdiwknnRMWGWjGWH", // USDG
        "2b1kV6DkPAnxd5ixfnxCpjxmKwqjjaYmCZfHsFu24GXo", // PYUSD
        "USDSwr9ApdHk5bvJKMjzff41FfuX8bSxdKcR81vTwcA", // USDS
        "9zNQRsGLjNKwCUU5Gq5LR8beUCPzQMVMqKAi3SSZh54u", // FDUSD
    )
}

enum class RiskGrade {
    SAFE,
    WATCH,
    CRITICAL,
    ALERT_ACTIVE,
    DEGRADED,
    UNKNOWN;

    companion object {
        fun parse(raw: String?): RiskGrade = when (raw?.uppercase(Locale.US)) {
            "SAFE" -> SAFE
            "WATCH" -> WATCH
            "CRITICAL" -> CRITICAL
            "ALERT_ACTIVE" -> ALERT_ACTIVE
            "DEGRADED" -> DEGRADED
            "UNKNOWN" -> UNKNOWN
            else -> UNKNOWN
        }
    }
}

data class ApiProof(
    val provider: String,
    val endpoint: String,
    val status: Int,
    val latencyMs: Long,
    val cached: Boolean,
    val fetchedAt: String,
)

data class ApiMeta(
    val attribution: String = PocketGuardConstants.ATTRIBUTION_TEXT,
    val attributionUrl: String = PocketGuardConstants.ATTRIBUTION_URL,
    val proofs: List<ApiProof> = emptyList(),
    val generatedAt: String = "",
)

data class PoolItem(
    val poolAddress: String,
    val tokenMint: String,
    val quoteMint: String,
    val symbol: String,
    val name: String,
    val pairLabel: String,
    val dex: String,
    val imageUrl: String?,
    val isSeekerNative: Boolean,
    val priceUsd: Double,
    val liquidityUsd: Double,
    val volume1hUsd: Double,
    val volume24hUsd: Double,
    val change5mPct: Double,
    val change1hPct: Double,
    val change24hPct: Double,
    val buys1h: Int,
    val sells1h: Int,
    val sellRatio1h: Double,
    val poolAgeHours: Double,
    val riskScore: Int,
    val riskGrade: RiskGrade,
    val riskSummary: String,
    val category: String,
)

data class WatchlistResponse(
    val items: List<PoolItem>,
    val meta: ApiMeta,
)

data class TokenAuthorities(
    val available: Boolean = true,
    val mintAuthority: String?,
    val freezeAuthority: String?,
    val isMintRevoked: Boolean,
    val isFreezeRevoked: Boolean,
    val tokenProgram: String,
)

data class TopHolder(
    val rank: Int,
    val address: String,
    val label: String?,
    val percentage: Double,
)

data class TokenHolders(
    val available: Boolean = true,
    val top1Pct: Double?,
    val top10Pct: Double?,
    val sampleSize: Int,
    val topHolders: List<TopHolder>,
)

data class WhaleSell(
    val txHash: String,
    val volumeUsd: Double,
    val timestamp: String,
)

data class RecentTrade(
    val side: String,
    val txHash: String,
    val fromAddress: String = "",
    val volumeUsd: Double,
    val priceUsd: Double = 0.0,
    val timestamp: String = "",
)

data class TokenFlow(
    val available: Boolean = true,
    val recentBuys: Int,
    val recentSells: Int,
    val recentBuyVolUsd: Double,
    val recentSellVolUsd: Double,
    val sellVolumeRatio: Double?,
    val largestSellUsd: Double,
    val largestSellToLiqPct: Double,
    val whaleSells: List<WhaleSell>,
    val recentTrades: List<RecentTrade> = emptyList(),
)

data class AuditFinding(
    val code: String,
    val severity: RiskGrade,
    val title: String,
    val value: String,
    val detail: String,
)

data class TokenAudit(
    val mint: String,
    val name: String,
    val symbol: String,
    val decimals: Int,
    val imageUrl: String?,
    val isSeekerNative: Boolean,
    val gtScore: Double?,
    val priceUsd: Double,
    val liquidityUsd: Double,
    val volume24hUsd: Double,
    val change5mPct: Double,
    val change1hPct: Double,
    val change24hPct: Double,
    val poolAgeHours: Double,
    val primaryPool: PoolItem?,
    val poolsCount: Int,
    val authorities: TokenAuthorities,
    val holders: TokenHolders,
    val flow: TokenFlow,
    val riskScore: Int,
    val riskGrade: RiskGrade,
    val recommendedAction: String,
    val findings: List<AuditFinding>,
    val resolvedFromPool: String? = null,
)

data class AuditResponse(
    val audit: TokenAudit,
    val meta: ApiMeta,
)

enum class OhlcvPeriod(
    val label: String,
    val timeframe: String,
    val aggregate: Int,
    val limit: Int,
) {
    M5("5m", "minute", 5, 36),
    M15("15m", "minute", 15, 36),
    H1("1h", "hour", 1, 36),
}

data class OhlcvCandle(
    val timestamp: Long,
    val open: Double,
    val high: Double,
    val low: Double,
    val close: Double,
    val volumeUsd: Double,
)

data class OhlcvResponse(
    val mint: String,
    val poolAddress: String,
    val timeframe: String,
    val aggregate: Int,
    val candles: List<OhlcvCandle>,
    val meta: ApiMeta,
    val resolvedFromPool: String? = null,
)

data class WalletHolding(
    val mint: String,
    val symbol: String,
    val name: String = "",
    val imageUrl: String? = null,
    val amountUi: Double,
    val amountAtomic: String,
    val decimals: Int,
    val priceUsd: Double = 0.0,
    val valueUsd: Double = 0.0,
    val liquidityUsd: Double = 0.0,
    val volume24hUsd: Double = 0.0,
    val riskScore: Int? = null,
    val riskGrade: RiskGrade = RiskGrade.UNKNOWN,
    val program: String = "SPL",
    val isSeekerNative: Boolean = false,
)

data class SeekerProfile(
    val pubkey: String,
    val rpcStatus: String,
    val solBalance: Double?,
    val usdcBalance: Double?,
    val skrBalance: Double?,
    val skrPriceUsd: Double?,
    val skrValueUsd: Double?,
    val solValueUsd: Double? = null,
    val portfolioTotalUsd: Double? = null,
    val isSeekerGenesisHolder: Boolean?,
    val sgtMint: String?,
    val sgtExplorerUrl: String? = null,
    val sgtGroupAddress: String,
    val token2022Count: Int,
    val tier: String,
    val priorityPollingSec: Int,
    val holdings: List<WalletHolding>,
    val ownershipVerified: Boolean = false,
    val entitlementStatus: String = "",
) {
    val isRpcVerificationUnavailable: Boolean
        get() = rpcStatus == "DEGRADED" || isSeekerGenesisHolder == null
}

data class SeekerProfileResponse(
    val profile: SeekerProfile,
    val meta: ApiMeta,
)

data class WalletChallengeResponse(
    val challengeId: String,
    val message: String,
    val expiresAt: String,
)

data class GuardRule(
    val id: String,
    val deviceId: String,
    val tokenMint: String,
    val symbol: String,
    val minLiquidityUsd: Double,
    val maxDrop5mPct: Double,
    val maxWhaleSellUsd: Double,
    val emergencyAmountAtomic: String,
    val enabled: Boolean,
    val updatedAt: String,
)

data class AlertMetrics(
    val livePriceUsd: Double,
    val liveLiquidityUsd: Double,
    val simulatedDropPct: Double?,
    val change5mPct: Double? = null,
    val liqDropPct: Double? = null,
    val thresholdLiquidityUsd: Double? = null,
    val whaleSellUsd: Double? = null,
    val quoteOutUsdc: Double?,
    val priceImpactPct: Double?,
)

data class AlertAction(
    val type: String,
    val inputMint: String,
    val outputMint: String,
    val amountAtomic: String,
    val slippageBps: Int,
)

data class GuardAlert(
    val alertId: String,
    val deviceId: String,
    val createdAt: String,
    val attribution: String,
    val isTestDrill: Boolean,
    val severity: RiskGrade,
    val type: String,
    val tokenMint: String,
    val poolAddress: String? = null,
    val imageUrl: String? = null,
    val symbol: String,
    val pairLabel: String,
    val title: String,
    val body: String,
    val metrics: AlertMetrics,
    val action: AlertAction,
    val deliverySource: String = "LIVE",
)

data class EmergencyQuote(
    val inputMint: String,
    val outputMint: String,
    val inAmountAtomic: String,
    val outAmountAtomic: String,
    val outAmountUsdc: Double,
    val priceImpactPct: Double,
    val slippageBps: Int,
    val routeLabels: List<String>,
    val coingeckoReferencePriceUsd: Double,
    val coingeckoPoolLiquidityUsd: Double,
    val inputDecimals: Int = 6,
    val inAmountUi: Double? = null,
    val effectiveExitPriceUsd: Double? = null,
    val coingeckoSpreadPct: Double? = null,
)

data class EmergencyQuoteResponse(
    val quote: EmergencyQuote,
    val meta: ApiMeta,
)

data class EmergencyTxResponse(
    val txMode: String,
    val canBroadcastSwap: Boolean,
    val recommendedSignAction: String,
    val fallbackReason: String?,
    val swapTransactionBase64: String?,
    val memoFallbackTransactionBase64: String?,
    val memoText: String,
    val lastValidBlockHeight: Long,
    val simulationWarning: String?,
    val quoteSummary: EmergencyQuote,
    val meta: ApiMeta,
) {
    val isMemoPreviewOnly: Boolean
        get() = txMode == "SOLANA_MEMO_PREVIEW_ONLY" ||
            recommendedSignAction == "SIGN_MEMO_PREVIEW_ONLY" ||
            swapTransactionBase64.isNullOrBlank()

    val canSignAndSendSwap: Boolean
        get() = canBroadcastSwap && !isMemoPreviewOnly && recommendedSignAction == "SIGN_AND_SEND_SWAP"
}

data class VerifiedExitReceipt(
    val signatureBase58: String,
    val executionMode: String,
    val broadcastToMainnet: Boolean,
    val signerPubkey: String,
    val symbol: String,
    val inputMint: String,
    val outAmountUsdc: Double,
    val slippageBps: Int,
    val memoText: String,
    val timestampIso: String,
)

data class WidgetAlertBanner(
    val alertId: String,
    val symbol: String,
    val tokenMint: String,
    val amountAtomic: String,
    val slippageBps: Int,
    val title: String,
    val isTestDrill: Boolean = false,
)

data class WidgetToken(
    val mint: String,
    val symbol: String,
    val imageUrl: String? = null,
    val priceUsd: Double,
    val change24hPct: Double,
    val liquidityUsd: Double,
    val riskScore: Int,
    val riskGrade: RiskGrade,
    val isSeekerNative: Boolean,
    val isGuarded: Boolean = false,
)

data class WidgetSummary(
    val shieldStatus: RiskGrade,
    val activeAlertCount: Int,
    val latestAlertTitle: String?,
    val tokens: List<WidgetToken>,
    val attribution: String,
    val updatedAt: String,
    val dataStatus: String = "LIVE",
    val deviceBound: Boolean = false,
    val latestAlert: WidgetAlertBanner? = null,
)

data class ExitRequest(
    val inputMint: String,
    val symbol: String,
    val amountAtomic: String = "100000000",
    val slippageBps: Int = 150,
    val alertId: String? = null,
    val alertTitle: String? = null,
    val decimals: Int = Formatters.inferKnownDecimals(inputMint),
    val referencePriceUsd: Double = 0.0,
    val walletBalanceUi: Double? = null,
)

object Formatters {
    private val missingSegmentRegex = Regex("/missing(?:[._/?#-]|$)")
    private val subscriptDigits = charArrayOf('₀', '₁', '₂', '₃', '₄', '₅', '₆', '₇', '₈', '₉')

    private fun toSubscriptNumber(value: Int): String =
        value.toString().map { ch ->
            val idx = ch - '0'
            if (idx in 0..9) subscriptDigits[idx] else ch
        }.joinToString("")

    fun sanitizeImageUrl(rawUrl: String?): String? {
        if (rawUrl.isNullOrBlank()) return null
        val trimmed = rawUrl.trim()
        if (!trimmed.startsWith("https://", ignoreCase = true) && !trimmed.startsWith("http://", ignoreCase = true)) {
            return null
        }
        val lower = trimmed.lowercase(Locale.US)
        if (
            lower.contains("missing.png") ||
            lower.contains("missing_large") ||
            lower.contains("missing_small") ||
            lower.contains("missing_thumb") ||
            missingSegmentRegex.containsMatchIn(lower)
        ) {
            return null
        }
        return trimmed
    }

    fun formatPrice(usd: Double): String {
        if (!usd.isFinite() || usd <= 0.0) return "$0.00"
        return when {
            usd >= 1000.0 -> String.format(Locale.US, "$%,.2f", usd)
            usd >= 1.0 -> String.format(Locale.US, "$%.4f", usd)
            usd >= 0.01 -> String.format(Locale.US, "$%.5f", usd)
            usd >= 0.001 -> String.format(Locale.US, "$%.6f", usd)
            else -> formatSubscriptMicroPrice(usd)
        }
    }

    private fun formatSubscriptMicroPrice(usd: Double): String {
        val rounded = BigDecimal.valueOf(usd).round(MathContext(3, RoundingMode.HALF_UP))
        if (rounded >= BigDecimal("0.001")) {
            return String.format(Locale.US, "$%.6f", rounded.toDouble())
        }
        val plain = rounded.toPlainString()
        val frac = plain.substringAfter('.', "")
        val firstNonZero = frac.indexOfFirst { it != '0' }
        if (firstNonZero < 0) return "$0.00"
        val rawSig = frac.substring(firstNonZero)
        var sig = rawSig.take(3).padEnd(2, '0')
        while (sig.length > 2 && sig.endsWith('0')) {
            sig = sig.dropLast(1)
        }
        return "$0.0${toSubscriptNumber(firstNonZero)}$sig"
    }

    fun formatCompactUsd(usd: Double): String {
        val a = abs(usd)
        val sign = if (usd < 0) "-" else ""
        return when {
            a >= 1_000_000_000.0 -> String.format(Locale.US, "%s$%.2fB", sign, a / 1_000_000_000.0)
            a >= 1_000_000.0 -> String.format(Locale.US, "%s$%.2fM", sign, a / 1_000_000.0)
            a >= 1_000.0 -> String.format(Locale.US, "%s$%.1fK", sign, a / 1_000.0)
            else -> String.format(Locale.US, "%s$%.0f", sign, a)
        }
    }

    fun formatPct(pct: Double): String {
        val sign = if (pct > 0) "+" else ""
        return String.format(Locale.US, "%s%.2f%%", sign, pct)
    }

    fun formatPoolAge(hours: Double): String = when {
        hours <= 0.0 -> "New"
        hours < 24.0 -> String.format(Locale.US, "%.1fh", hours)
        hours < 24.0 * 30.0 -> String.format(Locale.US, "%.0fd", hours / 24.0)
        else -> String.format(Locale.US, "%.0fmo", hours / (24.0 * 30.0))
    }

    fun formatDexName(raw: String): String {
        val cleaned = raw.trim()
        if (cleaned.isEmpty()) return "Solana DEX"
        return when (cleaned.lowercase(Locale.US)) {
            "orca" -> "Orca"
            "meteora" -> "Meteora"
            "pumpswap", "pump_swap", "pump-swap" -> "PumpSwap"
            "raydium" -> "Raydium"
            "raydium-clmm", "raydium_clmm" -> "Raydium CLMM"
            "whirlpool", "orca-whirlpool" -> "Whirlpool"
            "phoenix" -> "Phoenix"
            "lifinity" -> "Lifinity"
            "jupiter" -> "Jupiter"
            else -> cleaned.replace('_', ' ').replace('-', ' ')
                .split(' ')
                .filter { it.isNotBlank() }
                .joinToString(" ") { part ->
                    part.replaceFirstChar { ch -> if (ch.isLowerCase()) ch.titlecase(Locale.US) else ch.toString() }
                }
        }
    }

    fun formatShortTime(iso: String): String {
        val tIdx = iso.indexOf('T')
        if (tIdx < 0 || iso.length < tIdx + 9) return iso.take(16)
        return iso.substring(tIdx + 1, tIdx + 9) + " UTC"
    }

    fun inferKnownDecimals(mint: String): Int = when (mint.trim()) {
        PocketGuardConstants.SOL_MINT -> 9
        PocketGuardConstants.BONK_MINT -> 5
        PocketGuardConstants.SKR_MINT,
        PocketGuardConstants.JUP_MINT,
        PocketGuardConstants.USDC_MINT,
        PocketGuardConstants.USDT_MINT -> 6
        else -> 6
    }

    fun atomicToUi(amountAtomic: String, decimals: Int): Double {
        val clean = amountAtomic.trim()
        if (clean.isEmpty()) return 0.0
        val dec = decimals.coerceIn(0, 18)
        return runCatching {
            BigDecimal(clean).movePointLeft(dec).toDouble().takeIf { it.isFinite() && it >= 0.0 } ?: 0.0
        }.getOrDefault(0.0)
    }

    fun uiToAtomic(amountUi: Double, decimals: Int): String {
        if (!amountUi.isFinite() || amountUi <= 0.0) return "0"
        val dec = decimals.coerceIn(0, 18)
        return runCatching {
            val scaled = BigDecimal.valueOf(amountUi)
                .movePointRight(dec)
                .setScale(0, RoundingMode.DOWN)
                .toBigInteger()
            if (scaled.signum() <= 0) "1" else scaled.toString()
        }.getOrDefault("0")
    }

    fun formatTokenAmount(amountUi: Double): String {
        if (!amountUi.isFinite() || amountUi <= 0.0) return "0"
        val raw = when {
            amountUi >= 10_000.0 -> String.format(Locale.US, "%,.0f", amountUi)
            amountUi >= 100.0 -> String.format(Locale.US, "%,.2f", amountUi)
            amountUi >= 1.0 -> String.format(Locale.US, "%.4f", amountUi)
            else -> String.format(Locale.US, "%.6f", amountUi)
        }
        return if (raw.contains('.')) raw.trimEnd('0').trimEnd('.') else raw
    }

    fun formatPlainInputAmount(amountUi: Double, decimals: Int = 6): String {
        if (!amountUi.isFinite() || amountUi <= 0.0) return ""
        val scale = when {
            amountUi >= 1000.0 -> minOf(decimals, 2)
            amountUi >= 1.0 -> minOf(decimals, 4)
            else -> minOf(decimals, 6)
        }
        return BigDecimal.valueOf(amountUi)
            .setScale(scale.coerceAtLeast(0), RoundingMode.HALF_UP)
            .stripTrailingZeros()
            .toPlainString()
    }

    private val base58MintRegex = Regex("[1-9A-HJ-NP-Za-km-z]{32,44}")

    /**
     * Extracts a Solana Base58 mint/address from raw text, QR payloads (solana:...),
     * or shared links from X / Telegram / DexScreener / Birdeye / Solscan / Jupiter.
     */
    fun extractSolanaMint(rawInput: String?): String? {
        if (rawInput.isNullOrBlank()) return null
        val cleaned = rawInput.trim()
        // Direct exact match first
        if (cleaned.matches(base58MintRegex)) return cleaned
        // Try query parameters or path segments with base58 length 32..44
        val candidates = base58MintRegex.findAll(cleaned).map { it.value }.toList()
        if (candidates.isEmpty()) return null
        // Prefer 43-44 char standard Solana pubkeys over shorter incidental tokens
        return candidates.firstOrNull { it.length in 43..44 } ?: candidates.firstOrNull { it.length >= 32 }
    }
}
