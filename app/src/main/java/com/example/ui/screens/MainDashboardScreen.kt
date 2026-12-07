package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.AnnouncementNotice
import com.example.data.TunnelStats
import com.example.data.VpnConnectionState
import com.example.data.ZiVpnServerNode
import com.example.ui.MainUiState
import com.example.ui.components.GlowingPowerButton
import com.example.ui.components.SignalBarsIndicator
import com.example.ui.theme.CrimsonDisconnected
import com.example.ui.theme.CyanTelemetry
import com.example.ui.theme.EmeraldBorder
import com.example.ui.theme.EmeraldDeepContainer
import com.example.ui.theme.EmeraldMint
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.EmeraldSurface
import com.example.ui.theme.EmeraldSurfaceElevated
import com.example.ui.theme.EmeraldSurfaceHigh
import com.example.ui.theme.EmeraldTextMuted
import com.example.ui.theme.EmeraldTextPrimary
import com.example.ui.theme.EmeraldTextSecondary
import com.example.ui.theme.EmeraldVoid
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.VipGold

@Composable
fun MainDashboardScreen(
    uiState: MainUiState,
    onOpenDrawer: () -> Unit,
    onUpdateServers: () -> Unit,
    onCycleAnnouncement: () -> Unit,
    onOpenServerSelector: () -> Unit,
    onRequestAdminUnlock: () -> Unit,
    onLockAdminMode: () -> Unit,
    onToggleConnection: () -> Unit,
    onOpenLogs: () -> Unit,
    modifier: Modifier = Modifier
) {
    val activeNotice = uiState.announcements.getOrElse(uiState.currentAnnouncementIndex) {
        uiState.announcements.first()
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF071E16),
                        EmeraldVoid,
                        Color(0xFF030A07)
                    )
                )
            )
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .widthIn(max = 600.dp)
                .align(Alignment.Center)
                .padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
            // 1. Top Header
            TopDashboardHeader(
                isUpdatingServers = uiState.isUpdatingServers,
                isAdminUnlocked = uiState.isAdminUnlocked,
                onOpenDrawer = onOpenDrawer,
                onUpdateServers = onUpdateServers,
                onRequestAdminUnlock = onRequestAdminUnlock,
                onLockAdminMode = onLockAdminMode
            )

            Spacer(modifier = Modifier.height(12.dp))

            // 2. Announcement / Promo Banner Bar
            AnnouncementBannerBar(
                notice = activeNotice,
                onClick = onCycleAnnouncement
            )

            Spacer(modifier = Modifier.height(14.dp))

            // 3. Server Node Selector Card
            ServerNodeSelectorCard(
                server = uiState.selectedServer,
                isAdminUnlocked = uiState.isAdminUnlocked,
                onClick = onOpenServerSelector
            )

            // 4. Center Hero Power Button + Status Badge
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(vertical = 12.dp)
                ) {
                    GlowingPowerButton(
                        connectionState = uiState.connectionState,
                        connectedDurationSec = uiState.stats.connectedDurationSec,
                        activeEngineLabel = uiState.stats.activeEngineLabel,
                        onClick = onToggleConnection
                    )

                    if (!uiState.connectionError.isNullOrBlank() &&
                        uiState.connectionState == VpnConnectionState.ERROR
                    ) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = uiState.connectionError,
                            style = MaterialTheme.typography.bodyMedium,
                            color = CrimsonDisconnected
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    // Subtle Quick Console Logs Chip
                    Surface(
                        color = EmeraldSurfaceElevated.copy(alpha = 0.7f),
                        shape = RoundedCornerShape(50),
                        border = BorderStroke(1.dp, EmeraldBorder),
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .clickable(onClick = onOpenLogs)
                            .testTag("open_logs_chip")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Terminal,
                                contentDescription = null,
                                tint = EmeraldTextSecondary,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Tunnel Logs (${uiState.logs.size})",
                                style = MaterialTheme.typography.labelSmall,
                                color = EmeraldTextSecondary
                            )
                        }
                    }
                }
            }

            // 5. Bottom Real-Time Stats Bar (Upload / Download / Latency)
            BottomTelemetryStatsBar(
                stats = uiState.stats,
                serverLatencyMs = uiState.selectedServer.latencyMs,
                isConnected = uiState.connectionState == VpnConnectionState.CONNECTED
            )
        }
    }
}

