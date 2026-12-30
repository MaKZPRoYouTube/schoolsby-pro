package by.schoolbypro.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import by.schoolbypro.ui.theme.DarkSelectedSegment
import by.schoolbypro.ui.theme.LocalAppearance
import by.schoolbypro.ui.theme.LocalUiDensity
import by.schoolbypro.ui.theme.withTabularNumerals

// Keep text over a known surface. Increasing the opacity of a white glass layer
// behind white text made dark-mode selections less legible with Reduce Transparency.
@Composable
internal fun Modifier.segmentSelection(shape: Shape): Modifier {
    val appearance = LocalAppearance.current
    val colors = MaterialTheme.colorScheme
    val fill = if (appearance.isDark) DarkSelectedSegment else colors.surface
    val high = appearance.increaseContrast
    return background(fill, shape).border(
        if (high) 2.dp else 1.dp, if (high) colors.onSurface else colors.outline, shape
    )
}

@Composable
internal fun Modifier.navigationSelection(shape: Shape): Modifier {
    val colors = MaterialTheme.colorScheme
    return if (LocalAppearance.current.increaseContrast) {
        background(colors.surface, shape).border(2.dp, colors.primary, shape)
    } else {
        background(colors.primaryContainer, shape)
    }
}

@Composable
internal fun LessonNumber(number: Int?) {
    val minimum = if (LocalUiDensity.current.isCompact) 28.dp else 32.dp
    Box(
        modifier = Modifier.sizeIn(minWidth = minimum, minHeight = minimum)
            .background(MaterialTheme.colorScheme.primaryContainer, CircleShape)
            .padding(3.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = number?.toString() ?: "•",
            style = MaterialTheme.typography.labelMedium.withTabularNumerals(),
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary
        )
    }
}

@Composable
internal fun AdaptivePair(
    modifier: Modifier = Modifier,
    minimumWidth: Dp = 320.dp,
    leading: @Composable () -> Unit,
    trailing: @Composable () -> Unit
) {
    BoxWithConstraints(modifier.fillMaxWidth()) {
        if (maxWidth < minimumWidth * LocalDensity.current.fontScale) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                leading()
                trailing()
            }
        } else {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.weight(1f)) { leading() }
                trailing()
            }
        }
    }
}

// The sliding controls have a shared pointer handler. A second clickable on each
// child would compete with dragging. Keyboard and accessibility act on each slot.
@Composable
internal fun Modifier.focusRing(shape: Shape): Modifier {
    var focused by remember { mutableStateOf(false) }
    val ring = if (focused) Modifier.border(2.dp, MaterialTheme.colorScheme.primary, shape) else Modifier
    return then(ring).onFocusChanged { focused = it.isFocused }
}

@Composable
internal fun Modifier.keyboardButton(shape: Shape, activate: () -> Unit): Modifier =
    focusRing(shape).onKeyEvent { event ->
        when (event.key) {
            Key.Enter, Key.NumPadEnter, Key.Spacebar, Key.DirectionCenter -> {
                if (event.type == KeyEventType.KeyUp) activate()
                true
            }
            else -> false
        }
    }.focusable()

@Composable
internal fun Modifier.adjustableKeys(onStep: (Int) -> Unit): Modifier =
    focusRing(RoundedCornerShape(12.dp)).onKeyEvent { event ->
        val step = when (event.key) {
            Key.DirectionLeft, Key.DirectionDown -> -1
            Key.DirectionRight, Key.DirectionUp -> 1
            Key.MoveHome -> Int.MIN_VALUE
            Key.MoveEnd -> Int.MAX_VALUE
            else -> return@onKeyEvent false
        }
        if (event.type == KeyEventType.KeyDown) onStep(step)
        true
    }.focusable()

@Composable
fun <T> AppleSegmentedControl(
    options: List<T>,
    selected: T,
    onSelect: (T) -> Unit,
    labelProvider: (T) -> String,
    modifier: Modifier = Modifier,
    optionTagProvider: ((T) -> String)? = null,
    compactLabel: ((T) -> String)? = null
) {
    if (options.isEmpty()) return
    val labels = options.map(labelProvider)
    val density = LocalDensity.current
    val measure = rememberTextMeasurer()
    val labelStyle = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold)
    val needed = with(density) {
        labels.maxOf { measure.measure(it, labelStyle, softWrap = false).size.width }.toDp() + 14.dp
    }.coerceAtLeast(48.dp)
    BoxWithConstraints(modifier.fillMaxWidth().selectableGroup()) {
        if (maxWidth >= needed * options.size + 6.dp && with(density) { 16.sp.toDp() } <= 36.dp) {
            SlidingSegments(options, selected, onSelect, labelProvider, optionTagProvider = optionTagProvider)
        } else if (compactLabel != null && maxWidth >= 48.dp * options.size + 6.dp &&
            options.all { with(density) { measure.measure(compactLabel(it), labelStyle).size.width.toDp() + 14.dp } <= (maxWidth - 6.dp) / options.size }) {
            SlidingSegments(options, selected, onSelect, compactLabel, optionTagProvider = optionTagProvider,
                accessibleLabel = labelProvider)
        } else {
            val columns = if (options.size % 2 == 0 && needed * 2 + 10.dp <= maxWidth) 2 else 1
            val shape = RoundedCornerShape(18.dp)
            Column(
                Modifier.clip(shape).background(MaterialTheme.colorScheme.surfaceVariant).padding(4.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                options.indices.chunked(columns).forEach { indices ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        indices.forEach { i ->
                            val option = options[i]
                            val active = option == selected
                            val tile = RoundedCornerShape(14.dp)
                            val tag = optionTagProvider?.invoke(option)
                            Column(
                                Modifier.weight(1f).heightIn(min = 48.dp).clip(tile)
                                    .then(if (active) Modifier.segmentSelection(tile) else Modifier)
                                    .then(if (tag == null) Modifier else Modifier.testTag(tag))
                                    .focusRing(tile).selectable(active, role = Role.Tab) { if (!active) onSelect(option) }
                                    .padding(6.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Text(labels[i], style = labelStyle, textAlign = TextAlign.Center,
                                    color = if (active || LocalAppearance.current.increaseContrast) MaterialTheme.colorScheme.onSurface
                                    else MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
    }
}
