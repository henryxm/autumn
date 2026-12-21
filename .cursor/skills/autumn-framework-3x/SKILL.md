---
name: autumn-framework-3x
description: >-
  Autumn 3.0.0 line ONLY: JDK 17+, Spring Boot 3.5.x, MyBatis-Plus 3.x, jakarta.* namespace.
  Use on autumn branch 3.0.0 (artifact 3.0.0) or business apps pinned to that stack.
  NOT for Autumn 2.0.0 / JDK 8 / Spring Boot 2.7 / javax-only — use autumn-framework-2x on master.
  Enforces docs/AI_STANDARDS.md + docs/AI_INDEX_ANNOTATIONS.md + docs/AI_DATABASE.md (§3.1 SelectInLangDriver/BETWEEN/columnBetween) + docs/AI_DUAL_KEY.md: never combine @Column(isUnique=true) with field-level @Index (§10.2); single-field indexes on field @Index only not class-level @Indexes unless explicit (§10.2); @IndexField array order = DB column order (before ASC/DESC); channel/eq columns leftmost; preserve existing field @Index unless task explicitly says unused; optimize composite @Indexes order vs Dao; IndexOrder default ASC forever; DESC only on sort keys aligned to primary ORDER BY after EXPLAIN—never bulk-flip; index identity by definition fingerprint not name—rename-only uses RENAME INDEX; @IndexField.field prefer camelCase Java property (snake_case OK); index name max 64 truncate+WARN; optional where/include/parser/invisible/expression with defaults (dependents zero-change upgrade); autumn.table.index.rebuild-on-order-mismatch default true; IndexLimitGuard runtime limits (16 cols/dup/unknown/64 per table/key bytes/isUnique blank) WARN+skipEmit do not crash boot—see AI_INDEX_ANNOTATIONS §7.4; dual-key entities (auto Long id for gen CRUD only + biz uuid via UuidBased/SnowBased or UserBased/unique user or no second PK when user suffices; legacy entities default no retrofit unless task explicitly requires upgrade; never use id as association); entity-driven schema; Dao SQL only via MyBatis Provider (*DaoSql extends RuntimeSql);
  No hardcoded dialect quotes in Java (RuntimeSql quote/columnInWrapper or WrapperColumns per docs/AI_DATABASE.md §4.0);
  Prefer import over fully qualified class names unless name clash (docs/AI_CODE_STYLE.md §7);
  log.info/debug/warn/error must be one line, no line breaks in the call (docs/AI_CODE_STYLE.md §8);
  FreeMarker templates: docs/AI_STANDARDS.md §7 (HTML <!--<#if>--> per line, JS //<#if>, title bare inline FTL);
  Never reference Dao outside its ModuleService (access only via Service/baseMapper); entity business logic only in corresponding Service; Service must extend ModuleService; never inject any Dao from Controllers/Facades/other Services; entity Service overriding init() MUST call super.init() unless documented exception (AI_STANDARDS §13); entity Lombok @Getter/@Setter; logging @Slf4j (no LoggerFactory); codegen §11.0: replaceable, no proprietary logic in template products (empty shells excepted); required Entity/Service/Dao/Controller/ControllerGen; §11.2 pre-ZIP template Gen CRUD OK; no AI list/Pages; internal API RequestMapping module/entitylower; new open API POST /{module}/api/v1/{action} with *Request/*VO/@Valid; FORBID Map as Request/Response T on */api/v1/** and hand-written Rest facades (no Map/JSONObject/Object/Entity as T); Entity short name MUST be ≥2 PascalCase words (SignTaskEntity OK, TaskEntity BAD); query predicate columns default @Index/@Indexes; comment short title 2-8 chars; table prefix never in Entity class name; statics/pages/Site/PageAware.
  Read docs/AI_CODEGEN.md, docs/AI_DATABASE.md, docs/AI_DUAL_KEY.md, docs/AI_STANDARDS.md §4 §9 §10.2 §16. Bot/robot: read docs/AI_ROBOT.md + docs/AI_ROBOT_API.md (rbt_, Hook, message/push, cn.org.autumn.modules.bot); web 集成测试见 web/docs/INTEGRATION_TEST.md（基类 integration.base.IntegrationTest）。
  ALWAYS enforce AI_STANDARDS while coding (naming ≥2 words, no table-prefix in Entity class, default query indexes, Service cohesion, no Map on hand-written Rest) even if user never says 规范; phrases like 按照autumn框架规范/命名规范/索引规范/接口规范/开发约束 mean code has DRIFTED — enter remediation: full §16.3 checklist + prefer constraints-scan A1/A4/A5, fix before finish. See skill "默认合规与纠偏" and "约束扫描".
  OAuth/OPL/OPC: read docs/AI_AUTH_LOGIN_MODES.md first; classic RP bind client_web_oauth_bind (WebOauthBindService); OPC bind opc_connect_bind (ConnectBindService); callback uses establishSession not login(upstream).
  Triggers on cn.org.autumn 3.0.0, Spring Boot 3.5, JDK 17, ModuleService, EncryptModuleService, FieldEncrypt, isEncryptCacheField, encryptCache, RuntimeSql, PageAware, SpringDoc, bot, robot, rbt_, RobotHook, RobotMessageSubscriber, message/push, 字段加密, field encrypt, 加密缓存, OAuth, openId, unionId, WebOauthBind, ConnectBind, client_id, app_id, 授权登录, 账号绑定, uuid绑定, 站点门户, SITE_PORTAL_CONFIG, SiteLegalLinksHandler, FunctionQueue, FunctionQueues, 函数队列, LoopJob, JobDuty, JobDuty.LOCAL, ServerRole, ServerRole.LOCAL, Registry, cluster.html, 集群节点, 边缘节点, node-profile, autumn.node.registry, TagTaskExecutor, JobPhaseGate, redisTemplate.keys, KEYS, SCAN, redis.html, Redis timeout, QueryTimeoutException, 大键空间, redis运维, 按照autumn框架规范, 命名规范, 索引规范, 接口规范, 开发约束, 表前缀, Request Response.
---

# Autumn 3.x 框架开发（3.0.0 / 分支 3.0.0）

## 版本矩阵（本 Skill 唯一适用）

| 项 | 版本 / 约束 |
|----|-------------|
| **Autumn** | **3.0.0**（`cn.org.autumn:*:3.0.0`，**3.0.0** 分支） |
| **JDK** | **17+** |
| **Spring Boot** | **3.5.x**（以根 `pom.xml` 为准） |
| **MyBatis-Plus** | **3.x** |
| **命名空间** | **`jakarta.*`** |
| **2.x 线** | **禁用本 Skill**：Autumn **2.0.0**、JDK **8**、Spring Boot **2.7** 请用 **`autumn-framework-2x`**（**master**） |

业务工程须在 `AGENTS.md` 或首轮对话中写明依赖的 Autumn 主版本，避免 2.x / 3.x 规范混用。

## 何时启用

- 当前工作区是 **autumn 仓库且检出 3.0.0 分支**，或业务工程 **Maven 依赖锁定 `cn.org.autumn` 3.0.0**。
- 提到：`cn.org.autumn`、`ModuleService`、`gen`、`Dao`、`Provider`、`RuntimeSql`、`DatabaseType`、`statics`、`pages`、`Site`、`PageAware`、`autumn.table` 等，且 **栈为 JDK 17+ + Boot 3.5**。
- 提到：**机器人 / Bot / `rbt_` / Hook 回调 / `message/push` / `cn.org.autumn.modules.bot`**（见下文 **机器人模块**）。

## 默认合规与纠偏（硬性）

**日常开发（默认）**：写实体 / Dao / Service / Controller / 对外 API 时**始终**遵守 **`docs/AI_STANDARDS.md` §2～§15**（命名 ≥2 词、表前缀不进类名、查询列默认索引、业务落对应 Service、手写 Rest 禁 Map 等）。**不要求**用户先说「按规范」；未提及也不能降级执行。交付前对改动范围默读 **§16.3 清单**。

**纠偏模式（触发词）**：出现 **按照 autumn 框架规范**、**按 Autumn 规范**、**开发约束**、**命名规范**、**索引规范**、**接口规范**、**实体命名**、**表前缀**、**Request/Response**、**约束扫描**、**规范体检**、**AI_STANDARDS** 等，表示**已经跑偏**——须对触及模块做 **§16.3 全面核对并修正**（不得只改一处命名），**宜跑** `constraints-scan`（A1/A4/A5 + 分层），**先改违规再结束**。触发词**不是**「才开始遵守」的开关。

权威：**§2.1、§4、§9、§10.2、§16**。

## 约束扫描（纠偏 / CI 时）

**默认**：日常合规靠写代码时遵守规范 + §16.3 默读；**不必**每轮自动跑全文 `constraints-scan`。

**何时执行脚本**：纠偏触发词命中、用户明确要求规范体检 / 约束扫描、或 CI/合并门禁需要脚本结果时，在任务根目录实际执行（勿只读文档代替执行）。

1. **命令**  
   - 本仓库：工作区根执行 `bash scripts/constraints-scan`（或 `bash scripts/constraints-scan .`）。  
   - 业务仓库且并列 clone 了 autumn：`bash ../autumn/scripts/constraints-scan /path/to/business-root`（路径按实际调整）；若无脚本则从 autumn 仓库拷贝。  
   - **依赖**：**`rg`（ripgrep）**；可选 **`AUTUMN_SCAN_SKIP_GEN=1`**、**`AUTUMN_SCAN_EXTRA=1`**、**`AUTUMN_SCAN_SKIP_REDIS=1`**（见脚本头注释）。

2. **解读输出**  
   - 按分组 **A～J** 阅读（H 为 Redis TTL，J 为禁止 `.keys(`）；对照 **`docs/AI_DATABASE.md` §8.5**、**`docs/REDIS_KEYS_AND_SCAN.md`** 与 **`docs/AI_STANDARDS.md`**。  
   - **区分**真实违规与误报（注释、测试、`target/`、历史生成代码等）。**F 组**仅为 gen 清单，**不计入** TOTAL。

3. **修复与收尾**  
   - 任务范围内可确定的违规：**直接改代码**；超出范围的在回复中**写明残留风险**。  
   - 若本次已跑过扫描且改过相关文件，可**再跑一次**确认未引入新的可修复项（仍属按需，非默认）。

## 文档加载顺序

所有 `AI_*.md` 均在仓库 **`docs/`** 下。本仓库内用 `@docs/...`；业务工程与 autumn 并列时用 `@../autumn/docs/...`（见 `docs/AI_INDEX.md` §4）。

1. `docs/AI_INDEX.md` → 2. `docs/AI_BOOT.md` → 3. `docs/AI_MAP.md` → 4. **`docs/AI_STANDARDS.md`**（强制全文，含 §8～§14）  
5. **`docs/AI_DATABASE.md`**（多库、`DatabaseType`、**§3.1 比较符/`SelectInLangDriver`/`columnBetween`**、**§4.0 方言写法**、`WrapperColumns`、`RuntimeSql`、Dao **必须** Provider）  
5b. 分析或实现分页接口：**`docs/AI_PAGE.md`**（入参 `Page`/`UPage`，出参 `Pages`/`EPages`；禁止自定义分页）  
6. 新模块 / 代码生成 / 搭骨架：追加 **`docs/AI_CODEGEN.md`**、**`docs/AI_DUAL_KEY.md`**（双键、`UserBased`、业务 `user` 可存真人或机器人 uuid）  
按需：`docs/AI_POSTGRESQL.md`、`docs/AI_TEMPLATES.md`、`docs/AI_CRYPTO.md`、**`docs/AI_FIELD_ENCRYPT.md`**（实体字段存储加密、`EncryptModuleService`）、`docs/AI_DISTRIBUTED_LOCK.md`、**`docs/AI_ASYNC_TASK.md`**（**`TagRunnable` / `FinishStatus` / `onFinished`**、内存队列 drain 状态机）、**`docs/AI_FUNCTION_QUEUE.md`**（**`FunctionQueue` / `FunctionQueues`**、≤1min DB 串行投递、运维页）、**`docs/REDIS_RESILIENCE.md`**（Redis 熔断与分布式锁稳健性）、`docs/REDIS_STANDALONE.md`、**`docs/REDIS_TTL_GUIDE.md`**（Redis TTL / `RedisExpireUtil`）、**`docs/REDIS_KEYS_AND_SCAN.md`**（**禁止 KEYS、推荐 SCAN**）、**`docs/INSTALL_MODE_CONDITIONAL.md`**（安装向导 **`autumn.install.wizard`**、**§0 占位默认 H2 / 可选 mysql**）等。

涉及「终止会话 / 记住我阻断 / 会话过期重登守卫」时，追加阅读 **`docs/AI_SESSION_GUARD.md`**（`ForceLogoutRememberMeManager`、`ShiroSessionService`、`/sys/session/self/*`、`autumn-session-guard.js`）。

涉及 **`asyncTaskExecutor`、内存待处理队列、本机 DISPATCHING/IDLE 闸门** 时，必读 **`docs/AI_ASYNC_TASK.md`**（勿与 **`BaseQueueService`** 持久化队列混淆）。

涉及 **`FunctionQueue` / `FunctionQueues`、≤1 分钟 LoopJob 写库迁出、函数队列运维页** 时，必读 **`docs/AI_FUNCTION_QUEUE.md`**（与实现对齐；勿与 `TagTaskExecutor` / `BaseQueueService` 混用语义）。

涉及 **集群节点 / JobDuty.LOCAL / ServerRole.LOCAL / Registry / `cluster.html` / 边缘专岗** 时，必读 **`docs/AI_CLUSTER_NODE.md`**（用法与完整性）；细则见 `AI_NODE_PROFILE` / `AI_SERVER_ROLE` / `AI_CLUSTER_JOB_ORCHESTRATION`。摘要见下文 **集群节点**。

## 集群节点（JobDuty.LOCAL / ServerRole.LOCAL / Registry）

详情只维护在 **`docs/AI_CLUSTER_NODE.md`**。Agent 改相关代码时遵守：

| 要点 | 约定 |
|------|------|
| 双轴 | 任务用 `JobDuty`（含 **LOCAL** 本机锁）；节点用 `ServerRole`（含 **LOCAL**） |
| LOCAL 专岗 | 含 LOCAL、无 JOB、非 unrestricted → 跳过 SINGLETON/SEQUENTIAL；宽松下 ALL 仍跑 |
| Registry | 未配 `autumn.node.registry` 时跟随 `autumn.redis.open`；无 Redis/Redisson 则 inactive + 一次 info，**不阻断启动** |
| 写盘 | 只覆盖框架键；扩展顶层键保留；`labels` patch 合并 |
| 管理 | `cluster.html` + `/sys/node/*`；JobDuty 运维用 `loopjob.html` |
| 禁止 | LOCAL 做成集群 Redis 锁；远程 `reset-uuid`/`home`；无 Redis 时臆造集群编排 |

**注意**：文档或示例若与 **Boot 3 / Jakarta / MP3** 或本分支 **`pom.xml` / `application.yml`** 不一致，以**仓库当前实现**为准。

## 机器人模块（Bot / 开放 API）

**区分两类任务**（勿混读文档重点）：

| 任务 | 必读文档 | 代码位置 |
|------|----------|----------|
| **业务系统 HTTP 对接** | **`docs/AI_ROBOT.md`** + **`docs/AI_ROBOT_API.md`** | 仅调 `{ORIGIN}/robot/api/v1/*` |
| **Autumn 内扩展**（改 bot、Subscriber） | 上列 + **`docs/AI_STANDARDS.md`** + **`docs/AI_DATABASE.md`** + **`docs/AI_CODEGEN.md`** | `autumn-modules` → **`cn.org.autumn.modules.bot`**（表前缀 **`bot_`**） |

**3.x 实现要点**（相对 2.x master 合并后）：

- **命名空间**：`jakarta.servlet.*`、`jakarta.validation.*`；实体 **`com.baomidou.mybatisplus.annotation.*`**（非 `annotations`）。
- **鉴权**：`ShiroConfig` 将 `/robot/api/v1/**` 设为 `anon`；`@Authenticated` + **`UserContextArgumentResolver`** + **`UserContextService`**（`Token` / `X-Robot-Token`）。
- **账号**：`AccountHandler.User#isRobot()`；人类用户 UUID 用 **`UuidNamespaceService`**（勿在 3.x 新代码里裸 `Uuid.uuid()` 造 sys_user）；业务表泛化 **`user`** 列可存 **`sys_user` 或 `bot_robot` 的 uuid**（见 **`docs/AI_DUAL_KEY.md` §1.1**）。
- **配置**：`SysConfigService.ROBOT_QUOTA_CONFIG` → **`RobotQuotaConfig`**；JSON 序列化用 **`GsonConfig.getGson()`**。
- **令牌轮换**：`RobotTokenService.rotateIssue` 清理已作废行用 **SELECT + `deleteById`**（兼容 H2，勿依赖 `DELETE … ORDER BY LIMIT`）。
- **集成测试**：`web` 模块 **`IntegrationTest`**（`@TestInstance(PER_CLASS)`）+ `application-it.yml`；`mvn -pl web -am test -Pintegration -DskipTests=false`（见 **`web/docs/INTEGRATION_TEST.md`**）。

**对接纪律（摘要）**：

- **用户令牌**：管理 API（除 `message/push`）；**禁止** `rbt_`。
- **`rbt_`**：仅 **`POST .../message/push`**；头 **`X-Robot-Token`**。
- **`disable`**：作废该机器人全部 `rbt_`（再 push 为鉴权 `-10000`）。
- Hook 验签：`HMAC_SHA256(timestamp + "." + body)`，**原始 body**。
- 扩展点（`autumn-lib`）：`RobotMessageSubscriber`、`RobotHookDispatch`。

涉及 **支付密码 / `PayPinVerifier` / `modules.safe`** 时，追加 **`docs/AI_SAFE_CREDENTIAL_INTEGRATION.md`** + **`docs/AI_SAFE_CREDENTIAL.md`**。摘要：`POST /safe/api/v1/*`、`SafeConfig`、`gate/assess` → `PayPinVerifier`、错误码 838～852；**`jakarta.*` / MP3 / `lang3`**。

涉及 **实体字段存储加密 / `@FieldEncrypt` / `EncryptModuleService`** 时，必读 **`docs/AI_FIELD_ENCRYPT.md`**（§0 易混概念；§7 **`@Cache` 加密缓存**；**`jakarta.*` / MP3**；与 **`docs/AI_CRYPTO.md`** 传输加密独立）。
**`sys_config` 读写只经 `SysConfigService` 标准方法**：优先短名 **`str` / `bool` / `num` / `json` / `jsonOrNull` / `has`**（长名 `getValue`/`getBoolean`/`getInt`/`getConfigObject*`/`hasKey` 仍可用）；写入用 **`updateValueByKey` / `save` / `update`**；**禁止** `getByKey(...).getParamValue()` 或手写 Gson 解析 `paramValue` 作为业务取值（§3.2）。

涉及 **授权登录 / OAuth / 开放平台 / 账号绑定** 时，**先读 **`docs/AI_AUTH_LOGIN_MODES.md`**（双轨总览），再按角色追加 **`docs/AI_OAUTH_INTEGRATION.md`**（方式一 uuid）或 **`docs/AI_OPC_INTEGRATION.md`** + **`docs/AI_OPL_INTEGRATION.md`**（方式二 openId）；见下文 **授权登录与账号绑定**（3.x 与 2.x **业务语义一致**，包名为 **`jakarta.*`**，以 **3.0.0** 分支代码为准）。

涉及 **授权 scope 目录 / authorize 文案 / `auth_scope_def`** 时，追加 **`docs/AI_AUTH_SCOPE.md`**（`AuthScopeCatalog`、`ScopeDefinitionEntity`、`login.html` 统一授权 UI）。

涉及 **站点门户 / 登录页备案·法律链接** 时，按需读 **`docs/AI_SITE_PORTAL.md`**。

## 授权登录与账号绑定（OAuth uuid / 开放平台 openId）

**两套并行体系，互不替代**（勿混 `client_id` 与 `app_id`、勿混 `/oauth2/*` 与 `/open/oauth2/*`）。

| 维度 | **方式一 · 经典 OAuth** | **方式二 · 开放平台 OPC** |
|------|-------------------------|---------------------------|
| 模块 | `oauth`（AS）+ `client`（RP） | `opl`（AS）+ `opc`（RP） |
| 凭证 | `client_id` / `client_secret` | `app_id` / `app_secret` |
| 上游用户标识 | **`uuid`**（userInfo） | **`openId`**（+ **`unionId`** 跨应用） |
| RP 绑定表 | **`client_web_oauth_bind`** | **`opc_connect_bind`** |
| 绑定键 | **`authentication`** + **`upper`** → **`user`** | **`connectApp`** + **`openId`** → **`user`** |
| 编排 | `WebOauthLoginService` | `ConnectLoginService` |
| 绑定解析 | `WebOauthBindService.resolveAndBind` | `ConnectBindService.resolveAndBind` |
| 回调 | `/client/oauth2/callback` | `/open/oauth2/callback` |

**共用纪律（改绑定/登录必守）**：

- 绑定关系 **只写独立绑定表**，**禁止** 在 `SysUserEntity` 上存上游关联。
- 回调链路：**换票 → userInfo → `resolveAndBind` → `UserProfileService.establishSession`**（已登录同用户时内部 NO-OP）；**禁止** `login(upstreamProfile)` 用上游 uuid/openId **直接建号**。
- **新用户**：本地 **`UuidNamespaceService.allocate()`**；经典 OAuth 用户名 `oauth_{upper前缀}`（冲突 `_1`…重试）；OPC 见 `OpcConstants.AUTO_REGISTER_USERNAME_PREFIX`。
- **冲突**：拒绝自动改绑；经典 OAuth 走冲突错误页 + `POST /client/oauth2/bind/unbind`；OPC 走冲突错误页 + `POST /open/oauth2/bind/unbind?appId=...`。
- **Dao**：绑定查询 **仅** `@SelectProvider` + `*DaoSql extends RuntimeSql`（如 `WebOauthBindDaoSql`）。

**方式一 · 经典 OAuth RP 要点**：

- 实体 **`WebOauthBindEntity`**：字段 **`user`**（本地 uuid，紧跟 `id`）、**`authentication`**、**`upper`**；**无** 行级 `uuid`；类级 **`@Indexes`** 双唯一 `(authentication,upper)`、`(authentication,user)`。
- **勿假设** `local.user == upstream.uuid`；仅懒迁移兼容历史同 uuid。
- **同实例 AS+RP 幂等**：`isSameInstance` 且 upstream uuid 在本地已存在 → 绑定 `upper→upstream`，**不依赖 Session**（对齐 OPC `platformUser`）；`idempotent=true` 表示绑定 NO-OP。
- **userInfo 传参**：`WebAuthenticationEntity.userInfoDelivery` = `legacy` / `bearer`；空则同实例 **legacy**、跨实例 **bearer**（`WebOauthBindSupport.resolveUserInfoDelivery`）。
- 管理页 **`client/weboauthbind`**（gen CRUD，排查/解绑；日常绑定走回调，勿手工写冲突数据）。

**方式二 · 开放平台 OPC 要点**：

- **`ConnectBindEntity`**：`connectApp` + **`openId`** 唯一；**`(connectApp, user)`** 唯一；**`unionId`** 存绑定行；**`user`** 为本地 uuid。
- userInfo 固定 **Bearer**（`ConnectOauthService`）；**同平台**额外直调 **`OpenPlatformService.resolvePlatformUserUuid`**（不经 HTTP，不依赖 OPC Session）。
- **同平台幂等**：`appId` 在本地 OPL 注册 → 首次绑定 `openId→platformUser`；重复授权 **idempotent**，不重复建号；`establishSession` 始终调用。
- **跨平台首次授权**：未登录且无绑定时 **`BIND_CHOICE_REQUIRED`** → `/open/oauth2/bind/choice`（用户自选创建或登录绑定）。
- OPL 侧 **openId 按 app 隔离**，**unionId 按 account 共享**（`OpenIdentityService` / `OpenUnionService`）。

**Scope 目录（OAuth / OPL，详见 `docs/AI_AUTH_SCOPE.md`）**：

| 项 | 约定 |
|----|------|
| 内存模型 | `AuthScopeDef`（lib catalog 条目，**非** DB 实体） |
| DB 实体 | **`ScopeDefinitionEntity`** → 表 **`auth_scope_def`**；Service **`ScopeDefinitionService`**（`syncBuiltins` / `refreshCatalog`） |
| 文案唯一源 | **`AuthScopeCatalog.labels()`** → Model **`scopeLabels`**（`AuthPageSupport.prepareAuthorizePage`） |
| `basic` 展开 | OAuth：`identity+profile`；OPL：`openid+unionid+profile` |
| 统一 label | `profile`/`phone`/`email`/`verified`/`status` 两轨中文一致；OPL **`email`** 已纳入 userInfo |
| 身份 code | OPL 为 **`unionid`**（**无** `union` 兼容归一） |
| authorize UI | **`login.html`**（`oauthAuthorize` / `oplAuthorize`）；片段 `_scope_perm_list.html`；**勿**恢复已删 `opl/authorize.html` |
| 管理 | **`authscopemanage.html`** + **`/oauth/admin/scopes/*`**（`ScopeDefinitionAdminController`）；gen **`scopedef.html`** 仅审计 CRUD |
| 解析 | authorize：`resolve` → 未知 code **`invalid_scope`**；发码/QRC：`resolveBounded` 静默剔除 |

**实现索引**：`docs/AI_AUTH_LOGIN_MODES.md` §10.2～§10.4；scope 细节 **`docs/AI_AUTH_SCOPE.md`** §4～§10；经典绑定参考 `ConnectBindService` 对标实现。

## 字段存储加密（at-rest）

| 任务 | 必读 |
|------|------|
| **新增 `@FieldEncrypt` 实体** | **`docs/AI_FIELD_ENCRYPT.md`** §0～§2.4 |
| **`@Cache` + searchable 加密字段** | 上列 **§7**（实体双 `@Cache`、Service、`getCache` / `getNameCache("hash", …)`） |
| **运行时开关 / 加解密测试** | §1～§4 + **`fieldencrypt.html`** / `FieldEncryptAdminController` |

**纪律（摘要）**：

- 默认 **`ModuleService`**（零加解密、零加密缓存）；实体含 `@FieldEncrypt` → **`EncryptModuleService`**（MP3 `BaseMapper` / `Wrapper` / `IPage`）。
- **`baseMapper` 直查** → **`afterRead(...)`**（实体）或 **`afterReadMap` / `afterReadMaps` / `afterReadScalar(s)`**（Map/标量）；`searchable=true` → 手写 `{field}Hash` + `@Column`（hash **64**；加密列 **≤255 自动扩 1024**）。
- 列表条件：仅 **`EncryptModuleService#tryHashQueryCondition`**（`ModuleService` 走原列映射）。
- **`@Cache` + 加密**：searchable 字段与 hash 列各标 `@Cache`（hash 列 `name = FieldEncryptService.HASH_CACHE_CHANNEL`）；调用方 cache key 用**明文**或 **hash hex**，miss 回源由框架 hash 盲查（§7.2）。
- **`BaseCacheService` 不依赖 `FieldEncryptService`**；加密缓存钩子在 **`EncryptModuleService`** 覆盖：`isEncryptCacheField` / `isEncryptCacheNaming` / `isEncryptCacheEntity`、`tryEncryptCacheEq`（**`QueryWrapper`**）、`mirrorEncryptCache`、`encryptCacheEvictionKeys`、`encryptCacheEvictionValue`（§7.4）。**勿**在基类或 `ModuleService` 子类手写平行逻辑。
- 约束单测：`FieldEncryptConventionTest`；缓存：`FieldEncryptCacheTest`。

## 规范开发三步（与 `docs/AI_CODEGEN.md` 一致）

1. **先实体**：按 `docs/AI_STANDARDS.md` 建实体（**`@Getter`/`@Setter`**，禁手写 getter/setter 与表实体 `@Data`）；**`@Cache` / `@Caches`**；业务 Service **必须** **`ModuleService`**（含加密则 **`EncryptModuleService`**）；**实体相关业务只写该 Service**；需日志用 **`@Slf4j`**；勿自建平行缓存/队列/`LoopJob`。
2. **生成**（**`docs/AI_STANDARDS.md` §11**）：§11.0 可替换·禁特有逻辑·空壳除外；必产 Entity/Service/Dao/Controller/ControllerGen；§11.2 未 ZIP 可预演模板 Gen；**禁 AI** 写 list/Pages。
3. **后业务**：**与实体相关的全部业务逻辑**在对应 **Service**（§2.1）；对内薄 Controller / 对外 Api Controller 只编排；`pages` + `site/*Site` + `@PageAware`。

## 对内 / 对外 API（§3～§4）

- **对内**：`@RequestMapping("{module}/{entitylower}")` + `extends *ControllerGen`（例：`auth/scopedefinition`）；页面调用接口写该 Controller。
- **对外（新）**：独立 Controller；**`POST /{module}/api/v1/{action}`**；入参 `*Request`、出参 `*VO`；`@Valid @RequestBody Request<…>`；历史 URL 不动。
- **硬性**：`T` **禁止** `Map`/`Map<String,*>`/`JSONObject`/`Object`/`Entity`；**禁止** `@RequestBody Map` / `Request<Map>` / `Response<Map>`；CA 回调可裸 `*Request`；新接口默认非 Compatible；禁裸 `setCode(-1)`；写接口禁 blanket Shiro anon。
- **表名前缀 / ≥2 词**：见 §9；查询谓词列默认索引见 §10.2。

## 实体与数据库（§8～§10）

- 框架扫描 + **`autumn.table.*`** 对齐表结构；**禁止**常规 **`DDL .sql`**。
- **表名/类名（强制）**：见 **`docs/AI_BOOT.md` §3.2**、**`docs/AI_STANDARDS.md` §9**。摘要：`{模块名}_` + 类名去 `Entity` 蛇形；表名仅 **`@TableName`**；**表前缀不进 Entity 类名**；去掉 `Entity` 后 **≥2 个 PascalCase 词**（禁 `TaskEntity`）；`comment` 短标题 **2～8**；查询谓词列默认 `@Index`/`@Indexes`。示例：`PayUserPinEntity` + `safe_pay_user_pin`；`SignTaskEntity` + `esign_sign_task`。
- **`@Column.comment`**：简介名互异（§10.1）；**`isUnique=true` 禁止再字段级 `@Index`**（§10.2）；**单字段索引用字段级 `@Index`**，类级 **`@Indexes` 仅组合索引（≥2 列）**（§10.2）；**组合索引列序优先**（等值→范围→排序；频道/开关等值列必须靠左）；**默认 ASC**；**`IndexOrder.DESC` 仅排序键且对齐主 `ORDER BY`**（ASC 上 DESC 查询可用反向扫描；混合序/热点才显式 DESC；禁止无 EXPLAIN 批量改方向）；**既有字段级 `@Index` 默认保留**（禁止因组合最左覆盖而批量删除）；优化重点为**组合 `@Indexes` 列序对齐 Dao**。**查询即索引**（方法空 `@Index` + `IndexedSelect`）与 Entity `@Indexes` **双轨常开**；同一索引二选一、同指纹以查询即索引为准。**AI 必读** **`docs/AI_INDEX_ANNOTATIONS.md` §1**。硬性纪律 **`docs/AI_STANDARDS.md` §10.2**；模式/PR 清单同 **`AI_INDEX_ANNOTATIONS.md`**。
- **双键**：第二主键按需 **`uuid`** / **`UserBased`** / **无（§3.4 仅 `user`）**；业务 **`user`** 可存 **`sys_user` 或 `bot_robot` 的 uuid**。**存量实体默认不升级**（**`docs/AI_DUAL_KEY.md` §1.2**），除非任务明确要求。详见 **§1.1、§3**。

## 多库与 SQL（与 `docs/AI_DATABASE.md` 一致）

- 默认业务 SQL / Wrapper 对 **`DatabaseType` 全量兼容**；单库例外须 JavaDoc 标明。
- **禁止硬编码方言**：表/列/排序/Map 键不写死 `` ` `` / `"` / `[]`；Provider 用 **`RuntimeSql#quote` / `columnInWrapper`**；未继承 **`DialectService`** 时用 **`WrapperColumns`**（**`columnInWrapper`**、分页排序 **`orderByColumnExpression`**、Map 等值 **`entityWrapperAllEqQuoted`** 等，见 **`docs/AI_DATABASE.md` §4.0**）。
- **import 优先**：除非**类名冲突**，**禁止**在方法体/字段等处写全限定类名；**必须** `import` 后用短类名（**`docs/AI_CODE_STYLE.md` §7**）。**改 Java 后跑** `bash scripts/check-java-fqn`；合法冲突登记 **`scripts/fqn-allowlist.txt`**。
- **日志单行**：`log.trace` / `log.debug` / `log.info` / `log.warn` / `log.error` **整条调用一行写完**，**禁止**为日志实参换行（**`docs/AI_CODE_STYLE.md` §8**）。
- **Dao**：新代码 **禁止** 注解内联 SQL；**必须** `@SelectProvider` + **`*DaoSql`**，推荐 **`extends RuntimeSql`**。 `@Lang(SelectInLangDriver)` 比较符见 **`docs/AI_DATABASE.md` §3.1**（闭区间优先 `columnBetween`/`BETWEEN`；驱动 XML 转义防 `<=` SAX）。
- **Wrapper**：安全谓词 only；复杂场景 **Dao + Provider**（见 **`docs/AI_DATABASE.md` §4～§5**）。
- 升级体检：**`scripts/autumn-dependency-scan.sh`** + **`docs/AI_UPGRADE.md` §3.3**；存量 Wrapper/Service 手写引号对照 **`docs/AI_DATABASE.md` §8.1** 与 **§8.5** `rg` 示例。

## 生成层与业务（§11）

- **§11**：§11.0 可替换·禁特有逻辑·空壳除外；必产文件见 §11.1；§11.2 可预演模板 Gen；禁 AI 写 list/Pages。
- **业务唯一落点 `*Service`**；对内薄 **Controller**；对外独立 Api Controller；实体 **`@Getter`/`@Setter`**；日志 **`@Slf4j`**。

## SQL 与 Dao（§12～§13，摘要）

- **Provider**  mandatory for new SQL；配合 **`docs/AI_DATABASE.md`**、**`docs/AI_POSTGRESQL.md`**（PG）。
- **对外禁止直接引用 Dao**：仅所属 **`ModuleService` 经 `baseMapper` 持有**；Controller / Facade / 他域 Service 等**只注入 Service**（**`docs/AI_STANDARDS.md` §13**）。
- **实体 Service 覆写 `init()`**：除非文档化例外，**必须** **`super.init()`** 后再写种子/回填（菜单/多语言；**`docs/AI_STANDARDS.md` §13**、**`docs/AI_MAP.md` §2.7**；扫描 **C2**）。
- **`@Transactional`**：写路径在实体 Service；编排在 Facade；只读默认不加。

## Redis 与框架 `RedisConfig`

- **`cn.org.autumn.config.RedisConfig`**：`@Configuration`；**`@Autowired(required = false) RedisConnectionFactory`**；**`@Bean`**：`RedisTemplate`（`@Primary` + JSON）、**Ops**；**不**使用 **`@ConditionalOnBean(RedisConnectionFactory)`**、**不**使用 **`@AutoConfigureAfter`**；**不**列入 **`spring.factories` → `EnableAutoConfiguration`**，随 **`cn.org.autumn`** **组件扫描**加载。
- **`autumn.redis.open`**、EPP 与 **`spring.redis.*`**：**`docs/REDIS_STANDALONE.md` §1、§2**；业务 **模式 A / B**：**§3、§8**；升级清单：**`docs/AI_UPGRADE.md` §2.2 行 7**。
- **`RedisResilience`**、**`DistributedLockService`**、**`TagRunnable` / `LockOnce`**：**`docs/REDIS_RESILIENCE.md`**、**`docs/AI_DISTRIBUTED_LOCK.md`**、**`docs/AI_ASYNC_TASK.md`**。
- **TTL / `RedisExpireUtil` / Redisson ↔ SDR 对齐**：**`docs/REDIS_TTL_GUIDE.md`** + **`docs/REDIS_REDISSON_SPRING_DATA.md`**（可选 **`scripts/constraints-scan --redis-expire-only`** 或全文 **H 组**）。
- **禁止 `KEYS` / 批量扫描**：**禁止** **`redisTemplate.keys` / `stringRedisTemplate.keys`**；按前缀删/列举用 **`SCAN` + Cursor + 分批**；业务单键走 **`RedisKeys` / `RedisUtils` / `CacheService`**；运维大库见 **`docs/REDIS_KEYS_AND_SCAN.md`**；合并前 **`constraints-scan --redis-keys-only`**（**J 组**）。

## 异步任务与 `onFinished`（`TagRunnable`）

- 注入 **`TagTaskExecutor`**（常名 `asyncTaskExecutor`）；业务写在 **`exe()`**，**禁止**业务侧直接调用 `exe()`。
- **`onFinished(FinishStatus)`**：任务结束必调一次（`COMPLETED`/`FAILED`/`SKIPPED`/`NOT_DISPATCHED`）；**本机调度闸门在 `onFinished` 释放**，不要只在 `exe()` 的 `finally` 释放。
- **本机相位**：使用框架 **`JobPhase`** + **`JobPhaseGate`**（`IDLE`/`DISPATCHING`），勿在业务 Service 内重复定义私有 enum。
- **内存队列 drain**：`TagRunnable` + `@TagValue(lock=false)` + `exe()` 内 **`withLockOrFallback*`**；**不要**对 drain 用 `LockOnce`。
- **`execute` 返回 `boolean`**：`false` 时已 `NOT_DISPATCHED`；可配合 `LoopJob` 做积压补偿。
- **`LoopJob` 秒级 / ≤1 分钟**：回调只做快速投递与本机轻量清理；**禁止**在 `onXxx` 内读写 **DB**（及文件 / Redis 重 IO）或跑复杂业务。
  - **回调内有 DB、要简单串行滚动** → **`FunctionQueues.offer(...)`**（常驻单 worker，见 **`docs/AI_FUNCTION_QUEUE.md`**；框架 wall / `UserProfileService` 等已迁）。
  - **业务 map + 单飞 / 监控 UI** → **入队 + `TagTaskExecutor` drain**（**`docs/AI_ASYNC_TASK.md` §4.1**）。
  - 禁止私建 `ScheduledExecutorService`；大批量写库须**分批再 offer**（共享串行槽）。
- 详见 **`docs/AI_ASYNC_TASK.md`** §4、§4.1；函数队列专项 **`docs/AI_FUNCTION_QUEUE.md`**。

## 全局函数队列（`FunctionQueue`，3.0.0）

- **类**：`FunctionQueue` / `FunctionQueues`（`autumn-lib`）；运维 **`/sys/functionqueue/*`** + **`functionqueue.html`**。
- **默认**：软容量 10000（`LinkedBlockingQueue` 永不换实例）、`REJECT`、同名排队去重、历史 500、慢任务 30s、**硬超时 60s + 废弃宽限 5s + 1s watchdog**；`offer` 带 `CrudGuard` 快照。
- **规则**：≤1min 且同步 DB → 只 `offer`；无 DB 不迁。共享一条 worker，禁止单帧扫全表。
- **防卡死**：超时 interrupt → 无效则硬废弃换 worker；管理端 `recover` 可立即废弃当前任务。空闲 `take` **不算**卡死（避免定时 offer 刷 WARN）。网络调用应自带 I/O timeout。
- 必读：**`docs/AI_FUNCTION_QUEUE.md`**（与实现对齐）。

## 分布式执行与加锁（新增）

- 涉及跨节点互斥、定时任务防重入、热点写入串行化时，必须优先复用框架锁能力。
- **已继承 `ModuleService` / `BaseService`**：直接使用 **`DistributedService`** 的 `withLock*` 能力（`withLock` / `withLockRetry` / `withLockOrFallback`）。
- **未继承框架基础能力**（独立组件、监听器、过滤器等）：直接注入 **`DistributedLockService`**。
- 配置来源统一走后台 **`DistributedLockConfig`**（键 `DISTRIBUTED_LOCK_CONFIG`），通过 `sysConfigService.getObject(...)` 获取对象配置，不走环境变量。
- **Redis 与熔断**：见上一节 **Redis 与框架 `RedisConfig`**；**`RedisResilience`** 细节见 **`docs/REDIS_RESILIENCE.md`**。
- 默认策略：严格模式优先（锁竞争失败抛错）；需要服务降级时显式使用 `withLockOrFallback` 或开启配置降级。
- 抗雪崩策略：锁竞争重试必须使用“有限重试 + 随机退避”（`withLockRetry`），禁止业务自旋热重试。

## 资源与页面（§14）

- **`resources/statics/`** 公共静态；新后台页 **`pages/`** + **`site/*Site`** + **`@PageAware`**；管理全表页 **`admin=true`**。
- **gen / 管理 API 门禁**：`GenAdminAccessAspect` 织入 `*..modules..controller..*` / `*..controller.gen..*`（不限 `cn.org.autumn`）；强制**系统管理员**；管理 IP（`wall_ip_admin_white`）受 **`SECURITY_OPS_CONFIG.adminIpEnable`** 控制（**默认关**，wall 可开；关须 clearToken）；豁免 usr/safe/bot/qrc 或 `selfGenModules`；手写管理模块用 SPI **`managedModules()`**；异形包薄切面委托 **`enforceAdminIpApiIfRequired`**。详见 **`docs/AI_STANDARDS.md` §14**、**`docs/AI_ADMIN_IP_BIZ.md`**、**`docs/AI_SECURITY_HARDENING_3_0_COMPAT.md` C-20**。
- **安全告警**：门禁拒绝打 **`SecurityAlert denied`**（`reason`/`user`/`ip`/`uri`/`target`）；高危成功操作用 **`SecurityAlert audit`**。检索与 reason 表见兼容手册 **§4.4.2**。
- **WebShell**：默认关（`webShellEnabled` / `autumn.webshell.enabled`）；开启后超管+IP 白名单+`allowed-hosts`；禁止 anon。见 **C-21**。

## FreeMarker 模板（§7 摘要）

改 **`resources/templates/**/*.html`** 时必读 **`docs/AI_STANDARDS.md` §7**；参考 **`webauthentication.html`**、**`login.html`**。

| 位置 | 条件渲染注释 | 指令换行 |
|------|----------------|----------|
| **HTML 块**（表单、列表、权限按钮） | `<!--<#if ...>-->` … `<!--</#if>-->` | **每个** FTL 指令独占一行 |
| **`<title>` 等纯文本** | **禁止** HTML 注释包裹（防 `<!---->` 进标题） | 单行裸 `<#if>…</#if>` |
| **`<script>` 内** | **`//<#if>`** … `//</#if>`；**禁止** `<!-- -->` | 每指令一行；简单标量用 `${…?js_string}` / `${(x!false)?c}` |
| **说明注释** | HTML 用 `<!-- 说明 -->`，JS 用 `//` | 注释正文**禁止**写 `${}` / `<#if>` 样例 |

## 既有纪律（摘要）

- **实体业务只写对应 Service**；实体 **`@Getter`/`@Setter`**；日志 **`@Slf4j`**（禁 `LoggerFactory`）。
- **禁止生产 `@Scheduled`**；新接口 **不用 `@RequiresPermissions`**（登录态）；**FreeMarker** 见 **§7**。
- 页面文案：**用户视角**，禁开发术语与表名字段名堆砌。
- 能力地图：**`docs/AI_MAP.md`**；缓存/队列细节：**`docs/AI_CODEGEN.md`** 第 4 节。

## 自检清单

- 若用户**要求**跑规范扫描：已执行 **`bash scripts/constraints-scan`**（含 **I 组 FQN**）并完成解读/修复（或写明残留）？
- **改 Java 后**：已执行 **`bash scripts/check-java-fqn`**（PR CI 硬门禁）？
- 无多余 **`schema.sql` / `init.sql`**？  
- Dao 无内联 SQL？**Wrapper** 无方言黑魔法？Java 无手写 **反引号/双引号/方括号** 拼 SQL（§4.0）？  
- **任何外部是否未引用 Dao**（只经 Service）？Controller 未写业务规则？实体业务是否全在对应 **Service**？实体是否 **`@Getter`/`@Setter`**？日志是否 **`@Slf4j`**？有空壳？AI **未**写 list/Pages？  
- 对内路径是否 `{module}/{entitylower}`？对外新接口是否 `POST /{module}/api/v1/{action}` + `*Request`/`*VO`/`@Valid`？  
- Entity 类名是否**不含**表前缀？`comment` 短标题是否 **2～8**？  
- 新页有 **`Site` + `@PageAware`**？  
- 改 **`.html` 模板**：**`AI_STANDARDS` §7**？  
- 新实体/新字段是否按 **`docs/AI_DUAL_KEY.md`** 选型？触结构变更/新外键/新开放 API 是否已对齐？
- 按用户唯一表是否 **`UserBased` + 唯一 `user`**？用户维度足够时是否避免冗余 **`uuid`**（**§3.4**）？
- **`isUnique=true` 的 `@Column` 是否未再叠字段级 `@Index`**（§10.2）？
- 新索引是否**单字段在字段上 `@Index`**、**组合索引才用类级 `@Indexes`**，且 **`@IndexField` 顺序对齐查询最左前缀**（§10.2）？频道等值列是否靠左？
- 组合索引若含 **`IndexOrder.DESC`**：是否只在**排序键**上、是否对齐**主查询 ORDER BY**、是否有 **EXPLAIN** 依据（禁止等值列/全表批量 DESC）？
- 字段级单列需要 DESC/前缀时是否用 **`@Index(order=…)` / `@Index(length=…)`** 快捷，而非再写 `fields={@IndexField(field=本字段)}`？（写法表见 **`docs/AI_STANDARDS.md` §10.2**）
- 实体索引是否对照 **`docs/AI_INDEX_ANNOTATIONS.md`**（模式目录、**§5 isUnique**、**§7 命名/身份**、§6 单列保留、§10 PR 清单）？若用查询即索引，是否已读 **§1**（方法空 `@Index` + `IndexedSelect`、与 Entity 二选一、冲突以查询即索引为准）？
- 单列唯一是否**只**字段 `isUnique`？组合是否仍以唯一列为最左（应删，§5 A/D）？
- `@IndexField` 是否优先驼峰属性名？`@Index(name)` 是否可读且未依赖「改名触发重建」？
- 机器人：是否已读 **`docs/AI_ROBOT.md` + `docs/AI_ROBOT_API.md`**？bot 包是否仍为 **`jakarta.*` / MP3 annotation**？管理 API 与 `message/push` 鉴权是否分离？
- Entity 类名是否**不含**表前缀且去掉 `Entity` 后 **≥2 词**？`comment` 短标题是否 **2～8**？对外 `*/api/v1/**` 是否已消除 **Map 契约**？查询列是否已默认索引？
- 日常是否已按规范写（未等用户提规范）？若命中**纠偏触发词**：是否已按 **§16.3** 全面修正并宜跑 **constraints-scan**？
- **`@FieldEncrypt`**：Service 是否 `EncryptModuleService`？`baseMapper` → `afterRead`？`searchable` + hash 列？**`@Cache`** 是否按 §7（明文键 + hash 通道）？
- **授权/OAuth/OPC**：是否先读 **`AI_AUTH_LOGIN_MODES.md`**？改 scope/authorize 文案是否读 **`AI_AUTH_SCOPE.md`**？未混 `client_id`/`app_id`？绑定写 **独立表**？回调用 **`establishSession`** 而非 **`login(upstream)`**？经典 OAuth 是否走 **`WebOauthBindService`**（非 upstream uuid 联邦）？
- **表名**：符合 §3.2？仅 `@TableName`（`@Table` 无 `value`）？Dao `quote` 一致？

## 多项目一句话

**`docs/AI_BOOT.md` → `docs/AI_MAP.md` → `docs/AI_STANDARDS.md` → `docs/AI_DATABASE.md` →（分页接口加 `docs/AI_PAGE.md`）→ `docs/AI_CODEGEN.md` → 专项 → README / 模块目录 → 任务约束**（**仅 3.0.0 / JDK17+ / Boot 3.5 栈**）。
