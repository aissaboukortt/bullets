package com.example.data.model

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

data class AmmoSheet(
    val id: String = "",
    val title: String = "",
    val category: String = SheetCategory.CUSTOM.name,
    val sortOrder: Long = 0L,
    val createdAtMillis: Long = 0L,
    val updatedAtMillis: Long = 0L
) {
    val parsedCategory: SheetCategory
        get() = SheetCategory.fromRaw(category)
}

data class AmmoRow(
    val id: String = "",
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
    val createdAtMillis: Long = 0L,
    val updatedAtMillis: Long = 0L
) {
    val currentStock: Long
        get() = openingBalance + receivedCount - issuedCount
}

data class AmmoMovement(
    val id: String = "",
    val sheetId: String = "",
    val rowId: String = "",
    val ammoName: String = "",
    val movementType: String = MovementType.INCOMING.name,
    val quantity: Long = 0L,
    val note: String = "",
    val createdAtMillis: Long = 0L
) {
    val parsedType: MovementType
        get() = MovementType.fromRaw(movementType)
}

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}
