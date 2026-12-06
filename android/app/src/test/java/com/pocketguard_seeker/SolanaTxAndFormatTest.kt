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
        assertEquals("$0.00000177", Formatters.formatPrice(0.0000017733))
        assertEquals("$0.007773", Formatters.formatPrice(0.007772595))
        assertEquals("$57.8613", Formatters.formatPrice(57.86126))
        assertEquals("$44,939.26", Formatters.formatPrice(44939.2604))
        assertEquals("$450.0K", Formatters.formatCompactUsd(450019.24))
        assertEquals("$13.89M", Formatters.formatCompactUsd(13888185.11))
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
}
