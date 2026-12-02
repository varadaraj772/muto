package io.github.varadaraj772.muto.modules.firewall.ui

import android.app.Activity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.varadaraj772.muto.core.AppContainer
import io.github.varadaraj772.muto.core.ui.components.AppIcon
import io.github.varadaraj772.muto.core.ui.components.BannerTone
import io.github.varadaraj772.muto.core.ui.components.EmptyState
import io.github.varadaraj772.muto.core.ui.components.IconBadge
import io.github.varadaraj772.muto.core.ui.components.InlineBanner
import io.github.varadaraj772.muto.core.ui.components.LoadingBlock
import io.github.varadaraj772.muto.core.ui.components.screenWindowInsets
import io.github.varadaraj772.muto.core.ui.icons.MutoIcons
import io.github.varadaraj772.muto.modules.firewall.domain.AppliedState
import io.github.varadaraj772.muto.modules.firewall.domain.FeedbackTone
import io.github.varadaraj772.muto.modules.firewall.domain.FirewallEngineType
import io.github.varadaraj772.muto.modules.firewall.domain.FirewallSort
import io.github.varadaraj772.muto.modules.firewall.domain.LocalVpnPhase
import io.github.varadaraj772.muto.modules.firewall.domain.LocalVpnState
import io.github.varadaraj772.muto.modules.firewall.shizuku.ShizukuPermission

