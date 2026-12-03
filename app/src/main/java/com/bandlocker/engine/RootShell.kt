package com.bandlocker.engine

import java.util.concurrent.TimeUnit

object RootShell {

    data class ShellOutput(
        val exitCode: Int,
        val stdout: String,
        val stderr: String
    ) {
        val isSuccess: Boolean get() = exitCode == 0
        val combined: String
            get() = buildString {
                if (stdout.isNotBlank()) append(stdout.trim())
                if (stderr.isNotBlank()) {
                    if (isNotEmpty()) append("\n")
                    append("stderr: ").append(stderr.trim())
                }
            }
    }

    fun getProp(key: String): String {
        return try {
            val process = ProcessBuilder("getprop", key)
                .redirectErrorStream(false)
                .start()
            val finished = process.waitFor(2, TimeUnit.SECONDS)
            if (!finished) {
                process.destroyForcibly()
                return ""
            }
            process.inputStream.bufferedReader().use { it.readText().trim() }
        } catch (_: Exception) {
            ""
        }
    }

    fun checkRoot(): Pair<Boolean, String> {
        val result = runSu("id", timeoutSeconds = 4)
        return if (result.isSuccess && result.stdout.contains("uid=0")) {
            true to result.stdout.trim()
        } else {
            val detail = result.combined.ifBlank { "su binary unavailable or denied" }
            false to detail
        }
    }

    fun runSu(command: String, timeoutSeconds: Long = 6): ShellOutput {
        return try {
            val process = ProcessBuilder("su", "-c", command)
                .redirectErrorStream(false)
                .start()
            val finished = process.waitFor(timeoutSeconds, TimeUnit.SECONDS)
            if (!finished) {
                process.destroyForcibly()
                return ShellOutput(-1, "", "Command timed out after ${timeoutSeconds}s")
            }
            val out = process.inputStream.bufferedReader().use { it.readText() }
            val err = process.errorStream.bufferedReader().use { it.readText() }
            ShellOutput(process.exitValue(), out, err)
        } catch (e: Exception) {
            ShellOutput(-1, "", e.message ?: "Failed to invoke su")
        }
    }
}
