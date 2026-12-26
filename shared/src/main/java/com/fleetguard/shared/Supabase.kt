package com.fleetguard.shared

import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Supabase REST(PostgREST) 최소 클라이언트. HttpURLConnection + org.json 만 사용.
 * 모든 함수는 네트워크 blocking 이므로 백그라운드 스레드/Dispatchers.IO 에서 호출한다.
 */
object Supabase {

    /** 관리자 로그인 JWT (controller). 설정되면 anon 대신 이 토큰으로 인증. */
    @Volatile var authToken: String? = null
    /** 기기 토큰 (agent). 설정되면 X-Device-Token 헤더로 전송. */
    @Volatile var deviceToken: String? = null

    private fun open(method: String, path: String, prefer: String? = null): HttpURLConnection {
        val c = URL("${Config.SUPABASE_URL}/rest/v1/$path").openConnection() as HttpURLConnection
        c.requestMethod = method
        c.setRequestProperty("apikey", Config.SUPABASE_KEY)
        c.setRequestProperty("Authorization", "Bearer ${authToken ?: Config.SUPABASE_KEY}")
        c.setRequestProperty("Content-Type", "application/json")
        deviceToken?.let { c.setRequestProperty("X-Device-Token", it) }
        prefer?.let { c.setRequestProperty("Prefer", it) }
        c.connectTimeout = 15000
        c.readTimeout = 15000
        return c
    }

    /** 관리자 이메일/비밀번호 로그인. 성공 시 authToken 설정. */
    fun signIn(email: String, password: String) {
        val c = URL("${Config.SUPABASE_URL}/auth/v1/token?grant_type=password")
            .openConnection() as HttpURLConnection
        c.requestMethod = "POST"
        c.setRequestProperty("apikey", Config.SUPABASE_KEY)
        c.setRequestProperty("Content-Type", "application/json")
        c.connectTimeout = 15000; c.readTimeout = 15000
        c.doOutput = true
        c.outputStream.use { it.write(JSONObject().put("email", email).put("password", password).toString().toByteArray()) }
        val code = c.responseCode
        val text = (if (code in 200..299) c.inputStream else c.errorStream)
            ?.bufferedReader()?.use(BufferedReader::readText) ?: ""
        if (code !in 200..299) error("로그인 실패 (HTTP $code)")
        authToken = JSONObject(text).optString("access_token").ifEmpty { error("토큰 없음") }
    }

    fun signOut() { authToken = null }

    private fun HttpURLConnection.body(json: String) {
        doOutput = true
        outputStream.use { it.write(json.toByteArray()) }
    }

    private fun HttpURLConnection.readText(): String {
        val code = responseCode
        val stream = if (code in 200..299) inputStream else errorStream
        val text = stream?.bufferedReader()?.use(BufferedReader::readText) ?: ""
        if (code !in 200..299) error("HTTP $code: $text")
        return text
    }

    private fun enc(v: String) = URLEncoder.encode(v, "UTF-8")

    // ---- Agent 측 ----

    /** 기기 등록(최초 1회). 클라이언트 생성 id 로 upsert. */
    fun upsertDevice(id: String, name: String, model: String, token: String) {
        val c = open("POST", "devices", prefer = "resolution=merge-duplicates")
        c.body(JSONObject().put("id", id).put("name", name).put("model", model).put("token", token).toString())
        c.readText()
    }

    /** 상태/하트비트 갱신. */
    fun reportStatus(
        id: String, adminActive: Boolean, a11yActive: Boolean,
        apps: List<AppEntry>, blocklist: List<String>, policy: JSONObject
    ) {
        val appsArr = JSONArray()
        apps.forEach {
            appsArr.put(JSONObject().put("label", it.label).put("pkg", it.pkg).put("system", it.system))
        }
        val blockArr = JSONArray().apply { blocklist.forEach { put(it) } }
        val body = JSONObject()
            .put("admin_active", adminActive)
            .put("a11y_active", a11yActive)
            .put("apps", appsArr)
            .put("blocklist", blockArr)
            .put("policy", policy)
            .put("last_seen", nowIso())
        val c = open("PATCH", "devices?id=eq.${enc(id)}")
        c.body(body.toString())
        c.readText()
    }

    /** 대기 중 명령 조회. */
    fun pendingCommands(deviceId: String): List<Command> {
        val c = open("GET", "commands?device_id=eq.${enc(deviceId)}&status=eq.pending&order=created_at.asc")
        val arr = JSONArray(c.readText())
        return (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            Command(o.getString("id"), o.getString("type"), o.optJSONObject("payload")?.toString() ?: "{}")
        }
    }

    fun completeCommand(id: String, ok: Boolean, result: String) {
        val body = JSONObject()
            .put("status", if (ok) "done" else "failed")
            .put("result", result)
            .put("executed_at", nowIso())
        val c = open("PATCH", "commands?id=eq.${enc(id)}")
        c.body(body.toString())
        c.readText()
    }

    // ---- Controller 측 ----

    fun listDevices(): List<Device> {
        val c = open("GET", "devices?order=last_seen.desc.nullslast")
        val arr = JSONArray(c.readText())
        return (0 until arr.length()).map { i -> parseDevice(arr.getJSONObject(i)) }
    }

    fun getDevice(id: String): Device? {
        val c = open("GET", "devices?id=eq.${enc(id)}")
        val arr = JSONArray(c.readText())
        return if (arr.length() == 0) null else parseDevice(arr.getJSONObject(0))
    }

    fun sendCommand(deviceId: String, type: String, payload: JSONObject) {
        val c = open("POST", "commands")
        c.body(JSONObject().put("device_id", deviceId).put("type", type).put("payload", payload).toString())
        c.readText()
    }

    /** 기기 행 삭제. commands 는 FK cascade 로 함께 삭제됨. */
    fun deleteDevice(id: String) {
        val c = open("DELETE", "devices?id=eq.${enc(id)}")
        c.readText()
    }

    private fun parseDevice(o: JSONObject): Device {
        val appsArr = o.optJSONArray("apps") ?: JSONArray()
        val apps = (0 until appsArr.length()).map {
            val a = appsArr.getJSONObject(it)
            AppEntry(a.optString("label"), a.optString("pkg"), a.optBoolean("system"))
        }
        val blockArr = o.optJSONArray("blocklist") ?: JSONArray()
        val block = (0 until blockArr.length()).map { blockArr.getString(it) }
        return Device(
            id = o.getString("id"),
            name = o.optString("name"),
            model = o.optString("model", null),
            adminActive = o.optBoolean("admin_active"),
            a11yActive = o.optBoolean("a11y_active"),
            apps = apps,
            blocklist = block,
            lastSeen = o.optString("last_seen", null),
            policyJson = o.optJSONObject("policy")?.toString() ?: "{}"
        )
    }

    private fun nowIso(): String {
        val f = java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", java.util.Locale.US)
        f.timeZone = java.util.TimeZone.getTimeZone("UTC")
        return f.format(java.util.Date())
    }
}
