package com.example

import com.example.data.local.CompanionState
import com.example.hardware.IrEngine
import com.example.hardware.IrTransmitResult
import com.example.hardware.OnlineNetEngine
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {

    @Test
    fun `ir engine encodes valid NEC Samsung32 and Sony SIRC12 frames`() {
        val nec = IrEngine.encodeNec(0x04, 0x08)
        assertEquals(68, nec.size)
        assertEquals(9000, nec[0])
        assertEquals(4500, nec[1])

        val samsung = IrEngine.encodeSamsung32(0x07, 0x02)
        assertEquals(68, samsung.size)
        assertEquals(4500, samsung[0])
        assertEquals(4500, samsung[1])

        val sony = IrEngine.encodeSonySirc12(0x01, 0x15)
        assertEquals(26, sony.size)
        assertEquals(2400, sony[0])
        assertEquals(600, sony[1])
    }

    @Test
    fun `ir engine parses Pronto Hex and rejects malformed payloads`() {
        val pronto = "0000 006D 0000 0004 0156 00AB 0016 0016 0016 0040 0016 05F0"
        val parsed = IrEngine.parseProntoHex(pronto)
        assertNotNull(parsed)
        val (freqHz, pattern) = parsed!!
        assertTrue(freqHz in 37000..39000)
        assertEquals(8, pattern.size)

        assertNull(IrEngine.parseProntoHex("1234 006D 0000 0004"))
        assertNull(IrEngine.parseProntoHex("not hex at all"))
    }

    @Test
    fun `ir engine parses csv patterns and IrTransmitResult equality works by content`() {
        val parsed = IrEngine.parsePatternCsv("9000, 4500; 560 -5 0 1690")
        assertArrayEquals(intArrayOf(9000, 4500, 560, 1690), parsed)

        val a = IrTransmitResult(false, 38000, intArrayOf(9000, 4500), "ok", 100L)
        val b = IrTransmitResult(false, 38000, intArrayOf(9000, 4500), "ok", 100L)
        assertEquals(a, b)
        assertEquals(a.hashCode(), b.hashCode())
    }

    @Test
    fun `online net engine sanitizes URLs and rejects invalid host input`() = runTest {
        val engine = OnlineNetEngine()
        assertEquals("cloudflare.com", engine.sanitizeHostInput("https://cloudflare.com/cdn-cgi/trace?a=1"))
        assertEquals("example.org", engine.sanitizeHostInput("http://example.org:8080/path"))
        assertEquals("2606:4700:4700::1111", engine.sanitizeHostInput("https://[2606:4700:4700::1111]/"))

        val invalid = engine.inspectOnlineTarget("   bad host with spaces  ")
        assertNotNull(invalid.errorMessage)
        assertTrue(invalid.resolvedIps.isEmpty())
    }

    @Test
    fun `companion state computes level progress and rank correctly`() {
        val rookie = CompanionState(xp = 25)
        assertEquals(1, rookie.level)
        assertEquals(0.25f, rookie.levelProgress, 0.001f)
        assertEquals("Reef Explorer", rookie.rankTitle)
        assertEquals(false, rookie.darkTheme)
        assertEquals(false, rookie.developerMode)

        val master = CompanionState(xp = 950)
        assertEquals(10, master.level)
        assertEquals(0.50f, master.levelProgress, 0.001f)
        assertEquals("Abyssal Signal Master", master.rankTitle)
    }
}
