package com.fleetguard.mdm

import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.UserManager

/**
 * 모든 Device Owner 정책을 감싸는 단일 진입점.
 * Device Owner 프로비저닝이 완료된 기기에서만 set 계열 호출이 실제로 적용된다.
 */
class PolicyManager(context: Context) {

    private val appContext = context.applicationContext
    private val dpm =
        appContext.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
    private val admin: ComponentName = AdminReceiver.componentName(appContext)

    // ---- 상태 조회 ----
    val isAdminActive: Boolean get() = dpm.isAdminActive(admin)
    val isDeviceOwner: Boolean get() = dpm.isDeviceOwnerApp(appContext.packageName)

    /** 정책을 바꾸기 전에 반드시 통과해야 하는 가드. */
    private fun requireOwner() {
        check(isDeviceOwner) { "Device Owner 권한이 없습니다. 프로비저닝이 필요합니다." }
    }

    // ---- 앱 삭제 방지 / 허용 ----
    fun setUninstallBlocked(pkg: String, blocked: Boolean) {
        requireOwner()
        dpm.setUninstallBlocked(admin, pkg, blocked)
    }

    fun isUninstallBlocked(pkg: String): Boolean = dpm.isUninstallBlocked(admin, pkg)

    /** 자기 자신(관리 앱)의 삭제를 막는다. */
    fun protectSelf(blocked: Boolean) = setUninstallBlocked(appContext.packageName, blocked)

    // ---- 앱 차단(정지) / 숨김 ----
    fun setPackagesBlocked(packages: List<String>, blocked: Boolean): List<String> {
        requireOwner()
        return dpm.setPackagesSuspended(admin, packages.toTypedArray(), blocked).toList()
    }

    fun isPackageBlocked(pkg: String): Boolean = dpm.isPackageSuspended(admin, pkg)

    fun setApplicationHidden(pkg: String, hidden: Boolean): Boolean {
        requireOwner()
        return dpm.setApplicationHidden(admin, pkg, hidden)
    }

    // ---- 키오스크 (Lock Task) ----
    fun setKioskPackages(packages: List<String>) {
        requireOwner()
        dpm.setLockTaskPackages(admin, packages.toTypedArray())
    }

    fun kioskPackages(): List<String> = dpm.getLockTaskPackages(admin).toList()

    // ---- 보안 정책 ----
    fun setCameraDisabled(disabled: Boolean) {
        requireOwner()
        dpm.setCameraDisabled(admin, disabled)
    }

    fun setMaxTimeToLock(millis: Long) {
        requireOwner()
        dpm.setMaximumTimeToLock(admin, millis)
    }

    /** 비밀번호 복잡도 강제 (API 31+). 구버전은 setPasswordQuality 로 대체. */
    @Suppress("DEPRECATION")
    fun enforcePasswordComplexity(high: Boolean) {
        requireOwner()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            dpm.requiredPasswordComplexity =
                if (high) DevicePolicyManager.PASSWORD_COMPLEXITY_HIGH
                else DevicePolicyManager.PASSWORD_COMPLEXITY_LOW
        } else {
            dpm.setPasswordQuality(
                admin,
                if (high) DevicePolicyManager.PASSWORD_QUALITY_COMPLEX
                else DevicePolicyManager.PASSWORD_QUALITY_SOMETHING
            )
        }
    }

    // ---- 사용자 제한 (출고초기화/알수없는출처/USB 등) ----
    fun setRestriction(key: String, enabled: Boolean) {
        requireOwner()
        if (enabled) dpm.addUserRestriction(admin, key) else dpm.clearUserRestriction(admin, key)
    }

    fun blockFactoryReset(blocked: Boolean) =
        setRestriction(UserManager.DISALLOW_FACTORY_RESET, blocked)

    fun blockUnknownSources(blocked: Boolean) =
        setRestriction(UserManager.DISALLOW_INSTALL_UNKNOWN_SOURCES, blocked)

    fun blockUsbFileTransfer(blocked: Boolean) =
        setRestriction(UserManager.DISALLOW_USB_FILE_TRANSFER, blocked)

    fun blockSafeBoot(blocked: Boolean) =
        setRestriction(UserManager.DISALLOW_SAFE_BOOT, blocked)

    fun blockAddUser(blocked: Boolean) =
        setRestriction(UserManager.DISALLOW_ADD_USER, blocked)

    // ---- 즉시 동작 ----
    fun lockNow() {
        requireOwner()
        dpm.lockNow()
    }

    fun reboot() {
        requireOwner()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) dpm.reboot(admin)
    }

    // ---- 설치된 앱 목록 (앱 검토용) ----
    fun installedUserApps(): List<AppInfo> {
        val pm = appContext.packageManager
        return pm.getInstalledPackages(0)
            .asSequence()
            .filter { it.applicationInfo != null }
            .filter { (it.applicationInfo!!.flags and android.content.pm.ApplicationInfo.FLAG_SYSTEM) == 0 }
            .map {
                AppInfo(
                    label = pm.getApplicationLabel(it.applicationInfo!!).toString(),
                    packageName = it.packageName,
                    blocked = runCatching { isPackageBlocked(it.packageName) }.getOrDefault(false),
                    uninstallBlocked = runCatching { isUninstallBlocked(it.packageName) }.getOrDefault(false)
                )
            }
            .sortedBy { it.label.lowercase() }
            .toList()
    }

    fun isInstalled(pkg: String): Boolean =
        runCatching { appContext.packageManager.getPackageInfo(pkg, 0); true }.getOrDefault(false)
}

data class AppInfo(
    val label: String,
    val packageName: String,
    val blocked: Boolean,
    val uninstallBlocked: Boolean
)
