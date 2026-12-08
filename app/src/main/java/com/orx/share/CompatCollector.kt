package com.orx.share

import android.app.ActivityManager
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.FeatureInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import android.os.Environment
import android.os.StatFs
import java.io.File
import java.util.zip.ZipFile

/**
 * Reads this phone and a received APK, then asks [CompatEngine] for the verdict.
 * Everything here only READS: the app is never run or installed.
 */
object CompatCollector {
    private const val MB = 1024L * 1024L
    private const val BACKGROUND_LOCATION = "android.permission.ACCESS_BACKGROUND_LOCATION"
    private const val FOREGROUND_LOCATION = "android.permission.FOREGROUND_SERVICE_LOCATION"

    /** Blocking: run it on a background thread. Returns null when the APK cannot be read. */
    fun analyze(ctx: Context, group: ApkGroup): CompatReport? {
        val app = readApp(ctx, group) ?: return null
        return CompatEngine.evaluate(readDevice(ctx), app)
    }

    fun readDevice(ctx: Context): DeviceProfile {
        val am = ctx.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val mem = ActivityManager.MemoryInfo()
        am.getMemoryInfo(mem)

        val cores = Runtime.getRuntime().availableProcessors()
        var maxKhz = 0L
        for (i in 0 until cores) {
            // Newer Android versions often hide this file; then we simply don't use the CPU speed.
            val khz = try {
                File("/sys/devices/system/cpu/cpu$i/cpufreq/cpuinfo_max_freq")
                    .bufferedReader().use { it.readLine() }.trim().toLong()
            } catch (e: Exception) {
                0L
            }
            if (khz > maxKhz) maxKhz = khz
        }

        val stat = StatFs(Environment.getDataDirectory().path)
        return DeviceProfile(
            sdk = Build.VERSION.SDK_INT,
            abis = Build.SUPPORTED_ABIS.toList(),
            ramMb = mem.totalMem / MB,
            cores = cores,
            maxFreqMhz = (maxKhz / 1000).toInt(),
            glEsVersion = am.deviceConfigurationInfo.reqGlEsVersion,
            hasVulkan = ctx.packageManager.hasSystemFeature(PackageManager.FEATURE_VULKAN_HARDWARE_VERSION),
            freeBytes = stat.availableBytes,
        )
    }

    @Suppress("DEPRECATION")
    fun readApp(ctx: Context, group: ApkGroup): AppProfile? {
        val pm = ctx.packageManager
        val base = group.files.firstOrNull { it.name.endsWith("__base.apk") }
            ?: group.files.firstOrNull()
            ?: return null

        val info: PackageInfo? = try {
            pm.getPackageArchiveInfo(
                base.absolutePath,
                PackageManager.GET_CONFIGURATIONS or PackageManager.GET_PERMISSIONS,
            )
        } catch (e: Exception) {
            null
        }
        if (info == null) return null
        val ai: ApplicationInfo = info.applicationInfo ?: return null

        // Native libraries tell us the CPU types the app was built for and which game engine it uses.
        // Only the file list of the APK is read; nothing is unpacked or run.
        val abis = linkedSetOf<String>()
        val engines = mutableSetOf<Engine>()
        for (f in group.files) {
            try {
                ZipFile(f).use { zip ->
                    val entries = zip.entries()
                    while (entries.hasMoreElements()) {
                        val name = entries.nextElement().name
                        if (!name.startsWith("lib/")) continue
                        val parts = name.split('/')
                        if (parts.size < 3) continue
                        abis += parts[1]
                        val engine = Engine.fromLib(parts[parts.size - 1])
                        if (engine != null) engines += engine
                    }
                }
            } catch (e: Exception) {
                // Unreadable archive: ApkScanner already reports damaged files.
            }
        }

        var reqGl = 0
        var needsVulkan = false
        val missing = mutableListOf<String>()
        val features: Array<FeatureInfo>? = info.reqFeatures
        if (features != null) {
            for (fi in features) {
                val featureName: String? = fi.name
                if (featureName == null) {
                    // A feature without a name is the OpenGL ES version the app asks for.
                    if (fi.reqGlEsVersion > reqGl) reqGl = fi.reqGlEsVersion
                } else if ((fi.flags and FeatureInfo.FLAG_REQUIRED) != 0) {
                    if (featureName.startsWith("android.hardware.vulkan")) {
                        needsVulkan = true
                    } else if (!pm.hasSystemFeature(featureName)) {
                        missing += featureName
                    }
                }
            }
        }

        val perms = info.requestedPermissions?.toSet() ?: emptySet()
        val declaredGame = ai.category == ApplicationInfo.CATEGORY_GAME ||
            (ai.flags and ApplicationInfo.FLAG_IS_GAME) != 0

        return AppProfile(
            minSdk = ai.minSdkVersion,
            targetSdk = ai.targetSdkVersion,
            nativeAbis = abis,
            engines = engines,
            sizeBytes = group.size,
            reqGlEs = reqGl,
            needsVulkan = needsVulkan,
            missingFeatures = missing,
            declaredGame = declaredGame,
            backgroundHeavy = BACKGROUND_LOCATION in perms || FOREGROUND_LOCATION in perms,
        )
    }
}
