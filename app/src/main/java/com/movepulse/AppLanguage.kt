package com.movepulse

import android.content.Context
import android.content.res.Configuration
import java.util.Locale

/**
 * The language of the app: follows the phone ("system") or is forced to one of [supported].
 * To add a language: add a `values-xx/strings.xml`, put its code in [supported] and a name in [nativeName].
 */
object AppLanguage {
    const val SYSTEM = "system"
    val supported = listOf("fr", "en")

    /** Name of a language in that language (shown in the settings). */
    fun nativeName(code: String) = when (code) {
        "fr" -> "Français"
        "en" -> "English"
        else -> code
    }

    private fun prefs(context: Context) = context.getSharedPreferences("language", Context.MODE_PRIVATE)

    fun get(context: Context): String = prefs(context).getString("code", SYSTEM)?.takeIf { it in supported } ?: SYSTEM

    fun set(context: Context, code: String) = prefs(context).edit().putString("code", code).apply()

    /** [base] with the chosen language applied (also sets the default locale, used for dates and numbers). */
    fun wrap(base: Context): Context {
        val code = get(base)
        if (code == SYSTEM) return base
        val locale = Locale(code)
        Locale.setDefault(locale)
        val config = Configuration(base.resources.configuration)
        config.setLocale(locale)
        return base.createConfigurationContext(config)
    }
}
