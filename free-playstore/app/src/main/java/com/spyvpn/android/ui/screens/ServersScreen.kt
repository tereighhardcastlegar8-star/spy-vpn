package com.spyvpn.android.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Sort
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.spyvpn.android.model.ProxyProfile
import com.spyvpn.android.model.Subscription
import com.spyvpn.android.ui.components.LatencyBadge
import com.spyvpn.android.ui.components.ProtocolBadge
import com.spyvpn.android.ui.components.QrCodeDialog
import com.spyvpn.android.ui.theme.SpyColors
import com.spyvpn.android.util.FormatUtils

@Composable
fun ServersScreen(
    profiles: List<ProxyProfile>,
    subscriptions: List<Subscription>,
    selectedProfileId: String?,
    isPinging: Boolean,
    isSyncingSubs: Boolean,
    onSelectProfile: (String) -> Unit,
    onToggleFavorite: (String) -> Unit,
    onDeleteProfile: (String) -> Unit,
    onPingAll: () -> Unit,
    onSortByLatency: () -> Unit,
    onRefreshSubs: () -> Unit,
    onDeleteSubscription: (String) -> Unit,
    onImportText: (String) -> Unit,
    onAddSubscription: (String, String) -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var showAddDialog by remember { mutableStateOf(false) }
    var qrProfile by remember { mutableStateOf<ProxyProfile?>(null) }

    val filtered = remember(profiles, searchQuery) {
        if (searchQuery.isBlank()) profiles
        else profiles.filter {
            it.name.contains(searchQuery, ignoreCase = true) ||
                it.address.contains(searchQuery, ignoreCase = true) ||
                it.protocol.displayName.contains(searchQuery, ignoreCase = true)
        }
    }

    Scaffold(
        containerColor = SpyColors.ObsidianBg,
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showAddDialog = true },
                containerColor = SpyColors.CyberCyan,
                contentColor = SpyColors.ObsidianBg
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "Add Node or Sub")
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp)
        ) {
            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Nodes & Subscriptions (${profiles.size})",
                    color = SpyColors.TextPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
                Row {
                    IconButton(onClick = onRefreshSubs, enabled = !isSyncingSubs) {
                        if (isSyncingSubs) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = SpyColors.CyberCyan
                            )
                        } else {
                            Icon(Icons.Rounded.Sync, contentDescription = "Sync Subs", tint = SpyColors.CyberCyan)
                        }
                    }
                    IconButton(onClick = onPingAll, enabled = !isPinging) {
                        if (isPinging) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = SpyColors.ShieldEmerald
                            )
                        } else {
                            Icon(Icons.Rounded.Speed, contentDescription = "Ping All", tint = SpyColors.ShieldEmerald)
                        }
                    }
                    IconButton(onClick = onSortByLatency) {
                        Icon(Icons.AutoMirrored.Rounded.Sort, contentDescription = "Sort", tint = SpyColors.TextMuted)
                    }
                }
            }

            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search nodes, host, protocol…", fontSize = 13.sp) },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp)
            )

            LazyColumn(
                contentPadding = PaddingValues(bottom = 84.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (subscriptions.isNotEmpty()) {
                    items(subscriptions, key = { "sub_${it.id}" }) { sub ->
                        SubscriptionCard(
                            subscription = sub,
                            onDelete = { onDeleteSubscription(sub.id) }
                        )
                    }
                }

                items(filtered, key = { it.id }) { profile ->
                    NodeCard(
                        profile = profile,
                        isSelected = profile.id == selectedProfileId,
                        onSelect = { onSelectProfile(profile.id) },
                        onToggleFavorite = { onToggleFavorite(profile.id) },
                        onShowQr = { qrProfile = profile },
                        onDelete = { onDeleteProfile(profile.id) }
                    )
                }
            }
        }
    }

    if (showAddDialog) {
        AddNodeOrSubDialog(
            onDismiss = { showAddDialog = false },
            onAddUriOrPayload = { text ->
                onImportText(text)
                showAddDialog = false
            },
            onAddSubscription = { name, url ->
                onAddSubscription(name, url)
                showAddDialog = false
            }
        )
    }

    qrProfile?.let { profile ->
        QrCodeDialog(
            title = profile.name,
            content = profile.rawUri,
            onDismiss = { qrProfile = null }
        )
    }
}

