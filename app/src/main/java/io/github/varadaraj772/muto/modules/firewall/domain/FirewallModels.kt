package io.github.varadaraj772.muto.modules.firewall.domain

/** The selected firewall backend. */
enum class FirewallEngineType { LOCAL_VPN, SHIZUKU }

/** The state of the local VPN engine. Kept separate from Shizuku chain state. */
enum class LocalVpnPhase { IDLE, PREPARING, ACTIVE, STOPPING, STOPPED, REVOKED, ERROR }

data class LocalVpnState(
    val phase: LocalVpnPhase = LocalVpnPhase.IDLE,
    val activePackages: Set<String> = emptySet(),
    val message: String? = null,
) {
    val isActive: Boolean get() = phase == LocalVpnPhase.ACTIVE
}

/** The state of Android's shared OEM deny firewall chain (chain 3). */
enum class ChainState { ENABLED, DISABLED, UNKNOWN }

/** Whether Muto can safely verify firewall operations on this build. */
data class FirewallCapability(
    val supported: Boolean,
    val chainCommandAvailable: Boolean,
    val readbackCommandAvailable: Boolean,
    val detail: String? = null,
) {
    companion object {
        val Unknown = FirewallCapability(
            supported = false,
            chainCommandAvailable = false,
            readbackCommandAvailable = false,
            detail = "Not checked yet",
        )
    }
}

/** What the system currently has for a package, as far as Muto can verify. */
enum class AppliedState { ALLOWED, BLOCKED, PENDING, FAILED, UNKNOWN }

/** Why a privileged operation did not complete. */
enum class FailureKind {
    SHIZUKU_NOT_RUNNING,
    PERMISSION_DENIED,
    SERVICE_UNAVAILABLE,
    UNSUPPORTED_DEVICE,
    INVALID_PACKAGE,
    SYSTEM_APP,
    NOT_INSTALLED,
    COMMAND_FAILED,
    VERIFICATION_FAILED,
    TIMEOUT,
    BUSY,
    VPN_PERMISSION_REQUIRED,
    VPN_START_FAILED,
    VPN_UNAVAILABLE,
    UNKNOWN,
}

data class OperationFailure(
    val kind: FailureKind,
    val detail: String? = null,
)

sealed interface OpResult<out T> {
    data class Success<T>(val value: T) : OpResult<T>
    data class Failure(val kind: FailureKind, val detail: String? = null) : OpResult<Nothing>

    val isSuccess: Boolean get() = this is Success

    fun valueOrNull(): T? = (this as? Success)?.value
}

/** Raw output of one privileged process, captured inside the UserService. */
data class CommandOutput(
    val exitCode: Int,
    val stdout: String,
    val stderr: String,
    val timedOut: Boolean = false,
    val error: String? = null,
    val durationMs: Long = 0L,
) {
    val ok: Boolean get() = !timedOut && error == null && exitCode == 0

    val summary: String
        get() = listOfNotNull(
            stdout.trim().takeIf { it.isNotEmpty() },
            stderr.trim().takeIf { it.isNotEmpty() },
            error?.trim()?.takeIf { it.isNotEmpty() },
        ).joinToString(" · ")
}

enum class FirewallSort { NAME_ASC, NAME_DESC, BLOCKED_FIRST }

data class FirewallPreferences(
    val enabled: Boolean = false,
    val engine: FirewallEngineType = FirewallEngineType.LOCAL_VPN,
    val engineChosen: Boolean = false,
    val blockedPackages: Set<String> = emptySet(),
    val managedPackages: Set<String> = emptySet(),
    val chainOwnedByMuto: Boolean = false,
    val includeSystemApps: Boolean = false,
    val sort: FirewallSort = FirewallSort.NAME_ASC,
    val lastReconciledAt: Long = 0L,
)

/** Observable state of the firewall feature, independent of any Compose UI. */
data class FirewallState(
    val preferences: FirewallPreferences = FirewallPreferences(),
    val connection: EngineConnection = EngineConnection.IDLE,
    val vpn: LocalVpnState = LocalVpnState(),
    val vpnNeedsPermission: Boolean = false,
    val engineSwitching: Boolean = false,
    val capability: FirewallCapability = FirewallCapability.Unknown,
    val chainState: ChainState = ChainState.UNKNOWN,
    val applied: Map<String, AppliedState> = emptyMap(),
    val busyPackages: Set<String> = emptySet(),
    val busy: Boolean = false,
    val restoring: Boolean = false,
    val feedback: FirewallFeedback? = null,
    val lastReconcileFailures: List<String> = emptyList(),
) {
    val desiredBlocked: Set<String> get() = preferences.blockedPackages

    val engine: FirewallEngineType get() = preferences.engine
}

enum class EngineConnection { IDLE, CONNECTING, READY, DISCONNECTED }

enum class FeedbackTone { INFO, WARNING, ERROR, SUCCESS }

data class FirewallFeedback(
    val id: Long = System.nanoTime(),
    val tone: FeedbackTone = FeedbackTone.INFO,
    val message: String,
)

/** A user-facing view of one installed application, with stable keys. */
data class FirewallApp(
    val packageName: String,
    val label: String,
    val isSystem: Boolean,
    val appId: Int,
    val sharedUidPackages: List<String> = emptyList(),
) {
    val canBeControlled: Boolean get() = appId >= FIRST_APPLICATION_UID

    val sharedWithOthers: Boolean get() = sharedUidPackages.size > 1

    companion object {
        /** Processes with a lower appId are system/root identities that chain 3 rejects. */
        const val FIRST_APPLICATION_UID = 10_000
    }
}
