package com.rajkiran20.agymeter.service

import com.rajkiran20.agymeter.model.QuotaSnapshot
import java.util.concurrent.TimeUnit

class AgyQuotaClient {

    data class CommandResult(
        val exitCode: Int,
        val stdout: String,
        val stderr: String,
        val timedOut: Boolean = false
    )

    fun fetchQuota(customAgyPath: String? = null): Result<QuotaSnapshot> {
        val agyPath = AgyBinaryResolver.resolve(customAgyPath)
            ?: return Result.failure(
                IllegalStateException(
                    "Antigravity CLI (agy) not found. Install agy or configure its path in Settings > Tools > Antigravity Meter."
                )
            )

        // Primary command (Antigravity CLI 1.5.22+)
        val primary = runCommand(listOf(agyPath, "usage", "--json"))
        if (!primary.timedOut && primary.exitCode == 0) {
            runCatching { AgyQuotaParser.parse(primary.stdout) }.onSuccess { return Result.success(it) }
        }

        // Fallback command (Antigravity CLI 1.1.11+)
        val fallback = runCommand(listOf(agyPath, "-p", "/usage", "--output-format", "json"))
        if (!fallback.timedOut && fallback.exitCode == 0) {
            runCatching { AgyQuotaParser.parse(fallback.stdout) }.onSuccess { return Result.success(it) }
        }

        val combinedError = listOf(primary.stderr, fallback.stderr, primary.stdout, fallback.stdout)
            .firstOrNull { it.isNotBlank() }
            ?.trim()
            .orEmpty()

        val friendlyMessage = when {
            primary.timedOut || fallback.timedOut ->
                "Timed out waiting for agy CLI (15s). Check your network connection."
            combinedError.contains("login", ignoreCase = true) ||
                combinedError.contains("auth", ignoreCase = true) ||
                combinedError.contains("sign in", ignoreCase = true) ->
                "Not signed in to Antigravity CLI. Run 'agy login' in Terminal."
            else ->
                "Failed to fetch quota via agy CLI."
        }

        return Result.failure(IllegalStateException("$friendlyMessage${if (combinedError.isNotBlank()) " ($combinedError)" else ""}"))
    }

    private fun runCommand(command: List<String>, timeoutSeconds: Long = 15L): CommandResult {
        return try {
            val pb = ProcessBuilder(command)
            pb.environment()["AGY_CLI_DISABLE_AUTO_UPDATE"] = "true"
            pb.environment()["NO_COLOR"] = "1"
            val process = pb.start()

            var stdout = ""
            var stderr = ""
            val outThread = Thread { stdout = process.inputStream.bufferedReader().readText() }
            val errThread = Thread { stderr = process.errorStream.bufferedReader().readText() }
            outThread.start()
            errThread.start()

            val finished = process.waitFor(timeoutSeconds, TimeUnit.SECONDS)
            if (!finished) {
                process.destroyForcibly()
                outThread.join(1000)
                errThread.join(1000)
                return CommandResult(exitCode = -1, stdout = stdout, stderr = stderr, timedOut = true)
            }

            outThread.join(2000)
            errThread.join(2000)
            CommandResult(exitCode = process.exitValue(), stdout = stdout, stderr = stderr)
        } catch (e: Exception) {
            CommandResult(exitCode = -1, stdout = "", stderr = e.message ?: e.javaClass.simpleName)
        }
    }
}
