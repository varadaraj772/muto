package io.github.varadaraj772.muto.modules.firewall.setup

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.varadaraj772.muto.core.AppContainer
import io.github.varadaraj772.muto.modules.firewall.data.SetupProgress
import io.github.varadaraj772.muto.modules.firewall.domain.FirewallCapability
import io.github.varadaraj772.muto.modules.firewall.domain.OpResult
import io.github.varadaraj772.muto.modules.firewall.shizuku.ShizukuPermission
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class SetupWizardUiState(
    val loading: Boolean = true,
    val step: SetupStep = SetupStep.INTRO,
    val stepNumber: Int = 0,
    val stepCount: Int = 0,
    val showProgress: Boolean = false,
    val installed: Boolean = false,
    val running: Boolean = false,
    val permission: ShizukuPermission = ShizukuPermission.UNKNOWN,
    val hasEverConnected: Boolean = false,
    val supportsWirelessDebugging: Boolean = false,
    val capability: FirewallCapability = FirewallCapability.Unknown,
    val checkingSupport: Boolean = false,
    val statusMessage: String? = null,
    val guide: SetupGuide = SetupGuidance.forDevice(),
)

class SetupWizardViewModel(
    private val container: AppContainer,
) : ViewModel() {

    private val appContext = container.appContext
    private val shizukuManager = container.shizukuManager
    private val setupStore = container.setupStore
    private val firewallRepository = container.firewallRepository

    private val _state = MutableStateFlow(SetupWizardUiState())
    val uiState: StateFlow<SetupWizardUiState> = _state.asStateFlow()

    private val refreshMutex = Mutex()
    private var currentStep: SetupStep? = null
    private var probing = false
    private var probeFailed = false
    private var checkError: String? = null
    private var actionError: String? = null

    init {
        viewModelScope.launch {
            combine(shizukuManager.state, setupStore.data) { _, _ -> Unit }
                .collect { refreshInternal() }
        }
    }

    /** Called from ON_RESUME and the "Check again" actions. */
    fun refresh() {
        probeFailed = false
        checkError = null
        shizukuManager.refresh()
        viewModelScope.launch { refreshInternal() }
    }

    fun startSetup() {
        updateProgress { it.copy(introSeen = true) }
    }

    fun openInstallPage() {
        actionError = null
        if (!shizukuManager.openPlayStore()) {
            actionError = "Couldn't open the Play Store."
        }
        viewModelScope.launch { refreshInternal() }
    }

    fun openAboutPhone() {
        actionError = null
        if (!SetupSettings.openAboutPhone(appContext)) {
            actionError = "Couldn't open Settings."
        }
        viewModelScope.launch { refreshInternal() }
    }

    fun openDeveloperOptions() {
        actionError = null
        if (!SetupSettings.openDeveloperOptions(appContext)) {
            actionError = "Couldn't open Settings."
        }
        viewModelScope.launch { refreshInternal() }
    }

    fun confirmDeveloperOptions() {
        updateProgress { it.copy(developerOptionsConfirmed = true) }
    }

    fun confirmWirelessDebugging() {
        updateProgress { it.copy(wirelessDebuggingConfirmed = true) }
    }

    fun confirmPaired() {
        updateProgress { it.copy(pairedConfirmed = true) }
    }

    fun openShizuku() {
        actionError = null
        if (!shizukuManager.openShizuku()) {
            actionError = "Couldn't open Shizuku."
        }
        viewModelScope.launch { refreshInternal() }
    }

    fun requestPermission() {
        actionError = null
        shizukuManager.requestPermission()
        viewModelScope.launch { refreshInternal() }
    }

    fun checkAgain() {
        probeFailed = false
        checkError = null
        actionError = null
        shizukuManager.refresh()
        viewModelScope.launch { refreshInternal() }
    }

    private fun updateProgress(transform: (SetupProgress) -> SetupProgress) {
        actionError = null
        viewModelScope.launch {
            setupStore.update(transform)
            refreshInternal()
        }
    }

    private suspend fun refreshInternal() {
        refreshMutex.withLock {
            val shizuku = shizukuManager.state.value
            var progress = setupStore.data.first()

            if (shizuku.ready && !progress.hasEverConnected) {
                setupStore.update { it.copy(hasEverConnected = true) }
                progress = progress.copy(hasEverConnected = true)
            }

            var capability = firewallRepository.state.value.capability
            val shouldProbe = shizuku.ready &&
                shizuku.permission == ShizukuPermission.GRANTED &&
                capability == FirewallCapability.Unknown &&
                !probing &&
                !probeFailed

            if (shouldProbe) {
                probing = true
                currentStep = SetupStep.CHECKING_SUPPORT
                _state.update {
                    it.copy(
                        step = SetupStep.CHECKING_SUPPORT,
                        checkingSupport = true,
                        showProgress = false,
                        statusMessage = null,
                    )
                }
                when (val result = firewallRepository.prepare(probeNow = true)) {
                    is OpResult.Failure -> {
                        probeFailed = true
                        checkError = "Couldn't check this phone. Try again."
                    }
                    is OpResult.Success -> checkError = null
                }
                probing = false
                firewallRepository.clearFeedback()
                capability = firewallRepository.state.value.capability
            }

            val signals = SetupSignals(
                installed = shizuku.installed,
                running = shizuku.running,
                permission = shizuku.permission,
                developerOptionsEnabled = DeviceSetupSignals.developerOptionsEnabled(appContext),
                wirelessDebuggingEnabled = DeviceSetupSignals.wirelessDebuggingEnabled(appContext),
                supportsWirelessDebugging = DeviceSetupSignals.supportsWirelessDebugging(),
                capability = capability,
            )
            val steps = SetupPlanner.buildSteps(signals, progress)
            val step = SetupPlanner.resolveStep(steps, currentStep, signals, progress)
            val stepChanged = step != currentStep
            currentStep = step
            if (stepChanged) {
                actionError = null
                if (step != SetupStep.CHECKING_SUPPORT) checkError = null
            }

            val displaySteps = steps.filter { it != SetupStep.INTRO }
            val index = displaySteps.indexOf(step)

            _state.value = SetupWizardUiState(
                loading = false,
                step = step,
                stepNumber = if (index >= 0) index + 1 else 0,
                stepCount = displaySteps.size,
                showProgress = step != SetupStep.INTRO &&
                    step != SetupStep.COMPLETE &&
                    step != SetupStep.UNSUPPORTED &&
                    displaySteps.size > 1,
                installed = shizuku.installed,
                running = shizuku.running,
                permission = shizuku.permission,
                hasEverConnected = progress.hasEverConnected,
                supportsWirelessDebugging = signals.supportsWirelessDebugging,
                capability = capability,
                checkingSupport = step == SetupStep.CHECKING_SUPPORT && checkError == null,
                statusMessage = statusFor(step, capability, shizuku.permission),
                guide = SetupGuidance.forDevice(),
            )
        }
    }

    private fun statusFor(
        step: SetupStep,
        capability: FirewallCapability,
        permission: ShizukuPermission,
    ): String? = when (step) {
        SetupStep.PERMISSION ->
            if (permission == ShizukuPermission.DENIED) "Muto needs permission to continue." else null
        SetupStep.CHECKING_SUPPORT -> checkError
        SetupStep.UNSUPPORTED -> capability.detail
        else -> actionError
    }

    companion object {
        fun factory(container: AppContainer): ViewModelProvider.Factory = viewModelFactory {
            initializer { SetupWizardViewModel(container) }
        }
    }
}
