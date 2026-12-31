package com.example.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.theme.LocalFirstPlayColors

/**
 * Full-screen ambient radial mesh backdrop pairing Emerald + Indigo subtle orbs
 * over deep Obsidian Slate (dark) or crisp Slate-50 (light).
 */
@Composable
fun SaasAmbientBackground(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val extColors = LocalFirstPlayColors.current
    val baseColor = MaterialTheme.colorScheme.background
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(baseColor)
            .drawBehind {
                val primaryRadius = size.maxDimension * 0.58f
                val secondaryRadius = size.maxDimension * 0.52f
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(extColors.ambientPrimaryGlow, Color.Transparent),
                        center = Offset(size.width * 0.14f, size.height * 0.06f),
                        radius = primaryRadius
                    ),
                    radius = primaryRadius,
                    center = Offset(size.width * 0.14f, size.height * 0.06f)
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(extColors.ambientSecondaryGlow, Color.Transparent),
                        center = Offset(size.width * 0.90f, size.height * 0.22f),
                        radius = secondaryRadius
                    ),
                    radius = secondaryRadius,
                    center = Offset(size.width * 0.90f, size.height * 0.22f)
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            extColors.ambientPrimaryGlow.copy(alpha = extColors.ambientPrimaryGlow.alpha * 0.6f),
                            Color.Transparent
                        ),
                        center = Offset(size.width * 0.72f, size.height * 0.92f),
                        radius = secondaryRadius * 0.9f
                    ),
                    radius = secondaryRadius * 0.9f,
                    center = Offset(size.width * 0.72f, size.height * 0.92f)
                )
            },
        content = content
    )
}

/**
 * Glassmorphic Bento card with hairline glowing border, soft elevation,
 * and optional spring press micro-interaction.
 */
@Composable
fun SaasGlassCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(20.dp),
    highlighted: Boolean = false,
    accentColor: Color? = null,
    onClick: (() -> Unit)? = null,
    contentPadding: Dp = 16.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    val extColors = LocalFirstPlayColors.current
    val resolvedAccent = accentColor ?: extColors.accentPrimary
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (onClick != null && isPressed) 0.98f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "saasCardScale"
    )

    val borderBrush = if (highlighted) {
        Brush.linearGradient(
            listOf(
                resolvedAccent.copy(alpha = 0.75f),
                extColors.accentSecondary.copy(alpha = 0.45f)
            )
        )
    } else {
        Brush.verticalGradient(
            listOf(
                extColors.glassBorderTop.copy(alpha = if (extColors.isDark) 0.30f else 1f),
                extColors.borderSubtle
            )
        )
    }

    val cardModifier = modifier
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .let { m ->
            if (onClick != null) {
                m
                    .clip(shape)
                    .clickable(
                        interactionSource = interactionSource,
                        indication = androidx.compose.material3.ripple(),
                        onClick = onClick
                    )
            } else m
        }

    Surface(
        shape = shape,
        color = if (highlighted) {
            resolvedAccent.copy(alpha = if (extColors.isDark) 0.12f else 0.06f)
        } else {
            extColors.cardSurface
        },
        shadowElevation = if (extColors.isDark) 0.dp else if (highlighted) 4.dp else 2.dp,
        border = BorderStroke(if (highlighted) 1.3.dp else 1.dp, borderBrush),
        modifier = cardModifier
    ) {
        Column(
            modifier = Modifier.padding(contentPadding),
            content = content
        )
    }
}

@Composable
fun SaasIconBadge(
    icon: ImageVector,
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 36.dp,
    iconSize: Dp = 18.dp,
    shape: Shape = RoundedCornerShape(11.dp)
) {
    Surface(
        shape = shape,
        color = tint.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, tint.copy(alpha = 0.24f)),
        modifier = modifier.size(size)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(iconSize)
            )
        }
    }
}

@Composable
fun SaasBentoStatTile(
    label: String,
    value: String,
    icon: ImageVector,
    accentColor: Color,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null
) {
    SaasGlassCard(
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        onClick = onClick,
        contentPadding = 12.dp
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            SaasIconBadge(
                icon = icon,
                tint = accentColor,
                size = 30.dp,
                iconSize = 16.dp,
                shape = RoundedCornerShape(9.dp)
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun SaasStatusPill(
    text: String,
    color: Color,
    modifier: Modifier = Modifier,
    showDot: Boolean = true
) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = color.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.28f)),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            if (showDot) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(color)
                )
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = color,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun SaasSectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    badgeText: String? = null,
    badgeColor: Color? = null,
    trailing: (@Composable () -> Unit)? = null
) {
    val extColors = LocalFirstPlayColors.current
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.weight(1f)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!badgeText.isNullOrBlank()) {
                SaasStatusPill(
                    text = badgeText,
                    color = badgeColor ?: extColors.accentSecondary,
                    showDot = false
                )
            }
        }
        if (trailing != null) {
            Spacer(modifier = Modifier.width(8.dp))
            trailing()
        }
    }
}
