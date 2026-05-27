package org.weproz.launcher

import android.app.admin.DeviceAdminReceiver
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.UserManager
import android.widget.Toast

class MyDeviceAdminReceiver : DeviceAdminReceiver() {

    override fun onEnabled(context: Context, intent: Intent) {
        super.onEnabled(context, intent)

        val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
        val admin = ComponentName(context, MyDeviceAdminReceiver::class.java)

        // 1. App Uninstall karne se rokna (Delete nahi hoga)
        dpm.addUserRestriction(admin, UserManager.DISALLOW_UNINSTALL_APPS)

        // 2. Factory Reset block karna (Student reset nahi kar payega)
        dpm.addUserRestriction(admin, UserManager.DISALLOW_FACTORY_RESET)

        // 3. WeprozLauncher ko Permanent Default Home banana
        val filter = IntentFilter(Intent.ACTION_MAIN)
        filter.addCategory(Intent.CATEGORY_HOME)
        filter.addCategory(Intent.CATEGORY_DEFAULT)

        // MainActivity ka path ensure karein
        val activity = ComponentName(context.packageName, MainActivity::class.java.name)
        dpm.addPersistentPreferredActivity(admin, filter, activity)

        Toast.makeText(context, "e-Tab Master Mode Active!", Toast.LENGTH_SHORT).show()
    }

    override fun onDisabled(context: Context, intent: Intent) {
        super.onDisabled(context, intent)
        Toast.makeText(context, "CRITICAL: Master Mode Disabled!", Toast.LENGTH_LONG).show()
    }
}