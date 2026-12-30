package com.gongmu.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Info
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gongmu.app.data.AppData
import com.gongmu.app.data.Catalog
import com.gongmu.app.data.CreateProjectInput
import com.gongmu.app.data.CreateTierInput
import com.gongmu.app.data.OperationResult
import com.gongmu.app.data.Project
import com.gongmu.app.ui.components.AppTextField
import com.gongmu.app.ui.components.Avatar
import com.gongmu.app.ui.components.BackTopBar
import com.gongmu.app.ui.components.ChipButton
import com.gongmu.app.ui.components.InlineNotice
import com.gongmu.app.ui.components.NumberField
import com.gongmu.app.ui.components.OutlineButton
import com.gongmu.app.ui.components.PillTag
import com.gongmu.app.ui.components.PosterImage
import com.gongmu.app.ui.components.PrimaryButton
import com.gongmu.app.ui.components.StatusBadge
import com.gongmu.app.ui.theme.DisplayFont
import com.gongmu.app.ui.theme.GM
import com.gongmu.app.ui.theme.NumericFont
import com.gongmu.app.util.DAY_MS
import com.gongmu.app.util.formatDateCn
import com.gongmu.app.util.formatMoney
import kotlinx.coroutines.launch

private data class TierDraft(
    val title: String,
    val price: String,
    val description: String,
    val limit: String,
    val delivery: String,
    val perks: String,
)

private fun defaultTiers(): List<TierDraft> = listOf(
    TierDraft(
        title = "抢先看票",
        price = "39",
        description = "项目成功后，第一时间解锁全季高清成片。",
        limit = "",
        delivery = "众筹成功后 60 天内",
        perks = "全季高清成片抢先看\n电子感谢卡",
    ),
    TierDraft(
        title = "主创同行票",
        price = "89",
        description = "成片、设定集和幕后故事，一个都不少。",
        limit = "300",
        delivery = "众筹成功后 75 天内",
        perks = "全季高清成片抢先看\n幕后设定集电子版\n片尾感谢名单",
    ),
)

private data class CreateStep(
    val number: String,
    val title: String,
)

