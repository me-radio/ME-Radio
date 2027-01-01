package org.onedroid.radiowave.data.mappers

import org.onedroid.radiowave.data.dto.MEStationDto
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class RadioMappersTest {

    private fun station(
        stream: String? = "https://example.com/live.m3u8",
        streamReferer: String? = "https://example.com/"
    ) = MEStationDto(
        id = "station-1",
        name = "محطة تجريبية",
        frequency = "100.6 FM",
        category = "منوعات",
        stream = stream,
        masperoName = "محطة تجريبيه",
        streamReferer = streamReferer
    )

    @Test
    fun `hls stream is detected`() {
        val radio = station().toRadio()

        assertEquals(1, radio.hls)
        assertEquals("https://example.com/live.m3u8", radio.url)
        assertEquals("https://example.com/live.m3u8", radio.urlResolved)
    }

    @Test
    fun `uppercase M3U8 extension is detected as hls`() {
        val radio = station(stream = "https://example.com/LIVE.M3U8?token=abc").toRadio()

        assertEquals(1, radio.hls)
    }

    @Test
    fun `non hls stream is not marked as hls`() {
        val radio = station(stream = "https://example.com/live.mp3").toRadio()

        assertEquals(0, radio.hls)
        assertEquals("https://example.com/live.mp3", radio.url)
    }

    @Test
    fun `null stream maps to empty url and no hls`() {
        val radio = station(stream = null).toRadio()

        assertEquals("", radio.url)
        assertNull(radio.urlResolved)
        assertEquals(0, radio.hls)
    }

    @Test
    fun `catalog fields are mapped`() {
        val radio = station().toRadio()

        assertEquals("station-1", radio.id)
        assertEquals("محطة تجريبية", radio.name)
        assertEquals(listOf("منوعات"), radio.tags)
        assertEquals("منوعات", radio.category)
        assertEquals("100.6 FM", radio.frequency)
        assertEquals("100.6 FM", radio.state)
        assertEquals("مصر", radio.country)
        assertEquals("EG", radio.iso)
        assertEquals(listOf("Arabic"), radio.language)
        assertEquals("محطة تجريبيه", radio.masperoName)
        assertEquals("https://example.com/", radio.homepage)
        assertEquals("https://example.com/", radio.streamReferer)
    }
}
