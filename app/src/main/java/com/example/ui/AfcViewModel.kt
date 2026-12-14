package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AfcRepository
import com.example.data.local.AppDatabase
import com.example.data.local.FareRuleConfigEntity
import com.example.data.local.StationEntity
import com.example.data.local.TransactionEntity
import com.example.data.local.UserAccountEntity
import com.example.domain.FareMode
import com.example.domain.FarePassPayload
import com.example.domain.TransportMedium
import com.example.domain.UserRole
import com.example.domain.ValidationOutcome
import com.example.nfc.ApduExchangeEntry
import com.example.nfc.HcePassStateHolder
import com.example.nfc.NfcReadResult
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class AfcUiState(
    val activeRole: UserRole = UserRole.PASSENGER,
    val passengers: List<UserAccountEntity> = emptyList(),
    val activePassenger: UserAccountEntity? = null,
    val stations: List<StationEntity> = emptyList(),
    val selectedOriginStationCode: String = "Z1-UNI",
    val activeValidatorStationCode: String = "Z2-TECH",
    val fareRules: FareRuleConfigEntity? = null,
    val transactions: List<TransactionEntity> = emptyList(),
    val activePassPayload: FarePassPayload? = null,
    val passRemainingSeconds: Long = 0L,
    val simulateExpired: Boolean = false,
    val simulateTampered: Boolean = false,
    val hceEnabled: Boolean = true,
    val apduLog: List<ApduExchangeEntry> = emptyList(),
    val lastHceServedAtMs: Long? = null,
    val lastValidationOutcome: ValidationOutcome? = null,
    val scannerStatusMessage: String = "Ready for QR scan or NFC tap"
)

class AfcViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = AfcRepository(AppDatabase.getInstance(application).afcDao())

    private val _selectedOriginStationCode = MutableStateFlow("Z1-UNI")
    private val _simulateExpired = MutableStateFlow(false)
    private val _simulateTampered = MutableStateFlow(false)
    private val _currentEpochSec = MutableStateFlow(System.currentTimeMillis() / 1000L)
    private val _scannerStatusMessage = MutableStateFlow("Ready for QR scan or NFC tap")

    private var lastScannedToken: String? = null
    private var lastScannedAtMs: Long = 0L

    private data class CoreDataBundle(
        val users: List<UserAccountEntity>,
        val stations: List<StationEntity>,
        val fareRules: FareRuleConfigEntity?,
        val transactions: List<TransactionEntity>,
        val role: UserRole,
        val activePassengerId: String,
        val validatorStationCode: String
    )

    private val coreDataFlow = combine(
        repository.users,
        repository.stations,
        repository.fareRules,
        repository.transactions,
        repository.activeRole,
        repository.activePassengerId,
        repository.activeValidatorStationCode
    ) { arr ->
        @Suppress("UNCHECKED_CAST")
        CoreDataBundle(
            users = arr[0] as List<UserAccountEntity>,
            stations = arr[1] as List<StationEntity>,
            fareRules = arr[2] as FareRuleConfigEntity?,
            transactions = arr[3] as List<TransactionEntity>,
            role = arr[4] as UserRole,
            activePassengerId = arr[5] as String,
            validatorStationCode = arr[6] as String
        )
    }

    private data class PassControlsBundle(
        val originStation: String,
        val expired: Boolean,
        val tampered: Boolean,
        val epochSec: Long,
        val payload: FarePassPayload?,
        val hceEnabled: Boolean,
        val apduLog: List<ApduExchangeEntry>,
        val lastHceTapMs: Long?
    )

    private val passControlsFlow = combine(
        _selectedOriginStationCode,
        _simulateExpired,
        _simulateTampered,
        _currentEpochSec,
        HcePassStateHolder.activePayload,
        HcePassStateHolder.hceActiveEnabled,
        HcePassStateHolder.apduLog,
        HcePassStateHolder.lastTapSentAtMs
    ) { arr ->
        @Suppress("UNCHECKED_CAST")
        PassControlsBundle(
            originStation = arr[0] as String,
            expired = arr[1] as Boolean,
            tampered = arr[2] as Boolean,
            epochSec = arr[3] as Long,
            payload = arr[4] as FarePassPayload?,
            hceEnabled = arr[5] as Boolean,
            apduLog = arr[6] as List<ApduExchangeEntry>,
            lastHceTapMs = arr[7] as Long?
        )
    }

    val uiState: StateFlow<AfcUiState> = combine(
        coreDataFlow,
        passControlsFlow,
        repository.lastValidationOutcome,
        _scannerStatusMessage
    ) { core, pass, outcome, scannerMsg ->
        val passengers = core.users.filter { it.role == UserRole.PASSENGER.name }
        val activePassenger = passengers.find { it.userId == core.activePassengerId } ?: passengers.firstOrNull()
        val remaining = pass.payload?.let { (it.expiresAtEpochSec - pass.epochSec).coerceAtLeast(0L) } ?: 0L

        AfcUiState(
            activeRole = core.role,
            passengers = passengers,
            activePassenger = activePassenger,
            stations = core.stations,
            selectedOriginStationCode = pass.originStation,
            activeValidatorStationCode = core.validatorStationCode,
            fareRules = core.fareRules,
            transactions = core.transactions,
            activePassPayload = pass.payload,
            passRemainingSeconds = remaining,
            simulateExpired = pass.expired,
            simulateTampered = pass.tampered,
            hceEnabled = pass.hceEnabled,
            apduLog = pass.apduLog,
            lastHceServedAtMs = pass.lastHceTapMs,
            lastValidationOutcome = outcome,
            scannerStatusMessage = scannerMsg
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = AfcUiState()
    )

    init {
        viewModelScope.launch {
            repository.ensureSeeded()
            refreshPassengerPass()
        }
        viewModelScope.launch {
            while (true) {
                delay(1000L)
                _currentEpochSec.value = System.currentTimeMillis() / 1000L
            }
        }
    }

    fun selectRole(role: UserRole) {
        repository.setActiveRole(role)
    }

    fun selectPassenger(userId: String) {
        repository.setActivePassenger(userId)
        viewModelScope.launch {
            delay(50)
            refreshPassengerPass()
        }
    }

    fun selectOriginStation(stationCode: String) {
        _selectedOriginStationCode.value = stationCode
        refreshPassengerPass()
    }

    fun selectValidatorStation(stationCode: String) {
        repository.setValidatorStation(stationCode)
    }

    fun toggleSimulateExpired(enabled: Boolean) {
        _simulateExpired.value = enabled
        refreshPassengerPass()
    }

    fun toggleSimulateTampered(enabled: Boolean) {
        _simulateTampered.value = enabled
        refreshPassengerPass()
    }

    fun toggleHceEnabled(enabled: Boolean) {
        HcePassStateHolder.setHceEnabled(enabled)
    }

    fun refreshPassengerPass() {
        viewModelScope.launch {
            val state = uiState.value
            val passenger = state.activePassenger ?: return@launch
            repository.generatePassForUser(
                user = passenger,
                originStationCode = _selectedOriginStationCode.value,
                simulateExpired = _simulateExpired.value,
                simulateTampered = _simulateTampered.value
            )
        }
    }

    fun topUpActivePassenger(amountCents: Long) {
        val passenger = uiState.value.activePassenger ?: return
        viewModelScope.launch {
            repository.topUpPassenger(passenger.userId, amountCents)
        }
    }

    fun simulateVirtualNfcTapOnPassenger() {
        viewModelScope.launch {
            var payload = uiState.value.activePassPayload
            if (payload == null) {
                refreshPassengerPass()
                delay(80)
                payload = HcePassStateHolder.activePayload.value
            }
            if (payload == null) return@launch

            val json = com.example.domain.AfcCryptoEngine.encodeCompactJson(payload)
            val selectCmd = com.example.nfc.TransitHceService.SELECT_AID_CAPDU
            val readCmd = com.example.nfc.TransitHceService.READ_PASS_CAPDU
            HcePassStateHolder.recordApduEvent("R -> C", "Virtual SELECT AID", selectCmd)
            HcePassStateHolder.recordApduEvent("C -> R", "Virtual SW 90 00", com.example.nfc.TransitHceService.SW_OK)
            HcePassStateHolder.recordApduEvent("R -> C", "Virtual READ PASS", readCmd)
            HcePassStateHolder.recordApduEvent(
                "C -> R",
                "Virtual PASS JSON (${json.length}B)",
                json.toByteArray() + com.example.nfc.TransitHceService.SW_OK
            )
            HcePassStateHolder.markHcePayloadServed()

            val trace = listOf(
                "Virtual HCE Tap Initiated (${payload.cardUid})",
                "C-APDU SELECT AID: ${com.example.domain.AfcCryptoEngine.toHex(selectCmd)}",
                "R-APDU SELECT: 41 46 43 2D 56 31 90 00",
                "C-APDU READ PASS: ${com.example.domain.AfcCryptoEngine.toHex(readCmd)}",
                "R-APDU PAYLOAD: ${json.length} bytes + 90 00"
            )
            repository.validateAndProcessFare(
                rawInput = json,
                medium = TransportMedium.NFC_HCE,
                validatorStationCode = uiState.value.activeValidatorStationCode,
                apduTraceLines = trace
            )
        }
    }

    fun simulateValidatorScanActivePass(medium: TransportMedium) {
        viewModelScope.launch {
            val payload = HcePassStateHolder.activePayload.value ?: uiState.value.activePassPayload
            if (payload == null) {
                _scannerStatusMessage.value = "No active passenger pass generated yet."
                return@launch
            }
            val json = com.example.domain.AfcCryptoEngine.encodeCompactJson(payload)
            val trace = if (medium == TransportMedium.NFC_HCE) {
                listOf(
                    "Simulated NFC Reader Mode -> ISO-DEP",
                    "C-APDU SELECT AID: ${com.example.domain.AfcCryptoEngine.toHex(com.example.nfc.TransitHceService.SELECT_AID_CAPDU)}",
                    "R-APDU: 41 46 43 2D 56 31 90 00",
                    "C-APDU READ PASS: 80 CA 00 00 00",
                    "R-APDU: ${json.length} bytes + 90 00"
                )
            } else {
                emptyList()
            }
            val outcome = repository.validateAndProcessFare(
                rawInput = json,
                medium = medium,
                validatorStationCode = uiState.value.activeValidatorStationCode,
                apduTraceLines = trace
            )
            _scannerStatusMessage.value = "${outcome.decision.title}: ${outcome.passengerName}"
        }
    }

    fun onQrCodeDetected(rawValue: String) {
        val now = System.currentTimeMillis()
        if (rawValue == lastScannedToken && now - lastScannedAtMs < 2500L) {
            return
        }
        lastScannedToken = rawValue
        lastScannedAtMs = now

        viewModelScope.launch {
            val outcome = repository.validateAndProcessFare(
                rawInput = rawValue,
                medium = TransportMedium.QR,
                validatorStationCode = uiState.value.activeValidatorStationCode
            )
            _scannerStatusMessage.value = "${outcome.decision.title}: ${outcome.passengerName}"
        }
    }

    fun onNfcTagRead(result: NfcReadResult) {
        viewModelScope.launch {
            val outcome = repository.validateAndProcessFare(
                rawInput = result.rawPayloadOrUid,
                medium = result.medium,
                validatorStationCode = uiState.value.activeValidatorStationCode,
                isHardwareUidLookup = result.isHardwareTagUidOnly,
                apduTraceLines = result.apduTrace
            )
            _scannerStatusMessage.value = "${outcome.decision.title}: ${outcome.passengerName}"
        }
    }

    fun onNfcReadError(message: String) {
        _scannerStatusMessage.value = message
    }

    fun clearValidationBanner() {
        repository.clearLastValidationOutcome()
    }

    fun updateFareMode(mode: FareMode) {
        val current = uiState.value.fareRules ?: return
        viewModelScope.launch {
            repository.updateFareRules(current.copy(fareMode = mode.name))
        }
    }

    fun updateFareConfig(
        flatFareCents: Long,
        baseZoneFareCents: Long,
        perExtraZoneCents: Long,
        perStopCents: Long,
        qrValiditySeconds: Int
    ) {
        val current = uiState.value.fareRules ?: return
        viewModelScope.launch {
            repository.updateFareRules(
                current.copy(
                    flatFareCents = flatFareCents.coerceAtLeast(50L),
                    baseZoneFareCents = baseZoneFareCents.coerceAtLeast(50L),
                    perExtraZoneCents = perExtraZoneCents.coerceAtLeast(0L),
                    perStopCents = perStopCents.coerceAtLeast(0L),
                    qrValiditySeconds = qrValiditySeconds.coerceIn(10, 300)
                )
            )
            refreshPassengerPass()
        }
    }

    fun resetDemoData() {
        viewModelScope.launch {
            repository.resetAndSeedDemoData()
            _simulateExpired.value = false
            _simulateTampered.value = false
            _selectedOriginStationCode.value = "Z1-UNI"
            delay(50)
            refreshPassengerPass()
        }
    }
}
