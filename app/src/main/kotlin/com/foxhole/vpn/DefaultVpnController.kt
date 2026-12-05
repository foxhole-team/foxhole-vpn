package com.foxhole.vpn

import android.content.Context
import android.net.VpnService
import com.foxhole.core.runtime.FoxholeNativeEngine
import com.foxhole.vpn.engine.AndroidEngineDriver
import com.foxhole.vpn.engine.EngineFailure
import com.foxhole.vpn.engine.EnginePhase
import com.foxhole.vpn.engine.EngineSnapshot
import com.foxhole.vpn.engine.VpnRuntimeOwner
import com.foxhole.vpn.profile.VpnProfile
import com.foxhole.vpn.refresh.ConnectionDataRefreshCoordinator
import com.foxhole.vpn.refresh.ForegroundIpRefresh
import com.foxhole.vpn.refresh.SubscriptionRefreshCoordinator
import com.foxhole.vpn.refresh.SubscriptionRefreshRun
import com.foxhole.vpn.refresh.VpnRefreshWork
import com.foxhole.vpn.refresh.subscriptionRefreshTargets
import com.foxhole.vpn.router.RouterPhoneSession
import com.foxhole.vpn.router.routerAutomaticLeaseProtected
import com.foxhole.vpn.router.routerAutomaticPreparedLeaseProtected
import com.foxhole.vpn.router.routerAutomaticProfilesProtected
import com.foxhole.vpn.storage.DevicePlaceCacheWriter
import com.foxhole.vpn.storage.ProfileStoreState
import com.foxhole.vpn.storage.StoredDevicePlace
import com.foxhole.vpn.updates.VpnDataUpdater
import com.foxhole.vpn.widget.WidgetHomeRefreshWork
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