@Composable
fun FirewallScreen(
    container: AppContainer,
    onBack: () -> Unit,
    onOpenSetup: () -> Unit,
    onOpenApp: (String) -> Unit,
) {
    val viewModel: FirewallViewModel = viewModel(factory = FirewallViewModel.factory(container))
    val ui by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var menuOpen by remember { mutableStateOf(false) }
    var engineDialogOpen by remember { mutableStateOf(false) }
    var engineDialogSuppressed by remember { mutableStateOf(false) }
    var pendingShizukuSetup by remember { mutableStateOf(false) }

    val vpnLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        viewModel.onVpnConsentResult(result.resultCode == Activity.RESULT_OK)
    }

    LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
        viewModel.onResume()
    }

    LaunchedEffect(Unit) {
        viewModel.vpnConsentRequests.collect { intent -> vpnLauncher.launch(intent) }
    }

    LaunchedEffect(ui.engine, pendingShizukuSetup) {
        if (pendingShizukuSetup && ui.engine == FirewallEngineType.SHIZUKU) {
            pendingShizukuSetup = false
            if (!ui.shizuku.ready) onOpenSetup()
        }
    }

    LaunchedEffect(ui.feedback?.id) {
        val feedback = ui.feedback ?: return@LaunchedEffect
        snackbar.showSnackbar(
            message = feedback.message,
            duration = if (feedback.tone == FeedbackTone.ERROR) {
                SnackbarDuration.Long
            } else {
                SnackbarDuration.Short
            },
        )
        viewModel.clearFeedback()
    }

    val showEngineDialog = engineDialogOpen ||
        (!ui.loading && !ui.engineChosen && !engineDialogSuppressed)

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.surface,
        contentWindowInsets = screenWindowInsets(),
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = { Text("App Firewall") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            painter = painterResource(MutoIcons.Back),
                            contentDescription = "Back",
                        )
                    }
                },
                actions = {
                    Box {
                        IconButton(onClick = { menuOpen = true }) {
                            Icon(
                                painter = painterResource(MutoIcons.More),
                                contentDescription = "Firewall options",
                            )
                        }
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            DropdownMenuItem(
                                text = { Text(if (ui.includeSystem) "Hide system apps" else "Include system apps") },
                                onClick = {
                                    menuOpen = false
                                    viewModel.setIncludeSystem(!ui.includeSystem)
                                },
                                leadingIcon = {
                                    Icon(
                                        painter = painterResource(
                                            if (ui.includeSystem) MutoIcons.Check else MutoIcons.Apps,
                                        ),
                                        contentDescription = null,
                                    )
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Firewall engine") },
                                onClick = {
                                    menuOpen = false
                                    engineDialogOpen = true
                                },
                                leadingIcon = {
                                    Icon(
                                        painter = painterResource(
                                            if (ui.engine == FirewallEngineType.LOCAL_VPN) {
                                                MutoIcons.Vpn
                                            } else {
                                                MutoIcons.ShizukuAccess
                                            },
                                        ),
                                        contentDescription = null,
                                    )
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Sort A to Z") },
                                onClick = {
                                    menuOpen = false
                                    viewModel.setSort(FirewallSort.NAME_ASC)
                                },
                                leadingIcon = if (ui.sort == FirewallSort.NAME_ASC) {
                                    { Icon(painterResource(MutoIcons.Check), null) }
                                } else {
                                    null
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Sort Z to A") },
                                onClick = {
                                    menuOpen = false
                                    viewModel.setSort(FirewallSort.NAME_DESC)
                                },
                                leadingIcon = if (ui.sort == FirewallSort.NAME_DESC) {
                                    { Icon(painterResource(MutoIcons.Check), null) }
                                } else {
                                    null
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Blocked apps first") },
                                onClick = {
                                    menuOpen = false
                                    viewModel.setSort(FirewallSort.BLOCKED_FIRST)
                                },
                                leadingIcon = if (ui.sort == FirewallSort.BLOCKED_FIRST) {
                                    { Icon(painterResource(MutoIcons.Check), null) }
                                } else {
                                    null
                                },
                            )
                            if (ui.engine == FirewallEngineType.SHIZUKU) {
                                DropdownMenuItem(
                                    text = { Text("Shizuku setup") },
                                    onClick = {
                                        menuOpen = false
                                        onOpenSetup()
                                    },
                                    leadingIcon = {
                                        Icon(painterResource(MutoIcons.ShizukuAccess), null)
                                    },
                                )
                            }
                            DropdownMenuItem(
                                text = { Text("Check again") },
                                onClick = {
                                    menuOpen = false
                                    viewModel.refreshShizuku()
                                    viewModel.retry()
                                },
                                leadingIcon = {
                                    Icon(painterResource(MutoIcons.Refresh), null)
                                },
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
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                FirewallEngineRow(
                    engine = ui.engine,
                    onChange = { engineDialogOpen = true },
                )
            }

            item {
                if (ui.engine == FirewallEngineType.LOCAL_VPN) {
                    LocalVpnMasterCard(
                        ui = ui,
                        onEnabledChange = viewModel::setEnabled,
                        onRequestVpnPermission = viewModel::requestVpnPermission,
                        onRetry = viewModel::retry,
                    )
                } else {
                    ShizukuMasterCard(
                        ui = ui,
                        onEnabledChange = viewModel::setEnabled,
                        onOpenSetup = onOpenSetup,
                        onRetry = viewModel::retry,
                    )
                }
            }

            if (ui.engine == FirewallEngineType.SHIZUKU && ui.failures > 0) {
                item {
                    InlineBanner(
                        title = "Some apps need attention",
                        message = "${ui.failures} app${if (ui.failures == 1) "" else "s"} " +
                            "couldn't be updated. Your saved choices are still here.",
                        tone = BannerTone.WARNING,
                        icon = MutoIcons.SyncProblem,
                        actionLabel = "Try again",
                        onAction = viewModel::retry,
                    )
                }
            }

            item {
                OutlinedTextField(
                    value = ui.query,
                    onValueChange = viewModel::setQuery,
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("Search apps") },
                    leadingIcon = {
                        Icon(painterResource(MutoIcons.Search), contentDescription = null)
                    },
                    trailingIcon = {
                        if (ui.query.isNotEmpty()) {
                            IconButton(onClick = { viewModel.setQuery("") }) {
                                Icon(
                                    painter = painterResource(MutoIcons.Clear),
                                    contentDescription = "Clear search",
                                )
                            }
                        }
                    },
                    singleLine = true,
                    shape = CircleShape,
                )
            }

            item {
                FilterBar(
                    selected = ui.filter,
                    onSelect = viewModel::setFilter,
                )
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = if (ui.loading) "Apps" else "${ui.rows.size} app${if (ui.rows.size == 1) "" else "s"}",
                        style = MaterialTheme.typography.titleMediumEmphasized,
                    )
                    Spacer(Modifier.weight(1f))
                    if (ui.totalApps > 0) {
                        Text(
                            text = "${ui.blockedCount} selected",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            if (ui.loading && ui.rows.isEmpty()) {
                item { LoadingBlock(label = "Reading installed apps…") }
            } else if (ui.rows.isEmpty()) {
                item {
                    EmptyState(
                        icon = if (ui.query.isNotBlank()) MutoIcons.NoResults else MutoIcons.Apps,
                        title = if (ui.query.isNotBlank()) "No apps found" else "No apps to show",
                        message = if (ui.query.isNotBlank()) {
                            "Try a different name, or clear the search."
                        } else {
                            "System apps are hidden. Include them from the options menu."
                        },
                        actionLabel = if (ui.query.isNotBlank()) "Clear search" else null,
                        onAction = if (ui.query.isNotBlank()) {
                            { viewModel.setQuery("") }
                        } else {
                            null
                        },
                    )
                }
            } else {
                items(items = ui.rows, key = { it.app.packageName }) { row ->
                    FirewallAppRow(
                        row = row,
                        engine = ui.engine,
                        enabled = ui.enabled,
                        supported = ui.capability.supported,
                        shizukuReady = ui.shizuku.ready,
                        vpn = ui.vpn,
                        vpnNeedsPermission = ui.vpnNeedsPermission,
                        busy = row.app.packageName in ui.busyPackages,
                        repository = container.installedApps,
                        onToggle = { allowed -> viewModel.setBlocked(row.app.packageName, !allowed) },
                        onClick = { onOpenApp(row.app.packageName) },
                    )
                }
            }

            item {
                Text(
                    text = "Only the apps you choose are affected.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.outline,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
        }
    }

    if (showEngineDialog) {
        EngineChoiceDialog(
            current = ui.engine,
            onConfirm = { engine ->
                engineDialogOpen = false
                engineDialogSuppressed = true
                pendingShizukuSetup = engine == FirewallEngineType.SHIZUKU && !ui.shizuku.ready
                viewModel.setEngine(engine)
            },
            onDismiss = {
                engineDialogOpen = false
                engineDialogSuppressed = true
                viewModel.dismissEngineChooser()
            },
        )
    }
}

@Composable
private fun FirewallEngineRow(
    engine: FirewallEngineType,
    onChange: () -> Unit,
) {
    val isVpn = engine == FirewallEngineType.LOCAL_VPN
    Surface(
        onClick = onChange,
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            IconBadge(
                icon = if (isVpn) MutoIcons.Vpn else MutoIcons.ShizukuAccess,
                contentDescription = null,
                size = 40.dp,
                containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (isVpn) "Local VPN" else "Shizuku",
                    style = MaterialTheme.typography.titleSmall,
                )
                Text(
                    text = "Tap to change engine",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                text = "Change",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
            Icon(
                painter = painterResource(MutoIcons.ChevronRight),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun LocalVpnMasterCard(
    ui: FirewallUiState,
    onEnabledChange: (Boolean) -> Unit,
    onRequestVpnPermission: () -> Unit,
    onRetry: () -> Unit,
) {
    val active = ui.vpn.phase == LocalVpnPhase.ACTIVE
    val needsPermission = ui.enabled && ui.vpnNeedsPermission
    val starting = ui.enabled && ui.blockedCount > 0 && ui.vpn.phase == LocalVpnPhase.PREPARING
    val cardActive = active || (ui.enabled && ui.blockedCount == 0)
    val vpnBlockedCount = if (active) ui.vpn.activePackages.size else 0
    val stoppedWithRules = ui.enabled &&
        ui.blockedCount > 0 &&
        !active &&
        !needsPermission &&
        ui.vpn.phase in setOf(
            LocalVpnPhase.IDLE,
            LocalVpnPhase.STOPPED,
        )

    val headline = when {
        !ui.enabled -> "Firewall is off"
        needsPermission -> "Allow VPN"
        ui.vpn.phase == LocalVpnPhase.REVOKED -> "VPN was turned off"
        ui.vpn.phase == LocalVpnPhase.ERROR -> "VPN couldn't start"
        starting -> "Starting the VPN…"
        stoppedWithRules -> "VPN isn't running"
        else -> "Firewall is on"
    }
    val supporting = when {
        !ui.enabled -> "A local VPN blocks only the apps you choose. Nothing is sent anywhere."
        needsPermission -> "Android needs your permission to create the local VPN."
        ui.vpn.phase == LocalVpnPhase.REVOKED -> "Turn the firewall off and on to reconnect."
        ui.vpn.phase == LocalVpnPhase.ERROR ->
            ui.vpn.message ?: "Turn the firewall off and on to retry."
        starting -> "Muto is setting up the local VPN."
        stoppedWithRules -> "Retry, or turn the firewall off and on."
        ui.blockedCount == 0 -> "No apps blocked yet. Choose an app below."
        active -> "$vpnBlockedCount app${if (vpnBlockedCount == 1) "" else "s"} blocked. " +
            "Nothing leaves your device."
        else -> "The VPN isn't running. Turn the firewall off and on to retry."
    }

    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = if (cardActive) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        contentColor = if (cardActive) {
            MaterialTheme.colorScheme.onPrimaryContainer
        } else {
            MaterialTheme.colorScheme.onSurface
        },
        modifier = Modifier.fillMaxWidth().animateContentSize(),
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconBadge(
                    icon = MutoIcons.Vpn,
                    contentDescription = null,
                    size = 52.dp,
                    containerColor = if (cardActive) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.secondaryContainer
                    },
                    contentColor = if (cardActive) {
                        MaterialTheme.colorScheme.onPrimary
                    } else {
                        MaterialTheme.colorScheme.onSecondaryContainer
                    },
                )
                Spacer(Modifier.weight(1f))
                if (ui.busy) {
                    CircularWavyProgressIndicator(
                        modifier = Modifier.size(24.dp),
                        color = if (cardActive) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                } else {
                    Switch(
                        checked = ui.enabled,
                        onCheckedChange = onEnabledChange,
                        modifier = Modifier.semantics {
                            contentDescription = "App Firewall"
                            stateDescription = if (ui.enabled) "On" else "Off"
                        },
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(headline, style = MaterialTheme.typography.titleLargeEmphasized)
                Text(
                    text = supporting,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (cardActive) {
                        MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.78f)
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }

            when {
                needsPermission -> {
                    Button(
                        onClick = onRequestVpnPermission,
                        shapes = ButtonDefaults.shapes(),
                    ) { Text("Allow VPN") }
                }
                ui.vpn.phase == LocalVpnPhase.ERROR ||
                    ui.vpn.phase == LocalVpnPhase.REVOKED ||
                    stoppedWithRules -> {
                    Button(
                        onClick = onRetry,
                        shapes = ButtonDefaults.shapes(),
                    ) { Text("Try again") }
                }
            }
        }
    }
}

@Composable
private fun ShizukuMasterCard(
    ui: FirewallUiState,
    onEnabledChange: (Boolean) -> Unit,
    onOpenSetup: () -> Unit,
    onRetry: () -> Unit,
) {
    val checkingSupport = ui.shizuku.ready &&
        ui.capability == io.github.varadaraj772.muto.modules.firewall.domain.FirewallCapability.Unknown
    val headline = when {
        !ui.shizuku.installed -> "Shizuku isn't installed"
        !ui.shizuku.running -> "Shizuku is off"
        ui.shizuku.permission != ShizukuPermission.GRANTED -> "Allow Muto in Shizuku"
        checkingSupport -> "Checking support…"
        !ui.capability.supported -> "Not supported on this build"
        ui.restoring -> "Restoring saved rules…"
        ui.enabled -> "Firewall is on"
        else -> "Firewall is off"
    }
    val supporting = when {
        !ui.shizuku.installed -> "One-time setup. No root required."
        !ui.shizuku.running -> "Start Shizuku to manage app access."
        ui.shizuku.permission != ShizukuPermission.GRANTED -> "Tap below to grant access."
        checkingSupport -> "Verifying that this Android build can apply internet rules."
        !ui.capability.supported ->
            ui.capability.detail ?: "This Android build can't verify firewall changes."
        ui.restoring -> "Restoring your saved rules…"
        ui.enabled -> "${ui.blockedCount} app${if (ui.blockedCount == 1) "" else "s"} blocked from the internet."
        else -> "Choose which apps can go online."
    }
    val needsSetup = !ui.shizuku.ready || (!ui.capability.supported && !checkingSupport)
    val canToggle = ui.shizuku.ready && ui.capability.supported && !ui.busy && !ui.restoring

    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = if (ui.enabled) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        contentColor = if (ui.enabled) {
            MaterialTheme.colorScheme.onPrimaryContainer
        } else {
            MaterialTheme.colorScheme.onSurface
        },
        modifier = Modifier.fillMaxWidth().animateContentSize(),
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconBadge(
                    icon = MutoIcons.Firewall,
                    contentDescription = null,
                    size = 52.dp,
                    containerColor = if (ui.enabled) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.secondaryContainer
                    },
                    contentColor = if (ui.enabled) {
                        MaterialTheme.colorScheme.onPrimary
                    } else {
                        MaterialTheme.colorScheme.onSecondaryContainer
                    },
                )
                Spacer(Modifier.weight(1f))
                if (ui.busy || ui.restoring) {
                    CircularWavyProgressIndicator(
                        modifier = Modifier.size(24.dp),
                        color = if (ui.enabled) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                } else {
                    Switch(
                        checked = ui.enabled,
                        onCheckedChange = onEnabledChange,
                        enabled = canToggle,
                        modifier = Modifier.semantics {
                            contentDescription = "App Firewall"
                            stateDescription = if (ui.enabled) "On" else "Off"
                        },
                    )
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = headline,
                    style = MaterialTheme.typography.titleLargeEmphasized,
                )
                Text(
                    text = supporting,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (ui.enabled) {
                        MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.78f)
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }
            if (checkingSupport) {
                TextButton(onClick = onRetry) { Text("Check again") }
            } else if (needsSetup) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = onOpenSetup,
                        shapes = ButtonDefaults.shapes(),
                    ) {
                        Text(
                            if (ui.shizuku.installed || ui.shizuku.running) {
                                "Continue setup"
                            } else {
                                "Set up Shizuku"
                            }
                        )
                    }
                    if (ui.shizuku.ready) {
                        TextButton(onClick = onRetry) { Text("Check again") }
                    }
                }
            }
        }
    }
}

@Composable
private fun EngineChoiceDialog(
    current: FirewallEngineType,
    onConfirm: (FirewallEngineType) -> Unit,
    onDismiss: () -> Unit,
) {
    var selected by remember(current) { mutableStateOf(current) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Choose a firewall engine") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                EngineOption(
                    selected = selected == FirewallEngineType.LOCAL_VPN,
                    icon = MutoIcons.Vpn,
                    title = "Local VPN",
                    description = "Easy setup. No additional apps required.",
                    onClick = { selected = FirewallEngineType.LOCAL_VPN },
                )
                EngineOption(
                    selected = selected == FirewallEngineType.SHIZUKU,
                    icon = MutoIcons.ShizukuAccess,
                    title = "Shizuku",
                    description = "Advanced setup. No VPN connection required.",
                    onClick = { selected = FirewallEngineType.SHIZUKU },
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(selected) }) { Text("Continue") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Not now") }
        },
    )
}

@Composable
private fun EngineOption(
    selected: Boolean,
    icon: Int,
    title: String,
    description: String,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.large,
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
        contentColor = if (selected) {
            MaterialTheme.colorScheme.onPrimaryContainer
        } else {
            MaterialTheme.colorScheme.onSurface
        },
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            IconBadge(
                icon = icon,
                contentDescription = null,
                size = 40.dp,
                containerColor = if (selected) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHighest
                },
                contentColor = if (selected) {
                    MaterialTheme.colorScheme.onPrimary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                Text(
                    description,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (selected) {
                        MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }
            RadioButton(selected = selected, onClick = null)
        }
    }
}

@Composable
private fun FilterBar(
    selected: AppFilter,
    onSelect: (AppFilter) -> Unit,
) {
    val options = listOf(
        AppFilter.ALL to "All",
        AppFilter.BLOCKED to "Blocked",
        AppFilter.ALLOWED to "Allowed",
    )
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
    ) {
        options.forEachIndexed { index, (filter, label) ->
            ToggleButton(
                checked = selected == filter,
                onCheckedChange = { onSelect(filter) },
                shapes = when (index) {
                    0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                    options.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                    else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                },
                modifier = Modifier
                    .weight(1f)
                    .semantics { role = Role.RadioButton },
            ) { Text(label, maxLines = 1) }
        }
    }
}

@Composable
private fun FirewallAppRow(
    row: FirewallRow,
    engine: FirewallEngineType,
    enabled: Boolean,
    supported: Boolean,
    shizukuReady: Boolean,
    vpn: LocalVpnState,
    vpnNeedsPermission: Boolean,
    busy: Boolean,
    repository: io.github.varadaraj772.muto.modules.firewall.data.InstalledAppsRepository,
    onToggle: (Boolean) -> Unit,
    onClick: () -> Unit,
) {
    val app = row.app
    val controllable = app.canBeControlled &&
        (engine == FirewallEngineType.LOCAL_VPN || supported)
    val canToggle = controllable && !busy &&
        (engine == FirewallEngineType.LOCAL_VPN || shizukuReady)
    val allowed = !row.desiredBlocked
    val status = statusFor(row, engine, enabled, supported, vpn, vpnNeedsPermission)

    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            AppIcon(packageName = app.packageName, repository = repository, size = 44.dp)
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = app.label,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = status.text,
                        style = MaterialTheme.typography.bodySmall,
                        color = status.color,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (app.isSystem) {
                        Text(
                            text = "· System",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.outline,
                        )
                    }
                }
            }
            if (busy) {
                CircularWavyProgressIndicator(modifier = Modifier.size(22.dp))
            } else {
                Switch(
                    checked = allowed,
                    onCheckedChange = onToggle,
                    enabled = canToggle,
                    modifier = Modifier.semantics {
                        contentDescription = "Internet for ${app.label}"
                        stateDescription = when {
                            !controllable -> "Not available"
                            allowed -> "Allowed"
                            else -> "Blocked"
                        }
                    },
                )
            }
        }
    }
}

