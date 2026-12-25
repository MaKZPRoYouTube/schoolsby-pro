package by.schoolbypro.ui.screens

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import by.schoolbypro.R
import by.schoolbypro.data.security.LANGUAGE_SYSTEM
import by.schoolbypro.domain.BelarusSchoolCalendar
import by.schoolbypro.util.getPackageInfoCompat
import by.schoolbypro.util.versionCodeCompat
import by.schoolbypro.ui.components.AppleGroupedDivider
import by.schoolbypro.ui.components.AppleGroupedRow
import by.schoolbypro.ui.components.AppleInsetSection
import by.schoolbypro.ui.components.AppleLargeTitleHeader
import by.schoolbypro.ui.components.ApplePrimaryCapsuleButton
import by.schoolbypro.ui.components.AppleTintedCapsuleButton
import by.schoolbypro.ui.components.AppleGlassSlider
import by.schoolbypro.ui.components.AppleSegmentedControl
import by.schoolbypro.ui.components.AppleSprings
import by.schoolbypro.ui.components.AppleStatusPill
import by.schoolbypro.ui.components.AppleSwitch
import by.schoolbypro.ui.components.GlassCard
import by.schoolbypro.ui.components.liquidGlassRim
import by.schoolbypro.ui.components.LiquidGlassIconButton
import by.schoolbypro.ui.components.LiquidGlassTopBar
import by.schoolbypro.ui.components.LiquidGlassTopTitlePill
import by.schoolbypro.ui.components.MarkBadge
import by.schoolbypro.ui.components.openExternalUrl
import by.schoolbypro.ui.components.rememberBottomBarClearance
import by.schoolbypro.ui.components.rememberHeaderCollapseFraction
import by.schoolbypro.ui.components.rememberLiquidPressProgress
import by.schoolbypro.ui.components.rememberLiquidPressState
import by.schoolbypro.ui.components.rememberTopBarFallbackClearance
import by.schoolbypro.ui.components.resolveDialogSurfaceAlpha
import by.schoolbypro.ui.components.resolveRimIntensity
import by.schoolbypro.ui.components.trackLiquidPress
import by.schoolbypro.ui.theme.AccentPalette
import by.schoolbypro.ui.theme.LocalAppearance
import by.schoolbypro.ui.theme.LocalUiDensity
import by.schoolbypro.ui.theme.MarkStyle
import by.schoolbypro.ui.theme.InterFontFamily
import by.schoolbypro.ui.theme.ThemeMode
import by.schoolbypro.ui.theme.concentricRadius
import by.schoolbypro.ui.theme.withTabularNumerals
import by.schoolbypro.ui.viewmodel.AuthViewModel
import by.schoolbypro.ui.viewmodel.SettingsViewModel
import by.schoolbypro.worker.NotificationHelper
import by.schoolbypro.ui.icons.AppIcons
import androidx.compose.runtime.CompositionLocalProvider
import by.schoolbypro.ui.components.LocalGlassChromeHaze
import by.schoolbypro.ui.components.LocalGlassContentBackdrop
import by.schoolbypro.ui.components.LocalTabBarMinimizeState
import by.schoolbypro.ui.components.rememberCombinedScreenBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import dev.chrisbanes.haze.haze

private const val TELEGRAM_CHANNEL_URL = "https://t.me/ScholarBy"
private const val SUPPORT_ISSUES_URL =
    "https://github.com/MaKZPRoYouTube/schoolsby-pro/issues/new?template=bug_report.yml"

