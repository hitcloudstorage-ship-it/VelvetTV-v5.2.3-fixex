package com.auratv.launcher

import com.auratv.launcher.data.PrefsStore
import com.auratv.launcher.glass.LiquidGlassEngine
import com.auratv.launcher.model.AppCategory
import com.auratv.launcher.model.FocusGlowMode
import com.auratv.launcher.model.GlassConfig
import com.auratv.launcher.model.GlassMaterial
import com.auratv.launcher.model.SortMode
import com.auratv.launcher.model.UiSoundMode
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Regression suite for UI settings persistence & blur disk cache key stability.
 */
class UiSettingsPersistenceRegressionTest {

    @Test
    fun glassConfigJsonRoundTripPreservesAllSavedUiSettings() {
        val saved = GlassConfig(
            blur = 32,
            opacity = 42,
            saturation = 148,
            borderAlpha = 48,
            cornerRadius = 22,
            tintR = 26,
            tintG = 43,
            tintB = 60,
            material = GlassMaterial.TINTED,
            focusGlow = FocusGlowMode.PULSE,
            reduceBlur = false,
            oneLineMode = true,
            wallpaperId = 4,
            customWallpaperUri = "file:///data/user/0/com.auratv.launcher/files/custom_wallpapers/wallpaper_1700000000_picker.png",
            highContrastFocus = true
        ).clamped()

        val json = saved.toJson().toString()
        val restored = GlassConfig.fromJson(JSONObject(json)).clamped()

        assertEquals(saved, restored)
        assertEquals(saved.customWallpaperUri, restored.customWallpaperUri)
        assertTrue(restored.oneLineMode)
        assertTrue(restored.highContrastFocus)
    }

    @Test
    fun backupRoundTripPreservesGlassConfigAndDisplaySettings() {
        val customGlass = GlassConfig(
            blur = 28,
            opacity = 36,
            saturation = 155,
            borderAlpha = 32,
            cornerRadius = 20,
            material = GlassMaterial.CLEAR,
            focusGlow = FocusGlowMode.SHINE,
            oneLineMode = true,
            wallpaperId = 5,
            highContrastFocus = true
        ).clamped()

        val snapshot = PrefsStore.BackupSnapshot(
            glass = customGlass,
            pinned = listOf("com.netflix.ninja", "com.google.android.youtube.tv"),
            hidden = setOf("com.example.hidden"),
            sortMode = SortMode.RECENT,
            showHidden = true,
            idleDim = false,
            slideshow = true,
            force50Hz = true,
            reduceMotion = true,
            useFahrenheit = false,
            dockCapacity = 18,
            lastAppCategory = AppCategory.STREAMING,
            uiSoundMode = UiSoundMode.SOFT_TICK,
            overscanInsetPercent = 3,
            ambientWeatherEffects = false
        )

        val serialized = PrefsStore.serializeBackup(snapshot)
        val restored = PrefsStore.deserializeBackup(serialized)

        assertEquals(customGlass, restored.glass)
        assertEquals(snapshot.pinned, restored.pinned)
        assertEquals(snapshot.hidden, restored.hidden)
        assertEquals(snapshot.sortMode, restored.sortMode)
        assertEquals(snapshot.dockCapacity, restored.dockCapacity)
        assertEquals(snapshot.overscanInsetPercent, restored.overscanInsetPercent)
        assertEquals(snapshot.force50Hz, restored.force50Hz)
        assertEquals(snapshot.reduceMotion, restored.reduceMotion)
        assertEquals(snapshot.uiSoundMode, restored.uiSoundMode)
    }

    @Test
    fun blurCacheKeyIsDeterministicAndTracksBlurParameters() {
        val k1 = LiquidGlassEngine.computeBlurCacheKey("preset:3", 24, 130)
        val k2 = LiquidGlassEngine.computeBlurCacheKey("preset:3", 24, 130)
        val kDiffBlur = LiquidGlassEngine.computeBlurCacheKey("preset:3", 30, 130)
        val kDiffSat = LiquidGlassEngine.computeBlurCacheKey("preset:3", 24, 150)
        val kDiffWall = LiquidGlassEngine.computeBlurCacheKey("preset:4", 24, 130)

        assertEquals(k1, k2)
        assertTrue(k1.startsWith("glass_blur_"))
        assertTrue(k1.endsWith(".jpg"))
        assertNotEquals(k1, kDiffBlur)
        assertNotEquals(k1, kDiffSat)
        assertNotEquals(k1, kDiffWall)
    }
}
