package com.fleetguard.mdm

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import android.util.Log

class InstallResultReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_SUCCESS ->
                Log.i("FleetGuard", "설치/삭제 성공")

            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                // 무음 설치 불가(첫 설치 등) → 백그라운드에서 바로 startActivity 하면 OS가 막는다.
                // 대신 알림으로 띄워 사용자가 탭하면 설치 확인 화면이 뜬다.
                @Suppress("DEPRECATION")
                val confirm = intent.getParcelableExtra<Intent>(Intent.EXTRA_INTENT) ?: return
                confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                notifyInstall(context, confirm)
            }

            else -> Log.e("FleetGuard", "설치 실패: ${intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)}")
        }
    }

    private fun notifyInstall(context: Context, confirm: Intent) {
        val chId = "fleetguard_install"
        val nm = context.getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            nm.createNotificationChannel(
                NotificationChannel(chId, "앱 설치", NotificationManager.IMPORTANCE_HIGH)
            )
        }
        val pi = PendingIntent.getActivity(
            context, confirm.hashCode(), confirm,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val n = Notification.Builder(context, chId)
            .setContentTitle("앱 설치 대기 중")
            .setContentText("탭하여 설치를 완료하세요")
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()
        nm.notify(confirm.hashCode(), n)
    }
}
