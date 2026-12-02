package io.github.varadaraj772.muto.modules.firewall.domain

import kotlinx.coroutines.flow.StateFlow

/**
 * Privileged firewall operations. Implemented by a Shizuku UserService client;
 * the repository depends only on this contract, so it can be tested with a fake.
 */
interface FirewallEngine {
    val connection: StateFlow<EngineConnection>

    suspend fun connect(): OpResult<Unit>

    suspend fun disconnect()

    suspend fun probeCapability(): OpResult<FirewallCapability>

    suspend fun chainState(): OpResult<ChainState>

    suspend fun setChainEnabled(enabled: Boolean): OpResult<Unit>

    suspend fun isAllowed(packageName: String): OpResult<Boolean>

    suspend fun setAllowed(packageName: String, allowed: Boolean): OpResult<Unit>
}

/** Data source for installed applications, abstracted for tests and caching. */
interface InstalledAppsSource {
    suspend fun load(force: Boolean = false): List<FirewallApp>

    suspend fun find(packageName: String): FirewallApp?
}
