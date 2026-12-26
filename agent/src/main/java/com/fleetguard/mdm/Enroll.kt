package com.fleetguard.mdm

import android.content.Context
import java.util.UUID

/** 기기 고유 id + 비밀 토큰을 로컬에 보관. 서버 devices.id/token 과 동일. */
object Enroll {
    private const val PREF = "fleetguard_enroll"
    private const val KEY_ID = "device_id"
    private const val KEY_TOKEN = "device_token"

    private fun p(c: Context) =
        c.applicationContext.getSharedPreferences(PREF, Context.MODE_PRIVATE)

    /** id 와 token 을 함께 보장. 토큰이 없던 과거 설치는 새로 발급(재등록). */
    private fun ensure(c: Context) {
        val pr = p(c)
        if (pr.getString(KEY_ID, null) == null || pr.getString(KEY_TOKEN, null) == null) {
            pr.edit()
                .putString(KEY_ID, UUID.randomUUID().toString())
                .putString(KEY_TOKEN, UUID.randomUUID().toString())
                .apply()
        }
    }

    fun deviceId(c: Context): String { ensure(c); return p(c).getString(KEY_ID, "")!! }
    fun deviceToken(c: Context): String { ensure(c); return p(c).getString(KEY_TOKEN, "")!! }

    fun clear(c: Context) { p(c).edit().clear().apply() }
}
