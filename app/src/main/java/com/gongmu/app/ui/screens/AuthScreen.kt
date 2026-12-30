package com.gongmu.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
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
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gongmu.app.BuildConfig
import com.gongmu.app.data.AVATAR_COLORS
import com.gongmu.app.data.DEMO_PHONE
import com.gongmu.app.data.DEMO_SMS_CODE
import com.gongmu.app.data.OperationResult
import com.gongmu.app.data.PhoneAuthResult
import com.gongmu.app.data.UserProfile
import com.gongmu.app.data.isValidPhone
import com.gongmu.app.data.maskPhone
import com.gongmu.app.data.normalizePhone
import com.gongmu.app.ui.components.AppTextField
import com.gongmu.app.ui.components.Avatar
import com.gongmu.app.ui.components.BrandLogo
import com.gongmu.app.ui.components.InlineNotice
import com.gongmu.app.ui.components.PosterImage
import com.gongmu.app.ui.components.PrimaryButton
import com.gongmu.app.ui.theme.DisplayFont
import com.gongmu.app.ui.theme.GM
import com.gongmu.app.ui.theme.parseHexColor
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val TERMS_TEXT =
    "欢迎使用共幕。当前版本是本地演示应用：手机号验证码不会真实发送，" +
        "所有项目、众筹、支付、留言与观看数据均为演示内容，不构成任何真实交易、投资或收益承诺。\n\n" +
        "你应确保自己发布的故事、图片与其他内容拥有合法权利，不侵犯他人的著作权、肖像权或其他权益。" +
        "正式上线版本需要另行签署完整的用户协议、创作者协议与资金规则。"

private const val PRIVACY_TEXT =
    "本演示版不会向任何服务器上传手机号、个人资料、观看记录或支持记录。" +
        "你填写的手机号、昵称、头像颜色、项目、订单、留言与收藏只保存在当前设备的本地存储中。\n\n" +
        "卸载应用、清除应用数据或在系统设置中删除应用数据后，这些信息将无法恢复。" +
        "正式上线时，我们会提供独立的隐私政策，并明确说明数据收集范围、存储期限与账号注销方式。"

