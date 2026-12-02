package io.github.varadaraj772.muto.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.varadaraj772.muto.core.AppContainer
import io.github.varadaraj772.muto.modules.firewall.domain.EngineConnection
import io.github.varadaraj772.muto.modules.firewall.domain.FirewallCapability
import io.github.varadaraj772.muto.modules.firewall.domain.FirewallEngineType
import io.github.varadaraj772.muto.modules.firewall.domain.LocalVpnState
import io.github.varadaraj772.muto.modules.firewall.shizuku.ShizukuInfo
import io.github.varadaraj772.muto.modules.sound.SoundSnapshot
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class HubUiState(
    val shizuku: ShizukuInfo = ShizukuInfo(),
    val firewallEnabled: Boolean = false,
    val blockedCount: Int = 0,
    val firewallRestoring: Boolean = false,
    val firewallConnection: EngineConnection = EngineConnection.IDLE,
    val firewallCapability: FirewallCapability = FirewallCapability.Unknown,
    val engine: FirewallEngineType = FirewallEngineType.LOCAL_VPN,
    val vpn: LocalVpnState = LocalVpnState(),
    val vpnNeedsPermission: Boolean = false,
    val sound: SoundSnapshot = SoundSnapshot(),
)

class HubViewModel(container: AppContainer) : ViewModel() {

    private val firewall = container.firewallRepository
    private val shizuku = container.shizukuManager
    private val sound = container.soundRepository

    val uiState: StateFlow<HubUiState> = combine(
        firewall.state,
        shizuku.state,
        sound.state,
    ) { firewallState, shizukuState, soundState ->
        HubUiState(
            shizuku = shizukuState,
            firewallEnabled = firewallState.preferences.enabled,
            blockedCount = firewallState.preferences.blockedPackages.size,
            firewallRestoring = firewallState.restoring,
            firewallConnection = firewallState.connection,
            firewallCapability = firewallState.capability,
            engine = firewallState.engine,
            vpn = firewallState.vpn,
            vpnNeedsPermission = firewallState.vpnNeedsPermission,
            sound = soundState,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = HubUiState(),
    )

    init {
        viewModelScope.launch {
            firewall.reconcileVpnIfSelected()
        }
        viewModelScope.launch {
            shizuku.state.collect { info ->
                if (info.ready && firewall.state.value.engine == FirewallEngineType.SHIZUKU) {
                    firewall.prepare(probeNow = false)
                } else if (!info.ready) {
                    sound.refresh()
                }
            }
        }
    }

    fun refreshSound() {
        sound.refresh()
    }

    companion object {
        fun factory(container: AppContainer): ViewModelProvider.Factory = viewModelFactory {
            initializer { HubViewModel(container) }
        }
    }
}
