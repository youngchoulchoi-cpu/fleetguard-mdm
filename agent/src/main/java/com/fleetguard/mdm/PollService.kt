package com.fleetguard.mdm

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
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
import org.json.JSONArray
import org.json.JSONObject

/** 서버 명령 폴링 + 정책(잠금/다운타임/한도) 적용 + 자동 업데이트. */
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
        Supabase.deviceToken = Enroll.deviceToken(applicationContext)
        runCatching {
            Supabase.upsertDevice(id, Build.MODEL ?: "device", Build.MANUFACTURER ?: "",
                Enroll.deviceToken(applicationContext))
        }
        var ticks = 0
        while (isActive) {
            runCatching {
                accrueUsage()
                enforceLock()
                reportStatus(policy, id)
                Supabase.pendingCommands(id).forEach { execute(policy, it) }
                if (ticks % 30 == 0) Updater.run(applicationContext)  // 약 5분마다
            }
            ticks++
            delay(Config.POLL_INTERVAL_MS)
        }
    }

    private fun accrueUsage() {
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        if (pm.isInteractive) PolicyStore.addUsage(this, Config.POLL_INTERVAL_MS)
    }

    private fun enforceLock() {
        val locked = PolicyStore.isLockedNow(this)
        val was = LockState.locked
        LockState.locked = locked
        LockState.reason = PolicyStore.lockReason(this)
        if (locked && !was) LockScreenActivity.relaunch(this)
        if (!locked && was) sendBroadcast(Intent(ACTION_UNLOCK).setPackage(packageName))
    }

    private fun reportStatus(policy: PolicyManager, id: String) {
        val apps = policy.launchableApps().map { AppEntry(it.label, it.packageName, it.isSystem) }
        Supabase.reportStatus(
            id,
            adminActive = policy.isAdminActive,
            a11yActive = isAccessibilityEnabled(this),
            apps = apps,
            blocklist = BlocklistStore.get(this).toList(),
            policy = PolicyStore.toJson(this)
        )
    }

    private fun execute(policy: PolicyManager, cmd: Command) {
        if (cmd.type == CommandType.DEREGISTER) { deregister(policy, cmd); return }
        runCatching {
            val p = JSONObject(cmd.payloadJson)
            when (cmd.type) {
                CommandType.SET_BLOCKLIST -> {
                    val arr = p.optJSONArray("packages") ?: JSONArray()
                    BlocklistStore.setAll(this, (0 until arr.length()).map { arr.getString(it) })
                }
                CommandType.LOCK_NOW -> policy.lockNow()
                CommandType.SET_CAMERA -> policy.setCameraDisabled(p.optBoolean("disabled"))
                CommandType.STRONG_PASSWORD -> policy.enforceStrongPassword(p.optBoolean("strong"))
                CommandType.LOCK -> PolicyStore.setManualLock(this, p.optBoolean("locked"))
                CommandType.SET_DOWNTIME -> PolicyStore.setDowntime(
                    this, p.optBoolean("enabled"),
                    p.optString("start", "22:00"), p.optString("end", "07:00")
                )
                CommandType.SET_DAILY_LIMIT -> PolicyStore.setDailyLimit(
                    this, p.optBoolean("enabled"), p.optInt("minutes", 120)
                )
                CommandType.SET_MANAGED_APPS -> {
                    PolicyStore.setManagedApps(this, p.optJSONArray("apps") ?: JSONArray())
                    Updater.run(this)
                }
                CommandType.SET_SELF_PROTECT -> PolicyStore.setSelfProtect(this, p.optBoolean("enabled"))
                CommandType.REBOOT -> policy.reboot()
                CommandType.POWER_OFF -> if (!policy.tryRootPowerOff()) error("전원 끄기 실패: 루트 권한 필요")
                else -> error("unknown command ${cmd.type}")
            }
        }.onSuccess { Supabase.completeCommand(cmd.id, true, "ok") }
            .onFailure { Supabase.completeCommand(cmd.id, false, it.message ?: "error") }
    }

    /** 원격 정리 후 등록 해제: 정책/차단 초기화, 잠금 해제, 기기관리자 해제, 서버 행 삭제, 서비스 중지. */
    private fun deregister(policy: PolicyManager, cmd: Command) {
        val id = Enroll.deviceId(this)
        runCatching {
            PolicyStore.setManualLock(this, false)
            PolicyStore.setDowntime(this, false, "22:00", "07:00")
            PolicyStore.setDailyLimit(this, false, 120)
            PolicyStore.setManagedApps(this, JSONArray())
            PolicyStore.setSelfProtect(this, false)
            BlocklistStore.setAll(this, emptyList())
            LockState.locked = false
            sendBroadcast(Intent(ACTION_UNLOCK).setPackage(packageName))
            runCatching { policy.removeAdmin() }
            runCatching { Supabase.completeCommand(cmd.id, true, "deregistered") }
            runCatching { Supabase.deleteDevice(id) }
            Enroll.clear(this)
        }
        started = false
        scope.cancel()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun buildNotification(): Notification {
        val chId = "fleetguard_poll"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            getSystemService(NotificationManager::class.java).createNotificationChannel(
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

    override fun onDestroy() { scope.cancel(); super.onDestroy() }

    companion object {
        const val ACTION_UNLOCK = "com.fleetguard.mdm.UNLOCK"
        fun start(c: Context) {
            val i = Intent(c, PollService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
                c.startForegroundService(i) else c.startService(i)
        }
    }
}
