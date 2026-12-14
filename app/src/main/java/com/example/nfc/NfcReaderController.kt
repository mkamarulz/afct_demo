package com.example.nfc

import android.app.Activity
import android.nfc.NdefMessage
import android.nfc.NfcAdapter
import android.nfc.Tag
import android.nfc.tech.IsoDep
import android.nfc.tech.Ndef
import com.example.domain.AfcCryptoEngine
import com.example.domain.TransportMedium
import java.nio.charset.StandardCharsets

data class NfcReadResult(
    val medium: TransportMedium,
    val rawPayloadOrUid: String,
    val isHardwareTagUidOnly: Boolean,
    val apduTrace: List<String>
)

object NfcReaderController {

    fun isNfcSupported(activity: Activity): Boolean =
        NfcAdapter.getDefaultAdapter(activity) != null

    fun isNfcEnabled(activity: Activity): Boolean =
        NfcAdapter.getDefaultAdapter(activity)?.isEnabled == true

    fun enableReaderMode(
        activity: Activity,
        onTagRead: (NfcReadResult) -> Unit,
        onError: (String) -> Unit
    ): Boolean {
        val adapter = NfcAdapter.getDefaultAdapter(activity) ?: return false
        if (!adapter.isEnabled) return false

        val flags = NfcAdapter.FLAG_READER_NFC_A or
            NfcAdapter.FLAG_READER_NFC_B or
            NfcAdapter.FLAG_READER_NFC_F or
            NfcAdapter.FLAG_READER_NFC_V or
            NfcAdapter.FLAG_READER_SKIP_NDEF_CHECK

        adapter.enableReaderMode(
            activity,
            { tag -> handleDiscoveredTag(tag, onTagRead, onError) },
            flags,
            null
        )
        return true
    }

    fun disableReaderMode(activity: Activity) {
        runCatching {
            NfcAdapter.getDefaultAdapter(activity)?.disableReaderMode(activity)
        }
    }

    private fun handleDiscoveredTag(
        tag: Tag,
        onTagRead: (NfcReadResult) -> Unit,
        onError: (String) -> Unit
    ) {
        val trace = mutableListOf<String>()
        val tagUidHex = tag.id?.joinToString("") { "%02X".format(it) } ?: "UNKNOWN"
        trace += "RF Tag Detected | UID=$tagUidHex | Techs=${tag.techList.joinToString { it.substringAfterLast('.') }}"

        // 1. Try ISO-DEP (Android HCE Transit Pass)
        val isoDep = IsoDep.get(tag)
        if (isoDep != null) {
            try {
                isoDep.connect()
                isoDep.timeout = 3000

                val selectCmd = TransitHceService.SELECT_AID_CAPDU
                trace += "C-APDU SELECT AID: ${AfcCryptoEngine.toHex(selectCmd)}"
                val selectResp = isoDep.transceive(selectCmd)
                trace += "R-APDU SELECT: ${AfcCryptoEngine.toHex(selectResp)}"

                if (hasSuccessStatusWord(selectResp)) {
                    val readCmd = TransitHceService.READ_PASS_CAPDU
                    trace += "C-APDU READ PASS: ${AfcCryptoEngine.toHex(readCmd)}"
                    val readResp = isoDep.transceive(readCmd)
                    trace += "R-APDU PASS (${readResp.size}B): ${AfcCryptoEngine.toHex(readResp, 40)}"

                    if (hasSuccessStatusWord(readResp) && readResp.size > 2) {
                        val jsonBytes = readResp.copyOfRange(0, readResp.size - 2)
                        val jsonStr = String(jsonBytes, StandardCharsets.UTF_8)
                        isoDep.close()
                        onTagRead(
                            NfcReadResult(
                                medium = TransportMedium.NFC_HCE,
                                rawPayloadOrUid = jsonStr,
                                isHardwareTagUidOnly = false,
                                apduTrace = trace
                            )
                        )
                        return
                    }
                }
                isoDep.close()
            } catch (e: Exception) {
                runCatching { isoDep.close() }
                trace += "IsoDep error: ${e.message ?: "communication lost"}"
            }
        }

        // 2. Try NDEF Smart Card / Sticker
        val ndef = Ndef.get(tag)
        if (ndef != null) {
            try {
                ndef.connect()
                val message: NdefMessage? = ndef.ndefMessage ?: ndef.cachedNdefMessage
                ndef.close()
                val record = message?.records?.firstOrNull()
                if (record != null) {
                    val text = extractTextFromNdefRecord(record.payload, record.tnf)
                    if (text.isNotBlank()) {
                        trace += "NDEF Text Record Extracted (${text.length} chars)"
                        onTagRead(
                            NfcReadResult(
                                medium = TransportMedium.NFC_TAG,
                                rawPayloadOrUid = text,
                                isHardwareTagUidOnly = false,
                                apduTrace = trace
                            )
                        )
                        return
                    }
                }
            } catch (e: Exception) {
                runCatching { ndef.close() }
                trace += "NDEF read note: ${e.message}"
            }
        }

        // 3. Fallback: Physical smartcard UID (e.g., MIFARE / NTAG without NDEF JSON)
        if (tagUidHex.isNotBlank() && tagUidHex != "UNKNOWN") {
            trace += "Using physical NFC Card UID=$tagUidHex for account lookup"
            onTagRead(
                NfcReadResult(
                    medium = TransportMedium.NFC_TAG,
                    rawPayloadOrUid = tagUidHex,
                    isHardwareTagUidOnly = true,
                    apduTrace = trace
                )
            )
        } else {
            onError("Unsupported NFC tag format or card removed too quickly.")
        }
    }

    private fun hasSuccessStatusWord(response: ByteArray): Boolean {
        if (response.size < 2) return false
        val sw1 = response[response.size - 2].toInt() and 0xFF
        val sw2 = response[response.size - 1].toInt() and 0xFF
        return sw1 == 0x90 && sw2 == 0x00
    }

    private fun extractTextFromNdefRecord(payload: ByteArray, tnf: Short): String {
        if (payload.isEmpty()) return ""
        return if (tnf == android.nfc.NdefRecord.TNF_WELL_KNOWN && payload.size > 1) {
            val status = payload[0].toInt() and 0xFF
            val langLen = status and 0x3F
            val isUtf16 = (status and 0x80) != 0
            val charset = if (isUtf16) StandardCharsets.UTF_16 else StandardCharsets.UTF_8
            if (1 + langLen < payload.size) {
                String(payload, 1 + langLen, payload.size - 1 - langLen, charset)
            } else {
                String(payload, StandardCharsets.UTF_8)
            }
        } else {
            String(payload, StandardCharsets.UTF_8)
        }
    }
}
