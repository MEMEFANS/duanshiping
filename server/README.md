# 共幕 Gongmu 后端（REST API Foundation）

这是共幕 App 的服务端基础：零 npm 依赖、纯 ESM、Node.js 24 内置 `node:http` / `node:sqlite` / `node:test`。它把原本仅存在于 Android `SharedPreferences` 的演示逻辑升级为可部署的账号、项目审核、众筹支持、互动、通知、举报与运营后台。

> **范围与实话**
>
> - 本目录是唯一改动范围；Android 端仍使用本地存储，**尚未接入这些 API**。
> - 测试不会访问真实短信、支付、抖音、推送或 AI 网络；所有外部调用在测试里被 mock 或注入的假 `fetch` 替换。
> - 代码中有明确的 provider 边界，但**真正可对外使用的只有开发 SMS mock、通用 HTTP 短信桥接代码、支付 sandbox 和本地关键词审核**。微信/支付宝、厂商推送、外部审核、AI 均没有真实适配器；不能把配置项当作已上线能力。
> - 本文不是法律意见。上线前请自行完成隐私政策、用户协议、内容合规、支付与数据合规评估。

## 1. 快速开始

要求 Node.js **>= 24**，不需要也不应运行 `npm install`。

```powershell
cd server
Copy-Item .env.example .env
# 编辑 .env：至少设置 APP_SECRET；本地想体验管理员时再设置 ADMIN_PHONE

# 指定本机自带 Node（本次交付验证使用）
& 'C:\Users\cy020\.dsh\dsh-runtimes\dsh-primary-runtime\dependencies\node\bin\node.exe' src/server.mjs

# 或 PATH 中已有 Node 24 时
node src/server.mjs
npm start
```

默认地址 `http://127.0.0.1:3000`。启动时自动创建 SQLite 文件和目录、执行幂等迁移、写入默认 `ops_config`。

```powershell
# 运行全部测试（当前 Windows：52 项，50 pass / 2 个仅 POSIX 的跳过 / 0 fail）
& 'C:\Users\cy020\.dsh\dsh-runtimes\dsh-primary-runtime\dependencies\node\bin\node.exe' --test

# 写入演示数据（仅非生产、仅空数据库）
& 'C:\Users\cy020\.dsh\dsh-runtimes\dsh-primary-runtime\dependencies\node\bin\node.exe' src/seed.mjs
```

健康检查：`GET /healthz`、`GET /api/v1/health`。

### 本地管理员引导

1. 在 `.env` 设置 `ADMIN_PHONE=<你的11位大陆手机号>`（生产环境必填）。
2. `POST /api/v1/auth/otp/request {"phone":"..."}`。开发/测试且 `SMS_PROVIDER=mock` 时响应带 `devCode: "123456"`，不会发真实短信。
3. `POST /api/v1/auth/otp/verify {"phone":"...","code":"123456"}`。**只有验证成功**后，该手机号用户才会被设为 `admin`，并直接完成资料。
4. 用返回的 `token` 调用 `GET /api/v1/admin/overview`。

种子脚本不会创建管理员；普通用户永远不能通过请求字段修改 `role`。

## 管理控制台（Admin Web Console）

启动服务器后打开 `http://127.0.0.1:3000/admin`（`/admin/` 同样可用）。这是同源、零外部依赖的响应式单页管理控制台，静态文件位于 `server/admin/`：

- `index.html`、`admin.css`、`admin.js`、`favicon.svg`；无内联 `<script>` / `<style>` / `on*` 事件属性，无外部 CDN、字体或网络资源。
- `GET /admin`、`/admin/`、`/admin/index.html` 返回页面；`GET /admin/admin.css`、`/admin/admin.js`、`/admin/favicon.svg` 返回静态资源。它们不是 API envelope 接口。
- 控制台路由使用同源 CSP：`default-src 'self'; script-src 'self'; style-src 'self'; img-src 'self' data:; connect-src 'self'; font-src 'self'; base-uri 'none'; object-src 'none'; frame-ancestors 'none'; form-action 'self'`；其余 API 继续使用 `default-src 'none'; frame-ancestors 'none'`。

**登录流程（无前端口令、无绕过）**

1. 页面先调用公开但只返回布尔值的 `GET /api/v1/auth/admin-status`。若 `ADMIN_PHONE` 未设置，登录页显示配置引导，不会暴露任何手机号。
2. 输入管理员手机号 → 现有 `POST /api/v1/auth/otp/request`。只有在非生产 mock 服务器确实返回 `devCode` 时，页面才显示“开发环境 mock 验证码”提示；生产环境不会返回或显示该提示。
3. 输入 6 位验证码 → `POST /api/v1/auth/otp/verify`。若账号 `role !== 'admin'`，页面明确显示“无管理员权限”，丢弃 token 并尽力调用 `POST /api/v1/auth/logout` 撤销该非管理员会话，不加载任何后台数据。
4. 管理员 token 只写入 `sessionStorage`（不写 `localStorage`）。刷新时通过 `GET /api/v1/me` 恢复并再次检查角色；任一后台请求返回 401 即清除会话、清空后台内容并回到登录页。
5. 点击“退出登录”调用 `POST /api/v1/auth/logout` 撤销当前会话并清除本地 token。引导仍是通过 `ADMIN_PHONE` 手机号的 OTP 验证完成的；控制台没有“任意手机号登录”或角色提权入口。

**已包含的页面**

- **概览**：用户、项目、订单/支持金额、评论、待处理举报、待复核内容、待办入口。
- **项目审核**：筛选待审核 / 全部 / 已通过 / 未通过 / 已下架；展示标题、创作者、目标与已筹、日期及状态；打开摘要弹窗查看简介、档位、里程碑和最近动态；对待审核项目通过/拒绝并填写可选备注；对已通过项目下架；对已下架项目恢复。
- **举报处理**：筛选待处理 / 全部 / 已处理 / 已忽略；查看原因、补充说明、举报人、项目与处理信息；标记已处理或忽略。
- **内容审核队列**：查看本地关键词命中内容；记录通过/拒绝。该操作**仅记录队列结果，不会自动发布被拦截内容**。
- **运营配置**：编辑并保存公告（≤80 字符，可清空）；从已通过审核且众筹中的项目选择精选项目或清除精选。候选会逐页读取并显示数量上限。
- **用户管理**（本次新增）：查看/搜索用户昵称、共幕号或手机号，按启用/停用筛选；可停用或重新启用普通用户。停用会立即撤销该用户全部会话；管理员账号（包括当前登录管理员）受保护，不提供账号删除或角色修改。
- **管理员审计**：分页查看审计日志、操作人、动作、对象和 JSON 详情，可切换每页条数。

每个分区都有载入中、空数据、加载失败及重试状态；操作失败用服务器 envelope 的 `error.message` 反馈。所有用户/管理员文本通过 DOM `textContent` 或文本节点写入，不使用 HTML 字符串插值。

> **安全定位（请如实告知使用者）**：这是第一版管理控制台，不是零信任后台。它只有粗粒度 `admin` 角色和服务器短信 OTP 登录，仍缺少 WebAuthn/硬件密钥等更强 MFA、双人复核（四人眼原则）、细粒度/最小权限角色、独立后台域名与 IP 允许列表/VPN、设备信任与会话异常检测。**不要直接暴露在公网**；至少置于 TLS 反向代理、访问控制/VPN/IP allowlist 后，并按风险补充 MFA、双人审批与更细的角色。控制台静态资产与 API 同源，API 的 CORS 策略不变。

## 2. 架构与目录

```text
server/
  package.json / .env.example / .gitignore / README.md / openapi.yaml
  Dockerfile / .dockerignore / docker-compose.yml   # 容器部署样例（本环境未运行 Docker）
  admin/                     # 管理控制台静态 SPA：index.html / admin.css / admin.js / favicon.svg
  data/                       # 运行时 SQLite（gitignore）
  scripts/                    # backup.mjs / restore.mjs / sqlite-tools.mjs
  src/
    server.mjs                # 进程入口：读取配置、监听、优雅关闭
    app.mjs                   # buildApp / createServer、中间件、错误映射
    config.mjs                # .env 解析 + 环境变量校验（不记录密钥）
    db.mjs                    # node:sqlite、迁移、WAL、事务封装
    http.mjs                  # 小路由器、限长 JSON 解析、响应
    client-ip.mjs             # 可信代理跳数、X-Forwarded-For 校验与 socket IP 回退
    security.mjs              # 随机 token/id、SHA-256、HMAC、恒定时间比较
    constants.mjs / errors.mjs / validation.mjs / serializers.mjs
    providers/                # sms / payments / douyin / push / moderation
    services/                 # auth / accounts / account-lifecycle / projects / social / admin / notifications / audit
    routes/                   # public / auth / me / projects / admin / admin-console
    seed.mjs                  # 演示种子
  tests/                      # node:test 集成与 provider 合约测试
```

