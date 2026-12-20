# Autumn AI 启动上下文（首轮必读）

> 用途：给 AI 的最小启动上下文。默认只读本文件，再按任务类型追加其他文档。
> 统一索引：`@docs/AI_INDEX.md`（仓库根下 `docs/` 目录）

## 1. 核心原则（必须遵守）

- 优先复用框架能力，禁止重复造轮子。
- 默认从 `ModuleService` 继承链出发实现业务：
  - `ModuleService -> BaseService -> ShareCacheService -> BaseCacheService -> BaseQueueService`
- **与实体相关的业务逻辑必须写在对应 `*Service`**（Controller 只编排）；**禁止对外直接引用 Dao**，一律经 Service（Service 持有 Dao）。实体用 Lombok **`@Getter`/`@Setter`**；日志用 **`@Slf4j`**（**`docs/AI_STANDARDS.md` §2.0～§2.1、§13**）。
- **实体 `*Service` 若覆写 `init()`**：除非文档化例外，**必须**调用 **`super.init()`**，再写种子/回填（**`docs/AI_STANDARDS.md` §13**、**`docs/AI_MAP.md` §2.7**）。
- 页面开发默认使用**用户视角**描述功能与交互；除非需求有特殊说明，禁止在页面文案中出现开发术语、后台表名/函数名、技术架构描述。
- **应用层与数据访问强制规范**（Service 业务落点、内外 API、生成空壳、禁止生产 `@Scheduled`、注解建表、Dao Provider、Controller 禁 Dao 等）见 **`docs/AI_STANDARDS.md`**，与本文同步遵守。

## 2. 默认技术路径（高频）

- 接口：
  - 默认：`Request<T> -> Response<T>`
  - 分页：`Page<T>` / `UPage<T>` → `Pages<T>` / `EPages<T,D>`（见 **`docs/AI_PAGE.md`**，禁止自定义分页契约）
  - 兼容：`CompatibleRequest<T> -> CompatibleResponse<T> + @Endpoint(compatible=true)`
- 缓存：优先 `getCache/getListCache/getShareCache`，写后必须失效。
- 队列：优先 `BaseQueueService`（发送、消费、重试、死信）。
- 任务：固定周期优先 `LoopJob.*`，复杂日历规则才用 cron。
- 生成：必产空壳（含 ControllerGen）→ 业务写 **Service**；list/Pages 可选 ZIP。纪律见 **`docs/AI_STANDARDS.md` §11.0**（可替换、禁特有逻辑、空壳除外）。

## 3. 注解能力速查（高频）

- `@JobMeta`（任务治理）
  - 作用域：类 + 方法（方法级覆盖类级）。
  - 核心参数：`skipIfRunning`（防重入）、`timeout`（超时观测）、`maxConsecutiveErrors`（连续错误自动禁用）、`assign`（多节点分配）、`delay/async`（异步调度）。
  - **硬默认（新代码）**：周期 ≤1 分钟须 `skipIfRunning=true` 且 `timeout` 为正（**`docs/AI_STANDARDS.md` §5**）。
- `@TaskAware`（任务触发）
  - 定义 cron 触发、环境模式（`mode`）、展示备注（`remark`）。
  - 职责边界：负责“什么时候触发”；运行治理交给 `@JobMeta`。
- `@Endpoint`（接口加解密语义）
  - `force=true`：强制密文会话（入参或出参）。
  - `compatible=true`：普通对象也允许按请求头走兼容加密返回。
  - `hidden/reason`：控制是否对外暴露在端点清单中。
- `@Cache / @Caches`（缓存索引）
  - 声明缓存键字段、唯一性、是否未命中自动创建（`create=true`）。
  - 约束：写操作后必须做缓存失效，避免脏读。
- `@EnvAware`（配置注入）
  - 在配置 Bean 字段上声明配置键（如 `site.domain`、`node.tag`）。