private data class RowStatus(val text: String, val color: androidx.compose.ui.graphics.Color)

@Composable
private fun statusFor(
    row: FirewallRow,
    engine: FirewallEngineType,
    enabled: Boolean,
    supported: Boolean,
    vpn: LocalVpnState,
    vpnNeedsPermission: Boolean,
): RowStatus {
    val scheme = MaterialTheme.colorScheme
    if (!row.app.canBeControlled) {
        return RowStatus("Can't be controlled", scheme.outline)
    }

    if (engine == FirewallEngineType.LOCAL_VPN) {
        return when {
            !enabled && row.desiredBlocked ->
                RowStatus("Blocked when firewall is on", scheme.onSurfaceVariant)
            !enabled ->
                RowStatus("Internet allowed", scheme.onSurfaceVariant)
            !row.desiredBlocked ->
                RowStatus("Internet allowed", scheme.onSurfaceVariant)
            vpnNeedsPermission ->
                RowStatus("Waiting for VPN permission", scheme.onSurfaceVariant)
            vpn.phase == LocalVpnPhase.ACTIVE &&
                row.app.packageName in vpn.activePackages ->
                RowStatus("Internet blocked", scheme.onSurfaceVariant)
            vpn.phase == LocalVpnPhase.ACTIVE ->
                RowStatus("Couldn't apply · tap for details", scheme.error)
            vpn.phase == LocalVpnPhase.ERROR ||
                vpn.phase == LocalVpnPhase.REVOKED ->
                RowStatus("Couldn't apply · tap for details", scheme.error)
            vpn.phase == LocalVpnPhase.PREPARING ->
                RowStatus("Applying…", scheme.onSurfaceVariant)
            else ->
                RowStatus("Waiting to apply", scheme.onSurfaceVariant)
        }
    }

    return when {
        !supported && !enabled ->
            RowStatus("Internet allowed", scheme.onSurfaceVariant)
        !supported ->
            RowStatus("Not verified", scheme.outline)
        !enabled && row.desiredBlocked ->
            RowStatus("Blocked when firewall is on", scheme.onSurfaceVariant)
        !enabled ->
            RowStatus("Internet allowed", scheme.onSurfaceVariant)
        row.applied == AppliedState.BLOCKED ->
            RowStatus("Internet blocked", scheme.onSurfaceVariant)
        row.applied == AppliedState.ALLOWED ->
            RowStatus("Internet allowed", scheme.onSurfaceVariant)
        row.applied == AppliedState.PENDING ->
            RowStatus("Waiting to apply", scheme.onSurfaceVariant)
        row.applied == AppliedState.FAILED ->
            RowStatus("Couldn't apply · tap for details", scheme.error)
        else ->
            RowStatus("Not verified", scheme.outline)
    }
}
