package com.example.hardware

import android.content.Context
import android.nfc.NdefMessage
import android.nfc.NdefRecord
import android.nfc.NfcAdapter
import android.nfc.Tag
import android.nfc.tech.IsoDep
import android.nfc.tech.MifareClassic
import android.nfc.tech.MifareUltralight
import android.nfc.tech.Ndef
import android.nfc.tech.NfcA
import android.nfc.tech.NfcB
import android.nfc.tech.NfcF
import android.nfc.tech.NfcV
import java.nio.charset.Charset

enum class NfcHardwareState {
    ACTIVE,
    DISABLED,
    UNSUPPORTED
}

data class ScannedNfcTag(
    val uidHex: String,
    val techList: List<String>,
    val atqaHex: String,
    val sakHex: String,
    val maxTransceiveBytes: Int,
    val memorySummary: String,
    val ndefRecords: List<String>,
    val rawHexDump: String,
    val scannedAt: Long = System.currentTimeMillis()
)

/**
 * Pure local NFC hardware inspector using Android's NfcAdapter Reader Mode API.
 */
class NfcEngine(private val context: Context) {

    fun probeState(): NfcHardwareState {
        val adapter = NfcAdapter.getDefaultAdapter(context) ?: return NfcHardwareState.UNSUPPORTED
        return if (adapter.isEnabled) NfcHardwareState.ACTIVE else NfcHardwareState.DISABLED
    }

    fun parseTag(tag: Tag): ScannedNfcTag {
        val uidHex = tag.id?.toHexColon() ?: "UNKNOWN"
        val techShortNames = tag.techList.map { it.substringAfterLast('.') }
        var atqaHex = "N/A"
        var sakHex = "N/A"
        var maxTransceive = 0
        val memoryNotes = mutableListOf<String>()
        val rawDumpBuilder = StringBuilder()
        rawDumpBuilder.appendLine("UID: $uidHex (${tag.id?.size ?: 0} bytes)")
        rawDumpBuilder.appendLine("TECH: ${techShortNames.joinToString(", ")}")

        NfcA.get(tag)?.let { nfcA ->
            atqaHex = nfcA.atqa?.toHexColon() ?: "N/A"
            sakHex = String.format("0x%02X", nfcA.sak.toInt() and 0xFF)
            maxTransceive = nfcA.maxTransceiveLength
            rawDumpBuilder.appendLine("NFC-A ATQA: $atqaHex  SAK: $sakHex")
        }

        NfcB.get(tag)?.let { nfcB ->
            val appData = nfcB.applicationData?.toHexColon() ?: "none"
            rawDumpBuilder.appendLine("NFC-B AppData: $appData")
        }

        NfcF.get(tag)?.let { nfcF ->
            rawDumpBuilder.appendLine("NFC-F SystemCode: ${nfcF.systemCode?.toHexColon() ?: "none"}")
        }

        NfcV.get(tag)?.let { nfcV ->
            rawDumpBuilder.appendLine("NFC-V DSF ID: 0x${String.format("%02X", nfcV.dsfId.toInt() and 0xFF)}")
        }

        IsoDep.get(tag)?.let { isoDep ->
            val hist = isoDep.historicalBytes?.toHexColon() ?: isoDep.hiLayerResponse?.toHexColon()
            if (!hist.isNullOrEmpty()) {
                rawDumpBuilder.appendLine("ISO-DEP Historical: $hist")
            }
            memoryNotes.add("ISO 14443-4 Smart Card")
        }

        MifareClassic.get(tag)?.let { mfc ->
            memoryNotes.add("MIFARE Classic (${mfc.size} B, ${mfc.sectorCount} sectors)")
            rawDumpBuilder.appendLine("MIFARE Classic: ${mfc.size} bytes / ${mfc.sectorCount} sectors / ${mfc.blockCount} blocks")
        }

        MifareUltralight.get(tag)?.let { mfu ->
            val typeLabel = when (mfu.type) {
                MifareUltralight.TYPE_ULTRALIGHT -> "Ultralight (64 B)"
                MifareUltralight.TYPE_ULTRALIGHT_C -> "Ultralight C (192 B)"
                else -> "Ultralight / NTAG"
            }
            memoryNotes.add(typeLabel)
            rawDumpBuilder.appendLine("MIFARE $typeLabel")
        }

        val ndefDecoded = mutableListOf<String>()
        Ndef.get(tag)?.let { ndef ->
            memoryNotes.add("NDEF max ${ndef.maxSize} B (${if (ndef.isWritable) "Writable" else "Read-only"})")
            val message: NdefMessage? = ndef.cachedNdefMessage ?: runCatching {
                ndef.connect()
                val msg = ndef.ndefMessage
                ndef.close()
                msg
            }.getOrNull()

            if (message != null) {
                message.records.forEachIndexed { idx, record ->
                    val decoded = decodeNdefRecord(record)
                    ndefDecoded.add(decoded)
                    rawDumpBuilder.appendLine("NDEF[$idx] TNF=${record.tnf}: $decoded")
                    if (record.payload.isNotEmpty()) {
                        rawDumpBuilder.appendLine("  HEX: ${record.payload.take(48).toByteArray().toHexColon()}")
                    }
                }
            }
        }

        if (ndefDecoded.isEmpty()) {
            ndefDecoded.add("No NDEF payload present (raw tag / access credential)")
        }

        return ScannedNfcTag(
            uidHex = uidHex,
            techList = techShortNames,
            atqaHex = atqaHex,
            sakHex = sakHex,
            maxTransceiveBytes = maxTransceive,
            memorySummary = memoryNotes.joinToString(" • ").ifEmpty { "Standard Contactless Tag" },
            ndefRecords = ndefDecoded,
            rawHexDump = rawDumpBuilder.toString().trim()
        )
    }