- `buildApp({config, db, fetchImpl?})` 返回 `{handler, router, services, config, db}`。
- `createServer({config, db?, fetchImpl?})` 返回尚未 `listen` 的 `node:http.Server`；不传 `db` 时由服务器在 `close` 时关闭数据库。
- 入口 `src/server.mjs` 同时重新导出 `buildApp` / `createServer`，直接 import 不会自动监听。

### 请求约定

- 除 `/healthz` 外，下表路径均省略前缀 `/api/v1`。
- 成功：`{"ok":true,"data":...}`；失败：`{"ok":false,"error":{"code":"...","message":"...","details"?:...,"requestId":"..."}}`。
- 响应头 `X-Request-Id`；客户端可用 8..64 位 `[A-Za-z0-9_.-]` 的 `X-Request-Id` 透传，否则生成 UUID。错误体也包含同一 ID。
- JSON 请求体上限 1 MiB；需要 `Content-Type: application/json`，多余字段通常以 `FIELD_NOT_ALLOWED` 拒绝。空 POST body 按 `{}` 处理。
- 时间一律 ISO-8601 UTC 字符串；`endAt`、`targetDate` 输入也接受毫秒时间戳。金额整数（元）。
- 认证：`Authorization: Bearer <opaque token>`。数据库只存 token 的 SHA-256；`authenticate` 取行后仍用 `timingSafeEqual` 比较摘要，过期/撤销/无效统一 `401 UNAUTHENTICATED`。
- 新 OTP 用户 `profile_completed=0`：只可读、`PATCH /me`、登出和管理自己的会话；其他需要登录的写操作要求资料完整，否则 `403 PROFILE_INCOMPLETE`。首次完成资料必须提交合规 `nickname`；`handle` 可后补。
- 安全响应头包括 `X-Content-Type-Options`、`X-Frame-Options`、`Referrer-Policy`、`Cache-Control: no-store`，生产额外发送 HSTS。API 默认 `CSP: default-src 'none'; frame-ancestors 'none'`；`/admin` 静态控制台使用前述同源 CSP。CORS 只对 `ALLOWED_ORIGIN` 中**精确匹配**的来源回显，不使用 `*`，也不允许 credentials/cookie。

## 3. 环境变量

程序读取 `server/.env`（若存在），显式进程环境变量优先。`.env.example` 包含所有键；未使用的第三方凭证不会假装已配置。

| 变量 | 默认值 / 约束 | 说明 |
| --- | --- | --- |
| `NODE_ENV` | `development`；`development\|test\|production` | `production` 启用严格校验和 HSTS |
| `HOST` | `127.0.0.1` | 监听地址；容器/反代后常用 `0.0.0.0` |
| `PORT` | `3000`；1..65535 | HTTP 端口 |
| `DATABASE_PATH` | `data/gongmu.sqlite` | 相对路径以 `server/` 为基准；特殊值 `:memory:` 仅测试/临时使用 |
| `APP_SECRET` | 非生产可用内置开发值；生产**必填** | 至少生产 32 字符，生成建议 `node -e "console.log(require('node:crypto').randomBytes(32).toString('base64url'))"`。用于 OTP HMAC；生产拒绝开发值/占位符，错误信息不打印其值 |
| `SESSION_TTL_DAYS` | `30`；1..365 | 会话有效期 |
| `OTP_TTL_SECONDS` | `300`；30..3600 | OTP 有效期 |
| `OTP_RESEND_SECONDS` | `60`；生产 >=1，非生产可 0 | 同手机号重发冷却；登录与注销 OTP 共享，后发的新码会使旧的未消费码失效 |
| `OTP_PHONE_DAILY_LIMIT` | `10`；1..1000 | 每个手机号在窗口内最多发送次数；持久化在 `otp_rate_events` |
| `OTP_IP_DAILY_LIMIT` | `30`；1..10000 | 每个解析后的客户端 IP 在窗口内最多请求次数；默认使用 TCP 对端 IP，见 `TRUSTED_PROXY_HOPS` |
| `OTP_RATE_WINDOW_SECONDS` | `86400`；60..604800 | 手机号/IP 限流窗口（“daily”默认值，可调） |
| `TRUSTED_PROXY_HOPS` | `0`；0..10 | 可信反向代理跳数。`0`=忽略 `X-Forwarded-For` 始终用 socket IP；`1`=单层 nginx/Caddy/Traefik 后取 XFF 最右一项；`2`=再前一层可信代理/CDN。须确保直连被网络层阻断且对端一定是你的代理，否则客户端可伪造 XFF；详见运维章节 |
| `ADMIN_PHONE` | 非生产可空；**生产必填** | 通过 OTP 验证后引导为管理员；留空则没有引导入口 |
| `ADMIN_NAME` | `共幕管理员`；2..16 字符 | 新管理员/未完成管理员引导时使用的昵称 |
| `SMS_PROVIDER` | `mock`；`mock\|http\|webhook` | `webhook` 归一为 `http`；生产禁止 `mock` |
| `SMS_WEBHOOK_URL` | 空 | `http` 桥接 POST 地址；生产必须 HTTPS；缺失时请求 OTP 返回 `503 provider_not_configured` |
| `SMS_WEBHOOK_TOKEN` | 空 | 可选；发往桥接的 `Authorization: Bearer`（不要提交到 Git） |
| `PAYMENT_PROVIDER` | `sandbox`；`sandbox\|wechat\|alipay` | 生产禁止 `sandbox`；`wechat/alipay` 只是预留名称，支持接口会返回 503 |
| `DOUYIN_CLIENT_KEY` | 空 | 抖音开放平台 Client Key |
| `DOUYIN_CLIENT_SECRET` | 空 | 抖音 Client Secret |
| `DOUYIN_REDIRECT_URI` | 空 | 抖音回调 URL；生产必须 HTTPS；三项缺任一即 503 |
| `PUSH_PROVIDER` | 非生产 `log`，生产 `none`；`log\|none\|fcm\|apns\|vendor` | 生产禁止 `log`；当前没有真正推送投递，见下节 |
| `MODERATION_PROVIDER` | `local`；`local\|external` | `external` 只是占位，调用时 503；`local` 为关键词+人工队列，不是生产级内容安全产品 |
| `ALLOWED_ORIGIN` | 空 | 逗号分隔的精确 http(s) origin；不支持 `*`、路径或 credentials；空则不发 CORS 头 |
| `PUBLIC_BASE_URL` | 非生产 `http://127.0.0.1:<PORT>`；**生产必填 HTTPS** | 公开回链/部署占位；当前不用于生成邮件或 OAuth 回调 |

**生产启动会拒绝**：缺失/过弱/占位 `APP_SECRET`、缺失 `ADMIN_PHONE`、缺少或非 HTTPS `PUBLIC_BASE_URL`、`SMS_PROVIDER=mock`、`PAYMENT_PROVIDER=sandbox`、`PUSH_PROVIDER=log`、非 HTTPS 的短信 webhook / Douyin 回调、通配 CORS 等。`wechat/alipay/http 无 URL/Douyin 缺凭证` 允许启动以保留“显式未配置”行为，但对应功能会 503。

## 4. 数据库、事务与数据模型

