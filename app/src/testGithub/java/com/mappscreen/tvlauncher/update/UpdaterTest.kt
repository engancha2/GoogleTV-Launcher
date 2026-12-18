package com.mappscreen.tvlauncher.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdaterTest {
    @Test
    fun versionOrder() {
        assertTrue(Updater.compareVersions("0.2.0", "0.1.0") > 0)
        assertTrue(Updater.compareVersions("0.10.0", "0.9.9") > 0)
        assertTrue(Updater.compareVersions("1.0", "0.99.99") > 0)
        assertEquals(0, Updater.compareVersions("0.2", "0.2.0"))
        assertEquals(0, Updater.compareVersions("0.2.0", "0.2.0"))
        assertTrue(Updater.compareVersions("0.2.0", "0.2.1") < 0)
        // Suffixes don't make a version newer.
        assertEquals(0, Updater.compareVersions("0.3.0-beta", "0.3.0"))
    }
}
