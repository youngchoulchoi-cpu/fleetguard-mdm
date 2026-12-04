package com.fleetguard.mdm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.util.Log

class InstallResultReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val status = intent.getIntExtra(
            PackageInstaller.EXTRA_STATUS,
            PackageInstaller.STATUS_FAILURE
        )
        val msg = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)
        when (status) {
            PackageInstaller.STATUS_SUCCESS ->
                Log.i("FleetGuard", "설치/삭제 성공")
            PackageInstaller.STATUS_PENDING_USER_ACTION ->
                Log.w("FleetGuard", "사용자 확인 필요 (Device Owner 아님)")
            else ->
                Log.e("FleetGuard", "실패 status=$status msg=$msg")
        }
    }
}
