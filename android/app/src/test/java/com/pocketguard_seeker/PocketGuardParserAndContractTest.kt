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
}
