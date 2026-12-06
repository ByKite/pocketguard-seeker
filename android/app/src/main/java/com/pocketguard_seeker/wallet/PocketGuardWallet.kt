package com.pocketguard_seeker.wallet

import android.app.Application
import androidx.activity.ComponentActivity
import com.pocketguard_seeker.data.EmergencyTxResponse
import com.pocketguard_seeker.data.PocketGuardConstants
import com.pocketguard_seeker.data.VerifiedExitReceipt
import com.solanamobile.seekerconnect.DappIdentity
import com.solanamobile.seekerconnect.SeekerConnect
import com.solanamobile.seekerconnect.SeekerConnectConfig
import com.solanamobile.seekerconnect.SeekerConnectException
import com.solanamobile.seekerconnect.SeekerSignAndSendOptions
import com.solanamobile.seekerconnect.StoredAuthorization
import com.solanamobile.seekerconnect.android.MwaSeekerLink
import com.solanamobile.seekerconnect.android.SharedPreferencesAuthorizationCache
import com.solanamobile.seekerconnect.compose.SeekerConnectDialogState
import kotlinx.coroutines.flow.StateFlow
import java.time.Instant

class PocketGuardWallet(application: Application) {
    val dialogs = SeekerConnectDialogState()

    private val seekerConnect = SeekerConnect(
        SeekerConnectConfig(
            identity = DappIdentity(
                name = "PocketGuard",
                uri = PocketGuardConstants.DAPP_URI,
                icon = "favicon.ico",
            ),
            chain = PocketGuardConstants.SOLANA_MAINNET_CHAIN,
        ),
        MwaSeekerLink(application),
        SharedPreferencesAuthorizationCache(application),
        dialogs,
    )

    val authorization: StateFlow<StoredAuthorization?> = seekerConnect.authorization

    suspend fun restore(): StoredAuthorization? = seekerConnect.restore()

    suspend fun connect(host: ComponentActivity): StoredAuthorization = seekerConnect.connect(host)

    suspend fun disconnect() = seekerConnect.disconnect()

    /**
     * Signs an off-chain ownership verification challenge via MWA signMessages
     * and returns the Base64-encoded 64-byte Ed25519 signature for server verification.
     */
    suspend fun signOwnershipMessage(
        host: ComponentActivity,
        pubkey: String,
        message: String,
    ): String {
        val messageBytes = message.toByteArray(Charsets.UTF_8)
        val signedPayload = seekerConnect.signMessages(
            host,
            listOf(pubkey),
            listOf(messageBytes),
        ).single()
        return SolanaTxUtils.extractDetachedMessageSignatureBase64(signedPayload, messageBytes)
    }

    /**
     * Broadcasts the real Jupiter Versioned Swap to Solana Mainnet via MWA signAndSendTransactions.
     */
    suspend fun signAndSendSwap(
        host: ComponentActivity,
        tx: EmergencyTxResponse,
        signerPubkey: String,
        symbol: String,
    ): VerifiedExitReceipt {
        check(tx.canSignAndSendSwap) { "No broadcastable swap transaction is available." }
        val rawSwap = SolanaTxUtils.decodeBase64(checkNotNull(tx.swapTransactionBase64))
        val sigBytes = seekerConnect.signAndSendTransactions(
            host,
            listOf(rawSwap),
            SeekerSignAndSendOptions(skipPreflight = false, maxRetries = 3),
        ).single()
        val sigBase58 = SolanaTxUtils.encodeSignatureBase58(sigBytes)
        return VerifiedExitReceipt(
            signatureBase58 = sigBase58,
            executionMode = "JUPITER_MAINNET_BROADCAST",
            broadcastToMainnet = true,
            signerPubkey = signerPubkey,
            symbol = symbol,
            inputMint = tx.quoteSummary.inputMint,
            outAmountUsdc = tx.quoteSummary.outAmountUsdc,
            slippageBps = tx.quoteSummary.slippageBps,
            memoText = tx.memoText,
            timestampIso = Instant.now().toString(),
        )
    }

    /**
     * Signs the swap or memo via MWA without broadcasting. A failed swap preview can
     * fall back to the memo, but a user decline or cancellation ends the request.
     */
    suspend fun safeSignExit(
        host: ComponentActivity,
        tx: EmergencyTxResponse,
        signerPubkey: String,
        symbol: String,
    ): VerifiedExitReceipt {
        suspend fun signPreview(transactionBase64: String, executionMode: String): VerifiedExitReceipt {
            val raw = SolanaTxUtils.decodeBase64(transactionBase64)
            val signed = seekerConnect.signTransactions(host, listOf(raw)).single()
            return VerifiedExitReceipt(
                signatureBase58 = SolanaTxUtils.extractPrimarySignatureBase58(signed),
                executionMode = executionMode,
                broadcastToMainnet = false,
                signerPubkey = signerPubkey,
                symbol = symbol,
                inputMint = tx.quoteSummary.inputMint,
                outAmountUsdc = tx.quoteSummary.outAmountUsdc,
                slippageBps = tx.quoteSummary.slippageBps,
                memoText = tx.memoText,
                timestampIso = Instant.now().toString(),
            )
        }

        val memo = tx.memoFallbackTransactionBase64?.takeIf { it.isNotBlank() }
        val memoOnly = tx.isMemoPreviewOnly
        if (!memoOnly) {
            try {
                return signPreview(checkNotNull(tx.swapTransactionBase64), "JUPITER_V0_SAFE_SIGN")
            } catch (e: SeekerConnectException) {
                if (memo == null ||
                    e.code == SeekerConnectException.Code.REQUEST_DECLINED ||
                    e.code == SeekerConnectException.Code.CANCELLED ||
                    e.code == SeekerConnectException.Code.AUTHORIZATION_DECLINED ||
                    e.code == SeekerConnectException.Code.NO_WALLET_FOUND
                ) {
                    throw e
                }
            } catch (e: IllegalArgumentException) {
                if (memo == null) throw e
            }
        }

        return signPreview(
            checkNotNull(memo) { "No memo preview transaction is available." },
            if (memoOnly) "SOLANA_MEMO_PREVIEW_ONLY" else "SOLANA_MEMO_FALLBACK_SIGNED",
        )
    }
}
