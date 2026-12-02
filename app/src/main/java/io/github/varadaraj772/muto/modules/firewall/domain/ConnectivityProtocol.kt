package io.github.varadaraj772.muto.modules.firewall.domain

/**
 * The exact command-line contract used by the Shizuku UserService.
 *
 * Android 14 QPR2+ (and some vendor builds) exposes these `cmd connectivity`
 * commands. Never assume they exist: always probe first and verify the result.
 */
object ConnectivityProtocol {

    const val CMD_BINARY = "/system/bin/cmd"

    fun getChainArgs(): List<String> =
        listOf(CMD_BINARY, "connectivity", "get-chain3-enabled")

    fun setChainArgs(enabled: Boolean): List<String> =
        listOf(CMD_BINARY, "connectivity", "set-chain3-enabled", enabled.toString())

    fun getPackageArgs(packageName: String): List<String> =
        listOf(CMD_BINARY, "connectivity", "get-package-networking-enabled", packageName)

    fun setPackageArgs(packageName: String, allowed: Boolean): List<String> =
        listOf(
            CMD_BINARY,
            "connectivity",
            "set-package-networking-enabled",
            allowed.toString(),
            packageName,
        )

    /** Parses `chain:enabled` / `chain:disabled`. Returns null for anything else. */
    fun parseChainState(stdout: String): ChainState? = when (stdout.trim().lowercase()) {
        "chain:enabled" -> ChainState.ENABLED
        "chain:disabled" -> ChainState.DISABLED
        else -> null
    }

    /** Parses `<package>:allow` / `<package>:deny`. Returns null for anything else. */
    fun parsePackageAllowed(stdout: String, packageName: String): Boolean? {
        val line = stdout.lineSequence().map { it.trim() }.firstOrNull { it.isNotEmpty() } ?: return null
        val prefix = "$packageName:"
        if (!line.startsWith(prefix)) return null
        return when (line.removePrefix(prefix).trim().lowercase()) {
            "allow" -> true
            "deny" -> false
            else -> null
        }
    }

    /** Translates the well-known `cmd connectivity` failures into typed results. */
    fun classifyFailure(output: CommandOutput, expectedPackage: String? = null): FailureKind {
        if (output.timedOut) return FailureKind.TIMEOUT
        val text = output.summary
        if (text.contains("NameNotFoundException", ignoreCase = true)) return FailureKind.NOT_INSTALLED
        if (text.contains("Can't set package firewall rule for system app", ignoreCase = true)) {
            return FailureKind.SYSTEM_APP
        }
        if (text.contains("UnsupportedOperationException", ignoreCase = true) ||
            text.contains("Unknown command", ignoreCase = true) ||
            text.contains("Unknown option", ignoreCase = true)
        ) {
            return FailureKind.UNSUPPORTED_DEVICE
        }
        if (text.contains("Permission Denial", ignoreCase = true) ||
            text.contains("SecurityException", ignoreCase = true) ||
            text.contains("requires ", ignoreCase = true) && text.contains("permission", ignoreCase = true)
        ) {
            return FailureKind.PERMISSION_DENIED
        }
        if (expectedPackage != null && text.isBlank()) return FailureKind.COMMAND_FAILED
        return FailureKind.COMMAND_FAILED
    }
}
