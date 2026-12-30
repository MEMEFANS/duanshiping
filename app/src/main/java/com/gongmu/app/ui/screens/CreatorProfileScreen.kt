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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import com.gongmu.app.data.Creator
import com.gongmu.app.data.Project
import com.gongmu.app.data.ProjectStatus
import com.gongmu.app.data.ProjectUpdate
import com.gongmu.app.data.ReviewRecord
import com.gongmu.app.data.isProjectPublished
import com.gongmu.app.ui.components.Avatar
import com.gongmu.app.ui.components.BackTopBar
import com.gongmu.app.ui.components.EmptyState
import com.gongmu.app.ui.components.LinearProgress
import com.gongmu.app.ui.components.PillTag
import com.gongmu.app.ui.components.PosterImage
import com.gongmu.app.ui.components.SectionTitle
import com.gongmu.app.ui.components.StatusBadge
import com.gongmu.app.ui.components.toast
import com.gongmu.app.ui.theme.DisplayFont
import com.gongmu.app.ui.theme.GM
import com.gongmu.app.ui.theme.NumericFont
import com.gongmu.app.util.formatCount
import com.gongmu.app.util.formatMoney
import com.gongmu.app.util.percentLabel
import com.gongmu.app.util.percentValue
import com.gongmu.app.util.relativeDay
import kotlinx.coroutines.launch

@Composable
fun CreatorProfileScreen(
    data: AppData,
    creatorId: String,
    followedCreatorIds: Set<String>,
    reviewStates: Map<String, ReviewRecord> = emptyMap(),
    onBack: () -> Unit,
    onToggleFollow: suspend (String) -> Boolean,
    onOpenProject: (String) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val creator = data.creators.firstOrNull { it.id == creatorId }
    if (creator == null) {
        Scaffold(
            containerColor = GM.Paper,
            topBar = { BackTopBar(title = "创作者主页", onBack = onBack) },
        ) { padding ->
            Box(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentAlignment = Alignment.Center,
            ) {
                EmptyState(
                    icon = Icons.Rounded.Person,
                    title = "找不到这位创作者",
                    text = "TA 的主页可能已经下线。",
                    actionLabel = "返回",
                    onAction = onBack,
                )
            }
        }
        return
    }

    val following = creator.id in followedCreatorIds
    val isSelf = creator.id == data.user.id
    val projects = remember(data.projects, creatorId, reviewStates) {
        data.projects
            .filter { it.creatorId == creatorId && isProjectPublished(it.id, reviewStates) }
            .sortedByDescending { it.createdAt }
    }
    val updates = remember(projects) {
        projects
            .flatMap { project -> project.updates.map { update -> project to update } }
            .sortedByDescending { it.second.createdAt }
            .take(4)
    }
    val followerCount = creator.followers + if (following) 1 else 0

    Scaffold(
        containerColor = GM.Paper,
        topBar = { BackTopBar(title = creator.name, subtitle = "创作者主页", onBack = onBack) },
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .testTag("creator_profile"),
            contentPadding = PaddingValues(bottom = 32.dp),
        ) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(GM.Ink)
                        .padding(horizontal = 20.dp)
                        .padding(top = 22.dp, bottom = 24.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Avatar(name = creator.name, colorHex = creator.avatarColor, size = 74.dp)
                        Spacer(Modifier.width(16.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = creator.name,
                                    color = GM.Paper,
                                    fontFamily = DisplayFont,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 30.sp,
                                    lineHeight = 36.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false),
                                )
                                if (creator.verified) {
                                    Spacer(Modifier.width(5.dp))
                                    PillTag("认证", background = GM.Lime, contentColor = GM.Ink)
                                }
                            }
                            Spacer(Modifier.height(3.dp))
                            Text(
                                text = "${creator.handle} · ${creator.studio}",
                                color = GM.MutedOnDark,
                                fontSize = 11.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = creator.specialty,
                                color = GM.Lime,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                    if (creator.bio.isNotBlank()) {
                        Spacer(Modifier.height(14.dp))
                        Text(
                            text = creator.bio,
                            color = GM.Paper.copy(alpha = 0.82f),
                            fontSize = 13.5.sp,
                            lineHeight = 23.sp,
                        )
                    }
                    Spacer(Modifier.height(16.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                        CreatorStat("公开作品", "${projects.size}", Modifier.weight(1f))
                        CreatorStat("粉丝", formatCount(followerCount), Modifier.weight(1f))
                        CreatorStat("已完结", "${creator.completedCount}", Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(14.dp))
                    if (isSelf) {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(100),
                            color = Color.White.copy(alpha = 0.08f),
                            contentColor = GM.Paper,
                        ) {
                            Text(
                                text = "这是你的创作者主页",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 11.dp),
                            )
                        }
                    } else {
                        Surface(
                            onClick = {
                                scope.launch {
                                    val nowFollowing = onToggleFollow(creator.id)
                                    context.toast(
                                        if (nowFollowing) "已关注 ${creator.name}" else "已取消关注 ${creator.name}",
                                    )
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("creator_follow_button"),
                            shape = RoundedCornerShape(100),
                            color = if (following) Color.White.copy(alpha = 0.12f) else GM.Coral,
                            contentColor = if (following) GM.Paper else Color.White,
                            border = if (following) BorderStroke(1.dp, Color.White.copy(alpha = 0.2f)) else null,
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 11.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center,
                            ) {
                                Icon(
                                    imageVector = if (following) Icons.Rounded.Check else Icons.Rounded.Add,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(Modifier.width(5.dp))
                                Text(
                                    text = if (following) "已关注 · 点击取消" else "关注作者",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                    }
                }
            }

            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp)
                        .padding(top = 24.dp),
                ) {
                    SectionTitle(
                        eyebrow = "WORKS · 作品",
                        title = "TA 的故事",
                        subtitle = if (projects.isEmpty()) "还没有公开作品，先去关注一下吧。" else "共 ${projects.size} 部作品正在生长。",
                    )
                }
            }
            if (projects.isEmpty()) {
                item {
                    EmptyState(
                        icon = Icons.Rounded.Person,
                        title = "还没有公开作品",
                        text = "关注这位创作者，有新作品或新进展时可以在关注列表里找到。",
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
                    )
                }
            } else {
                items(projects, key = { it.id }) { project ->
                    CreatorWorkCard(
                        project = project,
                        onOpenProject = { onOpenProject(project.slug) },
                        modifier = Modifier
                            .padding(horizontal = 18.dp, vertical = 6.dp)
                            .testTag("creator_work_${project.slug}"),
                    )
                }
            }

            if (updates.isNotEmpty()) {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp)
                            .padding(top = 24.dp, bottom = 4.dp),
                    ) {
                        SectionTitle(
                            eyebrow = "LATEST · 最新动态",
                            title = "创作现场",
                        )
                    }
                }
                items(updates) { (project, update) ->
                    CreatorUpdateCard(
                        project = project,
                        update = update,
                        onOpenProject = { onOpenProject(project.slug) },
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 6.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun CreatorStat(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = Color.White.copy(alpha = 0.07f),
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Text(
                text = value,
                color = GM.Paper,
                fontFamily = NumericFont,
                fontSize = 23.sp,
                lineHeight = 26.sp,
            )
            Spacer(Modifier.height(2.dp))
            Text(text = label, color = GM.MutedOnDark, fontSize = 10.sp)
        }
    }
}