@Composable
fun AuthScreen(
    onRequestCode: suspend (String) -> OperationResult<String>,
    onVerify: suspend (String, String) -> OperationResult<PhoneAuthResult>,
    onCompleteRegistration: suspend (String, String, String) -> OperationResult<UserProfile>,
    demoMode: Boolean = true,
    initialStep: Int = 0,
    initialPhone: String = "",
    initialNickname: String = "",
    initialCountdown: Int = 0,
) {
    var step by rememberSaveable(initialStep) { mutableIntStateOf(initialStep.coerceIn(0, 2)) }
    var phone by rememberSaveable { mutableStateOf(normalizePhone(initialPhone)) }
    var code by rememberSaveable { mutableStateOf("") }
    var nickname by rememberSaveable { mutableStateOf(initialNickname.take(16)) }
    var avatarColor by rememberSaveable { mutableStateOf(AVATAR_COLORS.first()) }
    var agreed by rememberSaveable { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var countdown by rememberSaveable(initialCountdown) { mutableIntStateOf(initialCountdown.coerceAtLeast(0)) }
    var legalDoc by remember { mutableStateOf<String?>(null) }
    val scrollState = rememberScrollState()
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var codeHint by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(countdown) {
        if (countdown > 0) {
            delay(1_000L)
            countdown -= 1
        }
    }
    LaunchedEffect(step) {
        scrollState.scrollTo(0)
    }
    BackHandler(enabled = step > 0) {
        step -= 1
        error = null
    }

    fun requestCode() {
        if (busy) return
        error = null
        if (!isValidPhone(phone)) {
            error = "请输入正确的 11 位手机号"
            return
        }
        if (!agreed) {
            error = "请先阅读并同意《用户协议》与《隐私政策》"
            return
        }
        busy = true
        scope.launch {
            try {
                when (val result = onRequestCode(phone)) {
                    is OperationResult.Success -> {
                        code = ""
                        countdown = 60
                        step = 1
                        codeHint = result.value.takeIf { BuildConfig.DEBUG && it.isNotBlank() }
                    }
                    is OperationResult.Failure -> error = result.message
                }
            } finally {
                busy = false
            }
        }
    }

    fun resendCode() {
        if (busy) return
        error = null
        busy = true
        scope.launch {
            try {
                when (val result = onRequestCode(phone)) {
                    is OperationResult.Success -> {
                        countdown = 60
                        codeHint = result.value.takeIf { BuildConfig.DEBUG && it.isNotBlank() }
                    }
                    is OperationResult.Failure -> error = result.message
                }
            } finally {
                busy = false
            }
        }
    }

    fun verifyCode() {
        error = null
        if (code.length != 6) {
            error = "请输入 6 位验证码"
            return
        }
        if (busy) return
        busy = true
        scope.launch {
            try {
                when (val result = onVerify(phone, code)) {
                    is OperationResult.Success -> when (result.value) {
                        is PhoneAuthResult.LoggedIn -> error = null
                        is PhoneAuthResult.NeedsProfile -> {
                            step = 2
                            error = null
                        }
                    }
                    is OperationResult.Failure -> error = result.message
                }
            } finally {
                busy = false
            }
        }
    }

    fun completeProfile() {
        if (busy) return
        error = null
        busy = true
        scope.launch {
            try {
                when (val result = onCompleteRegistration(phone, nickname.trim(), avatarColor)) {
                    is OperationResult.Success -> error = null
                    is OperationResult.Failure -> error = result.message
                }
            } finally {
                busy = false
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(GM.Paper)
            .verticalScroll(scrollState)
            .imePadding(),
    ) {
        AuthHero()
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .offset(y = (-26).dp),
            shape = RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp),
            color = GM.Paper,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 22.dp)
                    .padding(top = 25.dp, bottom = 22.dp),
            ) {
                if (busy) {
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 12.dp),
                        color = GM.Coral,
                        trackColor = GM.PaperDeep,
                    )
                }
                when (step) {
                    0 -> PhoneStep(
                        phone = phone,
                        agreed = agreed,
                        error = error,
                        onPhoneChange = {
                            phone = normalizePhone(it)
                            error = null
                        },
                        onAgreedChange = {
                            agreed = it
                            error = null
                        },
                        onOpenLegal = { legalDoc = it },
                        onFillDemoPhone = {
                            phone = DEMO_PHONE
                            error = null
                        },
                        onRequestCode = { requestCode() },
                        demoMode = demoMode,
                    )
                    1 -> CodeStep(
                        phone = phone,
                        code = code,
                        error = error,
                        countdown = countdown,
                        onCodeChange = {
                            code = it.filter(Char::isDigit).take(6)
                            error = null
                        },
                        onFillDemoCode = {
                            code = DEMO_SMS_CODE
                            error = null
                        },
                        onResend = { resendCode() },
                        onVerify = { verifyCode() },
                        onChangePhone = {
                            step = 0
                            code = ""
                            countdown = 0
                            error = null
                        },
                        demoMode = demoMode,
                        codeHint = codeHint,
                    )
                    else -> ProfileStep(
                        phone = phone,
                        nickname = nickname,
                        avatarColor = avatarColor,
                        error = error,
                        onNicknameChange = {
                            nickname = it.take(16)
                            error = null
                        },
                        onAvatarColorChange = {
                            avatarColor = it
                            error = null
                        },
                        onComplete = { completeProfile() },
                        onBack = {
                            step = 1
                            error = null
                        },
                        demoMode = demoMode,
                    )
                }
            }
        }
    }

    if (legalDoc != null) {
        val isTerms = legalDoc == "terms"
        AlertDialog(
            onDismissRequest = { legalDoc = null },
            containerColor = GM.Card,
            titleContentColor = GM.Ink,
            textContentColor = GM.Muted,
            title = {
                Text(
                    text = if (isTerms) {
                        if (demoMode) "用户协议（演示版）" else "用户协议（草稿，待法务审核）"
                    } else {
                        if (demoMode) "隐私政策（演示版）" else "隐私政策（草稿，待法务审核）"
                    },
                    fontFamily = DisplayFont,
                    fontWeight = FontWeight.Bold,
                    fontSize = 23.sp,
                )
            },
            text = {
                Text(
                    text = when {
                        demoMode && isTerms -> TERMS_TEXT
                        demoMode -> PRIVACY_TEXT
                        else -> "当前为上线准备阶段：正式《用户协议》与《隐私政策》仍在法务审核中。" +
                            "接入真实账号服务前会提供完整文本，并在你明确同意后再继续。"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    lineHeight = 23.sp,
                )
            },
            confirmButton = {
                TextButton(onClick = { legalDoc = null }) {
                    Text(
                        text = "我知道了",
                        color = GM.CoralDark,
                        fontWeight = FontWeight.Bold,
                    )
                }
            },
        )
    }
}

