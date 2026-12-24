package com.meatproxy.filemanager.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.DriveFileMove
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.UnfoldMore
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.meatproxy.filemanager.data.model.FileItem
import com.meatproxy.filemanager.data.util.FileFormatters
import com.meatproxy.filemanager.ui.motion.FmMotion
import com.meatproxy.filemanager.ui.theme.FmColors
import com.meatproxy.filemanager.ui.theme.FmMaterial
import com.meatproxy.filemanager.ui.theme.GlassRole
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * Tactile GPU-composited spring press scale modifier for Browse tiles and cards (§5.2).
 * Automatically bypassed under Performance Mode / Reduced Motion.
 */
fun Modifier.pressScale(
    interactionSource: MutableInteractionSource,
    pressedScale: Float = 0.96f
): Modifier = composed {
    val reducedMotion = FmMotion.isReducedMotion
    if (reducedMotion) return@composed this

    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) pressedScale else 1f,
        animationSpec = FmMotion.Springs.SnappyControl,
        label = "press_scale"
    )
    this.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

/**
 * Loading state (§1.5): centered gray circular ring-with-dot spinner + "Just a sec…"
 */
@Composable
fun JustASecLoadingState(modifier: Modifier = Modifier) {
    val infiniteTransition = rememberInfiniteTransition(label = "spinner")
    val angle by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(1100, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "spinner_angle"
    )

    val spinnerColor = FmColors.TextSecondary
    Column(
        modifier = modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Canvas(modifier = Modifier.size(34.dp)) {
            val strokePx = 2.5.dp.toPx()
            drawCircle(
                color = spinnerColor.copy(alpha = 0.35f),
                style = Stroke(width = strokePx)
            )
            rotate(angle) {
                drawCircle(
                    color = spinnerColor,
                    radius = 3.dp.toPx(),
                    center = Offset(size.width / 2f, strokePx)
                )
            }
        }
        Spacer(modifier = Modifier.height(14.dp))
        Text(
            text = "Just a sec…",
            color = FmColors.TextSecondary,
            fontSize = 14.sp
        )
    }
}

@Composable
fun EmptyFolderState(
    message: String = "Empty",
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = Icons.Outlined.Folder,
            contentDescription = message,
            tint = FmColors.TextSecondary.copy(alpha = 0.45f),
            modifier = Modifier.size(56.dp)
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = message,
            color = FmColors.TextSecondary,
            fontSize = 14.sp
        )
    }
}

/**
 * GPU-composited HyperOS / iOS spring switch.
 * Uses graphicsLayer translationX + subtle mid-travel pill stretch (zero layout thrash).
 */
@Composable
fun HyperOsSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val reducedMotion = FmMotion.isReducedMotion
    val density = LocalDensity.current
    val trackColor by animateColorAsState(
        targetValue = if (checked) FmColors.SwitchTrackOn else FmColors.SwitchTrackOff,
        animationSpec = tween(if (reducedMotion) 80 else 180),
        label = "switch_track"
    )
    val progress by animateFloatAsState(
        targetValue = if (checked) 1f else 0f,
        animationSpec = FmMotion.floatSpec(FmMotion.Springs.SnappyControl, reducedMotion),
        label = "switch_thumb"
    )
    val startPx = with(density) { 3.dp.toPx() }
    val travelPx = with(density) { 19.dp.toPx() }

    Box(
        modifier = modifier
            .width(46.dp)
            .height(26.dp)
            .clip(RoundedCornerShape(13.dp))
            .background(trackColor)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = { onCheckedChange(!checked) }
            ),
        contentAlignment = Alignment.CenterStart
    ) {
        Box(
            modifier = Modifier
                .size(20.dp)
                .graphicsLayer {
                    val p = progress.coerceIn(0f, 1f)
                    translationX = startPx + p * travelPx
                    val mid = 1f - abs(p - 0.5f) * 2f
                    scaleX = if (reducedMotion) 1f else 1f + mid * 0.14f
                    scaleY = if (reducedMotion) 1f else 1f - mid * 0.06f
                }
                .clip(CircleShape)
                .background(Color.White)
        )
    }
}

/**
 * Interruptible spring-driven modal dialog wrapper (§9.14):
 * Uses a single [Animatable] progress (0f -> 1f) rendered in GPU graphicsLayer so dismissing
 * mid-open smoothly reverses from the exact current scale & alpha without hardcoded delays.
 */
