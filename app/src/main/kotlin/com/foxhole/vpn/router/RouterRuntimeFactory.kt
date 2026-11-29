package com.foxhole.vpn.router

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.os.Build
import android.os.PersistableBundle
import android.os.SystemClock
import androidx.core.content.ContextCompat
import com.foxhole.vpn.DefaultVpnController
import com.foxhole.vpn.VpnApplication
import com.foxhole.vpn.VpnImportResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.FileNotFoundException
import java.io.InputStream
import java.security.MessageDigest

internal fun createRouterRuntime(context: Context, controller: DefaultVpnController, scope: CoroutineScope): RouterRuntime {
    val application = context.applicationContext
    val manager = requireNotNull(application.getSystemService(ConnectivityManager::class.java))
    val pairing = EncryptedRouterPairingStore(application)
    val preferences = LocalRouterControlPreferenceStore(application, pairings = pairing)
    val protection = object : RouterSocketProtection {
        override fun protect(socket: java.net.Socket) = controller.services.protectRouterSocket(socket)
        override fun isCurrent(socket: java.net.Socket) = controller.services.isRouterSocketCurrent(socket)
    }
    val access = { requireRouterLocalNetworkAccess(application) }
    val transport = WifiRouterWizardTransport(
        manager,
        socketProtection = protection,
        accessCheck = access,
        nsd = application.getSystemService(android.net.nsd.NsdManager::class.java)
    )
    val provisioner = RouterHttpProvisioner(
        localAddress = { identity ->
            requireNotNull(
                RouterWifiConnection.select(manager, identity.endpoint, protection, access).localAddress.hostAddress
            )
        },
        pairingStore = pairing
    )
    val phone = controller.routerPhone
    val leases = RouterPhoneLeaseKeeper(
        scope,
        phone,
        SystemClock::elapsedRealtime
    ) { routerLocalNetworkAccessGranted(application) }
    val home =
        createHomeAutomation(application, controller, scope, manager, protection, access, pairing, preferences, phone, leases)
    controller.routerLeaseOwner = { home.leaseOwner ?: leases.owner }
    val setup = routerInstallationService(application, manager, protection, access)
    val export = RouterPhoneProfileExport(controller)
    val routerImports = VpnRouterProfileImports(controller, pairing)
    val connectedProfiles = combine(
        controller.state,
        (application as VpnApplication).licenseConsent.state
    ) { _, license ->
        if (license.accepted) controller.routerPhone.connectedProfile() else null
    }.distinctUntilChanged().stateIn(scope, SharingStarted.Eagerly, null)
    val smart = RouterHomeReturnMonitor(
        scope,
        manager,
        pairing,
        preferences,
        connectedProfiles,
        controller.routerPhone::connectedProfile,
        protection,
        access,
        VpnRouterSmartPhone(controller),
        canMonitor = {
            (application as VpnApplication).licenseConsent.state.value.accepted && routerLocalNetworkAccessGranted(application) && routerSmartNotificationsAvailable(application)
        },
        startForeground = { epoch ->
            ContextCompat.startForegroundService(
                application,
                Intent(
                    application,
                    RouterSmartHomeService::class.java
                )
                    .setAction(RouterSmartHomeService.ACTION_START).putExtra(RouterSmartHomeService.EXTRA_EPOCH, epoch)
            )
        },
        stopForeground = { epoch ->
            application.startService(
                Intent(application, RouterSmartHomeService::class.java)
                    .setAction(RouterSmartHomeService.ACTION_STOP).putExtra(RouterSmartHomeService.EXTRA_EPOCH, epoch)
            )
        }
    )
    val wizard = RouterWizardCoordinator(
        transport,
        pairing,
        Build.MODEL.take(
            128
        ).ifBlank { "Android" },
        setup,
        provisioner,
        exportProfile = export::selected,
        importRemoteProfile = controller::importPairedProfile,
        preferenceStore = preferences,
        beforeRouterSelection = home::routerSelectionChanged,
        importAuthenticatedProfile = routerImports::authenticated,
        readonlyInspector = WifiRouterReadonlyInspector.forWifi(manager, protection, access),
        applySmartHome = smart::setEnabled
    )
    val control = RouterControlCoordinator(
        PairedRouterManagementTransport(
            transport,
            manager,
            access,
            pairing,
            controller.routerPhone::connectedProfile
        ),
        pairing,
        preferences,
        provisioner,
        deviceUpdateRelay = RouterDeviceUpdateRelay(RouterDeviceReleaseSource(application.cacheDir)),
        homeAutomationAvailable = home.available,
        applyHomeAutomation = home::setEnabled,
        homeAutomationActive = {
            home.isEnabled
        },
        copyProfile = { value -> copySensitiveProfile(application, value) },
        importProfile = controller::importPairedProfile,
        beforeRouterSelection = home::routerSelectionChanged,
        importAuthenticatedProfile = routerImports::authenticated,
        smartHomeAvailable = true,
        applySmartHome = smart::setEnabled,
        smartHomeActive = { smart.isActive }
    )
    scope.launch { smart.status.collect { status -> control.home.smartMonitoringChanged(status) } }
    val profileProbe = RouterProfileAutoProbe(scope, manager, pairing, preferences, connectedProfiles, access)
    return RouterRuntime(wizard, control, pairing, preferences, home, profileProbe, smart)
}

// Enabled only after firmware handoff and physical foreground-service acceptance.
private const val ROUTER_HOME_ACCEPTED = false

