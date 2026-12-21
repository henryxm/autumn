# Autumn AI 文档总索引（统一入口）

> 用途：团队统一引用入口。先看本页，再按任务场景加载最小文档集合。

> **分支与实现差异**：`docs/` 中的流程与纪律对 **2.0.0（master）** 与 **3.0.0（`3.0.0` 分支）** 均适用；具体 **JDK、Spring Boot、MyBatis-Plus、`javax`/`jakarta`、OpenAPI（SpringDoc）** 等以**当前检出分支**的根 `pom.xml` 与 `README.md` 为准。选用 Cursor Skill：2.x → `autumn-framework-2x`，3.x → `autumn-framework-3x`。

## 1. 文档职责一览

- **`scripts/constraints-scan`**：**文档约束分组扫描 A～I**（实体/命名、Dao/SQL、分层、DDL、**import/FQN §7**、**Redis TTL** 等；`--redis-expire-only` 仅 H 组；依赖 `rg` + Python3，见 **`docs/AI_CODE_STYLE.md` §7.1**、**`docs/AI_DATABASE.md` §8.5**）。**非默认强制步骤**：日常开发或 AI 辅助编码**不必**自动执行；**`bash scripts/check-java-fqn` 为 PR 硬门禁**（见 `.github/workflows/java-style-check.yml`）。
- `docs/AI_BOOT.md`：最小启动上下文（首轮必读）
- `docs/INSTALL_MODE_CONDITIONAL.md`：安装模式（`autumn.install.mode`）下 **`@ConditionalOnNotInstallMode` / `@ConditionalOnInstallMode`** 与 **`autumn.install.autoconfigure-exclude`** 用法；**§0** 安装占位数据源（**默认 H2 内存**、可选 **mysql**）
- `docs/REDIS_STANDALONE.md`：**可选 Redis / 单机启动**（`autumn.redis.open`、安装向导、分布式锁单机回退；**§2** 框架 `RedisConfig`；**§3** 业务注入模式 A/B；**§8** 模式 B 写法）
- `docs/REDIS_RESILIENCE.md`：**Redis 韧性**（`RedisResilience` 熔断、`DistributedLockService` 集成、`DISTRIBUTED_LOCK_CONFIG.ignoreCircuitBreaker`）
- `docs/REDIS_REDISSON_SPRING_DATA.md`：**Redisson ↔ Spring Data Redis 版本对齐**（`pExpire` / `StackOverflowError` 错配原理、**`dependencyManagement`** 建议做法，与 `REDIS_TTL_GUIDE.md` 配合阅读）
- **`docs/REDIS_TTL_GUIDE.md`**：**Redis TTL、`Redisson` 与 `RedisExpireUtil`**（何时宜用、常见问题、API 对照、推荐处理顺序与可选扫描脚本）
- **`docs/REDIS_KEYS_AND_SCAN.md`**：**禁止 `KEYS`、推荐 `SCAN`**（大键空间运维、`redis.html` 事故、批量删键/列表分页推荐写法、**constraints-scan J 组**）
- `docs/AI_MAP.md`：高频开发能力主图（含生成模板分层与可改/不可改边界）
- `docs/AI_STANDARDS.md`：**约束性开发规范**（**§2.0 Lombok + `@Slf4j`**、**§2.1 实体业务落 Service**、**§3～§4 内外 API（禁 Map 契约；分页必须 `Page`/`UPage`/`Pages`/`EPages`）**、**§9 实体 ≥2 词且表前缀不进类名**、**§10.2 查询列默认索引 / isUnique**、**§16 默认合规；触发词=纠偏**、**§11.0 生成可替换**、**§13 禁外部直连 Dao / 覆写 `init()` 须 `super.init()`**、**PageAware / gen 超管**）
- **`docs/AI_PAGE.md`**：**分页标准**（`Page`/`UPage` 入参、`Pages`/`EPages` 出参；禁止 `hasMore` 与把 `page`/`size` 放进 `data`）
- **`docs/AI_INDEX_ANNOTATIONS.md`**：**实体索引 / 查询即索引**（**§1** 双轨与标准写法；**§5 isUnique**、**§6**、**§7**、PR 清单；约束权威 **STANDARDS §10.2**）
- **`docs/AI_DUAL_KEY.md`**：**双主键落地**（`UuidBased` / `SnowBased` / **`UserBased`**、**§3.4 无第二主键仅 `user`**、`AutoIdService`、`Uuid` / `Snow`）
- `docs/AI_CODE_STYLE.md`：**Java 版式**（方法/调用；**§5.1 Lombok 实体与 `@Slf4j`**；**import 优先** §7；**日志单行** §8）
- `docs/AI_SERVICE_COHESION.md`：**实体 Service 内聚（硬）**（业务唯一落点、Controller 薄、约 1000 行再拆、少工具类）
- **`docs/AI_DATABASE.md`**：**多数据库落地规范**（已支持 `DatabaseType` 清单、**§1.1 关联键与业务主键（承接 `AI_STANDARDS` §10.4）**、**§2.1 `RuntimeSqlDialect` 能力清单与故意不抽象项**、**§4.0 代码层标准写法（`RuntimeSql` / `WrapperColumns`，禁止硬编码方言符号）**、**全库兼容默认**、**Wrapper 安全边界**、**Dao+Provider 强制与推荐分层**、`RuntimeSql` 使用纪律；**§8 老旧注解 Dao / 方言化 Wrapper 升级与一键体检策略**；**§9 空库首启 / `sys_config` 门禁（`SysConfigSchemaGate`）**）
- **`docs/AI_DATABASE_READ_ONLY.md`**：**数据库只读模式**（`CrudGuard` API：`writable` / `opt` / `force` / `suppress`；Init/LoopJob/业务三类写决策表）
- `docs/AI_DISTRIBUTED_LOCK.md`：分布式锁能力（`DistributedLockService` / `DistributedService`）、场景化加锁、降级与抗雪崩策略、`DistributedLockConfig` 配置项与默认值、业务域快捷模板（含项目示例源码入口）
- `docs/AI_NODE_PROFILE.md`：本机节点画像（`ProfileService` / `node-profile.json` / 指纹 uuid；写盘保留扩展键；缓存 TTL 惰性读盘）
- `docs/AI_SERVER_ROLE.md`：服务器角色注册表 / 能力门禁（空 roles=ALL 全开；含 **LOCAL**；WEB/API 路径限制）
- `docs/AI_CLUSTER_JOB_ORCHESTRATION.md`：LoopJob 职责 `JobDuty`（含 **LOCAL**）、LOCAL 专岗宽松门禁、类/方法合并、**多接口同一 Bean 的标记法**（§1.3）
- **`docs/AI_CLUSTER_NODE.md`**：**集群节点总览与用法**（LOCAL 双轴、Registry↔Redis、`cluster.html`、完整性表与排障）
- **`docs/AI_ASYNC_TASK.md`**：**`TagRunnable` / `TagTaskExecutor` / `LockOnce`**、**`FinishStatus` 与 `onFinished` 生命周期**、本机队列 drain 状态机范式（与 `BaseQueueService` 区分）
- **`docs/AI_FUNCTION_QUEUE.md`**：**全局串行函数队列**（方案+默认参数+≤1min DB 迁移表+运维页+共享串行槽；与 `FunctionQueue` 实现对齐）
- `docs/AI_POSTGRESQL.md`：PostgreSQL 专项（DDL/元数据、`PostgresQuerySql`、迁移与兼容性）；通用跨库口径以 **`docs/AI_DATABASE.md`** 为准
- `docs/AI_UPGRADE.md`：依赖方升级 autumn 时的清单、一键扫描脚本说明与自动化边界
- `docs/AI_SESSION_GUARD.md`：会话终止、防 RememberMe 自动恢复、`/sys/session/self/*` 通用接口与前端守卫接入
- `docs/AI_CRYPTO.md`：接口加解密兼容与迁移
- **`docs/AI_FIELD_ENCRYPT.md`**：**实体字段存储加密**（`@FieldEncrypt`、`EncryptModuleService`、`@Cache` 钩子 §7、`autumn.crypto.field.*`；与传输层 `AI_CRYPTO.md` 独立）
- `docs/AI_SECURITY.md`：安全强校验、灰度、演练
- **`docs/AI_SECURITY_HARDENING_3_0_COMPAT.md`**：**3.0.0 安全加固兼容性与回滚**（口令/Token 双读、破坏性变更清单 C-xx/D-xx、配置开关、回归与回滚）
- **`docs/AI_ADMIN_ACCESS_MATRIX.md`**：**管理访问权限矩阵**（L0–L3 分层、API/页面强制对照表、判定顺序、常量集、业务三步判定卡；对齐 C-20/C-22/C-23）
- **`docs/AI_ADMIN_IP_BIZ.md`**：**业务仓管理 IP 门禁接入**（非 `cn.org.autumn.modules` 前缀：模式 A 标准包 / B `managedModules` / C 薄切面委托 `enforceAdminIpApiIfRequired`；对齐 C-20；矩阵见 AI_ADMIN_ACCESS_MATRIX）
- **`docs/AI_OPS_CERT.md`**：**运维双边 RSA 证书通道**（`/ops/api/v1`；**§4 鉴权矩阵** T0–T4：probe 匿名 / 入驻口令 / 证书会话 / 超管重置；敏感禁止项；与 `/rsa/api/v1` 隔离；客户端独立仓 `autumn-app`）
- `docs/AI_CODEGEN.md`：**生成链路与三步流程**（纪律回链 **STANDARDS §11**；基类缓存/队列详解）
- `docs/AI_TEMPLATES.md`：模块任务模板库
- `docs/AI_GOVERNANCE.md`：治理协作、术语、维护口径
- `docs/AI_PROMPTS.md`：可复制提示词模板
- `docs/AI_GUIDE.md`：多项目导航与引用方式
- **`docs/AI_ROBOT.md`**：**机器人业务对接指南**（快速开始、场景、鉴权、Hook 验签示例、对接清单、故障排查、Subscriber 扩展；§3.6 临时用户 `bot_guest`）
- **`docs/AI_ROBOT_API.md`**：**机器人开放 API 参考手册**（全量请求/响应字段、入站 `message/push`、出站 Hook 回调体、事件名、接口速查表）
- **`docs/AI_SAFE_CREDENTIAL.md`**：**支付安全 API 参考**（`POST /safe/api/v1/*`、`SafeConfig`、`PayPinVerifier`、闸门/免密、错误码 850～864）
- **`docs/AI_SAFE_CREDENTIAL_CLIENT_API.md`**：**客户端对接手册**（App/H5 全量接口、示例 JSON、流程图、错误处理、UX/安全规范）
- **`docs/AI_SAFE_CREDENTIAL_INTEGRATION.md`**：**业务对接指南**（assess→verify 流程、UX、SPI）
- **`docs/AI_SCAN_LOGIN_STANDARD.md`**：**扫码登录标准（首选入口）** — Web 授权 / 服务端建票 / 回调联邦、`ScanLoginFacade`、a.com+b.com 验收清单
- **`docs/AI_QRC.md`**：**扫码登录 QRC 对接指南**（Intent 场景、配置、安全）
- **`docs/AI_AUTH_SITE_ROLES.md`**：**AS/RP 双角色联邦登录**（A应用+B网站、RP Web API、`autumn-qrc-core.js`）
- **`docs/AI_QRC_API.md`**：**QRC API 参考**（Web/APP/Open/Webhook + §8 RP Web API）
- **`docs/AI_QRC_INTEGRATION.md`**：**第三方集成标准**（Autumn/非 Autumn）
- **`docs/AI_QRC_CLIENT_API.md`**：**APP 扫码确认手册**
- **`docs/AI_AUTH_LOGIN_MODES.md`**：**双轨授权登录开发手册**（OAuth2 `uuid` 与 OPL/OPC `openId` 并行体系、自连/第三方全拓扑、选型与防迷路）
- **`docs/AI_AUTH_CONTEXT.md`**：**请求级 AuthContext**（身份来源 `AuthSource`、accessKey、Controller 注入 / `AuthContexts.current()`）
- **`docs/AI_MULTI_DOMAIN.md`**：**多域名部署与授权页 Tab**（会话 Cookie Domain、扫码绑定 host-only、RP pending+Redis、确认未登录/二次卡死、loopback 换证、CSRF 401）
- **`docs/AI_AUTH_SCOPE.md`**：**授权 Scope 目录**（OAuth/OPL scope 对照、`AuthScopeCatalog`、`ScopeDefinitionEntity`、authorize UI、Admin API）
- **`docs/AI_OAUTH_INTEGRATION.md`**：**OAuth2 第三方对接手册**（授权码模式、token、userInfo、账号绑定）
- **`docs/AI_OPL_INTEGRATION.md`**：**OPL 开放平台对接手册**（appId/openId/unionId、OAuth2 `/open/oauth2/*`）
- **`docs/AI_OPL_SPI.md`**：**OPL 扩展标准**（`cn.org.autumn.opl` Service/Extension、事件、业务模块扩展清单）
- **`docs/AI_OPC_INTEGRATION.md`**：**OPC 开放接入手册**（本系统作为第三方接入 opl、本地用户绑定）
- **`docs/AI_ACCOUNT_AUTH_CONFIG.md`**：**账号认证配置**（`ACCOUNT_AUTH_CONFIG`、`postLoginRedirect` 登录后跳转、json_type 字段刷新 API/管理页）
- **`docs/AI_SITE_PORTAL.md`**：**站点门户与合规配置**（`SITE_PORTAL_CONFIG`、登录页品牌/备案/法律链接、`SiteLegalLinksHandler` SPI）