@Composable
fun ProfileSettingsScreen(
    authViewModel: AuthViewModel,
    settingsViewModel: SettingsViewModel,
    onOpenNews: () -> Unit,
    onLoggedOut: () -> Unit
) {
    val state by settingsViewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val testNotifText = stringResource(R.string.settings_test_notif)
    val notifDisabledHintText = stringResource(R.string.settings_notif_disabled_hint)
    val bugCopiedText = stringResource(R.string.settings_tg_bug_copied)
    val appearance = LocalAppearance.current
    val density = LocalUiDensity.current
    var showLogoutDialog by rememberSaveable { mutableStateOf(false) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted && NotificationHelper.sendTestNotification(context)) {
            Toast.makeText(
                context,
                testNotifText,
                Toast.LENGTH_SHORT
            ).show()
        } else {
            Toast.makeText(
                context,
                notifDisabledHintText,
                Toast.LENGTH_LONG
            ).show()
        }
    }

    val gradeLevel = remember(state.className) {
        BelarusSchoolCalendar.extractGradeLevel(state.className)
    }

    if (showLogoutDialog) {
        val dialogShape = RoundedCornerShape(26.dp)
        val rimIntensity = resolveRimIntensity(
            increaseContrast = appearance.increaseContrast,
            reduceMotion = appearance.reduceMotion
        ) * 0.7f
        AlertDialog(
            onDismissRequest = { showLogoutDialog = false },
            modifier = Modifier.liquidGlassRim(dialogShape, appearance.isDark, intensity = rimIntensity),
            containerColor = MaterialTheme.colorScheme.surface.copy(
                alpha = resolveDialogSurfaceAlpha(
                    isDark = appearance.isDark,
                    reduceTransparency = appearance.reduceTransparency,
                    increaseContrast = appearance.increaseContrast
                )
            ),
            tonalElevation = 0.dp,
            shape = dialogShape,
            title = { Text(stringResource(R.string.settings_logout), fontWeight = FontWeight.Bold) },
            text = { Text(stringResource(R.string.settings_logout_confirm)) },
            confirmButton = {
                ApplePrimaryCapsuleButton(
                    text = stringResource(R.string.settings_logout),
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = Color.White,
                    onClick = {
                        showLogoutDialog = false
                        authViewModel.logout()
                        onLoggedOut()
                    }
                )
            },
            dismissButton = {
                AppleTintedCapsuleButton(
                    text = stringResource(R.string.common_cancel),
                    onClick = { showLogoutDialog = false }
                )
            }
        )
    }

    val bottomClearance = rememberBottomBarClearance()
    val fallbackTopClearance = rememberTopBarFallbackClearance(56.dp)
    var topBarHeight by remember { mutableStateOf(fallbackTopClearance) }
    val listState = rememberLazyListState()
    val topBarHaze = LocalGlassChromeHaze.current
    val tabBarMinimizeConnection = LocalTabBarMinimizeState.current?.connection
    val collapseFraction = rememberHeaderCollapseFraction(listState)
    val listLayerBackdrop = rememberLayerBackdrop()
    val screenBackdrop = rememberCombinedScreenBackdrop(listLayerBackdrop)

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .layerBackdrop(listLayerBackdrop)
                .then(if (topBarHaze != null) Modifier.haze(topBarHaze) else Modifier)
                .then(if (tabBarMinimizeConnection != null) Modifier.nestedScroll(tabBarMinimizeConnection) else Modifier)
                .fillMaxSize()
                .widthIn(max = 640.dp)
                .align(Alignment.TopCenter),
            contentPadding = PaddingValues(
                start = density.horizontalPadding,
                end = density.horizontalPadding,
                top = topBarHeight + 2.dp,
                bottom = bottomClearance
            ),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item(key = "large_title") {
                AppleLargeTitleHeader(
                    title = stringResource(R.string.profile_title),
                    badgeText = if (state.isDemoMode) stringResource(R.string.demo_mode_badge) else null,
                    collapseFraction = collapseFraction
                )
            }

            // iOS Contact-Style Student Profile Card
            item(key = "profile_card") {
                GlassCard {
                    Column(modifier = Modifier.padding(density.cardPadding)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val fallbackInitial = stringResource(R.string.profile_student_fallback).firstOrNull()?.uppercase() ?: "S"
                            val initial = state.pupilName?.firstOrNull()?.uppercase() ?: fallbackInitial
                            Box(
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primaryContainer),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = initial,
                                    fontSize = 23.sp,
                                    fontFamily = InterFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }

                            Spacer(modifier = Modifier.width(14.dp))

                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = state.pupilName ?: stringResource(R.string.profile_student_fallback),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = state.className ?: stringResource(R.string.profile_class_unknown),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = stringResource(R.string.profile_id_label, state.pupilId ?: "—"),
                                    style = MaterialTheme.typography.labelSmall.withTabularNumerals(),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            LiquidGlassIconButton(
                                onClick = { settingsViewModel.refreshProfileFromNetwork() },
                                icon = AppIcons.Refresh,
                                contentDescription = stringResource(R.string.common_refresh),
                                isLoading = state.isRefreshingProfile,
                                modifier = Modifier.testTag("profile_refresh_button")
                            )
                        }

                        Spacer(modifier = Modifier.height(12.dp))
                        AppleGroupedDivider(insetStart = 0.dp, insetEnd = 0.dp)
                        Spacer(modifier = Modifier.height(12.dp))

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(MaterialTheme.colorScheme.primary),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = AppIcons.School,
                                    contentDescription = null,
                                    modifier = Modifier.size(17.dp),
                                    tint = MaterialTheme.colorScheme.onPrimary
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                state.schoolName?.takeIf { it.isNotBlank() }?.let { schoolName ->
                                    Text(
                                        text = schoolName,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                state.subdomain?.takeIf { it.isNotBlank() }?.let { subdomain ->
                                    Text(
                                        text = "$subdomain.schools.by",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        state.profileErrorRes?.let { errorRes ->
                            Text(
                                text = stringResource(errorRes),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier.padding(top = 8.dp)
                            )
                        }

                        if (gradeLevel == 9 || gradeLevel == 11) {
                            Spacer(modifier = Modifier.height(10.dp))
                            InfoChipBanner(text = stringResource(R.string.cal_grad_25_may, gradeLevel))
                        } else if (gradeLevel == 10) {
                            Spacer(modifier = Modifier.height(10.dp))
                            InfoChipBanner(text = stringResource(R.string.cal_camp_10_upcoming))
                        }
                    }
                }
            }

            // School News Grouped Action Row
            item(key = "profile_news") {
                GlassCard {
                    AppleGroupedRow(
                        title = stringResource(R.string.home_news_btn),
                        icon = AppIcons.Newspaper,
                        iconBgColor = Color(0xFF0A84FF),
                        showChevron = true,
                        onClick = onOpenNews,
                        modifier = Modifier.testTag("profile_news_card")
                    )
                }
            }

            // Appearance & Pantone Color of the Year (2013–2027) Inset Section
            item(key = "appearance_card") {
                AppleInsetSection(title = stringResource(R.string.settings_appearance)) {
                    Column(modifier = Modifier.padding(density.cardPadding)) {
                        // Live Preview strip with concentric surface & active Pantone badge
                        val previewLabel = when (state.languageCode) {
                            "be" -> state.accentPalette.labelBe
                            "en" -> state.accentPalette.labelEn
                            else -> state.accentPalette.labelRu
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                                .padding(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = stringResource(R.string.settings_preview),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(concentricRadius(16.dp, 6.dp)))
                                            .background(MaterialTheme.colorScheme.primary)
                                            .padding(horizontal = 9.dp, vertical = 4.dp)
                                    ) {
                                        Text(
                                            text = "$previewLabel '${state.accentPalette.pantoneYear.toString().takeLast(2)}",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(if (density.isCompact) 4.dp else 6.dp)) {
                                    val previewSize = density.smallBadgeSize + 2.dp
                                    MarkBadge(markText = "10", sizeDp = previewSize)
                                    MarkBadge(markText = "9/7", sizeDp = previewSize)
                                    MarkBadge(markText = "6", sizeDp = previewSize)
                                    MarkBadge(markText = stringResource(R.string.mark_absent_short), sizeDp = previewSize)
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        Text(
                            text = stringResource(R.string.settings_theme),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        val systemLabel = stringResource(R.string.theme_system)
                        val lightLabel = stringResource(R.string.theme_light)
                        val darkLabel = stringResource(R.string.theme_dark)
                        AppleSegmentedControl(
                            options = listOf(ThemeMode.SYSTEM, ThemeMode.LIGHT, ThemeMode.DARK),
                            selected = state.themeMode,
                            onSelect = { settingsViewModel.setThemeMode(it) },
                            labelProvider = { mode ->
                                when (mode) {
                                    ThemeMode.SYSTEM -> systemLabel
                                    ThemeMode.LIGHT -> lightLabel
                                    ThemeMode.DARK -> darkLabel
                                }
                            },
                            optionTagProvider = { "theme_mode_${it.name}" }
                        )

                        Spacer(modifier = Modifier.height(16.dp))

                        // Single-Row Distinct Pantone Collection (including Pantone 2027 Aqua Splash)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(R.string.settings_accent),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = stringResource(R.string.settings_accent_pantone),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            AccentPalette.pantonePalettes.forEach { palette ->
                                AccentSwatchItem(
                                    palette = palette,
                                    selected = state.accentPalette == palette,
                                    isDark = appearance.isDark,
                                    reduceMotion = appearance.reduceMotion,
                                    languageCode = state.languageCode,
                                    onClick = { settingsViewModel.setAccentPalette(palette) }
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        Text(
                            text = stringResource(R.string.settings_mark_style),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        val glassLabel = stringResource(R.string.mark_style_glass)
                        val vividLabel = stringResource(R.string.mark_style_vivid)
                        val ringLabel = stringResource(R.string.mark_style_ring)
                        val classicLabel = stringResource(R.string.mark_style_classic)
                        AppleSegmentedControl(
                            options = listOf(
                                MarkStyle.GLASS_SQUIRCLE,
                                MarkStyle.VIVID_PILL,
                                MarkStyle.MINIMAL_RING,
                                MarkStyle.CLASSIC_TILE
                            ),
                            selected = state.markStyle,
                            onSelect = { settingsViewModel.setMarkStyle(it) },
                            labelProvider = { style ->
                                when (style) {
                                    MarkStyle.GLASS_SQUIRCLE -> glassLabel
                                    MarkStyle.VIVID_PILL -> vividLabel
                                    MarkStyle.MINIMAL_RING -> ringLabel
                                    MarkStyle.CLASSIC_TILE -> classicLabel
                                }
                            },
                            optionTagProvider = { "mark_style_${it.id}" }
                        )
                    }

                    AppleGroupedDivider(insetStart = 58.dp, insetEnd = 16.dp)

                    AppleGroupedRow(
                        title = stringResource(R.string.settings_power_saving),
                        subtitle = stringResource(R.string.settings_power_saving_desc),
                        icon = AppIcons.BatterySaver,
                        iconBgColor = Color(0xFF30D158),
                        trailingContent = {
                            AppleSwitch(
                                checked = state.powerSavingMode,
                                onCheckedChange = { settingsViewModel.setPowerSavingMode(it, context) },
                                modifier = Modifier.testTag("power_saving_switch")
                            )
                        }
                    )

                    AppleGroupedDivider(insetStart = 58.dp, insetEnd = 16.dp)

                    Column(modifier = Modifier.padding(horizontal = density.cardPadding, vertical = 6.dp)) {
                        Text(
                            text = stringResource(R.string.settings_glass_clarity),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = stringResource(R.string.settings_glass_clarity_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        AppleGlassSlider(
                            value = state.glassClarity,
                            onValueChange = { settingsViewModel.setGlassClarity(it) },
                            valueRange = 0f..1f,
                            modifier = Modifier.testTag("glass_clarity_slider")
                        )
                    }

                    AppleGroupedDivider(insetStart = 58.dp, insetEnd = 16.dp)

                    AppleGroupedRow(
                        title = stringResource(R.string.settings_reduce_transparency),
                        subtitle = stringResource(R.string.settings_reduce_transparency_desc),
                        icon = AppIcons.VisibilityOff,
                        iconBgColor = Color(0xFF0A84FF),
                        trailingContent = {
                            AppleSwitch(
                                checked = state.reduceTransparency,
                                onCheckedChange = { settingsViewModel.setReduceTransparency(it) },
                                modifier = Modifier.testTag("reduce_transparency_switch")
                            )
                        }
                    )

                    AppleGroupedDivider(insetStart = 58.dp, insetEnd = 16.dp)

                    AppleGroupedRow(
                        title = stringResource(R.string.settings_increase_contrast),
                        subtitle = stringResource(R.string.settings_increase_contrast_desc),
                        icon = AppIcons.LightMode,
                        iconBgColor = Color(0xFFFF9F0A),
                        trailingContent = {
                            AppleSwitch(
                                checked = state.increaseContrast,
                                onCheckedChange = { settingsViewModel.setIncreaseContrast(it) },
                                modifier = Modifier.testTag("increase_contrast_switch")
                            )
                        }
                    )
                }
            }

            // Language Section
            item(key = "language_section") {
                AppleInsetSection(title = stringResource(R.string.settings_language)) {
                    Column(modifier = Modifier.padding(density.cardPadding)) {
                        val systemLanguageLabel = stringResource(R.string.settings_language_system)
                        AppleSegmentedControl(
                            options = listOf(LANGUAGE_SYSTEM, "ru", "be", "en"),
                            selected = state.languageCode,
                            onSelect = { settingsViewModel.setLanguageCode(it) },
                            labelProvider = { code ->
                                when (code) {
                                    LANGUAGE_SYSTEM -> systemLanguageLabel
                                    "ru" -> "Русский"
                                    "be" -> "Беларуская"
                                    else -> "English"
                                }
                            },
                            optionTagProvider = { "language_$it" }
                        )
                    }
                }
            }

            // Sync & Notifications Inset Section
            item(key = "sync_section") {
                AppleInsetSection(title = stringResource(R.string.settings_sync)) {
                    AppleGroupedRow(
                        title = stringResource(R.string.settings_sync),
                        subtitle = stringResource(R.string.settings_sync_desc),
                        icon = AppIcons.Sync,
                        iconBgColor = Color(0xFF5856D6),
                        trailingContent = {
                            AppleSwitch(
                                checked = state.autoSyncEnabled,
                                onCheckedChange = { settingsViewModel.setAutoSyncEnabled(it, context) },
                                modifier = Modifier.testTag("auto_sync_switch")
                            )
                        }
                    )

                    AnimatedVisibility(
                        visible = state.autoSyncEnabled,
                        enter = fadeIn(tween(if (appearance.reduceMotion) 0 else 160)) +
                            expandVertically(tween(if (appearance.reduceMotion) 0 else 180)),
                        exit = fadeOut(tween(if (appearance.reduceMotion) 0 else 140)) +
                            shrinkVertically(tween(if (appearance.reduceMotion) 0 else 160))
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            AppleGroupedDivider()
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 10.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.settings_sync_interval),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                val intervals = listOf(15, 30, 60, 120)
                                val labels = intervals.associateWith { mins ->
                                    stringResource(R.string.settings_sync_interval_minutes, mins)
                                }
                                AppleSegmentedControl(
                                    options = intervals,
                                    selected = state.syncIntervalMinutes,
                                    onSelect = { settingsViewModel.setSyncIntervalMinutes(it, context) },
                                    labelProvider = { labels[it] ?: "${it}m" },
                                    optionTagProvider = { "sync_interval_$it" }
                                )
                            }
                        }
                    }

                    AppleGroupedDivider()

                    AppleGroupedRow(
                        title = stringResource(R.string.settings_test_notif),
                        icon = AppIcons.Notifications,
                        iconBgColor = Color(0xFFFF9500),
                        showChevron = true,
                        onClick = {
                            // POST_NOTIFICATIONS is a runtime permission only on API 33+; on older
                            // releases the system notification toggle is the only gate.
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                !NotificationHelper.isNotificationPermissionGranted(context)
                            ) {
                                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else if (NotificationHelper.sendTestNotification(context)) {
                                Toast.makeText(
                                    context,
                                    testNotifText,
                                    Toast.LENGTH_SHORT
                                ).show()
                            } else {
                                Toast.makeText(
                                    context,
                                    notifDisabledHintText,
                                    Toast.LENGTH_LONG
                                ).show()
                            }
                        }
                    )
                }
            }

            // Community & Support Inset Section
            item(key = "community_section") {
                AppleInsetSection(title = stringResource(R.string.settings_community)) {
                    AppleGroupedRow(
                        title = stringResource(R.string.settings_tg_channel),
                        icon = AppIcons.Campaign,
                        iconBgColor = Color(0xFF007AFF),
                        showChevron = true,
                        onClick = { openExternalUrl(context, TELEGRAM_CHANNEL_URL) },
                        modifier = Modifier.testTag("tg_channel_button")
                    )

                    AppleGroupedDivider()

                    AppleGroupedRow(
                        title = stringResource(R.string.settings_tg_bug),
                        icon = AppIcons.BugReport,
                        iconBgColor = Color(0xFFFF3B30),
                        showChevron = true,
                        onClick = {
                            val pkgInfo = context.getPackageInfoCompat()
                            val verName = pkgInfo?.versionName ?: "1.0"
                            val verCode = pkgInfo?.versionCodeCompat() ?: 1L
                            val diagInfo = buildString {
                                append("Scholar (schools.by)\n")
                                append("Version: $verName ($verCode)\n")
                                append("Android: ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})\n")
                                append("Device: ${Build.MANUFACTURER} ${Build.MODEL}\n")
                            }
                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            clipboard?.setPrimaryClip(ClipData.newPlainText("Scholar Diagnostics", diagInfo))
                            Toast.makeText(
                                context,
                                bugCopiedText,
                                Toast.LENGTH_LONG
                            ).show()
                            openExternalUrl(context, SUPPORT_ISSUES_URL)
                        },
                        modifier = Modifier.testTag("tg_bug_button")
                    )
                }
            }

            // Security / Demo Status Card
            item(key = "security_card") {
                GlassCard(
                    containerColor = if (state.hasSecureStorageError) {
                        MaterialTheme.colorScheme.errorContainer
                    } else {
                        MaterialTheme.colorScheme.primaryContainer
                    }
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = AppIcons.Security,
                            contentDescription = null,
                            tint = if (state.hasSecureStorageError) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.primary
                            }
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = when {
                                state.isDemoMode -> stringResource(R.string.demo_mode_active_desc)
                                state.hasSecureStorageError -> stringResource(R.string.settings_security_fallback_warning)
                                else -> stringResource(R.string.settings_security_aes)
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (state.hasSecureStorageError) {
                                MaterialTheme.colorScheme.onErrorContainer
                            } else {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            }
                        )
                    }
                }
            }

            // Native iOS Grouped Destructive Logout Row
            item(key = "logout_row") {
                GlassCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("logout_button"),
                    onClick = { showLogoutDialog = true }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = AppIcons.ExitToApp,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.settings_logout),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        }

        // Apple iOS 27 Liquid Glass collapsible top navigation bar
        CompositionLocalProvider(LocalGlassContentBackdrop provides screenBackdrop) {
            LiquidGlassTopBar(
                hazeState = topBarHaze,
                backdrop = screenBackdrop,
                scrollProgress = collapseFraction,
                isLoading = state.isRefreshingProfile,
                onHeightMeasured = { measured -> topBarHeight = measured },
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .zIndex(2f)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .padding(horizontal = density.horizontalPadding, vertical = 4.dp),
                    contentAlignment = Alignment.Center
                ) {
                    LiquidGlassTopTitlePill(
                        title = stringResource(R.string.profile_title),
                        badgeText = if (state.isDemoMode) stringResource(R.string.demo_mode_badge) else null,
                        collapseFraction = collapseFraction
                    )
                }
            }
        }
    }
}

