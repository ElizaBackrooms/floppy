package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface DolphyDao {
    // Infrared Signals
    @Query("SELECT * FROM ir_signals ORDER BY isBuiltIn DESC, remoteName ASC, id ASC")
    fun observeIrSignals(): Flow<List<IrSignalEntity>>

    @Query("SELECT COUNT(*) FROM ir_signals")
    suspend fun countIrSignals(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertIrSignal(signal: IrSignalEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertIrSignals(signals: List<IrSignalEntity>)

    @Query("DELETE FROM ir_signals WHERE id = :id AND isBuiltIn = 0")
    suspend fun deleteCustomIrSignal(id: Long)

    // Infrared Macros
    @Query("SELECT * FROM ir_macros ORDER BY createdAt DESC")
    fun observeIrMacros(): Flow<List<IrMacroEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertIrMacro(macro: IrMacroEntity): Long

    @Query("DELETE FROM ir_macros WHERE id = :id")
    suspend fun deleteIrMacro(id: Long)

    // NFC Tags Vault
    @Query("SELECT * FROM nfc_tags ORDER BY scannedAt DESC")
    fun observeNfcTags(): Flow<List<NfcTagEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertNfcTag(tag: NfcTagEntity): Long

    @Query("DELETE FROM nfc_tags WHERE id = :id")
    suspend fun deleteNfcTag(id: Long)

    // BLE Bookmarks
    @Query("SELECT * FROM ble_bookmarks ORDER BY savedAt DESC")
    fun observeBleBookmarks(): Flow<List<BleBookmarkEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBleBookmark(bookmark: BleBookmarkEntity)

    @Query("DELETE FROM ble_bookmarks WHERE address = :address")
    suspend fun deleteBleBookmark(address: String)
}
