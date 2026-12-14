package com.example

import com.example.domain.AfcCryptoEngine
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AfcCryptoEngineTest {

    @Test
    fun signedPass_verifiesCleanly() {
        val payload = AfcCryptoEngine.createSignedPass(
            userId = "usr_maya",
            cardUid = "04A1B2C3D401",
            passengerName = "Maya Lin",
            originZone = 1,
            stationCode = "Z1-UNI",
            validitySeconds = 45,
            nowEpochSec = 1_700_000_000L
        )
        assertTrue(AfcCryptoEngine.verifySignature(payload))
        val encoded = AfcCryptoEngine.encodeCompactJson(payload)
        val decoded = AfcCryptoEngine.decodeJson(encoded).getOrThrow()
        assertTrue(AfcCryptoEngine.verifySignature(decoded))
    }

    @Test
    fun tamperedPass_failsSignatureCheck() {
        val tampered = AfcCryptoEngine.createSignedPass(
            userId = "usr_maya",
            cardUid = "04A1B2C3D401",
            passengerName = "Maya Lin",
            originZone = 1,
            stationCode = "Z1-UNI",
            validitySeconds = 45,
            nowEpochSec = 1_700_000_000L,
            simulateTampered = true
        )
        assertFalse(AfcCryptoEngine.verifySignature(tampered))

        val valid = AfcCryptoEngine.createSignedPass(
            userId = "usr_maya",
            cardUid = "04A1B2C3D401",
            passengerName = "Maya Lin",
            originZone = 1,
            stationCode = "Z1-UNI",
            validitySeconds = 45,
            nowEpochSec = 1_700_000_000L
        )
        val alteredZone = valid.copy(originZone = 4)
        assertFalse(AfcCryptoEngine.verifySignature(alteredZone))
    }

    @Test
    fun ndefTextRecord_wrapsJsonCorrectly() {
        val json = """{"ticketId":"TKT-123"}"""
        val bytes = AfcCryptoEngine.buildNdefTextRecordBytes(json)
        // First byte is NDEF short record Well-Known TNF=0x01 (0xD1), Type='T' (0x54)
        assertTrue(bytes.isNotEmpty())
        assertTrue(bytes[0] == 0xD1.toByte())
        assertTrue(bytes[3] == 0x54.toByte())
    }
}
