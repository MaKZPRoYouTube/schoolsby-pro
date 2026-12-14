package by.schoolbypro.ui

import android.Manifest
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.AssetManager
import android.content.res.Configuration
import android.content.res.Resources
import android.graphics.Color as AndroidColor
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.outlined.Assessment
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.TableChart
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import by.schoolbypro.R
import by.schoolbypro.SchoolByApplication
import by.schoolbypro.data.repository.SchoolsByRepository
import by.schoolbypro.data.security.SessionStorage
import by.schoolbypro.ui.components.AmbientBackdrop
import by.schoolbypro.ui.components.LiquidGlassBottomBar
import by.schoolbypro.ui.components.LiquidGlassNavigationRail
import by.schoolbypro.ui.components.LiquidNavItem
import by.schoolbypro.ui.components.LocalRootHazeState
import by.schoolbypro.ui.components.LocalUseNavigationRail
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
import dev.chrisbanes.haze.haze
import java.util.Locale

enum class NavigationTab(
    @StringRes val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
) {
    HOME(R.string.tab_home, Icons.Filled.Home, Icons.Outlined.Home, "nav_home"),
    DIARY(R.string.tab_diary, Icons.Filled.CalendarMonth, Icons.Outlined.CalendarMonth, "nav_diary"),
    REPORT(R.string.tab_report, Icons.Filled.TableChart, Icons.Outlined.TableChart, "nav_report"),
    SUBJECTS(R.string.tab_subjects, Icons.Filled.Assessment, Icons.Outlined.Assessment, "nav_subjects"),
    PROFILE(R.string.tab_profile, Icons.Filled.Person, Icons.Outlined.Person, "nav_profile")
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
        setIntent(intent)
        resolveTargetTabFromIntent(intent)?.let { tab ->
            pendingTabRequest = PendingTabRequest(tab, nextTabRequestId++)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) {
            resolveTargetTabFromIntent(intent)?.let { tab ->
                pendingTabRequest = PendingTabRequest(tab, nextTabRequestId++)
            }
        }
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.auto(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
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

            LaunchedEffect(settingsState.languageCode) {
                Locale.setDefault(Locale(settingsState.languageCode))
            }

            val baseConfig = LocalConfiguration.current
            val localizedConfig = remember(settingsState.languageCode, baseConfig) {
                val locale = Locale(settingsState.languageCode)
                Configuration(baseConfig).apply {
                    setLocale(locale)
                }
            }
            val localizedContext = remember(settingsState.languageCode, localizedConfig) {
                val resContext = this@MainActivity.createConfigurationContext(localizedConfig)
                LocalizedActivityContextWrapper(this@MainActivity, resContext.resources)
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
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                            this@MainActivity.window.isNavigationBarContrastEnforced = false
                        }
                    }

                    val authViewModel: AuthViewModel = viewModel {
                        AuthViewModel(repository) {
                            if (sessionStorage.isAutoSyncEnabled()) {
                                DiarySyncWorker.schedulePeriodicSync(
                                    this@MainActivity.applicationContext,
                                    sessionStorage.getSyncIntervalMinutes().toLong()
                                )
                            }
                        }
                    }
                    val authState by authViewModel.uiState.collectAsStateWithLifecycle()

                    LaunchedEffect(authState.isLoggedIn) {
                        settingsViewModel.reloadProfile()
                    }

                    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                        val uiDensity = remember(maxWidth) { UiDensity.forWidth(maxWidth) }
                        val useNavigationRail = maxWidth >= 600.dp
                        CompositionLocalProvider(
                            LocalUiDensity provides uiDensity,
                            LocalUseNavigationRail provides useNavigationRail
                        ) {
                            AnimatedContent(
                                targetState = authState.isLoggedIn,
                                transitionSpec = {
                                    if (appearance.powerSavingMode) {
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

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            runCatching {
                if (ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.POST_NOTIFICATIONS
                    ) != PackageManager.PERMISSION_GRANTED
                ) {
                    permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            }
        }
    }

    val homeViewModel: HomeViewModel = viewModel { HomeViewModel(repository) }
    val diaryViewModel: DiaryViewModel = viewModel { DiaryViewModel(repository) }
    val analyticsViewModel: AnalyticsViewModel = viewModel { AnalyticsViewModel(repository) }
    val newsViewModel: NewsViewModel = viewModel { NewsViewModel(repository) }

    val homeState by homeViewModel.uiState.collectAsStateWithLifecycle()
    val diaryState by diaryViewModel.uiState.collectAsStateWithLifecycle()
    val analyticsState by analyticsViewModel.uiState.collectAsStateWithLifecycle()
    val newsState by newsViewModel.uiState.collectAsStateWithLifecycle()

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
                context.getString(R.string.session_expired_error),
                Toast.LENGTH_LONG
            ).show()
            authViewModel.logout()
            onLoggedOut()
        }
    }

    LaunchedEffect(pendingTabRequest) {
        val request = pendingTabRequest ?: return@LaunchedEffect
        showNewsOverlay = false
        val wasDiaryAlreadyVisited = visitedTabs.contains(NavigationTab.DIARY)
        currentTab = request.tab
        if (request.tab == NavigationTab.DIARY && wasDiaryAlreadyVisited) {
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

    val rootHazeState = remember { HazeState() }

    CompositionLocalProvider(LocalRootHazeState provides rootHazeState) {
        Box(modifier = Modifier.fillMaxSize()) {
            val contentArea: @Composable (Modifier) -> Unit = { areaModifier ->
                Box(modifier = areaModifier) {
                    visitedTabs.forEach { tab ->
                        val isSelected = tab == currentTab
                        val enterProgress by animateFloatAsState(
                            targetValue = if (isSelected) 1f else 0f,
                            animationSpec = if (!isSelected || appearance.powerSavingMode) {
                                tween(0)
                            } else {
                                by.schoolbypro.ui.components.AppleSprings.Transition
                            },
                            label = "tab_enter_${tab.name}"
                        )

                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .zIndex(if (isSelected) 1f else 0f)
                                .layout { measurable, constraints ->
                                    if (!isSelected) {
                                        layout(0, 0) {}
                                    } else {
                                        val placeable = measurable.measure(constraints)
                                        layout(placeable.width, placeable.height) {
                                            placeable.placeRelative(0, 0)
                                        }
                                    }
                                }
                                .graphicsLayer {
                                    if (isSelected && !appearance.powerSavingMode) {
                                        alpha = 0.60f + (0.40f * enterProgress)
                                        val scale = 0.988f + (0.012f * enterProgress)
                                        scaleX = scale
                                        scaleY = scale
                                    } else {
                                        alpha = if (isSelected) 1f else 0f
                                        scaleX = 1f
                                        scaleY = 1f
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
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .haze(state = rootHazeState)
                ) {
                    AmbientBackdrop()
                    Row(modifier = Modifier.fillMaxSize()) {
                        Spacer(modifier = Modifier.width(112.dp))
                        contentArea(
                            Modifier
                                .weight(1f)
                                .fillMaxHeight()
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .fillMaxHeight()
                        .statusBarsPadding()
                        .navigationBarsPadding()
                        .padding(start = 12.dp, top = 12.dp, bottom = 12.dp, end = 4.dp)
                        .zIndex(10f),
                    contentAlignment = Alignment.Center
                ) {
                    LiquidGlassNavigationRail(
                        items = navLabels,
                        selectedIndex = currentTab.ordinal,
                        onSelect = { index ->
                            currentTab = NavigationTab.entries[index]
                        }
                    )
                }
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .haze(state = rootHazeState)
                ) {
                    contentArea(Modifier.fillMaxSize())
                }

                LiquidGlassBottomBar(
                    items = navLabels,
                    selectedIndex = currentTab.ordinal,
                    onSelect = { index ->
                        currentTab = NavigationTab.entries[index]
                    },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .zIndex(10f)
                )
            }

            AnimatedVisibility(
                visible = showNewsOverlay,
                enter = if (appearance.powerSavingMode) {
                    EnterTransition.None
                } else {
                    fadeIn(tween(180)) + slideInVertically(
                        animationSpec = androidx.compose.animation.core.spring(
                            dampingRatio = 0.86f,
                            stiffness = 380f
                        )
                    ) { it / 12 }
                },
                exit = if (appearance.powerSavingMode) {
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
