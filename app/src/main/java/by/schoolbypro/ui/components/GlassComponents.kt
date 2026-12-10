package by.schoolbypro.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import by.schoolbypro.forecast.GradeForecastCalculator
import by.schoolbypro.ui.theme.GradeAbsent
import by.schoolbypro.ui.theme.LocalAppearance
import by.schoolbypro.ui.theme.MarkStyle
import by.schoolbypro.ui.theme.PlusJakartaFontFamily
import by.schoolbypro.ui.theme.getGradeColor
import kotlin.math.roundToInt

/**
 * Lightweight Liquid Glass card container.
 * Uses specular top-to-bottom border gradients and cached shapes with zero shadow-caster overhead.
 */
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 22.dp,
    containerColor: Color? = null,
    borderColor: Color? = null,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val appearance = LocalAppearance.current
    val shape = remember(cornerRadius) { RoundedCornerShape(cornerRadius) }

    val resolvedContainer = containerColor ?: if (appearance.powerSavingMode) {
        MaterialTheme.colorScheme.surface
    } else {
        MaterialTheme.colorScheme.surface.copy(alpha = if (appearance.isDark) 0.78f else 0.86f)
    }

    val outline = MaterialTheme.colorScheme.outlineVariant
    val borderBrush = remember(borderColor, outline, appearance.isDark, appearance.powerSavingMode) {
        if (borderColor != null) {
            Brush.verticalGradient(listOf(borderColor, borderColor))
        } else if (appearance.powerSavingMode) {
            Brush.verticalGradient(listOf(outline, outline))
        } else {
            Brush.verticalGradient(
                colors = listOf(
                    Color.White.copy(alpha = if (appearance.isDark) 0.16f else 0.88f),
                    outline.copy(alpha = if (appearance.isDark) 0.55f else 0.65f)
                )
            )
        }
    }

    val interactiveModifier = if (onClick != null) {
        val interactionSource = remember { MutableInteractionSource() }
        val isPressed by interactionSource.collectIsPressedAsState()
        val scale by animateFloatAsState(
            targetValue = if (isPressed && !appearance.powerSavingMode) 0.985f else 1f,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = Spring.StiffnessMediumLow
            ),
            label = "card_press_scale"
        )
        modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(),
                onClick = onClick
            )
    } else {
        modifier
    }

    Surface(
        modifier = interactiveModifier,
        shape = shape,
        color = resolvedContainer,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
        border = BorderStroke(1.dp, borderBrush)
    ) {
        Column(content = content)
    }
}

/**
 * Full-bleed continuous Liquid Glass canvas shared across the entire screen/window.
 * Uses drawWithCache so gradient shaders are allocated only once per size/theme change.
 */
@Composable
fun AmbientBackdrop(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val appearance = LocalAppearance.current
    val bg = MaterialTheme.colorScheme.background
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary

    CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onBackground) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(bg)
                .drawWithCache {
                    if (appearance.powerSavingMode) {
                        onDrawBehind { }
                    } else {
                        val topBloom = Brush.radialGradient(
                            colors = listOf(
                                primary.copy(alpha = if (appearance.isDark) 0.22f else 0.14f),
                                primary.copy(alpha = if (appearance.isDark) 0.06f else 0.04f),
                                Color.Transparent
                            ),
                            center = Offset(size.width * 0.16f, size.height * 0.06f),
                            radius = size.maxDimension * 0.68f
                        )
                        val rightBloom = Brush.radialGradient(
                            colors = listOf(
                                secondary.copy(alpha = if (appearance.isDark) 0.16f else 0.10f),
                                Color.Transparent
                            ),
                            center = Offset(size.width * 0.88f, size.height * 0.24f),
                            radius = size.maxDimension * 0.55f
                        )
                        val bottomBloom = Brush.radialGradient(
                            colors = listOf(
                                primary.copy(alpha = if (appearance.isDark) 0.12f else 0.07f),
                                Color.Transparent
                            ),
                            center = Offset(size.width * 0.50f, size.height * 0.96f),
                            radius = size.maxDimension * 0.55f
                        )
                        onDrawBehind {
                            drawRect(brush = topBloom)
                            drawRect(brush = rightBloom)
                            drawRect(brush = bottomBloom)
                        }
                    }
                }
        ) {
            content()
        }
    }
}

/**
 * Frosted Liquid Glass top header wrapper with a soft gradient skirt below so scrolling list
 * items melt cleanly behind sticky headers instead of clipping harshly.
 */