- `@Table` / `@Column` / `@Index` / `@Indexes` / `@IndexField`（注解驱动建表，见 `docs/AI_MAP.md` 2.10 节；**表名 / 前缀**见 **§3.2**，**存储引擎 / 字符集 / 排序规则**见 **§3.1**）
  - `@Table.comment` / `@Column.comment`：`BaseService` 多语言初始化在注释含 **`:`** 时**只取冒号前**作为列表/菜单等处的**短标题**；冒号后为详述。短标题长度 **2～8** 字符（硬性，见 **`docs/AI_STANDARDS.md` §10.1**），格式 **`短标题:详细说明`**（详见 `docs/AI_MAP.md` 2.10.5）。
  - `@Column(isUnique = true)`：**所有情况下**均视为该列已具备唯一索引语义；**禁止**再在同一字段上使用 **`@Index`**（含类级 `@Index` / `@Indexes` 中指向该列的 `@IndexField`），也**禁止**用 `@Indexes` 重复声明同一单列唯一/普通索引，以免 DDL 冲突与迁移对比噪音（见 **`docs/AI_STANDARDS.md` §10.2**）。
  - 字段上已用 `@Index` 的列：**不要**在类级 `@Indexes`（或类级 `@Index` 的 `fields`）里再声明同列的同用途索引，避免 `TableInfo` 收集到重复 `IndexInfo`、建表/变更阶段生成重复索引。
  - **单字段索引**：新代码**一律**在字段上使用 **`@Index`**（默认索引**本字段**、方向 ASC、**整列**）。需要 DESC/前缀时用字段级快捷：`@Index(order = IndexOrder.DESC)`、`@Index(length = n)`（**勿**把 `@Column.length` 当成索引前缀）。`where`/`parser`/`invisible`/`expression` 亦可直接写在字段级 `@Index` 上。**禁止**类级 `@Indexes` 仅含单列（除非明确要求）。组合索引仍用类级 + `@IndexField`（见 **`docs/AI_STANDARDS.md` §10.2**）。同步仅在真正 DROP+ADD 时打 `Index rebuild` INFO 日志。
  - 索引前缀：`IndexPrefixRules` 会按 `@Column.type()` 与 Java 类型收敛前缀长度，非字符串/二进制串列不会生成非法 `` `col`(n) ``；数值、日期等列可正常加 `@Index`（整列索引）。**TEXT/BLOB** 整列索引非法：未写前缀时自动补 **191** 并 WARN。`IndexTypeEnum.FULLTEXT` 仍仅适用于字符型列（MySQL 全文索引语义）。详见 `docs/AI_MAP.md` 2.10.3。
  - **组合索引列序 / ASC·DESC**：`@IndexField` 数组顺序即落库顺序；**默认 ASC**（永久基线）。ASC 索引上 `ORDER BY DESC` 通常仍可用（反向扫描，略慢）；`IndexOrder.DESC` 仅对主查询排序键显式声明（混合序/热点才需要）。列序优先于方向；禁止无 EXPLAIN 批量改 DESC。错序时逐条 `DROP+ADD`（日志 `Index rebuild upgrade`）。完整说明见 **`docs/AI_STANDARDS.md` §10.2「列方向 ASC / DESC」**。
  - **业务仓统一风格**：SQL→注解模式、**`isUnique` 优先与组合告警整理**、**既有字段 `@Index` 默认保留**、组合列序对齐 Dao、命名/身份判定、PR 清单见 **`docs/AI_INDEX_ANNOTATIONS.md`**（§5 / §6 / §7；与 §10.2 硬性纪律配套）。启动 WARN `含已 isUnique 列` 不阻断；仅改索引名走指纹配对 + RENAME。
  - **索引限制运行时防护**：`IndexLimitGuard` 预检列数/重复列/未知列（含父类）/表索引数/键长/`isUnique`**默认空串**；列数与未知列 `skipEmit`，其余默认 WARN；重建前不可发射则**不 DROP**；**不拖垮启动**。配置 `autumn.table.index.*`（**`AI_INDEX_ANNOTATIONS.md` §7.4**）。
  - **查询即索引（与 Entity 注解并列，无单独开关）**：启动 `QueryIndexDiscovery`（方法空 `@Index` → invoke `IndexedSelect`）→ `QueryIndexMerger.applyTo` → **原** diff/DDL；同指纹以查询即索引为准。无标记方法时近零成本。权威 **`AI_INDEX_ANNOTATIONS.md` §1**。
  - **扩展索引属性**：`where` / `include` / `parser` / `invisible` / `expression` 均为可选默认空；依赖仓不改旧实体即可升级。
  - **升级冒烟（依赖仓零改）**：升 autumn 后至少能编译 `im`、`vshort`、`minclouds-account`；旧 `@Indexes`/`@IndexField(field,length)` 实体表结构同步不因新校验失败；`IndexInfo.getFields()` 仍可用（有序 Map）；无 Query→Index 代码时无额外合并。
  - **`defaultValue`（MySQL）**：数值/tinyint 不带引号；`CURRENT_TIMESTAMP` 等时间函数裸写；字符串加引号（VARCHAR `""` → `DEFAULT ''`）。TEXT/BLOB/JSON/GEOMETRY 与 `AUTO_INCREMENT` 的字面量 DEFAULT（含空串）由 `ColumnDefaultRules` **忽略并 WARN**；MySQL 8.0.13+ 括号表达式（如 `(JSON_OBJECT())`）保留。数值/日期上的空串默认值同样清理。JSON/GEOMETRY 的 `isUnique` 会跳过并 WARN（需函数/生成列索引）。

