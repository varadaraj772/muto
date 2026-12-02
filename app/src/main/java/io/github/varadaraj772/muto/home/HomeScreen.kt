package io.github.varadaraj772.muto.home

import io.github.varadaraj772.muto.core.ui.icons.MutoIcons

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.varadaraj772.muto.R
import io.github.varadaraj772.muto.core.AppContainer
import io.github.varadaraj772.muto.core.ui.components.CompactModuleRow
import io.github.varadaraj772.muto.core.ui.components.IconBadge
import io.github.varadaraj772.muto.core.ui.components.MutoMark
import io.github.varadaraj772.muto.core.ui.components.PillTone
import io.github.varadaraj772.muto.core.ui.components.SectionHeader
import io.github.varadaraj772.muto.core.ui.components.StatusPill
import io.github.varadaraj772.muto.core.ui.components.screenWindowInsets
import io.github.varadaraj772.muto.modules.ModuleRegistry
import io.github.varadaraj772.muto.modules.ModuleStatus
import io.github.varadaraj772.muto.modules.firewall.domain.FirewallEngineType
import io.github.varadaraj772.muto.modules.firewall.domain.LocalVpnPhase
import io.github.varadaraj772.muto.modules.firewall.shizuku.ShizukuPermission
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
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(
                start = 20.dp,
                end = 20.dp,
                top = 16.dp,
                bottom = 32.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            item {
                HomeHeader(
                    showStatus = ui.blockedCount > 0 ||
                        (ui.firewallEnabled &&
                            (ui.engine == FirewallEngineType.SHIZUKU ||
                                ui.vpn.phase == LocalVpnPhase.ACTIVE)),
                    engine = ui.engine,
                    shizukuReady = ui.shizuku.ready,
                    vpnActive = ui.vpn.phase == LocalVpnPhase.ACTIVE,
                    vpnNeedsPermission = ui.vpnNeedsPermission,
                    onOpenSettings = onOpenSettings,
                )
            }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = greeting(),
                        style = MaterialTheme.typography.displaySmallEmphasized,
                    )
                    Text(
                        text = "Your sound and internet rules, at a glance.",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            item {
                FirewallHero(
                    enabled = ui.firewallEnabled,
                    blockedCount = ui.blockedCount,
                    shizukuInstalled = ui.shizuku.installed,
                    shizukuRunning = ui.shizuku.running,
                    permission = ui.shizuku.permission,
                    capabilitySupported = ui.firewallCapability.supported,
                    capabilityChecked = ui.firewallCapability !=
                        io.github.varadaraj772.muto.modules.firewall.domain.FirewallCapability.Unknown,
                    capabilityDetail = ui.firewallCapability.detail,
                    restoring = ui.firewallRestoring,
                    engine = ui.engine,
                    vpnPhase = ui.vpn.phase,
                    vpnActive = ui.vpn.phase == LocalVpnPhase.ACTIVE,
                    vpnBlockedCount = ui.vpn.activePackages.size,
                    vpnNeedsPermission = ui.vpnNeedsPermission,
                    vpnMessage = ui.vpn.message,
                    onClick = onOpenFirewall,
                )
            }
            item {
                SoundCard(
                    sound = ui.sound,
                    onClick = onOpenSound,
                )
            }
            item {
                SectionHeader(
                    title = "Coming next",
                    subtitle = "The next tools being built for Muto.",
                    modifier = Modifier.padding(top = 4.dp),
                    actionLabel = "All tools",
                    onAction = onOpenTools,
                )
            }
            item {
                Surface(
                    shape = MaterialTheme.shapes.extraLarge,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                        val upcoming = ModuleRegistry.modules.filter { it.status == ModuleStatus.COMING_SOON }
                        upcoming.forEachIndexed { index, module ->
                            CompactModuleRow(module = module)
                            if (index != upcoming.lastIndex) {
                                HorizontalDivider(
                                    modifier = Modifier.fillMaxWidth(),
                                    color = MaterialTheme.colorScheme.outlineVariant,
                                )
                            }
                        }
                    }
                }
            }
            item {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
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

@Composable
private fun HomeHeader(
    showStatus: Boolean,
    engine: FirewallEngineType,
    shizukuReady: Boolean,
    vpnActive: Boolean,
    vpnNeedsPermission: Boolean,
    onOpenSettings: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MutoMark(
            size = 36.dp,
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        )
        Spacer(Modifier.size(12.dp))
        Text(
            text = "muto",
            style = MaterialTheme.typography.headlineSmallEmphasized,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.weight(1f))
        if (showStatus) {
            val text = when (engine) {
                FirewallEngineType.LOCAL_VPN -> when {
                    vpnActive -> "VPN on"
                    vpnNeedsPermission -> "VPN permission"
                    else -> "VPN off"
                }
                FirewallEngineType.SHIZUKU ->
                    if (shizukuReady) "Shizuku ready" else "Shizuku off"
            }
            val good = when (engine) {
                FirewallEngineType.LOCAL_VPN -> vpnActive
                FirewallEngineType.SHIZUKU -> shizukuReady
            }
            StatusPill(
                text = text,
                tone = if (good) PillTone.SUCCESS else PillTone.WARNING,
                icon = if (good) MutoIcons.CheckCircle else MutoIcons.Warning,
            )
        }
        IconButtonTiny(
            icon = MutoIcons.Settings,
            contentDescription = "Open settings",
            onClick = onOpenSettings,
        )
    }
}

