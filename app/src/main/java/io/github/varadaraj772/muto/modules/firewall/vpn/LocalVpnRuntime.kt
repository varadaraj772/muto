package io.github.varadaraj772.muto.modules.firewall.vpn

import io.github.varadaraj772.muto.modules.firewall.domain.LocalVpnPhase
import io.github.varadaraj772.muto.modules.firewall.domain.LocalVpnState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Runtime state of Muto's local VPN. The VpnService and the app UI live in the
 * same process, so a small in-process holder is enough. If the process dies the
 * VPN is gone too, which means there is no stale state to recover.
 */
object LocalVpnRuntime {

    private val _state = MutableStateFlow(LocalVpnState())
    val state: StateFlow<LocalVpnState> = _state.asStateFlow()

    fun preparing() {
        _state.update { it.copy(phase = LocalVpnPhase.PREPARING, message = null) }
    }

    fun active(packages: Set<String>) {
        _state.update {
            it.copy(
                phase = LocalVpnPhase.ACTIVE,
                activePackages = packages,
                message = null,
            )
        }
    }

    fun stopping() {
        _state.update { it.copy(phase = LocalVpnPhase.STOPPING) }
    }

    fun stopped() {
        _state.update {
            it.copy(
                phase = LocalVpnPhase.STOPPED,
                activePackages = emptySet(),
                message = null,
            )
        }
    }

    fun revoked() {
        _state.update {
            it.copy(
                phase = LocalVpnPhase.REVOKED,
                activePackages = emptySet(),
                message = "Android turned off Muto's VPN.",
            )
        }
    }

    fun error(message: String) {
        _state.update {
            it.copy(
                phase = LocalVpnPhase.ERROR,
                activePackages = emptySet(),
                message = message,
            )
        }
    }
}
