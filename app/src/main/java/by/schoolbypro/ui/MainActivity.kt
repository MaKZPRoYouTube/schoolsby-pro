package by.schoolbypro.ui

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.sp
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.res.AssetManager
import android.content.res.Configuration
import android.content.res.Resources
import android.graphics.Color as AndroidColor
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.rememberViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import by.schoolbypro.R
import by.schoolbypro.SchoolByApplication
import by.schoolbypro.data.repository.SchoolsByRepository
import by.schoolbypro.data.security.SessionStorage
import by.schoolbypro.scholarLocale
import by.schoolbypro.ui.components.AmbientBackdrop
import by.schoolbypro.ui.components.liquidGlassRim
import by.schoolbypro.ui.components.LiquidGlassBottomBar
import by.schoolbypro.ui.components.LiquidGlassNavigationRail
import by.schoolbypro.ui.components.LiquidNavItem
import by.schoolbypro.ui.components.LocalGlassChromeHaze
import by.schoolbypro.ui.components.LocalTabBarMinimizeState
import by.schoolbypro.ui.components.TabBarMinimizeState
import by.schoolbypro.ui.components.LocalUseNavigationRail
import by.schoolbypro.ui.components.rememberCombinedScreenBackdrop
import by.schoolbypro.ui.screens.DiaryScreen
import by.schoolbypro.ui.screens.HomeScreen
import by.schoolbypro.ui.screens.LoginScreen
import by.schoolbypro.ui.screens.NewsScreen
import by.schoolbypro.ui.screens.ProfileSettingsScreen
import by.schoolbypro.ui.screens.ReportCardScreen
import by.schoolbypro.ui.screens.SubjectsForecastScreen
import by.schoolbypro.ui.theme.LocalAppearance
import by.schoolbypro.ui.theme.LocalUiDensity
import by.schoolbypro.ui.theme.SchoolByTheme
import by.schoolbypro.ui.theme.UiDensity
import by.schoolbypro.ui.viewmodel.AnalyticsViewModel
import by.schoolbypro.ui.viewmodel.AuthViewModel
import by.schoolbypro.ui.viewmodel.DiaryViewModel
import by.schoolbypro.ui.viewmodel.HomeViewModel
import by.schoolbypro.ui.viewmodel.NewsViewModel
import by.schoolbypro.ui.viewmodel.SettingsViewModel
import by.schoolbypro.worker.DiarySyncWorker
import by.schoolbypro.worker.NotificationHelper
import dev.chrisbanes.haze.HazeState
import androidx.compose.material3.MaterialTheme
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import by.schoolbypro.ui.icons.AppIcons

private const val STATE_PENDING_TAB = "pending_tab"

/**
 * Persisted form of the pending-update dialog state: [UpdateInfo][by.schoolbypro.data.update.UpdateChecker.UpdateInfo]
 * is not Parcelable, so it is saved as a plain string list (version, url).
 */
private val updateInfoSaver: Saver<by.schoolbypro.data.update.UpdateChecker.UpdateInfo?, Any> =
    Saver(
        save = { info -> info?.let { listOf(it.versionName, it.releaseUrl) } },
        restore = { saved ->
            @Suppress("UNCHECKED_CAST")
            (saved as? List<String>)?.takeIf { it.size == 2 }?.let {
                by.schoolbypro.data.update.UpdateChecker.UpdateInfo(versionName = it[0], releaseUrl = it[1])
            }
        }
    )

enum class NavigationTab(
    @param:StringRes @get:StringRes val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
) {
    HOME(R.string.tab_home, AppIcons.Home, AppIcons.Home, "nav_home"),
    DIARY(R.string.tab_diary, AppIcons.CalendarMonth, AppIcons.CalendarMonth, "nav_diary"),
    REPORT(R.string.tab_report, AppIcons.TableChart, AppIcons.TableChart, "nav_report"),
    SUBJECTS(R.string.tab_subjects, AppIcons.Assessment, AppIcons.Assessment, "nav_subjects"),
    PROFILE(R.string.tab_profile, AppIcons.Person, AppIcons.Person, "nav_profile")
}

