package com.gongmu.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.ThumbUp
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gongmu.app.data.AppData
import com.gongmu.app.data.OperationResult
import com.gongmu.app.data.Project
import com.gongmu.app.data.ProjectStatus
import com.gongmu.app.data.ProjectUpdate
import com.gongmu.app.data.ReviewRecord
import com.gongmu.app.data.reviewStatusLabel
import com.gongmu.app.data.RewardTier
import com.gongmu.app.ui.components.AppTextField
import com.gongmu.app.ui.components.BackTopBar
import com.gongmu.app.ui.components.ChipButton
import com.gongmu.app.ui.components.EmptyState
import com.gongmu.app.ui.components.InlineNotice
import com.gongmu.app.ui.components.LinearProgress
import com.gongmu.app.ui.components.OutlineButton
import com.gongmu.app.ui.components.PillTag
import com.gongmu.app.ui.components.PosterImage
import com.gongmu.app.ui.components.PrimaryButton
import com.gongmu.app.ui.components.StatusBadge
import com.gongmu.app.ui.components.toast
import com.gongmu.app.ui.theme.GM
import com.gongmu.app.ui.theme.NumericFont
import com.gongmu.app.util.daysLeft
import com.gongmu.app.util.formatCompactMoney
import com.gongmu.app.util.formatCount
import com.gongmu.app.util.formatDateCn
import com.gongmu.app.util.formatMoney
import com.gongmu.app.util.percentLabel
import com.gongmu.app.util.percentValue
import com.gongmu.app.util.relativeDay
import kotlinx.coroutines.launch