internal class DefaultVpnController(
    private val context: Context,
    private val scope: CoroutineScope,
    private val licenseAccepted: () -> Boolean,
) : VpnController {
    private val mutable = MutableStateFlow(VpnUiState())
    override val state: StateFlow<VpnUiState> = mutable
    private val settingsMutable = MutableStateFlow(VpnSettings())
    override val settings: StateFlow<VpnSettings> = settingsMutable

    private val ready = CompletableDeferred<Unit>()
    private val profileStore = VpnProfileStorage(context)
    private val storage = profileStore.encrypted
    private val profileTransfers = VpnProfileTransfers { protectRunningProfile, change ->
        persist(protectRunningProfile = protectRunningProfile, transform = change)
    }
    private val mutations = profileStore.mutations
    private val commands = ConnectionCommandFence()

    @Volatile internal var routerLeaseOwner: (() -> RouterPhoneSession?)? = null

    private val connectionCues = ConnectionCueClaims()
    private val dnsFallbackNotices = ConnectionCueClaims()
    internal val services: VpnServiceOwnership = VpnServiceOwnership(
        context, scope, commands, awaitReady = ::awaitReady, disconnect = ::disconnect, admittedProfile = ::admittedServiceProfile,
        createDriver = { service ->
            AndroidEngineDriver(
                service,
                applicationScope = { settings.value.appRouting.applicationScope(context.packageName) },
                routingPolicy = { settings.value.appRouting.enginePolicy(context.packageName) },
                startAuthority = smartStarts::frameCurrent,
                onStartEstablished = smartStarts::frameEstablished,
            ) { profile -> smartStarts.configuration(profile, service.latestCommandTicket) }
        },
        onAccepted = { awaitingRuntimeTicket = it },
        rejectForeground = { failPendingStart(it, R.string.vpn_error_connection_failed, stopExisting = false) },
        onPermissionRevoked = { updateReconnect.clearForManualAction() }, smartTicket = { smartStarts.ticket },
        onManualAction = { smartStarts.manualAction() }, stopRuntime = ::stopRuntime,
    )
    private val runtime: VpnRuntimeOwner = services.runtime
    internal val smartStarts = VpnRouterSmartStarts(context, commands, state, runtime.state, {
        stored.selectedProfileId
    }, ::pendingRuntimeStart)
    internal val updateReconnect: VpnUpdateReconnect = VpnUpdateReconnect(
        context, commands, state, runtime.state, storeSnapshot = { stored }, healthy = { !storageFailed && !profileStoreFault },
        licenseAccepted = licenseAccepted, awaitReady = ::awaitReady, pendingRuntimeStart = ::pendingRuntimeStart,
        showMessage = ::showMessage, connectSelected = ::connectSelected,
    )
    internal val startDispatcher: VpnStartDispatcher = VpnStartDispatcher(
        context, scope, commands, profileStore, state, services, smartStarts, licenseAccepted, ::failPendingStart,
    )
    private val devicePlaceCache = DevicePlaceCacheWriter(scope, { ready.await() }, ::saveCachedDevicePlace)
    private val deviceLocation = DeviceNetworkLocationTracker(context, scope, devicePlaceCache::confirmedHome)
    internal val widgetHome = VpnWidgetHomeUpdater(
        context, state, runtime.state, commands, mutations, deviceLocation, ::awaitReady, ::pendingRuntimeStart,
        healthy = { !storageFailed && !profileStoreFault }, foreground = { locationForeground },
        latestPlace = { stored.lastKnownDevicePlace },
        writePlace = { transform ->
            storage.update { it.copy(lastKnownDevicePlace = transform(it.lastKnownDevicePlace)) }
                .also(profileStore::remember).lastKnownDevicePlace
        },
    )
    internal val routerPhone = VpnRouterPhoneController(
        context, commands, state, runtime.state, smartStarts, storeSnapshot = { stored },
        healthy = {
            !storageFailed && !profileStoreFault
        }, awaitReady = ::awaitReady, pendingRuntimeStart = ::pendingRuntimeStart,
        licenseAccepted = licenseAccepted, connectSelected = ::connectSelected, disconnect = ::disconnect,
        requestStartNow = startDispatcher::startNow, pauseTunnel = {
            pendingUiFailure = null
            awaitingRuntimeTicket = null
            stopRuntime()
        }, publishPendingStart = {
            pendingUiFailure = null
            awaitingRuntimeTicket = null
            deviceLocation.setTunnelActive(true)
            mutable.update {
                it.copy(
                    phase = VpnPhase.CONNECTING,
                    hasPendingStart = true,
                    canRestartDuringStop = false,
                    location = null,
                    message = null
                )
            }
        },
    )
    private val visibleActivities = mutableSetOf<MainActivity>()
    internal val dataUpdater = VpnDataUpdater(
        File(context.noBackupFilesDir, "connection-data"),
        BuildConfig.VERSION_NAME,
        { document ->
            try {
                FoxholeNativeEngine.nativeInstallTlsFingerprintTables(document)
            } catch (_: LinkageError) { FoxholeNativeEngine.TLS_FINGERPRINT_TABLES_UNREADABLE }
        },
        { try { FoxholeNativeEngine.nativeClearTlsFingerprintTables() } catch (_: LinkageError) { } },
    )
    private val persistence: VpnProfilePersistence = VpnProfilePersistence(
        profileStore,
        commands,
        ::captureProfileMutationOwner,
        ::recordProfileStoreFault,
        ::publishProfileMutation,
    )
    private val routingChanges =
        VpnAppRoutingUpdates(
            context,
            profileStore,
            commands,
            runtime,
            ::awaitReady,
            ::captureProfileMutationOwner,
            ::recordProfileStoreFault,
            ::publish
        )
    private val library: VpnProfileLibrary = VpnProfileLibrary(
        profileStore, profileTransfers, commands, state, runtime.state, ::awaitReady, smartStarts::manualAction, ::pendingRuntimeStart,
        persist = { change -> persist(transform = change) }, recordProfileStoreFault = ::recordProfileStoreFault,
        publish = ::publish, message = ::message, showMessage = ::showMessage,
    )
    private val protocolChoices =
        VpnProtocolChoices(storage, ::recordProfileStoreFault) { showMessage(R.string.vpn_error_profile_invalid) }
    private val profileSwitches: VpnProfileSwitches = VpnProfileSwitches(
        scope, profileStore, commands, mutable, runtime.state, smartStarts, startDispatcher, protocolChoices, persistence,
        ::awaitReady, ::pendingRuntimeStart, ::publish, clearFailure = { pendingUiFailure = null },
        rejectStart = { failPendingStart(it, R.string.vpn_error_secure_storage) },
        storageError = { showMessage(R.string.vpn_error_secure_storage) },
    )
    private val automaticRefreshStore = VpnAutomaticRefreshStore(
        mutations, commands, storage, runtime.state, snapshot = { stored },
        healthy = { !storageFailed && !profileStoreFault }, captureProfileMutationOwner = ::captureProfileMutationOwner,
        automaticProfilesProtected = ::automaticProfilesProtected, recordProfileStoreFault = ::recordProfileStoreFault,
        publish = ::publish,
    )
    private val connectionDataRefresh = ConnectionDataRefreshCoordinator(
        scope = scope,
        foregroundLock = visibleActivities,
        awaitReady = ::awaitReady,
        storageAvailable = { !storageFailed && !profileStoreFault },
        settings = { stored.settings },
        attempt = { stored.automaticRefresh.connectionData },
        updater = dataUpdater,
        recordAttempt = automaticRefreshStore::recordConnectionDataAttempt,
    )
    private val subscriptionRefresh = SubscriptionRefreshCoordinator(
        scope = scope,
        foregroundLock = visibleActivities,
        awaitReady = ::awaitReady,
        storageAvailable = { !storageFailed && !profileStoreFault },
        settings = { stored.settings },
        attempts = { stored.automaticRefresh.subscriptions },
        targets = { subscriptionRefreshTargets(stored) },
        currentGeneration = commands::currentGeneration,
        profilesProtected = ::automaticProfilesProtected,
        load = profileTransfers::loadAutomatic,
        commit = automaticRefreshStore::commitAutomaticSubscription,
        recordAttempt = automaticRefreshStore::recordSubscriptionAttempt,
    )
    private val refreshWork = VpnRefreshWork(context)
    private val ipRefresh = ForegroundIpRefresh(scope, ::refreshForegroundIp)
    internal val automaticSubscriptionState: StateFlow<SubscriptionRefreshRun> = subscriptionRefresh.state

    private val stored get() = profileStore.snapshot

    private val storageFailed get() = profileStore.loadFailed

    private val profileStoreFault get() = profileStore.mutationFailed

    @Volatile private var locationStoreReady = false

    @Volatile private var locationForeground = false
    private var pendingUiFailure: PendingRuntimeUiFailure? = null

    // Service dispatch precedes the actor's first snapshot for this ticket.
    private var awaitingRuntimeTicket: Long? = null

    init {
        scope.launch {
            var previouslyActive = false
            mutable.map { it.canDisconnect || it.isConnected }.distinctUntilChanged()
                .collect { active ->
                    deviceLocation.setTunnelActive(active)
                    if (previouslyActive && !active) WidgetHomeRefreshWork.request(context)
                    previouslyActive = active
                }
        }
        scope.launch {
            deviceLocation.state.collect { location -> mutable.update { it.copy(deviceLocation = location) } }
        }
        scope.launch {
            var lastDiagnostic: String? = null
            runtime.state.collect { incoming ->
                val diagnostic = incoming.validationFailureCode
                if (diagnostic != null && diagnostic != lastDiagnostic) {
                    android.util.Log.w("FoxHoleVpn", "VPN validation failed: $diagnostic")
                }
                lastDiagnostic = diagnostic
                synchronized(commands) {
                    val snapshot = runtime.state.value
                    mutable.update { current ->
                        if (storageFailed) {
                            current
                        } else {
                            projectVpnRuntime(
                                current,
                                snapshot,
                                commands.currentGeneration(),
                                pendingRuntimeStart(snapshot),
                                pendingUiFailure,
                                message(R.string.vpn_error_secure_storage).takeIf { profileStoreFault },
                                { message(errorResource(it)) },
                                ::message,
                            )
                        }
                    }
                }
            }
        }
        scope.launch {
            try {
                val expiryOwner = storage.startupExpiryOwnerKey()
                mutable.update { if (it.isReady) it else it.copy(startupExpiryOwnerKey = expiryOwner) }
                dataUpdater.restore()
                val value = storage.read()
                value.lastKnownDevicePlace?.restore()?.location?.let(deviceLocation::restoreCached)
                publish(value)
                synchronized(visibleActivities) {
                    locationStoreReady = true
                    deviceLocation.setForeground(visibleActivities.isNotEmpty())
                }
            } catch (cancelled: CancellationException) { throw cancelled } catch (_: Exception) {
                profileStore.markLoadFailed()
                mutable.value = VpnUiState(isReady = true, phase = VpnPhase.ERROR, message = message(R.string.vpn_error_secure_storage))
            } finally { ready.complete(Unit) }
        }
    }

    override suspend fun awaitReady() { ready.await() }

    private suspend fun saveCachedDevicePlace(place: StoredDevicePlace) = mutations.withLock {
        if (storageFailed || profileStoreFault || stored.lastKnownDevicePlace == place) return@withLock
        profileStore.remember(storage.update { it.copy(lastKnownDevicePlace = place) })
    }

    override fun connectSelected() = synchronized(commands) {
        if (!licenseAccepted()) {
            showMessage(R.string.vpn_license_required)
            return@synchronized
        }
        smartStarts.manualAction()
        val current = state.value
        val stopping = current.phase == VpnPhase.STOPPING && current.canRestartDuringStop && current.message == null &&
            !current.hasPendingStart && !commands.hasPendingStart()
        if (!current.isReady || storageFailed || profileStoreFault) return@synchronized
        if (current.isConnected || current.canDisconnect && !stopping) return@synchronized
        val selected = current.selectedProfileId
        if (selected == null) {
            showMessage(R.string.vpn_error_no_profile)
            return@synchronized
        }
        updateReconnect.clearForManualAction()
        val ticket = commands.reserveStart()
        commands.applyCurrent(ticket) {
            pendingUiFailure = null
            awaitingRuntimeTicket = null
            deviceLocation.setTunnelActive(true)
            mutable.update {
                it.copy(
                    phase = VpnPhase.CONNECTING,
                    hasPendingStart = true,
                    canRestartDuringStop = false,
                    location = null,
                    message = null
                )
            }
        }
        scope.launch {
            awaitReady()
            startDispatcher.prepareAndStart(selected, ticket)
        }
        Unit
    }

    private fun failPendingStart(ticket: Long, resource: Int, stopExisting: Boolean = true) {
        commands.applyCurrent(ticket) {
            val smart = smartStarts.reservation(ticket)
            if (smart != null) {
                if (!smart.reject(commands)) return@applyCurrent
            } else if (!commands.abandon(ticket)) return@applyCurrent
            if (awaitingRuntimeTicket == ticket) awaitingRuntimeTicket = null
            val failureResource = updateReconnect.failureResource(ticket, resource)
            pendingUiFailure = PendingRuntimeUiFailure(commands.currentGeneration(), failureResource)
            if (stopExisting) runtime.stop()
            val snapshot = runtime.state.value
            mutable.update {
                projectVpnRuntime(
                    it,
                    snapshot,
                    commands.currentGeneration(),
                    pendingRuntimeStart(snapshot),
                    pendingUiFailure,
                    message(R.string.vpn_error_secure_storage).takeIf { profileStoreFault },
                    { failure -> message(errorResource(failure)) },
                    ::message,
                )
            }
        }
    }

    override fun disconnect() = synchronized(commands) {
        updateReconnect.clearForManualAction()
        smartStarts.manualAction()
        commands.stop {
            pendingUiFailure = null
            awaitingRuntimeTicket = null
            stopRuntime()
        }
    }

    private fun stopRuntime() {
        val snapshot = runtime.state.value
        mutable.update {
            it.copy(
                phase = if (snapshot.phase == EnginePhase.IDLE && !snapshot.hasOwnedTunnel) VpnPhase.IDLE else VpnPhase.STOPPING,
                hasOwnedTunnel = snapshot.hasOwnedTunnel,
                hasPendingStart = false,
                canRestartDuringStop = snapshot.phase != EnginePhase.IDLE || snapshot.hasOwnedTunnel,
                location = null,
                message = message(R.string.vpn_error_secure_storage).takeIf { profileStoreFault },
            )
        }
        runtime.stop()
    }

    internal fun routerUserIsForeground(): Boolean = synchronized(visibleActivities) { visibleActivities.isNotEmpty() }

    internal fun foregroundChanged(activity: MainActivity, visible: Boolean) = synchronized(visibleActivities) {
        val wasForeground = visibleActivities.isNotEmpty()
        if (visible) visibleActivities.add(activity) else visibleActivities.remove(activity)
        locationForeground = visibleActivities.isNotEmpty()
        deviceLocation.setTunnelActive(state.value.canDisconnect || state.value.isConnected)
        deviceLocation.setForeground(locationStoreReady && visibleActivities.isNotEmpty())
        val foreground = visibleActivities.isNotEmpty()
        ipRefresh.setForeground(foreground)
        if (!wasForeground && foreground) {
            refreshForegroundIp()
            subscriptionRefresh.foregroundEntered()
        }
        connectionDataRefresh.foregroundChanged(foreground)
    }

    private fun refreshForegroundIp() = synchronized(visibleActivities) {
        if (visibleActivities.isEmpty() || storageFailed || profileStoreFault) return@synchronized
        synchronized(commands) {
            val current = state.value
            val snapshot = runtime.state.value
            val ownsTunnel = current.isConnected && snapshot.hasOwnedTunnel && snapshot.commandTicket == current.connectionId
            if (ownsTunnel &&
                commands.currentGeneration() == current.connectionId && !pendingRuntimeStart(snapshot)
            ) {
                runtime.refreshLocation()
            } else if (!current.canDisconnect && !pendingRuntimeStart(snapshot) && !snapshot.hasOwnedTunnel) deviceLocation.refreshNow()
        }
    }

    internal fun updateData() = connectionDataRefresh.update()

    internal suspend fun checkConnectionDataAutomatically(): Boolean = connectionDataRefresh.checkAutomatically()

    internal suspend fun refreshSubscriptionsAutomatically(): SubscriptionRefreshRun = subscriptionRefresh.refreshAutomatically()

    private fun automaticProfilesProtected(): Boolean = synchronized(commands) {
        routerAutomaticProfilesProtected(
            smartStarts.pausedPhone,
            commands.currentGeneration(),
            smartStarts.manualGeneration.value,
            state.value.selectedProfileId,
            state.value.profileRevision
        ) || routerAutomaticLeaseProtected(
            routerLeaseOwner?.invoke(),
            commands.currentGeneration(),
            state.value.selectedProfileId,
            state.value.profileRevision,
            runtime.state.value.hasOwnedTunnel || pendingRuntimeStart(runtime.state.value)
        ) ||
            routerAutomaticPreparedLeaseProtected(
                smartStarts.launchingLease,
                commands.currentGeneration(),
                state.value.selectedProfileId,
                state.value.profileRevision,
                runtime.state.value.hasOwnedTunnel || pendingRuntimeStart(runtime.state.value),
                android.os.SystemClock.elapsedRealtime()
            )
    }

    override fun selectProfile(id: String) = profileSwitches.selectProfile(id)
    override suspend fun selectProtocol(profileId: String, optionId: String) = profileSwitches.selectProtocol(
        profileId,
        optionId
    )
    override suspend fun confirmProtocolChange(
        request: VpnProtocolChangeRequest
    ) = profileSwitches.confirmProtocolChange(
        request
    )
    override fun refreshLocation() { runtime.refreshLocation() }

    override suspend fun exportProfile(profileId: String, optionIds: Set<String>?): String? = library.exportProfile(
        profileId,
        optionIds
    )

    override fun claimConnectionCue(connectionId: Long): Boolean =
        ownsConnectedSession(connectionId) && connectionCues.claim(connectionId)

    override fun claimDnsFallbackNotice(connectionId: Long): Boolean =
        mutable.value.hasDefaultDnsFallback && ownsConnectedSession(connectionId) && dnsFallbackNotices.claim(connectionId)

    private fun ownsConnectedSession(connectionId: Long): Boolean {
        val current = mutable.value
        return current.isConnected && current.connectionId == connectionId && commands.currentGeneration() == connectionId
    }

    override suspend fun importProfiles(text: String, allowInsecureTls: Boolean) = library.importProfiles(
        text,
        allowInsecureTls
    )
    override suspend fun refreshSubscription(profileId: String) = library.refreshSubscription(profileId)
    override suspend fun removeProfile(id: String) = library.removeProfile(id)
    override suspend fun removeProfile(id: String, expectedProfileRevision: Long) = library.removeProfile(
        id,
        expectedProfileRevision
    )

    override val appLanguageSettingsReady: Boolean
        get() = ready.isCompleted && !storageFailed && !profileStoreFault

    override suspend fun updateAppLanguage(language: VpnLanguage): Boolean = updateAppLanguageIfCurrent(language, null)

    internal suspend fun updateAppLanguageIfCurrent(language: VpnLanguage, expected: VpnLanguage?): Boolean {
        awaitReady()
        if (!appLanguageSettingsReady) return false
        return try {
            persist(expectedAppLanguage = expected) { it.copy(settings = it.settings.copy(language = language)) }
            if (!appLanguageSettingsReady || settings.value.language != language) return false
            withContext(Dispatchers.Main.immediate) { services.refreshNotifications() }
            appLanguageSettingsReady && settings.value.language == language
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            showMessage(R.string.vpn_error_secure_storage)
            false
        }
    }

    override suspend fun updateSettings(settings: VpnSettings) {
        awaitReady()
        try {
            persist { it.copy(settings = settings.copy(appRouting = it.settings.appRouting)) }
            withContext(Dispatchers.Main.immediate) { services.refreshNotifications() }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) { showMessage(R.string.vpn_error_secure_storage) }
    }

    override suspend fun updateAppRouting(transform: (VpnAppRouting) -> VpnAppRouting) = routingChanges.update(
        transform
    )

    private suspend fun persist(
        preservingCommand: Long? = null,
        protectRunningProfile: Boolean = false,
        expectedAppLanguage: VpnLanguage? = null,
        transform: (ProfileStoreState) -> ProfileStoreState,
    ) = persistence.persist(preservingCommand, protectRunningProfile, expectedAppLanguage, transform)

    private fun captureProfileMutationOwner(): ProfileMutationOwner = synchronized(commands) {
        val current = state.value
        ProfileMutationOwner(
            commands.currentGeneration(),
            current.phase,
            current.hasOwnedTunnel,
            pendingRuntimeStart(runtime.state.value)
        )
    }

    private fun pendingRuntimeStart(snapshot: EngineSnapshot): Boolean {
        if (awaitingRuntimeTicket != null && snapshot.commandTicket == awaitingRuntimeTicket) awaitingRuntimeTicket = null
        return commands.hasPendingStart() || awaitingRuntimeTicket == commands.currentGeneration()
    }

    private fun recordProfileStoreFault() = synchronized(commands) {
        profileStore.markMutationFailed()
        val snapshot = runtime.state.value
        mutable.update {
            projectVpnRuntime(
                it,
                snapshot,
                commands.currentGeneration(),
                pendingRuntimeStart(snapshot),
                pendingUiFailure,
                message(R.string.vpn_error_secure_storage),
                { failure -> message(errorResource(failure)) },
                ::message,
            )
        }
    }

    private fun publishProfileMutation(
        candidate: ProfileStoreState,
        owner: ProfileMutationOwner,
        changesSelection: Boolean,
        action: ProfileMutationAction,
        preservingCommand: Long?,
    ): Boolean = synchronized(commands) {
        if (!profileMutationAdmitted(
                owner,
                captureProfileMutationOwner(),
                changesSelection,
                preservingCommand
            )
        ) {
            return@synchronized false
        }
        val replacement = when (action) {
            ProfileMutationAction.KEEP -> null
            ProfileMutationAction.STOP -> {
                commands.stop(preservingCommand) {
                    mutable.update { it.copy(phase = VpnPhase.STOPPING, location = null) }
                    runtime.stop()
                }
                null
            }
            ProfileMutationAction.RECONNECT -> {
                val ticket = commands.reserveStartIfCurrent(owner.generation) ?: return@synchronized false
                mutable.update { it.copy(phase = VpnPhase.STOPPING, location = null) }
                ticket
            }
        }
        publish(candidate)
        if (replacement != null) {
            startDispatcher.prepareAndStart(requireNotNull(candidate.selectedProfileId), replacement)
        }
        true
    }

    private fun publish(value: ProfileStoreState) {
        val revision = state.value.profileRevision + if (stored.profiles != value.profiles || stored.selectedProfileId != value.selectedProfileId) 1 else 0
        profileStore.remember(value)
        settingsMutable.value = value.settings
        mutable.update {
            it.copy(
                isReady = !profileStoreFault,
                profiles = value.profiles.map { profile ->
                    VpnProfileSummary(
                        profile.id,
                        profile.name,
                        profile.protocol,
                        profile.sourceUrl != null,
                        protocolOptions = profile.protocolOptions.map {
                            VpnProtocolSummary(
                                it.id,
                                it.displayName,
                                it.protocolHint.name
                            )
                        },
                        selectedProtocolOptionId = profile.selectedProtocolOptionId
                            ?: profile.protocolOptions.firstOrNull { it.normalizedConfigJson == profile.normalizedConfigJson }?.id,
                        subscriptionExpiresAt = profile.subscriptionExpiresAt,
                    )
                },
                selectedProfileId = value.selectedProfileId,
                profileRevision = revision,
                startupExpiryOwnerKey = null,
            )
        }
        try {
            refreshWork.apply(
                value.settings,
                value.profiles.any {
                    it.sourceUrl != null
                }
            )
        } catch (_: RuntimeException) { subscriptionRefresh.schedulingFailed() }
        if (!value.settings.autoRefreshSubscriptions) subscriptionRefresh.cancelAutomaticRefresh()
        if (!value.settings.autoCheckConnectionData) connectionDataRefresh.cancelAutomaticCheck()
    }

    private fun admittedServiceProfile(profileId: String?, ticket: Long): VpnProfile? {
        val profile = stored.profiles.firstOrNull { it.id == profileId }
        if (!licenseAccepted()) {
            failPendingStart(ticket, R.string.vpn_license_required, stopExisting = false)
        } else if (profileStoreFault) {
            failPendingStart(ticket, R.string.vpn_error_secure_storage, stopExisting = false)
        } else if (storageFailed || profile == null || !context.canStartSelectedProfile(profile, stored.selectedProfileId)) {
            failPendingStart(ticket, R.string.vpn_error_profile_unavailable)
        } else {
            return profile
        }
        return null
    }

    private fun message(resource: Int): String = context.withVpnLocale(settings.value.language).getString(resource)
    private fun showMessage(resource: Int) { mutable.update { it.copy(message = message(resource)) } }

    private fun errorResource(failure: EngineFailure): Int = when (failure) {
        EngineFailure.START -> R.string.vpn_error_connection_failed
        EngineFailure.VALIDATION -> R.string.vpn_error_validation_failed
        EngineFailure.NATIVE_UNAVAILABLE -> R.string.vpn_error_native_unavailable
        EngineFailure.PROFILE -> R.string.vpn_error_profile_invalid
        EngineFailure.STOP -> R.string.vpn_error_tunnel_stop
        EngineFailure.GEO -> R.string.vpn_error_geo_unavailable
        EngineFailure.APPLICATION_POLICY -> R.string.vpn_routing_apply_failed
        EngineFailure.WIREGUARD_DOMAIN_PLATFORM -> R.string.vpn_wireguard_domains_android11
    }
}

private fun Context.canStartSelectedProfile(profile: VpnProfile, selectedId: String?): Boolean =
    profile.id == selectedId && VpnService.prepare(this) == null
