# FitLife API 接口设计

## 0. 文档元信息

| 项目 | 内容 |
|---|---|
| 文档名称 | FitLife 个人健身管理系统 API 接口设计 |
| 文档版本 | V1.0（总体设计稿） |
| 编制日期 | 2026-11-10 |
| 项目阶段 | 总体设计（本阶段**不修改业务代码、不执行数据库迁移、不删除旧表/旧字段/历史数据**） |
| 适用范围 | 前后端接口契约、测试用例设计、阶段开发任务拆分 |
| 上游依据 | 《FitLife 需求规格说明书》《FitLife 需求决策台账》、现有代码实读（Controller / Result / 前端 api 与 views）、`docs/13-接口测试验证报告.md` |
| 下游文档 | 《FitLife 数据库设计》《FitLife 前端页面与交互设计》 |
| 标注约定 | `【现状】`＝现有代码已实现，可直接对接；`【设计建议】`＝本文档新增或待冻结方案，实现前可调整但需记录；`【待确认】`＝需用户拍板（对应决策台账 Q-xx） |
| 约束 | 技术栈固定 Java 17 / Spring Boot 2.7.18 / MyBatis-Plus 3.5.5 / MySQL 5.6.21 / Vue 3 + Element Plus；增量演进，旧接口与旧字段保持可用 |

### 0.1 已核对的事实基线（来自代码实读）

| 编号 | 事实 | 来源 |
|---|---|---|
| F-01 | 统一响应体 `Result<T>{int code, String message, T data}`，静态方法 `success()/success(data)/error(code,msg)/error(code,msg,data)` | `dto/Result.java` |
| F-02 | 业务成功与业务失败均返回 **HTTP 200**，用 `code` 表达业务结果；仅登录拦截器失败时返回 **HTTP 401** | `LoginInterceptor`、各 Controller |
| F-03 | 认证头为 `Authorization: <裸 token>`，**无 `Bearer ` 前缀**；JWT 过期时间 86400000ms（24h） | `LoginInterceptor`、`application.yml`、`api/index.js` |
| F-04 | 拦截器拦截 `/api/**`，放行 `/api/user/login`、`/api/user/register` | `McvConfig` |
| F-05 | 用户 ID 通过 `@RequestAttribute("currentUserId")` 注入，不接受前端传入 userId 作为权限依据 | 全部 Controller |
| F-06 | 前端 Axios `baseURL=/api`，Vite 代理 `/api → http://localhost:8080`；响应拦截器在 HTTP 2xx 时直接返回 `response.data` | `frontend/src/api/index.js`、`vite.config.js` |
| F-07 | 现存接口前缀：`/api/user/*`、`/api/action/*`、`/api/templates`、`/api/training-schedules/*`、`/api/record/*`、`/api/statistics/*`、`/api/goal/*` | 7 个 Controller |
| F-08 | 现有模板为后端硬编码 3 套（id 为字符串 `tpl-3day/tpl-4day/tpl-5day`），无持久化表 | `TrainingTemplateController` |
| F-09 | 现有训练记录为聚合级（sets/reps/weight），无会话与逐组 | `TrainingRecord`、`docs/13` |
| F-10 | 逻辑删除全局字段 `deleted`（0/1），`id` 自增，`map-underscore-to-camel-case=true` | `application.yml` |

---

## 1. 接口规范

### 1.1 基础约定

| 项 | 约定 |
|---|---|
| 基础路径 | `/api`（不引入版本号；如未来需要版本，采用 `/api/v2` 并行而非改写 `/api`） |
| 协议/编码 | HTTP/1.1，`Content-Type: application/json; charset=UTF-8`，响应 UTF-8 |
| 方法语义 | `GET` 查询、`POST` 创建/动作、`PUT` 全量或局部更新（现有代码按“非空字段覆盖”实现）、`DELETE` 删除（逻辑删除） |
| 字段命名 | JSON 一律 **camelCase**（与实体/MyBatis-Plus 映射一致）；数据库为 snake_case |
| ID 类型 | `Long`，JSON 中以数字传递（超过 2^53 的场景不存在，保持数字） |
| 金额/重量 | 新表 `DECIMAL(6,2)` ↔ `BigDecimal`；旧 `t_training_record.weight` 为 `Double`，保持原样（决策 I-11/S-11） |
| 布尔/枚举 | 沿用整数 0/1 与整型枚举；不使用 `true/false` 表达状态位 |
| 空值 | 未设置返回 `null`；列表无数据返回 `[]`，不返回 `null` |

### 1.2 统一响应结构 `Result`

```json
{
  "code": 200,
  "message": "success",
  "data": {}
}
```

| 字段 | 类型 | 说明 |
|---|---|---|
| code | int | 业务状态码，见 1.3 |
| message | string | 面向用户的提示文案（中文，可直接展示） |
| data | any | 业务数据；无数据时为 `null` |

**判定规则（重要）**

1. 前端判定成功以 `code === 200` 为准，不依赖 HTTP 状态码。
2. 现有约定：业务失败仍返回 HTTP 200 + 非 200 的 `code`。
3. 例外：未登录/Token 失效由拦截器直接返回 **HTTP 401**，此时响应体**不是**合法 JSON（现状为 `Result.toString()`，见 8.4-K3），前端**不得解析 401 响应体**，只按 HTTP 状态码处理。
4. `【设计建议】` 新增接口如需更严格的 HTTP 语义（400/403/404/409/500），必须同时改造全局异常处理器与前端响应拦截器，**在阶段 1 统一冻结后再实施**，避免出现两套判定逻辑。

### 1.3 错误码约定

| code | HTTP 状态 | 语义 | 典型场景 | 前端处理 |
|---|---|---|---|---|
| 200 | 200 | 成功 | 查询成功、创建成功、生命周期操作成功 | 正常渲染，按需 `ElMessage.success` |
| 400 | 200（现状）/400（新接口建议） | 参数校验失败 / 业务规则不满足 | 缺少必填字段、日期区间非法、训练日不在 1—7、未完成组标记 completed=1、模板动作映射失败 | `ElMessage.error(message)`，表单字段标红 |
| 401 | **401** | 未认证 / Token 失效 / 用户名或密码错误 | 未带 Authorization、Token 过期、登录失败 | 清除本地 token 并跳转 `/login`（现状：拦截器提示后 `window.location.href='/login'`） |
| 403 | 200（现状）/403（新接口建议） | 无权限 / 越权访问 | 访问他人安排、修改公共动作、修改已完成记录、AI 未授权 | 提示“无权操作”，不跳转；必要时刷新列表 |
| 404 | 200（现状）/404（新接口建议） | 资源不存在 | 安排/会话/记录/报告 ID 不存在或已逻辑删除 | 提示并返回列表页或展示空态 |
| 409 | 200（现状）/409（新接口建议） | 状态冲突 / 唯一性冲突 | 安排状态不允许该流转（已归档再恢复）、主安排唯一冲突、AI 限流、重复开始会话、导入版本不兼容 | 提示冲突原因，禁用对应按钮，引导刷新 |
| 500 | 200（现状）/500（新接口建议） | 服务器内部错误 | 数据库异常、AI 上游异常、JSON 解析失败 | 提示“服务异常，请稍后重试”，提供重试按钮 |

补充说明：

- **403 与 404 的取舍**：对“他人资源”，`【设计建议】` 统一返回 **404**（避免探测资源是否存在）或 403（便于排查）；本设计采用 **403 + message“无权访问”** 以与现有 Service 实现保持一致（现有 `Result.error(403, "无权…")`）。
- **业务子码**：需要前端分支处理时，`【设计建议】` 在 `data` 中返回 `{"errorCode":"AI_NOT_CONSENTED"}` 等字符串子码，`code` 仍使用上表标准值；前端无子码时退化为 `message` 提示。
- **限流**：AI 分析超限返回 `code=409` + `message="本训练周期分析次数已达上限（3 次/小时），请稍后再试"`。

### 1.4 认证规范

```
Authorization: eyJhbGciOiJIUzI1NiJ9.eyJ1c2VySWQiOjZ9.xxxxx
```

| 项 | 约定 |
|---|---|
| 头名称 | `Authorization` |
| 值格式 | **裸 token**（无 `Bearer ` 前缀）【现状】 |
| 存储 | `localStorage.token`（前端 `utils/auth.js`） |
| 注入 | 请求拦截器统一附加；不放入 query/body |
| 免认证接口 | `POST /api/user/login`、`POST /api/user/register` |
| 兼容增强【设计建议】 | 拦截器同时接受裸 token 与 `Bearer <token>`（去掉前缀后解析），**不改变前端现状**（对应台账 Q-10） |
| 401 处理 | 清除 `token`/`user`，跳转 `/login`，并发请求只提示一次（现状 `isHandling401` 已实现） |

### 1.5 分页约定

**请求参数（Query）**

| 字段 | 类型 | 必填 | 默认 | 说明 |
|---|---|---|---|---|
| page | int | 否 | 1 | 页码，从 1 开始；`page<1` 按 1 处理 |
| pageSize | int | 否 | 10 | 每页条数，`1—100`，超过按 100 处理 |

**响应 `data` 结构（PageResult）**

```json
{
  "list": [],
  "total": 128,
  "page": 1,
  "pageSize": 10,
  "pages": 13
}
```

| 字段 | 类型 | 说明 |
|---|---|---|
| list | array | 当前页数据 |
| total | long | 总条数 |
| page | int | 当前页码 |
| pageSize | int | 每页条数 |
| pages | int | 总页数（`ceil(total/pageSize)`，total=0 时为 0） |

约束：

- 分页仅用于**列表型**接口；详情、树形、日历、周视图返回完整结构，不分页。
- 现有接口（如 `GET /api/training-schedules`、`GET /api/record/range`）返回**数组**，为兼容保持不变；新增的分页接口一律使用 PageResult。
- 排序默认 `create_time DESC, id DESC`（可被接口级 `sort` 参数覆盖，`【设计建议】` 阶段 2 再启用）。

### 1.6 时间格式

| 类型 | 格式 | 示例 | 说明 |
|---|---|---|---|
| 日期 | `yyyy-MM-dd` | `2026-11-10` | 请求参数、`recordDate`、`startDate`、`endDate`、日历 key |
| 日期时间 | `yyyy-MM-dd HH:mm:ss` | `2026-11-10 19:30:00` | `startTime`、`finishTime`、`completedTime`、`createTime`、`consentTime` |
| 时区 | `Asia/Shanghai` | — | 与 JDBC `serverTimezone=Asia/Shanghai` 一致；后端统一 `DateUtil.YYYY_MM_DD(_HH_MM_SS)` |
| 区间语义 | 左闭右闭 | `startDate=2026-11-01&endDate=2026-11-30` | **包含结束日当天**（后端补齐 `23:59:59`，需求 FR-STAT-04） |
| 时长 | 秒（int） | `durationSeconds: 3720` | 会话时长、休息时长用秒，前端格式化为 `1小时2分` |

**【待确认/实施注意】** 现有实体使用 `java.util.Date`，`application.yml` **未配置全局 Jackson 日期格式**，实际序列化可能是时间戳或 ISO 字符串；前端 `TrainingScheduleList.vue` 已出现 `row.startDate.substring(0,10)` 的字符串假设。`【设计建议】` 阶段 1 通过全局 `spring.jackson.date-format` 或统一 DTO 字符串字段固定为 1.6 表格格式，并同步修正前端解析；在此之前**新接口的日期一律以字符串返回**（DTO 层格式化），不直接返回 `Date`。

### 1.7 枚举约定（前后端共用）

| 枚举 | 取值 | 说明 |
|---|---|---|
| 安排状态 `status` | 0 草稿 / 1 进行中 / 2 暂停 / 3 已完成 / 4 已归档 | 决策 S-04；提前结束另用 `earlyEnd=1` 标记 |
| 会话状态 `status` | 0 进行中 / 1 已暂停 / 2 已完成 / 3 已中断 | `【设计建议】`（台账仅明确“进行中/已完成/已中断”，因需支持 pause/resume 故补 1） |
| 模板类型 `templateType` | 1 系统 / 2 个人 | 决策 S-01 |
| 记录来源 `sourceType` | 0 历史聚合 / 1 会话汇总 / 2 自由训练 | 决策 S-10；旧 8 条为 0 |
| 组合类型 `comboType` | 0 普通 / 1 超级组 / 2 递减组 / 3 循环 | 决策 S-07 |
| 动作类型 `actionType` | 0 单侧 / 1 双侧 / 2 杠铃 / 3 自重 | 决策 S-12 |
| 重量类型 `weightType` | 0 普通 / 1 单侧哑铃 / 2 双侧哑铃 / 3 杠铃 / 4 自重 | 决策 S-12 |
| PR 类型 `prType` | `max_weight` / `max_reps_at_weight` / `max_set_volume` / `max_session_volume` / `est_1rm` | `【设计建议】`，与需求 FR-PR-01 一一对应 |
| 报告状态 `status` | 0 生成中 / 1 成功 / 2 失败 | `【设计建议】` |
| 可信度 `confidenceLevel` | 0 较低 / 1 一般 / 2 较高 | 需求 FR-AI-07 |
| 目标状态 `status` | 0 进行中 / 1 已完成 | 沿用 `t_goal.status` 现值 |

### 1.8 通用请求/响应约定

- 所有写接口从 `currentUserId` 取用户，**请求体中出现的 `userId` 一律忽略**。
- 列表查询默认只返回当前用户数据；公共动作（`isPublic=1`）对全部用户可见但不可改。
- 写操作失败不改数据；涉及多表写入的接口（模板生成安排、会话完成汇总、AI 建议应用、JSON 导入）必须使用事务，任一失败整体回滚。
- 幂等约定 `【设计建议】`：生命周期类 `POST`（pause/resume/archive/complete/start/finish）重复调用时，若已处于目标状态返回 `200` 并保持数据不变；状态非法（如归档后 resume）返回 `409`。

---

## 2. 接口总览

| 模块 | 前缀 | 数量 | 状态 |
|---|---|---|---|
| 认证与用户 | `/api/user` | 6 | 5 现有 + 1 建议 |
| 健身目标 | `/api/goal` | 5 | 现有 |
| 训练动作 | `/api/action` | 7 | 6 现有 + 1 建议 |
| 训练模板 | `/api/training-templates` | 9（+2 旧接口） | 全部新增，旧 `/api/templates` 保留只读 |
| 训练安排 | `/api/training-schedules` | 19 | 10 现有 + 9 新增 |
| 训练会话 | `/api/training-sessions` | 7 | 全部新增 |
| 逐组记录 | `/api/training-sessions/{id}/sets` | 3 | 全部新增 |
| 训练记录 | `/api/record` | 7 | 5 现有 + 2 新增 |
| 个人纪录 PR | `/api/training-prs` | 3 | 全部新增 |
| 统计 | `/api/statistics` | 8 | 4 现有 + 3 新增 + 2 兼容 |
| 日历 | `/api/calendar` | 2 | 新增 |
| AI 分析 | `/api/ai` | 8 | 新增 |
| 备份恢复 | `/api/backup` | 3 | 新增 |
| Dashboard | `/api/dashboard` | 1 | 新增 |