@Composable
private fun AuthHero() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(238.dp)
            .background(GM.Ink),
    ) {
        Canvas(Modifier.matchParentSize()) {
            drawCircle(
                color = GM.Coral.copy(alpha = 0.2f),
                radius = 185.dp.toPx(),
                center = Offset(size.width * 0.96f, 55.dp.toPx()),
            )
            drawCircle(
                color = GM.Lime.copy(alpha = 0.08f),
                radius = 100.dp.toPx(),
                center = Offset(10.dp.toPx(), size.height * 1.05f),
            )
            drawCircle(
                color = GM.Lime.copy(alpha = 0.75f),
                radius = 3.dp.toPx(),
                center = Offset(size.width * 0.54f, 34.dp.toPx()),
            )
        }
        Column(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(start = 22.dp, end = 158.dp, bottom = 30.dp),
        ) {
            BrandLogo()
            Spacer(Modifier.height(17.dp))
            Text(
                text = "让好故事，\n从一格走向一幕。",
                color = GM.Paper,
                fontFamily = DisplayFont,
                fontWeight = FontWeight.Bold,
                fontSize = 27.sp,
                lineHeight = 37.sp,
            )
            Spacer(Modifier.height(9.dp))
            Text(
                text = "看漫剧 · 挺作者 · 一起造梦",
                color = GM.Lime,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.4.sp,
            )
        }
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 8.dp, bottom = 34.dp)
                .width(136.dp)
                .height(164.dp),
        ) {
            AuthPosterThumb(
                cover = "sunset-space",
                modifier = Modifier
                    .size(width = 76.dp, height = 104.dp)
                    .align(Alignment.BottomStart)
                    .offset(x = 0.dp, y = (-2).dp)
                    .graphicsLayer { rotationZ = -9f },
            )
            AuthPosterThumb(
                cover = "fog-changan",
                modifier = Modifier
                    .size(width = 88.dp, height = 120.dp)
                    .align(Alignment.Center)
                    .offset(x = 25.dp, y = (-8).dp)
                    .graphicsLayer { rotationZ = 4f },
            )
            AuthPosterThumb(
                cover = "cat-room",
                modifier = Modifier
                    .size(width = 74.dp, height = 100.dp)
                    .align(Alignment.BottomEnd)
                    .offset(x = (-2).dp, y = 5.dp)
                    .graphicsLayer { rotationZ = 10f },
            )
        }
    }
}

@Composable
private fun AuthPosterThumb(cover: String, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(16.dp)
    PosterImage(
        cover = cover,
        modifier = modifier
            .shadow(8.dp, shape)
            .clip(shape)
            .background(GM.Card)
            .border(1.5.dp, GM.Paper.copy(alpha = 0.6f), shape),
    )
}

