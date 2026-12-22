# FitLife 前端页面与交互设计

## 0. 文档元信息

| 项目 | 内容 |
|---|---|
| 文档名称 | FitLife 个人健身管理系统 前端页面与交互设计 |
| 文档版本 | V1.0（总体设计稿） |
| 编制日期 | 2026-11-10 |
| 项目阶段 | 总体设计（**不修改任何业务代码、不执行数据库迁移**） |
| 上游依据 | 《FitLife 需求规格说明书》《FitLife 需求决策台账》《FitLife API 接口设计》、现有前端代码实读（路由、Layout、Records、训练安排三页、TrainingTemplates、Dashboard、styles/index.css） |
| 标注约定 | `【现状】`＝现有代码已有；`【新增】`＝本设计新增页面/交互；`【设计建议】`＝可调整的实现建议；`【待确认】`＝需用户拍板 |
| 技术约束 | Vue 3（Options API 现状为主）+ Vite 5 + Element Plus 2.7 + ECharts 5 / vue-echarts 6 + Axios；不引入新的重型 UI 框架 |

### 0.1 现状基线

| 项 | 现状 |
|---|---|
| 布局 | `Layout.vue`：左侧 260px 白色侧边栏（品牌 Logo、7 项扁平菜单、底部品牌区）+ 顶部标题栏 + 主内容区（`padding: 32px 48px`） |
| 路由 | `createWebHistory`；`/login`、`/register`、`/onboarding` 独立，其余挂在 `/` 的 `Layout` 下；守卫：未登录→`/login`，已登录访问登录页→`/`，未完成引导→`/onboarding` |
| 主题 | `styles/index.css` 定义 CSS 变量：`--primary:#FF8A00`、`--primary-hover`、`--primary-light:#FFF0DD`、`--success:#91A984`、`--warning`、`--error:#C07B5D`、`--text-main:#202124`、`--text-secondary:#8E8E93`、`--text-light`、`--border:#EEEEEE`、`--card-bg:#FFFFFF`、`--shadow-sm/md/lg`；全局覆盖 `el-card`（圆角 20px）、`el-button`（圆角 12px） |
| 请求 | `api/index.js` 单一 axios 实例，`baseURL=/api`，请求头 `Authorization: <裸 token>`，响应拦截器直接返回 `response.data`，HTTP 401 统一清 token 跳登录，其余错误 `ElMessage.error` |
| 图表 | `vue-echarts` 的 `<v-chart>`（Dashboard 已用） |
| 页面现状 | Dashboard、Actions、TrainingTemplates（3 套静态模板）、TrainingScheduleList/Create/Detail、Records、Goals、Statistics、Profile、Login/Register/Onboarding |
| 已知缺陷 | 见《FitLife API 接口设计》17.3（K1 模板详情 404、K2 `/statistics/completion` 不存在、K3 401 响应体非法等），本文档在设计新页面时**规避**这些调用 |

---

## 1. 设计目标与原则

1. **计划与实际严格分离**：任何界面不得把计划值伪装成已完成值；计划值只作默认与对比（C-05）。
2. **一处数据一种口径**：训练量、有效组、PR 均来自后端计算，前端不自行推算“训练量”，只做格式化。
3. **状态可解释**：所有标签（状态、完成度、可信度）都有文字说明与来源，不使用无法解释的百分比。
4. **危险操作有摩擦**：删除、提前结束、归档、放弃会话、撤销 AI、导入备份必须二次确认，且文案说明后果。
5. **失败可恢复**：训练执行页任何网络失败都必须保留本地输入，可重试、可继续，不丢已填写数据。
6. **克制新增**：优先在现有页面内增强（Tab / Drawer / Dialog），只在流程独立且复杂时新增路由。

---

## 2. 页面清单与路由树

### 2.1 路由树

```
/ (Layout, 需登录)
├── /dashboard                      Dashboard【现状·增强】
├── /actions                        Actions 动作库【现状·增强】
├── /templates                      TrainingTemplates 模板库【现状·升级】
├── /templates/manage               TemplateManage 模板管理【新增】
├── /training-schedule              TrainingScheduleList【现状·升级】
├── /training-schedule/create       TrainingScheduleCreate 创建向导【现状·升级】
├── /training-schedule/edit/:id     TrainingScheduleEdit 完整编辑【新增】
├── /training-schedule/:id          TrainingScheduleDetail【现状·升级】
├── /training-execution/:sessionId? TrainingExecution 训练执行【新增】
├── /records                        Records 训练记录【现状·升级】
├── /calendar                       TrainingCalendar 训练日历【新增】
├── /pr                             PersonalRecords 个人纪录【新增】
├── /statistics                     Statistics 统计分析【现状·升级】
├── /goals                          Goals 健身目标【现状·增强】
├── /ai                             AIAnalysis AI 分析【新增】
├── /ai/reports/:id                 AIReportDetail AI 报告详情【新增】
├── /backup                         BackupManagement 备份管理【新增】
└── /profile                        Profile 个人中心【现状】

/login  /register  /onboarding      公开/引导页【现状】
```

> **路由顺序注意**：`/training-schedule/create`、`/training-schedule/edit/:id` 必须注册在 `/training-schedule/:id` **之前**，否则会被动态段吞掉（`create` 被当作 `id`）。这是现状路由已存在问题，新增 `edit/:id` 时需一并修正。

### 2.2 页面清单

| # | 页面 | 路由 name | 组件 | 类型 | 主要接口 |
|---|---|---|---|---|---|
| 1 | 登录 | Login | `Login.vue` | 现状 | `POST /api/user/login` |
| 2 | 注册 | Register | `Register.vue` | 现状 | `POST /api/user/register` |
| 3 | 首次引导 | Onboarding | `Onboarding.vue` | 现状 | `PUT /api/user/profile` |
| 4 | 首页 | Dashboard | `Dashboard.vue` | 升级 | `GET /api/dashboard/summary` |
| 5 | 动作库 | Actions | `Actions.vue` | 增强 | `/api/action/*` |
| 6 | 模板库 | Templates | `TrainingTemplates.vue` | 升级 | `GET /api/training-templates`、`/recommendations`、`/{id}`、`POST /{id}/copy` |
| 7 | 模板管理 | TemplateManage | `TemplateManage.vue` | 新增 | `/api/training-templates`（增删改/排序/替换） |
| 8 | 训练安排列表 | TrainingScheduleList | `TrainingScheduleList.vue` | 升级 | `GET /api/training-schedules`、生命周期接口、`/primary` |
| 9 | 创建安排向导 | TrainingScheduleCreate | `TrainingScheduleCreate.vue` | 升级 | `GET /api/training-templates/{id}`、`POST /api/training-schedules`、`/conflict-check` |
| 10 | 安排详情 | TrainingScheduleDetail | `TrainingScheduleDetail.vue` | 升级 | `GET /api/training-schedules/{id}`、`/{id}/today`、items 接口 |
| 11 | 完整编辑安排 | TrainingScheduleEdit | `TrainingScheduleEdit.vue` | 新增 | `GET/PUT /api/training-schedules/{id}`、items 批量、`/reorder` |
| 12 | 训练执行 | TrainingExecution | `TrainingExecution.vue` | 新增 | `/api/training-sessions/*`、`/sets` |
| 13 | 训练记录 | Records | `Records.vue` | 升级 | `/api/record/page`、`/{id}`、`/history/{actionId}` |
| 14 | 训练日历 | TrainingCalendar | `TrainingCalendar.vue` | 新增 | `/api/calendar/month`、`/day` |
| 15 | 个人纪录 | PersonalRecords | `PersonalRecords.vue` | 新增 | `/api/training-prs`、`/{actionId}`、`/history` |
| 16 | 统计分析 | Statistics | `Statistics.vue` | 升级 | `/api/statistics/*` |
| 17 | 健身目标 | Goals | `Goals.vue` | 增强 | `/api/goal/*` |
| 18 | AI 分析 | AIAnalysis | `AIAnalysis.vue` | 新增 | `/api/ai/consent`、`/analysis`、`/reports` |
| 19 | AI 报告详情 | AIReportDetail | `AIReportDetail.vue` | 新增 | `/api/ai/reports/{id}`、`/export`、apply/undo |
| 20 | 备份管理 | BackupManagement | `BackupManagement.vue` | 新增 | `/api/backup/export|import|logs` |
| 21 | 个人中心 | Profile | `Profile.vue` | 现状 | `/api/user/info`、`PUT /api/user/profile` |

### 2.3 侧边栏导航（分组）

现状为 7 项扁平菜单，新增页面后建议改为分组（`el-menu` 的 `el-menu-item-group`，保持 Logo 与底部品牌区不变）：

| 分组 | 菜单项 | 图标（`@element-plus/icons-vue`） |
|---|---|---|
| — | 首页 `/dashboard` | `DataLine` |
| 训练 | 训练安排 `/training-schedule` | `Document` |
| 训练 | 训练模板 `/templates` | `Collection` |
| 训练 | 训练记录 `/records` | `Notebook` |
| 数据 | 训练日历 `/calendar` | `Calendar` |
| 数据 | 统计分析 `/statistics` | `DataAnalysis` |
| 数据 | 个人纪录 `/pr` | `Trophy` |
| 智能 | AI 分析 `/ai` | `MagicStick` |
| 我的 | 健身目标 `/goals` | `TrendCharts` |
| 我的 | 备份管理 `/backup` | `FolderOpened` |
| 我的 | 个人中心 `/profile` | `User` |

交互要求：
- 「训练执行」**不进侧边栏**，只由「开始训练 / 继续训练」按钮进入，避免误入空会话。
- 进行中会话存在时，侧边栏「训练记录」上方显示悬浮「继续训练」条（见 7.7）。
- 菜单 `default-active` 使用 `$route.path`；子路由（如 `/training-schedule/3`）需计算归属父项高亮，避免无高亮。

---

## 3. 通用页面骨架

所有业务页统一为三段式，保证视觉与交互一致：

```
┌────────────────────────────────────────────────────────────┐
│ 页面标题 + 一句话说明                        [主操作按钮]    │  PageHeader
├────────────────────────────────────────────────────────────┤
│ 筛选/工具条（可选，Card 或纯行内）                           │  FilterBar
├────────────────────────────────────────────────────────────┤
│ 内容区：列表 / 图表 / 表单 / 空态 / 骨架 / 错误态            │  Content
└────────────────────────────────────────────────────────────┘
```