@Composable
fun ManageProjectScreen(
    data: AppData,
    slug: String,
    onBack: () -> Unit,
    onOpenProject: (String) -> Unit,
    onAddUpdate: suspend (String, String, String) -> OperationResult<ProjectUpdate>,
    onToggleMilestone: suspend (String, String, Boolean) -> OperationResult<Unit>,
    initialTab: Int = 0,
    onOpenAnalytics: (String) -> Unit = {},
    onSendFulfillmentNotice: suspend (String) -> OperationResult<Int> = {
        OperationResult.Failure("preview")
    },
    reviewStates: Map<String, ReviewRecord> = emptyMap(),
    onResubmit: (suspend (String) -> OperationResult<Project>)? = null,
) {
    val project = data.projects.firstOrNull { it.slug == slug }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    if (project == null || project.creatorId != data.user.id) {
        Scaffold(
            containerColor = GM.Paper,
            topBar = { BackTopBar(title = "项目工作台", onBack = onBack) },
        ) { padding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center,
            ) {
                EmptyState(
                    icon = Icons.Rounded.Lock,
                    title = "无法打开这个工作台",
                    text = "只有项目发起人才能管理项目。回到创作者中心，看看你自己的作品吧。",
                    actionLabel = "返回创作者中心",
                    onAction = onBack,
                )
            }
        }
        return
    }

    var selectedTab by rememberSaveable(project.id, initialTab) { mutableIntStateOf(initialTab) }
    var updateTitle by rememberSaveable(project.id) { mutableStateOf("") }
    var updateContent by rememberSaveable(project.id) { mutableStateOf("") }
    var titleError by remember { mutableStateOf<String?>(null) }
    var contentError by remember { mutableStateOf<String?>(null) }
    var formError by remember { mutableStateOf<String?>(null) }
    var milestoneError by remember { mutableStateOf<String?>(null) }
    var resubmitBusy by remember { mutableStateOf(false) }

    fun publishUpdate() {
        val cleanTitle = updateTitle.trim()
        val cleanContent = updateContent.trim()
        titleError = when {
            cleanTitle.length !in 4..40 -> "进展标题需为 4–40 个字符"
            else -> null
        }
        contentError = when {
            cleanContent.length !in 10..1000 -> "进展内容需为 10–1000 个字符"
            else -> null
        }
        if (titleError != null || contentError != null) return
        scope.launch {
            when (val result = onAddUpdate(project.id, cleanTitle, cleanContent)) {
                is OperationResult.Success -> {
                    updateTitle = ""
                    updateContent = ""
                    titleError = null
                    contentError = null
                    formError = null
                    context.toast("进展已发布，支持者现在可以看到")
                }
                is OperationResult.Failure -> formError = result.message
            }
        }
    }

    Scaffold(
        containerColor = GM.Paper,
        topBar = {
            BackTopBar(
                title = "项目工作台",
                subtitle = "共幕创作中心",
                onBack = onBack,
                actions = {
                    IconButton(onClick = { onOpenAnalytics(project.slug) }) {
                        Icon(
                            imageVector = Icons.Rounded.BarChart,
                            contentDescription = "创作者数据看板",
                            tint = GM.Paper,
                        )
                    }
                    IconButton(onClick = { onOpenProject(project.slug) }) {
                        Icon(
                            imageVector = Icons.Rounded.Visibility,
                            contentDescription = "查看公开项目页",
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
                .padding(padding),
            contentPadding = PaddingValues(bottom = 32.dp),
        ) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp)
                        .padding(top = 18.dp),
                ) {
                    ManageProjectHeader(project)
                    val review = reviewStates[project.id]
                    val reviewLabel = reviewStatusLabel(review?.status)
                    if (reviewLabel != null) {
                        Spacer(Modifier.height(12.dp))
                        InlineNotice(
                            text = if (review?.status == "rejected") {
                                "审核状态：$reviewLabel。${review.note ?: "本地演示版暂不支持重新提交。"} 当前项目不会展示在首页和发现页。"
                            } else {
                                "审核状态：$reviewLabel。提交到本地管理后台后，审核通过才会出现在首页和发现页。"
                            },
                            background = if (review?.status == "rejected") GM.CoralSoft else GM.LimeSoft,
                            contentColor = GM.Ink,
                            icon = Icons.Rounded.Info,
                        )
                        if (review?.status == "rejected" && onResubmit != null) {
                            Spacer(Modifier.height(10.dp))
                            OutlineButton(
                                text = if (resubmitBusy) "正在重新提交…" else "重新提交审核",
                                onClick = {
                                    if (!resubmitBusy) {
                                        resubmitBusy = true
                                        scope.launch {
                                            when (val result = onResubmit(project.id)) {
                                                is OperationResult.Success -> context.toast("已重新提交审核，请等待管理员处理")
                                                is OperationResult.Failure -> context.toast(result.message)
                                            }
                                            resubmitBusy = false
                                        }
                                    }
                                },
                                enabled = !resubmitBusy,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("manage_resubmit_button"),
                            )
                        }
                    }
                    Spacer(Modifier.height(20.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        listOf("发布进展", "制作里程碑", "档位数据").forEachIndexed { index, label ->
                            ChipButton(
                                text = label,
                                selected = selectedTab == index,
                                onClick = { selectedTab = index },
                                modifier = Modifier.weight(1f),
                                fillWidth = true,
                            )
                        }
                    }
                    Spacer(Modifier.height(18.dp))
                    when (selectedTab) {
                        0 -> ManageUpdatesSection(
                            project = project,
                            title = updateTitle,
                            content = updateContent,
                            titleError = titleError,
                            contentError = contentError,
                            formError = formError,
                            onTitleChange = {
                                updateTitle = it.take(40)
                                titleError = null
                                formError = null
                            },
                            onContentChange = {
                                updateContent = it.take(1000)
                                contentError = null
                                formError = null
                            },
                            onPublish = { publishUpdate() },
                        )
                        1 -> ManageMilestonesSection(
                            project = project,
                            error = milestoneError,
                            onToggle = { milestoneId, done ->
                                scope.launch {
                                    when (val result = onToggleMilestone(project.id, milestoneId, done)) {
                                        is OperationResult.Success -> {
                                            milestoneError = null
                                            context.toast(if (done) "已标记为完成，公开页同步更新" else "已恢复为待完成")
                                        }
                                        is OperationResult.Failure -> milestoneError = result.message
                                    }
                                }
                            },
                        )
                        else -> ManageTiersSection(
                            project = project,
                            onSendFulfillmentNotice = {
                                scope.launch {
                                    when (val result = onSendFulfillmentNotice(project.id)) {
                                        is OperationResult.Success -> context.toast(
                                            "已向 ${result.value} 位支持者发送发货提醒",
                                        )
                                        is OperationResult.Failure -> context.toast(result.message)
                                    }
                                }
                            },
                        )
                    }
                    Spacer(Modifier.height(24.dp))
                    OutlineButton(
                        text = "查看公开项目页",
                        onClick = { onOpenProject(project.slug) },
                        modifier = Modifier.fillMaxWidth(),
                        icon = Icons.Rounded.Visibility,
                    )
                }
            }
        }
    }
}

