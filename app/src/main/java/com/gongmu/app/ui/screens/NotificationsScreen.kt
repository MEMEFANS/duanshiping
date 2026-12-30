package com.gongmu.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.LocalShipping
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.NotificationsNone
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gongmu.app.data.AppNotification
import com.gongmu.app.data.NOTIF_SHIPPING
import com.gongmu.app.data.NOTIF_SUPPORT
import com.gongmu.app.data.NOTIF_SYSTEM
import com.gongmu.app.data.NOTIF_UPDATE
import com.gongmu.app.data.notificationTypeLabel
import com.gongmu.app.ui.components.BackTopBar
import com.gongmu.app.ui.components.ChipButton
import com.gongmu.app.ui.components.EmptyState
import com.gongmu.app.ui.theme.GM
import com.gongmu.app.util.relativeDay
import kotlinx.coroutines.launch

@Composable
fun NotificationsScreen(
    notifications: List<AppNotification>,
    onBack: () -> Unit,
    onMarkRead: suspend (String) -> Unit,
    onMarkAllRead: suspend () -> Unit,
    onOpenProject: (String) -> Unit,
    onOpenClip: (String) -> Unit = {},
) {
    var selectedFilter by rememberSaveable { mutableStateOf("ALL") }
    val scope = rememberCoroutineScope()
    val unread = notifications.count { !it.read }
    val filtered = remember(notifications, selectedFilter) {
        if (selectedFilter == "ALL") notifications else notifications.filter { it.type == selectedFilter }
    }
    val filters = listOf(
        "ALL" to "全部",
        NOTIF_UPDATE to "项目更新",
        NOTIF_SUPPORT to "支持动态",
        NOTIF_SHIPPING to "发货提醒",
    )
    Scaffold(
        containerColor = GM.Paper,
        topBar = {
            BackTopBar(
                title = "消息通知",
                subtitle = if (unread > 0) "$unread 条未读 · 共 ${notifications.size} 条" else "共 ${notifications.size} 条通知",
                onBack = onBack,
                actions = {
                TextButton(onClick = { scope.launch { onMarkAllRead() } }, enabled = unread > 0) {
                        Text(
                            text = "全部已读",
                            color = if (unread > 0) GM.Lime else GM.MutedOnDark,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 18.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                filters.forEach { (key, label) ->
                    ChipButton(
                        text = label,
                        selected = selectedFilter == key,
                        onClick = { selectedFilter = key },
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            if (filtered.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    EmptyState(
                        icon = Icons.Rounded.NotificationsNone,
                        title = "暂时没有新消息",
                        text = if (notifications.isEmpty()) {
                            "支持项目、发布进展或收到发货提醒后，消息会出现在这里。"
                        } else {
                            "这个分类下还没有通知，切换别的分类看看。"
                        },
                        modifier = Modifier.padding(horizontal = 18.dp),
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(filtered, key = { it.id }) { notification ->
                        NotificationCard(
                            notification = notification,
                            onClick = {
                                scope.launch { onMarkRead(notification.id) }
                                val slug = notification.projectSlug
                                if (slug != null) {
                                    onOpenProject(slug)
                                } else if (notification.clipId != null) {
                                    onOpenClip(notification.clipId)
                                }
                            },
                        )
                    }
                    item {
                        Text(
                            text = "通知仅保存在当前账号的本机数据中；切换账号后会看到各自的消息。",
                            color = GM.Muted,
                            fontSize = 10.5.sp,
                            lineHeight = 16.sp,
                            modifier = Modifier.padding(vertical = 10.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun NotificationCard(
    notification: AppNotification,
    onClick: () -> Unit,
) {
    val accent = when (notification.type) {
        NOTIF_UPDATE -> GM.Blue
        NOTIF_SUPPORT -> GM.Coral
        NOTIF_SHIPPING -> GM.CoralDark
        else -> GM.Muted
    }
    val icon = when (notification.type) {
        NOTIF_UPDATE -> Icons.Rounded.PlayCircle
        NOTIF_SUPPORT -> Icons.Rounded.Favorite
        NOTIF_SHIPPING -> Icons.Rounded.LocalShipping
        else -> Icons.Rounded.Notifications
    }
    Surface(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("notification_${notification.id}"),
        shape = RoundedCornerShape(22.dp),
        color = if (notification.read) GM.PaperDeep.copy(alpha = 0.55f) else GM.Card,
        contentColor = GM.Ink,
        border = BorderStroke(1.dp, GM.Line),
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(accent.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(20.dp),
                )
            }
            Spacer(Modifier.width(11.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = notificationTypeLabel(notification.type),
                        color = accent,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(Modifier.weight(1f))
                    Text(
                        text = relativeDay(notification.createdAt),
                        color = GM.Muted,
                        fontSize = 10.sp,
                    )
                    if (!notification.read) {
                        Spacer(Modifier.width(6.dp))
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(GM.Coral),
                        )
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = notification.title,
                    color = GM.Ink,
                    fontSize = 14.5.sp,
                    lineHeight = 21.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = notification.body,
                    color = GM.Ink.copy(alpha = 0.72f),
                    fontSize = 12.5.sp,
                    lineHeight = 20.sp,
                )
                if (notification.projectSlug != null) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "查看项目 →",
                        color = GM.CoralDark,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
    }
}
