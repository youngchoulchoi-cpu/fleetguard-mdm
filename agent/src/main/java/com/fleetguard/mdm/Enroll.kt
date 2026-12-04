package com.fleetguard.mdm

import android.content.Context
import java.util.UUID

/** 기기 고유 id 를 로컬에 보관. 서버 devices.id 와 동일. */
object Enroll {
    private const val PREF = "fleetguard_enroll"
    private const val KEY_ID = "device_id"

    fun deviceId(c: Context): String {
        val p = c.applicationContext.getSharedPreferences(PREF, Context.MODE_PRIVATE)
        var id = p.getString(KEY_ID, null)
        if (id == null) {
            id = UUID.randomUUID().toString()
            p.edit().putString(KEY_ID, id).apply()
        }
        return id
    }

    fun clear(c: Context) {
        c.applicationContext.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit().clear().apply()
    }
}
