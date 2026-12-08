package com.orx.share

/**
 * "Will this app run well on MY phone, and how much battery will it use?"
 * Pure Kotlin (no Android classes), so the rules are easy to read and to change.
 * Everything here is an ESTIMATE from the phone's specs and the app's contents; nothing is run or benchmarked.
 */

enum class Verdict { GOOD, LIMITED, POOR, INCOMPATIBLE }

enum class BatteryUse { LOW, MEDIUM, HIGH }

enum class Reason {
    ANDROID_TOO_OLD,
    NO_MATCHING_CPU,
    GL_TOO_OLD,
    NEEDS_VULKAN,
    MISSING_FEATURE,
    TARGET_TOO_OLD,
    HEAVY_ON_LOW_PHONE,
    HEAVY_ON_MID_PHONE,
    MEDIUM_ON_LOW_PHONE,
    LOW_STORAGE,
}

/** One short explanation shown to the user. [arg]/[arg2] fill the placeholders of that reason's text. */
data class Note(val reason: Reason, val arg: String = "", val arg2: String = "")

class CompatReport(
    val verdict: Verdict,
    val battery: BatteryUse,
    val notes: List<Note>,
)

enum class Engine {
    UNREAL, UNITY, GODOT, COCOS, LIBGDX, GAMEMAKER;

    companion object {
        /** Recognizes a game engine from the name of a native library inside the APK. */
        fun fromLib(file: String): Engine? {
            val n = file.lowercase()
            return when {
                n.contains("unreal") || n.startsWith("libue4") || n.startsWith("libue5") -> UNREAL
                n.startsWith("libunity") || n == "libil2cpp.so" -> UNITY
                n.startsWith("libgodot") -> GODOT
                n.startsWith("libcocos") -> COCOS
                n.startsWith("libgdx") -> LIBGDX
                n.startsWith("libyoyo") || n.startsWith("libgamemaker") -> GAMEMAKER
                else -> null
            }
        }
    }
}

class DeviceProfile(
    val sdk: Int,
    val abis: List<String>,
    val ramMb: Long,
    val cores: Int,
    /** Fastest CPU core in MHz, or 0 when Android hides it. */
    val maxFreqMhz: Int,
    /** OpenGL ES version as the system reports it: (major shl 16) or minor. */
    val glEsVersion: Int,
    val hasVulkan: Boolean,
    val freeBytes: Long,
)

class AppProfile(
    val minSdk: Int,
    val targetSdk: Int,
    val nativeAbis: Set<String>,
    val engines: Set<Engine>,
    val sizeBytes: Long,
    val reqGlEs: Int,
    val needsVulkan: Boolean,
    val missingFeatures: List<String>,
    val declaredGame: Boolean,
    val backgroundHeavy: Boolean,
)

object CompatEngine {
    private const val MB = 1024L * 1024L

    private enum class Tier { LOW, MID, HIGH }
    private enum class Demand { LIGHT, MEDIUM, HEAVY }

    private fun tierOf(d: DeviceProfile): Tier {
        var points = 0
        points += when {
            d.ramMb >= 7000 -> 3
            d.ramMb >= 5000 -> 2
            d.ramMb >= 3000 -> 1
            else -> 0
        }
        points += when {
            d.cores >= 8 -> 1
            d.cores <= 4 -> -1
            else -> 0
        }
        if (d.maxFreqMhz > 0) {
            points += when {
                d.maxFreqMhz >= 2600 -> 1
                d.maxFreqMhz < 2000 -> -1
                else -> 0
            }
        }
        if (d.sdk < 26) points -= 1
        return when {
            points >= 4 -> Tier.HIGH
            points >= 2 -> Tier.MID
            else -> Tier.LOW
        }
    }

