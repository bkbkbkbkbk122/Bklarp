package com.baryal.invention.space

import android.app.Activity
import android.app.admin.DeviceAdminReceiver
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.LauncherActivityInfo
import android.content.pm.LauncherApps
import android.os.Bundle
import android.os.UserHandle
import android.os.UserManager

/** Profile-owner receiver for Heros Space (an Android work profile run by Heros). */
class SpaceAdmin : DeviceAdminReceiver() {
    override fun onProfileProvisioningComplete(context: Context, intent: Intent) {
        Space.finishSetup(context)
    }
}

/** Opened by Android inside the new space once it has been created. */
class SpaceProvisionedActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Space.finishSetup(this)
        setResult(RESULT_OK)
        finish()
    }
}

/**
 * Heros Space: an isolated second space on your phone (Android's work profile).
 * Apps inside have their own data, accounts and storage, separate from your main apps.
 */
object Space {
    fun admin(ctx: Context) = ComponentName(ctx, SpaceAdmin::class.java)

    /** Runs inside the space: names it, turns it on, enables the Play Store there. */
    fun finishSetup(ctx: Context) {
        val dpm = ctx.getSystemService(DevicePolicyManager::class.java) ?: return
        if (!dpm.isProfileOwnerApp(ctx.packageName)) return
        val a = admin(ctx)
        try { dpm.setProfileName(a, "Heros Space") } catch (_: Exception) {}
        for (pkg in listOf("com.android.vending", "com.google.android.gms", "com.android.chrome")) {
            try { dpm.enableSystemApp(a, pkg) } catch (_: Exception) {}
        }
        try { dpm.setProfileEnabled(a) } catch (_: Exception) {}
    }

    fun createIntent(ctx: Context): Intent =
        Intent(DevicePolicyManager.ACTION_PROVISION_MANAGED_PROFILE)
            .putExtra(DevicePolicyManager.EXTRA_PROVISIONING_DEVICE_ADMIN_COMPONENT_NAME, admin(ctx))
            .putExtra(DevicePolicyManager.EXTRA_PROVISIONING_SKIP_ENCRYPTION, true)

    fun canCreate(ctx: Context): Boolean {
        val dpm = ctx.getSystemService(DevicePolicyManager::class.java) ?: return false
        return dpm.isProvisioningAllowed(DevicePolicyManager.ACTION_PROVISION_MANAGED_PROFILE)
    }

    /** The space's user, if it exists. */
    fun profile(ctx: Context): UserHandle? {
        val um = ctx.getSystemService(UserManager::class.java) ?: return null
        val me = android.os.Process.myUserHandle()
        return um.userProfiles.firstOrNull { it != me }
    }

    fun userId(h: UserHandle): Int = Regex("\\d+").find(h.toString())?.value?.toIntOrNull() ?: 10

    fun appsIn(ctx: Context, h: UserHandle): List<LauncherActivityInfo> {
        val la = ctx.getSystemService(LauncherApps::class.java) ?: return emptyList()
        return try { la.getActivityList(null, h).sortedBy { it.label.toString().lowercase() } } catch (_: Exception) { emptyList() }
    }

    fun launch(ctx: Context, info: LauncherActivityInfo) {
        ctx.getSystemService(LauncherApps::class.java)?.startMainActivity(info.componentName, info.user, null, null)
    }

    fun isQuiet(ctx: Context, h: UserHandle): Boolean =
        ctx.getSystemService(UserManager::class.java)?.isQuietModeEnabled(h) == true
}
