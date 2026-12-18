package com.mappscreen.tvlauncher.util

import android.accessibilityservice.AccessibilityServiceInfo
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.tv.TvContract
import android.media.tv.TvInputManager
import android.os.Build
import android.provider.Settings
import android.view.accessibility.AccessibilityManager
import com.mappscreen.tvlauncher.R
import com.mappscreen.tvlauncher.homekey.HomeRedirectService
import com.mappscreen.tvlauncher.homekey.StockLaunchers

object Device {
    enum class Kind(val label: Int) {
        FIRE_TV(R.string.device_firetv),
        GOOGLE_TV(R.string.device_googletv),
        ANDROID_TV(R.string.device_androidtv),
        OTHER(R.string.device_other),
    }

    fun kind(ctx: Context): Kind {
        val pm = ctx.packageManager
        if (pm.hasSystemFeature("amazon.hardware.fire_tv") ||
            (Build.MANUFACTURER.equals("Amazon", ignoreCase = true) && Build.MODEL.startsWith("AFT"))
        ) return Kind.FIRE_TV
        if (isInstalled(pm, "com.google.android.apps.tv.launcherx")) return Kind.GOOGLE_TV
        if (pm.hasSystemFeature(PackageManager.FEATURE_LEANBACK)) return Kind.ANDROID_TV
        return Kind.OTHER
    }

    fun isInstalled(pm: PackageManager, pkg: String): Boolean = try {
        pm.getPackageInfo(pkg, 0)
        true
    } catch (e: PackageManager.NameNotFoundException) {
        false
    }

    fun isDefaultHome(ctx: Context): Boolean {
        val ri = ctx.packageManager.resolveActivity(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME),
            PackageManager.MATCH_DEFAULT_ONLY,
        )
        return ri?.activityInfo?.packageName == ctx.packageName
    }

    /**
     * The service is on and actually running. A TV can list it as on and still not start it: TCL's
     * boot manager refuses it after a restart or an update while TV Launcher isn't allowed to start
     * by itself, and Android then writes accessibility_enabled=0.
     */
    fun isRedirectRunning(ctx: Context): Boolean {
        if (HomeRedirectService.connected) return true
        val am = ctx.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager ?: return false
        val mine = ComponentName(ctx, HomeRedirectService::class.java)
        return try {
            am.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
                .any { ComponentName.unflattenFromString(it.id) == mine }
        } catch (e: Exception) {
            false
        }
    }

    /** On in the settings but not running (see [isRedirectRunning]): something stopped it. */
    fun isRedirectStopped(ctx: Context): Boolean = isRedirectEnabled(ctx) && !isRedirectRunning(ctx)

    /** The service is listed as on in the TV's accessibility settings (it may not be running). */
    fun isRedirectEnabled(ctx: Context): Boolean {
        val enabled = Settings.Secure.getString(ctx.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
            ?: return false
        val mine = ComponentName(ctx, HomeRedirectService::class.java)
        return enabled.split(':').any { ComponentName.unflattenFromString(it.trim()) == mine }
    }

    /** Intent to open the device's original home screen, if one is installed. */
    fun stockHomeIntent(ctx: Context): Intent? {
        val pm = ctx.packageManager
        for (pkg in StockLaunchers.PACKAGES) {
            if (!isInstalled(pm, pkg)) continue
            val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).setPackage(pkg)
            if (pm.resolveActivity(home, 0) != null) return home.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            pm.getLaunchIntentForPackage(pkg)?.let { return it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
        }
        return null
    }
}

/** HDMI / tuner inputs of a TV (empty on sticks and boxes). */
object TvInputs {
    class Input(val label: String, val intent: Intent)

    fun list(ctx: Context): List<Input> {
        if (!ctx.packageManager.hasSystemFeature(PackageManager.FEATURE_LIVE_TV)) return emptyList()
        val tim = ctx.getSystemService(Context.TV_INPUT_SERVICE) as? TvInputManager ?: return emptyList()
        val infos = try {
            tim.tvInputList
        } catch (e: Exception) {
            return emptyList()
        }
        val out = ArrayList<Input>()
        var hasTuner = false
        for (info in infos) {
            if (info.isPassthroughInput) {
                if (info.parentId != null) continue
                val label = info.loadLabel(ctx)?.toString() ?: continue
                out += Input(
                    label,
                    Intent(Intent.ACTION_VIEW, TvContract.buildChannelUriForPassthroughInput(info.id))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            } else {
                hasTuner = true
            }
        }
        if (hasTuner) {
            out.add(0, Input(ctx.getString(R.string.live_tv), Intent(Intent.ACTION_VIEW, TvContract.Channels.CONTENT_URI).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)))
        }
        return out
    }
}
