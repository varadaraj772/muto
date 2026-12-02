package io.github.varadaraj772.muto.tools

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.varadaraj772.muto.R
import io.github.varadaraj772.muto.core.AppContainer
import io.github.varadaraj772.muto.core.ui.components.ModuleCard
import io.github.varadaraj772.muto.core.ui.components.screenWindowInsets
import io.github.varadaraj772.muto.home.HubUiState
import io.github.varadaraj772.muto.home.HubViewModel
import io.github.varadaraj772.muto.modules.ModuleId
import io.github.varadaraj772.muto.modules.ModuleRegistry
import io.github.varadaraj772.muto.modules.ModuleStatus
import io.github.varadaraj772.muto.modules.firewall.domain.FirewallEngineType
import io.github.varadaraj772.muto.modules.firewall.domain.LocalVpnPhase
import io.github.varadaraj772.muto.modules.firewall.shizuku.ShizukuPermission

@Composable
fun ToolsScreen(
    container: AppContainer,
    onOpenFirewall: () -> Unit,
    onOpenSound: () -> Unit,
) {
    val viewModel: HubViewModel = viewModel(factory = HubViewModel.factory(container))
    val ui by viewModel.uiState.collectAsStateWithLifecycle()

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.surface,
        contentWindowInsets = screenWindowInsets(),
    ) { padding ->
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 280.dp),
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 32.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                androidx.compose.foundation.layout.Column(
                    modifier = Modifier.padding(bottom = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text("Tools", style = MaterialTheme.typography.displaySmallEmphasized)
                    Text(
                        "Two ready today. More on the way.",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            items(
                items = ModuleRegistry.modules,
                key = { it.id },
            ) { module ->
                val available = module.status == ModuleStatus.AVAILABLE
                ModuleCard(
                    module = module,
                    statusText = when (module.id) {
                        ModuleId.FIREWALL -> firewallStatus(ui)
                        ModuleId.SOUND -> soundStatus(ui)
                        else -> null
                    },
                    prominent = module.id == ModuleId.FIREWALL,
                    onClick = when {
                        !available -> null
                        module.id == ModuleId.FIREWALL -> onOpenFirewall
                        module.id == ModuleId.SOUND -> onOpenSound
                        else -> null
                    },
                )
            }
        }
    }
}

private fun firewallStatus(ui: HubUiState): String {
    if (ui.engine == FirewallEngineType.LOCAL_VPN) {
        return when {
            !ui.firewallEnabled -> "Off · local VPN"
            ui.vpnNeedsPermission -> "Allow VPN"
            ui.vpn.phase == LocalVpnPhase.ERROR || ui.vpn.phase == LocalVpnPhase.REVOKED ->
                "VPN needs attention"
            ui.vpn.phase == LocalVpnPhase.PREPARING -> "Local VPN · starting"
            ui.vpn.phase == LocalVpnPhase.ACTIVE && ui.vpn.activePackages.isNotEmpty() ->
                "Local VPN · ${ui.vpn.activePackages.size} " +
                    "app${if (ui.vpn.activePackages.size == 1) "" else "s"} blocked"
            ui.firewallEnabled && ui.blockedCount > 0 -> "Local VPN · reconnect needed"
            ui.firewallEnabled -> "Local VPN · no apps blocked"
            else -> "Off · local VPN"
        }
    }
    return when {
        !ui.shizuku.installed -> "Needs Shizuku"
        !ui.shizuku.running -> "Shizuku is off"
        ui.shizuku.permission != ShizukuPermission.GRANTED -> "Allow Shizuku access"
        !ui.firewallCapability.supported &&
            ui.firewallCapability != io.github.varadaraj772.muto.modules.firewall.domain.FirewallCapability.Unknown ->
            "Not supported on this build"
        ui.firewallEnabled && ui.blockedCount > 0 ->
            "Shizuku · ${ui.blockedCount} app${if (ui.blockedCount == 1) "" else "s"} blocked"
        ui.firewallEnabled -> "Shizuku · no apps blocked yet"
        else -> "Off · set up in a minute"
    }
}

private fun soundStatus(ui: HubUiState): String = when {
    !ui.sound.policyAccessGranted -> "Needs ringer access"
    !ui.sound.enabled -> "Off"
    ui.sound.isPaused -> "Paused for one hour"
    else -> "Watching placement"
}
