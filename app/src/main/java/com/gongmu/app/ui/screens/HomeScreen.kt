package com.gongmu.app.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Redeem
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gongmu.app.data.AppData
import com.gongmu.app.data.Project
import com.gongmu.app.data.ProjectStatus
import com.gongmu.app.data.ProjectUpdate
import com.gongmu.app.data.ReviewRecord
import com.gongmu.app.data.isProjectPublished
import com.gongmu.app.ui.components.AppBottomBar
import com.gongmu.app.ui.components.AppTopBar
import com.gongmu.app.ui.components.Avatar
import com.gongmu.app.ui.components.EmptyState
import com.gongmu.app.ui.components.LinearProgress
import com.gongmu.app.ui.components.PosterImage
import com.gongmu.app.ui.components.PrimaryButton
import com.gongmu.app.ui.components.ProjectCard
import com.gongmu.app.ui.components.SectionTitle
import com.gongmu.app.ui.theme.DisplayFont
import com.gongmu.app.ui.theme.GM
import com.gongmu.app.ui.theme.NumericFont
import com.gongmu.app.util.formatCompactMoney
import com.gongmu.app.util.daysLeft
import com.gongmu.app.util.formatFollower
import com.gongmu.app.util.percentLabel
import com.gongmu.app.util.percentValue
import com.gongmu.app.util.relativeDay

