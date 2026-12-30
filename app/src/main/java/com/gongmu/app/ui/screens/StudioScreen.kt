package com.gongmu.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowForward
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gongmu.app.data.AppData
import com.gongmu.app.data.Project
import com.gongmu.app.data.ProjectStatus
import com.gongmu.app.data.ReviewRecord
import com.gongmu.app.data.reviewStatusLabel
import com.gongmu.app.ui.components.AppBottomBar
import com.gongmu.app.ui.components.AppTopBar
import com.gongmu.app.ui.components.EmptyState
import com.gongmu.app.ui.components.LinearProgress
import com.gongmu.app.ui.components.OutlineButton
import com.gongmu.app.ui.components.PillTag
import com.gongmu.app.ui.components.PosterImage
import com.gongmu.app.ui.components.PrimaryButton
import com.gongmu.app.ui.components.SectionTitle
import com.gongmu.app.ui.components.StatusBadge
import com.gongmu.app.ui.theme.DisplayFont
import com.gongmu.app.ui.theme.GM
import com.gongmu.app.ui.theme.NumericFont
import com.gongmu.app.util.daysLeft
import com.gongmu.app.util.formatCompactMoney
import com.gongmu.app.util.formatCount
import com.gongmu.app.util.formatMoney
import com.gongmu.app.util.percentLabel
import com.gongmu.app.util.percentValue

