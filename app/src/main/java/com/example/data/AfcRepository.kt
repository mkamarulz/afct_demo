package com.example.data

import com.example.data.local.AfcDao
import com.example.data.local.FareRuleConfigEntity
import com.example.data.local.StationEntity
import com.example.data.local.TransactionEntity
import com.example.data.local.UsedNonceEntity
import com.example.data.local.UserAccountEntity
import com.example.domain.AfcCryptoEngine
import com.example.domain.FareMode
import com.example.domain.FarePassPayload
import com.example.domain.GateDecision
import com.example.domain.ProtocolTraceStep
import com.example.domain.TransportMedium
import com.example.domain.TripDirection
import com.example.domain.UserRole
import com.example.domain.ValidationOutcome
import com.example.domain.formatCents
import com.example.nfc.HcePassStateHolder
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.math.abs

class AfcRepository(private val dao: AfcDao) {

    private val seedMutex = Mutex()
    private val validationMutex = Mutex()

    val users: Flow<List<UserAccountEntity>> = dao.observeAllUsers()
    val fareRules: Flow<FareRuleConfigEntity?> = dao.observeFareRules()
    val stations: Flow<List<StationEntity>> = dao.observeStations()
    val transactions: Flow<List<TransactionEntity>> = dao.observeAllTransactions()

    private val _activeRole = MutableStateFlow(UserRole.PASSENGER)
    val activeRole: StateFlow<UserRole> = _activeRole.asStateFlow()

    private val _activePassengerId = MutableStateFlow("usr_maya")
    val activePassengerId: StateFlow<String> = _activePassengerId.asStateFlow()

    private val _activeValidatorStationCode = MutableStateFlow("Z2-TECH")
    val activeValidatorStationCode: StateFlow<String> = _activeValidatorStationCode.asStateFlow()

    private val _lastValidationOutcome = MutableStateFlow<ValidationOutcome?>(null)
    val lastValidationOutcome: StateFlow<ValidationOutcome?> = _lastValidationOutcome.asStateFlow()

    fun setActiveRole(role: UserRole) {
        _activeRole.value = role
    }

    fun setActivePassenger(userId: String) {
        _activePassengerId.value = userId
    }

    fun setValidatorStation(stationCode: String) {
        _activeValidatorStationCode.value = stationCode
    }

    fun clearLastValidationOutcome() {
        _lastValidationOutcome.value = null
    }

    suspend fun ensureSeeded() {
        seedMutex.withLock {
            if (dao.getStationsList().isEmpty() || dao.getFareRules() == null) {
                seedAllDemoDataInternal()
            }
        }
    }

    suspend fun resetAndSeedDemoData() {
        seedMutex.withLock {
            dao.clearTransactions()
            dao.clearUsedNonces()
            dao.clearUsers()
            seedAllDemoDataInternal()
            _activePassengerId.value = "usr_maya"
            _activeValidatorStationCode.value = "Z2-TECH"
            _lastValidationOutcome.value = null
            HcePassStateHolder.clearApduLog()
        }
    }

