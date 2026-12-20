package com.auratv.launcher.service

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.provider.Settings
import android.view.KeyEvent
import android.view.ViewConfiguration
import android.view.accessibility.AccessibilityEvent
import com.auratv.launcher.MainActivity
import com.auratv.launcher.data.CrashSafeGuard
import com.auratv.launcher.data.JioStbProfile
import com.auratv.launcher.data.PrefsStore
import java.util.Locale

/**
 * Lightweight, opt-in AccessibilityService built for Jio STB and all Android TV / Fire TV /
 * ISP Set-Top Boxes (Airtel Xstream, Tata Play Binge+, DishSMRT/d2h, Mi Box/PatchWall,
 * Google TV, Amlogic/Rockchip/Allwinner/Realtek/Skyworth/Formuler) where the stock OEM
 * launcher cannot be permanently disabled via standard settings.
 *
 * Disabled by default via [PrefsStore.isHomeButtonOverrideEnabled]; never intercepts remote
 * voice/mic, search, volume, TV/EPG/channel, or media keys; automatically yields when
 * [CrashSafeGuard] Safe Mode is active so a startup crash loop can never lock out the STB.
 */
class AuraHomeAccessibilityService : AccessibilityService() {

    private val store by lazy { PrefsStore(this) }
    private val mainHandler by lazy { Handler(Looper.getMainLooper()) }
    private var lastKeyRedirectElapsedMs: Long = -REDIRECT_DEBOUNCE_MS
    private var lastWindowRedirectElapsedMs: Long = -REDIRECT_DEBOUNCE_MS
    private var lastWindowPackage: String = ""
    private var lastAllowedOverlayElapsedMs: Long = -OVERLAY_GRACE_WINDOW_MS
    private var interceptedHomeDown: Boolean = false
    private var homeLongPressTriggered: Boolean = false
    private var swallowNextHomeUp: Boolean = false
    private var bootAutoStartAttempted: Boolean = false
    private var cachedDefaultHomePkg: String? = null
    private var hasCachedDefaultHome: Boolean = false
    private var lastHomeLookupElapsedMs: Long = 0L

    @Volatile
    private var cachedHomeOverrideEnabled: Boolean? = null

    private var loopTargetKey: String = ""
    private var loopWindowStartMs: Long = 0L
    private var loopRedirectCount: Int = 0
    private var loopPausedTargetKey: String = ""
    private var loopPauseUntilMs: Long = 0L

