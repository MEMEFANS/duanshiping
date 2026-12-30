package com.gongmu.app.data

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.gongmu.app.BuildConfig
import com.gongmu.app.data.remote.GongmuRemoteApi
import com.gongmu.app.data.remote.RemoteApiClient
import com.gongmu.app.data.remote.RemoteCacheStore
import com.gongmu.app.data.remote.RemoteAdminUser
import com.gongmu.app.data.remote.RemoteAdminUserPage
import com.gongmu.app.data.remote.RemoteDeletionRequest
import com.gongmu.app.data.remote.RemoteGateway
import com.gongmu.app.data.remote.RemoteHydrator
import com.gongmu.app.data.remote.RemoteModerationItem
import com.gongmu.app.data.remote.RemoteProject
import com.gongmu.app.data.remote.RemoteResult
import com.gongmu.app.data.remote.RemoteSessionInfo
import com.gongmu.app.data.remote.RemoteSessionStore
import com.gongmu.app.data.remote.RemoteSnapshot
import com.gongmu.app.data.remote.RemoteUser
import com.gongmu.app.data.remote.emptyRemoteData
import com.gongmu.app.data.remote.remoteReviewRecord
import com.gongmu.app.data.remote.toAppNotification
import com.gongmu.app.data.remote.toAppProject
import com.gongmu.app.data.remote.toAuditEntry
import com.gongmu.app.data.remote.toCommentReply
import com.gongmu.app.data.remote.toMilestone
import com.gongmu.app.data.remote.toProjectComment
import com.gongmu.app.data.remote.toProjectUpdate
import com.gongmu.app.data.remote.toReportRecord
import com.gongmu.app.data.remote.toSupportOrder
import com.gongmu.app.data.remote.toUserProfile
import com.gongmu.app.util.clearExportCache
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject
import java.util.UUID
import kotlin.random.Random

