package com.auratv.launcher.data

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import java.util.Locale

/**
 * Runtime hardware and firmware detector for Reliance Jio Set-Top Boxes
 * (JioFiber JHS200 / JMC / JMB / JHSC / JSB, JioAirFiber JAF / JSTB, JioOS / iWedia builds).
 *
 * Pure Kotlin, zero Play Services, cached once reliably detected per process.
 */
object JioStbProfile {

    val JIO_LAUNCHER_PACKAGES: Set<String> = setOf(
        "com.jio.stb.launcher",
        "com.jio.media.stb.launcher",
        "com.jio.media.stblauncher",
        "com.iwedia.ui.rjio.launcher.reliance",
        "com.iwedia.ui.rjio.launcher",
        "com.jio.stb.home",
        "com.jio.media.stb.home",
        "com.reliance.jio.stb.launcher",
        "com.jio.jioos.launcher",
        "com.jio.stb.homescreen",
        "com.jio.media.stb.homescreen",
        "com.rjil.stb.launcher",
        "com.jio.stb.jioos.launcher",
        "com.jio.airfiber.launcher",
        "com.jio.airfiber.stb.launcher"
    )

    val JIO_SETTINGS_PACKAGES: List<String> = listOf(
        "com.jio.stb.settings",
        "com.jio.stb.setting",
        "com.iwedia.ui.rjio.settings",
        "com.jio.media.stb.settings",
        "com.jio.jioos.settings",
        "com.reliance.jio.stb.settings",
        "com.rjil.stb.settings"
    )

    private val JIO_ECOSYSTEM_PROBE_PACKAGES: List<String> = listOf(
        "com.jio.stb.jiostore",
        "com.jio.media.stb.jiostore",
        "com.jio.stb.jiotvplus",
        "com.jio.media.stb.jiotvplus",
        "com.jio.stb.hellojio",
        "com.jio.media.stb.hellojio"
    )

    private val JIO_BUILD_TOKENS = listOf(
        "jio",
        "rjio",
        "rjil",
        "reliance",
        "jhs200",
        "jiostb",
        "jioos"
    )

    private val JIO_MODEL_PREFIXES = listOf(
        "jhs",
        "jmc",
        "jmb",
        "jhsc",
        "jsb",
        "jaf",
        "jstb"
    )

    @Volatile
    private var cachedIsJioStb: Boolean? = null

    private fun matchesJioModelPrefix(raw: String?): Boolean {
        val normalized = raw?.trim()?.lowercase(Locale.ROOT).orEmpty()
        if (normalized.isEmpty()) return false
        return JIO_MODEL_PREFIXES.any { prefix ->
            if (!normalized.startsWith(prefix) || normalized.length <= prefix.length) {
                return@any false
            }
            val next = normalized[prefix.length]
            when {
                next.isDigit() -> true
                (next == '-' || next == '_' || next == ' ') &&
                    normalized.length > prefix.length + 1 &&
                    normalized[prefix.length + 1].isDigit() -> true
                else -> false
            }
        }
    }

    fun isJioStbBuildSignature(
        manufacturer: String?,
        brand: String?,
        model: String?,
        device: String?,
        product: String?,
        hardware: String? = null
    ): Boolean {
        val fields = listOf(manufacturer, brand, model, device, product, hardware)
            .mapNotNull { it?.trim()?.lowercase(Locale.ROOT)?.takeIf(String::isNotEmpty) }
        if (fields.isEmpty()) return false
        val combined = fields.joinToString(" ")
        if (JIO_BUILD_TOKENS.any { combined.contains(it) }) {
            return true
        }
        return matchesJioModelPrefix(model) ||
            matchesJioModelPrefix(device) ||
            matchesJioModelPrefix(product)
    }

    fun isJioStb(context: Context): Boolean {
        cachedIsJioStb?.let { return it }
        val byBuild = isJioStbBuildSignature(
            manufacturer = Build.MANUFACTURER,
            brand = Build.BRAND,
            model = Build.MODEL,
            device = Build.DEVICE,
            product = Build.PRODUCT,
            hardware = Build.HARDWARE
        )
        if (byBuild) {
            cachedIsJioStb = true
            return true
        }
        val probeResult = hasInstalledJioSystemPackage(context.applicationContext ?: context)
        if (probeResult != null) {
            cachedIsJioStb = probeResult
            return probeResult
        }
        return false
    }

    private fun hasInstalledJioSystemPackage(context: Context): Boolean? {
        val pm = context.packageManager ?: return null
        val probes = JIO_LAUNCHER_PACKAGES + JIO_SETTINGS_PACKAGES + JIO_ECOSYSTEM_PROBE_PACKAGES
        var hadUnexpectedFailure = false
        for (pkg in probes) {
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    pm.getPackageInfo(pkg, PackageManager.PackageInfoFlags.of(0L))
                } else {
                    @Suppress("DEPRECATION")
                    pm.getPackageInfo(pkg, 0)
                }
                return true
            } catch (_: PackageManager.NameNotFoundException) {
                // Expected when package is not installed.
            } catch (_: Throwable) {
                hadUnexpectedFailure = true
            }
        }
        return if (hadUnexpectedFailure) null else false
    }
}
