package com.fleetguard.mdm

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import com.fleetguard.shared.AppEntry
import com.fleetguard.shared.Command
import com.fleetguard.shared.CommandType
import com.fleetguard.shared.Config
import com.fleetguard.shared.Supabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONObject

/** 서버 명령을 주기적으로 받아 실행하고 상태를 보고하는 포그라운드 서비스. */
class PollService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @Volatile private var started = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForeground(1, buildNotification())
        if (!started) { started = true; loop() }
        return START_STICKY
    }

    private fun loop() = scope.launch {
        val policy = PolicyManager(applicationContext)
        val id = Enroll.deviceId(applicationContext)
        runCatching {
            Supabase.upsertDevice(id, android.os.Build.MODEL ?: "device", android.os.Build.MANUFACTURER ?: "")
        }
        while (isActive) {
            runCatching {
                reportStatus(policy, id)
                Supabase.pendingCommands(id).forEach { execute(policy, it) }
            }
            delay(Config.POLL_INTERVAL_MS)
        }
    }

    private fun reportStatus(policy: PolicyManager, id: String) {
        val apps = policy.launchableApps().map { AppEntry(it.label, it.packageName, it.isSystem) }
        Supabase.reportStatus(
            id,
            adminActive = policy.isAdminActive,
            a11yActive = isAccessibilityEnabled(this),
            apps = apps,
            blocklist = BlocklistStore.get(this).toList()
        )
    }

    private fun execute(policy: PolicyManager, cmd: Command) {
        runCatching {
            val p = JSONObject(cmd.payloadJson)
            when (cmd.type) {
                CommandType.SET_BLOCKLIST -> {
                    val arr = p.optJSONArray("packages")
                    val list = if (arr == null) emptyList()
                        else (0 until arr.length()).map { arr.getString(it) }
                    BlocklistStore.setAll(this, list)
                }
                CommandType.LOCK_NOW -> policy.lockNow()
                CommandType.SET_CAMERA -> policy.setCameraDisabled(p.optBoolean("disabled"))
                CommandType.STRONG_PASSWORD -> policy.enforceStrongPassword(p.optBoolean("strong"))
                else -> error("unknown command ${cmd.type}")
            }
        }.onSuccess {
            Supabase.completeCommand(cmd.id, true, "ok")
        }.onFailure {
            Supabase.completeCommand(cmd.id, false, it.message ?: "error")
        }
    }

    private fun buildNotification(): Notification {
        val chId = "fleetguard_poll"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(
                NotificationChannel(chId, "단말 관리", NotificationManager.IMPORTANCE_LOW)
            )
        }
        return Notification.Builder(this, chId)
            .setContentTitle("FleetGuard 관리 중")
            .setContentText("정책을 적용하고 있습니다")
            .setSmallIcon(android.R.drawable.ic_lock_lock)
            .setOngoing(true)
            .build()
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        fun start(c: Context) {
            val i = Intent(c, PollService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
                c.startForegroundService(i) else c.startService(i)
        }
    }
}