> 所有接口默认需登录（除注册/登录），默认按当前用户隔离。

---

## 3. 认证 / 用户 / 目标

### 3.1 注册 `POST /api/user/register`【现状】

- **用途**：账号注册，密码 BCrypt 加密存储。
- **权限**：免登录。
- **请求体**

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| username | string | 是 | 登录名，唯一；重复返回 400 |
| password | string | 是 | 明文传输（HTTPS 由部署层保证），后端 BCrypt |
| nickname | string | 否 | 为空时取 username |

- **响应 data**：`User`（`password` 已置空）

```json
{
  "code": 200,
  "message": "success",
  "data": {
    "id": 7,
    "username": "demo",
    "nickname": "demo",
    "avatar": null,
    "gender": 0,
    "height": null,
    "weight": null,
    "age": null,
    "phone": null,
    "email": null,
    "deleted": 0,
    "createTime": "2026-11-10 10:00:00",
    "updateTime": "2026-11-10 10:00:00"
  }
}
```

- **主要错误**：400 用户名已存在 / 用户名为空；500 数据库异常。
- **注意**：现有实现 `Assert.hasText` 抛出的 `IllegalArgumentException` 未被全局处理器捕获，会以 500 返回；`【设计建议】` 阶段 1 增加全局异常处理器将其映射为 400。

### 3.2 登录 `POST /api/user/login`【现状】

- **用途**：校验账号密码，签发 JWT。
- **权限**：免登录。
- **请求体**：`username`（必填）、`password`（必填）。
- **响应 data**

```json
{
  "code": 200,
  "message": "success",
  "data": {
    "token": "eyJhbGciOiJIUzI1NiJ9...",
    "user": { "id": 6, "username": "demo", "nickname": "小明", "gender": 1, "height": 178.0, "weight": 72.5, "age": 23 }
  }
}
```

- **主要错误**：401 用户名或密码错误（HTTP 200 + `code=401`，前端需按 `code` 判定，勿跳登录）；400 参数为空；500 服务异常。
- **兼容说明**：登录失败**不是**拦截器的 HTTP 401，二者在前端处理上需区分（见 8.4-K3）。

### 3.3 当前用户信息 `GET /api/user/info`【现状】

- **权限**：登录，仅本人。
- **请求参数**：无。
- **响应 data**：`User`（`password=null`）。
- **主要错误**：401 未登录；404 用户不存在。

### 3.4 更新个人资料 `PUT /api/user/profile`【现状】

- **用途**：资料维护与首次引导（Onboarding）提交。
- **权限**：登录，仅本人（`id` 强制取 `currentUserId`）。
- **请求体**（均可选，非空字段覆盖）

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| nickname | string | 否 | 昵称 |
| gender | int | 否 | 0 未知 / 1 男 / 2 女 |
| height | double | 否 | 身高 cm |
| weight | double | 否 | 体重 kg |
| age | int | 否 | 年龄 |
| phone | string | 否 | 手机号 |
| email | string | 否 | 邮箱 |

- **响应 data**：更新后的 `User`。
- **主要错误**：400 参数非法；401；404；500。
- **设计建议**：训练目标、经验等级、可用器械等引导字段（FR-AUTH-02）暂不新增列，`【待确认】` 通过用户扩展表或配置表落地（台账 Q-01）。

### 3.5 退出登录 `POST /api/user/logout`【设计建议·可选】

- **用途**：预留服务端登出入口（JWT 无状态，当前前端清除本地存储即可，无需后端实现）。
- **权限**：登录。
- **响应 data**：`null`。
- **说明**：本阶段**不实现**，仅登记契约；若后续引入 Token 黑名单再启用。

### 3.6 引导状态 `GET /api/user/onboarding-status`【设计建议·可选】

- **用途**：将“是否完成首次引导”从 `localStorage` 迁移到后端，支持多端一致。
- **响应 data**：`{"completed": true}`
- **说明**：现状由 `utils/auth.js` 的 `fitlife_onboarding_completed` 本地判断，本阶段不改动。

### 3.7 健身目标（现有，保留）

| 方法 + 路径 | 用途 | 请求 | 响应 data | 主要错误 |
|---|---|---|---|---|
| `GET /api/goal/list` | 目标列表 | 无 | `Goal[]` | 401 |
| `POST /api/goal/create` | 新建目标 | `{title*, description, type, targetValue, currentValue, deadline, status}` | 新建 `Goal` | 400 标题为空 |
| `PUT /api/goal/update` | 更新目标 | 同上 + `id*` | 更新后 `Goal` | 404；403 越权 |
| `DELETE /api/goal/delete/{id}` | 删除目标 | path `id` | `null` | 500 |
| `PUT /api/goal/progress/{id}?currentValue=` | 更新进度（自动置完成） | query `currentValue*` | 更新后 `Goal` | 404 |

**现状缺口（记录，不在本阶段修复）**：`deleteGoal` 与 `updateProgress` 未校验归属，存在越权风险；`【设计建议】` 阶段 1 补齐 `userId` 校验（对应 C-26）。

---

## 4. 训练动作

动作数据结构（`TrainingAction`）现有字段：`id, userId, name, category, muscleGroup, equipment, description, videoUrl, imageUrl, isPublic, deleted, createTime, updateTime`。

`【设计建议】` 扩展字段（决策 S-12，需 DB 增量迁移后启用）：`actionType`、`weightType`、`isActive`。旧客户端不传时按 `actionType=1`、`weightType=0`、`isActive=1` 处理。

### 4.1 动作列表 `GET /api/action/list`【现状】

- **用途**：动作库全量列表（本人 + 公共）。
- **权限**：登录；返回 `isPublic=1` 或 `userId=当前用户` 且 `deleted=0`。
- **请求参数**：无（现有实现忽略 query；`Actions.vue` 传入的 params 当前无效）。
- **响应 data**

```json
{
  "code": 200,
  "message": "success",
  "data": [
    {
      "id": 1,
      "userId": 0,
      "name": "平板卧推",
      "category": "胸",
      "muscleGroup": "胸部",
      "equipment": "杠铃",
      "description": "复合动作",
      "videoUrl": null,
      "imageUrl": null,
      "isPublic": 1,
      "actionType": 2,
      "weightType": 3,
      "isActive": 1
    }
  ]
}
```

- **主要错误**：401；500。

### 4.2 动作搜索 `GET /api/action/search`【现状】

- **用途**：关键字/条件检索。
- **权限**：登录，范围同上。
- **请求参数**

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| keyword | string | 否 | 模糊匹配 name/category/muscleGroup/equipment |
| name | string | 否 | 无 keyword 时作为关键字兜底 |
| category | string | 否 | 同上（现实现为模糊匹配关键字，非精确过滤） |
| muscleGroup | string | 否 | 同上 |
| equipment | string | 否 | 同上 |

- **响应 data**：`TrainingAction[]`，按 `id DESC`。
- **主要错误**：401；500。
- **设计建议**：阶段 2 改为**结构化过滤**（`muscleGroup`/`equipment`/`actionType` 精确匹配 + `keyword` 模糊），并支持 `isActive` 过滤；现有参数语义保持兼容。

### 4.3 动作详情 `GET /api/action/{id}`【设计建议】

- **用途**：动作详情/编辑回显，避免前端从列表里找。
- **权限**：登录；本人动作或公共动作。
- **响应 data**：`TrainingAction`。
- **主要错误**：401；404 不存在；403 他人私有动作。

### 4.4 新增动作 `POST /api/action/create`【现状】

- **权限**：登录，`userId=当前用户`，`isPublic` 强制 0。
- **请求体**

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| name | string | 是 | 动作名称 |
| category | string | 否 | 分类 |
| muscleGroup | string | 否 | 目标肌群 |
| equipment | string | 否 | 器械 |
| description | string | 否 | 描述 |
| videoUrl / imageUrl | string | 否 | 媒体地址 |
| actionType / weightType | int | 否 | `【设计建议】` 扩展字段 |

- **响应 data**：新建 `TrainingAction`（含 `id`）。
- **主要错误**：400 名称为空；401；500。

### 4.5 更新动作 `PUT /api/action/update`、`PUT /api/action/update/{id}`【现状】

- **权限**：登录；仅本人动作，公共动作禁止修改（403）。
- **请求体**：`id`（`/update` 版本必填；路径版本从 path 取）+ 4.4 字段（非空覆盖）。
- **响应 data**：更新后 `TrainingAction`。
- **主要错误**：400 ID 为空；401；403 公共动作/越权；404 不存在。
- **兼容说明**：两个路径等价，前端 `Actions.vue` 已有 id 时走路径版本，保持。

### 4.6 删除动作 `DELETE /api/action/delete/{id}`【现状】

- **权限**：登录；仅本人动作；公共动作 403。
- **响应 data**：`null`（不存在时也返回成功，幂等）。
- **主要错误**：401；403。
- **约束（FR-ACTION-04）**：逻辑删除，不物理删除；`【设计建议】` 若动作被模板/安排/记录引用，优先置 `isActive=0` 停用并提示，避免历史记录无法解析动作名。本阶段不做级联删除。

---

## 5. 训练模板（新前缀 `/api/training-templates`）

数据模型（决策 S-01/S-02）：`t_training_template`（模板头）+ `t_training_template_item`（动作明细）。`actionId` 为 **NOT NULL** 的真实动作 ID，禁止按名称猜测（C-25）。

模板对象结构 `【设计建议】`：

```json
{
  "id": 12,
  "templateType": 1,
  "userId": 0,
  "name": "一周三练",
  "description": "适合初学者…",
  "goal": "全身均衡发展",
  "experienceLevel": 1,
  "equipment": "杠铃,哑铃",
  "daysPerWeek": 3,
  "difficulty": 2,
  "difficultyReason": "每周 3 练，动作以复合动作为主",
  "source": "system",
  "actionCount": 12,
  "createTime": "2026-11-01 09:00:00",
  "items": [
    {
      "id": 101,
      "actionId": 1,
      "actionName": "平板卧推",
      "muscleGroup": "胸部",
      "trainingDay": 1,
      "sortOrder": 0,
      "plannedSets": 3,
      "plannedReps": 8,
      "plannedWeight": 40.00,
      "restSeconds": 90,
      "comboType": 0,
      "comboGroupId": null,
      "comboConfigJson": null
    }
  ]
}
```

### 5.1 模板列表 `GET /api/training-templates`

- **用途**：模板库/模板管理列表，支持系统与个人模板分组。
- **权限**：登录；返回 `templateType=1`（系统，`userId=0`）与 `templateType=2 且 userId=当前用户`。
- **请求参数**

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| templateType | int | 否 | 1 系统 / 2 个人；不传返回全部 |
| goal | string | 否 | 训练目标过滤 |
| experienceLevel | int | 否 | 经验等级过滤 |
| daysPerWeek | int | 否 | 每周训练天数过滤 |
| keyword | string | 否 | 名称/描述模糊 |
| page / pageSize | int | 否 | 分页，默认 1/20 |

- **响应 data**：PageResult，`list` 元素不含 `items`（列表轻量化）。

```json
{
  "code": 200,
  "message": "success",
  "data": {
    "list": [
      { "id": 12, "templateType": 1, "name": "一周三练", "goal": "全身均衡发展", "daysPerWeek": 3, "difficulty": 2, "actionCount": 12, "source": "system" },
      { "id": 31, "templateType": 2, "name": "我的增肌计划", "goal": "增肌", "daysPerWeek": 4, "difficulty": 3, "actionCount": 16, "source": "personal" }
    ],
    "total": 2,
    "page": 1,
    "pageSize": 20,
    "pages": 1
  }
}
```

- **主要错误**：401；400 分页参数非法（按默认值兜底，不报错）。

### 5.2 新建模板 `POST /api/training-templates`

- **用途**：创建个人模板。
- **权限**：登录；`templateType` 强制为 2、`userId=当前用户`（系统模板不允许通过该接口创建）。
- **请求体**

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| name | string | 是 | 模板名称，≤50 字 |
| description | string | 否 | 描述 |
| goal | string | 否 | 训练目标 |
| experienceLevel | int | 否 | 0 入门 / 1 初级 / 2 中级 / 3 高级 `【设计建议】` |
| equipment | string | 否 | 逗号分隔器械 |
| daysPerWeek | int | 否 | 1—7 |
| difficulty | int | 否 | 1 轻松 / 2 适中 / 3 较高 |
| difficultyReason | string | 否 | 难度原因简述 |
| items | array | 是 | 动作明细，≥1 条 |

`items[]` 元素：

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| actionId | long | 是 | 必须存在且可见，否则 400 |
| trainingDay | int | 是 | 1—7 |
| sortOrder | int | 否 | 同日内排序，默认按数组顺序 |
| plannedSets | int | 否 | 默认 3，≥1 |
| plannedReps | int | 否 | 默认 10，≥1 |
| plannedWeight | decimal | 否 | ≥0，`DECIMAL(6,2)` |
| restSeconds | int | 否 | 组间休息秒数 |
| comboType | int | 否 | 0 普通 / 1 超级组 / 2 递减组 / 3 循环 |
| comboGroupId | int | 否 | 同组编号 |
| comboConfigJson | string | 否 | 组合参数 JSON 字符串（MySQL 5.6 无 JSON 类型） |

- **响应 data**：新建模板（含 `items` 与 `id`）。
- **主要错误**：400 名称为空/明细为空/`actionId` 不合法/训练日越界；401；500（事务回滚）。

### 5.3 模板详情 `GET /api/training-templates/{id}`

- **权限**：登录；系统模板任何人可读，个人模板仅本人（403/404）。
- **响应 data**：模板完整对象（含 `items`，按 `trainingDay, sortOrder` 升序）。
- **主要错误**：401；404 不存在或已删除；403 他人个人模板。

### 5.4 更新模板 `PUT /api/training-templates/{id}`

- **权限**：登录；**仅个人模板**，系统模板返回 403。
- **请求体**：5.2 字段（可选，非空覆盖）；`items` 传入时**整体替换**（先逻辑删除旧明细再插入，事务）。
- **响应 data**：更新后模板。
- **主要错误**：400；401；403 系统模板/越权；404。
- **约束（C-04）**：修改模板**不影响**已生成的训练安排（安排保存独立副本/快照）。

### 5.5 删除模板 `DELETE /api/training-templates/{id}`

