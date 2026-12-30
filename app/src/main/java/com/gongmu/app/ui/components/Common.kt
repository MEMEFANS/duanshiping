package com.gongmu.app.ui.components

import android.content.Context
import android.widget.Toast
import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ArrowForward
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gongmu.app.R
import com.gongmu.app.data.Catalog
import com.gongmu.app.data.Project
import com.gongmu.app.data.ProjectStatus
import com.gongmu.app.data.UserProfile
import com.gongmu.app.ui.theme.DisplayFont
import com.gongmu.app.ui.theme.GM
import com.gongmu.app.ui.theme.NumericFont
import com.gongmu.app.ui.theme.parseHexColor
import com.gongmu.app.util.formatCompactMoney
import com.gongmu.app.util.formatCount
import com.gongmu.app.util.daysLeft
import com.gongmu.app.util.percentLabel
import com.gongmu.app.util.percentValue
import java.util.Locale

@DrawableRes
fun posterRes(cover: String): Int = when (cover) {
    "fog-changan" -> R.drawable.poster_fog_changan
    "sunset-space" -> R.drawable.poster_sunset_space
    "cat-room" -> R.drawable.poster_cat_room
    "cyber-heart" -> R.drawable.poster_cyber_heart
    "summer-sea" -> R.drawable.poster_summer_sea
    "mountain-inn" -> R.drawable.poster_mountain_inn
    "paper-moon" -> R.drawable.poster_paper_moon
    else -> R.drawable.poster_midnight_letter
}

fun Context.toast(message: String) {
    Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
}

@Composable
fun PosterImage(
    cover: String,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 0.dp,
    contentDescription: String? = null,
    contentScale: ContentScale = ContentScale.Crop,
) {
    androidx.compose.foundation.Image(
        painter = painterResource(posterRes(cover)),
        contentDescription = contentDescription ?: "${Catalog.cover(cover).name}插画封面",
        modifier = modifier.clip(RoundedCornerShape(cornerRadius)),
        contentScale = contentScale,
        alignment = Alignment.Center,
    )
}

@Composable
fun BrandMark(modifier: Modifier = Modifier, size: Dp = 34.dp) {
    Canvas(modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        drawRoundRect(
            color = GM.Coral,
            cornerRadius = CornerRadius(w * 0.27f, h * 0.27f),
        )
        val play = Path().apply {
            moveTo(w * 0.39f, h * 0.29f)
            lineTo(w * 0.72f, h * 0.50f)
            lineTo(w * 0.39f, h * 0.71f)
            close()
        }
        drawPath(play, GM.White)
        drawCircle(
            color = GM.Lime,
            radius = w * 0.075f,
            center = Offset(w * 0.79f, h * 0.21f),
        )
    }
}

@Composable
fun BrandLogo(modifier: Modifier = Modifier, compact: Boolean = false) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BrandMark(size = 34.dp)
        Spacer(Modifier.width(9.dp))
        Column {
            Text(
                text = "共幕",
                color = GM.Paper,
                fontFamily = DisplayFont,
                fontWeight = FontWeight.Bold,
                fontSize = 23.sp,
                lineHeight = 24.sp,
            )
            if (!compact) {
                Text(
                    text = "GONG MU",
                    color = GM.MutedOnDark,
                    fontFamily = NumericFont,
                    fontSize = 10.sp,
                    lineHeight = 12.sp,
                    letterSpacing = 2.sp,
                )
            }
        }
    }
}

@Composable
fun Avatar(
    name: String,
    colorHex: String,
    size: Dp,
    modifier: Modifier = Modifier,
    ring: Boolean = false,
    onClick: (() -> Unit)? = null,
) {
    val fontSize = with(LocalDensity.current) { (size * 0.4f).toSp() }
    var box = modifier
        .size(size)
        .clip(CircleShape)
        .background(parseHexColor(colorHex))
    if (ring) box = box.border(2.dp, GM.Paper, CircleShape)
    if (onClick != null) box = box.clickable(onClick = onClick)
    Box(modifier = box, contentAlignment = Alignment.Center) {
        Text(
            text = name.trim().take(1).uppercase(Locale.CHINA),
            color = GM.White,
            fontWeight = FontWeight.Bold,
            fontSize = fontSize,
            lineHeight = fontSize,
        )
    }
}

