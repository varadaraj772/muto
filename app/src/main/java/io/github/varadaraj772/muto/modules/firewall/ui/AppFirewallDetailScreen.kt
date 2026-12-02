package io.github.varadaraj772.muto.modules.firewall.ui

import android.app.Activity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import io.github.varadaraj772.muto.core.ui.icons.MutoIcons

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.varadaraj772.muto.R
import io.github.varadaraj772.muto.core.AppContainer
import io.github.varadaraj772.muto.core.ui.components.AppIcon
import io.github.varadaraj772.muto.core.ui.components.BannerTone
import io.github.varadaraj772.muto.core.ui.components.EmptyState
import io.github.varadaraj772.muto.core.ui.components.InlineBanner
import io.github.varadaraj772.muto.core.ui.components.LoadingBlock
import io.github.varadaraj772.muto.core.ui.components.screenWindowInsets
import io.github.varadaraj772.muto.modules.firewall.domain.AppliedState
import io.github.varadaraj772.muto.modules.firewall.domain.FeedbackTone

@Composable
fun AppFirewallDetailScreen(
    container: AppContainer,
    packageName: String,
    onBack: () -> Unit,
) {
    val viewModel: AppDetailViewModel = viewModel(
        factory = AppDetailViewModel.factory(container, packageName),
        key = packageName,
    )
    val ui by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val vpnLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        viewModel.onVpnConsentResult(result.resultCode == Activity.RESULT_OK)
    }

    LaunchedEffect(Unit) {
        viewModel.vpnConsentRequests.collect { intent -> vpnLauncher.launch(intent) }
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

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.surface,
        contentWindowInsets = screenWindowInsets(),
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = { Text(ui.app?.label ?: "App details") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            painter = painterResource(MutoIcons.Back),
                            contentDescription = "Back",
                        )
                    }
                },
                actions = {
                    IconButton(onClick = viewModel::reload) {
                        Icon(
                            painter = painterResource(MutoIcons.Refresh),
                            contentDescription = "Refresh",
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                ),
            )
        },
    ) { padding ->
        when {
            ui.loading -> LoadingBlock(
                label = "Checking this app…",
                modifier = Modifier.padding(padding),
            )

            ui.missing || ui.app == null -> EmptyState(
                icon = MutoIcons.MissingApp,
                title = "This app isn't installed",
                message = "It may have been uninstalled. Its saved rule can be removed from the firewall list.",
                modifier = Modifier.padding(padding),
                actionLabel = "Go back",
                onAction = onBack,
            )

            else -> {
                val app = ui.app!!
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding)
                        .verticalScroll(rememberScrollState())
                        .padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 40.dp),
                    verticalArrangement = Arrangement.spacedBy(18.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        AppIcon(
                            packageName = app.packageName,
                            repository = container.installedApps,
                            size = 72.dp,
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = app.label,
                                style = MaterialTheme.typography.headlineSmallEmphasized,
                            )
                            Text(
                                text = if (app.isSystem) "System app" else "Installed app",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    StatusCard(
                        applied = ui.applied,
                        desiredBlocked = ui.desiredBlocked,
                        enabled = ui.enabled,
                    )

                    if (ui.engine == io.github.varadaraj772.muto.modules.firewall.domain.FirewallEngineType.LOCAL_VPN &&
                        ui.vpnNeedsPermission
                    ) {
                        InlineBanner(
                            title = "VPN permission needed",
                            message = "Allow Android to create Muto's local VPN for this rule.",
                            tone = BannerTone.WARNING,
                            icon = MutoIcons.Vpn,
                            actionLabel = "Allow VPN",
                            onAction = viewModel::requestVpnPermission,
                        )
                    }

                    if (!ui.enabled) {
                        InlineBanner(
                            title = "The firewall is off",
                            message = "Your choice will apply when the firewall is on.",
                            tone = BannerTone.NEUTRAL,
                            icon = MutoIcons.Info,
                        )
                    }

                    if (!app.canBeControlled) {
                        InlineBanner(
                            title = "Android can't apply this rule",
                            message = "Android doesn't allow internet rules for this system app.",
                            tone = BannerTone.WARNING,
                            icon = MutoIcons.Warning,
                        )
                    }

                    if (app.sharedWithOthers && app.canBeControlled) {
                        InlineBanner(
                            title = "Shared app identity",
                            message = "Apps that share this identity are blocked together.",
                            tone = BannerTone.INFO,
                            icon = MutoIcons.Apps,
                        )
                    }

                    FirewallActionButton(
                        blocked = ui.desiredBlocked,
                        busy = ui.busy,
                        enabled = app.canBeControlled && !ui.busy,
                        onClick = { viewModel.setBlocked(!ui.desiredBlocked) },
                    )

                    if (ui.applied == AppliedState.FAILED) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.Center,
                        ) {
                            TextButton(onClick = { viewModel.setBlocked(ui.desiredBlocked) }) {
                                Text("Try again")
                            }
                            TextButton(onClick = viewModel::reload) {
                                Text("Re-check status")
                            }
                        }
                    }

                    TechnicalDetails(app = app)
                }
            }
        }
    }
}