- **权限**：登录；仅个人模板（系统模板 403）。
- **响应 data**：`null`（幂等，逻辑删除模板与明细）。
- **主要错误**：401；403；404（`【设计建议】` 不存在时返回 404 以便前端提示，或按现状返回成功）。
- **约束（FR-TPL-04）**：删除模板不删除已生成安排与历史记录。

### 5.6 复制模板 `POST /api/training-templates/{id}/copy`

- **用途**：系统模板/他人不可改的个人模板复制为当前用户独立副本（FR-TPL-03）。
- **权限**：登录；源模板为系统模板或本人模板；复制结果 `templateType=2, userId=当前用户`。
- **请求体**

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| name | string | 否 | 新模板名，默认 `原名 + " 副本"`，重名自动加序号 |

- **响应 data**：新模板完整对象（新 `id`，明细全新 `id`，`source` 记录来源模板 id）。
- **主要错误**：400 名称为空/超长；401；403；404。
- **说明**：复制为**深拷贝**，复制后与源模板完全独立。

### 5.7 模板推荐 `GET /api/training-templates/recommendations`

- **用途**：按目标/经验/器械/频率做**规则匹配**推荐（C-24，不做历史表现动态推荐）。
- **权限**：登录。
- **请求参数**

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| goal | string | 否 | 训练目标；不传取用户目标（若已配置） |
| experienceLevel | int | 否 | 经验等级；不传取用户资料 |
| equipment | string | 否 | 逗号分隔可用器械 |
| daysPerWeek | int | 否 | 期望每周训练天数 |
| limit | int | 否 | 返回条数，默认 5，最大 20 |

- **响应 data**

```json
{
  "code": 200,
  "message": "success",
  "data": [
    {
      "template": { "id": 12, "templateType": 1, "name": "一周三练", "daysPerWeek": 3, "difficulty": 2 },
      "matchScore": 86,
      "matchReasons": ["训练目标匹配：全身均衡发展", "每周频率匹配：3 天/周", "器械可满足：杠铃、哑铃"],
      "mismatches": ["经验等级略高：模板建议中级"]
    }
  ]
}
```

- **主要错误**：401；500。
- **说明**：`matchScore` 为**可解释的规则加权分**（0—100），`【设计建议】` 权重在阶段实现时冻结并写入文档；不使用机器学习。

### 5.8 模板动作替换 `POST /api/training-templates/{id}/actions/replace`

- **用途**：智能动作替换（FR-TPL-06）：按目标肌群/动作类型/可用器械给出候选与理由，**用户确认后**执行。
- **权限**：登录；仅个人模板（系统模板需先复制）。
- **请求体**

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| templateItemId | long | 是 | 被替换的模板明细 ID，须属于该模板 |
| newActionId | long | 是 | 新动作 ID，须存在且可见 |
| keepParams | boolean | 否 | 默认 true，保留组数/次数/重量/排序 |
| reason | string | 否 | 用户选择理由（可选留痕） |

- **响应 data**

```json
{
  "code": 200,
  "message": "success",
  "data": {
    "templateItemId": 101,
    "before": { "actionId": 1, "actionName": "平板卧推", "muscleGroup": "胸部", "plannedSets": 3, "plannedReps": 8 },
    "after": { "actionId": 8, "actionName": "上斜哑铃卧推", "muscleGroup": "胸部", "plannedSets": 3, "plannedReps": 8 }
  }
}
```

- **主要错误**：400 参数缺失/新动作不可用；401；403 系统模板；404 明细不属于该模板；409 新动作与已有动作重复（`【设计建议】` 允许重复但给出警告，不阻断）。
- **约束**：仅改模板，不自动修改任何已完成记录或已生成安排。

### 5.9 替换候选 `GET /api/training-templates/{id}/actions/{itemId}/candidates`【设计建议·可选】

- **用途**：为替换弹窗提供候选与推荐理由。
- **权限**：登录；模板可读。
- **请求参数**：`limit`（默认 5）、`sameMuscleOnly`（默认 true）。
- **响应 data**：`[{ "actionId": 8, "actionName": "上斜哑铃卧推", "muscleGroup": "胸部", "equipment": "哑铃", "reason": "同为目标肌群且器械可用" }]`
- **主要错误**：401；404。

### 5.10 旧模板接口（保留只读）`GET /api/templates`、`GET /api/templates/{id}`【现状】

- **状态**：`deprecated`，**保留只读**，不新增写能力（台账 A-01、Q-08）。
- **返回**：硬编码 3 套模板（`tpl-3day/tpl-4day/tpl-5day`），字段为 `id/name/daysPerWeek/goal/muscleGroups/actionCount/description/days[].actions[]`。
- **兼容策略**：前端新页面改用 `/api/training-templates`；旧页面在迁移期内可继续调用；待前端全部迁移后再评估下线（需记录变更）。
- **注意**：旧接口 `id` 为**字符串**，新接口 `id` 为**数字**，前端不可混用同一缓存键。

---

## 6. 训练安排

安排对象 `【设计建议】` 在现有 `t_training_schedule` 基础上增量扩展（决策 S-03）：

```json
{
  "id": 3,
  "userId": 6,
  "scheduleName": "增肌 4 周",
  "description": "每周四练",
  "trainingGoal": "增肌",
  "startDate": "2026-11-02",
  "endDate": "2026-11-29",
  "periodWeeks": 4,
  "weeklyFrequency": 4,
  "status": 1,
  "isPrimary": 1,
  "earlyEnd": 0,
  "earlyEndTime": null,
  "archivedTime": null,
  "sourceTemplateId": 12,
  "sourceScheduleId": null,
  "itemCount": 16,
  "progress": 0.35,
  "createTime": "2026-11-01 20:00:00",
  "updateTime": "2026-11-02 08:00:00"
}
```

### 6.1 安排列表 `GET /api/training-schedules`【现状 + 扩展】

- **用途**：多安排列表，主安排标记、状态标签。
- **权限**：登录；仅本人，`deleted=0`。
- **请求参数**（`【设计建议】` 新增，均可选）

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| status | int | 否 | 按状态过滤，可重复传 |
| isPrimary | int | 否 | 只看主安排 |
| includeArchived | boolean | 否 | 默认 false，归档安排默认不返回 |

- **响应 data**：`TrainingSchedule[]`（**保持数组**，兼容现有前端；不改为 PageResult）。

```json
{
  "code": 200,
  "message": "success",
  "data": [
    { "id": 3, "scheduleName": "增肌 4 周", "status": 1, "isPrimary": 1, "startDate": "2026-11-02", "endDate": "2026-11-29", "periodWeeks": 4, "weeklyFrequency": 4, "itemCount": 16, "earlyEnd": 0 },
    { "id": 4, "scheduleName": "减脂 2 周", "status": 2, "isPrimary": 0, "startDate": "2026-10-20", "endDate": "2026-11-03", "periodWeeks": 2, "weeklyFrequency": 3, "itemCount": 9, "earlyEnd": 1, "earlyEndTime": "2026-10-30 21:00:00" }
  ]
}
```

- **主要错误**：401；500。

### 6.2 创建安排 `POST /api/training-schedules`【现状 + 扩展】

- **用途**：从模板生成、复制、自定义三种来源创建（FR-SCH-01）。
- **权限**：登录，`userId=当前用户`。
- **请求体**

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| scheduleName | string | 是 | 安排名称 |
| description | string | 否 | 描述 |
| trainingGoal | string | 否 | 训练目标 |
| startDate | string | 是 | `yyyy-MM-dd` |
| endDate | string | 否 | 由 `periodWeeks` 推导或显式传入；两者都给时以显式为准并校验一致性 |
| periodWeeks | int | 否 | 1—4（C-17） |
| weeklyFrequency | int | 否 | 每周训练天数 |
| status | int | 否 | 默认 0 草稿；创建后由生命周期接口推进 |
| isPrimary | int | 否 | 是否主安排；为 1 时清除其他主标记（事务，Q-04） |
| sourceTemplateId | long | 否 | 来源模板；传入时按模板生成明细，`actionId` 必须映射成功 |
| sourceScheduleId | long | 否 | 复制来源安排 |
| items | array | 否 | 自定义明细（结构同 6.8） |

- **响应 data**：新建安排（含 `id`、`itemCount`）。

```json
{
  "code": 200,
  "message": "success",
  "data": { "id": 5, "scheduleName": "增肌 4 周", "status": 0, "periodWeeks": 4, "weeklyFrequency": 4, "itemCount": 16, "startDate": "2026-11-02", "endDate": "2026-11-29" }
}
```

- **主要错误**：
  - 400 名称为空、起止日期非法（结束早于开始）、`periodWeeks` 超 1—4、`trainingDay` 越界；
  - 400 **模板动作映射失败**：`data.errorCode="TEMPLATE_ACTION_UNMAPPED"`，`data.detail=[{"templateItemId":101,"actionName":"绳索推下","reason":"动作库无匹配 actionId"}]`（C-25，事务回滚）；
  - 401；403 模板不属于当前用户；404 模板/源安排不存在；409 主安排唯一冲突/日期冲突（见 6.14）。
- **说明**：从模板生成后**模板与安排相互独立**（C-04）；生成失败整体回滚，不产生半成品安排。

### 6.3 安排详情 `GET /api/training-schedules/{id}`【现状】

- **权限**：登录；仅本人（否则 403）。
- **响应 data**：`{ "schedule": {...}, "items": [...] }`（现有前端 `TrainingScheduleDetail.vue` 依赖该结构，**不得改动**）。

```json
{
  "code": 200,
  "message": "success",
  "data": {
    "schedule": { "id": 3, "scheduleName": "增肌 4 周", "status": 1, "isPrimary": 1, "startDate": "2026-11-02", "endDate": "2026-11-29", "periodWeeks": 4, "weeklyFrequency": 4 },
    "items": [
      { "id": 21, "scheduleId": 3, "actionId": 1, "actionName": "平板卧推", "muscleGroup": "胸部", "trainingDay": 1, "plannedSets": 4, "plannedReps": 6, "plannedWeight": 40.00, "restSeconds": 90, "comboType": 0, "sortOrder": 0 }
    ]
  }
}
```

- **主要错误**：401；403；404。

### 6.4 更新安排 `PUT /api/training-schedules/{id}`【现状 + 约束】

- **用途**：详情页**快速编辑**（名称/描述/起止日期/训练日参数）。
- **权限**：登录；仅本人。
- **请求体**：6.2 可编辑字段（非空覆盖）。
- **响应 data**：更新后安排。
- **主要错误**：400；401；403；404；409 状态不允许编辑（已完成/已归档安排仅允许改名与备注 `【设计建议】`）。
- **强约束**：
  - `status` **不得**通过本接口直接写入，状态流转只走 6.6—6.10（A-05）。现有实现允许写 `status`，`【设计建议】` 阶段 1 忽略该字段并记录。
  - 修改安排**不得**修改已完成记录/会话（C-04）。
  - 编辑影响范围（仅当天/未来/整套/复制为新安排）`【待确认】`（FR-SCH-06，台账 Q-03）。

### 6.5 删除安排 `DELETE /api/training-schedules/{id}`【现状 + 目标】

- **权限**：登录；仅本人。
- **响应 data**：`null`（幂等）。
- **主要错误**：401；403。
- **强约束（C-03）**：
  - 目标实现为逻辑删除（`deleted=1`，明细一并逻辑删除），**训练记录不级联删除**；记录保留 `schedule_id` 原值，展示时显示“已删除安排”或名称快照（台账 Q-02 / S-06）。
  - 现状实现为“明细物理删除 + 安排逻辑删除”，属已知偏差，阶段 1 修正（不删除既有历史数据）。

### 6.6 复制安排 `POST /api/training-schedules/{id}/copy`

- **用途**：以现有安排为模板创建新安排（FR-SCH-01）。
- **权限**：登录；源安排属于当前用户。
- **请求体**

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| scheduleName | string | 否 | 默认 `原名 + " 副本"` |
| startDate | string | 是 | 新开始日期（用于重算结束日期与训练日） |
| copyItems | boolean | 否 | 默认 true，复制明细 |
| isPrimary | int | 否 | 默认 0 |

- **响应 data**：新安排（新 `id`，`sourceScheduleId` 指向源安排）。
- **主要错误**：400；401；403；404。
- **说明**：新安排与源安排完全独立；已完成记录不复制。

### 6.7 生命周期操作 `pause` / `resume` / `archive` / `complete` / `early-end`

| 方法 + 路径 | 用途 | 允许的源状态 | 目标状态 | 主要错误 |
|---|---|---|---|---|
| `POST /api/training-schedules/{id}/pause` | 暂停 | 1 进行中 | 2 暂停 | 409 状态不允许 |
| `POST /api/training-schedules/{id}/resume` | 恢复 | 2 暂停 | 1 进行中 | 409（已归档/已完成不可恢复） |
| `POST /api/training-schedules/{id}/complete` | 正常完成 | 1/2 | 3 已完成（记录完成时间） | 409 |
| `POST /api/training-schedules/{id}/early-end` | 提前结束 | 1/2 | 3 已完成 + `earlyEnd=1` + `earlyEndTime` | 400 未确认 / 409 |
| `POST /api/training-schedules/{id}/archive` | 归档 | 3 已完成（或 1/2 + 二次确认） | 4 已归档 + `archivedTime` | 409 |

- **权限**：登录；仅本人。
- **请求体**：`early-end` 需 `{ "confirm": true, "reason": "…" }`（可选原因）；其余可空。
- **响应 data**：更新后安排（含新状态与时间字段）。

```json
{
  "code": 200,
  "message": "success",
  "data": { "id": 3, "status": 3, "earlyEnd": 1, "earlyEndTime": "2026-11-10 21:30:00" }
}
```

- **主要错误**：401；403；404；409 非法流转（如归档后 `resume`）。
- **约束（A-05）**：状态只由这些接口改变；前端不直接 `PUT status`。提前结束与正常完成必须可区分（C-17）；归档不改历史数据。

### 6.8 安排明细增删改 `POST/PUT/DELETE /api/training-schedules/{id}/items[/{itemId}]`【现状】

| 接口 | 用途 | 请求体/参数 | 响应 data |
|---|---|---|---|
| `POST /api/training-schedules/{id}/items` | 添加动作 | `actionId*`、`trainingDay*`(1—7)、`plannedSets`、`plannedReps`、`plannedWeight`、`restSeconds`、`comboType`、`comboGroupId`、`sortOrder` | 新建明细（含 `id`） |
| `PUT /api/training-schedules/{id}/items/{itemId}` | 修改参数 | 同上（非空覆盖） | 更新后明细 |
| `DELETE /api/training-schedules/{id}/items/{itemId}` | 删除明细 | path | `null`（幂等） |

