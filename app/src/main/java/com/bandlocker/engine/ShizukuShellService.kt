package com.bandlocker.engine

import androidx.annotation.Keep
import com.bandlocker.IShellService
import java.util.concurrent.TimeUnit
import kotlin.system.exitProcess

@Keep
class ShizukuShellService : IShellService.Stub() {

    override fun destroy() {
        exitProcess(0)
    }

    override fun exec(command: String): String {
        return try {
            val process = ProcessBuilder("sh", "-c", command)
                .redirectErrorStream(false)
                .start()
            val finished = process.waitFor(8, TimeUnit.SECONDS)
            if (!finished) {
                process.destroyForcibly()
                return "EXIT:-1\nSTDERR:Command timed out after 8s"
            }
            val out = process.inputStream.bufferedReader().use { it.readText().trim() }
            val err = process.errorStream.bufferedReader().use { it.readText().trim() }
            val code = process.exitValue()
            "EXIT:$code\nSTDOUT:$out\nSTDERR:$err"
        } catch (e: Exception) {
            "EXIT:-1\nSTDERR:${e.message ?: "exec failed"}"
        }
    }
}
