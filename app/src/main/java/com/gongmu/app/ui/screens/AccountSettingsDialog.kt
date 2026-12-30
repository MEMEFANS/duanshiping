package com.gongmu.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.gongmu.app.BuildConfig
import com.gongmu.app.data.OperationResult
import com.gongmu.app.data.remote.RemoteDeletionRequest
import com.gongmu.app.data.remote.RemoteSessionInfo
import com.gongmu.app.ui.components.AppTextField
import com.gongmu.app.ui.components.BackTopBar
import com.gongmu.app.ui.components.InlineNotice
import com.gongmu.app.ui.components.OutlineButton
import com.gongmu.app.ui.components.PillTag
import com.gongmu.app.ui.components.PrimaryButton
import com.gongmu.app.ui.components.SectionTitle
import com.gongmu.app.ui.components.toast
import com.gongmu.app.ui.theme.GM
import com.gongmu.app.util.copyExportToClipboard
import com.gongmu.app.util.formatDateTime
import com.gongmu.app.util.shareJsonExport
import kotlinx.coroutines.launch

/**
 * Remote-only account center: data export, active sessions and OTP-confirmed
 * self-service deletion. Local demo mode never opens this dialog.
 */
@Composable
fun AccountSettingsDialog(
    onDismiss: () -> Unit,
    onExportData: suspend () -> OperationResult<String>,
    onLoadSessions: suspend () -> OperationResult<List<RemoteSessionInfo>>,
    onRevokeSession: suspend (String) -> OperationResult<Unit>,
    onRequestDeletion: suspend () -> OperationResult<RemoteDeletionRequest>,
    onConfirmDeletion: suspend (String) -> OperationResult<Unit>,
    onRefresh: (suspend () -> OperationResult<Unit>)? = null,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var exporting by remember { mutableStateOf(false) }
    var exportMessage by remember { mutableStateOf<String?>(null) }
    var exportFailed by remember { mutableStateOf(false) }

    var sessions by remember { mutableStateOf<List<RemoteSessionInfo>>(emptyList()) }
    var sessionsLoading by remember { mutableStateOf(false) }
    var sessionsLoaded by remember { mutableStateOf(false) }
    var sessionsError by remember { mutableStateOf<String?>(null) }
    var revokingId by remember { mutableStateOf<String?>(null) }
    var refreshing by remember { mutableStateOf(false) }

    var showDeleteWarning by remember { mutableStateOf(false) }
    var deletion by remember { mutableStateOf<RemoteDeletionRequest?>(null) }
    var deleteCode by rememberSaveable { mutableStateOf("") }
    var deleting by remember { mutableStateOf(false) }
    var deleteError by remember { mutableStateOf<String?>(null) }

    fun loadSessions() {
        if (sessionsLoading) return
        sessionsLoading = true
        sessionsError = null
        scope.launch {
            when (val result = onLoadSessions()) {
                is OperationResult.Success -> sessions = result.value
                is OperationResult.Failure -> sessionsError = result.message
            }
            sessionsLoading = false
            sessionsLoaded = true
        }
    }

    fun requestDeletionCode() {
        if (deleting) return
        deleting = true
        deleteError = null
        scope.launch {
            when (val result = onRequestDeletion()) {
                is OperationResult.Success -> deletion = result.value
                is OperationResult.Failure -> deleteError = result.message
            }
            deleting = false
        }
    }

    LaunchedEffect(Unit) { loadSessions() }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(modifier = Modifier.fillMaxSize(), color = GM.Paper) {
            Column(modifier = Modifier.fillMaxSize()) {
                BackTopBar(
                    title = "账号与数据",
                    subtitle = "云端账号 · 共幕服务端",
                    onBack = onDismiss,
                )
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("account_settings_dialog"),
                    contentPadding = PaddingValues(bottom = 44.dp),
                ) {
                    item {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp)
                                .padding(top = 18.dp),
                        ) {
                            SectionTitle(
                                eyebrow = "EXPORT",
                                title = "导出我的数据",
                                subtitle = "从共幕服务端下载当前账号的个人资料、订单、收藏、关注、观看历史、通知与互动记录（JSON）。",
                            )
                            Spacer(Modifier.height(10.dp))
                            PrimaryButton(
                                text = if (exporting) "正在生成…" else "导出并分享 JSON",
                                onClick = {
                                    if (exporting) return@PrimaryButton
                                    exporting = true
                                    exportMessage = null
                                    exportFailed = false
                                    scope.launch {
                                        when (val result = onExportData()) {
                                            is OperationResult.Success -> {
                                                val shared = runCatching { shareJsonExport(context, result.value) }
                                                if (shared.isSuccess) {
                                                    exportMessage = "导出文件已生成，请在系统分享面板中选择保存或发送。"
                                                    exportFailed = false
                                                } else {
                                                    copyExportToClipboard(context, result.value)
                                                    exportMessage = "无法打开分享面板，已将 JSON 复制到剪贴板。"
                                                    exportFailed = false
                                                }
                                            }
                                            is OperationResult.Failure -> {
                                                exportMessage = result.message
                                                exportFailed = true
                                            }
                                        }
                                        exporting = false
                                    }
                                },
                                enabled = !exporting,
                                icon = Icons.Rounded.FileDownload,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("account_export_button"),
                            )
                            exportMessage?.let { message ->
                                Spacer(Modifier.height(8.dp))
                                InlineNotice(
                                    text = message,
                                    background = if (exportFailed) GM.CoralSoft else GM.LimeSoft,
                                    contentColor = GM.Ink,
                                    icon = if (exportFailed) Icons.Rounded.ErrorOutline else null,
                                    modifier = Modifier.testTag("account_export_message"),
                                )
                            }
                        }
                    }

                    item {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp)
                                .padding(top = 26.dp),
                        ) {
                            SectionTitle(
                                eyebrow = "SESSIONS",
                                title = "登录设备",
                                subtitle = "查看当前账号的有效会话，并退出不再使用的设备。",
                                actionLabel = if (sessionsLoading) null else "刷新",
                                onAction = if (sessionsLoading) null else ({ loadSessions() }),
                            )
                        }
                    }
                    if (sessionsLoading && sessions.isEmpty()) {
                        item {
                            Text(
                                text = "正在加载登录设备…",
                                color = GM.Muted,
                                fontSize = 12.sp,
                                modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp),
                            )
                        }
                    }
                    sessionsError?.let { message ->
                        item {
                            Column(modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp)) {
                                InlineNotice(
                                    text = message,
                                    background = GM.CoralSoft,
                                    contentColor = GM.Ink,
                                    icon = Icons.Rounded.ErrorOutline,
                                )
                            }
                        }
                    }
                    if (sessionsLoaded && sessions.isEmpty() && sessionsError == null) {
                        item {
                            Text(
                                text = "没有有效的登录会话。",
                                color = GM.Muted,
                                fontSize = 12.sp,
                                modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp),
                            )
                        }
                    }
                    items(sessions, key = { it.id }) { session ->
                        SessionCard(
                            session = session,
                            revoking = revokingId == session.id || revokingId != null,
                            onRevoke = {
                                if (revokingId != null) return@SessionCard
                                revokingId = session.id
                                sessionsError = null
                                scope.launch {
                                    when (val result = onRevokeSession(session.id)) {
                                        is OperationResult.Success -> {
                                            sessions = sessions.filterNot { it.id == session.id }
                                            context.toast("已退出该设备的登录")
                                        }
                                        is OperationResult.Failure -> sessionsError = result.message
                                    }
                                    revokingId = null
                                }
                            },
                        )
                    }

                    if (onRefresh != null) {
                        item {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 18.dp)
                                    .padding(top = 20.dp),
                            ) {
                                OutlineButton(
                                    text = if (refreshing) "正在同步…" else "重新同步云端数据",
                                    onClick = {
                                        if (refreshing) return@OutlineButton
                                        refreshing = true
                                        scope.launch {
                                            when (val result = onRefresh()) {
                                                is OperationResult.Success -> context.toast("云端数据已同步")
                                                is OperationResult.Failure -> context.toast(result.message)
                                            }
                                            refreshing = false
                                        }
                                    },
                                    enabled = !refreshing,
                                    icon = Icons.Rounded.Sync,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("account_refresh_button"),
                                )
                            }
                        }
                    }

                    item {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp)
                                .padding(top = 28.dp),
                        ) {
                            SectionTitle(
                                eyebrow = "DANGER ZONE",
                                title = "注销账号",
                                subtitle = "需要短信验证码二次验证；管理员账号无法自助注销。",
                            )
                            Spacer(Modifier.height(10.dp))
                            InlineNotice(
                                text = "注销后你的账号将无法登录，所有设备会立即退出；个人信息、收藏、关注、观看历史、通知与互动记录会被清除，历史订单与已发布内容按服务端规则匿名保留。此操作不可撤销。",
                                background = GM.CoralSoft,
                                contentColor = GM.Ink,
                            )
                            Spacer(Modifier.height(10.dp))
                            OutlineButton(
                                text = if (deletion == null) "注销账号" else "重新开始注销",
                                onClick = { showDeleteWarning = true },
                                enabled = !deleting,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("account_delete_button"),
                            )
                            val request = deletion
                            if (request != null) {
                                Spacer(Modifier.height(12.dp))
                                // Debug builds may echo the mock SMS code returned
                                // by a local server. A release client must never
                                // surface an OTP, even if a backend misbehaves.
                                if (BuildConfig.DEBUG && !request.devCode.isNullOrBlank()) {
                                    InlineNotice(
                                        text = "开发/测试环境验证码：${request.devCode}",
                                        background = GM.LimeSoft,
                                        contentColor = GM.Ink,
                                    )
                                    Spacer(Modifier.height(8.dp))
                                }
                                AppTextField(
                                    value = deleteCode,
                                    onValueChange = {
                                        deleteCode = it.filter(Char::isDigit).take(6)
                                        deleteError = null
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("account_delete_code_input"),
                                    label = "注销验证码",
                                    placeholder = "6 位验证码",
                                    singleLine = true,
                                    supportingText = deleteError ?: "验证码已发送到当前账号绑定的手机号（${request.expiresInSeconds / 60} 分钟内有效）",
                                    isError = deleteError != null,
                                )
                                Spacer(Modifier.height(8.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    OutlineButton(
                                        text = "重新发送",
                                        onClick = { requestDeletionCode() },
                                        enabled = !deleting,
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("account_delete_resend_button"),
                                    )
                                    PrimaryButton(
                                        text = if (deleting) "正在确认…" else "确认注销账号",
                                        onClick = {
                                            if (deleting || deleteCode.length != 6) return@PrimaryButton
                                            deleting = true
                                            deleteError = null
                                            scope.launch {
                                                when (val result = onConfirmDeletion(deleteCode)) {
                                                    is OperationResult.Success -> {
                                                        deletion = null
                                                        deleteCode = ""
                                                        context.toast("账号已注销")
                                                        onDismiss()
                                                    }
                                                    is OperationResult.Failure -> deleteError = result.message
                                                }
                                                deleting = false
                                            }
                                        },
                                        enabled = deleteCode.length == 6 && !deleting,
                                        containerColor = GM.Danger,
                                        contentColor = Color.White,
                                        modifier = Modifier
                                            .weight(1.4f)
                                            .testTag("account_delete_confirm_button"),
                                    )
                                }
                            } else if (deleteError != null) {
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    text = deleteError.orEmpty(),
                                    color = GM.Danger,
                                    fontSize = 11.sp,
                                    modifier = Modifier.testTag("account_delete_error"),
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showDeleteWarning) {
        AlertDialog(
            onDismissRequest = { showDeleteWarning = false },
            containerColor = GM.Card,
            titleContentColor = GM.Ink,
            textContentColor = GM.Muted,
            title = { Text(text = "确认注销账号？", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    text = "这会永久注销你的共幕账号并退出所有设备。个人信息、收藏、关注、观看历史、通知与互动记录会被清除，历史订单与已发布内容会按服务端规则匿名保留。此操作不可撤销。",
                    fontSize = 13.sp,
                    lineHeight = 20.sp,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteWarning = false
                        deleteCode = ""
                        requestDeletionCode()
                    },
                    modifier = Modifier.testTag("account_delete_continue_button"),
                ) {
                    Text(text = "继续注销", color = GM.Danger, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteWarning = false }) {
                    Text(text = "取消", color = GM.Ink)
                }
            },
        )
    }
}

@Composable
private fun SessionCard(
    session: RemoteSessionInfo,
    revoking: Boolean,
    onRevoke: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 5.dp)
            .testTag("session_${session.id}"),
        shape = RoundedCornerShape(20.dp),
        color = GM.Card,
        contentColor = GM.Ink,
        border = BorderStroke(1.dp, GM.Line),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = session.device.ifBlank { "未知设备" },
                    color = GM.Ink,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                )
                if (session.current) {
                    PillTag(text = "当前设备", background = GM.LimeSoft, contentColor = GM.Ink)
                }
            }
            Spacer(Modifier.height(5.dp))
            Text(
                text = "登录于 ${formatDateTime(session.createdAt)} · 最近活跃 ${formatDateTime(session.lastSeenAt)}",
                color = GM.Muted,
                fontSize = 11.sp,
                lineHeight = 17.sp,
            )
            Text(
                text = "有效期至 ${formatDateTime(session.expiresAt)}",
                color = GM.Muted,
                fontSize = 11.sp,
                lineHeight = 17.sp,
            )
            if (!session.current) {
                Spacer(Modifier.height(8.dp))
                OutlineButton(
                    text = if (revoking) "正在退出…" else "退出该设备",
                    onClick = onRevoke,
                    enabled = !revoking,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("session_revoke_${session.id}"),
                )
            }
        }
    }
}