@Composable
private fun TopDashboardHeader(
    isUpdatingServers: Boolean,
    isAdminUnlocked: Boolean,
    onOpenDrawer: () -> Unit,
    onUpdateServers: () -> Unit,
    onRequestAdminUnlock: () -> Unit,
    onLockAdminMode: () -> Unit
) {
    val infiniteTransition = rememberInfiniteTransition(label = "refreshSpin")
    val spinAngle by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(900, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "spinAngle"
    )

    var titleTapCount by remember { mutableIntStateOf(0) }
    var lastTapMs by remember { mutableLongStateOf(0L) }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth()
    ) {
        IconButton(
            onClick = onOpenDrawer,
            modifier = Modifier
                .size(48.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(EmeraldSurfaceElevated)
                .testTag("drawer_menu_button")
        ) {
            Icon(
                imageVector = Icons.Rounded.Menu,
                contentDescription = "Open navigation menu",
                tint = EmeraldTextPrimary
            )
        }

        Spacer(modifier = Modifier.width(10.dp))

        Column(
            modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(10.dp))
                .clickable {
                    val now = System.currentTimeMillis()
                    titleTapCount = if (now - lastTapMs <= 1600L) titleTapCount + 1 else 1
                    lastTapMs = now
                    if (titleTapCount >= 5) {
                        titleTapCount = 0
                        onRequestAdminUnlock()
                    }
                }
                .padding(vertical = 2.dp)
                .testTag("app_title_admin_trigger")
        ) {
            Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.headlineSmall,
                color = EmeraldTextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = if (isAdminUnlocked) "ADMIN MODE UNLOCKED" else stringResource(R.string.app_subtitle),
                style = MaterialTheme.typography.labelSmall,
                color = if (isAdminUnlocked) VipGold else EmeraldPrimary,
                letterSpacing = 0.8.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        IconButton(
            onClick = {
                if (isAdminUnlocked) onLockAdminMode() else onRequestAdminUnlock()
            },
            modifier = Modifier
                .size(48.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(
                    if (isAdminUnlocked) VipGold.copy(alpha = 0.16f) else EmeraldSurfaceElevated
                )
                .testTag("admin_header_lock_button")
        ) {
            Icon(
                imageVector = if (isAdminUnlocked) Icons.Rounded.LockOpen else Icons.Rounded.Lock,
                contentDescription = if (isAdminUnlocked) "Lock Admin Mode" else "Admin / Custom Server",
                tint = if (isAdminUnlocked) VipGold else EmeraldTextSecondary,
                modifier = Modifier.size(20.dp)
            )
        }

        Spacer(modifier = Modifier.width(6.dp))

        Surface(
            color = EmeraldDeepContainer,
            shape = RoundedCornerShape(50),
            border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.55f)),
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .clickable(enabled = !isUpdatingServers, onClick = onUpdateServers)
                .testTag("update_servers_button")
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 11.dp, vertical = 9.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = null,
                    tint = EmeraldMint,
                    modifier = Modifier
                        .size(16.dp)
                        .rotate(if (isUpdatingServers) spinAngle else 0f)
                )
                Spacer(modifier = Modifier.width(5.dp))
                Text(
                    text = if (isUpdatingServers) "Updating…" else stringResource(R.string.update_servers),
                    style = MaterialTheme.typography.labelLarge,
                    fontSize = 11.sp,
                    color = EmeraldMint
                )
            }
        }
    }
}