## 2. 推荐加载矩阵（按场景）

- 日常开发：`docs/AI_BOOT.md + docs/AI_MAP.md + docs/AI_STANDARDS.md`（涉及 SQL/Wrapper/多库时追加 **`docs/AI_DATABASE.md`**；改 **`templates/**/*.html`** 时必读 **`docs/AI_STANDARDS.md` §7**；**分析或实现分页接口**时必读 **`docs/AI_PAGE.md`**）
- **实体索引注解 / 表结构同步索引**：`docs/AI_STANDARDS.md` §10.2 + **`docs/AI_INDEX_ANNOTATIONS.md`**（+ `docs/AI_MAP.md` §2.10 / `docs/AI_BOOT.md` §3）
- **查询即索引（方法空 `@Index` + `IndexedSelect`）**：必读 **`docs/AI_INDEX_ANNOTATIONS.md` §1**；再加 STANDARDS §10.2 + `AI_DATABASE.md` §3 + `AI_MAP.md` §2.10 / `AI_BOOT.md` §3
- 会话终止与重新登录守卫：`docs/AI_BOOT.md + docs/AI_MAP.md + docs/AI_STANDARDS.md + docs/AI_SESSION_GUARD.md`
- 分布式互斥/跨节点任务：`docs/AI_BOOT.md + docs/AI_MAP.md + docs/AI_STANDARDS.md + docs/AI_DISTRIBUTED_LOCK.md`
- **内存队列 / `asyncTaskExecutor` 异步 drain / 本机调度闸门**：`docs/AI_BOOT.md + docs/AI_MAP.md + docs/AI_STANDARDS.md + docs/AI_ASYNC_TASK.md`（持锁写路径叠加 **`docs/AI_DISTRIBUTED_LOCK.md`**）
- **全局串行函数队列 / 秒级任务滚动执行 / 函数队列运维页**：`docs/AI_BOOT.md + docs/AI_MAP.md + docs/AI_STANDARDS.md + docs/AI_FUNCTION_QUEUE.md`（与 `AI_ASYNC_TASK.md` 选型对照；复杂 drain 仍用后者）
- 新模块/代码生成：`docs/AI_BOOT.md + docs/AI_MAP.md + docs/AI_STANDARDS.md + docs/AI_CODEGEN.md + docs/AI_TEMPLATES.md`（先读代码生成流程与三步节奏，再确认生成层约束，后落业务层）
- 多项目模板整合（TemplateFactory）：`docs/AI_BOOT.md + docs/AI_MAP.md + docs/AI_STANDARDS.md + docs/AI_GOVERNANCE.md`
- 接口加解密改造：`docs/AI_BOOT.md + docs/AI_MAP.md + docs/AI_STANDARDS.md + docs/AI_CRYPTO.md`
- **实体字段存储加密**：`docs/AI_BOOT.md + docs/AI_MAP.md + docs/AI_STANDARDS.md + docs/AI_FIELD_ENCRYPT.md`
- 安全改造/攻防演练：`docs/AI_BOOT.md + docs/AI_MAP.md + docs/AI_STANDARDS.md + docs/AI_SECURITY.md`（**升级加固后兼容/回滚**叠加 **`docs/AI_SECURITY_HARDENING_3_0_COMPAT.md`**）
- **业务仓对齐管理 IP / 非标准包 gen**：`docs/AI_STANDARDS.md` §14 + **`docs/AI_ADMIN_ACCESS_MATRIX.md`**（先查表）+ **`docs/AI_ADMIN_IP_BIZ.md`** + **`docs/AI_SECURITY_HARDENING_3_0_COMPAT.md`** C-20/C-22/C-23
- **运维证书 / 超然信 Gate / OpsEnroll / clearToken / 重置证书**：根 **`README.md`**（操作分段 + 启动密钥一览）+ **`docs/AI_OPS_CERT.md`** + **`docs/AI_ADMIN_ACCESS_MATRIX.md`** + **`docs/AI_ADMIN_IP_BIZ.md`** + **`docs/AI_SITE_PORTAL.md`**（`/autumn/ops/discover` 与 `chaoranxin` 下载配置）；加固旁注 **`docs/AI_SECURITY_HARDENING_3_0_COMPAT.md`** C-20
- **管理员引导口令 / 新装随机密码 / 老库口令兼容**：根 **`README.md`**「首次启动：控制台密钥一览」+ **`docs/AI_SECURITY_HARDENING_3_0_COMPAT.md`** §2.2.1（`AdminBootstrapPasswordSupport`、`admin-bootstrap.credentials`；**禁止**再假定新装 `admin/admin`）
- **集群节点 / 运维监控页**：`docs/AI_BOOT.md` + `docs/AI_MAP.md` + **`docs/AI_CLUSTER_NODE.md`**（叠加 `docs/AI_CLUSTER_JOB_ORCHESTRATION.md` / `docs/AI_SERVER_ROLE.md` 若改职责门禁）
- 文档治理/多人协作：`docs/AI_BOOT.md + docs/AI_MAP.md + docs/AI_STANDARDS.md + docs/AI_GOVERNANCE.md`
- 快速起任务：在以上任一组合追加 `docs/AI_PROMPTS.md`
- **多库 / 方言 / Wrapper / Provider / 换库排查**：`docs/AI_BOOT.md` + `docs/AI_MAP.md` + `docs/AI_STANDARDS.md` + **`docs/AI_DATABASE.md`**（PostgreSQL 专项叠加 **`docs/AI_POSTGRESQL.md`**）
- **系统升级只读 / 关闭写库 / dbmanage CRUD 开关**：`docs/AI_BOOT.md` + `docs/AI_MAP.md` + **`docs/AI_DATABASE_READ_ONLY.md`**（叠加 `docs/AI_SESSION_GUARD.md` 若涉及登录）
- 业务工程升级 autumn 版本：`docs/AI_BOOT.md + docs/AI_MAP.md + docs/AI_STANDARDS.md + docs/AI_UPGRADE.md`（必要时叠加 `docs/AI_POSTGRESQL.md`）
- **Redis 过期 / TTL / Redisson / `RedisExpireUtil`**：`docs/REDIS_TTL_GUIDE.md` + `docs/REDIS_REDISSON_SPRING_DATA.md` + `docs/AI_STANDARDS.md` §15
- **Redis 批量扫描 / 禁止 KEYS / 运维页大库**：`docs/REDIS_KEYS_AND_SCAN.md` + `docs/AI_STANDARDS.md` §15.1 + `docs/REDIS_STANDALONE.md` §7
- **机器人 / Bot 开放 API、Hook、入站消息（业务系统 HTTP 对接）**：`docs/AI_BOOT.md` + `docs/AI_MAP.md` + **`docs/AI_ROBOT.md`** + **`docs/AI_ROBOT_API.md`**（叠加 `docs/AI_CODEGEN.md` 队列、`docs/AI_DISTRIBUTED_LOCK.md` 若用幂等锁）
- **web 模块 Robot 集成 / API 回归**：`web/docs/INTEGRATION_TEST.md`（H2 内存 + Redis，`mvn -pl web -am test -Pintegration -DskipTests=false`）
- **机器人模块框架内开发**（`cn.org.autumn.modules.bot`、改 Controller/Service/实体）：上列文档 + `docs/AI_STANDARDS.md` + `docs/AI_DATABASE.md` + `docs/AI_CODEGEN.md`
- **支付密码 / 安全凭证**（`cn.org.autumn.modules.safe`）：`docs/AI_BOOT.md` + `docs/AI_MAP.md` + **`docs/AI_SAFE_CREDENTIAL_CLIENT_API.md`**（客户端）+ **`docs/AI_SAFE_CREDENTIAL.md`** + **`docs/AI_SAFE_CREDENTIAL_INTEGRATION.md`**（业务仓）+ `docs/AI_STANDARDS.md` + `docs/AI_CRYPTO.md`（传输加密）
- **扫码登录 QRC**（`cn.org.autumn.modules.qrc`）：`docs/AI_BOOT.md` + `docs/AI_MAP.md` + **`docs/AI_SCAN_LOGIN_STANDARD.md`**（**首选**）+ **`docs/AI_QRC.md`** + **`docs/AI_AUTH_SITE_ROLES.md`**（AS/RP 联邦）+ **`docs/AI_QRC_API.md`** + **`docs/AI_QRC_INTEGRATION.md`**（第三方）+ **`docs/AI_QRC_CLIENT_API.md`**（APP）+ `docs/AI_STANDARDS.md`（集成测试：`web/.../ScanLoginIntegrationTest`、RP 联邦测试）
- **授权登录 / 第三方账号对接（OAuth2 与开放平台选型）**：**`docs/AI_AUTH_LOGIN_MODES.md`**（**首选总览**，含 §3 Parallel Profile）+ 按角色追加下述子文档
- **开放 API 审计 / 识别 AccessKey 与登录来源**：**`docs/AI_AUTH_CONTEXT.md`**（`AuthContext` / `AuthSource`，Controller 注入）
- **OAuth2 第三方登录 / 用户信息对接**（`cn.org.autumn.modules.oauth`）：**`docs/AI_OAUTH_INTEGRATION.md`** + **`docs/AI_AUTH_SCOPE.md`**（scope 目录与 userInfo 裁剪）+ **`docs/AI_QRC_INTEGRATION.md`**（含扫码分支）+ 站内 `/modules/docs/auth-flow`
- **OPL 开放平台**（`cn.org.autumn.modules.opl`）：**`docs/AI_OPL_INTEGRATION.md`**（HTTP 对接）+ **`docs/AI_AUTH_SCOPE.md`** + **`docs/AI_OPL_SPI.md`**（Service/Extension 扩展）+ **`docs/AI_OPC_INTEGRATION.md`**（RP 接入）
- **授权 scope 目录 / 管理页 / authorize 文案**（`cn.org.autumn.modules.auth`）：**`docs/AI_AUTH_SCOPE.md`** + `docs/AI_STANDARDS.md` §7（改 `login.html` / scope 片段时）
- **登录后跳转 / 账号认证 JSON 配置**（`AccountAuthConfig`、`postLoginRedirect`、json 配置刷新）：**`docs/AI_ACCOUNT_AUTH_CONFIG.md`**（叠加 **`docs/AI_SESSION_GUARD.md`** 若涉及会话过期提示）
- **登录页品牌 / ICP 备案 / 法律链接**（`SitePortalConfig`、`siteportal.html`）：**`docs/AI_SITE_PORTAL.md`**

