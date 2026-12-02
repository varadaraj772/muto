package io.github.varadaraj772.muto.modules.firewall.shizuku

import android.os.Bundle
import io.github.varadaraj772.muto.modules.firewall.domain.CommandOutput

/** Bundle keys shared by the UserService and the app process. */
object ResultBundle {
    private const val EXIT_CODE = "exit_code"
    private const val STDOUT = "stdout"
    private const val STDERR = "stderr"
    private const val TIMED_OUT = "timed_out"
    private const val ERROR = "error"
    private const val DURATION = "duration_ms"

    fun toBundle(output: CommandOutput): Bundle = Bundle().apply {
        putInt(EXIT_CODE, output.exitCode)
        putString(STDOUT, output.stdout)
        putString(STDERR, output.stderr)
        putBoolean(TIMED_OUT, output.timedOut)
        putString(ERROR, output.error)
        putLong(DURATION, output.durationMs)
    }

    fun fromBundle(bundle: Bundle?): CommandOutput {
        if (bundle == null) {
            return CommandOutput(
                exitCode = -1,
                stdout = "",
                stderr = "",
                error = "The privileged service returned no result",
            )
        }
        return CommandOutput(
            exitCode = bundle.getInt(EXIT_CODE, -1),
            stdout = bundle.getString(STDOUT).orEmpty(),
            stderr = bundle.getString(STDERR).orEmpty(),
            timedOut = bundle.getBoolean(TIMED_OUT, false),
            error = bundle.getString(ERROR),
            durationMs = bundle.getLong(DURATION, 0L),
        )
    }

    fun failure(message: String): Bundle = toBundle(
        CommandOutput(exitCode = -1, stdout = "", stderr = "", error = message),
    )
}
