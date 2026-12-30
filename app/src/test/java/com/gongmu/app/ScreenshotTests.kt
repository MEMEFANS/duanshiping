package com.gongmu.app

import app.cash.paparazzi.Paparazzi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import com.gongmu.app.data.OperationResult
import com.gongmu.app.data.PledgeOutcome
import com.gongmu.app.data.AccountExtras
import com.gongmu.app.data.AuditEntry
import com.gongmu.app.data.DEMO_PHONE
import com.gongmu.app.data.DEMO_SMS_CODE
import com.gongmu.app.data.FeatureData
import com.gongmu.app.data.OpsState
import com.gongmu.app.data.REPORT_PENDING
import com.gongmu.app.data.REPORT_RESOLVED
import com.gongmu.app.data.REVIEW_PENDING
import com.gongmu.app.data.ReportRecord
import com.gongmu.app.data.ReviewRecord
import com.gongmu.app.data.SeedData
import com.gongmu.app.data.SupportOrder
import com.gongmu.app.data.WatchHistoryEntry
import com.gongmu.app.ui.screens.AdminScreen
import com.gongmu.app.ui.screens.CreatorAnalyticsScreen
import com.gongmu.app.ui.screens.CreatorProfileScreen
import com.gongmu.app.ui.screens.ConceptPlayerDialog
import com.gongmu.app.ui.screens.AuthScreen
import com.gongmu.app.ui.screens.CreateProjectScreen
import com.gongmu.app.ui.screens.DiscoverScreen
import com.gongmu.app.ui.screens.HomeScreen
import com.gongmu.app.ui.screens.ManageProjectScreen
import com.gongmu.app.ui.screens.MeScreen
import com.gongmu.app.ui.screens.NotificationsScreen
import com.gongmu.app.ui.screens.ProjectDetailScreen
import com.gongmu.app.ui.screens.StudioScreen
import com.gongmu.app.ui.screens.SupportSheetContent
import com.gongmu.app.ui.screens.WatchScreen
import com.gongmu.app.ui.theme.GongmuTheme
import com.gongmu.app.ui.theme.GM
import org.junit.Rule
import org.junit.Test

class ScreenshotTests {
    @get:Rule
    val paparazzi: Paparazzi = screenshotPaparazzi()

    private val now = 1_798_588_800_000L
    private val data = SeedData.seed(now)
    private val fog = data.projects.first { it.slug == "wu-yin-chang-an" }

    private val sampleOrder = SupportOrder(
        id = "o_sample",
        orderNo = "GM202612309183",
        projectId = "p_fog",
        projectTitle = "雾隐长安",
        projectCover = "fog-changan",
        tierId = "t_fog_2",
        tierTitle = "提灯人",
        amount = 69,
        createdAt = now - 86_400_000L,
        status = "已支持",
        estimatedDelivery = "众筹成功后 60 天内",
        perks = listOf("全季高清成片抢先看", "角色动态壁纸包", "名字列入片尾感谢名单"),
        message = "期待先导片，也期待看到白狐的第一根毛发。",
        anonymous = false,
    )
    private val meData = data.copy(
        orders = listOf(sampleOrder),
        favorites = listOf("p_fog", "p_sunset", "p_moon"),
    )

    @Test
    fun home() {
        paparazzi.snapshot(name = "home_top") {
            GongmuTheme {
                HomeScreen(
                    data = data,
                    onSelectTab = {},
                    onSearch = {},
                    onOpenProject = {},
                    onOpenDiscover = {},
                    onOpenCreate = {},
                    onToggleFavorite = {},
                    announcement = "新星漫剧计划进行中：为好故事点亮第一盏灯。",
                    unreadNotifications = 2,
                    onOpenNotifications = {},
                )
            }
        }
    }

    @Test
    fun homeAnnouncement() {
        paparazzi.snapshot(name = "home_announcement") {
            GongmuTheme {
                HomeScreen(
                    data = data,
                    onSelectTab = {},
                    onSearch = {},
                    onOpenProject = {},
                    onOpenDiscover = {},
                    onOpenCreate = {},
                    onToggleFavorite = {},
                    initialFirstVisibleItemIndex = 2,
                    announcement = "新星漫剧计划进行中：为好故事点亮第一盏灯。",
                    unreadNotifications = 2,
                    onOpenNotifications = {},
                )
            }
        }
    }

    @Test
    fun homeHowItWorks() {
        paparazzi.snapshot(name = "home_how_it_works") {
            GongmuTheme {
                HomeScreen(
                    data = data,
                    onSelectTab = {},
                    onSearch = {},
                    onOpenProject = {},
                    onOpenDiscover = {},
                    onOpenCreate = {},
                    onToggleFavorite = {},
                    initialFirstVisibleItemIndex = 3,
                )
            }
        }
    }

