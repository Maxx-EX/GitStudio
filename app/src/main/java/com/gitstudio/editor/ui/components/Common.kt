package com.gitstudio.editor.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.RemoveCircleOutline
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gitstudio.editor.data.FileChange
import com.gitstudio.editor.ui.theme.GitTheme

/**
 * 液态玻璃面板：浅色情况下用「上亮下淡」的竖向渐变模拟玻璃折射，
 * 顶部一条高光描边，底部一圈极淡阴影，让浮层从背景里轻轻托起来。
 */
@Composable
fun GlassPanel(
    modifier: Modifier = Modifier,
    corner: Dp = 22.dp,
    tint: Color? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val palette = GitTheme.palette
    val shape = RoundedCornerShape(corner)
    val base = tint ?: palette.surfaceRaised
    val light = palette.background.luminance() < 0.4f
    Box(
        modifier = modifier
            .shadow(
                elevation = 10.dp,
                shape = shape,
                ambientColor = Color.Black.copy(alpha = 0.12f),
                spotColor = Color.Black.copy(alpha = 0.12f)
            )
            .clip(shape)
            .background(
                Brush.verticalGradient(
                    listOf(
                        base.copy(alpha = if (light) 0.92f else 0.95f),
                        base.copy(alpha = if (light) 0.72f else 0.86f)
                    )
                )
            )
            .border(
                width = 1.dp,
                brush = Brush.verticalGradient(
                    listOf(
                        Color.White.copy(alpha = if (light) 0.22f else 0.85f),
                        Color.White.copy(alpha = if (light) 0.05f else 0.28f)
                    )
                ),
                shape = shape
            )
    ) {
        content()
    }
}

@Composable
fun SectionCard(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    trailing: (@Composable () -> Unit)? = null,
    content: @Composable () -> Unit
) {
    val palette = GitTheme.palette
    val shape = RoundedCornerShape(20.dp)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .shadow(3.dp, shape, ambientColor = Color.Black.copy(alpha = 0.05f), spotColor = Color.Black.copy(alpha = 0.05f))
            .clip(shape)
            .background(
                Brush.verticalGradient(listOf(palette.surfaceRaised, palette.surface))
            )
            .border(1.dp, palette.divider.copy(alpha = 0.55f), shape)
            .padding(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // 标题前的一小段主色竖条，让分区有起手势
            Box(
                Modifier
                    .width(3.dp)
                    .height(14.dp)
                    .background(palette.primary.copy(alpha = 0.55f), RoundedCornerShape(2.dp))
            )
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleSmall,
                    color = palette.text
                )
                if (subtitle != null) {
                    Text(
                        subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textTertiary
                    )
                }
            }
            trailing?.invoke()
        }
        Spacer(Modifier.height(10.dp))
        content()
    }
}

@Composable
fun Pill(
    text: String,
    color: Color,
    background: Color,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .background(background, RoundedCornerShape(8.dp))
            .padding(horizontal = 8.dp, vertical = 3.dp)
    ) {
        Text(
            text,
            color = color,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1
        )
    }
}