@Composable
fun LiquidGlassTopBar(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    val appearance = LocalAppearance.current
    val bg = MaterialTheme.colorScheme.background
    val glassBg = if (appearance.powerSavingMode) {
        bg
    } else {
        bg.copy(alpha = if (appearance.isDark) 0.84f else 0.88f)
    }

    Column(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(glassBg),
            content = content
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(10.dp)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            glassBg,
                            bg.copy(alpha = 0f)
                        )
                    )
                )
        )
    }
}

data class LiquidNavItem(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

/**
 * Floating iOS 27 Liquid Glass bottom navigation capsule with animated sliding active pill.
 * Floats cleanly above system navigation bars over the continuous AmbientBackdrop.
 */
@Composable
fun LiquidGlassBottomBar(
    items: List<LiquidNavItem>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val appearance = LocalAppearance.current
    val primary = MaterialTheme.colorScheme.primary
    val surface = MaterialTheme.colorScheme.surface
    val outline = MaterialTheme.colorScheme.outlineVariant

    val barShape = remember { RoundedCornerShape(28.dp) }
    val glassFill = if (appearance.powerSavingMode) {
        surface
    } else {
        surface.copy(alpha = if (appearance.isDark) 0.82f else 0.88f)
    }

    val borderBrush = remember(outline, appearance.isDark, appearance.powerSavingMode) {
        if (appearance.powerSavingMode) {
            Brush.verticalGradient(listOf(outline, outline))
        } else {
            Brush.verticalGradient(
                colors = listOf(
                    Color.White.copy(alpha = if (appearance.isDark) 0.24f else 0.94f),
                    outline.copy(alpha = if (appearance.isDark) 0.65f else 0.72f)
                )
            )
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier
                .widthIn(max = 560.dp)
                .fillMaxWidth(),
            shape = barShape,
            color = glassFill,
            tonalElevation = 0.dp,
            shadowElevation = 0.dp,
            border = BorderStroke(1.dp, borderBrush)
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 5.dp, vertical = 5.dp)
            ) {
                val count = items.size.coerceAtLeast(1)
                val slotWidth = maxWidth / count
                val indicatorOffset by animateDpAsState(
                    targetValue = slotWidth * selectedIndex.coerceIn(0, count - 1),
                    animationSpec = if (appearance.powerSavingMode) {
                        tween(0)
                    } else {
                        spring(
                            dampingRatio = Spring.DampingRatioNoBouncy,
                            stiffness = Spring.StiffnessMediumLow
                        )
                    },
                    label = "liquid_glass_pill_offset"
                )

                // Sliding Liquid Glass Active Pill
                Box(
                    modifier = Modifier
                        .offset(x = indicatorOffset)
                        .width(slotWidth)
                        .height(52.dp)
                        .padding(horizontal = 2.dp)
                        .clip(RoundedCornerShape(22.dp))
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    primary.copy(alpha = if (appearance.isDark) 0.28f else 0.18f),
                                    primary.copy(alpha = if (appearance.isDark) 0.16f else 0.10f)
                                )
                            )
                        )
                        .border(
                            width = 0.85.dp,
                            color = primary.copy(alpha = if (appearance.isDark) 0.45f else 0.28f),
                            shape = RoundedCornerShape(22.dp)
                        )
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    items.forEachIndexed { index, item ->
                        val selected = index == selectedIndex
                        val contentColor = if (selected) {
                            primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }

                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 52.dp)
                                .clip(RoundedCornerShape(22.dp))
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                    onClick = { onSelect(index) }
                                )
                                .padding(horizontal = 2.dp, vertical = 6.dp)
                                .testTag(item.testTag),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                contentDescription = item.label,
                                tint = contentColor,
                                modifier = Modifier.size(21.dp)
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = item.label,
                                color = contentColor,
                                fontSize = 10.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Renders single marks ("10"), double marks ("9/7"), forecast marks ("9" with dashed indicator),
 * simulated additions ("+10"), absence ("Н"), or pass ("з") in the user's selected MarkStyle.
 * Optimized with zero per-badge animation coroutines for 120fps scrolling.
 */