- **权限**：登录；安排属于当前用户；`itemId` 必须属于该 `scheduleId`。
- **主要错误**：400 动作ID为空/训练日越界/组数次数重量为负；401；403；404 安排不存在/明细不存在或不属于该安排。
- **约束**：已完成记录不因明细修改而变化；`【设计建议】` 已被记录引用的明细优先“停用”而非删除。

### 6.9 按训练日查明细 `GET /api/training-schedules/{id}/items-by-day?trainingDay=`【现状】

- **权限**：登录；仅本人。
- **请求参数**：`trainingDay`（1—7，必填）。
- **响应 data**：`TrainingScheduleItem[]`（按 `sortOrder` 升序）。
- **主要错误**：401；403；404。

### 6.10 明细排序 `PUT /api/training-schedules/{id}/items/reorder`【设计建议】

- **用途**：拖拽排序后一次性保存，避免逐条 PUT。
- **请求体**：`{ "items": [{ "id": 21, "sortOrder": 0 }, { "id": 22, "sortOrder": 1 }] }`
- **响应 data**：`null`。
- **主要错误**：400 明细不属于该安排；401；403；404。

### 6.11 安排日历 `GET /api/training-schedules/{id}/calendar`

- **用途**：单安排维度的日历视图（计划态）。
- **权限**：登录；仅本人。
- **请求参数**

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| year | int | 否 | 默认当前年 |
| month | int | 否 | 1—12，默认当前月 |

- **响应 data**

```json
{
  "code": 200,
  "message": "success",
  "data": {
    "scheduleId": 3,
    "year": 2026,
    "month": 11,
    "days": [
      { "date": "2026-11-02", "weekIndex": 1, "trainingDay": 1, "planned": true, "plannedItemCount": 4, "plannedSets": 16, "status": "pending", "sessionId": null },
      { "date": "2026-11-03", "weekIndex": 1, "trainingDay": 2, "planned": false, "plannedItemCount": 0, "plannedSets": 0, "status": "rest", "sessionId": null },
      { "date": "2026-11-04", "weekIndex": 1, "trainingDay": 3, "planned": true, "plannedItemCount": 4, "plannedSets": 16, "status": "done", "sessionId": 88 }
    ]
  }
}
```

- **状态取值**：`done` 已完成 / `partial` 部分完成 / `pending` 尚未到期 / `missed` 已过期未完成 / `rest` 休息日 / `skipped` 已跳过。
- **主要错误**：401；403；404。

### 6.12 安排今日任务 `GET /api/training-schedules/{id}/today`

- **用途**：当前安排今日应训练内容 + 是否已开始。
- **权限**：登录；仅本人。
- **请求参数**：`date`（可选，默认今天，用于补录/回看）。
- **响应 data**

```json
{
  "code": 200,
  "message": "success",
  "data": {
    "scheduleId": 3,
    "date": "2026-11-11",
    "weekIndex": 2,
    "trainingDay": 3,
    "isTrainingDay": true,
    "status": "pending",
    "items": [
      { "scheduleItemId": 23, "actionId": 5, "actionName": "杠铃深蹲", "plannedSets": 4, "plannedReps": 6, "plannedWeight": 60.00, "restSeconds": 120, "completed": false }
    ],
    "activeSessionId": null
  }
}
```

- **主要错误**：401；403；404；400 `date` 格式错误。

### 6.13 主安排 `PUT /api/training-schedules/{id}/primary`【设计建议】

- **用途**：设置/取消主安排，首页优先展示（C-18）。
- **请求体**：`{ "isPrimary": 1 }`
- **响应 data**：`{ "id": 3, "isPrimary": 1 }`
- **主要错误**：401；403；404；409 已归档安排不可设为主安排。
- **约束**：同一用户 `isPrimary=1` 唯一，设置时清除其他标记（事务；Q-04 设计建议）。

### 6.14 冲突检测 `POST /api/training-schedules/conflict-check`【设计建议】

- **用途**：新建/调整安排前检测日期与负荷冲突，**只提醒不阻断**（FR-SCH-08：用户确认后可继续，不自动覆盖）。
- **权限**：登录。
- **请求体**

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| startDate | string | 是 | `yyyy-MM-dd` |
| endDate | string | 否 | 由 `periodWeeks` 推导 |
| periodWeeks | int | 否 | 1—4 |
| trainingDays | int[] | 否 | 周内训练日，如 `[1,3,5]` |
| excludeScheduleId | long | 否 | 编辑场景排除自身 |

- **响应 data**

```json
{
  "code": 200,
  "message": "success",
  "data": {
    "hasConflict": true,
    "maxLevel": "warning",
    "conflicts": [
      { "date": "2026-11-04", "level": "warning", "type": "same_day_multi_schedule", "message": "当日已有安排「减脂 2 周」训练任务", "schedules": [{ "id": 4, "scheduleName": "减脂 2 周", "itemCount": 4 }] },
      { "date": "2026-11-05", "level": "info", "type": "consecutive_days", "message": "连续训练天数较多，建议间隔休息", "schedules": [] }
    ]
  }
}
```

- **主要错误**：400 日期非法；401；500。
- **说明**：`level` 为 `info`/`warning`/`blocking`；`【设计建议】` V1 仅产生 `info`/`warning`，不产生 `blocking`（需求明确“用户确认后可继续”）。

---

## 7. 训练会话与逐组记录

### 7.1 会话对象

```json
{
  "id": 88,
  "userId": 6,
  "scheduleId": 3,
  "scheduleItemId": null,
  "sessionDate": "2026-11-11",
  "status": 0,
  "statusText": "进行中",
  "startTime": "2026-11-11 19:00:00",
  "finishTime": null,
  "durationSeconds": 1320,
  "totalSets": 16,
  "completedSets": 9,
  "validSets": 9,
  "totalVolume": 4820.50,
  "note": "状态不错",
  "actions": [
    {
      "sessionActionId": 301,
      "actionId": 1,
      "actionName": "平板卧推",
      "sortOrder": 0,
      "plannedSets": 4,
      "plannedReps": 6,
      "plannedWeight": 40.00,
      "completedSets": 3,
      "sets": []
    }
  ]
}
```

### 7.2 创建会话 `POST /api/training-sessions`

- **用途**：开始一次训练（关联安排或自由训练）。
- **权限**：登录，`userId=当前用户`。
- **请求体**

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| scheduleId | long | 否 | 关联安排；属于当前用户 |
| scheduleItemId | long | 否 | 关联安排明细（可选） |
| sessionDate | string | 否 | 默认今天 |
| actionIds | long[] | 否 | 自由训练时直接指定动作；关联安排时为空则按当日计划生成 |
| note | string | 否 | 备注 |

- **响应 data**：会话对象（`status=0`，含 `actions` 与各动作的计划参数；**计划值只作默认展示，不写入实际值**，C-05）。
- **主要错误**：400 参数非法（自由训练未提供动作）；401；403 安排不属于本人；404 安排不存在；409 已存在进行中的会话（`【设计建议】` 返回 `data.activeSessionId` 供前端引导继续）。
- **设计建议**：创建时按“安排当日计划”生成 `t_training_session_action` 与空的 `t_training_set_record` 骨架（`completed=0`，`planned*` 有值，`actual*` 为 null）。

### 7.3 会话详情 `GET /api/training-sessions/{id}`

- **权限**：登录；仅本人。
- **响应 data**：7.1 完整对象（`actions[].sets[]` 含逐组明细）。
- **主要错误**：401；403；404。

### 7.4 当前活跃会话 `GET /api/training-sessions/active`

- **用途**：训练执行页中途恢复 / Dashboard “继续训练”。
- **权限**：登录。
- **请求参数**：无。
- **响应 data**：会话对象；无进行中/暂停会话时 `data=null`。

```json
{
  "code": 200,
  "message": "success",
  "data": {
    "id": 88,
    "status": 1,
    "statusText": "已暂停",
    "scheduleName": "增肌 4 周",
    "startTime": "2026-11-11 19:00:00",
    "pausedSeconds": 300,
    "completedSets": 9,
    "totalSets": 16
  }
}
```

- **主要错误**：401；500。

### 7.5 会话生命周期 `start` / `finish` / `interrupt` / `resume`

| 方法 + 路径 | 用途 | 允许源状态 | 目标状态 | 说明 |
|---|---|---|---|---|
| `POST /api/training-sessions/{id}/start` | 开始训练 | 0 进行中（未开始） | 0 | 记录 `startTime`；重复调用幂等 |
| `POST /api/training-sessions/{id}/interrupt` | 暂停（临时中断） | 0 | 1 已暂停 | 记录暂停起点，累计暂停时长 |
| `POST /api/training-sessions/{id}/resume` | 恢复 | 1 | 0 | 累计暂停时长并从暂停时长中扣除 |
| `POST /api/training-sessions/{id}/finish` | 结束训练 | 0/1 | 2 已完成 | 写 `finishTime`、`durationSeconds`；汇总写入训练记录（事务） |

- **权限**：登录；仅本人；仅操作 `status in (0,1)` 的会话。
- **请求体**：`{ "note": "…" }`（可选）；`finish` 可带 `{ "autoSave": true }` 语义（前端先保存组数据再调用）。
- **响应 data**：更新后会话摘要

```json
{
  "code": 200,
  "message": "success",
  "data": {
    "id": 88,
    "status": 2,
    "statusText": "已完成",
    "finishTime": "2026-11-11 20:05:00",
    "durationSeconds": 3300,
    "totalSets": 16,
    "completedSets": 14,
    "validSets": 14,
    "totalVolume": 7250.00,
    "recordIds": [120, 121, 122, 123]
  }
}
```

- **主要错误**：401；403；404；409 状态非法（如对已完成会话再次 `finish`）/存在未填实际值的“已完成”组（`【设计建议】` 返回警告但允许结束）。
- **约束**：
  - `finish` 在**同一事务**内按动作汇总写入 `t_training_record`（每个动作一行，`sourceType=1`，`sessionId` 关联），逐组事实以 `t_training_set_record` 为准（S-10）。
  - 会话完成**不修改**安排与模板。
  - 中断/暂停仅影响会话状态，不删除已填写组数据。

### 7.6 逐组记录写入 `POST /api/training-sessions/{id}/sets`

- **用途**：新增一组实际完成数据（支持边练边存）。
- **权限**：登录；会话属于本人且 `status in (0,1)`（已完成/已中断会话不可再写，`【设计建议】`）。
- **请求体**

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| sessionActionId | long | 是 | 会话内动作 ID，须属于该会话 |
| setIndex | int | 是 | 组序号，从 1 开始；同动作内唯一 |
| plannedWeight | decimal | 否 | 计划重量（默认来自安排） |
| plannedReps | int | 否 | 计划次数 |
| actualWeight | decimal | 否 | 实际重量；自重动作允许 0 |
| actualReps | int | 否 | 实际次数 |
| weightType | int | 否 | 默认取动作 `weightType` |
| completed | int | 是 | 0 未完成 / 1 已完成 |
| restSeconds | int | 否 | 实际休息秒数（辅助数据，不计入训练量） |
| note | string | 否 | 备注 |

- **响应 data**：新建组记录（含 `id`、`isValidSet`）

```json
{
  "code": 200,
  "message": "success",
  "data": {
    "id": 902,
    "sessionId": 88,
    "sessionActionId": 301,
    "actionId": 1,
    "setIndex": 3,
    "plannedWeight": 40.00,
    "plannedReps": 6,
    "actualWeight": 42.50,
    "actualReps": 6,
    "weightType": 3,
    "completed": 1,
    "isValidSet": 1,
    "completedTime": "2026-11-11 19:22:10"
  }
}
```

- **主要错误**：400 `completed=1` 但 `actualReps<=0`（除非自重且允许）、`setIndex` 重复、`sessionActionId` 不属于该会话；401；403；404；409 会话已结束。
- **有效组判定（S-13）**：`completed=1 AND actualReps>0 AND (weightType=4 OR actualWeight>0)`；不满足时 `isValidSet=0`，仍保留数据但不计入训练量与 PR。

### 7.7 更新组记录 `PUT /api/training-sessions/{id}/sets/{setId}`

- **用途**：修改实际值/完成标记/备注。
- **权限**：登录；会话与组均属于本人；会话未完成。
- **请求体**：7.6 字段（非空覆盖）。
- **响应 data**：更新后组记录（含 `isValidSet`）。
- **主要错误**：400 数据非法；401；403；404 组不属于该会话；409 会话已完成。

### 7.8 查询组记录 `GET /api/training-sessions/{id}/sets`

- **权限**：登录；仅本人。
- **请求参数**

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| sessionActionId | long | 否 | 只看某动作 |
| actionId | long | 否 | 只看某动作（跨会话内动作） |
| completed | int | 否 | 只看已完成/未完成 |

- **响应 data**：`TrainingSetRecord[]`（按 `sessionActionId, setIndex` 升序）。
- **主要错误**：401；403；404。

---

## 8. 训练记录

### 8.1 记录对象

```json
{
  "id": 120,
  "userId": 6,
  "actionId": 1,
  "actionName": "平板卧推",
  "muscleGroup": "胸部",
  "recordDate": "2026-11-11",
  "sets": 4,
  "reps": 6,
  "weight": 42.50,
  "note": "第 4 组力竭",
  "planId": null,
  "planActionId": null,
  "scheduleId": 3,
  "scheduleItemId": 21,
  "scheduleName": "增肌 4 周",
  "sessionId": 88,
  "sourceType": 1,
  "volume": 1020.00,
  "createTime": "2026-11-11 20:05:00"
}
```

### 8.2 新增记录 `POST /api/record/create`【现状 + 扩展】

- **用途**：自由训练或手动补录（也能被会话汇总调用）。
- **权限**：登录，`userId=当前用户`。
- **请求体**

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| actionId | long | 是 | 动作必须存在且可见（A-03） |
| recordDate | string | 否 | 默认今天 |
| sets | int | 否 | 组数 |
| reps | int | 否 | 次数 |
| weight | double | 否 | 重量 kg（旧字段类型保持 Double） |
| scheduleId | long | 否 | 安排归属；传则须属于本人 |
| scheduleItemId | long | 否 | 明细归属；须属于该 schedule 且动作一致 |
| sessionId | long | 否 | `【设计建议】` 会话归属 |
| sourceType | int | 否 | 默认 2 自由训练；从会话汇总写 1 |
| note | string | 否 | 备注 |

- **响应 data**：新建记录（含 `id`）。
- **主要错误**：400 动作ID为空/动作不可见；401；403 安排不属于本人/明细不匹配；404 动作不存在；409 `sourceType=1` 但无 `sessionId`。
- **约束（C-05）**：计划值不得自动写入实际值；`sets/reps/weight` 由用户填写或会话汇总计算。

### 8.3 更新记录 `PUT /api/record/update`【现状】