@Composable
fun AppTopBar(
    user: UserProfile,
    onSearch: () -> Unit,
    onProfile: () -> Unit,
    unreadNotifications: Int = 0,
    onOpenNotifications: (() -> Unit)? = null,
) {
    Surface(color = GM.Ink) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp)
                .padding(start = 18.dp, end = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BrandLogo()
            Spacer(Modifier.weight(1f))
            if (onOpenNotifications != null) {
                Box {
                    IconButton(
                        onClick = onOpenNotifications,
                        modifier = Modifier.testTag("topbar_notifications"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Notifications,
                            contentDescription = if (unreadNotifications > 0) {
                                "消息通知，有 $unreadNotifications 条未读"
                            } else {
                                "消息通知"
                            },
                            tint = GM.Paper,
                            modifier = Modifier.size(23.dp),
                        )
                    }
                    if (unreadNotifications > 0) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .offset(x = (-4).dp, y = 7.dp)
                                .clip(CircleShape)
                                .background(GM.Coral)
                                .padding(horizontal = 5.dp, vertical = 1.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = if (unreadNotifications > 9) "9+" else "$unreadNotifications",
                                color = Color.White,
                                fontSize = 9.sp,
                                lineHeight = 11.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
            }
            IconButton(onClick = onSearch) {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = "搜索好故事",
                    tint = GM.Paper,
                    modifier = Modifier.size(24.dp),
                )
            }
            Spacer(Modifier.width(2.dp))
            Avatar(
                name = user.name,
                colorHex = user.avatarColor,
                size = 36.dp,
                onClick = onProfile,
            )
        }
    }
}

private data class BottomItem(
    val route: String,
    val label: String,
    val icon: ImageVector,
)

@Composable
fun AppBottomBar(
    selectedRoute: String,
    onSelect: (String) -> Unit,
) {
    val items = listOf(
        BottomItem("home", "首页", Icons.Rounded.Home),
        BottomItem("watch", "看剧", Icons.Rounded.PlayCircle),
        BottomItem("discover", "发现", Icons.Rounded.Explore),
        BottomItem("studio", "创作", Icons.Rounded.AutoAwesome),
        BottomItem("me", "我的", Icons.Rounded.Person),
    )
    Surface(color = GM.Ink) {
        Column {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(Color.White.copy(alpha = 0.08f)),
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(64.dp),
            ) {
                items.forEach { item ->
                    val selected = selectedRoute == item.route
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clickable { onSelect(item.route) },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(width = 46.dp, height = 28.dp)
                                .clip(RoundedCornerShape(50))
                                .background(if (selected) GM.Lime else Color.Transparent),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = item.icon,
                                contentDescription = item.label,
                                tint = if (selected) GM.Ink else GM.MutedOnDark,
                                modifier = Modifier.size(21.dp),
                            )
                        }
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = item.label,
                            color = if (selected) GM.Paper else GM.MutedOnDark,
                            fontSize = 10.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                            lineHeight = 12.sp,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: ImageVector? = null,
    containerColor: Color = GM.Coral,
    contentColor: Color = Color.White,
) {
    Button(
        onClick = onClick,
        modifier = modifier.height(48.dp),
        enabled = enabled,
        shape = RoundedCornerShape(100),
        colors = ButtonDefaults.buttonColors(
            containerColor = containerColor,
            contentColor = contentColor,
            disabledContainerColor = GM.Line,
            disabledContentColor = GM.Muted,
        ),
        elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp, 0.dp, 0.dp, 0.dp),
        contentPadding = PaddingValues(horizontal = 22.dp, vertical = 0.dp),
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(7.dp))
        }
        Text(
            text = text,
            fontFamily = MaterialTheme.typography.labelLarge.fontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 15.sp,
            maxLines = 1,
        )
    }
}

