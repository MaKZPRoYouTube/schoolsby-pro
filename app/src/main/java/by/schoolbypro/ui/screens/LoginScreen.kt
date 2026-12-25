package by.schoolbypro.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import by.schoolbypro.R
import by.schoolbypro.data.security.LANGUAGE_SYSTEM
import by.schoolbypro.data.security.SessionStorage
import by.schoolbypro.ui.components.AmbientBackdrop
import by.schoolbypro.ui.components.AppleGroupedDivider
import by.schoolbypro.ui.components.ApplePrimaryCapsuleButton
import by.schoolbypro.ui.components.AppleSegmentedControl
import by.schoolbypro.ui.components.AppleSheetGrabber
import by.schoolbypro.ui.components.AppleStatusPill
import by.schoolbypro.ui.components.AppleTintedCapsuleButton
import by.schoolbypro.ui.components.CaptchaDialog
import by.schoolbypro.ui.components.GlassCard
import by.schoolbypro.ui.components.InAppBrowserDialog
import by.schoolbypro.ui.components.LiquidGlassIconButton
import by.schoolbypro.ui.components.liquidGlassRim
import by.schoolbypro.ui.components.openExternalUrl
import by.schoolbypro.ui.components.rememberLiquidPressProgress
import by.schoolbypro.ui.components.rememberLiquidPressState
import by.schoolbypro.ui.components.trackLiquidPress
import by.schoolbypro.ui.components.resolveRimIntensity
import by.schoolbypro.ui.theme.LocalAppearance
import by.schoolbypro.ui.theme.LocalUiDensity
import by.schoolbypro.ui.theme.InterFontFamily
import by.schoolbypro.ui.theme.ThemeMode
import by.schoolbypro.ui.viewmodel.AuthViewModel
import by.schoolbypro.ui.viewmodel.SettingsViewModel
import by.schoolbypro.ui.icons.AppIcons

