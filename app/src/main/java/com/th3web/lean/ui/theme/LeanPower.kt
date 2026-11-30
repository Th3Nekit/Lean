package com.th3web.lean.ui.theme

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.PowerManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

object LeanPower {
    var frugal by mutableStateOf(false)
        private set

    private var receiver: BroadcastReceiver? = null

    fun start(context: Context) {
        if (receiver != null) return
        val app = context.applicationContext
        refresh(app)
        val listener = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) = refresh(app)
        }
        val filter = IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED)
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                app.registerReceiver(listener, filter, Context.RECEIVER_NOT_EXPORTED)
            } else {
                @Suppress("UnspecifiedRegisterReceiverFlag")
                app.registerReceiver(listener, filter)
            }
        }.onSuccess { receiver = listener }
    }

    private fun refresh(context: Context) {
        val power = context.getSystemService(PowerManager::class.java) ?: return
        frugal = runCatching { power.isPowerSaveMode }.getOrDefault(false)
    }
}
