package io.github.varadaraj772.muto.modules.sound.ui

import io.github.varadaraj772.muto.core.ui.icons.MutoIcons

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.varadaraj772.muto.R
import io.github.varadaraj772.muto.core.AppContainer
import io.github.varadaraj772.muto.core.ui.components.IconBadge
import io.github.varadaraj772.muto.core.ui.components.InlineBanner
import io.github.varadaraj772.muto.core.ui.components.SectionHeader
import io.github.varadaraj772.muto.core.ui.components.BannerTone
import io.github.varadaraj772.muto.core.ui.components.screenWindowInsets
import io.github.varadaraj772.muto.modules.sound.SoundSnapshot
import android.text.format.DateFormat
import java.util.Date
import kotlinx.coroutines.launch

@Composable
fun SoundScreen(
    container: AppContainer,
    onBack: () -> Unit,
) {
    val viewModel: SoundViewModel = viewModel(factory = SoundViewModel.factory(container))
    val ui by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current

    val notificationPermission = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { viewModel.onNotificationPermissionResult() }

    LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
        viewModel.refresh()
    }

    androidx.compose.runtime.LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                SoundEvent.OpenPolicyAccess -> openPolicySettings(context)
                SoundEvent.OpenBatterySettings -> openBatterySettings(context)
                SoundEvent.RequestNotificationPermission -> {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                }
            }
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.surface,
        contentWindowInsets = screenWindowInsets(),
        topBar = {
            TopAppBar(
                title = { Text("Sound") },
                navigationIcon = {
                    androidx.compose.material3.IconButton(onClick = onBack) {
                        Icon(
                            painter = painterResource(MutoIcons.Back),
                            contentDescription = "Back",
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                ),
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 40.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            SoundStatusCard(
                sound = ui.sound,
                onEnabledChange = viewModel::setEnabled,
                onTogglePause = viewModel::togglePause,
                onRequestPolicyAccess = { openPolicySettings(context) },
            )

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionHeader(
                    title = "Detected right now",
                    subtitle = "Muto updates this whenever your phone moves.",
                )
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconBadge(
                            icon = MutoIcons.Sensors,
                            contentDescription = null,
                            size = 40.dp,
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                        Text(
                            text = ui.sound.debugState ?: "Waiting for the first detection…",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SectionHeader(
                    title = "Scenarios",
                    subtitle = "Choose what happens in each situation.",
                )
                SoundScenarios.forEach { scenario ->
                    ScenarioCard(
                        scenario = scenario,
                        selected = ui.scenarios[scenario.key],
                        onSelect = { choice -> viewModel.setMode(scenario, choice) },
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionHeader(
                    title = "Setup",
                    subtitle = "Two system grants keep Muto reliable.",
                )
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column {
                        SetupActionRow(
                            icon = MutoIcons.RingerAccess,
                            title = "Ringer access",
                            supporting = if (ui.sound.policyAccessGranted) {
                                "Allowed"
                            } else {
                                "Required to change the ringer"
                            },
                            actionLabel = if (ui.sound.policyAccessGranted) null else "Allow",
                            onAction = { openPolicySettings(context) },
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        SetupActionRow(
                            icon = MutoIcons.BackgroundBattery,
                            title = "Background running",
                            supporting = if (ui.sound.batteryUnrestricted) {
                                "Unrestricted"
                            } else {
                                "Android may pause placement tracking"
                            },
                            actionLabel = if (ui.sound.batteryUnrestricted) null else "Manage",
                            onAction = { openBatterySettings(context) },
                        )
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                            !ui.notificationsGranted
                        ) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            SetupActionRow(
                                icon = MutoIcons.Notifications,
                                title = "Notifications",
                                supporting = "Shows the ongoing status notification",
                                actionLabel = "Allow",
                                onAction = {
                                    notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                                },
                            )
                        }
                    }
                }
                InlineBanner(
                    title = "Keep Muto awake",
                    message = "On Xiaomi, Realme, OPPO, vivo and similar phones, set Autostart " +
                        "to on and battery usage to “No restrictions” for Muto. Otherwise the " +
                        "system may stop placement tracking.",
                    tone = BannerTone.INFO,
                    icon = MutoIcons.Info,
                )
            }
        }
    }
}

@Composable
private fun SoundStatusCard(
    sound: SoundSnapshot,
    onEnabledChange: (Boolean) -> Unit,
    onTogglePause: () -> Unit,
    onRequestPolicyAccess: () -> Unit,
) {
    val context = LocalContext.current
    val headline = when {
        !sound.policyAccessGranted -> "Ringer access needed"
        !sound.enabled -> "Sound is off"
        sound.isPaused -> "Paused"
        else -> "Watching your phone"
    }
    val supporting = when {
        !sound.policyAccessGranted -> "Allow ringer access to start automating."
        !sound.enabled -> "Turn Muto on to follow placement automatically."
        sound.isPaused -> {
            val until = DateFormat.getTimeFormat(context).format(Date(sound.pausedUntil))
            "Ringer stays as it is until $until."
        }
        else -> "Your ringer changes as placement and screen state change."
    }

    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = if (sound.enabled) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        contentColor = if (sound.enabled) {
            MaterialTheme.colorScheme.onPrimaryContainer
        } else {
            MaterialTheme.colorScheme.onSurface
        },
        modifier = Modifier.fillMaxWidth().animateContentSize(),
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconBadge(
                    icon = MutoIcons.Sound,
                    contentDescription = null,
                    size = 52.dp,
                    containerColor = if (sound.enabled) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.secondaryContainer
                    },
                    contentColor = if (sound.enabled) {
                        MaterialTheme.colorScheme.onPrimary
                    } else {
                        MaterialTheme.colorScheme.onSecondaryContainer
                    },
                )
                Spacer(Modifier.weight(1f))
                Switch(
                    checked = sound.enabled,
                    onCheckedChange = onEnabledChange,
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Sound automation", style = MaterialTheme.typography.labelLarge)
                Text(headline, style = MaterialTheme.typography.headlineSmallEmphasized)
                Text(
                    text = supporting,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (sound.enabled) {
                        MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.78f)
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }
            if (!sound.policyAccessGranted) {
                FilledTonalButton(onClick = onRequestPolicyAccess) {
                    Icon(
                        painter = painterResource(MutoIcons.RingerAccess),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.size(8.dp))
                    Text("Allow ringer access")
                }
            } else if (sound.enabled) {
                FilledTonalButton(onClick = onTogglePause) {
                    Icon(
                        painter = painterResource(
                            if (sound.isPaused) MutoIcons.Play else MutoIcons.Pause,
                        ),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.size(8.dp))
                    Text(if (sound.isPaused) "Resume now" else "Pause for one hour")
                }
            }
        }
    }
}

