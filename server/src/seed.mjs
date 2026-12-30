import path from 'node:path';
import { pathToFileURL } from 'node:url';
import { DEFAULT_ANNOUNCEMENT } from './constants.mjs';
import { loadConfig } from './config.mjs';
import { openDatabase, withTransaction } from './db.mjs';
import { nowIso } from './security.mjs';

const DAY = 24 * 60 * 60 * 1000;

/**
 * Demo-only seed. It deliberately refuses non-empty databases and production
 * environments. It does not create an admin: the admin is bootstrapped through
 * ADMIN_PHONE + real OTP verification.
 */
export function seedDemo(db, { now = nowIso } = {}) {
  const at = now();
  const usersCount = Number(db.prepare('SELECT COUNT(*) AS count FROM users').get().count);
  const projectsCount = Number(db.prepare('SELECT COUNT(*) AS count FROM projects').get().count);
  if (usersCount > 0 || projectsCount > 0) {
    return { seeded: false, reason: 'database_not_empty' };
  }

  const future = (days) => new Date(Date.parse(at) + days * DAY).toISOString();
  const update = {
    id: 'upd_seed_fog_1',
    title: '先导片分镜完成',
    content: '第一支先导片的分镜已经定稿，配音与声音设计同步启动。',
    createdAt: at,
    likes: 0,
    pinned: true,
  };

  withTransaction(db, () => {
    const insertUser = db.prepare(
      `INSERT INTO users
        (id, phone, nickname, handle, avatar_color, bio, role, status,
         phone_verified_at, profile_completed, created_at, updated_at)
       VALUES (?, ?, ?, ?, ?, ?, 'user', 'active', ?, 1, ?, ?)`,
    );
    insertUser.run(
      'usr_seed_xiaoman',
      '13900001001',
      '小满放映室',
      '@xiaoman_demo',
      '#F25A36',
      '在长安的雾里，讲一个关于旧信与选择的故事。',
      at,
      at,
      at,
    );
    insertUser.run(
      'usr_seed_zhiyue',
      '13900001002',
      '纸月工作室',
      '@zhiyue_demo',
      '#4A78C2',
      '用纸做的月亮，也照亮回家的路。',
      at,
      at,
      at,
    );
    const insertProfile = db.prepare(
      `INSERT INTO creator_profiles
        (user_id, studio, specialty, verified, followers_count, completed_count, updated_at)
       VALUES (?, ?, ?, ?, 0, 0, ?)`,
    );
    insertProfile.run('usr_seed_xiaoman', '小满放映室', '古风悬疑', 1, at);
    insertProfile.run('usr_seed_zhiyue', '纸月工作室', '奇幻亲情', 1, at);

    const insertProject = db.prepare(
      `INSERT INTO projects
        (id, slug, creator_id, title, tagline, synopsis, genre, genres_json, cover,
         goal, raised, supporters, end_at, status, review_status, review_note,
         episode_count, duration, tools_json, creator_note, highlights_json,
         milestones_json, updates_json, created_at, updated_at, published_at)
       VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 0, 0, ?, ?, 'approved', NULL,
               ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)`,
    );
    insertProject.run(
      'prj_seed_fog',
      'wu-yin-chang-an',
      'usr_seed_xiaoman',
      '雾隐长安',
      '长安雾起，一封旧信等你拆封',
      '一封无人认领的旧信，把三位素不相识的年轻人牵进长安城最深的雾里。他们循着信里的线索，一边寻找失落的落款，一边重新决定自己要走向哪里。',
      '古风悬疑',
      JSON.stringify(['古风悬疑', '志怪']),
      'fog-changan',
      50000,
      future(21),
      'crowdfunding',
      8,
      '5–7 分钟 / 集',
      JSON.stringify(['即梦 AI', '可灵 AI']),
      '这是一次从零开始的古风动画实验，想邀请你一起把雾中的长安做出来。',
      JSON.stringify([
        { label: '手绘质感', text: '在三维流程中保留手绘笔触。' },
        { label: '原创配乐', text: '为每一集写一首主题旋律。' },
      ]),
      JSON.stringify([
        {
          id: 'ms_seed_fog_1',
          title: '先导片上线',
          description: '完成并公开发布第一支先导片。',
          targetDate: future(10),
          done: false,
        },
        {
          id: 'ms_seed_fog_2',
          title: '第一集正片',
          description: '完成第一集的制作与上线。',
          targetDate: future(45),
          done: false,
        },
      ]),
      JSON.stringify([update]),
      new Date(Date.parse(at) - 2 * DAY).toISOString(),
      at,
      at,
    );
    insertProject.run(
      'prj_seed_paper_moon',
      'zhi-yue-liang',
      'usr_seed_zhiyue',
      '纸月亮',
      '纸做的月亮，也能照你回家',
      '女孩用作业本剪出一轮纸月亮，贴在窗上等远行的父亲回家。纸月亮在夜里亮起来，带她走过一座座由思念搭成的桥，也让她学会把告别说出口。',
      '奇幻亲情',
      JSON.stringify(['奇幻亲情', '治愈']),
      'paper-moon',
      30000,
      future(14),
      'crowdfunding',
      6,
      '8–10 分钟 / 集',
      JSON.stringify(['Midjourney', 'Suno']),
      '给所有等过家人回家的人，做一个温柔的童话。',
      JSON.stringify([{ label: '原创童话', text: '一个关于思念与告别的故事。' }]),
      JSON.stringify([
        {
          id: 'ms_seed_moon_1',
          title: '角色定稿',
          description: '完成主要角色的最终设计。',
          targetDate: future(7),
          done: false,
        },
      ]),
      JSON.stringify([]),
      new Date(Date.parse(at) - DAY).toISOString(),
      at,
      at,
    );

    const insertTier = db.prepare(
      `INSERT INTO project_tiers
        (id, project_id, title, description, price, limit_count, claimed,
         estimated_delivery, perks_json, popular, sort_order, created_at, updated_at)
       VALUES (?, ?, ?, ?, ?, ?, 0, ?, ?, ?, ?, ?, ?)`,
    );
    const tiers = [
      ['tier_seed_fog_1', 'prj_seed_fog', '雾中同行', '以早鸟价格支持第一集制作。', 39, 100, '2027-03', ['片尾鸣谢'], 0, 0],
      ['tier_seed_fog_2', 'prj_seed_fog', '长安收藏', '获得限定数字设定集与优先观看。', 99, 50, '2027-05', ['片尾鸣谢', '数字设定集'], 1, 1],
      ['tier_seed_fog_3', 'prj_seed_fog', '共同出品', '片尾联合出品署名与限定实体纪念卡。', 299, 20, '2027-07', ['联合出品署名', '实体纪念卡'], 0, 2],
      ['tier_seed_moon_1', 'prj_seed_paper_moon', '月光同行', '以早鸟价格支持纸月亮的制作。', 49, 80, '2027-02', ['片尾鸣谢'], 0, 0],
      ['tier_seed_moon_2', 'prj_seed_paper_moon', '童话收藏', '获得限定数字插画册与优先观看。', 199, 30, '2027-04', ['片尾鸣谢', '数字插画册'], 0, 1],
    ];
    for (const [id, projectId, title, description, price, limit, delivery, perks, popular, order] of tiers) {
      insertTier.run(
        id,
        projectId,
        title,
        description,
        price,
        limit,
        delivery,
        JSON.stringify(perks),
        popular,
        order,
        at,
        at,
      );
    }

    db.prepare(
      `UPDATE ops_config SET announcement = ?, featured_project_id = 'prj_seed_fog', updated_at = ?
       WHERE id = 1`,
    ).run(DEFAULT_ANNOUNCEMENT, at);
    db.prepare(
      `INSERT INTO audit_logs (id, actor_id, action, entity_type, entity_id, detail_json, created_at)
       VALUES ('aud_seed_demo', NULL, 'seed.demo', 'ops_config', '1', ?, ?)`,
    ).run(JSON.stringify({ projects: ['prj_seed_fog', 'prj_seed_paper_moon'] }), at);
  });

  return {
    seeded: true,
    creators: [
      { id: 'usr_seed_xiaoman', phone: '13900001001', nickname: '小满放映室' },
      { id: 'usr_seed_zhiyue', phone: '13900001002', nickname: '纸月工作室' },
    ],
    projects: [
      { id: 'prj_seed_fog', slug: 'wu-yin-chang-an', title: '雾隐长安' },
      { id: 'prj_seed_paper_moon', slug: 'zhi-yue-liang', title: '纸月亮' },
    ],
  };
}

const isMain =
  Boolean(process.argv[1]) &&
  import.meta.url === pathToFileURL(path.resolve(process.argv[1])).href;

if (isMain) {
  let db;
  try {
    const config = loadConfig(process.env);
    if (config.isProduction) {
      console.error('演示种子数据禁止在 NODE_ENV=production 运行。');
      process.exitCode = 1;
    } else {
      db = openDatabase(config.databasePath);
      const result = seedDemo(db);
      if (result.seeded) {
        console.log('已写入演示创作者与项目（未创建管理员）：');
        for (const creator of result.creators) {
          console.log(`  创作者 ${creator.nickname} / ${creator.phone}`);
        }
        for (const project of result.projects) {
          console.log(`  项目 ${project.title} / ${project.slug}`);
        }
        console.log('开发环境登录使用非生产 mock 短信 provider；管理员请通过 ADMIN_PHONE + OTP 引导，不会由种子脚本创建。');
      } else {
        console.log('数据库已有用户或项目，跳过演示种子数据。');
      }
    }
  } catch (error) {
    console.error(`[gongmu:seed] ${error && error.message ? error.message : error}`);
    process.exitCode = 1;
  } finally {
    if (db) db.close();
  }
}
