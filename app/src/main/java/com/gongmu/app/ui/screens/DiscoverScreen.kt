package com.gongmu.app.ui.screens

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gongmu.app.data.AppData
import com.gongmu.app.data.Project
import com.gongmu.app.data.ProjectStatus
import com.gongmu.app.data.ReviewRecord
import com.gongmu.app.data.isProjectPublished
import com.gongmu.app.ui.components.AppBottomBar
import com.gongmu.app.ui.components.AppTextField
import com.gongmu.app.ui.components.AppTopBar
import com.gongmu.app.ui.components.ChipButton
import com.gongmu.app.ui.components.EmptyState
import com.gongmu.app.ui.components.ProjectCard
import com.gongmu.app.ui.theme.GM
import com.gongmu.app.util.percentValue

@Composable
fun DiscoverScreen(
    data: AppData,
    initialQuery: String,
    onSelectTab: (String) -> Unit,
    onSearch: () -> Unit,
    onOpenProject: (String) -> Unit,
    onToggleFavorite: (String) -> Unit,
    reviewStates: Map<String, ReviewRecord> = emptyMap(),
    unreadNotifications: Int = 0,
    onOpenNotifications: () -> Unit = {},
) {
    var query by rememberSaveable(initialQuery) { mutableStateOf(initialQuery) }
    var statusFilter by rememberSaveable { mutableStateOf("all") }
    var genreFilter by rememberSaveable { mutableStateOf("全部") }
    var sortMode by rememberSaveable { mutableIntStateOf(0) }
    var sortExpanded by remember { mutableStateOf(false) }

    LaunchedEffect(initialQuery) {
        if (initialQuery != query) query = initialQuery
    }

    val creatorById = remember(data.creators) { data.creators.associateBy { it.id } }
    val visibleProjects = remember(data.projects, reviewStates) {
        data.projects.filter { isProjectPublished(it.id, reviewStates) }
    }
    val allGenres = remember(visibleProjects) { listOf("全部") + visibleProjects.map { it.genre }.distinct() }
    val sortLabels = listOf("编辑推荐", "即将结束", "达成率最高", "最新上线")
    val normalizedQuery = query.trim().lowercase()
    val filtered = remember(
        visibleProjects,
        data.creators,
        normalizedQuery,
        statusFilter,
        genreFilter,
        sortMode,
    ) {
        val base = visibleProjects.filter { project ->
            val matchesStatus = when (statusFilter) {
                "crowdfunding" -> project.status == ProjectStatus.CROWDFUNDING
                "production" -> project.status == ProjectStatus.PRODUCTION
                "released" -> project.status == ProjectStatus.RELEASED
                else -> true
            }
            val matchesGenre = genreFilter == "全部" || project.genre == genreFilter
            val creatorName = creatorById[project.creatorId]?.name.orEmpty()
            val haystack = listOf(
                project.title,
                project.tagline,
                project.genre,
                project.genres.joinToString(" "),
                creatorName,
                project.synopsis,
            ).joinToString(" ").lowercase()
            matchesStatus && matchesGenre && (normalizedQuery.isEmpty() || haystack.contains(normalizedQuery))
        }
        when (sortMode) {
            1 -> base.sortedWith(
                compareBy<Project> { if (it.status == ProjectStatus.CROWDFUNDING) 0 else 1 }
                    .thenBy { if (it.status == ProjectStatus.CROWDFUNDING) it.endAt else Long.MAX_VALUE }
                    .thenByDescending { it.createdAt },
            )
            2 -> base.sortedWith(
                compareByDescending<Project> { percentValue(it.raised, it.goal) }
                    .thenByDescending { it.raised },
            )
            3 -> base.sortedByDescending { it.createdAt }
            else -> base.sortedWith(
                compareBy<Project> {
                    when {
                        it.id == "p_fog" -> 0
                        it.status == ProjectStatus.CROWDFUNDING -> 1
                        it.status == ProjectStatus.PRODUCTION -> 2
                        else -> 3
                    }
                }.thenByDescending { it.raised },
            )
        }
    }

    fun clearFilters() {
        query = ""
        statusFilter = "all"
        genreFilter = "全部"
        sortMode = 0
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
                selectedRoute = "discover",
                onSelect = onSelectTab,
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
                        .padding(top = 24.dp),
                ) {
                    Text(
                        text = "DISCOVER · 发现",
                        color = GM.Coral,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.2.sp,
                    )
                    Spacer(Modifier.height(7.dp))
                    Text(
                        text = "今天，想看点什么？",
                        style = MaterialTheme.typography.displaySmall,
                        color = GM.Ink,
                    )
                    Spacer(Modifier.height(7.dp))
                    Text(
                        text = "从一场长安夜雨，到宇宙尽头的日落。\n找到一个你想陪它做完的故事。",
                        color = GM.Muted,
                        style = MaterialTheme.typography.bodyMedium,
                        lineHeight = 22.sp,
                    )
                    Spacer(Modifier.height(18.dp))
                    AppTextField(
                        value = query,
                        onValueChange = { query = it.take(40) },
                        modifier = Modifier.fillMaxWidth().testTag("discover_search"),
                        placeholder = "搜故事、作者或关键词",
                        leadingIcon = Icons.Rounded.Search,
                        trailingIcon = if (query.isNotEmpty()) {
                            {
                                IconButton(onClick = { query = "" }) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "清空搜索",
                                        tint = GM.Muted,
                                    )
                                }
                            }
                        } else {
                            null
                        },
                    )
                }
            }
            item {
                Spacer(Modifier.height(16.dp))
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 18.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(allGenres, key = { it }) { genre ->
                        ChipButton(
                            text = genre,
                            selected = genreFilter == genre,
                            onClick = { genreFilter = genre },
                        )
                    }
                }
            }
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp)
                        .padding(top = 14.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                    ) {
                        listOf(
                            "all" to "全部",
                            "crowdfunding" to "众筹中",
                            "production" to "制作中",
                            "released" to "已完结",
                        ).forEach { (value, label) ->
                            ChipButton(
                                text = label,
                                selected = statusFilter == value,
                                onClick = { statusFilter = value },
                                modifier = Modifier.weight(1f),
                                fillWidth = true,
                            )
                        }
                    }
                    Spacer(Modifier.height(17.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "找到 ${filtered.size} 个好故事",
                            color = GM.Ink,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        Spacer(Modifier.weight(1f))
                        Box {
                            Surface(
                                onClick = { sortExpanded = true },
                                shape = MaterialTheme.shapes.small,
                                color = GM.Card,
                                contentColor = GM.Ink,
                                border = androidx.compose.foundation.BorderStroke(1.dp, GM.Line),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.SwapVert,
                                        contentDescription = null,
                                        tint = GM.Muted,
                                        modifier = Modifier.width(15.dp),
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        text = sortLabels[sortMode],
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Bold,
                                    )
                                    Spacer(Modifier.width(2.dp))
                                    Icon(
                                        imageVector = Icons.Rounded.ExpandMore,
                                        contentDescription = "切换排序",
                                        tint = GM.Muted,
                                        modifier = Modifier.width(16.dp),
                                    )
                                }
                            }
                            DropdownMenu(
                                expanded = sortExpanded,
                                onDismissRequest = { sortExpanded = false },
                            ) {
                                sortLabels.forEachIndexed { index, label ->
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = label,
                                                color = if (index == sortMode) GM.CoralDark else GM.Ink,
                                                fontWeight = if (index == sortMode) FontWeight.Bold else FontWeight.Normal,
                                            )
                                        },
                                        onClick = {
                                            sortMode = index
                                            sortExpanded = false
                                        },
                                    )
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                }
            }
            if (filtered.isEmpty()) {
                item {
                    EmptyState(
                        icon = Icons.Rounded.SearchOff,
                        title = "还没找到这样的故事",
                        text = "换个关键词，或清空筛选，再看看别的世界。",
                        actionLabel = "清空筛选",
                        onAction = { clearFilters() },
                    )
                }
            } else {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp),
                    ) {
                        filtered.chunked(2).forEachIndexed { index, rowProjects ->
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
                            if (index != filtered.chunked(2).lastIndex) Spacer(Modifier.height(14.dp))
                        }
                    }
                }
            }
        }
    }
}
