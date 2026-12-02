package io.github.varadaraj772.muto.modules.firewall.vpn

import android.content.Context
import android.content.Intent
import android.net.VpnService
import androidx.core.content.ContextCompat
import io.github.varadaraj772.muto.modules.firewall.domain.LocalVpnPhase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

sealed interface VpnResult {
    data object Success : VpnResult
    data class NeedsPermission(val intent: Intent) : VpnResult
    data class Failure(val message: String) : VpnResult
}

/**
 * Starts, updates and stops [MutoVpnService]. The repository decides *when* to
 * ask for this; the controller only performs the operation and verifies that
 * the service reached the expected state.
 */
class LocalVpnController(context: Context) {

    private val appContext = context.applicationContext

    val state = LocalVpnRuntime.state

    /** Null means Muto is already prepared, non-null must be launched for consent. */
    fun consentIntent(): Intent? = runCatching { VpnService.prepare(appContext) }.getOrNull()

    fun needsPermission(): Boolean = consentIntent() != null

    suspend fun start(packages: Set<String>): VpnResult {
        if (packages.isEmpty()) return stop()
        val consent = consentIntent()
        if (consent != null) return VpnResult.NeedsPermission(consent)

        LocalVpnRuntime.preparing()
        val started = send(MutoVpnService.ACTION_START, packages)
        if (!started) {
            LocalVpnRuntime.error("Android didn't allow the VPN to start.")
            return VpnResult.Failure("Android didn't allow the VPN to start.")
        }
        return awaitActive(packages)
    }

    suspend fun update(packages: Set<String>): VpnResult {
        if (packages.isEmpty()) return stop()
        val current = state.value
        if (current.phase == LocalVpnPhase.ACTIVE && current.activePackages == packages) {
            return VpnResult.Success
        }
        return start(packages)
    }

    suspend fun stop(): VpnResult {
        val phase = state.value.phase
        if (phase == LocalVpnPhase.ERROR || phase == LocalVpnPhase.REVOKED) {
            LocalVpnRuntime.stopped()
            return VpnResult.Success
        }
        if (phase == LocalVpnPhase.IDLE || phase == LocalVpnPhase.STOPPED) {
            return VpnResult.Success
        }
        if (phase != LocalVpnPhase.STOPPING &&
            !send(MutoVpnService.ACTION_STOP, emptySet())
        ) {
            return VpnResult.Failure("Couldn't stop the VPN. Try again.")
        }
        val stopped = withTimeoutOrNull(STOP_TIMEOUT_MS) {
            state.first {
                it.phase == LocalVpnPhase.STOPPED ||
                    it.phase == LocalVpnPhase.IDLE ||
                    it.phase == LocalVpnPhase.REVOKED
            }
        }
        return if (stopped != null) VpnResult.Success
        else VpnResult.Failure("The VPN didn't stop. Try again.")
    }

    suspend fun reconcile(enabled: Boolean, packages: Set<String>): VpnResult {
        if (!enabled || packages.isEmpty()) return stop()
        val consent = consentIntent()
        if (consent != null) return VpnResult.NeedsPermission(consent)
        val current = state.value
        if (current.phase == LocalVpnPhase.ACTIVE && current.activePackages == packages) {
            return VpnResult.Success
        }
        return start(packages)
    }

    private suspend fun awaitActive(packages: Set<String>): VpnResult {
        val result = withTimeoutOrNull(START_TIMEOUT_MS) {
            state.first {
                (it.phase == LocalVpnPhase.ACTIVE && it.activePackages == packages) ||
                    it.phase == LocalVpnPhase.ERROR
            }
        }
        return when {
            result == null -> {
                LocalVpnRuntime.error("The VPN didn't start. Try again.")
                VpnResult.Failure("The VPN didn't start. Try again.")
            }
            result.phase == LocalVpnPhase.ERROR ->
                VpnResult.Failure(result.message ?: "Couldn't start the VPN.")
            result.activePackages != packages ->
                VpnResult.Failure("Some apps couldn't be added to the VPN.")
            else -> VpnResult.Success
        }
    }

    private fun send(action: String, packages: Set<String>): Boolean = runCatching {
        val intent = Intent(appContext, MutoVpnService::class.java)
            .setAction(action)
            .putStringArrayListExtra(MutoVpnService.EXTRA_PACKAGES, ArrayList(packages))
        if (action == MutoVpnService.ACTION_START) {
            ContextCompat.startForegroundService(appContext, intent)
        } else {
            appContext.startService(intent)
        }
        true
    }.getOrDefault(false)

    private companion object {
        const val START_TIMEOUT_MS = 15_000L
        const val STOP_TIMEOUT_MS = 8_000L
    }
}
