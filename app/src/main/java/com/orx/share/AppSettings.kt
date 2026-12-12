package com.orx.share

import android.content.Context
import android.content.res.Configuration
import java.util.Locale

/** The app's own settings: language and light/dark mode. Kept only in the app's private storage. */
object AppSettings {
    /** Language codes the app is translated into. "system" follows the phone. */
    val LANGUAGES = listOf("system", "ar", "en", "fr", "es", "tr")
    val THEMES = listOf("system", "light", "dark")

    private fun sp(ctx: Context) =
        ctx.applicationContext.getSharedPreferences("orx_prefs", Context.MODE_PRIVATE)

    fun lang(ctx: Context): String =
        sp(ctx).getString("lang", "system")?.takeIf { it in LANGUAGES } ?: "system"

    fun setLang(ctx: Context, code: String) {
        sp(ctx).edit().putString("lang", code).apply()
    }

    fun theme(ctx: Context): String =
        sp(ctx).getString("theme", "system")?.takeIf { it in THEMES } ?: "system"

    fun setTheme(ctx: Context, mode: String) {
        sp(ctx).edit().putString("theme", mode).apply()
    }

    /** The name other phones see when they find this one. Empty = the phone's model name. */
    fun deviceName(ctx: Context): String = sp(ctx).getString("device_name", "") ?: ""

    fun setDeviceName(ctx: Context, name: String) {
        sp(ctx).edit().putString("device_name", name.trim().take(30)).apply()
    }

    fun onboardingDone(ctx: Context): Boolean = sp(ctx).getBoolean("onboarding_done", false)

    fun setOnboardingDone(ctx: Context) {
        sp(ctx).edit().putBoolean("onboarding_done", true).apply()
    }

    /** Makes the activity use the chosen language (and its text direction) instead of the phone's. */
    fun wrap(base: Context): Context {
        val code = lang(base)
        if (code == "system") return base
        val locale = Locale.forLanguageTag(code)
        val config = Configuration(base.resources.configuration)
        config.setLocale(locale)
        config.setLayoutDirection(locale)
        return base.createConfigurationContext(config)
    }
}
