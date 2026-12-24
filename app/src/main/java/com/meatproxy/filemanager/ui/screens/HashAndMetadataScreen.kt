package com.meatproxy.filemanager.ui.screens

import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meatproxy.filemanager.data.tools.AudioTagData
import com.meatproxy.filemanager.data.tools.FileHashes
import com.meatproxy.filemanager.data.tools.HashAndHeaderEngine
import com.meatproxy.filemanager.data.tools.MetadataEngine
import com.meatproxy.filemanager.data.tools.PhotoExifData
import com.meatproxy.filemanager.data.util.FileFormatters
import com.meatproxy.filemanager.ui.components.HyperOsTopBar
import com.meatproxy.filemanager.ui.theme.FmColors
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun HashAndMetadataScreen(
    filePath: String,
    onNotify: (String) -> Unit,
    onBack: () -> Unit
) {
    val file = remember(filePath) { File(filePath) }
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()

    var selectedTab by remember { mutableIntStateOf(0) } // 0 = Checksums & Header, 1 = Metadata
    var hashes by remember { mutableStateOf<FileHashes?>(null) }
    var hashProgress by remember { mutableFloatStateOf(0f) }
    var compareInput by remember { mutableStateOf("") }
    val headerInfo = remember(filePath) { HashAndHeaderEngine.inspectHeader(file) }

    // Metadata states
    val isPhoto = remember(filePath) { MetadataEngine.isEditablePhoto(file) }
    val isAudio = remember(filePath) { MetadataEngine.isEditableAudio(file) }
    var photoExif by remember { mutableStateOf<PhotoExifData?>(null) }
    var photoDateInput by remember { mutableStateOf("") }
    var audioTags by remember { mutableStateOf(AudioTagData()) }
    var genericDateInput by remember(filePath) {
        mutableStateOf(SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date(file.lastModified())))
    }

    val coverPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            }.getOrNull()?.let { bytes ->
                audioTags = audioTags.copy(albumArtBytes = bytes)
            }
        }
    }

    LaunchedEffect(filePath) {
        HashAndHeaderEngine.computeAllHashes(file) { p -> hashProgress = p }
            .onSuccess { hashes = it }
        if (isPhoto) {
            val exif = MetadataEngine.readPhotoExif(file)
            photoExif = exif
            photoDateInput = exif.dateTimeOriginal
        } else if (isAudio) {
            audioTags = MetadataEngine.readAudioTags(file)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(FmColors.Background)
            .navigationBarsPadding()
    ) {
        HyperOsTopBar(
            title = file.name,
            subtitle = FileFormatters.formatFileSize(file.length()),
            collapseFraction = { 1f },
            showBack = true,
            onBack = onBack
        )

        // Segmented tab bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 8.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(FmColors.SurfaceCard)
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            listOf("Checksums & Header", "Metadata").forEachIndexed { idx, label ->
                val selected = selectedTab == idx
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(36.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (selected) FmColors.AccentBlue else Color.Transparent)
                        .clickable { selectedTab = idx },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        color = if (selected) Color.White else FmColors.TextSecondary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (selectedTab == 0) {
                // Header / Magic Bytes Card
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(FmColors.SurfaceCard)
                        .padding(16.dp)
                ) {
                    Text("File header signature", color = FmColors.TextSectionHeader, fontSize = 13.sp)
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = headerInfo.detectedFormat,
                        color = FmColors.TextPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (headerInfo.extensionMismatch) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(FmColors.AmberBreadcrumbBg)
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.WarningAmber,
                                contentDescription = null,
                                tint = FmColors.AmberBreadcrumbText,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Extension .${file.extension} does not match header signature",
                                color = FmColors.AmberBreadcrumbText,
                                fontSize = 12.sp
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = headerInfo.hexPreview.ifEmpty { "(Empty file)" },
                        color = FmColors.TextSecondary,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        lineHeight = 16.sp
                    )
                    if (headerInfo.asciiPreview.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "ASCII: ${headerInfo.asciiPreview}",
                            color = FmColors.TextPrimary,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp
                        )
                    }
                }

                // Checksums Card
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(FmColors.SurfaceCard)
                        .padding(16.dp)
                ) {
                    Text("Checksums", color = FmColors.TextSectionHeader, fontSize = 13.sp)
                    Spacer(modifier = Modifier.height(10.dp))

                    val currentHashes = hashes
                    if (currentHashes == null) {
                        Text(
                            text = "Computing hashes… ${(hashProgress * 100).toInt()}%",
                            color = FmColors.TextSecondary,
                            fontSize = 13.sp
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        LinearProgressIndicator(
                            progress = { hashProgress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp)),
                            color = FmColors.AccentBlue,
                            trackColor = FmColors.SearchFieldBg
                        )
                    } else {
                        HashRow("MD5", currentHashes.md5) {
                            clipboard.setText(AnnotatedString(currentHashes.md5))
                            onNotify("MD5 copied")
                        }
                        HashRow("SHA-1", currentHashes.sha1) {
                            clipboard.setText(AnnotatedString(currentHashes.sha1))
                            onNotify("SHA-1 copied")
                        }
                        HashRow("SHA-256", currentHashes.sha256) {
                            clipboard.setText(AnnotatedString(currentHashes.sha256))
                            onNotify("SHA-256 copied")
                        }
                        HashRow("SHA-512", currentHashes.sha512) {
                            clipboard.setText(AnnotatedString(currentHashes.sha512))
                            onNotify("SHA-512 copied")
                        }

                        Spacer(modifier = Modifier.height(14.dp))
                        Text("Verify against expected hash", color = FmColors.TextSectionHeader, fontSize = 13.sp)
                        Spacer(modifier = Modifier.height(6.dp))
                        MetaInputBox(
                            value = compareInput,
                            placeholder = "Paste MD5 / SHA-1 / SHA-256 / SHA-512…",
                            onValueChange = { compareInput = it }
                        )
                        if (compareInput.isNotBlank()) {
                            Spacer(modifier = Modifier.height(8.dp))
                            val matchedAlgo = HashAndHeaderEngine.matchHash(currentHashes, compareInput)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = if (matchedAlgo != null) Icons.Outlined.CheckCircle else Icons.Outlined.ErrorOutline,
                                    contentDescription = null,
                                    tint = if (matchedAlgo != null) FmColors.ApkGreen else FmColors.DangerRed,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (matchedAlgo != null) "Verified! Matches $matchedAlgo" else "Mismatch — hash does not match",
                                    color = if (matchedAlgo != null) FmColors.ApkGreen else FmColors.DangerRed,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }
                }
            } else {
                // Tab 2: Metadata Editor
                when {
                    isPhoto -> {
                        val exif = photoExif
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(20.dp))
                                .background(FmColors.SurfaceCard)
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text("Photo EXIF", color = FmColors.TextSectionHeader, fontSize = 13.sp)
                            if (exif != null) {
                                Text("Camera: ${exif.cameraMakeModel}", color = FmColors.TextPrimary, fontSize = 14.sp)
                                Text("Dimensions: ${exif.dimensions}", color = FmColors.TextPrimary, fontSize = 14.sp)
                                Text(
                                    text = if (exif.hasGps) "GPS location: Present" else "GPS location: None",
                                    color = if (exif.hasGps) FmColors.AmberBreadcrumbText else FmColors.TextSecondary,
                                    fontSize = 14.sp
                                )
                            }
                            Text("Capture timestamp (yyyy:MM:dd HH:mm:ss)", color = FmColors.TextSectionHeader, fontSize = 12.sp)
                            MetaInputBox(
                                value = photoDateInput,
                                placeholder = "2026:12:23 19:53:00",
                                onValueChange = { photoDateInput = it }
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(44.dp)
                                        .clip(RoundedCornerShape(22.dp))
                                        .background(FmColors.AccentBlueButton)
                                        .clickable {
                                            scope.launch {
                                                MetadataEngine.updatePhotoTimestamp(file, photoDateInput)
                                                    .onSuccess {
                                                        photoExif = MetadataEngine.readPhotoExif(file)
                                                        onNotify("Photo timestamp updated")
                                                    }
                                                    .onFailure { onNotify(it.message ?: "Invalid timestamp") }
                                            }
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text("Save timestamp", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                                }
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(44.dp)
                                        .clip(RoundedCornerShape(22.dp))
                                        .background(FmColors.DangerRed)
                                        .clickable {
                                            scope.launch {
                                                MetadataEngine.stripPhotoExifAndGps(file)
                                                    .onSuccess {
                                                        photoExif = MetadataEngine.readPhotoExif(file)
                                                        onNotify("Stripped EXIF & GPS tags")
                                                    }
                                                    .onFailure { onNotify(it.message ?: "Strip failed") }
                                            }
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text("Strip EXIF/GPS", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                                }
                            }
                        }
                    }

                    isAudio -> {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(20.dp))
                                .background(FmColors.SurfaceCard)
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text("Audio Tags (${file.extension.uppercase(Locale.US)})", color = FmColors.TextSectionHeader, fontSize = 13.sp)

                            if (file.extension.equals("mp3", ignoreCase = true)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    val artBitmap = remember(audioTags.albumArtBytes) {
                                        audioTags.albumArtBytes?.let {
                                            runCatching { BitmapFactory.decodeByteArray(it, 0, it.size)?.asImageBitmap() }.getOrNull()
                                        }
                                    }
                                    Box(
                                        modifier = Modifier
                                            .size(64.dp)
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(FmColors.SearchFieldBg),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (artBitmap != null) {
                                            Image(
                                                bitmap = artBitmap,
                                                contentDescription = "Album art",
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.fillMaxSize()
                                            )
                                        } else {
                                            Icon(Icons.Outlined.MusicNote, contentDescription = null, tint = FmColors.TextSecondary)
                                        }
                                    }
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Row(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(18.dp))
                                            .background(FmColors.SearchFieldBg)
                                            .clickable { coverPicker.launch("image/*") }
                                            .padding(horizontal = 14.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(Icons.Outlined.Image, contentDescription = null, tint = FmColors.AccentBlue, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Change album art", color = FmColors.AccentBlue, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                                    }
                                }
                            }

                            MetaInputBox(audioTags.title, "Title") { audioTags = audioTags.copy(title = it) }
                            MetaInputBox(audioTags.artist, "Artist") { audioTags = audioTags.copy(artist = it) }
                            MetaInputBox(audioTags.album, "Album") { audioTags = audioTags.copy(album = it) }
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                MetaInputBox(audioTags.year, "Year", Modifier.weight(1f)) { audioTags = audioTags.copy(year = it) }
                                MetaInputBox(audioTags.track, "Track", Modifier.weight(1f)) { audioTags = audioTags.copy(track = it) }
                            }

                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(46.dp)
                                    .clip(RoundedCornerShape(23.dp))
                                    .background(FmColors.AccentBlueButton)
                                    .clickable {
                                        scope.launch {
                                            MetadataEngine.writeAudioTags(file, audioTags)
                                                .onSuccess { onNotify("Audio tags saved") }
                                                .onFailure { onNotify(it.message ?: "Save failed") }
                                        }
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Text("Save tags", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                            }
                        }
                    }

                    else -> {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(20.dp))
                                .background(FmColors.SurfaceCard)
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text("File timestamp", color = FmColors.TextSectionHeader, fontSize = 13.sp)
                            Text("Path: ${file.absolutePath}", color = FmColors.TextSecondary, fontSize = 12.sp)
                            MetaInputBox(
                                value = genericDateInput,
                                placeholder = "yyyy-MM-dd HH:mm:ss",
                                onValueChange = { genericDateInput = it }
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(44.dp)
                                    .clip(RoundedCornerShape(22.dp))
                                    .background(FmColors.AccentBlueButton)
                                    .clickable {
                                        val parsed = runCatching {
                                            SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).parse(genericDateInput.trim())
                                        }.getOrNull()
                                        if (parsed != null && file.setLastModified(parsed.time)) {
                                            onNotify("Modified timestamp updated")
                                        } else {
                                            onNotify("Use format yyyy-MM-dd HH:mm:ss")
                                        }
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Text("Update timestamp", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                            }
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun HashRow(label: String, value: String, onCopy: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(label, color = FmColors.TextSectionHeader, fontSize = 11.sp, fontWeight = FontWeight.Medium)
            Text(
                text = value,
                color = FmColors.TextPrimary,
                fontFamily = FontFamily.Monospace,
                fontSize = 11.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Icon(
            imageVector = Icons.Outlined.ContentCopy,
            contentDescription = "Copy $label",
            tint = FmColors.AccentBlue,
            modifier = Modifier
                .size(20.dp)
                .clickable(onClick = onCopy)
        )
    }
}

@Composable
private fun MetaInputBox(
    value: String,
    placeholder: String,
    modifier: Modifier = Modifier,
    onValueChange: (String) -> Unit
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(44.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(FmColors.SearchFieldBg)
            .border(1.dp, FmColors.Divider, RoundedCornerShape(22.dp))
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        if (value.isEmpty()) {
            Text(placeholder, color = FmColors.TextSecondary, fontSize = 13.sp, maxLines = 1)
        }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            textStyle = TextStyle(color = FmColors.TextPrimary, fontSize = 14.sp),
            cursorBrush = SolidColor(FmColors.AccentBlue),
            modifier = Modifier.fillMaxWidth()
        )
    }
}
