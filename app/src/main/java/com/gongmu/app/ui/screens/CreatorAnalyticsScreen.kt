package com.gongmu.app.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gongmu.app.data.AppData
import com.gongmu.app.data.Project
import com.gongmu.app.data.ProjectStatus
import com.gongmu.app.data.PublicBacker
import com.gongmu.app.ui.components.Avatar
import com.gongmu.app.ui.components.BackTopBar
import com.gongmu.app.ui.components.EmptyState
import com.gongmu.app.ui.components.InlineNotice
import com.gongmu.app.ui.components.LinearProgress
import com.gongmu.app.ui.components.OutlineButton
import com.gongmu.app.ui.components.PillTag
import com.gongmu.app.ui.components.PrimaryButton
import com.gongmu.app.ui.components.SectionTitle
import com.gongmu.app.ui.components.StatusBadge
import com.gongmu.app.ui.components.toast
import com.gongmu.app.ui.theme.DisplayFont
import com.gongmu.app.ui.theme.GM
import com.gongmu.app.ui.theme.NumericFont
import com.gongmu.app.util.formatCount
import com.gongmu.app.util.formatDateTime
import com.gongmu.app.util.formatMoney
import com.gongmu.app.util.percentLabel
import com.gongmu.app.util.percentValue
import com.gongmu.app.util.shareOrdersCsv
import com.gongmu.app.util.shareSupportersCsv

