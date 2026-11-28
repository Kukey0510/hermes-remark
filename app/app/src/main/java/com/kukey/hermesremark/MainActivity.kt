package com.kukey.hermesremark

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.kukey.hermesremark.sync.SyncScheduler
import com.kukey.hermesremark.ui.AppNav
import com.kukey.hermesremark.ui.HermesTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val container = (application as HermesRemarkApp).container
        if (container.tokens.configured) SyncScheduler.syncNow(this)
        setContent { HermesTheme { AppNav(container) } }
    }
}