- 使用 Node 内置 `node:sqlite` 的同步 `DatabaseSync`。每次打开执行 `PRAGMA foreign_keys=ON`、`busy_timeout=5000`；文件库使用 `journal_mode=WAL`、`synchronous=NORMAL`。
- `migrations` 版本表为 `schema_migrations`（当前 **version 2**），启动时事务内幂等应用。v2 在关闭外键检查的迁移事务中重建 `users` 表，增加 `status='deleted'` 与 `deleted_at`，迁移后校验 `PRAGMA foreign_key_check` 并恢复外键开关。测试可用 `openDatabase(path, {reset:true})`，它会 DROP 本服务自己的表；**HTTP 不暴露 reset**。
- `withTransaction` 使用 `BEGIN IMMEDIATE`，嵌套调用用 SAVEPOINT。支持下单在同一个写事务内检查幂等键、锁定名额并递增 `project_tiers.claimed`、`projects.raised/supporters`、插入 order 和通知；失败全部回滚。已用 6 个并发请求验证限量 1 的档位只成功 1 单。
- 主表：`users`、`creator_profiles`、`otp_codes`、`otp_rate_events`、`sessions`、`oauth_accounts`、`oauth_states`、`projects`、`project_tiers`、`orders`、`favorites`、`follows`、`series_follows`、`watch_history`、`comments`、`comment_likes`、`replies`、`notifications`、`reports`、`ops_config`、`audit_logs`、`moderation_queue`。
- 主要唯一约束/索引：手机号、`lower(handle)`（仅非空）、slug、token hash、`(provider, provider_user_id)`、`(user_id, idempotency_key)`（仅非空）、各关联表复合主键；热外键、审核状态、通知时间、举报状态等均有索引。
- 金额/目标/档位名额有 CHECK 约束；`orders.tier_title/amount/perks` 是下单时快照。`PATCH /projects/:id` 传 `tiers` 时是完整档位列表语义：带已有 `id` 保留 `claimed`；不能把名额降到已认领数以下；有订单/已认领的档位不能删除（`TIER_IN_USE`），可保留并设 `limitCount:null`；没有历史的新档位可增删。
- 项目/评论的 `deleted_at` 是预留字段，当前没有公开删除项目/评论 API。用户自助注销是**墓碑化**而非硬删除，见“账号数据导出与注销”。用户、项目、订单主记录不会硬删。
- **SQLite 提示**：适合单机、单写者优先。可用 `scripts/backup.mjs`/`restore.mjs`（见“运维：Docker、备份与恢复”）生成/恢复一致快照，不要仅复制主 `.sqlite` 而遗漏正在使用的 `-wal`；恢复必须演练。不要用共享网络盘承载多实例写库。

## 5. 核心规则

### 项目与审核

- 创建只接受 `title` 2..24、`tagline` 6..36、`synopsis` 30..1200、`goal` 3000..5000000、`endAt` 未来、`tiers` 1..4 等。档位价格 10..200000，标题 2..24，说明 2..200，可选 `limitCount`/`limit` 1..100000 或 `null`；`limitCount` 与 `limit` 都可输入，输出两者都带（兼容 App 的 `limit`）。
- `status`: `crowdfunding | production | released`。创建固定 `crowdfunding`；创建后 `reviewStatus='pending'`，不出现在公开列表/详情（除所有者/管理员带有效 Bearer）。
- 审核：`pending -> approved | rejected`；拒绝后可 `PATCH`，但保持 `rejected` 与 `reviewNote`，必须显式 `POST /projects/:id/submit` 才能回到 `pending`。`unpublish` 只允许 `approved -> unpublished`；`restore` 只允许 `unpublished -> approved`，不会把拒绝项直接放行。重新提交清空 `review_note`。
- 公开列表只返回 `review_status='approved' AND deleted_at IS NULL`；支持 `q`、`genre`、`status`、`sort=latest|popular|ending|progress`、`page`、`limit`（最大 50）。`GET /projects/:slug` 使用 slug；大多数写接口使用 id。
- 所有者 `PATCH` 可改标题/文案/目标/结束时间/状态/档位/里程碑等白名单字段。`raised`、`supporters`、`reviewStatus`、`reviewNote`、`publishedAt`、`updates` 等不能由客户端改。改小目标低于已筹金额返回 `GOAL_BELOW_RAISED`；改 `endAt` 仍要求未来。
- 管理员 `review`、`unpublish`、`restore`、举报处理、审核队列处理、运营配置等均写 `audit_logs`；审核/下架/恢复同时给发起人 `REVIEW` 通知。

### 支持与众筹

`POST /projects/:id/support` 仅允许已完善资料用户：

- 项目必须 `approved + crowdfunding` 且未到 `endAt`。可选 `tierId`（此时金额必须等于档位价或省略 `amount`）或仅传自定义 `amount` 10..200000。`message` <=120，`anonymous` 布尔，`idempotencyKey` 1..100（字母数字 `_.:-`）。
- **项目发起人不能支持自己的项目**：返回 `403 CANNOT_SUPPORT_OWN_PROJECT`，不会写订单、增加 `raised/supporters` 或占用档位名额（否则发起人可用自筹伪造筹款进度与支持人数）。普通用户之间的支持不受影响。
- 同一用户同一 `idempotencyKey` 的**真正重放**（同一项目、同一档位、同一金额）返回 `200`、`duplicate:true` 和原订单；即使项目之后结束/售罄也不重复扣款或增加统计。首次创建 `201`。把同一个 key 换用于另一个项目、档位或金额会返回 `409 IDEMPOTENCY_KEY_REUSED`，不会把旧订单当作新支持返回，也不会产生第二笔订单。`message/anonymous` 不属于幂等绑定字段，重放仍返回原订单快照。
- 成功后更新 `raised/supporters`、档位 `claimed`，订单状态 `paid`，`paymentProvider` 为当前 provider（当前只有 sandbox 会成功）。给买家写 `SUPPORT` 通知。响应含 `reachedGoal`：仅当该笔首次跨过目标时为 true；**不会自动插入项目动态**（可后续接更新广播）。
- 未配置真实支付时，生产环境 `wechat/alipay` 在事务内抛 `503 provider_not_configured` 并完整回滚，不会伪造已支付订单。
- 暂无退款、对账、支付回调、已支付订单转退款、取消后释放名额等流程；`orders.status` 的其它枚举是预留，API 不提供修改订单状态入口。真实支付适配器接入时需要重新设计为异步支付意图/回调流程，不能直接套当前同步 sandbox 调用。

### 互动 / 通知 / 运营

- 收藏、关注创作者、追更项目：`PUT`/`DELETE` 均幂等；不能关注自己（`CANNOT_FOLLOW_SELF`）；关注计数实时 `COUNT(follows)`，同时维护 `creator_profiles.followers_count` 缓存。
- 观看历史：`PUT /projects/:id/watch-history {clipKey, positionMs}`，按 `(user, project, clipKey)` upsert，保留最新 24 条；`positionMs` 0..86400000。
- 留言 2..280 字；点赞为 toggle；回复 2..280 字并在同一事务通知父留言作者（自己回复自己不通知）。评论列表公开返回作者摘要、`likeCount`、`likedByMe`（按可选 Bearer）、`isSupporter` 与按时间升序的 replies。`isSupporter` 按已支付订单派生，不接受客户端提交。
- 通知列表接口固定返回最新 60 条（数据库不会自动清理更早的记录）；类型 `SUPPORT|UPDATE|SHIPPING|REVIEW|REPLY`。`POST /me/notifications/:id/read` 只能读自己的，`read-all` 返回本次 `updated` 数量。通知投递仅落库，**不调用真实 push**。
- 项目动态：仅所有者可发；追加到 `updates_json`（最多 100 条），向“收藏该项目 ∪ 有已支付订单 ∪ 追更该项目”的去重用户各发一条 `UPDATE`，返回 `notified`。仅关注作者不会收到。
- 里程碑：仅所有者；`POST /projects/:id/milestones/:milestoneId/toggle` 空 body 切换，`{done:boolean}` 可显式设置。新增在创建/`PATCH` 的 `milestones` 完整数组中提交，最多 12 个。
- 发货提醒：仅所有者，`{message?}` <=200；通知所有该项目的已支付订单用户（去重、只发启用账号），返回 `notified`。不是物流系统。
- 举报：1..24 字 reason，detail <=200；管理员可 `resolved`/`dismissed` 一次，重复处理 `409 REPORT_ALREADY_HANDLED`。
- 运营：`ops_config` 单行。公告 <=80 可清空。精选必须 `approved + crowdfunding`；公开 `ops/public` 对状态不再符合的精选不返回。下架会清空精选指针；恢复不会自动重新精选。
- 内容审核：本地 provider 对评论/回复/项目动态/发货文案做关键词 blocklist，命中返回 `422 MODERATION_BLOCKED`、写 `moderation_queue`，内容**不会发布**。管理员可查队列并标记 `approved`/`rejected`（仅审核记录，不会自动发布被拦截内容）。`MODERATION_PROVIDER=external` 时这些写操作直接 `503 provider_not_configured`。

### 账号数据导出与注销

