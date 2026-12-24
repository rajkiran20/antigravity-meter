package com.rajkiran20.agymeter.service

import java.io.File
import java.util.concurrent.TimeUnit

object AgyBinaryResolver {

    fun resolve(customPath: String? = null): String? {
        // 1. User-configured override
        if (!customPath.isNullOrBlank()) {
            val file = File(expandTilde(customPath.trim()))
            if (file.isFile && file.canExecute()) return file.absolutePath
        }

        // 2. Environment variable
        val envPath = System.getenv("ANTIGRAVITY_CLI_PATH")?.trim()
        if (!envPath.isNullOrBlank()) {
            val file = File(expandTilde(envPath))
            if (file.isFile && file.canExecute()) return file.absolutePath
        }

        // 3. Well-known macOS locations (GUI apps do not inherit full interactive PATH)
        val home = System.getProperty("user.home").orEmpty()
        val candidates = listOf(
            "$home/.local/bin/agy",
            "$home/.antigravity/bin/agy",
            "/opt/homebrew/bin/agy",
            "/usr/local/bin/agy",
            "/Applications/Antigravity.app/Contents/Resources/app/bin/agy"
        )
        for (path in candidates) {
            val file = File(path)
            if (file.isFile && file.canExecute()) return file.absolutePath
        }

        // 4. Login shell fallback on macOS
        return resolveViaLoginShell("/bin/zsh") ?: resolveViaLoginShell("/bin/bash")
    }

    private fun expandTilde(path: String): String {
        val home = System.getProperty("user.home").orEmpty()
        return if (path.startsWith("~/")) "$home${path.substring(1)}" else path
    }

    private fun resolveViaLoginShell(shell: String): String? {
        if (!File(shell).canExecute()) return null
        return try {
            val process = ProcessBuilder(shell, "-lc", "command -v agy")
                .redirectErrorStream(true)
                .start()
            val finished = process.waitFor(5, TimeUnit.SECONDS)
            if (!finished) {
                process.destroyForcibly()
                return null
            }
            if (process.exitValue() != 0) return null
            val out = process.inputStream.bufferedReader().readText().trim().lineSequence().lastOrNull()?.trim()
            if (!out.isNullOrBlank() && File(out).isFile && File(out).canExecute()) out else null
        } catch (_: Exception) {
            null
        }
    }
}