@Composable
fun HomeScreen(
    data: AppData,
    onSelectTab: (String) -> Unit,
    onSearch: () -> Unit,
    onOpenProject: (String) -> Unit,
    onOpenDiscover: (String?) -> Unit,
    onOpenCreate: () -> Unit,
    onToggleFavorite: (String) -> Unit,
    initialFirstVisibleItemIndex: Int = 0,
    reviewStates: Map<String, ReviewRecord> = emptyMap(),
    announcement: String = "",
    featuredProjectId: String = "p_fog",
    unreadNotifications: Int = 0,
    onOpenNotifications: () -> Unit = {},
    onRefresh: (() -> Unit)? = null,
) {
    if (data.projects.isEmpty()) {
        // Remote login sets the active account before hydration finishes, so the
        // home feed can briefly be empty. Also covers a brand-new empty backend.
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
                    selectedRoute = "home",
                    onSelect = onSelectTab,
                )
            },
        ) { padding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center,
            ) {
                EmptyState(
                    icon = Icons.Rounded.AutoStories,
                    title = "还没有可展示的项目",
                    text = "正在同步云端内容，或服务端暂时没有公开项目。",
                    actionLabel = if (onRefresh != null) "重新同步" else null,
                    onAction = onRefresh,
                )
            }
        }
        return
    }
    val creatorById = remember(data.creators) { data.creators.associateBy { it.id } }
    val visibleProjects = remember(data.projects, reviewStates) {
        data.projects.filter { isProjectPublished(it.id, reviewStates) }
    }
    val live = remember(visibleProjects, featuredProjectId) {
        visibleProjects
            .filter { it.status == ProjectStatus.CROWDFUNDING }
            .sortedWith(
                compareByDescending<Project> { it.id == featuredProjectId }.thenByDescending { it.raised },
            )
    }
    val featured = live.firstOrNull() ?: visibleProjects.firstOrNull() ?: data.projects.first()
    val picks = remember(live, featured) { (listOf(featured) + live.filter { it.id != featured.id }).take(4) }
    val latestUpdates = remember(visibleProjects) {
        visibleProjects
            .flatMap { project -> project.updates.map { project to it } }
            .sortedByDescending { it.second.createdAt }
            .take(3)
    }
    val totalRaised = remember(data.projects) { data.projects.sumOf { it.raised } }
    val totalSupporters = remember(data.projects) { data.projects.sumOf { it.supporters } }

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
                selectedRoute = "home",
                onSelect = onSelectTab,
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            state = rememberLazyListState(initialFirstVisibleItemIndex = initialFirstVisibleItemIndex),
            contentPadding = PaddingValues(bottom = 30.dp),
        ) {
            item {
                HomeHero(
                    featured = featured,
                    backCover = visibleProjects.firstOrNull { it.id != featured.id }?.cover ?: featured.cover,
                    totalRaised = totalRaised,
                    totalSupporters = totalSupporters,
                    onOpenFeatured = { onOpenProject(featured.slug) },
                    onOpenDiscover = { onOpenDiscover(null) },
                    onOpenCreate = onOpenCreate,
                )
            }
            item { GenreTicker() }
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp)
                        .padding(top = 32.dp),
                ) {
                    if (announcement.isNotBlank()) {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(18.dp),
                            color = GM.LimeSoft,
                            contentColor = GM.Ink,
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 13.dp, vertical = 11.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Campaign,
                                    contentDescription = null,
                                    tint = GM.CoralDark,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = announcement,
                                    color = GM.Ink,
                                    fontSize = 12.sp,
                                    lineHeight = 18.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                        Spacer(Modifier.height(18.dp))
                    }
                    SectionTitle(
                        eyebrow = "LIVE NOW · 众筹中",
                        title = "正在发生的好故事",
                        subtitle = "把你的那一票，投给还没被拍出来的下一幕。",
                        actionLabel = "全部项目",
                        onAction = { onOpenDiscover(null) },
                    )
                    Spacer(Modifier.height(18.dp))
                    picks.chunked(2).forEachIndexed { index, rowProjects ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            rowProjects.forEach { project ->
                                ProjectCard(
                                    project = project,
                                    creatorName = creatorById[project.creatorId]?.name ?: "共幕作者",
                                    isFavorite = project.id in data.favorites,
                                    onFavorite = { onToggleFavorite(project.id) },
                                    onOpen = { onOpenProject(project.slug) },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            if (rowProjects.size == 1) Spacer(Modifier.weight(1f))
                        }
                        if (index != picks.chunked(2).lastIndex) Spacer(Modifier.height(14.dp))
                    }
                }
            }
            item {
                HowItWorks(
                    modifier = Modifier
                        .padding(horizontal = 18.dp)
                        .padding(top = 34.dp),
                )
            }
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp)
                        .padding(top = 36.dp),
                ) {
                    SectionTitle(
                        eyebrow = "FROM THE SET · 制作现场",
                        title = "故事，正在一格格长出来",
                        subtitle = "来自作者们的最新进度。每一条更新，都离成片更近一点。",
                        actionLabel = "发现更多",
                        onAction = { onOpenDiscover(null) },
                    )
                    Spacer(Modifier.height(16.dp))
                    latestUpdates.forEachIndexed { index, (project, update) ->
                        UpdateFeedCard(
                            project = project,
                            update = update,
                            onClick = { onOpenProject(project.slug) },
                        )
                        if (index != latestUpdates.lastIndex) Spacer(Modifier.height(12.dp))
                    }
                }
            }
            item {
                CreatorCallToAction(
                    onCreate = onOpenCreate,
                    onStudio = { onSelectTab("studio") },
                    modifier = Modifier
                        .padding(horizontal = 18.dp)
                        .padding(top = 36.dp),
                )
            }
            item {
                HomeFooter(
                    modifier = Modifier
                        .padding(horizontal = 22.dp)
                        .padding(top = 24.dp, bottom = 12.dp),
                )
            }
        }
    }
}

