package com.example.data.remote

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class CloudUserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val companionName: String = "Echo",
    val xp: Long = 25L,
    val irTransmits: Long = 0L,
    val nfcReads: Long = 0L,
    val bleScans: Long = 0L,
    val netProbes: Long = 0L,
    val darkTheme: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CloudVaultItem(
    @DocumentId val id: String = "",
    val userId: String = "",
    val itemType: String = "IR_SIGNAL",
    val title: String = "",
    val subtitle: String = "",
    val category: String = "Custom",
    val protocol: String = "RAW",
    val frequencyHz: Long = 0L,
    val payload: String = "",
    val notes: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CommunityPack(
    @DocumentId val id: String = "",
    val authorId: String = "",
    val authorName: String = "Explorer",
    val title: String = "",
    val description: String = "",
    val packType: String = "IR_SIGNAL",
    val category: String = "TV",
    val protocol: String = "NEC",
    val frequencyHz: Long = 38000L,
    val payloadData: String = "",
    val visibility: String = "public",
    val importCount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

sealed interface CloudUiState<out T> {
    data object Loading : CloudUiState<Nothing>
    data class Success<T>(val data: T) : CloudUiState<T>
    data class Error(val message: String) : CloudUiState<Nothing>
}
