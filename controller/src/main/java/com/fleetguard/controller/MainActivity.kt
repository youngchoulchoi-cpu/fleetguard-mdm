package com.fleetguard.controller

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.fleetguard.shared.CommandType
import com.fleetguard.shared.Device
import com.fleetguard.shared.Supabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MaterialTheme { App() } }
    }
}

@Composable
private fun App() {
    var loggedIn by remember { mutableStateOf(Supabase.authToken != null) }
    if (!loggedIn) { LoginScreen(onLoggedIn = { loggedIn = true }); return }
    var selected by remember { mutableStateOf<String?>(null) }
    if (selected == null) DeviceListScreen(onOpen = { selected = it })
    else DeviceDetailScreen(deviceId = selected!!, onBack = { selected = null })
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LoginScreen(onLoggedIn: () -> Unit) {
    val scope = rememberCoroutineScope()
    var email by remember { mutableStateOf("") }
    var pw by remember { mutableStateOf("") }
    var err by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }

    Column(
        Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically)
    ) {
        Text("FleetGuard 관리자 로그인", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleLarge)
        Field("이메일", email, Modifier.fillMaxWidth()) { email = it }
        OutlinedTextField(
            value = pw, onValueChange = { pw = it }, label = { Text("비밀번호") },
            singleLine = true, visualTransformation = PasswordVisualTransformation(),
            modifier = Modifier.fillMaxWidth()
        )
        err?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        Button(enabled = !busy, modifier = Modifier.fillMaxWidth(), onClick = {
            busy = true; err = null
            scope.launch {
                runCatching { withContext(Dispatchers.IO) { Supabase.signIn(email.trim(), pw) } }
                    .onSuccess { busy = false; onLoggedIn() }
                    .onFailure { busy = false; err = it.message }
            }
        }) { Text(if (busy) "로그인 중..." else "로그인") }
    }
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
                .onSuccess { devices = it }.onFailure { error = it.message }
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
                        Text("관리자 ${yn(d.adminActive)} · 접근성 ${yn(d.a11yActive)} · 차단 ${d.blocklist.size}개",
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
    var policy by remember { mutableStateOf(JSONObject()) }
    var blockSel by remember { mutableStateOf<Set<String>>(emptySet()) }
    var msg by remember { mutableStateOf<String?>(null) }

    // 편집용 로컬 상태
    var dtStart by remember { mutableStateOf("22:00") }
    var dtEnd by remember { mutableStateOf("07:00") }
    var limitMin by remember { mutableStateOf("120") }
    var maPkg by remember { mutableStateOf("") }
    var maUrl by remember { mutableStateOf("") }
    var maVer by remember { mutableStateOf("1") }
    var maReinstall by remember { mutableStateOf(false) }
    var showDelete by remember { mutableStateOf(false) }

    fun reload() {
        scope.launch {
            runCatching { withContext(Dispatchers.IO) { Supabase.getDevice(deviceId) } }
                .onSuccess { d ->
                    device = d
                    blockSel = d?.blocklist?.toSet() ?: emptySet()
                    policy = runCatching { JSONObject(d?.policyJson ?: "{}") }.getOrDefault(JSONObject())
                    dtStart = policy.optString("downtime_start", "22:00")
                    dtEnd = policy.optString("downtime_end", "07:00")
                    limitMin = policy.optInt("daily_limit_min", 120).toString()
                }
                .onFailure { msg = it.message }
        }
    }
    LaunchedEffect(deviceId) { reload() }

    fun send(type: String, payload: JSONObject, note: String) {
        scope.launch {
            runCatching { withContext(Dispatchers.IO) { Supabase.sendCommand(deviceId, type, payload) } }
                .onSuccess { msg = "전송됨: $note" }.onFailure { msg = "실패: ${it.message}" }
        }
    }

    Scaffold(topBar = {
        TopAppBar(title = { Text(device?.name ?: "기기") },
            navigationIcon = { TextButton(onClick = onBack) { Text("← 목록") } })
    }) { pad ->
        val d = device
        Column(
            Modifier.padding(pad).padding(16.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            msg?.let { Text(it) }
            if (d == null) { Text("불러오는 중..."); return@Column }

            Text("상태: 관리자 ${yn(d.adminActive)} · 접근성 ${yn(d.a11yActive)}", fontWeight = FontWeight.Bold)
            Text("잠금: ${if (policy.optBoolean("locked_now")) "🔒 ${policy.optString("lock_reason")}" else "해제"} · 오늘 ${policy.optInt("usage_min_today")}분",
                style = MaterialTheme.typography.bodySmall)
            Text("최근 접속: ${d.lastSeen ?: "-"}", style = MaterialTheme.typography.bodySmall)

            // ---- 잠금 ----
            Section("잠금 (패밀리링크식)")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { send(CommandType.LOCK, JSONObject().put("locked", true), "잠금") }) { Text("잠그기") }
                OutlinedButton(onClick = { send(CommandType.LOCK, JSONObject().put("locked", false), "잠금 해제") }) { Text("해제") }
            }

            // ---- 자기 보호 ----
            Section("자기 보호 (앱 정보 화면 차단)")
            Text("ON이면 기기에서 이 앱의 '앱 정보' 설정 화면 진입이 차단됩니다. 설정/권한 허용이 끝난 뒤 켜세요.",
                style = MaterialTheme.typography.bodySmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { send(CommandType.SET_SELF_PROTECT, JSONObject().put("enabled", true), "자기보호 ON") }) { Text("켜기") }
                OutlinedButton(onClick = { send(CommandType.SET_SELF_PROTECT, JSONObject().put("enabled", false), "자기보호 OFF") }) { Text("끄기") }
            }
            Text("현재: ${if (policy.optBoolean("self_protect")) "ON" else "OFF"}", style = MaterialTheme.typography.bodySmall)

            // ---- 다운타임 ----
            Section("다운타임")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Field("시작 HH:mm", dtStart, Modifier.weight(1f)) { dtStart = it }
                Field("종료 HH:mm", dtEnd, Modifier.weight(1f)) { dtEnd = it }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = {
                    send(CommandType.SET_DOWNTIME,
                        JSONObject().put("enabled", true).put("start", dtStart).put("end", dtEnd), "다운타임 ON")
                }) { Text("적용") }
                OutlinedButton(onClick = {
                    send(CommandType.SET_DOWNTIME, JSONObject().put("enabled", false), "다운타임 OFF")
                }) { Text("끄기") }
            }

            // ---- 일일 한도 ----
            Section("일일 사용시간 한도")
            Field("분(minutes)", limitMin, Modifier.fillMaxWidth(), number = true) { limitMin = it }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = {
                    send(CommandType.SET_DAILY_LIMIT,
                        JSONObject().put("enabled", true).put("minutes", limitMin.toIntOrNull() ?: 120), "한도 ON")
                }) { Text("적용") }
                OutlinedButton(onClick = {
                    send(CommandType.SET_DAILY_LIMIT, JSONObject().put("enabled", false), "한도 OFF")
                }) { Text("끄기") }
            }

            // ---- 즉시 동작 ----
            Section("즉시 동작")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { send(CommandType.LOCK_NOW, JSONObject(), "즉시 잠금") }) { Text("화면 잠금") }
                OutlinedButton(onClick = { send(CommandType.SET_CAMERA, JSONObject().put("disabled", true), "카메라 OFF") }) { Text("카메라 OFF") }
                OutlinedButton(onClick = { send(CommandType.SET_CAMERA, JSONObject().put("disabled", false), "카메라 ON") }) { Text("카메라 ON") }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { send(CommandType.REBOOT, JSONObject(), "재부팅") }) { Text("재부팅(Owner)") }
                OutlinedButton(onClick = { send(CommandType.POWER_OFF, JSONObject(), "전원 끄기") }) { Text("전원끄기(루트)") }
            }

            // ---- 자동 업데이트 관리앱 ----
            Section("자동 업데이트 관리앱")
            Field("패키지명", maPkg, Modifier.fillMaxWidth()) { maPkg = it }
            Field("APK URL", maUrl, Modifier.fillMaxWidth()) { maUrl = it }
            Field("버전코드", maVer, Modifier.fillMaxWidth(), number = true) { maVer = it }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = maReinstall, onCheckedChange = { maReinstall = it })
                Text("충돌 시 재설치(지우고 설치) — 서명 다른 앱")
            }
            Button(onClick = {
                val arr = policy.optJSONArray("managed_apps") ?: JSONArray()
                arr.put(JSONObject().put("pkg", maPkg).put("url", maUrl)
                    .put("versionCode", maVer.toLongOrNull() ?: 1L)
                    .put("reinstall", maReinstall).put("label", maPkg))
                send(CommandType.SET_MANAGED_APPS, JSONObject().put("apps", arr), "관리앱 등록")
            }) { Text("관리앱 추가/배포") }

            // ---- 차단 앱 ----
            Section("차단할 앱 (${blockSel.size})")
            Button(onClick = {
                val arr = JSONArray().apply { blockSel.forEach { put(it) } }
                send(CommandType.SET_BLOCKLIST, JSONObject().put("packages", arr), "차단목록 적용")
            }) { Text("차단목록 적용") }
            if (d.apps.isEmpty()) Text("앱 목록이 아직 보고되지 않았습니다. 잠시 후 새로고침하세요.",
                style = MaterialTheme.typography.bodySmall)
            d.apps.forEach { app ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween) {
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

            Section("기기 삭제")
            Button(
                onClick = { showDelete = true },
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
            ) { Text("기기 삭제") }
        }

        if (showDelete) {
            AlertDialog(
                onDismissRequest = { showDelete = false },
                title = { Text("기기 삭제") },
                text = { Text("온라인 기기는 '원격 정리 후 삭제'를 쓰세요. 기기에서 정책·차단 해제, 기기관리자 해제, 서비스 중지 후 목록에서 제거됩니다. 오프라인·고장 기기는 '서버에서 강제 삭제'로 목록에서만 지웁니다.") },
                confirmButton = {
                    TextButton(onClick = {
                        showDelete = false
                        send(CommandType.DEREGISTER, JSONObject(), "원격 정리 후 삭제 요청")
                    }) { Text("원격 정리 후 삭제") }
                },
                dismissButton = {
                    Row {
                        TextButton(onClick = {
                            showDelete = false
                            scope.launch {
                                runCatching { withContext(Dispatchers.IO) { Supabase.deleteDevice(deviceId) } }
                                    .onSuccess { onBack() }.onFailure { msg = "실패: ${it.message}" }
                            }
                        }) { Text("강제 삭제") }
                        TextButton(onClick = { showDelete = false }) { Text("취소") }
                    }
                }
            )
        }
    }
}

@Composable
private fun Section(t: String) = Text(t, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Field(label: String, value: String, modifier: Modifier = Modifier, number: Boolean = false, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value, onValueChange = onChange, label = { Text(label) }, singleLine = true,
        keyboardOptions = if (number) KeyboardOptions(keyboardType = KeyboardType.Number) else KeyboardOptions.Default,
        modifier = modifier
    )
}

private fun yn(b: Boolean) = if (b) "✅" else "❌"
