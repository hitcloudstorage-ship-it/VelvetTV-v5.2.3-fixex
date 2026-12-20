package com.auratv.launcher

import com.auratv.launcher.data.AppRepository
import com.auratv.launcher.data.DiagnosticsReportBuilder
import com.auratv.launcher.data.JioStbProfile
import com.auratv.launcher.data.LocalDropApiRouter
import com.auratv.launcher.glass.ThermalGuard
import com.auratv.launcher.glass.WallpaperGenerator
import com.auratv.launcher.model.AppCategory
import com.auratv.launcher.model.GlassConfig
import com.auratv.launcher.ui.BrandBannerFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class JioStbHardeningTest {

    @Test
    fun jioStbBuildSignatureDetectsJioFiberJioAirFiberAndRejectsNonJioDevices() {
        assertTrue(JioStbProfile.isJioStbBuildSignature("Reliance", "Jio", "JHS200", "jhs200", "jhs200"))
        assertTrue(JioStbProfile.isJioStbBuildSignature("Skyworth", "Jio", "JMC200", "aml_s905x4", "jioos"))
        assertTrue(JioStbProfile.isJioStbBuildSignature("Amlogic", "Amlogic", "JMB100", "franklin", "franklin"))
        assertTrue(JioStbProfile.isJioStbBuildSignature("SDMC", "RJIL", "STB", "stb", "rjio_stb"))
        assertTrue(JioStbProfile.isJioStbBuildSignature("Technicolor", "Android", "JSB100", "stb", "stb"))

        assertFalse(JioStbProfile.isJioStbBuildSignature("NVIDIA", "NVIDIA", "SHIELD Android TV", "darcy", "darcy"))
        assertFalse(JioStbProfile.isJioStbBuildSignature("Xiaomi", "Xiaomi", "MiBOX4", "once", "once"))
        assertFalse(JioStbProfile.isJioStbBuildSignature("Google", "google", "Chromecast", "sabrina", "sabrina"))
        assertFalse(JioStbProfile.isJioStbBuildSignature(null, null, null, null, null))
    }

    @Test
    fun jioSystemAndStorePackagesClassifyAsToolsWhileJioMediaAppsClassifyAsStreaming() {
        // Jio system / utility packages must NOT be misclassified as STREAMING via "jio.media"
        assertEquals(AppCategory.TOOLS, AppRepository.classifyApp("com.jio.media.stb.store", "JioStore"))
        assertEquals(AppCategory.TOOLS, AppRepository.classifyApp("com.jio.media.stb.settings", "Jio Settings"))
        assertEquals(AppCategory.TOOLS, AppRepository.classifyApp("com.jio.media.stb.launcher", "Jio Home"))
        assertEquals(AppCategory.TOOLS, AppRepository.classifyApp("com.jio.pages.tv", "JioSphere"))
        assertEquals(AppCategory.TOOLS, AppRepository.classifyApp("com.jio.media.jiocloud", "JioCloud"))
        assertEquals(AppCategory.TOOLS, AppRepository.classifyApp("com.jio.myjio", "MyJio"))

        // Jio streaming & gaming apps stay properly classified
        assertEquals(AppCategory.STREAMING, AppRepository.classifyApp("com.jio.media.ondemand", "JioCinema"))
        assertEquals(AppCategory.STREAMING, AppRepository.classifyApp("com.jio.media.jiobeats", "JioSaavn"))
        assertEquals(AppCategory.STREAMING, AppRepository.classifyApp("com.jio.jioplay.tv", "JioTV+"))
        assertEquals(AppCategory.STREAMING, AppRepository.classifyApp("in.startv.hotstar", "JioHotstar"))
        assertEquals(AppCategory.GAMES, AppRepository.classifyApp("com.jio.jiogames", "JioGames"))
    }

    @Test
    fun brandBannerFactoryDetectsJioPagesAndAllJioStbSettingsPackages() {
        assertEquals("jiosphere", BrandBannerFactory.detectBrandKey("com.jio.pages.tv", "JioPages TV"))
        assertEquals("jiosphere", BrandBannerFactory.detectBrandKey("com.jio.web", "JioSphere"))
        assertEquals("settings", BrandBannerFactory.detectBrandKey("com.jio.stb.settings", "Device Preferences"))
        assertEquals("settings", BrandBannerFactory.detectBrandKey("com.iwedia.ui.rjio.settings", "System"))
        assertEquals("settings", BrandBannerFactory.detectBrandKey("com.jio.media.stb.settings", "Jio Settings"))
        assertEquals("settings", BrandBannerFactory.detectBrandKey("com.jio.jioos.settings", "JioOS Settings"))
    }

    @Test
    fun diagnosticsReportIncludesJioStbFlagAndPreservesNative1080pWallpaperDefaults() {
        assertEquals(17, WallpaperGenerator.PRESET_NAMES.size)
        assertEquals(1920, WallpaperGenerator.NATIVE_WALLPAPER_WIDTH)
        assertEquals(1080, WallpaperGenerator.NATIVE_WALLPAPER_HEIGHT)
        assertEquals(2, GlassConfig.DEFAULT_WALLPAPER_ID)

        val report = DiagnosticsReportBuilder.buildAnonymizedJson(
            DiagnosticsReportBuilder.ReportInput(
                versionName = "5.2.3-allstb",
                versionCode = 23,
                apiLevel = 30,
                manufacturer = "Reliance",
                model = "JHS200",
                isLowRamDevice = true,
                heapUsedMb = 42L,
                heapMaxMb = 256L,
                displayWidthPx = 1920,
                displayHeightPx = 1080,
                activeRefreshHz = 50f,
                force50Hz = true,
                reduceMotion = false,
                glassConfig = GlassConfig(),
                safeModeActive = false,
                crashCount = 0,
                lastCrashSummary = null,
                appCountsByCategory = mapOf(AppCategory.STREAMING to 8, AppCategory.TOOLS to 4),
                iconCacheKb = 2048,
                weatherCacheAgeMinutes = 5L,
                isJioStb = true
            )
        )
        assertTrue(report.getJSONObject("device").getBoolean("isJioStb"))
    }

    @Test
    fun wifiDropShortcutBlocksJioSettingsAndLaunchersWhileAllowingStreamingApps() {
        for (pkg in JioStbProfile.JIO_SETTINGS_PACKAGES) {
            assertTrue("Expected blocked Jio settings pkg: $pkg", LocalDropApiRouter.isBlockedShortcutTargetPackage(pkg))
        }
        for (pkg in JioStbProfile.JIO_LAUNCHER_PACKAGES) {
            assertTrue("Expected blocked Jio launcher pkg: $pkg", LocalDropApiRouter.isBlockedShortcutTargetPackage(pkg))
        }
        assertTrue(LocalDropApiRouter.isBlockedShortcutTargetPackage("com.google.android.tv.settings"))
        assertTrue(LocalDropApiRouter.isBlockedShortcutTargetPackage("com.android.tv.settings"))
        assertTrue(LocalDropApiRouter.isBlockedShortcutTargetPackage("com.auratv.launcher"))

        assertFalse(LocalDropApiRouter.isBlockedShortcutTargetPackage("com.netflix.ninja"))
        assertFalse(LocalDropApiRouter.isBlockedShortcutTargetPackage("com.jio.jioplay.tv"))
        assertFalse(LocalDropApiRouter.isBlockedShortcutTargetPackage(null))
        assertFalse(LocalDropApiRouter.isBlockedShortcutTargetPackage(""))
    }

    @Test
    fun thermalGuardFrameJankEscalatesAndDeduplicatesRedundantTierCalls() {
        ThermalGuard.applySimulatedStatusForTest(0)
        assertEquals(ThermalGuard.ThermalTier.NORMAL, ThermalGuard.currentTier)

        // Repeated sub-threshold jank stays NORMAL
        ThermalGuard.reportFrameJank(3)
        ThermalGuard.reportFrameJank(4)
        assertEquals(ThermalGuard.ThermalTier.NORMAL, ThermalGuard.currentTier)

        // 5+ consecutive janky frames escalate to WARM; repeated WARM counts stay WARM
        ThermalGuard.reportFrameJank(5)
        ThermalGuard.reportFrameJank(8)
        assertEquals(ThermalGuard.ThermalTier.WARM, ThermalGuard.currentTier)

        // 12+ consecutive janky frames escalate to THROTTLED
        ThermalGuard.reportFrameJank(12)
        ThermalGuard.reportFrameJank(20)
        assertEquals(ThermalGuard.ThermalTier.THROTTLED, ThermalGuard.currentTier)

        // Transient UI frame jank (e.g. moving focus down to the dock) must NOT wipe user glass blur/glow
        assertFalse(ThermalGuard.shouldForceReduceBlur)
        assertTrue(ThermalGuard.shouldPauseAmbientMotion)

        // Real hardware thermal throttling DOES force blur reduction and preserves it during cooldown
        ThermalGuard.applySimulatedStatusWithHysteresisForTest(3, nowMs = 1_000L)
        assertEquals(ThermalGuard.ThermalTier.THROTTLED, ThermalGuard.currentTier)
        assertTrue(ThermalGuard.shouldForceReduceBlur)

        ThermalGuard.applySimulatedStatusWithHysteresisForTest(0, nowMs = 5_000L)
        assertEquals(ThermalGuard.ThermalTier.THROTTLED, ThermalGuard.currentTier)
        assertTrue(ThermalGuard.shouldForceReduceBlur)

        ThermalGuard.applySimulatedStatusWithHysteresisForTest(0, nowMs = 30_000L)
        assertEquals(ThermalGuard.ThermalTier.NORMAL, ThermalGuard.currentTier)
        assertFalse(ThermalGuard.shouldForceReduceBlur)

        // Reset clean state for subsequent tests
        ThermalGuard.applySimulatedStatusForTest(0)
        assertEquals(ThermalGuard.ThermalTier.NORMAL, ThermalGuard.currentTier)
        assertFalse(ThermalGuard.shouldForceReduceBlur)
    }
}
