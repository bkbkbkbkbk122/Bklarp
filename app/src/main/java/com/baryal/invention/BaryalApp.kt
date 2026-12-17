package com.baryal.invention

import android.app.Application
import com.baryal.invention.core.Notifications
import com.baryal.invention.core.Prefs
import com.baryal.invention.core.Shell
import com.baryal.invention.security.ScanScheduler
import com.baryal.invention.security.Signatures
import com.baryal.invention.security.WatchWorker

class BaryalApp : Application() {
    override fun onCreate() {
        super.onCreate()
        // Save any crash so the app can show it next time (to send to the developer)
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            try {
                java.io.File(filesDir, "last_crash.txt").writeText(
                    "Heros ${BuildConfig.VERSION_NAME} · Android ${android.os.Build.VERSION.RELEASE} · ${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}\n" +
                        "Thread: ${t.name}\n\n" + android.util.Log.getStackTraceString(e).take(6000)
                )
            } catch (_: Throwable) {
            }
            previous?.uncaughtException(t, e)
        }
        Prefs.init(this)
        Notifications.createChannels(this)
        Signatures.load(this)
        Shell.init(this)
        if (Prefs.dailyScan.value) ScanScheduler.schedule(this)
        if (Prefs.guardSeq.value < 0) WatchWorker.primeGuard(this)
        WatchWorker.schedule(this)
    }
}