- **权限**：登录；记录属于本人（否则 403）。
- **请求体**：`id*` + 8.2 字段（非空覆盖）。
- **响应 data**：更新后记录。
- **主要错误**：400 ID 为空；401；403；404。
- **约束**：`sourceType=1` 的会话汇总记录 `【设计建议】` 只允许改备注，实际数据以组记录为准，避免统计口径分裂。

### 8.4 删除记录 `DELETE /api/record/delete/{id}`【现状】

- **权限**：登录；仅本人。
- **响应 data**：`null`（幂等）。
- **主要错误**：401；403。
- **说明**：逻辑删除；不影响会话与组记录（`【设计建议】` 提示用户“删除记录不会删除会话明细”）。

### 8.5 日期区间查询 `GET /api/record/range?startDate=&endDate=`【现状】

- **权限**：登录；仅本人。
- **请求参数**：`startDate`、`endDate`（`yyyy-MM-dd`，必填；现有实现解析失败时忽略该边界）。
- **响应 data**：`TrainingRecord[]`（**保持数组**，`Records.vue` 依赖）。
- **主要错误**：401；500。
- **说明**：包含结束日；返回记录带 `actionName` 快照（F-02），避免前端显示 `actionId`。

### 8.6 分页查询 `GET /api/record/page`【新增】

- **用途**：训练记录页主列表（支持多维筛选）。
- **权限**：登录；仅本人。
- **请求参数**

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| page / pageSize | int | 否 | 分页，默认 1/10 |
| startDate / endDate | string | 否 | 日期区间 |
| actionId | long | 否 | 按动作筛选 |
| scheduleId | long | 否 | 按安排筛选 |
| sessionId | long | 否 | 按会话筛选 |
| sourceType | int | 否 | 记录来源 |
| keyword | string | 否 | 动作名/备注模糊 |

- **响应 data**：PageResult，`list` 元素为 8.1 结构（不含逐组明细）。

```json
{
  "code": 200,
  "message": "success",
  "data": {
    "list": [
      { "id": 120, "actionId": 1, "actionName": "平板卧推", "recordDate": "2026-11-11", "sets": 4, "reps": 6, "weight": 42.50, "volume": 1020.00, "scheduleId": 3, "scheduleName": "增肌 4 周", "sessionId": 88, "sourceType": 1 }
    ],
    "total": 1,
    "page": 1,
    "pageSize": 10,
    "pages": 1
  }
}
```

- **主要错误**：401；400 分页/日期参数非法（按默认兜底）。

### 8.7 记录详情 `GET /api/record/{id}`【新增】

- **用途**：查看单条记录及其逐组明细（会话汇总记录展开组明细）。
- **权限**：登录；仅本人。
- **响应 data**

```json
{
  "code": 200,
  "message": "success",
  "data": {
    "record": { "id": 120, "actionId": 1, "actionName": "平板卧推", "recordDate": "2026-11-11", "sets": 4, "reps": 6, "weight": 42.50, "volume": 1020.00, "sourceType": 1, "note": null },
    "session": { "id": 88, "status": 2, "startTime": "2026-11-11 19:00:00", "finishTime": "2026-11-11 20:05:00", "durationSeconds": 3300 },
    "schedule": { "id": 3, "scheduleName": "增肌 4 周" },
    "sets": [
      { "id": 900, "setIndex": 1, "plannedWeight": 40.00, "plannedReps": 6, "actualWeight": 40.00, "actualReps": 6, "completed": 1, "isValidSet": 1 },
      { "id": 901, "setIndex": 2, "plannedWeight": 40.00, "plannedReps": 6, "actualWeight": 42.50, "actualReps": 6, "completed": 1, "isValidSet": 1 }
    ],
    "legacy": false
  }
}
```

- **主要错误**：401；403；404。
- **兼容**：`sourceType=0` 的旧记录 `legacy=true`、`sets=[]`，前端显示“历史简化记录”（FR-REC-04），**不虚构逐组数据**。

### 8.8 动作历史 `GET /api/record/history/{actionId}`【新增】

- **用途**：某动作的历史表现（PR 页、动作详情抽屉）。
- **权限**：登录；仅本人数据。
- **请求参数**：`page`/`pageSize`（默认 1/20）、`startDate`/`endDate`、`limit`（可选，取最近 N 条）。
- **响应 data**

```json
{
  "code": 200,
  "message": "success",
  "data": {
    "actionId": 1,
    "actionName": "平板卧推",
    "list": [
      { "recordId": 120, "recordDate": "2026-11-11", "weight": 42.50, "reps": 6, "sets": 4, "volume": 1020.00, "estOneRm": 53.13, "sourceType": 1 }
    ],
    "total": 12,
    "page": 1,
    "pageSize": 20,
    "pages": 1
  }
}
```

- **主要错误**：401；404 动作不存在或不可见。

### 8.9 兼容接口 `GET /api/record/list/{planId}`【现状·保留】

- **状态**：保留兼容（旧计划模块遗留）。
- **行为**：返回该 `planId` 下属于当前用户的记录；`planId` 为空返回空数组。
- **说明**：新前端不再使用；不删除、不改语义（C-16）。

---

## 9. 个人纪录 PR

### 9.1 PR 汇总 `GET /api/training-prs`

- **用途**：PR 指标卡与列表（每个动作的最佳表现）。
- **权限**：登录；仅本人有效训练组数据。
- **请求参数**

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| actionId | long | 否 | 指定动作 |
| prType | string | 否 | `max_weight` / `max_reps_at_weight` / `max_set_volume` / `max_session_volume` / `est_1rm` |
| startDate / endDate | string | 否 | 达成时间范围 |
| muscleGroup | string | 否 | 按肌群过滤 |
| page / pageSize | int | 否 | 默认 1/20 |

- **响应 data**

```json
{
  "code": 200,
  "message": "success",
  "data": {
    "summary": {
      "totalPrCount": 24,
      "recentPrCount": 3,
      "lastPrDate": "2026-11-09",
      "weightUnit": "kg",
      "formula": "Epley: 重量 × (1 + 次数 / 30)"
    },
    "list": [
      {
        "actionId": 1,
        "actionName": "平板卧推",
        "muscleGroup": "胸部",
        "weightType": 3,
        "maxWeight": { "value": 60.00, "reps": 5, "achievedTime": "2026-11-09 19:40:00", "sourceSetId": 880 },
        "estOneRm": { "value": 70.00, "isEstimated": true, "sourceSetId": 880 },
        "maxSetVolume": { "value": 300.00, "achievedTime": "2026-11-09 19:40:00" },
        "isRecentPr": true
      }
    ],
    "total": 24,
    "page": 1,
    "pageSize": 20,
    "pages": 2
  }
}
```

- **主要错误**：401；500。
- **口径（C-23）**：`weightType` 区分单侧/双侧/杠铃/自重；自重动作不计入负重 PR（`maxWeight` 为 `null`），仅计入次数与训练量；`estOneRm` 用 **Epley** 估算并强制标注“估算值”；只统计有效组（S-13）。

### 9.2 单动作 PR 明细 `GET /api/training-prs/{actionId}`

- **权限**：登录；仅本人。
- **请求参数**：`prType`（可选，默认返回全部类型）、`months`（可选，趋势区间，默认 6）。
- **响应 data**

```json
{
  "code": 200,
  "message": "success",
  "data": {
    "actionId": 1,
    "actionName": "平板卧推",
    "weightType": 3,
    "unit": "kg",
    "current": {
      "maxWeight": 60.00,
      "maxRepsAtMaxWeight": 5,
      "maxSetVolume": 300.00,
      "maxSessionVolume": 1020.00,
      "estOneRm": 70.00
    },
    "previous": { "maxWeight": 57.50, "estOneRm": 67.00 },
    "delta": { "maxWeight": 2.50, "estOneRm": 3.00 },
    "history": [
      { "date": "2026-11-09", "maxWeight": 60.00, "estOneRm": 70.00, "sourceSetId": 880 }
    ]
  }
}
```

- **主要错误**：401；404。
- **注意**：`estOneRm` 仅对 `1 ≤ reps ≤ 15` 的有效组计算，超出范围返回 `null` 并附 `reason`（`【设计建议】`，避免荒谬估算）。

### 9.3 PR 历史时间线 `GET /api/training-prs/history`

- **用途**：PR 趋势图 / “近期 PR”卡片。
- **权限**：登录；仅本人。
- **请求参数**：`actionId`（可选）、`prType`（可选）、`startDate`/`endDate`（可选）、`page`/`pageSize`（默认 1/20）。
- **响应 data**

```json
{
  "code": 200,
  "message": "success",
  "data": {
    "list": [
      { "id": 33, "actionId": 1, "actionName": "平板卧推", "prType": "max_weight", "value": 60.00, "previousValue": 57.50, "improvement": 2.50, "achievedTime": "2026-11-09 19:40:00", "sourceSetId": 880, "sourceRecordId": 120 }
    ],
    "total": 24,
    "page": 1,
    "pageSize": 20,
    "pages": 2
  }
}
```

- **主要错误**：401；400 时间参数非法。
- **说明**：`【设计建议】` PR 默认**实时计算**（S-14），`t_training_pr` 缓存表仅作加速且可重建；接口返回必须可回溯到 `sourceSetId`。

---

## 10. 数据统计

> 原则：仅统计**真实实际训练数据**；计划数据只用于计划对比；训练量 = 实际重量 × 实际次数 × 有效完成组数（C-06）；活跃度按自然日（C-07）。

### 10.1 概览 `GET /api/statistics/overview`【现状】

- **权限**：登录；仅本人。
- **请求参数**：无。
- **响应 data**（现状字段，保持兼容；`【设计建议】` 追加字段）

```json
{
  "code": 200,
  "message": "success",
  "data": {
    "totalRecords": 32,
    "totalActions": 18,
    "totalGoals": 3,
    "totalSessions": 12,
    "totalValidSets": 214,
    "totalVolume": 48210.50,
    "trainingDays": 28,
    "currentStreakDays": 4
  }
}
```

- **主要错误**：401；500。
- **兼容**：前 3 个字段不可删改，追加字段前端按需读取。

### 10.2 趋势 `GET /api/statistics/trend?days=`【现状】

- **权限**：登录；仅本人。
- **请求参数**：`days`（int，默认 30）。
- **响应 data**：`TrainingRecord[]`（按 `recordDate` 升序，用于折线/柱状图）。

```json
{
  "code": 200,
  "message": "success",
  "data": [
    { "id": 118, "actionId": 1, "recordDate": "2026-11-09", "sets": 4, "reps": 6, "weight": 60.0, "volume": 1440.0 }
  ]
}
```

- **主要错误**：401；500。
- **设计建议**：新增 `GET /api/statistics/trend?granularity=day|week|month` 返回聚合点 `{date, volume, validSets, sessionCount}`，避免前端对原始记录二次聚合；现有返回保持不变。

### 10.3 训练量 `GET /api/statistics/volume`【现状】

- **权限**：登录；仅本人。
- **请求参数**：`planId`（可选，遗留）、`startDate`、`endDate`（可选）。
- **响应 data**

```json
{
  "code": 200,
  "message": "success",
  "data": {
    "totalVolume": 12480.00,
    "validSets": 96,
    "recordCount": 32,
    "byAction": [
      { "actionId": 1, "actionName": "平板卧推", "volume": 3600.00, "validSets": 24 }
    ],
    "byMuscleGroup": [
      { "muscleGroup": "胸部", "volume": 5200.00, "percent": 41.7 }
    ]
  }
}
```

- **主要错误**：401；500。
- **兼容**：前 3 个字段为现状字段，追加字段为 `【设计建议】`。
- **口径**：`validSets` 只计有效组；`weightType=4`（自重）不计入 `totalVolume`。

### 10.4 训练频率 `GET /api/statistics/frequency`【新增】

- **用途**：训练频率、连续天数、周/月分布。
- **权限**：登录；仅本人。
- **请求参数**

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| startDate | string | 否 | 默认近 90 天 |
| endDate | string | 否 | 默认今天 |
| granularity | string | 否 | `day`/`week`/`month`，默认 `week` |

- **响应 data**

```json
{
  "code": 200,
  "message": "success",
  "data": {
    "startDate": "2026-08-13",
    "endDate": "2026-11-11",
    "granularity": "week",
    "trainingDays": 28,
    "totalSessions": 26,
    "avgSessionsPerWeek": 2.2,
    "currentStreakDays": 4,
    "maxStreakDays": 9,
    "points": [
      { "period": "2026-W45", "startDate": "2026-11-02", "endDate": "2026-11-08", "trainingDays": 4, "sessions": 4, "validSets": 52, "volume": 12800.00 }
    ]
  }
}
```

- **主要错误**：401；400 区间/粒度非法。

### 10.5 肌群分布 `GET /api/statistics/muscle-distribution`【新增】

- **权限**：登录；仅本人。
- **请求参数**：`startDate`、`endDate`（可选）、`metric`（`volume` 默认 / `sets`）。
- **响应 data**

```json
{
  "code": 200,
  "message": "success",
  "data": {
    "metric": "volume",
    "total": 12480.00,
    "items": [
      { "muscleGroup": "胸部", "value": 5200.00, "percent": 41.7, "validSets": 48 },
      { "muscleGroup": "背部", "value": 3900.00, "percent": 31.3, "validSets": 36 },
      { "muscleGroup": "腿部", "value": 2400.00, "percent": 19.2, "validSets": 24 },
      { "muscleGroup": "未分类", "value": 980.00, "percent": 7.8, "validSets": 12 }
    ]
  }
}
```

- **主要错误**：401；400 `metric` 非法。
- **说明**：动作无 `muscleGroup` 时归入“未分类”；占比合计可能因四舍五入不等于 100%。

### 10.6 计划对比 `GET /api/statistics/plan-compare`【新增】

- **用途**：计划 vs 实际完成度（FR-STAT-02、FR-SCH-05）。
- **权限**：登录；`scheduleId` 必须属于本人。
- **请求参数**

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| scheduleId | long | 是 | 安排 ID |
| startDate / endDate | string | 否 | 默认取安排周期 |

- **响应 data**

```json
{
  "code": 200,
  "message": "success",
  "data": {
    "scheduleId": 3,
    "scheduleName": "增肌 4 周",
    "period": { "startDate": "2026-11-02", "endDate": "2026-11-29" },
    "planned": { "trainingDays": 16, "actionItems": 64, "sets": 256 },
    "actual": { "trainingDays": 9, "sessions": 9, "validSets": 132, "volume": 26400.00 },
    "completion": { "dayRate": 56.3, "setRate": 51.6, "actionCompletionRate": 54.7 },
    "byAction": [
      { "actionId": 1, "actionName": "平板卧推", "plannedSets": 16, "completedSets": 12, "completionRate": 75.0 }
    ]
  }
}
```