@Composable
private fun AnnouncementBannerBar(
    notice: AnnouncementNotice,
    onClick: () -> Unit
) {
    Surface(
        color = EmeraldSurfaceElevated.copy(alpha = 0.9f),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, EmeraldBorder),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .testTag("announcement_banner")
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Campaign,
                contentDescription = "Announcement",
                tint = VipGold,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Surface(
                color = VipGold.copy(alpha = 0.16f),
                shape = RoundedCornerShape(6.dp)
            ) {
                Text(
                    text = notice.badge,
                    style = MaterialTheme.typography.labelSmall,
                    color = VipGold,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            AnimatedContent(
                targetState = notice.message,
                label = "noticeMessage",
                modifier = Modifier.weight(1f)
            ) { text ->
                Text(
                    text = text,
                    style = MaterialTheme.typography.bodyMedium,
                    fontSize = 12.sp,
                    color = EmeraldTextSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun ServerNodeSelectorCard(
    server: ZiVpnServerNode,
    isAdminUnlocked: Boolean,
    onClick: () -> Unit
) {
    Surface(
        color = EmeraldSurfaceElevated,
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, EmeraldBorder),
        tonalElevation = 4.dp,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
            .testTag("server_selector_card")
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(46.dp)
                    .clip(CircleShape)
                    .background(EmeraldSurfaceHigh)
            ) {
                Text(text = server.flagEmoji, fontSize = 24.sp)
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = server.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = EmeraldTextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Surface(
                        color = EmeraldPrimary.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.4f))
                    ) {
                        Text(
                            text = server.protocol.badge,
                            style = MaterialTheme.typography.labelSmall,
                            color = EmeraldMint,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Icon(
                        imageVector = if (isAdminUnlocked) Icons.Rounded.LockOpen else Icons.Rounded.Lock,
                        contentDescription = "Protected official server",
                        tint = VipGold,
                        modifier = Modifier.size(14.dp)
                    )
                }

                Spacer(modifier = Modifier.height(4.dp))

                Text(
                    text = if (isAdminUnlocked) {
                        "${server.host}:${server.port} • obfs=${server.obfs}"
                    } else {
                        "Protected Official Server • Encrypted ZIVPN UDP"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    fontSize = 11.sp,
                    color = if (isAdminUnlocked) EmeraldMint else EmeraldTextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.width(10.dp))

            SignalBarsIndicator(strength = server.signalStrength)

            Spacer(modifier = Modifier.width(6.dp))

            Icon(
                imageVector = Icons.Rounded.KeyboardArrowDown,
                contentDescription = "Switch server or enter custom credentials",
                tint = EmeraldMint,
                modifier = Modifier.size(24.dp)
            )
        }
    }
}

@Composable
private fun BottomTelemetryStatsBar(
    stats: TunnelStats,
    serverLatencyMs: Int,
    isConnected: Boolean
) {
    val displayedLatency = when {
        isConnected && stats.latencyMs > 0 -> "${stats.latencyMs} ms"
        serverLatencyMs > 0 -> "$serverLatencyMs ms"
        else -> "-- ms"
    }

    Surface(
        color = EmeraldSurface,
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, EmeraldBorder),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("bottom_stats_bar")
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 14.dp)
        ) {
            TelemetryStatItem(
                icon = Icons.Rounded.ArrowUpward,
                iconTint = EmeraldMint,
                label = stringResource(R.string.label_upload),
                value = formatSpeed(if (isConnected) stats.uploadBytesPerSec else 0L),
                subValue = formatBytes(if (isConnected) stats.totalUploadBytes else 0L),
                modifier = Modifier.weight(1f)
            )

            Box(
                modifier = Modifier
                    .width(1.dp)
                    .height(34.dp)
                    .background(EmeraldBorder)
            )

            TelemetryStatItem(
                icon = Icons.Rounded.ArrowDownward,
                iconTint = CyanTelemetry,
                label = stringResource(R.string.label_download),
                value = formatSpeed(if (isConnected) stats.downloadBytesPerSec else 0L),
                subValue = formatBytes(if (isConnected) stats.totalDownloadBytes else 0L),
                modifier = Modifier.weight(1f)
            )

            Box(
                modifier = Modifier
                    .width(1.dp)
                    .height(34.dp)
                    .background(EmeraldBorder)
            )

            TelemetryStatItem(
                icon = Icons.Rounded.Speed,
                iconTint = VipGold,
                label = stringResource(R.string.label_latency),
                value = displayedLatency,
                subValue = if (isConnected) "TUN ACTIVE" else "READY",
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun TelemetryStatItem(
    icon: ImageVector,
    iconTint: Color,
    label: String,
    value: String,
    subValue: String,
    modifier: Modifier = Modifier
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier.padding(horizontal = 4.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(13.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = EmeraldTextMuted
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = value,
            fontFamily = JetBrainsMonoFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 14.sp,
            color = EmeraldTextPrimary,
            maxLines = 1
        )
        Text(
            text = subValue,
            fontFamily = JetBrainsMonoFontFamily,
            fontSize = 10.sp,
            color = EmeraldTextSecondary,
            maxLines = 1
        )
    }
}

private fun formatSpeed(bytesPerSec: Long): String {
    val kb = bytesPerSec / 1024.0
    return when {
        bytesPerSec < 1024L -> "${bytesPerSec} B/s"
        kb < 1024.0 -> "%.1f KB/s".format(kb)
        else -> "%.2f MB/s".format(kb / 1024.0)
    }
}

private fun formatBytes(bytes: Long): String {
    val kb = bytes / 1024.0
    val mb = kb / 1024.0
    return when {
        bytes < 1024L -> "$bytes B"
        kb < 1024.0 -> "%.1f KB".format(kb)
        else -> "%.2f MB".format(mb)
    }
}
