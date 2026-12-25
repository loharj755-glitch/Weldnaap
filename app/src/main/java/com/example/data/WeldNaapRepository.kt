package com.example.data

import android.content.Context
import com.example.R
import com.example.model.CustomerJob
import com.example.model.JobStatus
import com.example.model.JobType
import com.example.model.MeasureSource
import com.example.model.MeasurementItem
import com.example.model.QuickMeasurement
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class WeldNaapRepository(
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
            ?: throw IllegalStateException("Please sign in with Google before accessing WeldNaap diary.")

    private fun customersCollection(uid: String) =
        db.collection("users").document(uid).collection("customers")

    private fun measurementsCollection(uid: String, customerId: String) =
        customersCollection(uid).document(customerId).collection("measurements")

    private fun quickMeasurementsCollection(uid: String) =
        db.collection("users").document(uid).collection("quick_measurements")

    fun observeCustomers(userId: String): Flow<List<CustomerJob>> = flow {
        require(userId.isNotBlank()) { "User ID must not be blank" }
        val path = "users/$userId/customers"
        emitAll(
            customersCollection(userId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        CustomerJob::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.updatedAt?.toDate()?.time ?: it.createdAt?.toDate()?.time ?: 0L }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeMeasurements(userId: String, customerId: String): Flow<List<MeasurementItem>> = flow {
        require(userId.isNotBlank() && customerId.isNotBlank()) { "User ID and Customer ID required" }
        val path = "users/$userId/customers/$customerId/measurements"
        emitAll(
            measurementsCollection(userId, customerId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        MeasurementItem::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedBy { it.createdAt?.toDate()?.time ?: Long.MAX_VALUE }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeQuickMeasurements(userId: String): Flow<List<QuickMeasurement>> = flow {
        require(userId.isNotBlank()) { "User ID must not be blank" }
        val path = "users/$userId/quick_measurements"
        emitAll(
            quickMeasurementsCollection(userId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        QuickMeasurement::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun addCustomer(
        customerName: String,
        phone: String,
        address: String?,
        jobType: JobType,
        status: JobStatus = JobStatus.NAAP,
        ratePerSqFt: Double? = null,
        advancePaid: Double? = null,
        notes: String? = null
    ): Result<String> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/customers"
        return try {
            val uid = requireUserId()
            val cleanName = customerName.trim().take(80)
            require(cleanName.isNotEmpty()) { "Customer name is required" }
            val cleanPhone = phone.trim().take(20)
            val cleanAddress = address?.trim()?.take(200)?.takeIf { it.isNotEmpty() }
            val cleanNotes = notes?.trim()?.take(1000)?.takeIf { it.isNotEmpty() }
            val cleanRate = ratePerSqFt?.takeIf { it >= 0.0 && it <= 100000.0 }
            val cleanAdvance = advancePaid?.takeIf { it >= 0.0 && it <= 10000000.0 }

            val docRef = customersCollection(uid).document()
            docPath = docRef.path
            val payload = linkedMapOf<String, Any?>(
                "userId" to uid,
                "customerName" to cleanName,
                "phone" to cleanPhone,
                "address" to cleanAddress,
                "jobType" to jobType.name,
                "status" to status.name,
                "ratePerSqFt" to cleanRate,
                "advancePaid" to cleanAdvance,
                "notes" to cleanNotes,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null } as Map<String, Any>

            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateCustomer(
        customerId: String,
        customerName: String? = null,
        phone: String? = null,
        address: String? = null,
        jobType: JobType? = null,
        status: JobStatus? = null,
        ratePerSqFt: Double? = null,
        advancePaid: Double? = null,
        notes: String? = null
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/customers/$customerId"
        return try {
            val uid = requireUserId()
            require(customerId.isNotBlank()) { "Customer ID required" }
            val docRef = customersCollection(uid).document(customerId)
            docPath = docRef.path

            val updates = linkedMapOf<String, Any>(
                "updatedAt" to FieldValue.serverTimestamp()
            )
            customerName?.let {
                val trimmed = it.trim().take(80)
                require(trimmed.isNotEmpty()) { "Customer name cannot be empty" }
                updates["customerName"] = trimmed
            }
            phone?.let { updates["phone"] = it.trim().take(20) }
            address?.let { updates["address"] = it.trim().take(200) }
            jobType?.let { updates["jobType"] = it.name }
            status?.let { updates["status"] = it.name }
            ratePerSqFt?.let { updates["ratePerSqFt"] = it.coerceIn(0.0, 100000.0) }
            advancePaid?.let { updates["advancePaid"] = it.coerceIn(0.0, 10000000.0) }
            notes?.let { updates["notes"] = it.trim().take(1000) }

            docRef.update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteCustomer(customerId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/customers/$customerId"
        return try {
            val uid = requireUserId()
            require(customerId.isNotBlank()) { "Customer ID required" }
            val parentRef = customersCollection(uid).document(customerId)
            docPath = parentRef.path

            val subSnap = measurementsCollection(uid, customerId).get().await()
            val batch = db.batch()
            subSnap.documents.forEach { batch.delete(it.reference) }
            batch.delete(parentRef)
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun addMeasurement(
        customerId: String,
        label: String,
        widthMm: Double,
        heightMm: Double,
        depthMm: Double? = null,
        quantity: Int = 1,
        source: MeasureSource,
        note: String? = null
    ): Result<String> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/customers/$customerId/measurements"
        return try {
            val uid = requireUserId()
            require(customerId.isNotBlank()) { "Customer ID required" }
            val cleanLabel = label.trim().take(80).ifEmpty { "Measurement" }
            val cleanW = widthMm.coerceIn(0.0, 500000.0)
            val cleanH = heightMm.coerceIn(0.0, 500000.0)
            val cleanD = depthMm?.coerceIn(0.0, 500000.0)
            val cleanQty = quantity.coerceIn(1, 999)
            val cleanNote = note?.trim()?.take(400)?.takeIf { it.isNotEmpty() }

            val docRef = measurementsCollection(uid, customerId).document()
            docPath = docRef.path
            val payload = linkedMapOf<String, Any?>(
                "userId" to uid,
                "customerId" to customerId,
                "label" to cleanLabel,
                "widthMm" to cleanW,
                "heightMm" to cleanH,
                "depthMm" to cleanD,
                "quantity" to cleanQty,
                "source" to source.name,
                "note" to cleanNote,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null } as Map<String, Any>

            docRef.set(payload).await()
            // Touch parent updatedAt cleanly
            customersCollection(uid).document(customerId)
                .update("updatedAt", FieldValue.serverTimestamp())
                .await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateMeasurement(
        customerId: String,
        measurementId: String,
        label: String,
        widthMm: Double,
        heightMm: Double,
        depthMm: Double? = null,
        quantity: Int,
        note: String? = null
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/customers/$customerId/measurements/$measurementId"
        return try {
            val uid = requireUserId()
            require(customerId.isNotBlank() && measurementId.isNotBlank()) { "IDs required" }
            val docRef = measurementsCollection(uid, customerId).document(measurementId)
            docPath = docRef.path
            val updates = linkedMapOf<String, Any>(
                "label" to label.trim().take(80).ifEmpty { "Measurement" },
                "widthMm" to widthMm.coerceIn(0.0, 500000.0),
                "heightMm" to heightMm.coerceIn(0.0, 500000.0),
                "quantity" to quantity.coerceIn(1, 999),
                "note" to (note?.trim()?.take(400) ?: ""),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (depthMm != null) {
                updates["depthMm"] = depthMm.coerceIn(0.0, 500000.0)
            }
            docRef.update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteMeasurement(customerId: String, measurementId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/customers/$customerId/measurements/$measurementId"
        return try {
            val uid = requireUserId()
            require(customerId.isNotBlank() && measurementId.isNotBlank()) { "IDs required" }
            val docRef = measurementsCollection(uid, customerId).document(measurementId)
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

    suspend fun addQuickMeasurement(
        label: String,
        widthMm: Double,
        heightMm: Double,
        distanceCm: Double
    ): Result<String> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/quick_measurements"
        return try {
            val uid = requireUserId()
            val docRef = quickMeasurementsCollection(uid).document()
            docPath = docRef.path
            val payload = linkedMapOf<String, Any>(
                "userId" to uid,
                "label" to label.trim().take(80).ifEmpty { "Quick Naap" },
                "widthMm" to widthMm.coerceIn(0.0, 500000.0),
                "heightMm" to heightMm.coerceIn(0.0, 500000.0),
                "distanceCm" to distanceCm.coerceIn(10.0, 10000.0),
                "createdAt" to FieldValue.serverTimestamp()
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

    suspend fun deleteQuickMeasurement(measurementId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/quick_measurements/$measurementId"
        return try {
            val uid = requireUserId()
            val docRef = quickMeasurementsCollection(uid).document(measurementId)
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
}
