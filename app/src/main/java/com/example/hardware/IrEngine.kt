package com.example.hardware

import android.content.Context
import android.hardware.ConsumerIrManager
import com.example.data.local.IrSignalEntity
import kotlin.math.roundToInt

data class IrHardwareInfo(
    val hasEmitter: Boolean,
    val frequencyRangesLabel: String
)

data class IrTransmitResult(
    val transmittedHardware: Boolean,
    val frequencyHz: Int,
    val pattern: IntArray,
    val message: String,
    val timestampMs: Long = System.currentTimeMillis()
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is IrTransmitResult) return false
        return transmittedHardware == other.transmittedHardware &&
            frequencyHz == other.frequencyHz &&
            pattern.contentEquals(other.pattern) &&
            message == other.message &&
            timestampMs == other.timestampMs
    }

    override fun hashCode(): Int {
        var result = transmittedHardware.hashCode()
        result = 31 * result + frequencyHz
        result = 31 * result + pattern.contentHashCode()
        result = 31 * result + message.hashCode()
        result = 31 * result + timestampMs.hashCode()
        return result
    }
}

/**
 * Pure local Infrared protocol encoder & Android ConsumerIrManager wrapper.
 * Supports real NEC, Samsung32, Sony SIRC-12, Pronto Hex, and raw microsecond pulse arrays.
 */
class IrEngine(context: Context) {
    private val irManager: ConsumerIrManager? =
        context.getSystemService(Context.CONSUMER_IR_SERVICE) as? ConsumerIrManager

    fun probeHardware(): IrHardwareInfo {
        val mgr = irManager ?: return IrHardwareInfo(false, "IR service unavailable")
        val hasIr = runCatching { mgr.hasIrEmitter() }.getOrDefault(false)
        if (!hasIr) {
            return IrHardwareInfo(false, "No built-in IR blaster on this device")
        }
        val ranges = runCatching { mgr.carrierFrequencies }.getOrNull()
        val label = if (ranges.isNullOrEmpty()) {
            "38 kHz standard carrier"
        } else {
            ranges.joinToString(", ") { "${it.minFrequency / 1000}–${it.maxFrequency / 1000} kHz" }
        }
        return IrHardwareInfo(true, label)
    }

    fun transmit(frequencyHz: Int, pattern: IntArray, label: String): IrTransmitResult {
        if (pattern.isEmpty() || frequencyHz <= 0) {
            return IrTransmitResult(false, frequencyHz, pattern, "Invalid IR timing pattern")
        }
        val mgr = irManager
        val hasIr = mgr != null && runCatching { mgr.hasIrEmitter() }.getOrDefault(false)
        return if (hasIr && mgr != null) {
            try {
                mgr.transmit(frequencyHz, pattern)
                IrTransmitResult(
                    transmittedHardware = true,
                    frequencyHz = frequencyHz,
                    pattern = pattern,
                    message = "Transmitted $label @ ${frequencyHz / 1000} kHz (${pattern.size} pulses)"
                )
            } catch (e: Exception) {
                IrTransmitResult(
                    transmittedHardware = false,
                    frequencyHz = frequencyHz,
                    pattern = pattern,
                    message = "IR hardware error: ${e.localizedMessage ?: "transmission rejected"}"
                )
            }
        } else {
            IrTransmitResult(
                transmittedHardware = false,
                frequencyHz = frequencyHz,
                pattern = pattern,
                message = "No IR emitter on this device — waveform preview rendered for $label (${frequencyHz / 1000} kHz)"
            )
        }
    }