### 3.1 表结构 SQL 语义枚举（`annotation.sql`）与字符集约定

包路径：`cn.org.autumn.table.annotation.sql`。注解层使用**语义化枚举**，`getSqlName()` 在**当前实现**下给出 **MySQL/MariaDB** DDL 字面量；其它方言由后续适配映射或忽略（见各枚举类注释与 `Dialect`）。

| 枚举 | 用途 |
|------|------|
| `Engine` | `@Table.engine()`：InnoDB、MyISAM 等；非 MySQL 系数据库可忽略或另行映射。 |
| `CharacterSet` | `@Table.charset()` / `@Column.charset()`：utf8、utf8mb4、gbk 等。 |
| `Collation` | `@Table.collation()` / `@Column.collation()`：具体排序规则名，或 **不写**（见默认）。 |
| `Dialect` | 预留：目标 SQL 方言路由（与 `autumn.database` 等配置协同扩展）。 |

**`@Table` 默认（未写属性时）**

- `engine = Engine.INNODB`
- `charset = CharacterSet.UTF8`（historic utf8 / utf8mb3 语义，**不含 Emoji**）
- `collation = Collation.INHERIT` → DDL **不拼** `COLLATE`，由服务器按字符集默认处理

**表级 `CharacterSet.INHERIT`**：请勿使用；若误写，`TableInfo` **回退为 `UTF8`**，避免表无字符集。

**`@Column` 默认**

- `charset = CharacterSet.INHERIT` → 列上**不生成** `CHARACTER SET`，继承表默认
- `collation = Collation.INHERIT` → 列上**不生成** `COLLATE`，继承表默认

**运行时行为（`MysqlTableService` + `QuerySql`，`autumn.table.auto=update`）**

- 新建表：`CREATE TABLE ... ENGINE= ... DEFAULT CHARACTER SET ...`（`Collation` 非 `INHERIT` 时带 `COLLATE`）；列上仅在显式指定时追加 `CHARACTER SET` / `COLLATE`。
- 表字符集与实体不一致：`autumn.table.sync-charset`（默认 `true`）下对已有表执行 `ALTER TABLE ... CONVERT TO ...`（大表可能锁表，可关开关后改手动迁移）。**执行顺序**：先按实体删多余索引，再改列，最后 `CONVERT TO`，避免 utf8→utf8mb4 时超长索引（InnoDB 3072 字节）导致失败。
- 列级字符串类型：与库中 `information_schema` 比较字符集/排序规则，不一致则 `MODIFY` 对齐。

**与 JDBC 的关系（存储 ≠ 连接编码名）**

- URL 使用 **`characterEncoding=UTF-8`**（Java 标准名）；**不要**写 `characterEncoding=utf8mb4`。
- 需要会话级 **utf8mb4**（Emoji 等）时，在 URL 增加例如 **`connectionCollation=utf8mb4_unicode_ci`** 或 **`utf8mb4_0900_ai_ci`**（MySQL 8），与表上 `CharacterSet.UTF8MB4` 对齐。
- 仅部分表需要 Emoji：连接统一 utf8mb4 会话通常**不影响**仅 utf8 列的存量数据；表/列仍应用 `UTF8MB4` 存 4 字节字符。

**兼容与注意**

- 比较字符集时 **`utf8` 与 `utf8mb3` 视为等价**（MySQL 8 元数据可能返回 `utf8mb3`）。
- 升级到 `utf8mb4` 时注意 **索引字节长度**（如 `VARCHAR(255)` 唯一索引）与 DDL 耗时；生产大表谨慎使用自动 `CONVERT`。
- 标识符经校验后再拼入 DDL，降低注入风险。

### 3.2 表名（`@Table` / `@TableName`）约定（强制）

**物理表名**：

```text
{模块名}_{类名去掉 Entity 后缀后的驼峰转蛇形}
```