@Composable
private fun SubscriptionCard(
    subscription: Subscription,
    onDelete: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(SpyColors.CardElevated)
            .border(1.dp, SpyColors.CyberCyan.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
            .padding(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = subscription.name,
                    color = SpyColors.TextPrimary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp
                )
                Text(
                    text = "${subscription.profileCount} nodes • Exp: ${FormatUtils.formatExpiryDate(subscription.expireTimestampSec)}",
                    color = SpyColors.TextMuted,
                    fontSize = 11.sp
                )
            }
            IconButton(onClick = onDelete, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete Sub", tint = SpyColors.DangerRed)
            }
        }
        if (subscription.hasTrafficLimit) {
            Spacer(modifier = Modifier.height(8.dp))
            val progress = (subscription.usedBytes.toFloat() / subscription.totalBytes.toFloat()).coerceIn(0f, 1f)
            LinearProgressIndicator(
                progress = { progress },
                color = SpyColors.CyberCyan,
                trackColor = SpyColors.SlateSurface,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(4.dp))
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "${FormatUtils.formatBytes(subscription.usedBytes)} / ${FormatUtils.formatBytes(subscription.totalBytes)}",
                color = SpyColors.TextMuted,
                fontSize = 11.sp
            )
        }
    }
}

@Composable
private fun NodeCard(
    profile: ProxyProfile,
    isSelected: Boolean,
    onSelect: () -> Unit,
    onToggleFavorite: () -> Unit,
    onShowQr: () -> Unit,
    onDelete: () -> Unit
) {
    val borderColor = if (isSelected) SpyColors.CyberCyan else SpyColors.BorderSubtle
    val bgColor = if (isSelected) SpyColors.CardElevated else SpyColors.SlateSurface

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(bgColor)
            .border(if (isSelected) 1.5.dp else 1.dp, borderColor, RoundedCornerShape(14.dp))
            .clickable(onClick = onSelect)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ProtocolBadge(profile.protocol)
                LatencyBadge(profile.latencyMs)
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = profile.name,
                color = SpyColors.TextPrimary,
                fontWeight = FontWeight.SemiBold,
                fontSize = 14.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = profile.endpointSummary,
                color = SpyColors.TextMuted,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onToggleFavorite, modifier = Modifier.size(34.dp)) {
                Icon(
                    imageVector = if (profile.isFavorite) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                    contentDescription = "Favorite",
                    tint = if (profile.isFavorite) SpyColors.AlertAmber else SpyColors.TextMuted,
                    modifier = Modifier.size(18.dp)
                )
            }
            IconButton(onClick = onShowQr, modifier = Modifier.size(34.dp)) {
                Icon(
                    imageVector = Icons.Rounded.QrCode2,
                    contentDescription = "QR",
                    tint = SpyColors.TextMuted,
                    modifier = Modifier.size(18.dp)
                )
            }
            IconButton(onClick = onDelete, modifier = Modifier.size(34.dp)) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = "Delete",
                    tint = SpyColors.DangerRed.copy(alpha = 0.85f),
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun AddNodeOrSubDialog(
    onDismiss: () -> Unit,
    onAddUriOrPayload: (String) -> Unit,
    onAddSubscription: (String, String) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var input by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SpyColors.SlateSurface,
        title = { Text("Import Node or Subscription", color = SpyColors.TextPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Subscription Name (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    label = { Text("https:// sub URL or vless:// / vmess:// / trojan://") },
                    minLines = 3,
                    maxLines = 6,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val trimmed = input.trim()
                    if (trimmed.startsWith("http://", true) || trimmed.startsWith("https://", true)) {
                        onAddSubscription(name, trimmed)
                    } else {
                        onAddUriOrPayload(trimmed)
                    }
                }
            ) {
                Text("Import", color = SpyColors.CyberCyan)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = SpyColors.TextMuted)
            }
        }
    )
}
