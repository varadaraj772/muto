package io.github.varadaraj772.muto.modules.firewall.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

/**
 * Setup progress that cannot always be derived from Android settings.
 *
 * Actual device state always wins; these flags only cover manual confirmations
 * on OEM builds where a setting is not readable, plus "this device has managed
 * to run Shizuku before" so a reboot does not force pairing again.
 */
data class SetupProgress(
    val introSeen: Boolean = false,
    val developerOptionsConfirmed: Boolean = false,
    val wirelessDebuggingConfirmed: Boolean = false,
    val pairedConfirmed: Boolean = false,
    val hasEverConnected: Boolean = false,
)

interface SetupStore {
    val data: Flow<SetupProgress>

    suspend fun update(transform: (SetupProgress) -> SetupProgress)
}

private val Context.setupDataStore by preferencesDataStore(name = "setup_progress")

class DataStoreSetupStore(context: Context) : SetupStore {

    private val dataStore = context.applicationContext.setupDataStore

    override val data: Flow<SetupProgress> = dataStore.data
        .map { stored ->
            SetupProgress(
                introSeen = stored[Keys.INTRO_SEEN] ?: false,
                developerOptionsConfirmed = stored[Keys.DEVELOPER_OPTIONS] ?: false,
                wirelessDebuggingConfirmed = stored[Keys.WIRELESS_DEBUGGING] ?: false,
                pairedConfirmed = stored[Keys.PAIRED] ?: false,
                hasEverConnected = stored[Keys.EVER_CONNECTED] ?: false,
            )
        }
        .distinctUntilChanged()

    override suspend fun update(transform: (SetupProgress) -> SetupProgress) {
        dataStore.edit { stored ->
            val updated = transform(
                SetupProgress(
                    introSeen = stored[Keys.INTRO_SEEN] ?: false,
                    developerOptionsConfirmed = stored[Keys.DEVELOPER_OPTIONS] ?: false,
                    wirelessDebuggingConfirmed = stored[Keys.WIRELESS_DEBUGGING] ?: false,
                    pairedConfirmed = stored[Keys.PAIRED] ?: false,
                    hasEverConnected = stored[Keys.EVER_CONNECTED] ?: false,
                )
            )
            stored[Keys.INTRO_SEEN] = updated.introSeen
            stored[Keys.DEVELOPER_OPTIONS] = updated.developerOptionsConfirmed
            stored[Keys.WIRELESS_DEBUGGING] = updated.wirelessDebuggingConfirmed
            stored[Keys.PAIRED] = updated.pairedConfirmed
            stored[Keys.EVER_CONNECTED] = updated.hasEverConnected
        }
    }

    private object Keys {
        val INTRO_SEEN = booleanPreferencesKey("setup_intro_seen")
        val DEVELOPER_OPTIONS = booleanPreferencesKey("setup_developer_options_confirmed")
        val WIRELESS_DEBUGGING = booleanPreferencesKey("setup_wireless_debugging_confirmed")
        val PAIRED = booleanPreferencesKey("setup_paired_confirmed")
        val EVER_CONNECTED = booleanPreferencesKey("setup_ever_connected")
    }
}

/** In-memory implementation used by tests. */
class InMemorySetupStore(initial: SetupProgress = SetupProgress()) : SetupStore {
    private val state = MutableStateFlow(initial)
    override val data: Flow<SetupProgress> = state

    override suspend fun update(transform: (SetupProgress) -> SetupProgress) {
        state.update(transform)
    }
}