    private suspend fun seedAllDemoDataInternal() {
        val defaultStations = listOf(
            StationEntity("Z1-UNI", "University Central", 1, 0, "Blue Campus Line"),
            StationEntity("Z1-LIB", "Civic Library", 1, 1, "Blue Campus Line"),
            StationEntity("Z2-TECH", "Innovation Hub", 2, 2, "Blue Campus Line"),
            StationEntity("Z2-MED", "Medical Center", 2, 3, "Blue Campus Line"),
            StationEntity("Z3-HAR", "Harbor Terminal", 3, 4, "Blue Campus Line"),
            StationEntity("Z4-AIR", "Metro Airport", 4, 5, "Blue Campus Line")
        )
        dao.upsertStations(defaultStations)

        val defaultRules = FareRuleConfigEntity(
            id = 1,
            fareMode = FareMode.ZONE_BASED.name,
            flatFareCents = 250L,
            baseZoneFareCents = 180L,
            perExtraZoneCents = 90L,
            perStopCents = 45L,
            minBalanceRequiredCents = 100L,
            qrValiditySeconds = 45
        )
        dao.upsertFareRules(defaultRules)

        val demoUsers = listOf(
            UserAccountEntity(
                userId = "usr_maya",
                displayName = "Maya Lin",
                universityId = "STU-2026-0412",
                role = UserRole.PASSENGER.name,
                cardUid = "04A1B2C3D401",
                balanceCents = 1850L,
                homeZone = 1,
                activeTripStationCode = null,
                activeTripZone = null,
                activeTripStartedAtMs = null
            ),
            UserAccountEntity(
                userId = "usr_arjun",
                displayName = "Arjun Patel",
                universityId = "STU-2026-0891",
                role = UserRole.PASSENGER.name,
                cardUid = "04A1B2C3D402",
                balanceCents = 420L,
                homeZone = 2,
                activeTripStationCode = "Z1-UNI",
                activeTripZone = 1,
                activeTripStartedAtMs = System.currentTimeMillis() - 18 * 60_000L
            ),
            UserAccountEntity(
                userId = "usr_elena",
                displayName = "Elena Rostova",
                universityId = "FAC-2026-0118",
                role = UserRole.PASSENGER.name,
                cardUid = "04A1B2C3D403",
                balanceCents = 75L,
                homeZone = 3,
                activeTripStationCode = null,
                activeTripZone = null,
                activeTripStartedAtMs = null
            ),
            UserAccountEntity(
                userId = "op_marcus",
                displayName = "Marcus Vance",
                universityId = "GATE-OP-04",
                role = UserRole.VALIDATOR.name,
                cardUid = "04FF00000101",
                balanceCents = 0L,
                homeZone = 2,
                activeTripStationCode = null,
                activeTripZone = null,
                activeTripStartedAtMs = null
            ),
            UserAccountEntity(
                userId = "adm_chen",
                displayName = "Prof. Alan Chen",
                universityId = "SYS-ADMIN-01",
                role = UserRole.ADMIN.name,
                cardUid = "04FF00000999",
                balanceCents = 0L,
                homeZone = 1,
                activeTripStationCode = null,
                activeTripZone = null,
                activeTripStartedAtMs = null
            )
        )
        dao.upsertUsers(demoUsers)

        val now = System.currentTimeMillis()
        val seededTxs = listOf(
            TransactionEntity(
                ticketId = "TKT-9012A1",
                userId = "usr_maya",
                passengerName = "Maya Lin",
                medium = TransportMedium.NFC_HCE.name,
                direction = TripDirection.TAP_OUT.name,
                stationCode = "Z2-TECH",
                routeDescription = "Z1-UNI -> Z2-TECH (Zone 1 to 2)",
                originZone = 1,
                destinationZone = 2,
                amountCents = 270L,
                balanceAfterCents = 1850L,
                status = GateDecision.APPROVED.name,
                nonce = "SEED9012A101",
                rawProtocolTrace = "ISO-DEP SELECT F05452414E534954 -> 9000 | HMAC Verified | Zone 1->2 Fare $2.70",
                timestampMs = now - 52 * 60_000L
            ),
            TransactionEntity(
                ticketId = "TKT-8821B4",
                userId = "usr_arjun",
                passengerName = "Arjun Patel",
                medium = TransportMedium.QR.name,
                direction = TripDirection.TAP_IN.name,
                stationCode = "Z1-UNI",
                routeDescription = "Entry at University Central (Zone 1)",
                originZone = 1,
                destinationZone = 1,
                amountCents = 0L,
                balanceAfterCents = 420L,
                status = GateDecision.APPROVED.name,
                nonce = "SEED8821B402",
                rawProtocolTrace = "QR Decoded -> HMAC Verified -> Entry Hold Authorized ($0.00)",
                timestampMs = now - 18 * 60_000L
            ),
            TransactionEntity(
                ticketId = "TKT-7741C9",
                userId = "usr_elena",
                passengerName = "Elena Rostova",
                medium = TransportMedium.QR.name,
                direction = TripDirection.TAP_IN.name,
                stationCode = "Z3-HAR",
                routeDescription = "Entry Attempt at Harbor Terminal",
                originZone = 3,
                destinationZone = 3,
                amountCents = 0L,
                balanceAfterCents = 75L,
                status = GateDecision.DECLINED_INSUFFICIENT_FUNDS.name,
                nonce = "SEED7741C903",
                rawProtocolTrace = "QR Decoded -> HMAC Verified -> Balance $0.75 < Min $1.00 -> Gate Denied",
                timestampMs = now - 9 * 60_000L
            ),
            TransactionEntity(
                ticketId = "TOP-5501D0",
                userId = "usr_maya",
                passengerName = "Maya Lin",
                medium = TransportMedium.NFC_HCE.name,
                direction = TripDirection.TOP_UP.name,
                stationCode = "WALLET",
                routeDescription = "E-Wallet Instant Top-Up",
                originZone = 1,
                destinationZone = 1,
                amountCents = 1000L,
                balanceAfterCents = 2120L,
                status = GateDecision.APPROVED.name,
                nonce = "TOPUP5501D0",
                rawProtocolTrace = "Wallet Credit +$10.00",
                timestampMs = now - 120 * 60_000L
            )
        )
        dao.insertTransactions(seededTxs)
    }