    @Test
    fun homeCreators() {
        paparazzi.snapshot(name = "home_creator_cta") {
            GongmuTheme {
                HomeScreen(
                    data = data,
                    onSelectTab = {},
                    onSearch = {},
                    onOpenProject = {},
                    onOpenDiscover = {},
                    onOpenCreate = {},
                    onToggleFavorite = {},
                    initialFirstVisibleItemIndex = 5,
                )
            }
        }
    }

    @Test
    fun discover() {
        paparazzi.snapshot(name = "discover") {
            GongmuTheme {
                DiscoverScreen(
                    data = data,
                    initialQuery = "",
                    onSelectTab = {},
                    onSearch = {},
                    onOpenProject = {},
                    onToggleFavorite = {},
                )
            }
        }
    }

    private fun detail(tab: Int) {
        paparazzi.snapshot(name = "detail_tab_$tab") {
            GongmuTheme {
                ProjectDetailScreen(
                    data = data,
                    slug = fog.slug,
                    onBack = {},
                    onOpenMeOrders = {},
                    onToggleFavorite = { true },
                    onPledge = { _, _, _, _, _ -> OperationResult.Failure("preview") },
                    onAddComment = { _, _ -> OperationResult.Failure("preview") },
                    initialTab = tab,
                    initialFirstVisibleItemIndex = if (tab == 0) 0 else 1,
                    onWatchClip = {},
                )
            }
        }
    }

    @Test
    fun detailStory() = detail(0)

    @Test
    fun detailRewards() = detail(1)

    @Test
    fun detailProgress() = detail(2)

    @Test
    fun detailUpdates() = detail(3)

    @Test
    fun detailComments() = detail(4)

    private fun supportSheet(step: Int) {
        paparazzi.snapshot(name = "support_sheet_step_$step") {
            GongmuTheme {
                Box(Modifier.fillMaxSize().background(GM.Paper)) {
                    SupportSheetContent(
                        project = fog,
                        initialChoice = if (step == 2) "t_fog_2" else null,
                        onDismiss = {},
                        onSubmit = { _, _, _, _ -> OperationResult.Failure("preview") },
                        onViewOrders = {},
                        initialStepOrdinal = step,
                        initialOutcome = if (step == 2) {
                            PledgeOutcome(order = sampleOrder, reachedGoal = false)
                        } else {
                            null
                        },
                    )
                }
            }
        }
    }

    @Test
    fun supportSelect() = supportSheet(0)

    @Test
    fun supportConfirm() = supportSheet(1)

    @Test
    fun supportSuccess() = supportSheet(2)

    @Test
    fun conceptPlayer() {
        paparazzi.snapshot(name = "concept_player") {
            GongmuTheme {
                ConceptPlayerDialog(
                    project = fog,
                    onDismiss = {},
                )
            }
        }
    }

    @Test
    fun watchFog() {
        paparazzi.snapshot(name = "watch_fog") {
            GongmuTheme {
                WatchScreen(
                    data = data,
                    onSelectTab = {},
                    onSearch = {},
                    onOpenProject = {},
                    onToggleFavorite = { true },
                    onAddComment = { _, _ -> OperationResult.Failure("preview") },
                    initialPage = 0,
                    enablePlayback = false,
                )
            }
        }
    }

    @Test
    fun watchCat() {
        paparazzi.snapshot(name = "watch_cat") {
            GongmuTheme {
                WatchScreen(
                    data = data,
                    onSelectTab = {},
                    onSearch = {},
                    onOpenProject = {},
                    onToggleFavorite = { true },
                    onAddComment = { _, _ -> OperationResult.Failure("preview") },
                    initialPage = 2,
                    enablePlayback = false,
                )
            }
        }
    }

    private fun authShot(
        step: Int,
        phone: String,
        nickname: String,
        countdown: Int,
        name: String,
    ) {
        paparazzi.snapshot(name = name) {
            GongmuTheme {
                AuthScreen(
                    onRequestCode = { OperationResult.Success(DEMO_SMS_CODE) },
                    onVerify = { _, _ -> OperationResult.Failure("preview") },
                    onCompleteRegistration = { _, _, _ -> OperationResult.Failure("preview") },
                    initialStep = step,
                    initialPhone = phone,
                    initialNickname = nickname,
                    initialCountdown = countdown,
                )
            }
        }
    }

    @Test
    fun authPhoneStep() = authShot(0, "", "", 0, "auth_phone_step")

    @Test
    fun authCodeStep() = authShot(1, DEMO_PHONE, "", 48, "auth_code_step")

    @Test
    fun authProfileStep() = authShot(2, "13900001111", "新作者阿满", 0, "auth_profile_step")

