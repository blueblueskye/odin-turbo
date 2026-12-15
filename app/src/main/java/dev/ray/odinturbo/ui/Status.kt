package dev.ray.odinturbo.ui

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.provider.Settings
import dev.ray.odinturbo.service.TurboAccessibilityService

/** System-level status checks and fixes (through Shizuku where possible). */
object Status {
    fun serviceComponent(context: Context) =
        ComponentName(context, TurboAccessibilityService::class.java).flattenToString()

    fun accessibilityEnabled(context: Context): Boolean {
        val list = Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: ""
        val me = serviceComponent(context)
        val short = me.replace("${context.packageName}/${context.packageName}", "${context.packageName}/")
        return list.split(':').any { it.equals(me, true) || it.equals(short, true) }
    }

    fun overlayAllowed(context: Context) = Settings.canDrawOverlays(context)

    fun openAccessibilitySettings(context: Context) {
        context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
