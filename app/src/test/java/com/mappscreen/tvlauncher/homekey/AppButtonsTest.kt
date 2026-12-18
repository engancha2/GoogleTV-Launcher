package com.mappscreen.tvlauncher.homekey

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AppButtonsTest {
    private val netflix = "com.netflix.ninja"
    private val amet = "tv.amet.video"
    private val buttons = mapOf(netflix to amet)

    @Test
    fun buttonAppOpensTheChosenApp() {
        assertEquals(amet, AppButtons.replacement(netflix, buttons, ownPkg = null, sinceOwnLaunchMs = 0L))
    }

    @Test
    fun appsWithoutAChoiceAreLeftAlone() {
        assertNull(AppButtons.replacement("com.google.android.youtube.tv", buttons, ownPkg = null, sinceOwnLaunchMs = 0L))
        assertNull(AppButtons.replacement(netflix, emptyMap(), ownPkg = null, sinceOwnLaunchMs = 0L))
    }

    @Test
    fun appOpenedFromTheLauncherIsLeftAlone() {
        assertNull(AppButtons.replacement(netflix, buttons, ownPkg = netflix, sinceOwnLaunchMs = 1_500L))
        // Opened from here a while ago: a later press of the button counts again.
        assertEquals(amet, AppButtons.replacement(netflix, buttons, ownPkg = netflix, sinceOwnLaunchMs = AppButtons.OWN_LAUNCH_MS))
        // Another app was opened from here.
        assertEquals(amet, AppButtons.replacement(netflix, buttons, ownPkg = amet, sinceOwnLaunchMs = 1_500L))
    }

    @Test
    fun storedFormatRoundTrips() {
        val map = mapOf(netflix to amet, "com.disney.disneyplus" to "com.example.kids")
        assertEquals(map, AppButtons.parse(AppButtons.format(map)))
        assertEquals("com.disney.disneyplus=com.example.kids;com.netflix.ninja=tv.amet.video", AppButtons.format(map))
    }

    @Test
    fun brokenOrPointlessEntriesAreDropped() {
        assertEquals(mapOf(netflix to amet), AppButtons.parse("com.netflix.ninja=tv.amet.video;broken;a=a;=x;y=;"))
        assertEquals(emptyMap<String, String>(), AppButtons.parse(null))
        assertEquals("", AppButtons.format(mapOf("a" to "a")))
    }
}
