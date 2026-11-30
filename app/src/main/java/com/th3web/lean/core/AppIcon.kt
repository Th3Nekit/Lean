package com.th3web.lean.core

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager

object AppIcon {
    const val DEFAULT = "default"

    private val ALIASES: List<Pair<String, String>> = listOf(
        DEFAULT to "com.th3web.lean.IconDefault",
        "accent" to "com.th3web.lean.IconAccent",
        "pack03" to "com.th3web.lean.IconPack03",
        "pack04" to "com.th3web.lean.IconPack04",
        "outline" to "com.th3web.lean.IconOutline",
        "pack06" to "com.th3web.lean.IconPack06",
        "sunset" to "com.th3web.lean.IconSunset",
        "pack08" to "com.th3web.lean.IconPack08",
        "pack09" to "com.th3web.lean.IconPack09",
        "obsidian" to "com.th3web.lean.IconObsidian",
        "frost" to "com.th3web.lean.IconFrost",
        "neon" to "com.th3web.lean.IconNeon",
        "pack13" to "com.th3web.lean.IconPack13",
        "pack14" to "com.th3web.lean.IconPack14",
        "pack15" to "com.th3web.lean.IconPack15",
        "pack16" to "com.th3web.lean.IconPack16",
        "pack17" to "com.th3web.lean.IconPack17",
        "pack18" to "com.th3web.lean.IconPack18",
        "pack19" to "com.th3web.lean.IconPack19",
        "pack20" to "com.th3web.lean.IconPack20",
        "pack21" to "com.th3web.lean.IconPack21",
        "pack23" to "com.th3web.lean.IconPack23",
        "black" to "com.th3web.lean.IconBlack",
    )

    internal fun aliasFor(variant: String): String? =
        ALIASES.firstOrNull { it.first == variant }?.second

    internal fun variants(): List<String> = ALIASES.map { it.first }

    fun apply(context: Context, variant: String) {
        val pm = context.packageManager
        val pkg = context.packageName
        val target = ALIASES.firstOrNull { it.first == variant } ?: ALIASES.first()
        setState(pm, ComponentName(pkg, target.second), enabled = true, manifestEnabled = target.first == DEFAULT)
        ALIASES.forEach { (key, alias) ->
            if (alias != target.second) {
                setState(pm, ComponentName(pkg, alias), enabled = false, manifestEnabled = key == DEFAULT)
            }
        }
    }

    private fun setState(pm: PackageManager, component: ComponentName, enabled: Boolean, manifestEnabled: Boolean) {
        val inSync = when (pm.getComponentEnabledSetting(component)) {
            PackageManager.COMPONENT_ENABLED_STATE_DEFAULT -> manifestEnabled == enabled
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED -> enabled
            PackageManager.COMPONENT_ENABLED_STATE_DISABLED -> !enabled
            else -> false
        }
        if (inSync) return
        runCatching {
            pm.setComponentEnabledSetting(
                component,
                if (enabled) PackageManager.COMPONENT_ENABLED_STATE_ENABLED else PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                PackageManager.DONT_KILL_APP,
            )
        }
    }
}
