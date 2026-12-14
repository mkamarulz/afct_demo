package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface AfcDao {
    @Query("SELECT * FROM user_accounts ORDER BY role ASC, displayName ASC")
    fun observeAllUsers(): Flow<List<UserAccountEntity>>

    @Query("SELECT * FROM user_accounts WHERE userId = :userId LIMIT 1")
    suspend fun getUserById(userId: String): UserAccountEntity?

    @Query("SELECT * FROM user_accounts WHERE cardUid = :cardUid LIMIT 1")
    suspend fun getUserByCardUid(cardUid: String): UserAccountEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertUsers(users: List<UserAccountEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertUser(user: UserAccountEntity)

    @Query("DELETE FROM user_accounts")
    suspend fun clearUsers()

    @Query("SELECT * FROM fare_rule_config WHERE id = 1 LIMIT 1")
    fun observeFareRules(): Flow<FareRuleConfigEntity?>

    @Query("SELECT * FROM fare_rule_config WHERE id = 1 LIMIT 1")
    suspend fun getFareRules(): FareRuleConfigEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertFareRules(config: FareRuleConfigEntity)

    @Query("SELECT * FROM transit_stations ORDER BY stopIndex ASC")
    fun observeStations(): Flow<List<StationEntity>>

    @Query("SELECT * FROM transit_stations ORDER BY stopIndex ASC")
    suspend fun getStationsList(): List<StationEntity>

    @Query("SELECT * FROM transit_stations WHERE code = :code LIMIT 1")
    suspend fun getStationByCode(code: String): StationEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertStations(stations: List<StationEntity>)

    @Query("SELECT * FROM afc_transactions ORDER BY timestampMs DESC, id DESC")
    fun observeAllTransactions(): Flow<List<TransactionEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTransaction(tx: TransactionEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTransactions(txs: List<TransactionEntity>)

    @Query("DELETE FROM afc_transactions")
    suspend fun clearTransactions()

    @Query("SELECT EXISTS(SELECT 1 FROM used_nonces WHERE nonce = :nonce)")
    suspend fun isNonceUsed(nonce: String): Boolean

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun recordUsedNonce(entry: UsedNonceEntity)

    @Query("DELETE FROM used_nonces")
    suspend fun clearUsedNonces()
}
