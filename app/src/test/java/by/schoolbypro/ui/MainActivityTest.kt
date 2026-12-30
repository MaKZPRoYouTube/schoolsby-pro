package by.schoolbypro.ui

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.Looper
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToKey
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.core.content.edit
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import androidx.work.WorkManager
import by.schoolbypro.R
import by.schoolbypro.SchoolByApplication
import by.schoolbypro.data.demo.DemoSchoolData
import by.schoolbypro.data.security.LANGUAGE_SYSTEM
import by.schoolbypro.ui.theme.ThemeMode
import by.schoolbypro.ui.viewmodel.AuthViewModel
import by.schoolbypro.worker.NotificationHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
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
        val manager = app.getSystemService(NotificationManager::class.java)!!
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            compose.onNodeWithTag("login_lang_en").assertIsSelected()
            assertEquals(LANGUAGE_SYSTEM, app.sessionStorage.getLanguageCode())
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
                val channelName = resources.getString(R.string.notif_channel_name)
                compose.waitUntil(timeoutMillis = 5000) {
                    manager.getNotificationChannel(NotificationHelper.CHANNEL_ID)?.name == channelName
                }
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
    @Config(sdk = [26, 35], qualifiers = "fr-rFR-w360dp-h640dp-port")
    fun `unsupported system language uses Russian without changing the preference`() {
        ActivityScenario.launch(MainActivity::class.java).use {
            compose.onNodeWithTag("login_lang_ru").assertIsSelected()
            compose.onNodeWithTag("toggle_password_visibility").assertContentDescriptionEquals("Показать пароль")
            assertEquals(LANGUAGE_SYSTEM, app.sessionStorage.getLanguageCode())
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

    private fun marksIntent(): Intent {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        assertTrue(NotificationHelper.sendTestNotification(app))
        val manager = app.getSystemService(NotificationManager::class.java)!!
        return shadowOf(manager.activeNotifications.single().notification.contentIntent).savedIntent
    }

    private fun initializeWorkManager() {
        // Robolectric may skip the Startup provider used by WorkManager on devices.
        if (!WorkManager.isInitialized()) {
            WorkManager.initialize(app, androidx.work.Configuration.Builder().build())
        }
    }

    @Test
    @Config(sdk = [26, 35])
    fun `expiry removes the posted marks notification while keeping the profile for sign in`() {
        initializeWorkManager()
        app.sessionStorage.saveSession("first", "11", "Student", "School", "fixture", null)
        val auth = AuthViewModel(app.repository, app)
        assertTrue(auth.uiState.value.isLoggedIn)
        marksIntent()
        auth.expireSession()
        assertTrue(!auth.uiState.value.isLoggedIn && !app.repository.isUserLoggedIn())
        assertTrue(app.getSystemService(NotificationManager::class.java)!!.activeNotifications.isEmpty())
        assertEquals("Student", app.repository.getStudentName())
        assertEquals("11", app.repository.getPupilId())
    }

    @Test
    @Config(qualifiers = "en-w360dp-h740dp-port")
    fun `notification survives recreation during login but is not replayed after leaving the diary`() {
        ActivityScenario.launch<MainActivity>(marksIntent()).use { scenario ->
            compose.onNodeWithTag("login_button").assertExists()
            scenario.recreate()
            enterDemo()
            compose.onNodeWithTag("nav_diary").assertIsSelected()
            scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
            compose.onNodeWithTag("nav_home").assertIsSelected()
            scenario.recreate()
            compose.onNodeWithTag("nav_home").assertIsSelected()
        }
    }

    @Test
    @Config(qualifiers = "en-w360dp-h740dp-port")
    fun `opening a marks notification from news after rotation shows the current diary once`() {
        val quarters = DemoSchoolData.quarters()
        val current = quarters.single { it.isCurrent }.id
        val other = quarters.first { !it.isCurrent }.id
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            enterDemo()
            compose.onNodeWithTag("nav_diary").performClick()
            waitForTag("diary_quarter_$current")
            compose.onNodeWithTag("diary_quarter_$other").performTouchInput { click() }
            compose.onNodeWithTag("diary_quarter_$other").assertIsSelected()
            compose.onNodeWithTag("nav_profile").performClick()
            val profile = compose.onNodeWithTag("profile_list")
            profile.performScrollToNode(hasTestTag("language_ru"))
            compose.onNodeWithTag("language_ru").performClick()
            compose.onNodeWithTag("language_ru").assertIsSelected()
            assertEquals("ru", app.sessionStorage.getLanguageCode())
            compose.onNodeWithTag("language_system").performClick()
            compose.onNodeWithTag("language_system").assertIsSelected()
            assertEquals(LANGUAGE_SYSTEM, app.sessionStorage.getLanguageCode())
            compose.onNodeWithTag("nav_home").performClick()
            compose.onNodeWithTag("home_news_button").assertIsDisplayed().performTouchInput { click() }
            compose.onNodeWithTag("news_refresh_button").assertIsDisplayed().performTouchInput { click() }
            scenario.recreate()
            compose.onNodeWithTag("news_close_button").assertIsDisplayed()

            val intent = marksIntent()
            scenario.onActivity { InstrumentationRegistry.getInstrumentation().callActivityOnNewIntent(it, intent) }
            compose.onNodeWithTag("news_close_button").assertDoesNotExist()
            compose.onNodeWithTag("nav_diary").assertIsSelected()
            compose.onNodeWithTag("diary_quarter_$current").assertIsSelected()
            scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
            compose.onNodeWithTag("nav_home").assertIsSelected()
            scenario.recreate()
            compose.onNodeWithTag("nav_home").assertIsSelected()
        }
    }

    private fun enterDemo() {
        compose.onNodeWithTag("demo_login_button").performScrollTo().performClick()
        waitForTag("nav_home")
    }

    private fun waitForTag(tag: String) {
        compose.waitUntil(timeoutMillis = 15000) {
            shadowOf(Looper.getMainLooper()).idle()
            compose.onAllNodes(hasTestTag(tag)).fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test
    @Config(sdk = [26, 35], qualifiers = "en-w360dp-h740dp-port")
    fun `diary and forecast keep independent quarter choices on recreation and reset on logout`() {
        initializeWorkManager()
        val quarters = DemoSchoolData.quarters()
        val current = quarters.single { it.isCurrent }.id
        val (diary, forecast) = quarters.filterNot { it.isCurrent }.map { it.id }
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            enterDemo()
            compose.onNodeWithTag("nav_diary").performClick()
            waitForTag("diary_quarter_$current")
            compose.onNodeWithTag("diary_quarter_$diary").performTouchInput { click() }
            compose.onNodeWithTag("diary_quarter_$diary").assertIsSelected()
            compose.onNodeWithTag("nav_subjects").performClick()
            waitForTag("subjects_quarter_$current")
            compose.onNodeWithTag("subjects_quarter_$forecast").performTouchInput { click() }
            compose.onNodeWithTag("subjects_quarter_$forecast").assertIsSelected()
            scenario.recreate()
            compose.onNodeWithTag("nav_subjects").assertIsSelected()
            waitForTag("subjects_quarter_$forecast")
            compose.onNodeWithTag("subjects_quarter_$forecast").assertIsSelected()
            compose.onNodeWithTag("nav_diary").performClick()
            compose.onNodeWithTag("diary_quarter_$diary").assertIsSelected()

            marksIntent()
            compose.onNodeWithTag("nav_profile").performClick()
            compose.onNodeWithTag("profile_list").performScrollToKey("logout_row")
            compose.onNodeWithTag("logout_button").assertIsDisplayed().performClick()
            compose.onNode(hasText(app.getString(R.string.settings_logout)) and hasClickAction() and
                hasAnyAncestor(isDialog())).performClick()
            waitForTag("demo_login_button")
            assertTrue(app.getSystemService(NotificationManager::class.java)!!.activeNotifications.isEmpty())
            enterDemo()
            compose.onNodeWithTag("nav_home").assertIsSelected()
            for (tab in listOf("diary", "subjects")) {
                compose.onNodeWithTag("nav_$tab").performClick()
                waitForTag("${tab}_quarter_$current")
                compose.onNodeWithTag("${tab}_quarter_$current").assertIsSelected()
            }
        }
    }

    @Test
    @Config(qualifiers = "be-w800dp-h600dp-land-night")
    fun `demo opens each tablet destination and restores selection after recreation`() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            compose.onNodeWithTag("login_lang_be").assertIsSelected()
            enterDemo()
            for (tab in NavigationTab.entries) {
                compose.onNodeWithTag(tab.testTag).assertIsDisplayed().performTouchInput { click() }
                compose.onNodeWithTag(tab.testTag).assertIsSelected()
                if (tab == NavigationTab.SUBJECTS) exerciseForecast(scenario)
            }
            scenario.recreate()
            compose.onNodeWithTag("nav_profile").assertIsSelected()
            scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
            compose.onNodeWithTag("nav_home").assertIsSelected()
        }
    }

    @Test
    @Config(qualifiers = "be-w600dp-h280dp-land-mdpi")
    fun `short landscape keeps all five tabs fully hittable`() {
        ActivityScenario.launch(MainActivity::class.java).use {
            enterDemo()
            for (tab in NavigationTab.entries) {
                val target = compose.onNodeWithTag(tab.testTag)
                val bounds = target.fetchSemanticsNode().touchBoundsInRoot
                assertTrue("$tab $bounds", bounds.width >= 48 && bounds.height >= 48 && bounds.bottom <= 280)
                target.performTouchInput { click() }.assertIsSelected()
            }
        }
    }

    @Test
    @Config(qualifiers = "ru-w320dp-h568dp-port-mdpi", fontScale = 2f)
    fun `large text date jumps to current rather than advancing a single week`() {
        val quarters = DemoSchoolData.quarters()
        val current = quarters.single { it.isCurrent }.id
        val start = quarters.sortedByDescending { it.isCurrent }
            .firstOrNull { DemoSchoolData.getWeeksForQuarter(it.id).size >= 3 }?.id
            ?: quarters.first { !it.isCurrent }.id
        fun await(matcher: SemanticsMatcher) {
            compose.waitUntil(timeoutMillis = 15000) {
                shadowOf(Looper.getMainLooper()).idle()
                compose.onAllNodes(matcher).fetchSemanticsNodes().size == 1
            }
        }
        ActivityScenario.launch(MainActivity::class.java).use {
            enterDemo()
            compose.onNodeWithTag("nav_diary").performTouchInput { click() }
            waitForTag("diary_quarter_$current")
            if (start != current) compose.onNodeWithTag("diary_quarter_$start").performTouchInput { click() }
            val date = hasTestTag("diary_current_week_button")
            val prev = hasTestTag("diary_prev_week_button") and isEnabled()
            val weeks = DemoSchoolData.getWeeksForQuarter(start)
            repeat(minOf(2, weeks.lastIndex)) { i ->
                await(prev)
                compose.onNode(prev).performScrollTo().performTouchInput { click() }
                val day = weeks[i + 1].days.first().dateIso!!
                val expected = day.takeLast(2) + "." + day.substring(5, 7)
                await(date and hasText(expected, substring = true) and isEnabled())
            }
            val back = date and hasClickAction() and isEnabled()
            await(back)
            val target = compose.onNode(back).performScrollTo()
            val bounds = target.fetchSemanticsNode().boundsInRoot
            assertTrue("$bounds", bounds.width >= 48 && bounds.height >= 48)
            target.performTouchInput { click() }
            await(date and !hasClickAction())
            compose.onNodeWithTag("diary_quarter_$current").assertIsSelected()
        }
    }

    @Test
    @Config(qualifiers = "en-w360dp-h740dp-port")
    fun `narrow navigation keeps every destination within the screen`() {
        ActivityScenario.launch(MainActivity::class.java).use {
            enterDemo()
            for (tab in NavigationTab.entries) {
                compose.onNodeWithTag(tab.testTag).assertExists().assertIsDisplayed().performTouchInput { click() }
                compose.onNodeWithTag(tab.testTag).assertIsSelected()
            }
        }
    }

    private fun exerciseForecast(scenario: ActivityScenario<MainActivity>) {
        // The first listed subject depends on which week of the school year is being shown.
        val simulate = SemanticsMatcher("forecast button") {
            it.config.getOrElse(SemanticsProperties.TestTag) { "" }.startsWith("simulate_button_")
        }
        compose.onNodeWithTag("subjects_list").performScrollToNode(simulate)
        compose.onAllNodes(simulate)[0].performClick()
        compose.onNodeWithTag("sim_add_10").performScrollTo().assertIsDisplayed().performClick()
        compose.onNodeWithTag("sim_added_mark_0").performScrollTo().assertIsDisplayed()
        scenario.recreate()
        compose.onNodeWithTag("sim_added_mark_0").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("sim_reset_button").performScrollTo().performClick()
        compose.onNodeWithTag("sim_added_mark_0").assertDoesNotExist()
        compose.onNodeWithTag("sim_done_button").performScrollTo().performClick()
        compose.onNodeWithTag("sim_add_10").assertDoesNotExist()
    }
}