- **`GET /me/export`**（登录即可，不要求资料完整）以附件形式（`Content-Disposition: attachment`）返回当前用户自己的数据，仍是正常 `{ok:true,data:...}` envelope。`data` 包含 `formatVersion:1`、`exportedAt`、`profile`、`creatorProfile`、`oauthAccounts`（仅 provider 身份 id，无 token）、自己的 `orders`（含订单留言/支付信息）、`favorites`、`followingCreators`、`followingSeries`、`watchHistory`、全部自己的 `notifications`、`comments`、`replies`、`commentLikes`、自己提交的 `reports`。项目引用仅保留 id/slug/title/cover；**不含** session/token/hash、OTP、密码、其他用户手机号或订单。
- **注销必须 OTP 二次验证**：
  1. `POST /me/deletion/request`（需登录，无额外 body 字段）：给当前账号所绑定手机号发送 `purpose='account_delete'` 的 OTP。返回 `{requested:true,purpose,provider,expiresInSeconds,resendAfterSeconds,devCode?}`；仅非生产 mock 且 provider 实际返回时才有 `devCode`。与登录 OTP **共享**同手机号重发冷却、手机号/IP 窗口限额；新 OTP（任意 purpose）会作废该手机号旧的未消费 OTP。purpose 参与 HMAC，登录验证不能消费注销验证码。管理员（`role=admin`）返回 `409 ADMIN_ACCOUNT_PROTECTED`；未绑定手机号（纯 OAuth）返回 `409 PHONE_REQUIRED_FOR_DELETION`，目前需人工处理。
  2. `POST /me/deletion/confirm {"code":"123456"}`：验证 `account_delete` OTP（最多 5 次错误；失败次数立即持久化，错误验证码不会删除数据；过期/重放/错误 purpose 均失败）。验证通过后在**一个 `BEGIN IMMEDIATE` 事务**消费 OTP 并完成墓碑化，重复确认或已注销账号无法再通过认证。
- **注销事务做什么**：删除该用户全部 `sessions`、`oauth_accounts`、`creator_profiles`、`favorites`、两侧的 `follows`（并重算其他创作者粉丝缓存）、`series_follows`、`watch_history`、`notifications`、自己的 `comment_likes`、该旧手机号的所有 `otp_codes`/`otp_rate_events`；把自己的举报 `reporter_id`、审核队列 `user_id`、历史 `audit_logs.actor_id` 置空；清空自己订单的 `message`；保留 `orders` 金额/状态/档位快照/支付引用（会计与创作者履约），保留项目和已发布的评论/回复（作者变为墓碑），写一条 `account.delete` 审计。**用户行变为**：`status='deleted'`、`phone=NULL`、`handle=NULL`、`nickname='已注销用户'`、`avatar_color='#6F9B6A'`、`bio=''`、`phone_verified_at=NULL`、`profile_completed=0`、`deleted_at` 设置。旧手机号/共幕号可被一个全新账号重新使用；旧会话/导出均 401；管理员用户状态接口对已注销账号返回 `409 ACCOUNT_DELETED`，不能重新启用。
- 注销后，通知写入会跳过 `status='deleted'` 的墓碑账号：别人回复其历史留言、项目动态按历史已支付订单广播、管理员审核其遗留项目等事件都不会再给已注销账号插入新通知行；普通启用账号仍正常收到通知。
- 注销后旧账号的公开项目仍可访问（创作者显示“已注销用户”），创作者主页因 `status!='active'` 返回 404；历史订单及评论/回复内容保留为交易或社区记录。**这不等于对所有系统与备份的物理擦除**：旧备份、已投递给第三方的通知文本与历史审计可能仍含此前数据，需按保留期限轮换/销毁备份；完整法律删除请求流程与保留策略仍由运营方定义。注销不会删除项目/订单/评论，也不会自动撤销已缓存到外部的图片/日志。

## 6. Providers：已实现什么、没实现什么

| 配置 | 当前真实状态 | 行为 / 文档 |
| --- | --- | --- |
| `SMS_PROVIDER=mock` | **仅开发/测试**；不发短信 | 固定 OTP `123456`；仅非生产 mock 响应返回 `devCode`。生产拒绝启动。测试覆盖。 |
| `SMS_PROVIDER=http/webhook` | 通用桥接**代码已实现**；无具体厂商适配器、无真实供应商联调 | `POST SMS_WEBHOOK_URL`，JSON `{phone, code, purpose, expiresInSeconds}`，可选 Bearer；2xx 才算成功；10 秒超时；缺失 URL 时 OTP 请求 503。测试用假 fetch 验证请求形状。 |
| `PAYMENT_PROVIDER=sandbox` | **仅开发/测试**；模拟成功 | `charge` 返回 `simulated:true`；生产拒绝启动。测试覆盖。 |
| `PAYMENT_PROVIDER=wechat/alipay` | **仅配置占位，未实现** | 允许进程启动以显式报错；任何支持请求 503 `provider_not_configured`。真实支付/回调/签名/退款均需后续适配器与凭证。 |
| Douyin OAuth | **best-effort 代码，未联调、未验证** | 配置三项后：start 生成 state nonce（只存 SHA-256，10 分钟过期）并存 `oauth_states`；callback 消费 state 后通过 `fetch` 调 `open.douyin.com/oauth/access_token/` 与 `oauth/userinfo/`，找到/创建用户并签发 session。缺任一配置时 start/callback 均 503。测试只用假 fetch；上线前必须按当时官方文档/权限/回调域名重新核对。 |
| `PUSH_PROVIDER=log` | **仅开发占位** | 工厂对象提供 no-op/元数据 log `send`，但当前路由**完全没有调用它**，也不会发送推送；生产拒绝 `log`。 |
| `PUSH_PROVIDER=fcm/apns/vendor` | **未实现** | 工厂 `send` 会抛 `provider_not_configured`；没有设备 token 表、注册接口或推送投递。`none` 为显式关闭。 |
| `MODERATION_PROVIDER=local` | 可用的开发级关键词+人工队列 | 非 AI、非全量合规。列表见 `LOCAL_BLOCKLIST`。 |
| `MODERATION_PROVIDER=external` | **未实现** | 调用返回 503；需要接真实内容安全厂商。 |
| AI / 图像 / 视频生成 | **没有实现** | 本交付不含 AI provider、提示词接口或生成任务；需要凭证和供应商适配器后另建。 |

## 运维：Docker、备份恢复与可信代理

### Docker / Compose（样例已提供，本环境没有 Docker，未构建/未运行验证）

- `Dockerfile` 基于 `node:24-bookworm-slim`，只复制 `package.json`、`src/`、`admin/`、`scripts/`，不复制 `.env`/测试/运行时数据库；安装目录归 `node` 用户，`USER node` 非 root；容器内默认 `NODE_ENV=production`、`HOST=0.0.0.0`、`PORT=3000`、`DATABASE_PATH=/app/data/gongmu.sqlite`，暴露 3000，`/app/data` 为卷，启动 `node src/server.mjs`。健康检查由镜像内 Node `fetch` 请求容器内 `/healthz`（无 curl 依赖）。
- `docker-compose.yml` 定义 `api` 服务、`env_file: .env`、环境覆盖、`HOST_PORT`（默认 3000）到容器 3000 的映射、固定命名卷 `gongmu_data` 挂载 `/app/data`、健康检查与 `unless-stopped` 重启。本轮还添加了 `read_only: true`、`tmpfs: /tmp`（SQLite 大排序需要临时空间，重启即清空）、`cap_drop: ALL` 与 `no-new-privileges:true`；应用只写 `/app/data` 卷和 `/tmp`。这些样例配置**仍未经真实 Docker 守护进程验证**，部署前请在目标环境执行 `docker compose config`、启动与备份/恢复演练，确认卷可写与健康检查正常。
- **未执行**任何 `docker build`/`docker compose`：当前环境无 Docker CLI。上述文件只做了静态/语法人工检查，不能声称已通过真实 Docker 构建。
- 要实际使用，请在 `server/.env` 写一份**生产有效**配置：强随机 `APP_SECRET`、受控 `ADMIN_PHONE`、HTTPS `PUBLIC_BASE_URL`、非 mock 的短信配置、`PAYMENT_PROVIDER=wechat|alipay`（注意真实支付适配器仍未实现，支持接口 503）、`PUSH_PROVIDER=none` 等。直接复制 `.env.example` 的开发值会被生产校验拒绝。示例命令（未在本环境执行）：

  ```bash
  docker compose up -d --build
  docker compose ps
  docker compose logs -f api
  # 备份到卷内后再拷出；恢复前先停服务
  docker compose exec api node scripts/backup.mjs /app/data/gongmu.sqlite /app/data/backup.sqlite
  docker compose cp api:/app/data/backup.sqlite ./backup.sqlite
  ```

### `scripts/backup.mjs` 与 `scripts/restore.mjs`

```powershell
# 创建独立快照；目标已存在时脚本拒绝（追加 --force 才覆盖）
node scripts/backup.mjs data/gongmu.sqlite D:\backups\gongmu-20261230.sqlite

# 停掉写入后再恢复。不存在/零字节且无 sidecar 的目标无需覆盖参数：
node scripts/restore.mjs D:\backups\gongmu-20261230.sqlite data\restored.sqlite

# 覆盖现有的非空目标：必须同时给出 --replace 与 --confirm-replace
node scripts/restore.mjs D:\backups\gongmu-20261230.sqlite data\gongmu.sqlite --replace --confirm-replace
```

