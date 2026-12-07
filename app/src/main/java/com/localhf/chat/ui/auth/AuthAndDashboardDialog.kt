package com.localhf.chat.ui.auth

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.localhf.chat.data.auth.LiveDashboardState
import com.localhf.chat.ui.theme.LiquidGlassCard
import com.localhf.chat.ui.theme.LocalPocketColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun AuthOnboardingDialog(
    errorText: String?,
    onRegister: (name: String, handle: String, email: String, password: String) -> Unit,
    onLogin: (identifier: String, password: String) -> Unit,
    onGoogleSignIn: () -> Unit,
    onContinueAsGuest: () -> Unit
) {
    val pColors = LocalPocketColors.current
    var isSignUp by remember { mutableStateOf(true) }
    var name by remember { mutableStateOf("") }
    var handle by remember { mutableStateOf("") }
    var emailOrId by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }

    Dialog(onDismissRequest = onContinueAsGuest) {
        LiquidGlassCard(shape = RoundedCornerShape(26.dp)) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Default.PersonAdd, null, tint = pColors.primary)
                    Text("Welcome to PocketHF", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                }
                Text(
                    "Register to join the Live User Dashboard or continue offline as Guest.",
                    style = MaterialTheme.typography.bodySmall,
                    color = pColors.textSecondary
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = isSignUp, onClick = { isSignUp = true }, label = { Text("Sign Up") })
                    FilterChip(selected = !isSignUp, onClick = { isSignUp = false }, label = { Text("Log In") })
                }

                if (isSignUp) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Display Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = handle,
                        onValueChange = { handle = it },
                        label = { Text("Handle (e.g. @builder)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                OutlinedTextField(
                    value = emailOrId,
                    onValueChange = { emailOrId = it },
                    label = { Text(if (isSignUp) "Email (optional)" else "Email or @handle") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("Password (optional)") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                if (!errorText.isNullOrBlank()) {
                    Text(errorText, style = MaterialTheme.typography.bodySmall, color = pColors.danger)
                }

                Button(
                    onClick = {
                        if (isSignUp) onRegister(name, handle, emailOrId, password)
                        else onLogin(emailOrId, password)
                    },
                    enabled = if (isSignUp) name.isNotBlank() && handle.isNotBlank() else emailOrId.isNotBlank(),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(if (isSignUp) "Create Account & Enter" else "Log In")
                }

                OutlinedButton(
                    onClick = onGoogleSignIn,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.AccountCircle, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Continue with Google")
                }

                TextButton(
                    onClick = onContinueAsGuest,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Continue as Guest")
                }
            }
        }
    }
}

@Composable
fun LiveDashboardDialog(
    state: LiveDashboardState,
    onRefreshSync: () -> Unit,
    onSaveCloudConfig: (url: String, key: String) -> Unit,
    onOpenAuthSwitch: () -> Unit,
    onSignOut: () -> Unit,
    onDismiss: () -> Unit
) {
    val pColors = LocalPocketColors.current
    var endpointUrl by remember(state.cloudEndpointUrl) { mutableStateOf(state.cloudEndpointUrl) }
    var apiKey by remember(state.cloudApiKey) { mutableStateOf(state.cloudApiKey) }
    val timeFmt = remember { SimpleDateFormat("HH:mm", Locale.US) }

    Dialog(onDismissRequest = onDismiss) {
        LiquidGlassCard(shape = RoundedCornerShape(26.dp)) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Group, null, tint = pColors.primary)
                    Spacer(Modifier.width(8.dp))
                    Text("Live User Dashboard", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    IconButton(onClick = onRefreshSync, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Default.CloudSync, contentDescription = "Sync now")
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Default.Close, contentDescription = "Close")
                    }
                }

                if (state.isSyncing) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }

                // Live Stats Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    LiquidGlassCard(modifier = Modifier.weight(1f), shape = RoundedCornerShape(16.dp), elevation = 2.dp) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Box(Modifier.size(8.dp).clip(CircleShape).background(pColors.success))
                                Text("Live Active", style = MaterialTheme.typography.labelSmall, color = pColors.textSecondary)
                            }
                            Text("${state.activeNowCount}", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = pColors.success)
                        }
                    }
                    LiquidGlassCard(modifier = Modifier.weight(1f), shape = RoundedCornerShape(16.dp), elevation = 2.dp) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text("Registered", style = MaterialTheme.typography.labelSmall, color = pColors.textSecondary)
                            Text("${state.totalRegisteredCount}", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = pColors.primary)
                        }
                    }
                }

                // Current Account Summary
                state.currentUser?.let { cur ->
                    Text(
                        "Signed in: ${cur.displayName} (${cur.handle})${if (cur.isGuest) " • Guest" else ""}",
                        style = MaterialTheme.typography.bodySmall,
                        color = pColors.textPrimary
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onOpenAuthSwitch) { Text("Switch / Register") }
                    if (state.currentUser != null) {
                        TextButton(onClick = onSignOut) { Text("Sign Out") }
                    }
                }

                // Directory list
                Text("Recent & Active Users", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 170.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(state.users.take(25), key = { it.userId }) { u ->
                        val isLive = (System.currentTimeMillis() - u.lastSeenAt) <= LiveDashboardState.ACTIVE_WINDOW_MS
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(if (isLive) pColors.success else pColors.textSecondary)
                            )
                            Spacer(Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("${u.displayName} (${u.handle})", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                                Text(u.deviceLabel, style = MaterialTheme.typography.labelSmall, color = pColors.textSecondary)
                            }
                            Text(timeFmt.format(Date(u.lastSeenAt)), style = MaterialTheme.typography.labelSmall, color = pColors.textSecondary)
                        }
                    }
                }

                // Optional Cloud REST sync config
                Text("Optional Cloud Sync (Supabase / Firebase / REST)", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                OutlinedTextField(
                    value = endpointUrl,
                    onValueChange = { endpointUrl = it },
                    label = { Text("REST Endpoint URL") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = apiKey,
                    onValueChange = { apiKey = it },
                    label = { Text("API Key / Auth Token (optional)") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { onSaveCloudConfig(endpointUrl, apiKey) }) { Text("Save & Sync") }
                    state.syncMessage?.let {
                        Text(it, style = MaterialTheme.typography.labelSmall, color = pColors.info, modifier = Modifier.align(Alignment.CenterVertically))
                    }
                }
            }
        }
    }
}
