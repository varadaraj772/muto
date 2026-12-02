package io.github.varadaraj772.muto.core

import android.content.Context
import io.github.varadaraj772.muto.core.settings.SettingsRepository
import io.github.varadaraj772.muto.modules.firewall.data.DataStoreFirewallStore
import io.github.varadaraj772.muto.modules.firewall.data.DataStoreSetupStore
import io.github.varadaraj772.muto.modules.firewall.data.InstalledAppsRepository
import io.github.varadaraj772.muto.modules.firewall.domain.FirewallRepository
import io.github.varadaraj772.muto.modules.firewall.shizuku.ShizukuManager
import io.github.varadaraj772.muto.modules.firewall.shizuku.UserServiceFirewallEngine
import io.github.varadaraj772.muto.modules.sound.SoundRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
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
    val firewallRepository = FirewallRepository(
        store = DataStoreFirewallStore(appContext),
        engine = firewallEngine,
        apps = installedApps,
        scope = scope,
    )

    init {
        // Reconcile saved rules whenever Shizuku becomes usable, and drop stale
        // "blocked" claims as soon as it goes away.
        scope.launch {
            shizukuManager.state
                .map { it.ready }
                .distinctUntilChanged()
                .collect { ready ->
                    if (ready) {
                        setupStore.update { it.copy(hasEverConnected = true) }
                        firewallRepository.prepare(probeNow = false)
                    } else {
                        firewallEngine.disconnect()
                        firewallRepository.onPrivilegedServiceLost()
                    }
                }
        }
    }
}
