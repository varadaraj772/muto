package io.github.varadaraj772.muto.modules.firewall.setup

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.varadaraj772.muto.core.AppContainer
import io.github.varadaraj772.muto.core.ui.components.LoadingBlock
import io.github.varadaraj772.muto.core.ui.components.screenWindowInsets
import io.github.varadaraj772.muto.core.ui.icons.MutoIcons
import io.github.varadaraj772.muto.modules.firewall.domain.FirewallCapability

@Composable
fun SetupWizardScreen(
    container: AppContainer,
    onClose: () -> Unit,
    onOpenFirewall: () -> Unit,
) {
    val viewModel: SetupWizardViewModel = viewModel(factory = SetupWizardViewModel.factory(container))
    val ui by viewModel.uiState.collectAsStateWithLifecycle()
    var helpStep by remember { mutableStateOf<SetupStep?>(null) }

    LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
        viewModel.refresh()
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.surface,
        contentWindowInsets = screenWindowInsets(),
        topBar = {
            TopAppBar(
                title = {},
                navigationIcon = {
                    IconButton(onClick = onClose) {
                        Icon(
                            painter = painterResource(MutoIcons.Clear),
                            contentDescription = "Close setup",
                        )
                    }
                },
                actions = {
                    if (ui.step.hasHelp()) {
                        IconButton(onClick = { helpStep = ui.step }) {
                            Icon(
                                painter = painterResource(MutoIcons.Help),
                                contentDescription = "Setup help",
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                ),
            )
        },
    ) { padding ->
        if (ui.loading) {
            LoadingBlock(
                label = "Checking your phone…",
                modifier = Modifier.padding(padding),
            )
            return@Scaffold
        }

        Box(modifier = Modifier.fillMaxSize().padding(padding)) {
            Column(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .widthIn(max = 560.dp)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp, vertical = 8.dp),
            ) {
                if (ui.showProgress) {
                    StepProgress(ui)
                    Spacer(Modifier.height(28.dp))
                } else {
                    Spacer(Modifier.height(16.dp))
                }

                SetupHero(step = ui.step)
                Spacer(Modifier.height(26.dp))

                Text(
                    text = ui.step.title(ui),
                    style = MaterialTheme.typography.headlineMediumEmphasized,
                    textAlign = TextAlign.Start,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = ui.step.description(ui),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                if (ui.step == SetupStep.PAIR) {
                    Spacer(Modifier.height(22.dp))
                    PairInstructions()
                }

                if (ui.step == SetupStep.CHECKING_SUPPORT && ui.checkingSupport) {
                    Spacer(Modifier.height(22.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        CircularWavyProgressIndicator(modifier = Modifier.size(22.dp))
                        Text(
                            text = "Checking support…",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                val status = ui.statusMessage ?: if (ui.step == SetupStep.START && !ui.running) {
                    "Shizuku isn't running."
                } else {
                    null
                }
                if (status != null && ui.step != SetupStep.UNSUPPORTED) {
                    Spacer(Modifier.height(16.dp))
                    Text(
                        text = status,
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (ui.step.isErrorShowing()) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }

                Spacer(Modifier.height(36.dp))
                SetupActions(
                    ui = ui,
                    viewModel = viewModel,
                    onClose = onClose,
                    onOpenFirewall = onOpenFirewall,
                    onShowHelp = { helpStep = ui.step },
                )
                Spacer(Modifier.height(40.dp))
            }
        }
    }

    helpStep?.let { step ->
        SetupHelpDialog(
            step = step,
            guide = ui.guide,
            capability = ui.capability,
            supportsWirelessDebugging = ui.supportsWirelessDebugging,
            onDismiss = { helpStep = null },
        )
    }
}

@Composable
private fun StepProgress(ui: SetupWizardUiState) {
    val fraction = if (ui.stepCount == 0) 0f else {
        ui.stepNumber.toFloat() / ui.stepCount.toFloat()
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        LinearWavyProgressIndicator(
            progress = { fraction.coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxWidth().height(6.dp),
            color = MaterialTheme.colorScheme.primary,
            trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
        )
        Text(
            text = "Step ${ui.stepNumber} of ${ui.stepCount}",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun SetupHero(step: SetupStep) {
    Box(
        modifier = Modifier
            .size(96.dp)
            .background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(step.icon()),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.size(44.dp),
        )
    }
}

@Composable
private fun PairInstructions() {
    val steps = listOf(
        "Open Wireless debugging in Android settings.",
        "Tap Pair device with pairing code.",
        "Enter the code in the Shizuku notification.",
    )
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        steps.forEachIndexed { index, text ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .background(MaterialTheme.colorScheme.surfaceContainerHighest, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "${index + 1}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(
                    text = text,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }
}

@Composable
private fun SetupActions(
    ui: SetupWizardUiState,
    viewModel: SetupWizardViewModel,
    onClose: () -> Unit,
    onOpenFirewall: () -> Unit,
    onShowHelp: () -> Unit,
) {
    when (ui.step) {
        SetupStep.INTRO -> PrimaryAction("Get started", viewModel::startSetup)

        SetupStep.INSTALL -> {
            PrimaryAction("Install Shizuku", viewModel::openInstallPage)
            SecondaryAction("Check again", viewModel::checkAgain)
        }

        SetupStep.DEVELOPER_OPTIONS -> {
            PrimaryAction("Open settings", viewModel::openAboutPhone)
            SecondaryAction("Already enabled", viewModel::confirmDeveloperOptions)
        }

        SetupStep.WIRELESS_DEBUGGING -> {
            PrimaryAction("Open settings", viewModel::openDeveloperOptions)
            SecondaryAction("Already on", viewModel::confirmWirelessDebugging)
        }

        SetupStep.PAIR -> {
            PrimaryAction("Open Shizuku", viewModel::openShizuku)
            SecondaryAction("Already paired", viewModel::confirmPaired)
        }

        SetupStep.START -> {
            PrimaryAction("Open Shizuku", viewModel::openShizuku)
            SecondaryAction("Check again", viewModel::checkAgain)
        }

        SetupStep.PERMISSION -> {
            PrimaryAction("Allow Muto", viewModel::requestPermission)
            SecondaryAction("Open Shizuku", viewModel::openShizuku)
        }

        SetupStep.CHECKING_SUPPORT -> {
            if (!ui.checkingSupport && ui.statusMessage != null) {
                PrimaryAction("Try again", viewModel::checkAgain)
            }
        }

        SetupStep.COMPLETE -> {
            PrimaryAction("Open App Firewall", onOpenFirewall)
            SecondaryAction("Close", onClose)
        }

        SetupStep.UNSUPPORTED -> {
            PrimaryAction("Close", onClose)
            SecondaryAction("Learn more", onShowHelp)
        }
    }
}

@Composable
private fun PrimaryAction(label: String, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
        shapes = ButtonDefaults.shapesFor(56.dp),
        contentPadding = ButtonDefaults.contentPaddingFor(56.dp),
    ) {
        Text(label, style = ButtonDefaults.textStyleFor(56.dp))
    }
}

@Composable
private fun SecondaryAction(label: String, onClick: () -> Unit) {
    TextButton(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(label)
    }
}

private fun SetupStep.title(ui: SetupWizardUiState): String = when (this) {
    SetupStep.INTRO -> "Let's set up your firewall"
    SetupStep.INSTALL -> "Install Shizuku"
    SetupStep.DEVELOPER_OPTIONS -> "Enable Developer Options"
    SetupStep.WIRELESS_DEBUGGING -> "Turn on Wireless Debugging"
    SetupStep.PAIR -> "Connect Shizuku"
    SetupStep.START -> if (ui.hasEverConnected) "Reconnect Shizuku" else "Start Shizuku"
    SetupStep.PERMISSION -> "Allow Muto"
    SetupStep.CHECKING_SUPPORT -> "Checking your phone"
    SetupStep.COMPLETE -> "You're all set"
    SetupStep.UNSUPPORTED -> "This phone can't run the firewall"
}

private fun SetupStep.description(ui: SetupWizardUiState): String = when (this) {
    SetupStep.INTRO ->
        "A quick setup lets Muto manage internet access for individual apps."
    SetupStep.INSTALL ->
        "Muto needs Shizuku to manage app internet access."
    SetupStep.DEVELOPER_OPTIONS ->
        "Tap ${ui.guide.buildNumberLabel} seven times in About phone."
    SetupStep.WIRELESS_DEBUGGING ->
        "Find Wireless debugging in Developer options and turn it on."
    SetupStep.PAIR ->
        "Pair your phone once to let Muto work."
    SetupStep.START ->
        when {
            !ui.supportsWirelessDebugging ->
                "Start Shizuku from your computer, then come back."
            ui.hasEverConnected ->
                "Start Shizuku again to reconnect Muto."
            else ->
                "Press Start in Shizuku, then come back."
        }
    SetupStep.PERMISSION ->
        "Allow Muto to manage internet access for your apps."
    SetupStep.CHECKING_SUPPORT ->
        "This only takes a moment."
    SetupStep.COMPLETE ->
        "Muto is ready to manage app internet access."
    SetupStep.UNSUPPORTED ->
        "This Android build doesn't support the firewall."
}

private fun SetupStep.icon(): Int = when (this) {
    SetupStep.INTRO -> MutoIcons.Firewall
    SetupStep.INSTALL -> MutoIcons.Install
    SetupStep.DEVELOPER_OPTIONS -> MutoIcons.DeveloperOptions
    SetupStep.WIRELESS_DEBUGGING -> MutoIcons.WirelessDebugging
    SetupStep.PAIR -> MutoIcons.Pair
    SetupStep.START -> MutoIcons.Start
    SetupStep.PERMISSION -> MutoIcons.ShizukuAccess
    SetupStep.CHECKING_SUPPORT -> MutoIcons.Firewall
    SetupStep.COMPLETE -> MutoIcons.CheckCircle
    SetupStep.UNSUPPORTED -> MutoIcons.Error
}

private fun SetupStep.hasHelp(): Boolean = when (this) {
    SetupStep.INSTALL,
    SetupStep.DEVELOPER_OPTIONS,
    SetupStep.WIRELESS_DEBUGGING,
    SetupStep.START,
    SetupStep.PERMISSION,
    -> true

    else -> false
}

private fun SetupStep.isErrorShowing(): Boolean = when (this) {
    SetupStep.PERMISSION,
    SetupStep.CHECKING_SUPPORT,
    SetupStep.UNSUPPORTED,
    -> true

    else -> false
}

@Composable
private fun SetupHelpDialog(
    step: SetupStep,
    guide: SetupGuide,
    capability: FirewallCapability,
    supportsWirelessDebugging: Boolean,
    onDismiss: () -> Unit,
) {
    val content = helpContent(step, guide, capability, supportsWirelessDebugging)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(content.first) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                content.second.forEach { line ->
                    Text(line, style = MaterialTheme.typography.bodyMedium)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Got it") }
        },
    )
}

private fun helpContent(
    step: SetupStep,
    guide: SetupGuide,
    capability: FirewallCapability,
    supportsWirelessDebugging: Boolean,
): Pair<String, List<String>> = when (step) {
    SetupStep.INSTALL -> "Installing Shizuku" to listOf(
        "Muto opens the official Play Store listing.",
        "If the Play Store isn't available, it opens its web listing.",
        "Muto never downloads or installs APKs itself.",
    )

    SetupStep.DEVELOPER_OPTIONS -> "Find Developer Options" to listOf(
        guide.aboutPhonePath,
        "Tap ${guide.buildNumberLabel} seven times.",
        "Then open ${guide.developerOptionsPath.removePrefix("Settings → ")}.",
    )

    SetupStep.WIRELESS_DEBUGGING -> "Find Wireless Debugging" to listOf(
        guide.developerOptionsPath,
        "Open Wireless debugging and turn it on.",
    )

    SetupStep.START -> if (supportsWirelessDebugging) {
        "Start Shizuku" to listOf(
            "Open Shizuku and follow its start instructions.",
            "Come back to Muto when Shizuku is running.",
        )
    } else {
        "Start Shizuku from a computer" to listOf(
            "Enable USB debugging on your phone.",
            "Connect it to a computer and follow Shizuku's setup steps.",
            "Open Shizuku, press Start, then come back to Muto.",
        )
    }

    SetupStep.PERMISSION -> "Allow Muto in Shizuku" to listOf(
        "Allow Muto when Shizuku asks.",
        "If no prompt appears, open Shizuku.",
        "Go to Authorized apps and allow Muto there.",
    )

    SetupStep.UNSUPPORTED -> "Why this happens" to listOf(
        capability.detail ?: "Your Android build doesn't expose the firewall commands Muto needs.",
        "Muto won't enable a firewall it can't verify.",
    )

    else -> "Setup help" to listOf(
        "Follow the steps on screen.",
        "You can close setup and continue later.",
    )
}