@Composable
private fun CreatorWorkCard(
    project: Project,
    onOpenProject: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onOpenProject,
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = GM.Card,
        contentColor = GM.Ink,
        border = BorderStroke(1.dp, GM.Line),
    ) {
        Row(modifier = Modifier.padding(11.dp), verticalAlignment = Alignment.CenterVertically) {
            PosterImage(
                cover = project.cover,
                modifier = Modifier.width(88.dp).height(112.dp),
                cornerRadius = 16.dp,
            )
            Spacer(Modifier.width(13.dp))
            Column(modifier = Modifier.weight(1f)) {
                StatusBadge(project.status)
                Spacer(Modifier.height(6.dp))
                Text(
                    text = project.title,
                    color = GM.Ink,
                    fontFamily = DisplayFont,
                    fontWeight = FontWeight.Bold,
                    fontSize = 21.sp,
                    lineHeight = 26.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text = project.tagline,
                    color = GM.Muted,
                    fontSize = 11.5.sp,
                    lineHeight = 18.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(8.dp))
                LinearProgress(
                    progress = percentValue(project.raised, project.goal),
                    modifier = Modifier.fillMaxWidth(),
                    height = 5.dp,
                    barColor = if (project.status == ProjectStatus.CROWDFUNDING) GM.Coral else GM.Blue,
                )
                Spacer(Modifier.height(5.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = formatMoney(project.raised),
                        color = GM.Ink,
                        fontFamily = NumericFont,
                        fontSize = 17.sp,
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
    }
}

@Composable
private fun CreatorUpdateCard(
    project: Project,
    update: ProjectUpdate,
    onOpenProject: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onOpenProject,
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = GM.Card,
        contentColor = GM.Ink,
        border = BorderStroke(1.dp, GM.Line),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "《${project.title}》",
                    color = GM.CoralDark,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                )
                Text(text = relativeDay(update.createdAt), color = GM.Muted, fontSize = 10.5.sp)
            }
            Spacer(Modifier.height(5.dp))
            Text(
                text = update.title,
                color = GM.Ink,
                fontSize = 14.sp,
                lineHeight = 20.sp,
                fontWeight = FontWeight.Bold,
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
