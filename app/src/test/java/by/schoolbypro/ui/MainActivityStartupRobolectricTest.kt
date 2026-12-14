package by.schoolbypro.ui

import android.content.Context
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.test.swipeUp
import androidx.test.core.app.ApplicationProvider
import by.schoolbypro.SchoolByApplication
import by.schoolbypro.ui.components.appleBackdropBlur
import dev.chrisbanes.haze.HazeChildScope
import dev.chrisbanes.haze.HazeState
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MainActivityStartupRobolectricTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun coldLaunch_rendersLoginScreen_and_entersDemoMode_and_switchesAllTabs() {
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("login_theme_toggle").assertIsDisplayed()

        // Toggle theme & language on login screen
        composeRule.onNodeWithTag("login_theme_toggle").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("login_lang_be").performClick()
        composeRule.waitForIdle()

        // Scroll to login & demo buttons and enter demo mode
        composeRule.onNodeWithTag("login_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("demo_login_button").performScrollTo().assertIsDisplayed().performClick()
        composeRule.waitForIdle()

        // Wait for demo mode coroutine to switch to MainAppContent
        composeRule.waitUntil(timeoutMillis = 10_000L) {
            runCatching {
                composeRule.onNodeWithTag("nav_diary").assertIsDisplayed()
                true
            }.getOrDefault(false)
        }

        // Scroll Home screen to trigger floating LiquidGlassFloatingTopBar leading pill + Haze blur
        composeRule.onNodeWithTag("home_news_button").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_home").performClick()
        composeRule.waitForIdle()

        // Drag finger horizontally across the LiquidGlassBottomBar droplet lens to switch tabs smoothly
        composeRule.onNodeWithTag("liquid_glass_bottom_bar").performTouchInput {
            swipeRight(
                startX = left + width * 0.12f,
                endX = left + width * 0.50f,
                durationMillis = 250
            )
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("report_refresh_button").assertIsDisplayed()

        // Switch through every tab to verify Haze + LiquidGlass composables don't crash
        composeRule.onNodeWithTag("nav_diary").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("nav_report").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("nav_subjects").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("nav_profile").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("nav_home").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("home_news_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("news_back_button").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [26])
class MainActivityApi26StartupRobolectricTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun coldLaunch_api26_entersDemoMode_withoutCrash() {
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("demo_login_button").performScrollTo().assertIsDisplayed().performClick()
        composeRule.waitUntil(timeoutMillis = 10_000L) {
            runCatching {
                composeRule.onNodeWithTag("nav_diary").assertIsDisplayed()
                true
            }.getOrDefault(false)
        }
        composeRule.onNodeWithTag("nav_diary").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("nav_profile").performClick()
        composeRule.waitForIdle()
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PersistedSessionColdLaunchRobolectricTest {

    @Test
    fun appleBackdropBlur_alwaysProvidesSpecifiedBackgroundColor_andNoProgressiveMask() {
        val hazeState = HazeState()
        val modifier = Modifier.appleBackdropBlur(
            hazeState = hazeState,
            backgroundColor = Color.Unspecified,
            tintColor = Color.White.copy(alpha = 0.4f),
            fallbackTintColor = Color.White.copy(alpha = 0.9f),
            blurRadius = androidx.compose.ui.unit.Dp(22f)
        )
        // Inspect HazeChildModifierElement via reflection-safe toString / field check
        var hasChildElement = false
        var hasSpecifiedBg = false
        modifier.foldIn(Unit) { _, element ->
            if (element.javaClass.name.contains("HazeChild")) {
                hasChildElement = true
                val blockField = element.javaClass.declaredFields.firstOrNull {
                    it.name == "block" || it.type.name.contains("Function1")
                }
                if (blockField != null) {
                    blockField.isAccessible = true
                    @Suppress("UNCHECKED_CAST")
                    val block = blockField.get(element) as? (HazeChildScope.() -> Unit)
                    if (block != null) {
                        var capturedBg = Color.Unspecified
                        var capturedProgressive: Any? = null
                        val proxy = java.lang.reflect.Proxy.newProxyInstance(
                            HazeChildScope::class.java.classLoader,
                            arrayOf(HazeChildScope::class.java)
                        ) { _, method, args ->
                            when (method.name) {
                                "setBackgroundColor-8_81llA" -> {
                                    val packed = (args?.getOrNull(0) as? ULong) ?: (args?.getOrNull(0) as? Long)?.toULong()
                                    if (packed != null) capturedBg = Color(packed)
                                }
                                "getBackgroundColor-0d7_KjU" -> return@newProxyInstance capturedBg.value.toLong()
                                "setProgressive" -> capturedProgressive = args?.getOrNull(0)
                                "getBlurEnabled" -> return@newProxyInstance true
                                "getBlurRadius-D9Ej5fM" -> return@newProxyInstance 22f
                                "getNoiseFactor" -> return@newProxyInstance 0.045f
                                "getAlpha" -> return@newProxyInstance 1f
                            }
                            null
                        } as HazeChildScope
                        runCatching { block(proxy) }
                        hasSpecifiedBg = capturedBg.isSpecified
                        assertFalse("progressive mask shader should stay null", capturedProgressive != null)
                    }
                }
            }
        }
        assertTrue("Expected HazeChild modifier element to be attached", hasChildElement)
        assertTrue("Expected appleBackdropBlur to guarantee specified backgroundColor", hasSpecifiedBg)
    }

    @Test
    fun persistedDemoSession_coldLaunchIntoMainApp_worksCleanly() {
        val context: Context = ApplicationProvider.getApplicationContext()
        val app = context as SchoolByApplication
        app.sessionStorage.setDemoMode(true)
        app.sessionStorage.saveSession(
            subdomain = "demo",
            pupilId = "demo_pupil",
            pupilName = "Демо Ученик",
            schoolName = "Гимназия №1",
            sessionCookie = null,
            csrfToken = null
        )

        val scenario = androidx.test.core.app.ActivityScenario.launch(MainActivity::class.java)
        scenario.use {
            it.onActivity { activity ->
                assertFalse(activity.isFinishing)
            }
        }
    }
}