- **模块名** = `modules/<模块>/` 目录名 = 包段 = 表前缀（如 `safe` → **`safe_`**，`auth` → **`auth_`**，`esign` → **`esign_`**）。
- **实体类名**用领域短名：  
  - **禁止**把模块名 / 表前缀拼进类名（反例：`SafePayUserPinEntity`、`EsignTaskEntity`、`AuthScopeDefinitionEntity`；正例：`PayUserPinEntity`、`SignTaskEntity`、`ScopeDefinitionEntity`）。**表前缀只写在 `@TableName`，不出现在 Entity 类名前面。**  
  - **硬性**：去掉 `Entity` 后须 **≥2 个 PascalCase 单词**（反例：`TaskEntity`、`ActorEntity`；正例：`SignTaskEntity`、`TaskActorEntity`）。权威细则 **`docs/AI_STANDARDS.md` §9**。
- **注解（强制）**：物理表名只写在 **`@TableName`**；**`@Table` 不写 `value`**（框架会把 `@TableName` 合并进 `TableInfo`）。**`@Table` 至少保留 `comment`** 等建表元数据。Dao `*DaoSql#quote(...)` 与 `@TableName` 一致。
- **查询索引默认**：等值/过滤查询列默认字段 `@Index` 或组合 `@Indexes`（**`AI_STANDARDS` §10.2**）。
- 可选：仅写 `@Table(prefix = "safe_", comment = "...")` 且省略 `@TableName` 时由框架推导（细则同生成器）；新代码推荐显式 **`@TableName`**。

**示例 1**（模块 `safe`，实体 `PayUserPinEntity`）：

- 表名：`PayUserPin` → `pay_user_pin` → **`safe_pay_user_pin`**
- 实体：

```java
@TableName("safe_pay_user_pin")
@Table(comment = "支付密码:用户6位支付PIN")
public class PayUserPinEntity { ... }
```

**示例 2**（模块 `auth`，实体 `ScopeDefinitionEntity`）：

- 表名：`ScopeDefinition` → `scope_definition` → **`auth_scope_definition`**
- 实体：

```java
@TableName("auth_scope_definition")
@Table(comment = "授权范围:OAuth/OPL scope 定义")
public class ScopeDefinitionEntity { ... }
```

**`@Table.module()`**：可选元数据，**不参与**物理表名拼接。

## 4. 加密最小约束

- 请求解密触发：请求体包含 `ciphertext + session`。
- 响应加密触发：请求头包含 `X-Encrypt-Session`。
- 握手入口：`/rsa/api/v1/init`（仅握手，不混入业务）。
- 无 `X-Encrypt-Session` 时返回明文；兼容响应可降级为 `data`。

## 5. 开发前 AI 自检（每次执行）

- 现有基类/模块能力是否已覆盖需求？
- 变更是否破坏缓存一致性、加密语义、权限语义、任务治理语义？
- 是否给出回归点（明文/密文/header 有无、缓存失效、队列失败、任务观测）？

## 6. 按需追加文档（不要全量加载）

- 应用层开发规范：`@docs/AI_STANDARDS.md`
- 核心能力详解：`@docs/AI_MAP.md`
- **多数据库与 SQL 落地（`DatabaseType`、Wrapper 边界、Provider 强制）：`@docs/AI_DATABASE.md`**
- **PostgreSQL 专项（DDL/元数据、迁移）：`@docs/AI_POSTGRESQL.md`**
- **依赖方升级 autumn（清单、扫描脚本、自动化边界）：`@docs/AI_UPGRADE.md`**
- 加解密兼容专项：`@docs/AI_CRYPTO.md`
- 模块任务模板：`@docs/AI_TEMPLATES.md`
- 代码生成流程与三步开发、基类缓存/队列说明：`@docs/AI_CODEGEN.md`
- 治理与协作规范：`@docs/AI_GOVERNANCE.md`
- 安全专项（签名/灰度/演练）：`@docs/AI_SECURITY.md`
- 提问模板库：`@docs/AI_PROMPTS.md`

## 7. 推荐加载组合