    private fun demandOf(a: AppProfile): Demand {
        var score = 0
        when {
            Engine.UNREAL in a.engines -> score += 4
            Engine.UNITY in a.engines -> score += 2
            a.engines.isNotEmpty() -> score += 1
        }
        // Size only says something about games; a big social app is not demanding.
        val gameLike = a.declaredGame || a.engines.isNotEmpty()
        if (gameLike) {
            score += when {
                a.sizeBytes >= 1024 * MB -> 3
                a.sizeBytes >= 500 * MB -> 2
                a.sizeBytes >= 200 * MB -> 1
                else -> 0
            }
        }
        if (a.needsVulkan || a.reqGlEs >= 0x30002) score += 1
        return when {
            score >= 4 -> Demand.HEAVY
            score >= 2 -> Demand.MEDIUM
            else -> Demand.LIGHT
        }
    }

    fun evaluate(d: DeviceProfile, a: AppProfile): CompatReport {
        val notes = mutableListOf<Note>()

        // 1) Hard blockers: the app simply cannot work on this phone.
        var blocked = false
        if (a.minSdk > d.sdk) {
            notes += Note(Reason.ANDROID_TOO_OLD, a.minSdk.toString())
            blocked = true
        }
        if (a.nativeAbis.isNotEmpty() && a.nativeAbis.none { it in d.abis }) {
            notes += Note(Reason.NO_MATCHING_CPU)
            blocked = true
        }
        if (a.reqGlEs > d.glEsVersion) {
            notes += Note(Reason.GL_TOO_OLD, "${a.reqGlEs shr 16}.${a.reqGlEs and 0xFFFF}")
            blocked = true
        }
        if (a.needsVulkan && !d.hasVulkan) {
            notes += Note(Reason.NEEDS_VULKAN)
            blocked = true
        }
        a.missingFeatures.take(3).forEach {
            notes += Note(Reason.MISSING_FEATURE, it)
            blocked = true
        }

        val demand = demandOf(a)
        val tier = tierOf(d)

        if (blocked) {
            return CompatReport(Verdict.INCOMPATIBLE, batteryOf(demand, tier, a), notes)
        }

        // 2) How well will it run?
        var verdict = Verdict.GOOD
        when (demand) {
            Demand.HEAVY -> when (tier) {
                Tier.LOW -> {
                    verdict = Verdict.POOR
                    notes += Note(Reason.HEAVY_ON_LOW_PHONE)
                }
                Tier.MID -> {
                    verdict = Verdict.LIMITED
                    notes += Note(Reason.HEAVY_ON_MID_PHONE)
                }
                Tier.HIGH -> Unit
            }
            Demand.MEDIUM -> if (tier == Tier.LOW) {
                verdict = Verdict.LIMITED
                notes += Note(Reason.MEDIUM_ON_LOW_PHONE)
            }
            Demand.LIGHT -> Unit
        }

        // 3) Storage: installing needs room for the app (about twice its size while installing).
        val needed = a.sizeBytes * 2
        if (a.sizeBytes > 0 && d.freeBytes < needed) {
            notes += Note(Reason.LOW_STORAGE, d.freeBytes.toString(), needed.toString())
            if (verdict == Verdict.GOOD) verdict = Verdict.LIMITED
        }

        // 4) Old apps may misbehave on new Android versions (only a hint, never a block).
        if (a.targetSdk in 1..22 && d.sdk >= 26) notes += Note(Reason.TARGET_TOO_OLD)

        return CompatReport(verdict, batteryOf(demand, tier, a), notes)
    }

    private fun batteryOf(demand: Demand, tier: Tier, a: AppProfile): BatteryUse {
        var level = when (demand) {
            Demand.HEAVY -> 2
            Demand.MEDIUM -> if (tier == Tier.LOW) 2 else 1
            Demand.LIGHT -> 0
        }
        if (a.backgroundHeavy) level += 1
        return when {
            level >= 2 -> BatteryUse.HIGH
            level == 1 -> BatteryUse.MEDIUM
            else -> BatteryUse.LOW
        }
    }
}