| 区域 | 规范 |
|---|---|
| PageHeader | 标题 20px/700 `--text-main`；副标题 13px `--text-secondary`；右侧主操作最多 2 个按钮，其余收进「更多」下拉 |
| FilterBar | 桌面端单行排列，标签在输入框上方（沿用 `Records.vue` 的 `field-label` 样式）；移动端折叠为「筛选」抽屉 |
| Content | 卡片 `el-card`（圆角 20px，`--shadow-sm`），列表默认斑马纹关闭、行高 52px |
| 页脚操作 | 表单页底部固定操作条（取消/保存），移动端吸底 |

---

## 4. 各页面设计

### 4.1 登录 / 注册 / 引导【现状，仅约定】

| 项 | 内容 |
|---|---|
| 目标 | 完成认证与首次资料补全 |
| 主要区域 | 品牌区 + 表单卡（用户名/密码/昵称） |
| 数据来源 | `POST /api/user/login`、`POST /api/user/register`、`PUT /api/user/profile` |
| 关键交互 | 登录成功 `saveAuth(token,user)` → 若 `isFirstLogin()` 跳 `/onboarding`，否则 `/dashboard`；注册成功自动回填用户名 |
| 状态 | 加载：按钮 loading + 禁用；错误：`el-alert` 表单顶部展示 `message`；成功：`ElMessage.success` + 跳转 |
| 危险操作 | 无 |
| 约束 | 登录失败返回 `code=401` 但 HTTP 200，**不得**因此触发全局 401 跳转（仅按 `res.code` 判断并提示） |

### 4.2 首页 Dashboard【升级】

**目标**：一屏回答“今天练什么、这周练了多少、最近有什么进步、下一步做什么”。

**主要区域**

```
┌ 欢迎条：你好，{昵称}！ 今天：{训练日/休息日}   [开始训练] [查看记录] ┐
├ 指标行（4 卡）：本周训练次数 | 本周训练量 | 本周有效组 | 当前连续天数 ┤
├ 左：本周训练量趋势（ECharts 柱/折线）   右：今日训练任务卡（主安排）  ┤
├ 左：最近训练记录（5 条）                右：近期 PR（3 条）          ┤
├ 健身目标进度（Top 3）                    AI 分析入口卡               ┤
└────────────────────────────────────────────────────────────────────┘
```

| 区域 | 内容 | 组件 |
|---|---|---|
| 欢迎条 | 问候语、今日状态（训练日/休息日/已训练）、主按钮 | 自定义 banner（沿用现有渐变） |
| 指标行 | 本周次数、训练量（kg，千分位）、有效组、连续天数 | `StatCard` ×4 |
| 本周趋势 | 近 7 天训练量柱状图 + 悬浮显示组数 | `v-chart` |
| 今日任务 | 主安排今日动作清单（动作名/组×次/计划重量），按钮：开始训练 / 继续训练 | `el-card` + `el-table size=small` |
| 最近记录 | 日期/动作名/重量×次数/来源标签（会话/自由/历史） | 列表 |
| 近期 PR | 动作名 + 指标 + 提升幅度 + 达成时间 | 列表，点击进 `/pr` |
| 目标进度 | Top 3 目标 + `el-progress` | 进度条 |
| AI 入口 | 未授权→“了解 AI 分析”；已授权无报告→“生成分析”；有报告→“查看最近报告” | 卡片按钮 |

**数据来源**

| 区块 | 接口 |
|---|---|
| 全部（首屏） | `GET /api/dashboard/summary?date=` |
| 趋势图补充 | `GET /api/statistics/trend?days=7`（若 summary 未含趋势点） |
| 目标 | `GET /api/goal/list`（summary 已含 topGoal 时可省） |
| 训练量对比 | `GET /api/statistics/volume?startDate=&endDate=`（本周） |

**关键交互**
- 「开始训练」：若今日主安排有任务且无进行中会话 → 创建会话并跳 `/training-execution/:sessionId`；有进行中会话 → 直接跳该会话。
- 「继续训练」：跳 `GET /api/training-sessions/active` 返回的会话。
- 卡片空态均带明确 CTA（去创建安排/去记录/去设置目标），不留死胡同。

**状态**

| 状态 | 表现 |
|---|---|
| 加载 | 4 个指标卡 + 2 个图表区使用 `el-skeleton`（3 行）占位，**不做整页 loading** |
| 空 | 无安排：今日卡显示“还没有训练安排”+「创建安排」；无记录：趋势区显示“暂无训练数据”+「开始第一次训练」；无 PR：显示“完成训练后自动生成” |
| 错误 | 单区块级错误条（“加载失败，点击重试”），其余区块正常渲染，避免一错全白 |
| 成功 | 静默渲染；生命周期操作后才 `ElMessage.success` |

**危险操作确认**：无（首页只读）。

---

### 4.3 动作库 Actions【增强】

| 项 | 内容 |
|---|---|
| 目标 | 维护个人动作，浏览公共动作 |
| 主要区域 | 筛选条（关键字/肌群/器械/类型）→ 表格（名称、肌群、器械、类型、来源标签）→ 新增/编辑 Dialog |
| 数据来源 | `GET /api/action/list`（或 `/search`）、`POST /api/action/create`、`PUT /api/action/update/{id}`、`DELETE /api/action/delete/{id}` |
| 关键交互 | 编辑仅个人动作可点（公共动作按钮禁用 + tooltip“公共动作不可修改”）；删除前检查是否被引用（后端返回 409 时提示“该动作已被训练安排/记录使用，建议停用而非删除”） |
| 状态 | 加载：表格 `v-loading`；空：“暂无动作，点击新增”；错误：`ElMessage` + 保留旧数据；成功：刷新列表并高亮新增行 |
| 危险操作 | 删除动作 → 二次确认，文案说明“历史记录中的动作名称仍会保留” |

### 4.4 模板库 TrainingTemplates【升级】

**目标**：浏览系统/个人模板、按条件获取推荐、预览后一键生成训练安排。

**主要区域**

```
┌ 标题：训练模板                      [新建模板] [模板管理] ┐
├ 推荐条：目标▾ 经验▾ 器械▾ 每周天数▾   [获取推荐]          ┤
├ Tab：推荐 | 系统模板(n) | 我的模板(n)                     ┤
├ 卡片网格（3 列 / 900px 以下 1 列）：                       ┤
│  模板名 [系统/个人] [3天/周] [难度]                        │
│  目标 / 部位 / 动作数 / 描述                               │
│  [预览] [复制] [使用模板]                                  │
└──────────────────────────────────────────────────────────┘
```

| 区域 | 内容 |
|---|---|
| 推荐条 | 目标、经验等级、器械多选、每周天数；「获取推荐」调用 `/recommendations` |
| 推荐卡 | 额外显示 `matchScore` 进度环 + `matchReasons`（绿色 ✓）+ `mismatches`（灰色 !） |
| 模板卡 | 名称、类型标签（系统=info / 个人=success）、每周天数、难度（轻松/适中/较高）、目标、部位、动作数、描述（两行截断） |
| 预览 Dialog | 按训练日分组的动作表（动作名、组数、次数、部位、计划重量），底部「使用此模板生成安排」 |

**数据来源**

| 操作 | 接口 |
|---|---|
| 列表 | `GET /api/training-templates?templateType=&page=&pageSize=` |
| 推荐 | `GET /api/training-templates/recommendations?goal=&experienceLevel=&equipment=&daysPerWeek=` |
| 预览 | `GET /api/training-templates/{id}` |
| 复制 | `POST /api/training-templates/{id}/copy` |
| 删除 | `DELETE /api/training-templates/{id}`（仅个人） |
| 生成安排 | 跳 `/training-schedule/create?templateId={id}` |

**关键交互**
- 卡片「使用模板」→ 生成向导（见第 8 章），先拉模板详情再让用户填名称/开始日期/周期/训练日。
- 系统模板只显示「预览 / 复制 / 使用」，不显示「编辑 / 删除」。
- 复制成功后：`ElMessage.success('已复制到我的模板')` + 自动切到「我的模板」Tab 并高亮新卡。
- 预览/复制/使用按钮均需 `loading` 防重复点击。

**状态**

| 状态 | 表现 |
|---|---|
| 加载 | 卡片骨架 6 个（`el-skeleton` 带图片区） |
| 空 | 系统模板为空（异常）：“模板数据加载失败，请刷新”；个人模板为空：“还没有个人模板”+「新建」/「从系统模板复制」 |
| 错误 | 列表失败：`el-result`（icon=warning）+「重试」；推荐失败：推荐条下方 `el-alert`，不阻断浏览 |
| 成功 | 复制/删除后局部刷新，不整页刷新 |

**危险操作确认**
- 删除模板（仅个人）：`ElMessageBox.confirm`，标题「删除模板」，正文“删除后不影响已生成的训练安排与历史记录，且不可恢复。”确认按钮红色，文案「删除」。

### 4.5 模板管理 TemplateManage【新增】

| 项 | 内容 |
|---|---|
| 目标 | 个人模板的批量维护：新建、编辑动作明细、排序、复制、删除、动作替换 |
| 路由 | `/templates/manage`（从模板库「模板管理」进入；也可 `/templates/manage?id=` 直达编辑） |
| 主要区域 | 左：个人模板列表（可搜索，显示动作数/难度）；右：模板表单 + 按训练日分组的动作编辑表 + 底部保存条 |
| 数据来源 | 列表 `GET /api/training-templates?templateType=2`；详情 `GET /api/training-templates/{id}`；保存 `POST` / `PUT`；明细排序 `PUT /{id}/items/reorder`（若无则逐条 `PUT`）；替换 `POST /{id}/actions/replace` + `GET .../candidates` |
| 关键交互 | ① 新建：右侧表单为空，保存时校验名称/至少 1 个动作；② 动作编辑：选择动作（`el-select filterable`，显示“名称（肌群/器械）”）→ 填组数/次数/重量/休息 → 加入当日列表；③ 拖拽排序（`el-table` + 上/下移按钮即可，避免引入拖拽库）；④ 替换动作：行内「替换」→ 抽屉展示候选（含理由）→ 选中确认 → 就地更新行 |
| 状态 | 加载：右侧骨架 + 左侧 `v-loading`；空：未选模板时右侧 `el-empty`“从左侧选择模板或新建”；错误：保存失败保留表单并标红字段；成功：`ElMessage.success` + 左侧列表刷新 |
| 危险操作 | 删除模板（二次确认，同上）；删除模板内动作（行内二次确认）；未保存离开 → `onBeforeRouteLeave` 弹确认“有未保存修改，确定离开？” |

