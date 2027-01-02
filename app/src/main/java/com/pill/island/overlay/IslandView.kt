package com.pill.island.overlay

import android.text.format.DateUtils
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.dismiss
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.pill.island.R
import com.pill.island.island.IslandAction
import com.pill.island.island.IslandCharge
import com.pill.island.island.IslandClock
import com.pill.island.island.IslandItem
import com.pill.island.island.IslandKind
import com.pill.island.island.IslandMedia
import com.pill.island.island.IslandState
import kotlinx.coroutines.delay
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin

/** What the pill asks of its window and of the outside world. */
interface IslandHost {
    /** Called once before the pill changes size. Returns true to jump there without animating. */
    fun onTransitionStart(from: IntSize, to: IntSize): Boolean

    /** Called once after the pill has come to rest. */
    fun onSettled(size: IntSize)

    fun onOpen(item: IslandItem)
    fun onAction(item: IslandItem, action: IslandAction)
    fun onExpand()
    fun onDismiss()
}

private val SizeSpring = spring(
    dampingRatio = 0.78f,
    stiffness = 420f,
    visibilityThreshold = IntSize(1, 1),
)
private val CalibrationColor = Color(0xFFFFC857)
private val ExpandedCorner = 30.dp
private val SecondaryText = Color(0xFFB4B4BC)
private val ButtonColor = Color(0xFF2A2A30)
private val AcceptColor = Color(0xFF1F8A43)
private val RejectColor = Color(0xFFC4352B)
private val ChargeColor = Color(0xFF5BD778)

/** True when the user chose smoother music bars. */
val LocalSmoothBars = staticCompositionLocalOf { false }

@Composable
fun Island(state: IslandState, metrics: IslandMetrics, calibrating: Boolean, host: IslandHost) {
    val active = state as? IslandState.Active
    var expandedHeight by remember(active?.item?.key) { mutableIntStateOf(0) }
    // Starts afresh in each orientation, since the pill is in a different place.
    val size = remember(metrics.landscape) {
        Animatable(metrics.rest, IntSize.VectorConverter, IntSize(1, 1))
    }

    val target = metrics.targetSize(state, expandedHeight)
    // Also runs when two states happen to share a size, because their touch handling differs.
    LaunchedEffect(size, target, active != null) {
        if (target == null) return@LaunchedEffect
        if (size.value != target) {
            if (host.onTransitionStart(size.value, target)) {
                size.snapTo(target)
            } else {
                // Enlarging the window costs a few frames. Let them pass before moving, or the
                // spring would jump ahead by that much.
                repeat(2) { withFrameNanos { } }
                size.animateTo(target, SizeSpring)
            }
        }
        host.onSettled(target)
    }

    val corner = with(LocalDensity.current) { ExpandedCorner.toPx() }
    val color = if (calibrating && active == null) CalibrationColor else Color.Black

    Box(
        Modifier
            .fillMaxSize()
            // Only the outline moves while animating: no recomposition, layout or redrawing.
            .graphicsLayer {
                val left = metrics.offsetInWindow(this.size.width.roundToInt(), size.value.width)
                shape = PillShape(left, size.value, corner)
                clip = true
            }
            .drawBehind { drawRect(color) },
    ) {
        AnimatedContent(
            targetState = active,
            contentKey = { it?.run { item.key to expanded } },
            transitionSpec = {
                fadeIn(tween(160, delayMillis = 70)) togetherWith fadeOut(tween(90)) using null
            },
            modifier = Modifier.fillMaxSize(),
            label = "pill content",
        ) { shown ->
            if (shown != null) {
                ActiveContent(shown, metrics, host) { expandedHeight = it }
            }
        }
    }
}

/**
 * The pill's outline at the top of the window. Fully rounded ends while small, a fixed
 * corner once it is tall.
 */
private class PillShape(
    private val left: Int,
    private val pill: IntSize,
    private val maxCorner: Float,
) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        val width = pill.width.toFloat()
        val height = pill.height.toFloat()
        val left = left.toFloat()
        val radius = minOf(height / 2, width / 2, maxCorner)
        return Outline.Rounded(
            RoundRect(left, 0f, left + width, height, CornerRadius(radius)),
        )
    }
}