    @Test
    fun studio() {
        paparazzi.snapshot(name = "studio_top") {
            GongmuTheme {
                StudioScreen(
                    data = data,
                    onSelectTab = {},
                    onSearch = {},
                    onOpenProject = {},
                    onOpenManage = {},
                    onOpenCreate = {},
                )
            }
        }
    }

    @Test
    fun studioProjects() {
        paparazzi.snapshot(name = "studio_projects") {
            GongmuTheme {
                StudioScreen(
                    data = data,
                    onSelectTab = {},
                    onSearch = {},
                    onOpenProject = {},
                    onOpenManage = {},
                    onOpenCreate = {},
                    initialFirstVisibleItemIndex = 1,
                )
            }
        }
    }

    @Test
    fun studioChecklist() {
        paparazzi.snapshot(name = "studio_checklist") {
            GongmuTheme {
                StudioScreen(
                    data = data,
                    onSelectTab = {},
                    onSearch = {},
                    onOpenProject = {},
                    onOpenManage = {},
                    onOpenCreate = {},
                    initialFirstVisibleItemIndex = 2,
                )
            }
        }
    }

    private fun manage(tab: Int) {
        paparazzi.snapshot(name = "manage_tab_$tab") {
            GongmuTheme {
                ManageProjectScreen(
                    data = data,
                    slug = "ling-dian-lai-xin",
                    onBack = {},
                    onOpenProject = {},
                    onAddUpdate = { _, _, _ -> OperationResult.Failure("preview") },
                    onToggleMilestone = { _, _, _ -> OperationResult.Success(Unit) },
                    initialTab = tab,
                )
            }
        }
    }

    @Test
    fun manageUpdates() = manage(0)

    @Test
    fun manageMilestones() = manage(1)

    @Test
    fun manageTiers() = manage(2)

    private fun create(step: Int, initialScroll: Int = 0, suffix: String = "") {
        paparazzi.snapshot(name = "create_step_$step$suffix") {
            GongmuTheme {
                CreateProjectScreen(
                    data = data,
                    onBack = {},
                    onCreate = { OperationResult.Failure("preview") },
                    onCreated = {},
                    initialStep = step,
                    initialScroll = initialScroll,
                )
            }
        }
    }

    @Test
    fun createStorySetup() = create(0)

    @Test
    fun createFundingSetup() = create(1)

    @Test
    fun createConfirm() = create(2)

    @Test
    fun createStoryLower() = create(0, 720, "_lower")

    @Test
    fun createFundingLower() = create(1, 980, "_lower")

    @Test
    fun createConfirmLower() = create(2, 520, "_lower")

    @Test
    fun meOrders() {
        paparazzi.snapshot(name = "me_orders") {
            GongmuTheme {
                MeScreen(
                    data = meData,
                    initialTab = "orders",
                    onSelectTab = {},
                    onSearch = {},
                    onOpenProject = {},
                    onOpenManage = {},
                    onOpenCreate = {},
                    onToggleFavorite = {},
                    onUpdateProfile = { _, _, _ -> OperationResult.Success(Unit) },
                    onResetData = {},
                )
            }
        }
    }

    @Test
    fun meFavorites() {
        paparazzi.snapshot(name = "me_favorites") {
            GongmuTheme {
                MeScreen(
                    data = meData,
                    initialTab = "favorites",
                    onSelectTab = {},
                    onSearch = {},
                    onOpenProject = {},
                    onOpenManage = {},
                    onOpenCreate = {},
                    onToggleFavorite = {},
                    onUpdateProfile = { _, _, _ -> OperationResult.Success(Unit) },
                    onResetData = {},
                )
            }
        }
    }

    @Test
    fun meCreations() {
        paparazzi.snapshot(name = "me_creations") {
            GongmuTheme {
                MeScreen(
                    data = meData,
                    initialTab = "creations",
                    onSelectTab = {},
                    onSearch = {},
                    onOpenProject = {},
                    onOpenManage = {},
                    onOpenCreate = {},
                    onToggleFavorite = {},
                    onUpdateProfile = { _, _, _ -> OperationResult.Success(Unit) },
                    onResetData = {},
                )
            }
        }
    }

