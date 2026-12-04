package com.fleetguard.mdm

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * 관리앱 자동 업데이트. managedApps = [{pkg, versionCode, url, label}].
 * 설치 버전이 목표보다 낮거나 미설치면 APK 를 받아 설치한다.
 *  - Device Owner: 무음 설치
 *  - 그 외: 설치 확인창 표시
 */
object Updater {

    fun run(c: Context) {
        val policy = PolicyManager(c)
        val apps = PolicyStore.managedApps(c)
        for (i in 0 until apps.length()) {
            val o = apps.optJSONObject(i) ?: continue
            val pkg = o.optString("pkg")
            val url = o.optString("url")
            val target = o.optLong("versionCode", -1)
            val reinstall = o.optBoolean("reinstall", false)
            if (pkg.isEmpty() || url.isEmpty()) continue

            val installed = installedVersion(c, pkg)
            if (installed >= target && target >= 0) continue  // 이미 최신

            // 서명 충돌 회피: reinstall 지정 + 이미 설치됨 → 먼저 제거(다음 주기에 설치)
            if (reinstall && installed >= 0) {
                runCatching {
                    if (policy.isDeviceOwner) AppInstaller(c).uninstallSilently(pkg)
                    else promptUninstall(c, pkg)
                }
                continue
            }

            runCatching {
                val apk = download(c, url, pkg)
                if (policy.isDeviceOwner) {
                    apk.inputStream().use { AppInstaller(c).installSilently(it, apk.length(), pkg) }
                } else {
                    promptInstall(c, apk)
                }
            }
        }
    }

    private fun installedVersion(c: Context, pkg: String): Long = runCatching {
        val pi = c.packageManager.getPackageInfo(pkg, 0)
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P)
            pi.longVersionCode else @Suppress("DEPRECATION") pi.versionCode.toLong()
    }.getOrDefault(-1L)

    private fun download(c: Context, url: String, pkg: String): File {
        val dir = File(c.cacheDir, "apks").apply { mkdirs() }
        val out = File(dir, "$pkg.apk")
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = 20000
        conn.readTimeout = 60000
        conn.inputStream.use { input -> out.outputStream().use { input.copyTo(it) } }
        return out
    }

    private fun promptUninstall(c: Context, pkg: String) {
        val i = Intent(Intent.ACTION_DELETE, Uri.parse("package:$pkg"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        c.startActivity(i)
    }

    private fun promptInstall(c: Context, apk: File) {
        val uri: Uri = FileProvider.getUriForFile(c, "${c.packageName}.fileprovider", apk)
        val i = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        c.startActivity(i)
    }
}
