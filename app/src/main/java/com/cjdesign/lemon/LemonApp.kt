package com.cjdesign.lemon

import android.app.Application
import com.cjdesign.lemon.data.AppDatabase
import com.cjdesign.lemon.data.SettingsRepository
import com.cjdesign.lemon.data.VehicleSelectionStore
import com.cjdesign.lemon.net.LemonClient
import com.cjdesign.lemon.net.PageCache
import com.cjdesign.lemon.net.SiteParser
import com.cjdesign.lemon.vm.UpdateManager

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
    override fun onCreate() {
        super.onCreate()
        App.instance = this
        // Create notification channels up front (download progress + update alerts).
        com.cjdesign.lemon.util.Notifications.ensureChannels(this)
        // Politely check GitHub Releases for a newer version once per launch.
        App.updateManager.checkOnLaunch()
    }
}