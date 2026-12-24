package com.meatproxy.filemanager.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meatproxy.filemanager.ui.theme.FmColors

/**
 * Draw-phase HyperOS collapsing top bar (§1.5, §9.1).
 * Reads [collapseFraction] inside graphicsLayer/drawBehind so scrolling causes
 * ZERO recompositions per frame (locked 60 FPS).
 */
@Composable
fun HyperOsTopBar(
    title: String,
    subtitle: String? = null,
    collapseFraction: () -> Float = { 0f },
    alignCollapsedLeft: Boolean = false,
    showBack: Boolean = false,
    onBack: () -> Unit = {},
    actions: @Composable RowScope.(bgAlphaProvider: () -> Float) -> Unit = {}
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        FmColors.Background,
                        FmColors.Background.copy(alpha = 0.96f),
                        FmColors.Background.copy(alpha = 0.85f)
                    )
                )
            )
            .statusBarsPadding()
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .padding(horizontal = 14.dp)
        ) {
            Row(
                modifier = Modifier.align(Alignment.CenterStart),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (showBack) {
                    ToolbarCircleButton(
                        icon = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                        contentDescription = "Back",
                        bgAlpha = collapseFraction,
                        onClick = onBack,
                        iconSizeDp = 26
                    )
                }
                if (alignCollapsedLeft) {
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = title,
                        color = FmColors.TextPrimary.copy(alpha = 0.9f),
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.graphicsLayer {
                            alpha = collapseFraction().coerceIn(0f, 1f)
                        }
                    )
                }
            }

            if (!alignCollapsedLeft) {
                Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(horizontal = 64.dp)
                        .graphicsLayer {
                            val p = collapseFraction().coerceIn(0f, 1f)
                            alpha = p
                            translationY = (1f - p) * 10f
                        },
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = title,
                        color = FmColors.TextPrimary,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (!subtitle.isNullOrBlank()) {
                        Text(
                            text = subtitle,
                            color = FmColors.TextSecondary,
                            fontSize = 12.sp,
                            maxLines = 1
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.align(Alignment.CenterEnd),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                actions(collapseFraction)
            }
        }
    }
}

@Composable
fun LargePageTitle(
    title: String,
    collapseFraction: () -> Float = { 0f },
    modifier: Modifier = Modifier
) {
    Text(
        text = title,
        color = FmColors.TextPrimary,
        fontSize = 30.sp,
        fontWeight = FontWeight.Normal,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier
            .padding(horizontal = 20.dp)
            .padding(top = 4.dp, bottom = 14.dp)
            .graphicsLayer {
                val p = collapseFraction().coerceIn(0f, 1f)
                alpha = (1f - p * 1.4f).coerceIn(0f, 1f)
                val s = 1f - p * 0.12f
                scaleX = s
                scaleY = s
            }
    )
}

@Composable
fun ToolbarCircleButton(
    icon: ImageVector,
    contentDescription: String,
    bgAlpha: () -> Float,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    iconSizeDp: Int = 22
) {
    val buttonBg = FmColors.ToolbarButtonBg
    Box(
        modifier = modifier
            .size(40.dp)
            .clip(CircleShape)
            .drawBehind {
                val a = bgAlpha().coerceIn(0f, 1f)
                if (a > 0.01f) {
                    drawCircle(color = buttonBg.copy(alpha = a))
                }
            }
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = FmColors.TextPrimary,
            modifier = Modifier.size(iconSizeDp.dp)
        )
    }
}