internal data class PendingTabRequest(
    val tab: NavigationTab,
    val requestId: Int
)

internal fun resolveNavigationTabForAction(action: String?, targetTabExtra: String?): NavigationTab? {
    return if (
        action == NotificationHelper.ACTION_OPEN_DIARY ||
        targetTabExtra == NotificationHelper.TARGET_TAB_DIARY
    ) {
        NavigationTab.DIARY
    } else {
        null
    }
}

private class LocalizedActivityContextWrapper(
    base: Context,
    private val localizedResources: Resources
) : ContextWrapper(base) {
    override fun getResources(): Resources = localizedResources
    override fun getAssets(): AssetManager = localizedResources.assets
}

class MainActivity : ComponentActivity() {

    private var nextTabRequestId = 1
    private var pendingTabRequest by mutableStateOf<PendingTabRequest?>(null)

    private fun resolveTargetTabFromIntent(intent: Intent?): NavigationTab? {
        if (intent == null) return null
        return resolveNavigationTabForAction(
            action = intent.action,
            targetTabExtra = intent.getStringExtra(NotificationHelper.EXTRA_TARGET_TAB)
        )
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        // A notification is a one-shot command. Keep the original launch intent intact.
        resolveTargetTabFromIntent(intent)?.let { tab ->
            pendingTabRequest = PendingTabRequest(tab, nextTabRequestId++)
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        // Sign-in may still be on screen. Only restore requests the UI has not consumed yet.
        pendingTabRequest?.let { outState.putString(STATE_PENDING_TAB, it.tab.name) }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val target = if (savedInstanceState == null) {
            resolveTargetTabFromIntent(intent)
        } else {
            val savedTab = savedInstanceState.getString(STATE_PENDING_TAB)
            NavigationTab.entries.firstOrNull { it.name == savedTab }
        }
        target?.let { tab ->
            pendingTabRequest = PendingTabRequest(tab, nextTabRequestId++)
        }
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.auto(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
        )
        if (android.os.Build.VERSION.SDK_INT >= 29) {
            window.isNavigationBarContrastEnforced = false
        }

        val app = application as SchoolByApplication
        val repository = app.repository
        val sessionStorage = app.sessionStorage
        val syncWebCookies: (String) -> Unit = { verifiedUrl ->
            app.cookieJar.updateCookiesFromWeb(verifiedUrl)
        }

        setContent {
            val settingsViewModel: SettingsViewModel = viewModel {
                SettingsViewModel(sessionStorage, repository)
            }
            val settingsState by settingsViewModel.uiState.collectAsStateWithLifecycle()

            val baseConfig = LocalConfiguration.current
            val localizedConfig = remember(settingsState.languageCode, baseConfig) {
                Configuration(baseConfig).apply {
                    setLocale(baseConfig.scholarLocale(settingsState.languageCode))
                }
            }
            val localizedContext = remember(localizedConfig) {
                val resContext = this@MainActivity.createConfigurationContext(localizedConfig)
                LocalizedActivityContextWrapper(this@MainActivity, resContext.resources)
            }
            LaunchedEffect(localizedConfig.locales) {
                withContext(Dispatchers.IO) {
                    NotificationHelper.createNotificationChannel(app)
                }
            }

            // Respect the system "Remove animations" accessibility setting, live: toggling
            // it in Settings applies without restarting the app.
            val durationKey = android.provider.Settings.Global.ANIMATOR_DURATION_SCALE
            fun animationsDisabled() = android.provider.Settings.Global.getFloat(
                contentResolver, durationKey, 1f
            ) == 0f
            var systemReduceMotion by remember { mutableStateOf(animationsDisabled()) }
            DisposableEffect(contentResolver) {
                val observer = object : android.database.ContentObserver(
                    android.os.Handler(android.os.Looper.getMainLooper())
                ) {
                    override fun onChange(selfChange: Boolean) {
                        systemReduceMotion = animationsDisabled()
                    }
                }
                contentResolver.registerContentObserver(
                    android.provider.Settings.Global.getUriFor(durationKey), false, observer
                )
                systemReduceMotion = animationsDisabled()
                onDispose { contentResolver.unregisterContentObserver(observer) }
            }

            CompositionLocalProvider(
                LocalContext provides localizedContext,
                LocalConfiguration provides localizedConfig,
                LocalActivityResultRegistryOwner provides this@MainActivity,
                LocalOnBackPressedDispatcherOwner provides this@MainActivity
            ) {
                SchoolByTheme(
                    themeMode = settingsState.themeMode,
                    accentPalette = settingsState.accentPalette,
                    markStyle = settingsState.markStyle,
                    powerSavingMode = settingsState.powerSavingMode,
                    reduceMotion = systemReduceMotion,
                    reduceTransparency = settingsState.reduceTransparency,
                    increaseContrast = settingsState.increaseContrast,
                    glassClarity = settingsState.glassClarity,
                    languageCode = settingsState.languageCode
                ) {
                    val appearance = LocalAppearance.current
                    LaunchedEffect(appearance.isDark) {
                        val barStyle = if (appearance.isDark) {
                            SystemBarStyle.dark(AndroidColor.TRANSPARENT)
                        } else {
                            SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
                        }
                        this@MainActivity.enableEdgeToEdge(
                            statusBarStyle = barStyle,
                            navigationBarStyle = barStyle
                        )
                        if (android.os.Build.VERSION.SDK_INT >= 29) {
                            this@MainActivity.window.isNavigationBarContrastEnforced = false
                        }
                    }

                    val authViewModel: AuthViewModel = viewModel {
                        AuthViewModel(repository, app) {
                            if (sessionStorage.isAutoSyncEnabled()) {
                                DiarySyncWorker.schedulePeriodicSync(
                                    app,
                                    sessionStorage.getSyncIntervalMinutes().toLong()
                                )
                            }
                        }
                    }
                    val authState by authViewModel.uiState.collectAsStateWithLifecycle()

                    LaunchedEffect(authState.isLoggedIn) {
                        settingsViewModel.reloadProfile()
                    }

                    // Once-a-day anonymous check for a newer GitHub release.
                    // Saveable: the release dialog must not vanish on rotation.
                    var pendingUpdate by rememberSaveable(
                        saver = Saver<MutableState<by.schoolbypro.data.update.UpdateChecker.UpdateInfo?>, Any>(
                            save = { state -> with(updateInfoSaver) { save(state.value) } },
                            restore = { saved -> mutableStateOf(updateInfoSaver.restore(saved)) }
                        )
                    ) {
                        mutableStateOf<by.schoolbypro.data.update.UpdateChecker.UpdateInfo?>(null)
                    }
                    LaunchedEffect(Unit) {
                        // The daily check is throttled: after rotation it returns null, which
                        // must not clear the restored dialog state.
                        by.schoolbypro.data.update.UpdateChecker.check(this@MainActivity)?.let { pendingUpdate = it }
                    }
                    pendingUpdate?.let { update ->
                        val updateContext = this@MainActivity
                        val dialogShape = androidx.compose.foundation.shape.RoundedCornerShape(26.dp)
                        val rimIntensity = by.schoolbypro.ui.components.resolveRimIntensity(
                            increaseContrast = appearance.increaseContrast,
                            reduceMotion = appearance.reduceMotion
                        )
                        androidx.compose.material3.AlertDialog(
                            onDismissRequest = {
                                pendingUpdate = null
                            },
                            modifier = Modifier.liquidGlassRim(
                                dialogShape,
                                appearance.isDark,
                                intensity = rimIntensity * 0.7f
                            ),
                            containerColor = MaterialTheme.colorScheme.surface.copy(
                                alpha = by.schoolbypro.ui.components.resolveDialogSurfaceAlpha(
                                    isDark = appearance.isDark,
                                    reduceTransparency = appearance.reduceTransparency,
                                    increaseContrast = appearance.increaseContrast
                                )
                            ),
                            tonalElevation = 0.dp,
                            shape = dialogShape,
                            title = {
                                androidx.compose.material3.Text(
                                    text = stringResource(R.string.update_available_title),
                                    fontWeight = androidx.compose.ui.text.font.FontWeight.Bold
                                )
                            },
                            text = {
                                androidx.compose.material3.Text(
                                    text = stringResource(R.string.update_available_body, update.versionName)
                                )
                            },
                            confirmButton = {
                                by.schoolbypro.ui.components.ApplePrimaryCapsuleButton(
                                    text = stringResource(R.string.update_open),
                                    onClick = {
                                        pendingUpdate = null
                                        by.schoolbypro.ui.components.openExternalUrl(updateContext, update.releaseUrl)
                                    }
                                )
                            },
                            dismissButton = {
                                by.schoolbypro.ui.components.AppleTintedCapsuleButton(
                                    text = stringResource(R.string.update_later),
                                    onClick = {
                                        by.schoolbypro.data.update.UpdateChecker.dismiss(updateContext, update.versionName)
                                        pendingUpdate = null
                                    }
                                )
                            }
                        )
                    }

                    BoxWithConstraints(modifier = Modifier.fillMaxSize()
                        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))) {
                        val uiDensity = remember(maxWidth) { UiDensity.forWidth(maxWidth) }
                        val insets = WindowInsets.safeDrawing.asPaddingValues()
                        val usableHeight = maxHeight - insets.calculateTopPadding() - insets.calculateBottomPadding()
                        val railSlot = with(LocalDensity.current) { (40.dp + 14.sp.toDp()).coerceAtLeast(56.dp) }
                        val useNavigationRail = maxWidth >= 600.dp && usableHeight >= railSlot * 5 + 68.dp
                        CompositionLocalProvider(
                            LocalUiDensity provides uiDensity,
                            LocalUseNavigationRail provides useNavigationRail
                        ) {
                        Box(modifier = Modifier.fillMaxSize()) {
                            AnimatedContent(
                                targetState = authState.isLoggedIn,
                                transitionSpec = {
                                    if (appearance.reduceMotion) {
                                        ContentTransform(EnterTransition.None, ExitTransition.None)
                                    } else {
                                        fadeIn(tween(220)) togetherWith fadeOut(tween(160))
                                    }
                                },
                                label = "auth_root_transition"
                            ) { loggedIn ->
                                if (!loggedIn) {
                                    LoginScreen(
                                        viewModel = authViewModel,
                                        settingsViewModel = settingsViewModel,
                                        sessionStorage = sessionStorage,
                                        onSyncCookies = syncWebCookies,
                                        onLoginSuccess = { settingsViewModel.reloadProfile() }
                                    )
                                } else {
                                    MainAppContent(
                                        repository = repository,
                                        sessionStorage = sessionStorage,
                                        onSyncCookies = syncWebCookies,
                                        useNavigationRail = useNavigationRail,
                                        authViewModel = authViewModel,
                                        settingsViewModel = settingsViewModel,
                                        pendingTabRequest = pendingTabRequest,
                                        onConsumeTabRequest = { pendingTabRequest = null },
                                        onLoggedOut = { settingsViewModel.reloadProfile() }
                                    )
                                }
                            }
                            // Soft theme veil: switching light/dark used to cut
                            // abruptly. A brief wash of the new background color
                            // (inset over the whole app, below true dialogs which
                            // live in their own window) reads as a gentle dissolve.
                            // Skipped entirely for reduced-motion users.
                            val themeVeil = remember { Animatable(0f) }
                            var seenTheme by remember { mutableStateOf(appearance.isDark) }
                        LaunchedEffect(appearance.isDark, appearance.reduceMotion) {
                            if (appearance.reduceMotion) themeVeil.snapTo(0f)
                                if (seenTheme != appearance.isDark) {
                                    seenTheme = appearance.isDark
                                    if (!appearance.reduceMotion) {
                                        themeVeil.snapTo(1f)
                                        themeVeil.animateTo(0f, tween(280))
                                    }
                                }
                            }
                            if (themeVeil.value > 0.001f) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .zIndex(10f)
                                        .background(
                                            MaterialTheme.colorScheme.background.copy(
                                                alpha = 0.55f * themeVeil.value
                                            )
                                        )
                                )
                            }
                        }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun MainAppContent(
    repository: SchoolsByRepository,
    sessionStorage: SessionStorage,
    onSyncCookies: (String) -> Unit,
    useNavigationRail: Boolean,
    authViewModel: AuthViewModel,
    settingsViewModel: SettingsViewModel,
    pendingTabRequest: PendingTabRequest?,
    onConsumeTabRequest: () -> Unit,
    onLoggedOut: () -> Unit
) {
    val context = LocalContext.current
    val appearance = LocalAppearance.current
    var currentTab by rememberSaveable { mutableStateOf(NavigationTab.HOME) }
    var showNewsOverlay by rememberSaveable { mutableStateOf(false) }

    val visitedTabs = remember { mutableStateListOf(NavigationTab.HOME) }
    LaunchedEffect(currentTab) {
        if (!visitedTabs.contains(currentTab)) {
            visitedTabs.add(currentTab)
        }
    }

    // Keep the selected weeks, quarters and running forecast through rotation.
    // Leaving the signed-in content on logout releases this child store.
    val mainStoreOwner = rememberViewModelStoreOwner()

    val homeViewModel: HomeViewModel = viewModel(viewModelStoreOwner = mainStoreOwner) { HomeViewModel(repository) }
    val diaryViewModel: DiaryViewModel = viewModel(viewModelStoreOwner = mainStoreOwner) { DiaryViewModel(repository) }
    val analyticsViewModel: AnalyticsViewModel = viewModel(viewModelStoreOwner = mainStoreOwner) { AnalyticsViewModel(repository) }
    val newsViewModel: NewsViewModel = viewModel(viewModelStoreOwner = mainStoreOwner) { NewsViewModel(repository) }

    val homeState by homeViewModel.uiState.collectAsStateWithLifecycle()
    val diaryState by diaryViewModel.uiState.collectAsStateWithLifecycle()
    val analyticsState by analyticsViewModel.uiState.collectAsStateWithLifecycle()
    val newsState by newsViewModel.uiState.collectAsStateWithLifecycle()

    val sessionExpiredText = stringResource(R.string.session_expired_error)

    LaunchedEffect(
        homeState.sessionExpired,
        diaryState.sessionExpired,
        analyticsState.sessionExpired,
        newsState.sessionExpired
    ) {
        if (homeState.sessionExpired || diaryState.sessionExpired || analyticsState.sessionExpired || newsState.sessionExpired) {
            homeViewModel.acknowledgeSessionExpired()
            diaryViewModel.acknowledgeSessionExpired()
            analyticsViewModel.acknowledgeSessionExpired()
            newsViewModel.acknowledgeSessionExpired()
            Toast.makeText(
                context,
                sessionExpiredText,
                Toast.LENGTH_LONG
            ).show()
            authViewModel.expireSession()
            onLoggedOut()
        }
    }

    LaunchedEffect(pendingTabRequest) {
        val request = pendingTabRequest ?: return@LaunchedEffect
        showNewsOverlay = false
        currentTab = request.tab
        // Rotation rebuilds the tab list, but the diary may still be showing a
        // different week. A notification should always open the current one.
        if (request.tab == NavigationTab.DIARY &&
            (NavigationTab.DIARY in visitedTabs || !diaryState.isOnCurrentQuarterAndWeek)
        ) {
            diaryViewModel.loadCurrentWeek()
        }
        onConsumeTabRequest()
    }

    BackHandler(enabled = showNewsOverlay) { showNewsOverlay = false }
    BackHandler(enabled = !showNewsOverlay && currentTab != NavigationTab.HOME) {
        currentTab = NavigationTab.HOME
    }

    val navLabels = NavigationTab.entries.map { tab ->
        LiquidNavItem(
            label = stringResource(tab.labelRes),
            selectedIcon = tab.selectedIcon,
            unselectedIcon = tab.unselectedIcon,
            testTag = tab.testTag
        )
    }

    // Single backdrop layer for the floating tab capsule: the whole screen is the blur source,
    // the capsule samples it. Keeping one state avoids re-recording the screen per child.
    val chromeHaze = remember { HazeState() }

    // SPIKE (beta24): recorded layer sampled by the tab capsule for true lensing.
    // Background colour is drawn into the layer first: the mesh orbs live outside
    // the recorded subtree, so without this the sampled pixels would be transparent.
    val tabBarMinimizeState = remember { TabBarMinimizeState() }
    LaunchedEffect(currentTab) { tabBarMinimizeState.reset() }

    CompositionLocalProvider(
        LocalGlassChromeHaze provides chromeHaze,
        LocalTabBarMinimizeState provides tabBarMinimizeState
    ) {
        AmbientBackdrop(modifier = Modifier.fillMaxSize()) {
            val contentLayerBackdrop = rememberLayerBackdrop()
            val chromeBackdrop = rememberCombinedScreenBackdrop(contentLayerBackdrop)
            Box(modifier = Modifier.fillMaxSize()) {
                by.schoolbypro.ui.components.SeasonalSnowOverlay(
                    modifier = Modifier.zIndex(0.5f)
                )
                val contentArea: @Composable (Modifier) -> Unit = { areaModifier ->
                    Box(modifier = areaModifier.layerBackdrop(contentLayerBackdrop)) {
                        visitedTabs.forEach { tab ->
                            val isSelected = tab == currentTab
                            // Start newly visited tabs at 0f so the very first visit smoothly
                            // fades + micro-scales in instead of snapping at 1f.
                            val enterAnim = remember(tab) {
                                androidx.compose.animation.core.Animatable(
                                    if (tab == NavigationTab.HOME && isSelected) 1f else 0f
                                )
                            }
                            LaunchedEffect(isSelected, appearance.reduceMotion) {
                                if (appearance.reduceMotion) {
                                    enterAnim.snapTo(if (isSelected) 1f else 0f)
                                } else if (isSelected) {
                                    enterAnim.animateTo(
                                        targetValue = 1f,
                                        animationSpec = by.schoolbypro.ui.components.AppleSprings.Transition
                                    )
                                } else {
                                    // Crossfade out instead of snapping to 0: with an
                                    // instant snap the outgoing tab vanished a frame
                                    // before the incoming one became visible, leaving
                                    // a blank frame between tabs.
                                    enterAnim.animateTo(
                                        targetValue = 0f,
                                        animationSpec = androidx.compose.animation.core.tween(120)
                                    )
                                }
                            }
                            val enterProgress = enterAnim.value
                            val laidOut = isSelected || enterProgress > 0.01f

                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .zIndex(if (isSelected) 1f else 0f)
                                    .layout { measurable, constraints ->
                                        if (!laidOut) {
                                            layout(0, 0) {}
                                        } else {
                                            val placeable = measurable.measure(constraints)
                                            layout(placeable.width, placeable.height) {
                                                placeable.placeRelative(0, 0)
                                            }
                                        }
                                    }
                                    .graphicsLayer {
                                        if (appearance.reduceMotion) {
                                            alpha = if (isSelected) 1f else 0f
                                            scaleX = 1f
                                            scaleY = 1f
                                        } else {
                                            alpha = enterProgress.coerceIn(0f, 1f)
                                            val scale = 0.988f + (0.012f * enterProgress)
                                            scaleX = scale
                                            scaleY = scale
                                        }
                                    }
                            ) {
                                when (tab) {
                                    NavigationTab.HOME -> HomeScreen(
                                        viewModel = homeViewModel,
                                        sessionStorage = sessionStorage,
                                        onSyncCookies = onSyncCookies,
                                        onOpenNews = { showNewsOverlay = true },
                                        onOpenDiary = { currentTab = NavigationTab.DIARY },
                                        onOpenSubjects = { currentTab = NavigationTab.SUBJECTS }
                                    )
                                    NavigationTab.DIARY -> DiaryScreen(
                                        viewModel = diaryViewModel,
                                        sessionStorage = sessionStorage,
                                        onSyncCookies = onSyncCookies
                                    )
                                    NavigationTab.REPORT -> ReportCardScreen(
                                        viewModel = analyticsViewModel,
                                        sessionStorage = sessionStorage,
                                        onSyncCookies = onSyncCookies
                                    )
                                    NavigationTab.SUBJECTS -> SubjectsForecastScreen(
                                        viewModel = analyticsViewModel,
                                        sessionStorage = sessionStorage,
                                        onSyncCookies = onSyncCookies
                                    )
                                    NavigationTab.PROFILE -> ProfileSettingsScreen(
                                        authViewModel = authViewModel,
                                        settingsViewModel = settingsViewModel,
                                        onOpenNews = { showNewsOverlay = true },
                                        onLoggedOut = onLoggedOut
                                    )
                                }
                            }
                        }
                    }
                }

                if (useNavigationRail) {
                    Row(modifier = Modifier.fillMaxSize()) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .statusBarsPadding()
                                .navigationBarsPadding()
                                .padding(start = 12.dp, top = 12.dp, bottom = 12.dp, end = 4.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            LiquidGlassNavigationRail(
                                items = navLabels,
                                selectedIndex = currentTab.ordinal,
                                onSelect = { index ->
                                    currentTab = NavigationTab.entries[index]
                                },
                                hazeState = chromeHaze,
                                backdrop = chromeBackdrop
                            )
                        }
                        contentArea(
                            Modifier
                                .weight(1f)
                                .fillMaxHeight()
                        )
                    }
                } else {
                    Box(modifier = Modifier.fillMaxSize()) {
                        contentArea(Modifier.fillMaxSize())

                        // Keeps scrolling text from showing through the system navigation buttons.
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .windowInsetsBottomHeight(
                                    androidx.compose.foundation.layout.WindowInsets.navigationBars
                                )
                                .background(MaterialTheme.colorScheme.background.copy(alpha = 0.92f))
                        )

                        LiquidGlassBottomBar(
                            items = navLabels,
                            selectedIndex = currentTab.ordinal,
                            onSelect = { index ->
                                currentTab = NavigationTab.entries[index]
                            },
                            hazeState = chromeHaze,
                            backdrop = chromeBackdrop,
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .zIndex(10f)
                        )
                    }
                }

                AnimatedVisibility(
                    visible = showNewsOverlay,
                    enter = if (appearance.reduceMotion) {
                        EnterTransition.None
                    } else {
                        fadeIn(tween(180)) + slideInVertically(
                            animationSpec = by.schoolbypro.ui.components.AppleSprings.OffsetTransition
                        ) { it / 12 }
                    },
                    exit = if (appearance.reduceMotion) {
                        ExitTransition.None
                    } else {
                        fadeOut(tween(150)) + slideOutVertically(tween(170)) { it / 12 }
                    },
                    modifier = Modifier
                        .fillMaxSize()
                        .zIndex(20f)
                ) {
                    NewsScreen(
                        viewModel = newsViewModel,
                        sessionStorage = sessionStorage,
                        onSyncCookies = onSyncCookies,
                        onBack = { showNewsOverlay = false }
                    )
                }
            }
        }
    }
}