@Composable
fun CreateProjectScreen(
    data: AppData,
    onBack: () -> Unit,
    onCreate: suspend (CreateProjectInput) -> OperationResult<Project>,
    onCreated: (String) -> Unit,
    initialStep: Int = 0,
    initialScroll: Int = 0,
) {
    val scope = rememberCoroutineScope()
    val scrollState = rememberScrollState(initial = initialScroll.coerceAtLeast(0))
    val baseNow = remember { System.currentTimeMillis() }
    var step by rememberSaveable(initialStep) { mutableIntStateOf(initialStep) }
    var title by rememberSaveable { mutableStateOf("") }
    var tagline by rememberSaveable { mutableStateOf("") }
    var genre by rememberSaveable { mutableStateOf("") }
    var tags by remember { mutableStateOf(setOf<String>()) }
    var synopsis by rememberSaveable { mutableStateOf("") }
    var creatorNote by rememberSaveable { mutableStateOf("") }
    var tools by remember { mutableStateOf(setOf<String>()) }
    var cover by rememberSaveable { mutableStateOf(Catalog.covers.first().key) }
    var goal by rememberSaveable { mutableStateOf("50000") }
    var fundingDays by rememberSaveable { mutableIntStateOf(21) }
    var episodeCount by rememberSaveable { mutableIntStateOf(8) }
    var duration by rememberSaveable { mutableStateOf(Catalog.durationOptions[1]) }
    var tiers by remember { mutableStateOf(defaultTiers()) }
    var expandedTier by remember { mutableIntStateOf(0) }
    var agreed by rememberSaveable { mutableStateOf(false) }
    var errors by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var submitError by remember { mutableStateOf<String?>(null) }

    val steps = listOf(
        CreateStep("01", "故事设定"),
        CreateStep("02", "众筹计划"),
        CreateStep("03", "确认发布"),
    )
    val endAt = baseNow + fundingDays * DAY_MS
    val selectedCover = Catalog.cover(cover)
    val minTierPrice = tiers.mapNotNull { it.price.toIntOrNull() }.minOrNull() ?: 0

    fun clearError(key: String) {
        if (errors.containsKey(key)) errors = errors - key
        if (submitError != null) submitError = null
    }

    fun goToStep(nextStep: Int) {
        step = nextStep
        errors = emptyMap()
        submitError = null
        scope.launch { scrollState.scrollTo(0) }
    }

    fun validateStepZero(): Boolean {
        val next = mutableMapOf<String, String>()
        if (title.trim().length !in 2..24) next["title"] = "项目名称需为 2–24 个字符"
        if (tagline.trim().length !in 6..36) next["tagline"] = "一句话卖点需为 6–36 个字符"
        if (genre.isBlank()) next["genre"] = "请选择一个故事类型"
        if (tags.isEmpty()) next["tags"] = "请至少选择一个氛围标签"
        if (synopsis.trim().length !in 30..1200) next["synopsis"] = "故事梗概至少需要 30 个字符"
        if (creatorNote.trim().length !in 10..500) next["creatorNote"] = "创作者的话需为 10–500 个字符"
        errors = next
        if (next.isNotEmpty()) {
            scope.launch { scrollState.animateScrollTo(0) }
            return false
        }
        return true
    }

    fun validateStepOne(): Boolean {
        val next = mutableMapOf<String, String>()
        val goalNumber = goal.toIntOrNull()
        if (goalNumber == null || goalNumber !in 3000..5_000_000) {
            next["goal"] = "众筹目标需为 ¥3,000–¥5,000,000"
        }
        if (tiers.isEmpty()) next["tiers"] = "至少需要设置 1 个支持档位"
        if (tiers.size > 4) next["tiers"] = "最多设置 4 个支持档位"
        tiers.forEachIndexed { index, tier ->
            if (tier.title.trim().length !in 2..16) next["tier_${index}_title"] = "档位名称需为 2–16 个字符"
            val priceValue = tier.price.toIntOrNull()
            if (priceValue == null || priceValue !in 1..200_000) next["tier_${index}_price"] = "支持金额需为 ¥1–¥200,000"
            if (tier.description.trim().length !in 4..80) next["tier_${index}_description"] = "档位说明需为 4–80 个字符"
            if (tier.limit.isNotBlank()) {
                val limitValue = tier.limit.toIntOrNull()
                if (limitValue == null || limitValue !in 1..100_000) next["tier_${index}_limit"] = "名额需为 1–100,000，或留空表示不限"
            }
            if (tier.delivery.trim().length !in 2..30) next["tier_${index}_delivery"] = "请填写预计交付时间（2–30 个字符）"
            val perkLines = tier.perks.lines().map { it.trim() }.filter { it.isNotEmpty() }
            when {
                perkLines.isEmpty() -> next["tier_${index}_perks"] = "至少填写一项回报内容"
                perkLines.size > 8 -> next["tier_${index}_perks"] = "每个档位最多填写 8 项回报内容"
                perkLines.any { it.length > 30 } -> next["tier_${index}_perks"] = "每项回报内容不能超过 30 个字符"
                tier.perks.lines().count { it.trim().isNotEmpty() } > 8 -> next["tier_${index}_perks"] = "每个档位最多填写 8 项回报内容"
            }
        }
        errors = next
        val firstBadTier = tiers.indices.firstOrNull { index -> next.keys.any { it.startsWith("tier_${index}_") } }
        if (firstBadTier != null) expandedTier = firstBadTier
        if (next.isNotEmpty()) {
            scope.launch { scrollState.animateScrollTo(0) }
            return false
        }
        return true
    }

    fun submit() {
        if (!agreed) return
        val input = CreateProjectInput(
            title = title.trim(),
            tagline = tagline.trim(),
            genre = genre,
            genres = (listOf(genre) + tags).distinct(),
            synopsis = synopsis.trim(),
            cover = cover,
            goal = goal.toIntOrNull() ?: 0,
            endAt = endAt,
            episodeCount = episodeCount,
            duration = duration,
            tools = tools.toList(),
            creatorNote = creatorNote.trim(),
            tiers = tiers.map { tier ->
                CreateTierInput(
                    title = tier.title.trim(),
                    description = tier.description.trim(),
                    price = tier.price.toIntOrNull() ?: 0,
                    limit = tier.limit.trim().toIntOrNull(),
                    estimatedDelivery = tier.delivery.trim(),
                    perks = tier.perks.lines().map { it.trim() }.filter { it.isNotEmpty() },
                )
            },
        )
        scope.launch {
            when (val result = onCreate(input)) {
                is OperationResult.Success -> onCreated(result.value.slug)
                is OperationResult.Failure -> submitError = result.message
            }
        }
    }

    fun handleBack() {
        if (step > 0) {
            goToStep(step - 1)
        } else {
            onBack()
        }
    }

    BackHandler(enabled = step > 0) { goToStep(step - 1) }

    Scaffold(
        containerColor = GM.Paper,
        topBar = {
            BackTopBar(
                title = "发起新众筹",
                subtitle = "共幕创作中心 · ${
                    when (step) {
                        0 -> "故事设定"
                        1 -> "众筹计划"
                        else -> "确认发布"
                    }
                }",
                onBack = { handleBack() },
            )
        },
        bottomBar = {
            CreateBottomBar(
                step = step,
                canSubmit = agreed,
                onPrevious = { goToStep(step - 1) },
                onNext = {
                    when (step) {
                        0 -> if (validateStepZero()) goToStep(1)
                        1 -> if (validateStepOne()) goToStep(2)
                    }
                },
                onSubmit = { submit() },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            CreateStepIndicator(
                steps = steps,
                currentStep = step,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp)
                    .padding(top = 16.dp, bottom = 8.dp),
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(scrollState)
                    .padding(horizontal = 18.dp),
            ) {
                Spacer(Modifier.height(12.dp))
                if (errors.isNotEmpty()) {
                    InlineNotice(
                        text = "还有 ${errors.size} 处需要补充或修正，请查看标红的字段。",
                        background = GM.CoralSoft,
                        contentColor = GM.Danger,
                        icon = Icons.Rounded.Info,
                    )
                    Spacer(Modifier.height(14.dp))
                }
                when (step) {
                    0 -> StorySetupStep(
                        title = title,
                        tagline = tagline,
                        genre = genre,
                        tags = tags,
                        synopsis = synopsis,
                        creatorNote = creatorNote,
                        tools = tools,
                        cover = cover,
                        errors = errors,
                        onTitleChange = {
                            title = it.take(24)
                            clearError("title")
                        },
                        onTaglineChange = {
                            tagline = it.take(36)
                            clearError("tagline")
                        },
                        onGenreChange = {
                            genre = it
                            clearError("genre")
                        },
                        onTagToggle = { tag ->
                            if (tag in tags) {
                                tags = tags - tag
                            } else if (tags.size < 4) {
                                tags = tags + tag
                                clearError("tags")
                            } else {
                                errors = errors + ("tags" to "氛围标签最多选择 4 个")
                            }
                        },
                        onSynopsisChange = {
                            synopsis = it.take(1200)
                            clearError("synopsis")
                        },
                        onCreatorNoteChange = {
                            creatorNote = it.take(500)
                            clearError("creatorNote")
                        },
                        onToolToggle = { tool ->
                            if (tool in tools) {
                                tools = tools - tool
                                clearError("tools")
                            } else if (tools.size < 6) {
                                tools = tools + tool
                                clearError("tools")
                            } else {
                                errors = errors + ("tools" to "创作工具最多选择 6 项")
                            }
                        },
                        onCoverChange = { cover = it },
                    )
                    1 -> FundingSetupStep(
                        goal = goal,
                        fundingDays = fundingDays,
                        episodeCount = episodeCount,
                        duration = duration,
                        tiers = tiers,
                        expandedTier = expandedTier,
                        errors = errors,
                        endAt = endAt,
                        onGoalChange = {
                            goal = it
                            clearError("goal")
                        },
                        onFundingDaysChange = { fundingDays = it },
                        onEpisodeCountChange = { episodeCount = it },
                        onDurationChange = { duration = it },
                        onExpandedTierChange = { expandedTier = it },
                        onTierChange = { index, transform ->
                            tiers = tiers.mapIndexed { i, tier -> if (i == index) transform(tier) else tier }
                            errors = errors.filterKeys { !it.startsWith("tier_$index") }
                        },
                        onDeleteTier = { index ->
                            if (tiers.size > 1) {
                                tiers = tiers.filterIndexed { i, _ -> i != index }
                                expandedTier = expandedTier.coerceAtMost(tiers.lastIndex)
                                errors = errors.filterKeys { !it.startsWith("tier_") }
                            }
                        },
                        onAddTier = {
                            if (tiers.size < 4) {
                                val newTier = TierDraft(
                                    title = "新支持档位",
                                    price = "99",
                                    description = "请填写档位说明，告诉支持者这份支持包含什么。",
                                    limit = "",
                                    delivery = "众筹成功后 60 天内",
                                    perks = "全季高清成片抢先看",
                                )
                                tiers = tiers + newTier
                                expandedTier = tiers.lastIndex
                                errors = errors.filterKeys { !it.startsWith("tier_") }
                            }
                        },
                    )
                    else -> ConfirmStep(
                        data = data,
                        title = title,
                        tagline = tagline,
                        genre = genre,
                        tags = tags,
                        cover = cover,
                        goal = goal,
                        fundingDays = fundingDays,
                        endAt = endAt,
                        episodeCount = episodeCount,
                        duration = duration,
                        tiers = tiers,
                        tools = tools,
                        agreed = agreed,
                        onAgreedChange = { agreed = it },
                        submitError = submitError,
                    )
                }
                Spacer(Modifier.height(26.dp))
            }
        }
    }
}

