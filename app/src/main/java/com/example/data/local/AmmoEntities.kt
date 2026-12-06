package com.example.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.data.model.AmmoMovement
import com.example.data.model.AmmoRow
import com.example.data.model.AmmoSheet

@Entity(tableName = "ammo_sheets")
data class AmmoSheetEntity(
    @PrimaryKey val id: String,
    val title: String,
    val category: String,
    val sortOrder: Long,
    val createdAtMillis: Long,
    val updatedAtMillis: Long
) {
    fun toDomain() = AmmoSheet(
        id = id,
        title = title,
        category = category,
        sortOrder = sortOrder,
        createdAtMillis = createdAtMillis,
        updatedAtMillis = updatedAtMillis
    )
}

@Entity(
    tableName = "ammo_rows",
    foreignKeys = [
        ForeignKey(
            entity = AmmoSheetEntity::class,
            parentColumns = ["id"],
            childColumns = ["sheetId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("sheetId")]
)
data class AmmoRowEntity(
    @PrimaryKey val id: String,
    val sheetId: String,
    val ammoName: String,
    val ammoType: String,
    val fireUnit: String,
    val openingBalance: Long,
    val receivedCount: Long,
    val issuedCount: Long,
    val specialistAmmo: Long,
    val trainingAmmo: Long,
    val combatPrepAmmo: Long,
    val missileAmmo: Long,
    val notes: String,
    val imageBase64: String?,
    val rowOrder: Long,
    val createdAtMillis: Long,
    val updatedAtMillis: Long
) {
    fun toDomain() = AmmoRow(
        id = id,
        sheetId = sheetId,
        ammoName = ammoName,
        ammoType = ammoType,
        fireUnit = fireUnit,
        openingBalance = openingBalance,
        receivedCount = receivedCount,
        issuedCount = issuedCount,
        specialistAmmo = specialistAmmo,
        trainingAmmo = trainingAmmo,
        combatPrepAmmo = combatPrepAmmo,
        missileAmmo = missileAmmo,
        notes = notes,
        imageBase64 = imageBase64,
        rowOrder = rowOrder,
        createdAtMillis = createdAtMillis,
        updatedAtMillis = updatedAtMillis
    )
}

@Entity(tableName = "ammo_movements")
data class AmmoMovementEntity(
    @PrimaryKey val id: String,
    val sheetId: String,
    val rowId: String,
    val ammoName: String,
    val movementType: String,
    val quantity: Long,
    val note: String,
    val createdAtMillis: Long
) {
    fun toDomain() = AmmoMovement(
        id = id,
        sheetId = sheetId,
        rowId = rowId,
        ammoName = ammoName,
        movementType = movementType,
        quantity = quantity,
        note = note,
        createdAtMillis = createdAtMillis
    )
}