    suspend fun topUpPassenger(userId: String, addCents: Long) {
        if (addCents <= 0) return
        val user = dao.getUserById(userId) ?: return
        val updated = user.copy(balanceCents = user.balanceCents + addCents)
        dao.upsertUser(updated)
        dao.insertTransaction(
            TransactionEntity(
                ticketId = "TOP-" + AfcCryptoEngine.generateNonce().take(6),
                userId = user.userId,
                passengerName = user.displayName,
                medium = TransportMedium.QR.name,
                direction = TripDirection.TOP_UP.name,
                stationCode = "WALLET",
                routeDescription = "E-Wallet Top-Up (+${formatCents(addCents)})",
                originZone = user.homeZone,
                destinationZone = user.homeZone,
                amountCents = addCents,
                balanceAfterCents = updated.balanceCents,
                status = GateDecision.APPROVED.name,
                nonce = AfcCryptoEngine.generateNonce(),
                rawProtocolTrace = "Passenger Wallet Top-Up -> New Balance ${formatCents(updated.balanceCents)}",
                timestampMs = System.currentTimeMillis()
            )
        )
    }

    suspend fun updateFareRules(updated: FareRuleConfigEntity) {
        dao.upsertFareRules(updated)
    }

    suspend fun generatePassForUser(
        user: UserAccountEntity,
        originStationCode: String,
        simulateExpired: Boolean = false,
        simulateTampered: Boolean = false
    ): FarePassPayload {
        val rules = dao.getFareRules()
        val station = dao.getStationByCode(originStationCode)
        val payload = AfcCryptoEngine.createSignedPass(
            userId = user.userId,
            cardUid = user.cardUid,
            passengerName = user.displayName,
            originZone = station?.zone ?: user.homeZone,
            stationCode = originStationCode,
            validitySeconds = rules?.qrValiditySeconds ?: 45,
            simulateExpired = simulateExpired,
            simulateTampered = simulateTampered
        )
        HcePassStateHolder.updateActivePayload(payload)
        return payload
    }