- **主要错误**：401；403 安排不属于本人；404 安排不存在；400 未提供 `scheduleId`。
- **口径**：`plannedSets` 由安排明细 × 周次推导（S-05：`training_day` + `start_date` + 周期）；`actual` 只来自会话/记录。

### 10.7 周活跃度 `GET /api/statistics/weekly-activity?weekStart=`【现状·保留】

- **权限**：登录。
- **响应 data**：`{weekStart, weekEnd, activeDays, recordCount, streakDays, dailyActivity[{date, dayOfWeek, active, recordCount}]}`。
- **说明**：现有 Dashboard 已使用，**保持字段不变**；`【设计建议】` 新页面改用 10.4，本接口保留兼容。

### 10.8 计划完成度 `GET /api/statistics/plan/completion?planId=`【现状·占位】

- **现状**：返回固定 0 值 + `note="训练安排模块待重构"`。
- **目标**：以 10.6 为正式实现；本接口保留占位，`【设计建议】` 阶段迁移为调用 `plan-compare` 逻辑或标记 deprecated。
- **兼容说明**：前端 `Statistics.vue` 调用的 `/api/statistics/completion` **后端并未实现**（详见 11.4-K2），需一并处理。

---

## 11. 训练日历

### 11.1 月视图 `GET /api/calendar/month?year=&month=`

- **用途**：日历页月视图，按自然日展示计划与实际状态。
- **权限**：登录；仅本人数据。
- **请求参数**

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| year | int | 否 | 默认当前年 |
| month | int | 否 | 1—12，默认当前月 |

- **响应 data**

```json
{
  "code": 200,
  "message": "success",
  "data": {
    "year": 2026,
    "month": 11,
    "days": [
      {
        "date": "2026-11-11",
        "dayOfWeek": 3,
        "isToday": true,
        "status": "done",
        "hasPlan": true,
        "hasActual": true,
        "sessionCount": 1,
        "schedules": [{ "id": 3, "scheduleName": "增肌 4 周", "isPrimary": 1 }],
        "actual": { "sessionId": 88, "validSets": 14, "volume": 7250.00, "durationSeconds": 3300 }
      },
      {
        "date": "2026-11-12",
        "dayOfWeek": 4,
        "isToday": false,
        "status": "rest",
        "hasPlan": false,
        "hasActual": false,
        "sessionCount": 0,
        "schedules": [],
        "actual": null
      }
    ],
    "summary": { "trainingDays": 9, "completedDays": 7, "missedDays": 2, "restDays": 19, "volume": 26400.00 }
  }
}
```

- **`status` 取值**：`done` 已完成 / `partial` 部分完成 / `missed` 已过期未完成 / `pending` 尚未到期 / `rest` 休息日 / `skipped` 已跳过（C-08：未完成 ≠ 已跳过）。
- **主要错误**：401；400 `month` 越界。

### 11.2 日视图 `GET /api/calendar/day?date=`

- **权限**：登录；仅本人。
- **请求参数**：`date`（`yyyy-MM-dd`，必填）。
- **响应 data**

```json
{
  "code": 200,
  "message": "success",
  "data": {
    "date": "2026-11-11",
    "status": "done",
    "schedules": [
      {
        "scheduleId": 3,
        "scheduleName": "增肌 4 周",
        "isPrimary": 1,
        "trainingDay": 3,
        "items": [
          { "scheduleItemId": 23, "actionId": 5, "actionName": "杠铃深蹲", "plannedSets": 4, "plannedReps": 6, "plannedWeight": 60.00, "completedSets": 4 }
        ]
      }
    ],
    "sessions": [
      { "sessionId": 88, "status": 2, "startTime": "2026-11-11 19:00:00", "finishTime": "2026-11-11 20:05:00", "validSets": 14, "volume": 7250.00, "note": null }
    ],
    "records": [
      { "recordId": 120, "actionId": 1, "actionName": "平板卧推", "sets": 4, "reps": 6, "weight": 42.50, "sourceType": 1 }
    ]
  }
}
```

- **主要错误**：401；400 日期格式错误。
- **说明**：同一天多安排并行时**按安排分组展示并保留归属**（C-18），不做合并覆盖。

---

## 12. AI 智能分析

> 安全约束：API Key 仅后端（`DEEPSEEK_API_KEY`）；请求前脱敏（不含用户名/手机号/邮箱/头像）；报告保存生成时快照，历史报告不随后续数据变化（C-09/C-10）。

### 12.1 授权查询 `GET /api/ai/consent`

- **用途**：判断是否已授权，决定是否弹首次授权框。
- **权限**：登录。
- **响应 data**

```json
{
  "code": 200,
  "message": "success",
  "data": {
    "consented": true,
    "consentTime": "2026-11-05 21:00:00",
    "version": "v1",
    "dataScope": ["训练安排", "训练记录与逐组数据", "身体资料（身高/体重/年龄/性别）", "健身目标", "PR 与统计指标"],
    "desensitized": true
  }
}
```

- **主要错误**：401。
- **说明**：未授权时返回 `consented=false`（**不是错误**）；真正调用分析接口时才返回 403。

### 12.2 授权提交 `POST /api/ai/consent`

- **请求体**：`{ "consented": true, "version": "v1" }`
- **响应 data**：同 12.1。
- **主要错误**：400 `version` 不匹配；401。
- **约束（A-06）**：拒绝授权不影响其他功能；记录 `user_id/consent_time/version`，后续不再重复弹首次授权（设计建议：提供“撤回授权”入口，撤回后 `consented=false`）。

### 12.3 触发分析 `POST /api/ai/analysis`

- **用途**：手动触发生成分析报告。
- **权限**：登录；须已授权。
- **请求体**

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| scheduleId | long | 否 | 分析某安排周期；为空则按日期区间 |
| startDate | string | 否 | 默认近 4 周 |
| endDate | string | 否 | 默认今天 |
| force | boolean | 否 | 默认 false；true 时忽略“近期已有成功报告”的去重提示 |

- **响应 data**

```json
{
  "code": 200,
  "message": "success",
  "data": {
    "reportId": 51,
    "status": 0,
    "statusText": "生成中",
    "period": { "startDate": "2026-10-14", "endDate": "2026-11-11" },
    "estimatedSeconds": 20
  }
}
```

- **主要错误**：
  - 403 `AI_NOT_CONSENTED`（未授权）；
  - 409 `AI_RATE_LIMITED`（同一训练周期每小时成功分析已达 3 次）；
  - 409 `AI_DUPLICATE`（同周期存在生成中报告，返回 `data.reportId`）；
  - 502/500 `AI_UPSTREAM_ERROR`（超时 60s、重试 1 次后仍失败；**失败不计数、不落库**）；
  - 400 数据区间非法。
- **实现约束（AI-02/AI-03）**：后端调用 DeepSeek `chat/completions`，模型 `deepseek-chat`，要求 JSON 输出并校验 5 部分字段；解析失败视为失败，`t_ai_analysis_report.status=2` 并记录错误信息，不生成虚假报告。

### 12.4 报告列表 `GET /api/ai/reports`

- **权限**：登录；仅本人。
- **请求参数**：`page`/`pageSize`（默认 1/10）、`status`（0/1/2）、`startDate`/`endDate`。
- **响应 data**

```json
{
  "code": 200,
  "message": "success",
  "data": {
    "list": [
      {
        "id": 51,
        "status": 1,
        "statusText": "已生成",
        "period": { "startDate": "2026-10-14", "endDate": "2026-11-11" },
        "model": "deepseek-chat",
        "confidenceLevel": 1,
        "confidenceText": "一般",
        "validRecordCount": 26,
        "coverageRate": 82.5,
        "hasSuggestions": true,
        "createTime": "2026-11-11 21:00:00"
      }
    ],
    "total": 3,
    "page": 1,
    "pageSize": 10,
    "pages": 1
  }
}
```

- **主要错误**：401。
- **说明（FR-AI-06）**：查看已有报告**不调用** AI，不消耗限流次数。

### 12.5 报告详情 `GET /api/ai/reports/{id}`

- **权限**：登录；仅本人。
- **响应 data**

```json
{
  "code": 200,
  "message": "success",
  "data": {
    "id": 51,
    "status": 1,
    "period": { "startDate": "2026-10-14", "endDate": "2026-11-11" },
    "model": "deepseek-chat",
    "generatedTime": "2026-11-11 21:00:20",
    "snapshot": {
      "sessionCount": 9,
      "validSets": 132,
      "volume": 26400.00,
      "trainingDays": 9,
      "avgSessionsPerWeek": 2.2,
      "muscleDistribution": [{ "muscleGroup": "胸部", "percent": 41.7 }],
      "topPrs": [{ "actionName": "平板卧推", "maxWeight": 60.00, "estOneRm": 70.00 }]
    },
    "confidence": {
      "level": 1,
      "text": "一般",
      "coveredPeriod": "4 周",
      "validRecordCount": 26,
      "completeness": 0.82,
      "lowConfidenceReasons": ["部分训练日无逐组数据", "有 2 天安排未打卡"]
    },
    "content": {
      "overview": "本周期共完成 9 次训练……",
      "performance": "卧推重量较上周期提升 2.5kg……",
      "strengths": ["训练频率稳定", "胸部训练量充足"],
      "problems": ["腿部训练量偏低", "连续训练天数较多"],
      "suggestions": ["将周四腿部训练提前", "卧推增加 1 组"]
    },
    "charts": {
      "volumeTrend": [{ "date": "2026-10-14", "volume": 2200.0 }],
      "muscleDistribution": [{ "muscleGroup": "胸部", "percent": 41.7 }]
    },
    "suggestions": [
      {
        "id": 301,
        "type": "adjust_sets",
        "targetType": "schedule_item",
        "targetId": 23,
        "title": "杠铃深蹲组数 4 → 5",
        "before": { "plannedSets": 4 },
        "after": { "plannedSets": 5 },
        "reason": "腿部训练量低于目标",
        "applicable": true,
        "invalidReason": null
      }
    ],
    "applyHistory": [
      { "applicationId": 12, "appliedTime": "2026-11-11 21:10:00", "itemCount": 2, "undoable": true }
    ]
  }
}
```

- **主要错误**：401；403；404。
- **说明**：`content` 五部分固定（概况/表现/优势/问题/建议，AI-03）；`snapshot` 为生成时快照，**不随当前数据变化**。

### 12.6 报告导出 `GET /api/ai/reports/{id}/export`

- **权限**：登录；仅本人。
- **请求参数**：`format`（`pdf` 默认 / `html` / `json`）。
- **响应**：
  - `format=json`：`Result` 包裹报告对象；
  - `format=pdf`：`Content-Type: application/pdf`，`Content-Disposition: attachment; filename="FitLife-AI-Report-51.pdf"`，**直接返回二进制流，不包 Result**（前端 `responseType: 'blob'`）；
  - 失败时仍返回 `Result` JSON（HTTP 200 + code）。
- **主要错误**：401；403；404；500 生成失败。
- **【待确认】Q-05 技术选型**：`【设计建议】` 前端用 `html2canvas + jsPDF` 本地生成 PDF（不在后端引入 PDF 依赖），本接口的 `pdf` 分支作为**备选**保留；阶段实现前冻结。若采用前端方案，前端只调用 12.5 获取数据，不调用本接口。

### 12.7 应用建议 `POST /api/ai/suggestions/{id}/apply`

- **用途**：应用单条 AI 建议（或报告内选中项），后端逐项校验后事务执行（C-11/AI-05）。
- **权限**：登录；建议属于本人报告；目标安排属于本人。
- **请求体**

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| itemIds | long[] | 否 | 批量应用时的建议项 ID；不传则应用路径中的 `{id}` |
| confirm | boolean | 是 | 必须为 true，否则 400 |
| note | string | 否 | 应用备注 |

- **响应 data**

```json
{
  "code": 200,
  "message": "success",
  "data": {
    "applicationId": 12,
    "appliedCount": 2,
    "skippedCount": 1,
    "appliedItems": [
      {
        "suggestionId": 301,
        "targetType": "schedule_item",
        "targetId": 23,
        "before": { "plannedSets": 4, "plannedReps": 6, "plannedWeight": 60.00 },
        "after": { "plannedSets": 5, "plannedReps": 6, "plannedWeight": 60.00 }
      }
    ],
    "skippedItems": [
      { "suggestionId": 302, "reason": "目标训练日已完成，不可修改" }
    ],
    "undoable": true
  }
}
```

- **主要错误**：
  - 400 `confirm` 非 true / 空选择；
  - 403 目标安排不属于本人 / 报告不属于本人；
  - 404 建议或目标不存在；
  - 409 目标安排状态不允许（已完成/已归档/提前结束，C-12）；**全部选中项均不合法**时整体失败；
  - 500 事务失败（整体回滚，不留半成品）。
- **约束（C-12）**：仅可改“进行中安排”的未完成训练日内容；不可改已完成记录/组/会话、用户资料、训练目标；可改：增删替换动作、顺序、组数、次数、重量、休息时间。

### 12.8 撤销应用 `POST /api/ai/suggestions/applications/{id}/undo`

- **用途**：撤销单次 AI 应用（C-13/AI-06）。
- **权限**：登录；应用记录属于本人。
- **请求体**：`{ "confirm": true }`。
- **响应 data**

```json
{
  "code": 200,
  "message": "success",
  "data": {
    "applicationId": 12,
    "restoredCount": 2,
    "restoredItems": [
      { "targetType": "schedule_item", "targetId": 23, "current": { "plannedSets": 5 }, "restored": { "plannedSets": 4 } }
    ],
    "undoTime": "2026-11-11 21:20:00"
  }
}
```

- **主要错误**：
  - 409 `UNDO_NOT_ALLOWED`：目标当前值已不等于“应用后值”（用户手动改过）→ `message="数据已变更，无法撤销"`；
  - 409 已撤销过（`undoTime != null`）；
  - 403；404；
  - 500 事务回滚。
- **约束**：只恢复本次涉及的参数，不影响后续无关的手动修改，不改已完成记录；撤销本身事务执行。

---

## 13. 备份与恢复

### 13.1 导出 `GET /api/backup/export`

- **用途**：导出个人训练数据 JSON（FR-BACKUP-01）。
- **权限**：登录；仅导出本人数据；**不含**系统预设模板（FR-BACKUP-02）。
- **请求参数**

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| scope | string | 否 | `all`（默认）/ `templates` / `schedules` / `records` |
| pretty | boolean | 否 | 是否格式化输出，默认 true |

- **响应**：成功时**直接返回文件流**（非 Result 包装）

```
Content-Type: application/json; charset=UTF-8
Content-Disposition: attachment; filename="fitlife-backup-6-20261111-213000.json"
```

文件内容结构：