@Composable
fun CreatorAnalyticsScreen(
    data: AppData,
    slug: String,
    onBack: () -> Unit,
    onOpenManage: (String) -> Unit,
    onOpenProject: (String) -> Unit,
) {
    val project = data.projects.firstOrNull { it.slug == slug }
    val context = LocalContext.current
    if (project == null || project.creatorId != data.user.id) {
        Scaffold(
            containerColor = GM.Paper,
            topBar = { BackTopBar(title = "创作者数据看板", onBack = onBack) },
        ) { padding ->
            Box(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentAlignment = Alignment.Center,
            ) {
                EmptyState(
                    icon = Icons.Rounded.AutoStories,
                    title = "无法查看这份数据",
                    text = "只有项目发起人可以查看自己项目的数据看板。",
                    actionLabel = "返回",
                    onAction = onBack,
                )
            }
        }
        return
    }

    val maxClaimed = project.tiers.maxOfOrNull { it.claimed }?.coerceAtLeast(1) ?: 1
    val doneMilestones = project.milestones.count { it.done }
    val backers = project.backers.sortedByDescending { it.createdAt }
    Scaffold(
        containerColor = GM.Paper,
        topBar = {
            BackTopBar(
                title = "创作者数据看板",
                subtitle = "《${project.title}》 · 本地演示统计",
                onBack = onBack,
                actions = {
                    IconButton(onClick = { onOpenManage(project.slug) }) {
                        Icon(
                            imageVector = Icons.Rounded.Tune,
                            contentDescription = "进入项目工作台",
                            tint = GM.Paper,
                        )
                    }
                },
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .testTag("creator_analytics"),
            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 16.dp),
        ) {
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(26.dp),
                    color = GM.Ink,
                    contentColor = GM.Paper,
                ) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = project.title,
                                color = GM.Paper,
                                fontFamily = DisplayFont,
                                fontWeight = FontWeight.Bold,
                                fontSize = 26.sp,
                                lineHeight = 32.sp,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Spacer(Modifier.width(8.dp))
                            StatusBadge(project.status)
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "数据口径：本机演示数据 · 最近更新 ${formatDateTime(System.currentTimeMillis())}",
                            color = GM.MutedOnDark,
                            fontSize = 10.5.sp,
                        )
                        Spacer(Modifier.height(14.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                            AnalyticsStat(
                                label = "已筹金额",
                                value = formatMoney(project.raised),
                                modifier = Modifier.weight(1f),
                                dark = true,
                            )
                            AnalyticsStat(
                                label = "目标达成率",
                                value = percentLabel(project.raised, project.goal, decimals = true),
                                modifier = Modifier.weight(1f),
                                dark = true,
                            )
                        }
                        Spacer(Modifier.height(9.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                            AnalyticsStat(
                                label = "支持人数",
                                value = formatCount(project.supporters),
                                modifier = Modifier.weight(1f),
                                dark = true,
                            )
                            AnalyticsStat(
                                label = "目标金额",
                                value = formatMoney(project.goal),
                                modifier = Modifier.weight(1f),
                                dark = true,
                            )
                        }
                        Spacer(Modifier.height(12.dp))
                        LinearProgress(
                            progress = percentValue(project.raised, project.goal),
                            modifier = Modifier.fillMaxWidth(),
                            height = 8.dp,
                            trackColor = Color.White.copy(alpha = 0.12f),
                            barColor = GM.Lime,
                        )
                    }
                }
            }

            item {
                Column(modifier = Modifier.padding(top = 24.dp)) {
                    SectionTitle(
                        eyebrow = "REWARD TIERS",
                        title = "档位销售表现",
                        subtitle = "按「已支持份数 × 档位金额」估算，用于快速了解哪个档位更受欢迎。",
                    )
                }
            }
            items(project.tiers.size) { index ->
                val tier = project.tiers[index]
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp)
                        .testTag("analytics_tier_${tier.id}"),
                    shape = RoundedCornerShape(20.dp),
                    color = GM.Card,
                    border = BorderStroke(1.dp, GM.Line),
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(CircleShape)
                                    .padding(0.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Surface(
                                    modifier = Modifier.fillMaxSize(),
                                    shape = CircleShape,
                                    color = if (index == 0) GM.LimeSoft else GM.PaperDeep,
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = "${index + 1}",
                                            color = GM.Ink,
                                            fontFamily = NumericFont,
                                            fontSize = 17.sp,
                                        )
                                    }
                                }
                            }
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = tier.title,
                                    color = GM.Ink,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = "${formatMoney(tier.price)} · 已支持 ${tier.claimed} 份" +
                                        if (tier.limit != null) " / 限量 ${tier.limit}" else " · 不限量",
                                    color = GM.Muted,
                                    fontSize = 11.sp,
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = formatMoney(tier.price * tier.claimed),
                                    color = GM.CoralDark,
                                    fontFamily = NumericFont,
                                    fontSize = 20.sp,
                                )
                                Text(text = "估算金额", color = GM.Muted, fontSize = 9.5.sp)
                            }
                        }
                        Spacer(Modifier.height(9.dp))
                        LinearProgress(
                            progress = tier.claimed.toFloat() / maxClaimed.toFloat(),
                            modifier = Modifier.fillMaxWidth(),
                            height = 6.dp,
                            barColor = if (index == 0) GM.Coral else GM.Ink,
                        )
                    }
                }
            }

            item {
                Column(modifier = Modifier.padding(top = 24.dp)) {
                    SectionTitle(
                        eyebrow = "ENGAGEMENT",
                        title = "制作与互动",
                        subtitle = "这些数字会随着发布进展、里程碑与留言实时变化。",
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                        AnalyticsStat(
                            label = "制作进展",
                            value = "${project.updates.size} 条",
                            modifier = Modifier.weight(1f),
                        )
                        AnalyticsStat(
                            label = "公开留言",
                            value = "${project.comments.size} 条",
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Spacer(Modifier.height(9.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                        AnalyticsStat(
                            label = "已完成里程碑",
                            value = "$doneMilestones / ${project.milestones.size}",
                            modifier = Modifier.weight(1f),
                        )
                        AnalyticsStat(
                            label = "已公布支持者",
                            value = "${project.backers.size} 位",
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }

            item {
                Column(modifier = Modifier.padding(top = 24.dp)) {
                    SectionTitle(
                        eyebrow = "SUPPORTERS",
                        title = "支持者名单",
                        subtitle = "共 ${backers.size} 条公开记录；匿名支持者不展示昵称。",
                    )
                }
            }
            if (backers.isEmpty()) {
                item {
                    EmptyState(
                        icon = Icons.Rounded.AutoStories,
                        title = "还没有支持者",
                        text = "项目每收到一份支持，这里就会出现对应的支持档位与金额。",
                        modifier = Modifier.padding(vertical = 10.dp),
                    )
                }
            } else {
                items(backers.size) { index ->
                    SupporterRow(backer = backers[index])
                }
            }

            item {
                Column(modifier = Modifier.padding(top = 18.dp)) {
                    PrimaryButton(
                        text = "导出支持者名单 CSV",
                        onClick = {
                            val result = shareSupportersCsv(context, project)
                            result.onSuccess {
                                context.toast("已生成 CSV，请选择保存或发送到的应用")
                            }.onFailure {
                                context.toast("导出失败：${it.message ?: "无法创建文件"}")
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("analytics_export"),
                    )
                    Spacer(Modifier.height(10.dp))
                    OutlineButton(
                        text = "导出支持明细 / 订单 CSV",
                        onClick = {
                            val result = shareOrdersCsv(context, project)
                            result.onSuccess {
                                context.toast("已生成订单 CSV，请选择保存或发送到的应用")
                            }.onFailure {
                                context.toast("导出失败：${it.message ?: "无法创建文件"}")
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("analytics_export_orders"),
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlineButton(
                            text = "进入工作台",
                            onClick = { onOpenManage(project.slug) },
                            modifier = Modifier.weight(1f),
                        )
                        OutlineButton(
                            text = "公开项目页",
                            onClick = { onOpenProject(project.slug) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    InlineNotice(
                        text = "两份 CSV 都只包含当前项目已公开的支持者记录，保存在本机应用缓存后通过系统分享面板导出；订单 CSV 的编号为本地导出序号，不是正式财务对账单。",
                        background = GM.PaperDeep,
                        contentColor = GM.Muted,
                        icon = Icons.Rounded.Info,
                    )
                    Spacer(Modifier.height(24.dp))
                }
            }
        }
    }
}

@Composable
private fun AnalyticsStat(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    dark: Boolean = false,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(17.dp),
        color = if (dark) Color.White.copy(alpha = 0.08f) else GM.Card,
        border = if (dark) null else BorderStroke(1.dp, GM.Line),
    ) {
        Column(modifier = Modifier.padding(horizontal = 13.dp, vertical = 11.dp)) {
            Text(
                text = label,
                color = if (dark) GM.MutedOnDark else GM.Muted,
                fontSize = 10.5.sp,
            )
            Spacer(Modifier.height(5.dp))
            Text(
                text = value,
                color = if (dark) GM.Paper else GM.Ink,
                fontFamily = NumericFont,
                fontSize = 24.sp,
                lineHeight = 28.sp,
            )
        }
    }
}

@Composable
private fun SupporterRow(backer: PublicBacker) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp)
            .testTag("supporter_${backer.id}"),
        shape = RoundedCornerShape(18.dp),
        color = GM.Card,
        border = BorderStroke(1.dp, GM.Line),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 13.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Avatar(
                name = if (backer.anonymous) "匿" else backer.userName,
                colorHex = if (backer.anonymous) "#8F8A7F" else backer.avatarColor,
                size = 36.dp,
            )
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = if (backer.anonymous) "匿名支持者" else backer.userName,
                        color = GM.Ink,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    if (backer.anonymous) {
                        Spacer(Modifier.width(6.dp))
                        PillTag("匿名", background = GM.PaperDeep, contentColor = GM.Muted)
                    }
                }
                Spacer(Modifier.height(3.dp))
                Text(
                    text = "${backer.tierTitle} · ${formatDateTime(backer.createdAt)}",
                    color = GM.Muted,
                    fontSize = 10.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(8.dp))
            Text(
                text = formatMoney(backer.amount),
                color = GM.CoralDark,
                fontFamily = NumericFont,
                fontSize = 20.sp,
            )
        }
    }
}
