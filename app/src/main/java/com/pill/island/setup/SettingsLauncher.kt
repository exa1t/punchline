package com.pill.island.setup

import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.net.toUri
import com.pill.island.notifications.PillNotificationListener

/** Opens system pages, falling back to Pill's app info page when HyperOS refuses one. */
class SettingsLauncher(private val context: Context) {

    enum class Result { OPENED, FELL_BACK, FAILED }

    private val packageUri = Uri.fromParts("package", context.packageName, null)
    private val appInfo = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, packageUri)

    /** Also the way to HyperOS's battery choice, which has no page of its own that apps can open. */
    fun openAppInfo(): Result = if (tryStart(appInfo)) Result.OPENED else Result.FAILED

    fun openNotificationAccess(): Result = open(
        Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS).putExtra(
            Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME,
            ComponentName(context, PillNotificationListener::class.java).flattenToString(),
        ),
        Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS),
    )

    fun openAccessibility(): Result = open(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))

    fun openAutostart(): Result = open(
        Intent().setClassName(
            "com.miui.securitycenter",
            "com.miui.permcenter.autostart.AutoStartManagementActivity",
        ),
        Intent("miui.intent.action.OP_AUTO_START").addCategory(Intent.CATEGORY_DEFAULT),
    )

    /** HyperOS keeps its list of locked apps behind this page. The list itself can't be opened. */
    fun openBoostSpeed(): Result = open(
        Intent().setClassName(
            "com.miui.securitycenter",
            "com.miui.optimizemanage.OptimizemanageMainActivity",
        ),
        Intent("miui.intent.action.OPTIMIZE_MANAGE"),
    )

    /** Android's own exemption dialog. Play Store rules restrict it, which doesn't apply here. */
    @SuppressLint("BatteryLife")
    fun requestBatteryExemption(): Result = open(
        Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, packageUri),
        Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS),
    )

    /** Where HyperOS's own status bar timer is turned off. */
    fun openClockNotifications(): Result = open(
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, "com.android.deskclock"),
    )

    /** Opens the browser. The app itself has no internet access. */
    fun openReportPage(): Result =
        if (tryStart(Intent(Intent.ACTION_VIEW, REPORT_URL.toUri()))) Result.OPENED
        else Result.FELL_BACK

    private fun open(vararg candidates: Intent): Result = when {
        candidates.any(::tryStart) -> Result.OPENED
        tryStart(appInfo) -> Result.FELL_BACK
        else -> Result.FAILED
    }

    private fun tryStart(intent: Intent): Boolean = try {
        context.startActivity(intent)
        true
    } catch (_: ActivityNotFoundException) {
        false
    } catch (_: SecurityException) {
        // Xiaomi keeps some of these pages private on some versions.
        false
    }

    private companion object {
        const val REPORT_URL = "https://github.com/exa1t/punchline/issues/new/choose"
    }
}