@Composable
private fun AuthHeading(
    eyebrow: String,
    title: String,
    subtitle: String,
) {
    Text(
        text = eyebrow,
        color = GM.Coral,
        fontSize = 10.5.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 1.2.sp,
    )
    Spacer(Modifier.height(7.dp))
    Text(
        text = title,
        color = GM.Ink,
        fontFamily = DisplayFont,
        fontWeight = FontWeight.Bold,
        fontSize = 27.sp,
        lineHeight = 35.sp,
    )
    Spacer(Modifier.height(6.dp))
    Text(
        text = subtitle,
        color = GM.Muted,
        fontSize = 12.5.sp,
        lineHeight = 20.sp,
    )
}

@Composable
private fun PhoneStep(
    phone: String,
    agreed: Boolean,
    error: String?,
    onPhoneChange: (String) -> Unit,
    onAgreedChange: (Boolean) -> Unit,
    onOpenLegal: (String) -> Unit,
    onFillDemoPhone: () -> Unit,
    onRequestCode: () -> Unit,
    demoMode: Boolean,
) {
    AuthHeading(
        eyebrow = "STEP 1 OF 3 · WELCOME",
        title = "手机号登录 / 注册",
        subtitle = "未注册的手机号验证后将自动创建账号。\n登录后，看漫剧、支持作者、发起你的众筹。",
    )
    Spacer(Modifier.height(18.dp))
    AppTextField(
        value = phone,
        onValueChange = onPhoneChange,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("auth_phone"),
        label = "手机号",
        placeholder = "请输入 11 位手机号",
        singleLine = true,
        leadingIcon = Icons.Rounded.Phone,
        prefix = "+86",
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
        supportingText = "仅支持中国大陆手机号 · ${phone.length}/11",
    )
    Spacer(Modifier.height(5.dp))
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable { onAgreedChange(!agreed) }
            .testTag("auth_agree"),
        verticalAlignment = Alignment.Top,
    ) {
        Checkbox(
            checked = agreed,
            onCheckedChange = { onAgreedChange(it) },
            modifier = Modifier.testTag("auth_agree_checkbox"),
            colors = CheckboxDefaults.colors(
                checkedColor = GM.Ink,
                checkmarkColor = GM.Lime,
                uncheckedColor = GM.Muted,
            ),
        )
        FlowRow(
            modifier = Modifier
                .weight(1f)
                .padding(top = 11.dp, end = 6.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = "我已阅读并同意",
                color = GM.Muted,
                fontSize = 11.5.sp,
                lineHeight = 18.sp,
            )
            Text(
                text = "《用户协议》",
                color = GM.CoralDark,
                fontSize = 11.5.sp,
                lineHeight = 18.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.clickable { onOpenLegal("terms") },
            )
            Text(
                text = "与",
                color = GM.Muted,
                fontSize = 11.5.sp,
                lineHeight = 18.sp,
            )
            Text(
                text = "《隐私政策》",
                color = GM.CoralDark,
                fontSize = 11.5.sp,
                lineHeight = 18.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.clickable { onOpenLegal("privacy") },
            )
        }
    }
    if (error != null) {
        Spacer(Modifier.height(10.dp))
        InlineNotice(
            text = error,
            background = GM.CoralSoft,
            contentColor = GM.Danger,
            icon = Icons.Rounded.Info,
        )
    }
    Spacer(Modifier.height(14.dp))
    PrimaryButton(
        text = "获取验证码",
        onClick = onRequestCode,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("auth_send_code"),
        enabled = phone.length == 11,
    )
    if (demoMode) {
    Spacer(Modifier.height(12.dp))
    InlineNotice(
        text = "演示模式：不会发送真实短信，验证码固定为 $DEMO_SMS_CODE。任意 11 位手机号都可以注册体验。",
        background = GM.PaperDeep,
        contentColor = GM.Muted,
        icon = Icons.Rounded.Info,
    )
    Spacer(Modifier.height(12.dp))
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = GM.LimeSoft,
        contentColor = GM.Ink,
    ) {
        Row(
            modifier = Modifier.padding(start = 13.dp, end = 8.dp, top = 11.dp, bottom = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Rounded.AutoAwesome,
                contentDescription = null,
                tint = GM.CoralDark,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "想直接体验创作者账号？",
                    color = GM.Ink,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "用 $DEMO_PHONE 登录，以「林小满」身份管理《零点来信》。",
                    color = GM.Ink.copy(alpha = 0.72f),
                    fontSize = 11.sp,
                    lineHeight = 17.sp,
                )
            }
            Spacer(Modifier.width(6.dp))
            Surface(
                onClick = onFillDemoPhone,
                modifier = Modifier.testTag("auth_fill_demo_phone"),
                shape = RoundedCornerShape(100),
                color = GM.Card,
                contentColor = GM.Ink,
            ) {
                Text(
                    text = "填入",
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                )
            }
        }
    }
    }
}

