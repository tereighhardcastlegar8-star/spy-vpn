package com.spyvpn.android.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.spyvpn.android.R
import com.spyvpn.android.model.ConnectionState
import com.spyvpn.android.model.ProxyProfile
import com.spyvpn.android.model.VpnRuntimeStatus
import com.spyvpn.android.ui.components.LatencyBadge
import com.spyvpn.android.ui.components.ProtocolBadge
import com.spyvpn.android.ui.components.SpyShieldButton
import com.spyvpn.android.ui.theme.SpyColors
import com.spyvpn.android.util.FormatUtils
import kotlinx.coroutines.delay

@Composable
fun HomeScreen(
    status: VpnRuntimeStatus,
    selectedProfile: ProxyProfile?,
    routingMode: com.spyvpn.android.model.RoutingMode,
    uiStrings: com.spyvpn.android.util.UiStrings,
    onToggleRoutingMode: () -> Unit,
    onToggleConnection: () -> Unit,
    onOpenNodes: () -> Unit,
    onImportClipboard: () -> Unit,
    onScanQr: () -> Unit,
    onPingSelected: () -> Unit,
    onSelectFastest: () -> Unit
) {
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(status.state) {
        while (status.state == ConnectionState.CONNECTED || status.state == ConnectionState.RECONNECTING) {
            nowMs = System.currentTimeMillis()
            delay(1000L)
        }
    }

    val statusText = when (status.state) {
        ConnectionState.DISCONNECTED -> uiStrings.disconnected
        ConnectionState.CONNECTING -> uiStrings.connecting
        ConnectionState.CONNECTED -> uiStrings.connected
        ConnectionState.RECONNECTING -> uiStrings.reconnecting
        ConnectionState.DISCONNECTING -> uiStrings.disconnecting
    }

    val statusColor = when (status.state) {
        ConnectionState.CONNECTED -> SpyColors.ShieldEmerald
        ConnectionState.CONNECTING, ConnectionState.RECONNECTING -> SpyColors.AlertAmber
        ConnectionState.DISCONNECTING -> SpyColors.DangerRed
        ConnectionState.DISCONNECTED -> SpyColors.TextMuted
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(SpyColors.ObsidianBg)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Top Brand & Network Pill
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "SPY VPN",
                    color = SpyColors.CyberCyan,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 2.sp
                )
                Text(
                    text = "STEALTH TUNNEL CORE",
                    color = SpyColors.TextMuted,
                    fontSize = 10.sp,
                    letterSpacing = 1.4.sp
                )
            }
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(20.dp))
                    .background(SpyColors.SlateSurface)
                    .border(1.dp, SpyColors.BorderSubtle, RoundedCornerShape(20.dp))
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.Wifi,
                    contentDescription = null,
                    tint = SpyColors.CyberCyan,
                    modifier = Modifier.size(14.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = status.networkType,
                    color = SpyColors.TextPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }

        Spacer(modifier = Modifier.height(22.dp))

        // Animated Shield Button
        SpyShieldButton(
            state = status.state,
            onClick = onToggleConnection
        )

        Spacer(modifier = Modifier.height(10.dp))

        Text(
            text = statusText,
            color = statusColor,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold
        )

        if (status.state == ConnectionState.CONNECTED && status.traffic.connectedSinceMs > 0L) {
            Text(
                text = FormatUtils.formatDuration(nowMs - status.traffic.connectedSinceMs),
                color = SpyColors.TextMuted,
                fontSize = 13.sp,
                modifier = Modifier.padding(top = 2.dp)
            )
        }

        status.lastError?.let { err ->
            val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(SpyColors.DangerRed.copy(alpha = 0.14f))
                    .border(1.dp, SpyColors.DangerRed.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
                    .clickable {
                        clipboard.setText(androidx.compose.ui.text.AnnotatedString(err))
                    }
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Text(
                    text = "$err (Tap to copy)",
                    color = SpyColors.DangerRed,
                    fontSize = 12.sp
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // One-Tap Mode Toggle (Social Apps Only <-> Full VPN)
        val isSocialOnly = routingMode == com.spyvpn.android.model.RoutingMode.SOCIAL_ONLY
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(SpyColors.CardElevated)
                .border(
                    1.dp,
                    if (isSocialOnly) SpyColors.CyberCyan.copy(alpha = 0.6f) else SpyColors.ShieldEmerald.copy(alpha = 0.6f),
                    RoundedCornerShape(16.dp)
                )
                .clickable(onClick = onToggleRoutingMode)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                Text(
                    text = if (isSocialOnly) uiStrings.socialModeTitle else uiStrings.fullModeTitle,
                    color = if (isSocialOnly) SpyColors.CyberCyan else SpyColors.ShieldEmerald,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = if (isSocialOnly) uiStrings.socialModeSub else uiStrings.fullModeSub,
                    color = SpyColors.TextMuted,
                    fontSize = 11.sp,
                    maxLines = 2
                )
            }
            androidx.compose.material3.Switch(
                checked = !isSocialOnly,
                onCheckedChange = { onToggleRoutingMode() },
                colors = androidx.compose.material3.SwitchDefaults.colors(
                    checkedThumbColor = SpyColors.ObsidianBg,
                    checkedTrackColor = SpyColors.ShieldEmerald,
                    uncheckedThumbColor = SpyColors.ObsidianBg,
                    uncheckedTrackColor = SpyColors.CyberCyan
                )
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Active Node Card
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(SpyColors.SlateSurface)
                .border(1.dp, SpyColors.BorderSubtle, RoundedCornerShape(16.dp))
                .clickable(onClick = onOpenNodes)
                .padding(16.dp)
        ) {
            if (selectedProfile != null) {
                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ProtocolBadge(selectedProfile.protocol)
                            LatencyBadge(selectedProfile.latencyMs)
                        }
                        Row {
                            IconButton(onClick = onPingSelected, modifier = Modifier.size(32.dp)) {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = "Ping",
                                    tint = SpyColors.CyberCyan,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            IconButton(onClick = onOpenNodes, modifier = Modifier.size(32.dp)) {
                                Icon(
                                    imageVector = Icons.Rounded.SwapHoriz,
                                    contentDescription = "Switch Node",
                                    tint = SpyColors.TextMuted,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = selectedProfile.name,
                        color = SpyColors.TextPrimary,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = selectedProfile.endpointSummary,
                        color = SpyColors.TextMuted,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            } else {
                Text(
                    text = uiStrings.noNodeSelected,
                    color = SpyColors.TextMuted,
                    fontSize = 13.sp
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Live Telemetry Grid
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            TelemetryCard(
                title = uiStrings.download,
                value = FormatUtils.formatSpeed(status.traffic.rxSpeedBytesPerSec),
                subtitle = "${uiStrings.total}: ${FormatUtils.formatBytes(status.traffic.totalRxBytes)}",
                icon = Icons.Rounded.ArrowDownward,
                accent = SpyColors.ShieldEmerald,
                modifier = Modifier.weight(1f)
            )
            TelemetryCard(
                title = uiStrings.upload,
                value = FormatUtils.formatSpeed(status.traffic.txSpeedBytesPerSec),
                subtitle = "${uiStrings.total}: ${FormatUtils.formatBytes(status.traffic.totalTxBytes)}",
                icon = Icons.Rounded.ArrowUpward,
                accent = SpyColors.CyberCyan,
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Quick Actions Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            QuickActionTile(
                label = uiStrings.importClipboard,
                icon = Icons.Rounded.ContentPaste,
                onClick = onImportClipboard,
                modifier = Modifier.weight(1f)
            )
            QuickActionTile(
                label = uiStrings.scanQr,
                icon = Icons.Rounded.QrCodeScanner,
                onClick = onScanQr,
                modifier = Modifier.weight(1f)
            )
            QuickActionTile(
                label = uiStrings.fastestServer,
                icon = Icons.Rounded.Refresh,
                onClick = onSelectFastest,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun TelemetryCard(
    title: String,
    value: String,
    subtitle: String,
    icon: ImageVector,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(SpyColors.SlateSurface)
            .border(1.dp, SpyColors.BorderSubtle, RoundedCornerShape(14.dp))
            .padding(14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = title,
                color = SpyColors.TextMuted,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = value,
            color = SpyColors.TextPrimary,
            fontSize = 17.sp,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = subtitle,
            color = SpyColors.TextMuted,
            fontSize = 11.sp
        )
    }
}

@Composable
private fun QuickActionTile(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(SpyColors.CardElevated)
            .border(1.dp, SpyColors.BorderSubtle, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = SpyColors.CyberCyan,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = label,
            color = SpyColors.TextPrimary,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
