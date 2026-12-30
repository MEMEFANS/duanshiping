package com.gongmu.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gongmu.app.data.OperationResult
import com.gongmu.app.data.PledgeOutcome
import com.gongmu.app.data.Project
import com.gongmu.app.data.RewardTier
import com.gongmu.app.data.UserProfile
import com.gongmu.app.ui.components.AppTextField
import com.gongmu.app.ui.components.ChipButton
import com.gongmu.app.ui.components.InlineNotice
import com.gongmu.app.ui.components.NumberField
import com.gongmu.app.ui.components.OutlineButton
import com.gongmu.app.ui.components.PillTag
import com.gongmu.app.ui.components.PosterImage
import com.gongmu.app.ui.components.PrimaryButton
import com.gongmu.app.ui.theme.DisplayFont
import com.gongmu.app.ui.theme.GM
import com.gongmu.app.ui.theme.NumericFont
import com.gongmu.app.util.formatMoney
import kotlinx.coroutines.launch

const val CUSTOM_SUPPORT_CHOICE = "__custom__"

private enum class SupportStep { SELECT, CONFIRM, SUCCESS }

@Composable
fun SupportSheet(
    project: Project,
    initialChoice: String?,
    onDismiss: () -> Unit,
    onSubmit: suspend (tierId: String?, amount: Int?, message: String?, anonymous: Boolean) -> OperationResult<PledgeOutcome>,
    onViewOrders: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = GM.Paper,
        contentColor = GM.Ink,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(top = 10.dp, bottom = 4.dp)
                    .size(width = 38.dp, height = 4.dp)
                    .clip(RoundedCornerShape(100))
                    .background(GM.Line),
            )
        },
    ) {
        SupportSheetContent(
            project = project,
            initialChoice = initialChoice,
            onDismiss = onDismiss,
            onSubmit = onSubmit,
            onViewOrders = onViewOrders,
        )
    }
}

/**
 * The sheet's interactive body. Kept public so screenshot tests can render it
 * directly, since bottom-sheet popups are not captured by layoutlib snapshots.
 */
