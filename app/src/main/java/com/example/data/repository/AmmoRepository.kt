package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.data.firebase.OperationType
import com.example.data.firebase.handleFirestoreError
import com.example.data.model.AmmoMovement
import com.example.data.model.AmmoRow
import com.example.data.model.AmmoSheet
import com.example.data.model.MovementType
import com.example.data.model.SheetCategory
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class AmmoRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")

    fun observeSheets(userId: String): Flow<List<AmmoSheet>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Authenticated user mismatch" }
        val path = "users/$uid/sheets"
        emitAll(
            db.collection("users").document(uid).collection("sheets")
                .orderBy("sortOrder", Query.Direction.ASCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        AmmoSheet::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    logStreamErrorIfActive(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    fun observeRows(userId: String, sheetId: String): Flow<List<AmmoRow>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Authenticated user mismatch" }
        require(sheetId.isNotBlank()) { "Sheet ID must not be blank" }
        val path = "users/$uid/sheets/$sheetId/rows"
        emitAll(
            db.collection("users").document(uid)
                .collection("sheets").document(sheetId)
                .collection("rows")
                .orderBy("rowOrder", Query.Direction.ASCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        AmmoRow::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    logStreamErrorIfActive(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    fun observeMovements(userId: String): Flow<List<AmmoMovement>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Authenticated user mismatch" }
        val path = "users/$uid/movements"
        emitAll(
            db.collection("users").document(uid).collection("movements")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(200)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        AmmoMovement::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    logStreamErrorIfActive(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    suspend fun createSheet(
        title: String,
        category: SheetCategory,
        sortOrder: Long
    ): Result<String> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/sheets"
        return try {
            val uid = requireUserId()
            val cleanTitle = title.trim().take(80)
            require(cleanTitle.isNotEmpty()) { "Sheet title cannot be empty" }
            val docRef = db.collection("users").document(uid).collection("sheets").document()
            docPath = docRef.path
            val payload = mapOf(
                "userId" to uid,
                "title" to cleanTitle,
                "category" to category.name,
                "sortOrder" to sortOrder.coerceIn(0L, 10_000L),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun initializeStandardDepotSheets(
        templates: List<Pair<SheetCategory, String>>
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/sheets"
        return try {
            val uid = requireUserId()
            val sheetsCol = db.collection("users").document(uid).collection("sheets")
            docPath = sheetsCol.path
            val batch = db.batch()
            templates.forEachIndexed { index, (category, title) ->
                val ref = sheetsCol.document()
                val payload = mapOf(
                    "userId" to uid,
                    "title" to title.trim().take(80),
                    "category" to category.name,
                    "sortOrder" to index.toLong(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                batch.set(ref, payload)
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun renameSheet(sheetId: String, newTitle: String, category: SheetCategory): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/sheets/$sheetId"
        return try {
            val uid = requireUserId()
            require(sheetId.isNotBlank()) { "Sheet ID cannot be blank" }
            val cleanTitle = newTitle.trim().take(80)
            require(cleanTitle.isNotEmpty()) { "Sheet title cannot be empty" }
            val docRef = db.collection("users").document(uid).collection("sheets").document(sheetId)
            docPath = docRef.path
            docRef.update(
                mapOf(
                    "title" to cleanTitle,
                    "category" to category.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteSheet(sheetId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/sheets/$sheetId"
        return try {
            val uid = requireUserId()
            require(sheetId.isNotBlank()) { "Sheet ID cannot be blank" }
            val sheetRef = db.collection("users").document(uid).collection("sheets").document(sheetId)
            docPath = sheetRef.path
            val rowsSnap = sheetRef.collection("rows").get().await()
            val chunks = rowsSnap.documents.chunked(400)
            for (chunk in chunks) {
                val batch = db.batch()
                chunk.forEach { batch.delete(it.reference) }
                batch.commit().await()
            }
            sheetRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun addRow(sheetId: String, row: AmmoRow): Result<String> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/sheets/$sheetId/rows"
        return try {
            val uid = requireUserId()
            require(sheetId.isNotBlank()) { "Sheet ID cannot be blank" }
            val cleanName = row.ammoName.trim().take(120)
            require(cleanName.isNotEmpty()) { "Ammunition name cannot be empty" }

            val docRef = db.collection("users").document(uid)
                .collection("sheets").document(sheetId)
                .collection("rows").document()
            docPath = docRef.path

            val payload = buildMap<String, Any> {
                put("userId", uid)
                put("sheetId", sheetId)
                put("ammoName", cleanName)
                put("ammoType", row.ammoType.trim().take(80))
                put("fireUnit", row.fireUnit.trim().take(80))
                put("openingBalance", row.openingBalance.coerceIn(0L, MAX_COUNT))
                put("receivedCount", row.receivedCount.coerceIn(0L, MAX_COUNT))
                put("issuedCount", row.issuedCount.coerceIn(0L, MAX_COUNT))
                put("specialistAmmo", row.specialistAmmo.coerceIn(0L, MAX_COUNT))
                put("trainingAmmo", row.trainingAmmo.coerceIn(0L, MAX_COUNT))
                put("combatPrepAmmo", row.combatPrepAmmo.coerceIn(0L, MAX_COUNT))
                put("missileAmmo", row.missileAmmo.coerceIn(0L, MAX_COUNT))
                put("notes", row.notes.trim().take(250))
                if (!row.imageBase64.isNullOrBlank()) {
                    put("imageBase64", row.imageBase64.take(120_000))
                }
                put("rowOrder", row.rowOrder.coerceIn(0L, 100_000L))
                put("createdAt", FieldValue.serverTimestamp())
                put("updatedAt", FieldValue.serverTimestamp())
            }
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateRowFields(
        sheetId: String,
        rowId: String,
        fields: Map<String, Any>
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/sheets/$sheetId/rows/$rowId"
        return try {
            val uid = requireUserId()
            require(sheetId.isNotBlank() && rowId.isNotBlank()) { "Sheet and Row IDs must not be blank" }
            val docRef = db.collection("users").document(uid)
                .collection("sheets").document(sheetId)
                .collection("rows").document(rowId)
            docPath = docRef.path

            val sanitized = HashMap<String, Any>(fields.size + 1)
            for ((k, v) in fields) {
                when (k) {
                    "ammoName" -> {
                        val s = (v as? String)?.trim()?.take(120).orEmpty()
                        require(s.isNotEmpty()) { "Ammunition name cannot be empty" }
                        sanitized[k] = s
                    }
                    "ammoType", "fireUnit" -> sanitized[k] = (v as? String)?.trim()?.take(80).orEmpty()
                    "notes" -> sanitized[k] = (v as? String)?.trim()?.take(250).orEmpty()
                    "imageBase64" -> sanitized[k] = (v as? String)?.take(120_000).orEmpty()
                    "openingBalance", "receivedCount", "issuedCount",
                    "specialistAmmo", "trainingAmmo", "combatPrepAmmo", "missileAmmo" -> {
                        val num = (v as? Number)?.toLong()?.coerceIn(0L, MAX_COUNT) ?: 0L
                        sanitized[k] = num
                    }
                    "rowOrder" -> {
                        val num = (v as? Number)?.toLong()?.coerceIn(0L, 100_000L) ?: 0L
                        sanitized[k] = num
                    }
                }
            }
            sanitized["updatedAt"] = FieldValue.serverTimestamp()
            docRef.update(sanitized).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteRow(sheetId: String, rowId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/sheets/$sheetId/rows/$rowId"
        return try {
            val uid = requireUserId()
            require(sheetId.isNotBlank() && rowId.isNotBlank()) { "IDs must not be blank" }
            val docRef = db.collection("users").document(uid)
                .collection("sheets").document(sheetId)
                .collection("rows").document(rowId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun recordMovement(
        sheetId: String,
        row: AmmoRow,
        movementType: MovementType,
        quantity: Long,
        note: String
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/movements"
        return try {
            val uid = requireUserId()
            require(sheetId.isNotBlank() && row.id.isNotBlank()) { "Sheet and Row IDs required" }
            val safeQty = quantity.coerceIn(1L, MAX_COUNT)
            val rowRef = db.collection("users").document(uid)
                .collection("sheets").document(sheetId)
                .collection("rows").document(row.id)
            val movRef = db.collection("users").document(uid)
                .collection("movements").document()
            docPath = movRef.path

            val countField = when (movementType) {
                MovementType.INCOMING -> "receivedCount"
                MovementType.OUTGOING -> "issuedCount"
            }

            val batch = db.batch()
            batch.update(
                rowRef,
                mapOf(
                    countField to FieldValue.increment(safeQty),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                movRef,
                mapOf(
                    "userId" to uid,
                    "sheetId" to sheetId,
                    "rowId" to row.id,
                    "ammoName" to row.ammoName.trim().take(120),
                    "movementType" to movementType.name,
                    "quantity" to safeQty,
                    "note" to note.trim().take(200),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    private fun logStreamErrorIfActive(
        error: Throwable,
        op: OperationType,
        path: String,
        uid: String
    ) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) return
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, op, path)
        }
    }

    companion object {
        const val MAX_COUNT = 999_999_999L
    }
}