### 4.6 训练安排列表 TrainingScheduleList【升级】

**目标**：管理多套并行安排，识别主安排与状态，执行生命周期操作。

**主要区域**

```
┌ 标题：训练安排                       [新建安排] ┐
├ 筛选：状态▾ 只看主安排□ 含归档□              ┤
├ 卡片/表格：                                   │
│  ● 主安排标记  名称   [状态标签]  周期  进度   │
│  操作：详情 | 开始训练 | 更多▾(暂停/恢复/完成/ │
│        提前结束/归档/复制/设为主安排/删除)     │
└──────────────────────────────────────────────┘
```

现状为表格（名称/周期/状态/详情/删除），升级要点：
- 增加**主安排标记**（`el-tag type=danger` “主安排” + 星标图标）。
- 状态标签映射：0 草稿(info)、1 进行中(success)、2 暂停(warning)、3 已完成(primary)、4 已归档(info)；`earlyEnd=1` 追加「提前结束」标签。
- 增加**进度列**（已完成训练日/计划训练日，来自 `progress`）。
- 操作收敛为「详情 / 开始训练 / 更多」；危险项放「更多」并标红。

**数据来源**：`GET /api/training-schedules`；生命周期 `POST /{id}/pause|resume|complete|early-end|archive`；`POST /{id}/copy`；`PUT /{id}/primary`；`DELETE /{id}`；开始训练 `POST /api/training-sessions`。

**关键交互**
- 「开始训练」→ 创建会话（`scheduleId`）→ 跳执行页；若后端返回 409（已有进行中会话）→ 弹「继续/放弃」选择。
- 「设为主安排」→ 成功后刷新列表，其他行主标记消失。
- 「复制」→ 弹窗填新名称 + 新开始日期 → 成功后跳新安排详情。
- 状态不允许的操作**置灰**而非隐藏（让用户理解状态机），hover 显示原因文案。

**状态**

| 状态 | 表现 |
|---|---|
| 加载 | 表格 3 行骨架 / `v-loading` |
| 空 | “还没有训练安排” + 主按钮「从模板创建」+ 次按钮「自定义创建」 |
| 错误 | `el-result` + 重试 |
| 成功 | 操作后 `ElMessage.success` + 局部刷新（保留筛选与滚动位置） |

**危险操作确认**

| 操作 | 确认文案要点 | 按钮 |
|---|---|---|
| 删除安排 | “删除后安排及其动作明细将不再显示，**训练记录不会删除**，可在记录页查看。” | 红色「删除」 |
| 提前结束 | “提前结束后该安排标记为已完成（提前结束），**不可恢复**；已完成记录不受影响。” | 红色「确认提前结束」 |
| 归档 | “归档后安排不再出现在默认列表，可在「含归档」中查看。” | 「归档」 |
| 暂停 | 轻确认（可恢复，无需红色） | 「暂停」 |

### 4.7 创建安排向导 TrainingScheduleCreate【升级】

现状仅一个表单（名称/描述/起止日期/状态），且模板详情调用存在 404 缺陷（K1）。升级为 **3 步向导**：

```
步骤条：① 选择来源  →  ② 基本信息  →  ③ 预览与确认
```

| 步骤 | 内容 | 交互 |
|---|---|---|
| ① 来源 | 三个卡片：从模板创建 / 复制已有安排 / 自定义创建 | 选择模板后显示模板摘要（名称、天数、动作数、难度）；`?templateId=` 进入时直接选中 |
| ② 基本信息 | 安排名称（默认=模板名）、描述、训练目标、开始日期、周期周数（1—4）、每周训练天数、是否主安排 | 结束日期**自动计算并只读**（开始日期 + 周期×7 - 1）；选择训练日（周一…周日多选）根据每周频率校验数量 |
| ③ 预览确认 | 按训练日列出动作（名称、组×次、计划重量）；冲突提示区；「生成安排」 | 生成前调用 `POST /conflict-check`，展示冲突列表（仅提醒，不阻断） |

**模板动作映射失败处理（C-25，关键）**

- 若 `POST /api/training-schedules` 返回 `code=400` 且 `data.errorCode === "TEMPLATE_ACTION_UNMAPPED"`：
  - 停留在步骤 ③，顶部 `el-alert type="error"`：“模板中有 N 个动作未匹配到动作库，无法生成安排（本次未创建任何数据）。”
  - 逐条列出失败项：`动作名` + 原因 + 两个操作：
    - 「新建该动作」→ 打开动作新建 Dialog（预填名称/肌群），保存后「重试生成」；
    - 「更换动作」→ 打开动作选择器，选择后在前端替换该条明细再重试（**不写库**，仅本次请求体）。
  - 提供「下载失败清单」`【设计建议】`（前端生成 txt/csv）。
- 生成成功：`ElMessage.success` → 跳转 `/training-schedule/{id}`，并高亮新安排。

**状态**：每步校验未通过时「下一步」禁用并给出原因；提交中按钮 loading + 禁止离开；失败保留全部输入。

**危险操作**：无删除；离开向导时若有输入 → 离开确认。

### 4.8 安排详情 TrainingScheduleDetail【升级】

| 项 | 内容 |
|---|---|
| 目标 | 查看安排概览与逐日动作，快速编辑单条参数，进入完整编辑或开始训练 |
| 主要区域 | ① 概览卡（名称、状态、主安排标记、周期、进度、剩余天数）；② 今日任务卡（`/{id}/today`）；③ 每周日程 Tabs（周一—周日，休息日空态）；④ 参数快速编辑（行内 Dialog） |
| 数据来源 | `GET /api/training-schedules/{id}`；`GET /{id}/today`；`POST/PUT/DELETE /{id}/items`；`POST /{id}/pause|resume|...` |
| 关键交互 | 行内「编辑」只改组数/次数/重量/训练日/排序（快速编辑）；「完整编辑」跳 `/training-schedule/edit/:id`；每个训练日提供「开始这个训练日」→ 创建会话（带 `trainingDay`） |
| 状态 | 加载骨架；空：无明细时“该安排还没有动作”+「添加动作」/「去模板复制」；错误：404 时展示 `el-result` “安排不存在或已删除”+ 返回列表 |
| 危险操作 | 删除明细（确认）；暂停/归档（在详情页也可操作，确认同 4.6） |

现状页面 `<h3>{{ detail.schedule.scheduleName }}</h3>` 等基础展示保留，新增指标与按钮。

### 4.9 完整编辑 TrainingScheduleEdit【新增】

| 项 | 内容 |
|---|---|
| 目标 | 一次性编辑安排全部属性与所有训练日动作，支持批量保存与影响范围提示 |
| 路由 | `/training-schedule/edit/:id`（从详情页「完整编辑」进入） |
| 主要区域 | 左：安排属性表单（名称/描述/目标/起止/周期/频率/主安排）；右：按训练日的动作表格（可增删、上移下移、批量编辑组数次数）；底部固定操作条（取消/保存） |
| 数据来源 | `GET /api/training-schedules/{id}`；`GET /api/action/list`；`PUT /api/training-schedules/{id}`；items 批量接口 + `PUT /{id}/items/reorder` |
| 关键交互 | ① 修改开始日期 → 顶部提示“起止日期变化会重新推导训练日日历，已完成的记录不受影响”；② 批量填充：选中多行 → 统一设置组数/次数；③ 保存前 `POST /conflict-check`（传 `excludeScheduleId`）展示冲突；④ 影响范围选择 `【待确认】`（仅当天/未来/整套/复制为新安排）——V1 固定“整套”，选择器置灰并提示“影响范围能力待确认后开放” |
| 状态 | 加载：表单骨架；错误：加载失败展示重试；保存失败：保留修改 + 字段级错误；成功：`ElMessage.success` + 返回详情 |
| 危险操作 | 有未保存修改时离开 → 确认；删除动作行（若该动作已有记录，二次确认文案说明“历史记录保留”） |

### 4.10 训练执行 TrainingExecution【新增·核心】

见第 6 章详细设计。摘要：

| 项 | 内容 |
|---|---|
| 路由 | `/training-execution/:sessionId?`；无 `sessionId` 时自动取 `GET /api/training-sessions/active`，无则引导创建 |
| 目标 | 逐组打卡、休息计时、暂停/恢复/结束，弱网/离开不丢数据 |
| 数据来源 | `POST /api/training-sessions`、`GET /{id}`、`POST /{id}/start|interrupt|resume|finish`、`POST/PUT /{id}/sets`、`GET /api/training-sessions/active` |
| 危险操作 | 结束训练（若有未填组 → 二次确认）、放弃/中断训练、删除已填组 |

### 4.11 训练记录 Records【升级】

见第 7 章。

| 项 | 内容 |
|---|---|
| 目标 | 按日期/动作/安排/会话筛选记录，查看逐组详情，手动补录 |
| 数据来源 | `GET /api/record/page`、`GET /api/record/{id}`、`POST /api/record/create`、`PUT /api/record/update`、`DELETE /api/record/delete/{id}`、`GET /api/record/history/{actionId}` |
| 危险操作 | 删除记录（确认，说明“不会删除会话与逐组明细”）、编辑会话汇总记录时提示只读 |

### 4.12 训练日历 TrainingCalendar【新增】

**目标**：一个月内计划与实际的全局视图，支持补录与跳转。

主要区域与交互见第 10 章。数据来源：`GET /api/calendar/month?year=&month=`、`GET /api/calendar/day?date=`。

**危险操作**：无直接删除；「跳过该训练日」需确认（`【待确认】` 是否提供，V1 只做展示与跳转）。

### 4.13 个人纪录 PersonalRecords【新增】

