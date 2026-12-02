package io.github.varadaraj772.muto.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.varadaraj772.muto.core.AppContainer
import io.github.varadaraj772.muto.core.settings.AppSettings
import io.github.varadaraj772.muto.core.settings.ThemeMode
import io.github.varadaraj772.muto.modules.firewall.domain.FirewallEngineType
import io.github.varadaraj772.muto.modules.firewall.shizuku.ShizukuInfo
import io.github.varadaraj772.muto.modules.sound.SoundSnapshot
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class SettingsUiState(
    val settings: AppSettings = AppSettings(),
    val shizuku: ShizukuInfo = ShizukuInfo(),
    val sound: SoundSnapshot = SoundSnapshot(),
    val firewallEnabled: Boolean = false,
    val blockedCount: Int = 0,
    val firewallEngine: FirewallEngineType = FirewallEngineType.LOCAL_VPN,
)

class SettingsViewModel(
    private val container: AppContainer,
) : ViewModel() {

    private val settings = container.settingsRepository
    private val shizuku = container.shizukuManager
    private val sound = container.soundRepository
    private val firewall = container.firewallRepository

    val uiState: StateFlow<SettingsUiState> = combine(
        settings.settings,
        shizuku.state,
        sound.state,
        firewall.state,
    ) { appSettings, shizukuState, soundState, firewallState ->
        SettingsUiState(
            settings = appSettings,
            shizuku = shizukuState,
            sound = soundState,
            firewallEnabled = firewallState.preferences.enabled,
            blockedCount = firewallState.preferences.blockedPackages.size,
            firewallEngine = firewallState.engine,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = SettingsUiState(),
    )

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { settings.setThemeMode(mode) }
    }

    fun setDynamicColor(enabled: Boolean) {
        viewModelScope.launch { settings.setDynamicColor(enabled) }
    }

    fun refresh() {
        shizuku.refresh()
        sound.refresh()
    }

    fun openShizuku() = shizuku.openShizuku()

    fun openShizukuStore() = shizuku.openPlayStore()

    fun requestShizukuPermission() = shizuku.requestPermission()

    companion object {
        fun factory(container: AppContainer): ViewModelProvider.Factory = viewModelFactory {
            initializer { SettingsViewModel(container) }
        }
    }
}
