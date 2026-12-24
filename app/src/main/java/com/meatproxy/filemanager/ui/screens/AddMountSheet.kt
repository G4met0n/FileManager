package com.meatproxy.filemanager.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meatproxy.filemanager.data.mounts.LanNasScanner
import com.meatproxy.filemanager.data.mounts.MountCredentialStore
import com.meatproxy.filemanager.data.mounts.MountProviderFactory
import com.meatproxy.filemanager.data.mounts.MountType
import com.meatproxy.filemanager.data.mounts.SavedMountConfig
import com.meatproxy.filemanager.ui.theme.FmColors
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AddMountSheet(
    onDismiss: () -> Unit,
    onAddGoogleDrive: () -> Unit,
    onMountSaved: (SavedMountConfig) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var selectedType by remember { mutableStateOf(MountType.SMB) }
    var displayName by remember { mutableStateOf("") }
    var host by remember { mutableStateOf("") }
    var portText by remember { mutableStateOf(MountType.SMB.defaultPort.toString()) }
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var domain by remember { mutableStateOf("") }
    var shareName by remember { mutableStateOf("") }
    var basePath by remember { mutableStateOf("/") }
    var usePassive by remember { mutableStateOf(true) }
    var useImplicitTls by remember { mutableStateOf(false) }
    var useKeyAuth by remember { mutableStateOf(false) }
    var sshPrivateKey by remember { mutableStateOf("") }
    var oneDriveToken by remember { mutableStateOf("") }
    var accountEmail by remember { mutableStateOf("") }

    var testing by remember { mutableStateOf(false) }
    var testMessage by remember { mutableStateOf<String?>(null) }
    var testSuccess by remember { mutableStateOf(false) }

    val nearbyHosts by remember(context) {
        LanNasScanner.discoverNearbyHosts(context)
    }.collectAsState(initial = emptyList())

    val mountTypes = listOf(
        MountType.SMB,
        MountType.SFTP,
        MountType.FTP,
        MountType.FTPS,
        MountType.ONEDRIVE,
        MountType.GOOGLE_DRIVE
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = FmColors.DialogSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Mount server or cloud",
                color = FmColors.TextPrimary,
                fontSize = 20.sp,
                fontWeight = FontWeight.SemiBold
            )

            // Protocol chips
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                mountTypes.forEach { type ->
                    val isSelected = selectedType == type
                    val icon = when (type) {
                        MountType.SMB -> Icons.Outlined.Storage
                        MountType.SFTP -> Icons.Outlined.Terminal
                        MountType.FTP -> Icons.Outlined.Dns
                        MountType.FTPS -> Icons.Outlined.Lock
                        MountType.ONEDRIVE, MountType.GOOGLE_DRIVE -> Icons.Outlined.Cloud
                        MountType.LOCAL -> Icons.Outlined.Storage
                    }
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .background(if (isSelected) FmColors.AccentBlue else FmColors.SurfaceCard)
                            .clickable {
                                if (type == MountType.GOOGLE_DRIVE) {
                                    onDismiss()
                                    onAddGoogleDrive()
                                } else {
                                    selectedType = type
                                    portText = type.defaultPort.toString()
                                    testMessage = null
                                }
                            }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = if (isSelected) Color.White else FmColors.TextPrimary,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = type.label,
                            color = if (isSelected) Color.White else FmColors.TextPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }

            // Nearby LAN NAS / SFTP / FTP auto-discovery chips
            if (selectedType in setOf(MountType.SMB, MountType.SFTP, MountType.FTP, MountType.FTPS) &&
                nearbyHosts.isNotEmpty()
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Nearby on Wi-Fi",
                        color = FmColors.TextSectionHeader,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        nearbyHosts.forEach { found ->
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(FmColors.SurfaceCard)
                                    .border(1.dp, FmColors.BottomNavBorder, RoundedCornerShape(14.dp))
                                    .clickable {
                                        selectedType = found.suggestedType
                                        host = found.host
                                        portText = found.port.toString()
                                        if (displayName.isBlank()) displayName = found.name
                                    }
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Wifi,
                                    contentDescription = null,
                                    tint = FmColors.AccentBlue,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(
                                    text = "${found.name} (${found.host})",
                                    color = FmColors.TextPrimary,
                                    fontSize = 12.sp
                                )
                            }
                        }
                    }
                }
            }

            OutlinedTextField(
                value = displayName,
                onValueChange = { displayName = it },
                label = { Text("Display name (optional)") },
                placeholder = { Text(if (selectedType == MountType.SMB) "Home NAS" else selectedType.label) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            if (selectedType == MountType.ONEDRIVE) {
                OutlinedTextField(
                    value = accountEmail,
                    onValueChange = { accountEmail = it },
                    label = { Text("Account label / email") },
                    placeholder = { Text("you@outlook.com") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = oneDriveToken,
                    onValueChange = { oneDriveToken = it },
                    label = { Text("Microsoft Graph Bearer Token") },
                    placeholder = { Text("Paste OAuth access token") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    text = "Stored encrypted with Android Keystore AES-256-GCM. Connects directly to Microsoft Graph v1.0.",
                    color = FmColors.TextSecondary,
                    fontSize = 12.sp
                )
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = host,
                        onValueChange = { host = it },
                        label = { Text("Host / IP") },
                        placeholder = { Text("192.168.1.50") },
                        singleLine = true,
                        modifier = Modifier.weight(2f)
                    )
                    OutlinedTextField(
                        value = portText,
                        onValueChange = { portText = it.filter(Char::isDigit) },
                        label = { Text("Port") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                if (selectedType == MountType.SMB) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = shareName,
                            onValueChange = { shareName = it },
                            label = { Text("Share name *") },
                            placeholder = { Text("Public / Media") },
                            singleLine = true,
                            modifier = Modifier.weight(1.4f)
                        )
                        OutlinedTextField(
                            value = domain,
                            onValueChange = { domain = it },
                            label = { Text("Domain") },
                            placeholder = { Text("WORKGROUP") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it },
                    label = { Text(if (selectedType == MountType.SMB) "Username (blank = guest)" else "Username") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                if (selectedType == MountType.SFTP) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Use SSH private key", color = FmColors.TextPrimary, fontSize = 14.sp)
                        Switch(checked = useKeyAuth, onCheckedChange = { useKeyAuth = it })
                    }
                }

                if (selectedType == MountType.SFTP && useKeyAuth) {
                    OutlinedTextField(
                        value = sshPrivateKey,
                        onValueChange = { sshPrivateKey = it },
                        label = { Text("OpenSSH / PEM Private Key") },
                        minLines = 3,
                        maxLines = 5,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = {
                        Text(if (selectedType == MountType.SFTP && useKeyAuth) "Key passphrase (optional)" else "Password")
                    },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                if (selectedType == MountType.FTP || selectedType == MountType.FTPS) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Passive mode (recommended)", color = FmColors.TextPrimary, fontSize = 14.sp)
                        Switch(checked = usePassive, onCheckedChange = { usePassive = it })
                    }
                }
                if (selectedType == MountType.FTPS) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Implicit TLS (port 990)", color = FmColors.TextPrimary, fontSize = 14.sp)
                        Switch(
                            checked = useImplicitTls,
                            onCheckedChange = {
                                useImplicitTls = it
                                portText = if (it) "990" else "21"
                            }
                        )
                    }
                }

                OutlinedTextField(
                    value = basePath,
                    onValueChange = { basePath = it },
                    label = { Text("Initial remote path") },
                    placeholder = { Text("/") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            testMessage?.let { msg ->
                Text(
                    text = msg,
                    color = if (testSuccess) Color(0xFF34C759) else FmColors.DangerRed,
                    fontSize = 13.sp
                )
            }

            fun buildConfig(): SavedMountConfig {
                val resolvedName = displayName.trim().ifBlank {
                    when (selectedType) {
                        MountType.ONEDRIVE -> accountEmail.ifBlank { "OneDrive" }
                        MountType.SMB -> shareName.ifBlank { host.ifBlank { "NAS" } }
                        else -> host.ifBlank { selectedType.label }
                    }
                }
                return SavedMountConfig(
                    type = selectedType,
                    displayName = resolvedName,
                    host = host.trim(),
                    port = portText.toIntOrNull() ?: selectedType.defaultPort,
                    username = username.trim(),
                    domain = domain.trim(),
                    shareName = shareName.trim(),
                    basePath = SavedMountConfig.normalizeRemotePath(basePath),
                    usePassive = usePassive,
                    useImplicitTls = useImplicitTls,
                    useKeyAuth = useKeyAuth,
                    accountEmail = accountEmail.trim()
                )
            }

            fun saveSecretsFor(cfg: SavedMountConfig) {
                if (selectedType == MountType.ONEDRIVE) {
                    MountCredentialStore.putSecret(context, cfg.oauthTokenSecretKey(), oneDriveToken.trim())
                } else {
                    MountCredentialStore.putSecret(context, cfg.passwordSecretKey(), password)
                    if (useKeyAuth && sshPrivateKey.isNotBlank()) {
                        MountCredentialStore.putSecret(context, cfg.sshKeySecretKey(), sshPrivateKey.trim())
                    }
                }
            }

            val canSubmit = when (selectedType) {
                MountType.ONEDRIVE -> oneDriveToken.isNotBlank()
                MountType.SMB -> host.isNotBlank() && shareName.isNotBlank()
                else -> host.isNotBlank()
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    enabled = canSubmit && !testing,
                    onClick = {
                        testing = true
                        testMessage = null
                        val cfg = buildConfig()
                        saveSecretsFor(cfg)
                        scope.launch {
                            val res = MountProviderFactory.create(context, cfg).testConnection()
                            testing = false
                            testSuccess = res.isSuccess
                            testMessage = res.fold(
                                onSuccess = { it },
                                onFailure = { it.message ?: "Connection failed" }
                            )
                            // Clean up temp secrets if user doesn't save
                            if (res.isFailure) {
                                MountCredentialStore.removeSecret(context, cfg.passwordSecretKey())
                                MountCredentialStore.removeSecret(context, cfg.sshKeySecretKey())
                                MountCredentialStore.removeSecret(context, cfg.oauthTokenSecretKey())
                            }
                        }
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    if (testing) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    } else {
                        Text("Test")
                    }
                }

                Button(
                    enabled = canSubmit && !testing,
                    colors = ButtonDefaults.buttonColors(containerColor = FmColors.AccentBlueButton),
                    onClick = {
                        val cfg = buildConfig()
                        saveSecretsFor(cfg)
                        onMountSaved(cfg)
                    },
                    modifier = Modifier.weight(1.4f)
                ) {
                    Text("Save & Mount", color = Color.White)
                }
            }
        }
    }
}
