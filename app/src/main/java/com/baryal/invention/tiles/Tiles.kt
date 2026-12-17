package com.baryal.invention.tiles

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.widget.Toast
import com.baryal.invention.MainActivity
import com.baryal.invention.core.Perms
import com.baryal.invention.core.Shell
import com.baryal.invention.core.ShellToggles
import com.baryal.invention.perf.FpsOverlayService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val tileScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

@SuppressLint("StartActivityAndCollapseDeprecated")
@Suppress("DEPRECATION")
private fun TileService.openApp() {
    val intent = Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    try {
        if (Build.VERSION.SDK_INT >= 34) {
            startActivityAndCollapse(PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_IMMUTABLE))
        } else {
            startActivityAndCollapse(intent)
        }
    } catch (_: Exception) {
    }
}

private fun TileService.setTile(active: Boolean, subtitle: String? = null) {
    val t = qsTile ?: return
    t.state = if (active) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
    if (Build.VERSION.SDK_INT >= 29) t.subtitle = subtitle
    t.updateTile()
}

/** Quick Settings tile: floating FPS meter on/off. */
class FpsTileService : TileService() {
    override fun onStartListening() {
        setTile(FpsOverlayService.running.value)
    }

    override fun onClick() {
        if (FpsOverlayService.running.value) {
            FpsOverlayService.stop(this)
            setTile(false)
        } else if (Perms.canOverlay(this)) {
            try {
                FpsOverlayService.start(this)
                setTile(true)
            } catch (_: Exception) {
                openApp()
            }
        } else {
            openApp()
        }
    }
}

/** Quick Settings tile: one-tap boost (clears background apps with Shizuku). */
class BoostTileService : TileService() {
    override fun onStartListening() {
        setTile(false, if (Shell.isReady) "Tap to boost" else "Needs Shizuku")
    }

    override fun onClick() {
        if (!Shell.isReady) {
            Shell.refresh()
            openApp()
            return
        }
        setTile(true, "Boosting…")
        tileScope.launch {
            Shell.exec("am kill-all")
            Toast.makeText(applicationContext, "Boosted 🚀", Toast.LENGTH_SHORT).show()
            delay(800)
            setTile(false, "Done")
        }
    }
}

/** Quick Settings tile: AdGuard Private DNS ad blocker. */
class AdblockTileService : TileService() {
    private val toggle get() = ShellToggles.byKey("adblock")

    override fun onStartListening() {
        if (!Shell.isReady) {
            setTile(false, "Needs Shizuku")
            return
        }
        tileScope.launch {
            val on = Shell.exec(toggle.read)?.let { toggle.isOn(it) } == true
            setTile(on, if (on) "On" else "Off")
        }
    }

    override fun onClick() {
        if (!Shell.isReady) {
            Shell.refresh()
            openApp()
            return
        }
        val turnOn = qsTile?.state != Tile.STATE_ACTIVE
        setTile(turnOn, if (turnOn) "On" else "Off")
        tileScope.launch { Shell.exec(if (turnOn) toggle.on else toggle.off) }
    }
}