见第 11 章。数据来源：`GET /api/training-prs`、`/{actionId}`、`/history`。

### 4.14 统计分析 Statistics【升级】

| 项 | 内容 |
|---|---|
| 目标 | 训练量/频率/肌群分布/计划对比的可解释可视化 |
| 主要区域 | 时间范围切换（本周/本月/近 90 天/自定义）→ 指标卡 4 个 → 训练量趋势（折线）→ 频率热力/柱状 → 肌群分布（环图）→ 计划对比（双柱 + 完成率） |
| 数据来源 | `GET /api/statistics/overview|trend|volume|frequency|muscle-distribution|plan-compare` |
| 关键交互 | 切换范围重新拉取；图表 hover 显示口径说明（tooltip 内注明“训练量=实际重量×次数×有效组”）；肌群分布可切换“训练量/组数” |
| 状态 | 骨架（图表区域灰块）；空：“所选范围内暂无训练数据”+「去记录」；错误：图表级重试；成功：静默 |
| 兼容注意 | **不得**调用不存在的 `/api/statistics/completion`（K2）；计划完成度改用 `plan-compare` |
| 危险操作 | 无 |

### 4.15 健身目标 Goals / 个人中心 Profile【现状·增强】

- Goals：列表 + 进度编辑 + 新建/删除；删除确认；进度更新用 `el-input-number` + 「更新」。
- Profile：资料表单 + 头像；保存成功提示；`【设计建议】` 增加“数据与隐私”入口（AI 授权状态、备份入口、退出登录）。

### 4.16 AI 分析 / 报告详情【新增】

见第 12 章。

### 4.17 备份管理 BackupManagement【新增】

见第 13 章。

---

## 5. Dashboard 卡片规格

| 卡片 | 关键字段 | 空态 | 主操作 | 数据接口 |
|---|---|---|---|---|
| 今日训练任务 | `todayTasks[].scheduleName/items/status`、`activeSessionId` | “今天没有安排训练”+「查看日历」 | 开始训练 / 继续训练 | `summary.todayTasks` |
| 当前/主安排 | `primarySchedule.scheduleName/status/progress/daysLeft` | “未设置主安排”+「去设置」 | 查看详情 | `summary.primarySchedule` |
| 本周次数与训练量 | `weekStats.sessions/trainingDays/validSets/volume` | 全 0 时显示“本周还没有训练” | 查看统计 | `summary.weekStats` |
| 最近记录 | `recentRecords[]`（日期/动作/重量×次数/来源） | “暂无记录”+「添加记录」 | 查看全部 | `summary.recentRecords` |
| 近期 PR | `recentPrs[]`（动作/指标/提升/时间） | “完成训练后自动生成 PR” | 查看全部 PR | `summary.recentPrs` |
| 目标进度 | `goalProgress.topGoal` + 总数/完成数 | “还没有目标”+「创建目标」 | 管理目标 | `summary.goalProgress` |
| AI 入口 | `aiEntry.hasConsent/latestReportId/suggestionsPendingCount` | 未授权：“AI 能帮你分析训练，了解数据使用说明” | 了解/生成/查看 | `summary.aiEntry` |

卡片规范：统一 `padding:24px`、标题 15px/600、数值 28px/800、辅助文字 12px `--text-secondary`；每卡最多 1 个主操作 + 1 个文字链接；卡片高度自适应，桌面 2 列 / ≥1440px 3 列 / <900px 1 列。

---

## 6. 训练执行页详细交互

### 6.1 页面结构

```
┌ 顶部：安排名 | 状态标签(进行中/已暂停) | 已用时 00:42:15 | [暂停] [结束训练] ┐
├ 左侧（桌面 65%）：动作卡片列表                                       ┤
│  ┌ 动作 1  平板卧推  胸部  计划 4×6 @40kg  完成 2/4  ────────────┐  │
│  │ 组  计划重量 计划次数 | 实际重量 实际次数 | 完成✓ | 休息       │  │
│  │ 1   40.0     6        [ 40.0 ]  [ 6 ]      [✓]   [90s]       │  │
│  │ 2   40.0     6        [ 42.5 ]  [ 6 ]      [✓]   [90s]       │  │
│  │ 3   40.0     6        [      ]  [  ]      [ ]              │  │
│  │ [+ 添加一组]  备注……                                          │  │
│  └────────────────────────────────────────────────────────────┘  │
├ 右侧（桌面 35%，移动端抽屉）：休息倒计时 + 本次统计 + 动作备注        ┤
└ 底部吸底：[保存草稿] [完成本次训练]                                   ┘
```

### 6.2 逐组表格

| 列 | 类型 | 规则 |
|---|---|---|
| 组序号 | 文本 | 自动 1..n；删除后重排 |
| 计划重量 | 只读 | 来自安排 `plannedWeight`；无则显示 `—` |
| 计划次数 | 只读 | 来自安排 `plannedReps` |
| 实际重量 | `el-input-number`（`min=0`、`step=0.5`、`precision=1/2`） | **默认空**，不预填计划值（C-05）；占位符显示计划值灰色提示 `如 40.0` |
| 实际次数 | `el-input-number`（`min=0`、`step=1`） | 默认空，占位符同计划值 |
| 完成 | `el-checkbox` | 勾选时校验：`实际次数>0`（自重动作要求重量为 0 或空）；不满足时阻止勾选并提示 |
| 休息 | 按钮「开始休息」/已记录秒数 | 点击启动倒计时组件（6.4） |
| 备注 | 图标按钮 → 行内展开输入 | 可选 |

交互细节：
- **完成勾选**：勾选立即调用 `POST /{id}/sets`（首次）或 `PUT /{id}/sets/{setId}`（已存在）；成功行变浅绿背景 `--success` 10% 透明；失败回滚勾选状态并提示。
- **失焦保存**：实际重量/次数 `@change`（非每次按键）触发保存，600ms 防抖；保存中行内小 `loading` 图标；保存成功后行尾显示「已保存 HH:mm:ss」（3 秒后淡出）。
- **新增一组**：复制上一组的计划值与实际值（**实际值是否复制需用户再次确认**：默认复制计划值、实际值留空，符合 C-05）。
- **删除组**：行尾「…」→ 删除；二次确认“删除该组记录？”；仅允许删除未完成或刚添加的组。
- **键盘**：`Enter` 在次数输入框 → 自动勾选完成并聚焦下一组重量；移动端不启用。

### 6.3 状态与数据一致性

- 页面加载：`GET /api/training-sessions/{id}` 一次取全会话 + 动作 + 组；渲染前按 `sessionActionId` 分组。
- 计划值只读展示，**不得**因用户修改实际值而联动改变计划值。
- 会话 `status` 为 2/3 时，全表只读 + 顶部黄色提示“本次训练已结束，仅供查看”。

### 6.4 休息倒计时组件 `RestTimer`

| 项 | 设计 |
|---|---|
| 触发 | 勾选完成组后自动启动（可在设置中关闭自动启动 `【设计建议】`）；或手动点「开始休息」 |
| 默认时长 | 取该动作 `restSeconds`；无则 90s |
| 展示 | 右侧面板大号数字 `01:30` + 环形进度（`el-progress type=circle`） |
| 操作 | 「暂停/继续」「+15s」「-15s」「跳过」 |
| 结束 | 倒计时到 0：`ElNotification` + 短提示音（`【设计建议】` 可关闭，默认关闭以免打扰）；自动记录本次实际休息秒数到该组 `restSeconds` |
| 持久化 | 仅存前端内存 + `localStorage`（防刷新丢失）；**不阻塞**训练流程 |
| 口径 | 休息时长不计入训练量（FR-EXEC-04） |

### 6.5 暂停 / 恢复 / 结束

| 操作 | 行为 | 确认 |
|---|---|---|
| 暂停 | `POST /{id}/interrupt`；顶部状态变「已暂停」，计时停止，表格仍可编辑（本地），恢复后继续计时 | 无需确认 |
| 恢复 | `POST /{id}/resume`；继续计时 | 无需确认 |
| 结束训练 | 先保存所有脏数据 → `POST /{id}/finish` → 跳转结果页/记录页 | **需要确认**：若存在未完成的组（`completed=0` 且未填实际值），弹窗列出数量：“还有 3 组未填写，结束后这些组不计入训练量。确认结束？”；否则轻确认 |
| 中断并退出 | `POST /{id}/interrupt` + 返回列表 | 确认：“训练将保留为已暂停，可稍后继续。” |

结束成功后展示**结果摘要 Dialog**：本次时长、总组数/有效组数、总训练量、动作完成度、新产生的 PR（若有，“卧推 +2.5kg 新纪录！”），按钮「查看记录」「返回首页」。

### 6.6 离开自动保存与中途恢复

| 场景 | 处理 |
|---|---|
| 切换路由（`onBeforeRouteLeave`） | 若有未保存脏数据：先尝试保存（最多 1 次），再放行；保存失败弹「留在本页 / 仍然离开（未保存数据将丢失）」 |
| 浏览器关闭/刷新（`beforeunload`） | 有脏数据时触发浏览器原生确认；同时把未提交输入写入 `localStorage` 草稿（key: `fitlife_session_draft_{sessionId}`） |
| 网络断开 | 请求失败进入**离线队列**（内存 + localStorage）：行内标记“待同步”，顶部提示“网络异常，N 条待保存”；恢复网络后按顺序重放（PUT 幂等） |
| 中途恢复 | 重新进入 `/training-execution` 无 `sessionId` → `GET /active` → 有会话则弹「发现未完成的训练（开始于 19:00，已完成 9/16 组），继续训练？」→ 继续 / 放弃（放弃需确认，仅中断会话不删数据） |
| 多标签页 | `localStorage` 心跳标记，第二个标签进入时提示“该训练已在其他页面打开”，只读保护 `【设计建议】` |

### 6.7 会话状态机

```
       ┌──────────── start ────────────┐
       │                               ▼
 [创建(status=0)] ───────────────▶ [进行中 0]
       │                               │  ▲
       │                          interrupt  resume
       │                               ▼  │
       │                          [已暂停 1]
       │                               │
       └──────── finish ───────────────┴──▶ [已完成 2]
                                       │
                                  （超时/放弃）──▶ [已中断 3]
```