@Composable
fun MarkBadge(
    markText: String,
    modifier: Modifier = Modifier,
    styleOverride: MarkStyle? = null,
    isNew: Boolean = false,
    isForecast: Boolean = false,
    isCrossedOut: Boolean = false,
    isAddedHighlight: Boolean = false,
    sizeDp: Dp = 36.dp
) {
    val appearance = LocalAppearance.current
    val style = styleOverride ?: appearance.markStyle
    val trimmed = markText.trim()
    val numericSource = trimmed.removePrefix("~").removePrefix("+")
    val parsed = GradeForecastCalculator.parseMarkString(numericSource)
    val isAbsent = numericSource.equals("н", ignoreCase = true) ||
        numericSource.equals("n", ignoreCase = true)

    val baseColor = when {
        isAbsent -> GradeAbsent
        parsed.isNotEmpty() -> getGradeColor(parsed.average().roundToInt())
        else -> MaterialTheme.colorScheme.tertiary
    }

    val shape = remember(style) {
        when (style) {
            MarkStyle.GLASS_SQUIRCLE -> RoundedCornerShape(11.dp)
            MarkStyle.VIVID_PILL -> RoundedCornerShape(50)
            MarkStyle.MINIMAL_RING -> CircleShape
            MarkStyle.CLASSIC_TILE -> RoundedCornerShape(7.dp)
        }
    }

    val cornerPxRadiusDp = when (style) {
        MarkStyle.GLASS_SQUIRCLE -> 11.dp
        MarkStyle.VIVID_PILL -> 18.dp
        MarkStyle.MINIMAL_RING -> 18.dp
        MarkStyle.CLASSIC_TILE -> 7.dp
    }

    val isWide = numericSource.length > 2 || trimmed.length > 2
    val fontSize = when {
        trimmed.length >= 4 -> 12.sp
        trimmed.length == 3 -> 13.sp
        else -> 15.sp
    }

    val bgColor = when {
        isForecast -> baseColor.copy(alpha = if (appearance.isDark) 0.16f else 0.10f)
        style == MarkStyle.GLASS_SQUIRCLE -> baseColor.copy(alpha = if (appearance.isDark) 0.22f else 0.14f)
        style == MarkStyle.VIVID_PILL -> baseColor
        style == MarkStyle.MINIMAL_RING -> MaterialTheme.colorScheme.surface
        else -> baseColor.copy(alpha = 0.92f)
    }

    val borderColor = when {
        isAddedHighlight -> MaterialTheme.colorScheme.primary
        isForecast -> Color.Transparent // Dashed Canvas border handles forecast outline
        style == MarkStyle.GLASS_SQUIRCLE -> baseColor.copy(alpha = 0.55f)
        style == MarkStyle.MINIMAL_RING -> baseColor
        else -> Color.Transparent
    }

    val borderWidth = when {
        isAddedHighlight -> 2.dp
        isForecast -> 0.dp
        style == MarkStyle.MINIMAL_RING -> 1.75.dp
        style == MarkStyle.GLASS_SQUIRCLE -> 1.dp
        else -> 0.dp
    }

    val contentColor = when {
        isForecast -> baseColor
        style == MarkStyle.GLASS_SQUIRCLE || style == MarkStyle.MINIMAL_RING -> baseColor
        else -> Color.White
    }

    Box(
        modifier = modifier.alpha(if (isCrossedOut) 0.34f else 1f)
    ) {
        Box(
            modifier = Modifier
                .heightIn(min = sizeDp)
                .widthIn(min = if (isWide) sizeDp + 12.dp else sizeDp)
                .clip(shape)
                .background(bgColor)
                .then(
                    if (isForecast) {
                        Modifier.drawBehind {
                            val strokePx = 1.5.dp.toPx()
                            val inset = strokePx / 2f
                            val radiusPx = cornerPxRadiusDp.toPx()
                            drawRoundRect(
                                color = baseColor.copy(alpha = 0.85f),
                                topLeft = Offset(inset, inset),
                                size = size.copy(
                                    width = (size.width - strokePx).coerceAtLeast(0f),
                                    height = (size.height - strokePx).coerceAtLeast(0f)
                                ),
                                cornerRadius = CornerRadius(radiusPx, radiusPx),
                                style = Stroke(
                                    width = strokePx,
                                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(9f, 6f), 0f)
                                )
                            )
                        }
                    } else if (borderWidth > 0.dp) {
                        Modifier.border(borderWidth, borderColor, shape)
                    } else {
                        Modifier
                    }
                )
                .padding(horizontal = if (isWide) 8.dp else 4.dp, vertical = 4.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = if (isAbsent) "Н" else trimmed.removePrefix("~"),
                color = contentColor,
                fontFamily = PlusJakartaFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = fontSize,
                maxLines = 1,
                textDecoration = if (isCrossedOut) TextDecoration.LineThrough else TextDecoration.None
            )
        }

        if (isNew) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = 2.dp, y = (-2).dp)
                    .size(9.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary)
                    .border(1.5.dp, MaterialTheme.colorScheme.surface, CircleShape)
            )
        }
    }
}
