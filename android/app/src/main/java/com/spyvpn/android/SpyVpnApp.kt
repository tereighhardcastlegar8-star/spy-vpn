package com.spyvpn.android

import android.app.Application
import com.spyvpn.android.util.SpyLogger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import libv2ray.Libv2ray
import java.io.File

class SpyVpnApp : Application() {
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        SpyLogger.i("SpyVpnApp", "Spy VPN initialized (v${BuildConfig.VERSION_NAME})")
        prewarmXrayAssets()
    }

    private fun prewarmXrayAssets() {
        appScope.launch {
            runCatching {
                val quickAssets = listOf("geoip-only-cn-private.dat")
                quickAssets.forEach { name ->
                    val outFile = File(filesDir, name)
                    if (!outFile.exists()) {
                        assets.open(name).use { input ->
                            outFile.outputStream().use { output -> input.copyTo(output) }
                        }
                    }
                }
                Libv2ray.initCoreEnv(filesDir.absolutePath, "")
            }
        }
    }
}
