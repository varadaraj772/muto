package io.github.varadaraj772.muto.modules.firewall.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import io.github.varadaraj772.muto.modules.firewall.domain.FirewallPreferences
import io.github.varadaraj772.muto.modules.firewall.domain.FirewallSort
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

interface FirewallStore {
    val data: Flow<FirewallPreferences>

    suspend fun update(transform: (FirewallPreferences) -> FirewallPreferences)
}

private val Context.firewallDataStore by preferencesDataStore(name = "firewall_preferences")

class DataStoreFirewallStore(context: Context) : FirewallStore {

    private val dataStore = context.applicationContext.firewallDataStore

    override val data: Flow<FirewallPreferences> = dataStore.data
        .map { it.toFirewallPreferences() }
        .distinctUntilChanged()

    override suspend fun update(transform: (FirewallPreferences) -> FirewallPreferences) {
        dataStore.edit { stored ->
            val updated = transform(stored.toFirewallPreferences())
            stored[Keys.ENABLED] = updated.enabled
            stored[Keys.BLOCKED] = updated.blockedPackages
            stored[Keys.MANAGED] = updated.managedPackages
            stored[Keys.CHAIN_OWNED] = updated.chainOwnedByMuto
            stored[Keys.INCLUDE_SYSTEM] = updated.includeSystemApps
            stored[Keys.SORT] = updated.sort.name
            stored[Keys.LAST_RECONCILED] = updated.lastReconciledAt
        }
    }

    private fun androidx.datastore.preferences.core.Preferences.toFirewallPreferences(): FirewallPreferences =
        FirewallPreferences(
            enabled = this[Keys.ENABLED] ?: false,
            blockedPackages = this[Keys.BLOCKED].orEmpty(),
            managedPackages = this[Keys.MANAGED].orEmpty(),
            chainOwnedByMuto = this[Keys.CHAIN_OWNED] ?: false,
            includeSystemApps = this[Keys.INCLUDE_SYSTEM] ?: false,
            sort = runCatching { FirewallSort.valueOf(this[Keys.SORT] ?: "") }
                .getOrDefault(FirewallSort.NAME_ASC),
            lastReconciledAt = this[Keys.LAST_RECONCILED] ?: 0L,
        )

    private object Keys {
        val ENABLED = booleanPreferencesKey("firewall_enabled")
        val BLOCKED = stringSetPreferencesKey("firewall_blocked_packages")
        val MANAGED = stringSetPreferencesKey("firewall_managed_packages")
        val CHAIN_OWNED = booleanPreferencesKey("firewall_chain_owned")
        val INCLUDE_SYSTEM = booleanPreferencesKey("firewall_include_system")
        val SORT = stringPreferencesKey("firewall_sort")
        val LAST_RECONCILED = longPreferencesKey("firewall_last_reconciled")
    }
}

/** In-memory store used by unit tests and previews. */
class InMemoryFirewallStore(initial: FirewallPreferences = FirewallPreferences()) : FirewallStore {
    private val state = MutableStateFlow(initial)
    override val data: Flow<FirewallPreferences> = state

    override suspend fun update(transform: (FirewallPreferences) -> FirewallPreferences) {
        state.update(transform)
    }
}
