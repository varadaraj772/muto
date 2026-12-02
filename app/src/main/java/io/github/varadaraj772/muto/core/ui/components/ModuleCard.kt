package io.github.varadaraj772.muto.core.ui.components

import io.github.varadaraj772.muto.core.ui.icons.MutoIcons

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import io.github.varadaraj772.muto.R
import io.github.varadaraj772.muto.modules.ModuleInfo
import io.github.varadaraj772.muto.modules.ModuleStatus

@Composable
fun ModuleCard(
    module: ModuleInfo,
    modifier: Modifier = Modifier,
    statusText: String? = null,
    prominent: Boolean = false,
    onClick: (() -> Unit)? = null,
) {
    val available = module.status == ModuleStatus.AVAILABLE
    val container = when {
        prominent -> MaterialTheme.colorScheme.primaryContainer
        available -> MaterialTheme.colorScheme.surfaceContainerLow
        else -> MaterialTheme.colorScheme.surfaceContainerLowest
    }
    val onContainer = when {
        prominent -> MaterialTheme.colorScheme.onPrimaryContainer
        else -> MaterialTheme.colorScheme.onSurface
    }
    val iconContainer = when {
        prominent -> MaterialTheme.colorScheme.primary
        available -> MaterialTheme.colorScheme.secondaryContainer
        else -> MaterialTheme.colorScheme.surfaceContainerHighest
    }
    val iconContent = when {
        prominent -> MaterialTheme.colorScheme.onPrimary
        available -> MaterialTheme.colorScheme.onSecondaryContainer
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier,
            ),
        shape = MaterialTheme.shapes.extraLarge,
        color = container,
        contentColor = onContainer,
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconBadge(
                    icon = module.icon,
                    contentDescription = null,
                    size = 52.dp,
                    containerColor = iconContainer,
                    contentColor = iconContent,
                )
                Spacer(Modifier.weight(1f))
                when {
                    !available -> StatusPill("Coming soon", PillTone.NEUTRAL)
                    onClick != null -> Icon(
                        painter = painterResource(MutoIcons.ChevronRight),
                        contentDescription = null,
                        tint = if (prominent) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = module.title,
                    style = MaterialTheme.typography.titleLargeEmphasized,
                )
                Text(
                    text = module.description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (prominent) {
                        MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.78f)
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }
            if (statusText != null) {
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.labelLarge,
                    color = if (prominent) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                )
            }
        }
    }
}

@Composable
fun CompactModuleRow(
    module: ModuleInfo,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        IconBadge(
            icon = module.icon,
            contentDescription = null,
            size = 40.dp,
            containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(module.title, style = MaterialTheme.typography.titleSmall)
            Text(
                text = module.description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        StatusPill("Soon", PillTone.NEUTRAL)
    }
}
