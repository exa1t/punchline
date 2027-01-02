package com.pill.island.setup

import android.content.Context
import android.os.Build
import android.os.Process
import android.provider.Settings

/** The parts of setup that only exist on Xiaomi, Redmi and POCO phones. */
object Xiaomi {
    val isThisPhone: Boolean = Build.MANUFACTURER.equals("Xiaomi", ignoreCase = true)

    /**
     * Whether HyperOS keeps Punchline when recent apps are cleared. Null if the phone won't say: the
     * list isn't a public setting, so it may be missing or unreadable on some versions.
     */
    fun isLocked(context: Context): Boolean? {
        val list = try {
            Settings.System.getString(context.contentResolver, "locked_apps")
        } catch (_: SecurityException) {
            null
        }
        return list?.let { isInLockList(it, Process.myUid() / 100_000, context.packageName) }
    }
}

private val LOCK_LIST_ENTRY = Regex(""""u"\s*:\s*(-?\d+)\s*,\s*"pkgs"\s*:\s*\[([^\]]*)]""")

/** The list looks like `[{"u":0,"pkgs":["com.example"]}]`, with one entry per Android user. */
internal fun isInLockList(list: String, user: Int, packageName: String): Boolean =
    LOCK_LIST_ENTRY.findAll(list).any { entry ->
        entry.groupValues[1] == user.toString() && "\"$packageName\"" in entry.groupValues[2]
    }
