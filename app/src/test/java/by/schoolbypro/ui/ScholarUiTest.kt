package by.schoolbypro.ui

import android.content.res.Configuration
import android.os.Looper
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.lifecycle.viewModelScope
import androidx.test.core.app.ApplicationProvider
import by.schoolbypro.R
import by.schoolbypro.SchoolByApplication
import by.schoolbypro.data.demo.DemoSchoolData
import by.schoolbypro.data.model.NewsItem
import by.schoolbypro.data.repository.SchoolsByRepository
import by.schoolbypro.data.security.SessionStorage
import by.schoolbypro.formatDiaryDay
import by.schoolbypro.ui.components.LiquidGlassBottomBar
import by.schoolbypro.ui.components.LiquidNavItem
import by.schoolbypro.ui.screens.LoginScreen
import by.schoolbypro.ui.screens.NewsScreen
import by.schoolbypro.ui.theme.SchoolByTheme
import by.schoolbypro.ui.util.formatGradeAverage
import by.schoolbypro.ui.viewmodel.AuthViewModel
import by.schoolbypro.ui.viewmodel.NewsViewModel
import by.schoolbypro.ui.viewmodel.SettingsViewModel
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.IOException
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ScholarUiTest {
    @get:Rule val compose = createComposeRule()

    @Test
    @Config(sdk = [26, 35], qualifiers = "en")
    fun `cached dates and grade averages reformat when the app language changes`() {
        val language = mutableStateOf("en")
        compose.setContent {
            val config = Configuration(LocalConfiguration.current).apply {
                setLocale(Locale.forLanguageTag(language.value))
            }
            CompositionLocalProvider(LocalConfiguration provides config) {
                val day = formatDiaryDay("2026-09-07", "07.09", LocalConfiguration.current.locales[0])
                BasicText("$day: ${formatGradeAverage(8.5)}")
            }
        }
        compose.onNodeWithText("Monday, 7 September: 8.50").assertIsDisplayed()
        compose.runOnIdle { language.value = "be" }
        compose.onNodeWithText("Панядзелак, 7 верасня: 8,50").assertIsDisplayed()
        compose.runOnIdle { language.value = "ru" }
        compose.onNodeWithText("Понедельник, 7 сентября: 8,50").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "ru-w320dp-h568dp-port")
    fun `compact login scrolls to actions and restores hidden password mode`() {
        val app = ApplicationProvider.getApplicationContext<SchoolByApplication>()
        val auth = AuthViewModel(app.repository, app)
        val settings = SettingsViewModel(app.sessionStorage, app.repository)
        val restoration = StateRestorationTester(compose)
        restoration.setContent {
            SchoolByTheme(reduceMotion = true, reduceTransparency = true) {
                LoginScreen(auth, settings, app.sessionStorage, {}, {})
            }
        }
        compose.onNodeWithTag("demo_login_button").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("login_button").performScrollTo().performClick()
        compose.onNodeWithText(app.getString(R.string.login_empty_fields)).performScrollTo().assertIsDisplayed()
        val username = compose.onNodeWithTag("username_input")
        username.performScrollTo().performClick().performTextInput("demo")
        username.performImeAction()
        compose.onNodeWithTag("password_input").assertIsFocused().performTextInput("sample")
        val toggle = compose.onNodeWithTag("toggle_password_visibility")
        toggle.performScrollTo().performClick()
        toggle.assertContentDescriptionEquals(app.getString(R.string.login_hide_password))
        restoration.emulateSavedInstanceStateRestore()
        compose.onNodeWithTag("username_input").assertTextEquals("demo")
        compose.onNodeWithTag("password_input").assertTextEquals("")
        compose.onNodeWithTag("toggle_password_visibility")
            .assertContentDescriptionEquals(app.getString(R.string.login_show_password))
    }

    @Test
    @Config(sdk = [26, 35], qualifiers = "be-w320dp-h568dp-port")
    fun `login explains whether the diary will be saved on this device`() {
        val app = ApplicationProvider.getApplicationContext<SchoolByApplication>()
        val auth = AuthViewModel(app.repository, app)
        var unavailable = true
        val storage = object : SessionStorage by app.sessionStorage {
            override fun hasSecureStorageError() = unavailable
        }
        val settings = SettingsViewModel(storage, app.repository)
        compose.setContent {
            SchoolByTheme(reduceMotion = true, reduceTransparency = true) {
                LoginScreen(auth, settings, storage, {}, {})
            }
        }
        val warning = compose.onNodeWithText(app.getString(R.string.settings_security_fallback_warning))
        val note = compose.onNodeWithText(app.getString(R.string.login_security_note))
        warning.performScrollTo().assertIsDisplayed()
        note.assertDoesNotExist()
        compose.runOnIdle {
            unavailable = false
            settings.reloadProfile()
        }
        note.performScrollTo().assertIsDisplayed()
        warning.assertDoesNotExist()
    }

    @Test
    @Config(sdk = [26], qualifiers = "en-w360dp-h640dp-port")
    fun `Android 8 demo button opens local account without scheduling sync`() {
        val app = ApplicationProvider.getApplicationContext<SchoolByApplication>()
        var scheduled = false
        var opened = false
        val auth = AuthViewModel(app.repository, app) { scheduled = true }
        val settings = SettingsViewModel(app.sessionStorage, app.repository)
        compose.setContent {
            SchoolByTheme(reduceMotion = true, reduceTransparency = true) {
                LoginScreen(auth, settings, app.sessionStorage, {}, { opened = true })
            }
        }
        compose.onNodeWithTag("demo_login_button").performScrollTo().assertIsDisplayed().performTouchInput { click() }
        compose.runOnIdle {
            val state = auth.uiState.value
            check(state.isLoading || state.isLoggedIn || state.errorRes != null) { "Demo action did not start" }
        }
        compose.waitUntil(timeoutMillis = 15000) {
            // Room completes off the main thread. Dispatch its result on Robolectric's paused looper.
            shadowOf(Looper.getMainLooper()).idle()
            check(auth.uiState.value.errorRes == null) { "Demo data initialization failed" }
            opened
        }
        compose.runOnIdle {
            check(app.sessionStorage.isDemoMode())
            check(auth.uiState.value.isLoggedIn && auth.uiState.value.isDemoMode)
            check(!scheduled)
        }
    }

    @Test
    @Config(qualifiers = "en-w360dp-h740dp-port")
    fun `demo news loads and close responds to a touch event`() {
        val app = ApplicationProvider.getApplicationContext<SchoolByApplication>()
        app.sessionStorage.saveSession(DemoSchoolData.DEMO_SUBDOMAIN, DemoSchoolData.DEMO_PUPIL_ID, null, null, null, null)
        app.sessionStorage.setDemoMode(true)
        val news = NewsViewModel(app.repository)
        var closed = false
        compose.setContent {
            SchoolByTheme(reduceMotion = true, reduceTransparency = true) {
                NewsScreen(news, app.sessionStorage, {}, { closed = true })
            }
        }
        compose.waitUntil(timeoutMillis = 10000) {
            shadowOf(Looper.getMainLooper()).idle()
            news.news.value.isNotEmpty()
        }
        compose.onNodeWithText(news.news.value.first().title).assertIsDisplayed()
        compose.onNodeWithTag("news_close_button").assertIsDisplayed().performTouchInput { click() }
        compose.runOnIdle { check(closed) }
    }

    @Test
    @Config(sdk = [26, 35], qualifiers = "ru-w640dp-h320dp-land")
    fun `empty news lets the user scroll to retry offline and reach the refreshed article`() {
        val app = ApplicationProvider.getApplicationContext<SchoolByApplication>()
        val feed = MutableStateFlow(emptyList<NewsItem>())
        var calls = 0
        val article = NewsItem("one", "Library", null, "Opening hours", null)
        val news = NewsViewModel(object : SchoolsByRepository by app.repository {
            override fun getNews() = feed
            override suspend fun syncNews(): Result<Unit> {
                if (++calls == 1) return Result.failure(IOException("offline"))
                feed.value = listOf(article)
                return Result.success(Unit)
            }
        })
        try {
            compose.setContent {
                SchoolByTheme(reduceMotion = true, reduceTransparency = true) {
                    NewsScreen(news, app.sessionStorage, {}, {})
                }
            }
            compose.onNodeWithText(app.getString(R.string.error_network)).assertIsDisplayed()
            compose.onNodeWithText(app.getString(R.string.common_refresh)).performScrollTo()
                .assertIsDisplayed().performTouchInput { click() }
            compose.runOnIdle { assertEquals(2, calls) }
            compose.onNodeWithText(app.getString(R.string.error_network)).assertDoesNotExist()
            compose.onNodeWithText(article.title).assertIsDisplayed()
        } finally {
            news.viewModelScope.cancel()
        }
    }

    @Test
    @Config(qualifiers = "en-w320dp-h568dp-port")
    fun `news shows the destination that opens in the browser`() {
        val app = ApplicationProvider.getApplicationContext<SchoolByApplication>()
        val article = NewsItem("one", "Library", null, "Opening hours", "https://library.example.test/books/")
        val news = NewsViewModel(object : SchoolsByRepository by app.repository {
            override fun getNews() = MutableStateFlow(listOf(article))
            override suspend fun syncNews() = Result.success(Unit)
        })
        try {
            compose.setContent {
                SchoolByTheme(reduceMotion = true, reduceTransparency = true) {
                    NewsScreen(news, app.sessionStorage, {}, {})
                }
            }
            compose.onNodeWithText("library.example.test").assertIsDisplayed().performTouchInput { click() }
            compose.runOnIdle { assertEquals(article.url, shadowOf(app).nextStartedActivity?.dataString) }
        } finally {
            news.viewModelScope.cancel()
        }
    }

    @Test
    @Config(qualifiers = "be-w320dp-h568dp-port-night")
    fun `compact bottom navigation responds to touch on all five tabs`() {
        val selection = mutableIntStateOf(0)
        compose.setContent {
            SchoolByTheme(reduceMotion = true, reduceTransparency = true) {
                val items = NavigationTab.entries.map {
                    LiquidNavItem(stringResource(it.labelRes), it.selectedIcon, it.unselectedIcon, it.testTag)
                }
                LiquidGlassBottomBar(items, selection.intValue, { selection.intValue = it })
            }
        }
        for (tab in NavigationTab.entries.reversed()) {
            val item = compose.onNodeWithTag(tab.testTag)
            item.assertIsDisplayed().performTouchInput { click() }
            item.assertIsSelected()
        }
    }
}