@Composable
private fun HomeHero(
    featured: Project,
    backCover: String,
    totalRaised: Int,
    totalSupporters: Int,
    onOpenFeatured: () -> Unit,
    onOpenDiscover: () -> Unit,
    onOpenCreate: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(GM.Ink),
    ) {
        Canvas(Modifier.matchParentSize()) {
            drawCircle(
                color = GM.Coral.copy(alpha = 0.17f),
                radius = 280.dp.toPx(),
                center = Offset(size.width * 0.93f, 175.dp.toPx()),
            )
            drawCircle(
                color = GM.Lime.copy(alpha = 0.08f),
                radius = 120.dp.toPx(),
                center = Offset(24.dp.toPx(), size.height * 0.62f),
            )
            drawCircle(
                color = GM.Coral.copy(alpha = 0.7f),
                radius = 4.dp.toPx(),
                center = Offset(size.width * 0.56f, 78.dp.toPx()),
            )
            drawCircle(
                color = GM.Lime.copy(alpha = 0.8f),
                radius = 3.dp.toPx(),
                center = Offset(size.width * 0.91f, 38.dp.toPx()),
            )
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(top = 22.dp, bottom = 28.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(GM.Lime),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "AI 漫剧 · 创作者众筹平台",
                    color = GM.Lime,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.2.sp,
                )
            }
            Spacer(Modifier.height(16.dp))
            Text(
                text = buildAnnotatedString {
                    append("让好故事，\n从一格走向")
                    withStyle(SpanStyle(color = GM.Lime)) { append("一幕") }
                    append("。")
                },
                style = MaterialTheme.typography.displayLarge,
                color = GM.Paper,
                fontSize = 40.sp,
                lineHeight = 48.sp,
            )
            Spacer(Modifier.height(12.dp))
            Text(
                text = "发现正在生长的 AI 漫剧，支持你喜欢的作者。\n" +
                    "每一份众筹，都会变成下一集的画面。",
                color = GM.Paper.copy(alpha = 0.72f),
                fontSize = 14.sp,
                lineHeight = 23.sp,
            )
            Spacer(Modifier.height(20.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                PrimaryButton(
                    text = "去发现好故事",
                    onClick = onOpenDiscover,
                    modifier = Modifier.weight(1f),
                )
                Surface(
                    onClick = onOpenCreate,
                    modifier = Modifier.height(52.dp),
                    shape = RoundedCornerShape(100),
                    color = Color.Transparent,
                    contentColor = GM.Paper,
                    border = androidx.compose.foundation.BorderStroke(1.dp, Color.White.copy(alpha = 0.3f)),
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "我是创作者",
                            color = GM.Paper,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                        )
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .width(72.dp)
                        .height(26.dp),
                ) {
                    listOf(
                        "满" to "#F25A36",
                        "言" to "#D8A44B",
                        "何" to "#7F9CF5",
                    ).forEachIndexed { index, (initial, color) ->
                        Box(Modifier.offset(x = (index * 18).dp)) {
                            Avatar(
                                name = initial,
                                colorHex = color,
                                size = 26.dp,
                                ring = true,
                            )
                        }
                    }
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "${formatCompactMoney(totalRaised)} 已筹创作金 · ${formatFollower(totalSupporters)} 位同行者",
                    color = GM.MutedOnDark,
                    fontSize = 11.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.height(26.dp))
            HeroPosterCollage(
                featured = featured,
                backCover = backCover,
                onOpenFeatured = onOpenFeatured,
            )
        }
    }
}

@Composable
private fun HeroPosterCollage(
    featured: Project,
    backCover: String,
    onOpenFeatured: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(356.dp),
    ) {
        Surface(
            modifier = Modifier
                .width(140.dp)
                .height(196.dp)
                .align(Alignment.TopStart)
                .offset(x = 16.dp, y = 28.dp)
                .graphicsLayer { rotationZ = -8f },
            shape = RoundedCornerShape(22.dp),
            color = GM.Ink2,
            border = androidx.compose.foundation.BorderStroke(1.dp, Color.White.copy(alpha = 0.12f)),
        ) {
            PosterImage(
                cover = backCover,
                modifier = Modifier.fillMaxSize(),
                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
            )
        }
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .offset(x = 5.dp, y = 4.dp)
                .width(234.dp)
                .height(312.dp)
                .graphicsLayer { rotationZ = 2f }
                .shadow(20.dp, RoundedCornerShape(26.dp))
                .clip(RoundedCornerShape(26.dp))
                .background(GM.Ink2)
                .clickable(onClick = onOpenFeatured),
        ) {
            PosterImage(
                cover = featured.cover,
                modifier = Modifier.fillMaxSize(),
                contentDescription = "《${featured.title}》封面，点击查看项目",
            )
        }
        Box(
            modifier = Modifier
                .align(Alignment.TopStart)
                .offset(x = 0.dp, y = 0.dp)
                .size(72.dp)
                .graphicsLayer { rotationZ = -9f }
                .clip(CircleShape)
                .background(GM.Lime),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "编辑\n精选",
                color = GM.Ink,
                fontFamily = DisplayFont,
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp,
                lineHeight = 21.sp,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
        }
        Surface(
            onClick = onOpenFeatured,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .width(214.dp),
            shape = RoundedCornerShape(22.dp),
            color = GM.Paper,
            contentColor = GM.Ink,
            shadowElevation = 12.dp,
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = featured.title,
                        color = GM.Ink,
                        fontFamily = DisplayFont,
                        fontWeight = FontWeight.Bold,
                        fontSize = 21.sp,
                        lineHeight = 26.sp,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = featured.genre,
                        color = GM.CoralDark,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
                Spacer(Modifier.height(10.dp))
                LinearProgress(
                    progress = percentValue(featured.raised, featured.goal),
                    modifier = Modifier.fillMaxWidth(),
                    height = 7.dp,
                    barColor = GM.Coral,
                )
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = percentLabel(featured.raised, featured.goal, decimals = true),
                        color = GM.CoralDark,
                        fontFamily = NumericFont,
                        fontSize = 21.sp,
                        lineHeight = 22.sp,
                    )
                    Spacer(Modifier.width(7.dp))
                    Text(
                        text = "已筹 ${formatCompactMoney(featured.raised)}",
                        color = GM.Muted,
                        fontSize = 11.sp,
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "剩余 ${daysLeft(featured.endAt)} 天 · ${featured.supporters} 人已支持",
                    color = GM.Muted,
                    fontSize = 10.5.sp,
                )
            }
        }
        Canvas(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .size(54.dp)
                .offset(x = (-4).dp, y = (-10).dp),
        ) {
            drawCircle(color = GM.Coral, radius = size.width * 0.44f)
            val path = androidx.compose.ui.graphics.Path().apply {
                moveTo(size.width * 0.36f, size.height * 0.28f)
                lineTo(size.width * 0.7f, size.height * 0.5f)
                lineTo(size.width * 0.36f, size.height * 0.72f)
                close()
            }
            drawPath(path, GM.White)
        }
    }
}

