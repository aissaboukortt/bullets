package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class SheetCategory {
    FIRE_UNIT,
    MISSILES,
    GRENADES,
    TANK_AMMO,
    ARTILLERY,
    MINES,
    CUSTOM;

    companion object {
        fun fromRaw(raw: String?): SheetCategory =
            entries.firstOrNull { it.name == raw } ?: CUSTOM
    }
}

enum class MovementType {
    INCOMING,
    OUTGOING;

    companion object {
        fun fromRaw(raw: String?): MovementType =
            entries.firstOrNull { it.name == raw } ?: INCOMING
    }
}

@Keep
@IgnoreExtraProperties
data class AmmoSheet(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val category: String = SheetCategory.CUSTOM.name,
    val sortOrder: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val parsedCategory: SheetCategory
        get() = SheetCategory.fromRaw(category)
}

@Keep
@IgnoreExtraProperties
data class AmmoRow(
    @DocumentId val id: String = "",
    val userId: String = "",
    val sheetId: String = "",
    val ammoName: String = "",
    val ammoType: String = "",
    val fireUnit: String = "",
    val openingBalance: Long = 0L,
    val receivedCount: Long = 0L,
    val issuedCount: Long = 0L,
    val specialistAmmo: Long = 0L,
    val trainingAmmo: Long = 0L,
    val combatPrepAmmo: Long = 0L,
    val missileAmmo: Long = 0L,
    val notes: String = "",
    val imageBase64: String? = null,
    val rowOrder: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val currentStock: Long
        get() = openingBalance + receivedCount - issuedCount
}

@Keep
@IgnoreExtraProperties
data class AmmoMovement(
    @DocumentId val id: String = "",
    val userId: String = "",
    val sheetId: String = "",
    val rowId: String = "",
    val ammoName: String = "",
    val movementType: String = MovementType.INCOMING.name,
    val quantity: Long = 0L,
    val note: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    val parsedType: MovementType
        get() = MovementType.fromRaw(movementType)
}

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}
