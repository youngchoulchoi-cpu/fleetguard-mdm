package com.fleetguard.mdm

import android.app.admin.DevicePolicyManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.text.TextUtils
import android.view.accessibility.AccessibilityManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MaterialTheme { Dashboard() } }
    }
}

private fun isAccessibilityOn(c: Context): Boolean {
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Dashboard() {
    val context = LocalContext.current
    val policy = remember { PolicyManager(context) }

    // 화면 복귀 때마다 권한 상태 갱신
    var tick by remember { mutableStateOf(0) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) tick++ }
        lifecycleOwner.lifecycle.addObserver(obs)
        onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
    }

    val adminOn = remember(tick) { policy.isAdminActive }
    val a11yOn = remember(tick) { isAccessibilityOn(context) }
    val apps = remember(tick) { policy.launchableApps() }
    val blocked = remember(tick) { BlocklistStore.get(context) }

    Scaffold(topBar = { TopAppBar(title = { Text("FleetGuard MDM") }) }) { pad ->
        Column(
            Modifier.padding(pad).padding(16.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            PermCard("기기 관리자", adminOn,
                desc = "잠금·비밀번호·카메라 정책. 활성화하면 비활성화 전에는 앱 삭제가 차단됩니다.",
                action = "활성화") {
                val i = Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN).apply {
                    putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN,
                        AdminReceiver.componentName(context))
                    putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION,
                        context.getString(R.string.admin_description))
                }
                context.startActivity(i)
            }

            PermCard("접근성 (앱 차단)", a11yOn,
                desc = "차단 목록의 앱이 실행되면 자동으로 홈으로 되돌립니다.",
                action = "설정 열기") {
                context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            }

            if (adminOn) {
                SectionTitle("기기 관리자 동작")
                var strong by remember { mutableStateOf(false) }
                ToggleRow("강력한 비밀번호 요구", strong) {
                    strong = it; runCatching { policy.enforceStrongPassword(it) }
                }
                var cam by remember { mutableStateOf(false) }
                ToggleRow("카메라 비활성화", cam) {
                    cam = it; runCatching { policy.setCameraDisabled(it) }
                }
                OutlinedButton(onClick = { runCatching { policy.lockNow() } }) { Text("즉시 잠금") }
            }

            SectionTitle("차단할 앱 (${blocked.size}개 선택됨)")
            if (!a11yOn) {
                Text("접근성을 켜야 실제 차단이 동작합니다.",
                    style = MaterialTheme.typography.bodySmall)
            }
            Text("⚠️ 설정 앱을 차단하면 접근성을 다시 끌 수 없어 스스로 잠길 수 있습니다.",
                style = MaterialTheme.typography.bodySmall)
            apps.forEach { app ->
                val isB = blocked.contains(app.packageName)
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(app.label + if (app.isSystem) "  [시스템]" else "",
                            fontWeight = FontWeight.Bold)
                        Text(app.packageName, style = MaterialTheme.typography.bodySmall)
                    }
                    Switch(checked = isB, onCheckedChange = {
                        BlocklistStore.toggle(context, app.packageName, it)
                        tick++
                        Toast.makeText(context,
                            if (it) "차단 추가" else "차단 해제", Toast.LENGTH_SHORT).show()
                    })
                }
            }
        }
    }
}

@Composable
private fun PermCard(
    title: String, granted: Boolean, desc: String, action: String, onClick: () -> Unit
) {
    Card {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, fontWeight = FontWeight.Bold)
            Text(if (granted) "✅ 활성" else "⚠️ 비활성")
            Text(desc, style = MaterialTheme.typography.bodySmall)
            if (!granted) Button(onClick = onClick) { Text(action) }
        }
    }
}

@Composable
private fun SectionTitle(text: String) =
    Text(text, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)

@Composable
private fun ToggleRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label)
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
