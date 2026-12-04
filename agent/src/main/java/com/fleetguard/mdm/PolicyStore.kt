package com.fleetguard.mdm

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/** 다운타임/일일한도/잠금/관리앱 정책을 로컬에 저장하고 현재 잠금 여부를 계산. */
object PolicyStore {
    private const val PREF = "fleetguard_policy"

    private fun p(c: Context) = c.applicationContext.getSharedPreferences(PREF, Context.MODE_PRIVATE)

    // ---- 설정값 ----
    fun setDowntime(c: Context, enabled: Boolean, start: String, end: String) =
        p(c).edit().putBoolean("dt_on", enabled).putString("dt_start", start)
            .putString("dt_end", end).apply()

    fun setDailyLimit(c: Context, enabled: Boolean, minutes: Int) =
        p(c).edit().putBoolean("dl_on", enabled).putInt("dl_min", minutes).apply()

    fun setManualLock(c: Context, locked: Boolean) =
        p(c).edit().putBoolean("manual_lock", locked).apply()

    /** 앱 정보 화면 자기보호. 기본 OFF (설정을 방해하지 않도록). */
    fun selfProtect(c: Context): Boolean = p(c).getBoolean("self_protect", false)
    fun setSelfProtect(c: Context, enabled: Boolean) =
        p(c).edit().putBoolean("self_protect", enabled).apply()

    // ---- 사용량(화면 켜짐 시간) ----
    fun addUsage(c: Context, ms: Long) {
        val today = dateKey()
        val pr = p(c)
        val cur = if (pr.getString("usage_date", "") == today) pr.getLong("usage_ms", 0) else 0
        pr.edit().putString("usage_date", today).putLong("usage_ms", cur + ms).apply()
    }

    fun usageMinutes(c: Context): Int {
        val pr = p(c)
        if (pr.getString("usage_date", "") != dateKey()) return 0
        return (pr.getLong("usage_ms", 0) / 60000L).toInt()
    }

    // ---- 관리앱(자동 업데이트 대상) ----
    fun setManagedApps(c: Context, json: JSONArray) =
        p(c).edit().putString("managed_apps", json.toString()).apply()

    fun managedApps(c: Context): JSONArray =
        JSONArray(p(c).getString("managed_apps", "[]"))

    // ---- 잠금 판정 ----
    fun isLockedNow(c: Context): Boolean {
        val pr = p(c)
        if (pr.getBoolean("manual_lock", false)) return true
        if (pr.getBoolean("dt_on", false) &&
            inWindow(pr.getString("dt_start", "22:00")!!, pr.getString("dt_end", "07:00")!!)
        ) return true
        if (pr.getBoolean("dl_on", false) && usageMinutes(c) >= pr.getInt("dl_min", 120)) return true
        return false
    }

    fun lockReason(c: Context): String {
        val pr = p(c)
        return when {
            pr.getBoolean("manual_lock", false) -> "관리자 잠금"
            pr.getBoolean("dt_on", false) &&
                inWindow(pr.getString("dt_start", "22:00")!!, pr.getString("dt_end", "07:00")!!) -> "다운타임"
            pr.getBoolean("dl_on", false) && usageMinutes(c) >= pr.getInt("dl_min", 120) -> "일일 사용시간 초과"
            else -> ""
        }
    }

    /** 서버 보고용 현재 정책 스냅샷. */
    fun toJson(c: Context): JSONObject {
        val pr = p(c)
        return JSONObject()
            .put("manual_lock", pr.getBoolean("manual_lock", false))
            .put("downtime_on", pr.getBoolean("dt_on", false))
            .put("downtime_start", pr.getString("dt_start", "22:00"))
            .put("downtime_end", pr.getString("dt_end", "07:00"))
            .put("daily_limit_on", pr.getBoolean("dl_on", false))
            .put("daily_limit_min", pr.getInt("dl_min", 120))
            .put("usage_min_today", usageMinutes(c))
            .put("locked_now", isLockedNow(c))
            .put("lock_reason", lockReason(c))
            .put("self_protect", selfProtect(c))
            .put("managed_apps", managedApps(c))
    }

    private fun inWindow(start: String, end: String): Boolean {
        val now = Calendar.getInstance()
        val cur = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE)
        val s = toMin(start); val e = toMin(end)
        return if (s <= e) cur in s until e else cur >= s || cur < e
    }

    private fun toMin(hhmm: String): Int {
        val parts = hhmm.split(":")
        return (parts.getOrNull(0)?.toIntOrNull() ?: 0) * 60 + (parts.getOrNull(1)?.toIntOrNull() ?: 0)
    }

    private fun dateKey() = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(java.util.Date())
}
