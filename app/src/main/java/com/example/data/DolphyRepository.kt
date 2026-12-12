package com.example.data

import com.example.data.local.BleBookmarkEntity
import com.example.data.local.DolphyDao
import com.example.data.local.IrMacroEntity
import com.example.data.local.IrSignalEntity
import com.example.data.local.NfcTagEntity
import com.example.hardware.IrEngine
import kotlinx.coroutines.flow.Flow

class DolphyRepository(private val dao: DolphyDao) {
    val irSignals: Flow<List<IrSignalEntity>> = dao.observeIrSignals()
    val irMacros: Flow<List<IrMacroEntity>> = dao.observeIrMacros()
    val nfcTags: Flow<List<NfcTagEntity>> = dao.observeNfcTags()
    val bleBookmarks: Flow<List<BleBookmarkEntity>> = dao.observeBleBookmarks()

    suspend fun ensureBuiltInIrSignalsSeeded() {
        if (dao.countIrSignals() == 0) {
            dao.insertIrSignals(IrEngine.builtInSeedSignals())
        }
    }

    suspend fun saveIrSignal(signal: IrSignalEntity): Long = dao.insertIrSignal(signal)

    suspend fun deleteCustomIrSignal(id: Long) = dao.deleteCustomIrSignal(id)

    suspend fun saveIrMacro(macro: IrMacroEntity): Long = dao.insertIrMacro(macro)

    suspend fun deleteIrMacro(id: Long) = dao.deleteIrMacro(id)

    suspend fun saveNfcTag(tag: NfcTagEntity): Long = dao.insertNfcTag(tag)

    suspend fun deleteNfcTag(id: Long) = dao.deleteNfcTag(id)

    suspend fun saveBleBookmark(bookmark: BleBookmarkEntity) = dao.upsertBleBookmark(bookmark)

    suspend fun deleteBleBookmark(address: String) = dao.deleteBleBookmark(address)
}
