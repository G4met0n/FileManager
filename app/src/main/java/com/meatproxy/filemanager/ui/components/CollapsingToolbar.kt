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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meatproxy.filemanager.ui.motion.FmMotion
import com.meatproxy.filemanager.ui.theme.FmColors
import com.meatproxy.filemanager.ui.theme.FmMaterial
import com.meatproxy.filemanager.ui.theme.GlassRole
import com.meatproxy.filemanager.ui.theme.LocalHazeState
import com.meatproxy.filemanager.ui.theme.VisualStyle
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeChild

/**
 * Draw-phase HyperOS 4 collapsing top bar (§1.5, §9.1).
 * Reads [collapseFraction] strictly inside graphicsLayer/drawBehind so scrolling causes
 * ZERO recompositions per frame (locked 60/120 FPS).
 * In Frosted/Liquid Glass modes, progressively reveals a translucent blurred backdrop
 * with hairline bottom edge as the user scrolls past the large title.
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
    val material = FmMaterial.current
    val hazeState = LocalHazeState.current
    val bgColor = FmColors.Background
    val isGlass = material.effectiveStyle != VisualStyle.STANDARD
    val topBarTint = material.topBarContainerColor
    val bottomEdgeColor = material.borderBottomEdge
    val shouldBlur = material.blurEnabledFor(GlassRole.TOP_BAR) &&
        hazeState != null &&
        topBarTint != Color.Unspecified
    val resolvedTopBarTint = if (!shouldBlur && isGlass && topBarTint != Color.Unspecified) {
        topBarTint.copy(alpha = topBarTint.alpha.coerceAtLeast(0.88f))
    } else {
        topBarTint
    }

    val hazeStyle = remember(shouldBlur, resolvedTopBarTint, material.blurRadius, material.noiseFactor) {
        if (!shouldBlur) null
        else HazeStyle(
            backgroundColor = resolvedTopBarTint,
            tint = HazeTint(color = resolvedTopBarTint),
            blurRadius = material.blurRadius,
            noiseFactor = material.noiseFactor
        )
    }

    // Smooth non-linear S-curve for collapsed title & button pill reveal
    val chromeAlphaProvider: () -> Float = remember(collapseFraction) {
        { FmMotion.smoothstep(0.20f, 0.92f, collapseFraction()) }
    }

    Box(modifier = Modifier.fillMaxWidth()) {
        // Glass backdrop layer: fades in continuously with scroll progress (0 cost when alpha == 0)
        if (isGlass) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .graphicsLayer { alpha = chromeAlphaProvider() }
                    .let { m ->
                        if (hazeState != null && hazeStyle != null) {
                            m.hazeChild(state = hazeState, style = hazeStyle)
                        } else {
                            m.background(resolvedTopBarTint)
                        }
                    }
                    .drawBehind {
                        drawLine(
                            color = bottomEdgeColor,
                            start = Offset(0f, size.height),
                            end = Offset(size.width, size.height),
                            strokeWidth = 0.75.dp.toPx()
                        )
                    }
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .let { m ->
                    if (!isGlass) {
                        m.background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    bgColor,
                                    bgColor.copy(alpha = 0.96f),
                                    bgColor.copy(alpha = 0.85f)
                                )
                            )
                        )
                    } else {
                        // Subtle top status-bar readability gradient when unscrolled
                        m.drawBehind {
                            val unscrolled = 1f - chromeAlphaProvider()
                            if (unscrolled > 0.01f) {
                                drawRect(
                                    brush = Brush.verticalGradient(
                                        colors = listOf(
                                            bgColor.copy(alpha = 0.92f * unscrolled),
                                            bgColor.copy(alpha = 0.70f * unscrolled),
                                            Color.Transparent
                                        )
                                    )
                                )
                            }
                        }
                    }
                }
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
                            bgAlpha = chromeAlphaProvider,
                            onClick = onBack,
                            iconSizeDp = 26
                        )
                    }
                    if (alignCollapsedLeft) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = title,
                            color = FmColors.TextPrimary.copy(alpha = 0.92f),
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.graphicsLayer {
                                val p = chromeAlphaProvider()
                                alpha = p
                                translationY = (1f - p) * 10f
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
                                val p = chromeAlphaProvider()
                                alpha = p
                                translationY = (1f - p) * 12f
                                val s = 0.94f + 0.06f * p
                                scaleX = s
                                scaleY = s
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
                    actions(chromeAlphaProvider)
                }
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
                alpha = (1f - p * 1.35f).coerceIn(0f, 1f)
                val s = 1f - p * 0.14f
                scaleX = s
                scaleY = s
                translationY = -p * 14f
                transformOrigin = TransformOrigin(0f, 0.5f)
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
    val material = FmMaterial.current
    val buttonBg = if (material.effectiveStyle == VisualStyle.STANDARD) {
        FmColors.ToolbarButtonBg
    } else {
        material.chromeContainerColor
    }
    val rimColor = material.borderTopHighlight
    val drawRim = material.effectiveStyle != VisualStyle.STANDARD

    Box(
        modifier = modifier
            .size(40.dp)
            .clip(CircleShape)
            .drawBehind {
                val a = bgAlpha().coerceIn(0f, 1f)
                if (a > 0.01f) {
                    drawCircle(color = buttonBg.copy(alpha = buttonBg.alpha * a))
                    if (drawRim) {
                        drawCircle(
                            color = rimColor.copy(alpha = rimColor.alpha * a),
                            style = androidx.compose.ui.graphics.drawscope.Stroke(width = 0.8.dp.toPx())
                        )
                    }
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
