package com.pill.island.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.pill.island.R
import com.pill.island.notifications.TestNotification
import kotlin.math.roundToInt

private val TIMEOUT_RANGE = 2f..15f

/** How long notifications stay, and a button to try it. */
@Composable
fun NotificationSection(
    timeoutSeconds: Int,
    /** False until both services run, because nothing would appear. */
    ready: Boolean,
    onTimeoutChange: (Int) -> Unit,
    onPermissionDenied: () -> Unit,
) {
    val context = LocalContext.current
    val permission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted -> if (granted) TestNotification.send(context) else onPermissionDenied() }

    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            // Saved when the finger lifts, so dragging doesn't write to disk.
            var seconds by remember(timeoutSeconds) { mutableFloatStateOf(timeoutSeconds.toFloat()) }
            val name = stringResource(R.string.timeout_title)
            Row {
                Text(
                    name,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                )
                val shown = seconds.roundToInt()
                Text(
                    pluralStringResource(R.plurals.seconds, shown, shown),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            Slider(
                value = seconds,
                onValueChange = { seconds = it },
                onValueChangeFinished = { onTimeoutChange(seconds.roundToInt()) },
                valueRange = TIMEOUT_RANGE,
                modifier = Modifier.semantics { contentDescription = name },
            )
            Text(
                stringResource(if (ready) R.string.test_help else R.string.test_not_ready),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            FilledTonalButton(
                enabled = ready,
                onClick = {
                    val granted = ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.POST_NOTIFICATIONS,
                    ) == PackageManager.PERMISSION_GRANTED
                    if (granted) {
                        TestNotification.send(context)
                    } else {
                        permission.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                },
            ) { Text(stringResource(R.string.test_send)) }
        }
    }
}
