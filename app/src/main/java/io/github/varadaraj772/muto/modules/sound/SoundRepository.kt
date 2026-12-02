package io.github.varadaraj772.muto.modules.sound

import android.app.NotificationManager
import android.content.Context
import android.content.SharedPreferences
import android.os.PowerManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class SoundSnapshot(
    val enabled: Boolean = false,
    val pausedUntil: Long = 0L,
    val debugState: String? = null,
    val policyAccessGranted: Boolean = false,
    val batteryUnrestricted: Boolean = false,
) {
    val isPaused: Boolean get() = System.currentTimeMillis() < pausedUntil
}

/**
 * Keeps the legacy sound preferences and the two system grants in one observable
 * snapshot so Home, Settings and the Sound module never disagree.
 */
class SoundRepository(context: Context) {

    private val appContext = context.applicationContext
    private val preferences = SoundPreferences(appContext)
    private val notificationManager = appContext.getSystemService(NotificationManager::class.java)
    private val powerManager = appContext.getSystemService(PowerManager::class.java)

    private val _state = MutableStateFlow(readState())
    val state: StateFlow<SoundSnapshot> = _state.asStateFlow()

    private val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
        _state.value = readState()
    }

    init {
        preferences.registerListener(listener)
        refresh()
    }

    fun refresh() {
        // Preserve Muto 1.x behaviour: if policy access is revoked, the service stops.
        if (preferences.isEnabled() && !notificationManager.isNotificationPolicyAccessGranted) {
            preferences.setEnabled(false)
            MutoService.stop(appContext)
        }
        _state.value = readState()
    }

    fun setEnabled(enabled: Boolean): Boolean {
        if (enabled && !notificationManager.isNotificationPolicyAccessGranted) {
            _state.value = readState()
            return false
        }
        preferences.setEnabled(enabled)
        if (enabled) {
            runCatching { MutoService.start(appContext) }
        } else {
            MutoService.stop(appContext)
        }
        _state.value = readState()
        return true
    }

    fun togglePause() {
        if (preferences.isPaused()) {
            preferences.clearPause()
        } else {
            preferences.setPausedUntil(
                System.currentTimeMillis() + SoundPreferences.PAUSE_DURATION_MS,
            )
        }
        _state.value = readState()
    }

    fun scenario(placement: Placement, screenOn: Boolean): String =
        preferences.scenarioFor(placement, screenOn)

    fun setScenario(placement: Placement, screenOn: Boolean, mode: String) {
        preferences.setScenario(placement, screenOn, mode)
        _state.value = readState()
    }

    fun close() {
        preferences.unregisterListener(listener)
    }

    private fun readState(): SoundSnapshot = SoundSnapshot(
        enabled = preferences.isEnabled(),
        pausedUntil = preferences.pausedUntil(),
        debugState = preferences.debugState(),
        policyAccessGranted = notificationManager.isNotificationPolicyAccessGranted,
        batteryUnrestricted = powerManager.isIgnoringBatteryOptimizations(appContext.packageName),
    )
}