- 只有 `0/1` 可写组数据；`2/3` 只读。
- `finish` 后写训练记录（事务），前端以返回的 `recordIds` 跳记录详情。

### 6.8 移动端

- 单列动作卡；逐组表格改为**卡片式**（每组一行两列输入 + 大号勾选按钮），避免横向滚动。
- 底部吸底操作条（安全区适配 `env(safe-area-inset-bottom)`）。
- 休息倒计时改为**顶部悬浮胶囊**（`01:30 ⏸`），点击展开面板。
- 输入框 `inputmode="decimal"` / `inputmode="numeric"` 唤起数字键盘。

---

## 7. 训练记录页设计

### 7.1 布局

```
┌ 标题：训练记录                      [添加记录] ┐
├ 筛选：日期范围 | 动作▾ | 安排▾ | 会话 | 来源▾  [查询][重置] ┤
├ 汇总行：共 32 条 · 有效组 214 · 训练量 48,210.5kg        ┤
├ 表格：日期 | 动作 | 组×次 | 重量 | 训练量 | 安排 | 来源 | 操作 ┤
│  来源标签：会话汇总 / 自由训练 / 历史简化记录                │
├ 分页器                                                ┤
└──────────────────────────────────────────────────────┘
```

### 7.2 字段与展示规则

| 列 | 数据 | 规则 |
|---|---|---|
| 训练日期 | `recordDate` | `yyyy-MM-dd`；今天显示「今天」角标 |
| 动作 | `actionName` | **必须显示名称**（F-02），无名称时降级 `动作#id`；hover 显示肌群 |
| 组×次 | `sets` / `reps` | `4 × 6` |
| 重量 | `weight` | `42.5 kg`；自重动作显示「自重」 |
| 训练量 | `volume` | 千分位 + 1 位小数；历史记录无该字段显示 `—` |
| 安排 | `scheduleName` | 已删除显示「已删除安排」灰色 tag |
| 来源 | `sourceType` | 1 会话汇总(primary) / 2 自由训练(info) / 0 历史简化记录(warning + tooltip“早期版本仅保存汇总数据，无逐组明细”) |
| 操作 | — | 「详情」「编辑」「删除」 |

### 7.3 交互

- **筛选**：日期范围默认近 30 天；「动作」为可搜索远程选择（复用动作列表缓存）；「安排」下拉含「已删除安排」标记项 `【设计建议】`；切换筛选自动查询（防抖 300ms），也保留「查询」按钮兼容习惯。
- **详情抽屉**（`el-drawer size=560px`）：
  - 顶部：动作名、日期、来源标签；
  - 汇总：组数/次数/重量/训练量；
  - **逐组明细表**：组序号、计划（重量×次数）、实际（重量×次数）、是否有效组、完成时间、备注；
  - 关联：会话（时长、开始/结束时间）、安排（名称、训练日）；
  - 历史记录：同动作最近 5 次（`GET /api/record/history/{actionId}?limit=5`）小折线图；
  - 历史简化记录：仅显示汇总，附提示卡“该记录来自早期版本，无逐组数据”。
- **添加/编辑记录**：沿用现有弹窗（训练安排 → 训练日 → 动作 → 实际组数/次数/重量 → 日期 → 备注），但：
  - 选择安排+训练日后，动作下拉**显示动作名称**并带入计划值作为占位提示；
  - 计划值不自动写入实际值输入框（现状已如此，保持）；
  - `sourceType=1`（会话汇总）记录编辑时，实际数据字段只读，仅备注可改。
- **删除**：二次确认，文案“删除后该条记录不再参与统计与 PR 计算；**不会删除会话与逐组明细**。建议优先核对。”按钮红色。

### 7.4 状态

| 状态 | 表现 |
|---|---|
| 加载 | 表格 `v-loading` + 汇总行骨架 |
| 空 | 区分“从未记录”（大空态 + 「开始训练」/「添加记录」）与“筛选无结果”（“没有符合条件的记录”+「重置筛选」） |
| 错误 | 表格区 `el-result` + 重试；保留筛选条件 |
| 成功 | 新增/删除后局部刷新 + 汇总行更新 |

---

## 8. 模板页交互补充（生成安排向导）

### 8.1 向导流程

```
模板卡「使用模板」
   │
   ▼
[步骤1 确认模板] 拉取 GET /training-templates/{id}
   │  显示：名称/目标/难度/动作数/按训练日分组动作
   ▼
[步骤2 填写安排] 名称(默认模板名) 开始日期 周期(1-4周) 每周频率 训练日多选 是否主安排
   │  校验：结束日期=开始+周期*7-1；训练日数量=每周频率；开始日期不早于今天(可配置)
   ▼
[步骤3 冲突检测] POST /conflict-check
   │  info/warning 列表；用户可「仍然创建」
   ▼
[步骤4 生成] POST /training-schedules {sourceTemplateId, ...}
   │
   ├─ 成功 → /training-schedule/{id}
   └─ 400 TEMPLATE_ACTION_UNMAPPED
         ├─ 列出失败动作（名称+原因）
         ├─ [新建动作] → 动作 Dialog → 保存 → 重试
         └─ [更换动作] → 选择器 → 本次请求替换 → 重试
```

### 8.2 动作映射失败提示规范

- 位置：步骤 3 顶部，红色 `el-alert`，不可关闭直到问题解决；
- 文案模板：`模板中共 {N} 个动作未匹配到动作库，本次未创建任何数据（已回滚）。请新建动作或更换后再试。`
- 列表每行：`训练日 {n}` + `动作名` + 原因 + 操作按钮；
- 提供「全部忽略并继续」？**不提供**（C-25 明确不允许按名称猜测，缺失即失败）。

### 8.3 模板库与模板管理的关系

| 页面 | 定位 | 允许操作 |
|---|---|---|
| `/templates` 模板库 | 选模板、看推荐、复制、使用 | 浏览/推荐/预览/复制/使用 |
| `/templates/manage` 模板管理 | 维护个人模板 | 新建/编辑/排序/替换/删除 |

`【设计建议】` 若后续希望简化，可合并为单页双 Tab（浏览 / 我的模板），但需保证「推荐」与「管理」各自的空态与主操作清晰。

---

## 9. 训练安排页设计补充

### 9.1 多安排与主安排

- 列表按「主安排优先 + 状态（进行中 > 暂停 > 草稿 > 已完成 > 已归档）+ 开始日期倒序」排序。
- 主安排最多 1 个；设置时后端事务保证唯一（设计建议 Q-04）；成功后前端无需手动清其他标记。
- 同日多安排：列表不合并，但**日历页**按日聚合展示，并保留每条安排归属（C-18）。

### 9.2 快速编辑 vs 完整编辑

| 模式 | 入口 | 能力 | 保存 |
|---|---|---|---|
| 快速编辑 | 详情页行内「编辑」/ 单条参数 | 单条明细的组数/次数/重量/训练日/排序 | 即时 `PUT /{id}/items/{itemId}` |
| 完整编辑 | 详情页「完整编辑」→ `/training-schedule/edit/:id` | 安排属性 + 全部明细增删改 + 批量填充 + 排序 | 底部统一「保存」，批量提交 |

规则：快速编辑每次保存给出即时反馈；完整编辑未保存离开需确认；两者互不阻塞，但同一安排并发编辑时后端以最后写入为准（`【设计建议】` 增加 `updateTime` 乐观校验提示）。

### 9.3 状态与可用操作矩阵

| 状态 | 编辑 | 开始训练 | 暂停 | 恢复 | 完成 | 提前结束 | 归档 | 删除 | 设为主安排 |
|---|---|---|---|---|---|---|---|---|---|
| 0 草稿 | ✓ | ✓ | ✗ | ✗ | ✓ | ✗ | ✗ | ✓ | ✓ |
| 1 进行中 | ✓ | ✓ | ✓ | ✗ | ✓ | ✓ | ✗ | ✓ | ✓ |
| 2 暂停 | ✓ | ✓ | ✗ | ✓ | ✓ | ✓ | ✗ | ✓ | ✓ |
| 3 已完成 | 仅改名称/备注 | ✗ | ✗ | ✗ | ✗ | ✗ | ✓ | ✓ | ✗ |
| 4 已归档 | 只读 | ✗ | ✗ | ✗ | ✗ | ✗ | ✗ | ✓ | ✗ |

不可用操作置灰 + tooltip 说明原因（如“已归档的安排不能恢复”）。

---

## 10. 日历页设计

### 10.1 布局

```
┌ 标题：训练日历            [‹ 2026年11月 ›] [今天] 图例：●已完成 ●部分 ●未完成 ●休息 ●未到期 ●已跳过 ┐
├ 月视图（7 列 × 6 行，周一起始）                                                        ┤
│  每个日期格：日期数字 + 状态色条/圆点 + 训练标签（如“2 次训练”“安排名截断”）             │
├ 右侧/下方：选中日详情面板                                                             │
│   计划：安排名 + 训练日动作清单（组×次）                                                │
│   实际：会话（时长/有效组/训练量）+ 记录列表                                            │
│   [查看当日记录] [开始训练] [补录]                                                      │
└──────────────────────────────────────────────────────────────────────────────────────┘
```

### 10.2 月视图状态色

| 状态 | 视觉 | 含义 |
|---|---|---|
| `done` 已完成 | 实心圆 `--success` + 浅绿底 | 当日有有效训练且达到计划 |
| `partial` 部分完成 | 半环/斜纹 `--warning` | 有训练但未完成计划 |
| `missed` 未完成 | 空心描边 `--error` | 有计划、已过期、无训练 |
| `pending` 尚未到期 | 灰色虚线描边 | 有计划、日期未到 |
| `rest` 休息日 | 无标记，数字灰色 | 无计划 |
| `skipped` 已跳过 | 灰色斜线 + 「跳过」文字 | 用户明确跳过（与未完成区分，C-08） |

要求：**颜色不是唯一信息载体**，每格同时显示文字/图形标记，满足可访问性；图例常驻；hover 显示 tooltip（日期、计划数、实际训练量、状态文字）。

### 10.3 交互

