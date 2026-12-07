package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.VpnConnectionState
import com.example.ui.theme.AmberConnecting
import com.example.ui.theme.CrimsonDisconnected
import com.example.ui.theme.EmeraldBorder
import com.example.ui.theme.EmeraldDeepContainer
import com.example.ui.theme.EmeraldMint
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.EmeraldSurface
import com.example.ui.theme.EmeraldSurfaceElevated
import com.example.ui.theme.EmeraldTextMuted
import com.example.ui.theme.EmeraldTextPrimary
import com.example.ui.theme.EmeraldTextSecondary
import com.example.ui.theme.JetBrainsMonoFontFamily

@Composable
fun GlowingPowerButton(
    connectionState: VpnConnectionState,
    connectedDurationSec: Long,
    activeEngineLabel: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ringColor by animateColorAsState(
        targetValue = when (connectionState) {
            VpnConnectionState.CONNECTED -> EmeraldPrimary
            VpnConnectionState.CONNECTING, VpnConnectionState.DISCONNECTING -> AmberConnecting
            VpnConnectionState.DISCONNECTED, VpnConnectionState.ERROR -> CrimsonDisconnected
        },
        animationSpec = spring(stiffness = 300f),
        label = "powerRingColor"
    )

    val statusText = when (connectionState) {
        VpnConnectionState.CONNECTED -> stringResource(R.string.status_connected)
        VpnConnectionState.CONNECTING -> stringResource(R.string.status_connecting)
        VpnConnectionState.DISCONNECTING -> stringResource(R.string.status_disconnecting)
        VpnConnectionState.ERROR -> stringResource(R.string.status_error)
        VpnConnectionState.DISCONNECTED -> stringResource(R.string.status_not_connected)
    }

    val infiniteTransition = rememberInfiniteTransition(label = "powerPulse")
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 0.92f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulseScale"
    )
    val sweepAngleOffset by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1500, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "connectingSweep"
    )

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.size(226.dp)
        ) {
            // Outer radial halo + ring canvas
            Canvas(modifier = Modifier.size(226.dp)) {
                val centerRadius = size.minDimension / 2f
                val activeAlpha = if (connectionState == VpnConnectionState.CONNECTED) 0.34f else 0.24f

                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            ringColor.copy(alpha = activeAlpha),
                            ringColor.copy(alpha = 0.08f),
                            Color.Transparent
                        ),
                        radius = centerRadius * pulseScale
                    ),
                    radius = centerRadius * pulseScale
                )

                // Outer dashed/subtle ring
                drawCircle(
                    color = ringColor.copy(alpha = 0.22f),
                    radius = centerRadius * 0.87f,
                    style = Stroke(width = 2.dp.toPx())
                )

                // Main glowing power ring (red when disconnected, green when connected)
                drawCircle(
                    color = ringColor,
                    radius = centerRadius * 0.77f,
                    style = Stroke(width = 5.dp.toPx())
                )

                // Rotating sweep arc when connecting/disconnecting
                if (connectionState == VpnConnectionState.CONNECTING ||
                    connectionState == VpnConnectionState.DISCONNECTING
                ) {
                    drawArc(
                        color = EmeraldMint,
                        startAngle = sweepAngleOffset,
                        sweepAngle = 110f,
                        useCenter = false,
                        style = Stroke(width = 6.dp.toPx(), cap = StrokeCap.Round),
                        topLeft = androidx.compose.ui.geometry.Offset(
                            size.width * 0.115f,
                            size.height * 0.115f
                        ),
                        size = androidx.compose.ui.geometry.Size(
                            size.width * 0.77f,
                            size.height * 0.77f
                        )
                    )
                }
            }

            // Inner interactive tactile circular core
            val interactionSource = remember { MutableInteractionSource() }
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(154.dp)
                    .clip(CircleShape)
                    .background(
                        brush = Brush.verticalGradient(
                            colors = if (connectionState == VpnConnectionState.CONNECTED) {
                                listOf(EmeraldDeepContainer, EmeraldSurface)
                            } else {
                                listOf(EmeraldSurfaceElevated, EmeraldSurface)
                            }
                        )
                    )
                    .border(
                        width = 1.5.dp,
                        color = ringColor.copy(alpha = 0.45f),
                        shape = CircleShape
                    )
                    .clickable(
                        interactionSource = interactionSource,
                        indication = ripple(bounded = true, color = ringColor),
                        role = Role.Button,
                        onClick = onClick
                    )
                    .testTag("vpn_power_button")
                    .semantics {
                        contentDescription = "VPN Power Toggle. Current status: $statusText"
                    }
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = Icons.Rounded.PowerSettingsNew,
                        contentDescription = null,
                        tint = ringColor,
                        modifier = Modifier.size(54.dp)
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = when (connectionState) {
                            VpnConnectionState.CONNECTED -> "TAP TO STOP"
                            VpnConnectionState.CONNECTING -> "TUNNELING"
                            VpnConnectionState.DISCONNECTING -> "CLOSING"
                            else -> "CONNECT"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (connectionState == VpnConnectionState.CONNECTED) {
                            EmeraldMint
                        } else {
                            EmeraldTextSecondary
                        },
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.4.sp
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Status Pill Badge ("Not Connected" / "Connected")
        Surface(
            color = ringColor.copy(alpha = 0.13f),
            shape = RoundedCornerShape(50),
            border = androidx.compose.foundation.BorderStroke(1.dp, ringColor.copy(alpha = 0.45f)),
            modifier = Modifier.testTag("vpn_status_badge")
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 7.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(ringColor)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.titleSmall,
                    color = EmeraldTextPrimary
                )
                if (connectionState == VpnConnectionState.CONNECTED) {
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = formatDuration(connectedDurationSec),
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = EmeraldMint
                    )
                }
            }
        }

        if (connectionState == VpnConnectionState.CONNECTED) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = activeEngineLabel,
                style = MaterialTheme.typography.labelSmall,
                color = EmeraldTextMuted
            )
        }
    }
}

private fun formatDuration(totalSeconds: Long): String {
    val hrs = totalSeconds / 3600
    val mins = (totalSeconds % 3600) / 60
    val secs = totalSeconds % 60
    return if (hrs > 0) {
        "%02d:%02d:%02d".format(hrs, mins, secs)
    } else {
        "%02d:%02d".format(mins, secs)
    }
}