    @Test
    fun meHistory() {
        val extras = AccountExtras(
            watchHistory = listOf(
                WatchHistoryEntry(clipId = "watch_fog", positionMs = 4_800, updatedAt = now - 3_600_000),
                WatchHistoryEntry(clipId = "watch_cat_ep2", positionMs = 7_200, updatedAt = now - 86_400_000),
            ),
            followedSlugs = setOf("wu-yin-chang-an", "he-zu-shi-you-shi-zhi-mao"),
            followedCreatorIds = setOf(fog.creatorId),
            notifications = FeatureData.defaultExtras(now).notifications,
        )
        paparazzi.snapshot(name = "me_history") {
            GongmuTheme {
                MeScreen(
                    data = meData,
                    initialTab = "history",
                    onSelectTab = {},
                    onSearch = {},
                    onOpenProject = {},
                    onOpenManage = {},
                    onOpenCreate = {},
                    onToggleFavorite = {},
                    onUpdateProfile = { _, _, _ -> OperationResult.Success(Unit) },
                    onResetData = {},
                    extras = extras,
                    ops = OpsState(featuredProjectId = "p_sunset", announcement = "今晚八点更新先导片"),
                    unreadNotifications = 2,
                )
            }
        }
    }

    @Test
    fun watchFogEpisodeTwo() {
        paparazzi.snapshot(name = "watch_fog_ep2") {
            GongmuTheme {
                WatchScreen(
                    data = data,
                    onSelectTab = {},
                    onSearch = {},
                    onOpenProject = {},
                    onToggleFavorite = { false },
                    onAddComment = { _, _ -> OperationResult.Failure("preview") },
                    followedSlugs = setOf("wu-yin-chang-an"),
                    initialClipSlug = "watch_fog_ep2",
                    enablePlayback = false,
                )
            }
        }
    }

    @Test
    fun creatorProfile() {
        paparazzi.snapshot(name = "creator_profile") {
            GongmuTheme {
                CreatorProfileScreen(
                    data = data,
                    creatorId = fog.creatorId,
                    followedCreatorIds = emptySet(),
                    reviewStates = emptyMap(),
                    onBack = {},
                    onToggleFollow = { true },
                    onOpenProject = {},
                )
            }
        }
    }

    @Test
    fun notificationsCenter() {
        paparazzi.snapshot(name = "notifications") {
            GongmuTheme {
                NotificationsScreen(
                    notifications = FeatureData.defaultExtras(now).notifications,
                    onBack = {},
                    onMarkRead = {},
                    onMarkAllRead = {},
                    onOpenProject = {},
                )
            }
        }
    }

    @Test
    fun creatorAnalytics() {
        paparazzi.snapshot(name = "creator_analytics") {
            GongmuTheme {
                CreatorAnalyticsScreen(
                    data = data,
                    slug = data.projects.first { it.creatorId == data.user.id }.slug,
                    onBack = {},
                    onOpenManage = {},
                    onOpenProject = {},
                )
            }
        }
    }

    private fun demoOps(): OpsState {
        val pendingId = "p_pending_demo"
        return OpsState(
            projectReviews = mapOf(
                pendingId to ReviewRecord(
                    projectId = pendingId,
                    projectTitle = "我的第一场众筹",
                    creatorName = "林小满",
                    status = REVIEW_PENDING,
                    submittedAt = now - 3_600_000,
                ),
            ),
            reports = listOf(
                ReportRecord(
                    id = "rep_demo_pending",
                    projectId = "p_fog",
                    projectTitle = "雾隐长安",
                    reporterName = "路人观众",
                    reason = "侵权 / 抄袭",
                    detail = "请核实先导片封面与角色素材来源。",
                    createdAt = now - 1_800_000,
                    status = REPORT_PENDING,
                ),
                ReportRecord(
                    id = "rep_demo_done",
                    projectId = "p_sunset",
                    projectTitle = "第99次日落",
                    reporterName = "星空旅人",
                    reason = "虚假信息",
                    detail = "已由管理员核实并处理。",
                    createdAt = now - 7_200_000,
                    status = REPORT_RESOLVED,
                ),
            ),
            announcement = "今晚八点更新先导片：雾隐长安第二集",
            featuredProjectId = "p_sunset",
            auditLogs = listOf(
                AuditEntry(
                    id = "au_demo",
                    text = "管理员 林小满 通过了《零点来信》的项目审核",
                    createdAt = now - 7_200_000,
                ),
            ),
        )
    }

    private fun adminSnapshot(name: String, tab: Int) {
        paparazzi.snapshot(name = name) {
            GongmuTheme {
                AdminScreen(
                    data = data,
                    ops = demoOps(),
                    onBack = {},
                    onReviewProject = { _, _ -> OperationResult.Success(Unit) },
                    onHandleReport = { _, _ -> OperationResult.Success(Unit) },
                    onUpdateAnnouncement = { OperationResult.Success(Unit) },
                    onSetFeaturedProject = { OperationResult.Success(Unit) },
                    initialTab = tab,
                )
            }
        }
    }

    @Test
    fun adminReviewTab() = adminSnapshot("admin_review", 0)

    @Test
    fun adminReportsTab() = adminSnapshot("admin_reports", 1)

    @Test
    fun adminConfigTab() = adminSnapshot("admin_config", 2)
}
