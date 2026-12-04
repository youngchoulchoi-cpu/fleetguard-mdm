package com.fleetguard.mdm

import android.content.Intent
import android.os.Bundle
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MaterialTheme { DashboardScreen() } }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DashboardScreen() {
    val context = LocalContext.current
    val policy = remember { PolicyManager(context) }
    var refresh by remember { mutableStateOf(0) }

    val isOwner = remember(refresh) { policy.isDeviceOwner }
    val apps = remember(refresh) {
        if (isOwner) runCatching { policy.installedUserApps() }.getOrDefault(emptyList())
        else emptyList()
    }

    Scaffold(topBar = { TopAppBar(title = { Text("FleetGuard MDM") }) }) { pad ->
        Column(
            Modifier
                .padding(pad)
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            StatusCard(isOwner)

            if (!isOwner) {
                ProvisioningHint()
            } else {
                SectionTitle("보안 정책")
                var camera by remember { mutableStateOf(false) }
                ToggleRow("카메라 비활성화", camera) {
                    camera = it; policy.setCameraDisabled(it)
                }
                var reset by remember { mutableStateOf(false) }
                ToggleRow("공장초기화 차단", reset) {
                    reset = it; policy.blockFactoryReset(it)
                }
                var unknown by remember { mutableStateOf(false) }
                ToggleRow("알 수 없는 출처 설치 차단", unknown) {
                    unknown = it; policy.blockUnknownSources(it)
                }
                var usb by remember { mutableStateOf(false) }
                ToggleRow("USB 파일전송 차단", usb) {
                    usb = it; policy.blockUsbFileTransfer(it)
                }
                var safeBoot by remember { mutableStateOf(false) }
                ToggleRow("안전모드 부팅 차단", safeBoot) {
                    safeBoot = it; policy.blockSafeBoot(it)
                }
                var strongPw by remember { mutableStateOf(false) }
                ToggleRow("강력한 비밀번호 요구", strongPw) {
                    strongPw = it; policy.enforcePasswordComplexity(it)
                }

                SectionTitle("자체 보호")
                var selfProtect by remember { mutableStateOf(policy.isUninstallBlocked(context.packageName)) }
                ToggleRow("이 관리 앱 삭제 방지", selfProtect) {
                    selfProtect = it; policy.protectSelf(it)
                }

                SectionTitle("즉시 동작")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { policy.lockNow() }) { Text("즉시 잠금") }
                    OutlinedButton(onClick = {
                        context.startActivity(Intent(context, KioskActivity::class.java))
                    }) { Text("키오스크 모드") }
                }

                SectionTitle("설치된 앱 (${apps.size}) — 차단 / 삭제방지")
                AppList(apps) { info, action ->
                    when (action) {
                        AppAction.BLOCK -> policy.setPackagesBlocked(listOf(info.packageName), !info.blocked)
                        AppAction.PROTECT -> policy.setUninstallBlocked(info.packageName, !info.uninstallBlocked)
                        AppAction.UNINSTALL -> AppInstaller(context).uninstallSilently(info.packageName)
                    }
                    Toast.makeText(context, "적용됨: ${info.label}", Toast.LENGTH_SHORT).show()
                    refresh++
                }
            }
        }
    }
}

private enum class AppAction { BLOCK, PROTECT, UNINSTALL }

@Composable
private fun StatusCard(isOwner: Boolean) {
    Card {
        Column(Modifier.padding(16.dp)) {
            Text("관리 상태", fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(4.dp))
            Text(if (isOwner) "✅ Device Owner 활성 — 전체 정책 적용 가능"
                 else "⚠️ Device Owner 아님 — 정책 적용 불가")
        }
    }
}

@Composable
private fun ProvisioningHint() {
    Card {
        Column(Modifier.padding(16.dp)) {
            Text("프로비저닝 필요", fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            Text(
                "계정이 없는 초기화 상태의 기기에서 아래 adb 명령으로 Device Owner 를 지정하세요:\n\n" +
                "adb shell dpm set-device-owner \\\n" +
                "  com.fleetguard.mdm/.AdminReceiver"
            )
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(text, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
}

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

@Composable
private fun AppList(apps: List<AppInfo>, onAction: (AppInfo, AppAction) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        apps.forEach { info ->
            Card {
                Column(Modifier.padding(12.dp)) {
                    Text(info.label, fontWeight = FontWeight.Bold)
                    Text(info.packageName, style = MaterialTheme.typography.bodySmall)
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        TextButton(onClick = { onAction(info, AppAction.BLOCK) }) {
                            Text(if (info.blocked) "차단해제" else "차단")
                        }
                        TextButton(onClick = { onAction(info, AppAction.PROTECT) }) {
                            Text(if (info.uninstallBlocked) "삭제허용" else "삭제방지")
                        }
                        TextButton(onClick = { onAction(info, AppAction.UNINSTALL) }) {
                            Text("삭제")
                        }
                    }
                }
            }
        }
    }
}
