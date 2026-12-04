package com.music.kinaavi.data

import com.music.kinaavi.data.audio.FlacForensics
import com.music.kinaavi.data.radio.RadioBrowserClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FlacForensicsAndRadioTest {

    @Test
    fun `analyzeFlacHeader detects genuine 24-bit 96kHz FLAC with MD5`() {
        // fLaC + STREAMINFO block (type 0, length 34)
        // Sample rate 96000 (0x17700), 2 channels (1), 24-bit (23), total samples 480000
        val header = ByteArray(48)
        header[0] = 'f'.code.toByte()
        header[1] = 'L'.code.toByte()
        header[2] = 'a'.code.toByte()
        header[3] = 'C'.code.toByte()
        header[4] = 0x80.toByte() // last metadata block, type 0
        header[5] = 0x00
        header[6] = 0x00
        header[7] = 34 // length = 34
        // Bytes 18..25: 20-bit sampleRate (96000 = 0x17700), 3-bit (ch-1=1), 5-bit (bps-1=23), 36-bit samples
        header[18] = 0x17
        header[19] = 0x70
        header[20] = 0x03 // (0 << 4) | ((1 & 0x7) << 1) | ((23 >> 4) & 0x1)
        header[21] = 0x70 // ((23 & 0xF) << 4) | 0
        // Non-zero MD5 in bytes 26..41
        header[26] = 0xAB.toByte()
        header[41] = 0xCD.toByte()

        val report = FlacForensics.analyzeFlacHeader(header)
        assertNotNull(report)
        assertEquals(96_000, report!!.sampleRateHz)
        assertEquals(24, report.bitDepth)
        assertEquals(2, report.channels)
        assertTrue(report.hasMd5Signature)
        assertEquals(FlacForensics.Verdict.GENUINE_HIRES, report.verdict)
    }

    @Test
    fun `isZeroPadded24Bit detects fake 16-bit padded to 24-bit`() {
        val fake24Bit = IntArray(200) { idx -> ((idx + 1) shl 8) }
        assertTrue(FlacForensics.isZeroPadded24Bit(fake24Bit))

        val real24Bit = IntArray(200) { idx -> ((idx + 1) shl 8) or ((idx % 250) + 1) }
        assertFalse(FlacForensics.isZeroPadded24Bit(real24Bit))
    }

    @Test
    fun `curated FLAC radio stations are registered and surfaced`() {
        val shelves = RadioBrowserClient.instantRadioShelves()
        val flacShelf = shelves.firstOrNull { it.title.contains("CD-Quality FLAC Radio") }
        assertNotNull(flacShelf)
        assertEquals(21, flacShelf!!.items.size)

        val rp = RadioBrowserClient.stationFor("radio:radio_paradise_flac")
        assertNotNull(rp)
        assertEquals("https://stream.radioparadise.com/flac", rp!!.streamUrl)

        val croJazz = RadioBrowserClient.stationFor("radio:cesnet_cro_jazz_flac")
        assertNotNull(croJazz)
        assertEquals("https://amp.cesnet.cz:8443/cro-jazz.flac", croJazz!!.streamUrl)
    }
}
