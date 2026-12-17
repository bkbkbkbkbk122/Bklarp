package com.baryal.invention.core

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat

/** Runs commands in Termux with one tap (needs Termux's "allow external apps" setting, done once). */
object Termux {
    const val PKG = "com.termux"
    const val PERMISSION = "com.termux.permission.RUN_COMMAND"
    const val SETUP_LINE = "mkdir -p ~/.termux && echo 'allow-external-apps=true' >> ~/.termux/termux.properties && termux-reload-settings"

    fun installed(ctx: Context): Boolean = try { ctx.packageManager.getPackageInfo(PKG, 0); true } catch (_: Exception) { false }

    fun hasPermission(ctx: Context): Boolean =
        ContextCompat.checkSelfPermission(ctx, PERMISSION) == PackageManager.PERMISSION_GRANTED

    /** Opens a Termux session that runs [script]. Returns false if Termux refused. */
    fun run(ctx: Context, script: String): Boolean = try {
        val i = Intent()
            .setClassName(PKG, "com.termux.app.RunCommandService")
            .setAction("com.termux.RUN_COMMAND")
            .putExtra("com.termux.RUN_COMMAND_PATH", "/data/data/com.termux/files/usr/bin/bash")
            .putExtra("com.termux.RUN_COMMAND_ARGUMENTS", arrayOf("-c", "$script; echo; echo 'Done. You can close this.'; exec bash"))
            .putExtra("com.termux.RUN_COMMAND_WORKDIR", "/data/data/com.termux/files/home")
            .putExtra("com.termux.RUN_COMMAND_BACKGROUND", false)
            .putExtra("com.termux.RUN_COMMAND_SESSION_ACTION", "0")
        if (Build.VERSION.SDK_INT >= 26) ctx.startForegroundService(i) else ctx.startService(i)
        ctx.packageManager.getLaunchIntentForPackage(PKG)?.let { ctx.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        true
    } catch (_: Exception) {
        false
    }

    const val INSTALL_OPENCODE = "pkg update -y && pkg install -y proot-distro && (proot-distro list 2>/dev/null | grep -q 'ubuntu.*installed' || proot-distro install ubuntu) && " +
        "proot-distro login ubuntu -- bash -c 'apt update && apt install -y curl ca-certificates && curl -fsSL https://opencode.ai/install | bash'"
    const val START_OPENCODE = "proot-distro login ubuntu -- bash -lc 'export PATH=\$HOME/.opencode/bin:\$PATH; cd ~ && opencode'"
    fun tunnel(port: Int) = "pkg install -y cloudflared && cloudflared tunnel --url http://localhost:$port"
}
