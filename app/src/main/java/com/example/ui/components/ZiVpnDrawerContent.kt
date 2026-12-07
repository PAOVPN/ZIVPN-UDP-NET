package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AccountTree
import androidx.compose.material.icons.rounded.Autorenew
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.CyanTelemetry
import com.example.ui.theme.EmeraldBorder
import com.example.ui.theme.EmeraldDeepContainer
import com.example.ui.theme.EmeraldMint
import com.example.ui.theme.EmeraldOnPrimary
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
fun ZiVpnDrawerContent(
    deviceId: String,
    autoReconnect: Boolean,
    splitTunnelCount: Int,
    onImportVipConfig: () -> Unit,
    onCopyDeviceId: () -> Unit,
    onOpenSplitTunneling: () -> Unit,
    onOpenSettings: () -> Unit,
    onCheckUpdates: () -> Unit,
    onToggleAutoReconnect: (Boolean) -> Unit,
    onOpenTelegram: () -> Unit,
    onOpenFacebook: () -> Unit,
    modifier: Modifier = Modifier
) {
    ModalDrawerSheet(
        drawerContainerColor = EmeraldSurface,
        drawerContentColor = EmeraldTextPrimary,
        modifier = modifier.width(310.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding()
        ) {
            // Top Logo & Banner Header
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(168.dp)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_drawer_banner_1796627926226),
                    contentDescription = "ZIVPN network tunnel banner",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            brush = Brush.verticalGradient(
                                colors = listOf(
                                    EmeraldVoid.copy(alpha = 0.35f),
                                    EmeraldSurface.copy(alpha = 0.94f)
                                )
                            )
                        )
                )
                Column(
                    verticalArrangement = Arrangement.Bottom,
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .padding(horizontal = 18.dp, vertical = 14.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.5.dp, EmeraldPrimary.copy(alpha = 0.65f)),
                            modifier = Modifier.size(48.dp)
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.img_zivpn_icon_1796627924608),
                                contentDescription = "ZIVPN UDP NET Logo",
                                contentScale = ContentScale.Crop
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = stringResource(R.string.app_name),
                                style = MaterialTheme.typography.headlineSmall,
                                color = EmeraldTextPrimary
                            )
                            Text(
                                text = stringResource(R.string.app_subtitle),
                                style = MaterialTheme.typography.labelSmall,
                                color = EmeraldMint
                            )
                        }
                    }
                }
            }

            HorizontalDivider(color = EmeraldBorder)

            // Menu Items
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                DrawerActionRow(
                    icon = Icons.Rounded.FileDownload,
                    iconTint = VipGold,
                    title = stringResource(R.string.menu_import_vip),
                    subtitle = "JSON, zivpn://, hysteria:// or custom",
                    onClick = onImportVipConfig,
                    testTag = "drawer_import_vip"
                )

                // My Device ID card with Copy badge
                Surface(
                    color = EmeraldSurfaceElevated,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, EmeraldBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable(onClick = onCopyDeviceId)
                        .testTag("drawer_device_id")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 11.dp)
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(36.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(EmeraldDeepContainer)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Fingerprint,
                                contentDescription = null,
                                tint = EmeraldPrimary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.menu_device_id),
                                style = MaterialTheme.typography.titleSmall,
                                color = EmeraldTextPrimary
                            )
                            Text(
                                text = deviceId,
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 11.sp,
                                color = EmeraldMint,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Surface(
                            color = EmeraldPrimary.copy(alpha = 0.16f),
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.45f))
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ContentCopy,
                                    contentDescription = "Copy Device ID",
                                    tint = EmeraldMint,
                                    modifier = Modifier.size(12.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "COPY",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = EmeraldMint
                                )
                            }
                        }
                    }
                }

                DrawerActionRow(
                    icon = Icons.Rounded.AccountTree,
                    iconTint = CyanTelemetry,
                    title = stringResource(R.string.menu_split_tunneling),
                    subtitle = if (splitTunnelCount > 0) {
                        "$splitTunnelCount apps configured"
                    } else {
                        "Route or bypass specific apps"
                    },
                    onClick = onOpenSplitTunneling,
                    testTag = "drawer_split_tunneling"
                )

                DrawerActionRow(
                    icon = Icons.Rounded.Settings,
                    iconTint = EmeraldMint,
                    title = stringResource(R.string.menu_settings),
                    subtitle = "DNS, MTU, UDP buffer & logs",
                    onClick = onOpenSettings,
                    testTag = "drawer_settings"
                )

                DrawerActionRow(
                    icon = Icons.Rounded.SystemUpdate,
                    iconTint = EmeraldPrimary,
                    title = stringResource(R.string.menu_check_updates),
                    subtitle = "Core engine & app release check",
                    onClick = onCheckUpdates,
                    testTag = "drawer_check_updates"
                )

                // Auto-Reconnect Toggle Switch
                Surface(
                    color = EmeraldSurfaceElevated.copy(alpha = 0.7f),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, EmeraldBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onToggleAutoReconnect(!autoReconnect) }
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(36.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(EmeraldSurfaceHigh)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Autorenew,
                                contentDescription = null,
                                tint = EmeraldPrimary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.menu_auto_reconnect),
                                style = MaterialTheme.typography.titleSmall,
                                color = EmeraldTextPrimary
                            )
                            Text(
                                text = "Restore tunnel on network switch",
                                style = MaterialTheme.typography.bodyMedium,
                                fontSize = 11.sp,
                                color = EmeraldTextSecondary
                            )
                        }
                        Switch(
                            checked = autoReconnect,
                            onCheckedChange = onToggleAutoReconnect,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = EmeraldOnPrimary,
                                checkedTrackColor = EmeraldPrimary,
                                uncheckedThumbColor = EmeraldTextSecondary,
                                uncheckedTrackColor = EmeraldSurfaceHigh
                            ),
                            modifier = Modifier.testTag("auto_reconnect_switch")
                        )
                    }
                }
            }

            // Bottom Community & Support + Version
            HorizontalDivider(color = EmeraldBorder)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                Text(
                    text = stringResource(R.string.community_support).uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = EmeraldTextMuted
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    CommunityLinkChip(
                        icon = Icons.AutoMirrored.Rounded.Send,
                        label = "Telegram",
                        accent = CyanTelemetry,
                        onClick = onOpenTelegram,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("community_telegram_button")
                    )
                    CommunityLinkChip(
                        icon = Icons.Rounded.Public,
                        label = "Facebook",
                        accent = EmeraldMint,
                        onClick = onOpenFacebook,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("community_facebook_button")
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "ZIVPN UDP NET",
                        style = MaterialTheme.typography.labelSmall,
                        color = EmeraldTextMuted
                    )
                    Text(
                        text = "Version 2.4.0 (Build 240)",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 10.sp,
                        color = EmeraldTextSecondary
                    )
                }
            }
        }
    }
}

@Composable
private fun DrawerActionRow(
    icon: ImageVector,
    iconTint: Color,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    testTag: String
) {
    Surface(
        color = Color.Transparent,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(EmeraldSurfaceElevated)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = EmeraldTextPrimary
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    fontSize = 11.sp,
                    color = EmeraldTextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun CommunityLinkChip(
    icon: ImageVector,
    label: String,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = EmeraldSurfaceElevated,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, EmeraldBorder),
        modifier = modifier
            .height(44.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier.padding(horizontal = 10.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(accent.copy(alpha = 0.16f))
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = accent,
                    modifier = Modifier.size(13.dp)
                )
            }
            Spacer(modifier = Modifier.width(7.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontSize = 12.sp,
                color = EmeraldTextPrimary,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}