private fun readRouterReleaseAnchor(context: Context): RouterSetupRelease? =
    readQualifiedVpnRouterReleaseAnchor(VPN_ROUTER_QUALIFIED_ANCHOR_SHA256) {
        context.assets.open("router-release-anchor.json")
    }

// Root binds only an actually qualified final router anchor; old assets cannot enable setup.
internal val VPN_ROUTER_QUALIFIED_ANCHOR_SHA256: String? = null

internal fun readQualifiedVpnRouterReleaseAnchor(expected: String?, open: () -> InputStream): RouterSetupRelease? {
    val pin = expected ?: return null
    require(pin.matches(Regex("[a-f0-9]{64}")))
    val bytes = try {
        open().use { input ->
            readReleaseAnchorBytes(input)
        }
    } catch (_: FileNotFoundException) { return null }
    require(
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it.toInt() and 255) } == pin
    )
    val anchor = routerInstallDocument(bytes, 4096)
    require(anchor.keys == setOf("schema", "baseUrl", "manifestSha256") && anchor.installNumber("schema") == 1)
    return GithubRouterSetupRelease(anchor.installText("baseUrl"), anchor.installText("manifestSha256"))
}

private fun readReleaseAnchorBytes(input: java.io.InputStream): ByteArray {
    val buffer = ByteArray(4097)
    var size = 0
    while (size < buffer.size) {
        val read = input.read(buffer, size, buffer.size - size)
        if (read < 0) break
        require(read > 0)
        size += read
    }
    require(size in 1..4096)
    return buffer.copyOf(size)
}

private fun createHomeAutomation(
    application: Context,
    controller: DefaultVpnController,
    scope: CoroutineScope,
    manager: ConnectivityManager,
    protection: RouterSocketProtection,
    access: () -> Unit,
    pairing: EncryptedRouterPairingStore,
    preferences: LocalRouterControlPreferenceStore,
    phone: RouterHomePhoneController,
    leases: RouterPhoneLeaseKeeper,
): RouterHomeAutomationManager =
    RouterHomeAutomationManager(
        available = ROUTER_HOME_ACCEPTED,
        scope,
        phone,
        linkFactory = {
            RouterLiveHomeLink(
                manager,
                WifiRouterWizardTransport(manager, socketProtection = protection, accessCheck = access),
                pairing,
                RouterHttpProvisioner(
                    localAddress = { identity ->
                        requireNotNull(
                            RouterWifiConnection.select(
                                manager,
                                identity.endpoint,
                                protection,
                                access
                            ).localAddress.hostAddress
                        )
                    },
                    pairingStore = pairing
                ),
                protection,
                access,
                phone,
                SystemClock::elapsedRealtime
            )
        },
        elapsedMs = SystemClock::elapsedRealtime,
        userForeground = controller::routerUserIsForeground,
        notificationAccess = { routerHomeNotificationsAvailable(application) },
        localNetworkAccess = { routerLocalNetworkAccessGranted(application) },
        startForeground = { epoch ->
            ContextCompat.startForegroundService(
                application,
                Intent(
                    application,
                    RouterHomeAutomationService::class.java
                ).setAction(RouterHomeAutomationService.ACTION_START)
                    .putExtra(RouterHomeAutomationService.EXTRA_REQUEST_EPOCH, epoch)
            )
        },
        stopForeground = { epoch ->
            application.startService(
                Intent(
                    application,
                    RouterHomeAutomationService::class.java
                )
                    .setAction(
                        RouterHomeAutomationService.ACTION_STOP
                    ).putExtra(RouterHomeAutomationService.EXTRA_REQUEST_EPOCH, epoch)
            )
        },
        persistOff = {
            pairing.read()?.let { saved ->
                try {
                    val old = preferences.read(saved.id)
                    if (old.homeAutodetection) preferences.save(old.copy(homeAutodetection = false))
                } finally { saved.clear() }
            }
        },
        installPreparation = { controller.startDispatcher.routerPreparation = it },
        persistOn = { pairingId ->
            val saved = pairing.read() ?: throw RouterHomePairingChanged()
            try {
                if (saved.id != pairingId) throw RouterHomePairingChanged()
                val old = preferences.read(saved.id)
                if (!old.enabled) unsupportedRouterAction()
                preferences.save(old.copy(homeAutodetection = true))
            } finally { saved.clear() }
        },
        retainedLeases = leases
    )

private suspend fun copySensitiveProfile(application: Context, value: String) {
    withContext(Dispatchers.Main) {
        val clipboard = requireNotNull(application.getSystemService(ClipboardManager::class.java))
        val clip = ClipData.newPlainText("VPN", value)
        if (Build.VERSION.SDK_INT >= 33) {
            clip.description.extras = PersistableBundle().apply { putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true) }
        }
        clipboard.setPrimaryClip(clip)
    }
}

private fun routerInstallationService(application: Context, manager: ConnectivityManager, protection: RouterSocketProtection, access: () -> Unit): RouterSetupService? {
    val release = readRouterReleaseAnchor(application)
    return release?.let {
        WifiRouterSetupService.forWifi(
            manager,
            it,
            protection,
            access,
            deviceBundleProvider = RouterDeviceInstallBundleProvider(application.cacheDir)
        )
    }
}

private suspend fun DefaultVpnController.importPairedProfile(value: String): Boolean {
    val result = importProfiles(value, allowInsecureTls = false)
    return result is VpnImportResult.Success && result.rejected == 0 && result.added + result.updated > 0
}
