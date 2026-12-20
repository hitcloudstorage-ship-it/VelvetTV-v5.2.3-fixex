package com.auratv.launcher

import com.auratv.launcher.data.AppRepository
import com.auratv.launcher.data.UpdateRepository
import com.auratv.launcher.glass.WallpaperGenerator
import com.auratv.launcher.model.AppCategory
import com.auratv.launcher.ui.BrandBannerFactory
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Regression & hardening tests for:
 * - All 17 native 1920x1080 wallpaper presets preserved intact
 * - BrandBannerFactory wave backdrop color quantization consistency
 * - Universal STB + Jio STB app classification
 * - Dual-flavor OTA update matching for both AllSTB and JioSTB releases
 */
class UniversalStbAndHardeningTest {

    @Test
    fun all17Native1920x1080WallpaperPresetsRemainIntact() {
        assertEquals(17, WallpaperGenerator.PRESET_NAMES.size)
        assertEquals(1920, WallpaperGenerator.NATIVE_WALLPAPER_WIDTH)
        assertEquals(1080, WallpaperGenerator.NATIVE_WALLPAPER_HEIGHT)
        val seenDrawables = HashSet<Int>()
        for (presetId in WallpaperGenerator.PRESET_NAMES.indices) {
            val resId = WallpaperGenerator.drawableForPreset(presetId)
            assertTrue("Preset $presetId must map to a valid drawable resource", resId != 0)
            assertTrue("Preset $presetId must map to a unique wallpaper drawable", seenDrawables.add(resId))
            assertTrue(
                "Preset $presetId must have a non-blank display name",
                WallpaperGenerator.PRESET_NAMES[presetId].isNotBlank()
            )
        }
    }

    @Test
    fun waveBackdropQuantizationMasksLowRgbNibblesConsistently() {
        // Two nearby colors in the same 0xF0 quantization bucket must produce identical cache keys
        val c1 = 0xFF3A7CD4.toInt()
        val c2 = 0xFF3271DF.toInt()
        val q1 = BrandBannerFactory.quantizeWaveColor(c1)
        val q2 = BrandBannerFactory.quantizeWaveColor(c2)
        assertEquals(0xFF3070D0.toInt(), q1)
        assertEquals(q1, q2)
        // Quantization is idempotent
        assertEquals(q1, BrandBannerFactory.quantizeWaveColor(q1))
    }

    @Test
    fun appClassificationCoversJioAndAllGlobalStbApps() {
        // Jio STB apps
        assertEquals(AppCategory.STREAMING, AppRepository.classifyApp("in.startv.hotstar", "JioHotstar"))
        assertEquals(AppCategory.STREAMING, AppRepository.classifyApp("com.jio.jioplay.tv", "JioTV+"))
        assertEquals(AppCategory.GAMES, AppRepository.classifyApp("com.jio.jiogames", "JioGames"))
        assertEquals(AppCategory.TOOLS, AppRepository.classifyApp("com.jio.web", "JioSphere"))

        // Indian & Global STB streaming apps
        assertEquals(AppCategory.STREAMING, AppRepository.classifyApp("com.tataplay.binge", "Tata Play Binge"))
        assertEquals(AppCategory.STREAMING, AppRepository.classifyApp("com.airtel.xstream", "Airtel Xstream"))
        assertEquals(AppCategory.STREAMING, AppRepository.classifyApp("com.watcho.tv", "Watcho"))
        assertEquals(AppCategory.STREAMING, AppRepository.classifyApp("com.apple.atve.androidtv.appletv", "Apple TV"))
        assertEquals(AppCategory.STREAMING, AppRepository.classifyApp("com.tubitv", "Tubi"))
        assertEquals(AppCategory.STREAMING, AppRepository.classifyApp("tv.pluto.android", "Pluto TV"))
        assertEquals(AppCategory.STREAMING, AppRepository.classifyApp("tv.emby.embyatv", "Emby"))
        assertEquals(AppCategory.STREAMING, AppRepository.classifyApp("com.lagradost.cloudstream3", "CloudStream"))

        // Cloud gaming & emulators on STBs
        assertEquals(AppCategory.GAMES, AppRepository.classifyApp("tv.parsec.client", "Parsec"))
        assertEquals(AppCategory.GAMES, AppRepository.classifyApp("com.amazon.luna", "Amazon Luna"))
        assertEquals(AppCategory.GAMES, AppRepository.classifyApp("com.swordfish.lemuroid", "Lemuroid"))
    }

    @Test
    fun updateRepositorySupportsAllStbAndJioStbReleaseSuffixesAndAssets() {
        assertFalse(UpdateRepository.isNewerVersion("v5.2.3", "5.2.3-allstb"))
        assertFalse(UpdateRepository.isNewerVersion("v5.2.3", "5.2.3-all-stb"))
        assertFalse(UpdateRepository.isNewerVersion("v5.2.3", "5.2.3-universal-stb"))
        assertFalse(UpdateRepository.isNewerVersion("v5.2.3", "5.2.3-jiostb"))
        assertTrue(UpdateRepository.isNewerVersion("v5.2.4", "5.2.3-allstb"))

        val release = JSONObject().apply {
            put("tag_name", "v5.2.4")
            put("body", "Universal STB + Jio STB release")
            put("assets", JSONArray().apply {
                put(JSONObject().apply {
                    put("name", "VelvetTV-v5.2.4-PlayProtectSafe.apk")
                    put("browser_download_url", "https://github.com/auratv/VelvetTV/releases/download/v5.2.4/VelvetTV-v5.2.4-PlayProtectSafe.apk")
                    put("size", 18_500_000L)
                })
                put(JSONObject().apply {
                    put("name", "VelvetTV-v5.2.4-PlayProtectSafe.apk.sha256")
                    put("browser_download_url", "https://github.com/auratv/VelvetTV/releases/download/v5.2.4/VelvetTV-v5.2.4-PlayProtectSafe.apk.sha256")
                    put("size", 96L)
                })
                put(JSONObject().apply {
                    put("name", "VelvetTV-v5.2.4-AllSTB-HomeOverride.apk")
                    put("browser_download_url", "https://github.com/auratv/VelvetTV/releases/download/v5.2.4/VelvetTV-v5.2.4-AllSTB-HomeOverride.apk")
                    put("size", 18_600_000L)
                })
                put(JSONObject().apply {
                    put("name", "VelvetTV-v5.2.4-AllSTB-HomeOverride.apk.sha256")
                    put("browser_download_url", "https://github.com/auratv/VelvetTV/releases/download/v5.2.4/VelvetTV-v5.2.4-AllSTB-HomeOverride.apk.sha256")
                    put("size", 96L)
                })
            })
        }

        val safe = UpdateRepository.parseReleaseJson(release, preferStbOverride = false)
        assertNotNull(safe)
        assertTrue(safe!!.apkDownloadUrl.endsWith("VelvetTV-v5.2.4-PlayProtectSafe.apk"))
        assertTrue(safe.sha256AssetUrl!!.endsWith("VelvetTV-v5.2.4-PlayProtectSafe.apk.sha256"))

        val override = UpdateRepository.parseReleaseJson(release, preferStbOverride = true)
        assertNotNull(override)
        assertTrue(override!!.apkDownloadUrl.endsWith("VelvetTV-v5.2.4-AllSTB-HomeOverride.apk"))
        assertTrue(override.sha256AssetUrl!!.endsWith("VelvetTV-v5.2.4-AllSTB-HomeOverride.apk.sha256"))
    }
}
