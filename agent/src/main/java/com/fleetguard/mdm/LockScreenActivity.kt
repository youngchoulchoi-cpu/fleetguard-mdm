package com.fleetguard.mdm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * 패밀리링크식 전체화면 잠금. 전원을 끄지 않고 화면을 점유한다.
 * 잠금 상태가 유지되는 한 뒤로가기/이탈 시 다시 전면으로 올라온다.
 */
class LockScreenActivity : ComponentActivity() {

    private val unlockReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) { finish() }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val filter = IntentFilter(PollService.ACTION_UNLOCK)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU)
            registerReceiver(unlockReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        else
            registerReceiver(unlockReceiver, filter)
        setContent {
            MaterialTheme {
                Column(
                    Modifier.fillMaxSize().background(Color(0xFF101418)),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("🔒", fontSize = 56.sp)
                    Spacer(Modifier.height(16.dp))
                    Text("기기가 잠겼습니다", color = Color.White,
                        fontWeight = FontWeight.Bold, fontSize = 22.sp)
                    Spacer(Modifier.height(8.dp))
                    Text(LockState.reason, color = Color(0xFFB0BEC5), fontSize = 15.sp)
                    Spacer(Modifier.height(24.dp))
                    Text("관리자 앱에서 잠금을 해제할 수 있습니다",
                        color = Color(0xFF78909C), fontSize = 13.sp)
                }
            }
        }
    }

    override fun onBackPressed() { /* 잠금 중 뒤로가기 무시 */ }

    override fun onPause() {
        super.onPause()
        if (LockState.locked) relaunch(this)
    }

    override fun onDestroy() {
        runCatching { unregisterReceiver(unlockReceiver) }
        super.onDestroy()
    }

    companion object {
        fun relaunch(c: Context) {
            val i = Intent(c, LockScreenActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
            c.startActivity(i)
        }
    }
}
