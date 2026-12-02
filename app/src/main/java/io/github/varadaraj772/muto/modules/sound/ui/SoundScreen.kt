package io.github.varadaraj772.muto.modules.sound.ui

import io.github.varadaraj772.muto.core.ui.icons.MutoIcons

import android.Manifest
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalContext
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
import io.github.varadaraj772.muto.core.ui.components.BannerTone
import io.github.varadaraj772.muto.core.ui.components.IconBadge
import io.github.varadaraj772.muto.core.ui.components.InlineBanner
import io.github.varadaraj772.muto.core.ui.components.PillTone
import io.github.varadaraj772.muto.core.ui.components.SectionHeader
import io.github.varadaraj772.muto.core.ui.components.StatusPill
import io.github.varadaraj772.muto.core.ui.components.screenWindowInsets
import io.github.varadaraj772.muto.modules.sound.Placement
import io.github.varadaraj772.muto.modules.sound.SoundSnapshot
import android.text.format.DateFormat
import java.util.Date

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

    val setupItems = buildList {
        if (!ui.sound.batteryUnrestricted) add(SoundSetupItem.BATTERY)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !ui.notificationsGranted) {
            add(SoundSetupItem.NOTIFICATIONS)
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.surface,
        contentWindowInsets = screenWindowInsets(),
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Sound", style = MaterialTheme.typography.titleLarge)
                        Text(
                            "Ringer automation",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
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
            verticalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            SoundOverview(
                sound = ui.sound,
                onEnabledChange = viewModel::setEnabled,
                onTogglePause = viewModel::togglePause,
                onRequestPolicyAccess = { openPolicySettings(context) },
            )

            ScenarioSection(
                selected = ui.scenarios,
                onSelect = viewModel::setMode,
            )

            if (setupItems.isNotEmpty()) {
                SetupSection(
                    items = setupItems,
                    onOpenBattery = { openBatterySettings(context) },
                    onAllowNotifications = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    },
                )
            }

            TipsDisclosure()

            DiagnosticsDisclosure(debugState = ui.sound.debugState)
        }
    }
}