@Composable
fun EmptyHint(
    title: String,
    description: String,
    modifier: Modifier = Modifier,
    icon: androidx.compose.ui.graphics.vector.ImageVector = Icons.Outlined.Inbox
) {
    val palette = GitTheme.palette
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        AnimatedVisibility(
            visible = shown,
            enter = fadeIn(tween(260)) + scaleIn(tween(260), initialScale = 0.86f)
        ) {
            Box(contentAlignment = Alignment.Center) {
                // 外圈科技环：两层细描边，做出 HUD 层次
                Box(
                    Modifier
                        .size(94.dp)
                        .border(1.dp, palette.primary.copy(alpha = 0.09f), CircleShape)
                )
                Box(
                    Modifier
                        .size(74.dp)
                        .border(1.dp, palette.primary.copy(alpha = 0.16f), CircleShape)
                )
                Box(
                    Modifier
                        .size(56.dp)
                        .background(palette.primarySoft.copy(alpha = 0.55f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        Modifier
                            .size(40.dp)
                            .background(palette.surface, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(icon, null, tint = palette.primary.copy(alpha = 0.7f), modifier = Modifier.size(19.dp))
                    }
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Text(title, style = MaterialTheme.typography.titleSmall, color = palette.textSecondary)
        Spacer(Modifier.height(4.dp))
        Text(
            description,
            style = MaterialTheme.typography.bodySmall,
            color = palette.textTertiary
        )
    }
}

@Composable
fun MetricTile(
    value: String,
    label: String,
    modifier: Modifier = Modifier,
    tint: Color? = null
) {
    val palette = GitTheme.palette
    Column(
        modifier = modifier
            .background(palette.surfaceSunken, RoundedCornerShape(14.dp))
            .padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
        Text(
            value,
            fontSize = 20.sp,
            fontWeight = FontWeight.SemiBold,
            color = tint ?: palette.text
        )
        Text(label, style = MaterialTheme.typography.bodySmall, color = palette.textTertiary)
    }
}

@Composable
fun FileChangeRow(
    change: FileChange,
    onClick: () -> Unit,
    onStage: () -> Unit,
    onUnstage: () -> Unit,
    onDiscard: () -> Unit
) {
    val palette = GitTheme.palette
    val (badgeColor, badgeBg) = when (change.badge) {
        "A" -> palette.added to palette.addedBg
        "D" -> palette.removed to palette.removedBg
        "U" -> palette.accent to palette.accentSoft
        else -> palette.warning to palette.warningBg
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .size(26.dp)
                .background(badgeBg, RoundedCornerShape(8.dp)),
            contentAlignment = Alignment.Center
        ) {
            Text(
                change.badge,
                color = badgeColor,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold
            )
        }

        Spacer(Modifier.width(12.dp))

        Column(Modifier.weight(1f)) {
            Text(
                change.path,
                style = MaterialTheme.typography.bodyMedium,
                color = palette.text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                change.label,
                style = MaterialTheme.typography.bodySmall,
                color = palette.textTertiary
            )
        }

        if (!change.isStaged) {
            IconButton(onClick = onStage, modifier = Modifier.size(36.dp)) {
                Icon(
                    Icons.Outlined.Add,
                    contentDescription = "暂存",
                    tint = palette.primary,
                    modifier = Modifier.size(20.dp)
                )
            }
        } else {
            IconButton(onClick = onUnstage, modifier = Modifier.size(36.dp)) {
                Icon(
                    Icons.Outlined.RemoveCircleOutline,
                    contentDescription = "取消暂存",
                    tint = palette.textSecondary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        if (!change.isUntracked) {
            IconButton(onClick = onDiscard, modifier = Modifier.size(36.dp)) {
                Icon(
                    Icons.Outlined.Restore,
                    contentDescription = "还原文件",
                    tint = palette.textTertiary,
                    modifier = Modifier.size(19.dp)
                )
            }
        }
    }
}

/**
 * 统一 diff 渲染：按行着色，等宽字体，弱化头部信息。
 */
@Composable
fun DiffView(
    diff: String,
    fontSize: Int = 12,
    modifier: Modifier = Modifier
) {
    val palette = GitTheme.palette
    val lines = diff.split('\n').ifEmpty { listOf("") }

    if (diff.isBlank()) {
        EmptyHint("没有差异", "文件内容与所选版本一致", modifier)
        return
    }

    LazyColumn(modifier = modifier.fillMaxWidth()) {
        items(lines) { line ->
            val (bg, fg, weight) = when {
                line.startsWith("@@") -> Triple(palette.surfaceSunken, palette.hunk, FontWeight.Medium)
                line.startsWith("diff ") || line.startsWith("index ") ||
                    line.startsWith("--- ") || line.startsWith("+++ ") ->
                    Triple(Color.Transparent, palette.textTertiary, FontWeight.Normal)
                line.startsWith("+") -> Triple(palette.addedBg, palette.added, FontWeight.Normal)
                line.startsWith("-") -> Triple(palette.removedBg, palette.removed, FontWeight.Normal)
                else -> Triple(Color.Transparent, palette.textSecondary, FontWeight.Normal)
            }
            Text(
                text = if (line.isEmpty()) " " else line,
                fontFamily = FontFamily.Monospace,
                fontSize = fontSize.sp,
                lineHeight = (fontSize + 5).sp,
                color = fg,
                fontWeight = weight,
                modifier = Modifier
                    .fillMaxWidth()
                    .background(bg)
                    .padding(horizontal = 10.dp, vertical = 1.dp)
            )
        }
    }
}

@Composable
fun DividerLine(modifier: Modifier = Modifier) {
    val palette = GitTheme.palette
    Box(
        modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(palette.divider.copy(alpha = 0.7f))
    )
}

@Composable
fun HSpacer(width: Int) {
    Spacer(Modifier.width(width.dp))
}

@Composable
fun VSpacer(height: Int) {
    Spacer(Modifier.height(height.dp))
}

@Composable
fun TagRow(tags: List<Pair<String, Color>>) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        tags.forEach { (label, color) ->
            Pill(label, color, color.copy(alpha = 0.12f))
        }
    }
}