@Composable
fun SupportSheetContent(
    project: Project,
    initialChoice: String?,
    onDismiss: () -> Unit,
    onSubmit: suspend (tierId: String?, amount: Int?, message: String?, anonymous: Boolean) -> OperationResult<PledgeOutcome>,
    onViewOrders: () -> Unit,
    initialStepOrdinal: Int = 0,
    initialOutcome: PledgeOutcome? = null,
) {
    val firstAvailable = project.tiers.firstOrNull { it.limit == null || it.claimed < it.limit }
    val preferredTier = project.tiers.firstOrNull {
        it.popular && (it.limit == null || it.claimed < it.limit)
    } ?: firstAvailable
    val presetChoice = when {
        initialChoice == CUSTOM_SUPPORT_CHOICE -> CUSTOM_SUPPORT_CHOICE
        initialChoice != null && project.tiers.any { it.id == initialChoice && (it.limit == null || it.claimed < it.limit) } -> initialChoice
        preferredTier != null -> preferredTier.id
        else -> CUSTOM_SUPPORT_CHOICE
    }
    var step by remember { mutableStateOf(SupportStep.values()[initialStepOrdinal.coerceIn(0, 2)]) }
    var selectedChoice by remember { mutableStateOf(presetChoice) }
    var customAmount by rememberSaveable { mutableStateOf("") }
    var message by rememberSaveable { mutableStateOf("") }
    var anonymous by rememberSaveable { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var outcome by remember { mutableStateOf(initialOutcome) }
    var submitting by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    val isCustom = selectedChoice == CUSTOM_SUPPORT_CHOICE
    val selectedTier: RewardTier? = project.tiers.firstOrNull { it.id == selectedChoice }
    val amount: Int = if (isCustom) customAmount.toIntOrNull() ?: 0 else selectedTier?.price ?: 0
    val selectionValid = if (isCustom) {
        amount in 10..200_000
    } else {
        selectedTier != null && (selectedTier.limit == null || selectedTier.claimed < selectedTier.limit)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .fillMaxHeight(0.92f)
            .navigationBarsPadding()
            .imePadding()
            .padding(horizontal = 20.dp),
    ) {
            if (step != SupportStep.SUCCESS) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = when (step) {
                                SupportStep.SELECT -> "支持《${project.title}》"
                                SupportStep.CONFIRM -> "确认你的支持"
                                SupportStep.SUCCESS -> ""
                            },
                            color = GM.Ink,
                            fontFamily = DisplayFont,
                            fontWeight = FontWeight.Bold,
                            fontSize = 25.sp,
                            lineHeight = 31.sp,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = when (step) {
                                SupportStep.SELECT -> "选择一份心意，让故事继续生长。"
                                SupportStep.CONFIRM -> "再确认一下，这份支持就会送到作者手里。"
                                SupportStep.SUCCESS -> ""
                            },
                            color = GM.Muted,
                            fontSize = 13.sp,
                            lineHeight = 20.sp,
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "关闭支持面板",
                            tint = GM.Ink,
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                SupportStepIndicator(step)
                Spacer(Modifier.height(16.dp))
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
            ) {
                when (step) {
                    SupportStep.SELECT -> {
                        Text(
                            text = "选择一个支持档位",
                            color = GM.Ink,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        Spacer(Modifier.height(10.dp))
                        project.tiers.forEach { tier ->
                            val available = tier.limit == null || tier.claimed < tier.limit
                            val selected = selectedChoice == tier.id
                            TierOption(
                                tier = tier,
                                selected = selected,
                                available = available,
                                onSelect = {
                                    if (available) {
                                        selectedChoice = tier.id
                                        errorMessage = null
                                    }
                                },
                            )
                            Spacer(Modifier.height(10.dp))
                        }
                        CustomSupportOption(
                            selected = isCustom,
                            amount = customAmount,
                            onSelect = {
                                selectedChoice = CUSTOM_SUPPORT_CHOICE
                                errorMessage = null
                            },
                            onAmountChange = { customAmount = it },
                        )
                        Spacer(Modifier.height(12.dp))
                        InlineNotice(
                            text = "演示版本不会产生真实扣款。你的支持会记录在本机，并立即反映在项目进度中。",
                            background = GM.PaperDeep,
                            contentColor = GM.Muted,
                            icon = Icons.Rounded.Info,
                        )
                        Spacer(Modifier.height(16.dp))
                    }

                    SupportStep.CONFIRM -> {
                        OrderSummaryCard(
                            project = project,
                            tier = if (isCustom) null else selectedTier,
                            amount = amount,
                        )
                        Spacer(Modifier.height(16.dp))
                        AppTextField(
                            value = message,
                            onValueChange = { message = it.take(120) },
                            modifier = Modifier.fillMaxWidth(),
                            label = "给创作者留句话（选填）",
                            placeholder = "说点什么，让作者知道这份支持的意义",
                            singleLine = false,
                            minLines = 3,
                            maxLines = 4,
                            supportingText = "${message.length}/120",
                        )
                        Spacer(Modifier.height(8.dp))
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            color = GM.Card,
                            border = BorderStroke(1.dp, GM.Line),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "匿名支持",
                                        color = GM.Ink,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold,
                                    )
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        text = "公开支持者名单里不会显示你的名字",
                                        color = GM.Muted,
                                        fontSize = 11.5.sp,
                                        lineHeight = 17.sp,
                                    )
                                }
                                Switch(
                                    checked = anonymous,
                                    onCheckedChange = { anonymous = it },
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = GM.White,
                                        checkedTrackColor = GM.Coral,
                                        uncheckedThumbColor = GM.White,
                                        uncheckedTrackColor = GM.Line,
                                        uncheckedBorderColor = GM.Line,
                                    ),
                                )
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(18.dp),
                            color = GM.PaperDeep,
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(CircleShape)
                                        .background(GM.Ink),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Lock,
                                        contentDescription = null,
                                        tint = GM.Lime,
                                        modifier = Modifier.size(19.dp),
                                    )
                                }
                                Spacer(Modifier.width(11.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "共幕演示支付",
                                        color = GM.Ink,
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.Bold,
                                    )
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        text = "沙箱环境 · 不会产生真实扣款",
                                        color = GM.Muted,
                                        fontSize = 11.5.sp,
                                    )
                                }
                                PillTag(
                                    text = "安全模拟",
                                    background = GM.LimeSoft,
                                    contentColor = GM.Ink,
                                )
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = "点击确认即表示同意《共幕支持者须知》。支持记录、留言和预计交付时间都会保存在本机「我的支持」中。",
                            color = GM.Muted,
                            fontSize = 11.sp,
                            lineHeight = 17.sp,
                        )
                        if (errorMessage != null) {
                            Spacer(Modifier.height(12.dp))
                            InlineNotice(
                                text = errorMessage ?: "",
                                background = GM.CoralSoft,
                                contentColor = GM.Danger,
                                icon = Icons.Rounded.Info,
                            )
                        }
                        Spacer(Modifier.height(16.dp))
                    }

                    SupportStep.SUCCESS -> {
                        SuccessContent(
                            project = project,
                            outcome = outcome,
                            amount = amount,
                            tierTitle = if (isCustom) "随心支持" else selectedTier?.title ?: "",
                            onViewOrders = onViewOrders,
                            onDismiss = onDismiss,
                        )
                    }
                }
            }

            if (step != SupportStep.SUCCESS) {
                HorizontalDivider(color = GM.Line.copy(alpha = 0.7f))
                Spacer(Modifier.height(12.dp))
                when (step) {
                    SupportStep.SELECT -> {
                        PrimaryButton(
                            text = if (selectionValid) "下一步 · ${formatMoney(amount)}" else "请选择支持方式",
                            onClick = {
                                errorMessage = null
                                step = SupportStep.CONFIRM
                            },
                            enabled = selectionValid,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }

                    SupportStep.CONFIRM -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            OutlineButton(
                                text = "上一步",
                                onClick = {
                                    errorMessage = null
                                    step = SupportStep.SELECT
                                },
                                modifier = Modifier.weight(1f),
                                enabled = !submitting,
                            )
                            PrimaryButton(
                                text = if (submitting) "正在确认…" else "确认支持 ${formatMoney(amount)}",
                                onClick = {
                                    if (submitting) return@PrimaryButton
                                    submitting = true
                                    errorMessage = null
                                    scope.launch {
                                        val result = onSubmit(
                                            if (isCustom) null else selectedTier?.id,
                                            if (isCustom) customAmount.toIntOrNull() else null,
                                            message.trim().takeIf { it.isNotEmpty() },
                                            anonymous,
                                        )
                                        submitting = false
                                        when (result) {
                                            is OperationResult.Success -> {
                                                outcome = result.value
                                                step = SupportStep.SUCCESS
                                            }
                                            is OperationResult.Failure -> errorMessage = result.message
                                        }
                                    }
                                },
                                enabled = !submitting && selectionValid,
                                modifier = Modifier.weight(1.55f),
                            )
                        }
                    }

                    SupportStep.SUCCESS -> Unit
                }
                Spacer(Modifier.height(14.dp))
        }
    }
}

