package com.gongmu.app.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.view.ViewGroup
import androidx.annotation.RawRes
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.gongmu.app.R
import com.gongmu.app.data.AppData
import com.gongmu.app.data.Creator
import com.gongmu.app.data.OperationResult
import com.gongmu.app.data.Project
import com.gongmu.app.data.ProjectComment
import com.gongmu.app.data.UserProfile
import com.gongmu.app.data.WatchCatalog
import com.gongmu.app.data.WatchClip
import com.gongmu.app.ui.components.AppBottomBar
import com.gongmu.app.ui.components.AppTextField
import com.gongmu.app.ui.components.Avatar
import com.gongmu.app.ui.components.BrandLogo
import com.gongmu.app.ui.components.PillTag
import com.gongmu.app.ui.components.PosterImage
import com.gongmu.app.ui.theme.DisplayFont
import com.gongmu.app.ui.theme.GM
import com.gongmu.app.ui.theme.parseHexColor
import com.gongmu.app.util.formatCount
import com.gongmu.app.util.relativeDay
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale

private const val WATCH_PREVIEW_POSITION_MS = 4_700L

@Composable
fun WatchScreen(
    data: AppData,
    onSelectTab: (String) -> Unit,
    onSearch: () -> Unit,
    onOpenProject: (String) -> Unit,
    onToggleFavorite: suspend (String) -> Boolean,
    onAddComment: suspend (String, String) -> OperationResult<ProjectComment>,
    onRecordWatch: (String, Long) -> Unit = { _, _ -> },
    onToggleFollowSeries: suspend (String) -> Boolean = { false },
    followedSlugs: Set<String> = emptySet(),
    initialClipSlug: String = "",
    initialResumeMs: Long = 0L,
    initialPage: Int = 0,
    enablePlayback: Boolean = true,
) {
    val context = LocalContext.current
    val clips = WatchCatalog.clips
    val projectBySlug = remember(data.projects) { data.projects.associateBy { it.slug } }
    val creatorById = remember(data.creators) { data.creators.associateBy { it.id } }
    val resolvedInitialPage = remember(initialClipSlug, initialPage) {
        clips.indexOfFirst { it.id == initialClipSlug }
            .takeIf { it >= 0 }
            ?: clips.indexOfFirst { it.projectSlug == initialClipSlug }
            .takeIf { it >= 0 }
            ?: initialPage.coerceIn(0, clips.lastIndex)
    }
    val safeResumeMs = if (initialResumeMs >= WatchCatalog.DURATION_MS - 350) {
        0L
    } else {
        initialResumeMs.coerceAtLeast(0L)
    }
    val pagerState = rememberPagerState(
        initialPage = resolvedInitialPage,
        pageCount = { clips.size },
    )
    val currentPage = pagerState.currentPage
    var pausedByUser by remember { mutableStateOf(false) }
    var muted by rememberSaveable { mutableStateOf(false) }
    var commentsProjectId by remember { mutableStateOf<String?>(null) }
    var episodesProjectSlug by remember { mutableStateOf<String?>(null) }
    var lifecycleResumed by remember { mutableStateOf(true) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(currentPage) {
        pausedByUser = false
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> lifecycleResumed = true
                Lifecycle.Event.ON_PAUSE -> lifecycleResumed = false
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    fun shareProject(project: Project) {
        val text = "正在共幕看《${project.title}》：${project.tagline}\n" +
            "上滑，一起刷下一部 AI 漫剧。"
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "共幕剧场 · ${project.title}")
            putExtra(Intent.EXTRA_TEXT, text)
        }
        context.startActivity(Intent.createChooser(intent, "分享《${project.title}》"))
    }

    Scaffold(
        containerColor = Color.Black,
        bottomBar = {
            AppBottomBar(
                selectedRoute = "watch",
                onSelect = onSelectTab,
            )
        },
    ) { padding ->
        VerticalPager(
            state = pagerState,
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .testTag("watch_pager"),
        ) { page ->
            val clip = clips[page]
            val project = projectBySlug[clip.projectSlug]
            if (project != null) {
                val creator = creatorById[project.creatorId] ?: Creator(
                    id = project.creatorId,
                    name = "共幕作者",
                    handle = "@gongmu",
                    studio = "共幕创作者",
                    bio = "",
                    avatarColor = "#746F64",
                    verified = false,
                    followers = 0,
                    completedCount = 0,
                    specialty = "",
                )
                val isCurrentPage = page == currentPage
                val nextClip = WatchCatalog.nextClip(clip.id)
                val nextPageIndex = nextClip?.let { next -> clips.indexOfFirst { it.id == next.id } } ?: -1
                WatchPage(
                    clip = clip,
                    project = project,
                    creator = creator,
                    pageIndex = page,
                    totalPages = clips.size,
                    isCurrentPage = isCurrentPage,
                    canPlay = isCurrentPage && lifecycleResumed && commentsProjectId == null,
                    pausedByUser = pausedByUser && isCurrentPage,
                    muted = muted,
                    isFavorite = project.id in data.favorites,
                    commentCount = clip.commentBase + project.comments.size,
                    episodeCount = WatchCatalog.clipsForSlug(project.slug).size,
                    isFollowingSeries = project.slug in followedSlugs,
                    initialPositionMs = if (page == resolvedInitialPage) safeResumeMs else 0L,
                    enablePlayback = enablePlayback,
                    onTogglePause = { if (isCurrentPage) pausedByUser = !pausedByUser },
                    onToggleMute = { muted = !muted },
                    onSearch = onSearch,
                    onToggleFavorite = {
                        scope.launch {
                            val added = onToggleFavorite(project.id)
                            android.widget.Toast.makeText(
                                context,
                                if (added) "已喜欢《${project.title}》" else "已取消喜欢",
                                android.widget.Toast.LENGTH_SHORT,
                            ).show()
                        }
                    },
                    onComments = { commentsProjectId = project.id },
                    onShare = { shareProject(project) },
                    onOpenProject = { onOpenProject(project.slug) },
                    onToggleFollowSeries = {
                        scope.launch {
                            val nowFollowing = onToggleFollowSeries(project.slug)
                            android.widget.Toast.makeText(
                                context,
                                if (nowFollowing) "已追剧《${project.title}》" else "已取消追剧",
                                android.widget.Toast.LENGTH_SHORT,
                            ).show()
                        }
                    },
                    onOpenEpisodes = { episodesProjectSlug = project.slug },
                    onPlayNext = if (nextPageIndex >= 0) {
                        {
                            scope.launch { pagerState.animateScrollToPage(nextPageIndex) }
                        }
                    } else {
                        null
                    },
                    onProgress = { position -> onRecordWatch(clip.id, position) },
                )
            }
        }
    }

    val commentsProject = commentsProjectId?.let { id -> data.projects.firstOrNull { it.id == id } }
    if (commentsProject != null) {
        WatchCommentsSheet(
            project = commentsProject,
            user = data.user,
            onDismiss = { commentsProjectId = null },
            onSubmit = { content -> onAddComment(commentsProject.id, content) },
            onOpenProject = {
                commentsProjectId = null
                onOpenProject(commentsProject.slug)
            },
        )
    }

    val episodesProject = episodesProjectSlug?.let { projectBySlug[it] }
    if (episodesProject != null) {
        WatchEpisodesSheet(
            project = episodesProject,
            episodes = WatchCatalog.clipsForSlug(episodesProject.slug),
            currentClipId = clips.getOrNull(currentPage)?.id.orEmpty(),
            onDismiss = { episodesProjectSlug = null },
            onOpenProject = {
                episodesProjectSlug = null
                onOpenProject(episodesProject.slug)
            },
            onSelectClip = { clipId ->
                episodesProjectSlug = null
                val index = clips.indexOfFirst { it.id == clipId }
                if (index >= 0) {
                    scope.launch { pagerState.animateScrollToPage(index) }
                }
            },
        )
    }
}