- **备份**：`backup.mjs` 使用 Node 24 `node:sqlite` 的 `backup()` 在线备份 API，读取包含已提交 WAL 帧的一致快照；临时快照写在目标同目录的私有临时目录（0700）内，先切到 `journal_mode=DELETE` 合并为单文件快照并做 `integrity_check`、核心表校验，之后原子重命名。目标文件（或它的 SQLite sidecars）已存在且没有 `--force` 时拒绝覆盖；源/目标相同拒绝。**相同文件的判断不只看路径字符串**：会解析真实路径并比较设备/inode，因此硬链接、符号链接以及 Windows/macOS 上仅大小写不同的别名都会被当作同一文件拒绝（否则 `--force` 可能替换正在被服务写入的源库）；替换前会再次检查。临时文件会尽量收紧为仅属主可读写（POSIX `0600`）。stdout 输出 JSON 摘要（无密钥）；失败 stderr + 退出码 1。
- **恢复**：`restore.mjs` 先校验备份本身（SQLite 完整、包含 Gongmu 核心表、不得带非空 `-wal`/`-journal`；检查 sidecar 时会同时检查备份路径的真实路径，符号链接指向活跃 WAL 库也会被拒绝）；复制到目标同目录的私有临时目录并再次校验（副本尽量 `0600`）。目标不存在、或存在且为零字节且无 sidecar 时可直接恢复；否则必须**同时** `--replace --confirm-replace`（只给一个都会拒绝）。恢复会在替换前再次确认备份与目标不是同一底层文件，删除目标旧的 `-wal/-shm/-journal`，避免旧 WAL 被重放到恢复后的库，再原子重命名并做最终完整性检查。临时目录失败时清理。
- **必须在停写/停止服务后恢复**（脚本无法可靠检测另一个进程是否仍打开目标文件；Windows 文件锁会报错，POSIX 下替换正在使用的 inode 仍可能让旧进程继续写旧库）。备份源可以在线读取/写入；恢复目标不可以。先做一次恢复演练，再纳入定期备份。脚本没有内置调度与保留策略。
- cron-like 示例（需按实际 Node 路径、目录与保留策略调整；日志不要写密钥）：

  ```cron
  15 3 * * * cd /srv/gongmu/server && /usr/bin/node scripts/backup.mjs data/gongmu.sqlite /var/backups/gongmu/gongmu-$(date +\%F).sqlite >> /var/log/gongmu-backup.log 2>&1
  ```

  建议把备份写到不同磁盘/主机并定期轮换、抽样恢复验证。`restore.mjs --help` 与 `backup.mjs --help` 可查看完整参数。已提供临时目录测试，覆盖 WAL 中数据进入备份、拒绝覆盖、空/非空目标、同时确认标志、无效快照拒绝和 sidecar 清理。

### 可信代理与客户端 IP（`TRUSTED_PROXY_HOPS`）

- 默认 **0**：`X-Forwarded-For` 完全被忽略，限流/请求上下文使用 TCP 对端 socket IP；客户端不能靠加头绕过。 
- 只有网络层保证“直连被阻断、socket 对端一定是你的反向代理”时才设置 >0。`1` 适用于单层 nginx/Caddy/Traefik：可信链最右侧 XFF 项是代理观察到的客户端地址；`2` 适用于代理前还有一层可信 CDN/WAF 等（依次从右往左）。解析会校验整条链的 IP 字面量（可带单端口/`[IPv6]:port`，会规范化 IPv4-mapped/IPv6）；任一非法、为空或链长度不足时**回退 socket IP**，不会部分信任。没有实现 PROXY protocol。
- 推荐代理覆盖（而非追加）传给应用的 `X-Forwarded-For`，并在防火墙只允许代理访问 `HOST:PORT`；如果客户端能直连 Node，任何跳数信任都可被伪造。代理自身的限流/WAF 仍应保留。配置读取在 `src/client-ip.mjs`，集成测试覆盖默认忽略、单跳最右项、伪造左侧项与畸形头回退。

## 7. API 一览（共 64 个方法+路径；另有 5 个管理控制台静态 GET 路由）

权限缩写：**公开**=无需登录（标注“可选”的接口允许合法 Bearer 以返回本人视角）；**登录**=有效 session；**完整资料**=登录且 `profile_completed=1`；**所有者**=资源发起人；**管理员**=`role=admin`。路径除 `/healthz` 外均带 `/api/v1` 前缀。字段与限制以服务校验代码和测试为准；[openapi.yaml](./openapi.yaml) 是机器可读概览。

### 公共 / 健康

| 方法 | 路径 | 权限 | 说明 |
| --- | --- | --- | --- |
| GET | `/healthz` | 公开 | 进程健康 + `SELECT 1`；返回 status/database/time/version（无 `/api/v1` 前缀） |
| GET | `/api/v1/health` | 公开 | API v1 健康检查（完整路径，展示前缀写法） |
| GET | `/api/v1/ops/public` | 公开 | 公告、当前有效精选摘要、更新时间 |
| GET | `/api/v1/projects` | 公开 | 审核通过项目列表；`q/genre/status/sort/page/limit`；返回 `{items,pagination}` |
| GET | `/api/v1/projects/:slug` | 公开，可选 | 详情+tiers/updates/milestones 等；非公开仅所有者/管理员可见，否则 404 |
| GET | `/api/v1/projects/:slug/comments` | 公开，可选 | 顶层留言、点赞数、`likedByMe`、内嵌 replies |
| GET | `/api/v1/creators/:id` | 公开，可选 | 公开资料、`studio/specialty/verified`、关注/粉丝/完成项目计数、通过审核的项目、`isFollowing` |

### 认证、账号、会话与我的数据

| 方法 | 路径 | 权限 | 说明 |
| --- | --- | --- | --- |
| POST | `/auth/otp/request` | 公开 | `{phone}`；重发间隔、手机号/IP 窗口限额；响应 `{provider,expiresInSeconds,resendAfterSeconds,purpose,devCode?}`（此端点 `purpose=login`） |
| POST | `/auth/otp/verify` | 公开 | `{phone,code}`；返回 `{token,sessionId,user,needsProfile,expiresAt}`；`ADMIN_PHONE` 引导 |
| GET | `/auth/admin-status` | 公开 | 只返回 `{adminConfigured:boolean}`，用于控制台在 `ADMIN_PHONE` 未配置时显示引导；不返回手机号 |
| POST | `/auth/logout` | 登录 | 撤销当前 session |
| POST | `/auth/douyin/start` | 公开 | 空 JSON `{}`；返回 `{authorizeUrl,state,expiresAt}`；未配置 503 |
| GET | `/auth/douyin/callback?code=&state=` | 公开 | 返回同样的登录结构（JSON，不重定向 App）；state 一次性；未配置 503 |
| GET | `/me` | 登录 | `{user,needsProfile}`（本人可见 phone/role/profileCompleted） |
| PATCH | `/me` | 登录 | 白名单 `nickname/handle/bio/avatarColor`；新用户需先设昵称；返回 `{user,needsProfile}` |
| POST | `/me` | 登录 | `PATCH /me` 的 Android 兼容别名（部分 `HttpURLConnection` 不支持 PATCH），请求/响应与 PATCH 相同 |
| GET | `/me/export` | 登录 | 下载自己的数据（附件 `Content-Disposition`，envelope 内 `formatVersion:1`）；含个人资料、订单、收藏、关注/追更、观看历史、全部通知、留言/回复/点赞、自己提交的举报；排除 OTP/session/token/hash 与其他用户私有数据 |
| POST | `/me/deletion/request` | 登录 | 空 body；发送 `purpose=account_delete` 的 OTP；返回 `{requested,purpose,provider,expiresInSeconds,resendAfterSeconds,devCode?}`。管理员 `409 ADMIN_ACCOUNT_PROTECTED`；无手机号 `409 PHONE_REQUIRED_FOR_DELETION`；与登录共享冷却和限额 |
| POST | `/me/deletion/confirm` | 登录 | `{code}`；验证注销 OTP 并事务化墓碑化账号；返回 `{deleted:true,deletedAt}`；失败验证码不删除数据且计入 5 次上限；成功后全部 session 被删除 |
| GET | `/me/sessions` | 登录 | 活跃会话 `{items}`；无 token/hash；含 `current/device/lastSeenAt/expiresAt` |
| DELETE | `/me/sessions/:id` | 登录 | 撤销自己的指定 session（包括当前）；别人的返回 404 |
| PATCH | `/me/creator-profile` | 完整资料 | `{studio?<=40,specialty?<=24}`；不能改 `verified` |
| GET | `/me/projects` | 登录 | 自己的全部项目摘要；`reviewStatus/status/sort/page/limit` |
| GET | `/me/orders` | 登录 | 自己的支持订单，`page/limit`，返回项目摘要快照信息 |
| GET | `/me/favorites` | 登录 | `{items,total}` 通过审核的收藏项目摘要 |
| GET | `/me/following/creators` | 登录 | `{items,total,followingCount}`，每项含 `followedAt` |
| GET | `/me/following/series` | 登录 | `{items,total}` 通过审核的追更项目 |
| GET | `/me/watch-history` | 登录 | 最新在前，最多 24 条，含项目摘要/`clipKey`/`positionMs` |
| GET | `/me/notifications` | 登录 | 最新 60 条 `{items,unreadCount}` |
| POST | `/me/notifications/:id/read` | 完整资料 | 仅自己的通知；返回 `{notification}`；幂等 |
| POST | `/me/notifications/read-all` | 完整资料 | `{updated}` 本次标记数 |

