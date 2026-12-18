package com.mappscreen.tvlauncher.update

import com.mappscreen.tvlauncher.LauncherApp

/**
 * Google Play build: Play installs the updates, so the app never updates itself (Play policy).
 * Same surface as the GitHub build's Updater, doing nothing; the updates UI is hidden.
 */
@Suppress("UNUSED_PARAMETER")
class Updater(app: LauncherApp) {
    enum class State { IDLE, CHECKING, UP_TO_DATE, DOWNLOADING, READY, INSTALLING, ERROR }

    val state = State.IDLE
    val available: String? = null
    val error: String? = null
    val lastCheck = 0L
    var homeVisible = false

    fun addListener(l: () -> Unit) = Unit
    fun removeListener(l: () -> Unit) = Unit
    fun start() = Unit
    fun check() = Unit
    fun canInstall(): Boolean = true
    fun installIfReady(force: Boolean = false) = Unit

    companion object {
        const val ENABLED = false
    }
}
