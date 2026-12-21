package com.wa.beastclient.core.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The version numbers the About screen shows and the updater compares.
 *
 * These two decisions were both wrong in the build Mohammed installed: the version code came from a
 * shallow clone so every APK carried the same one, and the updater compared the release tag
 * ("build-43") with a version name, which reads as version 43 and reports an update forever.
 */
class InstalledVersionTest {

    @Test
    fun theBuildNumberComesBackOutOfTheVersionCode() {
        // (2,000,000 + 1014) * 10 + 2 is what the CI produces for the arm64 build of commit 1014.
        assertEquals(1014, InstalledVersion.buildNumberFromVersionCode(20_010_142L))
        assertEquals(1014, InstalledVersion.buildNumberFromVersionCode(20_010_140L))
    }

    @Test
    fun anOldStyleVersionCodeHasNoBuildNumber() {
        assertNull(InstalledVersion.buildNumberFromVersionCode(200_992L))
        assertNull(InstalledVersion.buildNumberFromVersionCode(0L))
    }

    @Test
    fun releaseTagsGiveTheBuildNumber() {
        assertEquals(43, InstalledVersion.buildNumberFromTag("build-43"))
        assertEquals(43, InstalledVersion.buildNumberFromTag("vbuild-43"))
        assertEquals(7, InstalledVersion.buildNumberFromTag("7"))
        assertNull(InstalledVersion.buildNumberFromTag("nightly"))
    }

    @Test
    fun theLabelCarriesBothNumbersSoTwoBuildsNeverLookAlike() {
        assertEquals("0.2.0-build.1014 (20010142)", InstalledVersion.formatLabel("0.2.0-build.1014", 20_010_142L))
        assertTrue(InstalledVersion.formatLabel("1.0", 5L).contains("5"))
    }
}