### 项目、支持、互动与创作

| 方法 | 路径 | 权限 | 说明 |
| --- | --- | --- | --- |
| POST | `/projects` | 完整资料 | 创建项目（固定 pending/crowdfunding）；返回 `{project}` |
| PATCH | `/projects/:id` | 所有者+完整资料 | 白名单编辑；返回 `{project}`；拒绝不会自动重审 |
| POST | `/projects/:id/submit` | 所有者+完整资料 | 仅 `rejected -> pending`，清空 `reviewNote`；写审计 |
| POST | `/projects/:id/support` | 完整资料 | `{tierId?,amount?,message?,anonymous?,idempotencyKey?}`；返回 `{order,duplicate,reachedGoal}`；新单 201/真正重放 200；发起人不能支持自己的项目（403 `CANNOT_SUPPORT_OWN_PROJECT`）；同 key 换项目/档位/金额 409 `IDEMPOTENCY_KEY_REUSED` |
| PUT | `/projects/:id/favorite` | 完整资料 | 幂等收藏；返回 `{favorited:true,projectId}`；需项目可见 |
| DELETE | `/projects/:id/favorite` | 完整资料 | 幂等取消；返回 `{favorited:false,projectId}` |
| PUT | `/projects/:id/follow-series` | 完整资料 | 幂等追更；`{following:true,projectId}` |
| DELETE | `/projects/:id/follow-series` | 完整资料 | 幂等取消追更；`{following:false,projectId}` |
| PUT | `/projects/:id/watch-history` | 完整资料 | `{clipKey,positionMs}` upsert，最多 24 条；返回 `{entry}` |
| POST | `/projects/:id/comments` | 完整资料 | `{content}`；返回 `{comment}`（201） |
| POST | `/comments/:id/like` | 完整资料 | 切换点赞；返回 `{commentId,liked,likeCount}` |
| POST | `/comments/:id/replies` | 完整资料 | `{content}`；返回 `{reply}`（201）；通知父作者 |
| POST | `/projects/:id/updates` | 所有者+完整资料 | `{title<=40,content<=1000,pinned?}`；追加并广播；返回 `{update,notified}` |
| POST | `/projects/:id/milestones/:milestoneId/toggle` | 所有者+完整资料 | `{}` 切换或 `{done:boolean}`；返回 `{milestone,milestones}` |
| POST | `/projects/:id/shipping-notices` | 所有者+完整资料 | `{message?<=200}`；给已支付买家通知；返回 `{notified}` |
| POST | `/projects/:id/reports` | 完整资料 | `{reason<=24,detail?<=200}`；返回 `{report}`（201） |
| GET | `/projects/:id/analytics` | 所有者或管理员（登录） | 聚合指标、每档位/自定义金额、互动计数、最近 10 条样例支持者（匿名脱敏） |
| PUT | `/creators/:id/follow` | 完整资料 | 幂等关注；返回 `{following:true,creatorId,followersCount}`；不能关注自己 |
| DELETE | `/creators/:id/follow` | 完整资料 | 幂等取消关注；返回 `{following:false,...}` |

`analytics.data` 主要字段：`raised/goal/supporters/backerCount/orderCount`、`perTier[{tierId,title,price,limitCount,claimed,orderCount,revenue}]`、`customAmount{orderCount,revenue}`、`updatesCount/commentsCount/milestonesDone/milestonesTotal`、`engagement{favorites,seriesFollowers,creatorFollowers,...}`、`sampleSupporters[{userId|null,displayName,avatarColor,anonymous,tierTitle,amount,createdAt}]`。订单 CSV 由客户端按此数据生成，本服务不导出文件。

### 管理后台（全部要求 `role=admin`）

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| GET | `/admin/projects` | 全部项目摘要；`reviewStatus/status/q/sort/page/limit`，用于审核队列 |
| POST | `/admin/projects/:id/review` | `{approve:boolean,note?<=200}`；仅 pending；审批/拒绝、审计、通知 |
| POST | `/admin/projects/:id/unpublish` | `{note?<=200}`；仅 approved；下架、清精选指针、审计、通知 |
| POST | `/admin/projects/:id/restore` | 仅 unpublished；恢复 approved、审计、通知 |
| GET | `/admin/reports?status=pending\|resolved\|dismissed` | 举报列表，默认全部，最新在前；分页 |
| POST | `/admin/reports/:id/resolve` | `{dismissed:boolean}`；`resolved` 或 `dismissed`，仅一次；审计 |
| GET | `/admin/overview` | 用户/项目/订单/互动/待办计数 |
| GET | `/admin/users` | 用户列表（默认每页 30，最大 100）；`q`（昵称/共幕号/手机号）`status=active\|disabled\|deleted`、`role=user\|admin`、`page/limit`；含 `role/status/activeSessionCount/deletedAt`，无 token/hash |
| POST | `/admin/users/:id/status` | `{status:"active"\|"disabled"}`；只可停用/启用普通用户；停用立即撤销该用户全部会话；管理员账号与当前账号受保护；写审计 |
| PUT | `/admin/ops/announcement` | `{announcement<=80}`（可空串）；返回 public ops；审计 |
| PUT | `/admin/ops/featured` | `{projectId:string|null}`；须 approved+crowdfunding；`null` 清除；返回 public ops；审计 |
| GET | `/admin/audit-logs` | 最新在前；`page/limit`（默认 50，最大 200）；`{items,pagination}` |
| GET | `/admin/moderation?status=pending\|approved\|rejected` | 默认 pending；关键词审核人工队列；分页 |
| POST | `/admin/moderation/:id/resolve` | `{approve:boolean}`；处理一次；仅标记队列，不自动发布被拦截内容；审计 |

### 常见错误码

`VALIDATION_ERROR`（`details.field`）、`FIELD_NOT_ALLOWED`、`INVALID_JSON`、`UNSUPPORTED_MEDIA_TYPE`、`PAYLOAD_TOO_LARGE`、`UNAUTHENTICATED`、`PROFILE_INCOMPLETE`/`PROFILE_REQUIRED`、`FORBIDDEN`、`ROUTE_NOT_FOUND`、`*_NOT_FOUND`、`ADMIN_ASSET_NOT_FOUND`、`HANDLE_TAKEN`/`SLUG_TAKEN`、`OTP_INVALID`/`OTP_EXPIRED`/`OTP_TOO_MANY_ATTEMPTS`/`OTP_RESEND_TOO_SOON`/`OTP_RATE_LIMITED`、`PROJECT_NOT_AVAILABLE`/`PROJECT_ENDED`/`PROJECT_NOT_CROWDFUNDING`/`PROJECT_NOT_PENDING`、`CANNOT_SUPPORT_OWN_PROJECT`、`IDEMPOTENCY_KEY_REUSED`、`TIER_SOLD_OUT`/`TIER_LIMIT_BELOW_CLAIMED`/`TIER_IN_USE`、`AMOUNT_MISMATCH`、`FEATURED_PROJECT_INVALID`、`MODERATION_BLOCKED`、`CANNOT_CHANGE_SELF_STATUS`/`ADMIN_ACCOUNT_PROTECTED`（管理员用户状态保护/管理员不能自助注销）、`PHONE_REQUIRED_FOR_DELETION`、`ACCOUNT_DELETED`、`ACCOUNT_STATE_CHANGED`、`provider_not_configured`（HTTP 503）。错误响应不包含堆栈；未预期异常只服务端日志记录 requestId/路由/堆栈，不记录请求体、OTP 或密钥。

