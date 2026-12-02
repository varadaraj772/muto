package io.github.varadaraj772.muto.modules.firewall.ui

import io.github.varadaraj772.muto.core.ui.icons.MutoIcons

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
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
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.varadaraj772.muto.R
import io.github.varadaraj772.muto.core.AppContainer
import io.github.varadaraj772.muto.core.ui.components.AppIcon
import io.github.varadaraj772.muto.core.ui.components.BannerTone
import io.github.varadaraj772.muto.core.ui.components.EmptyState
import io.github.varadaraj772.muto.core.ui.components.IconBadge
import io.github.varadaraj772.muto.core.ui.components.InlineBanner
import io.github.varadaraj772.muto.core.ui.components.LoadingBlock
import io.github.varadaraj772.muto.core.ui.components.PillTone
import io.github.varadaraj772.muto.core.ui.components.StatusPill
import io.github.varadaraj772.muto.core.ui.components.screenWindowInsets
import io.github.varadaraj772.muto.modules.firewall.domain.AppliedState
import io.github.varadaraj772.muto.modules.firewall.domain.FirewallSort
import io.github.varadaraj772.muto.modules.firewall.domain.FeedbackTone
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
                            DropdownMenuItem(
                                text = { Text("Firewall setup") },
                                onClick = {
                                    menuOpen = false
                                    onOpenSetup()
                                },
                                leadingIcon = {
                                    Icon(painterResource(MutoIcons.ShizukuAccess), null)
                                },
                            )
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
                FirewallMasterCard(
                    ui = ui,
                    onEnabledChange = viewModel::setEnabled,
                    onOpenSetup = onOpenSetup,
                    onRetry = viewModel::retry,
                )
            }

            if (ui.failures > 0) {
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
                            text = "${ui.blockedCount} blocked",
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
                        enabled = ui.enabled,
                        supported = ui.capability.supported,
                        shizukuReady = ui.shizuku.ready,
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
}

@Composable
private fun FirewallMasterCard(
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
                    androidx.compose.material3.Button(
                        onClick = onOpenSetup,
                        shapes = androidx.compose.material3.ButtonDefaults.shapes(),
                    ) {
                        Text(if (ui.shizuku.installed || ui.shizuku.running) "Continue setup" else "Set up Shizuku")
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
    enabled: Boolean,
    supported: Boolean,
    shizukuReady: Boolean,
    busy: Boolean,
    repository: io.github.varadaraj772.muto.modules.firewall.data.InstalledAppsRepository,
    onToggle: (Boolean) -> Unit,
    onClick: () -> Unit,
) {
    val app = row.app
    val controllable = app.canBeControlled && supported
    val allowed = !row.desiredBlocked
    val status = statusFor(row, enabled, supported)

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
                    enabled = controllable && shizukuReady && !busy,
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
private fun statusFor(row: FirewallRow, enabled: Boolean, supported: Boolean): RowStatus {
    val scheme = MaterialTheme.colorScheme
    return when {
        !row.app.canBeControlled ->
            RowStatus("Can't be controlled", scheme.outline)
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
