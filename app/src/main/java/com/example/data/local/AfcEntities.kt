package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "user_accounts")
data class UserAccountEntity(
    @PrimaryKey val userId: String,
    val displayName: String,
    val universityId: String,
    val role: String,
    val cardUid: String,
    val balanceCents: Long,
    val homeZone: Int,
    val activeTripStationCode: String?,
    val activeTripZone: Int?,
    val activeTripStartedAtMs: Long?
)

@Entity(tableName = "fare_rule_config")
data class FareRuleConfigEntity(
    @PrimaryKey val id: Int = 1,
    val fareMode: String,
    val flatFareCents: Long,
    val baseZoneFareCents: Long,
    val perExtraZoneCents: Long,
    val perStopCents: Long,
    val minBalanceRequiredCents: Long,
    val qrValiditySeconds: Int
)

@Entity(tableName = "transit_stations")
data class StationEntity(
    @PrimaryKey val code: String,
    val name: String,
    val zone: Int,
    val stopIndex: Int,
    val lineName: String
)

@Entity(tableName = "afc_transactions")
data class TransactionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val ticketId: String,
    val userId: String,
    val passengerName: String,
    val medium: String,
    val direction: String,
    val stationCode: String,
    val routeDescription: String,
    val originZone: Int,
    val destinationZone: Int,
    val amountCents: Long,
    val balanceAfterCents: Long,
    val status: String,
    val nonce: String,
    val rawProtocolTrace: String,
    val timestampMs: Long
)

@Entity(tableName = "used_nonces")
data class UsedNonceEntity(
    @PrimaryKey val nonce: String,
    val usedAtMs: Long
)
