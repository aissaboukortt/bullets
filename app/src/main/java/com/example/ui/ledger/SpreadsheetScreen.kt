package com.example.ui.ledger

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.GridOn
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.data.model.AmmoRow
import com.example.data.model.AmmoSheet
import com.example.data.model.SheetCategory
import com.example.data.model.UiState
import com.example.i18n.LocalAppStrings
import com.example.ui.theme.IncomingGreenDark
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.OutgoingAmberDark
import com.example.util.ImageUtils
import kotlinx.coroutines.launch

private data class CellEditRequest(
    val row: AmmoRow,
    val fieldKey: String,
    val columnTitle: String,
    val initialValue: String,
    val isNumeric: Boolean,
    val allowEmpty: Boolean = true
)

@Composable
fun SpreadsheetScreen(
    sheetsState: UiState<List<AmmoSheet>>,
    rowsState: UiState<List<AmmoRow>>,
    selectedSheetId: String?,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    onSelectSheet: (String) -> Unit,
    onInitStandardSheets: () -> Unit,
    onCreateSheet: (String, SheetCategory) -> Unit,
    onRenameSheet: (String, String, SheetCategory) -> Unit,
    onDeleteSheet: (String) -> Unit,
    onAddRow: (String, AmmoRow) -> Unit,
    onUpdateRowFields: (String, String, Map<String, Any>) -> Unit,
    onDeleteRow: (String, String) -> Unit,
    onRecordMovement: (String, AmmoRow, com.example.data.model.MovementType, Long, String) -> Unit
) {
    val strings = LocalAppStrings.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var showCreateSheetDialog by remember { mutableStateOf(false) }
    var sheetToRename by remember { mutableStateOf<AmmoSheet?>(null) }
    var sheetToDelete by remember { mutableStateOf<AmmoSheet?>(null) }
    var showAddRowDialog by remember { mutableStateOf(false) }
    var rowToEdit by remember { mutableStateOf<AmmoRow?>(null) }
    var rowToDelete by remember { mutableStateOf<AmmoRow?>(null) }
    var rowForMovement by remember { mutableStateOf<AmmoRow?>(null) }
    var cellEditRequest by remember { mutableStateOf<CellEditRequest?>(null) }
    var photoPreviewRow by remember { mutableStateOf<AmmoRow?>(null) }
    var pendingPhotoTargetRow by remember { mutableStateOf<AmmoRow?>(null) }

    val quickPhotoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        val target = pendingPhotoTargetRow
        val sheetId = selectedSheetId
        if (uri != null && target != null && !sheetId.isNullOrBlank()) {
            scope.launch {
                val base64 = ImageUtils.encodeUriToBase64(context, uri)
                if (base64 != null) {
                    onUpdateRowFields(sheetId, target.id, mapOf("imageBase64" to base64))
                }
            }
        }
        pendingPhotoTargetRow = null
    }

    Box(modifier = Modifier.fillMaxSize()) {
        when (sheetsState) {
            is UiState.Loading -> {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    CircularProgressIndicator()
                    Spacer(Modifier.height(12.dp))
                    Text(strings.loadingData, style = MaterialTheme.typography.bodyMedium)
                }
            }
            is UiState.Error -> {
                ErrorStateCard(message = sheetsState.message)
            }
            is UiState.Success -> {
                val sheets = sheetsState.data
                val activeSheet = sheets.firstOrNull { it.id == selectedSheetId } ?: sheets.firstOrNull()

                if (sheets.isEmpty()) {
                    EmptyDepotOnboarding(
                        onInitStandardSheets = onInitStandardSheets,
                        onCreateCustomSheet = { showCreateSheetDialog = true }
                    )
                } else {
                    val rows = (rowsState as? UiState.Success)?.data ?: emptyList()

                    Column(modifier = Modifier.fillMaxSize()) {
                        // Top KPI Strip for Active Sheet
                        KpiSummaryStrip(rows = rows)

                        // Multi-Sheet Horizontal Tab Strip
                        SheetTabsRow(
                            sheets = sheets,
                            activeSheetId = activeSheet?.id,
                            onSelectSheet = onSelectSheet,
                            onAddSheet = { showCreateSheetDialog = true },
                            onRenameSheet = { sheetToRename = it },
                            onDeleteSheet = { sheetToDelete = it }
                        )

                        // Search & Filter Bar
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = searchQuery,
                                onValueChange = onSearchQueryChange,
                                placeholder = { Text(strings.searchAmmoHint, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                                trailingIcon = {
                                    if (searchQuery.isNotEmpty()) {
                                        IconButton(onClick = { onSearchQueryChange("") }) {
                                            Icon(Icons.Rounded.Close, contentDescription = null)
                                        }
                                    }
                                },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("search_ammo_field")
                            )
                        }

                        // Rows content
                        when (rowsState) {
                            is UiState.Loading -> {
                                Box(
                                    modifier = Modifier.fillMaxSize(),
                                    contentAlignment = Alignment.Center
                                ) {
                                    CircularProgressIndicator()
                                }
                            }
                            is UiState.Error -> {
                                ErrorStateCard(message = rowsState.message)
                            }
                            is UiState.Success -> {
                                if (rows.isEmpty()) {
                                    EmptySheetRowsState(onAddRow = { showAddRowDialog = true })
                                } else {
                                    ExcelSpreadsheetTable(
                                        rows = rows,
                                        onEditRow = { rowToEdit = it },
                                        onRecordMovement = { rowForMovement = it },
                                        onCellClick = { req -> cellEditRequest = req },
                                        onPhotoClick = { row ->
                                            if (row.imageBase64.isNullOrBlank()) {
                                                pendingPhotoTargetRow = row
                                                quickPhotoPicker.launch(
                                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                                )
                                            } else {
                                                photoPreviewRow = row
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }

                    if (activeSheet != null) {
                        FloatingActionButton(
                            onClick = { showAddRowDialog = true },
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(16.dp)
                                .testTag("add_ammo_row_fab")
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = strings.addAmmoRow)
                        }
                    }
                }
            }
        }
    }

    if (showCreateSheetDialog) {
        SheetEditorDialog(
            existingSheet = null,
            onDismiss = { showCreateSheetDialog = false },
            onConfirm = { title, cat ->
                onCreateSheet(title, cat)
                showCreateSheetDialog = false
            }
        )
    }

    sheetToRename?.let { sheet ->
        SheetEditorDialog(
            existingSheet = sheet,
            onDismiss = { sheetToRename = null },
            onConfirm = { title, cat ->
                onRenameSheet(sheet.id, title, cat)
                sheetToRename = null
            }
        )
    }

    sheetToDelete?.let { sheet ->
        AlertDialog(
            onDismissRequest = { sheetToDelete = null },
            title = { Text(strings.deleteSheet) },
            text = { Text("${strings.deleteSheetConfirm}\n(${sheet.title})") },
            confirmButton = {
                Button(onClick = {
                    onDeleteSheet(sheet.id)
                    sheetToDelete = null
                }) { Text(strings.delete) }
            },
            dismissButton = {
                TextButton(onClick = { sheetToDelete = null }) { Text(strings.cancel) }
            }
        )
    }

    if (showAddRowDialog && !selectedSheetId.isNullOrBlank()) {
        AddOrEditRowDialog(
            initialRow = null,
            onDismiss = { showAddRowDialog = false },
            onSave = { newRow ->
                onAddRow(selectedSheetId, newRow)
                showAddRowDialog = false
            }
        )
    }

    rowToEdit?.let { editing ->
        val sId = selectedSheetId ?: ""
        AddOrEditRowDialog(
            initialRow = editing,
            onDismiss = { rowToEdit = null },
            onSave = { updated ->
                onUpdateRowFields(
                    sId,
                    editing.id,
                    buildMap {
                        put("ammoName", updated.ammoName)
                        put("ammoType", updated.ammoType)
                        put("fireUnit", updated.fireUnit)
                        put("openingBalance", updated.openingBalance)
                        put("receivedCount", updated.receivedCount)
                        put("issuedCount", updated.issuedCount)
                        put("specialistAmmo", updated.specialistAmmo)
                        put("trainingAmmo", updated.trainingAmmo)
                        put("combatPrepAmmo", updated.combatPrepAmmo)
                        put("missileAmmo", updated.missileAmmo)
                        put("notes", updated.notes)
                        put("imageBase64", updated.imageBase64 ?: "")
                    }
                )
                rowToEdit = null
            },
            onDelete = {
                rowToEdit = null
                rowToDelete = editing
            }
        )
    }

    rowToDelete?.let { deleting ->
        val sId = selectedSheetId ?: ""
        AlertDialog(
            onDismissRequest = { rowToDelete = null },
            title = { Text(strings.deleteRow) },
            text = { Text("${strings.deleteRowConfirm}\n(${deleting.ammoName})") },
            confirmButton = {
                Button(onClick = {
                    onDeleteRow(sId, deleting.id)
                    rowToDelete = null
                }) { Text(strings.delete) }
            },
            dismissButton = {
                TextButton(onClick = { rowToDelete = null }) { Text(strings.cancel) }
            }
        )
    }

    rowForMovement?.let { target ->
        val sId = selectedSheetId ?: ""
        RecordMovementDialog(
            row = target,
            onDismiss = { rowForMovement = null },
            onConfirm = { type, qty, note ->
                onRecordMovement(sId, target, type, qty, note)
                rowForMovement = null
            }
        )
    }

    cellEditRequest?.let { req ->
        val sId = selectedSheetId ?: ""
        QuickCellEditDialog(
            columnTitle = req.columnTitle,
            initialValue = req.initialValue,
            isNumeric = req.isNumeric,
            allowEmpty = req.allowEmpty,
            onDismiss = { cellEditRequest = null },
            onConfirm = { newVal ->
                val valueToSave: Any = if (req.isNumeric) newVal.toLongOrNull() ?: 0L else newVal
                onUpdateRowFields(sId, req.row.id, mapOf(req.fieldKey to valueToSave))
                cellEditRequest = null
            }
        )
    }

    photoPreviewRow?.let { target ->
        val sId = selectedSheetId ?: ""
        PhotoPreviewDialog(
            ammoName = target.ammoName,
            imageBase64 = target.imageBase64.orEmpty(),
            onDismiss = { photoPreviewRow = null },
            onReplacePhoto = {
                photoPreviewRow = null
                pendingPhotoTargetRow = target
                quickPhotoPicker.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
            },
            onRemovePhoto = {
                onUpdateRowFields(sId, target.id, mapOf("imageBase64" to ""))
                photoPreviewRow = null
            }
        )
    }
}

@Composable
private fun KpiSummaryStrip(rows: List<AmmoRow>) {
    val strings = LocalAppStrings.current
    val totalCurrent = remember(rows) { rows.sumOf { it.currentStock } }
    val totalReceived = remember(rows) { rows.sumOf { it.receivedCount } }
    val totalIssued = remember(rows) { rows.sumOf { it.issuedCount } }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        KpiCard(
            label = strings.totalCurrentStock,
            value = totalCurrent.toString(),
            accentColor = MaterialTheme.colorScheme.primary,
            modifier = Modifier.weight(1f)
        )
        KpiCard(
            label = strings.totalReceived,
            value = "+$totalReceived",
            accentColor = IncomingGreenDark,
            modifier = Modifier.weight(1f)
        )
        KpiCard(
            label = strings.totalIssued,
            value = "-$totalIssued",
            accentColor = OutgoingAmberDark,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun KpiCard(
    label: String,
    value: String,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        tonalElevation = 1.dp
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold,
                color = accentColor,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun SheetTabsRow(
    sheets: List<AmmoSheet>,
    activeSheetId: String?,
    onSelectSheet: (String) -> Unit,
    onAddSheet: () -> Unit,
    onRenameSheet: (AmmoSheet) -> Unit,
    onDeleteSheet: (AmmoSheet) -> Unit
) {
    val strings = LocalAppStrings.current
    LazyRow(
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        items(sheets, key = { it.id }) { sheet ->
            val selected = sheet.id == activeSheetId
            var menuExpanded by remember { mutableStateOf(false) }

            Box {
                FilterChip(
                    selected = selected,
                    onClick = { onSelectSheet(sheet.id) },
                    label = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(sheet.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (selected) {
                                Spacer(Modifier.width(4.dp))
                                Icon(
                                    imageVector = Icons.Rounded.MoreVert,
                                    contentDescription = null,
                                    modifier = Modifier
                                        .size(16.dp)
                                        .clickable { menuExpanded = true }
                                )
                            }
                        }
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                    ),
                    modifier = Modifier.testTag("sheet_tab_${sheet.id}")
                )
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false }
                ) {
                    DropdownMenuItem(
                        text = { Text(strings.renameSheet) },
                        leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null) },
                        onClick = {
                            menuExpanded = false
                            onRenameSheet(sheet)
                        }
                    )
                    DropdownMenuItem(
                        text = { Text(strings.deleteSheet, color = MaterialTheme.colorScheme.error) },
                        leadingIcon = {
                            Icon(
                                Icons.Rounded.Delete,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error
                            )
                        },
                        onClick = {
                            menuExpanded = false
                            onDeleteSheet(sheet)
                        }
                    )
                }
            }
        }

        item {
            OutlinedButton(
                onClick = onAddSheet,
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                modifier = Modifier
                    .height(34.dp)
                    .testTag("add_sheet_button")
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(strings.addSheet, style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}

private object GridWidths {
    val Index: Dp = 44.dp
    val NameAndPhoto: Dp = 220.dp
    val FireUnit: Dp = 132.dp
    val NumberCol: Dp = 104.dp
    val Notes: Dp = 160.dp
    val Actions: Dp = 96.dp
}

@Composable
private fun ExcelSpreadsheetTable(
    rows: List<AmmoRow>,
    onEditRow: (AmmoRow) -> Unit,
    onRecordMovement: (AmmoRow) -> Unit,
    onCellClick: (CellEditRequest) -> Unit,
    onPhotoClick: (AmmoRow) -> Unit
) {
    val strings = LocalAppStrings.current
    val horizontalScrollState = rememberScrollState()
    val borderColor = MaterialTheme.colorScheme.outlineVariant

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 8.dp)
            .border(1.dp, borderColor, RoundedCornerShape(14.dp))
            .clip(RoundedCornerShape(14.dp))
    ) {
        // Sticky Header Row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(horizontalScrollState)
                .background(MaterialTheme.colorScheme.surfaceContainerHighest)
        ) {
            HeaderCell(strings.colIndex, GridWidths.Index, borderColor)
            HeaderCell(strings.colAmmoNameAndType, GridWidths.NameAndPhoto, borderColor)
            HeaderCell(strings.colFireUnit, GridWidths.FireUnit, borderColor)
            HeaderCell(strings.colOpening, GridWidths.NumberCol, borderColor)
            HeaderCell(strings.colReceived, GridWidths.NumberCol, borderColor, IncomingGreenDark)
            HeaderCell(strings.colIssued, GridWidths.NumberCol, borderColor, OutgoingAmberDark)
            HeaderCell(strings.colCurrentStock, GridWidths.NumberCol, borderColor, MaterialTheme.colorScheme.primary)
            HeaderCell(strings.colSpecialistAmmo, GridWidths.NumberCol, borderColor)
            HeaderCell(strings.colTrainingAmmo, GridWidths.NumberCol, borderColor)
            HeaderCell(strings.colCombatPrepAmmo, GridWidths.NumberCol, borderColor)
            HeaderCell(strings.colMissileAmmo, GridWidths.NumberCol, borderColor)
            HeaderCell(strings.colNotes, GridWidths.Notes, borderColor)
            HeaderCell(strings.colActions, GridWidths.Actions, borderColor)
        }

        HorizontalDivider(color = borderColor, thickness = 1.dp)

        // Data Rows
        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(bottom = 4.dp)
        ) {
            itemsIndexed(rows, key = { _, r -> r.id }) { index, row ->
                val rowBg = if (index % 2 == 0) {
                    MaterialTheme.colorScheme.surfaceContainerLowest
                } else {
                    MaterialTheme.colorScheme.surfaceContainerLow
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(horizontalScrollState)
                        .background(rowBg),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // # Index
                    DataCell(
                        text = (index + 1).toString(),
                        width = GridWidths.Index,
                        borderColor = borderColor,
                        isMono = true,
                        onClick = { onEditRow(row) }
                    )

                    // Ammo Name + Type + Inserted Photo Thumbnail
                    AmmoNamePhotoCell(
                        row = row,
                        width = GridWidths.NameAndPhoto,
                        borderColor = borderColor,
                        onPhotoClick = { onPhotoClick(row) },
                        onTextClick = {
                            onCellClick(
                                CellEditRequest(
                                    row = row,
                                    fieldKey = "ammoName",
                                    columnTitle = strings.ammoNameLabel,
                                    initialValue = row.ammoName,
                                    isNumeric = false,
                                    allowEmpty = false
                                )
                            )
                        }
                    )

                    // Editable Fire Unit
                    DataCell(
                        text = row.fireUnit.ifBlank { "—" },
                        width = GridWidths.FireUnit,
                        borderColor = borderColor,
                        onClick = {
                            onCellClick(
                                CellEditRequest(
                                    row = row,
                                    fieldKey = "fireUnit",
                                    columnTitle = strings.colFireUnit,
                                    initialValue = row.fireUnit,
                                    isNumeric = false
                                )
                            )
                        }
                    )

                    // Opening Balance
                    NumericDataCell(
                        value = row.openingBalance,
                        width = GridWidths.NumberCol,
                        borderColor = borderColor,
                        onClick = {
                            onCellClick(
                                CellEditRequest(row, "openingBalance", strings.colOpening, row.openingBalance.toString(), true)
                            )
                        }
                    )

                    // Received (+)
                    NumericDataCell(
                        value = row.receivedCount,
                        width = GridWidths.NumberCol,
                        borderColor = borderColor,
                        textColor = IncomingGreenDark,
                        onClick = {
                            onCellClick(
                                CellEditRequest(row, "receivedCount", strings.colReceived, row.receivedCount.toString(), true)
                            )
                        }
                    )

                    // Issued (-)
                    NumericDataCell(
                        value = row.issuedCount,
                        width = GridWidths.NumberCol,
                        borderColor = borderColor,
                        textColor = OutgoingAmberDark,
                        onClick = {
                            onCellClick(
                                CellEditRequest(row, "issuedCount", strings.colIssued, row.issuedCount.toString(), true)
                            )
                        }
                    )

                    // Calculated Current Stock (Read-only auto-sum)
                    Box(
                        modifier = Modifier
                            .width(GridWidths.NumberCol)
                            .height(54.dp)
                            .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f))
                            .border(0.5.dp, borderColor)
                            .clickable { onRecordMovement(row) }
                            .padding(horizontal = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = row.currentStock.toString(),
                            style = MaterialTheme.typography.titleSmall,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            color = if (row.currentStock < 0) MaterialTheme.colorScheme.error
                            else MaterialTheme.colorScheme.primary,
                            maxLines = 1
                        )
                    }

                    // Specialist Ammo
                    NumericDataCell(
                        value = row.specialistAmmo,
                        width = GridWidths.NumberCol,
                        borderColor = borderColor,
                        onClick = {
                            onCellClick(
                                CellEditRequest(row, "specialistAmmo", strings.colSpecialistAmmo, row.specialistAmmo.toString(), true)
                            )
                        }
                    )

                    // Training Ammo
                    NumericDataCell(
                        value = row.trainingAmmo,
                        width = GridWidths.NumberCol,
                        borderColor = borderColor,
                        onClick = {
                            onCellClick(
                                CellEditRequest(row, "trainingAmmo", strings.colTrainingAmmo, row.trainingAmmo.toString(), true)
                            )
                        }
                    )

                    // Combat Prep Ammo
                    NumericDataCell(
                        value = row.combatPrepAmmo,
                        width = GridWidths.NumberCol,
                        borderColor = borderColor,
                        onClick = {
                            onCellClick(
                                CellEditRequest(row, "combatPrepAmmo", strings.colCombatPrepAmmo, row.combatPrepAmmo.toString(), true)
                            )
                        }
                    )

                    // Missile Ammo
                    NumericDataCell(
                        value = row.missileAmmo,
                        width = GridWidths.NumberCol,
                        borderColor = borderColor,
                        onClick = {
                            onCellClick(
                                CellEditRequest(row, "missileAmmo", strings.colMissileAmmo, row.missileAmmo.toString(), true)
                            )
                        }
                    )

                    // Notes
                    DataCell(
                        text = row.notes.ifBlank { "—" },
                        width = GridWidths.Notes,
                        borderColor = borderColor,
                        onClick = {
                            onCellClick(
                                CellEditRequest(row, "notes", strings.colNotes, row.notes, false)
                            )
                        }
                    )

                    // Quick Movement + Edit Row actions
                    Row(
                        modifier = Modifier
                            .width(GridWidths.Actions)
                            .height(54.dp)
                            .border(0.5.dp, borderColor),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = { onRecordMovement(row) },
                            modifier = Modifier
                                .size(42.dp)
                                .testTag("move_btn_${row.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SwapVert,
                                contentDescription = strings.recordMovement,
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                        IconButton(
                            onClick = { onEditRow(row) },
                            modifier = Modifier.size(42.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Edit,
                                contentDescription = strings.editAmmoRow,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        // Totals Summary Footer Row
        HorizontalDivider(color = borderColor, thickness = 1.dp)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(horizontalScrollState)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
        ) {
            TotalsCell("Σ", GridWidths.Index, borderColor)
            TotalsCell("${strings.totalsRowLabel} (${rows.size})", GridWidths.NameAndPhoto, borderColor)
            TotalsCell("—", GridWidths.FireUnit, borderColor)
            TotalsCell(rows.sumOf { it.openingBalance }.toString(), GridWidths.NumberCol, borderColor)
            TotalsCell("+${rows.sumOf { it.receivedCount }}", GridWidths.NumberCol, borderColor, IncomingGreenDark)
            TotalsCell("-${rows.sumOf { it.issuedCount }}", GridWidths.NumberCol, borderColor, OutgoingAmberDark)
            TotalsCell(rows.sumOf { it.currentStock }.toString(), GridWidths.NumberCol, borderColor, MaterialTheme.colorScheme.primary)
            TotalsCell(rows.sumOf { it.specialistAmmo }.toString(), GridWidths.NumberCol, borderColor)
            TotalsCell(rows.sumOf { it.trainingAmmo }.toString(), GridWidths.NumberCol, borderColor)
            TotalsCell(rows.sumOf { it.combatPrepAmmo }.toString(), GridWidths.NumberCol, borderColor)
            TotalsCell(rows.sumOf { it.missileAmmo }.toString(), GridWidths.NumberCol, borderColor)
            TotalsCell("", GridWidths.Notes, borderColor)
            TotalsCell("", GridWidths.Actions, borderColor)
        }
    }
}

@Composable
private fun HeaderCell(
    text: String,
    width: Dp,
    borderColor: Color,
    textColor: Color = MaterialTheme.colorScheme.onSurface
) {
    Box(
        modifier = Modifier
            .width(width)
            .height(44.dp)
            .border(0.5.dp, borderColor)
            .padding(horizontal = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = textColor,
            maxLines = 2,
            textAlign = TextAlign.Center,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun AmmoNamePhotoCell(
    row: AmmoRow,
    width: Dp,
    borderColor: Color,
    onPhotoClick: () -> Unit,
    onTextClick: () -> Unit
) {
    val strings = LocalAppStrings.current
    val bitmap = remember(row.imageBase64) { ImageUtils.decodeBase64ToImageBitmap(row.imageBase64) }

    Row(
        modifier = Modifier
            .width(width)
            .height(54.dp)
            .border(0.5.dp, borderColor)
            .clickable(onClick = onTextClick)
            .padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .border(0.8.dp, borderColor, RoundedCornerShape(8.dp))
                .clickable(onClick = onPhotoClick)
                .testTag("cell_photo_${row.id}"),
            contentAlignment = Alignment.Center
        ) {
            if (bitmap != null) {
                Image(
                    bitmap = bitmap,
                    contentDescription = row.ammoName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.matchParentSize()
                )
            } else {
                Icon(
                    imageVector = Icons.Rounded.AddPhotoAlternate,
                    contentDescription = strings.pickAmmoPhoto,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = row.ammoName,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (row.ammoType.isNotBlank()) {
                Text(
                    text = row.ammoType,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun DataCell(
    text: String,
    width: Dp,
    borderColor: Color,
    isMono: Boolean = false,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .width(width)
            .height(54.dp)
            .border(0.5.dp, borderColor)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            fontFamily = if (isMono) JetBrainsMonoFontFamily else MaterialTheme.typography.bodySmall.fontFamily,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun NumericDataCell(
    value: Long,
    width: Dp,
    borderColor: Color,
    textColor: Color = MaterialTheme.colorScheme.onSurface,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .width(width)
            .height(54.dp)
            .border(0.5.dp, borderColor)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = value.toString(),
            style = MaterialTheme.typography.bodyMedium,
            fontFamily = JetBrainsMonoFontFamily,
            color = textColor,
            maxLines = 1
        )
    }
}

@Composable
private fun TotalsCell(
    text: String,
    width: Dp,
    borderColor: Color,
    color: Color = MaterialTheme.colorScheme.onSurface
) {
    Box(
        modifier = Modifier
            .width(width)
            .height(42.dp)
            .border(0.5.dp, borderColor)
            .padding(horizontal = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            fontFamily = JetBrainsMonoFontFamily,
            fontWeight = FontWeight.Bold,
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun EmptyDepotOnboarding(
    onInitStandardSheets: () -> Unit,
    onCreateCustomSheet: () -> Unit
) {
    val strings = LocalAppStrings.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.primaryContainer,
            modifier = Modifier.size(76.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Rounded.GridOn,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(38.dp)
                )
            }
        }
        Spacer(Modifier.height(18.dp))
        Text(
            text = strings.emptySheetsTitle,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = strings.emptySheetsSubtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(24.dp))
        Button(
            onClick = onInitStandardSheets,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .testTag("init_standard_sheets_button")
        ) {
            Icon(Icons.Rounded.RocketLaunch, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text(strings.initStandardDepot)
        }
        Spacer(Modifier.height(12.dp))
        OutlinedButton(
            onClick = onCreateCustomSheet,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
        ) {
            Icon(Icons.Rounded.Add, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text(strings.addSheet)
        }
    }
}

@Composable
private fun EmptySheetRowsState(onAddRow: () -> Unit) {
    val strings = LocalAppStrings.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            imageVector = Icons.Rounded.Shield,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(48.dp)
        )
        Spacer(Modifier.height(12.dp))
        Text(strings.emptyRowsTitle, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        Text(
            text = strings.emptyRowsSubtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(18.dp))
        Button(onClick = onAddRow) {
            Icon(Icons.Rounded.Add, contentDescription = null)
            Spacer(Modifier.width(6.dp))
            Text(strings.addAmmoRow)
        }
    }
}

@Composable
private fun ErrorStateCard(message: String) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.WarningAmber,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onErrorContainer
            )
            Text(
                text = message,
                color = MaterialTheme.colorScheme.onErrorContainer,
                style = MaterialTheme.typography.bodyMedium
            )
        }
    }
}
