package com.gongmu.app.data

/**
 * Catalog for the immersive Watch feed. Every story has a pilot/Episode 1 and
 * an Episode 2 clip; all 16 clips are local motion-comic samples built from the
 * same original artwork as the crowdfunding projects.
 */
data class WatchClip(
    val id: String,
    val projectSlug: String,
    val videoName: String,
    val episodeLabel: String,
    val headline: String,
    val likeBase: Int,
    val commentBase: Int,
    val shareBase: Int,
    val music: String,
    val accentHex: String,
    val captions: List<String> = emptyList(),
)

object WatchCatalog {
    const val DURATION_MS = 12_000

    /** Episode 1 clips come first so a fresh feed starts with eight distinct stories. */
    val clips = listOf(
        WatchClip(
            id = "watch_fog",
            projectSlug = "wu-yin-chang-an",
            videoName = "watch_fog",
            episodeLabel = "先导片",
            headline = "子时起雾",
            likeBase = 12_800,
            commentBase = 326,
            shareBase = 1_840,
            music = "原创配乐 · 空山夜行",
            accentHex = "#E2AE5B",
        ),
        WatchClip(
            id = "watch_sunset",
            projectSlug = "di-99-ci-luo-ri",
            videoName = "watch_sunset",
            episodeLabel = "先导片",
            headline = "宇宙尽头的日落",
            likeBase = 9_600,
            commentBase = 218,
            shareBase = 1_320,
            music = "原创配乐 · 第 99 次日落",
            accentHex = "#FF7A45",
        ),
        WatchClip(
            id = "watch_cat",
            projectSlug = "he-zu-shi-you-shi-zhi-mao",
            videoName = "watch_cat",
            episodeLabel = "第 1 集",
            headline = "我的室友不是人",
            likeBase = 21_400,
            commentBase = 512,
            shareBase = 2_680,
            music = "原创配乐 · 橘猫踩奶曲",
            accentHex = "#F1A23A",
        ),
        WatchClip(
            id = "watch_heart",
            projectSlug = "ji-xie-xin-tiao",
            videoName = "watch_heart",
            episodeLabel = "先导片",
            headline = "它梦见了一场雨",
            likeBase = 8_300,
            commentBase = 167,
            shareBase = 940,
            music = "原创配乐 · 霓虹心跳",
            accentHex = "#FF4D9D",
        ),
        WatchClip(
            id = "watch_midnight",
            projectSlug = "ling-dian-lai-xin",
            videoName = "watch_midnight",
            episodeLabel = "先导片",
            headline = "寄往明天的信",
            likeBase = 5_100,
            commentBase = 96,
            shareBase = 620,
            music = "原创配乐 · 零点之后",
            accentHex = "#FF8A4C",
        ),
        WatchClip(
            id = "watch_summer",
            projectSlug = "xia-ri-hui-sheng",
            videoName = "watch_summer",
            episodeLabel = "第 1 集",
            headline = "蝉鸣开始的地方",
            likeBase = 14_200,
            commentBase = 387,
            shareBase = 1_900,
            music = "原创配乐 · 潮汐磁带",
            accentHex = "#2E88D1",
        ),
        WatchClip(
            id = "watch_inn",
            projectSlug = "shan-hai-xiao-guan",
            videoName = "watch_inn",
            episodeLabel = "第 1 集",
            headline = "雨天请进",
            likeBase = 11_700,
            commentBase = 296,
            shareBase = 1_510,
            music = "原创配乐 · 慢火煮雨",
            accentHex = "#7DA074",
        ),
        WatchClip(
            id = "watch_moon",
            projectSlug = "zhi-yue-liang",
            videoName = "watch_moon",
            episodeLabel = "先导片",
            headline = "折好一轮月亮",
            likeBase = 18_900,
            commentBase = 468,
            shareBase = 2_310,
            music = "原创配乐 · 纸月亮摇篮曲",
            accentHex = "#F3C45E",
        ),
        WatchClip(
            id = "watch_fog_ep2",
            projectSlug = "wu-yin-chang-an",
            videoName = "watch_fog_ep2",
            episodeLabel = "第 2 集",
            headline = "雾中来客",
            likeBase = 6_420,
            commentBase = 148,
            shareBase = 760,
            music = "原创配乐 · 雾中行",
            accentHex = "#E2AE5B",
            captions = listOf(
                "子时的鼓声又响了。",
                "这一次，雾里多了一个人的脚步声。",
                "沈砚，你终于来了。",
            ),
        ),
        WatchClip(
            id = "watch_sunset_ep2",
            projectSlug = "di-99-ci-luo-ri",
            videoName = "watch_sunset_ep2",
            episodeLabel = "第 2 集",
            headline = "第 99 站",
            likeBase = 5_210,
            commentBase = 112,
            shareBase = 610,
            music = "原创配乐 · 最后一封信",
            accentHex = "#FF7A45",
            captions = listOf(
                "第 99 座观测站，到了。",
                "老人把信折好，放在那盏小灯下。",
                "太阳落下之前，有些话还来得及。",
            ),
        ),
        WatchClip(
            id = "watch_cat_ep2",
            projectSlug = "he-zu-shi-you-shi-zhi-mao",
            videoName = "watch_cat_ep2",
            episodeLabel = "第 2 集",
            headline = "深夜加餐",
            likeBase = 11_800,
            commentBase = 263,
            shareBase = 1_340,
            music = "原创配乐 · 猫爪面条",
            accentHex = "#F1A23A",
            captions = listOf(
                "凌晨十二点，厨房的灯亮了。",
                "陈橘说，加班的人值得一碗热汤面。",
                "房租可以先欠着，小鱼干不行。",
            ),
        ),
        WatchClip(
            id = "watch_heart_ep2",
            projectSlug = "ji-xie-xin-tiao",
            videoName = "watch_heart_ep2",
            episodeLabel = "第 2 集",
            headline = "被删除的梦",
            likeBase = 4_620,
            commentBase = 96,
            shareBase = 520,
            music = "原创配乐 · 错误 734",
            accentHex = "#FF4D9D",
            captions = listOf(
                "编号 734 的仿生人，又做梦了。",
                "梦里有雨，还有一段不属于它的记忆。",
                "删除程序启动——心跳，拒绝执行。",
            ),
        ),
        WatchClip(
            id = "watch_midnight_ep2",
            projectSlug = "ling-dian-lai-xin",
            videoName = "watch_midnight_ep2",
            episodeLabel = "第 2 集",
            headline = "第二封信",
            likeBase = 2_890,
            commentBase = 57,
            shareBase = 330,
            music = "原创配乐 · 零点零一分",
            accentHex = "#FF8A4C",
            captions = listOf(
                "第二封信，只有一句话。",
                "“别去天台。”",
                "可寄信的人，就站在那里。",
            ),
        ),
        WatchClip(
            id = "watch_summer_ep2",
            projectSlug = "xia-ri-hui-sheng",
            videoName = "watch_summer_ep2",
            episodeLabel = "第 2 集",
            headline = "倒带的夏天",
            likeBase = 7_900,
            commentBase = 214,
            shareBase = 980,
            music = "原创配乐 · 倒带",
            accentHex = "#2E88D1",
            captions = listOf(
                "磁带又转了一圈。",
                "这一次，林晚听见了自己的声音。",
                "“别让他一个人去码头。”",
            ),
        ),
        WatchClip(
            id = "watch_inn_ep2",
            projectSlug = "shan-hai-xiao-guan",
            videoName = "watch_inn_ep2",
            episodeLabel = "第 2 集",
            headline = "一碗归途",
            likeBase = 6_340,
            commentBase = 158,
            shareBase = 790,
            music = "原创配乐 · 热汤面",
            accentHex = "#7DA074",
            captions = listOf(
                "雨下得更大了，客人却还没走。",
                "阿禾端上一碗热汤面，说：先吃吧。",
                "有些路，要吃饱了才走得回去。",
            ),
        ),
        WatchClip(
            id = "watch_moon_ep2",
            projectSlug = "zhi-yue-liang",
            videoName = "watch_moon_ep2",
            episodeLabel = "第 2 集",
            headline = "纸鹤的河",
            likeBase = 10_200,
            commentBase = 251,
            shareBase = 1_280,
            music = "原创配乐 · 纸鹤河",
            accentHex = "#F3C45E",
            captions = listOf(
                "纸鹤衔着月光，搭成一条河。",
                "河的那一头，奶奶正朝她挥手。",
                "“小满，别哭，月亮会替我陪着你。”",
            ),
        ),
    )

