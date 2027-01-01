package com.pill.island.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pill.island.R
import com.pill.island.ServiceStatus
import com.pill.island.overlay.CameraLocator
import com.pill.island.overlay.PillGeometry
import com.pill.island.settings.PillAdjustment
import com.pill.island.settings.PillSettings
import com.pill.island.settings.SettingsRepository
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private val OFFSET_Y_RANGE = -100..200
private val WIDTH_RANGE = 60..500
private val HEIGHT_RANGE = 50..160

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PositionScreen(repository: SettingsRepository, onBack: () -> Unit) {
    val context = LocalContext.current
    val density = LocalDensity.current.density
    val scope = rememberCoroutineScope()
    val settings by repository.settings.collectAsStateWithLifecycle(PillSettings())
    val overlayRunning by ServiceStatus.overlayRunning.collectAsStateWithLifecycle()
    val hole = remember(context) { CameraLocator.locate(context) }

    LifecycleStartEffect(repository) {
        repository.calibrating.value = true
        onStopOrDispose { repository.calibrating.value = false }
    }

    val adjustment by rememberUpdatedState(settings.adjustment)
    val screenWidth = remember(context) { CameraLocator.screenWidth(context) }
    val bounds = PillGeometry.bounds(hole, adjustment, density, screenWidth)
    val save: (PillAdjustment) -> Unit = { scope.launch { repository.saveAdjustment(it) } }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.position_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            painterResource(R.drawable.ic_back),
                            contentDescription = stringResource(R.string.back),
                        )
                    }
                },
            )
        },
    ) { insets ->
        Column(
            Modifier
                .verticalScroll(rememberScrollState())
                .padding(insets)
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                stringResource(
                    if (overlayRunning) R.string.position_help else R.string.position_no_overlay,
                ),
                style = MaterialTheme.typography.bodyLarge,
            )

            AdjustRow(
                R.string.slider_x, adjustment.offsetX, -hole.centerX..screenWidth - hole.centerX,
                onPreview = { repository.previewAdjustment(adjustment.copy(offsetX = it)) },
                onSave = { save(adjustment.copy(offsetX = it)) },
            )
            AdjustRow(
                R.string.slider_y, adjustment.offsetY, OFFSET_Y_RANGE,
                onPreview = { repository.previewAdjustment(adjustment.copy(offsetY = it)) },
                onSave = { save(adjustment.copy(offsetY = it)) },
            )
            AdjustRow(
                R.string.slider_width, bounds.width, WIDTH_RANGE,
                onPreview = { repository.previewAdjustment(adjustment.copy(width = it)) },
                onSave = { save(adjustment.copy(width = it)) },
            )
            AdjustRow(
                R.string.slider_height, bounds.height, HEIGHT_RANGE,
                onPreview = { repository.previewAdjustment(adjustment.copy(height = it)) },
                onSave = { save(adjustment.copy(height = it)) },
            )

            OutlinedButton(
                onClick = { save(PillAdjustment()) },
                enabled = adjustment != PillAdjustment(),
            ) { Text(stringResource(R.string.reset_position)) }

            Text(
                when {
                    !hole.detected -> stringResource(R.string.camera_missing)
                    !hole.heightKnown -> stringResource(
                        R.string.camera_height_unknown, hole.centerX, hole.diameter,
                    )
                    else -> stringResource(
                        R.string.camera_detected, hole.centerX, hole.centerY, hole.diameter,
                    )
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                stringResource(
                    R.string.pill_bounds, bounds.x, bounds.y, bounds.width, bounds.height,
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** A slider for coarse moves, with buttons either side for single pixels. */
@Composable
private fun AdjustRow(
    @StringRes label: Int,
    value: Int,
    range: IntRange,
    onPreview: (Int) -> Unit,
    onSave: (Int) -> Unit,
) {
    val name = stringResource(label)
    // Written at once, because a tap ends before the new value has come back through the settings.
    var latest by remember { mutableIntStateOf(value) }
    Column {
        Row {
            Text(name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            Text(
                stringResource(R.string.pixels, value),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(
                onClick = { onSave((value - 1).coerceIn(range)) },
                enabled = value > range.first,
            ) {
                Icon(
                    painterResource(R.drawable.ic_minus),
                    contentDescription = stringResource(R.string.decrease, name),
                )
            }
            Slider(
                value = value.toFloat(),
                onValueChange = {
                    latest = it.roundToInt()
                    onPreview(latest)
                },
                onValueChangeFinished = { onSave(latest) },
                valueRange = range.first.toFloat()..range.last.toFloat(),
                modifier = Modifier
                    .weight(1f)
                    .semantics { contentDescription = name },
            )
            IconButton(
                onClick = { onSave((value + 1).coerceIn(range)) },
                enabled = value < range.last,
            ) {
                Icon(
                    painterResource(R.drawable.ic_plus),
                    contentDescription = stringResource(R.string.increase, name),
                )
            }
        }
    }
}
