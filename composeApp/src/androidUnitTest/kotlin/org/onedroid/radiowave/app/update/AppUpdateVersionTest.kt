package org.onedroid.radiowave.app.update

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AppUpdateVersionTest {
    @Test
    fun fullVersionCodeTagIsUsedAsIs() {
        // Tag must equal the APK versionCode so pre-offset updaters
        // (<= 1.559), which compare them directly, accept the download.
        assertEquals(100_570L, releaseTagToVersionCode("v100570"))
    }

    @Test
    fun legacyOffsetTransitionTagGetsOffset() {
        // v563/v568 shipped APKs with versionCode 100563/100568.
        assertEquals(100_563L, releaseTagToVersionCode("v563"))
        assertEquals(100_568L, releaseTagToVersionCode("v568"))
    }

    @Test
    fun invalidTagIsRejected() {
        assertNull(releaseTagToVersionCode(""))
        assertNull(releaseTagToVersionCode("release-570"))
    }

    @Test
    fun archiveCheckAcceptsAnnouncedVersionCode() {
        assertTrue(100_570L in expectedArchiveVersionCodes(100_570L))
        assertTrue(100_568L in expectedArchiveVersionCodes(100_568L))
    }
}
