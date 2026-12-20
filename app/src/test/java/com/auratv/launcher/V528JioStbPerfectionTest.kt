package com.auratv.launcher

import com.auratv.launcher.data.AppRepository
import com.auratv.launcher.data.BackupMigration
import com.auratv.launcher.data.UnsupportedBackupSchemaException
import com.auratv.launcher.data.JioStbProfile
import com.auratv.launcher.data.LocalDropApiRouter
import com.auratv.launcher.glass.ThermalGuard
import com.auratv.launcher.glass.WallpaperGenerator
import com.auratv.launcher.model.AppCategory
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * Hardening regression suite for Jio STB perfection pass:
 * - Jio STB hyphenated/spaced & JioAirFiber build signatures + expanded launcher/settings packages
 * - Jio STB utility app classification (JioJoin, JioPhotos, JioMeet, HelloJio, RJIL/iWedia)
 * - ThermalGuard deci-degree normalization and SoC vs DDR/PMIC/Wi-Fi zone filtering
 * - BackupMigration strict integer schemaVersion & non-object glass fallback
 * - Strict 1920x1080 wallpaper preservation
 */
class V528JioStbPerfectionTest {

    @Test
    fun jioStbBuildSignatureDetectsHyphenatedSpacedAndAirFiberModels() {
        assertTrue(JioStbProfile.isJioStbBuildSignature("Skyworth", "Android", "JHS-200", "aml", "stb"))
        assertTrue(JioStbProfile.isJioStbBuildSignature("SDMC", "Android", "JHSC 200", "aml", "stb"))
        assertTrue(JioStbProfile.isJioStbBuildSignature("Technicolor", "Android", "JSB_200", "stb", "stb"))
        assertTrue(JioStbProfile.isJioStbBuildSignature("Sercomm", "Android", "JAF100", "airfiber", "stb"))
        assertTrue(JioStbProfile.isJioStbBuildSignature("ZTE", "Android", "JSTB-300", "stb", "stb"))
        assertTrue(JioStbProfile.isJioStbBuildSignature("Amlogic", "Amlogic", "STB", "jhs200", "stb"))

        assertTrue("com.iwedia.ui.rjio.launcher" in JioStbProfile.JIO_LAUNCHER_PACKAGES)
        assertTrue("com.jio.airfiber.launcher" in JioStbProfile.JIO_LAUNCHER_PACKAGES)
        assertTrue("com.reliance.jio.stb.settings" in JioStbProfile.JIO_SETTINGS_PACKAGES)
        assertTrue(LocalDropApiRouter.isBlockedShortcutTargetPackage("com.jio.airfiber.launcher"))
        assertTrue(LocalDropApiRouter.isBlockedShortcutTargetPackage("com.reliance.jio.stb.settings"))
    }

    @Test
    fun jioStbUtilityAppsClassifyAsToolsNotStreaming() {
        assertEquals(AppCategory.TOOLS, AppRepository.classifyApp("com.jio.media.stb.jiojoin", "JioJoin"))
        assertEquals(AppCategory.TOOLS, AppRepository.classifyApp("com.jio.media.stb.jiophotos", "JioPhotos"))
        assertEquals(AppCategory.TOOLS, AppRepository.classifyApp("com.jio.media.stb.jiomeet", "JioMeet"))
        assertEquals(AppCategory.TOOLS, AppRepository.classifyApp("com.jio.media.stb.hellojio", "HelloJio"))
        assertEquals(AppCategory.TOOLS, AppRepository.classifyApp("com.jio.media.stb.jiocamera", "JioCamera"))
        assertEquals(AppCategory.TOOLS, AppRepository.classifyApp("com.rjil.stb.settings", "Device Settings"))
        assertEquals(AppCategory.TOOLS, AppRepository.classifyApp("com.iwedia.ui.rjio.launcher", "Home"))

        // Streaming apps must still classify as STREAMING
        assertEquals(AppCategory.STREAMING, AppRepository.classifyApp("com.jio.media.ondemand", "JioCinema"))
        assertEquals(AppCategory.STREAMING, AppRepository.classifyApp("com.jio.media.stb.ondemand", "JioCinema"))
        assertEquals(AppCategory.STREAMING, AppRepository.classifyApp("com.jio.media.jiobeats", "JioSaavn"))
        assertEquals(AppCategory.STREAMING, AppRepository.classifyApp("com.jio.jioplay.tv", "JioTV+"))
        assertEquals(AppCategory.STREAMING, AppRepository.classifyApp("in.startv.hotstar", "JioHotstar"))
    }

    @Test
    fun thermalGuardNormalizesDeciDegreesAndFiltersNonSocZones() {
        assertEquals(75f, ThermalGuard.normalizeSysfsRawTempC(75_000f), 0.01f)
        assertEquals(75f, ThermalGuard.normalizeSysfsRawTempC(750f), 0.01f)
        assertEquals(75f, ThermalGuard.normalizeSysfsRawTempC(75f), 0.01f)

        assertTrue(ThermalGuard.isSocThermalZoneType("soc_thermal"))
        assertTrue(ThermalGuard.isSocThermalZoneType("aml_thermal"))
        assertTrue(ThermalGuard.isSocThermalZoneType("rtk-thermal"))
        assertTrue(ThermalGuard.isSocThermalZoneType("cpu-0-0"))
        assertTrue(ThermalGuard.isSocThermalZoneType("gpu_thermal"))

        assertFalse(ThermalGuard.isSocThermalZoneType("ddr_thermal"))
        assertFalse(ThermalGuard.isSocThermalZoneType("pmic_temp"))
        assertFalse(ThermalGuard.isSocThermalZoneType("wifi_temp"))
        assertFalse(ThermalGuard.isSocThermalZoneType("battery"))
    }

    @Test
    fun backupMigrationRejectsFloatSchemaVersionAndPreservesLegacyGlassConfig() {
        val floatSchema = JSONObject("""{"schemaVersion":2.9,"pinned":["com.netflix.ninja"]}""")
        try {
            BackupMigration.migrateToLatest(floatSchema)
            fail("Expected UnsupportedBackupSchemaException for non-integer schemaVersion")
        } catch (_: UnsupportedBackupSchemaException) {
            // Expected
        }

        val legacyWithCorruptGlass = JSONObject(
            """{"schemaVersion":1,"glass":"invalid","glassConfig":{"wallpaperId":5,"blur":18},"pinned":["com.netflix.ninja"]}"""
        )
        val migrated = BackupMigration.migrateToLatest(legacyWithCorruptGlass)
        val glassObj = migrated.optJSONObject("glass")
        assertNotNull(glassObj)
        assertEquals(5, glassObj!!.getInt("wallpaperId"))
        assertEquals(18, glassObj.getInt("blur"))
    }

    @Test
    fun all17Native1920x1080WallpapersRemainPreserved() {
        assertEquals(17, WallpaperGenerator.PRESET_NAMES.size)
        assertEquals(1920, WallpaperGenerator.NATIVE_WALLPAPER_WIDTH)
        assertEquals(1080, WallpaperGenerator.NATIVE_WALLPAPER_HEIGHT)
        assertEquals(1920 to 1080, WallpaperGenerator.resolveWallpaperTargetSize(1920, 1080))
        assertEquals(1, WallpaperGenerator.computeDecodeSampleSize(1920, 1080, 1920, 1080))
    }
}
