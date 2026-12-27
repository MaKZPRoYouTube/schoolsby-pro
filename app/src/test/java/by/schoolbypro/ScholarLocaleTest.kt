package by.schoolbypro

import android.app.Application
import android.content.res.Configuration
import android.os.LocaleList
import by.schoolbypro.data.security.LANGUAGE_SYSTEM
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [26, 35], application = Application::class)
class ScholarLocaleTest {
    @Test
    fun `Android order and region are preserved unless the user chose a language`() {
        val config = Configuration().apply { setLocales(LocaleList.forLanguageTags("fr-FR,be-BY,en-GB,ru")) }
        assertEquals("be-BY", config.scholarLocale(LANGUAGE_SYSTEM).toLanguageTag())
        assertEquals("en", config.scholarLocale("en").toLanguageTag())
        config.setLocales(LocaleList.forLanguageTags("de,en-GB,be-BY"))
        assertEquals("en-GB", config.scholarLocale(LANGUAGE_SYSTEM).toLanguageTag())
        config.setLocales(LocaleList.getEmptyLocaleList())
        assertEquals("ru", config.scholarLocale(LANGUAGE_SYSTEM).toLanguageTag())
    }
}