@Composable
@androidx.annotation.OptIn(markerClass = [UnstableApi::class])
private fun WatchPage(
    clip: WatchClip,
    project: Project,
    creator: Creator,
    pageIndex: Int,
    totalPages: Int,
    isCurrentPage: Boolean,
    canPlay: Boolean,
    pausedByUser: Boolean,
    muted: Boolean,
    isFavorite: Boolean,
    commentCount: Int,
    episodeCount: Int,
    isFollowingSeries: Boolean,
    initialPositionMs: Long,
    enablePlayback: Boolean,
    onTogglePause: () -> Unit,
    onToggleMute: () -> Unit,
    onSearch: () -> Unit,
    onToggleFavorite: () -> Unit,
    onComments: () -> Unit,
    onShare: () -> Unit,
    onOpenProject: () -> Unit,
    onToggleFollowSeries: () -> Unit,
    onOpenEpisodes: () -> Unit,
    onPlayNext: (() -> Unit)?,
    onProgress: (Long) -> Unit,
) {
    val context = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val inspection = LocalInspectionMode.current
    // Like flick/Reels: only the page that is actually visible owns an ExoPlayer.
    // Neighbour pages and the brief transition moment show the poster instead.
    val shouldUsePlayer = enablePlayback && !inspection && isCurrentPage
    var reloadKey by remember(clip.id) { mutableStateOf(0) }
    val player = remember(clip.id, shouldUsePlayer, reloadKey) {
        if (shouldUsePlayer) createWatchPlayer(context, clip.videoName) else null
    }
    var positionMs by remember(clip.id) {
        mutableLongStateOf(
            if (inspection || !enablePlayback) {
                WATCH_PREVIEW_POSITION_MS
            } else {
                initialPositionMs.coerceIn(0L, WatchCatalog.DURATION_MS.toLong())
            },
        )
    }
    var playerReady by remember(clip.id) { mutableStateOf(false) }
    var playerError by remember(clip.id) { mutableStateOf(false) }
    var dragProgress by remember(clip.id) { mutableStateOf<Float?>(null) }
    var isBoosted by remember(clip.id) { mutableStateOf(false) }

    DisposableEffect(view, isCurrentPage) {
        if (isCurrentPage) view.keepScreenOn = true
        onDispose {
            if (isCurrentPage) view.keepScreenOn = false
        }
    }
    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                playerError = true
                playerReady = false
            }
        }
        player?.addListener(listener)
        onDispose {
            player?.removeListener(listener)
            player?.pause()
            player?.release()
        }
    }
    LaunchedEffect(player) {
        playerReady = false
        if (player == null) playerError = false
    }
    LaunchedEffect(player, muted) {
        player?.volume = if (muted) 0f else 1f
    }
    LaunchedEffect(player, isCurrentPage, clip.id, reloadKey) {
        if (player != null && isCurrentPage) {
            val startAt = initialPositionMs.coerceIn(0L, WatchCatalog.DURATION_MS.toLong())
            player.seekTo(startAt)
            positionMs = startAt
            var ticks = 0
            try {
                while (true) {
                    val isReady = player.playbackState == Player.STATE_READY
                    if (isReady) {
                        positionMs = player.currentPosition.coerceAtLeast(0L)
                    }
                    playerReady = isReady
                    if (ticks % 10 == 0) {
                        val reportPosition = if (positionMs >= WatchCatalog.DURATION_MS - 800) {
                            WatchCatalog.DURATION_MS.toLong()
                        } else {
                            positionMs
                        }
                        onProgress(reportPosition)
                    }
                    ticks += 1
                    delay(100L)
                }
            } finally {
                onProgress(positionMs)
            }
        }
    }
    LaunchedEffect(player, canPlay, pausedByUser, isBoosted) {
        if (player != null) {
            player.setPlaybackSpeed(if (isBoosted) 2f else 1f)
            if (canPlay && !pausedByUser) {
                if (player.playbackState == Player.STATE_ENDED) player.seekTo(0L)
                player.play()
            } else {
                player.pause()
            }
        }
    }

    val captions = remember(project.id, clip.id) { WatchCatalog.captionsFor(clip, project) }
    val lineIndex = WatchCatalog.lineIndex(
        lineCount = captions.size,
        positionMs = positionMs,
        durationMs = WatchCatalog.DURATION_MS,
    )
    val progress = (positionMs.toFloat() / WatchCatalog.DURATION_MS.toFloat()).coerceIn(0f, 1f)
    val shownProgress = dragProgress ?: progress

    fun seekToFraction(fraction: Float) {
        val target = (fraction.coerceIn(0f, 1f) * WatchCatalog.DURATION_MS).toLong()
        positionMs = target
        player?.seekTo(target)
    }

    val captionStyle = TextStyle(
        color = GM.Paper,
        fontFamily = DisplayFont,
        fontWeight = FontWeight.Bold,
        fontSize = 23.sp,
        lineHeight = 32.sp,
        shadow = Shadow(
            color = Color.Black.copy(alpha = 0.86f),
            offset = Offset(0f, 2f),
            blurRadius = 10f,
        ),
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black),
    ) {
        PosterImage(
            cover = project.cover,
            modifier = Modifier.fillMaxSize(),
            contentDescription = "《${project.title}》动态漫剧画面",
        )
        if (player != null && isCurrentPage && playerReady) {
            AndroidView(
                factory = { viewContext ->
                    PlayerView(viewContext).apply {
                        useController = false
                        resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                        setShutterBackgroundColor(android.graphics.Color.TRANSPARENT)
                        setKeepContentOnPlayerReset(true)
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT,
                        )
                        this.player = player
                    }
                },
                modifier = Modifier.fillMaxSize(),
                update = { view -> view.player = player },
            )
        }

        // Cinematic scrims keep overlays legible over every poster / video frame.
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .height(170.dp)
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Black.copy(alpha = 0.64f), Color.Transparent),
                    ),
                ),
        )
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .fillMaxHeight(0.72f)
                .background(
                    Brush.verticalGradient(
                        colorStops = arrayOf(
                            0f to Color.Transparent,
                            0.26f to Color.Black.copy(alpha = 0.4f),
                            0.66f to Color.Black.copy(alpha = 0.84f),
                            1f to Color.Black.copy(alpha = 0.94f),
                        ),
                    ),
                ),
        )

        // Tap anywhere on the picture to pause / resume; controls sit above this layer.
        Box(
            modifier = Modifier
                .matchParentSize()
                .pointerInput(clip.id, pausedByUser, canPlay, player) {
                    val holdDelay = viewConfiguration.longPressTimeoutMillis + 40L
                    detectTapGestures(
                        onTap = { onTogglePause() },
                        onLongPress = { },
                        onPress = {
                            var boosted = false
                            val boostJob = scope.launch {
                                delay(holdDelay)
                                if (player != null && canPlay && !pausedByUser) {
                                    boosted = true
                                    isBoosted = true
                                }
                            }
                            try {
                                tryAwaitRelease()
                            } finally {
                                boostJob.cancel()
                                if (boosted) {
                                    boosted = false
                                    isBoosted = false
                                }
                            }
                        },
                    )
                },
        )

        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .padding(horizontal = 12.dp)
                .padding(top = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BrandLogo(compact = true)
            Spacer(Modifier.width(7.dp))
            Text(
                text = "剧场",
                color = GM.Lime,
                fontFamily = DisplayFont,
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp,
                lineHeight = 22.sp,
            )
            Spacer(Modifier.weight(1f))
            Surface(
                color = Color.Black.copy(alpha = 0.28f),
                contentColor = GM.Paper,
                shape = RoundedCornerShape(100),
            ) {
                Text(
                    text = "${pageIndex + 1} / $totalPages",
                    color = GM.Paper.copy(alpha = 0.88f),
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .padding(horizontal = 8.dp, vertical = 5.dp)
                        .testTag("watch_page_indicator"),
                )
            }
            Spacer(Modifier.width(6.dp))
            WatchRoundIcon(
                icon = if (muted) Icons.Rounded.VolumeOff else Icons.Rounded.VolumeUp,
                description = if (muted) "打开声音" else "静音",
                onClick = onToggleMute,
            )
            Spacer(Modifier.width(6.dp))
            WatchRoundIcon(
                icon = Icons.Rounded.Search,
                description = "搜索好故事",
                onClick = onSearch,
            )
        }

        if (pausedByUser) {
            Surface(
                onClick = onTogglePause,
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(78.dp),
                shape = CircleShape,
                color = Color.Black.copy(alpha = 0.42f),
                contentColor = GM.Paper,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = "继续播放",
                        modifier = Modifier.size(44.dp),
                    )
                }
            }
        }

        if (shouldUsePlayer && player != null && !playerReady && !playerError) {
            Surface(
                modifier = Modifier
                    .align(Alignment.Center)
                    .testTag("watch_buffering"),
                shape = RoundedCornerShape(100),
                color = Color.Black.copy(alpha = 0.42f),
                contentColor = GM.Paper,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        color = GM.Lime,
                        strokeWidth = 2.dp,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "正在准备画面…",
                        color = GM.Paper,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }

        if (shouldUsePlayer && playerError) {
            Surface(
                onClick = {
                    playerError = false
                    playerReady = false
                    reloadKey += 1
                },
                modifier = Modifier
                    .align(Alignment.Center)
                    .testTag("watch_retry_button"),
                shape = RoundedCornerShape(20.dp),
                color = Color.Black.copy(alpha = 0.62f),
                contentColor = GM.Paper,
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 13.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = "视频暂时无法播放",
                        color = GM.Paper,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "点击重试",
                        color = GM.Lime,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }

        if (isBoosted) {
            Surface(
                modifier = Modifier
                    .align(Alignment.Center)
                    .testTag("watch_boost_indicator"),
                shape = RoundedCornerShape(100),
                color = Color.Black.copy(alpha = 0.56f),
                contentColor = GM.Paper,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 13.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.FastForward,
                        contentDescription = null,
                        tint = GM.Lime,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = "2× 加速播放中",
                        color = GM.Paper,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onOpenProject,
                )
                .padding(start = 16.dp, end = 82.dp, bottom = 24.dp),
        ) {
            Crossfade(
                targetState = lineIndex,
                animationSpec = tween(durationMillis = 380),
                label = "watch-caption",
            ) { index ->
                Text(
                    text = captions.getOrElse(index) { captions.last() },
                    style = captionStyle,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.height(14.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                PillTag(
                    text = "AI 漫剧 · ${clip.episodeLabel}",
                    background = GM.Lime,
                    contentColor = GM.Ink,
                )
                WatchMiniAction(
                    text = "选集 · $episodeCount",
                    icon = Icons.Rounded.PlaylistPlay,
                    description = "打开选集",
                    tag = "watch_episodes",
                    onClick = onOpenEpisodes,
                )
                if (onPlayNext != null) {
                    WatchMiniAction(
                        text = "下一集",
                        icon = Icons.Rounded.SkipNext,
                        description = "播放下一集",
                        tag = "watch_next_episode",
                        onClick = onPlayNext,
                    )
                }
            }
            Spacer(Modifier.height(9.dp))
            Text(
                text = "《${project.title}》",
                color = GM.Paper,
                fontFamily = DisplayFont,
                fontWeight = FontWeight.Bold,
                fontSize = 25.sp,
                lineHeight = 31.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "${clip.headline} · ${project.genre}",
                color = GM.Paper.copy(alpha = 0.86f),
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(5.dp))
            Text(
                text = project.tagline,
                color = GM.Paper.copy(alpha = 0.84f),
                fontSize = 13.sp,
                lineHeight = 20.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(11.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Avatar(
                    name = creator.name,
                    colorHex = creator.avatarColor,
                    size = 24.dp,
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = creator.name,
                    color = GM.Paper,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                )
                Spacer(Modifier.width(5.dp))
                Text(
                    text = "· ${creator.studio}",
                    color = GM.Paper.copy(alpha = 0.68f),
                    fontSize = 10.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            }
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Rounded.MusicNote,
                    contentDescription = null,
                    tint = GM.Lime,
                    modifier = Modifier.size(13.dp),
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    text = clip.music,
                    color = GM.Paper.copy(alpha = 0.66f),
                    fontSize = 10.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 12.dp, bottom = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            WatchAction(
                icon = if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                description = if (isFavorite) "取消喜欢《${project.title}》" else "喜欢《${project.title}》",
                count = watchCount(clip.likeBase + if (isFavorite) 1 else 0),
                tint = if (isFavorite) GM.Coral else GM.Paper,
                background = if (isFavorite) GM.Coral.copy(alpha = 0.18f) else Color.Black.copy(alpha = 0.32f),
                onClick = onToggleFavorite,
            )
            WatchAction(
                icon = if (isFollowingSeries) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkAdd,
                description = if (isFollowingSeries) {
                    "取消追剧《${project.title}》"
                } else {
                    "追剧《${project.title}》"
                },
                count = if (isFollowingSeries) "已追剧" else "追剧",
                tint = if (isFollowingSeries) GM.Lime else GM.Paper,
                background = if (isFollowingSeries) GM.Lime.copy(alpha = 0.18f) else Color.Black.copy(alpha = 0.32f),
                onClick = onToggleFollowSeries,
            )
            WatchAction(
                icon = Icons.Rounded.ChatBubbleOutline,
                description = "评论《${project.title}》",
                count = watchCount(commentCount),
                tint = GM.Paper,
                background = Color.Black.copy(alpha = 0.32f),
                onClick = onComments,
            )
            WatchAction(
                icon = Icons.Rounded.Share,
                description = "分享《${project.title}》",
                count = watchCount(clip.shareBase),
                tint = GM.Paper,
                background = Color.Black.copy(alpha = 0.32f),
                onClick = onShare,
            )
        }

        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(24.dp)
                .testTag("watch_progress")
                .pointerInput(clip.id) {
                    detectTapGestures { offset ->
                        seekToFraction(offset.x / size.width.toFloat())
                    }
                }
                .pointerInput(clip.id) {
                    detectHorizontalDragGestures(
                        onDragStart = { offset ->
                            dragProgress = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                        },
                        onHorizontalDrag = { change, _ ->
                            dragProgress = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                        },
                        onDragEnd = {
                            val fraction = dragProgress ?: return@detectHorizontalDragGestures
                            dragProgress = null
                            seekToFraction(fraction)
                        },
                        onDragCancel = { dragProgress = null },
                    )
                },
            contentAlignment = Alignment.CenterStart,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .background(Color.White.copy(alpha = 0.22f)),
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth(shownProgress)
                    .height(3.dp)
                    .background(GM.Lime),
            )
            if (dragProgress != null) {
                Surface(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .offset(y = (-28).dp)
                        .testTag("watch_seek_preview"),
                    shape = RoundedCornerShape(100),
                    color = Color.Black.copy(alpha = 0.72f),
                    contentColor = GM.Paper,
                ) {
                    Text(
                        text = "${watchTime((shownProgress * WatchCatalog.DURATION_MS).toLong())} / ${watchTime(WatchCatalog.DURATION_MS.toLong())}",
                        color = GM.Paper,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun WatchRoundIcon(
    icon: ImageVector,
    description: String,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        modifier = Modifier.size(38.dp),
        shape = CircleShape,
        color = Color.Black.copy(alpha = 0.26f),
        contentColor = GM.Paper,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = description,
                tint = GM.Paper,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
private fun WatchAction(
    icon: ImageVector,
    description: String,
    count: String,
    tint: Color,
    background: Color,
    onClick: () -> Unit,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Surface(
            onClick = onClick,
            modifier = Modifier.size(46.dp),
            shape = CircleShape,
            color = background,
            contentColor = tint,
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = description,
                    tint = tint,
                    modifier = Modifier.size(25.dp),
                )
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = count,
            color = GM.Paper,
            fontSize = 10.sp,
            lineHeight = 13.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
    }
}

@Composable
private fun WatchMiniAction(
    text: String,
    icon: ImageVector,
    description: String,
    tag: String,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        modifier = Modifier.testTag(tag),
        shape = RoundedCornerShape(100),
        color = Color.White.copy(alpha = 0.14f),
        contentColor = GM.Paper,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = description,
                tint = GM.Paper,
                modifier = Modifier.size(13.dp),
            )
            Spacer(Modifier.width(4.dp))
            Text(
                text = text,
                color = GM.Paper,
                fontSize = 10.5.sp,
                lineHeight = 14.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
            )
        }
    }
}

@RawRes
private fun watchVideoRes(videoName: String): Int = when (videoName) {
    "watch_fog" -> R.raw.watch_fog
    "watch_sunset" -> R.raw.watch_sunset
    "watch_cat" -> R.raw.watch_cat
    "watch_heart" -> R.raw.watch_heart
    "watch_midnight" -> R.raw.watch_midnight
    "watch_summer" -> R.raw.watch_summer
    "watch_inn" -> R.raw.watch_inn
    "watch_moon" -> R.raw.watch_moon
    "watch_fog_ep2" -> R.raw.watch_fog_ep2
    "watch_sunset_ep2" -> R.raw.watch_sunset_ep2
    "watch_cat_ep2" -> R.raw.watch_cat_ep2
    "watch_heart_ep2" -> R.raw.watch_heart_ep2
    "watch_midnight_ep2" -> R.raw.watch_midnight_ep2
    "watch_summer_ep2" -> R.raw.watch_summer_ep2
    "watch_inn_ep2" -> R.raw.watch_inn_ep2
    "watch_moon_ep2" -> R.raw.watch_moon_ep2
    else -> 0
}

private fun createWatchPlayer(context: Context, videoName: String): ExoPlayer? {
    val rawId = watchVideoRes(videoName)
    if (rawId == 0) return null
    return runCatching {
        ExoPlayer.Builder(context.applicationContext).build().apply {
            repeatMode = Player.REPEAT_MODE_ONE
            setHandleAudioBecomingNoisy(true)
            setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .build(),
                true,
            )
            setMediaItem(MediaItem.fromUri(Uri.parse("android.resource://${context.packageName}/$rawId")))
            prepare()
        }
    }.getOrNull()
}

private fun watchCount(value: Int): String {
    if (value < 10_000) return formatCount(value)
    return String.format(Locale.CHINA, "%.1f", value / 10_000.0)
        .removeSuffix(".0") + "万"
}

private fun watchTime(ms: Long): String {
    val totalSeconds = (ms.coerceIn(0L, WatchCatalog.DURATION_MS.toLong()) / 1000L).toInt()
    return String.format(Locale.CHINA, "%02d:%02d", totalSeconds / 60, totalSeconds % 60)
}

@Composable
private fun WatchCommentsSheet(
    project: Project,
    user: UserProfile,
    onDismiss: () -> Unit,
    onSubmit: suspend (String) -> OperationResult<ProjectComment>,
    onOpenProject: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var text by rememberSaveable { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    val canSend = text.trim().length in 2..280
    val scope = rememberCoroutineScope()

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = GM.Paper,
        contentColor = GM.Ink,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.86f)
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 20.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "评论 · ${project.comments.size}",
                        color = GM.Ink,
                        fontFamily = DisplayFont,
                        fontWeight = FontWeight.Bold,
                        fontSize = 25.sp,
                        lineHeight = 31.sp,
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = "《${project.title}》的观众正在聊",
                        color = GM.Muted,
                        fontSize = 12.sp,
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "关闭评论",
                        tint = GM.Ink,
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            HorizontalDivider(color = GM.Line.copy(alpha = 0.75f))
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(top = 14.dp),
            ) {
                if (project.comments.isEmpty()) {
                    Text(
                        text = "还没有评论，来留下第一句吧。",
                        color = GM.Muted,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(vertical = 36.dp),
                    )
                } else {
                    project.comments.forEachIndexed { index, comment ->
                        WatchCommentRow(comment)
                        if (index != project.comments.lastIndex) {
                            HorizontalDivider(
                                color = GM.Line.copy(alpha = 0.6f),
                                modifier = Modifier.padding(vertical = 12.dp),
                            )
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
                Surface(
                    onClick = onOpenProject,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = GM.LimeSoft,
                    contentColor = GM.Ink,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "去项目页看看这部漫剧",
                            color = GM.Ink,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f),
                        )
                        Icon(
                            imageVector = Icons.Rounded.ArrowForward,
                            contentDescription = null,
                            tint = GM.Ink,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
            ) {
                Avatar(
                    name = user.name,
                    colorHex = user.avatarColor,
                    size = 34.dp,
                )
                Spacer(Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    AppTextField(
                        value = text,
                        onValueChange = {
                            text = it.take(280)
                            error = null
                        },
                        modifier = Modifier.fillMaxWidth().testTag("watch_comment_input"),
                        placeholder = "说点什么，和同好一起聊…",
                        singleLine = false,
                        minLines = 2,
                        maxLines = 4,
                        supportingText = error ?: "${text.length}/280 · 至少 2 个字符",
                        isError = error != null,
                        trailingIcon = {
                            IconButton(
                                onClick = {
                                    scope.launch {
                                        when (val result = onSubmit(text)) {
                                            is OperationResult.Success -> {
                                                text = ""
                                                error = null
                                            }
                                            is OperationResult.Failure -> error = result.message
                                        }
                                    }
                                },
                                enabled = canSend,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Send,
                                    contentDescription = "发布评论",
                                    tint = if (canSend) GM.Coral else GM.Line,
                                )
                            }
                        },
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun WatchCommentRow(comment: ProjectComment) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
    ) {
        Avatar(
            name = comment.userName,
            colorHex = comment.avatarColor,
            size = 32.dp,
        )
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = comment.userName,
                    color = GM.Ink,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Bold,
                )
                if (comment.isSupporter) {
                    Spacer(Modifier.width(6.dp))
                    PillTag(
                        text = "已支持",
                        background = GM.CoralSoft,
                        contentColor = GM.CoralDark,
                    )
                }
                Spacer(Modifier.weight(1f))
                Text(
                    text = relativeDay(comment.createdAt),
                    color = GM.Muted,
                    fontSize = 10.5.sp,
                )
            }
            Spacer(Modifier.height(5.dp))
            Text(
                text = comment.content,
                color = GM.Ink.copy(alpha = 0.86f),
                fontSize = 13.sp,
                lineHeight = 22.sp,
            )
        }
    }
}

@Composable
private fun WatchEpisodesSheet(
    project: Project,
    episodes: List<WatchClip>,
    currentClipId: String,
    onDismiss: () -> Unit,
    onOpenProject: () -> Unit,
    onSelectClip: (String) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = GM.Paper,
        contentColor = GM.Ink,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 18.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "选集 ·《${project.title}》",
                        color = GM.Ink,
                        fontFamily = DisplayFont,
                        fontWeight = FontWeight.Bold,
                        fontSize = 24.sp,
                        lineHeight = 31.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = "共 ${episodes.size} 集 · 每集 12 秒 · 本地演示样片",
                        color = GM.Muted,
                        fontSize = 12.sp,
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "关闭选集",
                        tint = GM.Ink,
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                PosterImage(
                    cover = project.cover,
                    modifier = Modifier
                        .width(58.dp)
                        .height(78.dp),
                    cornerRadius = 13.dp,
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = project.tagline,
                        color = GM.Ink,
                        fontSize = 12.5.sp,
                        lineHeight = 19.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "${project.genre} · ${project.duration}",
                        color = GM.Muted,
                        fontSize = 11.sp,
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
            episodes.forEachIndexed { index, episode ->
                val isCurrent = episode.id == currentClipId
                Surface(
                    onClick = { onSelectClip(episode.id) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp)
                        .testTag("episode_${episode.id}"),
                    shape = RoundedCornerShape(18.dp),
                    color = if (isCurrent) GM.Ink else GM.Card,
                    contentColor = if (isCurrent) GM.Paper else GM.Ink,
                    border = if (isCurrent) null else BorderStroke(1.dp, GM.Line),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 13.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(if (isCurrent) GM.Lime else GM.PaperDeep),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "${index + 1}",
                                color = GM.Ink,
                                fontFamily = com.gongmu.app.ui.theme.NumericFont,
                                fontSize = 19.sp,
                            )
                        }
                        Spacer(Modifier.width(11.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${episode.episodeLabel} · ${episode.headline}",
                                color = if (isCurrent) GM.Paper else GM.Ink,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Spacer(Modifier.height(3.dp))
                            Text(
                                text = "00:12 · ${episode.music}",
                                color = if (isCurrent) GM.MutedOnDark else GM.Muted,
                                fontSize = 10.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (isCurrent) {
                            PillTag(
                                text = "播放中",
                                background = GM.Lime,
                                contentColor = GM.Ink,
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = "播放${episode.episodeLabel}",
                                tint = GM.CoralDark,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
            Surface(
                onClick = onOpenProject,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = GM.PaperDeep,
                contentColor = GM.Ink,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "查看《${project.title}》的项目页与众筹进度",
                        color = GM.Ink,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f),
                    )
                    Icon(
                        imageVector = Icons.Rounded.ArrowForward,
                        contentDescription = null,
                        tint = GM.Ink,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
    }
}