- 月份切换：`‹ ›` 与「今天」；切换后请求 `GET /api/calendar/month?year=&month=`；保留选中日（若跨月则清空）。
- 点击日期：右侧详情调用 `GET /api/calendar/day?date=`；移动端改为底部抽屉。
- 详情面板「开始训练」：仅当该日有计划且是今天/未来（`【设计建议】` 允许补练过去日期，需确认）；无计划时提供「自由训练」。
- 「补录」跳 `/records` 并预填日期。
- 状态与安排状态联动：已归档安排的计划不参与 `missed` 计算。

### 10.4 状态

| 状态 | 表现 |
|---|---|
| 加载 | 月网格骨架（42 格灰块）+ 详情面板骨架 |
| 空 | 整月无计划无记录：“本月还没有训练计划”+「创建安排」 |
| 错误 | 月视图区错误卡 + 重试；切月失败保留旧月份数据并提示 |
| 成功 | 静默渲染 |

**危险操作**：无（V1 不提供日历内删除/跳过）。

---

## 11. 个人纪录 PR 页设计

### 11.1 布局

```
┌ 标题：个人纪录            时间范围▾  [口径说明 ⓘ] ┐
├ 指标卡 ×4：最大重量 | 估算 1RM | 单组最大训练量 | 近期新纪录 ┤
├ 趋势图：所选动作的 PR 变化（折线，标注估算值）              ┤
├ 明细表：动作 | 类型标签 | 最佳值 | 达成时间 | 上次 | 提升   ┤
├ 右侧/下方：动作选择器 + 单动作 PR 卡（含历史时间线）        ┤
└──────────────────────────────────────────────────────────┘
```

### 11.2 重量口径说明（必须在页面上可见）

`el-popover` / 折叠说明卡，内容：

1. **训练量** = 实际重量 × 实际次数 × 有效完成组数；计划数据不计入。
2. **有效组** = 已完成 且 实际次数 > 0 且（自重动作 或 实际重量 > 0）。
3. **重量类型**：普通 / 单侧哑铃 / 双侧哑铃 / 杠铃 / 自重；单侧动作按“单侧重量”记录，页面标注“单侧”。
4. **估算 1RM**：Epley 公式 `重量 × (1 + 次数 / 30)`，仅对 1—15 次的有效组计算，标注“估算值”，可点击查看源记录。
5. **自重动作**不参与负重 PR，只计次数与训练量。
6. 历史简化记录（`sourceType=0`）无逐组数据，PR 计算可能存在上限偏差。

### 11.3 交互

- 指标卡点击 → 下方表格按该 `prType` 过滤；
- 表格行点击 → 右侧单动作卡（`GET /training-prs/{actionId}`）：当前/上次/提升 + 历史折线 + 「查看源记录」跳记录详情；
- 「近期新纪录」卡片显示最近 7 天新增 PR，点击展开时间线（`GET /training-prs/history`）；
- 时间范围切换（近 1 月/3 月/1 年/全部）刷新 `history` 区间。

### 11.4 状态

| 状态 | 表现 |
|---|---|
| 加载 | 指标卡骨架 + 图表骨架 |
| 空 | “还没有 PR 数据，完成一次带重量的训练后自动生成”+「去训练」 |
| 错误 | 图表与表格独立重试 |
| 成功 | 静默 |

**危险操作**：无。

---

## 12. AI 分析页与报告详情

### 12.1 AI 分析主页 `/ai`

```
┌ 标题：AI 智能分析                         [生成分析] ┐
├ 未授权：说明卡（数据范围/脱敏/仅建议不改数据）+ [同意并继续][暂不使用] ┤
├ 已授权：数据范围概览（近 4 周：9 次训练 / 132 有效组 / 26 条记录）      │
├ 生成区：周期选择（本周/近 4 周/自定义）+ 生成按钮                     │
│   生成中：进度卡（已用时 12s，预计 20s）+ 可离开页面（后台继续）        │
├ 历史报告列表：时间 | 周期 | 可信度 | 状态 | 建议数 | 操作（查看/导出/删除）│
└──────────────────────────────────────────────────────────────────────┘
```

### 12.2 授权弹窗

- 触发：首次点击「生成分析」且 `GET /api/ai/consent` 返回 `consented=false`。
- 内容（不可省略）：
  1. 会发送哪些数据（训练安排、记录与逐组、身高体重年龄性别、目标、PR 与统计）；
  2. 不会发送什么（用户名、手机号、邮箱、头像等身份信息；已脱敏）；
  3. 用途与限制（仅生成分析建议，不会自动修改训练安排；建议需你确认后才应用）；
  4. 存储（报告快照保存在你的账户，可随时删除）；
  5. 链接：隐私说明 / 撤回授权方式。
- 按钮：「同意并开始分析」（主）/「暂不使用」（次）。拒绝：关闭弹窗，`ElMessage.info` “已取消，不影响其他功能使用”，**不重复弹**直到用户主动再次点击。
- 提交：`POST /api/ai/consent {consented:true, version:'v1'}`。

### 12.3 生成中 / 失败 / 重试

| 状态 | 表现 | 操作 |
|---|---|---|
| 生成中 | `el-progress` 不确定态 + 已用时；按钮禁用；允许离开页面（提示“分析在后台继续，完成后可在历史报告查看”） | 取消（`【设计建议】` 仅前端停止轮询，不终止后端） |
| 成功 | 自动跳转 `/ai/reports/{id}` | 查看报告 |
| 失败-未授权 | 403 `AI_NOT_CONSENTED` → 弹授权框 | 授权 |
| 失败-限流 | 409 `AI_RATE_LIMITED` → 显示剩余等待时间（`retryAfterSeconds`） | 稍后重试 |
| 失败-重复 | 409 `AI_DUPLICATE` → 提示“已有生成中的报告”并提供「查看」 | 查看 |
| 失败-上游 | `AI_UPSTREAM_ERROR` / 500 → 错误卡“分析服务暂时不可用，本次不计入次数” | 「重试」 |
| 轮询 | 生成中每 3s 轮询 `GET /reports/{id}`（最多 120s），超时提示“生成时间较长，可稍后在历史报告查看” | — |

### 12.4 报告详情页 `/ai/reports/:id`

**结构（五部分固定）**

```
┌ 头部：报告标题（周期）| 生成时间 | 模型 | 可信度标签 | [导出 PDF] [应用建议] ┐
├ ① 训练概况：次数/有效组/训练量/训练天数/频率（指标卡）+ 训练量趋势图         │
├ ② 训练表现：动作表现表格（最佳组/进步/退步）+ 肌群分布环图                 │
├ ③ 优势：绿色要点列表（每条附数据依据）                                    │
├ ④ 问题：橙色要点列表（每条附数据依据）                                    │
├ ⑤ 改进建议：建议卡列表（可勾选）+ [应用选中建议]                          │
├ 数据依据与局限：覆盖周期/有效记录数/完整度/低可信度原因                    │
└ 应用历史：时间/条数/状态 + [撤销]                                        │
```

**可信度标签**：较低(warning) / 一般(info) / 较高(success)，hover 展示计算依据说明（覆盖周期、有效记录数、完整度、低可信度原因），不暴露“评分算法”（需求只要求等级与说明）。

**图表**：ECharts 折线（训练量趋势）、环形（肌群分布）、柱状（计划 vs 实际，若报告含该数据）；图表在 PDF 导出时必须已渲染完成（`await nextTick()` + `chart.getDataURL()`）。

### 12.5 建议逐项选择与前后对比

- 每条建议卡：

```
[✓] 杠铃深蹲 组数 4 → 5
    理由：腿部训练量低于目标 20%
    影响：进行中安排「增肌 4 周」· 第 3 训练日
    [查看前后对比 ▾]
```

- 「查看前后对比」展开两列表：`调整前` / `调整后`（参数键值高亮差异）。
- 不适用项（`applicable=false`）：整卡置灰、勾选框禁用、显示 `invalidReason`（如“目标训练日已完成”）。
- 批量应用：底部「应用选中建议（N）」→ 确认弹窗列出将修改的对象与前后值 → `POST /api/ai/suggestions/{id}/apply {itemIds, confirm:true}`。
- 结果：
  - 全部成功：`ElMessage.success('已应用 N 项')` + 刷新报告 + 应用历史新增；
  - 部分跳过：展示结果 Dialog（成功 N / 跳过 M 及原因）；
  - 全部失败（409/500）：错误提示 + 不改变任何数据（后端事务回滚）。
- **约束提示**（应用前必须展示）：仅修改进行中安排的未完成内容；不会修改已完成记录；应用后可在 24 小时内撤销？`【待确认】` 撤销无时间限制但需满足“当前值等于应用后值”。

### 12.6 撤销

- 入口：报告页「应用历史」→ 每条记录右侧「撤销」（仅 `undoable=true` 可点）。
- 确认弹窗：“将把本次应用的 2 项修改恢复为原值。若你之后手动改过这些内容，可能无法撤销。”
- 结果：成功 → 刷新 + `ElMessage.success`；409 `UNDO_NOT_ALLOWED` → 提示“数据已变更，无法撤销”并说明哪些项已变化。

### 12.7 PDF 导出

- `【设计建议】` 前端方案：`html2canvas` 截图报告容器 + `jsPDF` 分页生成 A4 PDF（Q-05）。依赖按需动态 `import()`，避免首屏体积。
- 导出前：显示“正在生成 PDF…”遮罩；图表区域先 `resize` 确保完整；文件名 `FitLife-AI-Report-{id}-{yyyyMMdd}.pdf`。
- 失败：提示“导出失败，可尝试截图保存”；不调用后端 PDF 接口。

### 12.8 状态

| 状态 | 表现 |
|---|---|
| 加载 | 头部骨架 + 五部分骨架 |
| 空 | 报告 `status=0`：显示生成中；`status=2`：错误卡 + 「重新生成」；无建议：显示“本次未生成可应用建议” |
| 错误 | 404 → “报告不存在或已删除”；403 → 无权限；网络错误 → 重试 |
| 成功 | 静默；应用/撤销后局部刷新 |

**危险操作确认**：应用建议（列清单确认）、撤销应用（确认）、删除报告（`【待确认】` 是否支持删除，V1 不做）。

---

## 13. 备份管理页

### 13.1 布局