@Composable
private fun GenreTicker() {
    val genres = listOf("古风悬疑", "科幻治愈", "都市轻喜", "赛博悬疑", "青春奇幻", "国风治愈", "都市奇谈", "奇幻亲情")
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(44.dp)
            .background(GM.Lime)
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        genres.forEachIndexed { index, genre ->
            Text(
                text = genre,
                color = GM.Ink,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.4.sp,
                maxLines = 1,
            )
            if (index != genres.lastIndex) {
                Text(
                    text = "  ✦  ",
                    color = GM.Coral,
                    fontSize = 12.sp,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun HowItWorks(modifier: Modifier = Modifier) {
    val steps = listOf(
        HowStep("01", "选一部心动的新作", "发现正在众筹的 AI 漫剧，读懂它的故事与回报。", Icons.Rounded.Explore),
        HowStep("02", "用支持为它投票", "选择喜欢的档位或随心支持，成为首批同行者。", Icons.Rounded.Favorite),
        HowStep("03", "看它一集集长出来", "作者在创作中心更新进展，你能看见每一步。", Icons.Rounded.AutoStories),
        HowStep("04", "收下成片与回报", "按约定交付抢先看、设定集、周边与署名。", Icons.Rounded.Redeem),
    )
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        color = GM.Ink,
        contentColor = GM.Paper,
    ) {
        Column(modifier = Modifier.padding(22.dp)) {
            Text(
                text = "HOW IT WORKS · 众筹怎么玩",
                color = GM.Lime,
                fontSize = 10.5.sp,
                letterSpacing = 1.2.sp,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = "四步，把喜欢\n变成下一集。",
                style = MaterialTheme.typography.headlineLarge,
                color = GM.Paper,
                lineHeight = 38.sp,
            )
            Spacer(Modifier.height(18.dp))
            steps.chunked(2).forEachIndexed { index, rowSteps ->
                Row(
                    modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    rowSteps.forEach { step ->
                        HowStepCard(step = step, modifier = Modifier.weight(1f).fillMaxHeight())
                    }
                }
                if (index != 1) Spacer(Modifier.height(10.dp))
            }
        }
    }
}

private data class HowStep(
    val number: String,
    val title: String,
    val text: String,
    val icon: ImageVector,
)

@Composable
private fun HowStepCard(step: HowStep, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        color = GM.Ink2,
        contentColor = GM.Paper,
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = step.number,
                    color = GM.Lime,
                    fontFamily = NumericFont,
                    fontSize = 27.sp,
                    lineHeight = 28.sp,
                )
                Spacer(Modifier.weight(1f))
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.08f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = step.icon,
                        contentDescription = null,
                        tint = GM.Coral,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(
                text = step.title,
                color = GM.Paper,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                lineHeight = 20.sp,
            )
            Spacer(Modifier.height(5.dp))
            Text(
                text = step.text,
                color = GM.MutedOnDark,
                fontSize = 11.5.sp,
                lineHeight = 18.sp,
            )
        }
    }
}

