package io.github.varadaraj772.muto.modules.firewall.setup

import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import java.util.Locale

/** OEM-specific wording for the two Android settings screens. */
data class SetupGuide(
    val manufacturer: String,
    val aboutPhonePath: String,
    val buildNumberLabel: String,
    val developerOptionsPath: String,
    val wirelessDebuggingPath: String,
)

object SetupGuidance {

    fun forDevice(manufacturer: String = Build.MANUFACTURER): SetupGuide {
        val name = manufacturer.ifBlank { "Android" }
        val key = manufacturer.lowercase(Locale.ROOT)

        return when {
            key.contains("samsung") -> SetupGuide(
                manufacturer = name,
                aboutPhonePath = "Settings → About phone → Software information",
                buildNumberLabel = "Build number",
                developerOptionsPath = "Settings → Developer options",
                wirelessDebuggingPath = "Developer options → Wireless debugging",
            )

            key.contains("xiaomi") || key.contains("redmi") || key.contains("poco") -> SetupGuide(
                manufacturer = name,
                aboutPhonePath = "Settings → About phone",
                buildNumberLabel = "MIUI version or HyperOS version",
                developerOptionsPath = "Settings → Additional settings → Developer options",
                wirelessDebuggingPath = "Developer options → Wireless debugging",
            )

            key.contains("oneplus") || key.contains("oppo") || key.contains("realme") -> SetupGuide(
                manufacturer = name,
                aboutPhonePath = "Settings → About device → Version",
                buildNumberLabel = "Build number",
                developerOptionsPath = "Settings → System → Developer options",
                wirelessDebuggingPath = "Developer options → Wireless debugging",
            )

            key.contains("google") || key.contains("pixel") -> SetupGuide(
                manufacturer = name,
                aboutPhonePath = "Settings → About phone",
                buildNumberLabel = "Build number",
                developerOptionsPath = "Settings → System → Developer options",
                wirelessDebuggingPath = "Developer options → Wireless debugging",
            )

            key.contains("nothing") -> SetupGuide(
                manufacturer = name,
                aboutPhonePath = "Settings → About phone",
                buildNumberLabel = "Build number",
                developerOptionsPath = "Settings → System → Developer options",
                wirelessDebuggingPath = "Developer options → Wireless debugging",
            )

            else -> SetupGuide(
                manufacturer = name,
                aboutPhonePath = "Settings → About phone",
                buildNumberLabel = "Build number",
                developerOptionsPath = "Settings → System → Developer options",
                wirelessDebuggingPath = "Developer options → Wireless debugging",
            )
        }
    }
}

/**
 * Reads the two Android settings that can be checked without special access.
 * A null result means "not reliable on this build"; the wizard then offers a
 * manual confirmation instead of guessing.
 */
object DeviceSetupSignals {

    fun supportsWirelessDebugging(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R

    fun developerOptionsEnabled(context: Context): Boolean? = readGlobalFlag(
        context,
        Settings.Global.DEVELOPMENT_SETTINGS_ENABLED,
    )

    fun wirelessDebuggingEnabled(context: Context): Boolean? {
        if (!supportsWirelessDebugging()) return null
        // Not a public constant, but the value is readable on AOSP and most OEMs.
        return readGlobalFlag(context, "adb_wifi_enabled")
    }

    private fun readGlobalFlag(context: Context, key: String): Boolean? = runCatching {
        Settings.Global.getInt(context.contentResolver, key, 0) == 1
    }.getOrNull()
}

/**
 * Opens the closest supported system screen. There is no public intent for the
 * Wireless Debugging page itself, so the wizard always opens Developer options
 * and asks the user to pick Wireless debugging.
 */
object SetupSettings {

    fun openAboutPhone(context: Context): Boolean =
        launch(context, Settings.ACTION_DEVICE_INFO_SETTINGS) ||
            launch(context, Settings.ACTION_SETTINGS)

    fun openDeveloperOptions(context: Context): Boolean =
        launch(context, Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS) ||
            launch(context, Settings.ACTION_SETTINGS)

    private fun launch(context: Context, action: String): Boolean = runCatching {
        context.startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    }.getOrDefault(false)
}