```
┌ 标题：数据备份与恢复                                 ┐
├ 说明卡：备份包含什么/不包含什么；导入不会覆盖现有数据  │
├ 导出卡：范围选择（全部/仅模板/仅安排/仅记录）+ [导出 JSON] │
├ 导入卡：拖拽上传区（.json，≤10MB）+ [开始导入]         │
│   导入结果：模板 4 / 安排 2 / 会话 9 / 记录 32 / 跳过 1  │
├ 日志表：时间 | 类型 | 文件名 | 结果 | 数量              │
└──────────────────────────────────────────────────────┘
```

### 13.2 交互

- **导出**：
  - 点击后按钮 loading，`request.get('/backup/export', { params, responseType: 'blob' })`；
  - 从 `Content-Disposition` 解析文件名（解析失败用 `fitlife-backup-{yyyyMMddHHmmss}.json`）；
  - 用 `URL.createObjectURL` + `<a download>` 触发下载，`revokeObjectURL` 释放；
  - 成功 `ElMessage.success('已导出')` 并刷新日志；
  - 失败：若响应为 JSON（`Content-Type: application/json` 且非文件）解析 `message` 提示。
- **导入**：
  - 拖拽/选择文件 → 前端校验扩展名与大小 → 显示文件名与大小；
  - 「开始导入」→ 二次确认（见下）→ `FormData` 上传，进度条；
  - 结果展示：成功统计表（各实体数量）+ 跳过项列表（重名重命名说明）+ 警告；
  - 失败：
    - 版本不兼容 → “备份文件版本（x）与当前系统不兼容”；
    - 结构缺失 → 列出缺失字段；
    - 一律强调“**本次导入未写入任何数据（已回滚）**”。
  - 导入成功后：提示“导入完成，请刷新列表查看”，并提供「查看训练安排」「查看模板」按钮。
- **日志**：分页表格；空态“暂无备份记录”。

### 13.3 危险操作确认

| 操作 | 确认文案 |
|---|---|
| 导入 | “导入会把备份内容作为**新数据**添加，不会覆盖或删除现有数据。文件中的模板/安排名称重复时将自动重命名。确认导入？”按钮「确认导入」 |
| 导出（大数据量） | 数据量 > 5000 条时提示“数据较多，导出可能需要几秒” |

### 13.4 状态

| 状态 | 表现 |
|---|---|
| 加载 | 日志表 `v-loading`；导出/导入按钮独立 loading |
| 空 | 未选择文件时「开始导入」禁用；日志空态 |
| 错误 | 上传失败保留文件选择可重试；错误原因明确到“文件/版本/字段/服务”四类 |
| 成功 | 结果面板 + 日志刷新 + `ElMessage.success` |

---

## 14. 统一组件与样式约定

### 14.1 组件清单（`src/components/`，新增）

| 组件 | 用途 | 关键 props |
|---|---|---|
| `PageHeader` | 标题/副标题/右侧操作 | `title`、`subtitle`、`slot=actions` |
| `SectionCard` | 统一卡片（标题+右操作+内容） | `title`、`loading`、`empty`、`error` |
| `StatCard` | 指标卡（数值+标签+趋势） | `label`、`value`、`unit`、`delta`、`icon` |
| `EmptyState` | 空态（图标+文案+CTA） | `title`、`description`、`actionText`、`@action` |
| `ErrorState` | 错误态（重试） | `message`、`@retry` |
| `LoadingBlock` | 骨架（列表/卡片/图表三种形态） | `type`、`rows` |
| `StatusTag` | 状态标签映射（安排/会话/记录来源/报告/可信度） | `type`、`value` |
| `ConfirmButton` | 危险操作按钮 + 二次确认 | `title`、`message`、`confirmText`、`danger`、`@confirm` |
| `RestTimer` | 休息倒计时 | `seconds`、`autoStart`、`@finish` |
| `SetTable` | 逐组表格（桌面/移动两种形态） | `sets`、`readonly`、`@change` |
| `SetCards` | 逐组卡片（移动端） | 同上 |
| `ChartCard` | ECharts 容器（自适应 + 空态 + 骨架） | `option`、`loading`、`empty` |
| `DiffTable` | 前后对比表（AI 建议/撤销） | `before`、`after` |
| `PageContainer` | 统一最大宽度与间距 | `maxWidth` |

### 14.2 状态规范（四态一致）

| 状态 | 规范 |
|---|---|
| 加载 | 首屏用**骨架**（`el-skeleton` 或 `LoadingBlock`），局部刷新用 `v-loading`；骨架形状贴近真实内容；禁止整页白屏 spinner |
| 空 | `ElEmpty` 或 `EmptyState`：图标 + 一句解释 + 一个主 CTA；区分“从未有数据”与“筛选无结果” |
| 错误 | 区块级 `ErrorState`（“加载失败”+「重试」），不整页报错；同时保留已加载的其它区块 |
| 成功 | 写操作后 `ElMessage.success`（≤4 字动宾短语：保存成功/已删除/已复制）；读操作静默 |

### 14.3 交互与反馈

- 所有提交按钮：点击后 `loading` + 禁用，防重复提交。
- 表单校验：`el-form` rules + 失焦校验；提交时滚动到第一个错误项。
- 长文本：`el-tooltip` 或两行截断（`-webkit-line-clamp:2`）。
- 数值：训练量千分位 1 位小数；重量 1—2 位小数；时长 `HH:mm:ss` 或“1小时5分”。
- 空值统一显示 `—`，不显示 `null`/`undefined`。
- 表格默认 `size="default"`；≥8 列时启用横向滚动并固定首列。

### 14.4 危险操作二次确认清单

| 操作 | 组件 | 必须包含的信息 |
|---|---|---|
| 删除训练安排 | `ElMessageBox.confirm` | “训练记录不会删除” |
| 提前结束安排 | 同上 | “不可恢复”、影响范围 |
| 归档安排 | 同上 | 可在“含归档”中查看 |
| 删除模板 / 模板动作 | 同上 | 不影响已生成安排与记录 |
| 删除训练记录 | 同上 | 影响统计与 PR；不删会话明细 |
| 删除动作 | 同上 | 历史记录仍保留名称 |
| 结束训练（有未填组） | 自定义 Dialog | 未填组数、不计入训练量 |
| 放弃/中断训练 | 同上 | 保留为已暂停，可继续 |
| 应用 AI 建议 | 自定义 Dialog | 逐项前后值、影响安排、可撤销 |
| 撤销 AI 应用 | `ElMessageBox.confirm` | 已手动修改可能无法撤销 |
| 导入备份 | 自定义 Dialog | 只新增不覆盖、重名重命名 |
| 离开未保存表单 | `onBeforeRouteLeave` | 未保存内容将丢失 |

确认弹窗统一：`type="warning"`、`confirmButtonText` 为动词短语、危险操作 `confirmButtonClass` 红色、`cancelButtonText="取消"`、`distinguishCancelAndClose`。

### 14.5 样式约定

- 只使用 `styles/index.css` 的 CSS 变量，不硬编码色值（现有部分页面有硬编码，新页面禁止）。
- 间距基数 8px：4/8/12/16/24/32；卡片内边距 24px；卡片间距 16—24px。
- 圆角：卡片 20px（全局已覆盖）、按钮 12px、标签 8px、输入框沿用 Element Plus。
- 字体层级：页面标题 20/700、卡片标题 15—16/600、正文 14/400、辅助 12—13/400 `--text-secondary`。
- 主色只用于主操作与强调，**状态色不混用**：成功 `--success`、警告 `--warning`、错误 `--error`。

---

## 15. 前端 API 封装约定

### 15.1 目录结构

```
src/api/
├── request.js        # axios 实例（由现 api/index.js 迁移而来，index.js 保留 re-export 兼容）
├── user.js           # 登录/注册/资料/引导
├── action.js         # 动作库
├── template.js       # 模板（新前缀）+ 兼容旧模板只读
├── schedule.js       # 安排 + 明细 + 生命周期 + 冲突
├── session.js        # 会话 + 逐组
├── record.js         # 记录
├── pr.js             # PR
├── statistics.js     # 统计
├── calendar.js       # 日历
├── ai.js             # AI 授权/分析/报告/建议
├── backup.js         # 备份（含 blob 下载/上传）
├── dashboard.js      # 首页汇总
└── goal.js           # 目标
```

### 15.2 封装规范

1. **单一 axios 实例**：`request.js` 保持 `baseURL='/api'`、`timeout`（普通 10000，AI 分析/AI 报告导出提高到 90000）、`Authorization` 裸 token、401 统一处理（沿用现有 `isHandling401`）。
2. **响应约定**：拦截器返回 `response.data`；业务失败（`code !== 200`）**不在此层抛错**，由调用方或统一工具处理，避免与 HTTP 错误混淆两套逻辑。
3. **统一错误提示工具**：
   ```js
   // utils/request-error.js（设计建议）
   export function handleBizError(res, fallback = '操作失败') { ... }
   ```
   统一读取 `res.message`、`res.data.errorCode`，对 `AI_NOT_CONSENTED`、`TEMPLATE_ACTION_UNMAPPED`、`SCHEDULE_STATUS_INVALID` 等子码返回结构化结果供页面分支。
4. **函数命名**：动词 + 名词，返回 Promise。
   - `listSchedules(params)`、`getSchedule(id)`、`createSchedule(data)`、`pauseSchedule(id)`
   - `listTemplates(params)`、`copyTemplate(id, data)`、`replaceTemplateAction(id, data)`
   - `listSetRecords(sessionId, params)`、`saveSet(sessionId, data)`、`updateSet(sessionId, setId, data)`
   - `getPrSummary(params)`、`getPrByAction(actionId, params)`
   - `getCalendarMonth(year, month)`、`getCalendarDay(date)`
5. **参数对象化**：一律 `fn({ a, b })` 或 `fn(id, { ... })`，禁止长位置参数列表。
6. **分页封装**：`unwrapPage(res)` 返回 `{ list, total, page, pageSize, pages }`，默认空数组兜底。
7. **文件下载**：`backup.js` 提供 `exportBackup(params) → blob`，内部 `responseType:'blob'` 并处理“错误时返回 JSON”的分支（读 blob → 文本 → JSON.parse）。
8. **模糊/远程搜索**：动作选择器统一走 `action.js` 的 `searchActions`，带 300ms 防抖与内存缓存（同一会话内）。
9. **不直接引入新请求库**（不引入 fetch 封装/graphql），保持 Axios 单栈。
10. **兼容**：`api/index.js` 暂时保留 `export { default } from './request'`，现有页面无需一次性改造。