```json
{
  "backupVersion": "1.0",
  "exportTime": "2026-11-11 21:30:00",
  "appVersion": "1.0.0",
  "userRef": "u_6",
  "counts": { "templates": 4, "schedules": 2, "scheduleItems": 25, "sessions": 9, "setRecords": 132, "records": 32, "prs": 24 },
  "data": {
    "templates": [{ "tempId": "tpl_1", "name": "我的增肌计划", "items": [{ "actionName": "平板卧推", "actionId": 1 }] }],
    "schedules": [{ "tempId": "sch_1", "scheduleName": "增肌 4 周", "items": [{ "tempId": "it_1", "actionId": 1, "trainingDay": 1 }] }],
    "sessions": [{ "tempId": "ses_1", "scheduleTempId": "sch_1", "sessionDate": "2026-11-11", "sets": [] }],
    "records": [{ "recordDate": "2026-11-11", "actionId": 1, "sets": 4, "reps": 6, "weight": 42.5, "sourceType": 1 }],
    "prs": [{ "actionId": 1, "prType": "max_weight", "value": 60.0, "achievedTime": "2026-11-09 19:40:00" }]
  }
}
```

- **主要错误**：401；400 `scope` 非法；500（生成失败返回 Result JSON）。
- **说明**：
  - 使用 `tempId` 表达导出内的临时引用，**不导出真实自增 ID**，避免导入时污染现有主键（`【设计建议】`）。
  - `【待确认】Q-07`：V1 是否包含会话/组/记录/PR；本设计默认包含，AI 报告仅含元数据、不含正文。

### 13.2 导入 `POST /api/backup/import`

- **用途**：将备份 JSON **作为新数据**导入，绝不覆盖现有（C-14/FR-BACKUP-03）。
- **权限**：登录；导入结果归属当前用户。
- **请求**：`multipart/form-data`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| file | file | 是 | `.json` 备份文件，≤10MB |
| dryRun | boolean | 否 | 默认 false；true 时只校验不写库 |
| conflictStrategy | string | 否 | 仅支持 `rename`（默认，重名加序号）；**不提供 overwrite** |

- **响应 data**

```json
{
  "code": 200,
  "message": "success",
  "data": {
    "backupVersion": "1.0",
    "imported": { "templates": 4, "schedules": 2, "scheduleItems": 25, "sessions": 9, "setRecords": 132, "records": 32 },
    "skipped": [{ "type": "template", "name": "我的增肌计划", "reason": "重名，已重命名为「我的增肌计划(1)」" }],
    "warnings": [],
    "durationMs": 860
  }
}
```

- **主要错误**：
  - 400 文件为空/非 JSON/缺少 `backupVersion`/版本不兼容（`data.errorCode="BACKUP_VERSION_UNSUPPORTED"`）；
  - 409 导入过程中检测到字段不完整（`data.errorCode="BACKUP_SCHEMA_INVALID"`，附缺失字段列表，**事务回滚**）；
  - 413 文件过大（若启用）；
  - 401；500（回滚）。
- **约束**：全部作为新数据；重建 ID 与关联（`tempId` 映射）；**严禁** DROP/TRUNCATE/覆盖/清空；系统模板不被覆盖（FR-BACKUP-02）。

### 13.3 备份日志 `GET /api/backup/logs`

- **权限**：登录；仅本人日志。
- **请求参数**：`page`/`pageSize`（默认 1/10）、`type`（`export`/`import`）。
- **响应 data**

```json
{
  "code": 200,
  "message": "success",
  "data": {
    "list": [
      { "id": 7, "type": "export", "fileName": "fitlife-backup-6-20261111-213000.json", "result": "success", "recordCount": 32, "createTime": "2026-11-11 21:30:00" }
    ],
    "total": 1,
    "page": 1,
    "pageSize": 10,
    "pages": 1
  }
}
```

- **主要错误**：401。
- **说明**：`t_data_backup_log` 为可选表（S-16），未建表时本接口返回空列表而非报错（`【设计建议】`）。

---

## 14. Dashboard

### 14.1 首页汇总 `GET /api/dashboard/summary`

- **用途**：一次请求聚合首页全部卡片数据，减少并发请求（FR-DASH）。
- **权限**：登录；仅本人数据。
- **请求参数**：`date`（可选，默认今天，用于查看历史某日首页）。

- **响应 data**

```json
{
  "code": 200,
  "message": "success",
  "data": {
    "date": "2026-11-11",
    "todayTasks": [
      {
        "scheduleId": 3,
        "scheduleName": "增肌 4 周",
        "isPrimary": 1,
        "trainingDay": 3,
        "items": [{ "scheduleItemId": 23, "actionName": "杠铃深蹲", "plannedSets": 4, "plannedReps": 6 }],
        "status": "pending",
        "activeSessionId": null
      }
    ],
    "primarySchedule": { "id": 3, "scheduleName": "增肌 4 周", "status": 1, "progress": 0.35, "daysLeft": 18, "isPrimary": 1 },
    "weekStats": { "weekStart": "2026-11-09", "weekEnd": "2026-11-15", "sessions": 3, "trainingDays": 3, "validSets": 46, "volume": 9800.00 },
    "recentRecords": [
      { "id": 120, "recordDate": "2026-11-11", "actionName": "平板卧推", "sets": 4, "reps": 6, "weight": 42.50 }
    ],
    "recentPrs": [
      { "actionId": 1, "actionName": "平板卧推", "prType": "max_weight", "value": 60.00, "achievedTime": "2026-11-09 19:40:00" }
    ],
    "goalProgress": { "total": 3, "completed": 1, "topGoal": { "id": 9, "title": "卧推 70kg", "currentValue": 60.0, "targetValue": 70.0, "percent": 85.7 } },
    "aiEntry": { "hasConsent": true, "latestReportId": 51, "latestReportTime": "2026-11-11 21:00:00", "suggestionsPendingCount": 2 }
  }
}
```

- **主要错误**：401；500。
- **说明**：
  - 数据必须来自真实记录与当前安排状态；无数据时各字段返回空数组/`null`，不返回假数据。
  - 聚合接口内部**只读**，不触发 AI、不写库。

---

## 15. 接口权限矩阵

> 所有接口均需 `Authorization`（除注册/登录）；“归属”指是否校验资源属于当前用户。

### 15.1 认证 / 用户 / 目标

| 接口 | 需登录 | 归属校验 | 说明 |
|---|---|---|---|
| POST /api/user/register | 否 | — | 公开 |
| POST /api/user/login | 否 | — | 公开 |
| GET /api/user/info | 是 | 自身 | 只读本人 |
| PUT /api/user/profile | 是 | 自身 | `id` 强制为当前用户 |
| POST /api/user/logout | 是 | 自身 | 建议·可选 |
| GET /api/user/onboarding-status | 是 | 自身 | 建议·可选 |
| GET /api/goal/list | 是 | 是 | `user_id` 条件 |
| POST /api/goal/create | 是 | 是 | 强制写当前用户 |
| PUT /api/goal/update | 是 | 是 | 现有已校验 |
| DELETE /api/goal/delete/{id} | 是 | **否（缺口）** | 需补齐 |
| PUT /api/goal/progress/{id} | 是 | **否（缺口）** | 需补齐 |

### 15.2 动作

| 接口 | 需登录 | 归属校验 | 说明 |
|---|---|---|---|
| GET /api/action/list | 是 | 是 | 本人 + 公共 |
| GET /api/action/search | 是 | 是 | 本人 + 公共 |
| GET /api/action/{id} | 是 | 是 | 建议新增 |
| POST /api/action/create | 是 | 是 | `isPublic=0` |
| PUT /api/action/update | 是 | 是 | 公共动作 403 |
| PUT /api/action/update/{id} | 是 | 是 | 同上 |
| DELETE /api/action/delete/{id} | 是 | 是 | 逻辑删除 |

### 15.3 模板

| 接口 | 需登录 | 归属校验 | 说明 |
|---|---|---|---|
| GET /api/training-templates | 是 | 是 | 系统模板 + 本人 |
| POST /api/training-templates | 是 | 是 | 强制个人模板 |
| GET /api/training-templates/{id} | 是 | 是 | 系统可读，个人仅本人 |
| PUT /api/training-templates/{id} | 是 | 是 | 系统模板 403 |
| DELETE /api/training-templates/{id} | 是 | 是 | 系统模板 403 |
| POST /api/training-templates/{id}/copy | 是 | 是 | 结果为本人副本 |
| GET /api/training-templates/recommendations | 是 | — | 只读规则匹配 |
| POST /api/training-templates/{id}/actions/replace | 是 | 是 | 仅个人模板 |
| GET /api/training-templates/{id}/actions/{itemId}/candidates | 是 | 是 | 建议·可选 |
| GET /api/templates（旧） | 是 | — | 只读兼容 |

### 15.4 训练安排

| 接口 | 需登录 | 归属校验 | 说明 |
|---|---|---|---|
| GET /api/training-schedules | 是 | 是 | `user_id` 条件 |
| POST /api/training-schedules | 是 | 是 | 强制当前用户；模板归属校验 |
| GET /api/training-schedules/{id} | 是 | 是 | 403/404 |
| PUT /api/training-schedules/{id} | 是 | 是 | 不写 status |
| DELETE /api/training-schedules/{id} | 是 | 是 | 逻辑删除，不删记录 |
| POST /api/training-schedules/{id}/copy | 是 | 是 | 源安排须本人 |
| POST /api/training-schedules/{id}/pause | 是 | 是 | 后端控制状态 |
| POST /api/training-schedules/{id}/resume | 是 | 是 | 同上 |
| POST /api/training-schedules/{id}/archive | 是 | 是 | 同上 |
| POST /api/training-schedules/{id}/complete | 是 | 是 | 同上 |
| POST /api/training-schedules/{id}/early-end | 是 | 是 | 需 confirm |
| GET /api/training-schedules/{id}/calendar | 是 | 是 | 只读 |
| GET /api/training-schedules/{id}/today | 是 | 是 | 只读 |
| POST /api/training-schedules/conflict-check | 是 | 是 | 仅查本人安排 |
| POST /api/training-schedules/{id}/items | 是 | 是 | 明细归属校验 |
| PUT /api/training-schedules/{id}/items/{itemId} | 是 | 是 | `itemId` 须属该安排 |
| DELETE /api/training-schedules/{id}/items/{itemId} | 是 | 是 | 同上 |
| GET /api/training-schedules/{id}/items-by-day | 是 | 是 | 只读 |
| PUT /api/training-schedules/{id}/items/reorder | 是 | 是 | 建议新增 |

### 15.5 会话 / 逐组

| 接口 | 需登录 | 归属校验 | 说明 |
|---|---|---|---|
| POST /api/training-sessions | 是 | 是 | 安排须本人 |
| GET /api/training-sessions/{id} | 是 | 是 | 403/404 |
| GET /api/training-sessions/active | 是 | 是 | 仅本人 |
| POST /api/training-sessions/{id}/start | 是 | 是 | 状态机校验 |
| POST /api/training-sessions/{id}/finish | 是 | 是 | 事务汇总记录 |
| POST /api/training-sessions/{id}/interrupt | 是 | 是 | 状态机校验 |
| POST /api/training-sessions/{id}/resume | 是 | 是 | 状态机校验 |
| POST /api/training-sessions/{id}/sets | 是 | 是 | 会话+动作双重归属 |
| PUT /api/training-sessions/{id}/sets/{setId} | 是 | 是 | 组须属该会话 |
| GET /api/training-sessions/{id}/sets | 是 | 是 | 只读 |

### 15.6 记录 / PR / 统计 / 日历 / Dashboard

| 接口 | 需登录 | 归属校验 | 说明 |
|---|---|---|---|
| POST /api/record/create | 是 | 是 | 安排/明细归属校验 |
| PUT /api/record/update | 是 | 是 | 现有已校验 |
| DELETE /api/record/delete/{id} | 是 | 是 | 逻辑删除 |
| GET /api/record/range | 是 | 是 | `user_id` |
| GET /api/record/page | 是 | 是 | 建议新增 |
| GET /api/record/{id} | 是 | 是 | 建议新增 |
| GET /api/record/history/{actionId} | 是 | 是 | 建议新增 |
| GET /api/record/list/{planId} | 是 | 是 | 兼容保留 |
| GET /api/training-prs | 是 | 是 | 仅本人有效组 |
| GET /api/training-prs/{actionId} | 是 | 是 | 同上 |
| GET /api/training-prs/history | 是 | 是 | 同上 |
| GET /api/statistics/overview | 是 | 是 | — |
| GET /api/statistics/trend | 是 | 是 | — |
| GET /api/statistics/volume | 是 | 是 | — |
| GET /api/statistics/frequency | 是 | 是 | 新增 |
| GET /api/statistics/muscle-distribution | 是 | 是 | 新增 |
| GET /api/statistics/plan-compare | 是 | 是 | 安排须本人 |
| GET /api/statistics/weekly-activity | 是 | 是 | 现有 |
| GET /api/statistics/plan/completion | 是 | 是 | 占位 |
| GET /api/calendar/month | 是 | 是 | 新增 |
| GET /api/calendar/day | 是 | 是 | 新增 |
| GET /api/dashboard/summary | 是 | 是 | 新增 |

### 15.7 AI / 备份

| 接口 | 需登录 | 归属校验 | 说明 |
|---|---|---|---|
| GET /api/ai/consent | 是 | 自身 | 只读 |
| POST /api/ai/consent | 是 | 自身 | 写授权 |
| POST /api/ai/analysis | 是 | 是 | 需已授权 + 限流 |
| GET /api/ai/reports | 是 | 是 | 仅本人 |
| GET /api/ai/reports/{id} | 是 | 是 | 403/404 |
| GET /api/ai/reports/{id}/export | 是 | 是 | 同上 |
| POST /api/ai/suggestions/{id}/apply | 是 | 是 | 建议与目标双重归属 |
| POST /api/ai/suggestions/applications/{id}/undo | 是 | 是 | 应用记录归属 |
| GET /api/backup/export | 是 | 自身 | 仅导出本人 |
| POST /api/backup/import | 是 | 自身 | 导入为本人新数据 |
| GET /api/backup/logs | 是 | 是 | 仅本人日志 |

---

## 16. 接口与表 / 服务对应关系

> 表名依据决策台账 S-01—S-17；服务名按现有分层（`Controller → Service → Mapper`）规划。

