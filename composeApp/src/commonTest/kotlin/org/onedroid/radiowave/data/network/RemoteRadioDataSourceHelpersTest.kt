package org.onedroid.radiowave.data.network

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class NormalizeStationNameTest {

    @Test
    fun `removes tatweel`() {
        assertEquals("البرنامجالعام", normalizeStationName("البرنــامج العام"))
    }

    @Test
    fun `removes arabic diacritics`() {
        assertEquals("البرنامجالعام", normalizeStationName("الْبَرْنَامَج الْعَام"))
    }

    @Test
    fun `removes all whitespace and trims`() {
        assertEquals("نجومافام", normalizeStationName("  نجوم  اف\tام  "))
    }

    @Test
    fun `lowercases latin letters`() {
        assertEquals("nogoumfm", normalizeStationName("Nogoum FM"))
    }

    @Test
    fun `names differing only by diacritics and spacing match`() {
        assertEquals(
            normalizeStationName("إذاعة القرآن الكريم"),
            normalizeStationName("إذاعة  الْقُرْآن الْكَرِيم")
        )
    }
}

class IsValidLiveStreamUrlTest {

    @Test
    fun `accepts https hls playlist`() {
        assertTrue(isValidLiveStreamUrl("https://cdn.example.com/live.m3u8"))
    }

    @Test
    fun `accepts https hls playlist with signed query and uppercase extension`() {
        assertTrue(isValidLiveStreamUrl("https://cdn.example.com/LIVE.M3U8?token=abc123"))
    }

    @Test
    fun `accepts url with surrounding whitespace`() {
        assertTrue(isValidLiveStreamUrl("  https://cdn.example.com/live.m3u8  "))
    }

    @Test
    fun `rejects http url`() {
        assertFalse(isValidLiveStreamUrl("http://cdn.example.com/live.m3u8"))
    }

    @Test
    fun `rejects non hls https url`() {
        assertFalse(isValidLiveStreamUrl("https://cdn.example.com/live.mp3"))
    }

    @Test
    fun `rejects null blank and garbage`() {
        assertFalse(isValidLiveStreamUrl(null))
        assertFalse(isValidLiveStreamUrl(""))
        assertFalse(isValidLiveStreamUrl("   "))
        assertFalse(isValidLiveStreamUrl("not a url"))
    }
}

class IsCatalogCacheFreshTest {

    private val ttlMs = 6L * 60 * 60 * 1000
    private val nowMs = 1_000_000_000L

    @Test
    fun `fresh within ttl`() {
        assertTrue(isCatalogCacheFresh(nowMs - 60_000, nowMs, ttlMs, forceRefresh = false))
        assertTrue(isCatalogCacheFresh(nowMs - ttlMs + 1, nowMs, ttlMs, forceRefresh = false))
    }

    @Test
    fun `stale at and after ttl`() {
        assertFalse(isCatalogCacheFresh(nowMs - ttlMs, nowMs, ttlMs, forceRefresh = false))
        assertFalse(isCatalogCacheFresh(nowMs - ttlMs - 1, nowMs, ttlMs, forceRefresh = false))
    }

    @Test
    fun `force refresh always bypasses cache`() {
        assertFalse(isCatalogCacheFresh(nowMs, nowMs, ttlMs, forceRefresh = true))
    }

    @Test
    fun `unknown fetch time is stale`() {
        assertFalse(isCatalogCacheFresh(0L, nowMs, ttlMs, forceRefresh = false))
    }

    @Test
    fun `clock moving backwards is stale`() {
        assertFalse(isCatalogCacheFresh(nowMs + 60_000, nowMs, ttlMs, forceRefresh = false))
    }
}
