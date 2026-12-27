package com.example.data

import android.content.Context
import com.example.R
import com.example.core.OperationType
import com.example.core.handleFirestoreError
import com.example.model.AvailabilityAlert
import com.example.model.EnquiryMessage
import com.example.model.EnquiryStatus
import com.example.model.ListingStatus
import com.example.model.PropertyEnquiry
import com.example.model.RentalProperty
import com.example.model.SavedProperty
import com.example.model.UserProfile
import com.example.model.VerifiedStatus
import com.google.firebase.Firebase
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

class PalaseRepository(private val db: FirebaseFirestore) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private val auth = Firebase.auth

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    private fun handleStreamError(error: Throwable, uid: String, op: OperationType, path: String) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, op, path)
        }
        throw error
    }

    // --- User Profile & Rental Preference Memory ---
    fun observeUserProfile(): Flow<UserProfile?> = flow {
        val uid = requireUserId()
        val path = "users/$uid"
        emitAll(
            db.collection("users").document(uid)
                .snapshots()
                .map { snapshot ->
                    if (!snapshot.exists()) null
                    else snapshot.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error -> handleStreamError(error, uid, OperationType.GET, path) }
        )
    }

    suspend fun saveOrUpdateProfile(
        displayName: String,
        roleMode: String,
        preferredLanguage: String,
        maxBudget: Long,
        preferredBhk: Long,
        preferredRadiusKm: Long,
        preferredLocality: String?,
        memoryConsent: Boolean
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val safeName = displayName.trim().ifEmpty { "Member" }.take(80)
            val safeBudget = maxBudget.coerceIn(1000L, 500000L)
            val safeBhk = preferredBhk.coerceIn(0L, 10L)
            val safeRadius = if (preferredRadiusKm in listOf(1L, 3L, 5L, 10L)) preferredRadiusKm else 5L
            val safeLocality = preferredLocality?.trim()?.take(80)?.ifEmpty { null }
            val docRef = db.collection("users").document(uid)
            docPath = docRef.path

            val existing = docRef.get().await()
            if (existing.exists()) {
                val updates = mutableMapOf<String, Any>(
                    "displayName" to safeName,
                    "roleMode" to roleMode,
                    "preferredLanguage" to preferredLanguage,
                    "maxBudget" to safeBudget,
                    "preferredBhk" to safeBhk,
                    "preferredRadiusKm" to safeRadius,
                    "memoryConsent" to memoryConsent,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (safeLocality != null) updates["preferredLocality"] = safeLocality
                docRef.update(updates).await()
            } else {
                val payload = mutableMapOf<String, Any>(
                    "userId" to uid,
                    "displayName" to safeName,
                    "roleMode" to roleMode,
                    "preferredLanguage" to preferredLanguage,
                    "maxBudget" to safeBudget,
                    "preferredBhk" to safeBhk,
                    "preferredRadiusKm" to safeRadius,
                    "memoryConsent" to memoryConsent,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (safeLocality != null) payload["preferredLocality"] = safeLocality
                docRef.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    // --- Properties ---
    fun observeAvailableProperties(): Flow<List<RentalProperty>> = flow {
        val uid = requireUserId()
        val path = "properties"
        emitAll(
            db.collection(path)
                .whereEqualTo("listingStatus", ListingStatus.AVAILABLE.name)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(RentalProperty::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error -> handleStreamError(error, uid, OperationType.LIST, path) }
        )
    }

    fun observeOwnerProperties(): Flow<List<RentalProperty>> = flow {
        val uid = requireUserId()
        val path = "properties"
        emitAll(
            db.collection(path)
                .whereEqualTo("ownerId", uid)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(RentalProperty::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error -> handleStreamError(error, uid, OperationType.LIST, path) }
        )
    }

    suspend fun createProperty(property: RentalProperty): Result<String> {
        var docPath = "properties"
        return try {
            val uid = requireUserId()
            val ownerName = (auth.currentUser?.displayName ?: property.ownerDisplayName)
                .trim().ifEmpty { "Owner" }.take(80)
            val docRef = db.collection("properties").document()
            docPath = docRef.path

            val payload = mapOf(
                "ownerId" to uid,
                "ownerDisplayName" to ownerName,
                "title" to property.title.trim().take(100),
                "description" to property.description.trim().take(1000),
                "locality" to property.locality.trim().take(80),
                "city" to property.city.trim().ifEmpty { "Chennai" }.take(60),
                "latitude" to property.latitude.coerceIn(-90.0, 90.0),
                "longitude" to property.longitude.coerceIn(-180.0, 180.0),
                "bhk" to property.bhk.coerceIn(1L, 10L),
                "propertyType" to property.propertyType,
                "monthlyRent" to property.monthlyRent.coerceIn(1000L, 500000L),
                "advanceAmount" to property.advanceAmount.coerceIn(0L, 5000000L),
                "maintenanceMonthly" to property.maintenanceMonthly.coerceIn(0L, 100000L),
                "otherCharges" to property.otherCharges.coerceIn(0L, 100000L),
                "areaSqFt" to property.areaSqFt.coerceIn(100L, 25000L),
                "furnishing" to property.furnishing,
                "facilities" to property.facilities.take(12),
                "imageKey" to property.imageKey.take(64),
                "virtualTourStops" to property.virtualTourStops.ifEmpty {
                    listOf("Living Room", "Balcony", "Bedroom", "Kitchen")
                }.take(8),
                "ownerLanguages" to property.ownerLanguages.ifEmpty { listOf("en") }.take(6),
                "listingStatus" to ListingStatus.AVAILABLE.name,
                "verifiedStatus" to VerifiedStatus.PENDING_REVIEW.name,
                "reportCount" to 0L,
                "lastConfirmedAt" to FieldValue.serverTimestamp(),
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

    suspend fun updatePropertyStatus(propertyId: String, status: ListingStatus): Result<Unit> {
        val docPath = "properties/$propertyId"
        return try {
            requireUserId()
            require(propertyId.isNotBlank())
            db.collection("properties").document(propertyId).update(
                mapOf(
                    "listingStatus" to status.name,
                    "lastConfirmedAt" to FieldValue.serverTimestamp(),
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

    suspend fun reconfirmAvailability(propertyId: String): Result<Unit> {
        val docPath = "properties/$propertyId"
        return try {
            requireUserId()
            db.collection("properties").document(propertyId).update(
                mapOf(
                    "lastConfirmedAt" to FieldValue.serverTimestamp(),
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

    suspend fun deleteProperty(propertyId: String): Result<Unit> {
        val docPath = "properties/$propertyId"
        return try {
            requireUserId()
            db.collection("properties").document(propertyId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    // --- Saved / Bookmarked Properties ---
    fun observeSavedProperties(): Flow<List<SavedProperty>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/saved"
        emitAll(
            db.collection("users").document(uid).collection("saved")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(SavedProperty::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error -> handleStreamError(error, uid, OperationType.LIST, path) }
        )
    }

    suspend fun toggleSaveProperty(property: RentalProperty, currentlySaved: Boolean): Result<Unit> {
        val uid = auth.currentUser?.uid
        val docPath = "users/${uid ?: "unauthenticated"}/saved/${property.id}"
        return try {
            val safeUid = requireUserId()
            val ref = db.collection("users").document(safeUid).collection("saved").document(property.id)
            if (currentlySaved) {
                ref.delete().await()
            } else {
                val payload = mapOf(
                    "propertyId" to property.id,
                    "title" to property.title.take(100),
                    "locality" to property.locality.take(80),
                    "bhk" to property.bhk.coerceIn(1L, 10L),
                    "monthlyRent" to property.monthlyRent.coerceIn(1000L, 500000L),
                    "advanceAmount" to property.advanceAmount.coerceIn(0L, 5000000L),
                    "maintenanceMonthly" to property.maintenanceMonthly.coerceIn(0L, 100000L),
                    "otherCharges" to property.otherCharges.coerceIn(0L, 100000L),
                    "imageKey" to property.imageKey.take(64),
                    "savedAt" to FieldValue.serverTimestamp()
                )
                ref.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    // --- Smart Availability Alerts ---
    fun observeAlerts(): Flow<List<AvailabilityAlert>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/alerts"
        emitAll(
            db.collection("users").document(uid).collection("alerts")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(AvailabilityAlert::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error -> handleStreamError(error, uid, OperationType.LIST, path) }
        )
    }

    suspend fun createAlert(locality: String, maxRent: Long, minBhk: Long, radiusKm: Long): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/alerts"
        return try {
            val uid = requireUserId()
            val ref = db.collection("users").document(uid).collection("alerts").document()
            docPath = ref.path
            val safeRadius = if (radiusKm in listOf(1L, 3L, 5L, 10L)) radiusKm else 5L
            val payload = mapOf(
                "locality" to locality.trim().ifEmpty { "Nearby" }.take(80),
                "maxRent" to maxRent.coerceIn(1000L, 500000L),
                "minBhk" to minBhk.coerceIn(0L, 10L),
                "radiusKm" to safeRadius,
                "active" to true,
                "createdAt" to FieldValue.serverTimestamp()
            )
            ref.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteAlert(alertId: String): Result<Unit> {
        val docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/alerts/$alertId"
        return try {
            val uid = requireUserId()
            db.collection("users").document(uid).collection("alerts").document(alertId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    // --- Enquiries & Visit Scheduling ---
    fun observeEnquiries(): Flow<List<PropertyEnquiry>> = flow {
        val uid = requireUserId()
        val path = "enquiries"
        emitAll(
            db.collection(path)
                .whereArrayContains("participantUids", uid)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(PropertyEnquiry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.updatedAt?.seconds ?: 0L }
                }
                .catch { error -> handleStreamError(error, uid, OperationType.LIST, path) }
        )
    }

    suspend fun createEnquiryOrVisit(
        property: RentalProperty,
        visitDateMillis: Long?,
        visitNote: String
    ): Result<String> {
        var docPath = "enquiries"
        return try {
            val uid = requireUserId()
            val tenantName = (auth.currentUser?.displayName ?: "Tenant").trim().ifEmpty { "Tenant" }.take(80)
            val ownerId = property.ownerId.ifEmpty { "showcase_owner" }
            val participants = if (ownerId == uid) listOf(uid, "owner_self") else listOf(uid, ownerId)
            val docRef = db.collection("enquiries").document()
            docPath = docRef.path

            val payload = mutableMapOf<String, Any>(
                "propertyId" to property.id,
                "propertyTitle" to property.title.take(100),
                "tenantId" to uid,
                "tenantName" to tenantName,
                "ownerId" to ownerId,
                "ownerName" to property.ownerDisplayName.ifEmpty { "Owner" }.take(80),
                "participantUids" to participants,
                "enquiryStatus" to EnquiryStatus.OPEN.name,
                "visitNote" to visitNote.trim().take(400),
                "lastMessagePreview" to visitNote.trim().ifEmpty { "Visit requested" }.take(240),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (visitDateMillis != null && visitDateMillis >= 0L) {
                payload["visitDateMillis"] = visitDateMillis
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

    suspend fun updateEnquiryStatus(enquiryId: String, status: EnquiryStatus, preview: String): Result<Unit> {
        val docPath = "enquiries/$enquiryId"
        return try {
            requireUserId()
            db.collection("enquiries").document(enquiryId).update(
                mapOf(
                    "enquiryStatus" to status.name,
                    "lastMessagePreview" to preview.take(240),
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

    fun observeMessages(enquiryId: String): Flow<List<EnquiryMessage>> = flow {
        val uid = requireUserId()
        val path = "enquiries/$enquiryId/messages"
        emitAll(
            db.collection("enquiries").document(enquiryId).collection("messages")
                .whereArrayContains("participantUids", uid)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(EnquiryMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.createdAt?.seconds ?: Long.MAX_VALUE }
                }
                .catch { error -> handleStreamError(error, uid, OperationType.LIST, path) }
        )
    }

    suspend fun sendTranslatedMessage(
        enquiry: PropertyEnquiry,
        originalText: String,
        originalLang: String,
        translatedText: String,
        targetLang: String
    ): Result<Unit> {
        var docPath = "enquiries/${enquiry.id}/messages"
        return try {
            val uid = requireUserId()
            val senderName = (auth.currentUser?.displayName ?: "Member").trim().ifEmpty { "Member" }.take(80)
            val msgRef = db.collection("enquiries").document(enquiry.id).collection("messages").document()
            docPath = msgRef.path
            val payload = mapOf(
                "enquiryId" to enquiry.id,
                "senderId" to uid,
                "senderName" to senderName,
                "participantUids" to enquiry.participantUids,
                "originalText" to originalText.trim().take(1000),
                "originalLang" to originalLang.take(10),
                "translatedText" to translatedText.trim().take(1500),
                "targetLang" to targetLang.take(10),
                "createdAt" to FieldValue.serverTimestamp()
            )
            msgRef.set(payload).await()
            db.collection("enquiries").document(enquiry.id).update(
                mapOf(
                    "lastMessagePreview" to originalText.trim().take(240),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    // --- Suspicious Listing Reports ---
    suspend fun submitReport(propertyId: String, reason: String, details: String): Result<Unit> {
        var docPath = "property_reports"
        return try {
            val uid = requireUserId()
            val ref = db.collection("property_reports").document()
            docPath = ref.path
            val payload = mapOf(
                "propertyId" to propertyId.take(128),
                "reporterId" to uid,
                "reason" to reason.trim().take(100),
                "details" to details.trim().take(600),
                "createdAt" to FieldValue.serverTimestamp()
            )
            ref.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }
}
