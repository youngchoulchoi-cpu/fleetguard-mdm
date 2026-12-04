package com.fleetguard.mdm

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import java.io.InputStream

/**
 * Device Owner 로 설치되면 사용자 확인 없이(무음) APK 를 설치/삭제할 수 있다.
 * apkStream 은 보통 다운로드한 APK 파일의 InputStream.
 */
class AppInstaller(context: Context) {

    private val appContext = context.applicationContext
    private val installer = appContext.packageManager.packageInstaller

    fun installSilently(apkStream: InputStream, sizeBytes: Long, label: String = "managed") {
        val params = PackageInstaller.SessionParams(
            PackageInstaller.SessionParams.MODE_FULL_INSTALL
        ).apply {
            setAppLabel(label)
            // Android 12+: 이 앱이 설치한 앱의 동일서명 업데이트는 사용자 확인 없이 설치
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
                setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
            }
        }

        val sessionId = installer.createSession(params)
        installer.openSession(sessionId).use { session ->
            session.openWrite("base.apk", 0, sizeBytes).use { out ->
                apkStream.copyTo(out)
                session.fsync(out)
            }
            session.commit(resultSender(sessionId).intentSender)
        }
    }

    fun uninstallSilently(pkg: String) {
        installer.uninstall(pkg, resultSender(pkg.hashCode()).intentSender)
    }

    private fun resultSender(requestCode: Int): PendingIntent {
        val intent = Intent(appContext, InstallResultReceiver::class.java)
        return PendingIntent.getBroadcast(
            appContext, requestCode, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
        )
    }
}
