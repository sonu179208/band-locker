package com.bandlocker.engine

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.IBinder
import com.bandlocker.IShellService
import rikka.shizuku.Shizuku
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

object ShizukuBridge {

    enum class Status {
        NOT_INSTALLED,
        NOT_RUNNING,
        PERMISSION_REQUIRED,
        READY
    }

    const val SHIZUKU_PACKAGE = "moe.shizuku.privileged.api"
    const val REQUEST_CODE_SHIZUKU = 2001

    private val serviceRef = AtomicReference<IShellService?>(null)
    private var bindLatch: CountDownLatch? = null
    private var userServiceArgs: Shizuku.UserServiceArgs? = null

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            serviceRef.set(IShellService.Stub.asInterface(service))
            bindLatch?.countDown()
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            serviceRef.set(null)
        }
    }

    fun isInstalled(context: Context): Boolean {
        return try {
            context.packageManager.getPackageInfo(SHIZUKU_PACKAGE, 0)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun getStatus(context: Context): Status {
        if (!isInstalled(context)) return Status.NOT_INSTALLED
        val alive = try {
            Shizuku.pingBinder()
        } catch (_: Exception) {
            false
        }
        if (!alive) return Status.NOT_RUNNING
        val granted = try {
            Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
        } catch (_: Exception) {
            false
        }
        return if (granted) Status.READY else Status.PERMISSION_REQUIRED
    }

    fun requestPermission(): Boolean {
        return try {
            if (!Shizuku.pingBinder()) return false
            if (Shizuku.isPreV11()) return false
            Shizuku.requestPermission(REQUEST_CODE_SHIZUKU)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun runCommand(context: Context, command: String): RootShell.ShellOutput {
        if (getStatus(context) != Status.READY) {
            return RootShell.ShellOutput(-1, "", "Shizuku not ready (status=${getStatus(context)})")
        }
        val svc = ensureService(context)
            ?: return RootShell.ShellOutput(
                -1,
                "",
                "Failed to bind Shizuku UserService. On OPPO/ColorOS, enable 'Disable permission monitoring' in Developer options and restart Shizuku."
            )

        return try {
            val raw = svc.exec(command)
            parseExecResult(raw)
        } catch (e: Exception) {
            serviceRef.set(null)
            RootShell.ShellOutput(-1, "", e.message ?: "Shizuku IPC failed")
        }
    }

    @Synchronized
    private fun ensureService(context: Context): IShellService? {
        serviceRef.get()?.let { existing ->
            if (existing.asBinder().pingBinder()) return existing
            serviceRef.set(null)
        }

        val args = userServiceArgs ?: Shizuku.UserServiceArgs(
            ComponentName(context.packageName, ShizukuShellService::class.java.name)
        )
            .daemon(false)
            .processNameSuffix("shizuku_shell")
            .debuggable(false)
            .version(2)
            .also { userServiceArgs = it }

        val latch = CountDownLatch(1)
        bindLatch = latch
        try {
            Shizuku.bindUserService(args, connection)
            latch.await(4, TimeUnit.SECONDS)
        } catch (_: Exception) {
            return null
        } finally {
            bindLatch = null
        }
        return serviceRef.get()
    }

    fun unbind() {
        val args = userServiceArgs ?: return
        try {
            Shizuku.unbindUserService(args, connection, true)
        } catch (_: Exception) {
        }
        serviceRef.set(null)
    }

    internal fun parseExecResult(raw: String): RootShell.ShellOutput {
        val lines = raw.split("\n", limit = 3)
        var exit = -1
        var stdout = ""
        var stderr = ""
        for (line in lines) {
            when {
                line.startsWith("EXIT:") -> exit = line.removePrefix("EXIT:").toIntOrNull() ?: -1
                line.startsWith("STDOUT:") -> stdout = line.removePrefix("STDOUT:")
                line.startsWith("STDERR:") -> stderr = line.removePrefix("STDERR:")
            }
        }
        // Fallback if stdout/stderr contained newlines
        val stdOutIdx = raw.indexOf("\nSTDOUT:")
        val stdErrIdx = raw.indexOf("\nSTDERR:")
        if (stdOutIdx >= 0 && stdErrIdx > stdOutIdx) {
            stdout = raw.substring(stdOutIdx + 8, stdErrIdx)
            stderr = raw.substring(stdErrIdx + 8)
        }
        return RootShell.ShellOutput(exit, stdout, stderr)
    }
}
