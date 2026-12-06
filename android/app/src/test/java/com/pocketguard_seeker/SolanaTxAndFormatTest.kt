package com.pocketguard_seeker

import com.funkatronics.encoders.Base58
import com.pocketguard_seeker.data.Formatters
import com.pocketguard_seeker.data.PocketGuardConstants
import com.pocketguard_seeker.wallet.SolanaTxUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SolanaTxAndFormatTest {
    @Test
    fun extractsMintFromRawQrAndShareUrls() {
        val skr = PocketGuardConstants.SKR_MINT
        assertEquals(skr, Formatters.extractSolanaMint(skr))
        assertEquals(skr, Formatters.extractSolanaMint("solana:$skr?amount=10"))
        assertEquals(skr, Formatters.extractSolanaMint("Check this out https://dexscreener.com/solana/$skr on X"))
        assertNull(Formatters.extractSolanaMint("hello world"))
    }

    @Test
    fun formatsMicroAndMacroPricesProperly() {
        assertEquals("$0.0₅177", Formatters.formatPrice(0.0000017733))
        assertEquals("$0.0₇10", Formatters.formatPrice(0.00000001))
        assertEquals("$0.0₃45", Formatters.formatPrice(0.00045))
        assertEquals("$0.0₃10", Formatters.formatPrice(0.0001))
        assertEquals("$0.0₃999", Formatters.formatPrice(0.000999))
        assertEquals("$0.001000", Formatters.formatPrice(0.0009999))
        assertEquals("$0.001000", Formatters.formatPrice(0.001))
        assertEquals("$0.0₁₀123", Formatters.formatPrice(0.00000000001234))
        assertEquals("$0.00", Formatters.formatPrice(0.0))
        assertEquals("$0.00", Formatters.formatPrice(-0.5))
        assertEquals("$0.00", Formatters.formatPrice(Double.NaN))
        assertEquals("$0.00", Formatters.formatPrice(Double.POSITIVE_INFINITY))
        assertEquals("$0.007773", Formatters.formatPrice(0.007772595))
        assertEquals("$57.8613", Formatters.formatPrice(57.86126))
        assertEquals("$44,939.26", Formatters.formatPrice(44939.2604))
        assertEquals("$450.0K", Formatters.formatCompactUsd(450019.24))
        assertEquals("$13.89M", Formatters.formatCompactUsd(13888185.11))
    }

    @Test
    fun sanitizesTokenAvatarUrlsAndDropsPlaceholders() {
        assertEquals(
            "https://coin-images.coingecko.com/coins/images/4128/large/solana.png",
            Formatters.sanitizeImageUrl("  https://coin-images.coingecko.com/coins/images/4128/large/solana.png  "),
        )
        assertNull(Formatters.sanitizeImageUrl(null))
        assertNull(Formatters.sanitizeImageUrl(""))
        assertNull(Formatters.sanitizeImageUrl("   "))
        assertNull(Formatters.sanitizeImageUrl("https://assets.coingecko.com/coins/images/missing.png"))
        assertNull(Formatters.sanitizeImageUrl("https://assets.coingecko.com/coins/images/missing_large.png"))
        assertNull(Formatters.sanitizeImageUrl("https://assets.coingecko.com/coins/images/missing_small.png"))
        assertNull(Formatters.sanitizeImageUrl("https://assets.coingecko.com/coins/images/missing_thumb.png"))
        assertNull(Formatters.sanitizeImageUrl("https://www.geckoterminal.com/assets/missing?v=1"))
        assertNull(Formatters.sanitizeImageUrl("data:image/png;base64,AAA"))
        assertNull(Formatters.sanitizeImageUrl("javascript:alert(1)"))
    }

    @Test
    fun extractsPrimarySignatureFromSignedSolanaTransaction() {
        val fakeSig = ByteArray(64) { i -> (i + 7).toByte() }
        val signedTx = byteArrayOf(1) + fakeSig + byteArrayOf(0x80.toByte(), 1, 0, 1)
        assertEquals(Base58.encodeToString(fakeSig), SolanaTxUtils.extractPrimarySignatureBase58(signedTx))
    }

    @Test
    fun extractsDetachedEd25519SignatureFromMwaSignMessagesPayloads() {
        val message = "PocketGuard Seeker Wallet Verification\nNonce: abc123".toByteArray(Charsets.UTF_8)
        val sig = ByteArray(64) { i -> (i * 3 + 11).toByte() }
        val expectedB64 = SolanaTxUtils.encodeBase64(sig)

        // Standard MWA signMessages format: message || signature64
        val combinedPayload = message + sig
        assertEquals(expectedB64, SolanaTxUtils.extractDetachedMessageSignatureBase64(combinedPayload, message))

        // Direct detached 64-byte signature format
        assertEquals(expectedB64, SolanaTxUtils.extractDetachedMessageSignatureBase64(sig, message))

        // Rejects truncated or mismatched payloads
        var threw = false
        try {
            SolanaTxUtils.extractDetachedMessageSignatureBase64(ByteArray(32), message)
        } catch (_: IllegalArgumentException) {
            threw = true
        }
        assertEquals(true, threw)
    }

    @Test
    fun formatsDexSlugsCleanly() {
        assertEquals("Orca", Formatters.formatDexName("orca"))
        assertEquals("Meteora", Formatters.formatDexName("meteora"))
        assertEquals("PumpSwap", Formatters.formatDexName("pumpswap"))
        assertEquals("Raydium CLMM", Formatters.formatDexName("raydium_clmm"))
        assertEquals("Solana DEX", Formatters.formatDexName(""))
    }

    @Test
    fun convertsHumanReadableTokenAmountsAndAtomicUnitsAccurately() {
        assertEquals(9, Formatters.inferKnownDecimals(PocketGuardConstants.SOL_MINT))
        assertEquals(6, Formatters.inferKnownDecimals(PocketGuardConstants.SKR_MINT))
        assertEquals(5, Formatters.inferKnownDecimals(PocketGuardConstants.BONK_MINT))

        assertEquals(100.0, Formatters.atomicToUi("100000000", 6), 0.0001)
        assertEquals(0.5, Formatters.atomicToUi("500000000", 9), 0.000001)
        assertEquals("100000000", Formatters.uiToAtomic(100.0, 6))
        assertEquals("500000000", Formatters.uiToAtomic(0.5, 9))
        assertEquals("125000000", Formatters.uiToAtomic(1250.0, 5))

        assertEquals("12,500", Formatters.formatTokenAmount(12500.0))
        assertEquals("150.25", Formatters.formatTokenAmount(150.25))
        assertEquals("1.5", Formatters.formatTokenAmount(1.5))
        assertEquals("0.0025", Formatters.formatTokenAmount(0.0025))
        assertEquals("100", Formatters.formatPlainInputAmount(100.0, 6))
    }
}