@Composable
private fun AnimatedModalDialog(
    onDismiss: () -> Unit,
    content: @Composable (dismissWithAnimation: () -> Unit) -> Unit
) {
    val reducedMotion = FmMotion.isReducedMotion
    val progress = remember { Animatable(if (reducedMotion) 1f else 0f) }
    val scope = rememberCoroutineScope()
    var isDismissing by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        if (!reducedMotion) {
            progress.animateTo(1f, animationSpec = FmMotion.Springs.ModalSheet)
        }
    }

    val dismissWithAnimation: () -> Unit = {
        if (!isDismissing) {
            isDismissing = true
            if (reducedMotion) {
                onDismiss()
            } else {
                scope.launch {
                    progress.animateTo(0f, animationSpec = FmMotion.Springs.SnappyControl)
                    onDismiss()
                }
            }
        }
    }

    Dialog(
        onDismissRequest = dismissWithAnimation,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = progress.value.coerceIn(0f, 1f) }
                    .background(Color.Black.copy(alpha = 0.58f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = dismissWithAnimation
                    )
            )

            Box(
                modifier = Modifier.graphicsLayer {
                    val p = progress.value.coerceIn(0f, 1f)
                    alpha = p
                    val s = if (reducedMotion) 1f else 0.90f + 0.10f * p
                    scaleX = s
                    scaleY = s
                }
            ) {
                content(dismissWithAnimation)
            }
        }
    }
}

