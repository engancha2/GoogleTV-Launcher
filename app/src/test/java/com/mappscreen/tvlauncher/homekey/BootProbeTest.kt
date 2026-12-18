package com.mappscreen.tvlauncher.homekey

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BootProbeTest {
    @Test
    fun firstConnectionAfterANewBootProbes() {
        assertTrue(BootProbe.firstBindAfterBoot(boot = 12, lastBoot = 11, uptimeMs = 40_000L))
        assertTrue(BootProbe.firstBindAfterBoot(boot = 1, lastBoot = -1, uptimeMs = 0L))
    }

    @Test
    fun sameBootProbesOnlyOnce() {
        assertFalse(BootProbe.firstBindAfterBoot(boot = 12, lastBoot = 12, uptimeMs = 40_000L))
    }

    @Test
    fun laterConnectionIsNotPartOfTheBoot() {
        // The person turned the service on (or it reconnected) long after the TV started.
        assertFalse(BootProbe.firstBindAfterBoot(boot = 12, lastBoot = 11, uptimeMs = BootProbe.BOOT_WINDOW_MS))
    }

    @Test
    fun unknownBootCountNeverProbes() {
        assertFalse(BootProbe.firstBindAfterBoot(boot = -1, lastBoot = -1, uptimeMs = 1_000L))
    }

    @Test
    fun firstConnectionAfterAnUpdateProbes() {
        val updated = 1_800_000_000_000L
        assertTrue(BootProbe.firstBindAfterUpdate(updated, lastUpdatedAt = updated - 86_400_000L, nowMs = updated + 5_000L))
        // First install: nothing stored yet.
        assertTrue(BootProbe.firstBindAfterUpdate(updated, lastUpdatedAt = 0L, nowMs = updated + 5_000L))
    }

    @Test
    fun sameUpdateProbesOnlyOnce() {
        val updated = 1_800_000_000_000L
        assertFalse(BootProbe.firstBindAfterUpdate(updated, lastUpdatedAt = updated, nowMs = updated + 5_000L))
    }

    @Test
    fun connectionLongAfterTheUpdateDoesNotProbe() {
        val updated = 1_800_000_000_000L
        // The service was turned on (or came back) long after the update: nothing was missed.
        assertFalse(BootProbe.firstBindAfterUpdate(updated, lastUpdatedAt = 0L, nowMs = updated + BootProbe.UPDATE_WINDOW_MS))
        // Clock set backwards.
        assertFalse(BootProbe.firstBindAfterUpdate(updated, lastUpdatedAt = 0L, nowMs = updated - 1_000L))
        assertFalse(BootProbe.firstBindAfterUpdate(0L, lastUpdatedAt = 0L, nowMs = 5_000L))
    }
}
