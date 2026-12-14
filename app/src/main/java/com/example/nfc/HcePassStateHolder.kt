package com.example.nfc

import com.example.domain.AfcCryptoEngine
import com.example.domain.FarePassPayload
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class ApduExchangeEntry(
    val timestampLabel: String,
    val direction: String, // "R -> C" (Reader to Card) or "C -> R" (Card to Reader) or "INFO"
    val label: String,
    val hexBytes: String
)

object HcePassStateHolder {
    private val _activePayload = MutableStateFlow<FarePassPayload?>(null)
    val activePayload: StateFlow<FarePassPayload?> = _activePayload.asStateFlow()

    private val _hceActiveEnabled = MutableStateFlow(true)
    val hceActiveEnabled: StateFlow<Boolean> = _hceActiveEnabled.asStateFlow()

    private val _apduLog = MutableStateFlow<List<ApduExchangeEntry>>(emptyList())
    val apduLog: StateFlow<List<ApduExchangeEntry>> = _apduLog.asStateFlow()

    private val _lastTapSentAtMs = MutableStateFlow<Long?>(null)
    val lastTapSentAtMs: StateFlow<Long?> = _lastTapSentAtMs.asStateFlow()

    private val timeFormat = SimpleDateFormat("HH:mm:ss.SSS", Locale.US)

    fun updateActivePayload(payload: FarePassPayload?) {
        _activePayload.value = payload
    }

    fun setHceEnabled(enabled: Boolean) {
        _hceActiveEnabled.value = enabled
    }

    fun recordApduEvent(direction: String, label: String, bytes: ByteArray) {
        val entry = ApduExchangeEntry(
            timestampLabel = timeFormat.format(Date()),
            direction = direction,
            label = label,
            hexBytes = AfcCryptoEngine.toHex(bytes, limit = 64)
        )
        _apduLog.value = (listOf(entry) + _apduLog.value).take(24)
    }

    fun recordInfoEvent(label: String, detail: String) {
        val entry = ApduExchangeEntry(
            timestampLabel = timeFormat.format(Date()),
            direction = "SYS",
            label = label,
            hexBytes = detail
        )
        _apduLog.value = (listOf(entry) + _apduLog.value).take(24)
    }

    fun markHcePayloadServed() {
        _lastTapSentAtMs.value = System.currentTimeMillis()
    }

    fun clearApduLog() {
        _apduLog.value = emptyList()
    }
}