    private fun decodeNdefRecord(record: NdefRecord): String {
        val payload = record.payload ?: return "Empty record"
        return when (record.tnf) {
            NdefRecord.TNF_WELL_KNOWN -> {
                when {
                    record.type.contentEquals(NdefRecord.RTD_TEXT) && payload.isNotEmpty() -> {
                        val isUtf16 = (payload[0].toInt() and 0x80) != 0
                        val langLen = payload[0].toInt() and 0x3F
                        val encoding = if (isUtf16) Charset.forName("UTF-16") else Charsets.UTF_8
                        val text = if (payload.size > 1 + langLen) {
                            String(payload, 1 + langLen, payload.size - 1 - langLen, encoding)
                        } else ""
                        "TEXT: $text"
                    }
                    record.type.contentEquals(NdefRecord.RTD_URI) && payload.isNotEmpty() -> {
                        val prefixCode = payload[0].toInt() and 0xFF
                        val prefix = URI_PREFIX_MAP.getOrElse(prefixCode) { "" }
                        val body = String(payload, 1, payload.size - 1, Charsets.UTF_8)
                        "URI: $prefix$body"
                    }
                    else -> "WELL_KNOWN (${String(record.type, Charsets.UTF_8)}): ${payload.size} B"
                }
            }
            NdefRecord.TNF_MIME_MEDIA -> {
                val mime = String(record.type, Charsets.UTF_8)
                val preview = String(payload, Charsets.UTF_8).take(80)
                "MIME ($mime): $preview"
            }
            NdefRecord.TNF_ABSOLUTE_URI -> "ABS_URI: ${String(payload, Charsets.UTF_8)}"
            NdefRecord.TNF_EXTERNAL_TYPE -> {
                val typeStr = String(record.type, Charsets.UTF_8)
                "EXT ($typeStr): ${payload.size} B"
            }
            else -> "RAW TNF(${record.tnf}): ${payload.size} bytes"
        }
    }

    companion object {
        private val URI_PREFIX_MAP = listOf(
            "", "http://www.", "https://www.", "http://", "https://", "tel:",
            "mailto:", "ftp://anonymous:anonymous@", "ftp://ftp.", "ftps://",
            "sftp://", "smb://", "nfs://", "ftp://", "dav://", "news:",
            "telnet://", "imap:", "rtsp://", "urn:", "pop:", "sip:", "sips:",
            "tftp:", "btspp://", "btl2cap://", "btgoep://", "tcpobex://",
            "irdaobex://", "file://", "urn:epc:id:", "urn:epc:tag:",
            "urn:epc:pat:", "urn:epc:raw:", "urn:epc:", "urn:nfc:"
        )

        private fun ByteArray.toHexColon(): String =
            joinToString(":") { String.format("%02X", it.toInt() and 0xFF) }
    }
}