- 日常开发：`docs/AI_BOOT.md + docs/AI_MAP.md + docs/AI_STANDARDS.md`（写 SQL / Wrapper 时加 `docs/AI_DATABASE.md`）
- 接口加解密改造：`docs/AI_BOOT.md + docs/AI_MAP.md + docs/AI_STANDARDS.md + docs/AI_CRYPTO.md`
- 模块新建/代码生成：`docs/AI_BOOT.md + docs/AI_MAP.md + docs/AI_STANDARDS.md + docs/AI_CODEGEN.md + docs/AI_TEMPLATES.md`
- 规范梳理/团队协作：`docs/AI_BOOT.md + docs/AI_MAP.md + docs/AI_STANDARDS.md + docs/AI_GOVERNANCE.md`
- 安全改造/攻防演练：`docs/AI_BOOT.md + docs/AI_MAP.md + docs/AI_STANDARDS.md + docs/AI_SECURITY.md`
- **多库 / Wrapper / Provider / 换库排查：`docs/AI_BOOT.md + docs/AI_MAP.md + docs/AI_STANDARDS.md + docs/AI_DATABASE.md`（PG 专项再叠 `docs/AI_POSTGRESQL.md`）**
- **新增 Mapper 手写 SQL / SqlProvider：`docs/AI_BOOT.md + docs/AI_DATABASE.md`（§3～§5；比较符/`SelectInLangDriver`/`BETWEEN` 见 §3.1）+ `docs/AI_POSTGRESQL.md`（PG 细节）**
- **业务仓库升级 autumn：`docs/AI_BOOT.md + docs/AI_MAP.md + docs/AI_STANDARDS.md + docs/AI_UPGRADE.md`（多库时叠 `docs/AI_DATABASE.md`；PG 再叠 `docs/AI_POSTGRESQL.md`）**
- 仅对照 PG 清单与兼容性、少读其它文档时：可直接打开 `docs/AI_POSTGRESQL.md`（仍建议与 `docs/AI_MAP.md` 中表结构/方言章节交叉核对）。

## 8. 多数据库支持（摘要）

> **跨库 SQL 纪律、已支持类型清单、Wrapper 与 Provider 标准：`docs/AI_DATABASE.md`（权威）。**  
> **PostgreSQL 专项（DDL、`PostgresQuerySql`、迁移）：`docs/AI_POSTGRESQL.md`。**

- **配置**：`autumn.database` 与主数据源 **JDBC URL** 共同决定 `DatabaseType`（`DatabaseHolder#resolveType`）；TiDB / OceanBase MySQL 等与 `jdbc:mysql` 重叠时须按 **`docs/AI_DATABASE.md` §2** 配置。
- **Druid 监控页**（`spring.datasource.druid.stat-view-servlet`）：
  - **生产默认关**（`DRUID_STAT_VIEW_ENABLED=false`）；开启须设 **`DRUID_LOGIN_USERNAME` / `DRUID_LOGIN_PASSWORD`（强密码）**，可选 **`DRUID_ALLOW`**（默认 `127.0.0.1`，勿空串=全网）。
  - **空账号 = 关闭 Druid 自身认证（裸奔）**，不是「更安全」；框架 `DruidStatViewSecurityEnvironmentPostProcessor` 在启用但账号为空、或生产弱密码（如 `changeme`）时**强制关闭**；`allow=""` 回退本机。
  - 依赖 `druid-spring-boot-3-starter` 条件注册；`DruidMonitorConfig` 仅为 starter Bean 缺失时的安全兜底，**禁止**无条件注册无登录 `/druid/*`。
  - Shiro **不**对 `/druid/**` anon（含 dev）；另须后台登录。菜单「SQL监控」仍走已登录会话。
- **路由**：`DatabaseType` + `RoutingRelationalTableOperations` / `RoutingRuntimeSqlDialect`；注解建表仅对 **mysql / mariadb / postgresql** 执行同步。
- **方言与 SQL**：底层为 `RuntimeSqlDialect`；**默认**业务 SQL 应对已支持类型全量兼容（**`docs/AI_DATABASE.md` §1**）。**手写 SQL 必须**走 **Provider**，并推荐 **`extends RuntimeSql`**，使用 `quote`、`limitOne`、`likeContainsAny`、`columnValueInCommaSeparatedList`、闭区间 **`columnBetween`** 等（**`docs/AI_DATABASE.md` §3～§5 / §3.1**；示例见 **`docs/AI_POSTGRESQL.md`**）。`@Lang(SelectInLangDriver)` 时勿靠裸 `<=` 碰旧驱动 XML；`PostgresQuerySql` 负责 PG DDL/元数据。
- **类型兼容**：新建 PG 库时 `tinyint(1)` 布尔元数据可落 **`boolean`** 列；**已有 `smallint` 列**可与实体 **`int` 0/1** 对齐，或 **`ALTER ... TYPE boolean USING (...)`**。
- **MyBatis**：避免同一字段 **`getX(int)` + `boolean isX()`** 并存导致 `Reflector` 冲突；分页 **`COUNT` 不带 `ORDER BY`**（见 `BaseService.selectCountWithoutOrderBy`）。
- **构建**：JDK 9+ 需 Lombok **`annotationProcessorPaths`**；多模块运行前建议 **`mvn clean install -pl … -am`**，避免本地仓库旧 JAR 与源码不一致。
- **备份**：内置导出仍以 MySQL 为主；PG 生产备份建议 **`pg_dump`** 等外部方案。
