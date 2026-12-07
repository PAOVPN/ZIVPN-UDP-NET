package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.ZiVpnServerNode
import com.example.ui.theme.CrimsonDisconnected
import com.example.ui.theme.CyanTelemetry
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
    selectedServerId: String,
    isUpdatingServers: Boolean,
    isAdminUnlocked: Boolean,
    configVersion: Int,
    currentNotice: String?,
    initialTab: Int = 0,
    onSelectServer: (String) -> Unit,
    onRefreshServers: () -> Unit,
    onRequestAdminUnlock: () -> Unit,
    onLockAdminMode: () -> Unit,
    onSaveAdminServer: (
        editingId: String?,
        name: String,
        flagEmoji: String,
        host: String,
        port: Int,
        portRange: String,
        password: String,
        obfs: String
    ) -> Boolean,
    onDeleteAdminServer: (String) -> Unit,
    onExportManifestJson: (versionOverride: Int?, noticeOverride: String?) -> String?,
    onNotifyMessage: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedTab by remember(initialTab, isAdminUnlocked) {
        mutableIntStateOf(if (isAdminUnlocked && initialTab == 1) 1 else 0)
    }

    LaunchedEffect(isAdminUnlocked) {
        if (!isAdminUnlocked && selectedTab == 1) {
            selectedTab = 0
        }
    }

    // Admin Editor Form State (reset whenever admin locks)
    var editingServerId by remember(isAdminUnlocked) { mutableStateOf<String?>(null) }
    var serverName by remember(isAdminUnlocked) { mutableStateOf("") }
    var serverFlag by remember(isAdminUnlocked) { mutableStateOf("🇸🇬") }
    var serverHost by remember(isAdminUnlocked) { mutableStateOf("") }
    var serverPort by remember(isAdminUnlocked) { mutableStateOf("5667") }
    var serverPortRange by remember(isAdminUnlocked) { mutableStateOf("6000-19999") }
    var serverPassword by remember(isAdminUnlocked) { mutableStateOf("") }
    var serverObfs by remember(isAdminUnlocked) { mutableStateOf("zivpn") }

    fun populateFormForEdit(node: ZiVpnServerNode) {
        editingServerId = node.id
        serverName = node.name
        serverFlag = node.flagEmoji
        serverHost = node.host
        serverPort = node.port.toString()
        serverPortRange = node.portRange
        serverPassword = node.password
        serverObfs = node.obfs
        selectedTab = 1
    }

    fun clearForm() {
        editingServerId = null
        serverName = ""
        serverFlag = "🇸🇬"
        serverHost = ""
        serverPort = "5667"
        serverPortRange = "6000-19999"
        serverPassword = ""
        serverObfs = "zivpn"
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
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isAdminUnlocked) "Server Manager (Admin)" else "Official Server Nodes",
                        style = MaterialTheme.typography.headlineSmall,
                        color = EmeraldTextPrimary
                    )
                    Text(
                        text = if (isAdminUnlocked) {
                            "Admin Mode active • Edit nodes & export config.json"
                        } else {
                            "Protected ZIVPN UDP servers • Select a node"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (isAdminUnlocked) VipGold else EmeraldTextSecondary
                    )
                }
                TextButton(
                    onClick = onRefreshServers,
                    enabled = !isUpdatingServers,
                    modifier = Modifier.testTag("sheet_refresh_servers_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = "Update servers",
                        tint = EmeraldPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = if (isUpdatingServers) "Updating…" else "Sync",
                        color = EmeraldPrimary
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            PrimaryTabRow(
                selectedTabIndex = selectedTab,
                containerColor = EmeraldSurfaceElevated,
                contentColor = EmeraldPrimary,
                indicator = {
                    TabRowDefaults.PrimaryIndicator(
                        modifier = Modifier.tabIndicatorOffset(selectedTab),
                        color = if (selectedTab == 1) VipGold else EmeraldPrimary
                    )
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
            ) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = {
                        Text(
                            text = "Official Servers",
                            fontWeight = FontWeight.SemiBold,
                            color = if (selectedTab == 0) EmeraldMint else EmeraldTextSecondary
                        )
                    },
                    modifier = Modifier.testTag("tab_official_servers")
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = {
                        if (isAdminUnlocked) {
                            selectedTab = 1
                        } else {
                            onRequestAdminUnlock()
                        }
                    },
                    text = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = if (isAdminUnlocked) Icons.Rounded.LockOpen else Icons.Rounded.Lock,
                                contentDescription = null,
                                tint = if (isAdminUnlocked) VipGold else EmeraldTextSecondary,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = "Admin / Custom",
                                fontWeight = FontWeight.SemiBold,
                                color = if (selectedTab == 1) VipGold else EmeraldTextSecondary
                            )
                        }
                    },
                    modifier = Modifier.testTag("tab_admin_custom_server")
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            if (selectedTab == 0 || !isAdminUnlocked) {
                LazyColumn(
                    contentPadding = PaddingValues(bottom = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.heightIn(max = 440.dp)
                ) {
                    items(servers, key = { it.id }) { node ->
                        val isSelected = node.id == selectedServerId
                        ServerListItem(
                            node = node,
                            isSelected = isSelected,
                            isAdminUnlocked = isAdminUnlocked,
                            onSelect = {
                                onSelectServer(node.id)
                                onDismiss()
                            },
                            onEdit = { populateFormForEdit(node) },
                            onDelete = { onDeleteAdminServer(node.id) }
                        )
                    }
                }
            } else {
                AdminCustomServerEditor(
                    editingServerId = editingServerId,
                    name = serverName,
                    onNameChange = { serverName = it },
                    flagEmoji = serverFlag,
                    onFlagChange = { serverFlag = it },
                    host = serverHost,
                    onHostChange = { serverHost = it },
                    port = serverPort,
                    onPortChange = { serverPort = it },
                    portRange = serverPortRange,
                    onPortRangeChange = { serverPortRange = it },
                    password = serverPassword,
                    onPasswordChange = { serverPassword = it },
                    obfs = serverObfs,
                    onObfsChange = { serverObfs = it },
                    configVersion = configVersion,
                    currentNotice = currentNotice,
                    onSaveServer = {
                        val parsedPort = serverPort.trim().toIntOrNull() ?: 0
                        val saved = onSaveAdminServer(
                            editingServerId,
                            serverName,
                            serverFlag,
                            serverHost,
                            parsedPort,
                            serverPortRange,
                            serverPassword,
                            serverObfs
                        )
                        if (saved) {
                            clearForm()
                            selectedTab = 0
                        }
                    },
                    onClearForm = { clearForm() },
                    onLockAdminMode = {
                        clearForm()
                        selectedTab = 0
                        onLockAdminMode()
                    },
                    onExportManifestJson = onExportManifestJson,
                    onNotifyMessage = onNotifyMessage
                )
            }
        }
    }
}

