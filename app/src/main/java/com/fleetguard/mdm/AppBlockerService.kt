package com.fleetguard.mdm

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent
import android.widget.Toast

/**
 * 접근성 서비스로 전면(foreground) 앱을 감지해, 차단목록에 있으면 홈으로 되돌린다.
 * 설정/삭제 화면을 가로막는 로직은 의도적으로 두지 않는다.
 */
class AppBlockerService : AccessibilityService() {

    private var lastBlocked = ""

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = event.packageName?.toString() ?: return
        if (pkg == packageName) return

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

    override fun onInterrupt() {}
}
