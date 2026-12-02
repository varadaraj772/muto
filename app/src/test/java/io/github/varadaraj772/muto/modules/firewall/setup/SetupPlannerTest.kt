package io.github.varadaraj772.muto.modules.firewall.setup

import io.github.varadaraj772.muto.modules.firewall.data.SetupProgress
import io.github.varadaraj772.muto.modules.firewall.domain.FirewallCapability
import io.github.varadaraj772.muto.modules.firewall.shizuku.ShizukuPermission
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SetupPlannerTest {

    private val supported = FirewallCapability(
        supported = true,
        chainCommandAvailable = true,
        readbackCommandAvailable = true,
    )
    private val unsupported = FirewallCapability(
        supported = false,
        chainCommandAvailable = true,
        readbackCommandAvailable = false,
        detail = "Not available",
    )

    private fun signals(
        installed: Boolean = true,
        running: Boolean = false,
        permission: ShizukuPermission = ShizukuPermission.UNKNOWN,
        developerOptions: Boolean? = null,
        wirelessDebugging: Boolean? = null,
        supportsWireless: Boolean = true,
        capability: FirewallCapability = FirewallCapability.Unknown,
    ) = SetupSignals(
        installed = installed,
        running = running,
        permission = permission,
        developerOptionsEnabled = developerOptions,
        wirelessDebuggingEnabled = wirelessDebugging,
        supportsWirelessDebugging = supportsWireless,
        capability = capability,
    )

    @Test
    fun `missing Shizuku starts with intro and install`() {
        val steps = SetupPlanner.buildSteps(
            signals(installed = false),
            SetupProgress(),
        )
        assertEquals(listOf(SetupStep.INTRO, SetupStep.INSTALL), steps)
    }

    @Test
    fun `returning after intro starts at install`() {
        val steps = SetupPlanner.buildSteps(
            signals(installed = false),
            SetupProgress(introSeen = true),
        )
        assertEquals(listOf(SetupStep.INSTALL), steps)
    }

    @Test
    fun `installed but stopped guides through settings and pairing`() {
        val steps = SetupPlanner.buildSteps(
            signals(installed = true, developerOptions = false, wirelessDebugging = false),
            SetupProgress(introSeen = true),
        )
        assertEquals(
            listOf(
                SetupStep.DEVELOPER_OPTIONS,
                SetupStep.WIRELESS_DEBUGGING,
                SetupStep.PAIR,
                SetupStep.START,
            ),
            steps,
        )
    }

    @Test
    fun `detected settings and saved pairing are skipped`() {
        val steps = SetupPlanner.buildSteps(
            signals(
                installed = true,
                developerOptions = true,
                wirelessDebugging = true,
            ),
            SetupProgress(introSeen = true, hasEverConnected = true),
        )
        assertEquals(listOf(SetupStep.START), steps)
    }

    @Test
    fun `manual confirmations skip restricted settings`() {
        val steps = SetupPlanner.buildSteps(
            signals(installed = true, developerOptions = null, wirelessDebugging = null),
            SetupProgress(
                introSeen = true,
                developerOptionsConfirmed = true,
                wirelessDebuggingConfirmed = true,
                pairedConfirmed = true,
            ),
        )
        assertEquals(listOf(SetupStep.START), steps)
    }

    @Test
    fun `wireless debugging is skipped where unsupported`() {
        val steps = SetupPlanner.buildSteps(
            signals(
                installed = true,
                developerOptions = true,
                wirelessDebugging = null,
                supportsWireless = false,
            ),
            SetupProgress(introSeen = true),
        )
        assertEquals(listOf(SetupStep.START), steps)
    }

    @Test
    fun `running without permission asks only for permission`() {
        val steps = SetupPlanner.buildSteps(
            signals(running = true, permission = ShizukuPermission.DENIED),
            SetupProgress(introSeen = true),
        )
        assertEquals(listOf(SetupStep.PERMISSION), steps)
    }

    @Test
    fun `running and permitted requests capability check`() {
        val steps = SetupPlanner.buildSteps(
            signals(
                running = true,
                permission = ShizukuPermission.GRANTED,
                capability = FirewallCapability.Unknown,
            ),
            SetupProgress(introSeen = true),
        )
        assertEquals(listOf(SetupStep.CHECKING_SUPPORT), steps)
    }

    @Test
    fun `supported device reaches completion`() {
        val state = signals(
            running = true,
            permission = ShizukuPermission.GRANTED,
            capability = supported,
        )
        assertEquals(listOf(SetupStep.COMPLETE), SetupPlanner.buildSteps(state, SetupProgress()))
        assertTrue(SetupPlanner.isComplete(state))
    }

    @Test
    fun `unsupported device never shows completion`() {
        val state = signals(
            running = true,
            permission = ShizukuPermission.GRANTED,
            capability = unsupported,
        )
        assertEquals(listOf(SetupStep.UNSUPPORTED), SetupPlanner.buildSteps(state, SetupProgress()))
        assertTrue(SetupPlanner.isUnsupported(state))
    }

    @Test
    fun `completed state advances to the next incomplete step`() {
        val state = signals(installed = true, developerOptions = true, wirelessDebugging = false)
        val progress = SetupProgress(introSeen = true)
        val steps = SetupPlanner.buildSteps(state, progress)
        val next = SetupPlanner.resolveStep(
            steps = steps,
            current = SetupStep.DEVELOPER_OPTIONS,
            signals = state,
            progress = progress,
        )
        assertEquals(SetupStep.WIRELESS_DEBUGGING, next)
    }

    @Test
    fun `stopped Shizuku sends a completed wizard back to reconnect`() {
        val running = signals(
            running = true,
            permission = ShizukuPermission.GRANTED,
            capability = supported,
        )
        val stopped = signals(
            running = false,
            developerOptions = true,
            wirelessDebugging = true,
        )
        val progress = SetupProgress(introSeen = true, hasEverConnected = true)
        val steps = SetupPlanner.buildSteps(stopped, progress)
        val step = SetupPlanner.resolveStep(steps, SetupStep.COMPLETE, stopped, progress)
        assertEquals(SetupStep.START, step)
        assertTrue(SetupPlanner.isComplete(running))
    }
}