| 接口组 | 主要表 | 建议 Service | 说明 |
|---|---|---|---|
| `/api/user/*` | `t_user` | `UserServiceImpl` | BCrypt；逻辑删除 |
| `/api/goal/*` | `t_goal` | `GoalServiceImpl` | 需补归属校验 |
| `/api/action/*` | `t_training_action` | `TrainingActionServiceImpl` | 扩展 `action_type`/`weight_type`/`is_active` |
| `/api/templates`（旧） | 无（硬编码） | `TrainingTemplateController` 内联 | 只读兼容 |
| `/api/training-templates` | `t_training_template`、`t_training_template_item`、`t_training_action` | `TrainingTemplateService`（新增） | 系统模板 `user_id=NULL`（冻结 S-01，兼容历史 `0`） |
| `/api/training-schedules` | `t_training_schedule`、`t_training_schedule_item` | `TrainingScheduleServiceImpl` | 扩展 `is_primary`/`period_weeks` 等 |
| 安排日历/今日 | `t_training_schedule`、`t_training_schedule_item`、`t_training_session`、`t_training_set_record` | `TrainingScheduleService` + `CalendarService` | 日期由 `start_date + training_day` 推导（S-05） |
| 冲突检测 | `t_training_schedule`、`t_training_schedule_item` | `TrainingScheduleService` | 只读计算 |
| `/api/training-sessions` | `t_training_session`、`t_training_session_action` | `TrainingSessionService`（新增） | 状态机 + 事务 |
| `/api/training-sessions/{id}/sets` | `t_training_set_record`、`t_training_action` | `TrainingSessionService` / `TrainingSetService` | 有效组判定 S-13 |
| `/api/record/*` | `t_training_record`、`t_training_action`、`t_training_schedule` | `TrainingRecordServiceImpl` | 保持旧字段；扩展 `session_id`/`source_type` |
| `/api/training-prs` | `t_training_set_record`、`t_training_action`、`t_training_pr`（缓存，可选） | `TrainingPrService`（新增） | 实时计算 + 可重建缓存 |
| `/api/statistics/*` | `t_training_record`、`t_training_set_record`、`t_training_session`、`t_training_schedule*`、`t_goal` | `StatisticsService`（新增） | 现 Controller 直连 Mapper，建议下沉 Service |
| `/api/calendar/*` | `t_training_schedule*`、`t_training_session`、`t_training_set_record`、`t_training_record` | `CalendarService`（新增） | 状态派生，不建日历表 |
| `/api/ai/*` | `t_ai_analysis_report`、`t_ai_suggestion`、`t_ai_suggestion_apply_history`、`t_ai_user_consent` | `AiAnalysisService`、`AiSuggestionService`（新增） | 快照 TEXT；限流按报告计数 |
| `/api/backup/*` | `t_training_template*`、`t_training_schedule*`、`t_training_session*`、`t_training_record`、`t_training_pr`、`t_data_backup_log`（可选） | `BackupService`（新增） | 事务导入，不覆盖 |
| `/api/dashboard/summary` | 上述多表 | `DashboardService`（新增） | 只读聚合 |

**表结构约束（供数据库设计对齐）**：MySQL 5.6.21 不使用 JSON 类型（用 TEXT 存 JSON 字符串）、不使用 `ALTER/INDEX IF NOT EXISTS`、不使用窗口函数、不使用外键（S-17）；所有新表含 `deleted`（0/1）与 `create_time`/`update_time`。

---

## 17. 与现有接口的兼容说明

### 17.1 保持不变的契约

| 项 | 兼容策略 |
|---|---|
| `Result{code,message,data}` | 不改变字段名与语义；新增字段只能加在 `data` 内 |
| HTTP 200 + 业务 code | 现有接口保持；新增接口在阶段 1 统一决策（见 1.3） |
| 裸 token | 保持不变；`Bearer` 仅作为后端兼容增强（Q-10） |
| `GET /api/training-schedules` 返回数组 | 不改为分页对象，筛选参数为可选追加 |
| `GET /api/training-schedules/{id}` → `{schedule, items}` | 结构不变，items 追加字段 |
| `GET /api/record/range` 返回数组 | 不变 |
| `GET /api/record/list/{planId}` | **保留**，只读，不删除（C-16） |
| `GET /api/templates`、`/api/templates/{id}` | **保留只读**，标记 deprecated；新增模板一律走 `/api/training-templates` |
| `/api/statistics/overview|trend|volume` | 字段不改，只追加 |
| `/api/statistics/weekly-activity` | 字段不改 |
| `/api/action/*`、`/api/goal/*`、`/api/user/*` | 路径与语义不变；仅追加可选字段 |

### 17.2 旧模板接口与新模板接口并存

- 旧接口 `id` 为字符串（`tpl-3day`），新接口 `id` 为数字；**不得**互相透传。
- 旧接口无持久化，无法编辑/删除/复制；需要这些能力时前端必须切换到新接口。
- 旧接口返回的动作只有 `name/muscleGroup/plannedSets/plannedReps`，**没有 `actionId`**；因此“用旧模板直接生成安排”不可行（C-25 要求真实 `actionId`）。`【设计建议】` 旧前端“使用模板”入口在阶段 2 切换到新接口的“从模板生成安排”向导。

### 17.3 前端已有调用与已知缺陷（仅记录，本阶段不修复）

| 编号 | 现象 | 位置 | 处理建议 |
|---|---|---|---|
| K1 | 从模板创建时请求 `/api/api/templates/{id}`（`path` 已含 `/api` 又叠加 `baseURL=/api`），必然 404 | `TrainingScheduleCreate.vue` 的 `request.get('/api/templates/' + id)` | 阶段前端改造时改为 `/training-templates/{id}` 或 `/templates/{id}` |
| K2 | 前端请求 `/api/statistics/completion`，后端只有 `/api/statistics/plan/completion`，该页数据必然失败 | `Statistics.vue` | 阶段 1 补 `GET /api/statistics/completion` 或前端改用 `plan-compare` |
| K3 | 401 响应体为 `Result.toString()`（非合法 JSON），前端不可解析 | `LoginInterceptor.writeError` | 保持前端只看 HTTP 状态码；阶段 1 改为 Jackson 序列化并补测试 |
| K4 | `GET /api/action/list` 忽略 query 参数，前端筛选无效 | `TrainingActionServiceImpl.listActions` | 阶段 2 改为结构化过滤（见 4.2） |
| K5 | `deleteGoal`/`updateProgress` 缺少归属校验 | `GoalServiceImpl` | 阶段 1 补齐（安全） |
| K6 | 删除安排时明细为物理删除 | `TrainingScheduleServiceImpl.deleteSchedule` | 阶段 1 改逻辑删除，不删历史数据 |
| K7 | `Date` 序列化格式未全局配置，前端 `substring(0,10)` 存在风险 | `application.yml` 未配置 Jackson | 阶段 1 统一为 1.6 格式 |
| K8 | 登录失败返回 `code=401` 但 HTTP 200，与拦截器 401 语义不同 | `UserServiceImpl.login` | 前端已按 `code` 判定；文档明确区分 |
| K9 | `TrainingTemplateController` 硬编码中文存在编码风险（历史报告提及乱码） | `docs/13` 遗留问题 | 阶段 1 统一 UTF-8 与 `Content-Type` 校验 |

### 17.4 变更管理原则

1. 只增不改：新增字段/接口不破坏旧调用；确需修改语义时保留旧行为并新增版本化接口。
2. 旧表旧字段不删不改类型（`plan_id`、`plan_action_id`、`weight` 等）。
3. 任何契约变更必须同步更新本文档与《FitLife 需求决策台账》，并在阶段报告记录影响范围。
4. 前端接口迁移采用“新旧并行 → 观察 → 标记 deprecated → 再评估下线”，不直接删除。

---

## 18. 统一错误响应示例

### 18.1 成功

```json
{ "code": 200, "message": "success", "data": { "id": 3 } }
```

### 18.2 参数校验失败（400）

```json
{
  "code": 400,
  "message": "训练日必须为 1-7",
  "data": null
}
```

带字段明细（`【设计建议】`）：

```json
{
  "code": 400,
  "message": "参数校验失败",
  "data": {
    "errorCode": "VALIDATION_FAILED",
    "fields": [
      { "field": "trainingDay", "message": "必须为 1-7" },
      { "field": "plannedSets", "message": "必须大于 0" }
    ]
  }
}
```

### 18.3 未登录 / Token 失效（HTTP 401）

```http
HTTP/1.1 401 Unauthorized
Content-Type: application/json
```

```json
{ "code": 401, "message": "登录已过期，请重新登录", "data": null }
```

> 现状实现写出的 body 非法（K3），前端只依赖 HTTP 状态码；修正后即为上述结构。

### 18.4 越权（403）

```json
{ "code": 403, "message": "无权访问该训练安排", "data": null }
```

### 18.5 资源不存在（404）

```json
{ "code": 404, "message": "训练安排不存在或已删除", "data": null }
```

### 18.6 状态冲突（409）

```json
{
  "code": 409,
  "message": "已归档的安排不能恢复为进行中",
  "data": { "errorCode": "SCHEDULE_STATUS_INVALID", "currentStatus": 4 }
}
```

### 18.7 AI 未授权（403）

```json
{
  "code": 403,
  "message": "请先阅读并同意 AI 数据使用说明",
  "data": { "errorCode": "AI_NOT_CONSENTED", "consentVersion": "v1" }
}
```

### 18.8 AI 限流（409）

```json
{
  "code": 409,
  "message": "本训练周期分析次数已达上限（3 次/小时），请稍后再试",
  "data": { "errorCode": "AI_RATE_LIMITED", "retryAfterSeconds": 1800 }
}
```

### 18.9 模板动作映射失败（400）

```json
{
  "code": 400,
  "message": "模板中存在无法映射的动作，已取消本次生成",
  "data": {
    "errorCode": "TEMPLATE_ACTION_UNMAPPED",
    "detail": [
      { "templateItemId": 101, "actionName": "绳索推下", "reason": "动作库中无对应 actionId，请先在动作库创建" }
    ]
  }
}
```

### 18.10 服务器异常（500）

```json
{
  "code": 500,
  "message": "服务异常，请稍后重试",
  "data": null
}
```

---

## 19. 待确认与实施注意

| 编号 | 事项 | 影响 | 本设计处理 |
|---|---|---|---|
| A-01 | 新接口是否启用 HTTP 语义状态码（400/403/404/409） | 前端拦截器改造 | 默认沿用 HTTP 200 + code；阶段 1 冻结 |
| A-02 | AI 报告 PDF 生成方式（前端/后端） | 12.6 接口是否保留 | 设计建议前端生成，接口作备选（Q-05） |
| A-03 | 备份范围是否包含会话/组/记录/PR；是否含 AI 报告正文 | 13.1/13.2 数据量 | 建议含会话与组，AI 仅元数据（Q-07） |
| A-04 | 安排编辑影响范围（仅当天/未来/整套/复制） | 6.4 请求参数 | 需新增版本化/实例化模型，阶段 4 冻结（Q-03） |
| A-05 | 主安排是否强制唯一 | 6.13 冲突处理 | 建议唯一（Q-04） |
| A-06 | 记录展示“已删除安排”还是名称快照 | 8.1/8.7 字段 | 建议保存 `schedule_name_snapshot`（Q-02） |
| A-07 | 有效组判定是否引入 RPE 等可信度条件 | 7.6/PR/统计口径 | 当前采用 S-13 三条件，不引入额外字段 |
| A-08 | 旧接口下线时间 | 前端迁移节奏 | 保留只读，观察后再定（Q-08） |

---

## 20. 跨文档一致性说明（与并行总体设计文档）

本节记录本契约与同期其他总体设计文档之间的**已知差异**，供阶段 1 冻结时统一处理。**本契约的端点与字段以本文档为准**；差异不涉及代码或数据库变更，仅属设计对齐。

| 编号 | 差异点 | 本文档 | 并行文档 | 建议处理 |
|---|---|---|---|---|
| X-01 | 会话状态枚举 | `0 进行中 / 1 已暂停 / 2 已完成 / 3 已中断`（因需 pause/resume） | 《数据库详细设计》`t_training_session.status`：`0 进行中 / 1 已完成 / 2 已中断`，无暂停位 | 二者取一：①数据库增加 `paused`(0/1)、`paused_seconds` 两列，`status` 保持三态；②`status` 扩为四态。**倾向方案 ①**（不改既有枚举语义），并在 API 响应中同时返回 `status` 与 `paused`；阶段 1 冻结后同步修订本节 |
| X-02 | 会话结束时间字段名 | `finishTime` | 表列 `end_time` | DTO 建议统一为 `endTime`（与列名一致），或保留 `finishTime` 并在 DTO 注释映射；阶段 1 冻结 |
| X-03 | PR 类型表示 | 字符串枚举 `max_weight / max_reps_at_weight / max_set_volume / max_session_volume / est_1rm` | 表列 `pr_type`：`1 最大重量 / 2 同重量最大次数 / 3 单组训练量 / 4 单次训练总量 / 5 估算 1RM` | 建议 API 保持字符串可读枚举，服务层做 1—5 映射；若最终统一整型，则本文档 PR 接口枚举同步改为 1—5 |
| X-04 | AI 建议应用/撤销路径 | `POST /api/ai/suggestions/{id}/apply`、`POST /api/ai/suggestions/applications/{id}/undo` | 《AI 模块技术设计》`POST /api/ai/suggestions/apply`（body 传 itemIds）、`POST /api/ai/applications/{id}/undo`；另有 `/reports/{id}/retry`、`/reports/{id}/suggestions`、`GET /applications`、`DELETE /consent` | 本契约按任务约定路径冻结；AI 文档中的补充能力（重试、建议列表、应用历史、撤回授权）可作为**增量接口**并入，不改变本契约既有端点 |
| X-05 | AI 错误码风格 | 标准 `code`(403/409/…) + `data.errorCode` 字符串子码 | 五位业务子码（如 `40301` 未授权、`42201` 参数非法） | 建议保留标准 `code` 以统一前端拦截逻辑，五位子码作为 `data.errorCode` 的取值映射表（如 `40301 → AI_NOT_CONSENTED`） |
| X-06 | 备份接口 | `/api/backup/export`、`/api/backup/import`、`/api/backup/logs` | 备份文档另有 `/api/backup/export/preview` | 预览为可选增强，不冲突；若实现则列为新增接口并补充本文档 |
| X-07 | PR/记录前缀 | `/api/training-prs`、`/api/record` | 《系统总体架构设计》提及 `/api/pr`、`/api/training-records` | 以本文档路径为契约基线，架构文档需同步；如保留别名，需明确废弃时间 |
| X-08 | 响应 HTTP 语义 | 默认 HTTP 200 + `code`；401 用 HTTP 401 | 各文档均遵循 HTTP 200 + `code` | 已一致；若后续启用 HTTP 语义状态码，需全局统一（见 1.3） |

**冻结顺序建议**：X-01/X-02（影响表结构与执行页）→ X-03（影响 PR 与统计）→ X-04/X-05（影响 AI 前后端联调）→ X-06/X-07（文档级同步）。冻结结果需回写本文档与《FitLife 需求决策台账》变更记录。

---

（本文档仅为总体设计交付物，不涉及代码修改、数据库迁移与数据清理。）
