# Autumn 分页标准（硬性）

> 用途：分析、设计、实现任何列表分页接口时，必须先对照框架标准类型与运行时，**禁止自定义分页契约**。
>
> 源码：
>
> - [`Page.java`](../autumn-lib/src/main/java/cn/org/autumn/model/Page.java)
> - [`UPage.java`](../autumn-lib/src/main/java/cn/org/autumn/model/UPage.java)
> - [`Pages.java`](../autumn-lib/src/main/java/cn/org/autumn/model/Pages.java)
> - [`EPages.java`](../autumn-lib/src/main/java/cn/org/autumn/model/EPages.java)
> - [`PageBind.java`](../autumn-lib/src/main/java/cn/org/autumn/model/PageBind.java)
> - [`PageFill.java`](../autumn-lib/src/main/java/cn/org/autumn/model/PageFill.java)
> - [`Request.java`](../autumn-lib/src/main/java/cn/org/autumn/model/Request.java)
>
> 约束权威仍见 [`AI_STANDARDS.md`](AI_STANDARDS.md) §4。

## 1. 必须使用的类型

| 侧 | 场景 | 类型 |
|----|------|------|
| 入参 | 通用列表分页 | `Page<T>`（继承 `Request<T>`） |
| 入参 | 按用户分页 | `UPage<T>`（`Page<T>` + 信封字段 `user`） |
| 出参 | 仅列表 | `Pages<T>` |
| 出参 | 列表外还要带业务字段 | `EPages<T, D>`（`Pages<T>` + `data`） |

`T` 为业务条件或行模型（`*Request` / 出参模型），不得用 `Map` / `JsonNode` / `Object`。

后续分析与实现接口必须使用上表类型。**禁止**再发明 `hasMore`、把 `page`/`size` 放进 `data`、自定义 `ListPaging` / `*ListResult` 分页壳，或用并列 `items`/`nodes` 代替 `list`。

## 2. 入参信封

`Page<T>` 字段（信封顶层，不在 `data` 内）：

| 字段 | 默认 | 含义 |
|------|------|------|
| `page` | 1 | 页码，从 1 起 |
| `size` | 20 | **请求**页大小 |
| `data` | — | 业务条件 `T` |
| `user`（仅 `UPage`） | — | 目标用户 |

Controller 用 `PageBind.page` / `PageBind.upage` 合并 POST body 与 GET query（顶层 `page`/`size`/`user`，以及 `data` JSON / `data[field]`）。入参绑定后调用 `envelope.normalize(maxSize)`：`page < 1` → 1；`size <= 0` → 20；超过业务上限则钳到上限。

`offset()` 使用钳制后的 `page`/`size`：`(page - 1) * size`。

## 3. 出参信封

`Pages<T>` / `EPages<T, D>` 作为 `Response.data`：

| 字段 | 含义 |
|------|------|
| `list` | 本页行 |
| `page` | 回显请求页 |
| `size` | **本页 `list` 条数**（`list.size()`） |
| `limit` | **规范化后的请求页大小**（`Page.normalize` 钳制后的入参 `size`） |
| `total` | 总行数（`int`） |
| `data`（仅 `EPages`） | 列表外业务载荷 |

`size` 与 `limit` 不是同一个意思。请求 `size=20` 且规范化后仍为 20，末页只剩 2 条时：响应 `size=2`，`limit=20`。入参信封继续用 `Page.size` 表示「要多少条」；响应里用单词 `limit` 回显钳制后的请求页大小，避免与本页条数 `size` 撞名。

工厂：`Pages.pages(list, page, limit, total)`、`Pages.pages(list, page, total)`（`limit` 写 0）、`Pages.pages(list)`、`Pages.single(t)`、`EPages.of(list, page, limit, total, data)`。Host 应把 `envelope.getSize()`（已 `normalize`）传入 `limit`。

扫描填页且无法精确计数时用 `Pages.scanTotal`：仍有下一页则 `total = page * limit + 1`，否则写已消费条数。内存切片用 `PageFill.ofSlice`；SQL `size+1` 探测用 `PageFill.ofProbe`；跳过无效行的扫描填页用 `PageFill.scanValid`。`PageFill.Loader.load(limit, offset)` 里的 `limit` 是本次批量条数（通常 `页大小+1`），与响应字段 `Pages.limit` 分层：前者是取数批量，后者是钳制后的请求页大小。

客户端判断是否还有下一页，必须用响应 **`limit`**（缺省或 0 时回落自己发出的请求 `size`）：

```
hasNext = page * limit < total
```

不得把响应 `size`（本页条数）当成请求页大小，也不得依赖 `hasMore`。

## 4. 非分页接口

确认、详情、提交、目录壳等非列表接口继续用 `Request<T>` / 业务出参，不得套 `Page`。

## 5. 分析分页接口时

1. 打开上述 Java 类型，核对字段、工厂与 `PageBind` / `PageFill`。
2. 入参是否为 `Page<*Request>` 或 `UPage<*Request>`。
3. 出参是否为 `Response<Pages<行>>` 或 `Response<EPages<行, D>>`。
4. 是否存在自定义分页字段或把 `page`/`size` 放进 `data`。有则按本页纠偏。
5. 钳制、offset、scan-total、GET 绑定、Pages 组装是否走本页运行时，而不是业务模块自建助手。