@Composable
private fun UpdateFeedCard(
    project: Project,
    update: ProjectUpdate,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = GM.Card,
        contentColor = GM.Ink,
        border = androidx.compose.foundation.BorderStroke(1.dp, GM.Line),
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.Top,
        ) {
            PosterImage(
                cover = project.cover,
                modifier = Modifier
                    .width(74.dp)
                    .height(96.dp),
                cornerRadius = 14.dp,
            )
            Spacer(Modifier.width(13.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "《${project.title}》",
                        color = GM.CoralDark,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = relativeDay(update.createdAt),
                        color = GM.Muted,
                        fontSize = 10.5.sp,
                    )
                }
                Spacer(Modifier.height(5.dp))
                Text(
                    text = update.title,
                    color = GM.Ink,
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.Bold,
                    lineHeight = 21.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = update.content,
                    color = GM.Muted,
                    fontSize = 12.sp,
                    lineHeight = 19.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun CreatorCallToAction(
    onCreate: () -> Unit,
    onStudio: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        color = GM.Lime,
        contentColor = GM.Ink,
    ) {
        Column(modifier = Modifier.padding(22.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "FOR CREATORS · 给造梦的人",
                    color = GM.Ink.copy(alpha = 0.68f),
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.1.sp,
                )
                Spacer(Modifier.weight(1f))
                Text(
                    text = "✦",
                    color = GM.Coral,
                    fontSize = 20.sp,
                )
            }
            Spacer(Modifier.height(14.dp))
            Text(
                text = "你有一个，\n还没被拍出来的\n故事吗？",
                style = MaterialTheme.typography.headlineLarge,
                color = GM.Ink,
                fontSize = 31.sp,
                lineHeight = 39.sp,
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = "发起一场众筹，找到第一批愿意陪你把它做完的人。\n从设定、预告到成片，共幕陪你走完每一步。",
                color = GM.Ink.copy(alpha = 0.74f),
                fontSize = 13.sp,
                lineHeight = 22.sp,
            )
            Spacer(Modifier.height(18.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                PrimaryButton(
                    text = "发起我的众筹",
                    onClick = onCreate,
                    containerColor = GM.Ink,
                    contentColor = GM.Paper,
                )
                Surface(
                    onClick = onStudio,
                    shape = RoundedCornerShape(100),
                    color = Color.Transparent,
                ) {
                    Text(
                        text = "创作中心",
                        color = GM.Ink,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 12.dp),
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            Text(
                                text = "演示版本：提交后进入本地审核，所有数据仅保存在本机。",
                color = GM.Ink.copy(alpha = 0.55f),
                fontSize = 10.5.sp,
                lineHeight = 15.sp,
            )
        }
    }
}

@Composable
private fun HomeFooter(modifier: Modifier = Modifier) {
    Column(modifier = modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "共幕",
                color = GM.Ink,
                fontFamily = DisplayFont,
                fontWeight = FontWeight.Bold,
                fontSize = 19.sp,
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = "GONG MU",
                color = GM.Muted,
                fontFamily = NumericFont,
                fontSize = 12.sp,
                letterSpacing = 1.8.sp,
            )
        }
        Spacer(Modifier.height(7.dp))
        Text(
            text = "让每一份认真讲故事的冲动，都能找到回响。",
            color = GM.Muted,
            fontSize = 12.sp,
        )
        Spacer(Modifier.height(10.dp))
        Text(
            text = "本应用为本地原生演示版本，所有项目、金额、支持与支付均为模拟数据，不产生真实交易。",
            color = GM.Muted.copy(alpha = 0.8f),
            fontSize = 10.5.sp,
            lineHeight = 16.sp,
        )
    }
}