@Composable
private fun CreateStepIndicator(
    steps: List<CreateStep>,
    currentStep: Int,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        color = GM.Card,
        border = BorderStroke(1.dp, GM.Line),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 13.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            steps.forEachIndexed { index, item ->
                val reached = index <= currentStep
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(24.dp)
                            .clip(CircleShape)
                            .background(if (reached) GM.Ink else GM.PaperDeep),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (index < currentStep) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                tint = GM.Lime,
                                modifier = Modifier.size(14.dp),
                            )
                        } else {
                            Text(
                                text = item.number,
                                color = if (reached) GM.Lime else GM.Muted,
                                fontFamily = NumericFont,
                                fontSize = 14.sp,
                            )
                        }
                    }
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = item.title,
                        color = if (index == currentStep) GM.Ink else GM.Muted,
                        fontSize = 11.5.sp,
                        fontWeight = if (index == currentStep) FontWeight.Bold else FontWeight.Normal,
                        maxLines = 1,
                    )
                }
                if (index != steps.lastIndex) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 7.dp)
                            .height(1.dp)
                            .background(if (index < currentStep) GM.Ink else GM.Line),
                    )
                }
            }
        }
    }
}

@Composable
private fun StepHeading(
    eyebrow: String,
    title: String,
    subtitle: String,
) {
    Column {
        Text(
            text = eyebrow,
            color = GM.Coral,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.2.sp,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.headlineMedium,
            color = GM.Ink,
            lineHeight = 34.sp,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = subtitle,
            color = GM.Muted,
            fontSize = 12.5.sp,
            lineHeight = 21.sp,
        )
    }
}