@Composable
private fun ActiveContent(
    state: IslandState.Active,
    metrics: IslandMetrics,
    host: IslandHost,
    onExpandedHeight: (Int) -> Unit,
) {
    val item = state.item
    val density = LocalDensity.current
    val width = if (state.expanded) metrics.expandedWidth else metrics.compactWidth(item.kind)
    val widthDp = with(density) { width.toDp() }

    Column(
        Modifier
            // Each view keeps its own final size and place, so text doesn't reflow as the pill grows.
            .layout { measurable, window ->
                val content = measurable.measure(Constraints())
                layout(window.maxWidth, window.maxHeight) {
                    content.place(metrics.offsetInWindow(window.maxWidth, width), 0)
                }
            }
            .requiredWidth(widthDp)
            .then(
                if (state.expanded) Modifier.onSizeChanged { onExpandedHeight(it.height) }
                else Modifier,
            )
            .pillGestures(state, host),
    ) {
        TopRow(state, metrics)
        if (state.expanded) Details(item, host)
    }
}

/** The row beside the camera: icon on the left, short info on the right, nothing between them. */
@Composable
private fun TopRow(state: IslandState.Active, metrics: IslandMetrics) {
    val item = state.item
    val density = LocalDensity.current
    val rowHeight = with(density) { metrics.rowHeight.toDp() }
    val width = if (state.expanded) metrics.expandedWidth else metrics.compactWidth(item.kind)
    val layout = metrics.topRow(width)
    fun dp(pixels: Int) = with(density) { pixels.toDp() }
    val split = layout.gap > 0
    val edge = if (state.expanded) 18.dp else 8.dp

    Row(
        Modifier
            .fillMaxWidth()
            .requiredHeight(rowHeight)
            .padding(start = dp(layout.start), end = dp(layout.end)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            // A fixed width keeps the gap on the camera. On one side only, the text gets the room.
            when {
                split -> Modifier.width(dp(layout.leading))
                state.expanded -> Modifier.weight(1f)
                else -> Modifier
            }.padding(start = if (layout.start > 0) 0.dp else edge),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            LeadingIcon(item, state.expanded)
            if (state.expanded) PillText(item.appName, SecondaryText)
        }
        Spacer(Modifier.width(if (split) dp(layout.gap) else 8.dp))
        Box(
            Modifier.weight(1f).padding(end = if (layout.end > 0) 0.dp else edge + 4.dp),
            Alignment.CenterEnd,
        ) {
            when {
                item.clock != null -> ClockText(item.clock)
                item.media != null -> PlayingIcon(item.media)
                item.charge != null -> if (!state.expanded) {
                    // "100%" is too wide beside the camera.
                    PillText(
                        if (item.charge.full) stringResource(R.string.full_short) else item.title,
                        ChargeColor,
                    )
                }
                !state.expanded -> PillText(item.shortText(), Color.White, TextAlign.End)
            }
        }
    }
}

/** The artwork for music while small, otherwise the app's icon. */
@Composable
private fun LeadingIcon(item: IslandItem, expanded: Boolean) {
    val description = if (expanded) null else item.appName
    val artwork = item.media?.artwork?.takeIf { !expanded }
    when {
        item.charge != null -> Icon(
            painterResource(R.drawable.ic_bolt),
            contentDescription = description,
            tint = ChargeColor,
            modifier = Modifier.size(20.dp),
        )
        artwork != null -> Image(
            artwork,
            contentDescription = description,
            contentScale = ContentScale.Crop,
            modifier = Modifier.size(21.dp).clip(RoundedCornerShape(6.dp)),
        )
        item.icon != null -> Image(
            item.icon,
            contentDescription = description,
            modifier = Modifier.size(20.dp),
        )
    }
}

/** Moving bars while playing, a pause sign otherwise. */
@Composable
private fun PlayingIcon(media: IslandMedia) {
    if (media.playing) {
        PlayingBars()
    } else {
        Icon(
            painterResource(R.drawable.ic_pause),
            contentDescription = stringResource(R.string.media_paused),
            tint = Color.White,
            modifier = Modifier.size(18.dp),
        )
    }
}

/**
 * Decoration only: it doesn't listen to the music. It normally runs at a few frames a second and
 * only redraws itself, because it is on screen for as long as music plays. It stops when the pill is
 * hidden, the screen is off or animations are turned off in Android's settings.
 */
