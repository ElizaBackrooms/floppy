package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dolphyDataStore: DataStore<Preferences> by preferencesDataStore(name = "dolphy_local_prefs")

data class CompanionState(
    val name: String = "Echo",
    val xp: Int = 25,
    val irTransmits: Int = 0,
    val nfcReads: Int = 0,
    val bleScans: Int = 0,
    val lanProbes: Int = 0,
    val darkTheme: Boolean = false,
    val developerMode: Boolean = false
) {
    val level: Int
        get() = (xp / 100) + 1

    val levelProgress: Float
        get() = (xp % 100) / 100f

    val rankTitle: String
        get() = when {
            level >= 10 -> "Abyssal Signal Master"
            level >= 7 -> "Cyber Orca"
            level >= 5 -> "Wave Navigator"
            level >= 3 -> "Sonar Scout"
            else -> "Reef Explorer"
        }

    val moodQuote: String
        get() = when {
            irTransmits + nfcReads + bleScans + lanProbes == 0 ->
                "Ready to inspect IR, NFC, BLE, HID, LAN, Web TLS, or USB."
            level >= 5 ->
                "Sonar locks are sharp today. Hardware lab & Cloud Vault standing by."
            else ->
                "Keep probing signals — every scan boosts your Floppy rank!"
        }
}

class CompanionPreferences(private val context: Context) {
    private object Keys {
        val NAME = stringPreferencesKey("companion_name")
        val XP = intPreferencesKey("companion_xp")
        val IR_TRANSMITS = intPreferencesKey("ir_transmits")
        val NFC_READS = intPreferencesKey("nfc_reads")
        val BLE_SCANS = intPreferencesKey("ble_scans")
        val LAN_PROBES = intPreferencesKey("lan_probes")
        val DARK_THEME = booleanPreferencesKey("dark_theme")
        val DEVELOPER_MODE = booleanPreferencesKey("developer_mode")
    }

    val companionState: Flow<CompanionState> = context.dolphyDataStore.data.map { prefs ->
        CompanionState(
            name = prefs[Keys.NAME] ?: "Echo",
            xp = prefs[Keys.XP] ?: 25,
            irTransmits = prefs[Keys.IR_TRANSMITS] ?: 0,
            nfcReads = prefs[Keys.NFC_READS] ?: 0,
            bleScans = prefs[Keys.BLE_SCANS] ?: 0,
            lanProbes = prefs[Keys.LAN_PROBES] ?: 0,
            darkTheme = prefs[Keys.DARK_THEME] ?: false,
            developerMode = prefs[Keys.DEVELOPER_MODE] ?: false
        )
    }

    suspend fun setCompanionName(newName: String) {
        val sanitized = newName.trim().take(20).ifEmpty { "Echo" }
        context.dolphyDataStore.edit { it[Keys.NAME] = sanitized }
    }

    suspend fun setDarkTheme(enabled: Boolean) {
        context.dolphyDataStore.edit { it[Keys.DARK_THEME] = enabled }
    }

    suspend fun setDeveloperMode(enabled: Boolean) {
        context.dolphyDataStore.edit { it[Keys.DEVELOPER_MODE] = enabled }
    }

    suspend fun recordIrTransmit(xpDelta: Int = 8) {
        context.dolphyDataStore.edit { prefs ->
            prefs[Keys.IR_TRANSMITS] = (prefs[Keys.IR_TRANSMITS] ?: 0) + 1
            prefs[Keys.XP] = (prefs[Keys.XP] ?: 25) + xpDelta
        }
    }

    suspend fun recordNfcRead(xpDelta: Int = 20) {
        context.dolphyDataStore.edit { prefs ->
            prefs[Keys.NFC_READS] = (prefs[Keys.NFC_READS] ?: 0) + 1
            prefs[Keys.XP] = (prefs[Keys.XP] ?: 25) + xpDelta
        }
    }

    suspend fun recordBleScan(xpDelta: Int = 12) {
        context.dolphyDataStore.edit { prefs ->
            prefs[Keys.BLE_SCANS] = (prefs[Keys.BLE_SCANS] ?: 0) + 1
            prefs[Keys.XP] = (prefs[Keys.XP] ?: 25) + xpDelta
        }
    }

    suspend fun recordLanProbe(xpDelta: Int = 10) {
        context.dolphyDataStore.edit { prefs ->
            prefs[Keys.LAN_PROBES] = (prefs[Keys.LAN_PROBES] ?: 0) + 1
            prefs[Keys.XP] = (prefs[Keys.XP] ?: 25) + xpDelta
        }
    }

    suspend fun chirpCompanion() {
        context.dolphyDataStore.edit { prefs ->
            prefs[Keys.XP] = (prefs[Keys.XP] ?: 25) + 3
        }
    }

    suspend fun hydrateFromCloud(
        companionName: String,
        xp: Int,
        irTransmits: Int,
        nfcReads: Int,
        bleScans: Int,
        lanProbes: Int,
        darkTheme: Boolean
    ) {
        context.dolphyDataStore.edit { prefs ->
            val currentName = prefs[Keys.NAME]
            if (currentName.isNullOrBlank() || currentName == "Echo") {
                val safe = companionName.trim().take(20)
                if (safe.isNotEmpty()) prefs[Keys.NAME] = safe
            }
            prefs[Keys.XP] = maxOf(prefs[Keys.XP] ?: 25, xp)
            prefs[Keys.IR_TRANSMITS] = maxOf(prefs[Keys.IR_TRANSMITS] ?: 0, irTransmits)
            prefs[Keys.NFC_READS] = maxOf(prefs[Keys.NFC_READS] ?: 0, nfcReads)
            prefs[Keys.BLE_SCANS] = maxOf(prefs[Keys.BLE_SCANS] ?: 0, bleScans)
            prefs[Keys.LAN_PROBES] = maxOf(prefs[Keys.LAN_PROBES] ?: 0, lanProbes)
            if (!prefs.contains(Keys.DARK_THEME)) {
                prefs[Keys.DARK_THEME] = darkTheme
            }
        }
    }
}