    fun clipById(id: String): WatchClip? = clips.firstOrNull { it.id == id }

    fun clipForSlug(slug: String): WatchClip? = clips.firstOrNull { it.projectSlug == slug }

    fun clipsForSlug(slug: String): List<WatchClip> = clips.filter { it.projectSlug == slug }

    /** Next episode inside the same story, or null after the latest episode. */
    fun nextClip(clipId: String): WatchClip? {
        val current = clipById(clipId) ?: return null
        val episodes = clipsForSlug(current.projectSlug)
        val index = episodes.indexOfFirst { it.id == clipId }
        return episodes.getOrNull(index + 1)
    }

    fun captionsFor(clip: WatchClip, project: Project): List<String> =
        clip.captions.ifEmpty {
            project.reelLines.ifEmpty {
                listOf(
                    project.tagline,
                    "一个正在被共同写下的故事。",
                    "支持它，让下一幕发生。",
                )
            }
        }

    /**
     * Captions use equal-length thirds of the 12-second clip. Returns a safe
     * index even for empty line lists or out-of-range playback positions.
     */
    fun lineIndex(lineCount: Int, positionMs: Long, durationMs: Int = DURATION_MS): Int {
        if (lineCount <= 0) return 0
        val segmentMs = (durationMs.coerceAtLeast(1).toLong() / lineCount).coerceAtLeast(1L)
        return ((positionMs.coerceAtLeast(0L)) / segmentMs).toInt().coerceIn(0, lineCount - 1)
    }
}