@Composable
fun TextInputModalDialog(
    title: String,
    initialText: String,
    confirmLabel: String = "OK",
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var fieldValue by remember(initialText) {
        mutableStateOf(
            TextFieldValue(
                text = initialText,
                selection = TextRange(0, initialText.length)
            )
        )
    }
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        delay(80)
        focusRequester.requestFocus()
    }

    AnimatedModalDialog(onDismiss = onDismiss) { dismissAnimated ->
        FmGlassSurface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp),
            shape = RoundedCornerShape(28.dp),
            role = GlassRole.POPUP_AND_DIALOG,
            containerColorOverride = FmMaterial.current.dialogContainerColor,
            enableBackdropBlur = false
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 22.dp, vertical = 22.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = title,
                    color = FmColors.TextPrimary,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Medium,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(18.dp))

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .clip(RoundedCornerShape(25.dp))
                        .background(FmColors.SearchFieldBg)
                        .border(2.dp, FmColors.AccentBlue, RoundedCornerShape(25.dp))
                        .padding(horizontal = 18.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    BasicTextField(
                        value = fieldValue,
                        onValueChange = { fieldValue = it },
                        singleLine = true,
                        textStyle = TextStyle(
                            color = FmColors.TextPrimary,
                            fontSize = 16.sp
                        ),
                        cursorBrush = SolidColor(FmColors.AccentBlue),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(
                            onDone = {
                                if (fieldValue.text.isNotBlank()) {
                                    onConfirm(fieldValue.text.trim())
                                }
                            }
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(focusRequester)
                    )
                }

                Spacer(modifier = Modifier.height(22.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(46.dp)
                            .clip(RoundedCornerShape(23.dp))
                            .background(FmColors.DialogCancelBg)
                            .clickable(onClick = dismissAnimated),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Cancel",
                            color = FmColors.TextPrimary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(46.dp)
                            .clip(RoundedCornerShape(23.dp))
                            .background(FmColors.AccentBlueButton)
                            .clickable(enabled = fieldValue.text.isNotBlank()) {
                                onConfirm(fieldValue.text.trim())
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = confirmLabel,
                            color = Color.White,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun ConfirmActionDialog(
    title: String,
    message: String,
    confirmLabel: String,
    destructive: Boolean = false,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    AnimatedModalDialog(onDismiss = onDismiss) { dismissAnimated ->
        FmGlassSurface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp),
            shape = RoundedCornerShape(28.dp),
            role = GlassRole.POPUP_AND_DIALOG,
            containerColorOverride = FmMaterial.current.dialogContainerColor,
            enableBackdropBlur = false
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 22.dp, vertical = 22.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = title,
                    color = FmColors.TextPrimary,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Medium,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = message,
                    color = FmColors.TextSecondary,
                    fontSize = 14.sp,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(22.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(46.dp)
                            .clip(RoundedCornerShape(23.dp))
                            .background(FmColors.DialogCancelBg)
                            .clickable(onClick = dismissAnimated),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(text = "Cancel", color = FmColors.TextPrimary, fontSize = 15.sp)
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(46.dp)
                            .clip(RoundedCornerShape(23.dp))
                            .background(if (destructive) FmColors.DangerRed else FmColors.AccentBlueButton)
                            .clickable(onClick = onConfirm),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = confirmLabel,
                            color = Color.White,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun FileDetailsDialog(
    item: FileItem,
    onDismiss: () -> Unit
) {
    AnimatedModalDialog(onDismiss = onDismiss) { dismissAnimated ->
        FmGlassSurface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp),
            shape = RoundedCornerShape(28.dp),
            role = GlassRole.POPUP_AND_DIALOG,
            containerColorOverride = FmMaterial.current.dialogContainerColor,
            enableBackdropBlur = false
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(22.dp)
            ) {
                Text(
                    text = "Details",
                    color = FmColors.TextPrimary,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Medium
                )
                Spacer(modifier = Modifier.height(14.dp))
                DetailRow("Name", item.name)
                DetailRow("Path", item.path)
                DetailRow(
                    "Size",
                    if (item.isDirectory) FileFormatters.formatItemCount(item.childCount)
                    else item.formattedSize.ifEmpty { FileFormatters.formatFileSize(item.sizeBytes) }
                )
                DetailRow("Modified", FileFormatters.formatFolderDate(item.lastModifiedMs))
                DetailRow("Type", item.mimeType)
                Spacer(modifier = Modifier.height(18.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                        .clip(RoundedCornerShape(22.dp))
                        .background(FmColors.AccentBlueButton)
                        .clickable(onClick = dismissAnimated),
                    contentAlignment = Alignment.Center
                ) {
                    Text("OK", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                }
            }
        }
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
    Column(modifier = Modifier.padding(vertical = 4.dp)) {
        Text(text = label, color = FmColors.TextSectionHeader, fontSize = 12.sp)
        Text(text = value, color = FmColors.TextPrimary, fontSize = 14.sp)
    }
}

@Composable
fun SelectionBottomActionBar(
    selectedCount: Int,
    onFavorite: () -> Unit,
    onCopy: () -> Unit,
    onMove: () -> Unit,
    onRename: (() -> Unit)?,
    onDelete: () -> Unit,
    onTools: (() -> Unit)?,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = FmColors.SelectionBarBg,
        shadowElevation = 12.dp
    ) {
        Column(modifier = Modifier.navigationBarsPadding()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "$selectedCount selected",
                    color = FmColors.TextPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium
                )
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Clear selection",
                    tint = FmColors.TextSecondary,
                    modifier = Modifier
                        .size(22.dp)
                        .clickable(onClick = onCancel)
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                ActionBarButton(Icons.Outlined.FavoriteBorder, "Favorite", onFavorite)
                ActionBarButton(Icons.Outlined.ContentCopy, "Copy", onCopy)
                ActionBarButton(Icons.AutoMirrored.Outlined.DriveFileMove, "Move", onMove)
                if (onRename != null) {
                    ActionBarButton(Icons.Outlined.Edit, "Rename", onRename)
                }
                ActionBarButton(Icons.Outlined.Delete, "Delete", onDelete, tint = FmColors.DangerRed)
                if (onTools != null) {
                    ActionBarButton(Icons.Outlined.Info, "Tools", onTools)
                }
            }
        }
    }
}

@Composable
private fun ActionBarButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    tint: Color = FmColors.TextPrimary
) {
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(imageVector = icon, contentDescription = label, tint = tint, modifier = Modifier.size(20.dp))
        Spacer(modifier = Modifier.height(3.dp))
        Text(text = label, color = tint, fontSize = 11.sp)
    }
}

@Composable
fun StoragePermissionBanner(
    onGrantClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    FmCardContainer(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 8.dp),
        cornerRadius = 18.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Storage access needed",
                    color = FmColors.TextPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "Allow access to browse and manage your device files offline.",
                    color = FmColors.TextSecondary,
                    fontSize = 12.sp
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(18.dp))
                    .background(FmColors.AccentBlueButton)
                    .clickable(onClick = onGrantClick)
                    .padding(horizontal = 14.dp, vertical = 8.dp)
            ) {
                Text(text = "Allow", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            }
        }
    }
}

@Composable
fun FastScrollHandle(
    visible: Boolean,
    modifier: Modifier = Modifier
) {
    val reducedMotion = FmMotion.isReducedMotion
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(FmMotion.fadeSpec(150, reducedMotion)),
        exit = fadeOut(FmMotion.fadeSpec(250, reducedMotion)),
        modifier = modifier
    ) {
        FmGlassSurface(
            modifier = Modifier
                .padding(end = 6.dp)
                .size(34.dp),
            shape = CircleShape,
            role = GlassRole.FLOATING_CHROME,
            containerColorOverride = FmColors.FastScrollerBg
        ) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.UnfoldMore,
                    contentDescription = null,
                    tint = FmColors.FastScrollerIcon,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}
