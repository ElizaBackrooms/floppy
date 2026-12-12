package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        IrSignalEntity::class,
        IrMacroEntity::class,
        NfcTagEntity::class,
        BleBookmarkEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class DolphyDatabase : RoomDatabase() {
    abstract fun dolphyDao(): DolphyDao

    companion object {
        @Volatile
        private var INSTANCE: DolphyDatabase? = null

        fun getInstance(context: Context): DolphyDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    DolphyDatabase::class.java,
                    "dolphy_local_vault.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
