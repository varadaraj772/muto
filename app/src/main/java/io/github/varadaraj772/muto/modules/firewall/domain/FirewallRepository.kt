package io.github.varadaraj772.muto.modules.firewall.domain

import io.github.varadaraj772.muto.modules.firewall.data.FirewallStore
import io.github.varadaraj772.muto.modules.firewall.vpn.LocalVpnController
import io.github.varadaraj772.muto.modules.firewall.vpn.VpnResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Single source of truth for the firewall feature.
 *
 * Desired state lives in DataStore. Applied state is engine-specific:
 *  - Shizuku is verified by reading the system firewall chain back.
 *  - Local VPN is verified by the VpnService reporting its active package set.
 *
 * Only one engine may run at a time. Engine-specific ownership/command fields
 * are never reused for the other engine.
 */
class FirewallRepository(
    private val store: FirewallStore,
    private val shizuku: FirewallEngine,
    private val vpn: LocalVpnController,
    private val apps: InstalledAppsSource,
    private val scope: CoroutineScope,
    private val clock: () -> Long = System::currentTimeMillis,
) {

    private val _state = MutableStateFlow(FirewallState())
    val state: StateFlow<FirewallState> = _state.asStateFlow()

    private val mutex = Mutex()

    init {
        scope.launch {
            store.data.collectLatest { prefs ->
                _state.update { it.copy(preferences = prefs) }
            }
        }
        scope.launch {
            shizuku.connection.collectLatest { connection ->
                _state.update {
                    if (it.engine == FirewallEngineType.SHIZUKU) {
                        it.copy(
                            connection = connection,
                            applied = if (connection == EngineConnection.DISCONNECTED) {
                                it.applied.mapValues { AppliedState.UNKNOWN }
                            } else {
                                it.applied
                            },
                        )
                    } else {
                        it.copy(connection = connection)
                    }
                }
            }
        }
        scope.launch {
            vpn.state.collectLatest { vpnState ->
                _state.update { current ->
                    if (current.engine == FirewallEngineType.LOCAL_VPN) {
                        current.copy(
                            vpn = vpnState,
                            applied = appliedForVpn(current.preferences, vpnState),
                        )
                    } else {
                        current.copy(vpn = vpnState)
                    }
                }
            }
        }
    }

    /**
     * Reconciles the selected engine. Shizuku probes its capability before
     * touching the system chain; the VPN only needs its saved rules.
     */
    suspend fun prepare(probeNow: Boolean = false): OpResult<FirewallCapability> = mutex.withLock {
        val prefs = store.data.first()
        if (prefs.engine == FirewallEngineType.LOCAL_VPN) {
            return when (val result = prepareVpnLocked(prefs)) {
                is OpResult.Success ->
                    OpResult.Success(FirewallCapability.Unknown.copy(detail = "Local VPN"))
                is OpResult.Failure -> result
            }
        }
        prepareShizukuLocked(prefs, probeNow)
    }

    /** Called by the firewall screen when it resumes, without needing an engine switch. */
    suspend fun reconcileVpnIfSelected(): OpResult<Unit> = mutex.withLock {
        val prefs = store.data.first()
        if (prefs.engine == FirewallEngineType.LOCAL_VPN) {
            prepareVpnLocked(prefs)
        } else {
            OpResult.Success(Unit)
        }
    }

    private suspend fun prepareShizukuLocked(
        prefs: FirewallPreferences,
        probeNow: Boolean,
    ): OpResult<FirewallCapability> {
        val hasWork = prefs.enabled || prefs.managedPackages.isNotEmpty()
        if (!probeNow && !hasWork) {
            return OpResult.Success(FirewallCapability.Unknown.copy(detail = "Not needed yet"))
        }

        when (val connected = ensureShizuku()) {
            is OpResult.Failure -> return connected
            is OpResult.Success -> Unit
        }

        val capability = when (val probe = shizuku.probeCapability()) {
            is OpResult.Failure -> {
                publish(FeedbackTone.ERROR, messageFor(probe.kind))
                return probe
            }
            is OpResult.Success -> probe.value
        }
        _state.update { it.copy(capability = capability) }

        if (!capability.supported) {
            return OpResult.Success(capability)
        }

        if (hasWork) {
            reconcileShizukuLocked(prefs, capability)
        } else {
            val chain = shizuku.chainState()
            _state.update { it.copy(chainState = chain.valueOrNull() ?: ChainState.UNKNOWN) }
        }
        return OpResult.Success(capability)
    }

    private suspend fun prepareVpnLocked(prefs: FirewallPreferences): OpResult<Unit> {
        val installed = apps.load().associateBy { it.packageName }
        val target = prefs.blockedPackages
            .filter { installed[it]?.canBeControlled == true }
            .toSet()

        if (!prefs.enabled || target.isEmpty()) {
            vpn.stop()
            _state.update {
                it.copy(
                    vpnNeedsPermission = false,
                    applied = appliedForVpn(prefs, vpn.state.value),
                )
            }
            return OpResult.Success(Unit)
        }

        return when (val result = vpn.reconcile(true, target)) {
            is VpnResult.Success -> {
                val vpnState = vpn.state.value
                _state.update {
                    it.copy(
                        vpnNeedsPermission = false,
                        vpn = vpnState,
                        applied = appliedForVpn(prefs, vpnState),
                    )
                }
                OpResult.Success(Unit)
            }

            is VpnResult.NeedsPermission -> {
                _state.update {
                    it.copy(
                        vpnNeedsPermission = true,
                        applied = appliedForVpn(prefs, vpn.state.value),
                    )
                }
                OpResult.Failure(FailureKind.VPN_PERMISSION_REQUIRED)
            }

            is VpnResult.Failure -> {
                _state.update {
                    it.copy(
                        vpnNeedsPermission = false,
                        vpn = vpn.state.value,
                        applied = appliedForVpn(prefs, vpn.state.value),
                    )
                }
                OpResult.Failure(FailureKind.VPN_START_FAILED, result.message)
            }
        }
    }

    /** Re-checks system state and re-applies saved rules. Triggered by the UI retry action. */
    suspend fun retryReconcile(): OpResult<Unit> {
        val engine = store.data.first().engine
        return when (val prepared = prepare(probeNow = true)) {
            is OpResult.Failure -> prepared
            is OpResult.Success -> {
                if (engine == FirewallEngineType.SHIZUKU && !prepared.value.supported) {
                    OpResult.Failure(FailureKind.UNSUPPORTED_DEVICE, prepared.value.detail)
                } else {
                    OpResult.Success(Unit)
                }
            }
        }
    }

    /** Turns the firewall on or off. Only reports off once the engine has actually stopped. */
    suspend fun setEnabled(enabled: Boolean): OpResult<Unit> = mutex.withLock {
        val prefs = store.data.first()
        if (prefs.enabled == enabled) return OpResult.Success(Unit)

        _state.update { it.copy(busy = true) }
        try {
            if (prefs.engine == FirewallEngineType.LOCAL_VPN) {
                if (enabled) enableVpnLocked(prefs) else disableVpnLocked(prefs)
            } else {
                if (enabled) enableShizukuLocked(prefs) else disableShizukuLocked(prefs)
            }
        } finally {
            _state.update { it.copy(busy = false) }
        }
    }

    /**
     * Switches engines: stop the current one, persist the selection, then start
     * the new one with the existing blocked-app rules.
     */
    suspend fun setEngine(engine: FirewallEngineType): OpResult<Unit> = mutex.withLock {
        val prefs = store.data.first()
        if (prefs.engine == engine) {
            if (!prefs.engineChosen) store.update { it.copy(engineChosen = true) }
            return OpResult.Success(Unit)
        }

        _state.update { it.copy(busy = true, engineSwitching = true) }
        try {
            if (prefs.engine == FirewallEngineType.SHIZUKU) {
                // Only per-app rules need to be restored before switching. With no
                // managed rules there is nothing blocking traffic, so a stopped
                // Shizuku must not trap the user on the Shizuku engine.
                if (prefs.managedPackages.isNotEmpty()) {
                    when (val connected = ensureShizuku()) {
                        is OpResult.Failure -> {
                            publish(
                                FeedbackTone.ERROR,
                                "Couldn't stop Shizuku. The firewall engine was not changed.",
                            )
                            return connected
                        }
                        is OpResult.Success -> Unit
                    }
                    when (val restored = restoreShizukuLocked(prefs)) {
                        is OpResult.Failure -> {
                            publish(
                                FeedbackTone.ERROR,
                                "Couldn't stop Shizuku. The firewall engine was not changed.",
                            )
                            return restored
                        }
                        is OpResult.Success -> {
                            store.update {
                                it.copy(
                                    managedPackages = restored.value.stillManaged,
                                    chainOwnedByMuto =
                                        prefs.chainOwnedByMuto && restored.value.chainStillOn,
                                )
                            }
                        }
                    }
                }
            } else {
                when (val stopped = vpn.stop()) {
                    is VpnResult.Failure -> {
                        publish(FeedbackTone.ERROR, stopped.message)
                        return OpResult.Failure(FailureKind.VPN_UNAVAILABLE, stopped.message)
                    }
                    is VpnResult.Success, is VpnResult.NeedsPermission -> Unit
                }
            }

            store.update {
                it.copy(
                    engine = engine,
                    engineChosen = true,
                    // Shizuku bookkeeping never follows the VPN engine.
                    managedPackages = if (engine == FirewallEngineType.SHIZUKU) {
                        it.managedPackages
                    } else {
                        emptySet()
                    },
                    chainOwnedByMuto = if (engine == FirewallEngineType.SHIZUKU) {
                        it.chainOwnedByMuto
                    } else {
                        false
                    },
                )
            }
            _state.update {
                it.copy(
                    applied = emptyMap(),
                    chainState = ChainState.UNKNOWN,
                    vpnNeedsPermission = false,
                )
            }
            if (engine == FirewallEngineType.LOCAL_VPN) {
                shizuku.disconnect()
            }

            if (!prefs.enabled) {
                publish(FeedbackTone.INFO, "Firewall engine changed.")
                return OpResult.Success(Unit)
            }

            val updated = store.data.first()
            return if (engine == FirewallEngineType.SHIZUKU) {
                enableShizukuLocked(updated)
            } else {
                enableVpnLocked(updated)
            }
        } finally {
            _state.update { it.copy(busy = false, engineSwitching = false) }
        }
    }

    suspend fun markEngineChosen() {
        store.update { it.copy(engineChosen = true) }
    }

    private suspend fun enableShizukuLocked(prefs: FirewallPreferences): OpResult<Unit> {
        when (val connected = ensureShizuku()) {
            is OpResult.Failure -> {
                publish(FeedbackTone.ERROR, messageFor(connected.kind))
                return connected
            }
            is OpResult.Success -> Unit
        }

        val capability = when (val probe = shizuku.probeCapability()) {
            is OpResult.Failure -> {
                publish(FeedbackTone.ERROR, messageFor(probe.kind))
                return probe
            }
            is OpResult.Success -> probe.value
        }
        _state.update { it.copy(capability = capability) }
        if (!capability.supported) {
            publish(FeedbackTone.ERROR, capability.detail ?: "This device can't run the firewall safely.")
            return OpResult.Failure(FailureKind.UNSUPPORTED_DEVICE, capability.detail)
        }

        val chain = shizuku.chainState()
        if (chain is OpResult.Failure) {
            publish(FeedbackTone.ERROR, messageFor(chain.kind))
            return chain
        }

        var owned = prefs.chainOwnedByMuto
        if (chain.valueOrNull() == ChainState.DISABLED) {
            when (val enableChain = shizuku.setChainEnabled(true)) {
                is OpResult.Failure -> {
                    publish(FeedbackTone.ERROR, messageFor(enableChain.kind))
                    return enableChain
                }
                is OpResult.Success -> owned = true
            }
        }

        val installed = apps.load().associateBy { it.packageName }
        val desired = prefs.blockedPackages
        val managed = prefs.managedPackages.toMutableSet()
        val applied = mutableMapOf<String, AppliedState>()
        var failures = 0

        for (packageName in desired) {
            val app = installed[packageName]
            if (app == null) {
                applied[packageName] = AppliedState.UNKNOWN
                failures++
                continue
            }
            if (!app.canBeControlled) {
                applied[packageName] = AppliedState.FAILED
                failures++
                continue
            }
            when (shizuku.setAllowed(packageName, false)) {
                is OpResult.Success -> {
                    managed += packageName
                    applied[packageName] = AppliedState.BLOCKED
                }
                is OpResult.Failure -> {
                    applied[packageName] = AppliedState.FAILED
                    failures++
                }
            }
        }

        store.update {
            it.copy(
                enabled = true,
                managedPackages = managed,
                chainOwnedByMuto = owned,
                lastReconciledAt = clock(),
            )
        }
        _state.update {
            it.copy(
                applied = it.applied + applied,
                chainState = ChainState.ENABLED,
                lastReconcileFailures = emptyList(),
            )
        }

        publish(
            if (failures == 0) FeedbackTone.SUCCESS else FeedbackTone.WARNING,
            when {
                failures == 0 && desired.isEmpty() -> "Firewall is on. Choose apps to block."
                failures == 0 -> "Firewall is on. ${desired.size} app${plural(desired.size)} blocked."
                else -> "Firewall is on, but $failures app${plural(failures)} couldn't be updated."
            },
        )
        return OpResult.Success(Unit)
    }

    private suspend fun disableShizukuLocked(prefs: FirewallPreferences): OpResult<Unit> {
        when (val connected = ensureShizuku()) {
            is OpResult.Failure -> {
                publish(
                    FeedbackTone.ERROR,
                    "Muto can't turn the firewall off while Shizuku is unavailable. " +
                        "Reconnect Shizuku to restore access.",
                )
                return connected
            }
            is OpResult.Success -> Unit
        }

        return when (val restored = restoreShizukuLocked(prefs)) {
            is OpResult.Failure -> {
                publish(
                    FeedbackTone.ERROR,
                    when (restored.kind) {
                        FailureKind.VERIFICATION_FAILED ->
                            "Some apps couldn't be restored. The firewall is still on. Try again."
                        else -> "Couldn't restore internet access. Keep Shizuku connected and try again."
                    },
                )
                restored
            }
            is OpResult.Success -> {
                val result = restored.value
                store.update {
                    it.copy(
                        enabled = false,
                        managedPackages = result.stillManaged,
                        chainOwnedByMuto = prefs.chainOwnedByMuto && result.chainStillOn,
                        lastReconciledAt = clock(),
                    )
                }
                _state.update {
                    it.copy(
                        applied = it.applied + result.applied,
                        chainState = if (result.chainStillOn) ChainState.ENABLED else ChainState.DISABLED,
                        lastReconcileFailures = emptyList(),
                    )
                }
                publish(
                    if (result.stillManaged.isEmpty()) FeedbackTone.SUCCESS else FeedbackTone.WARNING,
                    if (result.stillManaged.isEmpty()) {
                        "Firewall is off. Internet access is restored."
                    } else {
                        "Firewall is off. ${result.stillManaged.size} app${plural(result.stillManaged.size)} " +
                            "may stay blocked until the device restarts."
                    },
                )
                OpResult.Success(Unit)
            }
        }
    }

    private data class ShizukuRestore(
        val stillManaged: Set<String>,
        val chainStillOn: Boolean,
        val applied: Map<String, AppliedState>,
    )

    /** Clears Muto's Shizuku rules without changing the user's enabled preference. */
    private suspend fun restoreShizukuLocked(
        prefs: FirewallPreferences,
    ): OpResult<ShizukuRestore> {
        val stillManaged = mutableSetOf<String>()
        val applied = mutableMapOf<String, AppliedState>()
        for (packageName in prefs.managedPackages) {
            when (shizuku.setAllowed(packageName, true)) {
                is OpResult.Success -> applied[packageName] = AppliedState.ALLOWED
                is OpResult.Failure -> {
                    stillManaged += packageName
                    applied[packageName] = AppliedState.UNKNOWN
                }
            }
        }

        if (stillManaged.isNotEmpty() && !prefs.chainOwnedByMuto) {
            return OpResult.Failure(FailureKind.VERIFICATION_FAILED)
        }

        val chainBefore = shizuku.chainState().valueOrNull()
        var chainStillOn = when (chainBefore) {
            ChainState.ENABLED -> true
            ChainState.DISABLED -> false
            else -> prefs.chainOwnedByMuto
        }
        if (prefs.chainOwnedByMuto) {
            when (val disableChain = shizuku.setChainEnabled(false)) {
                is OpResult.Success -> {
                    chainStillOn = false
                    for (packageName in prefs.managedPackages) {
                        applied[packageName] = AppliedState.ALLOWED
                    }
                }
                is OpResult.Failure -> {
                    if (stillManaged.isNotEmpty()) {
                        return OpResult.Failure(FailureKind.VERIFICATION_FAILED)
                    }
                    // Rules were cleared; the shared chain can stay enabled safely.
                }
            }
        }
        return OpResult.Success(
            ShizukuRestore(
                stillManaged = stillManaged,
                chainStillOn = chainStillOn,
                applied = applied,
            )
        )
    }

    private suspend fun enableVpnLocked(prefs: FirewallPreferences): OpResult<Unit> {
        store.update { it.copy(enabled = true) }
        val installed = apps.load().associateBy { it.packageName }
        val target = prefs.blockedPackages
            .filter { installed[it]?.canBeControlled == true }
            .toSet()

        if (target.isEmpty()) {
            vpn.stop()
            val updated = prefs.copy(enabled = true)
            _state.update {
                it.copy(
                    vpnNeedsPermission = false,
                    applied = appliedForVpn(updated, vpn.state.value),
                )
            }
            publish(FeedbackTone.SUCCESS, "Firewall is on. Choose apps to block.")
            return OpResult.Success(Unit)
        }

        return when (val result = vpn.reconcile(true, target)) {
            is VpnResult.Success -> {
                val vpnState = vpn.state.value
                _state.update {
                    it.copy(
                        vpnNeedsPermission = false,
                        vpn = vpnState,
                        applied = appliedForVpn(prefs.copy(enabled = true), vpnState),
                    )
                }
                publish(
                    FeedbackTone.SUCCESS,
                    "Firewall is on. ${target.size} app${plural(target.size)} blocked.",
                )
                OpResult.Success(Unit)
            }

            is VpnResult.NeedsPermission -> {
                _state.update {
                    it.copy(
                        vpnNeedsPermission = true,
                        applied = appliedForVpn(prefs.copy(enabled = true), vpn.state.value),
                    )
                }
                publish(FeedbackTone.INFO, "Allow VPN access to start the firewall.")
                OpResult.Failure(FailureKind.VPN_PERMISSION_REQUIRED)
            }

            is VpnResult.Failure -> {
                _state.update {
                    it.copy(
                        vpnNeedsPermission = false,
                        vpn = vpn.state.value,
                        applied = appliedForVpn(prefs.copy(enabled = true), vpn.state.value),
                    )
                }
                publish(FeedbackTone.ERROR, result.message)
                OpResult.Failure(FailureKind.VPN_START_FAILED, result.message)
            }
        }
    }

    private suspend fun disableVpnLocked(prefs: FirewallPreferences): OpResult<Unit> {
        return when (val result = vpn.stop()) {
            is VpnResult.Failure -> {
                publish(FeedbackTone.ERROR, result.message)
                OpResult.Failure(FailureKind.VPN_UNAVAILABLE, result.message)
            }
            is VpnResult.NeedsPermission -> {
                // Stop does not need permission; treat as a successful shutdown.
                store.update { it.copy(enabled = false) }
                _state.update {
                    it.copy(
                        vpnNeedsPermission = false,
                        applied = appliedForVpn(prefs.copy(enabled = false), vpn.state.value),
                    )
                }
                publish(FeedbackTone.SUCCESS, "Firewall is off. Internet access is restored.")
                OpResult.Success(Unit)
            }
            is VpnResult.Success -> {
                store.update { it.copy(enabled = false) }
                _state.update {
                    it.copy(
                        vpnNeedsPermission = false,
                        applied = appliedForVpn(prefs.copy(enabled = false), vpn.state.value),
                    )
                }
                publish(FeedbackTone.SUCCESS, "Firewall is off. Internet access is restored.")
                OpResult.Success(Unit)
            }
        }
    }

    /** Blocks or allows one package. Desired state is saved even if applying fails. */
    suspend fun setBlocked(packageName: String, blocked: Boolean): OpResult<Unit> = mutex.withLock {
        if (!PackageNameValidator.isValid(packageName)) {
            return OpResult.Failure(FailureKind.INVALID_PACKAGE)
        }
        val app = apps.find(packageName)
            ?: return OpResult.Failure(FailureKind.NOT_INSTALLED).also {
                publish(FeedbackTone.ERROR, "That app is no longer installed.")
            }
        if (!app.canBeControlled) {
            publish(FeedbackTone.ERROR, "Android doesn't allow internet rules for this system app.")
            return OpResult.Failure(FailureKind.SYSTEM_APP)
        }

        val before = store.data.first()
        val updatedBlocked = if (blocked) {
            before.blockedPackages + packageName
        } else {
            before.blockedPackages - packageName
        }
        store.update { it.copy(blockedPackages = updatedBlocked) }
        val prefs = before.copy(blockedPackages = updatedBlocked)

        if (!prefs.enabled) {
            _state.update {
                it.copy(
                    applied = it.applied + (
                        packageName to if (blocked) AppliedState.PENDING else AppliedState.ALLOWED
                        ),
                )
            }
            if (blocked) publish(FeedbackTone.INFO, "Saved. Turn on the firewall to apply it.")
            return OpResult.Success(Unit)
        }

        if (prefs.engine == FirewallEngineType.LOCAL_VPN) {
            return setVpnBlockedLocked(packageName, blocked, app, prefs)
        }
        return setShizukuBlockedLocked(packageName, blocked, app, prefs)
    }

    private suspend fun setShizukuBlockedLocked(
        packageName: String,
        blocked: Boolean,
        app: FirewallApp,
        prefs: FirewallPreferences,
    ): OpResult<Unit> {
        _state.update { it.copy(busyPackages = it.busyPackages + packageName) }
        try {
            when (val connected = ensureShizuku()) {
                is OpResult.Failure -> {
                    _state.update {
                        it.copy(applied = it.applied + (packageName to AppliedState.FAILED))
                    }
                    publish(FeedbackTone.ERROR, messageFor(connected.kind))
                    return connected
                }
                is OpResult.Success -> Unit
            }

            val chainBefore = shizuku.chainState()
            if (chainBefore.valueOrNull() == ChainState.DISABLED) {
                when (val enableChain = shizuku.setChainEnabled(true)) {
                    is OpResult.Failure -> {
                        _state.update {
                            it.copy(applied = it.applied + (packageName to AppliedState.FAILED))
                        }
                        publish(FeedbackTone.ERROR, messageFor(enableChain.kind))
                        return enableChain
                    }
                    is OpResult.Success -> store.update { it.copy(chainOwnedByMuto = true) }
                }
            }

            return when (val result = shizuku.setAllowed(packageName, !blocked)) {
                is OpResult.Success -> {
                    val managed = if (blocked) {
                        prefs.managedPackages + packageName
                    } else {
                        prefs.managedPackages - packageName
                    }
                    store.update { it.copy(managedPackages = managed) }
                    _state.update {
                        it.copy(
                            applied = it.applied + (
                                packageName to if (blocked) {
                                    AppliedState.BLOCKED
                                } else {
                                    AppliedState.ALLOWED
                                }
                                ),
                        )
                    }
                    publish(
                        FeedbackTone.SUCCESS,
                        if (blocked) {
                            "Internet blocked for ${app.label}."
                        } else {
                            "Internet allowed for ${app.label}."
                        },
                    )
                    OpResult.Success(Unit)
                }
                is OpResult.Failure -> {
                    _state.update {
                        it.copy(applied = it.applied + (packageName to AppliedState.FAILED))
                    }
                    publish(FeedbackTone.ERROR, messageFor(result.kind))
                    result
                }
            }
        } finally {
            _state.update { it.copy(busyPackages = it.busyPackages - packageName) }
        }
    }

    private suspend fun setVpnBlockedLocked(
        packageName: String,
        blocked: Boolean,
        app: FirewallApp,
        prefs: FirewallPreferences,
    ): OpResult<Unit> {
        _state.update { it.copy(busyPackages = it.busyPackages + packageName) }
        try {
            val installed = apps.load().associateBy { it.packageName }
            val target = prefs.blockedPackages
                .filter { installed[it]?.canBeControlled == true }
                .toSet()

            if (target.isEmpty()) {
                vpn.stop()
                _state.update {
                    it.copy(
                        vpnNeedsPermission = false,
                        applied = appliedForVpn(prefs, vpn.state.value),
                    )
                }
                publish(FeedbackTone.SUCCESS, "Internet allowed for ${app.label}.")
                return OpResult.Success(Unit)
            }

            return when (val result = vpn.reconcile(true, target)) {
                is VpnResult.Success -> {
                    val vpnState = vpn.state.value
                    _state.update {
                        it.copy(
                            vpnNeedsPermission = false,
                            vpn = vpnState,
                            applied = appliedForVpn(prefs, vpnState),
                        )
                    }
                    publish(
                        FeedbackTone.SUCCESS,
                        if (blocked) {
                            "Internet blocked for ${app.label}."
                        } else {
                            "Internet allowed for ${app.label}."
                        },
                    )
                    OpResult.Success(Unit)
                }

                is VpnResult.NeedsPermission -> {
                    _state.update {
                        it.copy(
                            vpnNeedsPermission = true,
                            applied = appliedForVpn(prefs, vpn.state.value),
                        )
                    }
                    publish(FeedbackTone.INFO, "Allow VPN access to apply this rule.")
                    OpResult.Failure(FailureKind.VPN_PERMISSION_REQUIRED)
                }

                is VpnResult.Failure -> {
                    _state.update {
                        it.copy(
                            vpnNeedsPermission = false,
                            vpn = vpn.state.value,
                            applied = appliedForVpn(prefs, vpn.state.value),
                        )
                    }
                    publish(FeedbackTone.ERROR, result.message)
                    OpResult.Failure(FailureKind.VPN_START_FAILED, result.message)
                }
            }
        } finally {
            _state.update { it.copy(busyPackages = it.busyPackages - packageName) }
        }
    }

    /** Queries the current state for one app (used by the detail screen). */
    suspend fun refreshApplied(packageName: String): OpResult<AppliedState> = mutex.withLock {
        if (!PackageNameValidator.isValid(packageName)) {
            return OpResult.Failure(FailureKind.INVALID_PACKAGE)
        }
        val prefs = store.data.first()
        if (prefs.engine == FirewallEngineType.LOCAL_VPN) {
            val applied = appliedForVpn(prefs, vpn.state.value)[packageName]
                ?: AppliedState.ALLOWED
            _state.update { it.copy(applied = it.applied + (packageName to applied)) }
            return OpResult.Success(applied)
        }

        when (val connected = ensureShizuku()) {
            is OpResult.Failure -> return connected
            is OpResult.Success -> Unit
        }
        val result = shizuku.isAllowed(packageName)
        val applied = when (result) {
            is OpResult.Failure -> AppliedState.UNKNOWN
            is OpResult.Success -> if (result.value) AppliedState.ALLOWED else AppliedState.BLOCKED
        }
        _state.update { it.copy(applied = it.applied + (packageName to applied)) }
        return when (result) {
            is OpResult.Failure -> result
            is OpResult.Success -> OpResult.Success(applied)
        }
    }

    /** Clears saved rules whose packages are gone, so the list stays trustworthy. */
    suspend fun syncInstalled(availablePackages: Set<String>) = mutex.withLock {
        val prefs = store.data.first()
        val missing = prefs.blockedPackages - availablePackages
        if (missing.isEmpty()) return@withLock
        store.update {
            it.copy(
                blockedPackages = it.blockedPackages - missing,
                managedPackages = it.managedPackages - missing,
            )
        }
        _state.update { it.copy(applied = it.applied - missing) }

        val updated = prefs.copy(blockedPackages = prefs.blockedPackages - missing)
        if (updated.engine == FirewallEngineType.LOCAL_VPN &&
            updated.enabled &&
            updated.blockedPackages.isNotEmpty()
        ) {
            val target = updated.blockedPackages
                .filter { apps.find(it)?.canBeControlled == true }
                .toSet()
            if (target.isEmpty()) {
                vpn.stop()
                _state.update { it.copy(vpnNeedsPermission = false) }
            } else {
                vpn.reconcile(true, target)
            }
        }

        publish(
            FeedbackTone.INFO,
            "${missing.size} saved app${plural(missing.size)} ${if (missing.size == 1) "is" else "are"} " +
                "no longer installed. The rule was removed.",
        )
    }

    suspend fun setIncludeSystemApps(include: Boolean) {
        store.update { it.copy(includeSystemApps = include) }
    }

    suspend fun setSort(sort: FirewallSort) {
        store.update { it.copy(sort = sort) }
    }

    fun clearFeedback() {
        _state.update { it.copy(feedback = null) }
    }

    fun publish(tone: FeedbackTone, message: String) {
        _state.update { it.copy(feedback = FirewallFeedback(tone = tone, message = message)) }
    }

    /** Called when Shizuku goes away, so stale Shizuku applied states aren't shown. */
    fun onPrivilegedServiceLost() {
        if (_state.value.engine != FirewallEngineType.SHIZUKU) return
        _state.update {
            it.copy(
                applied = it.applied.mapValues { AppliedState.UNKNOWN },
                chainState = ChainState.UNKNOWN,
            )
        }
    }

    private suspend fun ensureShizuku(): OpResult<Unit> {
        val result = shizuku.connect()
        if (result is OpResult.Failure) {
            publish(FeedbackTone.ERROR, messageFor(result.kind))
        }
        return result
    }

    private suspend fun reconcileShizukuLocked(
        prefs: FirewallPreferences,
        capability: FirewallCapability,
    ): OpResult<Unit> {
        _state.update { it.copy(restoring = true) }
        return try {
            if (!capability.supported) return OpResult.Failure(FailureKind.UNSUPPORTED_DEVICE)
            if (!prefs.enabled) {
                cleanupDisabledLocked(prefs)
            } else {
                reconcileShizukuEnabledLocked(prefs)
            }
        } finally {
            _state.update { it.copy(restoring = false) }
        }
    }

    private suspend fun cleanupDisabledLocked(prefs: FirewallPreferences): OpResult<Unit> {
        if (prefs.managedPackages.isEmpty()) return OpResult.Success(Unit)
        val remaining = mutableSetOf<String>()
        for (packageName in prefs.managedPackages) {
            when (shizuku.setAllowed(packageName, true)) {
                is OpResult.Success -> _state.update {
                    it.copy(applied = it.applied + (packageName to AppliedState.ALLOWED))
                }
                is OpResult.Failure -> remaining += packageName
            }
        }
        store.update { it.copy(managedPackages = remaining) }
        if (remaining.isNotEmpty()) {
            publish(
                FeedbackTone.WARNING,
                "Some previous rules couldn't be cleared. Muto will retry when Shizuku is available.",
            )
        }
        return OpResult.Success(Unit)
    }

    private suspend fun reconcileShizukuEnabledLocked(
        prefs: FirewallPreferences,
    ): OpResult<Unit> {
        val chain = shizuku.chainState()
        if (chain is OpResult.Failure) {
            publish(FeedbackTone.WARNING, "Couldn't verify the firewall after connecting.")
            return chain
        }
        var chainState = chain.valueOrNull() ?: ChainState.UNKNOWN
        var owned = prefs.chainOwnedByMuto
        if (chainState == ChainState.DISABLED) {
            when (val enableChain = shizuku.setChainEnabled(true)) {
                is OpResult.Failure -> {
                    publish(FeedbackTone.ERROR, "Saved rules couldn't be restored after a restart.")
                    return enableChain
                }
                is OpResult.Success -> {
                    chainState = ChainState.ENABLED
                    owned = true
                }
            }
        }

        val installedList = apps.load(force = true)
        val installed = installedList.associateBy { it.packageName }
        val desired = prefs.blockedPackages.intersect(installed.keys).toMutableSet()
        val managed = prefs.managedPackages.toMutableSet()
        val applied = mutableMapOf<String, AppliedState>()
        val failures = mutableListOf<String>()

        for (packageName in desired) {
            val app = installed[packageName]
            if (app == null || !app.canBeControlled) {
                applied[packageName] = AppliedState.FAILED
                failures += packageName
                continue
            }
            val current = shizuku.isAllowed(packageName)
            if (current is OpResult.Success && !current.value) {
                managed += packageName
                applied[packageName] = AppliedState.BLOCKED
                continue
            }
            when (shizuku.setAllowed(packageName, false)) {
                is OpResult.Success -> {
                    managed += packageName
                    applied[packageName] = AppliedState.BLOCKED
                }
                is OpResult.Failure -> {
                    applied[packageName] = AppliedState.FAILED
                    failures += packageName
                }
            }
        }

        for (packageName in prefs.managedPackages - desired) {
            when (shizuku.setAllowed(packageName, true)) {
                is OpResult.Success -> {
                    managed -= packageName
                    applied[packageName] = AppliedState.ALLOWED
                }
                is OpResult.Failure -> failures += packageName
            }
        }

        store.update {
            it.copy(
                blockedPackages = desired,
                managedPackages = managed,
                chainOwnedByMuto = owned,
                lastReconciledAt = clock(),
            )
        }
        _state.update {
            it.copy(
                chainState = chainState,
                applied = it.applied + applied,
                lastReconcileFailures = failures,
            )
        }

        if (failures.isNotEmpty()) {
            publish(
                FeedbackTone.WARNING,
                "Restored most rules, but ${failures.size} app${plural(failures.size)} couldn't be updated.",
            )
        }
        return OpResult.Success(Unit)
    }

    private fun appliedForVpn(
        prefs: FirewallPreferences,
        vpnState: LocalVpnState,
    ): Map<String, AppliedState> = prefs.blockedPackages.associateWith { packageName ->
        when {
            !prefs.enabled -> AppliedState.PENDING
            vpnState.phase == LocalVpnPhase.ACTIVE &&
                packageName in vpnState.activePackages -> AppliedState.BLOCKED
            vpnState.phase == LocalVpnPhase.ACTIVE -> AppliedState.FAILED
            vpnState.phase in setOf(LocalVpnPhase.ERROR, LocalVpnPhase.REVOKED) ->
                AppliedState.FAILED
            else -> AppliedState.PENDING
        }
    }

    private fun messageFor(kind: FailureKind): String = when (kind) {
        FailureKind.SHIZUKU_NOT_RUNNING ->
            "Shizuku isn't running. Start it, then try again."
        FailureKind.PERMISSION_DENIED ->
            "Muto needs Shizuku access. Allow it in the setup screen."
        FailureKind.SERVICE_UNAVAILABLE ->
            "The Shizuku connection dropped. Try again."
        FailureKind.TIMEOUT ->
            "Shizuku took too long to respond. Try again."
        FailureKind.UNSUPPORTED_DEVICE ->
            "This Android build doesn't support the firewall commands Muto needs."
        FailureKind.INVALID_PACKAGE ->
            "That app can't be managed."
        FailureKind.SYSTEM_APP ->
            "Android doesn't allow internet rules for this system app."
        FailureKind.NOT_INSTALLED ->
            "That app is no longer installed."
        FailureKind.VERIFICATION_FAILED ->
            "Android didn't confirm the change, so Muto didn't mark it as applied."
        FailureKind.COMMAND_FAILED ->
            "Android rejected the change. Nothing was applied."
        FailureKind.BUSY ->
            "Another firewall change is still running."
        FailureKind.VPN_PERMISSION_REQUIRED ->
            "Allow VPN access to start the firewall."
        FailureKind.VPN_START_FAILED ->
            "Couldn't start the local VPN. Another VPN may be active."
        FailureKind.VPN_UNAVAILABLE ->
            "The local VPN stopped. Try again."
        FailureKind.UNKNOWN ->
            "Something went wrong while talking to Android."
    }

    private fun plural(count: Int) = if (count == 1) "" else "s"
}
