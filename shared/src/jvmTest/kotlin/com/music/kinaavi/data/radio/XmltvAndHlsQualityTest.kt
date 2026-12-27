package com.music.kinaavi.data.radio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class XmltvAndHlsQualityTest {

    private val guide = """
        <?xml version="1.0" encoding="UTF-8"?>
        <tv>
          <channel id="sun.tv"><display-name>Sun TV</display-name></channel>
          <programme start="20261227120000 +0530" stop="20261227130000 +0530" channel="sun.tv">
            <title>News &amp; Weather</title>
          </programme>
          <programme start="20261227130000 +0530" stop="20261227140000 +0530" channel="sun.tv">
            <title>Serial</title>
          </programme>
          <programme start="20261227120000 +0530" stop="20261227130000 +0530" channel="other.tv">
            <title>Other Channel Show</title>
          </programme>
        </tv>
    """.trimIndent()

    @Test
    fun xmltvParsesAndFiltersByChannel() {
        val slots = XmltvParser.parse(guide, channelId = "sun.tv")
        assertEquals(2, slots.size)
        assertEquals("News & Weather", slots[0].title)
        assertTrue(slots[0].endMs > slots[0].startMs)
        assertEquals(3, XmltvParser.parse(guide).size)
    }

    @Test
    fun epgNowNextUsesParsedSlots() {
        val slots = XmltvParser.parse(guide, channelId = "sun.tv")
        val now = XmltvParser.parseXmltvTime("20261227123000 +0530")
        val nowNext = EpgTimeline.nowNext(slots, now)
        assertEquals("News & Weather", nowNext.current?.title)
        assertEquals("Serial", nowNext.next?.title)
        assertEquals(0.5f, nowNext.progress, 0.01f)
    }

    private val master = """
        #EXTM3U
        #EXT-X-STREAM-INF:BANDWIDTH=4500000,RESOLUTION=1920x1080,CODECS="avc1.640028,mp4a.40.2"
        hd/index.m3u8
        #EXT-X-STREAM-INF:BANDWIDTH=900000,RESOLUTION=854x480
        sd/index.m3u8
        #EXT-X-STREAM-INF:BANDWIDTH=12000000,RESOLUTION=3840x2160
        https://cdn.example.com/uhd.m3u8
    """.trimIndent()

    @Test
    fun hlsMasterParsesRenditionsBestFirst() {
        val renditions = HlsQuality.parseMasterPlaylist(master, "https://example.com/live/master.m3u8")
        assertEquals(3, renditions.size)
        assertEquals(2160, renditions[0].height)
        assertEquals("https://cdn.example.com/uhd.m3u8", renditions[0].url)
        assertEquals("https://example.com/live/hd/index.m3u8", renditions[1].url)
        assertEquals(1080, renditions[1].height)
    }

    @Test
    fun hlsSelectHonoursCeilingAndLabels() {
        val renditions = HlsQuality.parseMasterPlaylist(master, "https://example.com/live/master.m3u8")
        assertEquals(480, HlsQuality.select(renditions, 1_500)?.height)
        assertEquals(2160, HlsQuality.select(renditions, null)?.height)
        assertEquals(480, HlsQuality.select(renditions, 100)?.height)
        assertTrue(renditions[1].qualityLabel().startsWith("1080p"))
    }

    @Test
    fun mediaPlaylistYieldsSingleRendition() {
        val media = "#EXTM3U\n#EXTINF:6.0,\nseg1.ts\n"
        val renditions = HlsQuality.parseMasterPlaylist(media, "https://example.com/live/index.m3u8")
        assertEquals(1, renditions.size)
        assertEquals("Auto", renditions[0].qualityLabel())
    }
}
