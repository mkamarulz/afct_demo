package com.example.domain

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.util.UUID
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

object AfcCryptoEngine {
    // Classroom-visible shared symmetric key for demonstrating AFC payload signing & tampering detection.
    const val DEMO_HMAC_KEY = "AFC_UNI_DEMO_KEY_2026_V1"
    const val TRANSIT_AID_HEX = "F05452414E534954"

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = false
    }

    private val prettyJson = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = true
    }

    fun generateNonce(): String =
        UUID.randomUUID().toString().replace("-", "").take(12).uppercase()

    fun generateTicketId(): String =
        "TKT-" + UUID.randomUUID().toString().replace("-", "").take(6).uppercase()

    fun canonicalSigningInput(
        ticketId: String,
        userId: String,
        cardUid: String,
        role: String,
        originZone: Int,
        stationCode: String,
        issuedAtEpochSec: Long,
        expiresAtEpochSec: Long,
        nonce: String
    ): String {
        return listOf(
            ticketId,
            userId,
            cardUid,
            role,
            originZone.toString(),
            stationCode,
            issuedAtEpochSec.toString(),
            expiresAtEpochSec.toString(),
            nonce
        ).joinToString("|")
    }

    fun computeHmacHex(canonicalInput: String, secret: String = DEMO_HMAC_KEY): String {
        val mac = Mac.getInstance("HmacSHA256")
        val keySpec = SecretKeySpec(secret.toByteArray(StandardCharsets.UTF_8), "HmacSHA256")
        mac.init(keySpec)
        val digest = mac.doFinal(canonicalInput.toByteArray(StandardCharsets.UTF_8))
        // Use 16 bytes (32 hex chars) to keep QR density fast to scan while preserving demo cryptographic checks
        return digest.take(16).joinToString("") { "%02X".format(it) }
    }

    fun createSignedPass(
        userId: String,
        cardUid: String,
        passengerName: String,
        originZone: Int,
        stationCode: String,
        validitySeconds: Int,
        nowEpochSec: Long = System.currentTimeMillis() / 1000L,
        simulateExpired: Boolean = false,
        simulateTampered: Boolean = false
    ): FarePassPayload {
        val ticketId = generateTicketId()
        val nonce = generateNonce()
        val issuedAt = if (simulateExpired) nowEpochSec - (validitySeconds + 120L) else nowEpochSec
        val expiresAt = if (simulateExpired) nowEpochSec - 45L else nowEpochSec + validitySeconds
        val canonical = canonicalSigningInput(
            ticketId = ticketId,
            userId = userId,
            cardUid = cardUid,
            role = UserRole.PASSENGER.name,
            originZone = originZone,
            stationCode = stationCode,
            issuedAtEpochSec = issuedAt,
            expiresAtEpochSec = expiresAt,
            nonce = nonce
        )
        val validSig = computeHmacHex(canonical)
        val finalSig = if (simulateTampered) {
            // Flip first byte of signature to demonstrate signature mismatch at gate
            val flipped = if (validSig.startsWith("FF")) "00" else "FF"
            flipped + validSig.drop(2)
        } else {
            validSig
        }
        return FarePassPayload(
            ticketId = ticketId,
            userId = userId,
            cardUid = cardUid,
            passengerName = passengerName,
            role = UserRole.PASSENGER.name,
            originZone = originZone,
            stationCode = stationCode,
            issuedAtEpochSec = issuedAt,
            expiresAtEpochSec = expiresAt,
            nonce = nonce,
            hmacSignature = finalSig
        )
    }

    fun verifySignature(payload: FarePassPayload): Boolean {
        val canonical = canonicalSigningInput(
            ticketId = payload.ticketId,
            userId = payload.userId,
            cardUid = payload.cardUid,
            role = payload.role,
            originZone = payload.originZone,
            stationCode = payload.stationCode,
            issuedAtEpochSec = payload.issuedAtEpochSec,
            expiresAtEpochSec = payload.expiresAtEpochSec,
            nonce = payload.nonce
        )
        val expected = computeHmacHex(canonical).toByteArray(StandardCharsets.UTF_8)
        val actual = payload.hmacSignature.uppercase().toByteArray(StandardCharsets.UTF_8)
        return MessageDigest.isEqual(expected, actual)
    }

    fun encodeCompactJson(payload: FarePassPayload): String = json.encodeToString(payload)

    fun encodePrettyJson(payload: FarePassPayload): String = prettyJson.encodeToString(payload)

    fun decodeJson(raw: String): Result<FarePassPayload> = runCatching {
        json.decodeFromString<FarePassPayload>(raw.trim())
    }

    /**
     * Constructs an NFC Forum Well-Known Text NDEF record wrapping the pass JSON payload
     * so students can inspect both NDEF framing and ISO 7816-4 APDU framing.
     */
    fun buildNdefTextRecordBytes(text: String): ByteArray {
        val langBytes = "en".toByteArray(StandardCharsets.US_ASCII)
        val textBytes = text.toByteArray(StandardCharsets.UTF_8)
        val payloadLen = 1 + langBytes.size + textBytes.size
        val header = if (payloadLen < 256) {
            byteArrayOf(
                0xD1.toByte(), // MB=1, ME=1, CF=0, SR=1, IL=0, TNF=0x01 (Well-Known)
                0x01.toByte(), // Type length = 1 ('T')
                payloadLen.toByte(),
                0x54.toByte(), // 'T'
                langBytes.size.toByte()
            )
        } else {
            byteArrayOf(
                0xC1.toByte(), // SR=0 (4-byte payload length)
                0x01.toByte(),
                ((payloadLen ushr 24) and 0xFF).toByte(),
                ((payloadLen ushr 16) and 0xFF).toByte(),
                ((payloadLen ushr 8) and 0xFF).toByte(),
                (payloadLen and 0xFF).toByte(),
                0x54.toByte(),
                langBytes.size.toByte()
            )
        }
        return header + langBytes + textBytes
    }

    fun toHex(bytes: ByteArray, limit: Int = bytes.size): String {
        val slice = if (bytes.size > limit) bytes.take(limit) else bytes.toList()
        val hex = slice.joinToString(" ") { "%02X".format(it) }
        return if (bytes.size > limit) "$hex ... (${bytes.size} bytes)" else hex
    }

    fun hexToBytes(hex: String): ByteArray {
        val clean = hex.replace(" ", "")
        return ByteArray(clean.length / 2) { idx ->
            clean.substring(idx * 2, idx * 2 + 2).toInt(16).toByte()
        }
    }
}
