package com.example.domain

import kotlinx.serialization.Serializable

enum class UserRole(val label: String) {
    PASSENGER("Passenger"),
    VALIDATOR("Validator"),
    ADMIN("System Admin")
}

enum class FareMode(val label: String, val description: String) {
    FLAT("Flat Fare", "Fixed fare per boarding regardless of distance or zones."),
    ZONE_BASED("Zone-Based", "Entry hold + zone differential surcharge calculated on Tap-Out."),
    DISTANCE_TIER("Per-Stop Tier", "Base boarding fare + per-station distance step on Tap-Out.")
}

enum class TransportMedium(val label: String) {
    QR("Dynamic QR"),
    NFC_HCE("NFC HCE Card"),
    NFC_TAG("NFC Smart Tag")
}

enum class GateDecision(val title: String, val isApproved: Boolean) {
    APPROVED("GATE OPEN", true),
    DECLINED_INSUFFICIENT_FUNDS("INSUFFICIENT BALANCE", false),
    DECLINED_EXPIRED("PASS EXPIRED", false),
    DECLINED_INVALID_SIGNATURE("INVALID SIGNATURE", false),
    DECLINED_REPLAY_NONCE("REPLAY DETECTED", false),
    DECLINED_MALFORMED("MALFORMED PAYLOAD", false)
}

enum class TripDirection(val label: String) {
    TAP_IN("TAP-IN"),
    TAP_OUT("TAP-OUT"),
    TOP_UP("TOP-UP")
}

@Serializable
data class FarePassPayload(
    val ticketId: String,
    val userId: String,
    val cardUid: String,
    val passengerName: String,
    val role: String,
    val originZone: Int,
    val stationCode: String,
    val issuedAtEpochSec: Long,
    val expiresAtEpochSec: Long,
    val nonce: String,
    val hmacSignature: String
)

data class ProtocolTraceStep(
    val stage: String,
    val summary: String,
    val rawDetail: String,
    val passed: Boolean
)

data class ValidationOutcome(
    val decision: GateDecision,
    val passengerName: String,
    val userId: String,
    val medium: TransportMedium,
    val direction: TripDirection,
    val stationCode: String,
    val routeLabel: String,
    val fareChargedCents: Long,
    val balanceAfterCents: Long,
    val reason: String,
    val timestampMs: Long,
    val payload: FarePassPayload?,
    val rawInput: String,
    val protocolSteps: List<ProtocolTraceStep>
)

fun formatCents(cents: Long): String {
    val absVal = kotlin.math.abs(cents)
    val dollars = absVal / 100
    val rem = absVal % 100
    val prefix = if (cents < 0) "-" else ""
    return "$prefix$$dollars.${rem.toString().padStart(2, '0')}"
}
