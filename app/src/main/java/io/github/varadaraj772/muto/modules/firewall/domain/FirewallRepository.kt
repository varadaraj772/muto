package io.github.varadaraj772.muto.modules.firewall.domain

import io.github.varadaraj772.muto.modules.firewall.data.FirewallStore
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
 * Separates the three states the UI must never confuse:
 *  - desired:  what the user asked for (DataStore)
 *  - applied:  what the system confirmed (read back from `cmd connectivity`)
 *  - connection: whether the privileged service is currently reachable
 */
class FirewallRepository(
    private val store: FirewallStore,
    private val engine: FirewallEngine,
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
            engine.connection.collectLatest { connection ->
                _state.update {
                    it.copy(
                        connection = connection,
                        applied = if (connection == EngineConnection.DISCONNECTED) {
                            it.applied.mapValues { AppliedState.UNKNOWN }
                        } else {
                            it.applied
                        },
                    )
                }
            }
        }
    }

    /**
     * Connects the privileged service and probes what this Android build supports.
     * When [probeNow] is false and no rules exist, nothing is bound.
     */
    suspend fun prepare(probeNow: Boolean = false): OpResult<FirewallCapability> = mutex.withLock {
        val prefs = store.data.first()
        val hasWork = prefs.enabled || prefs.managedPackages.isNotEmpty()
        if (!probeNow && !hasWork) {
            return OpResult.Success(FirewallCapability.Unknown.copy(detail = "Not needed yet"))
        }

        when (val connected = ensureEngine()) {
            is OpResult.Failure -> return connected
            is OpResult.Success -> Unit
        }

        val capability = when (val probe = engine.probeCapability()) {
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
            reconcileLocked(prefs, capability)
        } else {
            val chain = engine.chainState()
            _state.update { it.copy(chainState = chain.valueOrNull() ?: ChainState.UNKNOWN) }
        }
        OpResult.Success(capability)
    }

    /** Re-checks system state and re-applies saved rules. Triggered by the UI retry action. */
    suspend fun retryReconcile(): OpResult<Unit> {
        val prepared = prepare(probeNow = true)
        return when (prepared) {
            is OpResult.Failure -> prepared
            is OpResult.Success -> {
                if (!prepared.value.supported) {
                    OpResult.Failure(
                        FailureKind.UNSUPPORTED_DEVICE,
                        prepared.value.detail,
                    )
                } else {
                    OpResult.Success(Unit)
                }
            }
        }
    }

    /** Turns the firewall on or off. Only reports off once access is actually restored. */
    suspend fun setEnabled(enabled: Boolean): OpResult<Unit> = mutex.withLock {
        val prefs = store.data.first()
        if (prefs.enabled == enabled) return OpResult.Success(Unit)

        _state.update { it.copy(busy = true) }
        try {
            if (enabled) enableLocked(prefs) else disableLocked(prefs)
        } finally {
            _state.update { it.copy(busy = false) }
        }
    }

    private suspend fun enableLocked(prefs: FirewallPreferences): OpResult<Unit> {
        when (val connected = ensureEngine()) {
            is OpResult.Failure -> {
                publish(FeedbackTone.ERROR, messageFor(connected.kind))
                return connected
            }
            is OpResult.Success -> Unit
        }

        val capability = when (val probe = engine.probeCapability()) {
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

        val chain = engine.chainState()
        if (chain is OpResult.Failure) {
            publish(FeedbackTone.ERROR, messageFor(chain.kind))
            return chain
        }

        var owned = prefs.chainOwnedByMuto
        if (chain.valueOrNull() == ChainState.DISABLED) {
            when (val enableChain = engine.setChainEnabled(true)) {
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
            when (engine.setAllowed(packageName, false)) {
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

    private suspend fun disableLocked(prefs: FirewallPreferences): OpResult<Unit> {
        when (val connected = ensureEngine()) {
            is OpResult.Failure -> {
                // Do not claim internet was restored while rules may still be active.
                publish(
                    FeedbackTone.ERROR,
                    "Muto can't turn the firewall off while Shizuku is unavailable. " +
                        "Reconnect Shizuku to restore access.",
                )
                return connected
            }
            is OpResult.Success -> Unit
        }

        val stillManaged = mutableSetOf<String>()
        val applied = mutableMapOf<String, AppliedState>()
        for (packageName in prefs.managedPackages) {
            when (engine.setAllowed(packageName, true)) {
                is OpResult.Success -> applied[packageName] = AppliedState.ALLOWED
                is OpResult.Failure -> {
                    stillManaged += packageName
                    applied[packageName] = AppliedState.UNKNOWN
                }
            }
        }

        if (stillManaged.isNotEmpty() && !prefs.chainOwnedByMuto) {
            // The chain is shared with someone else: leaving it on keeps failed denies active.
            store.update { it.copy(managedPackages = stillManaged) }
            _state.update { it.copy(applied = it.applied + applied) }
            publish(
                FeedbackTone.ERROR,
                "Some apps couldn't be restored. The firewall is still on. Try again.",
            )
            return OpResult.Failure(FailureKind.VERIFICATION_FAILED)
        }

        val chainBefore = engine.chainState().valueOrNull()
        var chainStillOn = when (chainBefore) {
            ChainState.ENABLED -> true
            ChainState.DISABLED -> false
            else -> prefs.chainOwnedByMuto
        }
        if (prefs.chainOwnedByMuto) {
            when (val disableChain = engine.setChainEnabled(false)) {
                is OpResult.Success -> {
                    chainStillOn = false
                    for (packageName in prefs.managedPackages) {
                        applied[packageName] = AppliedState.ALLOWED
                    }
                }
                is OpResult.Failure -> {
                    // Rules were cleared; chain only matters if any deny bits remain.
                    if (stillManaged.isNotEmpty()) {
                        store.update { it.copy(managedPackages = stillManaged) }
                        publish(
                            FeedbackTone.ERROR,
                            "Couldn't restore internet access. Keep Shizuku connected and try again.",
                        )
                        return disableChain
                    }
                    publish(FeedbackTone.WARNING, "Firewall is off, but Android kept the shared chain enabled.")
                }
            }
        }

        store.update {
            it.copy(
                enabled = false,
                managedPackages = stillManaged,
                chainOwnedByMuto = prefs.chainOwnedByMuto && chainStillOn,
                lastReconciledAt = clock(),
            )
        }
        _state.update {
            it.copy(
                applied = it.applied + applied,
                chainState = if (chainStillOn) ChainState.ENABLED else ChainState.DISABLED,
                lastReconcileFailures = emptyList(),
            )
        }

        publish(
            if (stillManaged.isEmpty()) FeedbackTone.SUCCESS else FeedbackTone.WARNING,
            if (stillManaged.isEmpty()) {
                "Firewall is off. Internet access is restored."
            } else {
                "Firewall is off. ${stillManaged.size} app${plural(stillManaged.size)} may stay " +
                    "blocked until the device restarts."
            },
        )
        return OpResult.Success(Unit)
    }

    /** Blocks or allows one package. The desired state is saved even if applying fails. */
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

        val prefs = store.data.first()
        val updatedBlocked = if (blocked) {
            prefs.blockedPackages + packageName
        } else {
            prefs.blockedPackages - packageName
        }
        store.update { it.copy(blockedPackages = updatedBlocked) }

        if (!prefs.enabled) {
            _state.update {
                it.copy(
                    applied = it.applied + (packageName to if (blocked) AppliedState.PENDING else AppliedState.ALLOWED),
                )
            }
            if (blocked) publish(FeedbackTone.INFO, "Saved. Turn on the firewall to apply it.")
            return OpResult.Success(Unit)
        }

        _state.update { it.copy(busyPackages = it.busyPackages + packageName) }
        try {
            when (val connected = ensureEngine()) {
                is OpResult.Failure -> {
                    _state.update {
                        it.copy(applied = it.applied + (packageName to AppliedState.FAILED))
                    }
                    publish(FeedbackTone.ERROR, messageFor(connected.kind))
                    return connected
                }
                is OpResult.Success -> Unit
            }

            // Repair a chain that was reset by a reboot before applying the rule.
            val chainBefore = engine.chainState()
            if (chainBefore.valueOrNull() == ChainState.DISABLED) {
                when (val enableChain = engine.setChainEnabled(true)) {
                    is OpResult.Failure -> {
                        _state.update {
                            it.copy(applied = it.applied + (packageName to AppliedState.FAILED))
                        }
                        publish(FeedbackTone.ERROR, messageFor(enableChain.kind))
                        return enableChain
                    }
                    is OpResult.Success -> {
                        store.update { it.copy(chainOwnedByMuto = true) }
                    }
                }
            }

            return when (val result = engine.setAllowed(packageName, !blocked)) {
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
                                packageName to if (blocked) AppliedState.BLOCKED else AppliedState.ALLOWED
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

    /** Queries the current system state for one app (used by the detail screen). */
    suspend fun refreshApplied(packageName: String): OpResult<AppliedState> = mutex.withLock {
        if (!PackageNameValidator.isValid(packageName)) {
            return OpResult.Failure(FailureKind.INVALID_PACKAGE)
        }
        when (val connected = ensureEngine()) {
            is OpResult.Failure -> return connected
            is OpResult.Success -> Unit
        }
        val result = engine.isAllowed(packageName)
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
        _state.update {
            it.copy(applied = it.applied - missing)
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

    /** Called by the app container when Shizuku goes away, so stale "blocked" states aren't shown. */
    fun onPrivilegedServiceLost() {
        _state.update {
            it.copy(
                applied = it.applied.mapValues { AppliedState.UNKNOWN },
                chainState = ChainState.UNKNOWN,
            )
        }
    }

    private suspend fun ensureEngine(): OpResult<Unit> {
        val result = engine.connect()
        if (result is OpResult.Failure) {
            publish(FeedbackTone.ERROR, messageFor(result.kind))
        }
        return result
    }

    private suspend fun reconcileLocked(
        prefs: FirewallPreferences,
        capability: FirewallCapability,
    ): OpResult<Unit> {
        _state.update { it.copy(restoring = true) }
        return try {
            if (!capability.supported) return OpResult.Failure(FailureKind.UNSUPPORTED_DEVICE)
            if (!prefs.enabled) {
                cleanupDisabledLocked(prefs)
            } else {
                reconcileEnabledLocked(prefs)
            }
        } finally {
            _state.update { it.copy(restoring = false) }
        }
    }

    private suspend fun cleanupDisabledLocked(prefs: FirewallPreferences): OpResult<Unit> {
        if (prefs.managedPackages.isEmpty()) return OpResult.Success(Unit)
        val remaining = mutableSetOf<String>()
        for (packageName in prefs.managedPackages) {
            when (engine.setAllowed(packageName, true)) {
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

    private suspend fun reconcileEnabledLocked(prefs: FirewallPreferences): OpResult<Unit> {
        val chain = engine.chainState()
        if (chain is OpResult.Failure) {
            publish(FeedbackTone.WARNING, "Couldn't verify the firewall after connecting.")
            return chain
        }
        var chainState = chain.valueOrNull() ?: ChainState.UNKNOWN
        var owned = prefs.chainOwnedByMuto
        if (chainState == ChainState.DISABLED) {
            when (val enableChain = engine.setChainEnabled(true)) {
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
        val available = installed.keys
        val desired = prefs.blockedPackages.intersect(available).toMutableSet()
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
            val current = engine.isAllowed(packageName)
            if (current is OpResult.Success && !current.value) {
                managed += packageName
                applied[packageName] = AppliedState.BLOCKED
                continue
            }
            when (engine.setAllowed(packageName, false)) {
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
            when (engine.setAllowed(packageName, true)) {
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
        FailureKind.UNKNOWN ->
            "Something went wrong while talking to Android."
    }

    private fun plural(count: Int) = if (count == 1) "" else "s"

}