### 15.3 状态管理

- 现状无 Pinia/Vuex，`【设计建议】` **不引入全局状态库**；跨页共享仅三处，用轻量方案：
  - 当前用户：`utils/auth.js` 的 `localStorage`（现状）；
  - 动作列表缓存：`composables/useActionCache.js`（内存 + 会话级缓存）；
  - 进行中会话：`composables/useActiveSession.js`（轮询 `GET /training-sessions/active`，供侧边栏悬浮条与 Dashboard 使用）。
- 页面内状态一律 `ref/reactive` + 明确的 `loading/error/empty` 三态变量，禁止用 `data.length===0` 同时表达加载与空。

---

## 16. 交互流程图

### 16.1 主业务流程

```
[注册/登录]
    │
    ▼
[首次引导：身高体重年龄性别目标]
    │
    ├──▶ [模板库] ──选模板──▶ [生成向导] ──▶ [训练安排(草稿)]
    │                                        │
    │                                   [开始/激活]
    │                                        ▼
    │                                  [训练安排(进行中)]
    │                                        │
    │                          ┌─────────────┼──────────────┐
    │                          ▼             ▼              ▼
    │                    [今日任务]    [快速编辑]     [完整编辑]
    │                          │
    │                          ▼
    │                  [训练执行：逐组打卡] ──暂停/恢复──┐
    │                          │                        │
    │                     [结束训练] ◀──────────────────┘
    │                          │
    │                          ▼
    │              [会话完成 → 汇总写训练记录]
    │                          │
    │           ┌──────────────┼───────────────┐
    │           ▼              ▼               ▼
    │      [训练记录]      [统计/日历]      [PR 更新]
    │           │              │               │
    │           └──────────────┴───────────────┘
    │                          │
    │                          ▼
    │                    [AI 分析（授权→生成→报告）]
    │                          │
    │                     [选择建议→应用→可撤销]
    │                          │
    │                          ▼
    │                    [安排参数更新（未完成内容）]
    │
    └──▶ [备份：导出 / 导入（只新增）]
```

### 16.2 训练执行状态流

```
进入 /training-execution/:sessionId?
   │
   ├─ 有 sessionId ──▶ GET /sessions/{id}
   └─ 无 sessionId ──▶ GET /sessions/active
                          ├─ 有 ──▶ 弹「继续训练？」──是──▶ 载入
                          └─ 无 ──▶ 引导选择安排/自由训练 ──▶ POST /sessions
   ▼
[加载会话] ──失败──▶ [错误态 + 重试]
   ▼
[逐组填写] ──变更──防抖600ms──▶ POST/PUT /sets
   │                               ├─成功──▶ 行标记「已保存」
   │                               └─失败──▶ 标记「待同步」+ 重试队列
   ├─勾选完成──▶ 校验实际值 ──▶ 保存 ──▶ 启动 RestTimer
   ├─[暂停]──▶ interrupt ──▶ 计时暂停
   ├─[恢复]──▶ resume ──▶ 计时继续
   └─[结束]──▶ 有未填组? ──是──▶ 确认弹窗 ──▶ finish
                              └─否──▶ 轻确认 ──▶ finish
   ▼
[结果摘要] ──▶ 查看记录 / 返回首页
```

### 16.3 AI 建议应用流

```
报告详情
   │
   ├─ 未授权 ──▶ 授权弹窗 ──同意──▶ POST /ai/consent
   │                        └─拒绝──▶ 关闭（不重复弹）
   ▼
[建议列表] ──勾选(仅 applicable)──▶ [应用选中 N 项]
   │
   ▼
[确认弹窗：逐项前后值 + 影响安排 + 可撤销]
   │
   ▼
POST /ai/suggestions/{id}/apply {itemIds, confirm:true}
   │
   ├─200 全部成功 ──▶ 刷新报告 + 应用历史
   ├─200 部分跳过 ──▶ 结果弹窗（成功/跳过+原因）
   ├─403 无权 ──▶ 提示
   ├─409 状态不允许 ──▶ 提示“目标训练日已完成/安排已结束”
   └─500 ──▶ 提示“未做任何修改（已回滚）”
   ▼
[应用历史] ──[撤销]──▶ 确认 ──▶ POST .../undo
                                    ├─200 ──▶ 恢复原值 + 刷新
                                    └─409 ──▶ “数据已变更，无法撤销”
```

### 16.4 模板生成安排流（含失败）

见 8.1。

---

## 17. 移动端适配要点

| 断点 | 策略 |
|---|---|
| ≥1440px | 内容最大宽 1280px 居中；Dashboard 3 列卡片；模板 3 列 |
| 1024—1440px | 侧边栏收窄至 220px；Dashboard 2 列 |
| 768—1024px | 侧边栏折叠为图标栏（或抽屉）；表格允许横向滚动 |
| <768px | 侧边栏抽屉（汉堡菜单）；单列布局；表格转卡片；底部吸底操作条 |

具体要求：

1. **布局**：`Layout.vue` 侧边栏在 <768px 改为 `el-drawer`；顶部标题与用户下拉保留；主内容 `padding: 16px`。
2. **表格**：列表页在移动端切换为卡片列表（日期 + 动作名 + 关键数值 + 操作图标），避免 8 列横向滚动；必须保留的表格（逐组）用固定首列 + 横向滚动。
3. **训练执行页优先适配**（高频移动场景）：
   - 单列动作卡；每组一行：`组号 | 重量输入 | 次数输入 | 大勾选按钮`（44×44px 触控区）；
   - 休息倒计时悬浮胶囊，不遮挡输入；
   - 结束按钮固定在底部安全区上方；
   - 输入 `inputmode` 数字键盘；禁止页面缩放导致的输入跳动（`font-size ≥16px`）。
4. **弹窗**：移动端 `el-dialog` 使用 `fullscreen` 或 `width="92%"`；`el-drawer` 从底部弹出（`direction="btt"`）。
5. **图表**：`v-chart` 高度自适应（移动 220px，桌面 320px）；图例换行；关闭 dataZoom。
6. **触控目标**：可点击元素最小 44×44px；表格行操作按钮改为图标 + 底部 ActionSheet。
7. **安全区**：`padding-bottom: env(safe-area-inset-bottom)` 用于吸底条。
8. **性能**：路由懒加载（现状已用 `() => import()`）；长列表分页（移动端 pageSize=10）；图表按需引入 ECharts 模块 `【设计建议】`。
9. **手势**：日历月视图支持左右滑切换月份；训练执行页**禁用**左滑返回（防误触丢数据），改为显式返回并确认。

---

## 18. 待确认与实施注意

| 编号 | 事项 | 影响页面 | 本设计处理 |
|---|---|---|---|
| U-01 | 模板库与模板管理是否合并为单页双 Tab | 4.4 / 4.5 | 暂分两页，保留合并可能 |
| U-02 | 安排编辑影响范围（仅当天/未来/整套/复制） | 4.9 | V1 固定“整套”，选择器置灰（Q-03） |
| U-03 | 日历是否支持“跳过训练日/调整日期” | 4.12 | V1 只读展示，操作待确认（Q-03） |
| U-04 | AI 报告是否支持删除、撤销是否有时间窗 | 12 | V1 不删除；撤销无时间窗但需值一致 |
| U-05 | 备份是否包含会话/逐组/记录 | 13 | 按接口设计默认包含（Q-07） |
| U-06 | PDF 导出方案（前端 html2canvas+jsPDF） | 12.7 | 设计建议前端实现（Q-05） |
| U-07 | 新接口是否启用 HTTP 语义状态码 | 全部 | 前端按 `code` 判定，兼容两种（接口设计 1.3） |
| U-08 | 侧边栏分组改造是否本期执行 | 2.3 | 建议随新页面一起调整 |
| U-09 | 是否引入 Pinia | 15.3 | 暂不引入，用 composable |
| U-10 | 训练执行页是否允许补练过去日期 | 6 / 10.3 | 建议允许但需明确标识“补录” |
| U-11 | 会话“暂停”如何表达（是否独立状态位） | 6.5 / 6.7 | 前端按 `status` + `paused` 双字段渲染，兼容《API 接口设计》X-01 的两种方案 |

---

## 19. 与现有页面的改造清单（不含代码）

| 现有文件 | 改造要点 | 风险 |
|---|---|---|
| `router/index.js` | 新增 8 条路由；修正 `create`/`edit` 与 `:id` 顺序；`meta.title` 补齐（Layout 顶部标题依赖） | 路由顺序错误会导致 `/create` 解析为详情 |
| `Layout.vue` | 菜单分组、新增入口、响应式抽屉、进行中训练悬浮条 | 移动端布局回归 |
| `api/index.js` | 保持原样，新增 `api/request.js` 并 re-export | 双实例导致拦截器重复 |
| `Dashboard.vue` | 改接 `GET /api/dashboard/summary`，新增 3 个卡片，移除对已废弃接口的依赖 | 旧接口字段变动 |
| `TrainingTemplates.vue` | 移除本地静态模板数据，改接新模板接口；新增推荐与复制 | 旧 `tpl-*` 字符串 id 混用 |
| `TrainingScheduleCreate.vue` | 改为 3 步向导；修复 K1 的 `/api/api/templates` 问题 | 生成失败无提示 |
| `TrainingScheduleList.vue` | 增加主安排/状态/进度/生命周期操作 | 状态流转越权（前端不应直改 status） |
| `TrainingScheduleDetail.vue` | 增加今日任务、完整编辑入口、开始训练 | 详情结构 `{schedule, items}` 不可破坏 |
| `Records.vue` | 改接分页接口、动作名称列、来源标签、详情抽屉 | 旧 `/record/range` 兼容 |
| `Statistics.vue` | 移除 `/statistics/completion` 调用，改用 `plan-compare` | K2 |
| `Goals.vue` | 删除/进度确认 | 后端缺归属校验（K5） |

---

（本文档仅为总体设计交付物，不涉及任何代码修改与数据库操作。）
