package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.CrimsonDisconnected
import com.example.ui.theme.EmeraldBorder
import com.example.ui.theme.EmeraldOnPrimary
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.EmeraldSurface
import com.example.ui.theme.EmeraldSurfaceElevated
import com.example.ui.theme.EmeraldTextMuted
import com.example.ui.theme.EmeraldTextPrimary
import com.example.ui.theme.EmeraldTextSecondary
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.VipGold

@Composable
fun AdminAuthDialog(
    onSubmitPassword: (String) -> Boolean,
    onDismiss: () -> Unit
) {
    var password by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    fun attemptUnlock() {
        val unlocked = onSubmitPassword(password)
        if (unlocked) {
            errorMessage = null
            onDismiss()
        } else {
            errorMessage = "Incorrect Admin Password"
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = EmeraldSurface,
        titleContentColor = EmeraldTextPrimary,
        textContentColor = EmeraldTextSecondary,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    color = VipGold.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, VipGold.copy(alpha = 0.45f))
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = "Admin Lock",
                        tint = VipGold,
                        modifier = Modifier
                            .padding(8.dp)
                            .size(20.dp)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(
                        text = "Admin Access",
                        style = MaterialTheme.typography.headlineSmall,
                        color = EmeraldTextPrimary
                    )
                    Text(
                        text = "Unlock Custom Server Controls",
                        style = MaterialTheme.typography.labelSmall,
                        color = VipGold
                    )
                }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Enter the Admin Password to add, edit, or export ZIVPN UDP server credentials.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = EmeraldTextSecondary
                )

                OutlinedTextField(
                    value = password,
                    onValueChange = {
                        password = it
                        errorMessage = null
                    },
                    label = { Text("Admin Password") },
                    singleLine = true,
                    isError = errorMessage != null,
                    visualTransformation = if (showPassword) {
                        VisualTransformation.None
                    } else {
                        PasswordVisualTransformation()
                    },
                    trailingIcon = {
                        IconButton(onClick = { showPassword = !showPassword }) {
                            Icon(
                                imageVector = if (showPassword) {
                                    Icons.Rounded.VisibilityOff
                                } else {
                                    Icons.Rounded.Visibility
                                },
                                contentDescription = if (showPassword) "Hide password" else "Show password",
                                tint = EmeraldTextSecondary
                            )
                        }
                    },
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        imeAction = ImeAction.Done
                    ),
                    keyboardActions = KeyboardActions(onDone = { attemptUnlock() }),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = EmeraldPrimary,
                        unfocusedBorderColor = EmeraldBorder,
                        focusedContainerColor = EmeraldSurfaceElevated,
                        unfocusedContainerColor = EmeraldSurfaceElevated,
                        focusedTextColor = EmeraldTextPrimary,
                        unfocusedTextColor = EmeraldTextPrimary,
                        focusedLabelColor = EmeraldPrimary,
                        unfocusedLabelColor = EmeraldTextMuted,
                        cursorColor = EmeraldPrimary,
                        errorBorderColor = CrimsonDisconnected,
                        errorLabelColor = CrimsonDisconnected
                    ),
                    textStyle = MaterialTheme.typography.bodyLarge.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 14.sp
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_password_input")
                )

                if (errorMessage != null) {
                    Text(
                        text = errorMessage!!,
                        style = MaterialTheme.typography.bodyMedium,
                        color = CrimsonDisconnected,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.testTag("admin_password_error")
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { attemptUnlock() },
                colors = ButtonDefaults.buttonColors(
                    containerColor = EmeraldPrimary,
                    contentColor = EmeraldOnPrimary
                ),
                modifier = Modifier.testTag("admin_unlock_confirm_button")
            ) {
                Text("Unlock", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = EmeraldTextSecondary)
            }
        }
    )
}
