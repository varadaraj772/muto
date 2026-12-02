package io.github.varadaraj772.muto.core

import android.content.Context
import io.github.varadaraj772.muto.core.settings.SettingsRepository
import io.github.varadaraj772.muto.modules.firewall.data.DataStoreFirewallStore
import io.github.varadaraj772.muto.modules.firewall.data.DataStoreSetupStore
import io.github.varadaraj772.muto.modules.firewall.data.InstalledAppsRepository
import io.github.varadaraj772.muto.modules.firewall.domain.FirewallEngineType
import io.github.varadaraj772.muto.modules.firewall.domain.FirewallRepository
import io.github.varadaraj772.muto.modules.firewall.shizuku.ShizukuManager
import io.github.varadaraj772.muto.modules.firewall.shizuku.UserServiceFirewallEngine
import io.github.varadaraj772.muto.modules.firewall.vpn.LocalVpnController
import io.github.varadaraj772.muto.modules.sound.SoundRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * Manual dependency container. Deliberately lightweight: one process-lifetime
 * scope, one instance of each repository, no DI framework.
 */
class AppContainer(context: Context) {

    val appContext: Context = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val settingsRepository = SettingsRepository(appContext)
    val shizukuManager = ShizukuManager(appContext)
    val installedApps = InstalledAppsRepository(appContext)
    val setupStore = DataStoreSetupStore(appContext)
    val soundRepository = SoundRepository(appContext)

    private val firewallEngine = UserServiceFirewallEngine(appContext)
    val localVpnController = LocalVpnController(appContext)
    val firewallRepository = FirewallRepository(
        store = DataStoreFirewallStore(appContext),
        shizuku = firewallEngine,
        vpn = localVpnController,
        apps = installedApps,
        scope = scope,
    )

    init {
        // Reconcile Shizuku rules when Shizuku is usable. The engine check is
        // deliberate: a local-VPN user must not have Shizuku touched at all.
        scope.launch {
            combine(
                shizukuManager.state.map { it.ready }.distinctUntilChanged(),
                firewallRepository.state.map { it.preferences.engine }.distinctUntilChanged(),
            ) { ready, engine -> ready to engine }
                .collect { (ready, engine) ->
                    if (ready) {
                        setupStore.update { it.copy(hasEverConnected = true) }
                        if (engine == FirewallEngineType.SHIZUKU) {
                            firewallRepository.prepare(probeNow = false)
                        }
                    } else {
                        firewallEngine.disconnect()
                        firewallRepository.onPrivilegedServiceLost()
                    }
                }
        }
    }
}
