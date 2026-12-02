package io.github.varadaraj772.muto.modules.firewall.ui

import io.github.varadaraj772.muto.core.ui.icons.MutoIcons

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.varadaraj772.muto.R
import io.github.varadaraj772.muto.core.AppContainer
import io.github.varadaraj772.muto.core.ui.components.BannerTone
import io.github.varadaraj772.muto.core.ui.components.IconBadge
import io.github.varadaraj772.muto.core.ui.components.InlineBanner
import io.github.varadaraj772.muto.core.ui.components.PillTone
import io.github.varadaraj772.muto.core.ui.components.StatusPill
import io.github.varadaraj772.muto.core.ui.components.screenWindowInsets
import io.github.varadaraj772.muto.modules.firewall.domain.FirewallCapability
import io.github.varadaraj772.muto.modules.firewall.shizuku.ShizukuPermission

@Composable
fun FirewallSetupScreen(
    container: AppContainer,
    onBack: () -> Unit,
    onDone: () -> Unit,
) {
    val viewModel: FirewallViewModel = viewModel(factory = FirewallViewModel.factory(container))
    val ui by viewModel.uiState.collectAsStateWithLifecycle()

    val installed = ui.shizuku.installed
    val running = ui.shizuku.running
    val permitted = ui.shizuku.permission == ShizukuPermission.GRANTED
    val capabilityChecked = ui.capability != FirewallCapability.Unknown
    val supported = capabilityChecked && ui.capability.supported

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.surface,
        contentWindowInsets = screenWindowInsets(),
        topBar = {
            TopAppBar(
                title = { Text("Firewall setup") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            painter = painterResource(MutoIcons.Back),
                            contentDescription = "Back",
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = {
                            viewModel.refreshShizuku()
                            viewModel.retry()
                        },
                    ) {
                        Icon(
                            painter = painterResource(MutoIcons.Refresh),
                            contentDescription = "Check again",
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                ),
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 40.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    IconBadge(
                        icon = MutoIcons.Firewall,
                        contentDescription = null,
                        size = 64.dp,
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                    Text(
                        text = "Internet control, without root.",
                        style = MaterialTheme.typography.headlineMediumEmphasized,
                    )
                    Text(
                        text = "Muto asks Shizuku to apply per-app internet rules. " +
                            "Shizuku runs with the same access as ADB — no root required.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            item {
                SetupStep(
                    number = 1,
                    title = "Install Shizuku",
                    description = "Shizuku is a free, open-source helper app. " +
                        "Install it from the Play Store or shizuku.rikka.app.",
                    complete = installed,
                    status = if (installed) "Installed" else "Not installed",
                    actionLabel = if (installed) "Open Shizuku" else "Get Shizuku",
                    onAction = {
                        if (installed) viewModel.openShizuku() else viewModel.openShizukuStore()
                    },
                )
            }

            item {
                SetupStep(
                    number = 2,
                    title = "Start Shizuku",
                    description = "Open Shizuku and start it with wireless debugging " +
                        "(Android 11+) or root. Wireless debugging needs to be started again " +
                        "after each reboot.",
                    complete = running,
                    status = when {
                        running -> "Running"
                        installed -> "Not running"
                        else -> "Waiting for step 1"
                    },
                    actionLabel = if (installed) "Open Shizuku" else null,
                    onAction = if (installed) ({ viewModel.openShizuku() }) else null,
                    actionSecondaryLabel = "Check again",
                    onSecondaryAction = { viewModel.refreshShizuku() },
                )
            }

            item {
                SetupStep(
                    number = 3,
                    title = "Allow Muto",
                    description = if (ui.shizuku.shouldShowRationale) {
                        "Shizuku didn't show a prompt. Open Shizuku, go to Authorized apps, " +
                            "and allow Muto there."
                    } else {
                        "Shizuku will ask once. Muto only uses access for the App Firewall."
                    },
                    complete = permitted,
                    status = when {
                        permitted -> "Allowed"
                        running -> "Permission needed"
                        else -> "Waiting for step 2"
                    },
                    actionLabel = if (running && !permitted) "Allow access" else null,
                    onAction = if (running && !permitted) ({ viewModel.requestShizukuPermission() }) else null,
                    actionSecondaryLabel = if (running) "Open Shizuku" else null,
                    onSecondaryAction = if (running) ({ viewModel.openShizuku() }) else null,
                )
            }

            item {
                SetupStep(
                    number = 4,
                    title = "Check device support",
                    description = when {
                        !capabilityChecked -> "Muto checks the firewall commands before it " +
                            "turns anything on. If this build doesn't support them, the firewall " +
                            "stays off."
                        supported -> "This device supports per-app internet rules."
                        else -> ui.capability.detail
                            ?: "This Android build doesn't support the firewall commands Muto needs."
                    },
                    complete = supported,
                    status = when {
                        !permitted -> "Waiting for step 3"
                        !capabilityChecked -> "Not checked"
                        supported -> "Supported"
                        else -> "Not supported"
                    },
                    actionLabel = if (permitted && !supported) "Check support" else null,
                    onAction = if (permitted && !supported) ({ viewModel.retry() }) else null,
                )
            }

            item {
                InlineBanner(
                    title = "How this works",
                    message = "While the firewall is on, Muto asks Shizuku to deny internet " +
                        "access for the apps you choose. When you turn it off, those apps are " +
                        "restored. Rules are cleared by Android on reboot and re-applied when " +
                        "Shizuku is available again.",
                    tone = BannerTone.INFO,
                    icon = MutoIcons.Info,
                )
            }

            item {
                InlineBanner(
                    title = "Keep it honest",
                    message = "Some Android builds and manufacturer ROMs don't expose the " +
                        "firewall commands. Muto will tell you when that happens instead of " +
                        "pretending a rule was applied.",
                    tone = BannerTone.WARNING,
                    icon = MutoIcons.Warning,
                )
            }

            item {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (ui.busy) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            CircularWavyProgressIndicator(modifier = Modifier.size(24.dp))
                            Spacer(Modifier.size(12.dp))
                            Text("Checking…", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    Button(
                        onClick = onDone,
                        enabled = supported && permitted,
                        shapes = ButtonDefaults.shapesFor(56.dp),
                        modifier = Modifier.fillMaxWidth().height(56.dp),
                        contentPadding = ButtonDefaults.contentPaddingFor(56.dp),
                    ) {
                        Text(
                            text = when {
                                supported && permitted -> "Start using the firewall"
                                !running -> "Waiting for Shizuku"
                                !permitted -> "Waiting for permission"
                                else -> "Checking support"
                            },
                            style = ButtonDefaults.textStyleFor(56.dp),
                        )
                    }
                    if (!supported && capabilityChecked) {
                        OutlinedButton(
                            onClick = onBack,
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text("Back without enabling") }
                    }
                }
            }
        }
    }
}

@Composable
private fun SetupStep(
    number: Int,
    title: String,
    description: String,
    complete: Boolean,
    status: String,
    actionLabel: String?,
    onAction: (() -> Unit)?,
    actionSecondaryLabel: String? = null,
    onSecondaryAction: (() -> Unit)? = null,
) {
    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .then(
                            Modifier.background(
                                color = if (complete) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerHighest
                                },
                                shape = CircleShape,
                            ),
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    if (complete) {
                        Icon(
                            painter = painterResource(MutoIcons.Check),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(20.dp),
                        )
                    } else {
                        Text(
                            text = number.toString(),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Spacer(Modifier.size(12.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMediumEmphasized,
                    modifier = Modifier.weight(1f),
                )
                StatusPill(
                    text = status,
                    tone = when {
                        complete -> PillTone.SUCCESS
                        status.startsWith("Waiting") || status == "Not checked" -> PillTone.NEUTRAL
                        else -> PillTone.WARNING
                    },
                )
            }
            Text(
                text = description,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (actionLabel != null || actionSecondaryLabel != null) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (actionLabel != null && onAction != null) {
                        Button(
                            onClick = onAction,
                            shapes = ButtonDefaults.shapes(),
                        ) { Text(actionLabel) }
                    }
                    if (actionSecondaryLabel != null && onSecondaryAction != null) {
                        OutlinedButton(onClick = onSecondaryAction) { Text(actionSecondaryLabel) }
                    }
                }
            }
        }
    }
}