@Composable
private fun SoundOverview(
    sound: SoundSnapshot,
    onEnabledChange: (Boolean) -> Unit,
    onTogglePause: () -> Unit,
    onRequestPolicyAccess: () -> Unit,
) {
    val context = LocalContext.current
    val active = sound.enabled && sound.policyAccessGranted && !sound.isPaused
    val headline = when {
        !sound.policyAccessGranted -> "Ringer access needed"
        !sound.enabled -> "Sound is off"
        sound.isPaused -> "Paused"
        else -> "Watching your phone"
    }
    val supporting = when {
        !sound.policyAccessGranted ->
            "Allow ringer access so Muto can switch between silent, vibrate and ring."
        !sound.enabled -> "Turn it on and the ringer follows where your phone is."
        sound.isPaused -> {
            val until = DateFormat.getTimeFormat(context).format(Date(sound.pausedUntil))
            "The ringer stays as it is until $until."
        }
        else -> "The ringer changes automatically with placement and screen state."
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
        shape = MaterialTheme.shapes.extraLargeIncreased,
        color = if (active) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        contentColor = contentColor,
        modifier = Modifier.fillMaxWidth().animateContentSize(),
    ) {
        Column(
            modifier = Modifier.padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconBadge(
                    icon = MutoIcons.Sound,
                    contentDescription = null,
                    size = 56.dp,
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
                Switch(
                    checked = sound.enabled,
                    onCheckedChange = onEnabledChange,
                    modifier = Modifier.semantics {
                        contentDescription = "Sound automation"
                        stateDescription = if (sound.enabled) "On" else "Off"
                    },
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Sound automation", style = MaterialTheme.typography.labelLarge)
                Text(headline, style = MaterialTheme.typography.headlineMediumEmphasized)
                Text(
                    text = supporting,
                    style = MaterialTheme.typography.bodyMedium,
                    color = mutedColor,
                )
            }
            when {
                !sound.policyAccessGranted -> {
                    Button(
                        onClick = onRequestPolicyAccess,
                        shapes = ButtonDefaults.shapes(),
                    ) {
                        Icon(
                            painter = painterResource(MutoIcons.RingerAccess),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.size(8.dp))
                        Text("Allow ringer access")
                    }
                }
                sound.enabled -> {
                    Button(
                        onClick = onTogglePause,
                        shapes = ButtonDefaults.shapes(),
                    ) {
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
}

@Composable
private fun ScenarioSection(
    selected: Map<String, String>,
    onSelect: (SoundScenario, RingerChoice) -> Unit,
) {
    var expandedKey by rememberSaveable { mutableStateOf<String?>(null) }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionHeader(
            title = "Scenarios",
            subtitle = "Tap a situation to choose how the ringer behaves.",
        )
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column {
                SoundScenarios.forEachIndexed { index, scenario ->
                    ScenarioDisclosure(
                        scenario = scenario,
                        selected = selected[scenario.key],
                        expanded = expandedKey == scenario.key,
                        onToggle = {
                            expandedKey = if (expandedKey == scenario.key) null else scenario.key
                        },
                        onSelect = { choice -> onSelect(scenario, choice) },
                    )
                    if (index != SoundScenarios.lastIndex) {
                        HorizontalDivider(
                            modifier = Modifier.padding(start = 72.dp),
                            color = MaterialTheme.colorScheme.outlineVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ScenarioDisclosure(
    scenario: SoundScenario,
    selected: String?,
    expanded: Boolean,
    onToggle: () -> Unit,
    onSelect: (RingerChoice) -> Unit,
) {
    val rotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
        label = "scenario-chevron",
    )
    val current = RingerChoice.entries.firstOrNull { it.storageValue == selected }

    Column(modifier = Modifier.fillMaxWidth().animateContentSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClickLabel = if (expanded) "Collapse" else "Expand") { onToggle() }
                .padding(horizontal = 16.dp, vertical = 14.dp)
                .semantics {
                    role = Role.Button
                    stateDescription = if (expanded) "Expanded" else "Collapsed"
                },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            IconBadge(
                icon = scenario.icon(),
                contentDescription = null,
                size = 42.dp,
                containerColor = if (expanded) {
                    MaterialTheme.colorScheme.primaryContainer
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHighest
                },
                contentColor = if (expanded) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
            Text(
                text = scenario.title,
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.weight(1f),
            )
            if (current != null) {
                StatusPill(
                    text = current.label,
                    tone = current.tone(),
                    icon = current.icon(),
                )
            }
            Icon(
                painter = painterResource(MutoIcons.ExpandMore),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp).rotate(rotation),
            )
        }

        if (expanded) {
            Column(
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = scenario.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement =
                        Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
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
                            contentPadding = PaddingValues(horizontal = 4.dp),
                            modifier = Modifier
                                .weight(1f)
                                .semantics {
                                    role = Role.RadioButton
                                    contentDescription = choice.label
                                },
                        ) {
                            Text(
                                text = choice.label,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SetupSection(
    items: List<SoundSetupItem>,
    onOpenBattery: () -> Unit,
    onAllowNotifications: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionHeader(
            title = "Setup",
            subtitle = "Finish what's needed for reliable automation.",
        )
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column {
                items.forEachIndexed { index, item ->
                    when (item) {
                        SoundSetupItem.BATTERY -> SetupActionRow(
                            icon = MutoIcons.BackgroundBattery,
                            title = "Background running",
                            supporting = "Android may pause placement tracking.",
                            actionLabel = "Manage",
                            onAction = onOpenBattery,
                        )
                        SoundSetupItem.NOTIFICATIONS -> SetupActionRow(
                            icon = MutoIcons.Notifications,
                            title = "Notifications",
                            supporting = "Shows the ongoing status notification.",
                            actionLabel = "Allow",
                            onAction = onAllowNotifications,
                        )
                    }
                    if (index != items.lastIndex) {
                        HorizontalDivider(
                            modifier = Modifier.padding(start = 70.dp),
                            color = MaterialTheme.colorScheme.outlineVariant,
                        )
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
    actionLabel: String,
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
        TextButton(onClick = onAction) { Text(actionLabel) }
    }
}

@Composable
private fun TipsDisclosure() {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val rotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
        label = "tips-chevron",
    )

    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth().animateContentSize(),
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClickLabel = if (expanded) "Collapse" else "Expand") {
                        expanded = !expanded
                    }
                    .padding(horizontal = 16.dp, vertical = 14.dp)
                    .semantics {
                        role = Role.Button
                        stateDescription = if (expanded) "Expanded" else "Collapsed"
                    },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                IconBadge(
                    icon = MutoIcons.Info,
                    contentDescription = null,
                    size = 40.dp,
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text("Tips for reliable tracking", style = MaterialTheme.typography.titleSmall)
                    Text(
                        "Battery and autostart advice for some phones.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Icon(
                    painter = painterResource(MutoIcons.ExpandMore),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp).rotate(rotation),
                )
            }
            if (expanded) {
                Column(
                    modifier = Modifier.padding(start = 70.dp, end = 16.dp, bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        "On Xiaomi, Realme, OPPO, vivo and similar phones, set Autostart to " +
                            "on and battery usage to “No restrictions” for Muto. Otherwise " +
                            "Android may stop placement tracking.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    InlineBanner(
                        title = "Why this matters",
                        message = "Muto watches placement in the background. Battery savers " +
                            "can pause that work without telling you.",
                        tone = BannerTone.INFO,
                        icon = MutoIcons.BackgroundBattery,
                    )
                }
            }
        }
    }
}

@Composable
private fun DiagnosticsDisclosure(debugState: String?) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val rotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
        label = "diagnostics-chevron",
    )

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClickLabel = if (expanded) "Collapse" else "Expand") {
                    expanded = !expanded
                }
                .padding(horizontal = 4.dp, vertical = 10.dp)
                .semantics {
                    role = Role.Button
                    stateDescription = if (expanded) "Expanded" else "Collapsed"
                },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                painter = painterResource(MutoIcons.Diagnostics),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
            Text(
                "Diagnostics",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            Icon(
                painter = painterResource(MutoIcons.ExpandMore),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp).rotate(rotation),
            )
        }
        if (expanded) {
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        IconBadge(
                            icon = MutoIcons.Sensors,
                            contentDescription = null,
                            size = 36.dp,
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                "Last detection",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                debugState ?: "Waiting for the first detection…",
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    }
                    Text(
                        "Used for troubleshooting only.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.outline,
                    )
                }
            }
        }
    }
}

private enum class SoundSetupItem { BATTERY, NOTIFICATIONS }

private fun SoundScenario.icon(): Int = when (placement) {
    Placement.TABLE -> MutoIcons.Table
    Placement.HAND -> MutoIcons.Hand
    Placement.POCKET -> MutoIcons.Pocket
}

private fun RingerChoice.icon(): Int = when (this) {
    RingerChoice.SILENT -> MutoIcons.Silent
    RingerChoice.VIBRATE -> MutoIcons.Vibrate
    RingerChoice.RING -> MutoIcons.Sound
}

private fun RingerChoice.tone(): PillTone = when (this) {
    RingerChoice.SILENT -> PillTone.NEUTRAL
    RingerChoice.VIBRATE -> PillTone.SUCCESS
    RingerChoice.RING -> PillTone.PRIMARY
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
