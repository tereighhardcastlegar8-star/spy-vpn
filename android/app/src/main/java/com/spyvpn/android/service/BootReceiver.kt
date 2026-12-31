package com.spyvpn.android.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.VpnService
import com.spyvpn.android.data.SpyRepository
import com.spyvpn.android.util.SpyLogger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != Intent.ACTION_BOOT_COMPLETED) return
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val repo = SpyRepository(context.applicationContext)
                val settings = repo.getSettingsSnapshot()
                if (settings.autoConnectOnBoot && VpnService.prepare(context) == null) {
                    SpyLogger.i("BootReceiver", "Auto-connecting Spy VPN on boot")
                    SpyVpnService.start(context)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
