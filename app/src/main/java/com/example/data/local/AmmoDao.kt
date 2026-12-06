package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface AmmoDao {
    @Query("SELECT * FROM ammo_sheets ORDER BY sortOrder ASC, createdAtMillis ASC")
    fun observeSheets(): Flow<List<AmmoSheetEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSheet(sheet: AmmoSheetEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSheets(sheets: List<AmmoSheetEntity>)

    @Query("UPDATE ammo_sheets SET title = :title, category = :category, updatedAtMillis = :updatedAt WHERE id = :sheetId")
    suspend fun updateSheet(sheetId: String, title: String, category: String, updatedAt: Long)

    @Query("DELETE FROM ammo_sheets WHERE id = :sheetId")
    suspend fun deleteSheetById(sheetId: String)

    @Query("SELECT * FROM ammo_rows WHERE sheetId = :sheetId ORDER BY rowOrder ASC, createdAtMillis ASC")
    fun observeRows(sheetId: String): Flow<List<AmmoRowEntity>>

    @Query("SELECT * FROM ammo_rows WHERE id = :rowId LIMIT 1")
    suspend fun getRowById(rowId: String): AmmoRowEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRow(row: AmmoRowEntity)

    @Update
    suspend fun updateRow(row: AmmoRowEntity)

    @Query("DELETE FROM ammo_rows WHERE id = :rowId AND sheetId = :sheetId")
    suspend fun deleteRowById(sheetId: String, rowId: String)

    @Query("SELECT * FROM ammo_movements ORDER BY createdAtMillis DESC LIMIT 200")
    fun observeMovements(): Flow<List<AmmoMovementEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMovement(movement: AmmoMovementEntity)

    @Query("UPDATE ammo_rows SET receivedCount = receivedCount + :delta, updatedAtMillis = :updatedAt WHERE id = :rowId")
    suspend fun incrementReceived(rowId: String, delta: Long, updatedAt: Long)

    @Query("UPDATE ammo_rows SET issuedCount = issuedCount + :delta, updatedAtMillis = :updatedAt WHERE id = :rowId")
    suspend fun incrementIssued(rowId: String, delta: Long, updatedAt: Long)

    @Transaction
    suspend fun applyMovementAndLog(
        rowId: String,
        isIncoming: Boolean,
        delta: Long,
        updatedAt: Long,
        movement: AmmoMovementEntity
    ) {
        if (isIncoming) {
            incrementReceived(rowId, delta, updatedAt)
        } else {
            incrementIssued(rowId, delta, updatedAt)
        }
        insertMovement(movement)
    }
}