@Composable
private fun PlayingBars() {
    val description = stringResource(R.string.media_playing)
    val smooth = LocalSmoothBars.current
    val seconds = remember { mutableFloatStateOf(0f) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle, smooth) {
        if (coroutineContext[MotionDurationScale]?.scaleFactor == 0f) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                val step = if (smooth) SMOOTH_BAR_STEP_MILLIS else BAR_STEP_MILLIS
                delay(step)
                seconds.floatValue += step / 1_000f * if (smooth) SMOOTH_BAR_SPEED else 1f
            }
        }
    }
    Canvas(Modifier.size(18.dp).semantics { contentDescription = description }) {
        val barWidth = size.width / (BARS * 2 - 1)
        repeat(BARS) { bar ->
            val height = size.height * barLevel(bar, seconds.floatValue)
            drawRoundRect(
                Color.White,
                topLeft = Offset(bar * 2 * barWidth, (size.height - height) / 2),
                size = Size(barWidth, height),
                cornerRadius = CornerRadius(barWidth / 2),
            )
        }
    }
}

/** Two waves of unrelated speed per bar, so the pattern doesn't visibly repeat. Stays in 0.2..1. */
internal fun barLevel(bar: Int, seconds: Float): Float {
    val wave = sin(seconds * (6.1f + bar * 1.3f) + bar * 1.9f) + sin(seconds * (3.7f - bar * 0.4f) + bar)
    return 0.6f + 0.2f * wave
}

private const val BARS = 4
private const val BAR_STEP_MILLIS = 125L
private const val SMOOTH_BAR_STEP_MILLIS = 33L
private const val SMOOTH_BAR_SPEED = 1.5f

