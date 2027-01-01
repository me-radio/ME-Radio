package org.onedroid.radiowave.data.dto

import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class MEStationDtoTest {

    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun `decodes station with all fields`() {
        val station = json.decodeFromString<MEStationDto>(
            """
            {
              "id": "nogoum-fm",
              "name": "نجوم إف إم",
              "frequency": "100.6 FM",
              "category": "منوعات",
              "stream": "https://example.com/nogoum.m3u8",
              "masperoName": "نجوم اف ام",
              "streamReferer": "https://example.com/"
            }
            """.trimIndent()
        )

        assertEquals("nogoum-fm", station.id)
        assertEquals("نجوم إف إم", station.name)
        assertEquals("100.6 FM", station.frequency)
        assertEquals("منوعات", station.category)
        assertEquals("https://example.com/nogoum.m3u8", station.stream)
        assertEquals("نجوم اف ام", station.masperoName)
        assertEquals("https://example.com/", station.streamReferer)
    }

    @Test
    fun `missing optional fields default to null`() {
        val station = json.decodeFromString<MEStationDto>(
            """{"id":"a","name":"محطة","frequency":"90 FM","category":"أخبار"}"""
        )

        assertNull(station.stream)
        assertNull(station.masperoName)
        assertNull(station.streamReferer)
    }

    @Test
    fun `unknown keys are ignored`() {
        val station = json.decodeFromString<MEStationDto>(
            """
            {"id":"a","name":"محطة","frequency":"90 FM","category":"أخبار",
             "futureField":123,"another":{"nested":true}}
            """.trimIndent()
        )

        assertEquals("a", station.id)
        assertEquals("محطة", station.name)
    }

    @Test
    fun `invalid json throws`() {
        assertFailsWith<SerializationException> {
            json.decodeFromString<MEStationDto>("not json")
        }
    }

    @Test
    fun `missing required field throws`() {
        assertFailsWith<SerializationException> {
            json.decodeFromString<MEStationDto>(
                """{"name":"محطة","frequency":"90 FM","category":"أخبار"}"""
            )
        }
    }

    @Test
    fun `decodes catalog list`() {
        val stations = json.decodeFromString<List<MEStationDto>>(
            """
            [
              {"id":"a","name":"الأولى","frequency":"90 FM","category":"أخبار"},
              {"id":"b","name":"الثانية","frequency":"91 FM","category":"رياضة",
               "stream":"https://example.com/b.m3u8"}
            ]
            """.trimIndent()
        )

        assertEquals(2, stations.size)
        assertEquals("b", stations[1].id)
        assertEquals("https://example.com/b.m3u8", stations[1].stream)
    }
}

class MasperoStreamDtoTest {

    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun `decodes live stream with all fields`() {
        val stream = json.decodeFromString<MasperoStreamDto>(
            """
            {"name":"البرنامج العام","frequency":"107.4 FM",
             "url":"https://cdn.example.com/general.m3u8?token=abc",
             "source":"https://www.maspero.eg/"}
            """.trimIndent()
        )

        assertEquals("البرنامج العام", stream.name)
        assertEquals("107.4 FM", stream.frequency)
        assertEquals("https://cdn.example.com/general.m3u8?token=abc", stream.url)
        assertEquals("https://www.maspero.eg/", stream.source)
    }

    @Test
    fun `missing optional fields default to null`() {
        val stream = json.decodeFromString<MasperoStreamDto>(
            """{"name":"البرنامج العام"}"""
        )

        assertNull(stream.frequency)
        assertNull(stream.url)
        assertNull(stream.source)
    }

    @Test
    fun `unknown keys are ignored in live feed list`() {
        val streams = json.decodeFromString<List<MasperoStreamDto>>(
            """[{"name":"أ","url":"https://example.com/a.m3u8","extra":"x"}]"""
        )

        assertEquals(1, streams.size)
        assertEquals("https://example.com/a.m3u8", streams[0].url)
    }
}
