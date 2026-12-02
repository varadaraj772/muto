package io.github.varadaraj772.muto.modules.firewall.setup

import io.github.varadaraj772.muto.modules.firewall.data.SetupProgress
import io.github.varadaraj772.muto.modules.firewall.domain.FirewallCapability
import io.github.varadaraj772.muto.modules.firewall.shizuku.ShizukuPermission

enum class SetupStep {
    INTRO,
    INSTALL,
    DEVELOPER_OPTIONS,
    WIRELESS_DEBUGGING,
    PAIR,
    START,
    PERMISSION,
    CHECKING_SUPPORT,
    COMPLETE,
    UNSUPPORTED,
}

/** Everything the planner needs to know about the real device state. */
data class SetupSignals(
    val installed: Boolean,
    val running: Boolean,
    val permission: ShizukuPermission,
    val developerOptionsEnabled: Boolean?,
    val wirelessDebuggingEnabled: Boolean?,
    val supportsWirelessDebugging: Boolean,
    val capability: FirewallCapability,
)

/**
 * Pure step planning. Kept free of Android APIs so the onboarding logic can be
 * unit-tested without a device.
 */
object SetupPlanner {

    fun developerOptionsDone(signals: SetupSignals, progress: SetupProgress): Boolean =
        signals.developerOptionsEnabled == true || progress.developerOptionsConfirmed

    fun wirelessDebuggingDone(signals: SetupSignals, progress: SetupProgress): Boolean =
        signals.wirelessDebuggingEnabled == true || progress.wirelessDebuggingConfirmed

    fun isComplete(signals: SetupSignals): Boolean =
        signals.running &&
            signals.permission == ShizukuPermission.GRANTED &&
            signals.capability.supported

    fun isUnsupported(signals: SetupSignals): Boolean =
        signals.running &&
            signals.permission == ShizukuPermission.GRANTED &&
            signals.capability != FirewallCapability.Unknown &&
            !signals.capability.supported

    fun buildSteps(signals: SetupSignals, progress: SetupProgress): List<SetupStep> {
        val complete = isComplete(signals)
        val unsupported = isUnsupported(signals)

        return buildList {
            if (!progress.introSeen && !complete && !unsupported) add(SetupStep.INTRO)

            if (!signals.installed && !signals.running) {
                add(SetupStep.INSTALL)
                return@buildList
            }

            if (!signals.running) {
                if (!developerOptionsDone(signals, progress)) add(SetupStep.DEVELOPER_OPTIONS)
                if (signals.supportsWirelessDebugging &&
                    !wirelessDebuggingDone(signals, progress)
                ) {
                    add(SetupStep.WIRELESS_DEBUGGING)
                }
                if (signals.supportsWirelessDebugging &&
                    !progress.hasEverConnected &&
                    !progress.pairedConfirmed
                ) {
                    add(SetupStep.PAIR)
                }
                add(SetupStep.START)
                return@buildList
            }

            when {
                signals.permission != ShizukuPermission.GRANTED -> add(SetupStep.PERMISSION)
                signals.capability == FirewallCapability.Unknown -> add(SetupStep.CHECKING_SUPPORT)
                !signals.capability.supported -> add(SetupStep.UNSUPPORTED)
                else -> add(SetupStep.COMPLETE)
            }
        }
    }

    /**
     * Keeps the user's current screen when it is still valid, otherwise jumps to
     * the first useful step. Completed state-driven screens advance automatically.
     */
    fun resolveStep(
        steps: List<SetupStep>,
        current: SetupStep?,
        signals: SetupSignals,
        progress: SetupProgress,
    ): SetupStep {
        if (steps.isEmpty()) return SetupStep.INSTALL
        if (current != null && current in steps) {
            val sticky = current == SetupStep.INTRO ||
                current == SetupStep.COMPLETE ||
                current == SetupStep.UNSUPPORTED
            if (!sticky && isSatisfied(current, signals, progress)) {
                return steps.drop(steps.indexOf(current) + 1).firstOrNull() ?: current
            }
            return current
        }
        return steps.first()
    }

    fun isSatisfied(
        step: SetupStep,
        signals: SetupSignals,
        progress: SetupProgress,
    ): Boolean = when (step) {
        SetupStep.INSTALL -> signals.installed || signals.running
        SetupStep.DEVELOPER_OPTIONS -> developerOptionsDone(signals, progress)
        SetupStep.WIRELESS_DEBUGGING -> wirelessDebuggingDone(signals, progress)
        SetupStep.PAIR ->
            signals.running || progress.pairedConfirmed || progress.hasEverConnected
        SetupStep.START -> signals.running
        SetupStep.PERMISSION -> signals.permission == ShizukuPermission.GRANTED
        SetupStep.CHECKING_SUPPORT -> signals.capability != FirewallCapability.Unknown
        SetupStep.INTRO,
        SetupStep.COMPLETE,
        SetupStep.UNSUPPORTED,
        -> false
    }
}
