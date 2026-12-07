package com.example.ui.components

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.EmeraldBorder
import com.example.ui.theme.EmeraldDeepContainer
import com.example.ui.theme.EmeraldMint
import com.example.ui.theme.EmeraldOnPrimary
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.EmeraldSurface
import com.example.ui.theme.EmeraldSurfaceElevated
import com.example.ui.theme.EmeraldTextMuted
import com.example.ui.theme.EmeraldTextPrimary
import com.example.ui.theme.EmeraldTextSecondary
import com.example.ui.theme.EmeraldVoid
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.vpn.HysteriaCoreBridge

@Composable
fun ImportVipConfigDialog(
    onImport: (String) -> Boolean,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var rawText by remember { mutableStateOf("") }
    var fileLoadError by remember { mutableStateOf<String?>(null) }

    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            }.onSuccess { content ->
                if (!content.isNullOrBlank()) {
                    rawText = content
                    fileLoadError = null
                } else {
                    fileLoadError = "Selected file is empty."
                }
            }.onFailure {
                fileLoadError = "Could not read selected file."
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = EmeraldSurface,
        titleContentColor = EmeraldTextPrimary,
        textContentColor = EmeraldTextSecondary,
        title = {
            Text(
                text = "Import VIP Config",
                style = MaterialTheme.typography.headlineSmall
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Paste a ZIVPN JSON payload, zivpn://, hysteria://, hy2:// URI, or host:port@password string.",
                    style = MaterialTheme.typography.bodyMedium
                )

                OutlinedTextField(
                    value = rawText,
                    onValueChange = {
                        rawText = it
                        fileLoadError = null
                    },
                    placeholder = {
                        Text(
                            text = "{\"name\":\"SG VIP\",\"server\":\"1.2.3.4:5667\",\"auth\":\"pass\"}",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 11.sp
                        )
                    },
                    minLines = 4,
                    maxLines = 7,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = EmeraldPrimary,
                        unfocusedBorderColor = EmeraldBorder,
                        focusedTextColor = EmeraldTextPrimary,
                        unfocusedTextColor = EmeraldTextPrimary,
                        cursorColor = EmeraldPrimary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("import_vip_input")
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            val clip = clipboard.getText()?.text
                            if (!clip.isNullOrBlank()) {
                                rawText = clip
                            }
                        },
                        border = BorderStroke(1.dp, EmeraldBorder),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Paste Clipboard", fontSize = 12.sp, color = EmeraldMint)
                    }
                    OutlinedButton(
                        onClick = { filePicker.launch(arrayOf("application/json", "text/plain", "*/*")) },
                        border = BorderStroke(1.dp, EmeraldBorder),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.FolderOpen,
                            contentDescription = null,
                            tint = EmeraldMint,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Open File", fontSize = 12.sp, color = EmeraldMint)
                    }
                }

                if (fileLoadError != null) {
                    Text(
                        text = fileLoadError!!,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (onImport(rawText)) {
                        onDismiss()
                    }
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = EmeraldPrimary,
                    contentColor = EmeraldOnPrimary
                ),
                modifier = Modifier.testTag("confirm_import_vip_button")
            ) {
                Text("Import", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = EmeraldTextSecondary)
            }
        }
    )
}

@Composable
fun CheckUpdatesDialog(
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val bridge = remember { HysteriaCoreBridge(context) }
    val nativeReady = remember { bridge.hasNativeCoreAvailable() }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = EmeraldSurface,
        titleContentColor = EmeraldTextPrimary,
        textContentColor = EmeraldTextSecondary,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = null,
                    tint = EmeraldPrimary
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("ZIVPN UDP NET Updates", style = MaterialTheme.typography.headlineSmall)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Surface(
                    color = EmeraldSurfaceElevated,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, EmeraldBorder)
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            text = "App Version: 2.4.0 (Build 240)",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 12.sp,
                            color = EmeraldMint
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Native Binary Core: ${if (nativeReady) "libuz + libtun2socks detected" else "Kotlin UDP TUN Engine active"}",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 11.sp,
                            color = EmeraldTextSecondary
                        )
                    }
                }
                Text(
                    text = "You are running the latest ZIVPN UDP & Hysteria tunneling client build.",
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                colors = ButtonDefaults.buttonColors(
                    containerColor = EmeraldPrimary,
                    contentColor = EmeraldOnPrimary
                )
            ) {
                Text("OK", fontWeight = FontWeight.Bold)
            }
        }
    )
}

@Composable
fun TunnelLogsDialog(
    logs: List<String>,
    onClearLogs: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = EmeraldSurface,
        titleContentColor = EmeraldTextPrimary,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.Terminal,
                        contentDescription = null,
                        tint = EmeraldPrimary
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Live Tunnel Logs", style = MaterialTheme.typography.headlineSmall)
                }
                IconButton(onClick = onClearLogs) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteSweep,
                        contentDescription = "Clear logs",
                        tint = EmeraldTextSecondary
                    )
                }
            }
        },
        text = {
            Surface(
                color = EmeraldVoid,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, EmeraldBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 180.dp, max = 320.dp)
            ) {
                if (logs.isEmpty()) {
                    Column(
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(24.dp)
                    ) {
                        Text(
                            text = "No tunnel events yet. Tap Connect to start ZIVPN UDP routing.",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 11.sp,
                            color = EmeraldTextMuted
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        items(logs) { line ->
                            Text(
                                text = line,
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 11.sp,
                                color = if (line.contains("error", ignoreCase = true)) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    EmeraldMint
                                }
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                colors = ButtonDefaults.buttonColors(
                    containerColor = EmeraldDeepContainer,
                    contentColor = EmeraldMint
                )
            ) {
                Text("Close")
            }
        }
    )
}
