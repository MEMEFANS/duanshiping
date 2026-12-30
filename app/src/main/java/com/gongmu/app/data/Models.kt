package com.gongmu.app.data

import java.io.Serializable

enum class ProjectStatus(val label: String, val english: String) {
    CROWDFUNDING("众筹中", "LIVE"),
    PRODUCTION("制作中", "IN PRODUCTION"),
    RELEASED("已完结", "RELEASED"),
}

data class Creator(
    val id: String,
    val name: String,
    val handle: String,
    val studio: String,
    val bio: String,
    val avatarColor: String,
    val verified: Boolean,
    val followers: Int,
    val completedCount: Int,
    val specialty: String,
) : Serializable

data class RewardTier(
    val id: String,
    val title: String,
    val description: String,
    val price: Int,
    val limit: Int?,
    val claimed: Int,
    val estimatedDelivery: String,
    val perks: List<String>,
    val popular: Boolean = false,
) : Serializable

data class Milestone(
    val id: String,
    val title: String,
    val description: String,
    val targetDate: Long,
    val done: Boolean,
) : Serializable

data class ProjectUpdate(
    val id: String,
    val title: String,
    val content: String,
    val createdAt: Long,
    val likes: Int,
    val pinned: Boolean = false,
) : Serializable

data class ProjectComment(
    val id: String,
    val userId: String,
    val userName: String,
    val avatarColor: String,
    val content: String,
    val createdAt: Long,
    val isSupporter: Boolean,
) : Serializable

data class PublicBacker(
    val id: String,
    val userName: String,
    val avatarColor: String,
    val tierTitle: String,
    val amount: Int,
    val createdAt: Long,
    val anonymous: Boolean = false,
) : Serializable

data class ProjectHighlight(
    val label: String,
    val text: String,
) : Serializable

data class Project(
    val id: String,
    val slug: String,
    val title: String,
    val tagline: String,
    val genre: String,
    val genres: List<String>,
    val synopsis: String,
    val cover: String,
    val accent: String,
    val status: ProjectStatus,
    val goal: Int,
    val raised: Int,
    val supporters: Int,
    val startAt: Long,
    val endAt: Long,
    val createdAt: Long,
    val episodeCount: Int,
    val deliveredEpisodes: Int,
    val duration: String,
    val rating: Double?,
    val tools: List<String>,
    val creatorId: String,
    val creatorNote: String,
    val highlights: List<ProjectHighlight>,
    val reelLines: List<String>,
    val tiers: List<RewardTier>,
    val milestones: List<Milestone>,
    val updates: List<ProjectUpdate>,
    val comments: List<ProjectComment>,
    val backers: List<PublicBacker>,
) : Serializable

data class SupportOrder(
    val id: String,
    val orderNo: String,
    val projectId: String,
    val projectTitle: String,
    val projectCover: String,
    val tierId: String?,
    val tierTitle: String,
    val amount: Int,
    val createdAt: Long,
    val status: String,
    val estimatedDelivery: String?,
    val perks: List<String>,
    val message: String?,
    val anonymous: Boolean,
) : Serializable

data class UserProfile(
    val id: String,
    val name: String,
    val handle: String,
    val bio: String,
    val avatarColor: String,
    val joinedAt: Long,
) : Serializable

data class AppData(
    val user: UserProfile,
    val creators: List<Creator>,
    val projects: List<Project>,
    val orders: List<SupportOrder>,
    val favorites: List<String>,
) : Serializable

data class CoverSpec(
    val key: String,
    val name: String,
    val hint: String,
    val accentHex: String,
)

object Catalog {
    val covers = listOf(
        CoverSpec("midnight-letter", "午夜窗影", "都市 · 奇谈", "#FF8A4C"),
        CoverSpec("fog-changan", "雾都楼阁", "古风 · 悬疑", "#E2AE5B"),
        CoverSpec("sunset-space", "落日星环", "科幻 · 治愈", "#FF7A45"),
        CoverSpec("cat-room", "橘猫午后", "都市 · 轻喜", "#F1A23A"),
        CoverSpec("cyber-heart", "霓虹义体", "赛博 · 悬疑", "#FF4D9D"),
        CoverSpec("summer-sea", "夏日海风", "青春 · 奇幻", "#2E88D1"),
        CoverSpec("mountain-inn", "山间灯火", "国风 · 治愈", "#7DA074"),
        CoverSpec("paper-moon", "纸月夜空", "奇幻 · 亲情", "#F3C45E"),
    )

    val genres = listOf(
        "古风悬疑", "科幻治愈", "都市轻喜", "赛博悬疑", "青春奇幻",
        "国风治愈", "都市奇谈", "奇幻亲情", "其他",
    )

    val tags = listOf(
        "古风", "悬疑", "志怪", "科幻", "治愈", "都市", "轻喜", "萌宠",
        "赛博", "青春", "奇幻", "亲情", "美食", "热血", "公路", "温情",
    )

    val tools = listOf(
        "Midjourney", "即梦 AI", "可灵 AI", "Runway", "Suno", "ElevenLabs", "Unreal Engine",
    )

    val episodeOptions = listOf(6, 8, 10, 12, 16)
    val durationOptions = listOf("5–7 分钟 / 集", "8–10 分钟 / 集", "10–12 分钟 / 集")
    val fundingDays = listOf(14, 21, 30)
    val goalPresets = listOf(30000, 50000, 100000, 200000)

    fun cover(key: String): CoverSpec = covers.firstOrNull { it.key == key } ?: covers.first()
}

data class CreateTierInput(
    val title: String,
    val description: String,
    val price: Int,
    val limit: Int?,
    val estimatedDelivery: String,
    val perks: List<String>,
)

data class CreateProjectInput(
    val title: String,
    val tagline: String,
    val genre: String,
    val genres: List<String>,
    val synopsis: String,
    val cover: String,
    val goal: Int,
    val endAt: Long,
    val episodeCount: Int,
    val duration: String,
    val tools: List<String>,
    val creatorNote: String,
    val tiers: List<CreateTierInput>,
)

data class PledgeOutcome(
    val order: SupportOrder,
    val reachedGoal: Boolean,
)

sealed interface OperationResult<out T> {
    data class Success<T>(val value: T) : OperationResult<T>
    data class Failure(val message: String) : OperationResult<Nothing>
}
