package com.auratv.launcher.service

import android.content.Context

/**
 * Universal STB Home Override bridge: delegates to [AuraHomeAccessibilityService]
 * to keep the remote Home button locked to VelvetTV Launcher on Jio STB and all STBs.
 */
object HomeOverrideBridge {
    const val IS_SUPPORTED: Boolean = true

    fun isServiceEnabledInSystem(context: Context): Boolean =
        AuraHomeAccessibilityService.isServiceEnabledInSystem(context)

    fun isServiceConnected(): Boolean =
        AuraHomeAccessibilityService.isServiceConnected()
}
