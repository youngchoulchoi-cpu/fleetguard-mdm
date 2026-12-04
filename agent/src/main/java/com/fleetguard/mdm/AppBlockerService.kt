package com.fleetguard.mdm

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Toast

/**
 * 접근성 서비스:
 *  1) 잠금 상태면 전면을 잠금화면으로 유지
 *  2) 이 앱의 "앱 정보/설정" 상세 화면이 열리면 빠져나가게 함(자기 보호)
 *  3) 차단 목록의 앱 실행 시 홈으로 되돌림
 */
class AppBlockerService : AccessibilityService() {

    private var lastBlocked = ""

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = event.packageName?.toString() ?: return

        // 1) 잠금 유지
        if (LockState.locked && pkg != packageName) {
            LockScreenActivity.relaunch(this)
            return
        }

        if (pkg == packageName) return

        // 2) 자기 보호가 켜진 경우에만, 설정 앱의 '이 앱' 상세 화면에서 빠져나감
        if (PolicyStore.selfProtect(this) && pkg == "com.android.settings" && showsOwnAppDetails()) {
            performGlobalAction(GLOBAL_ACTION_BACK)
            return
        }

        // 3) 차단 앱
        if (BlocklistStore.isBlocked(this, pkg)) {
            if (pkg != lastBlocked) {
                Toast.makeText(this, "차단된 앱입니다", Toast.LENGTH_SHORT).show()
                lastBlocked = pkg
            }
            performGlobalAction(GLOBAL_ACTION_HOME)
        } else {
            lastBlocked = ""
        }
    }

    /** 현재 설정 화면 노드에 이 앱 패키지명이 보이면 '앱 정보' 상세로 간주. */
    private fun showsOwnAppDetails(): Boolean {
        val root = rootInActiveWindow ?: return false
        return try {
            containsText(root, packageName) || containsText(root, "FleetGuard")
        } finally {
            root.recycle()
        }
    }

    private fun containsText(node: AccessibilityNodeInfo?, needle: String): Boolean {
        if (node == null) return false
        val t = node.text?.toString()
        if (t != null && t.contains(needle, true)) return true
        for (i in 0 until node.childCount) {
            if (containsText(node.getChild(i), needle)) return true
        }
        return false
    }

    override fun onInterrupt() {}
}
