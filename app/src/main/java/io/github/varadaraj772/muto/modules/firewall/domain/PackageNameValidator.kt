package io.github.varadaraj772.muto.modules.firewall.domain

/**
 * Strict validation for anything that will be sent to the privileged service.
 *
 * Commands are always executed with an argument list (never a shell string), so
 * this is defence in depth: it also rejects malformed values before they reach
 * Android's package manager.
 */
object PackageNameValidator {

    private const val MAX_LENGTH = 255
    private val segment = Regex("^[A-Za-z][A-Za-z0-9_]*$")

    fun isValid(packageName: String): Boolean {
        if (packageName.isBlank() || packageName.length > MAX_LENGTH) return false
        if (packageName.startsWith('.') || packageName.endsWith('.')) return false
        if (packageName.contains("..")) return false
        return packageName.split('.').all { it.isNotEmpty() && segment.matches(it) }
    }

    fun requireValid(packageName: String): Result<String> =
        if (isValid(packageName)) Result.success(packageName)
        else Result.failure(IllegalArgumentException("Invalid package name"))
}
