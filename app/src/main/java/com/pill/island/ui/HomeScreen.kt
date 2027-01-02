package com.pill.island.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pill.island.R
import com.pill.island.ServiceStatus
import com.pill.island.settings.SettingsRepository
import com.pill.island.setup.PhoneInfo
import com.pill.island.setup.SettingsLauncher
import com.pill.island.setup.SetupStatus
import com.pill.island.setup.Xiaomi
import com.pill.island.setup.currentUserId
import kotlinx.coroutines.launch

/** State of one checklist row. STALLED means "on in Settings, but the system isn't running it". */
private enum class Step(@param:StringRes val label: Int) {
    DONE(R.string.status_done),
    NEEDED(R.string.status_needed),
    STALLED(R.string.status_stalled),
}

@Composable
fun HomeScreen(
    repository: SettingsRepository,
    onOpenPosition: () -> Unit,
    onOpenApps: () -> Unit,
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val launcher = remember(context) { SettingsLauncher(context) }

    var status by remember { mutableStateOf(SetupStatus.read(context)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { status = SetupStatus.read(context) }

    // Nothing is drawn until the saved settings are in, so the page doesn't jump as it opens.
    val loaded by repository.settings.collectAsStateWithLifecycle(null)
    val settings = loaded ?: return
    var showSetup by rememberSaveable { mutableStateOf(false) }
    val overlayRunning by ServiceStatus.overlayRunning.collectAsStateWithLifecycle()
    val listenerConnected by ServiceStatus.listenerConnected.collectAsStateWithLifecycle()

    val accessibility = serviceStep(status.accessibility, overlayRunning)
    val notifications = serviceStep(status.notificationAccess, listenerConnected)
    val xiaomi = Xiaomi.isThisPhone
    val autostart = if (settings.autostartConfirmed) Step.DONE else Step.NEEDED
    val locked = if (status.locked ?: settings.lockConfirmed) Step.DONE else Step.NEEDED
    val battery =
        if (status.batteryExempt && (settings.batteryConfirmed || !xiaomi)) Step.DONE
        else Step.NEEDED
    val remaining = (
        listOf(accessibility, notifications, battery) +
            if (xiaomi) listOf(autostart, locked) else emptyList()
        ).count { it != Step.DONE }

    fun report(result: SettingsLauncher.Result, @StringRes fallbackHint: Int) {
        val message = when (result) {
            SettingsLauncher.Result.OPENED -> return
            SettingsLauncher.Result.FELL_BACK -> fallbackHint
            SettingsLauncher.Result.FAILED -> R.string.open_failed
        }
        scope.launch { snackbar.showSnackbar(resources.getString(message)) }
    }

    Scaffold(snackbarHost = { SnackbarHost(snackbar) }) { insets ->
        Column(
            Modifier
                // Keeps scrolled text from running underneath the clock and the pill.
                .padding(top = insets.calculateTopPadding())
                .verticalScroll(rememberScrollState())
                .padding(bottom = insets.calculateBottomPadding())
                .padding(horizontal = 20.dp, vertical = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                stringResource(R.string.app_name),
                style = MaterialTheme.typography.displaySmall,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                when {
                    accessibility == Step.STALLED -> stringResource(R.string.pill_stopped)
                    remaining == 0 -> stringResource(R.string.setup_complete)
                    else -> pluralStringResource(R.plurals.setup_remaining, remaining, remaining)
                },
                style = MaterialTheme.typography.bodyLarge,
                color = if (accessibility == Step.STALLED) MaterialTheme.colorScheme.error
                else MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(4.dp))

            if (remaining == 0) {
                TextButton(
                    onClick = { showSetup = !showSetup },
                    contentPadding = PaddingValues(0.dp),
                ) {
                    Text(
                        stringResource(
                            if (showSetup) R.string.setup_hide else R.string.setup_show,
                        ),
                    )
                }
            }
            if (remaining > 0 || showSetup) {
                if (accessibility == Step.NEEDED || notifications == Step.NEEDED) {
                    RestrictedSettingsCard(onOpenAppInfo = {
                        report(launcher.openAppInfo(), R.string.open_failed)
                    })
                }

                SetupCard(R.string.accessibility_title, R.string.accessibility_body, accessibility) {
                    FilledTonalButton(onClick = {
                        report(launcher.openAccessibility(), R.string.fallback_accessibility)
                    }) { Text(stringResource(R.string.open_accessibility)) }
                }

                SetupCard(R.string.notifications_title, R.string.notifications_body, notifications) {
                    FilledTonalButton(onClick = {
                        report(launcher.openNotificationAccess(), R.string.fallback_notifications)
                    }) { Text(stringResource(R.string.open_notifications)) }
                }

                if (xiaomi) {
                    SetupCard(R.string.autostart_title, R.string.autostart_body, autostart) {
                        FilledTonalButton(onClick = {
                            report(launcher.openAutostart(), R.string.fallback_autostart)
                        }) { Text(stringResource(R.string.open_autostart)) }
                        ConfirmRow(R.string.autostart_confirm, settings.autostartConfirmed) {
                            scope.launch { repository.setAutostartConfirmed(it) }
                        }
                    }

                    SetupCard(R.string.lock_title, R.string.lock_body, locked) {
                        FilledTonalButton(onClick = {
                            report(launcher.openBoostSpeed(), R.string.fallback_lock)
                        }) { Text(stringResource(R.string.open_boost)) }
                        if (status.locked == null) {
                            ConfirmRow(R.string.lock_confirm, settings.lockConfirmed) {
                                scope.launch { repository.setLockConfirmed(it) }
                            }
                        }
                    }
                }

                SetupCard(
                    if (xiaomi) R.string.battery_title else R.string.battery_title_plain,
                    if (xiaomi) R.string.battery_body else R.string.battery_body_plain,
                    battery,
                ) {
                    if (status.batteryExempt) {
                        Text(
                            stringResource(R.string.battery_exempt),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    } else {
                        FilledTonalButton(onClick = {
                            report(launcher.requestBatteryExemption(), R.string.fallback_battery)
                        }) { Text(stringResource(R.string.battery_allow)) }
                    }
                    if (xiaomi) {
                        OutlinedButton(onClick = {
                            report(launcher.openAppInfo(), R.string.open_failed)
                        }) { Text(stringResource(R.string.open_battery)) }
                        ConfirmRow(R.string.battery_confirm, settings.batteryConfirmed) {
                            scope.launch { repository.setBatteryConfirmed(it) }
                        }
                    }
                }
            }

            Text(
                stringResource(R.string.pill_section),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier
                    .padding(top = 16.dp)
                    .semantics { heading() },
            )
            Card(Modifier.fillMaxWidth()) {
                SwitchRow(R.string.show_idle, R.string.show_idle_body, settings.showWhenIdle) {
                    scope.launch { repository.setShowWhenIdle(it) }
                }
                SwitchRow(R.string.show_media, R.string.show_media_body, settings.showMedia) {
                    scope.launch { repository.setShowMedia(it) }
                }
                if (settings.showMedia) {
                    SwitchRow(R.string.smooth_bars, R.string.smooth_bars_body, settings.smoothBars) {
                        scope.launch { repository.setSmoothBars(it) }
                    }
                }
                SwitchRow(R.string.show_charging, R.string.show_charging_body, settings.showCharging) {
                    scope.launch { repository.setShowCharging(it) }
                }
                LinkRow(R.string.apps_title, R.string.apps_body, onOpenApps)
                LinkRow(R.string.position_title, R.string.position_body, onOpenPosition)
                LinkRow(R.string.double_timer, R.string.double_timer_body) {
                    report(launcher.openClockNotifications(), R.string.open_failed)
                }
            }
            NotificationSection(
                timeoutSeconds = settings.timeoutSeconds,
                ready = overlayRunning && listenerConnected,
                onTimeoutChange = { scope.launch { repository.setTimeoutSeconds(it) } },
                onPermissionDenied = {
                    scope.launch {
                        snackbar.showSnackbar(resources.getString(R.string.test_denied))
                    }
                },
            )
            ReportSection(
                describe = {
                    PhoneInfo.describe(context, settings, overlayRunning, listenerConnected)
                },
                onReport = { report(launcher.openReportPage(), R.string.report_failed) },
            )
        }
    }
}

private fun serviceStep(enabled: Boolean, running: Boolean) = when {
    !enabled -> Step.NEEDED
    running -> Step.DONE
    else -> Step.STALLED
}

@Composable
private fun SetupCard(
    @StringRes title: Int,
    @StringRes body: Int,
    step: Step,
    actions: @Composable () -> Unit,
) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    stringResource(title),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                )
                val color = when (step) {
                    Step.DONE -> MaterialTheme.colorScheme.primary
                    Step.NEEDED -> MaterialTheme.colorScheme.onSurfaceVariant
                    Step.STALLED -> MaterialTheme.colorScheme.error
                }
                if (step == Step.DONE) {
                    Icon(
                        painterResource(R.drawable.ic_check),
                        contentDescription = null,
                        tint = color,
                        modifier = Modifier.size(18.dp),
                    )
                }
                Text(
                    stringResource(step.label),
                    style = MaterialTheme.typography.labelLarge,
                    color = color,
                )
            }
            Text(
                stringResource(if (step == Step.STALLED) R.string.stalled_body else body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            actions()
        }
    }
}

