package com.mappscreen.tvlauncher

import android.app.Application
import android.content.Context
import android.os.Handler
import android.os.Looper
import com.mappscreen.tvlauncher.apps.AppRepository
import com.mappscreen.tvlauncher.apps.LauncherPrefs
import com.mappscreen.tvlauncher.media.ContentRowsRepository
import com.mappscreen.tvlauncher.parental.Parental
import com.mappscreen.tvlauncher.template.TemplateManager
import com.mappscreen.tvlauncher.update.Updater
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

class LauncherApp : Application() {
    lateinit var prefs: LauncherPrefs
        private set
    lateinit var apps: AppRepository
        private set
    lateinit var templates: TemplateManager
        private set
    lateinit var parental: Parental
        private set
    lateinit var contentRows: ContentRowsRepository
        private set
    lateinit var updater: Updater
        private set

    override fun onCreate() {
        super.onCreate()
        prefs = LauncherPrefs(this)
        apps = AppRepository(this)
        templates = TemplateManager(this, prefs)
        parental = Parental(this)
        contentRows = ContentRowsRepository(this)
        updater = Updater(this)
        apps.start()
        parental.start()
        contentRows.start()
        updater.start()
        // A new or updated app may publish content rows.
        apps.addListener { contentRows.scheduleReload() }
    }

    companion object {
        /** Background work: app list, template install, downloads. */
        val io: ExecutorService = Executors.newFixedThreadPool(3)
        val main = Handler(Looper.getMainLooper())
    }
}

val Context.launcher: LauncherApp get() = applicationContext as LauncherApp
