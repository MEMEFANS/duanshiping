package com.gongmu.app.data

object SeedData {
    private const val DAY = 86_400_000L

    fun seed(now: Long = System.currentTimeMillis()): AppData {
        fun ago(days: Long): Long = now - days * DAY
        fun after(days: Long): Long = now + days * DAY

        fun t(
            id: String,
            title: String,
            price: Int,
            limit: Int?,
            claimed: Int,
            desc: String,
            delivery: String,
            popular: Boolean = false,
            perks: List<String>,
        ) = RewardTier(
            id = id,
            title = title,
            description = desc,
            price = price,
            limit = limit,
            claimed = claimed,
            estimatedDelivery = delivery,
            perks = perks,
            popular = popular,
        )

        fun m(id: String, title: String, desc: String, offsetDays: Long, done: Boolean = false) =
            Milestone(
                id = id,
                title = title,
                description = desc,
                targetDate = after(offsetDays),
                done = done,
            )

        fun u(id: String, title: String, content: String, daysAgo: Long, likes: Int, pinned: Boolean = false) =
            ProjectUpdate(
                id = id,
                title = title,
                content = content,
                createdAt = ago(daysAgo),
                likes = likes,
                pinned = pinned,
            )

        fun c(
            id: String,
            userName: String,
            color: String,
            content: String,
            daysAgo: Long,
            isSupporter: Boolean = false,
            userId: String = "guest-$id",
        ) = ProjectComment(
            id = id,
            userId = userId,
            userName = userName,
            avatarColor = color,
            content = content,
            createdAt = ago(daysAgo),
            isSupporter = isSupporter,
        )

        fun b(
            id: String,
            userName: String,
            color: String,
            tierTitle: String,
            amount: Int,
            daysAgo: Long,
            anonymous: Boolean = false,
        ) = PublicBacker(
            id = id,
            userName = userName,
            avatarColor = color,
            tierTitle = tierTitle,
            amount = amount,
            createdAt = ago(daysAgo),
            anonymous = anonymous,
        )

        val creators = listOf(
            Creator(
                id = "me",
                name = "林小满",
                handle = "@小满放映室",
                studio = "小满放映室",
                bio = "喜欢都市奇谈，也相信深夜发出的信总会有人收到。前广告文案，现全职造梦。",
                avatarColor = "#F25A36",
                verified = true,
                followers = 3820,
                completedCount = 1,
                specialty = "都市奇谈 · 轻悬疑",
            ),
            Creator(
                id = "c_yan",
                name = "言午",
                handle = "@言午的志怪簿",
                studio = "渡鸦动画",
                bio = "国风志怪爱好者，想用 AI 把《酉阳杂俎》里的世界一帧帧搭出来。",
                avatarColor = "#D8A44B",
                verified = true,
                followers = 12800,
                completedCount = 2,
                specialty = "古风 · 志怪",
            ),
            Creator(
                id = "c_he",
                name = "何漫",
                handle = "@何漫",
                studio = "慢慢来动画",
                bio = "写温柔的科幻，也拍微小的告别。",
                avatarColor = "#7F9CF5",
                verified = true,
                followers = 8600,
                completedCount = 3,
                specialty = "科幻 · 治愈",
            ),
            Creator(
                id = "c_miao",
                name = "猫不晚",
                handle = "@猫不晚",
                studio = "晚点出门",
                bio = "养猫、写段子、做动画。三件事都不太正经。",
                avatarColor = "#F1A23A",
                verified = true,
                followers = 21400,
                completedCount = 1,
                specialty = "都市轻喜 · 萌宠",
            ),
            Creator(
                id = "c_qi",
                name = "祁野",
                handle = "@祁野K",
                studio = "野火工作室",
                bio = "前游戏概念设计，专注赛博悬疑与机械美学。",
                avatarColor = "#31C8C0",
                verified = true,
                followers = 9300,
                completedCount = 0,
                specialty = "赛博 · 悬疑",
            ),
            Creator(
                id = "c_bei",
                name = "北屿",
                handle = "@北屿的夏天",
                studio = "北屿制造",
                bio = "把青春里没说出口的话，做成一场夏日回声。",
                avatarColor = "#53A9DE",
                verified = true,
                followers = 7200,
                completedCount = 1,
                specialty = "青春 · 奇幻",
            ),
            Creator(
                id = "c_lu",
                name = "鹿原",
                handle = "@鹿原的食堂",
                studio = "山海食堂",
                bio = "美食插画师转行做漫剧，想请大家吃一顿山海之间的小馆。",
                avatarColor = "#6F9B6A",
                verified = true,
                followers = 5400,
                completedCount = 1,
                specialty = "国风 · 美食",
            ),
        )

        val fog = Project(
            id = "p_fog",
            slug = "wu-yin-chang-an",
            title = "雾隐长安",
            tagline = "长安城的雾，只在子时吃人。",
            genre = "古风悬疑",
            genres = listOf("古风", "悬疑", "志怪"),
            synopsis = "长安城的雾，只在子时升起。\n\n失忆的验尸官沈砚，在整理一具无名女尸时，发现她的袖中藏着一枚不属于本朝的铜钱。循着铜钱上的纹路，他与一只只肯说真话的白狐闯入雾中长安——那里有一百零八座坊、一座只在子时开门的鬼市，以及一个被所有人遗忘的名字。\n\n八集，八桩奇案。每一桩都指向同一段被抹去的城史。",
            cover = "fog-changan",
            accent = "#E2AE5B",
            status = ProjectStatus.CROWDFUNDING,
            goal = 180000,
            raised = 126840,
            supporters = 2148,
            startAt = ago(18),
            endAt = after(12),
            createdAt = ago(19),
            episodeCount = 8,
            deliveredEpisodes = 0,
            duration = "8–10 分钟 / 集",
            rating = null,
            tools = listOf("Midjourney", "即梦 AI", "可灵 AI", "Suno"),
            creatorId = "c_yan",
            creatorNote = "我们想做的不是“古风版怪兽片”，而是一幅会动的长安夜行图。雾里藏着人心，也藏着被遗忘的名字。每一笔众筹，都会变成画面里的一盏灯。",
            highlights = listOf(
                ProjectHighlight("世界观", "盛唐长安 × 东方志怪。金吾卫的鼓声落下，坊门紧闭，另一座城却在雾里醒来。"),
                ProjectHighlight("主角", "失忆的验尸官沈砚，与一只只肯说真话的狐狸，在七十二坊之间追查“雾中之城”。"),
                ProjectHighlight("看点", "一集一桩奇案，八集拼出一座城的秘密。电影级分镜 × 原创国风配乐。"),
            ),
            reelLines = listOf("子时三刻，长安起雾。", "雾里没有鬼，只有不愿被忘记的人。", "这一次，换我们把长安的灯点亮。"),
            tiers = listOf(
                t(
                    "t_fog_1", "先行看客", 39, 500, 428,
                    "项目成功后，第一时间解锁全季高清成片。",
                    "众筹成功后 45 天内",
                    perks = listOf("全季 8 集抢先看", "电子感谢卡"),
                ),
                t(
                    "t_fog_2", "提灯人", 69, 1200, 636,
                    "和大家一起，把先导片的灯点亮。",
                    "众筹成功后 60 天内", popular = true,
                    perks = listOf("全季高清成片抢先看", "角色动态壁纸包", "名字列入片尾感谢名单"),
                ),
                t(
                    "t_fog_3", "长安夜行票", 129, 300, 184,
                    "把雾里的长安，带回你的书桌。",
                    "众筹成功后 80 天内",
                    perks = listOf("包含 ¥69 档全部回报", "「沈砚与白狐」限定徽章", "场景明信片 4 张", "导演语音信"),
                ),
                t(
                    "t_fog_4", "联合制片人", 599, 50, 23,
                    "和主创一起，见证一部漫剧从设定到成片。",
                    "众筹成功后 35 天内",
                    perks = listOf("包含 ¥129 档全部回报", "片尾联合制片人署名", "线上首映会 & 主创答疑", "设定集实体画册"),
                ),
            ),
            milestones = listOf(
                m("m_fog_1", "剧本与世界观完成", "八集分集大纲与雾中长安世界观定稿。", -14, true),
                m("m_fog_2", "角色设定完成", "沈砚、白狐及主要配角三视图与表情库。", -5, true),
                m("m_fog_3", "先导片制作", "完成 60 秒概念先导片，解锁首支动态画面。", 18),
                m("m_fog_4", "全季正片制作", "逐集完成分镜、生成、配音与原创配乐。", 56),
                m("m_fog_5", "成片交付与回报发放", "全季上线，并陆续发出各档位回报。", 102),
            ),
            updates = listOf(
                u(
                    "u_fog_1", "先导片分镜完成，第一盏灯亮了",
                    "这周完成了先导片的 42 个镜头分镜，白狐的毛发测试也终于过了。我们重新调了雾的层次：近处是烟，远处是山，中间藏着楼阁的灯笼。\n\n下周开始生成第一轮动态镜头，谢谢每一位提灯的人。",
                    3, 326, true,
                ),
                u(
                    "u_fog_2", "主角团设定公开：沈砚与白狐",
                    "沈砚的官服做了三版，最后选了更旧、更耐脏的那一版。白狐试了九种耳朵弧度——现在这版，据说最像“会翻白眼的狐狸”。",
                    12, 218,
                ),
                u(
                    "u_fog_3", "我们为什么想做《雾隐长安》",
                    "三年前第一次读《酉阳杂俎》，就忘不掉那些被一笔带过的怪谈。我们想把它们从纸页里请出来，放进长安的夜色。",
                    20, 174,
                ),
            ),
            comments = listOf(
                c("cm_fog_1", "半盏茶", "#9A7B5C", "白狐耳朵的设定太可爱了，已经支持提灯人档！", 2, true),
                c("cm_fog_2", "鱼丸粗面", "#5E8F7A", "雾的层次感好高级，希望配乐也保持这种克制。", 5, false),
                c("cm_fog_3", "阿遥", "#C66A68", "蹲一个先导片，祝早日达成！", 6, true),
            ),
            backers = listOf(
                b("b_fog_1", "半盏茶", "#9A7B5C", "提灯人", 69, 2),
                b("b_fog_2", "鱼丸粗面", "#5E8F7A", "先行看客", 39, 4),
                b("b_fog_3", "阿遥", "#C66A68", "长安夜行票", 129, 6),
                b("b_fog_4", "一颗青梅", "#B89240", "联合制片人", 599, 8),
                b("b_fog_5", "匿名支持者", "#857C70", "提灯人", 69, 10, true),
            ),
        )

        val sunset = Project(
            id = "p_sunset",
            slug = "di-99-ci-luo-ri",
            title = "第99次日落",
            tagline = "宇宙尽头的最后一次日落，我想和你一起看。",
            genre = "科幻治愈",
            genres = listOf("科幻", "治愈", "公路"),
            synopsis = "太阳即将熄灭的纪元，人类在星环上建了 98 座日落观测站。\n\n退休的星际邮差老周，带着一台只会讲冷笑话的导航机器人，踏上前往第 99 站的最后一段旅程。他要赶在太阳熄灭之前，替一位素未谋面的客户，送出最后一封信。\n\n六集公路科幻短剧。没有拯救世界的任务，只有一段慢慢告别、好好看完的旅程。",
            cover = "sunset-space",
            accent = "#FF7A45",
            status = ProjectStatus.CROWDFUNDING,
            goal = 120000,
            raised = 98460,
            supporters = 1462,
            startAt = ago(21),
            endAt = after(7),
            createdAt = ago(22),
            episodeCount = 6,
            deliveredEpisodes = 0,
            duration = "8 分钟 / 集",
            rating = null,
            tools = listOf("Midjourney", "Runway", "Suno"),
            creatorId = "c_he",
            creatorNote = "我想拍一个不着急的故事。没有世界末日倒计时，没有英雄，只有一个老头、一台破机器人，和一轮落了九十九次的太阳。谢谢你愿意陪他们看完。",
            highlights = listOf(
                ProjectHighlight("世界观", "太阳即将熄灭的纪元，人类在星环上建了 98 座“日落观测站”。"),
                ProjectHighlight("主角", "退休的星际邮差老周，和一台只会讲冷笑话的导航机器人，踏上第 99 站的路。"),
                ProjectHighlight("看点", "没有拯救世界的任务，只有一段慢慢告别、好好看完的旅程。"),
            ),
            reelLines = listOf("太阳还会落下第 99 次吗？", "在宇宙尽头，再陪你看一次日落。", "有些告别，要慢慢来。"),
            tiers = listOf(
                t(
                    "t_sun_1", "早鸟观影票", 29, 800, 521,
                    "全季 6 集抢先看，一起等太阳落下。",
                    "众筹成功后 55 天内",
                    perks = listOf("全季 6 集高清成片抢先看", "电子观影纪念票根"),
                ),
                t(
                    "t_sun_2", "同行票", 59, 1000, 508,
                    "把星环上的日落，装进口袋。",
                    "众筹成功后 70 天内", popular = true,
                    perks = listOf("全季高清成片抢先看", "4 张星环日落动态壁纸", "片尾感谢名单"),
                ),
                t(
                    "t_sun_3", "星环收藏家", 139, 220, 147,
                    "把这段旅程，留在手边。",
                    "众筹成功后 85 天内",
                    perks = listOf("包含 ¥59 档全部回报", "机器人「小满」亚克力立牌", "幕后设定集电子版", "导演语音信"),
                ),
                t(
                    "t_sun_4", "联合出品人", 499, 40, 28,
                    "在片尾，留下你的名字。",
                    "众筹成功后 45 天内",
                    perks = listOf("包含 ¥139 档全部回报", "片尾联合出品人署名", "线上首映会 & 主创答疑", "实体纪念画册"),
                ),
            ),
            milestones = listOf(
                m("m_sun_1", "剧本与分集完成", "六集剧本定稿，完成老周与小满的人物小传。", -12, true),
                m("m_sun_2", "场景与角色设定", "98 座观测站的视觉开发与主角设定。", -3, true),
                m("m_sun_3", "原创配乐与声音设计", "太空环境声、主题旋律与机器人配音测试。", 16),
                m("m_sun_4", "全季画面生成与剪辑", "逐集完成分镜、生成、剪辑与混音。", 45),
                m("m_sun_5", "上线与回报发放", "全季上线，按档位陆续交付回报。", 82),
            ),
            updates = listOf(
                u(
                    "u_sun_1", "机器人「小满」的声音，找到了",
                    "我们试了七种声线，最后选了一个有点笨、有点认真、讲冷笑话时自己先停顿的声音。它不完美，但很像一个会陪你走很远的朋友。\n\n先导片正在做最后的声音混合。",
                    2, 188, true,
                ),
                u(
                    "u_sun_2", "第 99 座观测站长什么样？",
                    "它有半个屋顶和一盏永远不灭的小灯。我们不想把它画得很未来，而是像一座被遗忘的海边灯塔。",
                    9, 141,
                ),
                u(
                    "u_sun_3", "一封写给太阳的信",
                    "这个故事最初的画面，是一个老人坐在悬崖边，认真地把一封信折好。我们想把它献给了那些好好说过再见的人。",
                    16, 206,
                ),
            ),
            comments = listOf(
                c("cm_sun_1", "宇航员小赵", "#526D9C", "看到机器人的设定就决定支持了，请一定让他讲完那个冷笑话。", 1, true),
                c("cm_sun_2", "南风", "#B06B5E", "喜欢这种不拯救世界的科幻，太需要这样的故事了。", 4, false),
                c("cm_sun_3", "慢慢", "#688C79", "已支持星环收藏家，坐等立牌！", 7, true),
            ),
            backers = listOf(
                b("b_sun_1", "宇航员小赵", "#526D9C", "同行票", 59, 1),
                b("b_sun_2", "南风", "#B06B5E", "早鸟观影票", 29, 4),
                b("b_sun_3", "慢慢", "#688C79", "星环收藏家", 139, 7),
                b("b_sun_4", "白噪音", "#8A7896", "联合出品人", 499, 9),
            ),
        )

        val cat = Project(
            id = "p_cat",
            slug = "he-zu-shi-you-shi-zhi-mao",
            title = "合租室友是只猫",
            tagline = "签租房合同那天，我才发现室友有四只爪子。",
            genre = "都市轻喜",
            genres = listOf("都市", "轻喜", "萌宠"),
            synopsis = "程程是一名在大城市独居的社畜，人生最大的愿望是准点下班。\n\n签下那套便宜得离谱的公寓后，她发现自己多了一个室友：白天是只会踩奶的橘猫，凌晨十二点后会变成会做三菜一汤、还会催她交房租的话痨青年“陈橘”。\n\n十二集，一人一猫的爆笑日常。每集一道深夜料理，和一点点被生活治愈的瞬间。",
            cover = "cat-room",
            accent = "#F1A23A",
            status = ProjectStatus.CROWDFUNDING,
            goal = 80000,
            raised = 56120,
            supporters = 987,
            startAt = ago(10),
            endAt = after(20),
            createdAt = ago(11),
            episodeCount = 12,
            deliveredEpisodes = 0,
            duration = "5 分钟 / 集",
            rating = null,
            tools = listOf("Midjourney", "可灵 AI", "Suno"),
            creatorId = "c_miao",
            creatorNote = "我家真的有一只橘猫，叫年糕。它不会做饭，但会在我加班到深夜的时候，把脑袋搁在我的键盘上。谨以此片，献给所有被小猫接住过的人。",
            highlights = listOf(
                ProjectHighlight("高能设定", "社畜少女程程，阴差阳错和一只会做三菜一汤的橘猫签了合租合同。"),
                ProjectHighlight("猫室友", "白天是猫，凌晨十二点后变成话痨室友“陈橘”。房租，是小鱼干。"),
                ProjectHighlight("每集看点", "一人一猫的爆笑日常，每集一道深夜料理，和一点点被生活治愈的瞬间。"),
            ),
            reelLines = listOf("我的室友，好像不是人。", "准确说，是一只橘猫。", "房租可以用小鱼干抵吗？"),
            tiers = listOf(
                t(
                    "t_cat_1", "猫粮股东票", 19, null, 356,
                    "用一份猫粮的钱，入股这场合租生活。",
                    "众筹成功后 45 天内",
                    perks = listOf("全季 12 集抢先看", "橘猫「陈橘」表情包 12 枚"),
                ),
                t(
                    "t_cat_2", "云养猫票", 49, 800, 432,
                    "从此你也是有猫的人了。",
                    "众筹成功后 60 天内", popular = true,
                    perks = listOf("全季抢先看", "动态壁纸 4 张", "片尾「云铲屎官」感谢名单"),
                ),
                t(
                    "t_cat_3", "深夜食堂票", 89, 260, 171,
                    "猫室友的深夜菜单，也给你留一份。",
                    "众筹成功后 75 天内",
                    perks = listOf("包含 ¥49 档全部回报", "《陈橘的深夜食谱》电子小册子", "第 1 集导演音轨"),
                ),
                t(
                    "t_cat_4", "联合喂猫人", 299, 50, 28,
                    "把名字写进猫粮袋……不是，片尾名单。",
                    "众筹成功后 40 天内",
                    perks = listOf("包含 ¥89 档全部回报", "片尾「联合喂猫人」署名", "线上看片会", "橘猫毛绒挂件"),
                ),
            ),
            milestones = listOf(
                m("m_cat_1", "剧本与分集完成", "12 集短剧剧本完成，每集配一道深夜料理。", -8, true),
                m("m_cat_2", "角色设定与表情库", "程程、陈橘和公寓场景的视觉开发。", 6),
                m("m_cat_3", "先导片与主题曲", "完成首支 45 秒先导片及主题曲 Demo。", 32),
                m("m_cat_4", "全季正片制作", "逐集完成画面、配音、料理特写与配乐。", 62),
                m("m_cat_5", "上线与回报发放", "全季上线，按档位陆续发放回报。", 94),
            ),
            updates = listOf(
                u(
                    "u_cat_1", "一只猫的选角会议",
                    "我们面了 14 只橘猫，最后选中的那只在试镜时睡着了，还打了一个很响的呼噜。导演说：就是它了。\n\n陈橘的配音试了三种版本，最后决定用“欠欠的但很温柔”的声线。",
                    2, 412, true,
                ),
                u(
                    "u_cat_2", "我们给猫室友画了 18 套表情",
                    "从“假装听不懂”到“偷吃被抓”，每一套都来自真实养猫人的投稿。欢迎在评论区继续投喂你家主子的名场面。",
                    7, 289,
                ),
            ),
            comments = listOf(
                c("cm_cat_1", "年糕的铲屎官", "#D28A4A", "什么时候能让我家猫也来客串一下？已支持云养猫票！", 1, true),
                c("cm_cat_2", "不想上班", "#7A8D9B", "太真实了，我室友也只会吃不会做饭。", 3, false),
                c("cm_cat_3", "小橘同学", "#CB7B48", "求陈橘的食谱出实体书！", 5, true),
            ),
            backers = listOf(
                b("b_cat_1", "年糕的铲屎官", "#D28A4A", "云养猫票", 49, 1),
                b("b_cat_2", "不想上班", "#7A8D9B", "猫粮股东票", 19, 3),
                b("b_cat_3", "小橘同学", "#CB7B48", "深夜食堂票", 89, 5),
                b("b_cat_4", "匿名支持者", "#857C70", "联合喂猫人", 299, 6, true),
            ),
        )

        val heart = Project(
            id = "p_heart",
            slug = "ji-xie-xin-tiao",
            title = "机械心跳",
            tagline = "当仿生人开始做梦，谁在替他们删除记忆？",
            genre = "赛博悬疑",
            genres = listOf("赛博", "悬疑", "科幻"),
            synopsis = "2049 年，仿生人已经学会拥有情绪，却仍被禁止做梦。\n\n记忆清道夫陆沉在一次例行删除任务中，发现目标仿生人胸腔里装着一颗不属于任何型号的机械心脏——它正在记录每一次“被删除的梦”。\n\n八集赛博悬疑。当机器开始梦见人类，谁才是真正需要被修复的那一个？",
            cover = "cyber-heart",
            accent = "#FF4D9D",
            status = ProjectStatus.CROWDFUNDING,
            goal = 220000,
            raised = 75600,
            supporters = 612,
            startAt = ago(7),
            endAt = after(26),
            createdAt = ago(8),
            episodeCount = 8,
            deliveredEpisodes = 0,
            duration = "10–12 分钟 / 集",
            rating = null,
            tools = listOf("Unreal Engine", "Midjourney", "Runway", "ElevenLabs"),
            creatorId = "c_qi",
            creatorNote = "我们想用 AI 做出一种冷的质感，再在冷的正中间放一颗滚烫的心。机械不是背景，它是这个时代的镜子。",
            highlights = listOf(
                ProjectHighlight("世界观", "2049 年，记忆可以像文件一样被删除。城市越亮，被清空的人越多。"),
                ProjectHighlight("核心冲突", "仿生人开始做梦，而删除它们的，正是曾经创造它们的人。"),
                ProjectHighlight("视觉风格", "冷调赛博城市 × 高饱和霓虹，全片 8 集，每集 10–12 分钟。"),
            ),
            reelLines = listOf("它说，它昨晚做了一个梦。", "可仿生人，是不该做梦的。", "如果心跳是程序，那疼痛是什么？"),
            tiers = listOf(
                t(
                    "t_heart_1", "接入许可", 49, null, 318,
                    "获得进入 2049 年的第一张通行证。",
                    "众筹成功后 60 天内",
                    perks = listOf("全季 8 集高清成片抢先看", "数字概念海报"),
                ),
                t(
                    "t_heart_2", "记忆备份", 89, 500, 204,
                    "把不该被删除的画面留下来。",
                    "众筹成功后 75 天内", popular = true,
                    perks = listOf("全季高清成片抢先看", "动态壁纸 4 张", "幕后概念设定集", "片尾致谢"),
                ),
                t(
                    "t_heart_3", "拆解者", 169, 180, 78,
                    "拆开机械心脏，看见它的每一道线路。",
                    "众筹成功后 90 天内",
                    perks = listOf("包含 ¥89 档全部回报", "限定金属徽章", "机械心脏 3D 模型壁纸", "导演解说音轨"),
                ),
                t(
                    "t_heart_4", "董事会席位", 699, 30, 12,
                    "成为这场记忆实验的联合发起人。",
                    "众筹成功后 50 天内",
                    perks = listOf("包含 ¥169 档全部回报", "片尾联合出品人署名", "线下提前点映（差旅自理）", "1:6 机械心脏模型"),
                ),
            ),
            milestones = listOf(
                m("m_heart_1", "剧本与世界观完成", "八集悬疑结构定稿，建立 2049 年记忆管理局设定。", -10, true),
                m("m_heart_2", "视觉开发与机械设定", "仿生人、机械心脏与城市霓虹视觉系统设计。", 9),
                m("m_heart_3", "先导片制作", "完成 60 秒先导片，公布机械心脏动态模型。", 30),
                m("m_heart_4", "全季正片制作", "逐集完成分镜、生成、配音与声音设计。", 74),
                m("m_heart_5", "上线与回报发放", "全季上线，按档位陆续交付回报。", 126),
            ),
            updates = listOf(
                u(
                    "u_heart_1", "机械心脏的第一版动态测试",
                    "它每一次收缩，都会让周围的管线亮一下。我们想让它看起来既精密，又会疼。这周终于调到了满意的节奏：每分钟 72 次，刚好是安静时的心跳。",
                    1, 167, true,
                ),
                u(
                    "u_heart_2", "为什么是「梦」？",
                    "梦是没法被完全删除的东西。它会换一种方式回来，变成一段杂音、一次短路、一个不该出现的画面。这就是故事的起点。",
                    6, 128,
                ),
            ),
            comments = listOf(
                c("cm_heart_1", "电路板上的猫", "#5E9CA4", "机械心脏的设定太戳我了，已支持拆解者！", 1, true),
                c("cm_heart_2", "R-7", "#9275B6", "难得看到赛博题材不滥用霓虹，期待正片。", 3, false),
                c("cm_heart_3", "失重鱼", "#C47782", "希望配乐也冷一点，祝众筹顺利。", 4, true),
            ),
            backers = listOf(
                b("b_heart_1", "电路板上的猫", "#5E9CA4", "拆解者", 169, 1),
                b("b_heart_2", "R-7", "#9275B6", "接入许可", 49, 3),
                b("b_heart_3", "失重鱼", "#C47782", "记忆备份", 89, 4),
                b("b_heart_4", "夜班观察员", "#6A7E8E", "董事会席位", 699, 5),
            ),
        )

        val midnight = Project(
            id = "p_midnight",
            slug = "ling-dian-lai-xin",
            title = "零点来信",
            tagline = "每天零点，我都会收到一封来自明天的信。",
            genre = "都市奇谈",
            genres = listOf("都市", "奇谈", "温情"),
            synopsis = "每天晚上零点整，旧公寓 404 室的信箱都会吐出一封盖着明日邮戳的信。\n\n信里写的，是别人明天会经历的事。失业的插画师林见夏试着按信里的提示改变了一件事，却发现第二天醒来，信上的内容也跟着变了。\n\n八集都市奇谈。一个关于“提前知道”的故事，也是一个关于“来不及说出口”的故事。",
            cover = "midnight-letter",
            accent = "#FF8A4C",
            status = ProjectStatus.CROWDFUNDING,
            goal = 100000,
            raised = 46820,
            supporters = 531,
            startAt = ago(9),
            endAt = after(16),
            createdAt = ago(10),
            episodeCount = 8,
            deliveredEpisodes = 0,
            duration = "7–9 分钟 / 集",
            rating = null,
            tools = listOf("Midjourney", "可灵 AI", "ElevenLabs", "Suno"),
            creatorId = "me",
            creatorNote = "我在广告公司写了六年文案，写过很多别人的故事，却一直没敢动笔写自己的。去年搬家时，我在旧书里翻出一封没寄出的信——于是有了《零点来信》。如果它也让你想起某个想说却没说的人，欢迎和我们一起把它拍出来。",
            highlights = listOf(
                ProjectHighlight("故事缘起", "如果你能在零点收到一封来自明天的信，你会不会试着改变什么？"),
                ProjectHighlight("核心设定", "每晚零点，旧公寓 404 室的信箱都会吐出一封盖着明日邮戳的信，写着别人明天会经历的事。"),
                ProjectHighlight("情感内核", "我们想拍的不是“预知未来”，而是一个普通人如何鼓起勇气，去回应那些来不及说出口的话。"),
            ),
            reelLines = listOf("零点整，信箱里多了一封信。", "邮戳是明天，寄信人却是我自己。", "如果可以提醒昨天的你，你会写下什么？"),
            tiers = listOf(
                t(
                    "t_mid_1", "深夜读者票", 29, 600, 302,
                    "全季抢先看，和我们一起等零点。",
                    "众筹成功后 60 天内",
                    perks = listOf("全季 8 集高清成片抢先看", "电子感谢信"),
                ),
                t(
                    "t_mid_2", "提前收信人", 59, 500, 166,
                    "把那些没寄出的信，做成可以收藏的电子明信片。",
                    "众筹成功后 75 天内", popular = true,
                    perks = listOf("包含 ¥29 档全部回报", "《零点来信》动态壁纸 6 张", "片尾感谢名单"),
                ),
                t(
                    "t_mid_3", "故事共写人", 119, 150, 43,
                    "你的一段真实经历，有机会成为下一封信的灵感。",
                    "众筹成功后 85 天内",
                    perks = listOf("包含 ¥59 档全部回报", "参与「下一封信」征集并署名", "导演语音信 + 电子设定集"),
                ),
                t(
                    "t_mid_4", "首映同行者", 399, 30, 10,
                    "和主创一起，在零点点亮首映的屏幕。",
                    "众筹成功后 50 天内",
                    perks = listOf("包含 ¥119 档全部回报", "片尾「联合发起人」署名", "线上首映会 & 主创答疑", "限量实体来信礼盒"),
                ),
            ),
            milestones = listOf(
                m("m_mid_1", "剧本与分集大纲完成", "八集分集大纲、主要人物小传与结尾定稿。", -7, true),
                m("m_mid_2", "视觉设定与角色小样", "林见夏、旧公寓 404 室与信中世界的视觉开发。", 4),
                m("m_mid_3", "先导片制作", "完成 50 秒概念先导片，解锁第一封动态来信。", 20),
                m("m_mid_4", "全季正片制作", "逐集完成分镜、生成、配音与原创配乐。", 63),
                m("m_mid_5", "全季上线与回报交付", "全季上线，按档位陆续交付回报。", 105),
            ),
            updates = listOf(
                u(
                    "u_mid_1", "《零点来信》角色小样：先把“她”画出来",
                    "林见夏改了很多版：一开始太精致，后来太可怜。最后我们保留了她没睡好的黑眼圈、总也扣不齐的衬衫，和一个在深夜仍然发亮的眼神。\n\n这是我想象中那个会认真读完每一封信的人。你觉得呢？",
                    1, 96, true,
                ),
                u(
                    "u_mid_2", "第一封来信，写给你",
                    "两年前，我在旧书里翻到一封没寄出的信。信里只有一句话：“今天很想告诉你，但我没有。”\n\n后来我一直在想，如果有一封信能提前一天到，我们会不会更勇敢一点？于是有了《零点来信》。",
                    8, 142,
                ),
            ),
            comments = listOf(
                c("cm_mid_1", "夜航船", "#5E7893", "“提前一天知道”这个设定太妙了，期待后面怎么展开。", 1, true),
                c("cm_mid_2", "橙子汽水", "#D2844D", "角色小样好有生活感，支持了提前收信人档。", 2, true),
                c("cm_mid_3", "小鹿", "#8D7FB0", "看完更新突然想起一封没寄出去的信。祝项目顺利！", 4, false),
            ),
            backers = listOf(
                b("b_mid_1", "夜航船", "#5E7893", "提前收信人", 59, 1),
                b("b_mid_2", "橙子汽水", "#D2844D", "故事共写人", 119, 2),
                b("b_mid_3", "小鹿", "#8D7FB0", "深夜读者票", 29, 4),
                b("b_mid_4", "匿名支持者", "#857C70", "首映同行者", 399, 6, true),
            ),
        )

        val summer = Project(
            id = "p_summer",
            slug = "xia-ri-hui-sheng",
            title = "夏日回声",
            tagline = "那年夏天没有说出口的话，被海风送回来了。",
            genre = "青春奇幻",
            genres = listOf("青春", "奇幻", "治愈"),
            synopsis = "高一那年夏天，林晚在海边捡到一盘没有标签的磁带。按下播放键，里面传出的竟是两年后自己的声音。\n\n磁带告诉她：在台风来的那天，去码头等一个叫江屿的转学生。\n\n八集青春奇幻短剧，关于没说出口的喜欢、没有告别的离开，以及被海风送回来的那些话。",
            cover = "summer-sea",
            accent = "#2E88D1",
            status = ProjectStatus.PRODUCTION,
            goal = 150000,
            raised = 163200,
            supporters = 2210,
            startAt = ago(58),
            endAt = ago(10),
            createdAt = ago(60),
            episodeCount = 8,
            deliveredEpisodes = 3,
            duration = "8 分钟 / 集",
            rating = null,
            tools = listOf("Midjourney", "可灵 AI", "Suno"),
            creatorId = "c_bei",
            creatorNote = "每个人的青春里都有一盘没听完的磁带。前 3 集已经上线，后 5 集我们正在加紧制作。谢谢你们把那个夏天留了下来。",
            highlights = listOf(
                ProjectHighlight("故事缘起", "高一那年夏天，林晚在海边捡到一盘来自两年后的磁带。"),
                ProjectHighlight("奇幻设定", "磁带只能倒带一次。每用一次，就会忘掉一段和它有关的记忆。"),
                ProjectHighlight("青春群像", "没说出口的喜欢、没有告别的离开，以及被海风送回来的那些话。"),
            ),
            reelLines = listOf("林晚，如果你听到这段话——", "别去码头。", "可我还是去了。"),
            tiers = listOf(
                t(
                    "t_sum_1", "那年夏天", 29, 1000, 921,
                    "全季抢先看，回到蝉鸣开始的地方。",
                    "全季上线后 15 天内",
                    perks = listOf("全季 8 集抢先看", "电子纪念票根"),
                ),
                t(
                    "t_sum_2", "潮汐磁带", 59, 1000, 764,
                    "把海风的声音，装进口袋。",
                    "全季上线后 15 天内", popular = true,
                    perks = listOf("全季抢先看", "原声带数字专辑", "动态壁纸 4 张", "片尾感谢名单"),
                ),
                t(
                    "t_sum_3", "海风收藏家", 139, 280, 226,
                    "收藏一整个夏天的潮湿与明亮。",
                    "全季上线后 21 天内",
                    perks = listOf("包含 ¥59 档全部回报", "「夏日回声」原声磁带造型 U 盘", "分镜手账电子版", "导演语音信"),
                ),
                t(
                    "t_sum_4", "联合出品人", 499, 50, 39,
                    "在海边留下你的名字。",
                    "全季上线后 7 天内",
                    perks = listOf("包含 ¥139 档全部回报", "片尾联合出品人署名", "线上庆功会", "实体纪念画册"),
                ),
            ),
            milestones = listOf(
                m("m_sum_1", "剧本与分镜完成", "八集剧本与全季分镜设计定稿。", -40, true),
                m("m_sum_2", "众筹目标达成", "2210 位同行者一起，让夏天得以开机。", -25, true),
                m("m_sum_3", "前 3 集上线", "第 1–3 集完成制作并上线。", -2, true),
                m("m_sum_4", "后 5 集制作", "正在完成第 4–8 集的画面、配音与混音。", 26),
                m("m_sum_5", "全季交付与回报发放", "第 8 集上线，开始发放各档位回报。", 58),
            ),
            updates = listOf(
                u(
                    "u_sum_1", "第 3 集上线：有些话，海风替我们说了",
                    "第三集《倒带》已经上线。这一集里，林晚第一次用了倒带的机会，也第一次发现：有些记忆被抹掉之后，心里还是会留下一个形状。\n\n后 5 集正在制作中，预计按计划在两个月内全部见面。",
                    2, 387, true,
                ),
                u(
                    "u_sum_2", "第 2 集上线：蝉鸣开始的地方",
                    "第 2 集《潮汐》上线。这一集新增了码头和旧唱片店两个场景，配乐里那首没歌词的哼唱，是作曲同学在阳台上录的。",
                    9, 301,
                ),
                u(
                    "u_sum_3", "第 1 集上线：蝉鸣开始的地方",
                    "第 1 集正式上线。谢谢 2210 位同行者，是你们让这个夏天真的发生了。",
                    16, 452,
                ),
            ),
            comments = listOf(
                c("cm_sum_1", "汽水味的晚风", "#4F91BC", "第三集看哭了，倒带的代价居然是忘记……太会写了。", 1, true),
                c("cm_sum_2", "十七岁", "#D28B5B", "海边那段配乐一响直接回到高中。", 3, true),
                c("cm_sum_3", "知夏", "#6A9C80", "求快点更新第 4 集！", 4, false),
            ),
            backers = listOf(
                b("b_sum_1", "汽水味的晚风", "#4F91BC", "潮汐磁带", 59, 1),
                b("b_sum_2", "十七岁", "#D28B5B", "海风收藏家", 139, 3),
                b("b_sum_3", "知夏", "#6A9C80", "那年夏天", 29, 4),
            ),
        )

        val inn = Project(
            id = "p_inn",
            slug = "shan-hai-xiao-guan",
            title = "山海小馆",
            tagline = "在城市的尽头，有一家只在雨天开门的小馆。",
            genre = "国风治愈",
            genres = listOf("国风", "治愈", "美食"),
            synopsis = "城市尽头有一家只在雨天开门的小馆。\n\n老板娘阿禾用山间的露水煮茶，用海里的月光熬汤。每一位冒雨而来的客人，都带着一个没讲完的故事；而每一道菜，都是一种被遗忘的味道。\n\n十集国风治愈短剧。雨天请进，吃完再走。",
            cover = "mountain-inn",
            accent = "#7DA074",
            status = ProjectStatus.PRODUCTION,
            goal = 95000,
            raised = 99240,
            supporters = 1384,
            startAt = ago(50),
            endAt = ago(5),
            createdAt = ago(52),
            episodeCount = 10,
            deliveredEpisodes = 4,
            duration = "6–8 分钟 / 集",
            rating = null,
            tools = listOf("Midjourney", "可灵 AI", "Suno"),
            creatorId = "c_lu",
            creatorNote = "我画画之前在后厨帮过三年工。我知道一碗热汤能把人从多远的疲惫里拉回来。所以我想做一间小馆，让每个累的人都能坐一会儿。",
            highlights = listOf(
                ProjectHighlight("世界观", "城市尽头、群山之间，有一家只在雨天开门的小馆。"),
                ProjectHighlight("小馆规矩", "不问来处，不问归途；只收一个故事，或一句真话。"),
                ProjectHighlight("每一集", "一道菜，一位客人，一场被热汤融化的心事。"),
            ),
            reelLines = listOf("下雨了，进来坐坐吧。", "这里的菜，只做给有心事的人。", "吃完这碗，再慢慢下山。"),
            tiers = listOf(
                t(
                    "t_inn_1", "一碗热汤", 19, null, 562,
                    "请自己喝一碗热汤。",
                    "全季上线后 15 天内",
                    perks = listOf("全季 10 集抢先看", "《山海小馆》电子菜单"),
                ),
                t(
                    "t_inn_2", "雨天常客", 49, 700, 528,
                    "给自己在小馆留一个常坐的位置。",
                    "全季上线后 20 天内", popular = true,
                    perks = listOf("全季抢先看", "动态壁纸 4 张", "片尾感谢名单"),
                ),
                t(
                    "t_inn_3", "山海食客", 109, 240, 209,
                    "把山与海的味道带回家。",
                    "全季上线后 30 天内",
                    perks = listOf("包含 ¥49 档全部回报", "《小馆菜谱》实体手账", "美食插画明信片 5 张", "导演语音信"),
                ),
                t(
                    "t_inn_4", "小馆合伙人", 399, 60, 45,
                    "在小馆的墙上，留下你的名字。",
                    "全季上线后 15 天内",
                    perks = listOf("包含 ¥109 档全部回报", "片尾「小馆合伙人」署名", "线上看片会", "限定陶瓷杯"),
                ),
            ),
            milestones = listOf(
                m("m_inn_1", "剧本与菜谱完成", "十集故事、十道菜与各自的情感线索定稿。", -32, true),
                m("m_inn_2", "角色与场景设定完成", "阿禾、小馆与山海秘境场景设计完成。", -20, true),
                m("m_inn_3", "众筹目标达成", "1384 位食客共同把小馆的灯点亮。", -14, true),
                m("m_inn_4", "前 4 集上线", "第 1–4 集制作完成并上线。", -2, true),
                m("m_inn_5", "后 6 集制作", "正在完成第 5–10 集的画面、配音与配乐。", 22),
                m("m_inn_6", "全季交付与回报发放", "第 10 集上线，开始发放回报。", 56),
            ),
            updates = listOf(
                u(
                    "u_inn_1", "第 4 集上线：一碗会发光的馄饨",
                    "第 4 集《归途》上线。这一集的菜是荠菜鲜肉馄饨，客人是一位忘了自己家在哪里的老人。\n\n我们想用这道最家常的味道，讲一个关于“回去”的故事。",
                    2, 296, true,
                ),
                u(
                    "u_inn_2", "小馆的菜单更新了",
                    "后 6 集的菜单定了：雨水茶、山海面、桂花藕、月光羹……每一道菜都在画面里有一个专属镜头。"
                    + "厨房组已经在测试下一集的汤色了。",
                    8, 224,
                ),
                u(
                    "u_inn_3", "第 1 集上线：雨天请进",
                    "第 1 集《雨天请进》上线。谢谢最初点亮这间小馆的每一位。",
                    20, 358,
                ),
            ),
            comments = listOf(
                c("cm_inn_1", "青菜豆腐", "#719875", "边看边饿，第四集的馄饨看起来太好吃了。", 1, true),
                c("cm_inn_2", "山泉", "#59898D", "画风好温柔，像小时候外婆家的厨房。", 2, true),
                c("cm_inn_3", "阿梨", "#C89B5D", "求菜谱手账早点发货！", 5, false),
            ),
            backers = listOf(
                b("b_inn_1", "青菜豆腐", "#719875", "山海食客", 109, 1),
                b("b_inn_2", "山泉", "#59898D", "雨天常客", 49, 2),
                b("b_inn_3", "阿梨", "#C89B5D", "一碗热汤", 19, 5),
                b("b_inn_4", "小满食堂", "#B88755", "小馆合伙人", 399, 7),
            ),
        )

        val moon = Project(
            id = "p_moon",
            slug = "zhi-yue-liang",
            title = "纸月亮",
            tagline = "奶奶说，只要把月亮折好，想念的人就能找到回家的路。",
            genre = "奇幻亲情",
            genres = listOf("奇幻", "亲情", "治愈"),
            synopsis = "奶奶说，只要把月亮折好，想念的人就能找到回家的路。七岁的小满不信，直到她在阁楼里找到一张会发光的旧糖纸。\n\n那天夜里，纸月亮从窗台升起，带着她穿过屋顶、云层和一条由纸鹤搭成的河，去见那个还没来得及好好告别的人。\n\n六集，一个关于告别与记住的温柔童话。",
            cover = "paper-moon",
            accent = "#F3C45E",
            status = ProjectStatus.RELEASED,
            goal = 60000,
            raised = 78400,
            supporters = 1203,
            startAt = ago(185),
            endAt = ago(128),
            createdAt = ago(188),
            episodeCount = 6,
            deliveredEpisodes = 6,
            duration = "9 分钟 / 集",
            rating = 9.3,
            tools = listOf("Midjourney", "Runway", "Suno"),
            creatorId = "c_he",
            creatorNote = "《纸月亮》最初是我画给奶奶的一本小绘本。她走后，我花了很久才敢再打开。谢谢每一位支持者，让这个故事从一张纸，变成了一轮真的会发光的月亮。",
            highlights = listOf(
                ProjectHighlight("灵感", "一张旧糖纸、一轮纸月亮，和一个没来得及说再见的人。"),
                ProjectHighlight("视觉", "低多边形折纸质感 × 手绘夜空，全片 6 集。"),
                ProjectHighlight("声音", "原创摇篮曲与纸页翻动的声音采样。"),
            ),
            reelLines = listOf("奶奶说，把月亮折好，想念的人就能回家。", "于是那天夜里，纸月亮真的升起来了。", "再见很难，但我会一直记得你。"),
            tiers = listOf(
                t(
                    "t_moon_1", "月光票", 19, null, 482,
                    "收下这轮小小的纸月亮。",
                    "已全部发放",
                    perks = listOf("全季 6 集高清成片", "电子感谢卡"),
                ),
                t(
                    "t_moon_2", "折纸月亮", 49, 600, 471,
                    "把月光折进口袋里。",
                    "已全部发放", popular = true,
                    perks = listOf("全季高清成片", "原创壁纸 6 张", "片尾感谢名单"),
                ),
                t(
                    "t_moon_3", "晚安收藏家", 99, 200, 191,
                    "收藏这个关于告别的童话。",
                    "已全部发放",
                    perks = listOf("包含 ¥49 档全部回报", "《纸月亮》设定集电子版", "原创摇篮曲数字专辑", "导演语音信"),
                ),
                t(
                    "t_moon_4", "月光守护人", 299, 50, 43,
                    "让月亮照到更多的人。",
                    "已全部发放",
                    perks = listOf("包含 ¥99 档全部回报", "片尾「月光守护人」署名", "线上首映会回放", "限量折纸月亮夜灯"),
                ),
            ),
            milestones = listOf(
                m("m_moon_1", "剧本与绘本改编", "六集剧本与分镜脚本完成。", -170, true),
                m("m_moon_2", "分镜与美术完成", "折纸风格角色、场景与色彩脚本定稿。", -150, true),
                m("m_moon_3", "全季制作完成", "六集画面、配音与原创配乐制作完成。", -112, true),
                m("m_moon_4", "全季上线", "第 1–6 集全部上线。", -95, true),
                m("m_moon_5", "回报全部发放", "所有档位回报已完成发放。", -55, true),
            ),
            updates = listOf(
                u(
                    "u_moon_1", "《纸月亮》全季上线：谢谢你，让月亮回家",
                    "第 6 集上线了，纸月亮的故事到这里就讲完了。\n\n谢谢 1203 位同行者，是你们让那张旧糖纸真的飞了起来。愿每一个想念的人，都能找到回家的路。",
                    28, 612, true,
                ),
                u(
                    "u_moon_2", "一张纸，如何变成月亮",
                    "我们试了七种纸张质感，最后选了带一点毛边的手工纸。月亮上的每一道折痕，其实都是手绘的。",
                    45, 388,
                ),
                u(
                    "u_moon_3", "配音完成，我们哭了三次",
                    "小满的声音找到了，奶奶的声音也找到了。录音棚里安静了很久。谢谢每一位等待的人。",
                    62, 341,
                ),
            ),
            comments = listOf(
                c("cm_moon_1", "晚风", "#7B85AE", "看完了，最后一集哭得停不下来。谢谢你们拍了这个故事。", 20, true),
                c("cm_moon_2", "橘子糖", "#D18A52", "纸鹤飞过的那一段美到失语。", 25, true),
                c("cm_moon_3", "北北", "#728E8D", "已二刷，配乐也好好听。", 27, false),
            ),
            backers = listOf(
                b("b_moon_1", "晚风", "#7B85AE", "折纸月亮", 49, 20),
                b("b_moon_2", "橘子糖", "#D18A52", "晚安收藏家", 99, 25),
                b("b_moon_3", "北北", "#728E8D", "月光票", 19, 27),
            ),
        )

        val user = UserProfile(
            id = "me",
            name = "林小满",
            handle = "@小满放映室",
            bio = "喜欢都市奇谈，也相信深夜发出的信总会有人收到。前广告文案，现全职造梦。",
            avatarColor = "#F25A36",
            joinedAt = ago(230),
        )

        return AppData(
            user = user,
            creators = creators,
            projects = listOf(fog, sunset, cat, heart, midnight, summer, inn, moon),
            orders = emptyList(),
            favorites = emptyList(),
        )
    }

