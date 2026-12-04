package com.fleetguard.mdm

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier

/**
 * Lock Task(키오스크) 모드. Device Owner 가 setLockTaskPackages 로 이 패키지를
 * 허용해 두면 startLockTask() 가 사용자 확인 없이 고정 실행된다.
 */
class KioskActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val policy = PolicyManager(this)
        if (policy.isDeviceOwner) {
            runCatching { policy.setKioskPackages(listOf(packageName)) }
            startLockTask()
        }
        setContent {
            MaterialTheme {
                Column(
                    Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("키오스크 모드 실행 중")
                    Button(onClick = { stopLockTask(); finish() }) { Text("종료") }
                }
            }
        }
    }
}