@Composable
private fun ManageProjectHeader(project: Project) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = GM.Card,
        contentColor = GM.Ink,
        border = BorderStroke(1.dp, GM.Line),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                PosterImage(
                    cover = project.cover,
                    modifier = Modifier
                        .width(82.dp)
                        .height(108.dp),
                    cornerRadius = 15.dp,
                )
                Spacer(Modifier.width(13.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        StatusBadge(project.status)
                        Spacer(Modifier.weight(1f))
                        if (project.status == ProjectStatus.CROWDFUNDING) {
                            Text(
                                text = "剩余 ${daysLeft(project.endAt)} 天",
                                color = GM.CoralDark,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = project.title,
                        color = GM.Ink,
                        fontFamily = com.gongmu.app.ui.theme.DisplayFont,
                        fontWeight = FontWeight.Bold,
                        fontSize = 24.sp,
                        lineHeight = 29.sp,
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
                }
            }
            Spacer(Modifier.height(14.dp))
            LinearProgress(
                progress = percentValue(project.raised, project.goal),
                modifier = Modifier.fillMaxWidth(),
                height = 7.dp,
                barColor = if (project.status == ProjectStatus.CROWDFUNDING) GM.Coral else GM.Ink,
            )
            Spacer(Modifier.height(10.dp))
            Row(modifier = Modifier.fillMaxWidth()) {
                HeaderStat(
                    label = "已筹金额",
                    value = formatCompactMoney(project.raised),
                    modifier = Modifier.weight(1f),
                )
                HeaderStat(
                    label = "达成率",
                    value = percentLabel(project.raised, project.goal),
                    modifier = Modifier.weight(1f),
                    highlight = true,
                )
                HeaderStat(
                    label = "同行者",
                    value = "${formatCount(project.supporters)} 人",
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun HeaderStat(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    highlight: Boolean = false,
) {
    Column(modifier = modifier) {
        Text(text = label, color = GM.Muted, fontSize = 10.sp)
        Spacer(Modifier.height(2.dp))
        Text(
            text = value,
            color = if (highlight) GM.CoralDark else GM.Ink,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
    }
}

@Composable
private fun ManageUpdatesSection(
    project: Project,
    title: String,
    content: String,
    titleError: String?,
    contentError: String?,
    formError: String?,
    onTitleChange: (String) -> Unit,
    onContentChange: (String) -> Unit,
    onPublish: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            color = GM.Card,
            border = BorderStroke(1.dp, GM.Line),
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = "发布一条新进展",
                    color = GM.Ink,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "告诉支持者，这周发生了什么。发布后会立即出现在公开项目页。",
                    color = GM.Muted,
                    fontSize = 12.sp,
                    lineHeight = 19.sp,
                )
                Spacer(Modifier.height(14.dp))
                AppTextField(
                    value = title,
                    onValueChange = onTitleChange,
                    modifier = Modifier.fillMaxWidth().testTag("manage_update_title"),
                    label = "进展标题",
                    placeholder = "例如：先导片分镜完成，第一盏灯亮了",
                    singleLine = true,
                    isError = titleError != null,
                    supportingText = titleError ?: "4–40 个字符 · ${title.length}/40",
                )
                Spacer(Modifier.height(8.dp))
                AppTextField(
                    value = content,
                    onValueChange = onContentChange,
                    modifier = Modifier.fillMaxWidth().testTag("manage_update_content"),
                    label = "进展内容",
                    placeholder = "这周做了什么？遇到了什么？下一步是什么？",
                    singleLine = false,
                    minLines = 6,
                    maxLines = 10,
                    isError = contentError != null,
                    supportingText = contentError ?: "10–1000 个字符 · ${content.length}/1000",
                )
                if (formError != null) {
                    Spacer(Modifier.height(8.dp))
                    InlineNotice(
                        text = formError,
                        background = GM.CoralSoft,
                        contentColor = GM.Danger,
                        icon = Icons.Rounded.Info,
                    )
                }
                Spacer(Modifier.height(12.dp))
                PrimaryButton(
                    text = "发布进展",
                    onClick = onPublish,
                    modifier = Modifier.fillMaxWidth().testTag("manage_publish_button"),
                    icon = Icons.Rounded.Send,
                )
            }
        }
        Spacer(Modifier.height(26.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "已发布的进展",
                color = GM.Ink,
                fontFamily = com.gongmu.app.ui.theme.DisplayFont,
                fontWeight = FontWeight.Bold,
                fontSize = 22.sp,
                modifier = Modifier.weight(1f),
            )
            PillTag(
                text = "${project.updates.size} 篇",
                background = GM.PaperDeep,
                contentColor = GM.Ink,
            )
        }
        Spacer(Modifier.height(12.dp))
        project.updates.forEachIndexed { index, update ->
            ManageUpdateCard(update)
            if (index != project.updates.lastIndex) Spacer(Modifier.height(10.dp))
        }
    }
}

@Composable
private fun ManageUpdateCard(update: ProjectUpdate) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = GM.Card,
        border = BorderStroke(1.dp, GM.Line),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (update.pinned) {
                    PillTag(text = "置顶", background = GM.LimeSoft, contentColor = GM.Ink)
                    Spacer(Modifier.width(6.dp))
                }
                Text(
                    text = relativeDay(update.createdAt),
                    color = GM.Muted,
                    fontSize = 11.sp,
                    modifier = Modifier.weight(1f),
                )
                Icon(
                    imageVector = Icons.Rounded.ThumbUp,
                    contentDescription = null,
                    tint = GM.Muted,
                    modifier = Modifier.size(13.dp),
                )
                Spacer(Modifier.width(4.dp))
                Text(text = formatCount(update.likes), color = GM.Muted, fontSize = 11.sp)
            }
            Spacer(Modifier.height(7.dp))
            Text(
                text = update.title,
                color = GM.Ink,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                lineHeight = 21.sp,
            )
            Spacer(Modifier.height(5.dp))
            Text(
                text = update.content,
                color = GM.Ink.copy(alpha = 0.8f),
                fontSize = 12.5.sp,
                lineHeight = 21.sp,
                maxLines = 4,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun ManageMilestonesSection(
    project: Project,
    error: String?,
    onToggle: (String, Boolean) -> Unit,
) {
    val doneCount = project.milestones.count { it.done }
    Column(modifier = Modifier.fillMaxWidth()) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            color = GM.Ink,
            contentColor = GM.Paper,
        ) {
            Column(modifier = Modifier.padding(18.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "制作里程碑",
                            color = GM.Paper,
                            fontFamily = com.gongmu.app.ui.theme.DisplayFont,
                            fontWeight = FontWeight.Bold,
                            fontSize = 22.sp,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "已完成 ${doneCount} / ${project.milestones.size} 个阶段，点击卡片即可切换状态。",
                            color = GM.MutedOnDark,
                            fontSize = 11.5.sp,
                            lineHeight = 18.sp,
                        )
                    }
                    Text(
                        text = "$doneCount/${project.milestones.size}",
                        color = GM.Lime,
                        fontFamily = NumericFont,
                        fontSize = 30.sp,
                    )
                }
                Spacer(Modifier.height(12.dp))
                LinearProgress(
                    progress = doneCount.toFloat() / project.milestones.size.coerceAtLeast(1).toFloat(),
                    modifier = Modifier.fillMaxWidth(),
                    height = 8.dp,
                    trackColor = Color.White.copy(alpha = 0.12f),
                    barColor = GM.Lime,
                )
            }
        }
        if (error != null) {
            Spacer(Modifier.height(12.dp))
            InlineNotice(
                text = error,
                background = GM.CoralSoft,
                contentColor = GM.Danger,
                icon = Icons.Rounded.Info,
            )
        }
        Spacer(Modifier.height(14.dp))
        project.milestones.forEachIndexed { index, milestone ->
            Surface(
                onClick = { onToggle(milestone.id, !milestone.done) },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(19.dp),
                color = if (milestone.done) GM.LimeSoft.copy(alpha = 0.55f) else GM.Card,
                contentColor = GM.Ink,
                border = BorderStroke(1.dp, if (milestone.done) GM.Lime.copy(alpha = 0.9f) else GM.Line),
            ) {
                Row(
                    modifier = Modifier.padding(start = 6.dp, end = 14.dp, top = 10.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Checkbox(
                        checked = milestone.done,
                        onCheckedChange = null,
                        colors = CheckboxDefaults.colors(
                            checkedColor = GM.Ink,
                            checkmarkColor = GM.Lime,
                            uncheckedColor = GM.Muted,
                        ),
                    )
                    Column(modifier = Modifier.weight(1f).padding(top = 8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = milestone.title,
                                color = GM.Ink,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1f),
                            )
                            if (milestone.done) {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = "已完成",
                                    tint = GM.Success,
                                    modifier = Modifier.size(17.dp),
                                )
                            } else {
                                Text(
                                    text = "待完成",
                                    color = GM.Muted,
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = milestone.description,
                            color = GM.Muted,
                            fontSize = 12.sp,
                            lineHeight = 18.sp,
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = (if (milestone.done) "已完成 · " else "计划 ") + formatDateCn(milestone.targetDate),
                            color = if (milestone.done) GM.Success else GM.Muted,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
            if (index != project.milestones.lastIndex) Spacer(Modifier.height(10.dp))
        }
        Spacer(Modifier.height(14.dp))
        InlineNotice(
            text = "修改会立即同步到公开项目页的「进度」栏。项目状态与内容审核建议在正式上线后由运营后台管理。",
            background = GM.PaperDeep,
            contentColor = GM.Muted,
            icon = Icons.Rounded.Info,
        )
    }
}

@Composable
private fun ManageTiersSection(
    project: Project,
    onSendFulfillmentNotice: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "支持档位表现",
                    color = GM.Ink,
                    fontFamily = com.gongmu.app.ui.theme.DisplayFont,
                    fontWeight = FontWeight.Bold,
                    fontSize = 23.sp,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "档位发布后暂不支持在线修改，这里展示每个档位的支持情况。",
                    color = GM.Muted,
                    fontSize = 11.5.sp,
                    lineHeight = 18.sp,
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        project.tiers.forEachIndexed { index, tier ->
            TierSalesCard(tier = tier, index = index)
            if (index != project.tiers.lastIndex) Spacer(Modifier.height(11.dp))
        }
        Spacer(Modifier.height(14.dp))
        PrimaryButton(
            text = "提醒支持者：回报开始发放",
            onClick = onSendFulfillmentNotice,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("manage_send_shipping_notice"),
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = "会向本机已有支持订单的账号发送一条「发货提醒」；没有本机支持者时不会发出。",
            color = GM.Muted,
            fontSize = 11.sp,
            lineHeight = 17.sp,
        )
        Spacer(Modifier.height(14.dp))
        InlineNotice(
            text = "档位表现按「已支持份数 × 档位金额」估算，仅用于演示。真实项目中还会涉及退款、履约、手续费与税务结算。",
            background = GM.PaperDeep,
            contentColor = GM.Muted,
            icon = Icons.Rounded.Info,
        )
    }
}

@Composable
private fun TierSalesCard(tier: RewardTier, index: Int) {
    val fill = if (tier.limit != null && tier.limit > 0) {
        tier.claimed.toFloat() / tier.limit.toFloat()
    } else {
        if (tier.claimed > 0) 1f else 0f
    }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(21.dp),
        color = GM.Card,
        border = BorderStroke(1.dp, GM.Line),
    ) {
        Column(modifier = Modifier.padding(15.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(GM.PaperDeep),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "%02d".format(index + 1),
                        color = GM.Ink,
                        fontFamily = NumericFont,
                        fontSize = 16.sp,
                    )
                }
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = tier.title,
                            color = GM.Ink,
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f),
                        )
                        if (tier.popular) {
                            PillTag(text = "热门", background = GM.CoralSoft, contentColor = GM.CoralDark)
                        }
                    }
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = tier.description,
                        color = GM.Muted,
                        fontSize = 11.5.sp,
                        lineHeight = 18.sp,
                    )
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    text = formatMoney(tier.price),
                    color = GM.CoralDark,
                    fontFamily = NumericFont,
                    fontSize = 26.sp,
                )
            }
            Spacer(Modifier.height(12.dp))
            LinearProgress(
                progress = fill.coerceIn(0f, 1f),
                modifier = Modifier.fillMaxWidth(),
                height = 6.dp,
                barColor = GM.Coral,
            )
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = if (tier.limit != null) {
                        "已支持 ${tier.claimed} / ${tier.limit} 份"
                    } else {
                        "已支持 ${tier.claimed} 份 · 名额不限"
                    },
                    color = GM.Muted,
                    fontSize = 11.sp,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = "估算 ${formatCompactMoney(tier.claimed * tier.price)}",
                    color = GM.Ink,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}