## 8. 种子数据与测试

`src/seed.mjs` 仅在空数据库且非生产运行：写入 2 位演示创作者（`13900001001` 小满放映室、`13900001002` 纸月工作室）、2 个已通过审核的众筹项目（`wu-yin-chang-an` / `zhi-yue-liang`）、5 个未认领档位、一个精选指针和审计占位。不写管理员、订单、支付流水或假通知。已有用户或项目则跳过。

测试用 `node:test` 在 `127.0.0.1:0` 启动真实 `http.Server`，每个测试独立临时文件 SQLite（位于系统临时目录，关闭后删除），用全局 `fetch` 请求；不访问外部网络。覆盖：健康/CORS/请求 ID/请求体上限；OTP 请求/错误码/重放/冷却/手机号与 IP 持久限额/过期/尝试上限；资料完善门槛、role 不可提权、handle 冲突、会话/登出/撤销/过期；ADMIN 引导与授权；审核-拒绝-编辑-重提-通过-下架-恢复；项目校验；支持、档位限额、并发防超卖、幂等、订单、SUPPORT 通知、达标标志；档位编辑保留已认领数量并阻止不安全删除；关注/收藏/追更/观看历史上限；评论/点赞/回复/通知已读/举报；动态广播、里程碑、发货提醒与审核队列；运营配置/精选校验/概览/审计；seed 幂等；以及 config/provider 的生产拒绝和未实现占位行为、配置化 Douyin 的假 fetch 流程。管理控制台测试覆盖静态页面/资源、CSP、无内联脚本/样式/外部 URL/密钥、控制台 JS 的会话存储与无危险 HTML 写入模式、`admin-status` 已配置/未配置、管理用户 API 的 RBAC/安全停用与启用/管理员保护/审计，以及管理员 OTP 登录 → overview → 待审核项目 → 通过 → 公开详情 → 审计的 API 冒烟。非凭证加固测试覆盖：可信代理默认忽略 XFF、单跳最右项、畸形链回退 socket；备份包含活跃 WAL 中已提交数据、拒绝无 `--force` 覆盖；恢复对空目标与需要 `--replace --confirm-replace` 的非空目标保护、无效快照拒绝；导出只含本人数据且无认证秘密；注销 OTP purpose 隔离、错误验证码/5 次上限/新挑战、会话失效、墓碑化字段与保留记录、管理员/无手机号保护、旧手机号/共幕号重新使用；以及 v1→v2 原地迁移保留外键。**本轮新增安全回归测试（`tests/security-hardening.test.mjs`，8 项）**：发起人不能自筹；`idempotencyKey` 绑定项目/档位/金额；注销账号不再收到后续通知（回复/广播/管理员审核）；过期 OAuth state 清理；备份/恢复拒绝硬链接/符号链接/大小写别名指向同一底层文件；符号链接指向活跃 WAL 库时拒绝恢复；POSIX 上数据库/备份/恢复文件仅属主可读写；多进程并发错误 OTP 猜测被串行化在 5 次上限（独立 worker 进程 + 真实 SQLite 文件锁，不使用 mock 计时）。其中两条仅在 POSIX（权限位/符号链接）执行，Windows 上按平台跳过，因此当前 Windows 运行结果为 **52 tests / 50 pass / 2 skipped / 0 fail**；在支持符号链接且保留 POSIX 权限位的 Linux/macOS 上应执行全部 52 项。备份/恢复测试使用临时目录并清理；未使用真实浏览器自动化或 Docker 运行。

## 9. 生产部署清单与已知边界

### 本轮安全审计：已修复与残余风险

已确认并修复（均有上述回归测试）：

- **跨进程 OTP 尝试次数竞争（中）**：`checkOtpCode` 原来在事务外读取 `attempts`、比较后无条件 `attempts = attempts + 1`；多个服务进程可同时读到 `attempts=0` 并发起远超 5 次的猜测。现在读取、上限检查、HMAC 比较和失败计数在单个 `BEGIN IMMEDIATE` 事务内串行化，失败计数先提交再把错误抛给调用方（不会因回滚丢失计数）。单进程 Node 下原本同事件循环内同步执行，不会触发；多进程/多连接共享 SQLite 时会触发，单进程部署的约束见下文。
- **发起人自筹（中）**：`POST /projects/:id/support` 原来只检查项目状态/金额，不排除发起人本人，发起人可给自己下单以虚增 `raised/supporters/claimed`。现返回 `403 CANNOT_SUPPORT_OWN_PROJECT`；这是有意的行为变化，Android/调用方需提示“不能支持自己的项目”。历史已存在的自筹订单不删除，仍按原快照展示。
- **幂等 key 跨项目/档位/金额复用（低-中）**：同一用户把已有 `idempotencyKey` 用到另一个项目、档位或金额时，原来会返回旧订单且 `duplicate:true`，调用方可能误以为新支持已成功。现在这类请求返回 `409 IDEMPOTENCY_KEY_REUSED`；同一项目/档位/金额的真正重放仍返回原订单。`message/anonymous` 不作为绑定字段。这是有意的行为变化。
- **注销后仍被写入通知（低）**：用户注销保留了已发布评论/项目与已支付订单，之后别人回复其留言、项目更新按历史已支付订单广播、管理员审核其遗留项目时，`notifications.create` 原来仍会给 `status='deleted'` 的墓碑账号插入新行。现在 `NotificationService.create` 跳过已注销用户，广播计数不计入被跳过的接收者；启用/停用账号行为不变。剩余保留数据（评论/回复文本、订单快照、别人已收到的通知正文）见下文。
- **OAuth state 过期行不清理（低）**：`POST /auth/douyin/start` 未认证且每次插入一行，过期 `oauth_states` 永不删除。现在每次 start 先删除 `expires_at <= now` 的行，重放错误语义不变；活跃窗口内仍可被大量请求灌入（无全局限流），见残余风险。
- **备份/恢复同一底层文件保护不足（中，涉及数据丢失）**：原逻辑只比较 `path.resolve` 之后的字符串，硬链接、符号链接、Windows/macOS 大小写别名可绕过 `source !== destination` 检查；`--force` 备份可能删除/替换正在被服务写入的源库，`--replace` 恢复也可能把运行中的库当目标。现在 `isSameFile` 用真实路径 + 设备/inode 比较，并在替换前复检；硬链接/符号链接/大小写别名都拒绝，`restore` 也拒绝。另修复：restore 的 sidecar 检查现在会看备份路径真实路径的 `-wal/-journal`，避免符号链接指向活跃 WAL 库时只复制主文件而静默丢失已提交事务。
- **临时文件与数据库文件权限（低，本地信息暴露）**：数据库/WAL/SHM 及备份/恢复快照默认常为 umask 下的 `0644`，同机其他用户可读手机号、会话/OTP 哈希和私有内容；备份临时文件原先使用可预测的兄弟文件名。现在数据库及 sidecar 打开时尽量收紧为 `0600`；备份/恢复改用目标同目录的私有临时目录（`mkdtemp`，`0700`）并在校验前把快照设为 `0600`（不支持 POSIX 权限位的文件系统为 best-effort，不阻断备份）。

残余风险（未修复/无法在应用内完全解决，部署方负责）：

