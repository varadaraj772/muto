package io.github.varadaraj772.muto.modules.firewall.shizuku

import io.github.varadaraj772.muto.modules.firewall.domain.CommandOutput
import java.io.InputStream
import java.util.concurrent.TimeUnit

/**
 * Executes one binary with an explicit argument list. No shell is involved, so
 * package names can never be interpreted as shell syntax.
 *
 * Runs inside the Shizuku UserService process (shell/root identity).
 */
object ProcessRunner {

    const val DEFAULT_TIMEOUT_MS = 12_000L
    private const val MAX_CAPTURE_BYTES = 64 * 1024

    fun run(args: List<String>, timeoutMs: Long = DEFAULT_TIMEOUT_MS): CommandOutput {
        if (args.isEmpty()) {
            return CommandOutput(-1, "", "", error = "No command supplied")
        }
        val startedAt = System.nanoTime()
        fun elapsedMs() = (System.nanoTime() - startedAt) / 1_000_000

        return try {
            val builder = ProcessBuilder(args)
            builder.environment()["PATH"] = "/system/bin:/system/xbin:/vendor/bin"
            val process = builder.start()

            val stdout = StringBuilder()
            val stderr = StringBuilder()
            val outThread = drainAsync(process.inputStream, stdout)
            val errThread = drainAsync(process.errorStream, stderr)

            val finished = process.waitFor(timeoutMs, TimeUnit.MILLISECONDS)
            if (!finished) {
                process.destroyForcibly()
                process.waitFor(1, TimeUnit.SECONDS)
            }
            outThread.join(1_000)
            errThread.join(1_000)

            val exit = runCatching { process.exitValue() }.getOrDefault(-1)
            CommandOutput(
                exitCode = exit,
                stdout = stdout.toString(),
                stderr = stderr.toString(),
                timedOut = !finished,
                error = if (!finished) "Command timed out after ${timeoutMs} ms" else null,
                durationMs = elapsedMs(),
            )
        } catch (interrupted: InterruptedException) {
            Thread.currentThread().interrupt()
            CommandOutput(
                exitCode = -1,
                stdout = "",
                stderr = "",
                error = "Command interrupted",
                durationMs = elapsedMs(),
            )
        } catch (throwable: Throwable) {
            CommandOutput(
                exitCode = -1,
                stdout = "",
                stderr = "",
                error = throwable.message ?: throwable.javaClass.simpleName,
                durationMs = elapsedMs(),
            )
        }
    }

    private fun drainAsync(stream: InputStream, into: StringBuilder): Thread =
        Thread {
            runCatching {
                stream.use {
                    val buffer = ByteArray(4096)
                    var captured = 0
                    while (true) {
                        val read = it.read(buffer)
                        if (read == -1) break
                        if (captured < MAX_CAPTURE_BYTES) {
                            val take = minOf(read, MAX_CAPTURE_BYTES - captured)
                            into.append(String(buffer, 0, take, Charsets.UTF_8))
                            captured += take
                        }
                    }
                }
            }
        }.apply {
            isDaemon = true
            name = "muto-process-reader"
            start()
        }
}
