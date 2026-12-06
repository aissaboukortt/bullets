package com.example.ui.ledger

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.AmmoRow
import com.example.data.model.AmmoSheet
import com.example.data.model.MovementType
import com.example.data.model.SheetCategory
import com.example.i18n.LocalAppStrings
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.util.ImageUtils
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SheetEditorDialog(
    existingSheet: AmmoSheet?,
    onDismiss: () -> Unit,
    onConfirm: (title: String, category: SheetCategory) -> Unit
) {
    val strings = LocalAppStrings.current
    var selectedCategory by remember {
        mutableStateOf(existingSheet?.parsedCategory ?: SheetCategory.FIRE_UNIT)
    }
    var title by remember {
        mutableStateOf(existingSheet?.title ?: strings.categoryLabel(selectedCategory))
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (existingSheet == null) strings.newSheetTitle else strings.renameSheet,
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = strings.selectCategory,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SheetCategory.entries.forEach { cat ->
                        FilterChip(
                            selected = selectedCategory == cat,
                            onClick = {
                                val prevPreset = strings.categoryLabel(selectedCategory)
                                selectedCategory = cat
                                if (existingSheet == null && (title.isBlank() || title == prevPreset)) {
                                    title = strings.categoryLabel(cat)
                                }
                            },
                            label = { Text(strings.categoryLabel(cat)) }
                        )
                    }
                }
                OutlinedTextField(
                    value = title,
                    onValueChange = { if (it.length <= 80) title = it },
                    label = { Text(strings.sheetNameHint) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("sheet_title_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { if (title.isNotBlank()) onConfirm(title.trim(), selectedCategory) },
                enabled = title.isNotBlank(),
                modifier = Modifier.testTag("sheet_confirm_button")
            ) {
                Text(strings.save)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(strings.cancel) }
        }
    )
}