## 3. 标准引用顺序

- 第一步：`@docs/AI_BOOT.md`
- 第二步：`@docs/AI_MAP.md`
- 第三步：读取 `docs/AI_STANDARDS.md`（应用层强制规范），再按场景追加专项文档（如实体索引 **`docs/AI_INDEX_ANNOTATIONS.md`**、`docs/AI_CODEGEN.md`、`docs/AI_CRYPTO.md`、`docs/AI_TEMPLATES.md`、`docs/AI_GOVERNANCE.md`、`docs/AI_SECURITY.md`、`docs/AI_PROMPTS.md` 等）
- 第四步：追加当前项目上下文（README + 目标模块目录）

## 4. 相对路径示例（可复制）

业务仓库与 **autumn 框架仓库并列**（例如 `../autumn`）时：

```md
请先读取：
- @../autumn/docs/AI_INDEX.md
- @../autumn/docs/AI_BOOT.md
- @../autumn/docs/AI_MAP.md
- @../autumn/docs/AI_STANDARDS.md
- （按需）@../autumn/docs/AI_DATABASE.md / @../autumn/docs/AI_POSTGRESQL.md / @../autumn/docs/AI_UPGRADE.md / @../autumn/docs/AI_CRYPTO.md / @../autumn/docs/AI_CODEGEN.md / @../autumn/docs/AI_ROBOT.md / @../autumn/docs/AI_ROBOT_API.md / @../autumn/docs/AI_TEMPLATES.md / @../autumn/docs/AI_GOVERNANCE.md / @../autumn/docs/AI_SECURITY.md / @../autumn/docs/AI_PROMPTS.md
- @./README.md
- @./<目标模块目录>
```

仅在 **autumn 本仓库**内开发时，将上文 `../autumn/docs/` 改为 `@docs/` 即可。