class MainViewModel @JvmOverloads constructor(
    application: Application,
    remoteApiOverride: GongmuRemoteApi? = null,
    remoteSessionStoreOverride: RemoteSessionStore? = null,
    remoteCacheStoreOverride: RemoteCacheStore? = null,
) : AndroidViewModel(application) {
    private val repository = AppRepository(application)
    private val remoteApi: GongmuRemoteApi? = remoteApiOverride ?: BuildConfig.API_BASE_URL
        .takeIf { it.isNotBlank() }
        ?.let { RemoteApiClient(it) }
    private val remoteSessionStore: RemoteSessionStore? =
        remoteSessionStoreOverride ?: if (remoteApi != null) RemoteSessionStore(application) else null
    private val remoteGateway: RemoteGateway? = remoteApi?.let { RemoteGateway(it) }
    private val remoteCache: RemoteCacheStore? =
        if (remoteApi == null) null else remoteCacheStoreOverride ?: RemoteCacheStore(application)
    val isRemoteMode: Boolean get() = remoteApi != null
    private val _activePhone = MutableStateFlow<String?>(null)
    val activePhone: StateFlow<String?> = _activePhone.asStateFlow()
    private val _data = MutableStateFlow(if (remoteApi != null) emptyRemoteData() else SeedData.seed())
    val data: StateFlow<AppData> = _data.asStateFlow()
    private val _extras = MutableStateFlow(AccountExtras())
    val extras: StateFlow<AccountExtras> = _extras.asStateFlow()
    private val _ops = MutableStateFlow(if (remoteApi != null) emptyRemoteOps() else FeatureData.defaultOps())
    val ops: StateFlow<OpsState> = _ops.asStateFlow()
    private val _remoteBootstrapping = MutableStateFlow(false)
    val remoteBootstrapping: StateFlow<Boolean> = _remoteBootstrapping.asStateFlow()
    private val _remoteSyncing = MutableStateFlow(false)
    val remoteSyncing: StateFlow<Boolean> = _remoteSyncing.asStateFlow()
    private val _remoteError = MutableStateFlow<String?>(null)
    val remoteError: StateFlow<String?> = _remoteError.asStateFlow()
    private var pendingRegistrationPhone: String? = null
    private var pendingRemoteToken: String? = null
    private var pendingSupportKey: String? = null
    private var pendingSupportFingerprint: String? = null
    private var lastRemoteWatchClip: String? = null
    private var lastRemoteWatchAt: Long = 0L
    private var lastRemoteWatchPosition: Long = 0L
    private val isLoggedIn: Boolean
        get() = _activePhone.value != null

    init {
        val api = remoteApi
        if (api != null) {
            _remoteBootstrapping.value = true
            viewModelScope.launch {
                val stored = remoteSessionStore?.load()
                if (stored == null) {
                    _remoteBootstrapping.value = false
                } else {
                    when (val result = api.me(stored.token)) {
                        is RemoteResult.Success -> {
                            enterRemoteSession(stored.token, stored.phone, result.data)
                            val hydrated = hydrateRemote(stored.token, result.data, stored.phone)
                            if (hydrated is OperationResult.Failure) {
                                // /me succeeded but a domain fetch failed: keep showing
                                // the last-known snapshot for this exact user if we have one.
                                val cached = remoteCache?.load(stored.phone)
                                if (cached != null && cached.data.user.id == result.data.id &&
                                    _activePhone.value == normalizePhone(stored.phone)
                                ) {
                                    _data.value = cached.data
                                    _extras.value = cached.extras
                                    _ops.value = cached.ops
                                    _remoteError.value = hydrated.message
                                }
                            }
                        }
                        is RemoteResult.Failure -> {
                            val cached = remoteCache?.load(stored.phone)
                            if (cached != null && (result.code == "NETWORK_ERROR" || result.code == "TIMEOUT")) {
                                enterRemoteSessionFromCache(stored.phone, cached)
                                _remoteError.value = "暂时无法连接共幕服务，正在显示上次同步的数据"
                            } else {
                                clearRemoteSession()
                                remoteSessionStore?.clear()
                                // A definitive rejection (expired/revoked token) must not
                                // leave the previous account's snapshot or exported personal
                                // data behind on this device.
                                remoteCache?.clear(stored.phone)
                                clearExportCache(getApplication())
                            }
                        }
                    }
                    _remoteBootstrapping.value = false
                }
            }
        } else {
            repository.ensureDemoAccount()
            _ops.value = repository.loadOps() ?: FeatureData.defaultOps().also { repository.saveOps(it) }
            val phone = repository.activePhone()
            val account = phone?.let { repository.loadAccount(it) }
            if (phone != null && account != null) {
                _activePhone.value = phone
                _data.value = account
                _extras.value = loadOrCreateExtras(phone)
            } else {
                repository.setActivePhone(null)
            }
        }
    }

    private fun commit(next: AppData) {
        if (isRemoteMode) {
            _data.value = next
            persistRemoteCache()
            return
        }
        val phone = _activePhone.value ?: return
        repository.saveAccount(phone, next)
        _data.value = next
    }

    private fun commitExtras(next: AccountExtras, persist: Boolean = true) {
        if (isRemoteMode) {
            _extras.value = next
            if (persist) persistRemoteCache()
            return
        }
        val phone = _activePhone.value ?: return
        repository.saveExtras(phone, next)
        _extras.value = next
    }

    private fun commitOps(next: OpsState) {
        if (isRemoteMode) {
            _ops.value = next
            persistRemoteCache()
            return
        }
        repository.saveOps(next)
        _ops.value = next
    }

    private fun emptyRemoteOps(): OpsState = OpsState(announcement = "", featuredProjectId = "")

    private fun persistRemoteCache() {
        if (!isRemoteMode) return
        val phone = _activePhone.value ?: return
        val cache = remoteCache ?: return
        cache.save(
            phone,
            RemoteSnapshot(
                data = _data.value,
                extras = _extras.value,
                ops = _ops.value,
                syncedAt = System.currentTimeMillis(),
            ),
        )
    }

    private fun remoteToken(): String? = remoteSessionStore?.load()?.token

    private fun freshRemoteData(user: RemoteUser): AppData {
        val profile = user.toUserProfile()
        val creator = Creator(
            id = user.id,
            name = profile.name,
            handle = profile.handle,
            studio = "${profile.name.take(10)}的工作室",
            bio = profile.bio,
            avatarColor = profile.avatarColor,
            verified = false,
            followers = 0,
            completedCount = 0,
            specialty = "",
        )
        return AppData(
            user = profile,
            creators = listOf(creator),
            projects = emptyList(),
            orders = emptyList(),
            favorites = emptyList(),
        )
    }

    private fun enterRemoteSession(token: String, phone: String, user: RemoteUser) {
        pendingRegistrationPhone = null
        pendingRemoteToken = null
        pendingSupportKey = null
        pendingSupportFingerprint = null
        lastRemoteWatchClip = null
        _data.value = freshRemoteData(user)
        _extras.value = AccountExtras()
        _ops.value = emptyRemoteOps()
        _remoteError.value = null
        remoteSessionStore?.save(token, phone)
        _activePhone.value = normalizePhone(phone)
    }

    private fun enterRemoteSessionFromCache(phone: String, snapshot: RemoteSnapshot) {
        pendingRegistrationPhone = null
        pendingRemoteToken = null
        pendingSupportKey = null
        pendingSupportFingerprint = null
        lastRemoteWatchClip = null
        _data.value = snapshot.data
        _extras.value = snapshot.extras
        _ops.value = snapshot.ops
        _activePhone.value = normalizePhone(phone)
    }

    private fun clearRemoteSession() {
        pendingRegistrationPhone = null
        pendingRemoteToken = null
        pendingSupportKey = null
        pendingSupportFingerprint = null
        lastRemoteWatchClip = null
        _activePhone.value = null
        _data.value = emptyRemoteData()
        _extras.value = AccountExtras()
        _ops.value = emptyRemoteOps()
        _remoteError.value = null
    }

    fun clearRemoteError() {
        _remoteError.value = null
    }

    private fun loadOrCreateExtras(phone: String): AccountExtras {
        repository.loadExtras(phone)?.let { return it }
        val created = FeatureData.defaultExtras()
        repository.saveExtras(phone, created)
        return created
    }

    private fun activateAccount(phone: String, account: AppData) {
        repository.setActivePhone(phone)
        _activePhone.value = phone
        _data.value = account
        _extras.value = loadOrCreateExtras(phone)
    }

    private fun addNotificationToCurrent(notification: AppNotification) {
        commitExtras(
            _extras.value.copy(
                notifications = (listOf(notification) + _extras.value.notifications).take(60),
            ),
        )
    }

    private fun addNotificationToAccount(phone: String, notification: AppNotification) {
        if (phone == _activePhone.value) {
            addNotificationToCurrent(notification)
        } else {
            val extras = loadOrCreateExtras(phone)
            repository.saveExtras(
                phone,
                extras.copy(notifications = (listOf(notification) + extras.notifications).take(60)),
            )
        }
    }

    fun requestVerificationCode(phone: String): OperationResult<String> {
        val clean = normalizePhone(phone)
        if (!isValidPhone(clean)) return OperationResult.Failure("请输入正确的 11 位手机号")
        return OperationResult.Success(DEMO_SMS_CODE)
    }

    fun verifyPhoneCode(phone: String, code: String): OperationResult<PhoneAuthResult> {
        val clean = normalizePhone(phone)
        if (!isValidPhone(clean)) return OperationResult.Failure("请输入正确的 11 位手机号")
        if (code.trim() != DEMO_SMS_CODE) {
            return OperationResult.Failure("验证码不正确，请重新输入（演示验证码 123456）")
        }
        val existing = repository.loadAccount(clean)
        if (existing != null) {
            pendingRegistrationPhone = null
            activateAccount(clean, existing)
            return OperationResult.Success(PhoneAuthResult.LoggedIn(existing.user))
        }
        pendingRegistrationPhone = clean
        return OperationResult.Success(PhoneAuthResult.NeedsProfile(clean))
    }

    fun completeRegistration(
        phone: String,
        nickname: String,
        avatarColor: String,
    ): OperationResult<UserProfile> {
        val clean = normalizePhone(phone)
        if (pendingRegistrationPhone != clean) {
            return OperationResult.Failure("请先完成手机号验证")
        }
        if (repository.accountExists(clean)) {
            return OperationResult.Failure("该手机号已注册，请直接登录")
        }
        val cleanName = nickname.trim()
        if (cleanName.length !in 2..16) return OperationResult.Failure("昵称需为 2–16 个字符")
        if (avatarColor !in AVATAR_COLORS) return OperationResult.Failure("请选择一个头像颜色")
        val fresh = SeedData.seedForNewUser(cleanName, avatarColor)
        repository.saveAccount(clean, fresh)
        pendingRegistrationPhone = null
        activateAccount(clean, fresh)
        return OperationResult.Success(fresh.user)
    }

    fun logout() {
        val stored = remoteSessionStore?.load()
        val token = stored?.token
        val api = remoteApi
        if (api != null) {
            val phone = _activePhone.value ?: stored?.phone
            clearRemoteSession()
            remoteSessionStore?.clear()
            // Logging out is a privacy boundary: drop the offline snapshot and
            // exported personal data too, not just the bearer token.
            if (phone != null) remoteCache?.clear(phone)
            clearExportCache(getApplication())
            if (token != null) {
                viewModelScope.launch { api.logout(token) }
            }
        } else {
            repository.setActivePhone(null)
            pendingRegistrationPhone = null
            pendingRemoteToken = null
            _activePhone.value = null
            _extras.value = AccountExtras()
            clearExportCache(getApplication())
        }
    }

    suspend fun requestRemoteVerificationCode(phone: String): OperationResult<String> {
        val api = remoteApi ?: return OperationResult.Failure("当前未配置共幕服务地址")
        val clean = normalizePhone(phone)
        if (!isValidPhone(clean)) return OperationResult.Failure("请输入正确的 11 位手机号")
        return when (val result = api.requestOtp(clean)) {
            is RemoteResult.Success -> OperationResult.Success(result.data.devCode.orEmpty())
            is RemoteResult.Failure -> OperationResult.Failure(result.message)
        }
    }

    suspend fun verifyRemotePhoneCode(phone: String, code: String): OperationResult<PhoneAuthResult> {
        val api = remoteApi ?: return OperationResult.Failure("当前未配置共幕服务地址")
        val clean = normalizePhone(phone)
        if (!isValidPhone(clean)) return OperationResult.Failure("请输入正确的 11 位手机号")
        val cleanCode = code.trim()
        if (cleanCode.length != 6) return OperationResult.Failure("请输入 6 位验证码")
        return when (val result = api.verifyOtp(clean, cleanCode)) {
            is RemoteResult.Failure -> OperationResult.Failure(result.message)
            is RemoteResult.Success -> {
                val session = result.data
                if (session.needsProfile) {
                    pendingRemoteToken = session.token
                    pendingRegistrationPhone = clean
                    OperationResult.Success(PhoneAuthResult.NeedsProfile(clean))
                } else {
                    completeRemoteLogin(session.token, clean, session.user)
                    OperationResult.Success(PhoneAuthResult.LoggedIn(_data.value.user))
                }
            }
        }
    }

    suspend fun completeRemoteRegistration(
        phone: String,
        nickname: String,
        avatarColor: String,
    ): OperationResult<UserProfile> {
        val api = remoteApi ?: return OperationResult.Failure("当前未配置共幕服务地址")
        val clean = normalizePhone(phone)
        val token = pendingRemoteToken
        if (token == null || pendingRegistrationPhone != clean) {
            return OperationResult.Failure("请先完成手机号验证")
        }
        val cleanName = nickname.trim()
        if (cleanName.length !in 2..16) return OperationResult.Failure("昵称需为 2–16 个字符")
        if (avatarColor !in AVATAR_COLORS) return OperationResult.Failure("请选择一种头像颜色")
        return when (val result = api.updateProfile(token, cleanName, avatarColor)) {
            is RemoteResult.Failure -> OperationResult.Failure(result.message)
            is RemoteResult.Success -> {
                completeRemoteLogin(token, clean, result.data)
                OperationResult.Success(_data.value.user)
            }
        }
    }

    /**
     * Remote auth is the production account gate. The in-memory state is reset
     * to a minimal server-shaped profile and then hydrated exclusively through
     * the REST API; local demo snapshots are never read or written in this mode.
     */
    private suspend fun completeRemoteLogin(
        token: String,
        phone: String,
        remoteUser: RemoteUser,
    ): OperationResult<Unit> {
        val clean = normalizePhone(phone)
        enterRemoteSession(token, clean, remoteUser)
        return hydrateRemote(token, remoteUser, clean)
    }

    // ------------------------------------------------------------------
    // Remote data hydration / refresh
    // ------------------------------------------------------------------

    private suspend fun hydrateRemote(
        token: String,
        user: RemoteUser,
        phone: String,
    ): OperationResult<Unit> {
        val gateway = remoteGateway ?: return OperationResult.Failure("当前未配置共幕服务地址")
        _remoteSyncing.value = true
        return try {
            when (val result = RemoteHydrator(gateway).load(token, user)) {
                is RemoteResult.Failure -> {
                    if (remoteToken() == token) _remoteError.value = result.message
                    OperationResult.Failure(result.message)
                }
                is RemoteResult.Success -> {
                    // A logout or account switch may have happened while requests
                    // were in flight; never leak the old account's snapshot.
                    if (remoteToken() == token && _activePhone.value == normalizePhone(phone)) {
                        _data.value = result.data.data
                        _extras.value = result.data.extras
                        _ops.value = result.data.ops
                        _remoteError.value = result.data.warning
                        persistRemoteCache()
                    }
                    OperationResult.Success(Unit)
                }
            }
        } finally {
            _remoteSyncing.value = false
        }
    }

    /** Manual refresh: re-reads `/me` and then re-hydrates every domain. */
    suspend fun refreshRemote(): OperationResult<Unit> {
        val api = remoteApi ?: return OperationResult.Failure("当前未配置共幕服务地址")
        val stored = remoteSessionStore?.load() ?: return OperationResult.Failure("请先登录")
        if (!isLoggedIn) return OperationResult.Failure("请先登录")
        return when (val me = api.me(stored.token)) {
            is RemoteResult.Failure -> {
                _remoteError.value = me.message
                OperationResult.Failure(me.message)
            }
            is RemoteResult.Success -> hydrateRemote(stored.token, me.data, stored.phone)
        }
    }

    private suspend fun reloadRemoteNotifications(token: String): Boolean {
        val gateway = remoteGateway ?: return false
        return when (val result = gateway.notifications(token)) {
            is RemoteResult.Failure -> false
            is RemoteResult.Success -> {
                val slugs = _data.value.projects.associate { it.id to it.slug }
                commitExtras(_extras.value.copy(notifications = result.data.items.map { it.toAppNotification(slugs) }))
                true
            }
        }
    }

    private suspend fun reloadAuditLogs(token: String) {
        val gateway = remoteGateway ?: return
        when (val result = gateway.adminAuditLogs(token)) {
            is RemoteResult.Success -> commitOps(_ops.value.copy(auditLogs = result.data.map { it.toAuditEntry() }))
            is RemoteResult.Failure -> Unit
        }
    }

    private fun applyRemoteProjectUpdate(remote: RemoteProject): Project {
        val now = _data.value
        val existing = now.projects.firstOrNull { it.id == remote.id }
        val mapped = remote.toAppProject(
            comments = existing?.comments.orEmpty(),
            backers = existing?.backers.orEmpty(),
        )
        commit(
            now.copy(
                projects = if (existing == null) now.projects + mapped else now.projects.map { if (it.id == mapped.id) mapped else it },
            ),
        )
        val previous = _ops.value.projectReviews[remote.id]
        val record = remoteReviewRecord(remote, previous?.submittedAt ?: remote.createdAt)
        commitOps(_ops.value.copy(projectReviews = _ops.value.projectReviews + (remote.id to record)))
        return mapped
    }

    private fun onlineGuard(): OperationResult.Failure? =
        if (!isLoggedIn) OperationResult.Failure("请先登录") else null

    // ------------------------------------------------------------------
    // Remote mutations (suspend; callers run them from a coroutine)
    // ------------------------------------------------------------------

    suspend fun toggleFavoriteRemote(projectId: String): OperationResult<Boolean> {
        onlineGuard()?.let { return it }
        val gateway = remoteGateway ?: return OperationResult.Failure("当前未配置共幕服务地址")
        val token = remoteToken() ?: return OperationResult.Failure("登录状态已失效，请重新登录")
        val current = _data.value
        if (current.projects.none { it.id == projectId }) return OperationResult.Failure("项目不存在或已下架")
        val target = projectId !in current.favorites
        return when (val result = gateway.setFavorite(token, projectId, target)) {
            is RemoteResult.Failure -> OperationResult.Failure(result.message)
            is RemoteResult.Success -> {
                val now = _data.value
                val favorites = if (result.data) (now.favorites + projectId).distinct() else now.favorites - projectId
                commit(now.copy(favorites = favorites))
                OperationResult.Success(result.data)
            }
        }
    }

    suspend fun supportRemote(
        projectId: String,
        tierId: String?,
        amount: Int? = null,
        message: String? = null,
        anonymous: Boolean = false,
    ): OperationResult<PledgeOutcome> {
        if (!isLoggedIn) return OperationResult.Failure("请先登录后再支持项目")
        val gateway = remoteGateway ?: return OperationResult.Failure("当前未配置共幕服务地址")
        val token = remoteToken() ?: return OperationResult.Failure("登录状态已失效，请重新登录")
        val current = _data.value
        val project = current.projects.firstOrNull { it.id == projectId }
            ?: return OperationResult.Failure("项目不存在或已下架")
        val cleanMessage = message?.trim()?.takeIf { it.isNotEmpty() }
        if (cleanMessage != null && cleanMessage.length > 120) {
            return OperationResult.Failure("留言不能超过 120 个字符")
        }
        if (tierId == null) {
            val custom = amount ?: return OperationResult.Failure("请输入随心支持的金额")
            if (custom < 10) return OperationResult.Failure("随心支持最低 ¥10")
            if (custom > 200_000) return OperationResult.Failure("单笔支持不能超过 ¥200,000")
        } else if (project.tiers.none { it.id == tierId }) {
            return OperationResult.Failure("这个支持档位不存在")
        }
        // Reuse the same idempotency key when the caller retries after a
        // transport error. A definitive success/validation error clears it.
        val fingerprint = "$projectId|${tierId.orEmpty()}|${amount ?: ""}|${cleanMessage.orEmpty()}|$anonymous"
        val key = if (fingerprint == pendingSupportFingerprint && pendingSupportKey != null) {
            pendingSupportKey as String
        } else {
            "android_" + UUID.randomUUID().toString().replace("-", "").take(24)
        }
        pendingSupportFingerprint = fingerprint
        pendingSupportKey = key
        return when (val result = gateway.support(token, projectId, tierId, amount, cleanMessage, anonymous, key)) {
            is RemoteResult.Failure -> {
                if (result.code != "TIMEOUT" && result.code != "NETWORK_ERROR") {
                    pendingSupportKey = null
                    pendingSupportFingerprint = null
                }
                OperationResult.Failure(result.message)
            }
            is RemoteResult.Success -> {
                pendingSupportKey = null
                pendingSupportFingerprint = null
                val order = result.data.order.toSupportOrder()
                val now = _data.value
                var orders = now.orders
                var projects = now.projects
                if (!result.data.duplicate) {
                    val target = projects.firstOrNull { it.id == projectId }
                    if (target != null) {
                        val updated = target.copy(
                            raised = target.raised + order.amount,
                            supporters = target.supporters + 1,
                            tiers = target.tiers.map { tier ->
                                if (tierId != null && tier.id == tierId) tier.copy(claimed = tier.claimed + 1) else tier
                            },
                            backers = listOf(
                                PublicBacker(
                                    id = "remote_${order.id}",
                                    userName = if (anonymous) "匿名支持者" else now.user.name,
                                    avatarColor = if (anonymous) "#857C70" else now.user.avatarColor,
                                    tierTitle = order.tierTitle,
                                    amount = order.amount,
                                    createdAt = order.createdAt,
                                    anonymous = anonymous,
                                ),
                            ) + target.backers,
                        )
                        projects = projects.map { if (it.id == projectId) updated else it }
                    }
                    orders = listOf(order) + now.orders
                } else if (now.orders.none { it.id == order.id }) {
                    orders = listOf(order) + now.orders
                }
                commit(now.copy(orders = orders, projects = projects))
                reloadRemoteNotifications(token)
                OperationResult.Success(PledgeOutcome(order = order, reachedGoal = result.data.reachedGoal))
            }
        }
    }

    suspend fun addCommentRemote(projectId: String, content: String): OperationResult<ProjectComment> {
        if (!isLoggedIn) return OperationResult.Failure("请先登录后再留言")
        val gateway = remoteGateway ?: return OperationResult.Failure("当前未配置共幕服务地址")
        val token = remoteToken() ?: return OperationResult.Failure("登录状态已失效，请重新登录")
        if (_data.value.projects.none { it.id == projectId }) return OperationResult.Failure("项目不存在")
        val clean = content.trim()
        if (clean.length < 2) return OperationResult.Failure("留言至少需要 2 个字符")
        if (clean.length > 280) return OperationResult.Failure("留言不能超过 280 个字符")
        return when (val result = gateway.addComment(token, projectId, clean)) {
            is RemoteResult.Failure -> OperationResult.Failure(result.message)
            is RemoteResult.Success -> {
                val comment = result.data.toProjectComment()
                val now = _data.value
                commit(
                    now.copy(
                        projects = now.projects.map { project ->
                            if (project.id == projectId) {
                                project.copy(comments = listOf(comment) + project.comments.filter { it.id != comment.id })
                            } else {
                                project
                            }
                        },
                    ),
                )
                val ops = _ops.value
                val likes = ops.commentLikeCounts + (comment.id to result.data.likeCount)
                commitOps(ops.copy(commentLikeCounts = likes))
                if (result.data.likedByMe) {
                    commitExtras(_extras.value.copy(likedCommentIds = _extras.value.likedCommentIds + comment.id))
                }
                OperationResult.Success(comment)
            }
        }
    }

    suspend fun toggleCommentLikeRemote(projectId: String, commentId: String): OperationResult<Boolean> {
        if (!isLoggedIn) return OperationResult.Failure("请先登录后再点赞")
        val gateway = remoteGateway ?: return OperationResult.Failure("当前未配置共幕服务地址")
        val token = remoteToken() ?: return OperationResult.Failure("登录状态已失效，请重新登录")
        val project = _data.value.projects.firstOrNull { it.id == projectId }
            ?: return OperationResult.Failure("项目不存在")
        if (project.comments.none { it.id == commentId }) return OperationResult.Failure("这条留言不存在")
        return when (val result = gateway.toggleCommentLike(token, commentId)) {
            is RemoteResult.Failure -> OperationResult.Failure(result.message)
            is RemoteResult.Success -> {
                val likedSet = _extras.value.likedCommentIds
                commitExtras(
                    _extras.value.copy(
                        likedCommentIds = if (result.data.liked) likedSet + commentId else likedSet - commentId,
                    ),
                )
                commitOps(
                    _ops.value.copy(
                        commentLikeCounts = _ops.value.commentLikeCounts + (commentId to result.data.likeCount),
                    ),
                )
                OperationResult.Success(result.data.liked)
            }
        }
    }

    suspend fun addReplyRemote(
        projectId: String,
        parentCommentId: String,
        content: String,
    ): OperationResult<CommentReply> {
        if (!isLoggedIn) return OperationResult.Failure("请先登录后再回复")
        val gateway = remoteGateway ?: return OperationResult.Failure("当前未配置共幕服务地址")
        val token = remoteToken() ?: return OperationResult.Failure("登录状态已失效，请重新登录")
        val project = _data.value.projects.firstOrNull { it.id == projectId }
            ?: return OperationResult.Failure("项目不存在")
        if (project.comments.none { it.id == parentCommentId }) {
            return OperationResult.Failure("要回复的留言不存在")
        }
        val clean = content.trim()
        if (clean.length < 2) return OperationResult.Failure("回复至少需要 2 个字符")
        if (clean.length > 280) return OperationResult.Failure("回复不能超过 280 个字符")
        return when (val result = gateway.addReply(token, parentCommentId, clean)) {
            is RemoteResult.Failure -> OperationResult.Failure(result.message)
            is RemoteResult.Success -> {
                val reply = result.data.toCommentReply().let {
                    if (it.projectId.isBlank()) it.copy(projectId = projectId) else it
                }
                commitOps(
                    _ops.value.copy(
                        commentReplies = (listOf(reply) + _ops.value.commentReplies.filter { it.id != reply.id }).take(200),
                    ),
                )
                OperationResult.Success(reply)
            }
        }
    }

    suspend fun toggleFollowCreatorRemote(creatorId: String): OperationResult<Boolean> {
        if (!isLoggedIn) return OperationResult.Failure("请先登录")
        val gateway = remoteGateway ?: return OperationResult.Failure("当前未配置共幕服务地址")
        val token = remoteToken() ?: return OperationResult.Failure("登录状态已失效，请重新登录")
        if (_data.value.creators.none { it.id == creatorId }) return OperationResult.Failure("创作者不存在")
        val target = creatorId !in _extras.value.followedCreatorIds
        return when (val result = gateway.setCreatorFollow(token, creatorId, target)) {
            is RemoteResult.Failure -> OperationResult.Failure(result.message)
            is RemoteResult.Success -> {
                val following = result.data.following
                val set = _extras.value.followedCreatorIds
                commitExtras(
                    _extras.value.copy(followedCreatorIds = if (following) set + creatorId else set - creatorId),
                )
                val now = _data.value
                commit(
                    now.copy(
                        creators = now.creators.map {
                            if (it.id == creatorId) it.copy(followers = result.data.followersCount) else it
                        },
                    ),
                )
                OperationResult.Success(following)
            }
        }
    }

    suspend fun toggleFollowSeriesRemote(slug: String): OperationResult<Boolean> {
        if (!isLoggedIn) return OperationResult.Failure("请先登录")
        val gateway = remoteGateway ?: return OperationResult.Failure("当前未配置共幕服务地址")
        val token = remoteToken() ?: return OperationResult.Failure("登录状态已失效，请重新登录")
        val project = _data.value.projects.firstOrNull { it.slug == slug }
            ?: return OperationResult.Failure("项目不存在")
        val target = slug !in _extras.value.followedSlugs
        return when (val result = gateway.setSeriesFollow(token, project.id, target)) {
            is RemoteResult.Failure -> OperationResult.Failure(result.message)
            is RemoteResult.Success -> {
                val set = _extras.value.followedSlugs
                commitExtras(
                    _extras.value.copy(followedSlugs = if (result.data) set + slug else set - slug),
                )
                OperationResult.Success(result.data)
            }
        }
    }

    suspend fun markNotificationReadRemote(notificationId: String): OperationResult<Unit> {
        if (!isLoggedIn) return OperationResult.Failure("请先登录")
        val gateway = remoteGateway ?: return OperationResult.Failure("当前未配置共幕服务地址")
        val token = remoteToken() ?: return OperationResult.Failure("登录状态已失效，请重新登录")
        if (_extras.value.notifications.none { it.id == notificationId }) {
            return OperationResult.Failure("通知不存在")
        }
        return when (val result = gateway.markNotificationRead(token, notificationId)) {
            is RemoteResult.Failure -> OperationResult.Failure(result.message)
            is RemoteResult.Success -> {
                commitExtras(
                    _extras.value.copy(
                        notifications = _extras.value.notifications.map {
                            if (it.id == notificationId) it.copy(read = true) else it
                        },
                    ),
                )
                OperationResult.Success(Unit)
            }
        }
    }

    suspend fun markAllNotificationsReadRemote(): OperationResult<Unit> {
        if (!isLoggedIn) return OperationResult.Failure("请先登录")
        val gateway = remoteGateway ?: return OperationResult.Failure("当前未配置共幕服务地址")
        val token = remoteToken() ?: return OperationResult.Failure("登录状态已失效，请重新登录")
        return when (val result = gateway.markAllNotificationsRead(token)) {
            is RemoteResult.Failure -> OperationResult.Failure(result.message)
            is RemoteResult.Success -> {
                commitExtras(
                    _extras.value.copy(notifications = _extras.value.notifications.map { it.copy(read = true) }),
                )
                OperationResult.Success(Unit)
            }
        }
    }

    suspend fun updateProfileRemote(
        name: String,
        handle: String,
        bio: String,
        avatarColor: String? = null,
    ): OperationResult<Unit> {
        if (!isLoggedIn) return OperationResult.Failure("请先登录后再修改资料")
        val gateway = remoteGateway ?: return OperationResult.Failure("当前未配置共幕服务地址")
        val token = remoteToken() ?: return OperationResult.Failure("登录状态已失效，请重新登录")
        val cleanColor = avatarColor?.trim()?.uppercase()?.takeIf { it.isNotEmpty() }
        val cleanName = name.trim()
        var cleanHandle = handle.trim()
        val cleanBio = bio.trim()
        if (cleanName.length !in 2..16) return OperationResult.Failure("昵称需为 2–16 个字符")
        if (cleanColor != null && cleanColor !in AVATAR_COLORS) {
            return OperationResult.Failure("请选择一种头像颜色")
        }
        if (cleanHandle.isNotEmpty() && !cleanHandle.startsWith("@")) cleanHandle = "@$cleanHandle"
        if (cleanHandle.isNotEmpty() && cleanHandle.length !in 2..20) {
            return OperationResult.Failure("共幕号需为 2–20 个字符，并以 @ 开头")
        }
        if (cleanBio.length > 120) return OperationResult.Failure("个人简介不能超过 120 个字符")
        return when (val result = gateway.updateProfile(token, cleanName, cleanHandle, cleanBio, cleanColor)) {
            is RemoteResult.Failure -> OperationResult.Failure(result.message)
            is RemoteResult.Success -> {
                val remote = result.data
                val now = _data.value
                val user = now.user.copy(
                    name = remote.nickname.ifBlank { cleanName },
                    handle = remote.handle ?: (if (cleanHandle.isEmpty()) "" else cleanHandle),
                    bio = remote.bio ?: cleanBio,
                    avatarColor = remote.avatarColor?.uppercase()?.takeIf { it in AVATAR_COLORS } ?: now.user.avatarColor,
                )
                val nextCreators = now.creators.map {
                    if (it.id == now.user.id) {
                        val nextStudio = if (it.studio.endsWith("的工作室")) {
                            "${user.name.take(10)}的工作室"
                        } else {
                            it.studio
                        }
                        it.copy(
                            name = user.name,
                            handle = user.handle,
                            bio = user.bio,
                            avatarColor = user.avatarColor,
                            studio = nextStudio,
                        )
                    } else {
                        it
                    }
                }
                commit(now.copy(user = user, creators = nextCreators))
                OperationResult.Success(Unit)
            }
        }
    }

    suspend fun addUpdateRemote(projectId: String, title: String, content: String): OperationResult<ProjectUpdate> {
        if (!isLoggedIn) return OperationResult.Failure("请先登录后再发布进展")
        val gateway = remoteGateway ?: return OperationResult.Failure("当前未配置共幕服务地址")
        val token = remoteToken() ?: return OperationResult.Failure("登录状态已失效，请重新登录")
        val current = _data.value
        val project = current.projects.firstOrNull { it.id == projectId }
            ?: return OperationResult.Failure("项目不存在")
        if (project.creatorId != current.user.id) return OperationResult.Failure("只有项目发起人可以发布进展")
        val cleanTitle = title.trim()
        val cleanContent = content.trim()
        if (cleanTitle.length !in 4..40) return OperationResult.Failure("进展标题需为 4–40 个字符")
        if (cleanContent.length !in 10..1000) return OperationResult.Failure("进展内容需为 10–1000 个字符")
        return when (val result = gateway.addUpdate(token, projectId, cleanTitle, cleanContent)) {
            is RemoteResult.Failure -> OperationResult.Failure(result.message)
            is RemoteResult.Success -> {
                val update = result.data.update.toProjectUpdate()
                val now = _data.value
                commit(
                    now.copy(
                        projects = now.projects.map {
                            if (it.id == projectId) it.copy(updates = listOf(update) + it.updates.filter { u -> u.id != update.id }) else it
                        },
                    ),
                )
                OperationResult.Success(update)
            }
        }
    }

    suspend fun setMilestoneDoneRemote(projectId: String, milestoneId: String, done: Boolean): OperationResult<Unit> {
        if (!isLoggedIn) return OperationResult.Failure("请先登录后再更新里程碑")
        val gateway = remoteGateway ?: return OperationResult.Failure("当前未配置共幕服务地址")
        val token = remoteToken() ?: return OperationResult.Failure("登录状态已失效，请重新登录")
        val current = _data.value
        val project = current.projects.firstOrNull { it.id == projectId }
            ?: return OperationResult.Failure("项目不存在")
        if (project.creatorId != current.user.id) return OperationResult.Failure("只有项目发起人可以更新里程碑")
        return when (val result = gateway.toggleMilestone(token, projectId, milestoneId, done)) {
            is RemoteResult.Failure -> OperationResult.Failure(result.message)
            is RemoteResult.Success -> {
                val milestones = result.data.milestones.map { it.toMilestone() }
                val now = _data.value
                commit(
                    now.copy(
                        projects = now.projects.map {
                            if (it.id == projectId) it.copy(milestones = milestones) else it
                        },
                    ),
                )
                OperationResult.Success(Unit)
            }
        }
    }

    suspend fun sendFulfillmentNoticeRemote(projectId: String): OperationResult<Int> {
        if (!isLoggedIn) return OperationResult.Failure("请先登录")
        val gateway = remoteGateway ?: return OperationResult.Failure("当前未配置共幕服务地址")
        val token = remoteToken() ?: return OperationResult.Failure("登录状态已失效，请重新登录")
        val current = _data.value
        val project = current.projects.firstOrNull { it.id == projectId }
            ?: return OperationResult.Failure("项目不存在")
        if (project.creatorId != current.user.id) {
            return OperationResult.Failure("只有项目发起人可以发送发货提醒")
        }
        return when (val result = gateway.sendShippingNotice(token, projectId)) {
            is RemoteResult.Failure -> OperationResult.Failure(result.message)
            is RemoteResult.Success -> OperationResult.Success(result.data)
        }
    }

    suspend fun submitReportRemote(projectId: String, reason: String, detail: String): OperationResult<ReportRecord> {
        if (!isLoggedIn) return OperationResult.Failure("请先登录后再举报")
        val gateway = remoteGateway ?: return OperationResult.Failure("当前未配置共幕服务地址")
        val token = remoteToken() ?: return OperationResult.Failure("登录状态已失效，请重新登录")
        if (_data.value.projects.none { it.id == projectId }) return OperationResult.Failure("项目不存在")
        val cleanReason = reason.trim()
        val cleanDetail = detail.trim()
        if (cleanReason.isEmpty()) return OperationResult.Failure("请选择举报原因")
        if (cleanReason.length > 24) return OperationResult.Failure("举报原因不能超过 24 个字符")
        if (cleanDetail.length > 200) return OperationResult.Failure("补充说明不能超过 200 个字符")
        return when (val result = gateway.createReport(token, projectId, cleanReason, cleanDetail)) {
            is RemoteResult.Failure -> OperationResult.Failure(result.message)
            is RemoteResult.Success -> {
                val record = result.data.toReportRecord()
                commitOps(_ops.value.copy(reports = listOf(record) + _ops.value.reports))
                OperationResult.Success(record)
            }
        }
    }

    suspend fun reviewProjectRemote(projectId: String, approve: Boolean): OperationResult<Unit> {
        if (!isLoggedIn) return OperationResult.Failure("请先登录")
        val gateway = remoteGateway ?: return OperationResult.Failure("当前未配置共幕服务地址")
        val token = remoteToken() ?: return OperationResult.Failure("登录状态已失效，请重新登录")
        val known = _data.value.projects.any { it.id == projectId } ||
            _ops.value.projectReviews.containsKey(projectId)
        if (!known) return OperationResult.Failure("项目不存在")
        return when (val result = gateway.adminReview(token, projectId, approve)) {
            is RemoteResult.Failure -> OperationResult.Failure(result.message)
            is RemoteResult.Success -> {
                applyRemoteProjectUpdate(result.data)
                reloadRemoteNotifications(token)
                reloadAuditLogs(token)
                OperationResult.Success(Unit)
            }
        }
    }

    suspend fun handleReportRemote(reportId: String, dismissed: Boolean): OperationResult<Unit> {
        if (!isLoggedIn) return OperationResult.Failure("请先登录")
        val gateway = remoteGateway ?: return OperationResult.Failure("当前未配置共幕服务地址")
        val token = remoteToken() ?: return OperationResult.Failure("登录状态已失效，请重新登录")
        val known = _ops.value.reports.firstOrNull { it.id == reportId }
            ?: return OperationResult.Failure("举报记录不存在")
        return when (val result = gateway.adminResolveReport(token, reportId, dismissed)) {
            is RemoteResult.Failure -> OperationResult.Failure(result.message)
            is RemoteResult.Success -> {
                val mapped = result.data.toReportRecord()
                commitOps(
                    _ops.value.copy(
                        reports = _ops.value.reports.map {
                            if (it.id == reportId) {
                                mapped.copy(
                                    projectTitle = known.projectTitle.ifBlank { mapped.projectTitle },
                                    reporterName = known.reporterName.ifBlank { mapped.reporterName },
                                )
                            } else {
                                it
                            }
                        },
                    ),
                )
                reloadAuditLogs(token)
                OperationResult.Success(Unit)
            }
        }
    }

    suspend fun updateAnnouncementRemote(text: String): OperationResult<Unit> {
        if (!isLoggedIn) return OperationResult.Failure("请先登录")
        val gateway = remoteGateway ?: return OperationResult.Failure("当前未配置共幕服务地址")
        val token = remoteToken() ?: return OperationResult.Failure("登录状态已失效，请重新登录")
        val clean = text.trim()
        if (clean.length > 80) return OperationResult.Failure("首页公告不能超过 80 个字符")
        return when (val result = gateway.adminSetAnnouncement(token, clean)) {
            is RemoteResult.Failure -> OperationResult.Failure(result.message)
            is RemoteResult.Success -> {
                commitOps(
                    _ops.value.copy(
                        announcement = result.data.announcement,
                        featuredProjectId = result.data.featuredProjectId.orEmpty(),
                    ),
                )
                OperationResult.Success(Unit)
            }
        }
    }

    suspend fun setFeaturedProjectRemote(projectId: String): OperationResult<Unit> {
        if (!isLoggedIn) return OperationResult.Failure("请先登录")
        val gateway = remoteGateway ?: return OperationResult.Failure("当前未配置共幕服务地址")
        val token = remoteToken() ?: return OperationResult.Failure("登录状态已失效，请重新登录")
        if (_data.value.projects.none { it.id == projectId }) return OperationResult.Failure("项目不存在")
        return when (val result = gateway.adminSetFeatured(token, projectId)) {
            is RemoteResult.Failure -> OperationResult.Failure(result.message)
            is RemoteResult.Success -> {
                commitOps(
                    _ops.value.copy(
                        announcement = result.data.announcement,
                        featuredProjectId = result.data.featuredProjectId.orEmpty(),
                    ),
                )
                OperationResult.Success(Unit)
            }
        }
    }

    suspend fun createProjectRemote(input: CreateProjectInput): OperationResult<Project> {
        if (!isLoggedIn) return OperationResult.Failure("请先登录后再发起众筹")
        val gateway = remoteGateway ?: return OperationResult.Failure("当前未配置共幕服务地址")
        val token = remoteToken() ?: return OperationResult.Failure("登录状态已失效，请重新登录")
        return when (val result = gateway.createProject(token, input)) {
            is RemoteResult.Failure -> OperationResult.Failure(result.message)
            is RemoteResult.Success -> {
                val remote = result.data
                val project = remote.toAppProject()
                val now = _data.value
                commit(now.copy(projects = now.projects.filter { it.id != project.id } + project))
                val record = remoteReviewRecord(remote)
                commitOps(_ops.value.copy(projectReviews = _ops.value.projectReviews + (project.id to record)))
                OperationResult.Success(project)
            }
        }
    }

    suspend fun submitProjectRemote(projectId: String): OperationResult<Project> {
        if (!isLoggedIn) return OperationResult.Failure("请先登录")
        val gateway = remoteGateway ?: return OperationResult.Failure("当前未配置共幕服务地址")
        val token = remoteToken() ?: return OperationResult.Failure("登录状态已失效，请重新登录")
        return when (val result = gateway.submitProject(token, projectId)) {
            is RemoteResult.Failure -> OperationResult.Failure(result.message)
            is RemoteResult.Success -> OperationResult.Success(applyRemoteProjectUpdate(result.data))
        }
    }

    suspend fun unpublishProjectRemote(projectId: String, note: String? = null): OperationResult<Unit> {
        if (!isLoggedIn) return OperationResult.Failure("请先登录")
        val gateway = remoteGateway ?: return OperationResult.Failure("当前未配置共幕服务地址")
        val token = remoteToken() ?: return OperationResult.Failure("登录状态已失效，请重新登录")
        return when (val result = gateway.adminUnpublish(token, projectId, note)) {
            is RemoteResult.Failure -> OperationResult.Failure(result.message)
            is RemoteResult.Success -> {
                applyRemoteProjectUpdate(result.data)
                OperationResult.Success(Unit)
            }
        }
    }

    suspend fun restoreProjectRemote(projectId: String): OperationResult<Unit> {
        if (!isLoggedIn) return OperationResult.Failure("请先登录")
        val gateway = remoteGateway ?: return OperationResult.Failure("当前未配置共幕服务地址")
        val token = remoteToken() ?: return OperationResult.Failure("登录状态已失效，请重新登录")
        return when (val result = gateway.adminRestore(token, projectId)) {
            is RemoteResult.Failure -> OperationResult.Failure(result.message)
            is RemoteResult.Success -> {
                applyRemoteProjectUpdate(result.data)
                OperationResult.Success(Unit)
            }
        }
    }

    /**
     * Playback progress uses an optimistic in-memory update and a throttled
     * PUT so the 100ms player tick never floods the API. The server keeps the
     * authoritative resume position.
     */
    fun recordWatchRemote(clipId: String, positionMs: Long) {
        if (!isLoggedIn) return
        val clip = WatchCatalog.clipById(clipId) ?: return
        val gateway = remoteGateway ?: return
        val token = remoteToken() ?: return
        val bounded = positionMs.coerceIn(0L, WatchCatalog.DURATION_MS.toLong())
        val existing = _extras.value.watchHistory.firstOrNull { it.clipId == clipId }
        if (existing != null && existing.positionMs >= WatchCatalog.DURATION_MS - 350 && bounded < 1500) return
        if (existing != null && existing.positionMs - bounded > 2000 && bounded < 1500) return
        if (existing == null && bounded < 500L) return
        val project = _data.value.projects.firstOrNull { it.slug == clip.projectSlug } ?: return
        val now = System.currentTimeMillis()
        val entry = WatchHistoryEntry(clipId = clipId, positionMs = bounded, updatedAt = now)
        commitExtras(
            _extras.value.copy(
                watchHistory = (listOf(entry) + _extras.value.watchHistory.filter { it.clipId != clipId }).take(24),
            ),
            persist = false,
        )
        if (clipId == lastRemoteWatchClip && now - lastRemoteWatchAt < 4000 &&
            kotlin.math.abs(bounded - lastRemoteWatchPosition) < 3000
        ) {
            return
        }
        lastRemoteWatchClip = clipId
        lastRemoteWatchAt = now
        lastRemoteWatchPosition = bounded
        viewModelScope.launch {
            when (val result = gateway.recordWatch(token, project.id, clipId, bounded)) {
                is RemoteResult.Success -> {
                    if (remoteToken() == token) {
                        val updated = WatchHistoryEntry(
                            clipId = result.data.clipKey.ifBlank { clipId },
                            positionMs = result.data.positionMs,
                            updatedAt = result.data.updatedAt.takeIf { it > 0L } ?: now,
                        )
                        commitExtras(
                            _extras.value.copy(
                                watchHistory = _extras.value.watchHistory.map {
                                    if (it.clipId == clipId) updated else it
                                },
                            ),
                            persist = false,
                        )
                        persistRemoteCache()
                    }
                }
                is RemoteResult.Failure -> {
                    if (remoteToken() == token) _remoteError.value = result.message
                }
            }
        }
    }

    // ------------------------------------------------------------------
    // Account lifecycle (remote only): export, sessions, OTP deletion
    // ------------------------------------------------------------------

    /** Returns the pretty-printed server export object (`formatVersion: 1`). */
    suspend fun exportRemoteData(): OperationResult<String> {
        if (!isLoggedIn) return OperationResult.Failure("请先登录")
        val gateway = remoteGateway ?: return OperationResult.Failure("当前未配置共幕服务地址")
        val token = remoteToken() ?: return OperationResult.Failure("登录状态已失效，请重新登录")
        return when (val result = gateway.exportData(token)) {
            is RemoteResult.Failure -> OperationResult.Failure(result.message)
            is RemoteResult.Success -> OperationResult.Success(JSONObject(result.data.toString()).toString(2))
        }
    }

    suspend fun loadRemoteSessions(): OperationResult<List<RemoteSessionInfo>> {
        if (!isLoggedIn) return OperationResult.Failure("请先登录")
        val gateway = remoteGateway ?: return OperationResult.Failure("当前未配置共幕服务地址")
        val token = remoteToken() ?: return OperationResult.Failure("登录状态已失效，请重新登录")
        return when (val result = gateway.sessions(token)) {
            is RemoteResult.Failure -> OperationResult.Failure(result.message)
            is RemoteResult.Success -> OperationResult.Success(result.data)
        }
    }

    suspend fun revokeRemoteSession(sessionId: String): OperationResult<Unit> {
        if (!isLoggedIn) return OperationResult.Failure("请先登录")
        val gateway = remoteGateway ?: return OperationResult.Failure("当前未配置共幕服务地址")
        val token = remoteToken() ?: return OperationResult.Failure("登录状态已失效，请重新登录")
        return when (val result = gateway.revokeSession(token, sessionId)) {
            is RemoteResult.Failure -> OperationResult.Failure(result.message)
            is RemoteResult.Success -> OperationResult.Success(Unit)
        }
    }

    suspend fun requestAccountDeletionRemote(): OperationResult<RemoteDeletionRequest> {
        if (!isLoggedIn) return OperationResult.Failure("请先登录")
        val gateway = remoteGateway ?: return OperationResult.Failure("当前未配置共幕服务地址")
        val token = remoteToken() ?: return OperationResult.Failure("登录状态已失效，请重新登录")
        return when (val result = gateway.requestDeletion(token)) {
            is RemoteResult.Failure -> OperationResult.Failure(result.message)
            is RemoteResult.Success -> OperationResult.Success(result.data)
        }
    }

    suspend fun confirmAccountDeletionRemote(code: String): OperationResult<Unit> {
        if (!isLoggedIn) return OperationResult.Failure("请先登录")
        val gateway = remoteGateway ?: return OperationResult.Failure("当前未配置共幕服务地址")
        val token = remoteToken() ?: return OperationResult.Failure("登录状态已失效，请重新登录")
        val clean = code.trim()
        if (clean.length != 6) return OperationResult.Failure("请输入 6 位验证码")
        return when (val result = gateway.confirmDeletion(token, clean)) {
            is RemoteResult.Failure -> OperationResult.Failure(result.message)
            is RemoteResult.Success -> {
                if (!result.data.deleted) return OperationResult.Failure("注销未完成，请稍后重试")
                val phone = _activePhone.value
                clearRemoteSession()
                remoteSessionStore?.clear()
                // The phone number can be reused by a brand-new account after
                // deletion, so never let the old snapshot survive in the cache.
                if (phone != null) remoteCache?.clear(phone)
                clearExportCache(getApplication())
                OperationResult.Success(Unit)
            }
        }
    }

    // ------------------------------------------------------------------
    // Admin console data (users, moderation queue)
    // ------------------------------------------------------------------

    suspend fun loadAdminUsersRemote(query: String = "", page: Int = 1): OperationResult<RemoteAdminUserPage> {
        if (!isLoggedIn) return OperationResult.Failure("请先登录")
        val gateway = remoteGateway ?: return OperationResult.Failure("当前未配置共幕服务地址")
        val token = remoteToken() ?: return OperationResult.Failure("登录状态已失效，请重新登录")
        return when (val result = gateway.adminUsers(token, query, page)) {
            is RemoteResult.Failure -> OperationResult.Failure(result.message)
            is RemoteResult.Success -> OperationResult.Success(result.data)
        }
    }

    suspend fun setAdminUserStatusRemote(userId: String, status: String): OperationResult<RemoteAdminUser> {
        if (!isLoggedIn) return OperationResult.Failure("请先登录")
        val gateway = remoteGateway ?: return OperationResult.Failure("当前未配置共幕服务地址")
        val token = remoteToken() ?: return OperationResult.Failure("登录状态已失效，请重新登录")
        return when (val result = gateway.adminSetUserStatus(token, userId, status)) {
            is RemoteResult.Failure -> OperationResult.Failure(result.message)
            is RemoteResult.Success -> {
                reloadAuditLogs(token)
                OperationResult.Success(result.data)
            }
        }
    }

    suspend fun loadAdminModerationRemote(status: String = "pending"): OperationResult<List<RemoteModerationItem>> {
        if (!isLoggedIn) return OperationResult.Failure("请先登录")
        val gateway = remoteGateway ?: return OperationResult.Failure("当前未配置共幕服务地址")
        val token = remoteToken() ?: return OperationResult.Failure("登录状态已失效，请重新登录")
        return when (val result = gateway.adminModeration(token, status)) {
            is RemoteResult.Failure -> OperationResult.Failure(result.message)
            is RemoteResult.Success -> OperationResult.Success(result.data)
        }
    }

    suspend fun resolveAdminModerationRemote(id: String, approve: Boolean): OperationResult<RemoteModerationItem> {
        if (!isLoggedIn) return OperationResult.Failure("请先登录")
        val gateway = remoteGateway ?: return OperationResult.Failure("当前未配置共幕服务地址")
        val token = remoteToken() ?: return OperationResult.Failure("登录状态已失效，请重新登录")
        return when (val result = gateway.adminResolveModeration(token, id, approve)) {
            is RemoteResult.Failure -> OperationResult.Failure(result.message)
            is RemoteResult.Success -> {
                reloadAuditLogs(token)
                OperationResult.Success(result.data)
            }
        }
    }

    fun toggleFavorite(projectId: String): Boolean {
        if (isRemoteMode) return false
        if (!isLoggedIn) return false
        val current = _data.value
        if (current.projects.none { it.id == projectId }) return false
        val isAdding = projectId !in current.favorites
        val nextFavorites = if (isAdding) {
            current.favorites + projectId
        } else {
            current.favorites - projectId
        }
        commit(current.copy(favorites = nextFavorites))
        return isAdding
    }

    fun support(
        projectId: String,
        tierId: String?,
        amount: Int? = null,
        message: String? = null,
        anonymous: Boolean = false,
    ): OperationResult<PledgeOutcome> {
        if (isRemoteMode) return OperationResult.Failure("当前为云端同步模式，请稍后重试")
        if (!isLoggedIn) return OperationResult.Failure("请先登录后再支持项目")
        val current = _data.value
        val project = current.projects.firstOrNull { it.id == projectId }
            ?: return OperationResult.Failure("项目不存在或已下架")
        if (project.status != ProjectStatus.CROWDFUNDING) {
            return OperationResult.Failure("本轮众筹已经结束，感谢你的关注")
        }
        if (project.endAt <= System.currentTimeMillis()) {
            return OperationResult.Failure("这个项目的众筹已经截止")
        }
        val cleanMessage = message?.trim()?.takeIf { it.isNotEmpty() }
        if (cleanMessage != null && cleanMessage.length > 120) {
            return OperationResult.Failure("留言不能超过 120 个字符")
        }
        val tier = tierId?.let { id -> project.tiers.firstOrNull { it.id == id } }
        val finalAmount: Int
        val tierTitle: String
        val delivery: String?
        val perks: List<String>
        if (tierId != null) {
            if (tier == null) return OperationResult.Failure("这个支持档位不存在")
            if (tier.limit != null && tier.claimed >= tier.limit) {
                return OperationResult.Failure("这个档位已经被支持完了，换一个档位试试")
            }
            finalAmount = tier.price
            tierTitle = tier.title
            delivery = tier.estimatedDelivery
            perks = tier.perks
        } else {
            val custom = amount ?: return OperationResult.Failure("请输入随心支持的金额")
            if (custom < 10) return OperationResult.Failure("随心支持最低 ¥10")
            if (custom > 200_000) return OperationResult.Failure("单笔支持不能超过 ¥200,000")
            finalAmount = custom
            tierTitle = "随心支持"
            delivery = null
            perks = emptyList()
        }

        val now = System.currentTimeMillis()
        val newRaised = project.raised + finalAmount
        val reachedGoal = project.raised < project.goal && newRaised >= project.goal
        val orderId = "o_" + UUID.randomUUID().toString().replace("-", "").take(12)
        val order = SupportOrder(
            id = orderId,
            orderNo = buildOrderNo(now),
            projectId = project.id,
            projectTitle = project.title,
            projectCover = project.cover,
            tierId = tier?.id,
            tierTitle = tierTitle,
            amount = finalAmount,
            createdAt = now,
            status = "已支持",
            estimatedDelivery = delivery,
            perks = perks,
            message = cleanMessage,
            anonymous = anonymous,
        )
        val updatedTiers = project.tiers.map {
            if (tier != null && it.id == tier.id) it.copy(claimed = it.claimed + 1) else it
        }
        var updated = project.copy(
            raised = newRaised,
            supporters = project.supporters + 1,
            tiers = updatedTiers,
            backers = listOf(
                PublicBacker(
                    id = "backer_" + orderId,
                    userName = if (anonymous) "匿名支持者" else current.user.name,
                    avatarColor = if (anonymous) "#857C70" else current.user.avatarColor,
                    tierTitle = tierTitle,
                    amount = finalAmount,
                    createdAt = now,
                    anonymous = anonymous,
                ),
            ) + project.backers,
        )
        if (reachedGoal) {
            updated = updated.copy(
                updates = listOf(
                    ProjectUpdate(
                        id = "u_goal_" + orderId,
                        title = "我们达成众筹目标了！",
                        content = "谢谢每一位同行者。从这一刻起，这个故事不再只是创作者脑海里的画面。我们会带着大家的期待，认真完成每一集，并按计划更新制作进展。",
                        createdAt = now,
                        likes = 0,
                        pinned = true,
                    ),
                ) + updated.updates,
            )
        }
        val next = current.copy(
            projects = current.projects.map { if (it.id == project.id) updated else it },
            orders = listOf(order) + current.orders,
        )
        commit(next)
        addNotificationToCurrent(
            AppNotification(
                id = "ntf_$orderId",
                type = NOTIF_SUPPORT,
                title = "支持成功：${order.tierTitle}",
                body = "你已成功支持《${project.title}》 ¥$finalAmount。订单号 ${order.orderNo}，可在「我的支持」查看。",
                createdAt = now,
                read = false,
                projectSlug = project.slug,
            ),
        )
        return OperationResult.Success(PledgeOutcome(order = order, reachedGoal = reachedGoal))
    }

    fun createProject(input: CreateProjectInput): OperationResult<Project> {
        if (isRemoteMode) return OperationResult.Failure("当前为云端同步模式，请稍后重试")
        if (!isLoggedIn) return OperationResult.Failure("请先登录后再发起众筹")
        val current = _data.value
        val now = System.currentTimeMillis()
        if (input.title.trim().length !in 2..24) return OperationResult.Failure("项目名称需为 2–24 个字符")
        if (input.tagline.trim().length !in 6..36) return OperationResult.Failure("一句话卖点需为 6–36 个字符")
        if (input.synopsis.trim().length !in 30..1200) return OperationResult.Failure("故事梗概至少需要 30 个字符")
        if (input.goal < 3000) return OperationResult.Failure("众筹目标不能低于 ¥3,000")
        if (input.endAt <= now + DAY_MS) return OperationResult.Failure("众筹截止时间至少要在 24 小时之后")
        if (input.episodeCount !in 1..60) return OperationResult.Failure("集数需在 1–60 之间")
        if (input.creatorNote.trim().length !in 10..500) return OperationResult.Failure("创作者的话需为 10–500 个字符")
        if (input.tiers.isEmpty() || input.tiers.size > 4) return OperationResult.Failure("请设置 1–4 个支持档位")
        input.tiers.forEach { tier ->
            if (tier.title.trim().length !in 2..16) return OperationResult.Failure("档位名称需为 2–16 个字符")
            if (tier.price !in 1..200_000) return OperationResult.Failure("档位金额需为 ¥1–¥200,000")
            if (tier.description.trim().length < 4) return OperationResult.Failure("请补充档位说明（至少 4 个字符）")
            if (tier.perks.isEmpty()) return OperationResult.Failure("每个档位至少需要一项回报内容")
            if (tier.limit != null && tier.limit < 1) return OperationResult.Failure("档位名额至少为 1 个")
        }

        val serial = now.toString(36)
        var slug = "story-$serial"
        var suffix = 1
        while (current.projects.any { it.slug == slug }) {
            suffix += 1
            slug = "story-$serial-$suffix"
        }
        val id = "p_" + UUID.randomUUID().toString().replace("-", "").take(10)
        val cover = Catalog.cover(input.cover)
        val tiers = input.tiers.mapIndexed { index, tier ->
            RewardTier(
                id = "${id}_tier_$index",
                title = tier.title.trim(),
                description = tier.description.trim(),
                price = tier.price,
                limit = tier.limit,
                claimed = 0,
                estimatedDelivery = tier.estimatedDelivery.trim(),
                perks = tier.perks.map { it.trim() }.filter { it.isNotEmpty() },
                popular = index == 1,
            )
        }
        val milestones = listOf(
            Milestone(
                id = "${id}_m1",
                title = "剧本与分镜完成",
                description = "把故事拆成镜头，确认每一集的节奏。",
                targetDate = input.endAt + 20 * DAY_MS,
                done = false,
            ),
            Milestone(
                id = "${id}_m2",
                title = "角色与场景设定",
                description = "完成主要角色、关键场景与整体视觉风格。",
                targetDate = input.endAt + 40 * DAY_MS,
                done = false,
            ),
            Milestone(
                id = "${id}_m3",
                title = "全季正片制作",
                description = "逐集完成画面生成、配音、剪辑与原创配乐。",
                targetDate = input.endAt + 66 * DAY_MS,
                done = false,
            ),
            Milestone(
                id = "${id}_m4",
                title = "全季交付与回报发放",
                description = "成片上线，并按各档位约定发放回报。",
                targetDate = input.endAt + 112 * DAY_MS,
                done = false,
            ),
        )
        val project = Project(
            id = id,
            slug = slug,
            title = input.title.trim(),
            tagline = input.tagline.trim(),
            genre = input.genre,
            genres = input.genres.map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(5),
            synopsis = input.synopsis.trim(),
            cover = cover.key,
            accent = cover.accentHex,
            status = ProjectStatus.CROWDFUNDING,
            goal = input.goal,
            raised = 0,
            supporters = 0,
            startAt = now,
            endAt = input.endAt,
            createdAt = now,
            episodeCount = input.episodeCount,
            deliveredEpisodes = 0,
            duration = input.duration,
            rating = null,
            tools = input.tools,
            creatorId = current.user.id,
            creatorNote = input.creatorNote.trim(),
            highlights = emptyList(),
            reelLines = listOf(
                input.tagline.trim(),
                "一个正在被共同写下的故事。",
                "支持它，让下一幕发生。",
            ),
            tiers = tiers,
            milestones = milestones,
            updates = listOf(
                ProjectUpdate(
                    id = "${id}_u1",
                    title = "项目正式上线啦，先来认识这个故事",
                    content = input.creatorNote.trim(),
                    createdAt = now,
                    likes = 0,
                ),
            ),
            comments = emptyList(),
            backers = emptyList(),
        )
        commit(current.copy(projects = current.projects + project))
        commitOps(
            _ops.value.copy(
                projectReviews = _ops.value.projectReviews + (
                    project.id to ReviewRecord(
                        projectId = project.id,
                        projectTitle = project.title,
                        creatorName = current.user.name,
                        status = REVIEW_PENDING,
                        submittedAt = now,
                    )
                ),
            ),
        )
        return OperationResult.Success(project)
    }

    fun addUpdate(projectId: String, title: String, content: String): OperationResult<ProjectUpdate> {
        if (isRemoteMode) return OperationResult.Failure("当前为云端同步模式，请稍后重试")
        if (!isLoggedIn) return OperationResult.Failure("请先登录后再发布进展")
        val current = _data.value
        val project = current.projects.firstOrNull { it.id == projectId }
            ?: return OperationResult.Failure("项目不存在")
        if (project.creatorId != current.user.id) return OperationResult.Failure("只有项目发起人可以发布进展")
        val cleanTitle = title.trim()
        val cleanContent = content.trim()
        if (cleanTitle.length !in 4..40) return OperationResult.Failure("进展标题需为 4–40 个字符")
        if (cleanContent.length !in 10..1000) return OperationResult.Failure("进展内容需为 10–1000 个字符")
        val update = ProjectUpdate(
            id = "u_" + UUID.randomUUID().toString().replace("-", "").take(10),
            title = cleanTitle,
            content = cleanContent,
            createdAt = System.currentTimeMillis(),
            likes = 0,
        )
        val updated = project.copy(updates = listOf(update) + project.updates)
        commit(current.copy(projects = current.projects.map { if (it.id == projectId) updated else it }))
        val now = update.createdAt
        repository.accountPhones().forEach { phone ->
            val account = repository.loadAccount(phone) ?: return@forEach
            val extras = loadOrCreateExtras(phone)
            val relevant = account.orders.any { it.projectId == projectId } ||
                projectId in account.favorites ||
                project.slug in extras.followedSlugs
            if (relevant) {
                addNotificationToAccount(
                    phone,
                    AppNotification(
                        id = "ntf_" + UUID.randomUUID().toString().replace("-", "").take(12),
                        type = NOTIF_UPDATE,
                        title = "《${project.title}》更新了制作进展",
                        body = update.title,
                        createdAt = now,
                        read = false,
                        projectSlug = project.slug,
                        clipId = WatchCatalog.clipForSlug(project.slug)?.id,
                    ),
                )
            }
        }
        return OperationResult.Success(update)
    }

    fun setMilestoneDone(projectId: String, milestoneId: String, done: Boolean): OperationResult<Unit> {
        if (isRemoteMode) return OperationResult.Failure("当前为云端同步模式，请稍后重试")
        if (!isLoggedIn) return OperationResult.Failure("请先登录后再更新里程碑")
        val current = _data.value
        val project = current.projects.firstOrNull { it.id == projectId }
            ?: return OperationResult.Failure("项目不存在")
        if (project.creatorId != current.user.id) return OperationResult.Failure("只有项目发起人可以更新里程碑")
        if (project.milestones.none { it.id == milestoneId }) return OperationResult.Failure("里程碑不存在")
        val updated = project.copy(
            milestones = project.milestones.map {
                if (it.id == milestoneId) it.copy(done = done) else it
            },
        )
        commit(current.copy(projects = current.projects.map { if (it.id == projectId) updated else it }))
        return OperationResult.Success(Unit)
    }

    fun addComment(projectId: String, content: String): OperationResult<ProjectComment> {
        if (isRemoteMode) return OperationResult.Failure("当前为云端同步模式，请稍后重试")
        if (!isLoggedIn) return OperationResult.Failure("请先登录后再留言")
        val current = _data.value
        val project = current.projects.firstOrNull { it.id == projectId }
            ?: return OperationResult.Failure("项目不存在")
        val clean = content.trim()
        if (clean.length < 2) return OperationResult.Failure("留言至少需要 2 个字符")
        if (clean.length > 280) return OperationResult.Failure("留言不能超过 280 个字符")
        val comment = ProjectComment(
            id = "cm_" + UUID.randomUUID().toString().replace("-", "").take(10),
            userId = current.user.id,
            userName = current.user.name,
            avatarColor = current.user.avatarColor,
            content = clean,
            createdAt = System.currentTimeMillis(),
            isSupporter = current.orders.any { it.projectId == projectId },
        )
        val updated = project.copy(comments = listOf(comment) + project.comments)
        commit(current.copy(projects = current.projects.map { if (it.id == projectId) updated else it }))
        return OperationResult.Success(comment)
    }

    fun updateProfile(name: String, handle: String, bio: String): OperationResult<Unit> {
        if (isRemoteMode) return OperationResult.Failure("当前为云端同步模式，请稍后重试")
        if (!isLoggedIn) return OperationResult.Failure("请先登录后再修改资料")
        val current = _data.value
        val cleanName = name.trim()
        var cleanHandle = handle.trim()
        val cleanBio = bio.trim()
        if (cleanName.length !in 2..16) return OperationResult.Failure("昵称需为 2–16 个字符")
        if (!cleanHandle.startsWith("@")) cleanHandle = "@$cleanHandle"
        if (cleanHandle.length !in 2..20) return OperationResult.Failure("共幕号需为 2–20 个字符，并以 @ 开头")
        if (cleanBio.length > 120) return OperationResult.Failure("个人简介不能超过 120 个字符")
        val nextUser = current.user.copy(name = cleanName, handle = cleanHandle, bio = cleanBio)
        val nextCreators = current.creators.map {
            if (it.id == current.user.id) {
                val nextStudio = if (it.studio.endsWith("的工作室")) {
                    "${cleanName.take(10)}的工作室"
                } else {
                    it.studio
                }
                it.copy(
                    name = cleanName,
                    handle = cleanHandle,
                    bio = cleanBio,
                    studio = nextStudio,
                )
            } else {
                it
            }
        }
        commit(current.copy(user = nextUser, creators = nextCreators))
        return OperationResult.Success(Unit)
    }

    fun resetDemoData() {
        if (isRemoteMode) return
        val phone = _activePhone.value ?: return
        val current = _data.value
        val fresh = if (phone == DEMO_PHONE) {
            SeedData.seed()
        } else {
            SeedData.seedForNewUser(current.user.name, current.user.avatarColor)
        }
        repository.saveAccount(phone, fresh)
        _data.value = fresh
        val extras = FeatureData.defaultExtras()
        repository.saveExtras(phone, extras)
        _extras.value = extras
    }

    fun resetOperationsData(): OperationResult<Unit> {
        if (isRemoteMode) return OperationResult.Failure("云端模式不支持重置演示数据")
        if (!isLoggedIn) return OperationResult.Failure("请先登录")
        commitOps(FeatureData.defaultOps())
        return OperationResult.Success(Unit)
    }

    fun recordWatch(clipId: String, positionMs: Long) {
        if (isRemoteMode) {
            recordWatchRemote(clipId, positionMs)
            return
        }
        if (!isLoggedIn) return
        if (WatchCatalog.clipById(clipId) == null) return
        val bounded = positionMs.coerceIn(0L, WatchCatalog.DURATION_MS.toLong())
        val existing = _extras.value.watchHistory.firstOrNull { it.clipId == clipId }
        // The sample video loops at 12s. Do not overwrite a completed history
        // entry when ExoPlayer reports the first frames of the next loop.
        if (existing != null && existing.positionMs >= WatchCatalog.DURATION_MS - 350 && bounded < 1500) {
            return
        }
        // Ignore early zero positions reported while a newly opened player is
        // still initialising, so they cannot wipe a useful resume point.
        if (existing != null && existing.positionMs - bounded > 2000 && bounded < 1500) {
            return
        }
        if (existing == null && bounded < 500L) return
        val entry = WatchHistoryEntry(
            clipId = clipId,
            positionMs = bounded,
            updatedAt = System.currentTimeMillis(),
        )
        commitExtras(
            _extras.value.copy(
                watchHistory = (listOf(entry) + _extras.value.watchHistory.filter { it.clipId != clipId }).take(24),
            ),
        )
    }

    fun toggleFollowSeries(slug: String): Boolean {
        if (isRemoteMode) return false
        if (!isLoggedIn) return false
        if (WatchCatalog.clipForSlug(slug) == null) return false
        val currentSet = _extras.value.followedSlugs
        val nowFollowing = slug !in currentSet
        commitExtras(
            _extras.value.copy(
                followedSlugs = if (nowFollowing) currentSet + slug else currentSet - slug,
            ),
        )
        return nowFollowing
    }

    fun toggleFollowCreator(creatorId: String): Boolean {
        if (isRemoteMode) return false
        if (!isLoggedIn) return false
        if (_data.value.creators.none { it.id == creatorId }) return false
        val currentSet = _extras.value.followedCreatorIds
        val nowFollowing = creatorId !in currentSet
        commitExtras(
            _extras.value.copy(
                followedCreatorIds = if (nowFollowing) currentSet + creatorId else currentSet - creatorId,
            ),
        )
        return nowFollowing
    }

    fun markNotificationRead(notificationId: String): OperationResult<Unit> {
        if (isRemoteMode) return OperationResult.Failure("当前为云端同步模式，请稍后重试")
        if (!isLoggedIn) return OperationResult.Failure("请先登录")
        val exists = _extras.value.notifications.any { it.id == notificationId }
        if (!exists) return OperationResult.Failure("通知不存在")
        commitExtras(
            _extras.value.copy(
                notifications = _extras.value.notifications.map {
                    if (it.id == notificationId) it.copy(read = true) else it
                },
            ),
        )
        return OperationResult.Success(Unit)
    }

    fun markAllNotificationsRead(): OperationResult<Unit> {
        if (isRemoteMode) return OperationResult.Failure("当前为云端同步模式，请稍后重试")
        if (!isLoggedIn) return OperationResult.Failure("请先登录")
        commitExtras(
            _extras.value.copy(
                notifications = _extras.value.notifications.map { it.copy(read = true) },
            ),
        )
        return OperationResult.Success(Unit)
    }

    fun toggleCommentLike(projectId: String, commentId: String): OperationResult<Boolean> {
        if (isRemoteMode) return OperationResult.Failure("当前为云端同步模式，请稍后重试")
        if (!isLoggedIn) return OperationResult.Failure("请先登录后再点赞")
        val project = _data.value.projects.firstOrNull { it.id == projectId }
            ?: return OperationResult.Failure("项目不存在")
        if (project.comments.none { it.id == commentId }) {
            return OperationResult.Failure("这条留言不存在")
        }
        val likedSet = _extras.value.likedCommentIds
        val nowLiked = commentId !in likedSet
        val currentCount = _ops.value.commentLikeCounts[commentId] ?: seedCommentLikes(commentId)
        val nextCount = if (nowLiked) currentCount + 1 else (currentCount - 1).coerceAtLeast(0)
        commitExtras(
            _extras.value.copy(
                likedCommentIds = if (nowLiked) likedSet + commentId else likedSet - commentId,
            ),
        )
        commitOps(
            _ops.value.copy(
                commentLikeCounts = _ops.value.commentLikeCounts + (commentId to nextCount),
            ),
        )
        return OperationResult.Success(nowLiked)
    }

    fun addReply(
        projectId: String,
        parentCommentId: String,
        content: String,
    ): OperationResult<CommentReply> {
        if (isRemoteMode) return OperationResult.Failure("当前为云端同步模式，请稍后重试")
        if (!isLoggedIn) return OperationResult.Failure("请先登录后再回复")
        val current = _data.value
        val project = current.projects.firstOrNull { it.id == projectId }
            ?: return OperationResult.Failure("项目不存在")
        if (project.comments.none { it.id == parentCommentId }) {
            return OperationResult.Failure("要回复的留言不存在")
        }
        val clean = content.trim()
        if (clean.length < 2) return OperationResult.Failure("回复至少需要 2 个字符")
        if (clean.length > 280) return OperationResult.Failure("回复不能超过 280 个字符")
        val reply = CommentReply(
            id = "rp_" + UUID.randomUUID().toString().replace("-", "").take(10),
            parentCommentId = parentCommentId,
            projectId = projectId,
            userId = current.user.id,
            userName = current.user.name,
            avatarColor = current.user.avatarColor,
            content = clean,
            createdAt = System.currentTimeMillis(),
        )
        commitOps(_ops.value.copy(commentReplies = (listOf(reply) + _ops.value.commentReplies).take(200)))
        return OperationResult.Success(reply)
    }

    fun sendFulfillmentNotice(projectId: String): OperationResult<Int> {
        if (isRemoteMode) return OperationResult.Failure("当前为云端同步模式，请稍后重试")
        if (!isLoggedIn) return OperationResult.Failure("请先登录")
        val current = _data.value
        val project = current.projects.firstOrNull { it.id == projectId }
            ?: return OperationResult.Failure("项目不存在")
        if (project.creatorId != current.user.id) {
            return OperationResult.Failure("只有项目发起人可以发送发货提醒")
        }
        var notified = 0
        repository.accountPhones().forEach { phone ->
            val account = repository.loadAccount(phone) ?: return@forEach
            val order = account.orders.firstOrNull { it.projectId == projectId } ?: return@forEach
            addNotificationToAccount(
                phone,
                AppNotification(
                    id = "ntf_ship_" + UUID.randomUUID().toString().replace("-", "").take(10),
                    type = NOTIF_SHIPPING,
                    title = "发货提醒：《${project.title}》",
                    body = "你支持的「${order.tierTitle}」回报正在安排发放，请留意预计交付时间：${order.estimatedDelivery ?: "以创作者通知为准"}。",
                    createdAt = System.currentTimeMillis(),
                    read = false,
                    projectSlug = project.slug,
                ),
            )
            notified += 1
        }
        return if (notified > 0) {
            OperationResult.Success(notified)
        } else {
            OperationResult.Failure("目前没有本机账号支持过这个项目，暂时没有人可提醒")
        }
    }

    fun submitReport(
        projectId: String,
        reason: String,
        detail: String,
    ): OperationResult<ReportRecord> {
        if (isRemoteMode) return OperationResult.Failure("当前为云端同步模式，请稍后重试")
        if (!isLoggedIn) return OperationResult.Failure("请先登录后再举报")
        val current = _data.value
        val project = current.projects.firstOrNull { it.id == projectId }
            ?: return OperationResult.Failure("项目不存在")
        val cleanReason = reason.trim()
        val cleanDetail = detail.trim()
        if (cleanReason.isEmpty()) return OperationResult.Failure("请选择举报原因")
        if (cleanReason.length > 24) return OperationResult.Failure("举报原因不能超过 24 个字符")
        if (cleanDetail.length > 200) return OperationResult.Failure("补充说明不能超过 200 个字符")
        val report = ReportRecord(
            id = "rp_" + UUID.randomUUID().toString().replace("-", "").take(10),
            projectId = project.id,
            projectTitle = project.title,
            reporterName = current.user.name,
            reason = cleanReason,
            detail = cleanDetail,
            createdAt = System.currentTimeMillis(),
        )
        commitOps(_ops.value.copy(reports = listOf(report) + _ops.value.reports))
        return OperationResult.Success(report)
    }

    fun handleReport(reportId: String, dismissed: Boolean): OperationResult<Unit> {
        if (isRemoteMode) return OperationResult.Failure("当前为云端同步模式，请稍后重试")
        if (!isLoggedIn) return OperationResult.Failure("请先登录")
        val report = _ops.value.reports.firstOrNull { it.id == reportId }
            ?: return OperationResult.Failure("举报记录不存在")
        val status = if (dismissed) REPORT_DISMISSED else REPORT_RESOLVED
        val audit = AuditEntry(
            id = "au_" + UUID.randomUUID().toString().replace("-", "").take(10),
            text = "管理员 ${_data.value.user.name} ${if (dismissed) "忽略" else "处理"}了对《${report.projectTitle}》的举报（${report.reason}）",
            createdAt = System.currentTimeMillis(),
        )
        commitOps(
            _ops.value.copy(
                reports = _ops.value.reports.map {
                    if (it.id == reportId) it.copy(status = status) else it
                },
                auditLogs = (listOf(audit) + _ops.value.auditLogs).take(60),
            ),
        )
        return OperationResult.Success(Unit)
    }

    fun reviewProject(projectId: String, approve: Boolean): OperationResult<Unit> {
        if (isRemoteMode) return OperationResult.Failure("当前为云端同步模式，请稍后重试")
        if (!isLoggedIn) return OperationResult.Failure("请先登录")
        val located = findProjectWithOwner(projectId) ?: return OperationResult.Failure("项目不存在")
        val (project, ownerPhone) = located
        val now = System.currentTimeMillis()
        val status = if (approve) REVIEW_APPROVED else REVIEW_REJECTED
        val previous = _ops.value.projectReviews[projectId]
        val record = ReviewRecord(
            projectId = projectId,
            projectTitle = previous?.projectTitle?.ifBlank { project.title } ?: project.title,
            creatorName = previous?.creatorName?.ifBlank { project.creatorId } ?: project.creatorId,
            status = status,
            submittedAt = previous?.submittedAt ?: project.createdAt,
            reviewedAt = now,
            note = if (approve) "本地审核通过" else "未通过本地审核；本地演示版暂不支持修改后重新提交",
        )
        val audit = AuditEntry(
            id = "au_" + UUID.randomUUID().toString().replace("-", "").take(10),
            text = "管理员 ${_data.value.user.name} ${if (approve) "通过" else "驳回"}了《${project.title}》的项目审核",
            createdAt = now,
        )
        commitOps(
            _ops.value.copy(
                projectReviews = _ops.value.projectReviews + (projectId to record),
                auditLogs = (listOf(audit) + _ops.value.auditLogs).take(60),
            ),
        )
        addNotificationToAccount(
            ownerPhone,
            AppNotification(
                id = "ntf_review_" + UUID.randomUUID().toString().replace("-", "").take(10),
                type = NOTIF_SYSTEM,
                title = if (approve) "项目审核通过：《${project.title}》" else "项目审核未通过：《${project.title}》",
                body = if (approve) {
                    "你的项目已通过本地审核，现在可以在首页和发现页被大家看到了。"
                } else {
                    "本次本地审核未通过。本地演示版暂不支持修改后重新提交。"
                },
                createdAt = now,
                read = false,
                projectSlug = project.slug,
            ),
        )
        return OperationResult.Success(Unit)
    }

    fun updateAnnouncement(text: String): OperationResult<Unit> {
        if (isRemoteMode) return OperationResult.Failure("当前为云端同步模式，请稍后重试")
        if (!isLoggedIn) return OperationResult.Failure("请先登录")
        val clean = text.trim()
        if (clean.length > 80) return OperationResult.Failure("首页公告不能超过 80 个字符")
        commitOps(_ops.value.copy(announcement = clean))
        return OperationResult.Success(Unit)
    }

    fun setFeaturedProject(projectId: String): OperationResult<Unit> {
        if (isRemoteMode) return OperationResult.Failure("当前为云端同步模式，请稍后重试")
        if (!isLoggedIn) return OperationResult.Failure("请先登录")
        val project = _data.value.projects.firstOrNull { it.id == projectId }
            ?: return OperationResult.Failure("项目不存在")
        if (!isProjectPublished(projectId, _ops.value.projectReviews)) {
            return OperationResult.Failure("只有已通过审核的项目可以设为推荐")
        }
        if (project.status != ProjectStatus.CROWDFUNDING) {
            return OperationResult.Failure("只能把众筹中的项目设为首页推荐")
        }
        commitOps(_ops.value.copy(featuredProjectId = projectId))
        return OperationResult.Success(Unit)
    }

    private fun findProjectWithOwner(projectId: String): Pair<Project, String>? {
        val active = _activePhone.value
        if (active != null) {
            _data.value.projects.firstOrNull { it.id == projectId }?.let { return it to active }
        }
        repository.accountPhones().forEach { phone ->
            if (phone == active) return@forEach
            val account = repository.loadAccount(phone) ?: return@forEach
            account.projects.firstOrNull { it.id == projectId }?.let { return it to phone }
        }
        return null
    }

    private fun buildOrderNo(now: Long): String {
        val stamp = now.toString().takeLast(8)
        return "GM$stamp${Random.nextInt(1000, 9999)}"
    }

    private companion object {
        const val DAY_MS = 86_400_000L
    }
}
