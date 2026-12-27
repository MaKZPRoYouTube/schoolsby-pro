package by.schoolbypro.ui

import android.content.Context
import android.content.res.Configuration
import android.os.Looper
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.core.content.edit
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import by.schoolbypro.R
import by.schoolbypro.SchoolByApplication
import by.schoolbypro.ui.theme.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MainActivityTest {
    @get:Rule val compose = createEmptyComposeRule()
    private val app: SchoolByApplication get() = ApplicationProvider.getApplicationContext()

    @Before
    fun prepareOfflineLaunch() {
        // Cover real activity creation and configuration changes without checking GitHub for updates.
        app.getSharedPreferences("update_check", Context.MODE_PRIVATE).edit {
            putLong("last_check_ms", System.currentTimeMillis())
        }
        app.sessionStorage.setPowerSavingEnabled(true)
        app.sessionStorage.setReduceTransparency(true)
    }

    @Test
    @Config(sdk = [26, 35], qualifiers = "en-w360dp-h640dp-port")
    fun `login validation and controls follow language and theme changes`() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            compose.onNodeWithTag("login_button").performScrollTo().performClick()
            for (code in listOf("ru", "be", "en")) {
                val resources = app.createConfigurationContext(Configuration().apply {
                    setLocale(Locale.forLanguageTag(code))
                }).resources
                compose.onNodeWithTag("login_lang_$code").performScrollTo().performTouchInput { click() }
                compose.onNodeWithTag("login_lang_$code").assertIsSelected()
                compose.onNodeWithTag("toggle_password_visibility")
                    .assertContentDescriptionEquals(resources.getString(R.string.login_show_password))
                compose.onNodeWithText(resources.getString(R.string.login_empty_fields))
                    .performScrollTo().assertIsDisplayed()
                assertEquals(code, app.sessionStorage.getLanguageCode())
            }
            for (mode in listOf(ThemeMode.LIGHT, ThemeMode.DARK)) {
                compose.onNodeWithTag("login_theme_toggle").performScrollTo().performTouchInput { click() }
                compose.runOnIdle { assertEquals(mode.id, app.sessionStorage.getThemeMode()) }
            }
            scenario.recreate()
            compose.onNodeWithTag("login_lang_en").assertIsSelected()
            compose.onNodeWithTag("login_theme_toggle").performClick()
            compose.runOnIdle { assertEquals(ThemeMode.SYSTEM.id, app.sessionStorage.getThemeMode()) }
        }
    }

    @Test
    @Config(qualifiers = "ru-w640dp-h320dp-land")
    fun `password recovery actions are reachable on a short screen`() {
        ActivityScenario.launch(MainActivity::class.java).use {
            compose.onNodeWithTag("forgot_password_button").performScrollTo().performClick()
            compose.onNodeWithTag("open_reset_password_site").performScrollTo().assertIsDisplayed()
            compose.onNodeWithTag("open_reset_password_in_app").performScrollTo().assertIsDisplayed()
            compose.onNodeWithText(app.getString(R.string.common_close)).performScrollTo().performClick()
            compose.onNodeWithTag("open_reset_password_site").assertDoesNotExist()
        }
    }

    @Test
    @Config(qualifiers = "be-w800dp-h600dp-land-night")
    fun `demo opens each tablet destination and restores selection after recreation`() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            compose.onNodeWithTag("demo_login_button").performScrollTo().performClick()
            compose.waitUntil(timeoutMillis = 15000) {
                shadowOf(Looper.getMainLooper()).idle()
                compose.onAllNodes(hasTestTag("nav_home"))
                    .fetchSemanticsNodes().isNotEmpty()
            }
            for (tab in NavigationTab.entries) {
                compose.onNodeWithTag(tab.testTag).assertIsDisplayed().performTouchInput { click() }
                compose.onNodeWithTag(tab.testTag).assertIsSelected()
                if (tab == NavigationTab.SUBJECTS) exerciseForecast()
            }
            scenario.recreate()
            compose.onNodeWithTag("nav_profile").assertIsSelected()
            scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
            compose.onNodeWithTag("nav_home").assertIsSelected()
        }
    }

    private fun exerciseForecast() {
        // The first listed subject depends on which week of the school year is being shown.
        val simulate = SemanticsMatcher("forecast button") {
            it.config.getOrElse(SemanticsProperties.TestTag) { "" }.startsWith("simulate_button_")
        }
        compose.onNodeWithTag("subjects_list").performScrollToNode(simulate)
        compose.onAllNodes(simulate)[0].performClick()
        compose.onNodeWithTag("sim_add_10").performScrollTo().assertIsDisplayed().performClick()
        compose.onNodeWithTag("sim_added_mark_0").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("sim_reset_button").performScrollTo().performClick()
        compose.onNodeWithTag("sim_added_mark_0").assertDoesNotExist()
        compose.onNodeWithTag("sim_done_button").performScrollTo().performClick()
        compose.onNodeWithTag("sim_add_10").assertDoesNotExist()
    }
}
