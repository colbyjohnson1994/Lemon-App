package com.cjdesign.lemon

import android.app.Application
import com.cjdesign.lemon.data.AppDatabase
import com.cjdesign.lemon.data.SettingsRepository
import com.cjdesign.lemon.data.VehicleSelectionStore
import com.cjdesign.lemon.net.LemonClient
import com.cjdesign.lemon.net.PageCache
import com.cjdesign.lemon.net.SiteParser
import com.cjdesign.lemon.vm.UpdateCheckScheduler
import com.cjdesign.lemon.vm.UpdateManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Tiny service locator so ViewModels/Activities can share singletons without
 * a heavy DI framework. Everything here is created lazily on first use.
 */
object App {
    lateinit var instance: Application

    val database: AppDatabase by lazy { AppDatabase.getInstance(instance) }
    val settings: SettingsRepository by lazy { SettingsRepository(instance) }
    val vehicleSelection: VehicleSelectionStore by lazy { VehicleSelectionStore(instance) }
    val pageCache: PageCache by lazy { PageCache(instance) }
    val siteParser: SiteParser by lazy { SiteParser() }
    val client: LemonClient by lazy { LemonClient(pageCache, baseUrlProvider = { settings.baseUrl.value }) }
    val updateManager: UpdateManager by lazy { UpdateManager(instance) }
}

class LemonApp : Application() {

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onCreate() {
        super.onCreate()
        App.instance = this
        // Create notification channels up front (download progress + update alerts).
        com.cjdesign.lemon.util.Notifications.ensureChannels(this)
        // Update checks (launch + daily background worker) honor the user's
        // Settings toggle; read it once, then act.
        appScope.launch {
            val autoCheck = App.settings.autoCheckUpdates.first()
            UpdateCheckScheduler.sync(this@LemonApp, autoCheck)
            if (autoCheck) {
                // Politely check GitHub Releases for a newer version once per launch.
                App.updateManager.checkOnLaunch()
            }
        }
    }
}