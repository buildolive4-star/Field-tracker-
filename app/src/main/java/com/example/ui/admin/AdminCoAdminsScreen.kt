package com.example.ui.admin

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.CoAdminAccount
import com.example.ui.components.EmptyFeatureState
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.theme.Cobalt600
import com.example.ui.theme.Coral100
import com.example.ui.theme.Coral600
import com.example.ui.theme.Coral900
import com.example.ui.theme.Cyan400
import com.example.ui.theme.Emerald600
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.Navy900
import com.example.ui.theme.PureWhite
import com.example.ui.theme.Slate500
import com.example.util.CoAdminCrypto
import com.example.util.GeoAndTimeUtils
import com.example.viewmodel.FieldPulseUiState
import com.example.viewmodel.FieldPulseViewModel

@Composable
fun AdminCoAdminsScreen(
    state: FieldPulseUiState,
    viewModel: FieldPulseViewModel
) {
    if (!state.isMainAdmin) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.fillMaxSize().padding(24.dp)
        ) {
            EmptyFeatureState(
                title = "Main Admin Only",
                message = "Only the Main Admin (${CoAdminCrypto.MAIN_ADMIN_EMAIL}) can create, update, or revoke Co-Admin accounts."
            )
        }
        return
    }

    var showCreateDialog by remember { mutableStateOf(false) }
    var resetTarget by remember { mutableStateOf<CoAdminAccount?>(null) }
    var revokeTarget by remember { mutableStateOf<CoAdminAccount?>(null) }

    if (showCreateDialog) {
        CreateCoAdminDialog(
            onDismiss = { showCreateDialog = false },
            onCreate = { name, email, password ->
                viewModel.createOrReactivateCoAdmin(name, email, password)
                showCreateDialog = false
            }
        )
    }

    resetTarget?.let { target ->
        ResetCoAdminPasswordDialog(
            coAdmin = target,
            onDismiss = { resetTarget = null },
            onSave = { newPassword ->
                viewModel.resetCoAdminPassword(target, newPassword)
                resetTarget = null
            }
        )
    }

    revokeTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { revokeTarget = null },
            title = { Text("Revoke Co-Admin Immediately?") },
            text = {
                Text(
                    "${target.fullName} (${target.email}) will be logged out of the app immediately and blocked from accessing any organization data or admin controls."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.revokeCoAdmin(target)
                        revokeTarget = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Coral600),
                    modifier = Modifier.testTag("confirm_revoke_coadmin_button")
                ) {
                    Text("Revoke & Logout Now")
                }
            },
            dismissButton = {
                TextButton(onClick = { revokeTarget = null }) { Text("Cancel") }
            }
        )
    }

    val activeCount = state.coAdmins.count { it.active }
    val revokedCount = state.coAdmins.count { !it.active }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        // Main Admin Authority Banner
        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = Navy900),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(Cyan400.copy(alpha = 0.16f))
                        ) {
                            Icon(
                                Icons.Default.AdminPanelSettings,
                                contentDescription = null,
                                tint = Cyan400,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "MAIN ADMIN CONTROL",
                                style = MaterialTheme.typography.labelSmall,
                                color = Cyan400
                            )
                            Text(
                                text = CoAdminCrypto.MAIN_ADMIN_EMAIL,
                                fontFamily = JetBrainsMono,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = PureWhite
                            )
                        }
                    }

                    Text(
                        text = "Create Co-Admins with their Google email and a custom password. If you revoke a Co-Admin or change their password, they are logged out instantaneously and blocked at the database layer.",
                        style = MaterialTheme.typography.bodySmall,
                        color = PureWhite.copy(alpha = 0.85f)
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = PureWhite.copy(alpha = 0.1f),
                            modifier = Modifier.weight(1f)
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text("$activeCount", fontFamily = JetBrainsMono, fontWeight = FontWeight.Bold, fontSize = 20.sp, color = Cyan400)
                                Text("Active Co-Admins", style = MaterialTheme.typography.labelSmall, color = PureWhite.copy(alpha = 0.8f))
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = PureWhite.copy(alpha = 0.1f),
                            modifier = Modifier.weight(1f)
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text("$revokedCount", fontFamily = JetBrainsMono, fontWeight = FontWeight.Bold, fontSize = 20.sp, color = Coral100)
                                Text("Revoked", style = MaterialTheme.typography.labelSmall, color = PureWhite.copy(alpha = 0.8f))
                            }
                        }
                    }

                    Button(
                        onClick = { showCreateDialog = true },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Cyan400,
                            contentColor = Navy900
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("add_coadmin_button")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Create New Co-Admin", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        item {
            SectionHeader(
                title = "Co-Admin Directory",
                subtitle = "${state.coAdmins.size} total Co-Admin accounts configured"
            )
        }

        if (state.coAdmins.isEmpty()) {
            item {
                EmptyFeatureState(
                    title = "No Co-Admins Added Yet",
                    message = "Tap 'Create New Co-Admin' above to assign a Co-Admin with their Google email and password."
                )
            }
        } else {
            items(state.coAdmins, key = { it.id }) { coAdmin ->
                CoAdminCard(
                    coAdmin = coAdmin,
                    onResetPassword = { resetTarget = coAdmin },
                    onRevoke = { revokeTarget = coAdmin },
                    onDeletePermanently = { viewModel.deleteCoAdminPermanently(coAdmin) }
                )
            }
        }
    }
}