- **仍无全局/全端点限流与 WAF**：只有 OTP 请求有持久化手机号 + IP 限额。错误 OTP 现在每挑战最多 5 次（跨进程已串行化），但 `otp/request` 可被用来短信轰炸、耗尽共享 IP/NAT 额度、并使受害者待用验证码失效；手机号/IP 限额可被大量号码或 IPv6 地址轮换稀释；`/auth/douyin/start`、评论/回复/举报/点赞等写接口没有频率限制，可造成数据库增长或页面变慢。生产必须在 TLS 反代/网关做连接数、请求速率、请求体、超时与告警限制，并保留应用层限额。
- **无 MFA/无强管理员认证**：管理员只有手机短信 OTP（一次性验证码、5 次上限），没有 WebAuthn/硬件密钥/双人复核/最小权限角色；`ADMIN_PHONE` 的短信通道被攻破即可取得管理员。`/admin` 与公网 API 同源，必须用 VPN/IP allowlist/SSO/网关限制访问；不要把控制台直接暴露公网。管理员控制台 token 存在 `sessionStorage`（非 `localStorage`）；CSP、无内联脚本和全量 `textContent` 渲染已核对，但同源任意 XSS 或浏览器扩展仍可读取 token。
- **单管理员同角色治理**：`admin` 可以审核/下架/恢复自己发起的项目、处理自己提交的举报；本轮未改，因为单角色管理员本身就是可信运维主体，不是越权边界。需要分离职责时必须在角色/流程层增加第二审批人，而不是仅靠当前 `role=admin`。
- **自筹只阻止同一账号**：项目发起人不能直接支持自己的项目，但仍可用第二个手机号注册/借用账号“自购”，系统没有实名/KYC、设备指纹或关系图谱，无法完全阻止刷单/制造支持数；需要业务风控与实名/设备策略。历史自筹订单也未回滚。
- **下架/未公开内容不等于完全禁止触达**：`unpublish` 让项目从公开列表/详情/创建者主页/收藏与追更列表/精选位消失并禁止新支持，但所有者仍可对遗留项目改里程碑、发动态和发货提醒；动态/发货通知会发给此前收藏/追更/已支付（历史）用户，发货提醒对履约可能是必要的。隐藏项目的内容只对所有者/管理员可见；若产品要求下架后彻底禁言，应增加单独限制/停用账号，而不是把发布当公开泄露。
- **无限流/无分页的读取与留存**：评论列表和回复会返回项目下全部数据（仅受 1 MiB 请求体和单条长度限制），单用户评论/举报数量没有配额；通知列表只返回最新 60 条但历史行不自动清理；过期 session、`otp_rate_events`、审计/通知也随业务增长，均无保留期限/滚动清理。需要网关限流、业务配额和离线归档/保留策略；应用内没有队列或后台清理任务。
- **多进程约束**：OTP 计数/限额现用 SQLite `BEGIN IMMEDIATE` 串行化，但整体仍是单机单库、同步写模型；不是水平扩展架构。横向扩展或网络文件系统共享 SQLite 不保证锁/性能。仅单 Node 进程时原本就不存在跨进程 OTP 竞争；即使多进程已修复，仍建议单写者部署并监控 `SQLITE_BUSY`。
- **配置误用与密钥/环境依赖**：`NODE_ENV` 必须精确为 `production`（前后空白会 trim，大小写/拼写错误会启动失败，不会静默当生产）；若部署者忘设 `NODE_ENV=production`，会以开发默认运行并允许 mock SMS/固定验证码，因此这是部署红线。`TRUSTED_PROXY_HOPS` 必须与实际可信代理跳数一致，且 Node 必须只允许这些代理直连；否则 `X-Forwarded-For` 可被伪造绕过 OTP IP 限额。没有 PROXY protocol/客户端证书。`.env` 文件权限、`APP_SECRET` 随机熵、备份介质的访问控制和是否给 `HOST` 绑定公网地址，均由部署方负责；应用只做长度/占位符/HTTPS 等配置校验，不加密 SQLite 文件。`DATABASE_PATH=:memory:` 在生产校验中未被禁止（测试配置使用），误用会在重启后丢数据——生产必须用持久文件路径。
- **备份完整性的边界**：`integrity_check`/核心表校验保证“不是任意损坏文件”，但不是密码学签名；能写入备份文件的本地攻击者可替换为结构合法但内容被篡改的库，恢复前需靠文件系统权限、离线/可信介质与校验和（外部）保护。恢复仍要求停写/停服务，脚本无法可靠检测目标是否仍被另一个进程打开；硬链接到另一个目录中活跃 WAL 库的输入无法仅凭路径发现，必须传 `scripts/backup.mjs` 生成的独立快照。备份含手机号、OTP/session 哈希（不可直接使用但仍属敏感）、订单与内容；无加密、无内置保留/轮换策略。
- **注销不是全面物理擦除**：如正文所述，已注销用户的项目/订单/评论/回复/举报及审计保留为业务记录，作者显示为墓碑；其他用户已收到的回复通知正文（可能含原昵称/内容）、旧备份、外部短信/推送文本仍可能保留数据。仅 OAuth（无手机号）账号目前不能自助注销，需人工处理。OAuth（抖音）适配器仍为未联调 best-effort；OAuth state 未绑定客户端/设备会话，原生 App 场景下属于已知限制。
- **浏览器/管理后台残余**：管理后台没有独立域名、CSRF token 或每次操作的二次验证（Bearer token 不走 Cookie，跨站请求无法自动携带，故不是传统 Cookie CSRF，但 token 被同源 XSS/扩展窃取即可用）；`/admin` 资产公开可读（不含密钥/手机号），需靠网络层限制访问。OAuth 回调为 GET 且返回 JSON token，登录 CSRF/深层链接投递属于客户端接入时需评估的残余风险。未做真实浏览器自动化/Docker 运行验证（见上）。

上线前至少：

1. **HTTPS 反向代理/网关**终止 TLS，转发到 `HOST/PORT`；限制请求体、超时、连接数与请求频率；`PUBLIC_BASE_URL` 与实际 HTTPS 域名一致。本仓库不自动配置代理/WAF。管理控制台 `/admin` 与公网 API 同源暴露，务必在网关额外限制 `/admin` 访问（VPN / IP allowlist / SSO 等），并补充控制台安全定位中列出的控制。
2. 设置强随机 `APP_SECRET`（>=32 字符）、真实受控 `ADMIN_PHONE`、精确 `ALLOWED_ORIGIN`，`.env` 权限最小化、绝不提交；轮换密钥时注意现存 OTP 的 HMAC 也依赖该密钥。
3. 配置可用的真实短信路径：生产直接 `SMS_PROVIDER=mock` 被拒绝；`http/webhook` 需要你自己的供应商桥接 `SMS_WEBHOOK_URL`（+可选 token）。桥接服务需签名校验/防重放/脱敏日志，不在本仓库内。
4. **在实现真实支付适配器前，不要向生产用户开放支持购买**：生产不能选 sandbox，`wechat/alipay` 目前只是 503 占位。需实现支付意图、Webhook 验签、幂等、对账、退款与异常补偿，再替换同步 `charge` 调用模型。
5. 若要抖音登录：申请开放平台应用、配置三项凭证/回调域名，并按最新官方文档核对授权 URL、scope、token 与 userinfo 响应；当前只经过假 fetch 合约测试，不算已联调。若不需要，缺少配置即 503 是预期行为。
6. 接入真实推送前保持 `PUSH_PROVIDER=none`（或知道它不会发送）；通知仅站内落库。实现 FCM/APNs/厂商通道时应新增设备 token 注册、失效清理与异步重试，不要把当前 `log` 类当作生产推送。
7. 替换或加强内容审核：本地关键词表只能兜底；上线 UGC 前按适用法规与业务接入真实审核/举报响应机制。当前人工队列的“通过”不会发布已拦截内容。
8. 使用常驻进程管理器（systemd/容器等）并配置健康检查；本进程只提供基础 stderr 日志，不含指标、告警、日志轮转。审计表已持久化，可通过 API 与 `/admin` 的“管理员审计”分区读取。Dockerfile/Compose 只是样例，当前环境无 Docker CLI，未构建/运行，投入使用前须在目标 Docker 环境验证镜像、卷权限、健康检查与备份命令。
9. **备份与恢复演练**：使用 `scripts/backup.mjs` 生成单文件一致快照（含 WAL 中已提交帧），异地保存并定期轮换；用 `scripts/restore.mjs` 在**停止服务/停写**后恢复，非空目标必须显式 `--replace --confirm-replace`。恢复前先演练；不要只热复制主 `.sqlite`。旧备份中可能在保留期内仍含已注销账号数据，需按备份保留策略轮换/销毁。
10. 容量/进程模型：当前为单个 Node 进程 + SQLite 同步写入，支持单机多连接串行化事务；不是水平扩展架构。可信代理默认关闭（`TRUSTED_PROXY_HOPS=0`，XFF 被忽略）；若在反向代理后启用跳数，必须保证只允许代理直连 Node、正确设置跳数并使用覆盖式 XFF，否则可被伪造；代理侧限流/WAF 仍建议保留。
11. 真实支付/AI/推送/抖音的凭证与适配器、退款/对账、完整的管理员账号/角色管理（本版只提供受保护的普通用户停用/启用）、项目硬删除、内容审核供应商、监控告警、数据保留期限/全面法律擦除流程等不在本次交付内；账号导出自助与 OTP 二次验证的注销已提供，但采用墓碑化并保留交易/社区记录，不等同于对所有备份和第三方的物理擦除。`/me/creator-profile` 仅允许编辑 studio/specialty，`verified` 只能由内部数据流程维护。Android 接入同样待办。

本 README、OpenAPI 与测试是本次交付的事实边界；不要把“可配置名称/占位 provider”理解为已和第三方签约或已通过第三方生产验证。
