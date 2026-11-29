package com.foxhole.vpn

import android.app.Application
import com.foxhole.vpn.appupdates.VpnAppUpdateWork
import com.foxhole.vpn.appupdates.VpnAppUpdater
import com.foxhole.vpn.journal.AppJournal
import com.foxhole.vpn.router.createRouterRuntime
import com.foxhole.vpn.widget.startWidgetUpdates
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class VpnApplication : Application() {
    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    internal lateinit var runtimeController: DefaultVpnController
        private set
    val controller: VpnController get() = runtimeController
    internal val licenseConsent by lazy { VpnLicenseConsent(VpnLicenseFileStore(this)) }
    internal val updateNotice by lazy { VpnUpdateNotice(VpnUpdateNoticeFileStore(this)) }
    internal val routerRuntime by lazy { createRouterRuntime(this, runtimeController, applicationScope) }
    internal lateinit var appUpdater: VpnAppUpdater
        private set

    private var checkedOnLaunch = false

    @androidx.annotation.MainThread
    internal fun checkAppUpdateOnLaunch() {
        if (checkedOnLaunch) return
        checkedOnLaunch = true
        applicationScope.launch {
            appUpdater.restore()
            appUpdater.check(manual = false)
        }
    }

    internal suspend fun resumeConnectionAfterUpdate() {
        if (!licenseConsent.state.value.loaded) licenseConsent.load()
        runtimeController.updateReconnect.resume()
    }

    override fun onCreate() {
        super.onCreate()
        runtimeController = DefaultVpnController(this, applicationScope) { licenseConsent.state.value.accepted }
        AppJournal.start(this, applicationScope, runtimeController)
        applicationScope.launch { licenseConsent.load() }
        routerRuntime // Origin-gated one-shot checks also cover a marked profile connected from the widget.
        appUpdater = VpnAppUpdater.create(this)
        applicationScope.launch { appUpdater.restore() }
        VpnAppUpdateWork.schedule(this)
        com.foxhole.vpn.router.RouterUpdateNoticeWorker.schedule(this)
        startWidgetUpdates(this, applicationScope)
        com.foxhole.vpn.runtime.startVpnQuickSettingsTileUpdates(this, applicationScope)
    }
}
