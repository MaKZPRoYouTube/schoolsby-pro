package by.schoolbypro.ui

import android.view.View
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.InputModeManager
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import by.schoolbypro.ui.components.*
import by.schoolbypro.ui.icons.AppIcons
import by.schoolbypro.ui.theme.SchoolByTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "en-w412dp-h915dp-port-mdpi")
class AdaptiveControlsTest {
    @get:Rule val compose = createComposeRule()

    @Test fun `top bar clearance includes the status bar when insets change`() {
        lateinit var view: View
        var clearance = 0.dp
        compose.setContent {
            view = LocalView.current
            SchoolByTheme(reduceMotion = true) {
                LiquidGlassTopBar(Modifier.testTag("bar"), onHeightMeasured = { clearance = it }) {
                    Spacer(Modifier.size(48.dp).testTag("actions"))
                }
            }
        }
        for (inset in listOf(44, 24, 0)) {
            compose.runOnIdle {
                val insets = WindowInsetsCompat.Builder()
                    .setInsets(WindowInsetsCompat.Type.statusBars(), Insets.of(0, inset, 0, 0))
                    .build()
                ViewCompat.dispatchApplyWindowInsets(view, insets)
            }
            val actions = compose.onNodeWithTag("actions").getUnclippedBoundsInRoot()
            assertEquals(inset.dp, actions.top)
            assertEquals(compose.onNodeWithTag("bar").getUnclippedBoundsInRoot().bottom, clearance)
            assertTrue("Clearance $clearance must cover $actions", clearance >= actions.bottom)
        }
    }

    @Test @Config(qualifiers = "ru-w320dp-h568dp-port-mdpi", fontScale = 2f)
    fun `lesson number fits a full line at double font scale`() {
        compose.setContent {
            SchoolByTheme { Row { LessonNumber(1); LessonNumber(10); LessonNumber(null) } }
        }
        for (label in listOf("1", "10", "•")) {
            val results = mutableListOf<TextLayoutResult>()
            compose.onNodeWithText(label).assertIsDisplayed()
                .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(results) }
            val layout = results.single()
            assertEquals(1, layout.lineCount)
            assertTrue(layout.getLineBottom(0) <= layout.size.height)
        }
    }

    @Test fun `vertical swipe scrolls the page without adjusting glass clarity`() {
        lateinit var scroll: ScrollState
        val value = mutableFloatStateOf(.5f)
        compose.setContent {
            SchoolByTheme(reduceMotion = true) {
                scroll = rememberScrollState()
                Column(Modifier.verticalScroll(scroll)) {
                    Spacer(Modifier.height(300.dp))
                    AppleGlassSlider(value.floatValue, { value.floatValue = it }, modifier = Modifier.testTag("slider"))
                    Spacer(Modifier.height(1200.dp))
                }
            }
        }
        val slider = compose.onNodeWithTag("slider")
        slider.performTouchInput { swipe(center, center + Offset(90f, -200f), 400) }
        compose.runOnIdle {
            assertEquals(.5f, value.floatValue, .001f)
            assertTrue(scroll.value > 0)
        }
        slider.performScrollTo().performTouchInput { swipe(center, center + Offset(100f, 2f), 400) }
        compose.runOnIdle { assertTrue(value.floatValue > .7f) }
    }

    @Test fun `tabs retain a single accessible name when scrolling hides their labels`() {
        val state = TabBarMinimizeState()
        val tabs = listOf("Home", "Diary", "Report Card", "Subjects", "Profile").map {
            LiquidNavItem(it, AppIcons.Home, AppIcons.Home, it)
        }
        compose.setContent {
            SchoolByTheme(reduceTransparency = true, reduceMotion = false) {
                CompositionLocalProvider(LocalTabBarMinimizeState provides state) {
                    LiquidGlassBottomBar(tabs, 4, {})
                }
            }
        }
        val first = compose.onNodeWithTag(tabs.first().testTag)
        fun tabHeight() = first.getUnclippedBoundsInRoot().let { it.bottom - it.top }
        val expanded = tabHeight()
        for (dy in listOf(-240f, 240f)) {
            compose.runOnIdle {
                state.connection.onPostScroll(Offset(0f, dy), Offset.Zero, NestedScrollSource.UserInput)
            }
            val height = tabHeight()
            if (dy < 0) assertTrue(height < expanded) else assertEquals(expanded, height)
            for (tab in tabs) {
                compose.onNodeWithContentDescription(tab.label).assertIsDisplayed()
                    .assert(hasTestTag(tab.testTag)).assertHasClickAction()
                compose.onAllNodesWithText(tab.label).assertCountEquals(0)
            }
            compose.onNodeWithTag("Profile").assertIsSelected()
        }
    }

    @Test fun `keyboard operates segments slider tabs and rail in sequence`() {
        lateinit var mode: InputModeManager
        val options = listOf("One", "Two")
        val tabs = options.map { LiquidNavItem(it, AppIcons.Home, AppIcons.Home, it) }
        val value = mutableFloatStateOf(.5f)
        val selected = mutableListOf<String>()
        compose.setContent {
            mode = LocalInputModeManager.current
            SchoolByTheme(reduceMotion = true) {
                Column {
                    AppleSegmentedControl(options, options.first(), { selected.add(it) }, { it }, optionTagProvider = { "s-$it" })
                    AppleGlassSlider(value.floatValue, { value.floatValue = it }, modifier = Modifier.testTag("slider"))
                    LiquidGlassBottomBar(tabs, 0, { selected.add("tab$it") })
                    LiquidGlassNavigationRail(tabs.map { it.copy(testTag = "rail-${it.label}") }, 0, { selected.add("rail$it") })
                }
            }
        }
        compose.runOnIdle { mode.requestInputMode(InputMode.Keyboard) }
        val first = compose.onNodeWithTag("s-One")
        first.performSemanticsAction(SemanticsActions.RequestFocus)
        for (tag in listOf("s-Two", "slider", "One", "Two", "rail-One", "rail-Two")) {
            first.performKeyInput { pressKey(Key.Tab) }
            val node = compose.onNodeWithTag(tag).assertIsFocused()
            if (tag.endsWith("Two")) node.performKeyInput { pressKey(Key.Enter) }
            if (tag == "slider") node.performKeyInput { pressKey(Key.DirectionRight) }
        }
        compose.runOnIdle {
            assertEquals(listOf("Two", "tab1", "rail1"), selected)
            assertEquals(.55f, value.floatValue, .001f)
        }
    }
}