@Composable
private fun AccentSwatchItem(
    palette: AccentPalette,
    selected: Boolean,
    isDark: Boolean,
    reduceMotion: Boolean,
    languageCode: String,
    onClick: () -> Unit
) {
    val swatchColor = if (isDark) palette.darkPrimary else palette.lightPrimary
    val checkTint = if (isDark) palette.darkOnPrimary else palette.lightOnPrimary
    val label = when (languageCode) {
        "be" -> palette.labelBe
        "en" -> palette.labelEn
        else -> palette.labelRu
    }

    val appearance = LocalAppearance.current
    val pressState = rememberLiquidPressState()
    val pressProgress = rememberLiquidPressProgress(
        pressState = pressState,
        label = "swatch_press_${palette.id}"
    )

    val selectedScale by animateFloatAsState(
        targetValue = if (selected && !appearance.reduceMotion) 1.06f else 1f,
        animationSpec = if (appearance.reduceMotion) tween(0) else AppleSprings.Press,
        label = "swatch_scale_${palette.id}"
    )
    val scale = selectedScale + 0.10f * pressProgress
    val checkPop by animateFloatAsState(
        targetValue = if (selected) 1f else 0f,
        animationSpec = if (appearance.reduceMotion) tween(0) else AppleSprings.Press,
        label = "swatch_check_pop_${palette.id}"
    )
    val ringColor by animateColorAsState(
        targetValue = when {
            selected -> MaterialTheme.colorScheme.primary
            pressProgress > 0.20f -> swatchColor.copy(alpha = 0.72f)
            else -> Color.Transparent
        },
        animationSpec = tween(if (reduceMotion) 0 else 140),
        label = "swatch_ring_${palette.id}"
    )

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .widthIn(min = 56.dp)
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(14.dp))
            .trackLiquidPress(
                state = pressState,
                insideScrollable = true
            )
            // A palette swatch is one option in a single-choice group: expose it as a
            // radio button so TalkBack announces the checked state.
            .selectable(
                selected = selected,
                onClick = onClick,
                role = Role.RadioButton
            )
            .padding(horizontal = 4.dp, vertical = 4.dp)
            .testTag("accent_${palette.id}")
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .border(
                    width = if (selected || pressProgress > 0.15f) 2.dp else 0.dp,
                    color = ringColor,
                    shape = CircleShape
                )
                .padding(3.dp),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(CircleShape)
                    .background(swatchColor)
                    .border(
                        width = 0.75.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
                        shape = CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                if (checkPop > 0.04f) {
                    Icon(
                        imageVector = AppIcons.Check,
                        contentDescription = label,
                        tint = checkTint,
                        modifier = Modifier
                            .size(16.dp)
                            .graphicsLayer {
                                alpha = checkPop.coerceIn(0f, 1f)
                                val iconScale = 0.5f + 0.5f * checkPop
                                scaleX = iconScale
                                scaleY = iconScale
                            }
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = palette.pantoneYear.toString(),
            fontSize = 11.sp,
            style = MaterialTheme.typography.labelSmall.withTabularNumerals(),
            fontWeight = if (palette == AccentPalette.PANTONE_AQUA_SPLASH) FontWeight.Bold else FontWeight.Normal,
            color = if (palette == AccentPalette.PANTONE_AQUA_SPLASH) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f)
            },
            maxLines = 1
        )
    }
}

@Composable
private fun InfoChipBanner(text: String) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.primaryContainer)
            .padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onPrimaryContainer
        )
    }
}
