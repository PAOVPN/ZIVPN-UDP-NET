package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SettingsEthernet
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.TunnelProtocol
import com.example.data.ZiVpnServerNode
import com.example.ui.theme.CrimsonDisconnected
import com.example.ui.theme.EmeraldBorder
import com.example.ui.theme.EmeraldBorderBright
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ServerSelectorBottomSheet(
    servers: List<ZiVpnServerNode>,
    customNode: ZiVpnServerNode,
    selectedServerId: String,
    isUpdatingServers: Boolean,
    onSelectServer: (String) -> Unit,
    onSaveCustomNode: (ZiVpnServerNode) -> Unit,
    onDeleteServer: (String) -> Unit,
    onRefreshServers: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedTab by remember {
        mutableIntStateOf(if (selectedServerId == customNode.id) 1 else 0)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = EmeraldSurface,
        contentColor = EmeraldTextPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column {
                    Text(
                        text = "ZIVPN Server & Credentials",
                        style = MaterialTheme.typography.headlineSmall,
                        color = EmeraldTextPrimary
                    )
                    Text(
                        text = "Switch UDP/Hysteria nodes or enter custom tunnel auth",
                        style = MaterialTheme.typography.bodyMedium,
                        color = EmeraldTextSecondary
                    )
                }
                if (selectedTab == 0) {
                    TextButton(
                        onClick = onRefreshServers,
                        enabled = !isUpdatingServers
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Ping servers",
                            tint = EmeraldPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = if (isUpdatingServers) "Pinging…" else "Ping",
                            color = EmeraldPrimary
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            TabRow(
                selectedTabIndex = selectedTab,
                containerColor = EmeraldSurfaceElevated,
                contentColor = EmeraldPrimary,
                indicator = { tabPositions ->
                    if (selectedTab < tabPositions.size) {
                        TabRowDefaults.SecondaryIndicator(
                            modifier = Modifier.tabIndicatorOffset(tabPositions[selectedTab]),
                            color = EmeraldPrimary
                        )
                    }
                },
                modifier = Modifier.clip(RoundedCornerShape(12.dp))
            ) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text("Server Nodes (${servers.size})") },
                    selectedContentColor = EmeraldMint,
                    unselectedContentColor = EmeraldTextSecondary
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text("Custom ZIVPN UDP") },
                    selectedContentColor = EmeraldMint,
                    unselectedContentColor = EmeraldTextSecondary
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            if (selectedTab == 0) {
                LazyColumn(
                    contentPadding = PaddingValues(bottom = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.heightIn(max = 420.dp)
                ) {
                    items(servers, key = { it.id }) { node ->
                        val isSelected = node.id == selectedServerId
                        ServerListItem(
                            node = node,
                            isSelected = isSelected,
                            onSelect = {
                                onSelectServer(node.id)
                                onDismiss()
                            },
                            onDelete = if (node.isVip && node.isCustom) {
                                { onDeleteServer(node.id) }
                            } else null
                        )
                    }
                }
            } else {
                CustomZiVpnForm(
                    initialNode = customNode,
                    onSave = { updated ->
                        onSaveCustomNode(updated)
                        onDismiss()
                    }
                )
            }
        }
    }
}

