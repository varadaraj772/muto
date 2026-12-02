package io.github.varadaraj772.muto.modules.firewall.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.varadaraj772.muto.core.AppContainer
import io.github.varadaraj772.muto.modules.firewall.domain.AppliedState
import io.github.varadaraj772.muto.modules.firewall.domain.FirewallApp
import io.github.varadaraj772.muto.modules.firewall.domain.FirewallCapability
import io.github.varadaraj772.muto.modules.firewall.domain.FirewallFeedback
import io.github.varadaraj772.muto.modules.firewall.shizuku.ShizukuInfo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class AppDetailUiState(
    val app: FirewallApp? = null,
    val loading: Boolean = true,
    val missing: Boolean = false,
    val desiredBlocked: Boolean = false,
    val applied: AppliedState = AppliedState.UNKNOWN,
    val busy: Boolean = false,
    val enabled: Boolean = false,
    val capability: FirewallCapability = FirewallCapability.Unknown,
    val shizuku: ShizukuInfo = ShizukuInfo(),
    val feedback: FirewallFeedback? = null,
) {
    val installed: Boolean get() = app != null
}

class AppDetailViewModel(
    private val container: AppContainer,
    private val packageName: String,
) : ViewModel() {

    private val repository = container.firewallRepository
    private val installedApps = container.installedApps
    private val shizukuManager = container.shizukuManager

    private val app = MutableStateFlow<FirewallApp?>(null)
    private val loading = MutableStateFlow(true)
    private val missing = MutableStateFlow(false)

    val uiState: StateFlow<AppDetailUiState> = combine(
        app,
        loading,
        missing,
        repository.state,
        shizukuManager.state,
    ) { loadedApp, isLoading, isMissing, firewall, shizuku ->
        val desiredBlocked = packageName in firewall.preferences.blockedPackages
        val applied = when {
            !firewall.capability.supported && firewall.capability != FirewallCapability.Unknown -> AppliedState.UNKNOWN
            !firewall.preferences.enabled -> if (desiredBlocked) AppliedState.PENDING else AppliedState.ALLOWED
            else -> firewall.applied[packageName]
                ?: if (desiredBlocked) AppliedState.PENDING else AppliedState.ALLOWED
        }
        AppDetailUiState(
            app = loadedApp,
            loading = isLoading,
            missing = isMissing,
            desiredBlocked = desiredBlocked,
            applied = applied,
            busy = packageName in firewall.busyPackages,
            enabled = firewall.preferences.enabled,
            capability = firewall.capability,
            shizuku = shizuku,
            feedback = firewall.feedback,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = AppDetailUiState(loading = true),
    )

    init {
        reload()
    }

    fun reload() {
        viewModelScope.launch {
            loading.value = true
            val loaded = installedApps.load(force = false)
            val found = loaded.firstOrNull { it.packageName == packageName }
            app.value = found
            missing.value = found == null
            loading.value = false
            if (found != null && shizukuManager.state.value.ready) {
                repository.refreshApplied(packageName)
            }
        }
    }

    fun setBlocked(blocked: Boolean) {
        viewModelScope.launch { repository.setBlocked(packageName, blocked) }
    }

    fun clearFeedback() = repository.clearFeedback()

    companion object {
        fun factory(container: AppContainer, packageName: String): ViewModelProvider.Factory =
            viewModelFactory {
                initializer { AppDetailViewModel(container, packageName) }
            }
    }
}