@Composable
private fun ScenarioCard(
    scenario: SoundScenario,
    selected: String?,
    onSelect: (RingerChoice) -> Unit,
) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(scenario.title, style = MaterialTheme.typography.titleSmall)
                Text(
                    text = scenario.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
            ) {
                RingerChoice.entries.forEachIndexed { index, choice ->
                    ToggleButton(
                        checked = selected == choice.storageValue,
                        onCheckedChange = { if (it) onSelect(choice) },
                        shapes = when (index) {
                            0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                            RingerChoice.entries.lastIndex ->
                                ButtonGroupDefaults.connectedTrailingButtonShapes()
                            else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                        },
                        modifier = Modifier
                            .weight(1f)
                            .semantics { role = Role.RadioButton },
                    ) {
                        Text(choice.label, maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
private fun SetupActionRow(
    icon: Int,
    title: String,
    supporting: String,
    actionLabel: String?,
    onAction: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        IconBadge(
            icon = icon,
            contentDescription = null,
            size = 40.dp,
            containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(
                supporting,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (actionLabel != null) {
            TextButton(onClick = onAction) { Text(actionLabel) }
        }
    }
}

private fun openPolicySettings(context: android.content.Context) {
    runCatching {
        context.startActivity(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
    }
}

private fun openBatterySettings(context: android.content.Context) {
    val direct = Intent(
        Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
        Uri.parse("package:${context.packageName}"),
    )
    if (runCatching { context.startActivity(direct) }.isFailure) {
        runCatching {
            context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
        }
    }
}