@Composable
private fun CodeStep(
    phone: String,
    code: String,
    error: String?,
    countdown: Int,
    onCodeChange: (String) -> Unit,
    onFillDemoCode: () -> Unit,
    onResend: () -> Unit,
    onVerify: () -> Unit,
    onChangePhone: () -> Unit,
    demoMode: Boolean = true,
    codeHint: String? = null,
) {
    AuthHeading(
        eyebrow = "STEP 2 OF 3 · VERIFY",
        title = "输入验证码",
        subtitle = if (demoMode) {
            "验证码已发送至 +86 ${maskPhone(phone)}（演示）。\n输入 6 位数字，完成手机号验证。"
        } else {
            "验证码已发送至 +86 ${maskPhone(phone)}。\n请输入短信中的 6 位验证码。"
        },
    )
    Spacer(Modifier.height(18.dp))
    AppTextField(
        value = code,
        onValueChange = onCodeChange,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("auth_code"),
        label = "6 位验证码",
        placeholder = "••••••",
        singleLine = true,
        leadingIcon = Icons.Rounded.Lock,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
        supportingText = if (countdown > 0) {
            "$countdown 秒后可重新发送"
        } else {
            "没收到？可以重新发送验证码"
        },
        textStyle = MaterialTheme.typography.titleLarge.copy(
            color = GM.Ink,
            letterSpacing = 6.sp,
        ),
    )
    if (demoMode) {
    Spacer(Modifier.height(10.dp))
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        InlineNotice(
            text = "演示验证码：$DEMO_SMS_CODE",
            background = GM.LimeSoft,
            contentColor = GM.Ink,
            icon = Icons.Rounded.Info,
            modifier = Modifier.weight(1f),
        )
        Surface(
            onClick = onFillDemoCode,
            modifier = Modifier.testTag("auth_fill_demo_code"),
            shape = RoundedCornerShape(14.dp),
            color = GM.Ink,
            contentColor = GM.Paper,
        ) {
            Text(
                text = "填入",
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 13.dp),
            )
        }
    }
    } else if (BuildConfig.DEBUG && !codeHint.isNullOrBlank()) {
        Spacer(Modifier.height(10.dp))
        InlineNotice(
            text = "开发环境验证码：$codeHint（仅开发 / 测试环境 Mock 返回）",
            background = GM.LimeSoft,
            contentColor = GM.Ink,
            icon = Icons.Rounded.Info,
        )
    }
    if (error != null) {
        Spacer(Modifier.height(10.dp))
        InlineNotice(
            text = error,
            background = GM.CoralSoft,
            contentColor = GM.Danger,
            icon = Icons.Rounded.Info,
        )
    }
    Spacer(Modifier.height(10.dp))
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TextButton(
            onClick = onResend,
            enabled = countdown == 0,
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 0.dp, vertical = 6.dp),
        ) {
            Text(
                text = if (countdown > 0) "重新发送（${countdown}s）" else "重新发送验证码",
                color = if (countdown > 0) GM.Muted else GM.CoralDark,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
            )
        }
        Spacer(Modifier.weight(1f))
        TextButton(
            onClick = onChangePhone,
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 0.dp, vertical = 6.dp),
        ) {
            Text(
                text = "更换手机号",
                color = GM.Ink,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
            )
        }
    }
    Spacer(Modifier.height(8.dp))
    PrimaryButton(
        text = "验证并登录 / 注册",
        onClick = onVerify,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("auth_verify"),
        enabled = code.length == 6,
    )
    Spacer(Modifier.height(12.dp))
    Text(
        text = "验证即代表你已阅读并同意本演示版的用户协议与隐私政策。",
        color = GM.Muted,
        fontSize = 10.5.sp,
        lineHeight = 16.sp,
    )
}

