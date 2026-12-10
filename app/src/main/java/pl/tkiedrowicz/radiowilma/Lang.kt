// Radio Wilma Android - author: Sir Williams, license GNU GPL v3.
// The code was written with the help of an AI assistant (Claude, Anthropic).
package pl.tkiedrowicz.radiowilma

import android.content.Context
import android.content.res.Configuration
import java.util.Locale

/** The app language chosen in Settings ("" = follow the system). Resources: values = English, values-pl = Polish. */
object Lang {
    /** A context whose resources use the chosen language; the base context itself when the system language is wanted. */
    fun localized(base: Context): Context {
        val code = Prefs(base).language
        if (code.isEmpty()) return base
        val config = Configuration(base.resources.configuration)
        config.setLocale(Locale.forLanguageTag(code))
        return base.createConfigurationContext(config)
    }

    /** Locale used for dates (weekday, month). */
    fun locale(context: Context): Locale {
        val code = Prefs(context).language
        return if (code.isEmpty()) context.resources.configuration.locales[0] else Locale.forLanguageTag(code)
    }

    /** "pl" or "en": the language sent to web services (weather geocoding). */
    fun code(context: Context): String = if (locale(context).language == "pl") "pl" else "en"
}
