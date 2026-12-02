package io.github.varadaraj772.muto.modules.sound.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.varadaraj772.muto.core.AppContainer
import io.github.varadaraj772.muto.modules.sound.Placement
import io.github.varadaraj772.muto.modules.sound.Scenario
import io.github.varadaraj772.muto.modules.sound.SoundRepository
import io.github.varadaraj772.muto.modules.sound.SoundSnapshot
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

enum class RingerChoice(val storageValue: String, val label: String) {
    SILENT(Scenario.SILENT, "Silent"),
    VIBRATE(Scenario.VIBRATE, "Vibrate"),
    RING(Scenario.RING, "Ring"),
}

data class SoundScenario(
    val placement: Placement,
    val screenOn: Boolean,
    val title: String,
    val description: String,
) {
    val key: String get() = Scenario.key(placement, screenOn)
}

val SoundScenarios: List<SoundScenario> = listOf(
    SoundScenario(Placement.TABLE, false, "On a table, screen off", "Resting flat and locked. Ring so you can hear it."),
    SoundScenario(Placement.TABLE, true, "On a table, screen on", "Awake on a desk. Usually a gentle vibration."),
    SoundScenario(Placement.HAND, false, "In hand, screen off", "Carried while locked. A quiet buzz is enough."),
    SoundScenario(Placement.HAND, true, "In hand, screen on", "You're looking at it. Keep alerts quiet."),
    SoundScenario(Placement.POCKET, false, "Pocket or bag, screen off", "Tucked away and locked. Ring to reach you."),
    SoundScenario(Placement.POCKET, true, "Pocket or bag, screen on", "Accidental wake. Stay silent."),
)

sealed interface SoundEvent {
    data object OpenPolicyAccess : SoundEvent
    data object RequestNotificationPermission : SoundEvent
    data object OpenBatterySettings : SoundEvent
}

data class SoundUiState(
    val sound: SoundSnapshot = SoundSnapshot(),
    val scenarios: Map<String, String> = emptyMap(),
    val notificationsGranted: Boolean = true,
)

class SoundViewModel(
    private val container: AppContainer,
) : ViewModel() {

    private val repository: SoundRepository = container.soundRepository

    private val _state = MutableStateFlow(readState())
    val state: StateFlow<SoundUiState> = _state.asStateFlow()

    private val _events = MutableSharedFlow<SoundEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<SoundEvent> = _events.asSharedFlow()

    init {
        viewModelScope.launch {
            repository.state.collect { snapshot ->
                _state.value = _state.value.copy(
                    sound = snapshot,
                    scenarios = readScenarios(),
                    notificationsGranted = notificationsGranted(),
                )
            }
        }
    }

    fun refresh() {
        repository.refresh()
        _state.value = readState()
    }

    fun setEnabled(enabled: Boolean) {
        if (enabled && !repository.state.value.policyAccessGranted) {
            _events.tryEmit(SoundEvent.OpenPolicyAccess)
            return
        }
        if (enabled && !notificationsGranted()) {
            _events.tryEmit(SoundEvent.RequestNotificationPermission)
        }
        repository.setEnabled(enabled)
        _state.value = readState()
    }

    fun togglePause() {
        repository.togglePause()
        _state.value = readState()
    }

    fun setMode(scenario: SoundScenario, choice: RingerChoice) {
        repository.setScenario(scenario.placement, scenario.screenOn, choice.storageValue)
        _state.value = readState()
    }

    fun requestBatterySettings() {
        _events.tryEmit(SoundEvent.OpenBatterySettings)
    }

    fun onNotificationPermissionResult() {
        _state.value = readState()
    }

    private fun readState(): SoundUiState = SoundUiState(
        sound = repository.state.value,
        scenarios = readScenarios(),
        notificationsGranted = notificationsGranted(),
    )

    private fun readScenarios(): Map<String, String> = SoundScenarios.associate { scenario ->
        scenario.key to repository.scenario(scenario.placement, scenario.screenOn)
    }

    private fun notificationsGranted(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return ContextCompat.checkSelfPermission(
            container.appContext,
            Manifest.permission.POST_NOTIFICATIONS,
        ) == PackageManager.PERMISSION_GRANTED
    }

    companion object {
        fun factory(container: AppContainer): ViewModelProvider.Factory = viewModelFactory {
            initializer { SoundViewModel(container) }
        }
    }
}