    suspend fun validateAndProcessFare(
        rawInput: String,
        medium: TransportMedium,
        validatorStationCode: String,
        isHardwareUidLookup: Boolean = false,
        apduTraceLines: List<String> = emptyList()
    ): ValidationOutcome = validationMutex.withLock {
        val nowMs = System.currentTimeMillis()
        val nowSec = nowMs / 1000L
        val rules = dao.getFareRules() ?: FareRuleConfigEntity(
            id = 1,
            fareMode = FareMode.ZONE_BASED.name,
            flatFareCents = 250L,
            baseZoneFareCents = 180L,
            perExtraZoneCents = 90L,
            perStopCents = 45L,
            minBalanceRequiredCents = 100L,
            qrValiditySeconds = 45
        )
        val validatorStation = dao.getStationByCode(validatorStationCode)
            ?: StationEntity("Z2-TECH", "Innovation Hub", 2, 2, "Blue Campus Line")

        val traceSteps = mutableListOf<ProtocolTraceStep>()
        if (apduTraceLines.isNotEmpty()) {
            traceSteps += ProtocolTraceStep(
                stage = "1. NFC Transport Framing",
                summary = "ISO 7816-4 / NDEF frame received (${apduTraceLines.size} steps)",
                rawDetail = apduTraceLines.joinToString("\n"),
                passed = true
            )
        }

        // Resolve FarePassPayload either from JSON or from hardware card UID lookup
        val payload: FarePassPayload? = if (isHardwareUidLookup) {
            val userByUid = dao.getUserByCardUid(rawInput.trim())
            if (userByUid != null) {
                AfcCryptoEngine.createSignedPass(
                    userId = userByUid.userId,
                    cardUid = userByUid.cardUid,
                    passengerName = userByUid.displayName,
                    originZone = userByUid.homeZone,
                    stationCode = validatorStation.code,
                    validitySeconds = rules.qrValiditySeconds,
                    nowEpochSec = nowSec
                )
            } else {
                null
            }
        } else {
            AfcCryptoEngine.decodeJson(rawInput).getOrNull()
        }

        if (payload == null) {
            traceSteps += ProtocolTraceStep(
                stage = "Payload Extraction",
                summary = "Failed to decode AFC FarePassPayload",
                rawDetail = rawInput.take(240),
                passed = false
            )
            val outcome = ValidationOutcome(
                decision = GateDecision.DECLINED_MALFORMED,
                passengerName = "Unknown Credential",
                userId = "unknown",
                medium = medium,
                direction = TripDirection.TAP_IN,
                stationCode = validatorStation.code,
                routeLabel = "${validatorStation.name} (Zone ${validatorStation.zone})",
                fareChargedCents = 0L,
                balanceAfterCents = 0L,
                reason = if (isHardwareUidLookup) "Unregistered physical NFC card UID: $rawInput" else "Payload is not valid AFC JSON.",
                timestampMs = nowMs,
                payload = null,
                rawInput = rawInput,
                protocolSteps = traceSteps
            )
            _lastValidationOutcome.value = outcome
            return@withLock outcome
        }

        traceSteps += ProtocolTraceStep(
            stage = "${traceSteps.size + 1}. Payload Decoded",
            summary = "Ticket ${payload.ticketId} • ${payload.passengerName} (${payload.cardUid})",
            rawDetail = AfcCryptoEngine.encodePrettyJson(payload),
            passed = true
        )

        // Step 2: HMAC-SHA256 verification
        val sigValid = AfcCryptoEngine.verifySignature(payload)
        traceSteps += ProtocolTraceStep(
            stage = "${traceSteps.size + 1}. HMAC-SHA256 Verification",
            summary = if (sigValid) "Signature matches shared transit key" else "HMAC mismatch — credential tampered or forged",
            rawDetail = "Provided HMAC: ${payload.hmacSignature}\nKey ID: ${AfcCryptoEngine.DEMO_HMAC_KEY}",
            passed = sigValid
        )

        if (!sigValid) {
            return@withLock finalizeOutcome(
                decision = GateDecision.DECLINED_INVALID_SIGNATURE,
                payload = payload,
                medium = medium,
                direction = TripDirection.TAP_IN,
                validatorStation = validatorStation,
                fareChargedCents = 0L,
                balanceAfterCents = dao.getUserById(payload.userId)?.balanceCents ?: 0L,
                reason = "Cryptographic HMAC signature check failed (tampered payload detected).",
                rawInput = rawInput,
                traceSteps = traceSteps,
                nowMs = nowMs
            )
        }

        // Step 3: Expiry & Replay Nonce check
        val isNotExpired = payload.expiresAtEpochSec >= nowSec
        val nonceUsed = dao.isNonceUsed(payload.nonce)
        traceSteps += ProtocolTraceStep(
            stage = "${traceSteps.size + 1}. Expiry & Replay Guard",
            summary = when {
                !isNotExpired -> "Token expired ${nowSec - payload.expiresAtEpochSec}s ago"
                nonceUsed -> "Replay attack blocked: nonce ${payload.nonce} already redeemed"
                else -> "Valid window (${payload.expiresAtEpochSec - nowSec}s remaining) & fresh nonce"
            },
            rawDetail = "issuedAt=${payload.issuedAtEpochSec}, expiresAt=${payload.expiresAtEpochSec}, now=$nowSec, nonce=${payload.nonce}",
            passed = isNotExpired && !nonceUsed
        )

        if (!isNotExpired) {
            return@withLock finalizeOutcome(
                decision = GateDecision.DECLINED_EXPIRED,
                payload = payload,
                medium = medium,
                direction = TripDirection.TAP_IN,
                validatorStation = validatorStation,
                fareChargedCents = 0L,
                balanceAfterCents = dao.getUserById(payload.userId)?.balanceCents ?: 0L,
                reason = "Dynamic pass expired ${nowSec - payload.expiresAtEpochSec}s ago. Ask passenger to refresh.",
                rawInput = rawInput,
                traceSteps = traceSteps,
                nowMs = nowMs
            )
        }

        if (nonceUsed) {
            return@withLock finalizeOutcome(
                decision = GateDecision.DECLINED_REPLAY_NONCE,
                payload = payload,
                medium = medium,
                direction = TripDirection.TAP_IN,
                validatorStation = validatorStation,
                fareChargedCents = 0L,
                balanceAfterCents = dao.getUserById(payload.userId)?.balanceCents ?: 0L,
                reason = "Replay attack prevented: nonce ${payload.nonce} was already consumed.",
                rawInput = rawInput,
                traceSteps = traceSteps,
                nowMs = nowMs
            )
        }

        // Lookup passenger or auto-provision shadow wallet for 2-device classroom demos
        var passenger = dao.getUserById(payload.userId)
        if (passenger == null) {
            passenger = UserAccountEntity(
                userId = payload.userId,
                displayName = payload.passengerName,
                universityId = "CROSS-DEV",
                role = UserRole.PASSENGER.name,
                cardUid = payload.cardUid,
                balanceCents = 1500L,
                homeZone = payload.originZone,
                activeTripStationCode = null,
                activeTripZone = null,
                activeTripStartedAtMs = null
            )
            dao.upsertUser(passenger)
        }

        // Step 4: Fare Rule Engine (Tap-In vs Tap-Out)
        val fareMode = runCatching { FareMode.valueOf(rules.fareMode) }.getOrDefault(FareMode.ZONE_BASED)
        val isTapOut = passenger.activeTripStationCode != null
        val direction = if (isTapOut) TripDirection.TAP_OUT else TripDirection.TAP_IN

        val entryStation = passenger.activeTripStationCode?.let { dao.getStationByCode(it) }
        val fareToCharge: Long
        val routeLabel: String
        val fareFormulaDetail: String

        if (!isTapOut) {
            // TAP-IN
            if (fareMode == FareMode.FLAT) {
                fareToCharge = rules.flatFareCents
                routeLabel = "Board at ${validatorStation.name} (Flat Fare)"
                fareFormulaDetail = "Mode=FLAT | Tap-In charges ${formatCents(fareToCharge)}"
            } else {
                fareToCharge = 0L
                routeLabel = "Tap-In at ${validatorStation.name} (Zone ${validatorStation.zone})"
                fareFormulaDetail = "Mode=${fareMode.name} | Tap-In authorizes open trip ($0.00 hold; min required ${formatCents(rules.minBalanceRequiredCents)})"
            }
        } else {
            // TAP-OUT
            val originZone = passenger.activeTripZone ?: entryStation?.zone ?: payload.originZone
            val originStop = entryStation?.stopIndex ?: validatorStation.stopIndex
            val originCode = entryStation?.code ?: passenger.activeTripStationCode ?: payload.stationCode
            when (fareMode) {
                FareMode.FLAT -> {
                    fareToCharge = 0L
                    routeLabel = "$originCode -> ${validatorStation.code} (Flat Pass Exit)"
                    fareFormulaDetail = "Mode=FLAT | Already charged on Tap-In ($0.00 exit)"
                }
                FareMode.ZONE_BASED -> {
                    val zoneDelta = abs(validatorStation.zone - originZone)
                    fareToCharge = rules.baseZoneFareCents + zoneDelta * rules.perExtraZoneCents
                    routeLabel = "$originCode (Z$originZone) -> ${validatorStation.code} (Z${validatorStation.zone})"
                    fareFormulaDetail = "Mode=ZONE_BASED | Base ${formatCents(rules.baseZoneFareCents)} + ($zoneDelta extra zones x ${formatCents(rules.perExtraZoneCents)}) = ${formatCents(fareToCharge)}"
                }
                FareMode.DISTANCE_TIER -> {
                    val stopDelta = abs(validatorStation.stopIndex - originStop).coerceAtLeast(1)
                    fareToCharge = rules.baseZoneFareCents + stopDelta * rules.perStopCents
                    routeLabel = "$originCode -> ${validatorStation.code} ($stopDelta stops)"
                    fareFormulaDetail = "Mode=DISTANCE_TIER | Base ${formatCents(rules.baseZoneFareCents)} + ($stopDelta stops x ${formatCents(rules.perStopCents)}) = ${formatCents(fareToCharge)}"
                }
            }
        }

        val requiredMinimum = if (!isTapOut && fareMode != FareMode.FLAT) {
            rules.minBalanceRequiredCents
        } else {
            fareToCharge
        }
        val hasFunds = passenger.balanceCents >= requiredMinimum

        traceSteps += ProtocolTraceStep(
            stage = "${traceSteps.size + 1}. Fare Engine & Balance Check",
            summary = if (hasFunds) {
                "${direction.label}: ${formatCents(fareToCharge)} | Wallet ${formatCents(passenger.balanceCents)}"
            } else {
                "Declined: Wallet ${formatCents(passenger.balanceCents)} < Required ${formatCents(requiredMinimum)}"
            },
            rawDetail = fareFormulaDetail,
            passed = hasFunds
        )

        if (!hasFunds) {
            return@withLock finalizeOutcome(
                decision = GateDecision.DECLINED_INSUFFICIENT_FUNDS,
                payload = payload,
                medium = medium,
                direction = direction,
                validatorStation = validatorStation,
                fareChargedCents = 0L,
                balanceAfterCents = passenger.balanceCents,
                reason = "Insufficient e-wallet balance (${formatCents(passenger.balanceCents)} available, ${formatCents(requiredMinimum)} required).",
                rawInput = rawInput,
                traceSteps = traceSteps,
                nowMs = nowMs
            )
        }

        // Step 5: Ledger & Wallet Commit
        val newBalance = passenger.balanceCents - fareToCharge
        val updatedPassenger = if (!isTapOut) {
            passenger.copy(
                balanceCents = newBalance,
                activeTripStationCode = validatorStation.code,
                activeTripZone = validatorStation.zone,
                activeTripStartedAtMs = nowMs
            )
        } else {
            passenger.copy(
                balanceCents = newBalance,
                activeTripStationCode = null,
                activeTripZone = null,
                activeTripStartedAtMs = null
            )
        }
        dao.upsertUser(updatedPassenger)
        dao.recordUsedNonce(UsedNonceEntity(nonce = payload.nonce, usedAtMs = nowMs))

        traceSteps += ProtocolTraceStep(
            stage = "${traceSteps.size + 1}. Ledger & Gate Commit",
            summary = "New balance ${formatCents(newBalance)} • Nonce retired • Gate relay triggered",
            rawDetail = "Trip state: ${if (!isTapOut) "OPEN @ ${validatorStation.code}" else "CLOSED"} | Balance ${formatCents(passenger.balanceCents)} -> ${formatCents(newBalance)}",
            passed = true
        )

        return@withLock finalizeOutcome(
            decision = GateDecision.APPROVED,
            payload = payload,
            medium = medium,
            direction = direction,
            validatorStation = validatorStation,
            fareChargedCents = fareToCharge,
            balanceAfterCents = newBalance,
            reason = if (!isTapOut) {
                "Entry gate opened at ${validatorStation.name} (Zone ${validatorStation.zone})."
            } else {
                "Exit gate opened at ${validatorStation.name}. Fare deducted: ${formatCents(fareToCharge)}."
            },
            rawInput = rawInput,
            traceSteps = traceSteps,
            nowMs = nowMs,
            routeLabelOverride = routeLabel
        )
    }