@Composable
private fun MediaDetails(item: IslandItem, media: IslandMedia) {
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        val artwork = media.artwork ?: item.icon
        if (artwork != null) {
            Image(
                artwork,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(60.dp).clip(RoundedCornerShape(12.dp)),
            )
        }
        Column(Modifier.weight(1f)) {
            DetailTitle(item.title.ifEmpty { item.appName }, maxLines = 1)
            if (item.text.isNotEmpty()) DetailText(item.text, maxLines = 1)
        }
    }
    Row(
        Modifier.fillMaxWidth().padding(top = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MediaButton(R.drawable.ic_previous, R.string.media_previous, media.canSkipBack) {
            media.send(IslandMedia.Command.PREVIOUS)
        }
        MediaButton(
            if (media.playing) R.drawable.ic_pause else R.drawable.ic_play,
            if (media.playing) R.string.media_pause else R.string.media_play,
            enabled = true,
            filled = true,
        ) { media.send(IslandMedia.Command.PLAY_PAUSE) }
        MediaButton(R.drawable.ic_next, R.string.media_next, media.canSkipForward) {
            media.send(IslandMedia.Command.NEXT)
        }
    }
    if (media.extras.isNotEmpty()) {
        Row(
            Modifier.fillMaxWidth().padding(top = 2.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            media.extras.forEach { extra ->
                Box(
                    Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .clickable(role = Role.Button, onClick = extra.run),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        extra.icon,
                        contentDescription = extra.label,
                        tint = Color.White,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun MediaButton(
    @DrawableRes icon: Int,
    @StringRes label: Int,
    enabled: Boolean,
    filled: Boolean = false,
    onClick: () -> Unit,
) {
    Box(
        Modifier
            .size(52.dp)
            .clip(CircleShape)
            .background(if (filled) Color.White else Color.Transparent)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painterResource(icon),
            contentDescription = stringResource(label),
            tint = when {
                filled -> Color.Black
                enabled -> Color.White
                else -> Color.White.copy(alpha = 0.3f)
            },
            modifier = Modifier.size(30.dp),
        )
    }
}

@Composable
private fun ChargeDetails(item: IslandItem, charge: IslandCharge) {
    DetailTitle(item.title, maxLines = 1)
    if (item.text.isNotEmpty()) DetailText(item.text, maxLines = 1)
    Box(
        Modifier
            .fillMaxWidth()
            .padding(top = 8.dp)
            .height(8.dp)
            .clip(CircleShape)
            .background(ButtonColor),
    ) {
        Box(
            Modifier
                .fillMaxWidth(charge.percent / 100f)
                .height(8.dp)
                .background(ChargeColor, CircleShape),
        )
    }
}

@Composable
private fun DetailTitle(text: String, maxLines: Int) {
    Text(
        text,
        color = Color.White,
        fontSize = 17.sp,
        lineHeight = 22.sp,
        fontWeight = FontWeight.SemiBold,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
private fun DetailText(text: String, maxLines: Int) {
    Text(
        text,
        color = SecondaryText,
        fontSize = 15.sp,
        lineHeight = 20.sp,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
private fun IslandItem.shortText(): String = when {
    kind == IslandKind.CALL -> stringResource(R.string.call_short)
    title.isNotEmpty() -> title
    text.isNotEmpty() -> text
    else -> appName
}

@Composable
private fun PillText(text: String, color: Color, align: TextAlign = TextAlign.Start) {
    Text(
        text,
        color = color,
        fontSize = 13.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.Medium,
        textAlign = align,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

/** Ticks once a second, and only while the pill is on screen. */
@Composable
private fun ClockText(clock: IslandClock) {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(clock, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                now = System.currentTimeMillis()
                // Wake just after the displayed second changes.
                val sinceTick = Math.floorMod(now - clock.time, 1_000L)
                delay(if (clock.countsDown) 1_000L - sinceTick else 1_001L - sinceTick)
            }
        }
    }
    val elapsed = if (clock.countsDown) clock.time - now + 999 else now - clock.time
    Text(
        DateUtils.formatElapsedTime(max(0L, elapsed / 1_000)),
        color = Color.White,
        fontSize = 14.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.Medium,
        maxLines = 1,
        // Same-width digits, so the time doesn't wobble.
        style = TextStyle(fontFeatureSettings = "tnum"),
    )
}

@Composable
private fun Details(item: IslandItem, host: IslandHost) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 18.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        when {
            item.media != null -> MediaDetails(item, item.media)
            item.charge != null -> ChargeDetails(item, item.charge)
            else -> {
                if (item.title.isNotEmpty()) DetailTitle(item.title, maxLines = 2)
                if (item.text.isNotEmpty()) DetailText(item.text, maxLines = 5)
            }
        }
        if (item.actions.isNotEmpty()) {
            Row(
                Modifier.fillMaxWidth().padding(top = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item.actions.forEach { action ->
                    ActionButton(action, Modifier.weight(1f)) { host.onAction(item, action) }
                }
            }
        }
    }
}

@Composable
private fun ActionButton(action: IslandAction, modifier: Modifier, onClick: () -> Unit) {
    val color = when (action.style) {
        IslandAction.Style.NORMAL -> ButtonColor
        IslandAction.Style.ACCEPT -> AcceptColor
        IslandAction.Style.REJECT -> RejectColor
    }
    Box(
        modifier
            .heightIn(min = 48.dp)
            .clip(CircleShape)
            .background(color)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        PillText(action.label, Color.White, TextAlign.Center)
    }
}

/** Tap opens, long press expands, and a swipe in any direction puts the pill away. */
@Composable
private fun Modifier.pillGestures(state: IslandState.Active, host: IslandHost): Modifier {
    val current by rememberUpdatedState(state)
    val haptics = LocalHapticFeedback.current
    val openLabel = stringResource(R.string.gesture_open)
    val expandLabel = stringResource(R.string.gesture_expand)
    return this
        .semantics(mergeDescendants = !state.expanded) {
            onClick(openLabel) { host.onOpen(current.item); true }
            if (!state.expanded) onLongClick(expandLabel) { host.onExpand(); true }
            dismiss { host.onDismiss(); true }
        }
        .pointerInput(host) {
            detectTapGestures(
                onTap = { host.onOpen(current.item) },
                onLongPress = {
                    if (!current.expanded) {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        host.onExpand()
                    }
                },
            )
        }
        .pointerInput(host) {
            val threshold = SwipeDistance.toPx()
            var travelled = Offset.Zero
            var done = false
            detectDragGestures(
                onDragStart = {
                    travelled = Offset.Zero
                    done = false
                },
            ) { change, amount ->
                change.consume()
                travelled += amount
                if (!done && travelled.getDistance() > threshold) {
                    done = true
                    host.onDismiss()
                }
            }
        }
}

private val SwipeDistance = 20.dp
