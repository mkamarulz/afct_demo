package com.example.nfc

import android.nfc.cardemulation.HostApduService
import android.os.Bundle
import com.example.domain.AfcCryptoEngine
import java.nio.charset.StandardCharsets

/**
 * ISO/IEC 7816-4 Host Card Emulation (HCE) Service for TransitPass AFC.
 *
 * Registered AID: F05452414E534954 ("F0" + ASCII "TRANSIT")
 * Supported C-APDUs:
 *  - SELECT AID:  00 A4 04 00 08 F0 54 52 41 4E 53 49 54 [00]
 *  - READ PASS:   80 CA 00 00 [00]  -> returns UTF-8 FarePassPayload JSON + 90 00
 *  - READ NDEF:   80 CB 00 00 [00]  -> returns NFC Forum NDEF Text Record bytes + 90 00
 */
class TransitHceService : HostApduService() {

    override fun processCommandApdu(commandApdu: ByteArray?, extras: Bundle?): ByteArray {
        if (commandApdu == null || commandApdu.size < 4) {
            return SW_WRONG_LENGTH
        }

        HcePassStateHolder.recordApduEvent("R -> C", "C-APDU Received", commandApdu)

        if (!HcePassStateHolder.hceActiveEnabled.value) {
            HcePassStateHolder.recordApduEvent("C -> R", "SW 69 85 (Card Emulation Paused)", SW_CONDITIONS_NOT_SATISFIED)
            return SW_CONDITIONS_NOT_SATISFIED
        }

        // 1. SELECT AID command (CLA=00, INS=A4, P1=04, P2=00)
        if (isSelectAidApdu(commandApdu)) {
            val aidBytes = AfcCryptoEngine.hexToBytes(AfcCryptoEngine.TRANSIT_AID_HEX)
            val requestedAid = extractSelectAid(commandApdu)
            return if (requestedAid != null && requestedAid.contentEquals(aidBytes)) {
                val fciHeader = "AFC-V1".toByteArray(StandardCharsets.US_ASCII)
                val response = fciHeader + SW_OK
                HcePassStateHolder.recordApduEvent("C -> R", "SELECT AID OK (90 00)", response)
                response
            } else {
                HcePassStateHolder.recordApduEvent("C -> R", "AID Not Found (6A 82)", SW_FILE_NOT_FOUND)
                SW_FILE_NOT_FOUND
            }
        }

        val cla = commandApdu[0].toInt() and 0xFF
        val ins = commandApdu[1].toInt() and 0xFF

        // 2. GET PASS JSON (CLA=80, INS=CA)
        if (cla == 0x80 && ins == 0xCA) {
            val payload = HcePassStateHolder.activePayload.value
            if (payload == null) {
                HcePassStateHolder.recordApduEvent("C -> R", "No Active Pass (6A 88)", SW_DATA_NOT_FOUND)
                return SW_DATA_NOT_FOUND
            }
            val jsonBytes = AfcCryptoEngine.encodeCompactJson(payload).toByteArray(StandardCharsets.UTF_8)
            val response = jsonBytes + SW_OK
            HcePassStateHolder.recordApduEvent("C -> R", "PASS JSON (${jsonBytes.size}B) + 90 00", response)
            HcePassStateHolder.markHcePayloadServed()
            return response
        }

        // 3. GET NDEF RECORD (CLA=80, INS=CB)
        if (cla == 0x80 && ins == 0xCB) {
            val payload = HcePassStateHolder.activePayload.value
            if (payload == null) {
                HcePassStateHolder.recordApduEvent("C -> R", "No Active Pass (6A 88)", SW_DATA_NOT_FOUND)
                return SW_DATA_NOT_FOUND
            }
            val json = AfcCryptoEngine.encodeCompactJson(payload)
            val ndefBytes = AfcCryptoEngine.buildNdefTextRecordBytes(json)
            val response = ndefBytes + SW_OK
            HcePassStateHolder.recordApduEvent("C -> R", "NDEF RECORD (${ndefBytes.size}B) + 90 00", response)
            HcePassStateHolder.markHcePayloadServed()
            return response
        }

        HcePassStateHolder.recordApduEvent("C -> R", "INS Not Supported (6D 00)", SW_INS_NOT_SUPPORTED)
        return SW_INS_NOT_SUPPORTED
    }

    override fun onDeactivated(reason: Int) {
        val label = when (reason) {
            DEACTIVATION_LINK_LOSS -> "NFC RF Link Lost"
            DEACTIVATION_DESELECTED -> "Card Deselected by Reader"
            else -> "Deactivated ($reason)"
        }
        HcePassStateHolder.recordInfoEvent("HCE Deactivated", label)
    }

    private fun isSelectAidApdu(apdu: ByteArray): Boolean {
        return apdu.size >= 5 &&
            apdu[0] == 0x00.toByte() &&
            apdu[1] == 0xA4.toByte() &&
            apdu[2] == 0x04.toByte() &&
            apdu[3] == 0x00.toByte()
    }

    private fun extractSelectAid(apdu: ByteArray): ByteArray? {
        if (apdu.size < 5) return null
        val lc = apdu[4].toInt() and 0xFF
        if (apdu.size < 5 + lc) return null
        return apdu.copyOfRange(5, 5 + lc)
    }

    companion object {
        val SELECT_AID_CAPDU: ByteArray = byteArrayOf(
            0x00.toByte(), 0xA4.toByte(), 0x04.toByte(), 0x00.toByte(), 0x08.toByte(),
            0xF0.toByte(), 0x54.toByte(), 0x52.toByte(), 0x41.toByte(),
            0x4E.toByte(), 0x53.toByte(), 0x49.toByte(), 0x54.toByte(),
            0x00.toByte()
        )
        val READ_PASS_CAPDU: ByteArray = byteArrayOf(
            0x80.toByte(), 0xCA.toByte(), 0x00.toByte(), 0x00.toByte(), 0x00.toByte()
        )

        val SW_OK = byteArrayOf(0x90.toByte(), 0x00.toByte())
        val SW_WRONG_LENGTH = byteArrayOf(0x67.toByte(), 0x00.toByte())
        val SW_CONDITIONS_NOT_SATISFIED = byteArrayOf(0x69.toByte(), 0x85.toByte())
        val SW_FILE_NOT_FOUND = byteArrayOf(0x6A.toByte(), 0x82.toByte())
        val SW_DATA_NOT_FOUND = byteArrayOf(0x6A.toByte(), 0x88.toByte())
        val SW_INS_NOT_SUPPORTED = byteArrayOf(0x6D.toByte(), 0x00.toByte())
    }
}
