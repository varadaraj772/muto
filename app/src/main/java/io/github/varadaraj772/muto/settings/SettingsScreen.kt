package io.github.varadaraj772.muto.settings

import io.github.varadaraj772.muto.core.ui.icons.MutoIcons

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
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
import androidx.compose.material3.Icon
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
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
import io.github.varadaraj772.muto.core.settings.ThemeMode
import io.github.varadaraj772.muto.core.ui.components.IconBadge
import io.github.varadaraj772.muto.core.ui.components.SectionHeader
import io.github.varadaraj772.muto.core.ui.components.screenWindowInsets
import io.github.varadaraj772.muto.modules.firewall.domain.FirewallEngineType
import io.github.varadaraj772.muto.modules.firewall.shizuku.ShizukuPermission

@Composable
fun SettingsScreen(
    container: AppContainer,
    onOpenFirewall: () -> Unit,
) {
    val viewModel: SettingsViewModel = viewModel(factory = SettingsViewModel.factory(container))
    val ui by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current

    LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
        viewModel.refresh()
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.surface,
        contentWindowInsets = screenWindowInsets(),
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 40.dp),
            verticalArrangement = Arrangement.spacedBy(26.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Settings", style = MaterialTheme.typography.displaySmallEmphasized)
                Text(
                    "Make Muto yours.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionHeader(title = "Appearance", subtitle = "Light, dark, or whatever your wallpaper says.")
                val dynamicSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                Surface(
                    shape = MaterialTheme.shapes.extraLarge,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column {
                        Column(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text("Theme", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "Follow the system or stay in one mode.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            ThemeSelector(
                                current = ui.settings.themeMode,
                                onSelect = viewModel::setThemeMode,
                            )
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            IconBadge(
                                icon = MutoIcons.DynamicColor,
                                contentDescription = null,
                                size = 40.dp,
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                                contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Dynamic color", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    if (dynamicSupported) {
                                        "Blend Muto with colors from your wallpaper."
                                    } else {
                                        "Dynamic color needs Android 12 or newer."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Switch(
                                checked = ui.settings.dynamicColor && dynamicSupported,
                                onCheckedChange = { viewModel.setDynamicColor(it) },
                                enabled = dynamicSupported,
                            )
                        }
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionHeader(title = "Sound", subtitle = "The permissions your ringer automation relies on.")
                SettingsGroup {
                    SettingsRow(
                        index = 0,
                        count = 2,
                        icon = MutoIcons.RingerAccess,
                        title = "Ringer access",
                        supporting = if (ui.sound.policyAccessGranted) {
                            "Allowed. Muto can switch between silent, vibrate and ring."
                        } else {
                            "Not allowed. Muto can't change the ringer yet."
                        },
                        onClick = { openPolicySettings(context) },
                    )
                    SettingsRow(
                        index = 1,
                        count = 2,
                        icon = MutoIcons.BackgroundBattery,
                        title = "Background running",
                        supporting = if (ui.sound.batteryUnrestricted) {
                            "Unrestricted. Android won't pause Muto for battery savings."
                        } else {
                            "Optimized. Android may pause placement tracking."
                        },
                        onClick = { openBatterySettings(context) },
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                val engineLabel = if (ui.firewallEngine == FirewallEngineType.LOCAL_VPN) {
                    "Local VPN"
                } else {
                    "Shizuku"
                }
                val showShizuku = ui.firewallEngine == FirewallEngineType.SHIZUKU
                SectionHeader(
                    title = "App Firewall",
                    subtitle = "Choose an engine and manage app access.",
                )
                SettingsGroup {
                    SettingsRow(
                        index = 0,
                        count = if (showShizuku) 2 else 1,
                        icon = if (ui.firewallEngine == FirewallEngineType.LOCAL_VPN) {
                            MutoIcons.Vpn
                        } else {
                            MutoIcons.Firewall
                        },
                        title = "App Firewall",
                        supporting = when {
                            ui.firewallEnabled && ui.blockedCount > 0 ->
                                "$engineLabel · Enabled. ${ui.blockedCount} " +
                                    "app${if (ui.blockedCount == 1) "" else "s"} selected."
                            ui.firewallEnabled -> "$engineLabel · Enabled. No apps selected yet."
                            else -> "$engineLabel · Off. Choose which apps can go online."
                        },
                        onClick = onOpenFirewall,
                    )
                    if (showShizuku) {
                        SettingsRow(
                            index = 1,
                            count = 2,
                            icon = MutoIcons.ShizukuAccess,
                            title = "Shizuku",
                            supporting = shizukuSupporting(ui),
                            onClick = {
                                when {
                                    !ui.shizuku.installed -> viewModel.openShizukuStore()
                                    !ui.shizuku.running -> viewModel.openShizuku()
                                    ui.shizuku.permission != ShizukuPermission.GRANTED ->
                                        viewModel.requestShizukuPermission()
                                    else -> viewModel.openShizuku()
                                }
                            },
                        )
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionHeader(title = "About")
                SettingsGroup {
                    SettingsRow(
                        index = 0,
                        count = 4,
                        icon = MutoIcons.Info,
                        title = "Version",
                        supporting = "Muto ${io.github.varadaraj772.muto.BuildConfig.VERSION_NAME} " +
                            "· Local-only, no accounts.",
                        onClick = null,
                    )
                    SettingsRow(
                        index = 1,
                        count = 4,
                        icon = MutoIcons.Support,
                        title = "Support Muto",
                        supporting = "Optional. Buy me a coffee if Muto is useful.",
                        onClick = { openUrl(context, BUY_ME_A_COFFEE_URL) },
                    )
                    SettingsRow(
                        index = 2,
                        count = 4,
                        icon = MutoIcons.Help,
                        title = "Shizuku help",
                        supporting = "How to start Shizuku and grant access.",
                        onClick = { openUrl(context, "https://shizuku.rikka.app/guide/setup/") },
                    )
                    SettingsRow(
                        index = 3,
                        count = 4,
                        icon = MutoIcons.SourceCode,
                        title = "Source code",
                        supporting = "github.com/varadaraj772/muto",
                        onClick = { openUrl(context, "https://github.com/varadaraj772/muto") },
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingsGroup(content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
        content()
    }
}

@Composable
private fun SettingsRow(
    index: Int,
    count: Int,
    icon: Int,
    title: String,
    supporting: String,
    onClick: (() -> Unit)?,
) {
    val leading: @Composable () -> Unit = {
        IconBadge(
            icon = icon,
            contentDescription = null,
            size = 40.dp,
            containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    val trailing: @Composable () -> Unit = {
        if (onClick != null) {
            Icon(
                painter = painterResource(MutoIcons.ChevronRight),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
        }
    }
    val shapes = ListItemDefaults.segmentedShapes(index = index, count = count)
    if (onClick != null) {
        SegmentedListItem(
            onClick = onClick,
            shapes = shapes,
            leadingContent = leading,
            trailingContent = trailing,
            supportingContent = { Text(supporting) },
        ) { Text(title) }
    } else {
        SegmentedListItem(
            shapes = shapes,
            leadingContent = leading,
            trailingContent = trailing,
            supportingContent = { Text(supporting) },
        ) { Text(title) }
    }
}

@Composable
private fun ThemeSelector(
    current: ThemeMode,
    onSelect: (ThemeMode) -> Unit,
) {
    val modes = listOf(
        ThemeMode.SYSTEM to "System",
        ThemeMode.LIGHT to "Light",
        ThemeMode.DARK to "Dark",
    )
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
    ) {
        modes.forEachIndexed { index, (mode, label) ->
            ToggleButton(
                checked = current == mode,
                onCheckedChange = { onSelect(mode) },
                shapes = when (index) {
                    0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                    modes.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                    else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                },
                modifier = Modifier
                    .weight(1f)
                    .semantics { role = Role.RadioButton },
            ) {
                Text(label, maxLines = 1)
            }
        }
    }
}

private fun shizukuSupporting(ui: SettingsUiState): String = when {
    ui.shizuku.ready && ui.shizuku.isRoot -> "Connected with root. Firewall commands are available."
    ui.shizuku.ready -> "Connected through ADB. Firewall commands are available."
    ui.shizuku.running -> "Permission needed. Tap to allow Muto in Shizuku."
    ui.shizuku.installed -> "Not running. Open Shizuku and start it, then come back."
    else -> "Not installed. Install Shizuku to unlock the App Firewall."
}

private fun openPolicySettings(context: Context) {
    runCatching {
        context.startActivity(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
    }
}

private fun openBatterySettings(context: Context) {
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

private fun openUrl(context: Context, url: String) {
    runCatching {
        context.startActivity(
            Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }
}

private const val BUY_ME_A_COFFEE_URL = "https://buymeacoffee.com/varadaraj2f"
