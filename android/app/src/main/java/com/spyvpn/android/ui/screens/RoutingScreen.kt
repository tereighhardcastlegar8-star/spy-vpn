package com.spyvpn.android.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.spyvpn.android.model.AppSettings
import com.spyvpn.android.model.RoutingMode
import com.spyvpn.android.model.SplitTunnelMode
import com.spyvpn.android.ui.theme.SpyColors
import com.spyvpn.android.viewmodel.InstalledAppInfo

@Composable
fun RoutingScreen(
    settings: AppSettings,
    installedApps: List<InstalledAppInfo>,
    onLoadApps: () -> Unit,
    onSetRoutingMode: (RoutingMode) -> Unit,
    onSetSplitTunnelMode: (SplitTunnelMode) -> Unit,
    onTogglePackage: (String) -> Unit
) {
    LaunchedEffect(Unit) { onLoadApps() }
    var appQuery by remember { mutableStateOf("") }

    val visibleApps = remember(installedApps, appQuery) {
        if (appQuery.isBlank()) installedApps
        else installedApps.filter {
            it.label.contains(appQuery, ignoreCase = true) ||
                it.packageName.contains(appQuery, ignoreCase = true)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(SpyColors.ObsidianBg)
            .padding(horizontal = 16.dp)
    ) {
        Spacer(modifier = Modifier.height(14.dp))
        Text(
            text = "Routing & Split Tunneling",
            color = SpyColors.TextPrimary,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold
        )

        Spacer(modifier = Modifier.height(12.dp))
        Text("Traffic Mode", color = SpyColors.TextMuted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            RoutingMode.entries.forEach { mode ->
                FilterChip(
                    selected = settings.routingMode == mode,
                    onClick = { onSetRoutingMode(mode) },
                    label = {
                        Text(
                            text = when (mode) {
                                RoutingMode.GLOBAL -> "Global (All)"
                                RoutingMode.BYPASS_LAN -> "Bypass LAN"
                                RoutingMode.SOCIAL_ONLY -> "Social Apps"
                                RoutingMode.CUSTOM -> "Custom"
                            },
                            fontSize = 12.sp
                        )
                    }
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
        Text("Per-App Proxy", color = SpyColors.TextMuted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SplitTunnelMode.entries.forEach { mode ->
                FilterChip(
                    selected = settings.splitTunnelMode == mode,
                    onClick = { onSetSplitTunnelMode(mode) },
                    label = {
                        Text(
                            text = when (mode) {
                                SplitTunnelMode.DISABLED -> "All Apps"
                                SplitTunnelMode.BYPASS_SELECTED -> "Bypass"
                                SplitTunnelMode.ONLY_SELECTED -> "Only Selected"
                            },
                            fontSize = 12.sp
                        )
                    }
                )
            }
        }

        if (settings.splitTunnelMode != SplitTunnelMode.DISABLED) {
            OutlinedTextField(
                value = appQuery,
                onValueChange = { appQuery = it },
                placeholder = { Text("Filter installed apps…", fontSize = 13.sp) },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp)
            )

            LazyColumn(
                contentPadding = PaddingValues(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(visibleApps, key = { it.packageName }) { app ->
                    val checked = settings.splitTunnelPackages.contains(app.packageName)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(SpyColors.SlateSurface)
                            .border(1.dp, SpyColors.BorderSubtle, RoundedCornerShape(12.dp))
                            .clickable { onTogglePackage(app.packageName) }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = app.label,
                                color = SpyColors.TextPrimary,
                                fontSize = 14.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = app.packageName,
                                color = SpyColors.TextMuted,
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Checkbox(
                            checked = checked,
                            onCheckedChange = { onTogglePackage(app.packageName) },
                            colors = CheckboxDefaults.colors(checkedColor = SpyColors.CyberCyan)
                        )
                    }
                }
            }
        }
    }
}
