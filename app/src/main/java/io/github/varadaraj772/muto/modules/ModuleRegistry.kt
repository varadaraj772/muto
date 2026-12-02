package io.github.varadaraj772.muto.modules

import io.github.varadaraj772.muto.core.ui.icons.MutoIcons

import androidx.annotation.DrawableRes
import io.github.varadaraj772.muto.R

enum class ModuleStatus { AVAILABLE, COMING_SOON }

data class ModuleInfo(
    val id: ModuleId,
    val title: String,
    val description: String,
    @param:DrawableRes val icon: Int,
    val status: ModuleStatus,
)

enum class ModuleId { FIREWALL, SOUND, AUTOMATION, PRIVACY, DEVICE, UTILITIES }

/**
 * The single registry of Muto modules. Adding a module means adding an entry
 * here, a route, and a screen — the home and tools surfaces update themselves.
 */
object ModuleRegistry {

    val modules: List<ModuleInfo> = listOf(
        ModuleInfo(
            id = ModuleId.FIREWALL,
            title = "App Firewall",
            description = "Choose which apps can reach the internet.",
            icon = MutoIcons.Firewall,
            status = ModuleStatus.AVAILABLE,
        ),
        ModuleInfo(
            id = ModuleId.SOUND,
            title = "Sound",
            description = "Match the ringer to where your phone is.",
            icon = MutoIcons.Sound,
            status = ModuleStatus.AVAILABLE,
        ),
        ModuleInfo(
            id = ModuleId.AUTOMATION,
            title = "Automation",
            description = "Turn everyday device actions into routines.",
            icon = MutoIcons.Automation,
            status = ModuleStatus.COMING_SOON,
        ),
        ModuleInfo(
            id = ModuleId.PRIVACY,
            title = "Privacy",
            description = "Practical privacy controls in one place.",
            icon = MutoIcons.Privacy,
            status = ModuleStatus.COMING_SOON,
        ),
        ModuleInfo(
            id = ModuleId.DEVICE,
            title = "Device",
            description = "Hardware, battery and network diagnostics.",
            icon = MutoIcons.Device,
            status = ModuleStatus.COMING_SOON,
        ),
        ModuleInfo(
            id = ModuleId.UTILITIES,
            title = "Utilities",
            description = "Small tools that save a step.",
            icon = MutoIcons.Utilities,
            status = ModuleStatus.COMING_SOON,
        ),
    )

    fun byId(id: ModuleId): ModuleInfo = modules.first { it.id == id }
}
