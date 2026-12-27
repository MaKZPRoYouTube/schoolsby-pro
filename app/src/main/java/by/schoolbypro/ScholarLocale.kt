package by.schoolbypro

import android.content.res.Configuration
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.util.Locale

internal val scholarLanguages = listOf("ru", "be", "en")

/** Use Android's language order (including per-app settings) unless Scholar has an override. */
internal fun Configuration.scholarLocale(languageCode: String): Locale {
    if (languageCode in scholarLanguages) return Locale.forLanguageTag(languageCode)
    for (i in 0 until locales.size()) {
        val locale = locales[i]
        if (locale.language in scholarLanguages) return locale
    }
    return Locale.forLanguageTag("ru") // Default resources are Russian.
}

private val diaryDayFormat = DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale.ROOT)

/** A server label may be in a different language or come from an older cache without dates. */
internal fun formatDiaryDay(dateIso: String?, dayLabel: String?, locale: Locale): String? {
    if (!dateIso.isNullOrBlank()) {
        try {
            return LocalDate.parse(dateIso).format(diaryDayFormat.withLocale(locale))
                .replaceFirstChar { it.titlecase(locale) }
        } catch (_: DateTimeParseException) {
            // Keep the original label if the date cannot be parsed.
        }
    }
    return dayLabel?.takeIf { it.isNotBlank() }
}