    private suspend fun finalizeOutcome(
        decision: GateDecision,
        payload: FarePassPayload,
        medium: TransportMedium,
        direction: TripDirection,
        validatorStation: StationEntity,
        fareChargedCents: Long,
        balanceAfterCents: Long,
        reason: String,
        rawInput: String,
        traceSteps: List<ProtocolTraceStep>,
        nowMs: Long,
        routeLabelOverride: String? = null
    ): ValidationOutcome {
        val routeLabel = routeLabelOverride ?: "${validatorStation.name} (Zone ${validatorStation.zone})"
        val compactTrace = traceSteps.joinToString(" | ") { "${it.stage}: ${it.summary}" }
        dao.insertTransaction(
            TransactionEntity(
                ticketId = payload.ticketId,
                userId = payload.userId,
                passengerName = payload.passengerName,
                medium = medium.name,
                direction = direction.name,
                stationCode = validatorStation.code,
                routeDescription = routeLabel,
                originZone = payload.originZone,
                destinationZone = validatorStation.zone,
                amountCents = fareChargedCents,
                balanceAfterCents = balanceAfterCents,
                status = decision.name,
                nonce = payload.nonce,
                rawProtocolTrace = compactTrace,
                timestampMs = nowMs
            )
        )
        val outcome = ValidationOutcome(
            decision = decision,
            passengerName = payload.passengerName,
            userId = payload.userId,
            medium = medium,
            direction = direction,
            stationCode = validatorStation.code,
            routeLabel = routeLabel,
            fareChargedCents = fareChargedCents,
            balanceAfterCents = balanceAfterCents,
            reason = reason,
            timestampMs = nowMs,
            payload = payload,
            rawInput = rawInput,
            protocolSteps = traceSteps
        )
        _lastValidationOutcome.value = outcome
        return outcome
    }
}
