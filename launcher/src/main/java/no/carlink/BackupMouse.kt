package no.carlink

/** Bare til laboratoriet: samme mus under et annet tjenestenavn, avslått i manifestet. */
class BackupMouse : JoyMouseService()

/** Bare til laboratoriet: slår reservetjenesten av/på fra appen selv, uten at Android stopper appen. */
class LabReceiver : android.content.BroadcastReceiver() {
    override fun onReceive(ctx: android.content.Context, i: android.content.Intent) {
        val on = i.getStringExtra("c") == "enable"
        ctx.packageManager.setComponentEnabledSetting(android.content.ComponentName(ctx, BackupMouse::class.java),
            if (on) android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_ENABLED else android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_DEFAULT,
            android.content.pm.PackageManager.DONT_KILL_APP)
        android.util.Log.i("LAB", "backup $on pid ${android.os.Process.myPid()}")
    }
}
