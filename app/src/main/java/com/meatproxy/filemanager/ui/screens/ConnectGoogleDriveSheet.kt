package com.meatproxy.filemanager.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meatproxy.filemanager.data.drive.GoogleDriveAccount
import com.meatproxy.filemanager.data.drive.GoogleDriveAuthManager
import com.meatproxy.filemanager.data.drive.GoogleDriveRepository
import com.meatproxy.filemanager.ui.theme.FmColors

/**
 * Native multi-account Google Drive OAuth 2.0 PKCE setup sheet with an interactive,
 * step-by-step free ($0, no credit card) setup tutorial and 1-tap copy helpers.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConnectGoogleDriveSheet(
    connectedAccounts: List<GoogleDriveAccount>,
    onStartSignIn: (String) -> Unit,
    onDisconnectAccount: (String) -> Unit,
    onNotify: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val savedClientId = remember(context) { GoogleDriveAuthManager.getSavedClientId(context) }
    var clientId by remember { mutableStateOf(savedClientId) }
    var showTutorial by remember { mutableStateOf(savedClientId.isBlank()) }

    val packageName = context.packageName
    val signingSha1 = remember(context) { GoogleDriveRepository.getSigningSha1(context) }

    fun copyToClipboard(label: String, value: String) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        cm?.setPrimaryClip(ClipData.newPlainText(label, value))
        onNotify("Copied $label")
    }

    fun openBrowserUrl(url: String) {
        runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        }.onFailure {
            onNotify("Could not open browser")
        }
    }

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
                text = "Connect Google Drive",
                color = FmColors.TextPrimary,
                fontSize = 20.sp,
                fontWeight = FontWeight.SemiBold
            )

            Text(
                text = "Mount one or more Google Drive accounts as full browsable folders (100% free, no credit card required). Refresh tokens are encrypted in Android Keystore.",
                color = FmColors.TextSecondary,
                fontSize = 13.sp,
                lineHeight = 18.sp
            )

            // Already-connected accounts
            if (connectedAccounts.isNotEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(FmColors.SurfaceCard)
                        .padding(vertical = 4.dp)
                ) {
                    connectedAccounts.forEach { acc ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(acc.email, color = FmColors.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                                Text(acc.quotaSubtitle, color = FmColors.TextSecondary, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            IconButton(onClick = { onDisconnectAccount(acc.email) }, modifier = Modifier.size(34.dp)) {
                                Icon(Icons.Outlined.Delete, contentDescription = "Disconnect", tint = FmColors.DangerRed, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }

            // OAuth Client ID input
            OutlinedTextField(
                value = clientId,
                onValueChange = { clientId = it },
                label = { Text("Google Android OAuth Client ID") },
                placeholder = { Text("123456789-xxxx.apps.googleusercontent.com") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Button(
                enabled = clientId.trim().endsWith(".apps.googleusercontent.com"),
                colors = ButtonDefaults.buttonColors(containerColor = FmColors.AccentBlueButton),
                onClick = {
                    val trimmed = clientId.trim()
                    GoogleDriveAuthManager.saveClientId(context, trimmed)
                    onDismiss()
                    onStartSignIn(trimmed)
                },
                modifier = Modifier.fillMaxWidth().height(48.dp)
            ) {
                Text(
                    text = if (connectedAccounts.isEmpty()) "Sign in with Google" else "Add Another Google Account",
                    color = Color.White,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium
                )
            }

            // Collapsible step-by-step free setup tutorial
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(FmColors.SurfaceCard)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showTutorial = !showTutorial }
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.HelpOutline,
                        contentDescription = null,
                        tint = FmColors.AccentBlue,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "How to get a free Client ID (60 sec)",
                            color = FmColors.TextPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "One-time setup · Free forever · No billing",
                            color = FmColors.TextSecondary,
                            fontSize = 12.sp
                        )
                    }
                    Icon(
                        imageVector = if (showTutorial) Icons.Rounded.KeyboardArrowDown else Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = null,
                        tint = FmColors.TextSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }

                AnimatedVisibility(visible = showTutorial) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            .padding(bottom = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        TutorialStep(
                            number = "1",
                            title = "Create a free Google Cloud project",
                            body = "Open Google Cloud Console, sign in with any Google account, and click 'New Project' (no credit card or billing required)."
                        )
                        OutlinedButton(
                            onClick = { openBrowserUrl("https://console.cloud.google.com/projectcreate") },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.AutoMirrored.Outlined.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Open Google Cloud Console", fontSize = 13.sp)
                        }

                        TutorialStep(
                            number = "2",
                            title = "Enable Google Drive API",
                            body = "In your project, open the Google Drive API library page and tap 'Enable'."
                        )
                        OutlinedButton(
                            onClick = { openBrowserUrl("https://console.cloud.google.com/apis/library/drive.googleapis.com") },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.AutoMirrored.Outlined.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Enable Google Drive API", fontSize = 13.sp)
                        }

                        TutorialStep(
                            number = "3",
                            title = "Configure OAuth Consent Screen",
                            body = "Open 'Google Auth Platform → Overview' (or 'OAuth consent screen'), choose 'External', fill in any app name, then under 'Audience → Test users' add your Gmail address(es) (up to 100 free accounts)."
                        )

                        TutorialStep(
                            number = "4",
                            title = "Create Android OAuth Client & Enable Custom URI",
                            body = "Go to 'Clients → Create Client', set Application type to 'Android', and paste these two exact values. IMPORTANT: After creating (or inside the client's page), expand 'Advanced settings', check 'Enable custom URI scheme', and tap 'Save' (wait ~2 min for Google to apply it)."
                        )

                        CopyableValueBox(
                            label = "Package name",
                            value = packageName,
                            onCopy = { copyToClipboard("Package name", packageName) }
                        )
                        CopyableValueBox(
                            label = "SHA-1 certificate fingerprint",
                            value = signingSha1,
                            onCopy = { copyToClipboard("SHA-1", signingSha1) }
                        )

                        OutlinedButton(
                            onClick = { openBrowserUrl("https://console.cloud.google.com/apis/credentials") },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.AutoMirrored.Outlined.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Open Credentials Page", fontSize = 13.sp)
                        }

                        TutorialStep(
                            number = "5",
                            title = "Paste your Client ID above & Sign in",
                            body = "Copy the generated Client ID (ending in .apps.googleusercontent.com), paste it above, and tap 'Sign in with Google'. If Google shows an 'unverified app' warning, tap 'Advanced → Continue'. You only ever need to do this once!"
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TutorialStep(
    number: String,
    title: String,
    body: String
) {
    Row(verticalAlignment = Alignment.Top) {
        Box(
            modifier = Modifier
                .size(22.dp)
                .clip(CircleShape)
                .background(FmColors.AccentBlue),
            contentAlignment = Alignment.Center
        ) {
            Text(number, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = FmColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            Spacer(modifier = Modifier.height(2.dp))
            Text(body, color = FmColors.TextSecondary, fontSize = 12.sp, lineHeight = 17.sp)
        }
    }
}

@Composable
private fun CopyableValueBox(
    label: String,
    value: String,
    onCopy: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(FmColors.Background)
            .clickable(onClick = onCopy)
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(label, color = FmColors.TextSecondary, fontSize = 11.sp)
            Text(
                text = value,
                color = FmColors.TextPrimary,
                fontSize = 12.sp,
                fontFamily = FontFamily.Monospace,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        IconButton(onClick = onCopy, modifier = Modifier.size(32.dp)) {
            Icon(
                imageVector = Icons.Outlined.ContentCopy,
                contentDescription = "Copy $label",
                tint = FmColors.AccentBlue,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}