@Composable
private fun SupportStepIndicator(step: SupportStep) {
    val items = listOf("选择支持", "确认支持", "支持成功")
    val current = step.ordinal
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        items.forEachIndexed { index, label ->
            val active = index <= current
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(if (active) GM.Ink else GM.PaperDeep),
                    contentAlignment = Alignment.Center,
                ) {
                    if (index < current) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = null,
                            tint = GM.Lime,
                            modifier = Modifier.size(13.dp),
                        )
                    } else {
                        Text(
                            text = "${index + 1}",
                            color = if (active) GM.Lime else GM.Muted,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
                Spacer(Modifier.width(5.dp))
                Text(
                    text = label,
                    color = if (index == current) GM.Ink else GM.Muted,
                    fontSize = 11.sp,
                    fontWeight = if (index == current) FontWeight.Bold else FontWeight.Normal,
                    maxLines = 1,
                )
            }
            if (index != items.lastIndex) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 7.dp)
                        .height(1.dp)
                        .background(if (index < current) GM.Ink else GM.Line),
                )
            }
        }
    }
}

@Composable
private fun TierOption(
    tier: RewardTier,
    selected: Boolean,
    available: Boolean,
    onSelect: () -> Unit,
) {
    Surface(
        onClick = onSelect,
        enabled = available,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = if (selected) GM.CoralSoft.copy(alpha = 0.55f) else GM.Card,
        contentColor = GM.Ink,
        border = BorderStroke(if (selected) 1.6.dp else 1.dp, if (selected) GM.Coral else GM.Line),
    ) {
        Column(modifier = Modifier.padding(start = 8.dp, end = 14.dp, top = 10.dp, bottom = 13.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                RadioButton(
                    selected = selected,
                    onClick = null,
                    enabled = available,
                    colors = RadioButtonDefaults.colors(
                        selectedColor = GM.Coral,
                        unselectedColor = GM.Muted,
                        disabledSelectedColor = GM.Muted,
                        disabledUnselectedColor = GM.Line,
                    ),
                )
                Column(modifier = Modifier.weight(1f).padding(top = 7.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = tier.title,
                            color = if (available) GM.Ink else GM.Muted,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                        )
                        if (tier.popular && available) {
                            Spacer(Modifier.width(6.dp))
                            PillTag(
                                text = "最多人选择",
                                background = GM.Coral,
                                contentColor = Color.White,
                            )
                        }
                    }
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = tier.description,
                        color = GM.Muted,
                        fontSize = 12.sp,
                        lineHeight = 18.sp,
                    )
                }
                Spacer(Modifier.width(6.dp))
                Text(
                    text = if (available) formatMoney(tier.price) else "已满",
                    color = if (available) GM.CoralDark else GM.Muted,
                    fontFamily = NumericFont,
                    fontSize = if (available) 28.sp else 18.sp,
                    lineHeight = 32.sp,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
            Column(modifier = Modifier.padding(start = 48.dp, end = 2.dp)) {
                tier.perks.forEach { perk ->
                    Row(
                        modifier = Modifier.padding(bottom = 5.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = null,
                            tint = if (available) GM.CoralDark else GM.Muted,
                            modifier = Modifier
                                .padding(top = 2.dp)
                                .size(14.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = perk,
                            color = if (available) GM.Ink.copy(alpha = 0.84f) else GM.Muted,
                            fontSize = 12.sp,
                            lineHeight = 18.sp,
                        )
                    }
                }
                Spacer(Modifier.height(3.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "预计交付：${tier.estimatedDelivery}",
                        color = GM.Muted,
                        fontSize = 10.5.sp,
                        modifier = Modifier.weight(1f),
                    )
                    if (tier.limit != null) {
                        val remaining = (tier.limit - tier.claimed).coerceAtLeast(0)
                        Text(
                            text = if (remaining > 0) "仅剩 $remaining 份" else "本档位已满",
                            color = if (remaining > 0) GM.CoralDark else GM.Muted,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    } else {
                        Text(
                            text = "名额不限",
                            color = GM.Muted,
                            fontSize = 10.5.sp,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CustomSupportOption(
    selected: Boolean,
    amount: String,
    onSelect: () -> Unit,
    onAmountChange: (String) -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = if (selected) GM.CoralSoft.copy(alpha = 0.55f) else GM.Card,
        border = BorderStroke(if (selected) 1.6.dp else 1.dp, if (selected) GM.Coral else GM.Line),
    ) {
        Column(modifier = Modifier.padding(start = 8.dp, end = 14.dp, top = 10.dp, bottom = 12.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onSelect),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(
                    selected = selected,
                    onClick = null,
                    colors = RadioButtonDefaults.colors(
                        selectedColor = GM.Coral,
                        unselectedColor = GM.Muted,
                    ),
                )
                Column(modifier = Modifier.weight(1f).padding(top = 2.dp)) {
                    Text(
                        text = "随心支持",
                        color = GM.Ink,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "不需要回报，只想为这个故事加一点油。最低 ¥10。",
                        color = GM.Muted,
                        fontSize = 12.sp,
                        lineHeight = 18.sp,
                    )
                }
            }
            if (selected) {
                Column(modifier = Modifier.padding(start = 48.dp, end = 2.dp)) {
                    Spacer(Modifier.height(8.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                    ) {
                        listOf(19, 39, 99, 199).forEach { preset ->
                            ChipButton(
                                text = "¥$preset",
                                selected = amount == preset.toString(),
                                onClick = { onAmountChange(preset.toString()) },
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    NumberField(
                        value = amount,
                        onValueChange = onAmountChange,
                        modifier = Modifier.fillMaxWidth(),
                        label = "支持金额",
                        placeholder = "最低 ¥10",
                        supportingText = if (amount.isNotEmpty() && (amount.toIntOrNull() ?: 0) < 10) {
                            "随心支持最低 ¥10"
                        } else {
                            "单笔支持上限 ¥200,000"
                        },
                        isError = amount.isNotEmpty() && (amount.toIntOrNull() ?: 0) < 10,
                        prefix = "¥",
                    )
                }
            }
        }
    }
}

@Composable
private fun OrderSummaryCard(
    project: Project,
    tier: RewardTier?,
    amount: Int,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = GM.Card,
        border = BorderStroke(1.dp, GM.Line),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                PosterImage(
                    cover = project.cover,
                    modifier = Modifier
                        .width(58.dp)
                        .height(76.dp),
                    cornerRadius = 11.dp,
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "《${project.title}》",
                        color = GM.Ink,
                        fontFamily = DisplayFont,
                        fontWeight = FontWeight.Bold,
                        fontSize = 19.sp,
                        lineHeight = 24.sp,
                    )
                    Spacer(Modifier.height(5.dp))
                    Text(
                        text = tier?.title ?: "随心支持",
                        color = GM.CoralDark,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = tier?.estimatedDelivery ?: "无需回报，感谢你的支持",
                        color = GM.Muted,
                        fontSize = 11.sp,
                    )
                }
                Text(
                    text = formatMoney(amount),
                    color = GM.Ink,
                    fontFamily = NumericFont,
                    fontSize = 28.sp,
                )
            }
            if (tier != null && tier.perks.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                HorizontalDivider(color = GM.Line.copy(alpha = 0.65f))
                Spacer(Modifier.height(10.dp))
                tier.perks.take(4).forEach { perk ->
                    Row(
                        modifier = Modifier.padding(bottom = 4.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = null,
                            tint = GM.CoralDark,
                            modifier = Modifier
                                .padding(top = 2.dp)
                                .size(13.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = perk,
                            color = GM.Ink.copy(alpha = 0.8f),
                            fontSize = 12.sp,
                            lineHeight = 18.sp,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SuccessContent(
    project: Project,
    outcome: PledgeOutcome?,
    amount: Int,
    tierTitle: String,
    onViewOrders: () -> Unit,
    onDismiss: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(82.dp)
                .clip(CircleShape)
                .background(GM.Lime),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.Check,
                contentDescription = null,
                tint = GM.Ink,
                modifier = Modifier.size(42.dp),
            )
        }
        Spacer(Modifier.height(18.dp))
        Text(
            text = "支持成功，\n谢谢你让故事发生。",
            color = GM.Ink,
            fontFamily = DisplayFont,
            fontWeight = FontWeight.Bold,
            fontSize = 30.sp,
            lineHeight = 38.sp,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = "《${project.title}》的创作路上，多了一位同行者。",
            color = GM.Muted,
            fontSize = 13.sp,
            lineHeight = 21.sp,
            textAlign = TextAlign.Center,
        )
        if (outcome?.reachedGoal == true) {
            Spacer(Modifier.height(16.dp))
            InlineNotice(
                text = "因为你的一份支持，这个项目达成了众筹目标！创作者马上会收到这个好消息。",
                background = GM.LimeSoft,
                contentColor = GM.Ink,
                icon = Icons.Rounded.AutoAwesome,
            )
        }
        Spacer(Modifier.height(18.dp))
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(22.dp),
            color = GM.Card,
            border = BorderStroke(1.dp, GM.Line),
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        tint = GM.Success,
                        modifier = Modifier.size(17.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "支持回执",
                        color = GM.Ink,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f),
                    )
                    PillTag(
                        text = "演示支付 · 已支持",
                        background = GM.SuccessSoft,
                        contentColor = GM.Success,
                    )
                }
                Spacer(Modifier.height(12.dp))
                ReceiptRow("项目", "《${project.title}》")
                ReceiptRow("支持档位", tierTitle)
                ReceiptRow("支持金额", formatMoney(amount), highlight = true)
                ReceiptRow("订单编号", outcome?.order?.orderNo ?: "GM—")
                ReceiptRow("预计交付", outcome?.order?.estimatedDelivery ?: "随心支持无回报")
                outcome?.order?.message?.let { note ->
                    Spacer(Modifier.height(8.dp))
                    HorizontalDivider(color = GM.Line.copy(alpha = 0.7f))
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = "你留给作者的话",
                        color = GM.Muted,
                        fontSize = 11.sp,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "“$note”",
                        color = GM.Ink,
                        fontSize = 13.sp,
                        lineHeight = 21.sp,
                    )
                }
            }
        }
        Spacer(Modifier.height(18.dp))
        PrimaryButton(
            text = "查看我的支持",
            onClick = onViewOrders,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(8.dp))
        OutlineButton(
            text = "继续逛逛",
            onClick = onDismiss,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(16.dp))
        Text(
            text = "演示环境不会产生真实扣款，也不会收集或上传你的个人信息。",
            color = GM.Muted,
            fontSize = 10.5.sp,
            lineHeight = 16.sp,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun ReceiptRow(label: String, value: String, highlight: Boolean = false) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Text(
            text = label,
            color = GM.Muted,
            fontSize = 12.sp,
            modifier = Modifier.width(68.dp),
        )
        Text(
            text = value,
            color = if (highlight) GM.CoralDark else GM.Ink,
            fontSize = 12.5.sp,
            lineHeight = 19.sp,
            fontWeight = if (highlight) FontWeight.Bold else FontWeight.Medium,
            modifier = Modifier.weight(1f),
            textAlign = TextAlign.End,
        )
    }
}