    companion object {
        fun parsePatternCsv(csv: String): IntArray =
            csv.split(",", " ", ";", "\n")
                .mapNotNull { it.trim().toIntOrNull() }
                .filter { it > 0 }
                .toIntArray()

        fun formatPatternCsv(pattern: IntArray): String = pattern.joinToString(",")

        /**
         * Encodes standard 32-bit NEC IR frame (38 kHz, LSB-first).
         */
        fun encodeNec(address: Int, command: Int): IntArray {
            val addrLow = address and 0xFF
            val addrHigh = if (address > 0xFF) (address shr 8) and 0xFF else (addrLow.inv() and 0xFF)
            val cmdLow = command and 0xFF
            val cmdHigh = cmdLow.inv() and 0xFF
            val frame = (addrLow) or (addrHigh shl 8) or (cmdLow shl 16) or (cmdHigh shl 24)
            val pulses = ArrayList<Int>(68)
            pulses.add(9000)
            pulses.add(4500)
            for (bit in 0 until 32) {
                pulses.add(562)
                pulses.add(if (((frame ushr bit) and 1) == 1) 1687 else 562)
            }
            pulses.add(562)
            pulses.add(40000)
            return pulses.toIntArray()
        }

        /**
         * Encodes standard Samsung32 IR frame (38 kHz, 4500/4500 leader).
         */
        fun encodeSamsung32(address: Int, command: Int): IntArray {
            val addr = address and 0xFF
            val cmd = command and 0xFF
            val cmdInv = cmd.inv() and 0xFF
            val frame = addr or (addr shl 8) or (cmd shl 16) or (cmdInv shl 24)
            val pulses = ArrayList<Int>(68)
            pulses.add(4500)
            pulses.add(4500)
            for (bit in 0 until 32) {
                pulses.add(560)
                pulses.add(if (((frame ushr bit) and 1) == 1) 1690 else 560)
            }
            pulses.add(560)
            pulses.add(45000)
            return pulses.toIntArray()
        }

        /**
         * Encodes Sony SIRC-12 frame (40 kHz, 2400/600 header, 7-bit command + 5-bit device).
         */
        fun encodeSonySirc12(device: Int, command: Int): IntArray {
            val frame = (command and 0x7F) or ((device and 0x1F) shl 7)
            val pulses = ArrayList<Int>(28)
            pulses.add(2400)
            pulses.add(600)
            for (bit in 0 until 12) {
                pulses.add(if (((frame ushr bit) and 1) == 1) 1200 else 600)
                pulses.add(600)
            }
            return pulses.toIntArray()
        }

        /**
         * Parses standard Pronto Hex (0000 <freqCode> <seq1Len> <seq2Len> <pulses...>)
         * into (frequencyHz, microsecondIntArray), or returns null if invalid.
         */
        fun parseProntoHex(pronto: String): Pair<Int, IntArray>? {
            val words = pronto.trim().split(Regex("\\s+"))
                .mapNotNull { it.toIntOrNull(16) }
            if (words.size < 6 || words[0] != 0x0000 || words[1] <= 0) return null
            val frequencyHz = (1_000_000.0 / (words[1] * 0.241246)).roundToInt()
            val periodUs = 1_000_000.0 / frequencyHz
            val rawCycles = words.drop(4)
            if (rawCycles.isEmpty()) return null
            val microseconds = rawCycles.map { (it * periodUs).roundToInt().coerceAtLeast(50) }.toIntArray()
            return frequencyHz to microseconds
        }

        /**
         * Built-in standard local remote database using genuine NEC, Samsung32, and Sony SIRC protocols.
         */
        fun builtInSeedSignals(): List<IrSignalEntity> = buildList {
            fun addSamsung(label: String, cmd: Int) {
                add(
                    IrSignalEntity(
                        remoteName = "Samsung TV",
                        category = "TV",
                        buttonLabel = label,
                        protocol = "Samsung32",
                        frequencyHz = 38000,
                        patternCsv = formatPatternCsv(encodeSamsung32(0x07, cmd)),
                        isBuiltIn = true
                    )
                )
            }
            addSamsung("Power", 0x02)
            addSamsung("Mute", 0x0F)
            addSamsung("Vol +", 0x07)
            addSamsung("Vol -", 0x0B)
            addSamsung("Ch +", 0x12)
            addSamsung("Ch -", 0x10)
            addSamsung("Source", 0x01)
            addSamsung("Menu", 0x1A)
            addSamsung("Up", 0x60)
            addSamsung("Down", 0x61)
            addSamsung("Left", 0x65)
            addSamsung("Right", 0x62)
            addSamsung("OK", 0x68)

            fun addLg(label: String, cmd: Int) {
                add(
                    IrSignalEntity(
                        remoteName = "LG TV",
                        category = "TV",
                        buttonLabel = label,
                        protocol = "NEC",
                        frequencyHz = 38000,
                        patternCsv = formatPatternCsv(encodeNec(0x04, cmd)),
                        isBuiltIn = true
                    )
                )
            }
            addLg("Power", 0x08)
            addLg("Mute", 0x09)
            addLg("Vol +", 0x02)
            addLg("Vol -", 0x03)
            addLg("Ch +", 0x00)
            addLg("Ch -", 0x01)
            addLg("Input", 0x0B)
            addLg("Menu", 0x43)
            addLg("Up", 0x40)
            addLg("Down", 0x41)
            addLg("Left", 0x07)
            addLg("Right", 0x06)
            addLg("OK", 0x44)

            fun addSony(label: String, cmd: Int) {
                add(
                    IrSignalEntity(
                        remoteName = "Sony Bravia",
                        category = "TV",
                        buttonLabel = label,
                        protocol = "SIRC-12",
                        frequencyHz = 40000,
                        patternCsv = formatPatternCsv(encodeSonySirc12(0x01, cmd)),
                        isBuiltIn = true
                    )
                )
            }
            addSony("Power", 0x15)
            addSony("Mute", 0x14)
            addSony("Vol +", 0x12)
            addSony("Vol -", 0x13)
            addSony("Ch +", 0x10)
            addSony("Ch -", 0x11)
            addSony("Input", 0x25)
            addSony("Menu", 0x60)
            addSony("Up", 0x74)
            addSony("Down", 0x75)
            addSony("Left", 0x34)
            addSony("Right", 0x33)
            addSony("OK", 0x65)

            fun addEpson(label: String, cmd: Int) {
                add(
                    IrSignalEntity(
                        remoteName = "Epson Projector",
                        category = "Projector",
                        buttonLabel = label,
                        protocol = "NEC",
                        frequencyHz = 38000,
                        patternCsv = formatPatternCsv(encodeNec(0x8355, cmd)),
                        isBuiltIn = true
                    )
                )
            }
            addEpson("Power", 0x90)
            addEpson("Source", 0x91)
            addEpson("Freeze", 0x92)
            addEpson("A/V Mute", 0x93)
            addEpson("Vol +", 0x94)
            addEpson("Vol -", 0x95)
            addEpson("Menu", 0x96)
            addEpson("OK", 0x97)

            fun addLed(label: String, cmd: Int) {
                add(
                    IrSignalEntity(
                        remoteName = "RGB LED Strip",
                        category = "Lighting",
                        buttonLabel = label,
                        protocol = "NEC",
                        frequencyHz = 38000,
                        patternCsv = formatPatternCsv(encodeNec(0x00, cmd)),
                        isBuiltIn = true
                    )
                )
            }
            addLed("Power", 0x40)
            addLed("Bright +", 0x5C)
            addLed("Bright -", 0x5D)
            addLed("Red", 0x58)
            addLed("Green", 0x59)
            addLed("Blue", 0x45)
            addLed("White", 0x44)
            addLed("Flash", 0x0B)
            addLed("Fade", 0x13)
        }
    }
}
