package com.example.ui.ledger

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.AmmoMovement
import com.example.data.model.AmmoRow
import com.example.data.model.AmmoSheet
import com.example.data.model.MovementType
import com.example.data.model.SheetCategory
import com.example.data.model.UiState
import com.example.data.repository.AmmoRepository
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class LedgerViewModel(
    private val repository: AmmoRepository,
    private val currentUserId: String
) : ViewModel() {

    private val _selectedSheetId = MutableStateFlow<String?>(null)
    val selectedSheetId: StateFlow<String?> = _selectedSheetId.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _snackbarMessage = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val snackbarMessage = _snackbarMessage.asSharedFlow()

    val sheetsState: StateFlow<UiState<List<AmmoSheet>>> = repository.observeSheets(currentUserId)
        .map<List<AmmoSheet>, UiState<List<AmmoSheet>>> { sheets ->
            if (sheets.isNotEmpty()) {
                val currentSel = _selectedSheetId.value
                if (currentSel == null || sheets.none { it.id == currentSel }) {
                    _selectedSheetId.value = sheets.first().id
                }
            } else {
                _selectedSheetId.value = null
            }
            UiState.Success(sheets)
        }
        .catch { error ->
            emit(unwrapFirestoreError(error, "observeSheets"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading
        )

    val rowsState: StateFlow<UiState<List<AmmoRow>>> = _selectedSheetId
        .flatMapLatest { sheetId ->
            if (sheetId.isNullOrBlank()) {
                flowOf(UiState.Success(emptyList()))
            } else {
                repository.observeRows(currentUserId, sheetId)
                    .map<List<AmmoRow>, UiState<List<AmmoRow>>> { UiState.Success(it) }
                    .catch { error -> emit(unwrapFirestoreError(error, "observeRows")) }
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading
        )

    val filteredRowsState: StateFlow<UiState<List<AmmoRow>>> = combine(rowsState, _searchQuery) { state, query ->
        when (state) {
            is UiState.Success -> {
                val q = query.trim().lowercase()
                if (q.isEmpty()) {
                    state
                } else {
                    UiState.Success(
                        state.data.filter { row ->
                            row.ammoName.lowercase().contains(q) ||
                                row.ammoType.lowercase().contains(q) ||
                                row.fireUnit.lowercase().contains(q) ||
                                row.notes.lowercase().contains(q)
                        }
                    )
                }
            }
            else -> state
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = UiState.Loading
    )

    val movementsState: StateFlow<UiState<List<AmmoMovement>>> = repository.observeMovements(currentUserId)
        .map<List<AmmoMovement>, UiState<List<AmmoMovement>>> { UiState.Success(it) }
        .catch { error -> emit(unwrapFirestoreError(error, "observeMovements")) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading
        )

    fun selectSheet(sheetId: String) {
        _selectedSheetId.value = sheetId
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun initializeStandardDepot(templates: List<Pair<SheetCategory, String>>) {
        viewModelScope.launch {
            val result = repository.initializeStandardDepotSheets(templates)
            result.onFailure { _snackbarMessage.tryEmit(it.localizedMessage ?: "Error") }
        }
    }

    fun createSheet(title: String, category: SheetCategory) {
        val currentCount = (sheetsState.value as? UiState.Success)?.data?.size?.toLong() ?: 0L
        viewModelScope.launch {
            val result = repository.createSheet(title, category, currentCount)
            result.onSuccess { newId ->
                _selectedSheetId.value = newId
            }.onFailure {
                _snackbarMessage.tryEmit(it.localizedMessage ?: "Error")
            }
        }
    }

    fun renameSheet(sheetId: String, newTitle: String, category: SheetCategory) {
        viewModelScope.launch {
            repository.renameSheet(sheetId, newTitle, category)
                .onFailure { _snackbarMessage.tryEmit(it.localizedMessage ?: "Error") }
        }
    }

    fun deleteSheet(sheetId: String) {
        viewModelScope.launch {
            repository.deleteSheet(sheetId)
                .onFailure { _snackbarMessage.tryEmit(it.localizedMessage ?: "Error") }
        }
    }

    fun addRow(sheetId: String, row: AmmoRow) {
        val nextOrder = (rowsState.value as? UiState.Success)?.data?.size?.toLong() ?: 0L
        viewModelScope.launch {
            repository.addRow(sheetId, row.copy(rowOrder = nextOrder))
                .onFailure { _snackbarMessage.tryEmit(it.localizedMessage ?: "Error") }
        }
    }

    fun updateRowFields(sheetId: String, rowId: String, fields: Map<String, Any>) {
        viewModelScope.launch {
            repository.updateRowFields(sheetId, rowId, fields)
                .onFailure { _snackbarMessage.tryEmit(it.localizedMessage ?: "Error") }
        }
    }

    fun deleteRow(sheetId: String, rowId: String) {
        viewModelScope.launch {
            repository.deleteRow(sheetId, rowId)
                .onFailure { _snackbarMessage.tryEmit(it.localizedMessage ?: "Error") }
        }
    }

    fun recordMovement(
        sheetId: String,
        row: AmmoRow,
        type: MovementType,
        quantity: Long,
        note: String
    ) {
        viewModelScope.launch {
            repository.recordMovement(sheetId, row, type, quantity, note)
                .onFailure { _snackbarMessage.tryEmit(it.localizedMessage ?: "Error") }
        }
    }

    private fun unwrapFirestoreError(error: Throwable, opName: String): UiState.Error {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val rootError = firestoreError ?: error
        Log.w(TAG, "Error in $opName", rootError)
        return UiState.Error(rootError.localizedMessage ?: "Firestore operation failed")
    }

    private companion object {
        const val TAG = "LedgerVM"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
