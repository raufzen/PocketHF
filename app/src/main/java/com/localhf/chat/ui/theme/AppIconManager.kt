package com.localhf.chat.ui.theme

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager

enum class AppLauncherIcon(
    val id: String,
    val label: String,
    val aliasClassName: String
) {
    CLASSIC("classic", "Classic PocketHF", "com.localhf.chat.LauncherClassic"),
    GLASS("glass", "Liquid Glass", "com.localhf.chat.LauncherGlass"),
    TERMINAL("terminal", "Hacker Terminal", "com.localhf.chat.LauncherTerminal"),
    CRIMSON("crimson", "Crimson Core", "com.localhf.chat.LauncherCrimson");

    companion object {
        fun fromId(id: String?): AppLauncherIcon =
            entries.firstOrNull { it.id == id } ?: CLASSIC
    }
}

/**
 * Switches the home-screen launcher icon dynamically via Manifest `<activity-alias>` components.
 */
object AppIconManager {
    private const val PREFS = "app_icon_prefs"

    fun currentIcon(context: Context): AppLauncherIcon {
        val saved = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString("icon_id", AppLauncherIcon.CLASSIC.id)
        return AppLauncherIcon.fromId(saved)
    }

    fun applyIcon(context: Context, chosen: AppLauncherIcon) {
        val pm = context.packageManager
        val pkg = context.packageName
        AppLauncherIcon.entries.forEach { entry ->
            val state = if (entry == chosen) {
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED
            } else {
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED
            }
            pm.setComponentEnabledSetting(
                ComponentName(pkg, entry.aliasClassName),
                state,
                PackageManager.DONT_KILL_APP
            )
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString("icon_id", chosen.id)
            .apply()
    }
}
