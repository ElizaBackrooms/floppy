package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "ir_signals")
data class IrSignalEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val remoteName: String,
    val category: String,
    val buttonLabel: String,
    val protocol: String,
    val frequencyHz: Int,
    val patternCsv: String,
    val isBuiltIn: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "ir_macros")
data class IrMacroEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val description: String,
    val signalIdsCsv: String,
    val delayMs: Int = 350,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "nfc_tags")
data class NfcTagEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val label: String,
    val category: String,
    val uidHex: String,
    val techList: String,
    val atqaHex: String,
    val sakHex: String,
    val ndefSummary: String,
    val rawHexDump: String,
    val notes: String = "",
    val scannedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "ble_bookmarks")
data class BleBookmarkEntity(
    @PrimaryKey val address: String,
    val name: String,
    val manufacturer: String,
    val lastRssi: Int,
    val servicesSummary: String,
    val notes: String = "",
    val savedAt: Long = System.currentTimeMillis()
)
