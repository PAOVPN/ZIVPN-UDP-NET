package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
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
fun CheckUpdatesDialog(
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val bridge = remember { HysteriaCoreBridge(context) }
    val binaryInfo = remember { bridge.inspectBinaries() }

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
                            text = "Native Binary Core: ${if (binaryInfo.hasCore) binaryInfo.summary() else "Not bundled (Kotlin fallback)"}",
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
                    val listState = rememberLazyListState()
                    LaunchedEffect(logs.size) {
                        if (logs.isNotEmpty()) {
                            listState.animateScrollToItem(logs.lastIndex)
                        }
                    }
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        items(logs) { line ->
                            Text(
                                text = line,
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 11.sp,
                                color = if (
                                    line.contains("error", ignoreCase = true) ||
                                    line.contains("failed", ignoreCase = true)
                                ) {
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
