package com.fleetguard.mdm

import android.app.admin.DevicePolicyManager
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver

/** 기기용 에이전트: 상태 "조회 전용". 제어는 관리자(controller) 앱에서 한다. */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        PollService.start(this)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 1)
        }
        setContent { MaterialTheme { Dashboard() } }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Dashboard() {
    val context = LocalContext.current
    val policy = remember { PolicyManager(context) }

    var tick by remember { mutableStateOf(0) }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) tick++ }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }

    val adminOn = remember(tick) { policy.isAdminActive }
    val a11yOn = remember(tick) { isAccessibilityEnabled(context) }
    val installOn = remember(tick) { context.packageManager.canRequestPackageInstalls() }
    val blocked = remember(tick) { BlocklistStore.get(context) }
    val deviceId = remember { Enroll.deviceId(context) }
    val locked = remember(tick) { PolicyStore.isLockedNow(context) }
    val reason = remember(tick) { PolicyStore.lockReason(context) }
    val usage = remember(tick) { PolicyStore.usageMinutes(context) }
    val managed = remember(tick) { PolicyStore.managedApps(context).length() }

    Scaffold(topBar = { TopAppBar(title = { Text("FleetGuard 에이전트") }) }) { pad ->
        Column(
            Modifier.padding(pad).padding(16.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            InfoCard("기기 등록 ID", listOf(
                deviceId,
                "제어는 관리자 앱에서 이루어집니다. 이 화면은 조회 전용입니다."
            ))

            // 설정에 필요한 권한은 기기에서 직접 허용해야 하므로 버튼 유지
            PermCard("기기 관리자", adminOn) {
                val i = Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN).apply {
                    putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, AdminReceiver.componentName(context))
                    putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION, context.getString(R.string.admin_description))
                }
                context.startActivity(i)
            }
            PermCard("접근성 (앱 차단/잠금)", a11yOn) {
                context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            }
            PermCard("알 수 없는 앱 설치 허용", installOn) {
                context.startActivity(
                    Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:${context.packageName}"))
                )
            }

            InfoCard("현재 상태", listOf(
                "잠금: ${if (locked) "🔒 잠김 ($reason)" else "해제"}",
                "오늘 사용시간: ${usage}분",
                "차단된 앱: ${blocked.size}개",
                "자동 업데이트 관리앱: ${managed}개"
            ))
        }
    }
}

@Composable
private fun InfoCard(title: String, lines: List<String>) {
    Card {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, fontWeight = FontWeight.Bold)
            lines.forEach { Text(it, style = MaterialTheme.typography.bodySmall) }
        }
    }
}

@Composable
private fun PermCard(title: String, granted: Boolean, onActivate: () -> Unit) {
    Card {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, fontWeight = FontWeight.Bold)
            Text(if (granted) "✅ 활성" else "⚠️ 비활성 — 활성화 필요")
            if (!granted) Button(onClick = onActivate) { Text("활성화") }
        }
    }
}
