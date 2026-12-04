package com.fleetguard.mdm

import android.content.Context

/** 차단할 앱 패키지 목록을 SharedPreferences 에 저장. */
object BlocklistStore {
    private const val PREF = "fleetguard_blocklist"
    private const val KEY = "packages"

    private fun prefs(c: Context) =
        c.applicationContext.getSharedPreferences(PREF, Context.MODE_PRIVATE)

    fun get(c: Context): Set<String> =
        prefs(c).getStringSet(KEY, emptySet())?.toSet() ?: emptySet()

    fun isBlocked(c: Context, pkg: String): Boolean = get(c).contains(pkg)

    fun toggle(c: Context, pkg: String, blocked: Boolean) {
        val set = get(c).toMutableSet()
        if (blocked) set.add(pkg) else set.remove(pkg)
        prefs(c).edit().putStringSet(KEY, set).apply()
    }

    /** 원격 명령으로 차단 목록 전체 교체. */
    fun setAll(c: Context, packages: Collection<String>) {
        prefs(c).edit().putStringSet(KEY, packages.toSet()).apply()
    }
}