@Composable
private fun ServerListItem(
    node: ZiVpnServerNode,
    isSelected: Boolean,
    isAdminUnlocked: Boolean,
    onSelect: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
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
            .testTag("server_node_item_${node.id}")
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp)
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
                Text(
                    text = node.name,
                    style = MaterialTheme.typography.titleSmall,
                    color = EmeraldTextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(3.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = if (isAdminUnlocked) Icons.Rounded.LockOpen else Icons.Rounded.Lock,
                        contentDescription = "Protected official server",
                        tint = VipGold,
                        modifier = Modifier.size(13.dp)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = if (isAdminUnlocked) {
                            "${node.host}:${node.port} • ${node.obfs}"
                        } else {
                            "Official Protected Server"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        fontSize = 11.sp,
                        fontFamily = if (isAdminUnlocked) JetBrainsMonoFontFamily else MaterialTheme.typography.bodyMedium.fontFamily,
                        color = if (isAdminUnlocked) EmeraldMint else EmeraldTextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (isAdminUnlocked) {
                IconButton(
                    onClick = onEdit,
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Edit,
                        contentDescription = "Edit server",
                        tint = EmeraldMint,
                        modifier = Modifier.size(18.dp)
                    )
                }
                if (node.isCustom) {
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Delete,
                            contentDescription = "Delete custom server",
                            tint = CrimsonDisconnected,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.width(6.dp))

            SignalBarsIndicator(strength = node.signalStrength)

            if (isSelected) {
                Spacer(modifier = Modifier.width(8.dp))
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
private fun AdminCustomServerEditor(
    editingServerId: String?,
    name: String,
    onNameChange: (String) -> Unit,
    flagEmoji: String,
    onFlagChange: (String) -> Unit,
    host: String,
    onHostChange: (String) -> Unit,
    port: String,
    onPortChange: (String) -> Unit,
    portRange: String,
    onPortRangeChange: (String) -> Unit,
    password: String,
    onPasswordChange: (String) -> Unit,
    obfs: String,
    onObfsChange: (String) -> Unit,
    configVersion: Int,
    currentNotice: String?,
    onSaveServer: () -> Unit,
    onClearForm: () -> Unit,
    onLockAdminMode: () -> Unit,
    onExportManifestJson: (versionOverride: Int?, noticeOverride: String?) -> String?,
    onNotifyMessage: (String) -> Unit
) {
    val clipboard = LocalClipboardManager.current
    var exportVersion by remember(configVersion) { mutableStateOf(configVersion.toString()) }
    var exportNotice by remember(currentNotice) { mutableStateOf(currentNotice.orEmpty()) }
    var showJsonPreview by remember { mutableStateOf(false) }
    val presetFlags = listOf("🇸🇬", "🇹🇭", "🇯🇵", "🇲🇾", "🇺🇸", "🇩🇪", "🇮🇩", "⚡")

    Column(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 480.dp)
            .verticalScroll(rememberScrollState())
            .padding(bottom = 8.dp)
    ) {
        // Admin Status + Lock Admin Mode Button
        Surface(
            color = VipGold.copy(alpha = 0.12f),
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, VipGold.copy(alpha = 0.4f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.LockOpen,
                        contentDescription = null,
                        tint = VipGold,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (editingServerId != null) "Editing Server" else "Admin Mode Unlocked",
                        style = MaterialTheme.typography.titleSmall,
                        color = VipGold
                    )
                }
                OutlinedButton(
                    onClick = onLockAdminMode,
                    border = BorderStroke(1.dp, CrimsonDisconnected.copy(alpha = 0.6f)),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    modifier = Modifier.testTag("lock_admin_mode_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = null,
                        tint = CrimsonDisconnected,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "Lock Admin Mode",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = CrimsonDisconnected
                    )
                }
            }
        }

        // Quick Flag Selector
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
        ) {
            Text(
                text = "Flag:",
                style = MaterialTheme.typography.labelSmall,
                color = EmeraldTextSecondary
            )
            presetFlags.forEach { flag ->
                val active = flagEmoji == flag
                Surface(
                    color = if (active) EmeraldDeepContainer else EmeraldSurfaceElevated,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, if (active) EmeraldPrimary else EmeraldBorder),
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onFlagChange(flag) }
                ) {
                    Text(
                        text = flag,
                        fontSize = 18.sp,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AdminFormField(
                value = flagEmoji,
                onValueChange = onFlagChange,
                label = "Flag",
                placeholder = "🇸🇬",
                modifier = Modifier.weight(0.28f)
            )
            AdminFormField(
                value = name,
                onValueChange = onNameChange,
                label = "Server Name",
                placeholder = "Singapore VIP 1",
                modifier = Modifier
                    .weight(0.72f)
                    .testTag("admin_server_name_input")
            )
        }

        AdminFormField(
            value = host,
            onValueChange = onHostChange,
            label = "Host / IP / Domain",
            placeholder = "vps.hiinternetvps.xyz",
            mono = true,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("admin_server_host_input")
        )

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AdminFormField(
                value = port,
                onValueChange = onPortChange,
                label = "UDP Port",
                placeholder = "5667",
                keyboardType = KeyboardType.Number,
                mono = true,
                modifier = Modifier
                    .weight(0.42f)
                    .testTag("admin_server_port_input")
            )
            AdminFormField(
                value = portRange,
                onValueChange = onPortRangeChange,
                label = "Port Range",
                placeholder = "6000-19999",
                mono = true,
                modifier = Modifier
                    .weight(0.58f)
                    .testTag("admin_server_port_range_input")
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AdminFormField(
                value = password,
                onValueChange = onPasswordChange,
                label = "Password / Auth",
                placeholder = "secret_password",
                mono = true,
                modifier = Modifier
                    .weight(0.55f)
                    .testTag("admin_server_password_input")
            )
            AdminFormField(
                value = obfs,
                onValueChange = onObfsChange,
                label = "Obfs",
                placeholder = "zivpn",
                mono = true,
                modifier = Modifier
                    .weight(0.45f)
                    .testTag("admin_server_obfs_input")
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (editingServerId != null) {
                OutlinedButton(
                    onClick = onClearForm,
                    border = BorderStroke(1.dp, EmeraldBorder),
                    modifier = Modifier.weight(0.35f)
                ) {
                    Text("Cancel Edit", color = EmeraldTextSecondary, fontSize = 12.sp)
                }
            }
            Button(
                onClick = onSaveServer,
                colors = ButtonDefaults.buttonColors(
                    containerColor = EmeraldPrimary,
                    contentColor = EmeraldOnPrimary
                ),
                modifier = Modifier
                    .weight(0.65f)
                    .height(48.dp)
                    .testTag("admin_save_server_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (editingServerId != null) "Update Server" else "Add & Save Server",
                    fontWeight = FontWeight.Bold
                )
            }
        }

        Spacer(modifier = Modifier.height(4.dp))

        // GitHub config.json Export Section
        Surface(
            color = EmeraldSurfaceElevated,
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, EmeraldBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(12.dp)
            ) {
                Text(
                    text = "Export GitHub config.json",
                    style = MaterialTheme.typography.titleSmall,
                    color = CyanTelemetry
                )
                Text(
                    text = "Copy the complete JSON manifest (including saved custom servers) to paste directly into your GitHub config.json.",
                    style = MaterialTheme.typography.bodyMedium,
                    fontSize = 11.sp,
                    color = EmeraldTextSecondary
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AdminFormField(
                        value = exportVersion,
                        onValueChange = { exportVersion = it },
                        label = "Version",
                        placeholder = "1",
                        keyboardType = KeyboardType.Number,
                        mono = true,
                        modifier = Modifier.weight(0.3f)
                    )
                    AdminFormField(
                        value = exportNotice,
                        onValueChange = { exportNotice = it },
                        label = "Banner Notice",
                        placeholder = "Server update message",
                        modifier = Modifier.weight(0.7f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { showJsonPreview = !showJsonPreview },
                        border = BorderStroke(1.dp, EmeraldBorder),
                        modifier = Modifier.weight(0.42f)
                    ) {
                        Text(
                            text = if (showJsonPreview) "Hide JSON" else "Preview JSON",
                            color = EmeraldMint,
                            fontSize = 12.sp
                        )
                    }
                    Button(
                        onClick = {
                            val json = onExportManifestJson(
                                exportVersion.trim().toIntOrNull(),
                                exportNotice
                            )
                            if (!json.isNullOrBlank()) {
                                clipboard.setText(AnnotatedString(json))
                                onNotifyMessage("Copied config.json to clipboard!")
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = EmeraldDeepContainer,
                            contentColor = EmeraldMint
                        ),
                        border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.55f)),
                        modifier = Modifier
                            .weight(0.58f)
                            .height(48.dp)
                            .testTag("copy_manifest_json_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ContentCopy,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Copy config.json", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }

                if (showJsonPreview) {
                    val previewText = onExportManifestJson(
                        exportVersion.trim().toIntOrNull(),
                        exportNotice
                    ).orEmpty()
                    Surface(
                        color = EmeraldVoid,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, EmeraldBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = previewText,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 10.sp,
                            color = EmeraldMint,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AdminFormField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    placeholder: String,
    modifier: Modifier = Modifier,
    keyboardType: KeyboardType = KeyboardType.Text,
    mono: Boolean = false
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label, fontSize = 11.sp) },
        placeholder = { Text(placeholder, fontSize = 12.sp, color = EmeraldTextMuted) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = EmeraldPrimary,
            unfocusedBorderColor = EmeraldBorder,
            focusedContainerColor = EmeraldSurfaceElevated,
            unfocusedContainerColor = EmeraldSurfaceElevated,
            focusedTextColor = EmeraldTextPrimary,
            unfocusedTextColor = EmeraldTextPrimary,
            focusedLabelColor = EmeraldMint,
            unfocusedLabelColor = EmeraldTextMuted,
            cursorColor = EmeraldPrimary
        ),
        textStyle = MaterialTheme.typography.bodyMedium.copy(
            fontFamily = if (mono) JetBrainsMonoFontFamily else MaterialTheme.typography.bodyMedium.fontFamily,
            fontSize = 13.sp
        ),
        modifier = modifier
    )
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
