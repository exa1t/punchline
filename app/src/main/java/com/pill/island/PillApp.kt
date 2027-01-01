package com.pill.island

import android.app.Application
import android.content.Context
import com.pill.island.island.IslandStateManager
import com.pill.island.settings.SettingsRepository
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch

class PillApp : Application() {
    private val scope = MainScope()

    val settings: SettingsRepository by lazy { SettingsRepository(this) }
    val islandState: IslandStateManager by lazy { IslandStateManager(scope) }

    override fun onCreate() {
        super.onCreate()
        scope.launch {
            settings.settings.collect { islandState.timeoutMillis = it.timeoutSeconds * 1_000L }
        }
    }
}

val Context.pillSettings: SettingsRepository
    get() = (applicationContext as PillApp).settings

val Context.islandState: IslandStateManager
    get() = (applicationContext as PillApp).islandState