@Composable
private fun ProfileStep(
    phone: String,
    nickname: String,
    avatarColor: String,
    error: String?,
    onNicknameChange: (String) -> Unit,
    onAvatarColorChange: (String) -> Unit,
    onComplete: () -> Unit,
    onBack: () -> Unit,
    demoMode: Boolean = true,
) {
    AuthHeading(
        eyebrow = "STEP 3 OF 3 · PROFILE",
        title = "完善资料，开始造梦",
        subtitle = "这是你在共幕的名字，之后可以在「我的」里随时修改。\n+86 ${maskPhone(phone)} 已通过验证。",
    )
    Spacer(Modifier.height(18.dp))
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Avatar(
            name = nickname.ifBlank { "新" },
            colorHex = avatarColor,
            size = 76.dp,
            ring = true,
        )
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "选择头像颜色",
                color = GM.Ink,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(9.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                AVATAR_COLORS.forEachIndexed { index, color ->
                    val selected = avatarColor == color
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(parseHexColor(color))
                            .clickable { onAvatarColorChange(color) }
                            .then(
                                if (selected) Modifier.border(2.5.dp, GM.Ink, CircleShape) else Modifier,
                            )
                            .testTag("auth_color_$index"),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (selected) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = "已选头像颜色",
                                tint = Color.White,
                                modifier = Modifier.size(15.dp),
                            )
                        }
                    }
                }
            }
        }
    }
    Spacer(Modifier.height(16.dp))
    AppTextField(
        value = nickname,
        onValueChange = onNicknameChange,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("auth_nickname"),
        label = "昵称",
        placeholder = "给自己起个名字",
        singleLine = true,
        supportingText = "${nickname.length}/16 · 2–16 个字符",
    )
    if (error != null) {
        Spacer(Modifier.height(10.dp))
        InlineNotice(
            text = error,
            background = GM.CoralSoft,
            contentColor = GM.Danger,
            icon = Icons.Rounded.Info,
        )
    }
    Spacer(Modifier.height(12.dp))
    InlineNotice(
        text = if (demoMode) {
            "注册后会创建一个全新的本地账号：订单、收藏与作品都与其他账号相互独立。手机号只保存在这台设备上。"
        } else {
            "注册会创建你的共幕账号。验证成功后登录会话保存在本机；手机号与基础资料由共幕服务处理。"
        },
        background = GM.PaperDeep,
        contentColor = GM.Muted,
        icon = Icons.Rounded.Lock,
    )
    Spacer(Modifier.height(14.dp))
    PrimaryButton(
        text = "进入共幕",
        onClick = onComplete,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("auth_complete"),
        enabled = nickname.trim().length in 2..16,
    )
    Spacer(Modifier.height(6.dp))
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Center,
    ) {
        TextButton(onClick = onBack) {
            Text(
                text = "返回修改验证码",
                color = GM.Ink,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}