@Composable
private fun IconButtonTiny(icon: Int, contentDescription: String, onClick: () -> Unit) {
    androidx.compose.material3.IconButton(onClick = onClick) {
        Icon(
            painter = painterResource(icon),
            contentDescription = contentDescription,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(22.dp),
        )
    }
}

@Composable
private fun FirewallHero(
    enabled: Boolean,
    blockedCount: Int,
    shizukuInstalled: Boolean,
    shizukuRunning: Boolean,
    permission: ShizukuPermission,
    capabilitySupported: Boolean,
    capabilityChecked: Boolean,
    capabilityDetail: String?,
    restoring: Boolean,
    engine: FirewallEngineType,
    vpnPhase: LocalVpnPhase,
    vpnActive: Boolean,
    vpnBlockedCount: Int,
    vpnNeedsPermission: Boolean,
    vpnMessage: String?,
    onClick: () -> Unit,
) {
    val heroActive = when (engine) {
        FirewallEngineType.LOCAL_VPN -> enabled && (vpnActive || blockedCount == 0)
        FirewallEngineType.SHIZUKU -> enabled
    }
    val headline = when (engine) {
        FirewallEngineType.LOCAL_VPN -> when {
            !enabled -> "Firewall is off"
            vpnNeedsPermission -> "Allow VPN"
            vpnPhase == LocalVpnPhase.ERROR || vpnPhase == LocalVpnPhase.REVOKED ->
                "VPN needs attention"
            vpnPhase == LocalVpnPhase.PREPARING -> "Starting VPN…"
            enabled && blockedCount > 0 && !vpnActive ->
                "VPN isn't running"
            vpnActive && vpnBlockedCount > 0 ->
                "$vpnBlockedCount app${if (vpnBlockedCount == 1) "" else "s"} blocked"
            else -> "Firewall is on"
        }
        FirewallEngineType.SHIZUKU -> when {
            !shizukuInstalled -> "Set up Shizuku"
            !shizukuRunning -> "Shizuku is off"
            permission != ShizukuPermission.GRANTED -> "Allow Muto access"
            capabilityChecked && !capabilitySupported -> "Not supported here"
            restoring -> "Restoring rules…"
            enabled && blockedCount > 0 ->
                "$blockedCount app${if (blockedCount == 1) "" else "s"} blocked"
            enabled -> "Firewall is on"
            else -> "Firewall is off"
        }
    }
    val supporting = when (engine) {
        FirewallEngineType.LOCAL_VPN -> when {
            !enabled -> "Local VPN blocks only the apps you choose."
            vpnNeedsPermission -> "Open the firewall to allow the VPN."
            vpnPhase == LocalVpnPhase.ERROR ->
                vpnMessage ?: "Open the firewall to retry the VPN."
            vpnPhase == LocalVpnPhase.REVOKED ->
                "Open the firewall to reconnect."
            vpnPhase == LocalVpnPhase.PREPARING ->
                "Setting up the local VPN."
            enabled && blockedCount > 0 && !vpnActive ->
                "Open the firewall to reconnect."
            enabled && vpnBlockedCount > 0 && vpnActive ->
                "Nothing leaves your device."
            enabled -> "Choose apps to block in the firewall."
            else -> "Choose which apps can use the internet."
        }
        FirewallEngineType.SHIZUKU -> when {
            !shizukuInstalled -> "One-time setup unlocks per-app internet control."
            !shizukuRunning -> "Start Shizuku, then come back."
            permission != ShizukuPermission.GRANTED ->
                "Shizuku needs your permission before it can help."
            capabilityChecked && !capabilitySupported ->
                capabilityDetail ?: "This Android build can't run the firewall."
            restoring -> "Checking which of your rules survived the restart."
            enabled && blockedCount > 0 -> "Only the apps you chose are cut off."
            enabled -> "Pick the apps that shouldn't reach the internet."
            else -> "Choose which apps can use the internet."
        }
    }

    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.extraLargeIncreased,
        color = if (heroActive) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        contentColor = if (heroActive) {
            MaterialTheme.colorScheme.onPrimaryContainer
        } else {
            MaterialTheme.colorScheme.onSurface
        },
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconBadge(
                    icon = if (engine == FirewallEngineType.LOCAL_VPN) {
                        MutoIcons.Vpn
                    } else {
                        MutoIcons.Firewall
                    },
                    contentDescription = null,
                    size = 52.dp,
                    containerColor = if (heroActive) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.secondaryContainer
                    },
                    contentColor = if (heroActive) {
                        MaterialTheme.colorScheme.onPrimary
                    } else {
                        MaterialTheme.colorScheme.onSecondaryContainer
                    },
                )
                Spacer(Modifier.weight(1f))
                if (restoring && engine == FirewallEngineType.SHIZUKU) {
                    CircularWavyProgressIndicator(
                        modifier = Modifier.size(24.dp),
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                } else {
                    StatusPill(
                        text = when {
                            heroActive -> "On"
                            vpnNeedsPermission -> "Setup"
                            else -> "Off"
                        },
                        tone = when {
                            heroActive -> PillTone.PRIMARY
                            vpnNeedsPermission -> PillTone.WARNING
                            else -> PillTone.NEUTRAL
                        },
                    )
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = if (engine == FirewallEngineType.LOCAL_VPN) {
                        "App Firewall · Local VPN"
                    } else {
                        "App Firewall · Shizuku"
                    },
                    style = MaterialTheme.typography.labelLarge,
                    color = if (heroActive) {
                        MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.72f)
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
                Text(
                    text = headline,
                    style = MaterialTheme.typography.headlineMediumEmphasized,
                )
                Text(
                    text = supporting,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (heroActive) {
                        MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.78f)
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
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
private fun SoundCard(
    sound: io.github.varadaraj772.muto.modules.sound.SoundSnapshot,
    onClick: () -> Unit,
) {
    val headline = when {
        !sound.policyAccessGranted -> "Needs ringer access"
        !sound.enabled -> "Sound is off"
        sound.isPaused -> "Paused for now"
        else -> sound.debugState ?: "Watching your phone"
    }
    val supporting = when {
        !sound.policyAccessGranted -> "Grant ringer access so Muto can switch modes."
        !sound.enabled -> "Silent, vibrate or ring — automatically."
        sound.isPaused -> "Tap pause again in Sound to resume."
        else -> "Ringer follows placement and screen state."
    }

    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            IconBadge(
                icon = MutoIcons.Sound,
                contentDescription = null,
                size = 52.dp,
                containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text("Sound", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(headline, style = MaterialTheme.typography.titleLargeEmphasized)
                Text(
                    text = supporting,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Icon(
                painter = painterResource(MutoIcons.ChevronRight),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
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