@Composable
private fun ServerListItem(
    node: ZiVpnServerNode,
    isSelected: Boolean,
    onSelect: () -> Unit,
    onDelete: (() -> Unit)?
) {
    Surface(
        color = if (isSelected) EmeraldDeepContainer else EmeraldSurfaceElevated,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(
            width = if (isSelected) 1.5.dp else 1.dp,
            color = if (isSelected) EmeraldPrimary else EmeraldBorder
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onSelect)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(EmeraldSurfaceHigh)
            ) {
                Text(text = node.flagEmoji, fontSize = 22.sp)
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = node.name,
                        style = MaterialTheme.typography.titleSmall,
                        color = EmeraldTextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (node.isVip) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Surface(
                            color = VipGold.copy(alpha = 0.18f),
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = "VIP",
                                style = MaterialTheme.typography.labelSmall,
                                color = VipGold,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "${node.host}:${node.port}",
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 11.sp,
                    color = EmeraldTextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.width(8.dp))

            Column(horizontalAlignment = Alignment.End) {
                Surface(
                    color = EmeraldPrimary.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = node.protocol.badge,
                        style = MaterialTheme.typography.labelSmall,
                        color = EmeraldMint,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SignalBarsIndicator(strength = node.signalStrength)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (node.latencyMs > 0) "${node.latencyMs}ms" else "--",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 11.sp,
                        color = EmeraldTextSecondary
                    )
                }
            }

            if (onDelete != null) {
                IconButton(onClick = onDelete) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = "Delete VIP server",
                        tint = CrimsonDisconnected
                    )
                }
            } else if (isSelected) {
                Spacer(modifier = Modifier.width(6.dp))
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = "Selected server",
                    tint = EmeraldPrimary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
private fun CustomZiVpnForm(
    initialNode: ZiVpnServerNode,
    onSave: (ZiVpnServerNode) -> Unit
) {
    var name by remember { mutableStateOf(initialNode.name.ifBlank { "Custom ZIVPN UDP" }) }
    var host by remember { mutableStateOf(initialNode.host) }
    var portText by remember { mutableStateOf(initialNode.port.toString()) }
    var portRange by remember { mutableStateOf(initialNode.portRange) }
    var password by remember { mutableStateOf(initialNode.password) }
    var obfs by remember { mutableStateOf(initialNode.obfs.ifBlank { "zivpn" }) }
    var protocol by remember { mutableStateOf(initialNode.protocol) }
    var showPassword by remember { mutableStateOf(false) }
    var validationError by remember { mutableStateOf<String?>(null) }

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
            .fillMaxWidth()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TunnelProtocol.entries.forEach { item ->
                FilterChip(
                    selected = protocol == item,
                    onClick = { protocol = item },
                    label = { Text(item.displayName, fontSize = 12.sp) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = EmeraldDeepContainer,
                        selectedLabelColor = EmeraldMint,
                        containerColor = EmeraldSurfaceElevated,
                        labelColor = EmeraldTextSecondary
                    )
                )
            }
        }

        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            label = { Text("Profile Name") },
            singleLine = true,
            colors = fieldColors,
            modifier = Modifier.fillMaxWidth()
        )

        OutlinedTextField(
            value = host,
            onValueChange = {
                host = it
                validationError = null
            },
            label = { Text("Server IP / Domain") },
            placeholder = { Text("e.g. 103.xxx.xxx.xxx or sg.zivpn.net") },
            leadingIcon = { Icon(Icons.Rounded.Dns, contentDescription = null, tint = EmeraldMint) },
            singleLine = true,
            colors = fieldColors,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("custom_host_input")
        )

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(
                value = portText,
                onValueChange = { portText = it.filter { ch -> ch.isDigit() } },
                label = { Text("UDP Port") },
                placeholder = { Text("5667") },
                leadingIcon = {
                    Icon(Icons.Rounded.SettingsEthernet, contentDescription = null, tint = EmeraldMint)
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                colors = fieldColors,
                modifier = Modifier
                    .weight(1f)
                    .testTag("custom_port_input")
            )
            OutlinedTextField(
                value = portRange,
                onValueChange = { portRange = it },
                label = { Text("Port Hop Range") },
                placeholder = { Text("6000-19999") },
                singleLine = true,
                colors = fieldColors,
                modifier = Modifier.weight(1f)
            )
        }

        OutlinedTextField(
            value = password,
            onValueChange = { password = it },
            label = { Text("ZIVPN / Auth Password") },
            leadingIcon = { Icon(Icons.Rounded.Lock, contentDescription = null, tint = EmeraldMint) },
            trailingIcon = {
                IconButton(onClick = { showPassword = !showPassword }) {
                    Icon(
                        imageVector = if (showPassword) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                        contentDescription = if (showPassword) "Hide password" else "Show password",
                        tint = EmeraldTextSecondary
                    )
                }
            },
            visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
            singleLine = true,
            colors = fieldColors,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("custom_password_input")
        )

        OutlinedTextField(
            value = obfs,
            onValueChange = { obfs = it },
            label = { Text("Obfs Key / Salamander") },
            placeholder = { Text("zivpn") },
            leadingIcon = { Icon(Icons.Rounded.Key, contentDescription = null, tint = EmeraldMint) },
            singleLine = true,
            colors = fieldColors,
            modifier = Modifier.fillMaxWidth()
        )

        if (validationError != null) {
            Text(
                text = validationError!!,
                color = CrimsonDisconnected,
                style = MaterialTheme.typography.bodyMedium
            )
        }

        Spacer(modifier = Modifier.height(4.dp))

        Button(
            onClick = {
                val parsedPort = portText.toIntOrNull()
                if (host.isBlank()) {
                    validationError = "Server IP or Domain is required."
                    return@Button
                }
                if (parsedPort == null || parsedPort !in 1..65535) {
                    validationError = "Enter a valid UDP port (1–65535)."
                    return@Button
                }
                onSave(
                    initialNode.copy(
                        id = "custom_zivpn",
                        name = name.ifBlank { "Custom ZIVPN UDP" },
                        countryCode = "CUSTOM",
                        flagEmoji = "🛠️",
                        host = host.trim(),
                        port = parsedPort,
                        portRange = portRange.ifBlank { "6000-19999" }.trim(),
                        password = password.trim(),
                        obfs = obfs.ifBlank { "zivpn" }.trim(),
                        protocol = protocol,
                        isCustom = true
                    )
                )
            },
            colors = ButtonDefaults.buttonColors(
                containerColor = EmeraldPrimary,
                contentColor = EmeraldOnPrimary
            ),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
                .testTag("save_custom_node_button")
        ) {
            Text(
                text = "Save & Select Custom Node",
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
fun SignalBarsIndicator(strength: Int, modifier: Modifier = Modifier) {
    Row(
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        modifier = modifier
    ) {
        val heights = listOf(6.dp, 9.dp, 12.dp, 15.dp)
        heights.forEachIndexed { index, barHeight ->
            val active = index < strength.coerceIn(0, 4)
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .height(barHeight)
                    .clip(RoundedCornerShape(1.5.dp))
                    .background(if (active) EmeraldPrimary else EmeraldBorderBright.copy(alpha = 0.45f))
            )
        }
    }
}