@Composable
fun StudioScreen(
    data: AppData,
    onSelectTab: (String) -> Unit,
    onSearch: () -> Unit,
    onOpenProject: (String) -> Unit,
    onOpenManage: (String) -> Unit,
    onOpenCreate: () -> Unit,
    initialFirstVisibleItemIndex: Int = 0,
    reviewStates: Map<String, ReviewRecord> = emptyMap(),
    onOpenAnalytics: (String) -> Unit = {},
    unreadNotifications: Int = 0,
    onOpenNotifications: () -> Unit = {},
) {
    val ownProjects = remember(data.projects, data.user.id) {
        data.projects
            .filter { it.creatorId == data.user.id }
            .sortedWith(
                compareBy<Project> { if (it.status == ProjectStatus.CROWDFUNDING) 0 else 1 }
                    .thenByDescending { it.createdAt },
            )
    }
    val totalRaised = ownProjects.sumOf { it.raised }
    val totalSupporters = ownProjects.sumOf { it.supporters }
    val pendingMilestones = ownProjects.sumOf { project -> project.milestones.count { !it.done } }
    val firstManageSlug = (ownProjects.firstOrNull { it.status == ProjectStatus.CROWDFUNDING }
        ?: ownProjects.firstOrNull())?.slug
    val checklist = remember(ownProjects) {
        listOf(
            StudioTask(
                title = "项目故事与回报档位已就绪",
                subtitle = "一个清楚的故事，加上让人觉得值得的回报。",
                done = ownProjects.any { it.synopsis.isNotBlank() && it.tiers.isNotEmpty() },
            ),
            StudioTask(
                title = "发布过至少两条制作进展",
                subtitle = "让支持者看见，故事正在一格格长出来。",
                done = ownProjects.sumOf { it.updates.size } >= 2,
            ),
            StudioTask(
                title = "完成第一个制作里程碑",
                subtitle = "把计划中的第一步，认真地标记为完成。",
                done = ownProjects.any { project -> project.milestones.any { it.done } },
            ),
            StudioTask(
                title = "获得第一位同行者",
                subtitle = "每一个大项目，都从第一位支持者开始。",
                done = ownProjects.any { it.supporters > 0 },
            ),
        )
    }

    Scaffold(
        containerColor = GM.Paper,
        topBar = {
            AppTopBar(
                user = data.user,
                onSearch = onSearch,
                onProfile = { onSelectTab("me") },
                unreadNotifications = unreadNotifications,
                onOpenNotifications = onOpenNotifications,
            )
        },
        bottomBar = {
            AppBottomBar(
                selectedRoute = "studio",
                onSelect = onSelectTab,
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            state = rememberLazyListState(initialFirstVisibleItemIndex = initialFirstVisibleItemIndex),
            contentPadding = PaddingValues(bottom = 34.dp),
        ) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp)
                        .padding(top = 24.dp),
                ) {
                    Text(
                        text = "CREATOR STUDIO · 创作者中心",
                        color = GM.Coral,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.1.sp,
                    )
                    Spacer(Modifier.height(7.dp))
                    Text(
                        text = "把脑海里的分镜，\n变成正在发生的作品。",
                        style = MaterialTheme.typography.displaySmall,
                        color = GM.Ink,
                        lineHeight = 40.sp,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "发起众筹、更新进展、标记里程碑。\n让每一位同行者，都看得见故事如何长大。",
                        color = GM.Muted,
                        style = MaterialTheme.typography.bodyMedium,
                        lineHeight = 22.sp,
                    )
                    Spacer(Modifier.height(18.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        PrimaryButton(
                            text = "发起新众筹",
                            onClick = onOpenCreate,
                            icon = Icons.Rounded.Add,
                        )
                        Spacer(Modifier.width(12.dp))
                        Text(
                            text = "创作者 ${data.user.name}\n${data.user.handle}",
                            color = GM.Muted,
                            fontSize = 11.sp,
                            lineHeight = 17.sp,
                        )
                    }
                    Spacer(Modifier.height(22.dp))
                    StudioSummaryCard(
                        totalRaised = totalRaised,
                        totalSupporters = totalSupporters,
                        activeCount = ownProjects.count { it.status == ProjectStatus.CROWDFUNDING },
                        projectCount = ownProjects.size,
                    )
                    if (firstManageSlug != null) {
                        Spacer(Modifier.height(12.dp))
                        OutlineButton(
                            text = "打开创作者数据看板",
                            onClick = { onOpenAnalytics(firstManageSlug) },
                            modifier = Modifier.fillMaxWidth(),
                            icon = Icons.Rounded.BarChart,
                        )
                    }
                    if (firstManageSlug != null) {
                        Spacer(Modifier.height(12.dp))
                        TodoShortcutCard(
                            pendingCount = pendingMilestones,
                            onClick = { onOpenManage(firstManageSlug) },
                        )
                    }
                }
            }
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp)
                        .padding(top = 30.dp),
                ) {
                    SectionTitle(
                        eyebrow = "MY PROJECTS · 我的项目",
                        title = "我的作品",
                        subtitle = if (ownProjects.isEmpty()) "你的第一场众筹，会从这里开始。" else "管理众筹、发布进展，和支持者保持连接。",
                    )
                    Spacer(Modifier.height(16.dp))
                    if (ownProjects.isEmpty()) {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(24.dp),
                            color = GM.Card,
                            border = BorderStroke(1.dp, GM.Line),
                        ) {
                            EmptyState(
                                icon = Icons.Rounded.AutoStories,
                                title = "还没有发起项目",
                                text = "把那个在脑海里转了很久的故事，写成一场众筹吧。",
                                actionLabel = "发起第一场众筹",
                                onAction = onOpenCreate,
                            )
                        }
                    } else {
                        ownProjects.forEachIndexed { index, project ->
                            StudioProjectCard(
                                project = project,
                                reviewStatus = reviewStates[project.id]?.status,
                                onOpenProject = { onOpenProject(project.slug) },
                                onOpenManage = { onOpenManage(project.slug) },
                            )
                            if (index != ownProjects.lastIndex) Spacer(Modifier.height(14.dp))
                        }
                    }
                }
            }
            item {
                StudioChecklist(
                    tasks = checklist,
                    modifier = Modifier
                        .padding(horizontal = 18.dp)
                        .padding(top = 30.dp),
                )
            }
            item {
                StudioTip(
                    modifier = Modifier
                        .padding(horizontal = 18.dp)
                        .padding(top = 14.dp),
                )
            }
            item {
                Text(
                    text = "演示版本：项目、支持与数据仅保存在本机。正式上线前，请接入真实的账号、内容审核、资金托管与支付系统。",
                    color = GM.Muted,
                    fontSize = 10.5.sp,
                    lineHeight = 16.sp,
                    modifier = Modifier.padding(horizontal = 22.dp).padding(top = 22.dp),
                )
            }
        }
    }
}

