package com.baryal.invention.core

import com.baryal.invention.IShellService
import kotlin.system.exitProcess

/**
 * Runs inside Shizuku's process with ADB (shell) rights.
 * Shizuku starts it for us once the user grants permission.
 */
class ShellService : IShellService.Stub() {

    override fun destroy() {
        exitProcess(0)
    }

    override fun exec(command: String?): String {
        if (command.isNullOrBlank()) return ""
        return try {
            val process = ProcessBuilder("sh", "-c", command)
                .redirectErrorStream(true)
                .start()
            val out = process.inputStream.bufferedReader().use { it.readText() }
            process.waitFor()
            out
        } catch (t: Throwable) {
            "error: ${t.message}"
        }
    }
}
