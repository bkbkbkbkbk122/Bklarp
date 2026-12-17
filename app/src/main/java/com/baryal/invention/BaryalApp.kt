package com.baryal.invention

import android.app.Application
import com.baryal.invention.core.Notifications
import com.baryal.invention.core.Prefs
import com.baryal.invention.core.Shell
import com.baryal.invention.security.ScanScheduler
import com.baryal.invention.security.Signatures

class BaryalApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Prefs.init(this)
        Notifications.createChannels(this)
        Signatures.load(this)
        Shell.init(this)
        if (Prefs.dailyScan.value) ScanScheduler.schedule(this)
    }
}
