package com.pico.theelectricfactory.vibelab.content

import android.content.Context
import android.content.SharedPreferences
import android.content.res.Configuration
import android.content.res.Resources
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.util.Locale

/** The UI languages. English is the default; [locale] picks the `values-*` strings. */
enum class Language(val tag: String, val locale: Locale) {
    English("en", Locale.ENGLISH),
    Chinese("zh", Locale.SIMPLIFIED_CHINESE),
}

private const val PREFS_NAME = "settings"
private const val KEY_LANGUAGE = "language"

/**
 * The app's UI language, chosen in-app rather than by the system, so it can change without a
 * restart.
 *
 * Until the user picks one it follows the device: Chinese if the device's language is Chinese,
 * English otherwise. Their pick is saved and wins from then on, whatever the device says.
 *
 * [current] is Compose state and [localizedString] reads it, so switching re-renders every panel
 * in place — the Activity is never recreated, which would tear down the Stage. Only UI text
 * follows it; images, 3D assets and audio are the same in every language.
 *
 * Call [init] before any UI is composed. Main thread only.
 */
object AppLanguage {
    var current by mutableStateOf(Language.English)
        private set

    private var prefs: SharedPreferences? = null
    private val resources = mutableMapOf<Language, Resources>()

    fun init(context: Context) {
        val appContext = context.applicationContext
        prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        Language.entries.forEach { language ->
            val config = Configuration(appContext.resources.configuration)
            config.setLocale(language.locale)
            resources[language] = appContext.createConfigurationContext(config).resources
        }
        val saved = prefs?.getString(KEY_LANGUAGE, null)
        current = Language.entries.firstOrNull { it.tag == saved } ?: deviceLanguage()
    }

    /** The user's pick: applied at once and remembered. */
    fun select(language: Language) {
        current = language
        prefs?.edit()?.putString(KEY_LANGUAGE, language.tag)?.apply()
    }

    /** The settings toolbar's language button: English ⇄ Chinese. */
    fun toggle() {
        select(if (current == Language.Chinese) Language.English else Language.Chinese)
    }

    /** The strings for the current language. Reading it inside a composable subscribes to changes. */
    internal fun resources(): Resources =
        resources[current] ?: error("AppLanguage.init was not called")

    private fun deviceLanguage(): Language {
        // The system's own setting, not this process's default (which an app can change).
        val device = Resources.getSystem().configuration.locales[0]
        return if (device.language == Language.Chinese.locale.language) Language.Chinese
        else Language.English
    }
}

/** A UI string in the app's language — use it instead of `stringResource` for anything shown. */
@Composable
fun localizedString(@StringRes id: Int, vararg args: Any): String =
    AppLanguage.resources().getString(id, *args)
