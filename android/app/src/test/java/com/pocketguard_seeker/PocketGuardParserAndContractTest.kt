package com.pocketguard_seeker

import com.pocketguard_seeker.data.PocketGuardJsonParser
import com.pocketguard_seeker.data.RiskGrade
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PocketGuardParserAndContractTest {
    @Test
    fun noRouteUsesMemoPreviewAndPreservesJsonNull() {
        val tx = PocketGuardJsonParser.parseEmergencyTx(JSONObject("""
            {
              "txMode": "SOLANA_MEMO_PREVIEW_ONLY",
              "canBroadcastSwap": false,
              "recommendedSignAction": "SIGN_MEMO_PREVIEW_ONLY",
              "fallbackReason": "No Jupiter route",
              "swapTransactionBase64": null,
              "memoFallbackTransactionBase64": "AQID",
              "simulationWarning": null
            }
        """.trimIndent()))

        assertEquals("SOLANA_MEMO_PREVIEW_ONLY", tx.txMode)
        assertEquals("SIGN_MEMO_PREVIEW_ONLY", tx.recommendedSignAction)
        assertEquals("No Jupiter route", tx.fallbackReason)
        assertNull(tx.swapTransactionBase64)
        assertNull(tx.simulationWarning)
        assertEquals("AQID", tx.memoFallbackTransactionBase64)
        assertFalse(tx.canBroadcastSwap)
        assertFalse(tx.canSignAndSendSwap)
        assertTrue(tx.isMemoPreviewOnly)
    }

    @Test
    fun missingSignActionDefaultsConservatively() {
        val root = JSONObject("""{"swapTransactionBase64":"AQID","memoFallbackTransactionBase64":null}""")

        val dryRun = PocketGuardJsonParser.parseEmergencyTx(root)
        assertEquals("SIGN_SWAP_DRY_RUN", dryRun.recommendedSignAction)
        assertFalse(dryRun.canBroadcastSwap)
        assertFalse(dryRun.canSignAndSendSwap)
        assertFalse(dryRun.isMemoPreviewOnly)
        assertNull(dryRun.memoFallbackTransactionBase64)

        root.put("canBroadcastSwap", true)
        val broadcast = PocketGuardJsonParser.parseEmergencyTx(root)
        assertEquals("SIGN_AND_SEND_SWAP", broadcast.recommendedSignAction)
        assertTrue(broadcast.canSignAndSendSwap)

        root.put("swapTransactionBase64", "null")
        val missingSwap = PocketGuardJsonParser.parseEmergencyTx(root)
        assertEquals("SIGN_MEMO_PREVIEW_ONLY", missingSwap.recommendedSignAction)
        assertNull(missingSwap.swapTransactionBase64)
        assertFalse(missingSwap.canSignAndSendSwap)
    }

    @Test
    fun explicitPreviewModeCannotBroadcastEvenWithSwapBytes() {
        val root = JSONObject("""
            {
              "canBroadcastSwap": true,
              "recommendedSignAction": "SIGN_SWAP_DRY_RUN",
              "swapTransactionBase64": "AQID"
            }
        """.trimIndent())

        val dryRun = PocketGuardJsonParser.parseEmergencyTx(root)
        assertFalse(dryRun.canSignAndSendSwap)
        assertFalse(dryRun.isMemoPreviewOnly)

        root.put("recommendedSignAction", "SIGN_MEMO_PREVIEW_ONLY")
        val memoPreview = PocketGuardJsonParser.parseEmergencyTx(root)
        assertFalse(memoPreview.canSignAndSendSwap)
        assertTrue(memoPreview.isMemoPreviewOnly)
    }

    @Test
    fun degradedProfileKeepsUnknownBalancesAndOwnershipNullable() {
        val profile = PocketGuardJsonParser.parseSeekerProfile(JSONObject("""
            {
              "profile": {
                "rpcStatus": "DEGRADED",
                "tier": "UNVERIFIED",
                "solBalance": null,
                "usdcBalance": null,
                "skrBalance": null,
                "skrPriceUsd": null,
                "skrValueUsd": null,
                "isSeekerGenesisHolder": null,
                "sgtMint": null
              }
            }
        """.trimIndent())).profile

        assertEquals("DEGRADED", profile.rpcStatus)
        assertEquals("UNVERIFIED", profile.tier)
        assertNull(profile.solBalance)
        assertNull(profile.usdcBalance)
        assertNull(profile.skrBalance)
        assertNull(profile.skrPriceUsd)
        assertNull(profile.skrValueUsd)
        assertNull(profile.isSeekerGenesisHolder)
        assertNull(profile.sgtMint)
        assertTrue(profile.isRpcVerificationUnavailable)
    }

    @Test
    fun profilePreservesExplicitZeroAndFalse() {
        val profile = PocketGuardJsonParser.parseSeekerProfile(JSONObject("""
            {
              "profile": {
                "rpcStatus": "LIVE",
                "solBalance": 0,
                "isSeekerGenesisHolder": false,
                "ownershipVerified": true,
                "entitlementStatus": "VERIFIED"
              }
            }
        """.trimIndent())).profile

        assertEquals(0.0, profile.solBalance!!, 0.0)
        assertEquals(false, profile.isSeekerGenesisHolder)
        assertTrue(profile.ownershipVerified)
        assertEquals("VERIFIED", profile.entitlementStatus)
        assertFalse(profile.isRpcVerificationUnavailable)
    }

    @Test
    fun riskGradesPreserveKnownStatusesAndDefaultToUnknown() {
        for (grade in RiskGrade.entries) {
            assertEquals(grade, RiskGrade.parse(grade.name))
        }
        assertEquals(RiskGrade.UNKNOWN, RiskGrade.parse(null))
        assertEquals(RiskGrade.UNKNOWN, RiskGrade.parse("FUTURE_STATUS"))
    }

    @Test
    fun widgetPreservesDegradedAndUnknownStatus() {
        val root = JSONObject("""
            {
              "shieldStatus": "DEGRADED",
              "dataStatus": "DEGRADED",
              "deviceBound": true,
              "latestAlertTitle": null,
              "tokens": [{"riskGrade":"DEGRADED"}, {"riskGrade":"UNKNOWN"}]
            }
        """.trimIndent())

        val degraded = PocketGuardJsonParser.parseWidgetSummary(root)
        assertEquals(RiskGrade.DEGRADED, degraded.shieldStatus)
        assertEquals("DEGRADED", degraded.dataStatus)
        assertTrue(degraded.deviceBound)
        assertNull(degraded.latestAlertTitle)
        assertEquals(listOf(RiskGrade.DEGRADED, RiskGrade.UNKNOWN), degraded.tokens.map { it.riskGrade })

        root.put("shieldStatus", "UNKNOWN")
        root.put("dataStatus", "UNAVAILABLE")
        root.put("deviceBound", false)
        val unavailable = PocketGuardJsonParser.parseWidgetSummary(root)
        assertEquals(RiskGrade.UNKNOWN, unavailable.shieldStatus)
        assertEquals("UNAVAILABLE", unavailable.dataStatus)
        assertFalse(unavailable.deviceBound)
    }

    @Test
    fun missingWidgetShieldStatusIsNotSafe() {
        val summary = PocketGuardJsonParser.parseWidgetSummary(JSONObject())

        assertEquals(RiskGrade.UNKNOWN, summary.shieldStatus)
        assertEquals("LIVE", summary.dataStatus)
        assertFalse(summary.deviceBound)
    }

    @Test
    fun degradedAuditPreservesUnavailableHoldersFlowAndAuthorities() {
        val root = JSONObject("""
            {
              "audit": {
                "mint": "SKRbvo6Gf7GondiT3BbTfuRDPqLWei4j2Qy2NPGZhW3",
                "symbol": "SKR",
                "riskGrade": "DEGRADED",
                "authorities": null,
                "holders": {
                  "available": false,
                  "top1Pct": null,
                  "top10Pct": null,
                  "sampleSize": 0,
                  "topHolders": []
                },
                "flow": {
                  "available": false,
                  "recentBuys": 0,
                  "recentSells": 0,
                  "sellVolumeRatio": null,
                  "largestSellUsd": 0,
                  "whaleSells": []
                }
              }
            }
        """.trimIndent())

        val audit = PocketGuardJsonParser.parseAuditResponse(root).audit
        assertEquals(RiskGrade.DEGRADED, audit.riskGrade)
        assertFalse(audit.authorities.available)
        assertFalse(audit.holders.available)
        assertNull(audit.holders.top1Pct)
        assertNull(audit.holders.top10Pct)
        assertFalse(audit.flow.available)
        assertNull(audit.flow.sellVolumeRatio)
    }

    @Test
    fun parsesRealThresholdAlertWithPoolAddressFloorAndNullableQuote() {
        val breached = PocketGuardJsonParser.parseAlert(
            JSONObject("""
                {
                  "alertId": "alrt_live_001",
                  "deviceId": "pgd_1234567890abcdef",
                  "createdAt": "2026-12-06T01:02:03.000Z",
                  "isTestDrill": false,
                  "severity": "CRITICAL",
                  "type": "LIQUIDITY_THRESHOLD_BREACH",
                  "tokenMint": "SKRbvo6Gf7GondiT3BbTfuRDPqLWei4j2Qy2NPGZhW3",
                  "poolAddress": "PoolAddr11111111111111111111111111111111111",
                  "symbol": "SKR",
                  "title": "SKR Depth Below $500,000",
                  "body": "Pool Pool...1111 · Live depth $420,000 fell below $500,000 floor.",
                  "metrics": {
                    "livePriceUsd": 0.0077,
                    "liveLiquidityUsd": 420000,
                    "change5mPct": -2.4,
                    "thresholdLiquidityUsd": 500000,
                    "quoteOutUsdc": 0.7712,
                    "priceImpactPct": 0.42
                  }
                }
            """.trimIndent()),
            deliverySource = "SSE",
        )

        assertFalse(breached.isTestDrill)
        assertEquals("SSE", breached.deliverySource)
        assertEquals("PoolAddr11111111111111111111111111111111111", breached.poolAddress)
        assertNull(breached.metrics.simulatedDropPct)
        assertEquals(-2.4, breached.metrics.change5mPct!!, 0.001)
        assertEquals(500000.0, breached.metrics.thresholdLiquidityUsd!!, 0.001)
        assertEquals(0.7712, breached.metrics.quoteOutUsdc!!, 0.0001)

        // Null Jupiter quote stays null rather than rendering $0.00 USDC
        val noQuote = PocketGuardJsonParser.parseAlert(
            JSONObject("""
                {
                  "alertId": "alrt_live_002",
                  "isTestDrill": false,
                  "type": "WHALE_SELL_BREACH",
                  "metrics": {
                    "liveLiquidityUsd": 210000,
                    "whaleSellUsd": 18500,
                    "quoteOutUsdc": null
                  }
                }
            """.trimIndent())
        )
        assertNull(noQuote.metrics.quoteOutUsdc)
        assertEquals(18500.0, noQuote.metrics.whaleSellUsd!!, 0.001)
    }

    @Test
    fun parsesWalletChallengeResponse() {
        val ch = PocketGuardJsonParser.parseWalletChallenge(
            JSONObject("""
                {
                  "challengeId": "chl_0123456789abcdef",
                  "message": "PocketGuard Seeker Wallet Verification\nNonce: xyz",
                  "expiresAt": "2026-12-06T02:00:00.000Z"
                }
            """.trimIndent())
        )
        assertEquals("chl_0123456789abcdef", ch.challengeId)
        assertTrue(ch.message.contains("Nonce: xyz"))
    }

    @Test
    fun parsesAndSanitizesImageUrlsAcrossPoolWidgetAndAlertPayloads() {
        val poolValid = PocketGuardJsonParser.parsePoolItem(
            JSONObject("""
                {
                  "poolAddress": "Pool1",
                  "tokenMint": "SKRbvo6Gf7GondiT3BbTfuRDPqLWei4j2Qy2NPGZhW3",
                  "symbol": "SKR",
                  "imageUrl": "https://coin-images.coingecko.com/coins/images/999/large/skr.png",
                  "priceUsd": 0.0078
                }
            """.trimIndent())
        )
        assertEquals("https://coin-images.coingecko.com/coins/images/999/large/skr.png", poolValid.imageUrl)

        val poolMissing = PocketGuardJsonParser.parsePoolItem(
            JSONObject("""
                {
                  "poolAddress": "Pool2",
                  "tokenMint": "Mint2",
                  "symbol": "LONGTAIL",
                  "imageUrl": "https://assets.coingecko.com/coins/images/missing.png"
                }
            """.trimIndent())
        )
        assertNull(poolMissing.imageUrl)

        val widget = PocketGuardJsonParser.parseWidgetSummary(
            JSONObject("""
                {
                  "shieldStatus": "SAFE",
                  "tokens": [
                    {
                      "mint": "So11111111111111111111111111111111111111112",
                      "symbol": "SOL",
                      "imageUrl": "https://coin-images.coingecko.com/coins/images/4128/large/solana.png",
                      "priceUsd": 140.5
                    },
                    {
                      "mint": "MissingMint",
                      "symbol": "MISS",
                      "imageUrl": "https://assets.coingecko.com/coins/images/missing_large.png"
                    }
                  ]
                }
            """.trimIndent())
        )
        assertEquals("https://coin-images.coingecko.com/coins/images/4128/large/solana.png", widget.tokens[0].imageUrl)
        assertNull(widget.tokens[1].imageUrl)

        val alert = PocketGuardJsonParser.parseAlert(
            JSONObject("""
                {
                  "alertId": "alrt_img_01",
                  "symbol": "SKR",
                  "imageUrl": "https://coin-images.coingecko.com/coins/images/999/large/skr.png",
                  "metrics": {}
                }
            """.trimIndent())
        )
        assertEquals("https://coin-images.coingecko.com/coins/images/999/large/skr.png", alert.imageUrl)
    }

    @Test
    fun parsesEnrichedHoldingsWithBothAmountUiAndUiAmountFallback() {
        val profile = PocketGuardJsonParser.parseSeekerProfile(
            JSONObject("""
                {
                  "profile": {
                    "pubkey": "DemoPubkey1111111111111111111111111111111111",
                    "rpcStatus": "LIVE",
                    "solBalance": 2.5,
                    "solValueUsd": 350.0,
                    "portfolioTotalUsd": 420.5,
                    "sgtExplorerUrl": "https://solscan.io/token/SgtMint111",
                    "holdings": [
                      {
                        "mint": "SKRbvo6Gf7GondiT3BbTfuRDPqLWei4j2Qy2NPGZhW3",
                        "symbol": "SKR",
                        "name": "Seeker",
                        "imageUrl": "https://coin-images.coingecko.com/coins/images/999/large/skr.png",
                        "amountUi": 5000.0,
                        "uiAmount": 5000.0,
                        "amountAtomic": "5000000000",
                        "decimals": 6,
                        "priceUsd": 0.008,
                        "valueUsd": 40.0,
                        "liquidityUsd": 450000.0,
                        "riskScore": 84,
                        "riskGrade": "SAFE",
                        "program": "SPL",
                        "isSeekerNative": true
                      },
                      {
                        "mint": "JUPyiwrYJFskUPiHa7hkeR8VUtAeFoSYbKedZNsDvCN",
                        "symbol": "JUP",
                        "uiAmount": 30.5,
                        "amountAtomic": "30500000",
                        "decimals": 6,
                        "valueUsd": 30.5
                      }
                    ]
                  }
                }
            """.trimIndent())
        ).profile

        assertEquals(420.5, profile.portfolioTotalUsd!!, 0.001)
        assertEquals("https://solscan.io/token/SgtMint111", profile.sgtExplorerUrl)
        assertEquals(2, profile.holdings.size)
        assertEquals(5000.0, profile.holdings[0].amountUi, 0.001)
        assertEquals(84, profile.holdings[0].riskScore)
        assertTrue(profile.holdings[0].isSeekerNative)
        // Legacy uiAmount-only payload still parses accurately into amountUi
        assertEquals(30.5, profile.holdings[1].amountUi, 0.001)
    }

    @Test
    fun parsesRecentTradesResolvedFromPoolDynamicWidgetAndCoingeckoSpread() {
        val audit = PocketGuardJsonParser.parseAuditResponse(
            JSONObject("""
                {
                  "audit": {
                    "mint": "SKRbvo6Gf7GondiT3BbTfuRDPqLWei4j2Qy2NPGZhW3",
                    "symbol": "SKR",
                    "resolvedFromPool": "PoolAddr11111111111111111111111111111111111",
                    "riskScore": 86,
                    "riskGrade": "SAFE",
                    "flow": {
                      "available": true,
                      "recentBuys": 12,
                      "recentSells": 8,
                      "recentBuyVolUsd": 14500,
                      "recentSellVolUsd": 9200,
                      "sellVolumeRatio": 0.388,
                      "largestSellUsd": 3200,
                      "whaleSells": [],
                      "recentTrades": [
                        {
                          "side": "BUY",
                          "txHash": "5abc",
                          "fromAddress": "WalletA",
                          "volumeUsd": 4100.5,
                          "priceUsd": 0.0079,
                          "timestamp": "2026-12-06T12:00:00Z"
                        }
                      ]
                    }
                  }
                }
            """.trimIndent())
        ).audit

        assertEquals("PoolAddr11111111111111111111111111111111111", audit.resolvedFromPool)
        assertEquals(1, audit.flow.recentTrades.size)
        assertEquals("BUY", audit.flow.recentTrades[0].side)
        assertEquals(4100.5, audit.flow.recentTrades[0].volumeUsd, 0.01)

        val widget = PocketGuardJsonParser.parseWidgetSummary(
            JSONObject("""
                {
                  "shieldStatus": "ALERT_ACTIVE",
                  "activeAlertCount": 1,
                  "latestAlert": {
                    "alertId": "alrt_99",
                    "symbol": "SKR",
                    "tokenMint": "SKRbvo6Gf7GondiT3BbTfuRDPqLWei4j2Qy2NPGZhW3",
                    "amountAtomic": "250000000",
                    "slippageBps": 150,
                    "title": "SKR Drain Drill (-18.4%)",
                    "isTestDrill": true
                  },
                  "tokens": [
                    {
                      "mint": "SKRbvo6Gf7GondiT3BbTfuRDPqLWei4j2Qy2NPGZhW3",
                      "symbol": "SKR",
                      "priceUsd": 0.0078,
                      "riskScore": 84,
                      "riskGrade": "SAFE",
                      "isSeekerNative": true,
                      "isGuarded": true
                    }
                  ]
                }
            """.trimIndent())
        )
        assertTrue(widget.tokens[0].isGuarded)
        assertEquals("alrt_99", widget.latestAlert?.alertId)
        assertEquals("250000000", widget.latestAlert?.amountAtomic)

        val quote = PocketGuardJsonParser.parseQuote(
            JSONObject("""
                {
                  "inputMint": "SKRbvo6Gf7GondiT3BbTfuRDPqLWei4j2Qy2NPGZhW3",
                  "inAmountAtomic": "100000000",
                  "outAmountUsdc": 0.775,
                  "inputDecimals": 6,
                  "inAmountUi": 100.0,
                  "effectiveExitPriceUsd": 0.00775,
                  "coingeckoPriceUsd": 0.0078,
                  "coingeckoSpreadPct": -0.64
                }
            """.trimIndent())
        )
        assertEquals(6, quote.inputDecimals)
        assertEquals(100.0, quote.inAmountUi!!, 0.001)
        assertEquals(0.0078, quote.coingeckoReferencePriceUsd, 0.00001)
        assertEquals(-0.64, quote.coingeckoSpreadPct!!, 0.001)
    }
}
