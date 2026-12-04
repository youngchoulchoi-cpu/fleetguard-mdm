package com.fleetguard.mdm

import android.content.Context
import android.provider.Settings
import android.text.TextUtils
import android.view.accessibility.AccessibilityManager

/** AppBlockerService 접근성 서비스가 켜져 있는지 확인. */
fun isAccessibilityEnabled(c: Context): Boolean {
    val am = c.getSystemService(Context.ACCESSIBILITY_SERVICE) as AccessibilityManager
    if (!am.isEnabled) return false
    val flat = Settings.Secure.getString(
        c.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
    ) ?: return false
    val target = "${c.packageName}/${AppBlockerService::class.java.name}"
    val splitter = TextUtils.SimpleStringSplitter(':')
    splitter.setString(flat)
    while (splitter.hasNext()) if (splitter.next().equals(target, true)) return true
    return false
}