@Composable
private fun RestrictedSettingsCard(onOpenAppInfo: () -> Unit) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    Card(
        Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
        ),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                stringResource(R.string.restricted_title),
                style = MaterialTheme.typography.titleMedium,
            )
            if (expanded) {
                Text(
                    stringResource(R.string.restricted_steps),
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    stringResource(R.string.restricted_adb),
                    style = MaterialTheme.typography.bodyMedium,
                )
                SelectionContainer {
                    Text(
                        "adb shell appops set --user ${currentUserId()} " +
                            "${LocalContext.current.packageName} ACCESS_RESTRICTED_SETTINGS allow",
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace,
                    )
                }
                FilledTonalButton(onClick = onOpenAppInfo) {
                    Text(stringResource(R.string.open_app_info))
                }
            }
            TextButton(
                onClick = { expanded = !expanded },
                contentPadding = PaddingValues(0.dp),
            ) {
                Text(
                    stringResource(
                        if (expanded) R.string.restricted_hide else R.string.restricted_show,
                    ),
                )
            }
        }
    }
}

@Composable
private fun ConfirmRow(@StringRes label: Int, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .toggleable(checked, role = Role.Checkbox, onValueChange = onChange)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Checkbox(checked, onCheckedChange = null)
        Text(stringResource(label), style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun SwitchRow(
    @StringRes title: Int,
    @StringRes body: Int,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .toggleable(checked, role = Role.Switch, onValueChange = onChange)
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        TitleAndBody(title, body, Modifier.weight(1f))
        Switch(checked, onCheckedChange = null)
    }
}

@Composable
private fun LinkRow(@StringRes title: Int, @StringRes body: Int, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        TitleAndBody(title, body, Modifier.weight(1f))
        Icon(painterResource(R.drawable.ic_chevron), contentDescription = null)
    }
}

@Composable
private fun TitleAndBody(@StringRes title: Int, @StringRes body: Int, modifier: Modifier) {
    Column(modifier) {
        Text(stringResource(title), style = MaterialTheme.typography.titleMedium)
        Text(
            stringResource(body),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
