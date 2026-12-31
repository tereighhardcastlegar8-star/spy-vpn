package com.spyvpn.android.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.spyvpn.android.model.AppLanguage
import com.spyvpn.android.model.AppSettings
import com.spyvpn.android.ui.theme.SpyColors
import com.spyvpn.android.util.LogEntry
import com.spyvpn.android.util.LogLevel
import com.spyvpn.android.util.UiStrings

@Composable
fun SettingsScreen(
    settings: AppSettings,
    logs: List<LogEntry>,
    uiStrings: UiStrings,
    onUpdateSettings: ((AppSettings) -> AppSettings) -> Unit,
    onSetLanguage: (AppLanguage) -> Unit,
    onClearLogs: () -> Unit
) {
    var customDnsInput by remember(settings.primaryDns) { mutableStateOf(settings.primaryDns) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(SpyColors.ObsidianBg)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = uiStrings.settingsTitle,
            color = SpyColors.TextPrimary,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold
        )

        // DNS & Ad-Blocking Section
        SettingsSection(title = uiStrings.dnsAndAdBlock) {
            ToggleRow(
                title = uiStrings.adBlockTitle,
                subtitle = uiStrings.adBlockSub,
                checked = settings.blockAds,
                onCheckedChange = { checked ->
                    onUpdateSettings {
                        it.copy(
                            blockAds = checked,
                            primaryDns = if (checked && it.primaryDns == "1.1.1.1") "94.140.14.14" else it.primaryDns
                        )
                    }
                }
            )
            ToggleRow(
                title = uiStrings.dnsLeakTitle,
                subtitle = uiStrings.dnsLeakSub,
                checked = settings.dnsLeakProtection,
                onCheckedChange = { checked ->
                    onUpdateSettings { it.copy(dnsLeakProtection = checked) }
                }
            )
            Text(
                text = "${uiStrings.primaryDnsLabel}: ${settings.primaryDns}",
                color = SpyColors.TextMuted,
                fontSize = 12.sp
            )
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(
                    "94.140.14.14" to "AdGuard (94.140.14.14)",
                    "1.1.1.1" to "Cloudflare (1.1.1.1)",
                    "8.8.8.8" to "Google (8.8.8.8)",
                    "9.9.9.9" to "Quad9 (9.9.9.9)"
                ).forEach { (dns, label) ->
                    FilterChip(
                        selected = settings.primaryDns == dns,
                        onClick = {
                            customDnsInput = dns
                            onUpdateSettings { it.copy(primaryDns = dns) }
                        },
                        label = { Text(label, fontSize = 11.sp) }
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = customDnsInput,
                    onValueChange = { customDnsInput = it },
                    placeholder = { Text(uiStrings.customDnsHint, fontSize = 12.sp) },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                Button(
                    onClick = {
                        val clean = customDnsInput.trim()
                        if (clean.isNotEmpty()) {
                            onUpdateSettings { it.copy(primaryDns = clean) }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = SpyColors.CyberCyan,
                        contentColor = SpyColors.ObsidianBg
                    )
                ) {
                    Text(uiStrings.applyDns, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        // Stability Section
        SettingsSection(title = uiStrings.stabilityEngine) {
            ToggleRow(
                title = uiStrings.watchdogTitle,
                subtitle = uiStrings.watchdogSub,
                checked = settings.autoReconnectWatchdog,
                onCheckedChange = { checked ->
                    onUpdateSettings { it.copy(autoReconnectWatchdog = checked) }
                }
            )
            if (settings.autoReconnectWatchdog) {
                Text(
                    text = "Watchdog Interval: ${settings.watchdogIntervalSec}s",
                    color = SpyColors.TextMuted,
                    fontSize = 12.sp
                )
                Slider(
                    value = settings.watchdogIntervalSec.toFloat(),
                    onValueChange = { v ->
                        onUpdateSettings { it.copy(watchdogIntervalSec = v.toInt()) }
                    },
                    valueRange = 3f..60f,
                    colors = SliderDefaults.colors(
                        thumbColor = SpyColors.CyberCyan,
                        activeTrackColor = SpyColors.CyberCyan
                    )
                )
            }
            ToggleRow(
                title = uiStrings.networkRecoveryTitle,
                subtitle = uiStrings.networkRecoverySub,
                checked = settings.reconnectOnNetworkSwitch,
                onCheckedChange = { checked ->
                    onUpdateSettings { it.copy(reconnectOnNetworkSwitch = checked) }
                }
            )
            ToggleRow(
                title = uiStrings.autoBootTitle,
                subtitle = uiStrings.autoBootSub,
                checked = settings.autoConnectOnBoot,
                onCheckedChange = { checked ->
                    onUpdateSettings { it.copy(autoConnectOnBoot = checked) }
                }
            )
            ToggleRow(
                title = uiStrings.smartSwitchTitle,
                subtitle = uiStrings.smartSwitchSub,
                checked = settings.smartAutoSwitch,
                onCheckedChange = { checked ->
                    onUpdateSettings { it.copy(smartAutoSwitch = checked) }
                }
            )
        }

        // Language Section
        SettingsSection(title = uiStrings.languageTitle) {
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AppLanguage.entries.forEach { lang ->
                    FilterChip(
                        selected = settings.language == lang,
                        onClick = { onSetLanguage(lang) },
                        label = {
                            Text(
                                text = when (lang) {
                                    AppLanguage.SYSTEM -> "System"
                                    AppLanguage.ARABIC -> "العربية"
                                    AppLanguage.RUSSIAN -> "Русский"
                                    AppLanguage.ENGLISH -> "English"
                                },
                                fontSize = 12.sp
                            )
                        }
                    )
                }
            }
        }

        // Diagnostic Logs
        SettingsSection(title = "${uiStrings.logsTitle} (${logs.size})") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(onClick = onClearLogs) {
                    Text(uiStrings.clearLogs, color = SpyColors.CyberCyan, fontSize = 12.sp)
                }
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(SpyColors.ObsidianBg)
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                val recent = logs.takeLast(30).reversed()
                if (recent.isEmpty()) {
                    Text("No events recorded yet.", color = SpyColors.TextMuted, fontSize = 11.sp)
                } else {
                    recent.forEach { entry ->
                        val color = when (entry.level) {
                            LogLevel.INFO -> SpyColors.TextMuted
                            LogLevel.WARN -> SpyColors.AlertAmber
                            LogLevel.ERROR -> SpyColors.DangerRed
                        }
                        Text(
                            text = "[${entry.formattedTime()}] ${entry.tag}: ${entry.message}",
                            color = color,
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
    }
}

@Composable
private fun SettingsSection(
    title: String,
    content: @Composable () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(SpyColors.SlateSurface)
            .border(1.dp, SpyColors.BorderSubtle, RoundedCornerShape(14.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = title,
            color = SpyColors.CyberCyan,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold
        )
        content()
    }
}

@Composable
private fun ToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(text = title, color = SpyColors.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            Text(text = subtitle, color = SpyColors.TextMuted, fontSize = 11.sp)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = SpyColors.ObsidianBg,
                checkedTrackColor = SpyColors.CyberCyan
            )
        )
    }
}
