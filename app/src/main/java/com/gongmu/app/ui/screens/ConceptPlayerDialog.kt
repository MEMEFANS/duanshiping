package com.gongmu.app.ui.screens

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.gongmu.app.data.Project
import com.gongmu.app.ui.components.PosterImage
import com.gongmu.app.ui.components.PillTag
import com.gongmu.app.ui.theme.DisplayFont
import com.gongmu.app.ui.theme.GM

@Composable
fun ConceptPlayerDialog(
    project: Project,
    onDismiss: () -> Unit,
) {
    val lines = remember(project.id) {
        project.reelLines.ifEmpty {
            listOf(project.tagline, "一个正在被共同写下的故事。", "支持它，让下一幕发生。")
        }
    }
    val totalMs = 12_000L
    val segmentMs = totalMs / lines.size
    var elapsed by remember { mutableLongStateOf(0L) }
    var playing by remember { mutableStateOf(true) }

    LaunchedEffect(playing, project.id) {
        if (playing) {
            var lastFrame = withFrameNanos { it }
            while (playing && elapsed < totalMs) {
                val next = withFrameNanos { it }
                elapsed = (elapsed + (next - lastFrame) / 1_000_000L).coerceAtMost(totalMs)
                lastFrame = next
            }
            if (elapsed >= totalMs) playing = false
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        val progress = (elapsed.toFloat() / totalMs.toFloat()).coerceIn(0f, 1f)
        val scale = 1f + 0.075f * progress
        val activeIndex = ((elapsed / segmentMs).toInt()).coerceIn(0, lines.lastIndex)

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black),
        ) {
            PosterImage(
                cover = project.cover,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                    },
                contentDescription = "《${project.title}》动态概念海报，非正片内容",
                contentScale = ContentScale.Crop,
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colorStops = arrayOf(
                                0f to Color.Black.copy(alpha = 0.72f),
                                0.38f to Color.Black.copy(alpha = 0.08f),
                                0.62f to Color.Black.copy(alpha = 0.28f),
                                1f to Color.Black.copy(alpha = 0.93f),
                            ),
                        ),
                    ),
            )
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .systemBarsPadding()
                    .padding(horizontal = 22.dp)
                    .padding(top = 12.dp, bottom = 20.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    PillTag(
                        text = "动态概念海报 · 非正片",
                        background = Color.Black.copy(alpha = 0.48f),
                        contentColor = GM.Paper,
                    )
                    Spacer(Modifier.weight(1f))
                    Surface(
                        onClick = onDismiss,
                        modifier = Modifier.size(40.dp),
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.45f),
                        contentColor = GM.Paper,
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "关闭概念海报",
                                tint = GM.Paper,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
                Spacer(Modifier.weight(1f))
                Text(
                    text = "《${project.title}》",
                    color = GM.Paper.copy(alpha = 0.86f),
                    fontFamily = DisplayFont,
                    fontWeight = FontWeight.Bold,
                    fontSize = 22.sp,
                    lineHeight = 28.sp,
                )
                Spacer(Modifier.height(12.dp))
                Crossfade(
                    targetState = activeIndex,
                    animationSpec = tween(durationMillis = 450),
                    label = "concept-line",
                ) { index ->
                    Text(
                        text = lines.getOrElse(index) { lines.last() },
                        color = GM.Paper,
                        fontFamily = DisplayFont,
                        fontWeight = FontWeight.Bold,
                        fontSize = 30.sp,
                        lineHeight = 42.sp,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Spacer(Modifier.height(22.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    lines.forEachIndexed { index, _ ->
                        val start = index * segmentMs
                        val fraction = ((elapsed - start).toFloat() / segmentMs.toFloat()).coerceIn(0f, 1f)
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(4.dp)
                                .clip(RoundedCornerShape(100))
                                .background(Color.White.copy(alpha = 0.24f)),
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(fraction)
                                    .height(4.dp)
                                    .clip(RoundedCornerShape(100))
                                    .background(GM.Lime),
                            )
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(
                        onClick = {
                            if (elapsed >= totalMs) {
                                elapsed = 0L
                                playing = true
                            } else {
                                playing = !playing
                            }
                        },
                        shape = CircleShape,
                        color = GM.Paper,
                        contentColor = GM.Ink,
                        modifier = Modifier.size(44.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = when {
                                    elapsed >= totalMs -> Icons.Rounded.Replay
                                    playing -> Icons.Rounded.Pause
                                    else -> Icons.Rounded.PlayArrow
                                },
                                contentDescription = when {
                                    elapsed >= totalMs -> "重新播放"
                                    playing -> "暂停"
                                    else -> "继续播放"
                                },
                                modifier = Modifier.size(23.dp),
                            )
                        }
                    }
                    Spacer(Modifier.width(11.dp))
                    Text(
                        text = when {
                            elapsed >= totalMs -> "概念海报播放完毕 · 点击重播"
                            playing -> "正在播放 · 静音预览"
                            else -> "已暂停"
                        },
                        color = GM.Paper.copy(alpha = 0.82f),
                        fontSize = 11.5.sp,
                    )
                    Spacer(Modifier.weight(1f))
                    Text(
                        text = "共幕 ORIGINAL",
                        color = GM.Paper.copy(alpha = 0.46f),
                        fontSize = 10.sp,
                        letterSpacing = 1.sp,
                        textAlign = TextAlign.End,
                    )
                }
            }
        }
    }
}
