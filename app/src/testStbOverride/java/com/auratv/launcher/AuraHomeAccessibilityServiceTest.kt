package com.auratv.launcher

import android.view.KeyEvent
import com.auratv.launcher.service.AuraHomeAccessibilityService
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AuraHomeAccessibilityServiceTest {

    @Test
    fun accessibilityServiceSupportsJioAndAllMajorStbsWhilePassingThroughRemoteKeys() {
        val passthroughKeys = listOf(
            KeyEvent.KEYCODE_VOICE_ASSIST,
            KeyEvent.KEYCODE_ASSIST,
            KeyEvent.KEYCODE_SEARCH,
            KeyEvent.KEYCODE_VOLUME_UP,
            KeyEvent.KEYCODE_VOLUME_DOWN,
            KeyEvent.KEYCODE_VOLUME_MUTE,
            KeyEvent.KEYCODE_MUTE,
            KeyEvent.KEYCODE_POWER,
            KeyEvent.KEYCODE_SLEEP,
            KeyEvent.KEYCODE_WAKEUP,
            KeyEvent.KEYCODE_TV_POWER,
            KeyEvent.KEYCODE_AVR_POWER,
            KeyEvent.KEYCODE_AVR_INPUT,
            KeyEvent.KEYCODE_TV,
            KeyEvent.KEYCODE_TV_INPUT,
            KeyEvent.KEYCODE_CHANNEL_UP,
            KeyEvent.KEYCODE_CHANNEL_DOWN,
            KeyEvent.KEYCODE_GUIDE,
            KeyEvent.KEYCODE_DVR,
            KeyEvent.KEYCODE_CAPTIONS,
            KeyEvent.KEYCODE_MEDIA_PLAY,
            KeyEvent.KEYCODE_MEDIA_PAUSE,
            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
            KeyEvent.KEYCODE_MEDIA_STOP,
            KeyEvent.KEYCODE_MEDIA_NEXT,
            KeyEvent.KEYCODE_MEDIA_PREVIOUS,
            KeyEvent.KEYCODE_MEDIA_REWIND,
            KeyEvent.KEYCODE_MEDIA_FAST_FORWARD
        )
        for (keyCode in passthroughKeys) {
            assertTrue("Expected passthrough for keyCode=$keyCode", AuraHomeAccessibilityService.shouldPassThroughKey(keyCode))
        }
        assertFalse(AuraHomeAccessibilityService.shouldPassThroughKey(KeyEvent.KEYCODE_HOME))

        // Jio STB stock launchers (all 12 Reliance / JioOS / iWedia variants)
        assertTrue(AuraHomeAccessibilityService.isBlockedOemLauncher("com.jio.stb.launcher"))
        assertTrue(AuraHomeAccessibilityService.isBlockedOemLauncher("com.jio.media.stb.launcher"))
        assertTrue(AuraHomeAccessibilityService.isBlockedOemLauncher("com.jio.media.stblauncher"))
        assertTrue(AuraHomeAccessibilityService.isBlockedOemLauncher("com.iwedia.ui.rjio.launcher.reliance"))
        assertTrue(AuraHomeAccessibilityService.isBlockedOemLauncher("com.jio.stb.home"))
        assertTrue(AuraHomeAccessibilityService.isBlockedOemLauncher("com.jio.media.stb.home"))
        assertTrue(AuraHomeAccessibilityService.isBlockedOemLauncher("com.reliance.jio.stb.launcher"))
        assertTrue(AuraHomeAccessibilityService.isBlockedOemLauncher("com.jio.jioos.launcher"))
        assertTrue(AuraHomeAccessibilityService.isBlockedOemLauncher("com.jio.stb.homescreen"))
        assertTrue(AuraHomeAccessibilityService.isBlockedOemLauncher("com.jio.media.stb.homescreen"))
        assertTrue(AuraHomeAccessibilityService.isBlockedOemLauncher("com.rjil.stb.launcher"))
        assertTrue(AuraHomeAccessibilityService.isBlockedOemLauncher("com.jio.stb.jioos.launcher"))

        // Universal STB launchers: Google TV, Android TV, Airtel Xstream, Tata Play Binge+, Dish/d2h,
        // Fire TV, Xiaomi/PatchWall, Amlogic/Rockchip/Skyworth/Formuler/AOSP
        assertTrue(AuraHomeAccessibilityService.isBlockedOemLauncher("com.google.android.apps.tv.launcherx"))
        assertTrue(AuraHomeAccessibilityService.isBlockedOemLauncher("com.google.android.tvlauncher"))
        assertTrue(AuraHomeAccessibilityService.isBlockedOemLauncher("com.android.tv.launcher"))
        assertTrue(AuraHomeAccessibilityService.isBlockedOemLauncher("com.android.launcher3"))
        assertTrue(AuraHomeAccessibilityService.isBlockedOemLauncher("com.airtel.xstream.launcher"))
        assertTrue(AuraHomeAccessibilityService.isBlockedOemLauncher("com.airtel.stb.launcher"))
        assertTrue(AuraHomeAccessibilityService.isBlockedOemLauncher("com.tataplay.binge.launcher"))
        assertTrue(AuraHomeAccessibilityService.isBlockedOemLauncher("com.tatasky.binge.launcher"))
        assertTrue(AuraHomeAccessibilityService.isBlockedOemLauncher("com.dish.smrt.launcher"))
        assertTrue(AuraHomeAccessibilityService.isBlockedOemLauncher("com.d2h.stb.launcher"))
        assertTrue(AuraHomeAccessibilityService.isBlockedOemLauncher("com.amazon.tv.launcher"))
        assertTrue(AuraHomeAccessibilityService.isBlockedOemLauncher("com.amazon.firehomestarter"))
        assertTrue(AuraHomeAccessibilityService.isBlockedOemLauncher("com.mitv.tvhome"))
        assertTrue(AuraHomeAccessibilityService.isBlockedOemLauncher("com.xiaomi.tv.launcher"))
        assertTrue(AuraHomeAccessibilityService.isBlockedOemLauncher("com.droidlogic.launcher"))
        assertTrue(AuraHomeAccessibilityService.isBlockedOemLauncher("com.rockchip.launcher"))
        assertTrue(AuraHomeAccessibilityService.isBlockedOemLauncher("com.skyworth.tv.launcher"))
        assertTrue(AuraHomeAccessibilityService.isBlockedOemLauncher("tv.formuler.mytvonline.launcher"))

        // VelvetTV itself and normal user apps must NEVER be blocked
        assertFalse(AuraHomeAccessibilityService.isBlockedOemLauncher("com.auratv.launcher"))
        assertFalse(AuraHomeAccessibilityService.isBlockedOemLauncher("org.videolan.vlc"))
        assertFalse(AuraHomeAccessibilityService.isBlockedOemLauncher("com.netflix.ninja"))
        assertFalse(AuraHomeAccessibilityService.isBlockedOemLauncher(null))
        assertFalse(AuraHomeAccessibilityService.isBlockedOemLauncher(""))

        // Jio STB & Universal STB system settings recognition
        assertTrue(AuraHomeAccessibilityService.isSystemSettingsPackage("com.android.settings"))
        assertTrue(AuraHomeAccessibilityService.isSystemSettingsPackage("com.android.tv.settings"))
        assertTrue(AuraHomeAccessibilityService.isSystemSettingsPackage("com.google.android.tv.settings"))
        assertTrue(AuraHomeAccessibilityService.isSystemSettingsPackage("com.jio.stb.settings"))
        assertTrue(AuraHomeAccessibilityService.isSystemSettingsPackage("com.iwedia.ui.rjio.settings"))
        assertTrue(AuraHomeAccessibilityService.isSystemSettingsPackage("com.jio.media.stb.settings"))
        assertTrue(AuraHomeAccessibilityService.isSystemSettingsPackage("com.jio.jioos.settings"))
        assertTrue(AuraHomeAccessibilityService.isSystemSettingsPackage("com.amazon.tv.settings"))
        assertTrue(AuraHomeAccessibilityService.isSystemSettingsPackage("com.amazon.tv.settings.v2"))
        assertTrue(AuraHomeAccessibilityService.isSystemSettingsPackage("com.xiaomi.mitv.settings"))
        assertTrue(AuraHomeAccessibilityService.isSystemSettingsPackage("com.airtel.stb.settings"))
        assertTrue(AuraHomeAccessibilityService.isSystemSettingsPackage("com.tataplay.settings"))
        assertTrue(AuraHomeAccessibilityService.isSystemSettingsPackage("com.droidlogic.tv.settings"))
        assertFalse(AuraHomeAccessibilityService.isSystemSettingsPackage("com.auratv.launcher"))
        assertFalse(AuraHomeAccessibilityService.isSystemSettingsPackage(null))

        // System overlays hosted inside Jio or OEM launchers must not be bounced
        assertTrue(AuraHomeAccessibilityService.isAllowedSystemOverlayClass("com.jio.stb.launcher.BluetoothSettingsActivity"))
        assertTrue(AuraHomeAccessibilityService.isAllowedSystemOverlayClass("com.jio.stb.launcher.JioVoiceActivity"))
        assertTrue(AuraHomeAccessibilityService.isAllowedSystemOverlayClass("com.jio.stb.launcher.HelloJioOverlayActivity"))
        assertTrue(AuraHomeAccessibilityService.isAllowedSystemOverlayClass("com.jio.stb.launcher.RemotePairingActivity"))
        assertTrue(AuraHomeAccessibilityService.isAllowedSystemOverlayClass("com.iwedia.ui.rjio.launcher.PowerMenuDialog"))
        assertTrue(AuraHomeAccessibilityService.isAllowedSystemOverlayClass("com.google.android.apps.tv.launcherx.QuickSettingsActivity"))
        assertTrue(AuraHomeAccessibilityService.isAllowedSystemOverlayClass("com.amazon.tv.launcher.HdmiInputPickerActivity"))
        assertTrue(AuraHomeAccessibilityService.isAllowedSystemOverlayClass("android.app.AlertDialog"))
        assertFalse(AuraHomeAccessibilityService.isAllowedSystemOverlayClass("com.jio.stb.launcher.MainHomeActivity"))
        assertFalse(AuraHomeAccessibilityService.isAllowedSystemOverlayClass("com.jio.stb.settings.launcher.MainHomeActivity"))
        assertFalse(AuraHomeAccessibilityService.isAllowedSystemOverlayClass("com.google.android.apps.tv.launcherx.HomeActivity"))
        assertFalse(AuraHomeAccessibilityService.isAllowedSystemOverlayClass(null))
        assertFalse(AuraHomeAccessibilityService.isAllowedSystemOverlayClass(""))
        assertFalse(AuraHomeAccessibilityService.isAllowedSystemOverlayClass("   "))
        // Word-boundary guard: OEM Home activities must NOT false-match short overlay tokens
        assertFalse(AuraHomeAccessibilityService.isAllowedSystemOverlayClass("com.jio.stb.launcher.JioDashboardActivity"))
        assertFalse(AuraHomeAccessibilityService.isAllowedSystemOverlayClass("com.jio.stb.launcher.DynamicHomeActivity"))
        assertFalse(AuraHomeAccessibilityService.isAllowedSystemOverlayClass("com.jio.stb.launcher.PrimeHomeActivity"))
        assertFalse(AuraHomeAccessibilityService.isAllowedSystemOverlayClass("com.jio.stb.launcher.RotateHomeActivity"))
        assertFalse(AuraHomeAccessibilityService.isAllowedSystemOverlayClass("com.jio.stb.launcher.BroadcastHomeActivity"))
        assertTrue(AuraHomeAccessibilityService.isAllowedSystemOverlayClass("com.jio.stb.launcher.MicOverlayActivity"))
        assertTrue(AuraHomeAccessibilityService.isAllowedSystemOverlayClass("com.jio.stb.launcher.ImePickerActivity"))
        assertTrue(AuraHomeAccessibilityService.isAllowedSystemOverlayClass("com.jio.stb.launcher.OtaUpdateActivity"))
        assertTrue(AuraHomeAccessibilityService.isAllowedSystemOverlayClass("com.jio.stb.launcher.PipOverlayActivity"))
    }
}