@Composable
fun AddOrEditRowDialog(
    initialRow: AmmoRow?,
    onDismiss: () -> Unit,
    onSave: (AmmoRow) -> Unit,
    onDelete: (() -> Unit)? = null
) {
    val strings = LocalAppStrings.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var ammoName by remember { mutableStateOf(initialRow?.ammoName ?: "") }
    var ammoType by remember { mutableStateOf(initialRow?.ammoType ?: "") }
    var fireUnit by remember { mutableStateOf(initialRow?.fireUnit ?: "") }
    var openingStr by remember { mutableStateOf((initialRow?.openingBalance ?: 0L).toString()) }
    var receivedStr by remember { mutableStateOf((initialRow?.receivedCount ?: 0L).toString()) }
    var issuedStr by remember { mutableStateOf((initialRow?.issuedCount ?: 0L).toString()) }
    var specialistStr by remember { mutableStateOf((initialRow?.specialistAmmo ?: 0L).toString()) }
    var trainingStr by remember { mutableStateOf((initialRow?.trainingAmmo ?: 0L).toString()) }
    var combatPrepStr by remember { mutableStateOf((initialRow?.combatPrepAmmo ?: 0L).toString()) }
    var missileStr by remember { mutableStateOf((initialRow?.missileAmmo ?: 0L).toString()) }
    var notes by remember { mutableStateOf(initialRow?.notes ?: "") }
    var imageBase64 by remember { mutableStateOf(initialRow?.imageBase64) }

    val decodedBitmap = remember(imageBase64) { ImageUtils.decodeBase64ToImageBitmap(imageBase64) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val encoded = ImageUtils.encodeUriToBase64(context, uri)
                if (encoded != null) {
                    imageBase64 = encoded
                }
            }
        }
    }

    val openingVal = openingStr.toLongOrNull() ?: 0L
    val receivedVal = receivedStr.toLongOrNull() ?: 0L
    val issuedVal = issuedStr.toLongOrNull() ?: 0L
    val currentStock = openingVal + receivedVal - issuedVal

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (initialRow == null) strings.addAmmoRow else strings.editAmmoRow,
                    style = MaterialTheme.typography.titleLarge
                )
                if (onDelete != null) {
                    IconButton(onClick = onDelete, modifier = Modifier.testTag("delete_row_button")) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = strings.deleteRow,
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Ammo Photo Selector inside Name section
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(56.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                                .border(
                                    1.dp,
                                    MaterialTheme.colorScheme.outlineVariant,
                                    RoundedCornerShape(12.dp)
                                )
                                .clickable {
                                    photoPickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                }
                                .testTag("pick_ammo_photo_box"),
                            contentAlignment = Alignment.Center
                        ) {
                            if (decodedBitmap != null) {
                                Image(
                                    bitmap = decodedBitmap,
                                    contentDescription = strings.ammoPhotoLabel,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.matchParentSize()
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.AddPhotoAlternate,
                                    contentDescription = strings.pickAmmoPhoto,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(strings.ammoPhotoLabel, style = MaterialTheme.typography.labelLarge)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TextButton(
                                    onClick = {
                                        photoPickerLauncher.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    }
                                ) {
                                    Text(strings.pickAmmoPhoto)
                                }
                                if (!imageBase64.isNullOrBlank()) {
                                    TextButton(onClick = { imageBase64 = "" }) {
                                        Text(strings.removePhoto, color = MaterialTheme.colorScheme.error)
                                    }
                                }
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = ammoName,
                    onValueChange = { if (it.length <= 120) ammoName = it },
                    label = { Text(strings.ammoNameLabel) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("row_ammo_name_input")
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = ammoType,
                        onValueChange = { if (it.length <= 80) ammoType = it },
                        label = { Text(strings.ammoTypeLabel) },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = fireUnit,
                        onValueChange = { if (it.length <= 80) fireUnit = it },
                        label = { Text(strings.fireUnitLabel) },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                // Live Calculated Current Stock Preview
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = strings.colCurrentStock,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            text = currentStock.toString(),
                            style = MaterialTheme.typography.titleLarge,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            color = if (currentStock < 0) MaterialTheme.colorScheme.error
                            else MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NumericField(strings.colOpening, openingStr, { openingStr = it }, Modifier.weight(1f))
                    NumericField(strings.colReceived, receivedStr, { receivedStr = it }, Modifier.weight(1f))
                    NumericField(strings.colIssued, issuedStr, { issuedStr = it }, Modifier.weight(1f))
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NumericField(strings.colSpecialistAmmo, specialistStr, { specialistStr = it }, Modifier.weight(1f))
                    NumericField(strings.colTrainingAmmo, trainingStr, { trainingStr = it }, Modifier.weight(1f))
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NumericField(strings.colCombatPrepAmmo, combatPrepStr, { combatPrepStr = it }, Modifier.weight(1f))
                    NumericField(strings.colMissileAmmo, missileStr, { missileStr = it }, Modifier.weight(1f))
                }

                OutlinedTextField(
                    value = notes,
                    onValueChange = { if (it.length <= 250) notes = it },
                    label = { Text(strings.notesLabel) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val result = (initialRow ?: AmmoRow()).copy(
                        ammoName = ammoName.trim(),
                        ammoType = ammoType.trim(),
                        fireUnit = fireUnit.trim(),
                        openingBalance = openingStr.toLongOrNull()?.coerceAtLeast(0L) ?: 0L,
                        receivedCount = receivedStr.toLongOrNull()?.coerceAtLeast(0L) ?: 0L,
                        issuedCount = issuedStr.toLongOrNull()?.coerceAtLeast(0L) ?: 0L,
                        specialistAmmo = specialistStr.toLongOrNull()?.coerceAtLeast(0L) ?: 0L,
                        trainingAmmo = trainingStr.toLongOrNull()?.coerceAtLeast(0L) ?: 0L,
                        combatPrepAmmo = combatPrepStr.toLongOrNull()?.coerceAtLeast(0L) ?: 0L,
                        missileAmmo = missileStr.toLongOrNull()?.coerceAtLeast(0L) ?: 0L,
                        notes = notes.trim(),
                        imageBase64 = imageBase64
                    )
                    onSave(result)
                },
                enabled = ammoName.isNotBlank(),
                modifier = Modifier.testTag("save_row_button")
            ) {
                Text(strings.save)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(strings.cancel) }
        }
    )
}

@Composable
private fun NumericField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    OutlinedTextField(
        value = value,
        onValueChange = { input ->
            val filtered = input.filter { it.isDigit() }.take(9)
            onValueChange(filtered)
        },
        label = { Text(label, maxLines = 1) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = modifier
    )
}

@Composable
fun QuickCellEditDialog(
    columnTitle: String,
    initialValue: String,
    isNumeric: Boolean,
    allowEmpty: Boolean = true,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    val strings = LocalAppStrings.current
    var text by remember { mutableStateOf(initialValue) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("${strings.editCellTitle}: $columnTitle", style = MaterialTheme.typography.titleMedium) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { raw ->
                    text = if (isNumeric) {
                        raw.filter { it.isDigit() }.take(9)
                    } else {
                        raw.take(120)
                    }
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    keyboardType = if (isNumeric) KeyboardType.Number else KeyboardType.Text
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("quick_cell_input")
            )
        },
        confirmButton = {
            Button(
                onClick = {
                    val out = if (isNumeric) (text.toLongOrNull() ?: 0L).toString() else text.trim()
                    onConfirm(out)
                },
                enabled = allowEmpty || text.isNotBlank(),
                modifier = Modifier.testTag("quick_cell_confirm")
            ) {
                Text(strings.save)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(strings.cancel) }
        }
    )
}