@Composable
fun OutlineButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: ImageVector? = null,
    light: Boolean = false,
) {
    val content = if (light) GM.Paper else GM.Ink
    val border = if (light) Color.White.copy(alpha = 0.28f) else GM.Line
    OutlinedButton(
        onClick = onClick,
        modifier = modifier.height(48.dp),
        enabled = enabled,
        shape = RoundedCornerShape(100),
        border = BorderStroke(1.dp, border),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = content),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 0.dp),
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(17.dp))
            Spacer(Modifier.width(6.dp))
        }
        Text(text = text, style = MaterialTheme.typography.labelLarge, maxLines = 1)
    }
}

@Composable
fun PillTag(
    text: String,
    modifier: Modifier = Modifier,
    background: Color = GM.PaperDeep,
    contentColor: Color = GM.Ink,
    icon: ImageVector? = null,
) {
    Surface(
        modifier = modifier,
        color = background,
        contentColor = contentColor,
        shape = RoundedCornerShape(100),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (icon != null) {
                Icon(icon, contentDescription = null, modifier = Modifier.size(13.dp))
                Spacer(Modifier.width(4.dp))
            }
            Text(
                text = text,
                fontSize = 11.sp,
                lineHeight = 14.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
            )
        }
    }
}

@Composable
fun StatusBadge(
    status: ProjectStatus,
    modifier: Modifier = Modifier,
) {
    val background = when (status) {
        ProjectStatus.CROWDFUNDING -> GM.Lime
        ProjectStatus.PRODUCTION -> Color(0xFFD7EAF8)
        ProjectStatus.RELEASED -> GM.Paper
    }
    val foreground = when (status) {
        ProjectStatus.CROWDFUNDING -> GM.Ink
        ProjectStatus.PRODUCTION -> Color(0xFF235C85)
        ProjectStatus.RELEASED -> GM.Ink
    }
    Surface(
        modifier = modifier,
        color = background,
        contentColor = foreground,
        shape = RoundedCornerShape(100),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (status == ProjectStatus.CROWDFUNDING) {
                Box(
                    Modifier
                        .size(5.dp)
                        .clip(CircleShape)
                        .background(GM.Coral),
                )
                Spacer(Modifier.width(5.dp))
            }
            Text(
                text = status.label,
                fontSize = 10.sp,
                lineHeight = 12.sp,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

@Composable
fun LinearProgress(
    progress: Float,
    modifier: Modifier = Modifier,
    height: Dp = 8.dp,
    trackColor: Color = GM.PaperDeep,
    barColor: Color = GM.Coral,
) {
    Box(
        modifier = modifier
            .height(height)
            .clip(RoundedCornerShape(100))
            .background(trackColor),
    ) {
        Box(
            Modifier
                .fillMaxHeight()
                .fillMaxWidth(progress.coerceIn(0f, 1f))
                .clip(RoundedCornerShape(100))
                .background(barColor),
        )
    }
}

@Composable
fun SectionTitle(
    title: String,
    modifier: Modifier = Modifier,
    eyebrow: String? = null,
    subtitle: String? = null,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Bottom,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            if (eyebrow != null) {
                Text(
                    text = eyebrow,
                    color = GM.Coral,
                    fontSize = 11.sp,
                    lineHeight = 16.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.3.sp,
                )
                Spacer(Modifier.height(6.dp))
            }
            Text(
                text = title,
                style = MaterialTheme.typography.headlineMedium,
                color = GM.Ink,
            )
            if (subtitle != null) {
                Spacer(Modifier.height(5.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = GM.Muted,
                )
            }
        }
        if (actionLabel != null && onAction != null) {
            TextButton(
                onClick = onAction,
                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp),
            ) {
                Text(
                    text = actionLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = GM.Ink,
                )
                Spacer(Modifier.width(2.dp))
                Icon(
                    imageVector = Icons.Rounded.ArrowForward,
                    contentDescription = null,
                    tint = GM.Ink,
                    modifier = Modifier.size(15.dp),
                )
            }
        }
    }
}

@Composable
fun ProjectCard(
    project: Project,
    creatorName: String,
    isFavorite: Boolean,
    onFavorite: () -> Unit,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(22.dp)
    Surface(
        onClick = onOpen,
        modifier = modifier,
        shape = shape,
        color = GM.Card,
        contentColor = GM.Ink,
        border = BorderStroke(1.dp, GM.Line),
        shadowElevation = 0.dp,
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(3f / 4f),
            ) {
                PosterImage(
                    cover = project.cover,
                    modifier = Modifier.matchParentSize(),
                )
                Box(
                    Modifier
                        .padding(9.dp)
                        .align(Alignment.TopStart),
                ) {
                    StatusBadge(project.status)
                }
                Box(
                    modifier = Modifier
                        .padding(7.dp)
                        .size(34.dp)
                        .align(Alignment.TopEnd)
                        .clip(CircleShape)
                        .background(GM.Ink.copy(alpha = 0.58f))
                        .clickable(onClick = onFavorite),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        contentDescription = if (isFavorite) "取消收藏" else "收藏",
                        tint = if (isFavorite) GM.Coral else GM.White,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
            Column(modifier = Modifier.padding(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 12.dp)) {
                Text(
                    text = "${project.genre} · $creatorName",
                    color = GM.Muted,
                    fontSize = 10.5.sp,
                    lineHeight = 15.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = project.title,
                    style = MaterialTheme.typography.headlineSmall,
                    color = GM.Ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = project.tagline,
                    style = MaterialTheme.typography.bodySmall,
                    color = GM.Muted,
                    lineHeight = 18.sp,
                    minLines = 2,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(10.dp))
                LinearProgress(
                    progress = percentValue(project.raised, project.goal),
                    modifier = Modifier.fillMaxWidth(),
                    height = 6.dp,
                    barColor = if (project.status == ProjectStatus.CROWDFUNDING) GM.Coral else GM.Ink,
                )
                Spacer(Modifier.height(7.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = percentLabel(project.raised, project.goal),
                        color = if (project.status == ProjectStatus.CROWDFUNDING) GM.CoralDark else GM.Ink,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(Modifier.weight(1f))
                    Text(
                        text = "已筹 ${formatCompactMoney(project.raised)}",
                        color = GM.Muted,
                        fontSize = 10.5.sp,
                        maxLines = 1,
                    )
                }
                Spacer(Modifier.height(3.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val left = when (project.status) {
                        ProjectStatus.CROWDFUNDING -> "剩余 ${daysLeft(project.endAt)} 天"
                        ProjectStatus.PRODUCTION -> "已上线 ${project.deliveredEpisodes}/${project.episodeCount} 集"
                        ProjectStatus.RELEASED -> "全 ${project.episodeCount} 集 · ${project.rating ?: "—"} 分"
                    }
                    Text(
                        text = left,
                        color = GM.Muted,
                        fontSize = 10.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.weight(1f))
                    Text(
                        text = "${formatCount(project.supporters)} 人支持",
                        color = GM.Muted,
                        fontSize = 10.5.sp,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
fun ChipButton(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    fillWidth: Boolean = false,
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier,
        shape = RoundedCornerShape(100),
        color = if (selected) GM.Ink else GM.Card,
        contentColor = if (selected) GM.Paper else GM.Ink,
        border = BorderStroke(1.dp, if (selected) GM.Ink else GM.Line),
    ) {
        Box(
            modifier = if (fillWidth) Modifier.fillMaxWidth() else Modifier,
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = text,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun AppTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: String? = null,
    placeholder: String? = null,
    singleLine: Boolean = true,
    minLines: Int = 1,
    maxLines: Int = if (singleLine) 1 else 5,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    leadingIcon: ImageVector? = null,
    trailingIcon: (@Composable () -> Unit)? = null,
    isError: Boolean = false,
    enabled: Boolean = true,
    supportingText: String? = null,
    textStyle: TextStyle? = null,
    prefix: String? = null,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier,
        enabled = enabled,
        isError = isError,
        label = label?.let { { Text(it) } },
        placeholder = placeholder?.let {
            {
                Text(
                    text = it,
                    color = GM.Muted.copy(alpha = 0.68f),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        },
        leadingIcon = leadingIcon?.let {
            {
                Icon(
                    imageVector = it,
                    contentDescription = null,
                    tint = GM.Muted,
                    modifier = Modifier.size(20.dp),
                )
            }
        },
        trailingIcon = trailingIcon,
        prefix = prefix?.let {
            {
                Text(
                    text = it,
                    color = GM.Muted,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        },
        supportingText = supportingText?.let {
            {
                Text(
                    text = it,
                    color = if (isError) GM.Danger else GM.Muted,
                    fontSize = 11.sp,
                    lineHeight = 15.sp,
                )
            }
        },
        singleLine = singleLine,
        minLines = minLines,
        maxLines = maxLines,
        textStyle = textStyle ?: MaterialTheme.typography.bodyMedium.copy(color = GM.Ink),
        shape = RoundedCornerShape(16.dp),
        keyboardOptions = keyboardOptions,
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = GM.Ink,
            unfocusedBorderColor = GM.Line,
            disabledBorderColor = GM.Line.copy(alpha = 0.6f),
            errorBorderColor = GM.Danger,
            focusedLabelColor = GM.Ink,
            unfocusedLabelColor = GM.Muted,
            errorLabelColor = GM.Danger,
            cursorColor = GM.Coral,
            focusedContainerColor = GM.Card,
            unfocusedContainerColor = GM.Card,
            disabledContainerColor = GM.PaperDeep.copy(alpha = 0.6f),
            errorContainerColor = GM.Card,
            focusedTextColor = GM.Ink,
            unfocusedTextColor = GM.Ink,
            disabledTextColor = GM.Muted,
        ),
    )
}

@Composable
fun NumberField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: String,
    placeholder: String = "",
    supportingText: String? = null,
    isError: Boolean = false,
    prefix: String? = null,
) {
    AppTextField(
        value = value,
        onValueChange = { next ->
            onValueChange(next.filter { it.isDigit() }.take(8))
        },
        modifier = modifier,
        label = label,
        placeholder = placeholder,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        supportingText = supportingText,
        isError = isError,
        prefix = prefix,
    )
}

@Composable
fun BackTopBar(
    title: String,
    onBack: () -> Unit,
    subtitle: String? = null,
    actions: @Composable () -> Unit = {},
) {
    Surface(color = GM.Ink) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(60.dp)
                .padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.Rounded.ArrowBack,
                    contentDescription = "返回",
                    tint = GM.Paper,
                )
            }
            Column(modifier = Modifier.weight(1f).padding(start = 2.dp)) {
                Text(
                    text = title,
                    color = GM.Paper,
                    fontFamily = DisplayFont,
                    fontWeight = FontWeight.Bold,
                    fontSize = 21.sp,
                    lineHeight = 25.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (subtitle != null) {
                    Text(
                        text = subtitle,
                        color = GM.MutedOnDark,
                        fontSize = 10.5.sp,
                        lineHeight = 14.sp,
                        maxLines = 1,
                    )
                }
            }
            actions()
        }
    }
}

@Composable
fun EmptyState(
    icon: ImageVector,
    title: String,
    text: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 28.dp, vertical = 44.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(76.dp)
                .clip(CircleShape)
                .background(GM.PaperDeep),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = GM.Muted,
                modifier = Modifier.size(34.dp),
            )
        }
        Spacer(Modifier.height(18.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.headlineSmall,
            color = GM.Ink,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = GM.Muted,
            textAlign = TextAlign.Center,
        )
        if (actionLabel != null && onAction != null) {
            Spacer(Modifier.height(22.dp))
            PrimaryButton(text = actionLabel, onClick = onAction)
        }
    }
}

@Composable
fun InlineNotice(
    text: String,
    modifier: Modifier = Modifier,
    background: Color = GM.LimeSoft,
    contentColor: Color = GM.Ink,
    icon: ImageVector? = null,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = background,
        contentColor = contentColor,
        shape = RoundedCornerShape(16.dp),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.Top,
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(17.dp),
                )
                Spacer(Modifier.width(8.dp))
            }
            Text(
                text = text,
                style = MaterialTheme.typography.bodySmall,
                lineHeight = 19.sp,
                color = contentColor,
            )
        }
    }
}
