package com.fleetguard.mdm

import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.os.Build
import android.os.UserManager

/**
 * 두 권한 티어를 함께 다룬다.
 *  - Device Admin(탭 활성화): 잠금/비밀번호/카메라 등 제한적 정책
 *  - Device Owner(adb/QR 프로비저닝): 삭제차단/앱정지/키오스크/무음설치 등 전체
 */
class PolicyManager(context: Context) {

    private val appContext = context.applicationContext
    private val dpm =
        appContext.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
    private val admin: ComponentName = AdminReceiver.componentName(appContext)

    val isAdminActive: Boolean get() = dpm.isAdminActive(admin)
    val isDeviceOwner: Boolean get() = dpm.isDeviceOwnerApp(appContext.packageName)

    private fun requireAdmin() =
        check(isAdminActive) { "기기 관리자 권한이 필요합니다." }

    private fun requireOwner() =
        check(isDeviceOwner) { "Device Owner 권한이 필요합니다(프로비저닝 필요)." }

    // ===== Device Admin 티어 (탭 활성화로 사용 가능) =====

    fun lockNow() { requireAdmin(); dpm.lockNow() }

    /** 기기 관리자 해제(일반 admin 한정). 해제되면 앱 삭제가 가능해진다. */
    fun removeAdmin() {
        if (isAdminActive && !isDeviceOwner) dpm.removeActiveAdmin(admin)
    }

    /** 재부팅은 Device Owner 만 가능. */
    fun reboot() {
        requireOwner()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) dpm.reboot(admin)
    }

    /** 전원 끄기는 공개 API 로 불가 → 루팅 기기에서만 su 로 시도. */
    fun tryRootPowerOff(): Boolean = runCatching {
        val proc = Runtime.getRuntime().exec(arrayOf("su", "-c", "reboot -p"))
        proc.waitFor() == 0
    }.getOrDefault(false)

    fun setCameraDisabled(disabled: Boolean) {
        requireAdmin(); dpm.setCameraDisabled(admin, disabled)
    }

    fun setMaxTimeToLock(millis: Long) {
        requireAdmin(); dpm.setMaximumTimeToLock(admin, millis)
    }

    /** Device Admin 은 레거시 passwordQuality, Owner 는 복잡도 API 사용. */
    @Suppress("DEPRECATION")
    fun enforceStrongPassword(strong: Boolean) {
        requireAdmin()
        if (isDeviceOwner && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            dpm.requiredPasswordComplexity =
                if (strong) DevicePolicyManager.PASSWORD_COMPLEXITY_HIGH
                else DevicePolicyManager.PASSWORD_COMPLEXITY_LOW
        } else {
            dpm.setPasswordQuality(
                admin,
                if (strong) DevicePolicyManager.PASSWORD_QUALITY_COMPLEX
                else DevicePolicyManager.PASSWORD_QUALITY_SOMETHING
            )
        }
    }

    // ===== Device Owner 전용 =====

    fun setUninstallBlocked(pkg: String, blocked: Boolean) {
        requireOwner(); dpm.setUninstallBlocked(admin, pkg, blocked)
    }

    fun isUninstallBlocked(pkg: String): Boolean =
        runCatching { dpm.isUninstallBlocked(admin, pkg) }.getOrDefault(false)

    fun setPackagesSuspended(packages: List<String>, blocked: Boolean): List<String> {
        requireOwner()
        return dpm.setPackagesSuspended(admin, packages.toTypedArray(), blocked).toList()
    }

    fun setKioskPackages(packages: List<String>) {
        requireOwner(); dpm.setLockTaskPackages(admin, packages.toTypedArray())
    }

    fun setRestriction(key: String, enabled: Boolean) {
        requireOwner()
        if (enabled) dpm.addUserRestriction(admin, key) else dpm.clearUserRestriction(admin, key)
    }

    fun blockFactoryReset(b: Boolean) = setRestriction(UserManager.DISALLOW_FACTORY_RESET, b)
    fun blockUnknownSources(b: Boolean) = setRestriction(UserManager.DISALLOW_INSTALL_UNKNOWN_SOURCES, b)
    fun blockUsbFileTransfer(b: Boolean) = setRestriction(UserManager.DISALLOW_USB_FILE_TRANSFER, b)
    fun blockSafeBoot(b: Boolean) = setRestriction(UserManager.DISALLOW_SAFE_BOOT, b)

    // ===== 공통 조회 =====

    /** 런처에 아이콘이 있는 모든 앱(사용자 + 시스템). 차단 목록 UI 용. */
    fun launchableApps(): List<AppInfo> {
        val pm = appContext.packageManager
        val intent = android.content.Intent(android.content.Intent.ACTION_MAIN)
            .addCategory(android.content.Intent.CATEGORY_LAUNCHER)
        return pm.queryIntentActivities(intent, 0).asSequence()
            .mapNotNull { it.activityInfo?.applicationInfo }
            .distinctBy { it.packageName }
            .filter { it.packageName != appContext.packageName }
            .map { ai ->
                val isSystem = (ai.flags and android.content.pm.ApplicationInfo.FLAG_SYSTEM) != 0
                AppInfo(pm.getApplicationLabel(ai).toString(), ai.packageName, isSystem)
            }
            .sortedWith(compareBy({ it.isSystem }, { it.label.lowercase() }))
            .toList()
    }
}

data class AppInfo(val label: String, val packageName: String, val isSystem: Boolean = false)