@Composable
fun RecordMovementDialog(
    row: AmmoRow,
    onDismiss: () -> Unit,
    onConfirm: (MovementType, Long, String) -> Unit
) {
    val strings = LocalAppStrings.current
    var type by remember { mutableStateOf(MovementType.INCOMING) }
    var quantityStr by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    val qty = quantityStr.toLongOrNull() ?: 0L
    val showWarning = type == MovementType.OUTGOING && qty > row.currentStock

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("${strings.recordMovement}: ${row.ammoName}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = type == MovementType.INCOMING,
                        onClick = { type = MovementType.INCOMING },
                        label = { Text(strings.incomingMovement) },
                        modifier = Modifier.weight(1f)
                    )
                    FilterChip(
                        selected = type == MovementType.OUTGOING,
                        onClick = { type = MovementType.OUTGOING },
                        label = { Text(strings.outgoingMovement) },
                        modifier = Modifier.weight(1f)
                    )
                }

                OutlinedTextField(
                    value = quantityStr,
                    onValueChange = { quantityStr = it.filter { ch -> ch.isDigit() }.take(9) },
                    label = { Text(strings.movementQtyLabel) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("movement_qty_input")
                )

                if (showWarning) {
                    Text(
                        text = strings.insufficientStockWarning,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                }

                OutlinedTextField(
                    value = note,
                    onValueChange = { if (it.length <= 200) note = it },
                    label = { Text(strings.movementNoteLabel) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(type, qty, note.trim()) },
                enabled = qty > 0L,
                modifier = Modifier.testTag("movement_confirm_button")
            ) {
                Text(strings.confirm)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(strings.cancel) }
        }
    )
}

@Composable
fun PhotoPreviewDialog(
    ammoName: String,
    imageBase64: String,
    onDismiss: () -> Unit,
    onReplacePhoto: () -> Unit,
    onRemovePhoto: () -> Unit
) {
    val strings = LocalAppStrings.current
    val bitmap = remember(imageBase64) { ImageUtils.decodeBase64ToImageBitmap(imageBase64) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(ammoName, style = MaterialTheme.typography.titleMedium) },
        text = {
            if (bitmap != null) {
                Image(
                    bitmap = bitmap,
                    contentDescription = ammoName,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(220.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                )
            }
        },
        confirmButton = {
            Button(onClick = onReplacePhoto) {
                Icon(Icons.Rounded.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(strings.pickAmmoPhoto)
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = onRemovePhoto,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) {
                    Icon(Icons.Rounded.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(strings.removePhoto)
                }
                TextButton(onClick = onDismiss) { Text(strings.cancel) }
            }
        }
    )
}