@Composable
private fun StudioSummaryCard(
    totalRaised: Int,
    totalSupporters: Int,
    activeCount: Int,
    projectCount: Int,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        color = GM.Ink,
        contentColor = GM.Paper,
    ) {
        Box {
            Canvas(Modifier.matchParentSize()) {
                drawCircle(
                    color = GM.Coral.copy(alpha = 0.2f),
                    radius = 160.dp.toPx(),
                    center = Offset(size.width * 0.92f, size.height * 0.15f),
                )
                drawCircle(
                    color = GM.Lime.copy(alpha = 0.12f),
                    radius = 85.dp.toPx(),
                    center = Offset(size.width * 0.12f, size.height * 1.05f),
                )
            }
            Column(modifier = Modifier.padding(20.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "累计获得支持",
                        color = GM.MutedOnDark,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.5.sp,
                        modifier = Modifier.weight(1f),
                    )
                    PillTag(
                        text = "本地演示数据",
                        background = Color.White.copy(alpha = 0.1f),
                        contentColor = GM.MutedOnDark,
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = formatMoney(totalRaised),
                    color = GM.Lime,
                    fontFamily = NumericFont,
                    fontSize = 44.sp,
                    lineHeight = 46.sp,
                )
                Spacer(Modifier.height(16.dp))
                Row(modifier = Modifier.fillMaxWidth()) {
                    SummaryStat(
                        label = "项目",
                        value = "$projectCount 个",
                        modifier = Modifier.weight(1f),
                    )
                    SummaryStat(
                        label = "同行者",
                        value = "${formatCount(totalSupporters)} 人",
                        modifier = Modifier.weight(1f),
                    )
                    SummaryStat(
                        label = "众筹中",
                        value = "$activeCount 个",
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun SummaryStat(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier) {
        Text(
            text = label,
            color = GM.MutedOnDark,
            fontSize = 10.5.sp,
        )
        Spacer(Modifier.height(3.dp))
        Text(
            text = value,
            color = GM.Paper,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
        )
    }
}

@Composable
private fun TodoShortcutCard(
    pendingCount: Int,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().testTag("studio_todo_shortcut"),
        shape = RoundedCornerShape(20.dp),
        color = GM.Card,
        contentColor = GM.Ink,
        border = BorderStroke(1.dp, GM.Line),
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(GM.CoralSoft),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Edit,
                    contentDescription = null,
                    tint = GM.CoralDark,
                    modifier = Modifier.size(19.dp),
                )
            }
            Spacer(Modifier.width(11.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (pendingCount > 0) "还有 $pendingCount 个里程碑待完成" else "所有制作里程碑均已完成",
                    color = GM.Ink,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "去项目工作台，更新进展和制作状态",
                    color = GM.Muted,
                    fontSize = 11.5.sp,
                )
            }
            Icon(
                imageVector = Icons.Rounded.ArrowForward,
                contentDescription = null,
                tint = GM.Muted,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun StudioProjectCard(
    project: Project,
    reviewStatus: String?,
    onOpenProject: () -> Unit,
    onOpenManage: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = GM.Card,
        contentColor = GM.Ink,
        border = BorderStroke(1.dp, GM.Line),
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                PosterImage(
                    cover = project.cover,
                    modifier = Modifier
                        .width(90.dp)
                        .height(120.dp),
                    cornerRadius = 16.dp,
                )
                Spacer(Modifier.width(13.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        StatusBadge(project.status)
                        val reviewLabel = reviewStatusLabel(reviewStatus)
                        if (reviewLabel != null) {
                            Spacer(Modifier.width(5.dp))
                            PillTag(
                                text = reviewLabel,
                                background = if (reviewStatus == "rejected") GM.CoralSoft else GM.LimeSoft,
                                contentColor = if (reviewStatus == "rejected") GM.Danger else GM.Ink,
                            )
                        }
                        Spacer(Modifier.weight(1f))
                        Text(
                            text = if (project.status == ProjectStatus.CROWDFUNDING) {
                                "剩余 ${daysLeft(project.endAt)} 天"
                            } else if (project.status == ProjectStatus.PRODUCTION) {
                                "已上线 ${project.deliveredEpisodes}/${project.episodeCount} 集"
                            } else {
                                "全 ${project.episodeCount} 集已上线"
                            },
                            color = GM.Muted,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = project.title,
                        color = GM.Ink,
                        fontFamily = DisplayFont,
                        fontWeight = FontWeight.Bold,
                        fontSize = 22.sp,
                        lineHeight = 27.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = project.tagline,
                        color = GM.Muted,
                        fontSize = 11.5.sp,
                        lineHeight = 18.sp,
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
                    Spacer(Modifier.height(6.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "已筹 ${formatCompactMoney(project.raised)} / ${formatCompactMoney(project.goal)}",
                            color = GM.Ink,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = percentLabel(project.raised, project.goal),
                            color = GM.CoralDark,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(9.dp),
            ) {
                OutlineButton(
                    text = "查看公开页",
                    onClick = onOpenProject,
                    modifier = Modifier.weight(1f),
                    icon = Icons.Rounded.Visibility,
                )
                PrimaryButton(
                    text = "管理工作台",
                    onClick = onOpenManage,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

private data class StudioTask(
    val title: String,
    val subtitle: String,
    val done: Boolean,
)

@Composable
private fun StudioChecklist(
    tasks: List<StudioTask>,
    modifier: Modifier = Modifier,
) {
    val completed = tasks.count { it.done }
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(26.dp),
        color = GM.Card,
        contentColor = GM.Ink,
        border = BorderStroke(1.dp, GM.Line),
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "创作者清单",
                        color = GM.Ink,
                        fontFamily = DisplayFont,
                        fontWeight = FontWeight.Bold,
                        fontSize = 24.sp,
                        lineHeight = 30.sp,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "把每一步都讲清楚，信任就会慢慢长出来。",
                        color = GM.Muted,
                        fontSize = 11.5.sp,
                    )
                }
                Text(
                    text = "$completed / ${tasks.size}",
                    color = GM.CoralDark,
                    fontFamily = NumericFont,
                    fontSize = 27.sp,
                )
            }
            Spacer(Modifier.height(14.dp))
            LinearProgress(
                progress = completed.toFloat() / tasks.size.coerceAtLeast(1).toFloat(),
                modifier = Modifier.fillMaxWidth(),
                height = 7.dp,
                barColor = GM.Lime,
                trackColor = GM.PaperDeep,
            )
            Spacer(Modifier.height(16.dp))
            tasks.forEachIndexed { index, task ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 7.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Box(
                        modifier = Modifier
                            .size(24.dp)
                            .clip(CircleShape)
                            .background(if (task.done) GM.Ink else GM.PaperDeep),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (task.done) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = "已完成",
                                tint = GM.Lime,
                                modifier = Modifier.size(15.dp),
                            )
                        }
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = task.title,
                            color = GM.Ink,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = task.subtitle,
                            color = GM.Muted,
                            fontSize = 11.sp,
                            lineHeight = 17.sp,
                        )
                    }
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (task.done) "已完成" else "待完成",
                        color = if (task.done) GM.Success else GM.Muted,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
                if (index != tasks.lastIndex) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .padding(start = 34.dp)
                            .height(1.dp)
                            .background(GM.Line.copy(alpha = 0.55f)),
                    )
                }
            }
        }
    }
}

@Composable
private fun StudioTip(modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = GM.LimeSoft,
        contentColor = GM.Ink,
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(GM.Lime),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Lightbulb,
                    contentDescription = null,
                    tint = GM.Ink,
                    modifier = Modifier.size(18.dp),
                )
            }
            Spacer(Modifier.width(11.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "一个让支持者更安心的小建议",
                    color = GM.Ink,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "更新进展时，写清楚“这周做了什么、下一步是什么”。具体的小进展，比宏大的计划更打动人。",
                    color = GM.Ink.copy(alpha = 0.76f),
                    fontSize = 12.sp,
                    lineHeight = 19.sp,
                )
            }
        }
    }
}