@Composable
private fun CoAdminCard(
    coAdmin: CoAdminAccount,
    onResetPassword: () -> Unit,
    onRevoke: () -> Unit,
    onDeletePermanently: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier
            .fillMaxWidth()
            .border(
                width = 1.dp,
                color = if (coAdmin.active) MaterialTheme.colorScheme.outlineVariant else Coral600.copy(alpha = 0.4f),
                shape = RoundedCornerShape(16.dp)
            )
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (coAdmin.active) Emerald600.copy(alpha = 0.14f) else Coral100)
                    ) {
                        Icon(
                            imageVector = if (coAdmin.active) Icons.Default.Shield else Icons.Default.Block,
                            contentDescription = null,
                            tint = if (coAdmin.active) Emerald600 else Coral900,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(coAdmin.fullName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text(coAdmin.email, style = MaterialTheme.typography.bodySmall, color = Cobalt600)
                        val meta = buildString {
                            append("Password v${coAdmin.passwordVersion}")
                            if (coAdmin.lastLoginMillis > 0L) {
                                append(" · Last login ${GeoAndTimeUtils.formatDateTime(coAdmin.lastLoginMillis)}")
                            } else {
                                append(" · Awaiting first login")
                            }
                        }
                        Text(meta, style = MaterialTheme.typography.labelSmall, color = Slate500)
                    }
                }
                StatusPill(
                    label = if (coAdmin.active) "ACTIVE" else "REVOKED",
                    tone = if (coAdmin.active) "ON_DUTY" else "CRITICAL"
                )
            }

            if (!coAdmin.active && coAdmin.revokedAtMillis > 0L) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = Coral100,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Revoked on ${GeoAndTimeUtils.formatDateTime(coAdmin.revokedAtMillis)} — blocked from app & database",
                        style = MaterialTheme.typography.labelSmall,
                        color = Coral900,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = onResetPassword,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1f).testTag("reset_coadmin_pw_${coAdmin.id}")
                ) {
                    Icon(
                        if (coAdmin.active) Icons.Default.Key else Icons.Default.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(if (coAdmin.active) "Reset Password" else "Re-Activate", fontSize = 12.sp)
                }

                if (coAdmin.active) {
                    Button(
                        onClick = onRevoke,
                        colors = ButtonDefaults.buttonColors(containerColor = Coral600),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f).testTag("revoke_coadmin_${coAdmin.id}")
                    ) {
                        Icon(Icons.Default.Block, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("Remove / Revoke", fontSize = 12.sp)
                    }
                } else {
                    OutlinedButton(
                        onClick = onDeletePermanently,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Coral600),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("Delete Record", fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun CreateCoAdminDialog(
    onDismiss: () -> Unit,
    onCreate: (String, String, String) -> Unit
) {
    var fullName by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }

    val canSubmit = fullName.isNotBlank() &&
        email.trim().contains("@") &&
        password.trim().length >= 6

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Create Co-Admin Account") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Set the Co-Admin's Google email and access password. The password is encrypted with PBKDF2-HMAC-SHA256 and verified server-side.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Slate500
                )
                OutlinedTextField(
                    value = fullName,
                    onValueChange = { fullName = it },
                    label = { Text("Co-Admin Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("coadmin_name_input")
                )
                OutlinedTextField(
                    value = email,
                    onValueChange = { email = it },
                    label = { Text("Google Email (e.g. manager@gmail.com)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("coadmin_email_input")
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("Set Co-Admin Password (min 6 chars)") },
                    singleLine = true,
                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showPassword = !showPassword }) {
                            Icon(
                                if (showPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = "Toggle password visibility"
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth().testTag("coadmin_password_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onCreate(fullName, email, password) },
                enabled = canSubmit,
                modifier = Modifier.testTag("confirm_create_coadmin_button")
            ) {
                Text("Create Co-Admin")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun ResetCoAdminPasswordDialog(
    coAdmin: CoAdminAccount,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit
) {
    var newPassword by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (coAdmin.active) "Reset Password for ${coAdmin.fullName}" else "Re-Activate ${coAdmin.fullName}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Setting a new password will immediately log out any active device for ${coAdmin.email} until they sign in with the new password.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Slate500
                )
                OutlinedTextField(
                    value = newPassword,
                    onValueChange = { newPassword = it },
                    label = { Text("New Password (min 6 chars)") },
                    singleLine = true,
                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showPassword = !showPassword }) {
                            Icon(
                                if (showPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = "Toggle password visibility"
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth().testTag("reset_coadmin_password_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(newPassword) },
                enabled = newPassword.trim().length >= 6,
                modifier = Modifier.testTag("confirm_reset_coadmin_password_button")
            ) {
                Text(if (coAdmin.active) "Update Password" else "Re-Activate")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
