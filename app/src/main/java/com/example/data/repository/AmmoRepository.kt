package com.example.data.repository

import android.content.Context
import com.example.data.local.AmmoDao
import com.example.data.local.AmmoDatabase
import com.example.data.local.AmmoMovementEntity
import com.example.data.local.AmmoRowEntity
import com.example.data.local.AmmoSheetEntity
import com.example.data.model.AmmoMovement
import com.example.data.model.AmmoRow
import com.example.data.model.AmmoSheet
import com.example.data.model.MovementType
import com.example.data.model.SheetCategory
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class AmmoRepository(private val dao: AmmoDao) {

    constructor(context: Context) : this(AmmoDatabase.getInstance(context).ammoDao())

    fun observeSheets(): Flow<List<AmmoSheet>> =
        dao.observeSheets().map { list -> list.map { it.toDomain() } }

    fun observeRows(sheetId: String): Flow<List<AmmoRow>> =
        dao.observeRows(sheetId).map { list -> list.map { it.toDomain() } }

    fun observeMovements(): Flow<List<AmmoMovement>> =
        dao.observeMovements().map { list -> list.map { it.toDomain() } }

    suspend fun createSheet(
        title: String,
        category: SheetCategory,
        sortOrder: Long
    ): Result<String> = try {
        val cleanTitle = title.trim().take(80)
        require(cleanTitle.isNotEmpty()) { "Sheet title cannot be empty" }
        val id = UUID.randomUUID().toString()
        val now = System.currentTimeMillis()
        dao.insertSheet(
            AmmoSheetEntity(
                id = id,
                title = cleanTitle,
                category = category.name,
                sortOrder = sortOrder.coerceIn(0L, 10_000L),
                createdAtMillis = now,
                updatedAtMillis = now
            )
        )
        Result.success(id)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun initializeStandardDepotSheets(
        templates: List<Pair<SheetCategory, String>>
    ): Result<Unit> = try {
        val now = System.currentTimeMillis()
        val entities = templates.mapIndexed { index, (category, title) ->
            AmmoSheetEntity(
                id = UUID.randomUUID().toString(),
                title = title.trim().take(80),
                category = category.name,
                sortOrder = index.toLong(),
                createdAtMillis = now + index,
                updatedAtMillis = now + index
            )
        }
        dao.insertSheets(entities)
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun renameSheet(
        sheetId: String,
        newTitle: String,
        category: SheetCategory
    ): Result<Unit> = try {
        require(sheetId.isNotBlank()) { "Sheet ID cannot be blank" }
        val cleanTitle = newTitle.trim().take(80)
        require(cleanTitle.isNotEmpty()) { "Sheet title cannot be empty" }
        dao.updateSheet(sheetId, cleanTitle, category.name, System.currentTimeMillis())
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun deleteSheet(sheetId: String): Result<Unit> = try {
        require(sheetId.isNotBlank()) { "Sheet ID cannot be blank" }
        dao.deleteSheetById(sheetId)
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun addRow(sheetId: String, row: AmmoRow): Result<String> = try {
        require(sheetId.isNotBlank()) { "Sheet ID cannot be blank" }
        val cleanName = row.ammoName.trim().take(120)
        require(cleanName.isNotEmpty()) { "Ammunition name cannot be empty" }
        val id = UUID.randomUUID().toString()
        val now = System.currentTimeMillis()
        dao.insertRow(
            AmmoRowEntity(
                id = id,
                sheetId = sheetId,
                ammoName = cleanName,
                ammoType = row.ammoType.trim().take(80),
                fireUnit = row.fireUnit.trim().take(80),
                openingBalance = row.openingBalance.coerceIn(0L, MAX_COUNT),
                receivedCount = row.receivedCount.coerceIn(0L, MAX_COUNT),
                issuedCount = row.issuedCount.coerceIn(0L, MAX_COUNT),
                specialistAmmo = row.specialistAmmo.coerceIn(0L, MAX_COUNT),
                trainingAmmo = row.trainingAmmo.coerceIn(0L, MAX_COUNT),
                combatPrepAmmo = row.combatPrepAmmo.coerceIn(0L, MAX_COUNT),
                missileAmmo = row.missileAmmo.coerceIn(0L, MAX_COUNT),
                notes = row.notes.trim().take(250),
                imageBase64 = row.imageBase64?.takeIf { it.isNotBlank() }?.take(120_000),
                rowOrder = row.rowOrder.coerceIn(0L, 100_000L),
                createdAtMillis = now,
                updatedAtMillis = now
            )
        )
        Result.success(id)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun updateRowFields(
        sheetId: String,
        rowId: String,
        fields: Map<String, Any>
    ): Result<Unit> = try {
        require(sheetId.isNotBlank() && rowId.isNotBlank()) { "Sheet and Row IDs required" }
        val current = dao.getRowById(rowId)
            ?: throw IllegalStateException("Row not found: $rowId")

        var updated = current.copy(updatedAtMillis = System.currentTimeMillis())
        for ((k, v) in fields) {
            updated = when (k) {
                "ammoName" -> {
                    val s = (v as? String)?.trim()?.take(120).orEmpty()
                    require(s.isNotEmpty()) { "Ammunition name cannot be empty" }
                    updated.copy(ammoName = s)
                }
                "ammoType" -> updated.copy(ammoType = (v as? String)?.trim()?.take(80).orEmpty())
                "fireUnit" -> updated.copy(fireUnit = (v as? String)?.trim()?.take(80).orEmpty())
                "notes" -> updated.copy(notes = (v as? String)?.trim()?.take(250).orEmpty())
                "imageBase64" -> {
                    val img = (v as? String)?.takeIf { it.isNotBlank() }?.take(120_000)
                    updated.copy(imageBase64 = img)
                }
                "openingBalance" -> updated.copy(openingBalance = numVal(v))
                "receivedCount" -> updated.copy(receivedCount = numVal(v))
                "issuedCount" -> updated.copy(issuedCount = numVal(v))
                "specialistAmmo" -> updated.copy(specialistAmmo = numVal(v))
                "trainingAmmo" -> updated.copy(trainingAmmo = numVal(v))
                "combatPrepAmmo" -> updated.copy(combatPrepAmmo = numVal(v))
                "missileAmmo" -> updated.copy(missileAmmo = numVal(v))
                "rowOrder" -> updated.copy(
                    rowOrder = (v as? Number)?.toLong()?.coerceIn(0L, 100_000L) ?: updated.rowOrder
                )
                else -> updated
            }
        }
        dao.updateRow(updated)
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun deleteRow(sheetId: String, rowId: String): Result<Unit> = try {
        require(sheetId.isNotBlank() && rowId.isNotBlank()) { "IDs must not be blank" }
        dao.deleteRowById(sheetId, rowId)
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun recordMovement(
        sheetId: String,
        row: AmmoRow,
        movementType: MovementType,
        quantity: Long,
        note: String
    ): Result<Unit> = try {
        require(sheetId.isNotBlank() && row.id.isNotBlank()) { "Sheet and Row IDs required" }
        val safeQty = quantity.coerceIn(1L, MAX_COUNT)
        val now = System.currentTimeMillis()
        val movement = AmmoMovementEntity(
            id = UUID.randomUUID().toString(),
            sheetId = sheetId,
            rowId = row.id,
            ammoName = row.ammoName.trim().take(120),
            movementType = movementType.name,
            quantity = safeQty,
            note = note.trim().take(200),
            createdAtMillis = now
        )
        dao.applyMovementAndLog(
            rowId = row.id,
            isIncoming = movementType == MovementType.INCOMING,
            delta = safeQty,
            updatedAt = now,
            movement = movement
        )
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    private fun numVal(v: Any): Long =
        (v as? Number)?.toLong()?.coerceIn(0L, MAX_COUNT) ?: 0L

    companion object {
        const val MAX_COUNT = 999_999_999L
    }
}
