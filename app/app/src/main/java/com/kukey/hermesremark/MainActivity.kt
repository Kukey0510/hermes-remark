package com.kukey.hermesremark

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.mutableStateOf
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import com.kukey.hermesremark.alarm.AlarmScheduler
import com.kukey.hermesremark.sync.SyncScheduler
import com.kukey.hermesremark.ui.AppNav
import com.kukey.hermesremark.ui.HermesTheme

class MainActivity : ComponentActivity() {
    private val requestedMemoId = mutableStateOf<String?>(null)
    private val notificationPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) refreshTodayNotification()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestedMemoId.value = intent.getStringExtra(AlarmScheduler.EXTRA_MEMO_ID)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        val container = (application as HermesRemarkApp).container
        if (container.tokens.configured) SyncScheduler.syncNow(this)
        setContent { HermesTheme { AppNav(container, requestedMemoId.value) { requestedMemoId.value = null } } }
    }

    override fun onStart() {
        super.onStart()
        refreshTodayNotification()
    }

    private fun refreshTodayNotification() {
        lifecycleScope.launch {
            (application as HermesRemarkApp).container.todayNotification.update()
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        requestedMemoId.value = intent.getStringExtra(AlarmScheduler.EXTRA_MEMO_ID)
    }
}