    private var watchedPrefs: SharedPreferences? = null
    private val prefsChangeListener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
        cachedHomeOverrideEnabled = runCatching { store.isHomeButtonOverrideEnabled() }.getOrDefault(false)
    }

    private fun isHomeOverrideActive(): Boolean {
        cachedHomeOverrideEnabled?.let { return it }
        val resolved = runCatching { store.isHomeButtonOverrideEnabled() }.getOrDefault(false)
        cachedHomeOverrideEnabled = resolved
        return resolved
    }

    private val homeLongPressRunnable = Runnable {
        if (interceptedHomeDown) {
            interceptedHomeDown = false
            val isInteractive = runCatching {
                getSystemService(PowerManager::class.java)?.isInteractive
            }.getOrNull() ?: true
            if (isInteractive &&
                isHomeOverrideActive() &&
                !CrashSafeGuard.isSafeModeActive(this)
            ) {
                homeLongPressTriggered = true
                runCatching { performGlobalAction(GLOBAL_ACTION_RECENTS) }
            }
        }
    }

    private val bootAutoStartRunnable = Runnable {
        runCatching {
            val isInteractive = runCatching {
                getSystemService(PowerManager::class.java)?.isInteractive
            }.getOrNull() ?: true
            if (!isInteractive) return@runCatching
            val elapsedMs = SystemClock.elapsedRealtime()
            if (elapsedMs > BOOT_AUTO_START_WINDOW_MS) return@runCatching
            if (!store.isAutoStartOnBootEnabled() || CrashSafeGuard.isSafeModeActive(this)) {
                return@runCatching
            }
            val activePkg = lastWindowPackage.trim()
            if (isSystemSettingsPackage(activePkg) ||
                activePkg.equals(packageName, ignoreCase = true)
            ) {
                return@runCatching
            }
            // On JioOS / Android 11-14 STBs, the stock launcher often starts before AccessibilityService
            // finishes binding, leaving lastWindowPackage empty. Launch from the bound service context.
            if (activePkg.isEmpty() || isBlockedOemLauncher(activePkg) || isDynamicOemHomePackage(activePkg)) {
                bootAutoStartAttempted = true
                BootCompletedReceiver.tryAutoLaunchForCurrentBootAsync(
                    context = applicationContext,
                    bypassCooldown = true,
                    launchContext = this@AuraHomeAccessibilityService
                )
            }
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        serviceConnected = true
        runCatching {
            val prefs = getSharedPreferences("auratv_prefs", Context.MODE_PRIVATE)
            watchedPrefs = prefs
            prefs.registerOnSharedPreferenceChangeListener(prefsChangeListener)
            cachedHomeOverrideEnabled = store.isHomeButtonOverrideEnabled()
        }
        mainHandler.removeCallbacks(bootAutoStartRunnable)
        // Delay slightly so TYPE_WINDOW_STATE_CHANGED delivers System Settings package
        // when the user manually toggles the service in Android TV Settings.
        mainHandler.postDelayed(bootAutoStartRunnable, SERVICE_CONNECTED_BOOT_DELAY_MS)
    }

    override fun onUnbind(intent: Intent?): Boolean {
        serviceConnected = false
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        serviceConnected = false
        runCatching { watchedPrefs?.unregisterOnSharedPreferenceChangeListener(prefsChangeListener) }
        watchedPrefs = null
        mainHandler.removeCallbacks(bootAutoStartRunnable)
        mainHandler.removeCallbacks(homeLongPressRunnable)
        interceptedHomeDown = false
        homeLongPressTriggered = false
        swallowNextHomeUp = false
        super.onDestroy()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null || event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = event.packageName?.toString()?.trim().orEmpty()
        if (pkg.isEmpty()) return
        lastWindowPackage = pkg
        val now = SystemClock.elapsedRealtime()
        if (!bootAutoStartAttempted &&
            now <= BOOT_AUTO_START_WINDOW_MS &&
            !isSystemSettingsPackage(pkg) &&
            !pkg.equals(packageName, ignoreCase = true) &&
            (isBlockedOemLauncher(pkg) || isDynamicOemHomePackage(pkg))
        ) {
            if (store.isAutoStartOnBootEnabled() && !CrashSafeGuard.isSafeModeActive(this)) {
                bootAutoStartAttempted = true
                mainHandler.removeCallbacks(bootAutoStartRunnable)
                BootCompletedReceiver.tryAutoLaunchForCurrentBootAsync(
                    context = applicationContext,
                    bypassCooldown = true,
                    launchContext = this
                )
            }
        }
        if (!isHomeOverrideActive()) {
            cachedDefaultHomePkg = null
            hasCachedDefaultHome = false
            lastHomeLookupElapsedMs = 0L
            return
        }
        if (CrashSafeGuard.isSafeModeActive(this)) return
        if (pkg.equals(packageName, ignoreCase = true)) return
        val className = event.className?.toString()?.trim().orEmpty()
        if (isAllowedSystemOverlayClass(className)) {
            lastAllowedOverlayElapsedMs = now
            return
        }
        val isKnownOem = isBlockedOemLauncher(pkg)
        val isDynamicOem = !isKnownOem && isDynamicOemHomePackage(pkg)
        if (!isKnownOem && !isDynamicOem) return
        if (className.isEmpty()) {
            // Some JioOS / iWedia builds emit null/blank className when returning to stock Home;
            // allow redirect for known OEM launchers unless an allowed system overlay just appeared.
            if (!isKnownOem || (now - lastAllowedOverlayElapsedMs) < OVERLAY_GRACE_WINDOW_MS) {
                return
            }
        }
        val targetKey = "${pkg.lowercase(Locale.ROOT)}|${className.lowercase(Locale.ROOT)}"
        if (isWindowRedirectLoopPaused(targetKey, now)) return
        if (redirectToAuraHome(fromKeyEvent = false)) {
            recordWindowRedirectForLoopBreaker(targetKey, now)
        }
    }

    private fun isWindowRedirectLoopPaused(targetKey: String, nowMs: Long): Boolean {
        return loopPausedTargetKey == targetKey && nowMs < loopPauseUntilMs
    }

    private fun recordWindowRedirectForLoopBreaker(targetKey: String, nowMs: Long) {
        if (loopTargetKey != targetKey || (nowMs - loopWindowStartMs) > LOOP_BREAKER_WINDOW_MS) {
            loopTargetKey = targetKey
            loopWindowStartMs = nowMs
            loopRedirectCount = 1
        } else {
            loopRedirectCount += 1
            if (loopRedirectCount >= LOOP_BREAKER_MAX_REDIRECTS) {
                loopPausedTargetKey = targetKey
                loopPauseUntilMs = nowMs + LOOP_BREAKER_PAUSE_MS
                loopRedirectCount = 0
            }
        }
    }

    override fun onInterrupt() {
        // No ongoing speech/feedback to interrupt.
    }

    override fun onKeyEvent(event: KeyEvent?): Boolean {
        if (event == null) return false
        val keyCode = event.keyCode
        if (keyCode != KeyEvent.KEYCODE_HOME) {
            // Only cancel an active Home press when a DIFFERENT key is pressed DOWN;
            // ignore trailing ACTION_UP events from keys released right as Home is pressed.
            if (interceptedHomeDown && event.action == KeyEvent.ACTION_DOWN) {
                mainHandler.removeCallbacks(homeLongPressRunnable)
                interceptedHomeDown = false
                swallowNextHomeUp = true
            }
            return false
        }
        if (!isHomeOverrideActive()) {
            mainHandler.removeCallbacks(homeLongPressRunnable)
            interceptedHomeDown = false
            homeLongPressTriggered = false
            swallowNextHomeUp = false
            return false
        }
        if (CrashSafeGuard.isSafeModeActive(this)) {
            mainHandler.removeCallbacks(homeLongPressRunnable)
            interceptedHomeDown = false
            homeLongPressTriggered = false
            swallowNextHomeUp = false
            return false
        }
        val isInteractive = runCatching {
            getSystemService(PowerManager::class.java)?.isInteractive
        }.getOrNull() ?: true
        if (!isInteractive) {
            mainHandler.removeCallbacks(homeLongPressRunnable)
            interceptedHomeDown = false
            homeLongPressTriggered = false
            swallowNextHomeUp = false
            return false
        }
        return when (event.action) {
            KeyEvent.ACTION_DOWN -> {
                if ((event.flags and KeyEvent.FLAG_LONG_PRESS) != 0) {
                    mainHandler.removeCallbacks(homeLongPressRunnable)
                    if (!homeLongPressTriggered) {
                        homeLongPressTriggered = true
                        interceptedHomeDown = false
                        runCatching { performGlobalAction(GLOBAL_ACTION_RECENTS) }
                    }
                    true
                } else if (event.repeatCount == 0) {
                    interceptedHomeDown = true
                    homeLongPressTriggered = false
                    swallowNextHomeUp = false
                    mainHandler.removeCallbacks(homeLongPressRunnable)
                    mainHandler.postDelayed(
                        homeLongPressRunnable,
                        ViewConfiguration.getLongPressTimeout().toLong().coerceAtLeast(350L)
                    )
                    true
                } else {
                    interceptedHomeDown || homeLongPressTriggered
                }
            }
            KeyEvent.ACTION_UP -> {
                mainHandler.removeCallbacks(homeLongPressRunnable)
                when {
                    homeLongPressTriggered -> {
                        homeLongPressTriggered = false
                        interceptedHomeDown = false
                        swallowNextHomeUp = false
                        true
                    }
                    interceptedHomeDown -> {
                        interceptedHomeDown = false
                        swallowNextHomeUp = false
                        if ((event.flags and KeyEvent.FLAG_CANCELED) == 0) {
                            redirectToAuraHome(fromKeyEvent = true)
                        }
                        true
                    }
                    swallowNextHomeUp -> {
                        swallowNextHomeUp = false
                        true
                    }
                    else -> false
                }
            }
            else -> false
        }
    }

    private fun resolveDynamicHomeForCategory(category: String): String? = runCatching {
        val homeIntent = Intent(Intent.ACTION_MAIN).addCategory(category)
        val resolved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            packageManager.resolveActivity(
                homeIntent,
                PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong())
            )
        } else {
            @Suppress("DEPRECATION")
            packageManager.resolveActivity(homeIntent, PackageManager.MATCH_DEFAULT_ONLY)
        }
        resolved?.activityInfo?.packageName?.trim()?.takeIf {
            it.isNotEmpty() && !it.equals("android", ignoreCase = true) && !it.equals(packageName, ignoreCase = true)
        }
    }.getOrNull()

    private fun isDynamicOemHomePackage(pkg: String): Boolean {
        val now = SystemClock.elapsedRealtime()
        if (!hasCachedDefaultHome || (now - lastHomeLookupElapsedMs) > HOME_LOOKUP_CACHE_MS) {
            lastHomeLookupElapsedMs = now
            cachedDefaultHomePkg = resolveDynamicHomeForCategory(Intent.CATEGORY_HOME)
                ?: resolveDynamicHomeForCategory("android.intent.category.LEANBACK_HOME")
            hasCachedDefaultHome = true
        }
        val dynamicHome = cachedDefaultHomePkg ?: return false
        return pkg.equals(dynamicHome, ignoreCase = true)
    }

    private fun redirectToAuraHome(fromKeyEvent: Boolean): Boolean {
        if (CrashSafeGuard.isSafeModeActive(this)) return false
        val isInteractive = runCatching {
            getSystemService(PowerManager::class.java)?.isInteractive
        }.getOrNull() ?: true
        if (!isInteractive) return false
        val now = SystemClock.elapsedRealtime()
        val lastSameSourceMs = if (fromKeyEvent) lastKeyRedirectElapsedMs else lastWindowRedirectElapsedMs
        if (!shouldAllowRedirect(now, lastSameSourceMs)) return false
        val launched = runCatching {
            val homeIntent = Intent(this, MainActivity::class.java).apply {
                addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP or
                        Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED
                )
            }
            startActivity(homeIntent)
        }.isSuccess
        if (launched) {
            if (fromKeyEvent) {
                lastKeyRedirectElapsedMs = now
            } else {
                lastWindowRedirectElapsedMs = now
            }
        }
        return launched
    }

    companion object {
        internal const val REDIRECT_DEBOUNCE_MS = 600L
        private const val SERVICE_CONNECTED_BOOT_DELAY_MS = 500L
        private const val HOME_LOOKUP_CACHE_MS = 30_000L
        private const val BOOT_AUTO_START_WINDOW_MS = 180_000L
        private const val OVERLAY_GRACE_WINDOW_MS = 1_500L
        internal const val LOOP_BREAKER_WINDOW_MS = 5_000L
        internal const val LOOP_BREAKER_MAX_REDIRECTS = 5
        internal const val LOOP_BREAKER_PAUSE_MS = 15_000L

        @Volatile
        private var serviceConnected: Boolean = false

        fun isServiceConnected(): Boolean = serviceConnected

        internal fun shouldAllowRedirect(nowElapsedMs: Long, lastRedirectMs: Long): Boolean =
            (nowElapsedMs - lastRedirectMs) >= REDIRECT_DEBOUNCE_MS

        private val SYSTEM_SETTINGS_PACKAGES = buildSet {
            add("com.android.settings")
            add("com.android.tv.settings")
            add("com.google.android.tv.settings")
            // Jio STB (single source of truth from JioStbProfile)
            addAll(JioStbProfile.JIO_SETTINGS_PACKAGES)
            addAll(listOf(
            // Indian ISP / DTH STBs
            "com.airtel.stb.settings",
            "com.tataplay.settings",
            "com.tatasky.settings",
            // Global STB / Fire TV / Smart TV OEMs
            "com.amazon.tv.settings",
            "com.amazon.tv.settings.v2",
            "com.xiaomi.mitv.settings",
            "com.droidlogic.tv.settings",
            "com.amlogic.tv.settings",
            "com.skyworth.tv.settings",
            "com.tcl.settings",
            "com.sony.dtv.settings",
            "com.hisense.tv.settings",
            "com.oneplus.tv.settings",
            "com.realme.tv.settings"
            ))
        }

        internal fun isSystemSettingsPackage(packageName: String?): Boolean {
            val normalized = packageName?.trim()?.lowercase(Locale.ROOT).orEmpty()
            return normalized.isNotEmpty() && normalized in SYSTEM_SETTINGS_PACKAGES
        }

        private val KNOWN_OEM_LAUNCHER_PACKAGES = buildSet {
            // Jio STB (all Reliance / JioOS / JioAirFiber / iWedia variants from JioStbProfile)
            addAll(JioStbProfile.JIO_LAUNCHER_PACKAGES)
            addAll(listOf(
            // Indian ISP / DTH STBs (Airtel Xstream, Tata Play Binge+, DishSMRT, d2h, ACT, Hathway, GTPL, DEN, Excitel)
            "com.airtel.xstream.launcher",
            "com.airtel.stb.launcher",
            "com.airtel.tv.launcher",
            "com.bharti.airtel.stb.launcher",
            "com.tataplay.binge.launcher",
            "com.tataplay.stb.launcher",
            "com.tatasky.binge.launcher",
            "com.tatasky.stb.launcher",
            "com.dish.smrt.launcher",
            "com.dishtv.stb.launcher",
            "com.dishtv.launcher",
            "com.d2h.stb.launcher",
            "com.act.stb.launcher",
            "com.hathway.stb.launcher",
            "com.gtpl.stb.launcher",
            "com.den.stb.launcher",
            "com.excitel.stb.launcher",
            // Google TV & Android TV stock launchers
            "com.google.android.apps.tv.launcherx",
            "com.google.android.tvlauncher",
            "com.android.tv.launcher",
            "com.android.launcher3",
            // Amazon Fire TV
            "com.amazon.tv.launcher",
            "com.amazon.firehomestarter",
            "com.amazon.tv.leanbacklauncher",
            // Xiaomi / Mi Box / PatchWall
            "com.mitv.tvhome",
            "com.xiaomi.tv.launcher",
            "com.mi.android.tv.launcher",
            "com.miui.tv.launcher",
            // Global STB SoCs, ODMs & Smart TVs (Amlogic/Droidlogic, Rockchip, Allwinner, Realtek, Skyworth, SDMC, SEI, Humax, Kaon, Sagemcom, ZTE, Huawei, Coship, TCL, Hisense, Sony, OnePlus, Realme, Formuler)
            "com.droidlogic.launcher",
            "com.amlogic.launcher",
            "com.mbx.launcher",
            "com.rockchip.launcher",
            "com.allwinner.launcher",
            "com.realtek.launcher",
            "com.skyworth.tv.launcher",
            "com.sdmc.launcher",
            "com.sei.launcher",
            "com.humax.launcher",
            "com.kaon.launcher",
            "com.sagemcom.launcher",
            "com.zte.stb.launcher",
            "com.huawei.stb.launcher",
            "com.coship.launcher",
            "com.tcl.launcher",
            "com.hisense.tv.launcher",
            "com.sony.dtv.homelauncher",
            "com.oneplus.tv.launcher",
            "com.realme.tv.launcher",
            "tv.formuler.mytvonline.launcher"
            ))
        }

        /**
         * Keys that must ALWAYS pass straight through to the OS / TV remote stack and never be consumed.
         */
        fun shouldPassThroughKey(keyCode: Int): Boolean = when (keyCode) {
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
            KeyEvent.KEYCODE_MEDIA_FAST_FORWARD,
            KeyEvent.KEYCODE_MEDIA_RECORD,
            KeyEvent.KEYCODE_MEDIA_EJECT,
            KeyEvent.KEYCODE_MEDIA_CLOSE,
            KeyEvent.KEYCODE_MEDIA_AUDIO_TRACK,
            KeyEvent.KEYCODE_MEDIA_TOP_MENU,
            KeyEvent.KEYCODE_MEDIA_SKIP_FORWARD,
            KeyEvent.KEYCODE_MEDIA_SKIP_BACKWARD,
            KeyEvent.KEYCODE_MEDIA_STEP_FORWARD,
            KeyEvent.KEYCODE_MEDIA_STEP_BACKWARD -> true
            else -> false
        }

        // Longer unambiguous tokens matched via substring on lowercased simple class name
        private val ALLOWED_OVERLAY_SUBSTRING_TOKENS = listOf(
            "settings",
            "bluetooth",
            "wifi",
            "network",
            "dialog",
            "chooser",
            "permission",
            "volume",
            "input",
            "toast",
            "alert",
            "recents",
            "overview",
            "search",
            "assistant",
            "notification",
            "panel",
            "voice",
            "hellojio",
            "jiovoice",
            "remote",
            "power",
            "shutdown",
            "reboot",
            "quicksettings",
            "controlcenter",
            "screensaver",
            "dream",
            "sleep",
            "hdmi",
            "source",
            "account",
            "signin",
            "login",
            "update",
            "keyboard",
            "accessibility"
        )

        // Short/ambiguous tokens matched ONLY against whole camelCase / delimiter-split words
        // so "mic" never matches "Dynamic", "ime" never matches "Prime"/"Time", "ota" never matches "Rotate", etc.
        private val ALLOWED_OVERLAY_EXACT_WORD_TOKENS = setOf(
            "pip",
            "mic",
            "pair",
            "pairing",
            "cast",
            "ota",
            "ime"
        )

        private fun splitIdentifierWords(simpleName: String): List<String> {
            val words = ArrayList<String>(8)
            val current = StringBuilder()
            for (i in simpleName.indices) {
                val c = simpleName[i]
                if (!c.isLetterOrDigit()) {
                    if (current.isNotEmpty()) {
                        words.add(current.toString().lowercase(Locale.ROOT))
                        current.setLength(0)
                    }
                    continue
                }
                if (current.isNotEmpty() && c.isUpperCase()) {
                    val prev = simpleName[i - 1]
                    val nextIsLower = (i + 1 < simpleName.length) && simpleName[i + 1].isLowerCase()
                    if (prev.isLowerCase() || (prev.isUpperCase() && nextIsLower)) {
                        words.add(current.toString().lowercase(Locale.ROOT))
                        current.setLength(0)
                    }
                }
                current.append(c)
            }
            if (current.isNotEmpty()) {
                words.add(current.toString().lowercase(Locale.ROOT))
            }
            return words
        }

        /**
         * Avoids bouncing users out of OEM quick-settings, Bluetooth, Wi-Fi, HDMI input,
         * volume, recents, assistant, notification, or permission overlays that some ISP STBs
         * host inside the OEM launcher package, without false-matching OEM Home activities.
         */
        fun isAllowedSystemOverlayClass(className: String?): Boolean {
            val trimmed = className?.trim().orEmpty()
            if (trimmed.isEmpty()) return false
            val rawSimpleName = trimmed.substringAfterLast('.')
            if (rawSimpleName.isEmpty()) return false
            val lowerSimple = rawSimpleName.lowercase(Locale.ROOT)
            if (ALLOWED_OVERLAY_SUBSTRING_TOKENS.any { lowerSimple.contains(it) }) {
                return true
            }
            val words = splitIdentifierWords(rawSimpleName)
            return words.any { it in ALLOWED_OVERLAY_EXACT_WORD_TOKENS }
        }

        fun isBlockedOemLauncher(packageName: String?): Boolean {
            val normalized = packageName?.trim()?.lowercase(Locale.ROOT).orEmpty()
            return normalized.isNotEmpty() && normalized in KNOWN_OEM_LAUNCHER_PACKAGES
        }

        fun isServiceEnabledInSystem(context: Context): Boolean {
            val accessibilityEnabled = runCatching {
                Settings.Secure.getInt(
                    context.contentResolver,
                    Settings.Secure.ACCESSIBILITY_ENABLED,
                    0
                )
            }.getOrDefault(0)
            if (accessibilityEnabled != 1) return false
            val enabledServices = runCatching {
                Settings.Secure.getString(
                    context.contentResolver,
                    Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
                )
            }.getOrNull().orEmpty()
            if (enabledServices.isBlank()) return false
            val expected = ComponentName(context.applicationContext, AuraHomeAccessibilityService::class.java)
            val fullName = expected.flattenToString()
            val shortName = expected.flattenToShortString()
            return enabledServices.split(':').any { entry ->
                val trimmed = entry.trim()
                trimmed.equals(fullName, ignoreCase = true) ||
                    trimmed.equals(shortName, ignoreCase = true)
            }
        }
    }
}
