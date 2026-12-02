package io.github.varadaraj772.muto.modules.firewall.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.varadaraj772.muto.core.AppContainer
import io.github.varadaraj772.muto.modules.firewall.domain.AppliedState
import io.github.varadaraj772.muto.modules.firewall.domain.EngineConnection
import io.github.varadaraj772.muto.modules.firewall.domain.FirewallApp
import io.github.varadaraj772.muto.modules.firewall.domain.FirewallCapability
import io.github.varadaraj772.muto.modules.firewall.domain.FirewallFeedback
import io.github.varadaraj772.muto.modules.firewall.domain.FirewallSort
import io.github.varadaraj772.muto.modules.firewall.shizuku.ShizukuInfo
import java.text.Collator
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class AppFilter { ALL, BLOCKED, ALLOWED, SYSTEM }

data class FirewallRow(
    val app: FirewallApp,
    val desiredBlocked: Boolean,
    val applied: AppliedState,
)

data class FirewallUiState(
    val shizuku: ShizukuInfo = ShizukuInfo(),
    val capability: FirewallCapability = FirewallCapability.Unknown,
    val connection: EngineConnection = EngineConnection.IDLE,
    val enabled: Boolean = false,
    val busy: Boolean = false,
    val restoring: Boolean = false,
    val applications: List<FirewallApp> = emptyList(),
    val rows: List<FirewallRow> = emptyList(),
    val query: String = "",
    val filter: AppFilter = AppFilter.ALL,
    val includeSystem: Boolean = false,
    val sort: FirewallSort = FirewallSort.NAME_ASC,
    val applied: Map<String, AppliedState> = emptyMap(),
    val desiredBlocked: Set<String> = emptySet(),
    val busyPackages: Set<String> = emptySet(),
    val loading: Boolean = true,
    val feedback: FirewallFeedback? = null,
    val failures: Int = 0,
) {
    val totalApps: Int get() = applications.count { includeSystem || !it.isSystem }
    val blockedCount: Int get() = applications.count { it.packageName in desiredBlocked }
    val ready: Boolean get() = shizuku.ready
}

private data class LocalFilters(
    val query: String = "",
    val filter: AppFilter = AppFilter.ALL,
)

class FirewallViewModel(
    private val container: AppContainer,
) : ViewModel() {

    private val repository = container.firewallRepository
    private val shizukuManager = container.shizukuManager
    private val installedApps = container.installedApps

    private val apps = MutableStateFlow<List<FirewallApp>?>(null)
    private val loading = MutableStateFlow(true)
    private val filters = MutableStateFlow(LocalFilters())
    private var probed = false

    val uiState: StateFlow<FirewallUiState> = combine(
        repository.state,
        shizukuManager.state,
        apps,
        loading,
        filters,
    ) { firewall, shizuku, installed, isLoading, local ->
        val all = installed.orEmpty()
        val prefs = firewall.preferences
        val collator = Collator.getInstance().apply { strength = Collator.PRIMARY }

        val visible = all.asSequence()
            .filter { prefs.includeSystemApps || !it.isSystem }
            .filter { app ->
                local.query.isBlank() ||
                    app.label.contains(local.query, ignoreCase = true) ||
                    app.packageName.contains(local.query, ignoreCase = true)
            }
            .filter { app ->
                when (local.filter) {
                    AppFilter.ALL -> true
                    AppFilter.BLOCKED -> app.packageName in prefs.blockedPackages
                    AppFilter.ALLOWED -> app.packageName !in prefs.blockedPackages
                    AppFilter.SYSTEM -> app.isSystem
                }
            }
            .sortedWith { a, b ->
                when (prefs.sort) {
                    FirewallSort.NAME_ASC -> collator.compare(a.label, b.label)
                    FirewallSort.NAME_DESC -> collator.compare(b.label, a.label)
                    FirewallSort.BLOCKED_FIRST -> {
                        val aBlocked = a.packageName in prefs.blockedPackages
                        val bBlocked = b.packageName in prefs.blockedPackages
                        when {
                            aBlocked == bBlocked -> collator.compare(a.label, b.label)
                            aBlocked -> -1
                            else -> 1
                        }
                    }
                }
            }
            .map { app ->
                FirewallRow(
                    app = app,
                    desiredBlocked = app.packageName in prefs.blockedPackages,
                    applied = when {
                        !firewall.capability.supported -> AppliedState.UNKNOWN
                        !prefs.enabled -> if (app.packageName in prefs.blockedPackages) {
                            AppliedState.PENDING
                        } else {
                            AppliedState.ALLOWED
                        }
                        else -> firewall.applied[app.packageName]
                            ?: if (app.packageName in prefs.blockedPackages) {
                                AppliedState.PENDING
                            } else {
                                AppliedState.ALLOWED
                            }
                    },
                )
            }
            .toList()

        FirewallUiState(
            shizuku = shizuku,
            capability = firewall.capability,
            connection = firewall.connection,
            enabled = prefs.enabled,
            busy = firewall.busy,
            restoring = firewall.restoring,
            applications = all,
            rows = visible,
            query = local.query,
            filter = local.filter,
            includeSystem = prefs.includeSystemApps,
            sort = prefs.sort,
            applied = firewall.applied,
            desiredBlocked = prefs.blockedPackages,
            busyPackages = firewall.busyPackages,
            loading = isLoading,
            feedback = firewall.feedback,
            failures = firewall.lastReconcileFailures.size,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = FirewallUiState(),
    )

    init {
        reloadApps(force = false)
        viewModelScope.launch {
            installedApps.changes.collect { reloadApps(force = true) }
        }
        viewModelScope.launch {
            shizukuManager.state.collect { info ->
                if (info.ready && !probed) {
                    probed = true
                    repository.prepare(probeNow = true)
                } else if (!info.running) {
                    probed = false
                }
            }
        }
    }

    fun reloadApps(force: Boolean = true) {
        viewModelScope.launch {
            loading.value = true
            val loaded = installedApps.load(force = force)
            apps.value = loaded
            loading.value = false
            repository.syncInstalled(loaded.mapTo(mutableSetOf()) { it.packageName })
        }
    }

    fun setEnabled(enabled: Boolean) {
        viewModelScope.launch { repository.setEnabled(enabled) }
    }

    fun setBlocked(packageName: String, blocked: Boolean) {
        viewModelScope.launch { repository.setBlocked(packageName, blocked) }
    }

    fun retry() {
        viewModelScope.launch { repository.retryReconcile() }
    }

    fun setQuery(query: String) {
        filters.value = filters.value.copy(query = query)
    }

    fun setFilter(filter: AppFilter) {
        filters.value = filters.value.copy(filter = filter)
    }

    fun setIncludeSystem(include: Boolean) {
        viewModelScope.launch { repository.setIncludeSystemApps(include) }
    }

    fun setSort(sort: FirewallSort) {
        viewModelScope.launch { repository.setSort(sort) }
    }

    fun requestShizukuPermission() = shizukuManager.requestPermission()

    fun refreshShizuku() = shizukuManager.refresh()

    fun openShizuku() = shizukuManager.openShizuku()

    fun openShizukuStore() = shizukuManager.openPlayStore()

    fun clearFeedback() = repository.clearFeedback()


    companion object {
        fun factory(container: AppContainer): ViewModelProvider.Factory = viewModelFactory {
            initializer { FirewallViewModel(container) }
        }
    }
}