@Composable
private fun StatusCard(
    applied: AppliedState,
    desiredBlocked: Boolean,
    enabled: Boolean,
) {
    val container = when (applied) {
        AppliedState.BLOCKED -> MaterialTheme.colorScheme.tertiaryContainer
        AppliedState.ALLOWED -> MaterialTheme.colorScheme.secondaryContainer
        AppliedState.FAILED -> MaterialTheme.colorScheme.errorContainer
        else -> MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val content = when (applied) {
        AppliedState.BLOCKED -> MaterialTheme.colorScheme.onTertiaryContainer
        AppliedState.ALLOWED -> MaterialTheme.colorScheme.onSecondaryContainer
        AppliedState.FAILED -> MaterialTheme.colorScheme.onErrorContainer
        else -> MaterialTheme.colorScheme.onSurface
    }
    val headline = when {
        applied == AppliedState.BLOCKED -> "Internet blocked"
        applied == AppliedState.ALLOWED -> "Internet allowed"
        applied == AppliedState.FAILED -> "Couldn't apply the change"
        desiredBlocked && !enabled -> "Saved for later"
        applied == AppliedState.PENDING -> "Waiting to apply"
        else -> "Status not verified"
    }
    val supporting = when {
        applied == AppliedState.BLOCKED ->
            "No Wi-Fi or mobile data for this app."
        applied == AppliedState.ALLOWED ->
            "This app can use the internet."
        applied == AppliedState.FAILED ->
            "Android didn't confirm the change. Nothing was applied."
        desiredBlocked && !enabled ->
            "Turn the firewall on to block this app."
        applied == AppliedState.PENDING ->
            "Saved. Muto is applying this change."
        else ->
            "Connect Shizuku to verify this app's current state."
    }
    val icon = when {
        applied == AppliedState.BLOCKED -> MutoIcons.Blocked
        applied == AppliedState.FAILED -> MutoIcons.Error
        else -> MutoIcons.CheckCircle
    }

    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = container,
        contentColor = content,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(20.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                painter = painterResource(icon),
                contentDescription = null,
                modifier = Modifier.size(40.dp),
            )
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(headline, style = MaterialTheme.typography.titleLargeEmphasized)
                Text(
                    text = supporting,
                    style = MaterialTheme.typography.bodyMedium,
                    color = content.copy(alpha = 0.8f),
                )
            }
        }
    }
}

@Composable
private fun FirewallActionButton(
    blocked: Boolean,
    busy: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    if (blocked) {
        FilledTonalButton(
            onClick = onClick,
            enabled = enabled,
            shapes = ButtonDefaults.shapesFor(56.dp),
            contentPadding = ButtonDefaults.contentPaddingFor(56.dp),
            modifier = Modifier.fillMaxWidth().height(56.dp),
        ) {
            ActionContent(busy = busy, icon = MutoIcons.CheckCircle, label = "Allow internet")
        }
    } else {
        Button(
            onClick = onClick,
            enabled = enabled,
            shapes = ButtonDefaults.shapesFor(56.dp),
            contentPadding = ButtonDefaults.contentPaddingFor(56.dp),
            modifier = Modifier.fillMaxWidth().height(56.dp),
        ) {
            ActionContent(busy = busy, icon = MutoIcons.Blocked, label = "Block internet")
        }
    }
}

@Composable
private fun ActionContent(busy: Boolean, icon: Int, label: String) {
    if (busy) {
        CircularWavyProgressIndicator(modifier = Modifier.size(22.dp))
        Spacer(Modifier.size(10.dp))
        Text("Applying…", style = MaterialTheme.typography.titleMedium)
    } else {
        Icon(
            painter = painterResource(icon),
            contentDescription = null,
            modifier = Modifier.size(ButtonDefaults.iconSizeFor(56.dp)),
        )
        Spacer(Modifier.size(ButtonDefaults.iconSpacingFor(56.dp)))
        Text(label, style = ButtonDefaults.textStyleFor(56.dp))
    }
}

@Composable
private fun TechnicalDetails(app: io.github.varadaraj772.muto.modules.firewall.domain.FirewallApp) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val rotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec(),
        label = "technical-chevron",
    )
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Technical details",
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = { expanded = !expanded }) {
                    Icon(
                        painter = painterResource(MutoIcons.ExpandMore),
                        contentDescription = if (expanded) "Hide technical details" else "Show technical details",
                        modifier = Modifier.rotate(rotation),
                    )
                }
            }
            AnimatedVisibility(
                visible = expanded,
                enter = expandVertically(MaterialTheme.motionScheme.defaultSpatialSpec()) +
                    fadeIn(MaterialTheme.motionScheme.defaultEffectsSpec()),
                exit = shrinkVertically(MaterialTheme.motionScheme.defaultSpatialSpec()) +
                    fadeOut(MaterialTheme.motionScheme.defaultEffectsSpec()),
            ) {
                Column(
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    DetailLine("Package name", app.packageName, monospace = true)
                    DetailLine("App type", if (app.isSystem) "System app" else "User app")
                    if (app.sharedWithOthers) {
                        DetailLine(
                            "Shared app identity",
                            app.sharedUidPackages.joinToString(", "),
                            monospace = true,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DetailLine(label: String, value: String, monospace: Boolean = false) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        SelectionContainer {
            Text(
                text = value,
                style = if (monospace) {
                    MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace)
                } else {
                    MaterialTheme.typography.bodyMedium
                },
            )
        }
    }
}
