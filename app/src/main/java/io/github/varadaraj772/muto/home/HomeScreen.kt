package io.github.varadaraj772.muto.home

import io.github.varadaraj772.muto.core.ui.icons.MutoIcons

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.varadaraj772.muto.core.AppContainer
import io.github.varadaraj772.muto.core.ui.components.IconBadge
import io.github.varadaraj772.muto.core.ui.components.MutoMark
import io.github.varadaraj772.muto.core.ui.components.PillTone
import io.github.varadaraj772.muto.core.ui.components.SectionHeader
import io.github.varadaraj772.muto.core.ui.components.StatusPill
import io.github.varadaraj772.muto.core.ui.components.screenWindowInsets
import io.github.varadaraj772.muto.modules.ModuleRegistry
import io.github.varadaraj772.muto.modules.ModuleStatus
import io.github.varadaraj772.muto.modules.firewall.domain.FirewallCapability
import io.github.varadaraj772.muto.modules.firewall.domain.FirewallEngineType
import io.github.varadaraj772.muto.modules.firewall.domain.LocalVpnPhase
import io.github.varadaraj772.muto.modules.firewall.shizuku.ShizukuPermission
import io.github.varadaraj772.muto.modules.sound.SoundSnapshot
import java.util.Calendar

@Composable
fun HomeScreen(
    container: AppContainer,
    onOpenFirewall: () -> Unit,
    onOpenSound: () -> Unit,
    onOpenTools: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val viewModel: HubViewModel = viewModel(factory = HubViewModel.factory(container))
    val ui by viewModel.uiState.collectAsStateWithLifecycle()

    LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
        viewModel.refreshSound()
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.surface,
        contentWindowInsets = screenWindowInsets(),
    ) { padding ->
        BoxWithConstraints(
            modifier = Modifier.fillMaxSize().padding(padding),
        ) {
            // Keep a comfortable reading width on tablets without changing the phone layout.
            val horizontal = if (maxWidth > 760.dp) {
                ((maxWidth - 760.dp) / 2).coerceAtLeast(20.dp)
            } else {
                20.dp
            }
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = horizontal,
                    end = horizontal,
                    top = 14.dp,
                    bottom = 32.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                item {
                    HomeHeader(onOpenSettings = onOpenSettings)
                }
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(
                            text = greeting(),
                            style = MaterialTheme.typography.headlineLargeEmphasized,
                        )
                        Text(
                            text = "Sound and internet, quietly handled.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                item {
                    FirewallFeature(
                        ui = ui,
                        onClick = onOpenFirewall,
                    )
                }
                item {
                    SoundFeature(
                        sound = ui.sound,
                        onClick = onOpenSound,
                    )
                }
                item {
                    WorkshopSection(onOpenTools = onOpenTools)
                }
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        Text(
                            text = "Everything stays on your device.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.outline,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeHeader(onOpenSettings: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MutoMark(
            size = 32.dp,
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        )
        Spacer(Modifier.size(10.dp))
        Text(
            text = "muto",
            style = MaterialTheme.typography.titleLargeEmphasized,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.weight(1f))
        androidx.compose.material3.IconButton(onClick = onOpenSettings) {
            Icon(
                painter = painterResource(MutoIcons.Settings),
                contentDescription = "Open settings",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

@Composable
private fun FirewallFeature(
    ui: HubUiState,
    onClick: () -> Unit,
) {
    val engine = ui.engine
    val vpnActive = ui.vpn.phase == LocalVpnPhase.ACTIVE
    val active = when (engine) {
        FirewallEngineType.LOCAL_VPN ->
            ui.firewallEnabled && (vpnActive || ui.blockedCount == 0)
        FirewallEngineType.SHIZUKU ->
            ui.firewallEnabled &&
                (ui.firewallCapability == FirewallCapability.Unknown ||
                    ui.firewallCapability.supported)
    }
    val headline = when (engine) {
        FirewallEngineType.LOCAL_VPN -> when {
            !ui.firewallEnabled -> "Firewall is off"
            ui.vpnNeedsPermission -> "Allow VPN"
            ui.vpn.phase == LocalVpnPhase.ERROR ||
                ui.vpn.phase == LocalVpnPhase.REVOKED -> "VPN needs attention"
            ui.vpn.phase == LocalVpnPhase.PREPARING -> "Starting VPN…"
            ui.firewallEnabled && ui.blockedCount > 0 && !vpnActive -> "VPN isn't running"
            vpnActive && ui.vpn.activePackages.isNotEmpty() ->
                "${ui.vpn.activePackages.size} " +
                    "app${if (ui.vpn.activePackages.size == 1) "" else "s"} blocked"
            else -> "Firewall is on"
        }
        FirewallEngineType.SHIZUKU -> when {
            !ui.shizuku.installed -> "Set up Shizuku"
            !ui.shizuku.running -> "Shizuku is off"
            ui.shizuku.permission != ShizukuPermission.GRANTED -> "Allow Muto access"
            ui.firewallCapability != FirewallCapability.Unknown && !ui.firewallCapability.supported ->
                "Not supported here"
            ui.firewallRestoring -> "Restoring rules…"
            ui.firewallEnabled && ui.blockedCount > 0 ->
                "${ui.blockedCount} app${if (ui.blockedCount == 1) "" else "s"} blocked"
            ui.firewallEnabled -> "Firewall is on"
            else -> "Firewall is off"
        }
    }
    val supporting = when (engine) {
        FirewallEngineType.LOCAL_VPN -> when {
            !ui.firewallEnabled -> "Block internet for the apps you choose."
            ui.vpnNeedsPermission -> "Open the firewall to allow the VPN."
            ui.vpn.phase == LocalVpnPhase.ERROR ->
                ui.vpn.message ?: "Open the firewall to retry."
            ui.vpn.phase == LocalVpnPhase.REVOKED -> "Open the firewall to reconnect."
            ui.vpn.phase == LocalVpnPhase.PREPARING -> "Setting up the local VPN."
            ui.firewallEnabled && ui.blockedCount > 0 && !vpnActive ->
                "Open the firewall to reconnect."
            ui.firewallEnabled && ui.vpn.activePackages.isNotEmpty() ->
                "Nothing leaves your device."
            ui.firewallEnabled -> "Choose apps to block."
            else -> "Choose which apps can use the internet."
        }
        FirewallEngineType.SHIZUKU -> when {
            !ui.shizuku.installed -> "One-time setup, no root required."
            !ui.shizuku.running -> "Start Shizuku, then come back."
            ui.shizuku.permission != ShizukuPermission.GRANTED ->
                "Shizuku needs your permission."
            ui.firewallCapability != FirewallCapability.Unknown && !ui.firewallCapability.supported ->
                ui.firewallCapability.detail ?: "This Android build can't run the firewall."
            ui.firewallRestoring -> "Checking which rules survived the restart."
            ui.firewallEnabled && ui.blockedCount > 0 -> "Only the apps you chose are cut off."
            ui.firewallEnabled -> "Pick the apps that shouldn't reach the internet."
            else -> "Choose which apps can use the internet."
        }
    }
    val contentColor = if (active) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    val mutedColor = if (active) {
        MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.78f)
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }

    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.extraLargeIncreased,
        color = if (active) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        contentColor = contentColor,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(15.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconBadge(
                    icon = if (engine == FirewallEngineType.LOCAL_VPN) {
                        MutoIcons.Vpn
                    } else {
                        MutoIcons.Firewall
                    },
                    contentDescription = null,
                    size = 54.dp,
                    containerColor = if (active) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.secondaryContainer
                    },
                    contentColor = if (active) {
                        MaterialTheme.colorScheme.onPrimary
                    } else {
                        MaterialTheme.colorScheme.onSecondaryContainer
                    },
                )
                Spacer(Modifier.weight(1f))
                StatusPill(
                    text = if (engine == FirewallEngineType.LOCAL_VPN) {
                        "Local VPN"
                    } else {
                        "Shizuku"
                    },
                    tone = if (active) PillTone.PRIMARY else PillTone.NEUTRAL,
                    icon = if (engine == FirewallEngineType.LOCAL_VPN) {
                        MutoIcons.Vpn
                    } else {
                        MutoIcons.ShizukuAccess
                    },
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = "App Firewall",
                    style = MaterialTheme.typography.labelLarge,
                    color = mutedColor,
                )
                Text(
                    text = headline,
                    style = MaterialTheme.typography.headlineMediumEmphasized,
                )
                Text(
                    text = supporting,
                    style = MaterialTheme.typography.bodyMedium,
                    color = mutedColor,
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text("Open firewall", style = MaterialTheme.typography.labelLargeEmphasized)
                Icon(
                    painter = painterResource(MutoIcons.ChevronRight),
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@Composable
private fun SoundFeature(
    sound: SoundSnapshot,
    onClick: () -> Unit,
) {
    val active = sound.enabled && sound.policyAccessGranted && !sound.isPaused
    val headline = when {
        !sound.policyAccessGranted -> "Needs ringer access"
        !sound.enabled -> "Sound is off"
        sound.isPaused -> "Paused for now"
        else -> "Watching your phone"
    }
    val supporting = when {
        !sound.policyAccessGranted -> "Grant ringer access to switch modes automatically."
        !sound.enabled -> "Silent, vibrate or ring — automatically."
        sound.isPaused -> "Open Sound to resume early."
        else -> "The ringer follows placement and screen state."
    }
    val contentColor = if (active) {
        MaterialTheme.colorScheme.onTertiaryContainer
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    val mutedColor = if (active) {
        MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.78f)
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }

    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.largeIncreased,
        color = if (active) {
            MaterialTheme.colorScheme.tertiaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
        contentColor = contentColor,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(15.dp),
        ) {
            IconBadge(
                icon = MutoIcons.Sound,
                contentDescription = null,
                size = 48.dp,
                containerColor = if (active) {
                    MaterialTheme.colorScheme.tertiary
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHighest
                },
                contentColor = if (active) {
                    MaterialTheme.colorScheme.onTertiary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Sound",
                    style = MaterialTheme.typography.labelLarge,
                    color = mutedColor,
                )
                Text(headline, style = MaterialTheme.typography.titleLargeEmphasized)
                Text(
                    text = supporting,
                    style = MaterialTheme.typography.bodySmall,
                    color = mutedColor,
                )
            }
            Icon(
                painter = painterResource(MutoIcons.ChevronRight),
                contentDescription = null,
                tint = mutedColor,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
private fun WorkshopSection(onOpenTools: () -> Unit) {
    val upcoming = ModuleRegistry.modules.filter { it.status == ModuleStatus.COMING_SOON }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionHeader(
            title = "In the workshop",
            subtitle = "Quietly taking shape.",
            actionLabel = "All tools",
            onAction = onOpenTools,
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            upcoming.forEach { module ->
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                    ) {
                        Icon(
                            painter = painterResource(module.icon),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(17.dp),
                        )
                        Text(
                            text = module.title,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = "Soon",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.outline,
                        )
                    }
                }
            }
        }
    }
}

private fun greeting(): String {
    val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
    return when (hour) {
        in 5..11 -> "Good morning."
        in 12..16 -> "Good afternoon."
        in 17..21 -> "Good evening."
        else -> "Good night."
    }
}
