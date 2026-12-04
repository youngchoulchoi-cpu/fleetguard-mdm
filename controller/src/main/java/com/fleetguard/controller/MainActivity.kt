package com.fleetguard.controller

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.fleetguard.shared.CommandType
import com.fleetguard.shared.Device
import com.fleetguard.shared.Supabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MaterialTheme { App() } }
    }
}

@Composable
private fun App() {
    var selected by remember { mutableStateOf<String?>(null) }
    if (selected == null) DeviceListScreen(onOpen = { selected = it })
    else DeviceDetailScreen(deviceId = selected!!, onBack = { selected = null })
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DeviceListScreen(onOpen: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    var devices by remember { mutableStateOf<List<Device>>(emptyList()) }
    var error by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(false) }

    fun refresh() {
        loading = true; error = null
        scope.launch {
            runCatching { withContext(Dispatchers.IO) { Supabase.listDevices() } }
                .onSuccess { devices = it }
                .onFailure { error = it.message }
            loading = false
        }
    }
    LaunchedEffect(Unit) { refresh() }

    Scaffold(
        topBar = { TopAppBar(title = { Text("기기 목록") }) },
        floatingActionButton = { ExtendedFloatingActionButton(onClick = { refresh() }) { Text("새로고침") } }
    ) { pad ->
        Column(Modifier.padding(pad).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
            error?.let { Text("오류: $it", color = MaterialTheme.colorScheme.error) }
            if (devices.isEmpty() && !loading) Text("등록된 기기가 없습니다. 에이전트 앱을 실행하면 자동 등록됩니다.")
            devices.forEach { d ->
                Card(onClick = { onOpen(d.id) }) {
                    Column(Modifier.padding(16.dp)) {
                        Text(d.name, fontWeight = FontWeight.Bold)
                        Text("모델: ${d.model ?: "-"}", style = MaterialTheme.typography.bodySmall)
                        Text("관리자 ${if (d.adminActive) "✅" else "❌"} · 접근성 ${if (d.a11yActive) "✅" else "❌"} · 차단 ${d.blocklist.size}개",
                            style = MaterialTheme.typography.bodySmall)
                        Text("최근 접속: ${d.lastSeen ?: "-"}", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DeviceDetailScreen(deviceId: String, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    var device by remember { mutableStateOf<Device?>(null) }
    var blockSel by remember { mutableStateOf<Set<String>>(emptySet()) }
    var msg by remember { mutableStateOf<String?>(null) }

    fun reload() {
        scope.launch {
            runCatching { withContext(Dispatchers.IO) { Supabase.getDevice(deviceId) } }
                .onSuccess { device = it; blockSel = it?.blocklist?.toSet() ?: emptySet() }
                .onFailure { msg = it.message }
        }
    }
    LaunchedEffect(deviceId) { reload() }

    fun send(type: String, payload: JSONObject, note: String) {
        scope.launch {
            runCatching { withContext(Dispatchers.IO) { Supabase.sendCommand(deviceId, type, payload) } }
                .onSuccess { msg = "명령 전송됨: $note" }
                .onFailure { msg = "실패: ${it.message}" }
        }
    }

    Scaffold(topBar = {
        TopAppBar(
            title = { Text(device?.name ?: "기기") },
            navigationIcon = { TextButton(onClick = onBack) { Text("← 목록") } }
        )
    }) { pad ->
        val d = device
        Column(
            Modifier.padding(pad).padding(16.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            msg?.let { Text(it) }
            if (d == null) { Text("불러오는 중..."); return@Column }

            Text("상태: 관리자 ${if (d.adminActive) "✅" else "❌"} · 접근성 ${if (d.a11yActive) "✅" else "❌"}",
                fontWeight = FontWeight.Bold)
            Text("최근 접속: ${d.lastSeen ?: "-"}", style = MaterialTheme.typography.bodySmall)

            Text("즉시 동작", fontWeight = FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { send(CommandType.LOCK_NOW, JSONObject(), "즉시 잠금") }) { Text("즉시 잠금") }
                OutlinedButton(onClick = {
                    send(CommandType.SET_CAMERA, JSONObject().put("disabled", true), "카메라 OFF")
                }) { Text("카메라 OFF") }
                OutlinedButton(onClick = {
                    send(CommandType.SET_CAMERA, JSONObject().put("disabled", false), "카메라 ON")
                }) { Text("카메라 ON") }
            }

            HorizontalDivider()
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("차단할 앱 (${blockSel.size})", fontWeight = FontWeight.Bold)
                Button(onClick = {
                    val arr = org.json.JSONArray().apply { blockSel.forEach { put(it) } }
                    send(CommandType.SET_BLOCKLIST, JSONObject().put("packages", arr), "차단목록 적용")
                }) { Text("적용") }
            }
            if (d.apps.isEmpty()) Text("앱 목록이 아직 보고되지 않았습니다. 잠시 후 새로고침하세요.",
                style = MaterialTheme.typography.bodySmall)
            d.apps.forEach { app ->
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(app.label + if (app.system) "  [시스템]" else "", fontWeight = FontWeight.Bold)
                        Text(app.pkg, style = MaterialTheme.typography.bodySmall)
                    }
                    Switch(checked = blockSel.contains(app.pkg), onCheckedChange = { on ->
                        blockSel = if (on) blockSel + app.pkg else blockSel - app.pkg
                    })
                }
            }
            OutlinedButton(onClick = { reload() }) { Text("상태 새로고침") }
        }
    }
}
