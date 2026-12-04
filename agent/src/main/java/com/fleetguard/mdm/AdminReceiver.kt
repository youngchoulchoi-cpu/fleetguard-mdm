package com.fleetguard.mdm

import android.app.admin.DeviceAdminReceiver
import android.content.ComponentName
import android.content.Context
import android.widget.Toast

class AdminReceiver : DeviceAdminReceiver() {

    override fun onEnabled(context: Context, intent: android.content.Intent) {
        Toast.makeText(context, "FleetGuard 관리자 활성화됨", Toast.LENGTH_SHORT).show()
    }

    override fun onDisabled(context: Context, intent: android.content.Intent) {
        Toast.makeText(context, "FleetGuard 관리자 해제됨", Toast.LENGTH_SHORT).show()
    }

    companion object {
        fun componentName(context: Context): ComponentName =
            ComponentName(context.applicationContext, AdminReceiver::class.java)
    }
}
