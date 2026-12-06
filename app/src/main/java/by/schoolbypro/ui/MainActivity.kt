package by.schoolbypro.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoGraph
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Newspaper
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import by.schoolbypro.SchoolByApplication
import by.schoolbypro.ui.screens.AnalyticsScreen
import by.schoolbypro.ui.screens.DiaryScreen
import by.schoolbypro.ui.screens.LoginScreen
import by.schoolbypro.ui.screens.MessagesScreen
import by.schoolbypro.ui.screens.NewsScreen
import by.schoolbypro.ui.screens.SettingsScreen
import by.schoolbypro.ui.theme.SchoolByTheme
import by.schoolbypro.ui.viewmodel.AnalyticsViewModel
import by.schoolbypro.ui.viewmodel.AuthViewModel
import by.schoolbypro.ui.viewmodel.DiaryViewModel
import by.schoolbypro.ui.viewmodel.MessagesViewModel
import by.schoolbypro.ui.viewmodel.NewsViewModel

enum class NavigationTab(val label: String, val icon: ImageVector) {
    DIARY("Дневник", Icons.Default.DateRange),
    ANALYTICS("Аналитика", Icons.Default.AutoGraph),
    NEWS("Лента", Icons.Default.Newspaper),
    MESSAGES("Сообщения", Icons.Default.ChatBubbleOutline),
    SETTINGS("Настройки", Icons.Default.Settings)
}

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val app = application as SchoolByApplication
        val repository = app.repository

        setContent {
            SchoolByTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    val authViewModel: AuthViewModel = viewModel { AuthViewModel(repository) }
                    val authState by authViewModel.uiState.collectAsState()

                    if (!authState.isLoggedIn) {
                        LoginScreen(
                            viewModel = authViewModel,
                            onLoginSuccess = {}
                        )
                    } else {
                        MainAppContent(
                            authViewModel = authViewModel,
                            onLoggedOut = {}
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun MainAppContent(
    authViewModel: AuthViewModel,
    onLoggedOut: () -> Unit
) {
    val context = LocalContext.current
    val repository = SchoolByApplication.instance.repository
    var currentTab by remember { mutableStateOf(NavigationTab.DIARY) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* Permission response handled */ }

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    val diaryViewModel: DiaryViewModel = viewModel { DiaryViewModel(repository) }
    val analyticsViewModel: AnalyticsViewModel = viewModel { AnalyticsViewModel(repository) }
    val newsViewModel: NewsViewModel = viewModel { NewsViewModel(repository) }
    val messagesViewModel: MessagesViewModel = viewModel { MessagesViewModel(repository) }

    Scaffold(
        bottomBar = {
            NavigationBar(
                containerColor = MaterialTheme.colorScheme.surface
            ) {
                NavigationTab.values().forEach { tab ->
                    NavigationBarItem(
                        selected = currentTab == tab,
                        onClick = { currentTab = tab },
                        icon = { Icon(tab.icon, contentDescription = tab.label) },
                        label = { Text(tab.label) }
                    )
                }
            }
        }
    ) { padding ->
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            when (currentTab) {
                NavigationTab.DIARY -> DiaryScreen(viewModel = diaryViewModel)
                NavigationTab.ANALYTICS -> AnalyticsScreen(viewModel = analyticsViewModel)
                NavigationTab.NEWS -> NewsScreen(viewModel = newsViewModel)
                NavigationTab.MESSAGES -> MessagesScreen(viewModel = messagesViewModel)
                NavigationTab.SETTINGS -> SettingsScreen(
                    authViewModel = authViewModel,
                    onLoggedOut = onLoggedOut
                )
            }
        }
    }
}