private const val RESET_PASSWORD_URL = "https://schools.by/login/reset-password"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LoginScreen(
    viewModel: AuthViewModel,
    settingsViewModel: SettingsViewModel,
    sessionStorage: SessionStorage,
    onSyncCookies: (String) -> Unit,
    onLoginSuccess: () -> Unit
) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val settingsState by settingsViewModel.uiState.collectAsStateWithLifecycle()
    val appearance = LocalAppearance.current
    val density = LocalUiDensity.current

    // rememberSaveable: typed login and open sheets survive rotation. The password
    // deliberately stays in plain remember — secrets must not reach saved state.
    var username by rememberSaveable { mutableStateOf("") }
    // HIG keyboards: the Next key must advance focus instead of doing nothing.
    val passwordFocusRequester = remember { FocusRequester() }
    var password by remember { mutableStateOf("") }
    var passwordVisible by rememberSaveable { mutableStateOf(false) }
    val togglePasswordDesc = stringResource(R.string.login_password_label)
    var showForgotSheet by rememberSaveable { mutableStateOf(false) }
    var showResetWebDialog by rememberSaveable { mutableStateOf(false) }

    val emptyMsg = stringResource(R.string.login_empty_fields)

    LaunchedEffect(state.isLoggedIn) {
        if (state.isLoggedIn) {
            onLoginSuccess()
        }
    }

    state.captchaUrl?.takeIf { state.showCaptchaDialog }?.let { captchaUrl ->
        CaptchaDialog(
            captchaUrl = captchaUrl,
            sessionStorage = sessionStorage,
            onSyncCookies = onSyncCookies,
            onSolved = { viewModel.onCaptchaSolved(it) },
            onDismiss = { viewModel.dismissCaptcha() }
        )
    }

    if (showResetWebDialog) {
        InAppBrowserDialog(
            title = stringResource(R.string.forgot_title),
            url = RESET_PASSWORD_URL,
            onDismiss = { showResetWebDialog = false }
        )
    }

    if (showForgotSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val sheetShape = remember { RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp) }
        val rimIntensity = resolveRimIntensity(
            increaseContrast = appearance.increaseContrast,
            reduceMotion = appearance.reduceMotion
        )
        ModalBottomSheet(
            onDismissRequest = { showForgotSheet = false },
            sheetState = sheetState,
            // Grabber in the sheet chrome so it is pinned to the sheet and
            // moves with it during drag/dismiss (same pattern as the
            // forecast sheet), instead of floating inside the content.
            dragHandle = { AppleSheetGrabber() },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            shape = sheetShape,
            modifier = Modifier.liquidGlassRim(
                shape = sheetShape,
                isDark = appearance.isDark,
                intensity = rimIntensity * 0.8f
            )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 24.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            AppIcons.HelpOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = stringResource(R.string.forgot_title),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                GlassCard(
                    cornerRadius = 18.dp,
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "1. " + stringResource(R.string.forgot_step_email),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "2. " + stringResource(R.string.forgot_step_no_email),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                ApplePrimaryCapsuleButton(
                    text = stringResource(R.string.forgot_open_site),
                    leadingIcon = AppIcons.OpenInNew,
                    onClick = {
                        showForgotSheet = false
                        openExternalUrl(
                            context = context,
                            rawUrl = RESET_PASSWORD_URL,
                            onFallbackInApp = { showResetWebDialog = true }
                        )
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("open_reset_password_site")
                )

                AppleTintedCapsuleButton(
                    text = stringResource(R.string.forgot_open_in_app),
                    leadingIcon = AppIcons.Language,
                    onClick = {
                        showForgotSheet = false
                        showResetWebDialog = true
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("open_reset_password_in_app")
                )

                AppleTintedCapsuleButton(
                    text = stringResource(R.string.common_close),
                    onClick = { showForgotSheet = false },
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .wrapContentWidth()
                )

                Spacer(modifier = Modifier.height(6.dp))
            }
        }
    }

    AmbientBackdrop {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 480.dp)
                .align(Alignment.TopCenter)
        ) {
            val minContentHeight = maxHeight
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = minContentHeight)
                    .verticalScroll(rememberScrollState())
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .imePadding()
                    .padding(horizontal = density.horizontalPadding + 2.dp, vertical = if (density.isCompact) 10.dp else 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                // Apple iOS top utility bar: sliding language segmented pill + circular glass theme toggle
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(modifier = Modifier.width(176.dp)) {
                        AppleSegmentedControl(
                            options = listOf("ru", "be", "en"),
                            selected = settingsState.languageCode.takeIf { it != LANGUAGE_SYSTEM }
                                ?: java.util.Locale.getDefault().language
                                    .takeIf { it in setOf("ru", "be", "en") }
                                ?: "en",
                            onSelect = { settingsViewModel.setLanguageCode(it) },
                            labelProvider = { it.uppercase() },
                            optionTagProvider = { "login_lang_$it" }
                        )
                    }

                    val nextTheme = when (settingsState.themeMode) {
                        ThemeMode.SYSTEM -> ThemeMode.LIGHT
                        ThemeMode.LIGHT -> ThemeMode.DARK
                        ThemeMode.DARK -> ThemeMode.SYSTEM
                    }
                    val themeIcon = when (settingsState.themeMode) {
                        ThemeMode.SYSTEM -> AppIcons.BrightnessAuto
                        ThemeMode.LIGHT -> AppIcons.LightMode
                        ThemeMode.DARK -> AppIcons.DarkMode
                    }
                    LiquidGlassIconButton(
                        onClick = { settingsViewModel.setThemeMode(nextTheme) },
                        icon = themeIcon,
                        contentDescription = stringResource(R.string.settings_theme),
                        modifier = Modifier.testTag("login_theme_toggle")
                    )
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    // Editorial Frosted-Glass Hero Artwork Card
                    val heroMinHeight = if (density.isCompact) 164.dp else 184.dp
                    GlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        cornerRadius = 26.dp
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = heroMinHeight)
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.img_login_hero_1796930607790),
                                contentDescription = stringResource(R.string.app_name),
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .matchParentSize()
                                    .alpha(if (appearance.isDark) 0.36f else 0.92f)
                            )

                            Box(
                                modifier = Modifier
                                    .matchParentSize()
                                    .background(
                                        Brush.verticalGradient(
                                            colors = listOf(
                                                MaterialTheme.colorScheme.surface.copy(
                                                    alpha = if (appearance.isDark) 0.28f else 0.08f
                                                ),
                                                MaterialTheme.colorScheme.surface.copy(
                                                    alpha = if (appearance.isDark) 0.95f else 0.91f
                                                )
                                            )
                                        )
                                    )
                            )

                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = heroMinHeight)
                                    .padding(18.dp),
                                verticalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(44.dp)
                                            .clip(RoundedCornerShape(13.dp))
                                            .background(MaterialTheme.colorScheme.primary),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = AppIcons.School,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onPrimary,
                                            modifier = Modifier.size(24.dp)
                                        )
                                    }

                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(50))
                                            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.85f))
                                            .border(
                                                0.75.dp,
                                                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f),
                                                RoundedCornerShape(50)
                                            )
                                            .padding(horizontal = 12.dp, vertical = 5.dp)
                                    ) {
                                        Text(
                                            text = "schools.by",
                                            fontFamily = InterFontFamily,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 12.sp,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(14.dp))

                                Column {
                                    Text(
                                        text = stringResource(R.string.app_name),
                                        style = MaterialTheme.typography.displayLarge,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = stringResource(R.string.login_subtitle),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // iOS Inset Grouped Sign-In Card
                    GlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        cornerRadius = 26.dp
                    ) {
                        Column(
                            modifier = Modifier.padding(if (density.isCompact) 16.dp else 20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = stringResource(R.string.login_card_title),
                                    style = MaterialTheme.typography.titleLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                AnimatedVisibility(
                                    visible = state.isLoading,
                                    enter = if (appearance.reduceMotion) EnterTransition.None else fadeIn(tween(150)),
                                    exit = if (appearance.reduceMotion) ExitTransition.None else fadeOut(tween(150))
                                ) {
                                    AppleStatusPill(
                                        text = stringResource(R.string.login_connecting),
                                        isLoading = true
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(14.dp))

                            // Native iOS Grouped Text Fields container (clean single inset surface, no double card border)
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(
                                        MaterialTheme.colorScheme.surfaceVariant.copy(
                                            alpha = if (appearance.isDark) 0.62f else 0.50f
                                        )
                                    )
                            ) {
                                // Username Row
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 52.dp)
                                        .padding(horizontal = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = AppIcons.Person,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Box(
                                        modifier = Modifier.weight(1f),
                                        contentAlignment = Alignment.CenterStart
                                    ) {
                                        if (username.isEmpty()) {
                                            Text(
                                                text = stringResource(R.string.login_username_label),
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        BasicTextField(
                                            value = username,
                                            onValueChange = { username = it },
                                            singleLine = true,
                                            enabled = !state.isLoading,
                                            textStyle = MaterialTheme.typography.bodyMedium.copy(
                                                color = MaterialTheme.colorScheme.onSurface
                                            ),
                                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                            keyboardOptions = KeyboardOptions(
                                                autoCorrect = false,
                                                imeAction = ImeAction.Next
                                            ),
                                            keyboardActions = KeyboardActions(
                                                onNext = { passwordFocusRequester.requestFocus() }
                                            ),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("username_input")
                                        )
                                    }
                                }

                                AppleGroupedDivider(insetStart = 46.dp, insetEnd = 0.dp)

                                // Password Row
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 52.dp)
                                        .padding(start = 14.dp, end = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = AppIcons.Lock,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Box(
                                        modifier = Modifier.weight(1f),
                                        contentAlignment = Alignment.CenterStart
                                    ) {
                                        if (password.isEmpty()) {
                                            Text(
                                                text = stringResource(R.string.login_password_label),
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        BasicTextField(
                                            value = password,
                                            onValueChange = { password = it },
                                            singleLine = true,
                                            enabled = !state.isLoading,
                                            textStyle = MaterialTheme.typography.bodyMedium.copy(
                                                color = MaterialTheme.colorScheme.onSurface
                                            ),
                                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                            visualTransformation = if (passwordVisible) {
                                                VisualTransformation.None
                                            } else {
                                                PasswordVisualTransformation()
                                            },
                                            keyboardOptions = KeyboardOptions(
                                                keyboardType = KeyboardType.Password,
                                                imeAction = ImeAction.Done
                                            ),
                                            keyboardActions = KeyboardActions(
                                                onDone = { viewModel.login(username, password, emptyMsg) }
                                            ),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .focusRequester(passwordFocusRequester)
                                                .testTag("password_input")
                                        )
                                    }
                                    val togglePress = rememberLiquidPressState()
                                    val toggleProgress = rememberLiquidPressProgress(
                                        pressState = togglePress,
                                        label = "toggle_pw_press"
                                    )
                                    Box(
                                        modifier = Modifier
                                            .size(48.dp)
                                            .clip(CircleShape)
                                            .background(
                                                MaterialTheme.colorScheme.primary.copy(
                                                    alpha = (if (appearance.isDark) 0.18f else 0.10f) * toggleProgress
                                                )
                                            )
                                            .trackLiquidPress(togglePress, insideScrollable = true)
                                            .clickable(role = androidx.compose.ui.semantics.Role.Button) {
                                                passwordVisible = !passwordVisible
                                            }
                                            .semantics {
                                                contentDescription = togglePasswordDesc
                                            }
                                            .testTag("toggle_password_visibility"),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = if (passwordVisible) AppIcons.VisibilityOff else AppIcons.Visibility,
                                            contentDescription = null,
                                            tint = if (toggleProgress > 0.25f) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier
                                                .size(20.dp)
                                                .graphicsLayer {
                                                    val s = 1f + 0.14f * toggleProgress
                                                    scaleX = s
                                                    scaleY = s
                                                }
                                        )
                                    }
                                }
                            }

                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 2.dp),
                                contentAlignment = Alignment.CenterEnd
                            ) {
                                val forgotPress = rememberLiquidPressState()
                                val forgotProgress = rememberLiquidPressProgress(
                                    pressState = forgotPress,
                                    label = "forgot_pw_press"
                                )
                                Text(
                                    text = stringResource(R.string.login_forgot_password),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .graphicsLayer {
                                            val s = 1f + 0.05f * forgotProgress
                                            scaleX = s
                                            scaleY = s
                                        }
                                        .wrapContentHeight()
                                        .clip(RoundedCornerShape(50))
                                        .background(
                                            MaterialTheme.colorScheme.primary.copy(
                                                alpha = (if (appearance.isDark) 0.16f else 0.10f) * forgotProgress
                                            )
                                        )
                                        .trackLiquidPress(forgotPress, insideScrollable = true)
                                        .clickable(role = androidx.compose.ui.semantics.Role.Button) { showForgotSheet = true }
                                        .padding(horizontal = 12.dp, vertical = 6.dp)
                                        .testTag("forgot_password_button")
                                )
                            }

                            val authError = state.errorRes?.let { stringResource(it) } ?: state.errorMessage
                            AnimatedVisibility(
                                visible = authError != null,
                                enter = if (appearance.reduceMotion) EnterTransition.None else expandVertically(tween(180)) + fadeIn(tween(180)),
                                exit = if (appearance.reduceMotion) ExitTransition.None else shrinkVertically(tween(140)) + fadeOut(tween(120))
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(bottom = 12.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(MaterialTheme.colorScheme.errorContainer)
                                        .padding(horizontal = 14.dp, vertical = 10.dp)
                                ) {
                                    Text(
                                        text = authError ?: "",
                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                            }

                            ApplePrimaryCapsuleButton(
                                text = if (state.isLoading) {
                                    stringResource(R.string.login_connecting)
                                } else {
                                    stringResource(R.string.login_button)
                                },
                                isLoading = state.isLoading,
                                leadingIcon = AppIcons.ArrowForward,
                                onClick = { viewModel.login(username, password, emptyMsg) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("login_button")
                            )

                            Spacer(modifier = Modifier.height(10.dp))

                            AppleTintedCapsuleButton(
                                text = stringResource(R.string.login_demo_button),
                                leadingIcon = AppIcons.PlayArrow,
                                enabled = !state.isLoading,
                                onClick = { viewModel.enterDemoMode() },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("demo_login_button")
                            )

                            Spacer(modifier = Modifier.height(6.dp))

                            Text(
                                text = stringResource(R.string.login_demo_hint),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }

                // Frosted Security Footer Pill anchored cleanly at the bottom
                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    cornerRadius = 18.dp
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 11.dp)
                    ) {
                        Icon(
                            imageVector = AppIcons.Security,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.login_security_note),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}