    /**
     * A fresh, isolated account snapshot for a newly registered phone number.
     * The eight catalogue projects stay visible, but the seed demo creator is
     * moved to its own id so the new user does not inherit 《零点来信》 as their
     * own work. Orders, favorites and the new creator's project list start empty.
     */
    fun seedForNewUser(
        name: String,
        avatarColor: String,
        now: Long = System.currentTimeMillis(),
    ): AppData {
        val base = seed(now)
        val cleanName = name.trim().ifBlank { "新创作者" }
        val handle = "@" + cleanName.take(16)
        val originalDemoCreator = base.creators.firstOrNull { it.id == "me" }
        val demoCreator = originalDemoCreator?.copy(id = "c_demo")
        val newCreator = Creator(
            id = "me",
            name = cleanName,
            handle = handle,
            studio = "${cleanName.take(10)}的工作室",
            bio = "",
            avatarColor = avatarColor,
            verified = false,
            followers = 0,
            completedCount = 0,
            specialty = "新晋创作者",
        )
        val reassignedProjects = base.projects.map { project ->
            if (project.creatorId == "me") project.copy(creatorId = "c_demo") else project
        }
        val creators = base.creators.filter { it.id != "me" } +
            listOfNotNull(demoCreator, newCreator)
        val user = UserProfile(
            id = "me",
            name = cleanName,
            handle = handle,
            bio = "",
            avatarColor = avatarColor,
            joinedAt = now,
        )
        return base.copy(
            user = user,
            creators = creators,
            projects = reassignedProjects,
            orders = emptyList(),
            favorites = emptyList(),
        )
    }
}
