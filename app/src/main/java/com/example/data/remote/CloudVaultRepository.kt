package com.example.data.remote

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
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

class CloudVaultRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        val uid = auth.currentUser?.uid
        check(!uid.isNullOrBlank()) { "User must be signed in with Google before accessing Cloud Vault." }
        return uid
    }

    // --- 1. Private Companion Profile (/users/{userId}) ---

    fun observeUserProfile(userId: String): Flow<CloudUserProfile?> = flow {
        if (userId.isBlank()) {
            emit(null)
            return@flow
        }
        val path = "users/$userId"
        emitAll(
            db.collection("users").document(userId)
                .snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(CloudUserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    } else {
                        null
                    }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(toLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    suspend fun ensureUserProfile(
        userId: String,
        companionName: String,
        xp: Long,
        irTransmits: Long,
        nfcReads: Long,
        bleScans: Long,
        netProbes: Long,
        darkTheme: Boolean
    ): Result<Unit> {
        val path = "users/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Authenticated user mismatch." }
            val ref = db.collection("users").document(uid)
            val snap = ref.get().await()
            if (!snap.exists()) {
                val safeName = companionName.trim().take(30).ifEmpty { "Echo" }
                val payload = mapOf(
                    "userId" to uid,
                    "companionName" to safeName,
                    "xp" to xp.coerceIn(0L, 1_000_000L),
                    "irTransmits" to irTransmits.coerceIn(0L, 1_000_000L),
                    "nfcReads" to nfcReads.coerceIn(0L, 1_000_000L),
                    "bleScans" to bleScans.coerceIn(0L, 1_000_000L),
                    "netProbes" to netProbes.coerceIn(0L, 1_000_000L),
                    "darkTheme" to darkTheme,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                ref.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateUserProfile(
        userId: String,
        companionName: String? = null,
        xp: Long? = null,
        irTransmits: Long? = null,
        nfcReads: Long? = null,
        bleScans: Long? = null,
        netProbes: Long? = null,
        darkTheme: Boolean? = null
    ): Result<Unit> {
        val path = "users/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Authenticated user mismatch." }
            val updates = mutableMapOf<String, Any>(
                "updatedAt" to FieldValue.serverTimestamp()
            )
            companionName?.let { updates["companionName"] = it.trim().take(30).ifEmpty { "Echo" } }
            xp?.let { updates["xp"] = it.coerceIn(0L, 1_000_000L) }
            irTransmits?.let { updates["irTransmits"] = it.coerceIn(0L, 1_000_000L) }
            nfcReads?.let { updates["nfcReads"] = it.coerceIn(0L, 1_000_000L) }
            bleScans?.let { updates["bleScans"] = it.coerceIn(0L, 1_000_000L) }
            netProbes?.let { updates["netProbes"] = it.coerceIn(0L, 1_000_000L) }
            darkTheme?.let { updates["darkTheme"] = it }

            db.collection("users").document(uid).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- 2. Private Cloud Vault (/users/{userId}/vault_items/{itemId}) ---

    fun observeVaultItems(userId: String): Flow<List<CloudVaultItem>> = flow {
        if (userId.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val path = "users/$userId/vault_items"
        emitAll(
            db.collection("users").document(userId).collection("vault_items")
                .snapshots()
                .map { snap ->
                    snap.toObjects(CloudVaultItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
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

    suspend fun saveVaultItem(
        itemType: String,
        title: String,
        subtitle: String,
        category: String,
        protocol: String,
        frequencyHz: Int,
        payload: String,
        notes: String? = null
    ): Result<Unit> {
        val currentUid = auth.currentUser?.uid ?: "unauthenticated"
        var path = "users/$currentUid/vault_items"
        return try {
            val uid = requireUserId()
            val safeType = if (itemType in ALLOWED_VAULT_TYPES) itemType else "IR_SIGNAL"
            val docRef = db.collection("users").document(uid).collection("vault_items").document()
            path = docRef.path
            val data = mapOf(
                "userId" to uid,
                "itemType" to safeType,
                "title" to title.trim().take(80).ifEmpty { "Saved Signal" },
                "subtitle" to subtitle.trim().take(120),
                "category" to category.trim().take(40).ifEmpty { "Custom" },
                "protocol" to protocol.trim().take(40).ifEmpty { "RAW" },
                "frequencyHz" to frequencyHz.coerceIn(0, 100_000).toLong(),
                "payload" to payload.trim().take(4096).ifEmpty { "0" },
                "notes" to notes?.trim()?.take(500)?.takeIf { it.isNotEmpty() },
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            docRef.set(data).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteVaultItem(itemId: String): Result<Unit> {
        val currentUid = auth.currentUser?.uid ?: "unauthenticated"
        val path = "users/$currentUid/vault_items/$itemId"
        return try {
            val uid = requireUserId()
            require(itemId.isNotBlank()) { "Vault item ID must not be blank" }
            db.collection("users").document(uid).collection("vault_items").document(itemId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- 3. Community Signal Packs (/community_packs/{packId}) ---

    fun observeCommunityPacks(currentUserId: String): Flow<List<CommunityPack>> = flow {
        if (currentUserId.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val path = "community_packs"
        emitAll(
            db.collection("community_packs")
                .whereEqualTo("visibility", "public")
                .snapshots()
                .map { snap ->
                    snap.toObjects(CommunityPack::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.importCount }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == currentUserId) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun publishCommunityPack(
        authorName: String,
        title: String,
        description: String,
        packType: String,
        category: String,
        protocol: String,
        frequencyHz: Int,
        payloadData: String
    ): Result<Unit> {
        var path = "community_packs"
        return try {
            val uid = requireUserId()
            val cleanTitle = title.trim().take(60)
            val cleanDesc = description.trim().take(240)
            val cleanPayload = payloadData.trim().take(4096)
            require(cleanTitle.length >= 3) { "Title must be at least 3 characters." }
            require(cleanDesc.length >= 3) { "Description must be at least 3 characters." }
            require(cleanPayload.isNotEmpty()) { "Signal payload data cannot be empty." }

            val safeAuthor = authorName.trim().take(40).let { if (it.length >= 2) it else "Explorer" }
            val safeType = if (packType in ALLOWED_PACK_TYPES) packType else "IR_SIGNAL"
            val docRef = db.collection("community_packs").document()
            path = docRef.path

            val payload = mapOf(
                "authorId" to uid,
                "authorName" to safeAuthor,
                "title" to cleanTitle,
                "description" to cleanDesc,
                "packType" to safeType,
                "category" to category.trim().take(40).ifEmpty { "TV" },
                "protocol" to protocol.trim().take(40).ifEmpty { "NEC" },
                "frequencyHz" to frequencyHz.coerceIn(0, 100_000).toLong(),
                "payloadData" to cleanPayload,
                "visibility" to "public",
                "importCount" to 0L,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun incrementCommunityPackImport(packId: String): Result<Unit> {
        val path = "community_packs/$packId"
        return try {
            requireUserId()
            require(packId.isNotBlank()) { "Pack ID cannot be blank" }
            db.collection("community_packs").document(packId).update(
                mapOf(
                    "importCount" to FieldValue.increment(1L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteCommunityPack(packId: String): Result<Unit> {
        val path = "community_packs/$packId"
        return try {
            requireUserId()
            require(packId.isNotBlank()) { "Pack ID cannot be blank" }
            db.collection("community_packs").document(packId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    companion object {
        private val ALLOWED_VAULT_TYPES = setOf("IR_SIGNAL", "IR_MACRO", "NFC_TAG", "BLE_BOOKMARK")
        private val ALLOWED_PACK_TYPES = setOf("IR_SIGNAL", "IR_MACRO", "NET_PRESET")
    }
}
