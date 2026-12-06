package com.pocketguard_seeker.wallet

import com.funkatronics.encoders.Base58
import java.util.Base64

object SolanaTxUtils {
    fun decodeBase64(b64: String): ByteArray = Base64.getDecoder().decode(b64.trim())

    fun encodeBase64(bytes: ByteArray): String = Base64.getEncoder().encodeToString(bytes)

    /**
     * Extracts the detached 64-byte Ed25519 signature from an MWA signMessages payload.
     * Supports both standard MWA `message || signature64` payloads and wallets returning
     * raw detached 64-byte signatures directly.
     */
    fun extractDetachedMessageSignatureBase64(signedPayload: ByteArray, messageBytes: ByteArray): String {
        val signature64 = when {
            signedPayload.size == 64 -> signedPayload
            messageBytes.isNotEmpty() &&
                signedPayload.size >= messageBytes.size + 64 &&
                signedPayload.copyOfRange(0, messageBytes.size).contentEquals(messageBytes) -> {
                signedPayload.copyOfRange(signedPayload.size - 64, signedPayload.size)
            }
            else -> throw IllegalArgumentException(
                "Invalid MWA signed message payload (${signedPayload.size} bytes for ${messageBytes.size}-byte challenge)"
            )
        }
        return encodeBase64(signature64)
    }

    /**
     * Extracts the first 64-byte Ed25519 signature from a serialized signed Solana transaction
     * (both Legacy and v0 Versioned transactions begin with compact-u16 numSignatures followed by 64-byte signatures).
     */
    fun extractPrimarySignatureBase58(signedTxBytes: ByteArray): String {
        val (sigCount, offset) = readCompactU16(signedTxBytes)
        require(sigCount >= 1) { "Signed transaction contains zero signatures" }
        require(signedTxBytes.size >= offset + 64) { "Signed transaction truncated before primary signature" }
        val sig = signedTxBytes.copyOfRange(offset, offset + 64)
        return Base58.encodeToString(sig)
    }

    fun encodeSignatureBase58(signatureBytes: ByteArray): String = Base58.encodeToString(signatureBytes)

    private fun readCompactU16(bytes: ByteArray): Pair<Int, Int> {
        var value = 0
        var shift = 0
        var index = 0
        while (index < bytes.size && index < 3) {
            val b = bytes[index].toInt() and 0xFF
            value = value or ((b and 0x7F) shl shift)
            index++
            if ((b and 0x80) == 0) break
            shift += 7
        }
        return value to index
    }

    fun truncateAddress(address: String, head: Int = 4, tail: Int = 4): String {
        if (address.length <= head + tail + 3) return address
        return "${address.take(head)}…${address.takeLast(tail)}"
    }
}