@Composable
private fun FieldLabel(
    text: String,
    required: Boolean = false,
    hint: String? = null,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = text,
            color = GM.Ink,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
        )
        if (required) {
            Spacer(Modifier.width(3.dp))
            Text(text = "*", color = GM.Coral, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        }
        if (hint != null) {
            Spacer(Modifier.width(7.dp))
            Text(
                text = hint,
                color = GM.Muted,
                fontSize = 10.5.sp,
                lineHeight = 15.sp,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun FieldError(text: String?) {
    if (text != null) {
        Spacer(Modifier.height(5.dp))
        Text(
            text = text,
            color = GM.Danger,
            fontSize = 11.sp,
            lineHeight = 16.sp,
        )
    }
}

@Composable
private fun StorySetupStep(
    title: String,
    tagline: String,
    genre: String,
    tags: Set<String>,
    synopsis: String,
    creatorNote: String,
    tools: Set<String>,
    cover: String,
    errors: Map<String, String>,
    onTitleChange: (String) -> Unit,
    onTaglineChange: (String) -> Unit,
    onGenreChange: (String) -> Unit,
    onTagToggle: (String) -> Unit,
    onSynopsisChange: (String) -> Unit,
    onCreatorNoteChange: (String) -> Unit,
    onToolToggle: (String) -> Unit,
    onCoverChange: (String) -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        StepHeading(
            eyebrow = "STEP 01 · 故事设定",
            title = "先让别人，\n看见这个故事。",
            subtitle = "一个抓人的名字、一句让人记住的话，再加一张合适的封面。",
        )
        Spacer(Modifier.height(20.dp))
        Surface(
            modifier = Modifier.fillMaxWidth().testTag("create_title"),
            shape = RoundedCornerShape(24.dp),
            color = GM.Card,
            border = BorderStroke(1.dp, GM.Line),
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    PosterImage(
                        cover = cover,
                        modifier = Modifier
                            .width(90.dp)
                            .height(120.dp),
                        cornerRadius = 16.dp,
                    )
                    Spacer(Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "封面风格",
                            color = GM.Ink,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "选择一张与你故事气质相符的原创插画，它会是项目的主视觉。",
                            color = GM.Muted,
                            fontSize = 11.5.sp,
                            lineHeight = 18.sp,
                        )
                        Spacer(Modifier.height(8.dp))
                        PillTag(
                            text = "${Catalog.cover(cover).name} · ${Catalog.cover(cover).hint}",
                            background = GM.LimeSoft,
                            contentColor = GM.Ink,
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(9.dp),
                ) {
                    Catalog.covers.forEach { option ->
                        CoverChoice(
                            option = option,
                            selected = cover == option.key,
                            onClick = { onCoverChange(option.key) },
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(18.dp))
        FieldLabel(text = "项目名称", required = true, hint = "2–24 个字符")
        Spacer(Modifier.height(7.dp))
        AppTextField(
            value = title,
            onValueChange = onTitleChange,
            modifier = Modifier.fillMaxWidth().testTag("create_tagline"),
            placeholder = "给你的漫剧起一个名字",
            singleLine = true,
            isError = errors.containsKey("title"),
            supportingText = errors["title"] ?: "${title.length}/24",
        )
        Spacer(Modifier.height(12.dp))
        FieldLabel(text = "一句话卖点", required = true, hint = "6–36 个字符，让人想点进来")
        Spacer(Modifier.height(7.dp))
        AppTextField(
            value = tagline,
            onValueChange = onTaglineChange,
            modifier = Modifier.fillMaxWidth().testTag("create_synopsis"),
            placeholder = "用一句话说清这个故事最迷人的地方",
            singleLine = true,
            isError = errors.containsKey("tagline"),
            supportingText = errors["tagline"] ?: "${tagline.length}/36",
        )
        Spacer(Modifier.height(18.dp))
        FieldLabel(text = "故事类型", required = true, hint = "单选")
        Spacer(Modifier.height(9.dp))
        FlowRow(
            modifier = Modifier.fillMaxWidth().testTag("create_note"),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Catalog.genres.forEach { option ->
                ChipButton(
                    text = option,
                    selected = genre == option,
                    onClick = { onGenreChange(option) },
                )
            }
        }
        FieldError(errors["genre"])
        Spacer(Modifier.height(18.dp))
        FieldLabel(text = "氛围标签", required = true, hint = "选 1–4 个，让读者一眼知道它的味道")
        Spacer(Modifier.height(9.dp))
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Catalog.tags.forEach { tag ->
                ChipButton(
                    text = "# $tag",
                    selected = tag in tags,
                    onClick = { onTagToggle(tag) },
                )
            }
        }
        FieldError(errors["tags"])
        Spacer(Modifier.height(18.dp))
        FieldLabel(text = "故事梗概", required = true, hint = "至少 30 个字符，把世界、人物和冲突讲清楚")
        Spacer(Modifier.height(7.dp))
        AppTextField(
            value = synopsis,
            onValueChange = onSynopsisChange,
            modifier = Modifier.fillMaxWidth(),
            placeholder = "故事发生在怎样的世界？主角是谁？她/他遇到了什么？\n\n可以分段写，像给朋友讲一个你很想讲的故事。",
            singleLine = false,
            minLines = 7,
            maxLines = 12,
            isError = errors.containsKey("synopsis"),
            supportingText = errors["synopsis"] ?: "${synopsis.length}/1200 · 至少 30 个字符",
        )
        Spacer(Modifier.height(12.dp))
        FieldLabel(text = "创作者的话", required = true, hint = "10–500 个字符，说说你为什么想做这个故事")
        Spacer(Modifier.height(7.dp))
        AppTextField(
            value = creatorNote,
            onValueChange = onCreatorNoteChange,
            modifier = Modifier.fillMaxWidth(),
            placeholder = "为什么是现在？为什么是你？希望支持者陪你一起完成什么？",
            singleLine = false,
            minLines = 4,
            maxLines = 7,
            isError = errors.containsKey("creatorNote"),
            supportingText = errors["creatorNote"] ?: "${creatorNote.length}/500 · 至少 10 个字符",
        )
        Spacer(Modifier.height(18.dp))
        FieldLabel(text = "创作工具", hint = "选填，最多 6 项，会展示在项目详情页")
        Spacer(Modifier.height(9.dp))
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Catalog.tools.forEach { tool ->
                ChipButton(
                    text = tool,
                    selected = tool in tools,
                    onClick = { onToolToggle(tool) },
                )
            }
        }
        FieldError(errors["tools"])
        Spacer(Modifier.height(10.dp))
    }
}

@Composable
private fun CoverChoice(
    option: com.gongmu.app.data.CoverSpec,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(14.dp)
    Column(
        modifier = Modifier
            .width(84.dp)
            .clip(shape)
            .clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(3f / 4f)
                .clip(shape)
                .border(
                    width = if (selected) 2.4.dp else 1.dp,
                    color = if (selected) GM.Coral else GM.Line,
                    shape = shape,
                ),
        ) {
            PosterImage(
                cover = option.key,
                modifier = Modifier.fillMaxSize(),
                cornerRadius = if (selected) 11.dp else 13.dp,
                contentDescription = option.name,
            )
            if (selected) {
                Box(
                    modifier = Modifier
                        .padding(5.dp)
                        .size(20.dp)
                        .align(Alignment.TopEnd)
                        .clip(CircleShape)
                        .background(GM.Coral),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = "已选封面",
                        tint = Color.White,
                        modifier = Modifier.size(13.dp),
                    )
                }
            }
        }
        Spacer(Modifier.height(5.dp))
        Text(
            text = option.name,
            color = if (selected) GM.CoralDark else GM.Ink,
            fontSize = 10.5.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun FundingSetupStep(
    goal: String,
    fundingDays: Int,
    episodeCount: Int,
    duration: String,
    tiers: List<TierDraft>,
    expandedTier: Int,
    errors: Map<String, String>,
    endAt: Long,
    onGoalChange: (String) -> Unit,
    onFundingDaysChange: (Int) -> Unit,
    onEpisodeCountChange: (Int) -> Unit,
    onDurationChange: (String) -> Unit,
    onExpandedTierChange: (Int) -> Unit,
    onTierChange: (Int, (TierDraft) -> TierDraft) -> Unit,
    onDeleteTier: (Int) -> Unit,
    onAddTier: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        StepHeading(
            eyebrow = "STEP 02 · 众筹计划",
            title = "设定目标，\n设计一份值得的回报。",
            subtitle = "目标金额、周期与回报都可以按你的制作计划来定。先设一个够得着、也做得完的目标。",
        )
        Spacer(Modifier.height(20.dp))
        FieldLabel(text = "众筹目标", required = true, hint = "¥3,000–¥5,000,000")
        Spacer(Modifier.height(7.dp))
        NumberField(
            value = goal,
            onValueChange = onGoalChange,
            modifier = Modifier.fillMaxWidth(),
            label = "目标金额",
            placeholder = "50000",
            supportingText = errors["goal"] ?: "用于完成剧本、画面、配音、配乐与回报制作。",
            isError = errors.containsKey("goal"),
            prefix = "¥",
        )
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Catalog.goalPresets.forEach { preset ->
                ChipButton(
                    text = "¥${preset / 10000} 万",
                    selected = goal == preset.toString(),
                    onClick = { onGoalChange(preset.toString()) },
                )
            }
        }
        Spacer(Modifier.height(18.dp))
        FieldLabel(text = "众筹周期", required = true, hint = "14–30 天")
        Spacer(Modifier.height(9.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Catalog.fundingDays.forEach { days ->
                ChipButton(
                    text = "$days 天",
                    selected = fundingDays == days,
                    onClick = { onFundingDaysChange(days) },
                    modifier = Modifier.weight(1f),
                    fillWidth = true,
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
                    text = "预计 ${formatDateCn(endAt)} 截止（演示版提交后进入本地审核）",
            color = GM.Muted,
            fontSize = 11.sp,
            lineHeight = 17.sp,
        )
        Spacer(Modifier.height(18.dp))
        FieldLabel(text = "作品规格", required = true, hint = "集数与单集时长")
        Spacer(Modifier.height(9.dp))
        Text(text = "计划集数", color = GM.Muted, fontSize = 11.sp)
        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            Catalog.episodeOptions.forEach { count ->
                ChipButton(
                    text = "$count 集",
                    selected = episodeCount == count,
                    onClick = { onEpisodeCountChange(count) },
                    modifier = Modifier.weight(1f),
                    fillWidth = true,
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        Text(text = "单集时长", color = GM.Muted, fontSize = 11.sp)
        Spacer(Modifier.height(6.dp))
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Catalog.durationOptions.forEach { option ->
                ChipButton(
                    text = option,
                    selected = duration == option,
                    onClick = { onDurationChange(option) },
                )
            }
        }
        Spacer(Modifier.height(26.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "回报档位",
                    color = GM.Ink,
                    fontFamily = DisplayFont,
                    fontWeight = FontWeight.Bold,
                    fontSize = 23.sp,
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text = "已设置 ${tiers.size} 个档位，至少 1 个、最多 4 个。点「编辑」可以修改预填内容。",
                    color = GM.Muted,
                    fontSize = 11.5.sp,
                    lineHeight = 18.sp,
                )
            }
        }
        FieldError(errors["tiers"])
        Spacer(Modifier.height(12.dp))
        tiers.forEachIndexed { index, tier ->
            val tierErrors = errors.filterKeys { it.startsWith("tier_${index}_") }
            TierEditorCard(
                index = index,
                tier = tier,
                expanded = expandedTier == index,
                canDelete = tiers.size > 1,
                errors = tierErrors,
                onToggleExpand = { onExpandedTierChange(if (expandedTier == index) -1 else index) },
                onChange = { transform -> onTierChange(index, transform) },
                onDelete = { onDeleteTier(index) },
            )
            if (index != tiers.lastIndex) Spacer(Modifier.height(12.dp))
        }
        Spacer(Modifier.height(12.dp))
        OutlineButton(
            text = if (tiers.size >= 4) "最多设置 4 个档位" else "再添加一个支持档位",
            onClick = onAddTier,
            enabled = tiers.size < 4,
            modifier = Modifier.fillMaxWidth(),
            icon = Icons.Rounded.Add,
        )
        Spacer(Modifier.height(10.dp))
    }
}

@Composable
private fun TierEditorCard(
    index: Int,
    tier: TierDraft,
    expanded: Boolean,
    canDelete: Boolean,
    errors: Map<String, String>,
    onToggleExpand: () -> Unit,
    onChange: ((TierDraft) -> TierDraft) -> Unit,
    onDelete: () -> Unit,
) {
    val cardShape = RoundedCornerShape(22.dp)
    val hasErrors = errors.isNotEmpty()
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = cardShape,
        color = GM.Card,
        border = BorderStroke(1.dp, if (hasErrors) GM.Danger.copy(alpha = 0.65f) else GM.Line),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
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
                        fontSize = 17.sp,
                    )
                }
                Spacer(Modifier.width(9.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = tier.title.ifBlank { "未命名档位" },
                        color = GM.Ink,
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "¥${tier.price.ifBlank { "—" }} · ${if (index == 1) "推荐档位" else "支持档位"}",
                        color = GM.Muted,
                        fontSize = 11.sp,
                    )
                }
                Surface(
                    onClick = onToggleExpand,
                    shape = RoundedCornerShape(100),
                    color = GM.PaperDeep,
                    contentColor = GM.Ink,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = if (expanded) "收起" else "编辑",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        Spacer(Modifier.width(1.dp))
                        Icon(
                            imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
                if (canDelete) {
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier.size(36.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "删除档位",
                            tint = GM.Muted,
                            modifier = Modifier.size(19.dp),
                        )
                    }
                }
            }
            if (hasErrors && !expanded) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = errors.values.first(),
                    color = GM.Danger,
                    fontSize = 11.sp,
                    lineHeight = 16.sp,
                )
            }
            if (expanded) {
                Spacer(Modifier.height(14.dp))
                FieldLabel(text = "档位名称", required = true)
                Spacer(Modifier.height(6.dp))
                AppTextField(
                    value = tier.title,
                    onValueChange = { value -> onChange { it.copy(title = value.take(16)) } },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = "例如：提前收信人",
                    singleLine = true,
                    isError = errors.containsKey("tier_${index}_title"),
                    supportingText = errors["tier_${index}_title"] ?: "${tier.title.length}/16",
                )
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        FieldLabel(text = "支持金额", required = true)
                        Spacer(Modifier.height(6.dp))
                        NumberField(
                            value = tier.price,
                            onValueChange = { value -> onChange { it.copy(price = value.take(6)) } },
                            modifier = Modifier.fillMaxWidth(),
                            label = "金额",
                            placeholder = "69",
                            isError = errors.containsKey("tier_${index}_price"),
                            supportingText = errors["tier_${index}_price"] ?: "¥1–¥200,000",
                            prefix = "¥",
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        FieldLabel(text = "名额上限", hint = "留空为不限")
                        Spacer(Modifier.height(6.dp))
                        AppTextField(
                            value = tier.limit,
                            onValueChange = { value ->
                                onChange { it.copy(limit = value.filter { char -> char.isDigit() }.take(6)) }
                            },
                            modifier = Modifier.fillMaxWidth(),
                            placeholder = "不限",
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            isError = errors.containsKey("tier_${index}_limit"),
                            supportingText = errors["tier_${index}_limit"] ?: "份",
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                FieldLabel(text = "档位说明", required = true)
                Spacer(Modifier.height(6.dp))
                AppTextField(
                    value = tier.description,
                    onValueChange = { value -> onChange { it.copy(description = value.take(80)) } },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = "用一两句话告诉支持者，这份支持意味着什么",
                    singleLine = false,
                    minLines = 2,
                    maxLines = 4,
                    isError = errors.containsKey("tier_${index}_description"),
                    supportingText = errors["tier_${index}_description"] ?: "${tier.description.length}/80",
                )
                Spacer(Modifier.height(10.dp))
                FieldLabel(text = "预计交付时间", required = true)
                Spacer(Modifier.height(6.dp))
                AppTextField(
                    value = tier.delivery,
                    onValueChange = { value -> onChange { it.copy(delivery = value.take(30)) } },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = "例如：众筹成功后 60 天内",
                    singleLine = true,
                    isError = errors.containsKey("tier_${index}_delivery"),
                    supportingText = errors["tier_${index}_delivery"] ?: "${tier.delivery.length}/30",
                )
                Spacer(Modifier.height(10.dp))
                FieldLabel(text = "回报内容", required = true, hint = "每行一项，最多 8 项")
                Spacer(Modifier.height(6.dp))
                AppTextField(
                    value = tier.perks,
                    onValueChange = { value -> onChange { it.copy(perks = value.take(400)) } },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = "全季高清成片抢先看\n动态壁纸 4 张\n片尾感谢名单",
                    singleLine = false,
                    minLines = 3,
                    maxLines = 6,
                    isError = errors.containsKey("tier_${index}_perks"),
                    supportingText = errors["tier_${index}_perks"] ?: "每项不超过 30 个字符",
                )
            }
        }
    }
}

@Composable
private fun ConfirmStep(
    data: AppData,
    title: String,
    tagline: String,
    genre: String,
    tags: Set<String>,
    cover: String,
    goal: String,
    fundingDays: Int,
    endAt: Long,
    episodeCount: Int,
    duration: String,
    tiers: List<TierDraft>,
    tools: Set<String>,
    agreed: Boolean,
    onAgreedChange: (Boolean) -> Unit,
    submitError: String?,
) {
    val coverSpec = Catalog.cover(cover)
    val tierCount = tiers.size
    val lowestPrice = tiers.mapNotNull { it.price.toIntOrNull() }.minOrNull() ?: 0
    Column(modifier = Modifier.fillMaxWidth()) {
        StepHeading(
            eyebrow = "STEP 03 · 确认发布",
            title = "最后看一眼，\n然后把故事交给大家。",
            subtitle = "发布后，项目会立即展示在发现页。你可以在项目工作台继续更新进展。",
        )
        Spacer(Modifier.height(20.dp))
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(26.dp),
            color = GM.Card,
            contentColor = GM.Ink,
            border = BorderStroke(1.dp, GM.Line),
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Row(verticalAlignment = Alignment.Top) {
                    PosterImage(
                        cover = cover,
                        modifier = Modifier
                            .width(108.dp)
                            .height(144.dp),
                        cornerRadius = 17.dp,
                    )
                    Spacer(Modifier.width(13.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        PillTag(
                            text = "即将上线 · ${coverSpec.name}",
                            background = GM.LimeSoft,
                            contentColor = GM.Ink,
                        )
                        Spacer(Modifier.height(9.dp))
                        Text(
                            text = title.ifBlank { "你的故事标题" },
                            color = GM.Ink,
                            fontFamily = DisplayFont,
                            fontWeight = FontWeight.Bold,
                            fontSize = 25.sp,
                            lineHeight = 31.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.height(5.dp))
                        Text(
                            text = tagline.ifBlank { "一句话卖点" },
                            color = GM.Muted,
                            fontSize = 12.sp,
                            lineHeight = 19.sp,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.height(10.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Avatar(
                                name = data.user.name,
                                colorHex = data.user.avatarColor,
                                size = 23.dp,
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "${data.user.name} · ${data.user.handle}",
                                color = GM.Ink,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    PillTag(text = genre.ifBlank { "未选类型" }, background = GM.PaperDeep, contentColor = GM.Ink)
                    tags.forEach { tag ->
                        PillTag(text = "# $tag", background = GM.PaperDeep, contentColor = GM.Ink)
                    }
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(22.dp),
            color = GM.PaperDeep,
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = "项目信息一览",
                    color = GM.Ink,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.height(10.dp))
                SummaryLine("众筹目标", formatMoney(goal.toIntOrNull() ?: 0))
                SummaryLine("众筹周期", "$fundingDays 天 · ${formatDateCn(endAt)} 截止")
                SummaryLine("作品规格", "$episodeCount 集 · $duration")
                SummaryLine("支持档位", "$tierCount 个档位 · ${formatMoney(lowestPrice)} 起")
                SummaryLine("类型与标签", listOf(genre).plus(tags).filter { it.isNotBlank() }.joinToString(" / "))
                if (tools.isNotEmpty()) SummaryLine("创作工具", tools.joinToString(" / "))
            }
        }
        Spacer(Modifier.height(14.dp))
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(22.dp),
            color = GM.Card,
            border = BorderStroke(1.dp, GM.Line),
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = "发布后会发生什么",
                    color = GM.Ink,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.height(10.dp))
        ConfirmBullet("01", "项目提交后进入本地管理后台审核，通过后才会展示在「首页」与「发现」")
                ConfirmBullet("02", "支持者可以选择档位，完成演示支持；金额与人数会实时更新")
                ConfirmBullet("03", "你可以在项目工作台发布进展、标记里程碑，公开页会同步刷新")
            }
        }
        if (submitError != null) {
            Spacer(Modifier.height(14.dp))
            InlineNotice(
                text = submitError,
                background = GM.CoralSoft,
                contentColor = GM.Danger,
                icon = Icons.Rounded.Info,
            )
        }
        Spacer(Modifier.height(14.dp))
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .clickable { onAgreedChange(!agreed) }
                .testTag("create_agreement"),
            shape = RoundedCornerShape(18.dp),
            color = if (agreed) GM.LimeSoft.copy(alpha = 0.6f) else GM.Card,
            border = BorderStroke(1.dp, if (agreed) GM.Lime else GM.Line),
        ) {
            Row(
                modifier = Modifier.padding(start = 2.dp, end = 12.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.Top,
            ) {
                Checkbox(
                    checked = agreed,
                    onCheckedChange = { onAgreedChange(it) },
                    colors = CheckboxDefaults.colors(
                        checkedColor = GM.Ink,
                        checkmarkColor = GM.Lime,
                        uncheckedColor = GM.Muted,
                    ),
                )
                Column(modifier = Modifier.padding(top = 10.dp)) {
                    Text(
                        text = "我已确认项目信息真实、回报可兑现，并同意《共幕众筹发起规则》。",
                        color = GM.Ink,
                        fontSize = 12.5.sp,
                        lineHeight = 20.sp,
                        fontWeight = FontWeight.Medium,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "演示版仅在本机保存数据，不会上传内容，也不会发起真实众筹。",
                        color = GM.Muted,
                        fontSize = 11.sp,
                        lineHeight = 17.sp,
                    )
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Text(
            text = "点击下方「确认发布众筹」，你的故事就会被放进共幕的发现页。",
            color = GM.Muted,
            fontSize = 11.sp,
            lineHeight = 17.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun SummaryLine(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Text(
            text = label,
            color = GM.Muted,
            fontSize = 11.5.sp,
            lineHeight = 19.sp,
            modifier = Modifier.width(76.dp),
        )
        Text(
            text = value,
            color = GM.Ink,
            fontSize = 12.sp,
            lineHeight = 19.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun ConfirmBullet(number: String, text: String) {
    Row(
        modifier = Modifier.padding(bottom = 8.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Text(
            text = number,
            color = GM.CoralDark,
            fontFamily = NumericFont,
            fontSize = 17.sp,
            lineHeight = 20.sp,
            modifier = Modifier.width(24.dp),
        )
        Text(
            text = text,
            color = GM.Ink.copy(alpha = 0.8f),
            fontSize = 12.sp,
            lineHeight = 19.sp,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun CreateBottomBar(
    step: Int,
    canSubmit: Boolean,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onSubmit: () -> Unit,
) {
    Surface(color = GM.Ink) {
        Column {
            HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (step > 0) {
                    OutlineButton(
                        text = "上一步",
                        onClick = onPrevious,
                        modifier = Modifier.weight(1f),
                        light = true,
                    )
                }
                PrimaryButton(
                    text = when (step) {
                        0 -> "下一步：众筹计划"
                        1 -> "下一步：确认发布"
                        else -> "确认发布众筹"
                    },
                    onClick = if (step < 2) onNext else onSubmit,
                    modifier = Modifier.weight(if (step > 0) 1.7f else 1f),
                    enabled = if (step < 2) true else canSubmit,
                )
            }
        }
    }
}
