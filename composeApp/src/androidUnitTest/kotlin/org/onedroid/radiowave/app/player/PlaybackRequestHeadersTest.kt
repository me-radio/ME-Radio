package org.onedroid.radiowave.app.player

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

class PlaybackRequestHeadersTest {

    @Test
    fun noRefererSendsOnlyAccept() {
        assertEquals(mapOf("Accept" to "*/*"), playbackRequestHeaders(null))
    }

    @Test
    fun masperoRefererGetsMasperoOrigin() {
        val headers = playbackRequestHeaders("https://www.maspero.eg/live")
        assertEquals("https://www.maspero.eg/live", headers["Referer"])
        assertEquals("https://www.maspero.eg", headers["Origin"])
    }

    @Test
    fun masperoSubdomainGetsMasperoOrigin() {
        val headers = playbackRequestHeaders("https://radio.maspero.eg:443/live")
        assertEquals("https://www.maspero.eg", headers["Origin"])
    }

    @Test
    fun otherRefererDoesNotGetMasperoOrigin() {
        val headers = playbackRequestHeaders("https://www.nogoumfm.net/live-radio-stream/")
        assertEquals("https://www.nogoumfm.net/live-radio-stream/", headers["Referer"])
        assertFalse(headers.containsKey("Origin"))
    }

    @Test
    fun lookalikeHostDoesNotGetMasperoOrigin() {
        val headers = playbackRequestHeaders("https://maspero.eg.evil.example/live")
        assertFalse(headers.containsKey("Origin"))
    }
}
