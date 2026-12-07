package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.VpnSettings
import com.example.ui.theme.EmeraldBorder
import com.example.ui.theme.EmeraldDeepContainer
import com.example.ui.theme.EmeraldMint
import com.example.ui.theme.EmeraldOnPrimary
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.EmeraldSurface
import com.example.ui.theme.EmeraldSurfaceElevated
import com.example.ui.theme.EmeraldSurfaceHigh
import com.example.ui.theme.EmeraldTextPrimary
import com.example.ui.theme.EmeraldTextSecondary
import com.example.ui.theme.EmeraldVoid
import com.example.ui.theme.JetBrainsMonoFontFamily

@Composable
fun SettingsScreen(
    settings: VpnSettings,
    onUpdateSettings: ((VpnSettings) -> VpnSettings) -> Unit,
    onOpenLogs: () -> Unit,
    onSavedFeedback: () -> Unit,
    onBack: () -> Unit
) {
    var dnsPrimary by remember(settings.dnsPrimary) { mutableStateOf(settings.dnsPrimary) }
    var dnsSecondary by remember(settings.dnsSecondary) { mutableStateOf(settings.dnsSecondary) }
    var mtuSlider by remember(settings.mtu) { mutableFloatStateOf(settings.mtu.toFloat()) }
    var upMbpsText by remember(settings.upSpeedMbps) { mutableStateOf(settings.upSpeedMbps.toString()) }
    var downMbpsText by remember(settings.downSpeedMbps) { mutableStateOf(settings.downSpeedMbps.toString()) }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = EmeraldPrimary,
        unfocusedBorderColor = EmeraldBorder,
        focusedLabelColor = EmeraldMint,
        unfocusedLabelColor = EmeraldTextSecondary,
        cursorColor = EmeraldPrimary,
        focusedTextColor = EmeraldTextPrimary,
        unfocusedTextColor = EmeraldTextPrimary
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(EmeraldVoid)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 10.dp)
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(EmeraldSurfaceElevated)
                    .testTag("settings_back")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back",
                    tint = EmeraldTextPrimary
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column {
                Text(
                    text = "Tunnel Settings",
                    style = MaterialTheme.typography.headlineSmall,
                    color = EmeraldTextPrimary
                )
                Text(
                    text = "UDP, Hysteria & VpnService routing preferences",
                    style = MaterialTheme.typography.bodyMedium,
                    color = EmeraldTextSecondary
                )
            }
        }

        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(vertical = 8.dp)
        ) {
            // DNS Configuration
            Surface(
                color = EmeraldSurface,
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, EmeraldBorder)
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.padding(14.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Dns, contentDescription = null, tint = EmeraldPrimary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Custom DNS Resolvers", style = MaterialTheme.typography.titleMedium)
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = dnsPrimary,
                            onValueChange = { dnsPrimary = it },
                            label = { Text("Primary DNS") },
                            singleLine = true,
                            colors = fieldColors,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = dnsSecondary,
                            onValueChange = { dnsSecondary = it },
                            label = { Text("Secondary DNS") },
                            singleLine = true,
                            colors = fieldColors,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // Bandwidth & MTU
            Surface(
                color = EmeraldSurface,
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, EmeraldBorder)
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.padding(14.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Speed, contentDescription = null, tint = EmeraldPrimary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Hysteria / UDP Congestion", style = MaterialTheme.typography.titleMedium)
                    }

                    Row(
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("TUN MTU Size", style = MaterialTheme.typography.bodyMedium, color = EmeraldTextSecondary)
                        Text(
                            text = "${mtuSlider.toInt()} bytes",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 12.sp,
                            color = EmeraldMint
                        )
                    }

                    Slider(
                        value = mtuSlider,
                        onValueChange = { mtuSlider = it },
                        valueRange = 1200f..1500f,
                        steps = 5,
                        colors = SliderDefaults.colors(
                            thumbColor = EmeraldPrimary,
                            activeTrackColor = EmeraldPrimary,
                            inactiveTrackColor = EmeraldSurfaceHigh
                        )
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = upMbpsText,
                            onValueChange = { upMbpsText = it.filter { c -> c.isDigit() } },
                            label = { Text("Up Cap (Mbps)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            colors = fieldColors,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = downMbpsText,
                            onValueChange = { downMbpsText = it.filter { c -> c.isDigit() } },
                            label = { Text("Down Cap (Mbps)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            colors = fieldColors,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // Toggles
            Surface(
                color = EmeraldSurface,
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, EmeraldBorder)
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    SettingsSwitchRow(
                        title = "Auto-Reconnect",
                        subtitle = "Keep tunnel alive on Wi-Fi/LTE handoff",
                        checked = settings.autoReconnect,
                        onCheckedChange = { checked ->
                            onUpdateSettings { it.copy(autoReconnect = checked) }
                        }
                    )
                    SettingsSwitchRow(
                        title = "UDP Port Hopping",
                        subtitle = "Rotate across configured ZIVPN port ranges",
                        checked = settings.portHoppingEnabled,
                        onCheckedChange = { checked ->
                            onUpdateSettings { it.copy(portHoppingEnabled = checked) }
                        }
                    )
                    SettingsSwitchRow(
                        title = "IPv6 Dual-Stack Routing",
                        subtitle = "Route ::/0 through TUN interface",
                        checked = settings.enableIpv6,
                        onCheckedChange = { checked ->
                            onUpdateSettings { it.copy(enableIpv6 = checked) }
                        }
                    )
                    SettingsSwitchRow(
                        title = "CPU WakeLock",
                        subtitle = "Prevent background UDP socket sleep",
                        checked = settings.wakeLockEnabled,
                        onCheckedChange = { checked ->
                            onUpdateSettings { it.copy(wakeLockEnabled = checked) }
                        }
                    )
                }
            }

            // Tunnel Console Viewer
            Surface(
                color = EmeraldSurfaceElevated,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, EmeraldBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .clickable(onClick = onOpenLogs)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(14.dp)
                ) {
                    Icon(Icons.Rounded.Terminal, contentDescription = null, tint = EmeraldMint)
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Inspect Live Tunnel Console", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "View VpnService, Hysteria config, and UDP events",
                            style = MaterialTheme.typography.bodyMedium,
                            fontSize = 12.sp,
                            color = EmeraldTextSecondary
                        )
                    }
                }
            }

            Button(
                onClick = {
                    val up = upMbpsText.toIntOrNull()?.coerceIn(1, 1000) ?: settings.upSpeedMbps
                    val down = downMbpsText.toIntOrNull()?.coerceIn(1, 1000) ?: settings.downSpeedMbps
                    onUpdateSettings {
                        it.copy(
                            dnsPrimary = dnsPrimary.ifBlank { "1.1.1.1" }.trim(),
                            dnsSecondary = dnsSecondary.ifBlank { "8.8.8.8" }.trim(),
                            mtu = mtuSlider.toInt(),
                            upSpeedMbps = up,
                            downSpeedMbps = down
                        )
                    }
                    onSavedFeedback()
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = EmeraldPrimary,
                    contentColor = EmeraldOnPrimary
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("save_settings_button")
            ) {
                Text("Save Settings", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 8.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.titleSmall, color = EmeraldTextPrimary)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                fontSize = 11.sp,
                color = EmeraldTextSecondary
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = EmeraldOnPrimary,
                checkedTrackColor = EmeraldPrimary,
                uncheckedThumbColor = EmeraldTextSecondary,
                uncheckedTrackColor = EmeraldDeepContainer
            )
        )
    }
}
