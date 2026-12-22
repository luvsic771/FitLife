# FitLife 整体架构与业务设计

- **阶段**：阶段二（整体架构设计）
- **日期**：2026-11-13
- **依据**：`docs/41-项目现状与功能路由审计报告.md`、现有代码/数据库只读核查、用户已确认的 9 项决策
- **版本**：v1.4（按 2026-11-13 最终兼容性/统计一致性核对）
- **状态**：**仅设计，不修改业务代码，不执行数据库迁移，不写正式库**
- **目标**：把现有“模板/安排/会话/记录”拼装式功能，整合为“今日训练—训练计划—训练日历—训练数据”四大模块，形成可答辩演示的完整业务闭环

---

## 0. 已确认决策（不再询问）

| 编号 | 决策 |
|---|---|
| D1 | 训练安排采用**具体日期**模型，不采用周重复安排 |
| D2 | 安排状态五态：**未开始、进行中、已完成、部分完成、已跳过**；旧 0—4 先核实再映射 |
| D3 | 训练会话四态：**进行中、已暂停、已完成、已中断** |
| D4 | 历史训练记录第一版**只读**，不开放修改/删除 |
| D5 | 培训提醒使用**系统内提醒**，打开 FitLife 时检查提醒时间 |
| D6 | 数据导出：训练历史、训练统计、体重记录；格式 **Excel + CSV** |
| D7 | 健身目标三类：**体重、力量、训练频率**；进度根据真实训练数据自动更新 |
| D8 | 身体数据第一版只记录体重；使用独立体重历史表；先核查 `t_user.weight`，避免重复/不一致 |
| D9 | 允许新增 **V6** 迁移；QA 优先，正式库备份后部署；禁止 DROP/TRUNCATE |

---

## 1. 四大一级模块与页面结构

### 1.1 信息架构

```text
FitLife
├─ 今日训练（/today）                 ← 系统首页
├─ 训练计划（/plan）
│   ├─ 我的训练安排（/plan/schedules）
│   └─ 训练模板（/plan/templates）
├─ 训练日历（/calendar）
├─ 训练数据（/data）
│   ├─ 训练历史（/data/history）
│   ├─ 数据统计（/data/statistics）
│   ├─ 健身目标（/data/goals）
│   └─ 身体数据（/data/body）
├─ 个人资料（/profile）
├─ 系统设置（/settings）
└─ 退出登录（动作，不占路由）

全局：训练执行（/training-execution/:sessionId?）+ 全局悬浮训练状态栏
动作库：不设一级导航；以选择器/抽屉形式服务于模板与安排
```

### 1.2 侧边栏与顶部

- 固定左侧栏：Logo + 四大模块；底部“个人资料 / 系统设置 / 退出登录”。
- 顶部：页面标题、当前页面包屑、用户头像（个人资料/设置/退出）。
- 全局悬浮训练状态栏：存在进行中/已暂停会话时显示，固定在右下角或底部；显示安排名、已训练时长、完成组数，提供“继续/暂停/结束/查看”。
- 训练执行页可隐藏侧边栏以获得沉浸式体验，但仍保留退出/返回入口。

### 1.3 路由设计

| 新路由 | 页面 | 说明 | 旧路由兼容 |
|---|---|---|---|
| `/today` | 今日训练 | 首页；今日安排/进行中会话/本周进度/近期数据/快捷操作 | `/dashboard` → `/today` |
| `/plan` | 训练计划容器 | 默认重定向 `/plan/schedules` | `/training-schedule` → `/plan/schedules` |
| `/plan/schedules` | 我的训练安排 | 列表/创建/详情/编辑 | `/training-schedule/*` → 对应新路径 |
| `/plan/templates` | 训练模板 | 系统/我的/推荐；搜索/分类/详情/复制/编辑/删除/生成 | `/templates` → `/plan/templates` |
| `/calendar` | 训练日历 | 默认月视图，可切周视图 | `/training-calendar` → `/calendar` |
| `/data` | 训练数据容器 | 默认重定向 `/data/history` | — |
| `/data/history` | 训练历史 | 只读会话列表/详情/逐组 | `/records`、`/training-sessions` → `/data/history` |
| `/data/statistics` | 数据统计 | 真实会话/逐组统计 | `/statistics` → `/data/statistics` |
| `/data/goals` | 健身目标 | 体重/力量/频率三类 | `/goals` → `/data/goals` |
| `/data/body` | 身体数据 | 体重历史/趋势/目标联动 | 新增 |
| `/profile` | 个人资料 | 基础资料 + 训练档案 | 保留 |
| `/settings` | 系统设置 | 提醒开关/基础设置/导出入口 | 新增 |
| `/training-execution/:sessionId?` | 训练执行 | 保留；支持进行中/只读已完成 | 保留 |
| `/actions` | 动作库 | 不作为一级导航；仅管理/选择 | 保留但不入菜单，入口收进模板/安排/设置 |

**旧路由处理**：全部使用重定向/别名，不直接删除；旧链接不白屏。
**菜单高亮**：`/plan/*` 高亮“训练计划”；`/data/*` 高亮“训练数据”；执行页高亮“今日训练”或不高亮（由状态栏承担）。

### 1.4 页面结构

#### 今日训练 `/today`

```text
欢迎区：问候 + 日期 + 一句今日状态
进行中会话卡片（有则显示）：时长/完成组数/继续/结束
今日安排卡片：最多 3 条安排，显示时间、动作数、状态、开始按钮
本周进度：完成次数/计划次数、总训练量、连续训练天数
近期训练：最近 3 次已完成/已中断会话（区分状态）
快捷操作：开始训练 / 创建安排 / 训练日历 / 记录体重
```

- 今日安排来自具体日期（`schedule_date = today`），旧周期安排只按兼容规则展示。
- 点击“开始训练”：
  1. 有今日安排：弹出选择（若多条）→ 创建会话 → 进入执行页；
  2. 无今日安排：直接创建自由训练会话 → 进入执行页；
  3. **绝不跳转动作库**。
- 已暂停会话优先展示“继续训练”；同一时间只允许一个进行中/已暂停会话。

#### 训练计划 `/plan`

- 顶部 Tab：**我的训练安排 | 训练模板**（普通标签，绿色下划线）。
- 安排 Tab：
  - 列表：日期、安排名、动作数/组数、状态、完成度；筛选日期/状态/关键词；
  - 新建：选择具体日期、名称、目标、动作明细（可拖拽排序）；
  - 详情/编辑：动作增删改、排序、计划参数、开始训练、跳过；
  - 同一天允许多个独立安排；每个安排独立会话。
- 模板 Tab：
  - 系统模板/我的模板/推荐模板三个分组或子筛选；
  - 搜索、分类（目标/难度/器械/频率）、详情、复制、编辑、删除、生成到指定日期；
  - 删除二次确认；不影响已生成安排和历史。

#### 训练日历 `/calendar`

- 默认月视图；可切周视图；上一月/下一月/今天。
- 日期格：安排数量、状态色点、已完成/休息日标识；**已跳过与已归档分别标识，不混用**。
- 点击日期：右侧（桌面）或下方（窄屏）详情面板滑入，显示：
  - 当日安排（状态/动作数/完成度/剩余组数/归档标识）；
  - 当日实际会话（可能一个安排多个历史会话：已完成/中断/进行中/暂停）；
  - 操作：开始训练、创建当天安排、查看详情、调整日期（仅无会话）。
- 月/周数据来自同一日历聚合接口；不新增重复业务规则。

#### 训练数据 `/data`

- 训练历史：只读会话列表（完成/中断/暂停），详情查看逐组；支持日期/状态筛选；不提供修改/删除。
- 数据统计：总次数/总时长/周月频率/总训练量/趋势/动作重量变化/肌群分布/个人最佳；只使用已完成会话和 completed=1 的逐组数据。
- 健身目标：三类目标卡片、进度、历史变化、创建/编辑/结束。
- 身体数据：体重录入、历史列表、折线、关联体重目标；第一版不含体脂/围度。

#### 个人资料与设置

- 个人资料：基础资料 + **训练档案**（训练目标、经验等级、可用器械、每周频率）；用于模板推荐/动作替换。
- 系统设置：提醒总开关、默认提醒时间、数据导出入口、动效偏好（尊重 `prefers-reduced-motion`）。
- 动作库管理：从模板/安排选择器进入，或设置页“动作管理”；不占一级导航。

### 1.5 页面组件拆分

| 组件 | 用途 |
|---|---|
| `AppSidebar` / `AppHeader` | 固定导航、用户菜单 |
| `ActiveSessionBar` | 全局悬浮会话栏 |
| `TodayScheduleCard` | 今日安排卡片 |
| `WeekProgressCard` | 本周进度 |
| `CalendarMonth` / `CalendarWeek` / `DayDetailPanel` | 日历 |
| `ScheduleTable` / `ScheduleForm` / `ScheduleItemDialog` | 安排 |
| `TemplateGallery` / `TemplateCard` / `TemplateDetail` | 模板 |
| `SessionSetTable` / `SetEditor` / `RestTimer` | 执行/逐组 |
| `TrainingSummary` | 训练总结 |
| `GoalCard` / `GoalForm` | 目标 |
| `BodyWeightChart` / `WeightForm` | 体重 |
| `ReminderBell` / `ReminderPanel` | 提醒 |
| `ExportDialog` / `EmptyState` / `PageSkeleton` | 通用 |

---

## 2. 核心业务对象与关系

### 2.1 对象关系图

```text
训练模板 Template
  └─ 模板动作 TemplateItem（动作/训练日/组次重量/排序）
        │ 生成（快照复制，不改模板）
        ▼
训练安排 Schedule（具体日期 schedule_date；可归档）
  └─ 安排动作 ScheduleItem（动作/计划组次重量/排序）
        └─ 计划组 PlanSet（稳定唯一 ID；待执行/已完成/永久放弃）
              │ 一个安排可关联多个历史会话；同一时刻最多一个活跃会话
              ▼
训练会话 Session（进行中/已暂停/已完成/已中断，可多次）
  ├─ 会话动作 SessionAction（本次会话剩余计划快照 + completed/extra）
  │     └─ 实际尝试 Try/SetRecord（每次会话独立 ID，引用 plan_set_id）
  └─ 训练汇总 Record（仅正常完成生成；source_type=1）

训练历史 = 新会话（含逐组）+ 旧简化记录（只读、分来源展示）
统计 = 新会话/逐组完整统计 + 旧记录基础统计（分来源，不混算）
目标 = 体重/力量/频率，读取真实训练/体重数据自动计算
归档 = 独立生命周期标记，不是跳过，不参与完成率/跳过数
```

### 2.2 对象定义

| 对象 | 定义 | 关键规则 |
|---|---|---|
| TrainingAction | 系统/个人动作 | 系统动作只读；个人动作归属校验 |
| TrainingTemplate | 可复用蓝图（系统/个人） | 生成安排时复制快照；删除不影响已生成安排 |
| TrainingSchedule | 某个具体日期的训练安排，可有独立归档标记 | 同日可多个；可关联多个历史会话；具体日期，不自动重复；归档≠跳过 |
| ScheduleItem | 安排内动作 | 计划组/次/重量、排序；已有会话后原则上只改未执行会话，不回溯改历史 |
| PlanSet | 一个计划组，稳定唯一 ID | 生成于安排/模板；status=待执行/已完成/永久放弃；`effective_set_record_id` 指向唯一有效尝试 |
| TrainingSession | 一次实际训练 | 四态；同一用户同一时刻只允许一个进行中/暂停会话；同一安排可有多个历史会话 |
| SessionAction | 本次会话动作快照 | 只包含本次剩余计划（plan set）；已完成动作锁定；未执行可增删改换序；`is_extra` 区分临时加练 |
| SetRecord | 一次实际执行尝试 | 每次会话独立 ID；引用 plan_set_id；完成打卡才算有效；同一计划组多次尝试保留但只有一次 effective；实际训练量=实际重量×实际次数 |
| TrainingRecord | 汇总记录 | 仅正常完成会话生成；兼容旧 plan_id；历史只读 |
| Goal | 体重/力量/频率目标 | 自动进度；旧目标 goal_type 为空时展示待分类，不参与自动进度 |
| BodyWeight | 体重历史 | 独立表事实源；`t_user.weight` 仅当前值缓存 |
| Reminder | 系统内一次性提醒 | 打开系统检查；支持完成/关闭/删除；不依赖浏览器通知 |

### 2.3 关键业务关系

1. **模板 → 安排**：生成时复制动作快照（名称/部位/计划参数），不引用模板行；模板删除/修改不影响已生成安排。
2. **安排 → 会话（允许多个历史会话）**：同一安排可先后产生多个会话；**任一时刻最多一个进行中/已暂停会话**（全局唯一）。中断会话保留；安排未完成且仍有剩余计划组时，可再次开始，创建新会话并只承载剩余组。
3. **会话 → 计划组/尝试**：会话创建时按 `plan_set.status=待执行` 生成 session_action 与尝试记录；每次尝试独立 set_record ID，引用 plan_set_id；已完成/永久放弃的计划组不再加载。
4. **会话 → 汇总记录**：正常结束且完成组>0 时生成 `t_training_record`（source_type=1），用于历史摘要；逐组明细以 `t_training_set_record` 为准。
5. **中断**：保留会话/逐组数据，不覆盖历史；不生成正常汇总记录，不计入完成次数/频率；历史可见；可再次开始原安排的新会话。
6. **删除**：删除安排只逻辑删除安排/动作/计划组（历史尝试保留）；删除模板不影响已生成安排；历史记录只读。
7. **同日多安排**：每条 schedule 有独立 ID/状态/会话；日历/today 按日期返回数组；不存在“同日唯一”约束。
8. **自由训练**：`session.schedule_id = NULL`；不生成安排状态变化；可正常生成汇总记录。
9. **历史兼容（分来源统计）**：旧 `t_training_record.plan_id` 只读保留；旧简化记录仅做可确认字段的基础统计（记录数/有效日期分布/原始字段展示），无法确认语义的字段不聚合、不补造；新会话/逐组记录进入完整统计；两者**分开展示、分开统计、不互相伪装**。
10. **名称快照**：记录/会话动作保留 `schedule_name_snapshot/action_name_snapshot`，源数据改名/删除不回溯。
11. **归档**：归档是独立生命周期标记（`is_archived`），不是第五种状态；旧“4 已归档”迁移为归档标记，不改成“已跳过”；归档安排不参与完成率/跳过数/训练统计，日历可单独标识。
12. **计划组/尝试**：计划组是稳定规划单位；实际执行每次生成独立 try（set_record）。本次跳过只影响当前尝试，计划组仍待执行；永久放弃写 plan_set.status=2，从 remaining 排除；同一计划组首次有效完成即锁定 effective，后续尝试只留历史，不改变有效数据/统计。

### 2.4 具体日期安排模型

**新模型**：`t_training_schedule.schedule_date DATE` 为业务日期，一条安排只属于一天；`schedule_type=1` 表示具体日期。
- `start_date/end_date` 保留：新数据两者均等于 `schedule_date`；旧数据继续用区间。
- `t_training_schedule_item.training_day`：旧周期安排用于周内展开；新安排可写 `schedule_date` 的 ISO 周几，仅作显示，日历以 `schedule_date` 为准。
- 不自动生成未来重复安排；模板生成一次只生成指定日期的一条安排。
- 同一天多个安排：无唯一约束；列表按日期+创建时间排序。
- 调整日期：仅无任何会话且未归档时允许；`PUT /schedules/{id}/date` 更新 `schedule_date/start/end`，不自动复制。
- 归档：`is_archived=1/archived_time`，保留原状态；默认列表/today 排除，日历按 `includeArchived` 显示为归档标识；不能将归档当作跳过。

**旧周期安排兼容**：
- `schedule_type=0`；`schedule_date=NULL`；继续按 `start_date/end_date + item.training_day` 展开；
- 旧安排仅**虚拟展示/历史查看/归档**，不物化每天的新安排、不生成训练记录、不可开始新训练；需要训练时创建具体日期安排；
- 旧安排已有历史会话/记录只读展示；不重复生成安排/记录；
- 迁移不改写旧区间，避免破坏历史。

### 2.5 计划组、尝试、永久放弃、移除与纠错模型

**计划组 PlanSet**（稳定唯一标识，跨会话不变）：

| 字段 | 说明 |
|---|---|
| id | 计划组稳定 ID；新增计划组必须生成新 ID，不复用 |
| schedule_id / schedule_item_id | 归属安排/动作 |
| set_no | 动作内第几组（1..planned_sets） |
| planned_weight / planned_reps | 计划参数快照；**仅未执行时可改** |
| status | 0待执行 / 1已完成（有效）/ 2永久放弃 |
| effective_set_record_id | 唯一有效完成的尝试 ID；首次有效完成锁定 |
| abandoned_at | 永久放弃时间 |
| is_removed / removed_at | 已执行/未执行计划组从当前计划移除的独立标记；历史/有效数据保留 |
| create_time/update_time | |

**实际尝试 Try / SetRecord**：每次执行独立记录，新增 `plan_set_id`、`attempt_no`；同计划组首次 `completed=1` 的尝试成为 effective；**完成后不再创建新尝试**（拒绝而非保存非有效重复尝试）；历史已有重复尝试仅保留为非 effective 历史，不计入完成量/统计；纠错通过更新 effective 尝试的 `actual_*` 实现。

**操作区分**：

| 操作 | 字段 | remaining | 后续执行 | 完成/统计 |
|---|---|---|---|---|
| 本次跳过 | `set_record.skipped=1`，plan_set=0 | 保留 | 可补做（新尝试） | 不计有效完成 |
| 永久放弃 | `plan_set.status=2`、`abandoned_at`；当前尝试 skipped | 排除 | 不可再执行 | 不计完成组/训练量/正常完成次数；单列放弃 |
| 有效完成 | `set_record.completed=1`；plan_set=1、effective 指针 | 排除 | 不再加载；不创建新尝试 | 仅 effective 计入 |
| 移除已执行组 | `plan_set.is_removed=1/removed_at`；status/effective 保留 | 排除（已完成组仍计入历史完成组数，但不进入当前 remaining） | 不再加载 | 历史/有效数据保留；不增加完成量 |
| 移除未执行组 | `plan_set.is_removed=1`；无 attempt 可物理删除，有 attempt 必须软移除 | 排除 | 不再加载 | 不计完成/放弃；历史尝试保留 |
| 纠错 | `set_record.actual_*` 更新；`corrected_at/correction_count/version+1` | 不变 | 不产生新尝试 | 同一 effective 记录更新并重算摘要/统计，绝不重复累加 |

**生命周期与编辑一致性**：

- 计划组在安排/模板生成时创建；每个 `(schedule_item_id,set_no)` 唯一。
- **已执行计划组不能物理删除**：存在任何 attempt/effective/历史时只能 `is_removed=1`；历史/有效数据保留。
- **新增计划组**：生成新 ID（set_no=max+1），不得复用已移除/已放弃 ID；新增组 status=0。
- **未执行计划组**允许修改 planned_weight/planned_reps；已完成/已放弃组的实际数据不可被计划参数覆盖。
- **已完成组**的实际重量/次数只能通过纠错接口修改；修改 actual 字段，不改 planned/effective/attempt，不生成新完成量。
- **永久放弃组**不可重新执行；不可恢复；可标记移除（不改变放弃统计）。
- **安排编辑**：基础信息/日期仅在无任何会话时可改；计划组管理（新增/移除/修改未执行组）可与已有会话并存，但必须锁定安排与相关 plan_set。
- **并发**：编辑/开始/完成/放弃/移除/纠错事务内锁 schedule/plan_set；安排编辑与开始会话互斥；version/唯一键防重复；完成后不创建新尝试。

**完成状态与放弃/移除计数**：

| 计划组集合 | 安排状态 | 展示 |
|---|---|---|
| 全部完成 | 2 已完成 | “已完成” |
| 部分完成 + 部分永久放弃，无剩余待执行 | 2 已完成 | “已完成（放弃 N 组）”，必须同时显示完成组数/放弃组数 |
| 部分完成 + 部分已移除，无剩余待执行 | 2 已完成 | “已完成（移除 N 组）”，完成组数/移除组数分别展示 |
| 全部永久放弃 | 3 部分完成（特殊展示） | “全部计划组已放弃”，**不是正常完成，不计训练完成次数** |
| 仍有待执行（未完成/未放弃） | 有活跃会话=1，否则=3 | 按实际执行显示进行中/部分完成 |
| 全部已移除且无完成 | 3 部分完成（特殊展示） | “全部计划组已移除”，不计正常完成 |

- 完成组数 = plan_set.status=1（effective）；放弃组数 = status=2；remaining = status=0 且未移除；移除的已完成组仍保留在历史/完成组数，但不进入当前 remaining。
- 永久放弃不计入完成组数、训练量、正常完成次数；安排完成率分母使用 `completed + remaining`（排除放弃/未执行移除），界面同时展示放弃/移除数量。
- 会话状态始终独立：会话可完成/中断；安排状态仅由计划组与会话事实聚合，不反向覆盖会话。


## 3. 状态机设计

### 3.1 旧安排状态核实结果（必须留档）

| 旧值 | 代码实际含义 | 证据 |
|---|---|---|
| 0 | 草稿 | `STATUS_LABELS={"草稿","进行中","暂停","已完成","已归档"}`；前端 `training.js` 同 |
| 1 | 进行中 | V1 默认 `status TINYINT DEFAULT 1`；正式库 3 条均 1 |
| 2 | 暂停 | 旧安排暂停（非会话暂停）；正式库 0 条、QA 0 条 |
| 3 | 已完成 | 旧“标记完成”；QA 4 条 |
| 4 | 已归档 | QA 4 条；正式库 0 条 |

实测分布：正式库 `status=1:3`；QA `0:6, 1:108, 3:4, 4:4`，无 `2`。旧“暂停”是安排级暂停，不是会话级暂停；新模型不保留安排暂停态。

### 3.2 新安排五态 + 独立归档语义

| 新值 | 名称 | 含义 | 终态 |
|---|---|---|---|
| 0 | 未开始 | 尚无会话，未跳过 | 否 |
| 1 | 进行中 | 存在进行中/已暂停会话 | 否 |
| 2 | 已完成 | 有效计划组全部完成且无剩余（可含永久放弃 N 组，展示“已完成（放弃 N 组）”） | 是 |
| 3 | 部分完成 | 有会话/实际训练但未完成全部计划，或会话中断；也用于全部放弃/全部移除的特殊展示 | 否（剩余>0 可再次开始；全部放弃/移除不可） |
| 4 | 已跳过 | 用户主动标记不再执行 | 是 |

**独立归档字段（不是第六种状态）**：`is_archived TINYINT DEFAULT 0`、`archived_time DATETIME NULL`（复用现有字段）。归档与五态正交：
- 归档不改变原状态（例如已完成安排归档后仍是“已完成”，但统计排除）；
- 归档**不是跳过**，不增加跳过数，不进入完成率分母/分子；
- 默认列表/today 排除归档；日历通过 `includeArchived` 显示为“已归档”灰色标识；历史详情可查看；
- 归档安排不可开始/编辑/跳过/调整日期；支持取消归档（is_archived=0，按会话重算状态并恢复可见性，不生成新安排/记录）；
- API 返回 `status/statusLabel/isArchived/archivedAt/baseStatusLabel`；归档时 `statusLabel="已归档"`，原五态放 `baseStatusLabel`，前端不得把归档显示成“已跳过”；
- 旧“4 已归档”迁移：`legacy_status=4`、`is_archived=1`、`archived_time` 保留、`status=0`（不伪造完成/跳过）；正式库无此数据，QA 4 条仅为测试数据。

**旧→新映射（V6）**：

| 旧 | 新 status | 归档标记 | 说明 |
|---|---|---|---|
| 0 草稿 | 0 未开始 | 0 | 语义一致 |
| 1 进行中 | 1 进行中 | 0 | 语义一致 |
| 2 暂停 | 1 进行中 | 0 | 安排暂停态取消；训练暂停由会话表达 |
| 3 已完成 | 2 已完成 | 0 | 编号变化 |
| 4 已归档 | 0 未开始 | 1 | **归档独立**；保留 archived_time/legacy_status；不映射为跳过/完成 |

迁移前保存 `legacy_status=status`；旧 4 的 `status` 置 0 仅作为基础状态，展示/统计以 `is_archived=1` 为准。迁移后新代码只读新值。

**旧状态兼容硬规则**：

- **旧 3=已完成 → 新 2=已完成**，绝不允许映射为新 3（新 3 仅表示部分完成/全部放弃/全部移除特殊展示）。
- **旧 2=暂停 → 新 1=进行中**；安排暂停态取消，训练暂停由会话 `status=3` 表达；旧 2 无正式数据，QA 测试数据同样按此处理。
- **旧 4=已归档 → status=0 + is_archived=1**；归档独立，不是跳过、不是完成；`legacy_status=4/archived_time` 保留。
- 迁移前无 `schedule_type` 字段的旧行由 V6 设 `schedule_type=0`；新具体日期行为 1，不再参与旧状态映射。
- **迁移前后数量核对**：
  - 迁移前按旧 status 0—4 统计并留存；
  - 迁移后按 `legacy_status, status, is_archived` 分组核对；
  - 期望：`legacy_status=3` 的行全部 `status=2,is_archived=0`；`legacy_status=4` 的行全部 `status=0,is_archived=1`；`legacy_status=2` 的行全部 `status=1`；总行数不变。
  - 任一 `legacy_status=3 AND status=3` 或 `legacy_status=4 AND is_archived=0` 即为迁移错误，停止并恢复备份。
- **幂等**：只迁移 `legacy_status IS NULL AND schedule_type=0` 的行；重复执行不会二次映射旧 3/4；新行 `legacy_status=NULL` 不参与。


**状态转换**：

```text
0 未开始 ──开始会话──> 1 进行中
1 进行中 ──存在活跃会话──> 1（保持）
1 进行中 ──本次会话正常完成，且安排全部计划组完成──> 2 已完成
1 进行中 ──会话完成但尚有剩余组 / 会话中断──> 3 部分完成
3 部分完成 ──仍有剩余计划组，再次开始──> 1 进行中
3 部分完成 ──剩余组全部完成且有正常完成会话──> 2 已完成
0/1/3 ──用户主动跳过（1 需先结束/中断会话）──> 4 已跳过
任意非活跃状态 ──归档/取消归档──> 仅切换 is_archived，不改变 status
```

- 2/4 为状态终态；3 非终态，允许后续会话继续完成剩余计划。
- 1 状态下“跳过”返回 409，要求先结束/中断会话。
- 无动作安排不可开始；可直接跳过。
- 归档与状态操作分离；归档/取消归档不写 status。

**自动重算规则（唯一入口 `ScheduleStatusService.recompute(scheduleId)`）**：

```text
totalPlanSets = COUNT(plan_set WHERE schedule_id=?)
completedPlanSets = COUNT(plan_set.status=1)        -- 含已移除的历史完成组
abandonedPlanSets = COUNT(plan_set.status=2)
remainingPlanSets = COUNT(plan_set.status=0 AND is_removed=0)
removedPendingSets = COUNT(plan_set.status=0 AND is_removed=1)
removedPlanSets = COUNT(plan_set.is_removed=1)
hasSession = EXISTS session(schedule_id)
activeSession = EXISTS session(status IN (0 进行中, 3 已暂停))
completedSession = EXISTS session(status=1)

if schedule.is_archived = 1: 保持 status（不自动改；归档优先展示）
else if schedule.status = 4: 保持 4（用户跳过优先）
else if activeSession: 1
else if totalPlanSets > 0 AND completedPlanSets = 0 AND remainingPlanSets = 0:
       if abandonedPlanSets > 0: 3, display="全部计划组已放弃"
       else if removedPendingSets > 0: 3, display="全部计划组已移除"
       else: 3
else if !hasSession: 0
else if completedPlanSets > 0 AND remainingPlanSets = 0 AND completedSession:
       2, display = abandonedPlanSets>0 ? "已完成（放弃N组）"
                    : (removedPlanSets>0 ? "已完成（移除N组）" : "已完成")
else: 3       // 仍有剩余/会话未全部完成/仅中断完成
```

- 会话开始、结束、中断后调用；同一事务；归档安排不再自动重算。
- **永久放弃组**：从 remaining 排除、不计完成组/训练量/正常完成次数；**部分完成+部分放弃且无剩余** → status=2，展示“已完成（放弃 N 组）”，必须同时展示完成组数/放弃组数；**全部放弃** → status=3 特殊展示“全部计划组已放弃”，不是正常完成、不计训练完成次数；放弃不等于安排跳过。
- **已移除组**：completed 组仍保留历史/完成组数但不进入 remaining；pending 组移除后不计完成/放弃；全部待执行组移除且无完成 → status=3 特殊展示“全部计划组已移除”，不计正常完成。
- 3 状态下若 `remainingPlanSets > 0`，允许再次开始；若 `remainingPlanSets=0` 但未满足完成条件（例如全部组只在中断会话中完成），返回 409，不允许重复开始。
- 不做“手动标记完成”；完成只由会话结果产生，避免假完成。
- 旧完成/暂停/归档接口语义调整：`complete` 废弃；`pause/resume` 废弃（改为会话级）；`archive` 改为独立归档标记；`early-end` 废弃；新 UI 只保留 `skip` 与 `archive/unarchive`。

### 3.3 训练会话四态

| 新值 | 名称 | 计入完成次数 | 说明 |
|---|---|---|---|
| 0 | 进行中 | 否 | 已开始，未暂停 |
| 3 | 已暂停 | 否 | 暂停中，`paused=1`，累计暂停时长 |
| 1 | 已完成 | 是 | 正常结束；生成汇总；安排可完成/部分完成 |
| 2 | 已中断 | 否 | 保留实际数据；不生成正常汇总；历史可见 |

> 保留旧值 0/1/2 不变，新增 3 表示已暂停；`paused` 字段保留并与 status=3 同步，兼容旧查询。

```text
创建 ──> 0 进行中
0 ──暂停──> 3 已暂停
3 ──恢复──> 0 进行中
0/3 ──正常结束──> 1 已完成
0/3 ──中断（二次确认）──> 2 已中断
1/2 终态；3 可 finish（自动累计暂停）或 resume
```

- **暂停**：`status=3`，`paused=1`，记录 `pause_start_time`；不丢数据。
- **恢复**：累计 `paused_seconds`，`status=0`，`paused=0`。
- **结束**：允许存在未完成组；返回本次 `completedSets/plannedSets`；只把 completed=1 的组计入训练量；生成汇总（若完成组>0）；重复结束 409，绝不重复生成记录。
- **中断**：独立入口+二次确认；保留已完成组；不生成汇总；不计完成次数/频率；不覆盖任何历史会话/组。
- **有效时长**：`total_seconds = end_time - start_time`；`duration_seconds = total_seconds - paused_seconds`（有效）；新增 `rest_seconds` 记录组间休息累计；结束页允许调整有效时长（仅本人，已完成/中断会话，记录审计）。
- **活跃会话唯一**：同一用户同一时刻只允许一个进行中/已暂停会话（0/3）；开始新会话前若存在活跃会话返回 409。
- **同一安排允许多个历史会话**：首次会话按全部计划生成；后续会话按“剩余计划组”生成；已完成组不得重复生成/重复计数；会话状态既可为完成也可为中断，历史全部保留。

**多会话剩余计划生成规则（基于 plan_set）**：

```text
对每个 scheduleItem：
  pendingPlanSets = plan_set WHERE schedule_item_id=? AND status=0   -- 待执行
  completedPlanSets = plan_set status=1                              -- 已完成有效
  abandonedPlanSets = plan_set status=2                              -- 永久放弃
  若 pendingPlanSets 非空：新 session_action.planned_sets = pendingPlanSets.size
      为每个 pending plan_set 创建一条 set_record 尝试（attempt_no = 该 plan_set 已尝试次数+1）
  若 pendingPlanSets 为空：不再生成该动作
本次跳过：set_record.skipped=1；plan_set 仍 status=0，后续会话会再次加载
永久放弃：plan_set.status=2；从 remaining 排除；后续会话不再加载
session_action.is_extra=1 的临时动作：set_record.plan_set_id=NULL，不参与安排 completion/remaining
```

- 若所有动作 `remainingPlanSets=0`：返回 409“该安排剩余计划已完成”；若满足完成条件则安排已自动为已完成。
- 新增 `session_action.is_extra` 区分“计划内剩余动作”和“训练中临时添加动作”。

### 3.4 安排与会话状态关系

| 安排状态 | 是否可开始新会话 | 会话情况 |
|---|---|---|
| 0 未开始 | ✅ 剩余>0 | 无会话 |
| 1 进行中 | ❌ | 有进行中/暂停会话 |
| 2 已完成 | ❌ | 全部计划完成，有正常完成会话 |
| 3 部分完成 | ✅ 剩余>0 且无活跃会话 | 多个历史会话可能存在；含中断/未完成组 |
| 4 已跳过 | ❌ | 用户主动结束 |
| 任意 + 已归档 | ❌ | 归档优先；不参与统计 |

**原则**：会话状态是事实；安排状态是由全部历史会话事实聚合推导的汇总，不双向手工覆盖；归档是独立生命周期，不参与五态推导。

## 4. 今日训练、日历、全局悬浮栏的数据与交互

### 4.1 共享数据源

统一由 `TrainingTodayService` / `CalendarService` 基于以下数据组装，避免三个页面各写一套：

- `t_training_schedule`（具体日期 + 旧周期兼容展开）
- `t_training_schedule_item`
- `t_training_session`（0/3/1/2）
- `t_training_set_record`
- `t_training_action`（名称/部位）
- 统计缓存（本周完成次数/组数）

```text
今日训练（1 天） ─┐
训练日历（月/周范围）├─> 同一聚合查询：日期 → 安排[] + 会话[]
全局悬浮栏 ────────┘       └─> active session 单查
```

### 4.2 今日训练接口与展示

`GET /api/today/overview` 返回：

```json
{
  "date": "2026-11-13",
  "weekday": 5,
  "schedules": [
    {
      "id": 101, "scheduleName": "胸肩训练", "status": 0, "statusLabel": "未开始",
      "scheduleDate": "2026-11-13", "itemCount": 4, "plannedSets": 12,
      "completedSets": 0, "remainingSets": 12,
      "archived": false,
      "actions": [{"actionId": 1, "actionName": "杠铃卧推", "plannedSets": 3}]
    }
  ],
  "activeSession": {
    "id": 9001, "scheduleId": 101, "status": 3, "statusLabel": "已暂停",
    "startTime": "2026-11-13 18:00:00", "pausedSeconds": 120, "completedSets": 4, "plannedSets": 12
  },
  "weekProgress": {"plannedSessions": 4, "completedSessions": 2, "completedSets": 36, "volume": 5200.0},
  "recentSessions": [{"id": 8990, "date": "2026-11-11", "status": 1, "durationSeconds": 3600, "completedSets": 12}],
  "quickActions": ["START_TRAINING", "CREATE_SCHEDULE", "OPEN_CALENDAR", "RECORD_WEIGHT"]
}
```

- 今日列表默认排除归档安排；归档仅在日历/归档筛选/详情中显示灰色标识，不计入今日进度。
- 旧周期安排（schedule_type=0）仅虚拟展示为“旧周期（只读）”，开始按钮禁用；不物化新安排/记录；需训练请创建具体日期安排。
- 无今日安排：`schedules=[]`，前端显示空状态+“创建安排”；“开始训练”创建自由训练。
- 有多个安排：弹窗选择（显示动作数/剩余组数/历史会话数），选择后开始。
- 已有 activeSession：首页优先显示“继续训练”；不允许开始第二个。
- 安排可能有多个历史会话：今日卡片显示“已训练 X 次/剩余组数”，开始新会话仅生成剩余组，不覆盖历史。

### 4.3 日历接口与交互

`GET /api/calendar?startDate=2026-11-01&endDate=2026-11-30&view=month`：

```json
{
  "view": "month", "startDate": "2026-11-01", "endDate": "2026-11-30",
  "days": [
    {
      "date": "2026-11-13", "isToday": true, "isRestDay": false,
      "schedules": [{"id": 101, "name": "胸肩训练", "status": 3, "statusLabel": "部分完成",
                      "itemCount": 4, "plannedSets": 12, "completedSets": 6, "remainingSets": 6,
                      "archived": false,
                      "sessions": [{"id": 9001, "status": 2, "statusLabel": "已中断"},
                                   {"id": 9002, "status": 1, "statusLabel": "已完成"}]}],
      "sessionSummary": {"completed": 1, "interrupted": 1, "active": 0},
      "archivedCount": 0
    }
  ]
}
```

- 默认月视图；周视图复用同一接口（start/end 为周一/周日）；`includeArchived=true` 才返回归档安排，默认排除。
- 一天可有多个安排、一个安排可有多个历史会话；返回 `sessions[]` 而不是单 `sessionId`，避免只显示最后一次。
- 归档安排以灰色“已归档”标识，不显示为跳过/完成；跳过安排以“已跳过”标识，两者颜色/文案不同。
- 旧周期安排仅按虚拟 occurrence 展示，标记“旧周期（只读）”；不生成新 schedule/record，不可开始。
- 点击日期 → 前端显示 `DayDetailPanel`；数据已随日历返回，无需额外请求（数据量大时按需 `GET /calendar/day?date=`）。
- 日期面板操作：开始（调用会话）、创建当天安排、查看详情、调整日期（仅无会话/未归档）、归档/取消归档。
- 月/周切换只切换展示，不重复计算业务状态。

### 4.4 全局悬浮训练状态栏

- 数据：`GET /api/training-sessions/active`（0/3 状态）；Layout 挂载时查询，执行页/开始/暂停/恢复/结束后通过全局事件总线更新。
- 显示：安排名/自由训练、状态、已训练有效时长、完成组数/计划组数；按钮“继续/暂停/结束/查看”。
- 点击“查看”进入执行页；结束走统一弹窗；中断只在执行页提供。
- 不轮询高频：打开页面时 + 路由切换 + 操作事件；可选 60s 兜底刷新。
- 页面刷新后：Layout 查询 active，恢复悬浮栏；执行页 `GET /sessions/{id}` 恢复逐组数据。

### 4.5 今日/日历/悬浮栏一致性

| 数据 | 今日 | 日历 | 悬浮栏 |
|---|---|---|---|
| 安排日期 | `schedule_date=today` | 范围查询 | 不适用 |
| 会话 | 今日 active/最近 | 日期范围内 | active 单查 |
| 安排状态 | 返回实时重算 | 返回实时重算 | 不适用 |
| 更新触发 | 开始/结束/中断后刷新 | 同 | 全局事件 + 路由刷新 |

**刷新策略**：训练数据写操作成功后，统一触发 `training-data-changed` 事件；今日/日历/悬浮栏监听并局部刷新，避免三份状态不一致。

---

## 5. 三类健身目标设计

### 5.1 字段设计（`t_goal` 扩展）

| 字段 | 类型 | 说明 |
|---|---|---|
| `id/user_id` | BIGINT | 保留 |
| `title/description` | VARCHAR/TEXT | 保留 |
| `type` | VARCHAR(50) | **旧字段保留**，不删；仅兼容 |
| `goal_type` | TINYINT NULL | 0体重/1力量/2频率；**旧数据无法判断时为 NULL（待分类）** |
| `action_id` | BIGINT NULL | 力量目标动作；体重/频率为空 |
| `start_value` | DECIMAL(10,2) NULL | 体重初始值；力量可选初始重量 |
| `target_value` | DECIMAL(10,2) NULL | 体重目标/力量目标重量；频率可为空 |
| `target_sessions` | INT NULL | 频率目标每周次数 |
| `period_type` | TINYINT DEFAULT 1 | 1=周（频率目标）；预留 |
| `current_value` | DECIMAL(10,2) | 计算缓存，可重算 |
| `deadline` | DATE | 保留 |
| `status` | TINYINT | 0进行中/1已达成/2已过期 |
| `legacy_type` | VARCHAR(50) | 迁移时复制旧 type，审计 |
| `last_calculated_at` | DATETIME | 最近计算时间 |
| `achieved_at` | DATETIME | 达成时间 |

> 现有 9 条目标 `type` 为 1/2/8/9/21/65 等历史值，语义不可靠：迁移只复制 `legacy_type`，`goal_type` 全部置 NULL；**不做猜测性映射，也不隐藏旧目标**。

### 5.2 旧目标待分类（goal_type=NULL）

- **展示**：目标列表/详情继续显示旧目标，显示原始 `target_value/current_value/deadline`，增加“待重新分类”标签；`classificationStatus="PENDING"`。
- **不自动计算**：未分类前不进入体重/力量/频率任何自动进度计算，`currentValue` 仅保留旧值；不伪造进度，不显示虚假百分比。
- **用户手动分类**：在目标卡片选择“体重/力量/训练频率”，按类型补填必要字段（力量目标必须选动作；频率目标必须填每周次数；体重目标确认初始/目标体重）。
- **保留原始值**：`type/legacy_type/target_value/current_value` 不覆盖；分类只写 `goal_type/action_id/target_sessions/start_value` 等新字段。
- **接口**：`PUT /api/goals/{id}/classify {goalType, actionId?, targetSessions?, startValue?}`；分类后立即计算一次；非法/缺字段 400。
- **筛选**：`GET /api/goals?classificationStatus=PENDING|CLASSIFIED`。
- **迁移**：V6 只 `legacy_type=type`，`goal_type=NULL`；现有 9 条全部进入待分类，不删除。

### 5.3 自动进度规则（仅已分类目标）

#### 体重目标（goalType=0）

- 输入：`start_value`（创建时最近有日期体重；无则要求填写）、`target_value`、当前体重 = `t_body_weight` 中 `date_known=1 AND record_date <= today` 最新一条；无有日期记录时用最新迁移快照（date_known=0，标注“日期未知”）；都无=无数据。
- 方向：
  - 减重（target < start）：`progress = (start - current) / (start - target) × 100`
  - 增重（target > start）：`progress = (current - start) / (target - start) × 100`
  - 相等：current==target 时 100，否则 0。
- `current_value=current`；进度 clamp 0—100；达到目标（减重 current<=target；增重 current>=target）→ `status=1, achieved_at=now`。
- 无体重记录：`progress=0/无数据`，不拿计划/旧资料猜测。
- 历史变化：由体重记录按日期生成；不需要额外目标历史表。

#### 力量目标（goalType=1）

- 输入：`action_id`、`target_value`（目标重量 kg）、`start_value` 可选。
- 当前值：该动作在**已完成会话**（session.status=1）中 `completed=1` 的逐组记录 `MAX(actual_weight)`；已中断会话不计入自动目标（历史/明细可见）。
- `progress = min(current / target × 100, 100)`；达到 target → 达成。
- 无记录时 current=0；动作被删除/不可用时显示提示，保留历史值。
- 第一版不做 1RM 估算，用实际最大重量，规则可解释。

#### 训练频率目标（goalType=2）

- 输入：`target_sessions`（每周目标次数，1—14）。
- 当前值：当前自然周（周一 00:00—周日 23:59，Asia/Shanghai）内 `session.status=1` 的会话数；已中断不计。
- `progress = min(current / target_sessions × 100, 100)`；达到即达成（当周）。
- 历史周趋势由已完成会话按周聚合；不写目标历史表。

### 5.4 自动更新触发

| 事件 | 影响目标 | 处理 |
|---|---|---|
| 新增/修改/删除体重记录 | 全部已分类体重目标 | 重算 current/progress/status |
| 完成会话（status 1） | 已分类频率目标、力量目标 | 重算对应用户目标 |
| 逐组完成/修改/跳过（会话未结束） | 已分类力量目标 | 可实时重算（缓存） |
| 中断会话 | 不更新力量（completed 组不计入自动目标） | 仅历史可见 |
| 目标分类/编辑 | 自身 | 立即计算一次 |
| 每日首次打开 | 过期状态 | deadline 过期且未达成置 status=2 |

- 统一 `GoalProgressService.recalcUserGoals(userId)`；仅处理 `goal_type IS NOT NULL`；`GET /goals` 时对过期/无缓存项兜底计算。
- 事务：会话完成 + 汇总记录 + 目标重算同一事务；失败回滚。
- 旧目标分类前不参与重算；分类后从当前真实数据计算，不补造历史。

### 5.5 目标接口（详见第 9 节）

- `GET /api/goals?goalType=&status=&classificationStatus=`；`POST/PUT/DELETE /api/goals`；`PUT /api/goals/{id}/classify`；`GET /api/goals/{id}/progress-history`。
- 删除目标逻辑删除；不影响训练/体重数据。

## 6. 体重历史、提醒、导出设计

### 6.1 体重历史与 `t_user.weight` 职责

**职责界定**

| 字段/表 | 职责 | 规则 |
|---|---|---|
| `t_body_weight` | **体重历史事实源** | 所有历史/趋势/目标计算以它为准 |
| `t_user.weight` | **当前体重缓存/资料展示** | 不承担历史；每次体重变更后同步为最新一条；允许 NULL |

**核查现状**：`t_user.weight` 目前仅由 Profile/Onboarding 写入并作为个人资料展示，没有历史记录，Goals 未使用；不存在“历史与资料互相覆盖”的双写历史。V6 后明确为缓存，不与历史表并列作为事实源。

`t_body_weight`：

| 字段 | 类型 | 说明 |
|---|---|---|
| id | BIGINT PK | |
| user_id | BIGINT NOT NULL | 归属 |
| weight | DECIMAL(5,2) NOT NULL | 30—300kg |
| record_date | DATE NULL | 记录日；迁移旧数据无可靠日期时为空 |
| date_known | TINYINT DEFAULT 1 | 1有可靠日期/0日期未知（仅展示，不进趋势） |
| source | TINYINT DEFAULT 0 | 0手动/1迁移/2资料同步 |
| note | VARCHAR(255) | 迁移来源说明 |
| deleted | TINYINT DEFAULT 0 | 逻辑删除 |
| create_time/update_time | DATETIME | |

- 索引：`(user_id, record_date, date_known)`；不做数据库唯一约束（软删/重复由服务校验），服务同用户同日期（仅 date_known=1）upsert。
- 同步规则（`t_user.weight` 只跟随“最新有效”：优先最新有日期记录；无有日期记录时用迁移快照；都没有则 NULL）：
  - 新增/修改有日期记录 → 取 `date_known=1 AND record_date <= today` 中 `record_date DESC, id DESC` 最新一条，写 `t_user.weight`；
  - Profile/Onboarding 修改体重 → upsert 今天记录（source=2），再同步；
  - **删除最新有日期记录** → 回退到剩余最新有日期记录；若无有日期记录，回退到最新迁移快照（date_known=0）；若都没有 → `t_user.weight=NULL`；页面显示“未记录”；目标初始值保存在 `t_goal.start_value`；
  - 删除非最新记录 → `t_user.weight` 不变；
  - 删除/恢复后重算全部体重目标（无记录→无数据进度，不伪造）。
- **旧数据迁移（不伪造日期）**：对 `t_user.weight IS NOT NULL` 且无迁移记录的用户，插入一条：`record_date=NULL, date_known=0, source=1, note='迁移自 t_user.weight，原日期未知'`；保留旧值，不按当前日期/更新时间猜日期；该记录**不进入趋势/日期统计**，仅在历史中显示“日期未知（迁移）”。7 个正式用户预计 7 条（以 SQL 为准）。
- 用户正式录入后生成 `date_known=1` 的正常记录；后续 `t_user.weight` 以有日期记录优先。
- 接口：`GET /api/body-weights`（返回 dateKnown）、`POST`、`PUT /{id}`、`DELETE /{id}`、`GET /api/body-weights/trend?days=90`（仅 date_known=1）。
- 删除返回：`{deletedId, currentWeight: 最新有效值或 null, currentWeightDateKnown: true|false}`；前端刷新资料/目标。

### 6.2 训练提醒（一次性）

`t_training_reminder`：

| 字段 | 类型 | 说明 |
|---|---|---|
| id | BIGINT PK | |
| user_id | BIGINT NOT NULL | |
| schedule_id | BIGINT NULL | 关联安排（可空=独立提醒） |
| title/content | VARCHAR(100)/VARCHAR(255) | |
| remind_time | DATETIME NOT NULL | 绝对时间（Asia/Shanghai） |
| priority | TINYINT DEFAULT 0 | 0普通 Toast/1重要右侧面板 |
| enabled | TINYINT DEFAULT 1 | 总开关之外的单条开关 |
| status | TINYINT DEFAULT 0 | 0待处理/1已完成/2已关闭 |
| last_notified_at | DATETIME NULL | 首次展示时间（一次性，避免重复弹） |
| handled_at | DATETIME NULL | 完成/关闭时间 |
| deleted/create_time/update_time | | |

- 索引：`(user_id, remind_time)`、`(user_id, status)`。
- 到期规则：`enabled=1 AND status=0 AND remind_time<=now`；`GET /api/reminders/due` 返回；前端展示后写 `last_notified_at`（同一提醒不重复弹）。
- 用户操作：
  - **完成**：`POST /reminders/{id}/complete` → `status=1, handled_at=now`；
  - **关闭**：`POST /reminders/{id}/close` → `status=2, handled_at=now`；
  - **删除**：`DELETE /reminders/{id}` → 逻辑删除，二次确认；
  - 支持普通提醒 Toast、重要提醒右侧通知面板；完成/关闭后不再出现在 due。
- 设置：`t_user.reminder_enabled`（V6 新增，默认 1）；关闭后不返回 due。
- 删除安排时同步禁用/关闭关联提醒；模板删除不影响提醒。
- 不调用浏览器 Notification、不发短信/邮件；打开 FitLife/Layout 挂载时检查，之后可选 60s 兜底检查。

### 6.3 数据导出（POI Excel + CSV）

后端新增 `export` 模块（无新表）；**第一版允许 Apache POI**：

| 接口 | 数据 | 格式 |
|---|---|---|
| `GET /api/export/training-history?format=xlsx|csv&startDate&endDate` | 新会话+逐组、旧简化记录（标注来源） | Excel/CSV |
| `GET /api/export/training-statistics?format=&period=week|month|year` | 统计快照（新/旧分来源） | Excel/CSV |
| `GET /api/export/body-weights?format=&startDate&endDate` | 体重历史 | Excel/CSV |

- Excel：Apache POI `poi-ooxml`（Java 17/Spring Boot 2.7 兼容）；CSV：UTF-8 BOM。
- 文件名：`FitLife_训练历史_2026-11-01_2026-11-30.xlsx`；`Content-Disposition` 同时给 ASCII fallback 与 `filename*=UTF-8''...`。
- 权限：仅当前用户数据；日期范围默认近 90 天，最大 366 天；导出只读，不写库。
- 旧记录导出：字段缺失留空，不补造；新增“数据来源/质量”列。
- 前端：数据页/设置页导出按钮；blob 下载；失败提示原因，保留筛选条件。

## 7. 旧 13 张表处理方案

| # | 表 | 处理 | 说明 |
|---|---|---|---|
| 1 | `t_user` | **扩展** | 训练档案四项、提醒总开关；`weight` 明确为当前体重缓存（可空） |
| 2 | `t_training_action` | **保留** | 系统/个人动作；不删 |
| 3 | `t_goal` | **扩展** | goal_type/action_id/start_value/target_sessions/legacy_type 等；旧 type 保留；未分类不隐藏 |
| 4 | `t_training_plan` | **保留（只读）** | 2 行旧计划；不再写入；不删 |
| 5 | `t_plan_action` | **保留（只读）** | 0 行；不删 |
| 6 | `t_training_record` | **保留兼容** | 旧 plan_id/plan_action_id、source_type=0 记录只读；新汇总 source_type=1；分来源统计 |
| 7 | `t_training_schedule` | **扩展+状态/归档迁移** | +schedule_type/schedule_date/legacy_status/is_archived/completed_at/skipped_at；五态映射；归档独立 |
| 8 | `t_training_schedule_item` | **保留** | 旧 training_day 保留；新具体日期安排可写周几作显示 |
| 9 | `t_training_session` | **扩展+四态** | 0/1/2 保留，新增 3=已暂停；pause 数据迁移；+total/rest 秒；**不建 schedule_id 唯一约束，允许多历史会话** |
| 10 | `t_training_session_action` | **扩展** | +`is_extra`（临时加练动作）；计划快照/完成状态；训练中增删改由服务校验 |
| 11 | `t_training_set_record` | **扩展** | +plan_set_id、attempt_no、skipped、actual_rest_seconds、corrected_at、correction_count、version；每次尝试独立 ID；唯一键(plan_set_id,attempt_no)；completed 口径不变 |
| 12 | `t_training_template` | **保留** | 现有 goal/experience/equipment/frequency 可支持推荐/分类 |
| 13 | `t_training_template_item` | **保留** | 生成安排复制快照 |

**新增表**：

| 表 | 用途 |
|---|---|
| `t_training_plan_set` | 计划组稳定唯一标识；状态/有效完成指针/永久放弃 |
| `t_body_weight` | 体重历史（事实源） |
| `t_training_reminder` | 系统内一次性提醒 |

> 迁移后表数量 16（13 旧 + 3 新）；不建“目标历史表”（由体重/会话/逐组派生）。

### 7.1 旧 plan_id 与旧训练记录统计兼容（分来源）

**数据事实**：正式库 `t_training_record` 10 条，其中 8 条 `plan_id` 非空、10 条 `source_type=0`；会话/逐组暂无正式数据。

**分来源口径**：

| 来源 | 识别 | 可统计字段 | 不统计/不补造 |
|---|---|---|---|
| 新会话逐组 | session.status=1 + plan_set.effective_set_record_id（或自由/加练 plan_set_id=NULL） | 次数、时长、有效组数、实际训练量、动作重量、肌群、PR | 计划重量、未打卡组、非 effective 重复尝试 |
| 新会话汇总记录 | `source_type=1` | 仅作历史摘要；统计不重复使用 | 不与会话/逐组重复累加 |
| 旧简化记录 | `source_type=0`（含旧 plan_id/手动旧记录） | 记录条数、有效日期分布、原始字段非空计数/原值展示 | 不能生成假会话/假逐组；不聚合/不计算 max/avg/sets 合计（字段语义未确认）；不补造训练量/完成次数/频率/PR |
| 旧手动记录 | `source_type=2`（如保留） | 同上，标注手动 | 同上 |

- **历史页**分两个区块/筛选：`训练会话`（新，可看逐组）与 `历史简化记录`（旧，只读）；不把旧记录包装成会话。
- **统计页**分来源展示：
  - “新会话统计”（完整）：次数/时长/训练量/组数/肌群/PR；
  - “历史兼容基础统计”：记录条数、有日期记录数、原始字段值（sets/reps/weight 原样展示，不聚合、不计算最大/平均）；明确“旧数据字段语义未确认”；
  - 合计卡片如展示“总记录数”，必须标注“新会话 X + 旧记录 Y”，不得把两者相加成训练次数/训练量。
- **去重规则**：
  - 新统计只查 `t_training_session` + `t_training_set_record`；`t_training_record.source_type=1` 不参与二次累加；
  - 旧统计只查 `t_training_record source_type=0/2`；
  - 两套来源在查询层分离，不做跨来源 UNION 求和；
  - 每个 set_record 有唯一 id，统计按 set id 聚合，避免多表 join 放大；
  - 中断会话不进入正常完成次数/时长/频率；其 completed 组可在历史详情查看，训练量单列“含中断实际组”，不冒充正常完成。
- 导出：新旧分 sheet/列/来源标识；缺失字段留空；不补造。
- `/api/record/list/{planId}` 标记 deprecated；前端不再调用；旧记录只读兼容。

### 7.2 安排/会话/记录一致性

- 无物理外键；服务层保证：
  - schedule_item.schedule_id → 有效 schedule；
  - **session.schedule_id → 同一用户 schedule，且允许多个历史会话**；
  - 同一用户同一时刻最多一个 status 0/3 会话；
  - session_action.session_id/action_id 有效；同一会话内动作排序稳定；
  - plan_set 唯一 `(schedule_item_id,set_no)`；set_record 唯一 `(plan_set_id,attempt_no)`；
  - 每个 plan_set 最多一个 effective_set_record_id；完成后不再创建新尝试；非 effective 遗留仅留历史；
  - 已执行 plan_set 不得物理删除，只能 is_removed=1；新增 plan_set 使用新 ID；
  - 纠错只更新 effective set 的 actual_*，version 乐观锁，不新增完成量；
  - set_record.session_id/session_action_id 一致；自由/加练 plan_set_id=NULL；同一 set id 全局唯一；
  - record.session_id → 已完成会话；source_type=1 汇总仅生成一次；统计不与会话逐组重复。
- 多会话不覆盖：中断/完成会话只追加，不更新旧会话/旧尝试；新会话只生成 pending plan_set；已完成/已放弃 plan_set 不再生成。
- 计划组稳定：已有会话后不得重建已完成/已放弃组；无会话时编辑安排可重建未执行计划组（无历史）。
- 删除安排：逻辑删除安排/明细；不删会话/记录；已有会话仍可按 ID 查看。
- 归档：只改安排 `is_archived`，不删任何会话/记录；统计排除。
- 删除模板：逻辑删除模板/明细；已生成安排/会话不变。
- 修改动作：仅影响后续选择；历史快照不变。

## 8. 七个遗留问题修复方案

| # | 遗留问题 | 根因 | 修复方案 | 涉及页面/接口 |
|---|---|---|---|---|
| L1 | 训练安排 404 | 旧后端实例/路径/代理不一致；曾出现重复 `/api` | 统一 `/api/training-schedules`；启动文档固定 8081 QA；前端 baseURL `/api`；增加启动健康探测；联调测试覆盖 8080/8081 | 今日/计划页；`GET /api/training-schedules` |
| L2 | 记录页旧 plan ID 输入 | 旧计划模型遗留 | 删除手动 planId；新记录用 `scheduleId/sessionId`；Dashboard 去掉 `/record/list/1`；`/record/list/{planId}` 标记废弃；历史只读 | 今日/历史；`GET /api/data/history` |
| L3 | 暂停/结束异常 | 前端状态/重复请求/会话状态不完整 | 四态状态机；**多会话剩余计划**；结束幂等；事务；暂停累计；结束汇总去重；全局悬浮栏；结束确认；归档独立于状态 | 执行页/安排详情；`POST /sessions/{id}/pause|resume|finish|interrupt`、`POST /schedules/{id}/archive` |
| L4 | 旧计划模块残留 | 旧计划 UI/API/表未清理 | 删除 Actions“加入计划”/Dashboard 旧计划跳转；`/plans*` 重定向到 `/plan/schedules`；旧 API 标 deprecated；旧表只读保留；Legacy `/api/templates` 下线前端引用 | 计划/动作页；旧接口 |
| L5 | 历史库结构/Flyway | 迁移手工、无版本表 | V6 幂等脚本；QA 先执行；正式库备份；执行记录/校验 SQL；不依赖 Flyway；不删旧表 | 数据库/部署 |
| L6 | 旧统计零值/404/旧记录 | 旧 plan 统计占位；前端调用缺失接口；旧记录统计口径不明 | 删除零值占位；移除 404 调用；**新会话完整统计 + 旧简化记录基础统计，分来源、不混算**；旧记录不补造会话/逐组；中断不计正常完成 | 数据统计/历史；`/api/data/statistics/*`、`GET /api/data/history?source=` |
| L7 | 首页/导航/归档展示旧交互 | Dashboard 旧逻辑、无今日/悬浮栏；归档无独立语义 | 重写今日训练；四模块导航；开始训练不再跳 `/actions`；全局悬浮栏；旧路由重定向；日历/列表显示独立归档标识（非跳过） | 今日/布局/日历；`GET /today/overview`、`/sessions/active`、`GET /calendar?includeArchived=` |

> 补充：旧计划兼容接口（`/api/templates`、`/record/list/{planId}`）**只标记不立即删除**，避免旧数据不可读；前端全部切换新接口。

---

## 9. API 接口设计

### 9.1 通用约定

- Base URL：`/api`；前端 Axios `baseURL='/api'`，禁止重复 `/api`。
- 认证：登录返回 token；请求头 `Authorization: <token>`（沿用现有裸 token；不改 Bearer）。
- 身份：`LoginInterceptor` 解析 → `currentUserId`；所有业务接口服务层校验 `user_id`，前端不作为权限依据。
- 统一响应：`{code,message,data}`；成功 `code=200`；业务错误使用明确 code。
- HTTP 状态：401 未登录、403 无权限、404 不存在、409 状态冲突、400 参数错误、500 系统错误；异常处理器同时设置对应 HTTP 状态（兼容旧前端以 body code 判断）。
- 分页：`page`（默认1）、`size`（默认20，最大100）；返回 `{records,total,page,size}`。
- 日期：请求/响应 `yyyy-MM-dd`；时间 `yyyy-MM-dd HH:mm:ss`（Asia/Shanghai）。
- 事务：开始/结束/中断/设置完成/目标重算同一事务；失败回滚。
- 幂等：结束/中断以会话状态判断；重复请求返回 409/原结果，不重复写汇总；提醒完成/关闭幂等。
- 校验：`@Valid` + 服务层业务校验；错误信息中文、可定位字段。

### 9.2 认证与个人档案

| 方法 | 路径 | 说明 | 请求/返回 | 权限 |
|---|---|---|---|---|
| POST | `/user/register` | 注册 | username/password/nickname；返回 token/user | 公开 |
| POST | `/user/login` | 登录 | username/password；返回 token/user | 公开 |
| GET | `/user/info` | 当前用户 | 基础资料+训练档案+settings | 本人 |
| PUT | `/user/profile` | 修改基础资料 | nickname/gender/height/weight/age/phone/email；weight upsert 今日体重记录并同步 | 本人 |
| GET/PUT | `/user/training-profile` | 训练档案 | trainingGoal/experienceLevel/availableEquipment/weeklyFrequency | 本人 |
| GET/PUT | `/user/settings` | 设置 | reminderEnabled、motionPreference | 本人 |

### 9.3 今日训练

| 方法 | 路径 | 说明 | 请求/返回 | 权限/异常 |
|---|---|---|---|---|
| GET | `/today/overview` | 今日聚合 | date/schedules/activeSession/weekProgress/recentSessions；默认排除归档 | 本人；401 |
| POST | `/today/start` | 今日安排/自由训练开始 | `{scheduleId?}` 或 `{actionIds}`；返回 session+remaining | 本人；有活跃会话 409；安排归档/跳过/完成/无剩余 409 |

> 也可直接使用 `POST /training-sessions`；`/today/start` 为语义封装，内部同一服务。

### 9.4 训练安排与模板

| 方法 | 路径 | 说明 | 关键参数 | 权限/异常 |
|---|---|---|---|---|
| GET | `/training-schedules` | 列表 | date/status/keyword/includeArchived/page/size；默认排除归档；返回 displayStatus/组数统计 | 本人 |
| POST | `/training-schedules` | 创建具体日期安排 | `{scheduleDate,name,description,goal,items:[...]}` | 400 校验 |
| GET | `/training-schedules/{id}` | 详情 | schedule/items/sessions/remaining/archived + completedPlanSets/abandonedPlanSets/removedPlanSets/displayStatus | 404/403 |
| PUT | `/training-schedules/{id}` | 编辑 | 仅无任何会话且未归档；有会话返回 409 | 409 |
| DELETE | `/training-schedules/{id}` | 逻辑删除 | 不删会话/记录；归档/未归档均可按策略 | 404 |
| POST | `/training-schedules/{id}/copy` | 复制到指定日期 | `{scheduleDate,name?}`；只复制计划，不复制会话/尝试/计划组，新安排重建 plan_set | 400 |
| POST | `/training-schedules/{id}/skip` | 标记已跳过 | 仅 0/3 且无活跃会话；不改变归档标记 | 409 进行中/已完成/归档 |
| POST | `/training-schedules/{id}/archive` | **独立归档** | 无 body；不改变 status；不参与统计；二次确认 | 409 有活跃会话 |
| POST | `/training-schedules/{id}/unarchive` | 取消归档 | 恢复原状态可见性 | 404 |
| PUT | `/training-schedules/{id}/date` | 调整日期 | `{scheduleDate}`；仅无会话/未归档 | 409 |
| POST | `/training-schedules/{id}/items` | 添加动作 | ScheduleItem；仅无会话/未归档 | 409 |
| PUT | `/training-schedules/{id}/items/{itemId}` | 修改动作/参数/排序 | 仅无会话/未归档 | 409 |
| DELETE | `/training-schedules/{id}/items/{itemId}` | 删除动作 | 仅无会话/未归档 | 409 |
| PUT | `/training-schedules/{id}/items/order` | 批量拖拽排序 | `{itemIds:[...]}` | 409 |
| GET | `/training-schedules/{id}/plan-sets` | 计划组明细 | 每组 status/effective/attempt 次数/isRemoved；稳定 ID | 本人 |
| GET | `/training-schedules/{id}/remaining` | 剩余计划 | 每动作 total/completed/abandoned/removed/remaining | 本人 |
| POST | `/training-schedules/{id}/plan-sets` | 新增计划组 | 生成新稳定 ID；仅未完成/未归档安排 | 409 归档/完成 |
| PUT | `/training-schedules/{id}/plan-sets/{planSetId}` | 修改未执行计划参数 | 仅 status=0 且无 effective；planned_* 可改 | 409 已执行/放弃/移除 |
| POST | `/training-schedules/{id}/plan-sets/{planSetId}/remove` | 移除计划组 | 有执行记录→is_removed=1；无尝试可物理删除；历史保留 | 409 归档/活跃会话 |
| POST | `/training-schedules/{id}/plan-sets/{planSetId}/abandon` | 永久放弃（排期前/剩余组） | 仅 status=0；二次确认；不可恢复；不可再执行 | 409 已完成/已有有效尝试/已移除 |
| GET | `/training-schedules/{id}/sessions` | 安排的历史会话 | 多会话列表（按 start_time） | 本人 |
| GET | `/training-schedules/{id}/execution-summary` | 安排完成度 | totalPlanSets/completedPlanSets/abandonedPlanSets/removedPlanSets/remainingPlanSets/completionRate(nullable)/originalCompletionRate | 本人 |
| GET | `/training-templates` | 模板列表 | type/system/mine/recommend、keyword、goal、difficulty、page | 系统只读/个人归属 |
| GET | `/training-templates/{id}` | 详情 | 模板+items | 404 |
| POST | `/training-templates` | 新建个人模板 | name/type/goal/items | 本人 |
| PUT | `/training-templates/{id}` | 编辑个人模板 | 系统模板 403 | 403 |
| DELETE | `/training-templates/{id}` | 删除个人模板 | 二次确认；不影响安排 | 403/404 |
| POST | `/training-templates/{id}/copy` | 复制系统模板 | `{name?}` | 本人 |
| GET | `/training-templates/recommendations` | 推荐 | 依据训练档案；返回 reasons | 本人 |
| POST | `/training-templates/{id}/generate-schedule` | 生成指定日期安排 | `{scheduleDate,name?}`；按当日动作生成并产生 plan_set；不修改模板 | 400 无动作/日期非法 |
| GET/POST | `/training-templates/{id}/items/{itemId}/replace-candidates|replace` | 模板动作替换 | 保留现有 | 本人/系统只读 |

### 9.5 训练会话与逐组（允许多历史会话）

| 方法 | 路径 | 说明 | 关键参数 | 权限/异常 |
|---|---|---|---|---|
| POST | `/training-sessions` | 开始会话 | `{scheduleId?,sessionDate,actionIds?}`；安排按剩余组生成；无剩余 409；有活跃 409；旧周期 schedule_type=0 返回 409“旧周期安排只读，请创建具体日期安排” | 本人 |
| GET | `/training-sessions` | 列表 | status/scheduleId/date/page/size | 本人；只读 |
| GET | `/training-sessions/active` | 活跃会话 | 0/3；无返回 null | 本人 |
| GET | `/training-sessions/{id}` | 详情 | session/actions/sets/summary；只读历史 | 404/403 |
| POST | `/training-sessions/{id}/pause` | 暂停 | 0→3；累计 | 409 |
| POST | `/training-sessions/{id}/resume` | 恢复 | 3→0；累计暂停 | 409 |
| POST | `/training-sessions/{id}/finish` | 正常结束 | `{durationSeconds?,note?}`；返回 summary/安排状态；重复 409 | 本人 |
| POST | `/training-sessions/{id}/interrupt` | 中断 | `{reason?,note?}`；二次确认；不生成汇总 | 本人 |
| PATCH | `/training-sessions/{id}/duration` | 调整有效时长 | `{effectiveDurationSeconds}`；仅已完成/中断，本人 | 400/403 |
| POST | `/training-sessions/{id}/actions` | 训练中添加动作 | `{actionId,planned...,isExtra?}`；extra 不计安排完成度 | 409 |
| PUT | `/training-sessions/{id}/actions/{sessionActionId}` | 修改未执行动作/计划 | 已完成动作 409 | 403 |
| DELETE | `/training-sessions/{id}/actions/{sessionActionId}` | 删除未执行动作 | 有已完成组 409 | 404 |
| PUT | `/training-sessions/{id}/actions/order` | 调整未执行顺序 | sessionActionIds | 409 |
| GET | `/training-sessions/{id}/actions/{sessionActionId}/replace-candidates` | 智能替换候选 | 按肌群/类型/器械排序 | 本人 |
| PUT | `/training-sessions/{id}/actions/{sessionActionId}/replace` | 替换未执行动作 | `{newActionId}`；需用户确认 | 409 |
| POST | `/training-sessions/{id}/sets` | 添加临时组 | `{sessionActionId,planned...}`；plan_set_id=NULL；is_extra=1 | 409 |
| PUT | `/training-sessions/{id}/sets/{setId}` | 修改本次尝试（未完成） | 已有效/已完成组锁定 409 | 403 |
| PATCH | `/training-sessions/{id}/sets/{setId}/actual` | 纠错有效完成数据 | `{actualWeight,actualReps,note,expectedVersion}`；仅 effective；记录 corrected_at/version；重算摘要/统计，不新增完成量 | 409 非 effective/已放弃；403 |
| DELETE | `/training-sessions/{id}/sets/{setId}` | 删除未执行尝试 | effective/completed=1 409 | 404 |
| POST | `/training-sessions/{id}/sets/{setId}/skip` | **本次跳过** | 本次 attempt skipped；plan_set 仍待执行；后续可补做 | 409 已有效完成 |
| POST | `/training-sessions/{id}/sets/{setId}/abandon` | **永久放弃** | plan_set.status=2/abandoned_at；当前 attempt skipped；不再加载/remaining 排除；不可恢复 | 409 已有效完成/已放弃 |
| POST | `/training-sessions/{id}/sets/{setId}/complete` | 完成本组（有效） | 首次有效：set completed=1，plan_set.status=1+effective 指针；后续尝试 409 | 本人 |
| PUT | `/training-sessions/{id}/sets/order` | 组排序（如需） | setIds | 409 |
| GET | `/training-sessions/{id}/summary` | 训练总结 | 本次日期/时间/有效时长/动作数/组数/训练量/计划完成 | 已完成；中断按实际 |

### 9.6 训练数据（历史/统计/目标/体重）

| 方法 | 路径 | 说明 | 参数 | 权限 |
|---|---|---|---|---|
| GET | `/data/history` | 历史列表 | source=session|legacy|all；status/startDate/endDate/page；默认 all 分区块 | 本人；只读 |
| GET | `/data/history/{sessionId}` | 新会话详情 | 会话+逐组+总结 | 本人 |
| GET | `/data/history/legacy/{recordId}` | 旧记录详情 | 仅基础字段，无逐组 | 本人 |
| GET | `/data/statistics/overview` | 统计总览 | period；返回 newStats/legacyStats 分来源 | 本人 |
| GET | `/data/statistics/trend` | 训练量/次数趋势 | days；默认仅新会话 | 本人 |
| GET | `/data/statistics/volume` | 肌群/动作训练量 | period；仅新会话 completed 组 | 本人 |
| GET | `/data/statistics/strength` | 动作重量变化/PR | actionId/days；仅新会话 completed 组 | 本人 |
| GET | `/data/statistics/sources` | 数据来源统计 | 新/旧条数、日期范围、质量说明 | 本人 |
| GET/POST/PUT/DELETE | `/goals` | 目标 CRUD | goalType/title/actionId/targetValue/targetSessions/deadline | 本人 |
| PUT | `/goals/{id}/classify` | 旧目标重新分类 | `{goalType,actionId?,targetSessions?,startValue?}` | 本人；400/403 |
| GET | `/goals/{id}/progress-history` | 目标进度历史 | 按体重/会话派生 | 本人 |
| POST | `/goals/recalculate` | 手动重算（兜底） | 仅已分类 | 本人 |
| GET | `/body-weights` | 体重历史 | startDate/endDate/page | 本人 |
| POST/PUT | `/body-weights` | 新增/修改体重 | weight/recordDate/note；同步 user.weight | 本人 |
| DELETE | `/body-weights/{id}` | 删除体重 | 软删；有日期→剩余最新有日期；否则迁移快照；都无→user.weight=NULL；返回 currentWeight/dateKnown | 本人 |
| GET | `/body-weights/trend` | 体重趋势 | days；仅 date_known=1 | 本人 |

**统计响应结构（关键）**：

```json
{
  "newStats": {
    "sessionCount": 8, "totalDurationSeconds": 28800,
    "completedSets": 120, "normalVolume": 48000.0,
    "actualVolumeIncludingInterrupted": 51000.0,
    "interruptedCompletedSets": 8, "interruptedVolume": 3000.0,
    "pr": [{"actionId":1,"maxWeight":80.0,"source":"normal"}],
    "muscleDistribution": [{"muscleGroup":"胸部","volume":12000.0}]
  },
  "legacyStats": {
    "recordCount": 10, "withDateCount": 10, "distinctDates": 6,
    "rawFieldPresence": {"sets": 10, "reps": 10, "weight": 10},
    "note": "旧简化记录：仅展示原始字段/计数，不聚合最大平均重量，不计完成次数/频率/训练量，不补造逐组"
  }
}
```

### 9.7 日历、提醒、导出、动作库、设置

| 方法 | 路径 | 说明 | 权限/异常 |
|---|---|---|---|
| GET | `/calendar` | 月/周日历 | startDate/endDate/view/includeArchived；范围≤62天；归档独立标识；本人 |
| GET | `/calendar/day` | 单日面板（可选） | date/includeArchived；本人 |
| GET/POST/PUT/DELETE | `/reminders` | 提醒 CRUD | 本人；schedule 归属校验；删除二次确认 |
| GET | `/reminders/due` | 到期提醒 | enabled=1+status=0+remind_time<=now；本人 |
| POST | `/reminders/{id}/notified` | 标记已展示 | 幂等；写 last_notified_at |
| POST | `/reminders/{id}/complete` | 完成提醒 | status=1, handled_at |
| POST | `/reminders/{id}/close` | 关闭提醒 | status=2, handled_at |
| GET | `/export/training-history` | 导出历史 | format/xlsx/csv/range；新旧分 sheet/列；二进制 |
| GET | `/export/training-statistics` | 导出统计 | format/period；新/旧分来源 |
| GET | `/export/body-weights` | 导出体重 | format/range |
| GET/POST/PUT/DELETE | `/action` | 动作库（保留） | 系统动作只读；个人归属 |
| GET/PUT | `/settings` | 提醒/动效设置 | 本人 |

### 9.8 错误与校验清单

| 场景 | 状态/code | 提示 |
|---|---|---|
| 未登录/Token 失效 | 401 | 请先登录 |
| 访问他人安排/会话/目标/体重/提醒 | 404/403 | 数据不存在/无权限 |
| 必填缺失、日期非法、重量/组数越界 | 400 | 明确字段原因 |
| 同一用户已有活跃会话 | 409 | 请先结束/继续当前训练 |
| 安排已归档/已跳过/已完成 | 409 | 该安排不可开始 |
| 安排无剩余计划组 | 409 | 剩余计划已完成/全部放弃/全部移除，无需再开始 |
| 结束/中断已完成会话 | 409 | 会话已结束 |
| 修改已完成组/动作、修改已完成会话 | 409 | 已完成数据不可修改 |
| 计划组已有有效完成再尝试 | 409 | 不再创建新尝试，有效数据不可覆盖；历史遗留非 effective 仅展示 |
| 永久放弃已有效完成/已放弃计划组 | 409 | 该计划组不可放弃；已放弃不可重新执行 |
| 纠错非 effective/非完成记录 | 409/403 | 仅有效完成记录可纠错；版本冲突 409 |
| 移除有执行记录计划组 | 200（软移除） | 保留历史，不物理删除 |
| 并发两次完成同一计划组 | 409/唯一键冲突 | 仅第一次有效；其余回滚 |
| 旧目标未分类就调用自动进度 | 400/409 | 请先选择目标类型 |
| 删除体重后无剩余记录 | 200 | 当前体重已清空，请重新记录 |
| 导出范围过大 | 400 | 最多366天 |
| 文件生成失败 | 500 | 导出失败，请重试 |

### 9.9 关键接口请求/响应示例

**创建具体日期安排**：见 9.4，请求含 `scheduleDate` 与 `items`。

**开始训练（首次会话）**

```json
POST /api/training-sessions
{"scheduleId": 101, "sessionDate": "2026-11-13"}
```

返回：

```json
{"code":200,"data":{
  "session":{"id":9001,"status":0,"statusLabel":"进行中","startTime":"2026-11-13 18:00:00"},
  "remaining":{"plannedSets":12,"completedSets":0,"remainingSets":12},
  "actions":[{"sessionActionId":501,"actionName":"杠铃卧推","plannedSets":4}]
}}
```

**中断后再次开始（同一安排）**

```json
POST /api/training-sessions
{"scheduleId": 101, "sessionDate": "2026-11-14"}
```

返回示例：`plannedSets` 为**本次剩余组数**（如 6），历史会话 9001（已中断）保留，`schedule.status=3`；不会覆盖旧会话/旧组。

**完成本组 / 结束**

结束响应增加：

```json
"schedule":{"id":101,"status":3,"statusLabel":"部分完成","remainingSets":6}
```

**本次跳过 / 永久放弃**

```json
POST /api/training-sessions/9001/sets/501/skip
// plan_set 仍 status=0；后续会话可补做；本次 attempts skipped=1
```

```json
POST /api/training-sessions/9001/sets/501/abandon
// 二次确认后 plan_set.status=2, abandoned_at；remaining 排除；后续不再加载；不可恢复
```

**纠错有效完成数据**

```json
PATCH /api/training-sessions/9001/sets/501/actual
{"actualWeight":62.5,"actualReps":8,"note":"更正记录","expectedVersion":1}
```

返回：`{"code":200,"data":{"setId":501,"actualWeight":62.5,"actualReps":8,"version":2,"correctedAt":"...","summary":{...}}}`；不新增 attempt；同一 effective 记录更新；摘要/目标重算，不重复完成量。

**归档安排**

```json
POST /api/training-schedules/101/archive
```

返回：`{"code":200,"data":{"id":101,"status":2,"archived":true,"archivedAt":"..."}}`；状态不变；统计排除；不是跳过。

**旧目标待分类 / 分类**

```json
GET /api/goals
[{"id":1,"title":"1","goalType":null,"classificationStatus":"PENDING",
  "legacyType":"1","targetValue":0.5,"currentValue":0.5}]
```

```json
PUT /api/goals/1/classify
{"goalType":0,"startValue":78.5,"targetValue":70.0}
```

**体重删除**

```json
DELETE /api/body-weights/21
```

返回：`{"code":200,"data":{"deletedId":21,"currentWeight":75.6,"currentWeightDateKnown":true}}`；若仅剩迁移快照：`currentWeight=旧值, currentWeightDateKnown=false`；全部删除：`currentWeight:null`，`t_user.weight=NULL`。

**提醒完成/关闭**

```json
POST /api/reminders/1/complete
```

返回：`{"code":200,"data":{"id":1,"status":1,"handledAt":"..."}}`；`GET /reminders/due` 不再返回；关闭/删除同理。

**导出**：`GET /api/export/training-history?format=xlsx...`；CSV UTF-8 BOM；新旧来源分列/sheet。

### 9.10 权限矩阵

| 资源 | 读 | 写 | 校验 |
|---|---|---|---|
| 用户资料/档案/设置 | 本人 | 本人 | token→currentUserId；不可改 username |
| 动作 | 系统+本人 | 仅本人动作 | `is_public=1` 系统动作不可改删；个人 `user_id` 匹配 |
| 模板 | 系统+本人 | 个人模板本人；系统模板只读 | 复制系统→新个人模板；编辑/删除校验 owner |
| 安排/明细/归档 | 本人 | 本人 | 所有查询 `user_id`；跨用户 404；归档独立权限 |
| 会话/动作/组 | 本人 | 本人 | `session.user_id`；跨用户 404；已完成数据锁定；多会话均校验归属 |
| 记录/历史 | 本人 | 第一版不开放改删 | 只读查询；旧接口 deprecated |
| 目标/体重 | 本人 | 本人 | 体重/目标 user_id 校验；旧目标分类本人 |
| 提醒 | 本人 | 本人 | schedule 归属校验；完成/关闭/删除本人 |
| 导出 | 本人 | — | 仅当前用户；范围校验 |
| 统计/日历/今日 | 本人 | — | 所有聚合带 user_id；归档过滤 |

### 9.11 兼容/废弃接口

| 接口 | 处理 |
|---|---|
| `/api/templates`（LegacyTrainingTemplateController） | 标记 deprecated；前端不再调用；保留只读一个版本 |
| `/api/record/list/{planId}` | 标记 deprecated；Dashboard 等不再调用；历史兼容查询保留 |
| `/api/record/create|update|delete` | 新版本不暴露；历史只读；旧接口保留兼容或返回 405（按上线策略） |
| `/api/statistics/plan/completion|compare` | 废弃零值；新统计用 `/data/statistics/*` |
| `/api/statistics/completion` | 不存在；前端删除调用；由 `/data/statistics/overview` 替代 |
| `/api/training-schedules/pause|resume|complete|early-end` | 废弃；新 UI 只用 `skip`；兼容期返回 410/409 说明 |
| `/api/training-schedules/{id}/archive` | **保留路径但语义改为独立归档**（不写 status=4）；旧前端调用需同步 |
| `/api/training-schedules/calendar` | 保留兼容；新前端用 `/api/calendar` |
| `/training-schedule/*`、`/templates`、`/records`、`/statistics`、`/goals` 旧路由 | 重定向到新路由，不做白屏 |

### 9.12 异常处理与事务

- 全局 `@RestControllerAdvice`：参数校验异常→400；业务异常（自定义 `BizException`）→对应 code；未捕获→500（日志含 traceId，不返回堆栈）。
- 登录拦截 401 返回 JSON `Result`（修复旧非 JSON body）。
- 事务边界：
  - 开始会话：校验 active/安排/剩余 + 锁用户/安排 + 读取 pending plan_set + 创建 session/action/attempt（仅剩余）+ 安排状态→同事务；用户级锁防并发双开。
  - 完成组：锁 plan_set + set 更新 + plan_set.effective 指针 + session_action 状态 + 安排重算；非 effective 重复请求 409。
  - 永久放弃：锁 plan_set + status=2/abandoned_at + 当前 attempt skipped + 安排重算；不可恢复。
  - 纠错：锁 set_record/plan_set + actual 更新 + corrected_at/version + 会话摘要/汇总记录 update + 目标重算；不新增 attempt/记录。
  - 移除/新增/修改未执行计划组：锁 schedule/plan_set；已执行组只软移除；新组生成新 ID；与开始会话互斥。
  - 结束/中断：session 状态 + duration + 汇总/不汇总 + 安排重算 + 目标重算；同事务；重复请求幂等。
  - 体重 CRUD：记录 + user.weight 回退/同步 + 目标重算；同事务。
  - 归档：is_archived + archived_time；不影响会话/记录；不参与统计。
- 并发：同一用户开始会话用用户级锁/数据库行锁防并发双开；结束用状态条件更新（`WHERE status IN (0,3)`）防重复；多会话之间不覆盖。
- 文件导出：先生成临时文件流，失败不写半成品；不在事务内长时间持有连接。

### 9.13 旧记录兼容的 API 行为

- `GET /api/data/history` 默认返回新会话；`source=legacy` 返回旧简化记录；`source=all` 分区块返回，字段 `dataQuality="legacy"`。
- 旧记录无逐组明细，详情显示“历史兼容记录（无逐组数据）”，不提供修改/删除。
- 统计响应 `newStats/legacyStats` 分开；不把旧记录包装为新会话，不用旧记录补造训练量/完成次数。
- 导出分来源；旧记录缺失字段留空。

### 9.14 计划组生命周期、重复尝试与纠错接口规则

- **创建/生成安排**时按每个 `schedule_item.planned_sets` 生成 1..n 条 `t_training_plan_set`；模板生成同样生成。
- **开始会话**：只读取 `plan_set.status=0 AND is_removed=0`，为每个计划组创建本次 `set_record` 尝试（独立 ID，`attempt_no`）；已完成/永久放弃/已移除组不再加载。
- **本次跳过**：`POST /sets/{setId}/skip` → 当前尝试 `skipped=1`；plan_set 仍=0；后续会话可补做。
- **永久放弃**：`POST /sets/{setId}/abandon` 或 `POST /schedules/{id}/plan-sets/{planSetId}/abandon` → plan_set=2；当前尝试 skipped；remaining 排除；不可恢复；统计只单列“已放弃组”，不算完成/跳过安排。
- **首次有效完成**：`POST /sets/{setId}/complete` → 同一事务锁定 plan_set；若 effective 为空，写 `completed=1`、effective 指针、status=1；若已有 effective/status≠0 → 409，**不创建新尝试、不生成重复完成量**。
- **重复尝试策略（明确）**：计划组已有 effective 后，后续会话不再加载该组，API 不再为它创建新尝试；直接调用 complete/abandon/新 attempt 均拒绝（409）。历史中若存在遗留非 effective 尝试，只保留为“历史尝试”，不改变有效数据、不计统计。
- **纠错**：`PATCH /sessions/{id}/sets/{setId}/actual`，仅 effective `completed=1` 的记录；更新 `actual_weight/actual_reps/note`、`corrected_at`、`correction_count+1`、`version+1`；不新增/复制 attempt；事务内重算该会话动作汇总、`t_training_record` 摘要（存在则 update，不 insert）、安排完成度/力量目标；使用 `expectedVersion` 乐观锁，冲突 409。
- **移除**：
  - `POST /schedules/{id}/plan-sets/{planSetId}/remove`：无任何 attempt 的未执行组可物理删除（无历史）；已有 attempt/effective 仅 `is_removed=1/removed_at`，**不得物理删除**；
  - 已完成组移除后 effective/历史/完成组数保留，但不进入当前 remaining；未执行组移除后不计完成/放弃；
  - 新增计划组 `POST /schedules/{id}/plan-sets` 生成新 ID，不复用；未执行组修改 `PUT .../{planSetId}` 只改 planned_*，不改 actual。
- **自由/加练**：`plan_set_id=NULL`、`session_action.is_extra=1`；不进入计划组/remaining/完成度，只计入实际训练量（如开启）。
- **查询**：`plan-sets` 返回 status/effectiveAttempt/attempts/isRemoved；`remaining` 返回待执行且未移除计划组；历史详情显示所有尝试，effective 标记。
- **事务与并发**：开始会话锁 user/schedule/plan_set；新增/移除/修改未执行组锁 schedule；完成/放弃/纠错锁 plan_set；effective 只写一次；唯一键 `(plan_set_id,attempt_no)`；版本冲突/唯一键冲突回滚 409。

---

### 9.15 训练数据纠错后的统计一致性

`PATCH /training-sessions/{id}/sets/{setId}/actual` 成功后，**同一事务**按以下顺序更新；任何一步失败全部回滚：

1. **原始尝试**：更新 `set_record.actual_weight/actual_reps/note`、`corrected_at`、`correction_count+1`、`version+1`；不新增 attempt/set/record。
2. **plan_set**：状态/effective 指针/remaining 不变（纠错不改变完成事实）。
3. **单次训练总训练量**：重算所属 session 的 `completedSets`、`actualVolume`、`normalVolume`、完成率；只按 effective set id 求和，不累加旧值。
4. **动作历史表现**：按动作重新聚合同会话/历史会话的 effective 尝试（平均/最大/次数），不复制历史行。
5. **个人最佳 PR**：按 action 重新查询 effective `completed=1` 的 `MAX(actual_weight)`；可附带日期/次数；不保留旧的重复缓存。
6. **力量目标进度**：调用 `GoalProgressService.recalcStrengthGoals(userId, actionId)`；只使用已完成会话的 effective set；其余目标类型不因纠错触发。
7. **训练统计图表**：使用实时集合查询或失效该用户统计缓存（overview/trend/volume/strength）；下一次读取重新聚合，禁止在缓存上叠加增量。
8. **训练总结**：更新该 session/action 已存在的 `t_training_record` 摘要（sets/reps/weight/duration 等），**UPDATE 不 INSERT**；若之前未生成（如中断会话语义），按原规则不补造正常总结。
9. **历史详情**：重新读取 set/attempt 展示 corrected 值；`correction_count/corrected_at/version` 保留；旧值不进入统计。
10. **不重复**：纠错不新增完成组/训练量/汇总记录；同一 `session_id + action_id` 仅一条汇总；重复提交用 `expectedVersion` 拒绝 409。

**事务/并发**：锁 `set_record` + 所属 `plan_set` + 会话汇总行；`version` 乐观锁；统计缓存失效在事务提交后执行（或事务内标记），避免旧缓存回填；纠错与结束/中断/移除/开始会话互斥。

**返回**：`{setId, actualWeight, actualReps, version, correctedAt, correctionCount, sessionSummary:{...}, recalculated:{volume, pr, goalStrength?}}`；不返回新 set/record ID。

---

## 10. V6 数据库迁移方案

### 10.1 为什么需要 V6

目标架构的以下能力无法仅靠代码实现：

1. 具体日期安排（`schedule_date/schedule_type`）。
2. 安排五态迁移（旧 3/4 与新 2/4 冲突）与**独立归档语义**。
3. 会话四态（新增 3=已暂停）。
4. 多历史会话（同一安排不建唯一约束）与**计划组稳定唯一标识/尝试记录**。
5. 个人训练档案（User 表无字段）。
6. 体重历史（无独立表）。
7. 三类目标字段（action/目标频率/初始值）与旧目标待分类。
8. 系统内提醒（无表，需完成/关闭/删除状态）。
9. 有效/休息时长、跳过组、训练中临时加练动作等执行字段。

V6 为**增量迁移**，不删除旧表/旧字段，不改旧 plan 数据。

### 10.2 变更清单

| # | 表 | 变更 | 兼容/回填 |
|---|---|---|---|
| 1 | `t_user` | +`training_goal VARCHAR(50)`, `experience_level VARCHAR(20)`, `available_equipment VARCHAR(255)`, `weekly_frequency TINYINT`, `reminder_enabled TINYINT DEFAULT 1` | 全部 NULL/默认；`weight` 保持可空，职责改为当前缓存 |
| 2 | `t_training_schedule` | +`schedule_type TINYINT DEFAULT 0`, `schedule_date DATE NULL`, `legacy_status TINYINT NULL`, `is_archived TINYINT DEFAULT 0`, `completed_at DATETIME`, `skipped_at DATETIME`, `status_changed_at DATETIME`；状态重映射 | 先 `legacy_status=status`；旧 4→status=0+is_archived=1；其余按 CASE；旧行 schedule_type=0/date NULL |
| 3 | `t_training_session` | status 语义扩展（0/1/2 + 3=已暂停）；+`total_seconds INT`, `rest_seconds INT` | `paused=1→status=3`；`total_seconds=duration+paused`；`paused` 保留同步；**不建 schedule_id 唯一约束**，加普通索引 |
| 4 | `t_training_session_action` | +`is_extra TINYINT DEFAULT 0` | 旧动作=0；临时加练=1，不参与安排完成度 |
| 5 | `t_training_set_record` | +`plan_set_id BIGINT NULL`, `attempt_no INT DEFAULT 1`, `skipped TINYINT DEFAULT 0`, `actual_rest_seconds INT NULL`, `corrected_at DATETIME`, `correction_count INT DEFAULT 0`, `version INT DEFAULT 0`；唯一键 `(plan_set_id,attempt_no)` **在旧尝试映射完成后创建** | 旧记录 plan_set_id 可空；旧映射 attempt_no=原记录ID 保证唯一；自由/加练 plan_set_id=NULL |
| 5.1 | `t_training_plan_set` | **新建**：id/user_id/schedule_id/schedule_item_id/set_no/planned_*/status(0待执行/1已完成/2永久放弃)/effective_set_record_id/abandoned_at/is_removed/removed_at | 从现有 schedule_item.planned_sets 回填；唯一键(schedule_item_id,set_no) |
| 6 | `t_goal` | +`goal_type TINYINT NULL`, `action_id BIGINT NULL`, `start_value DECIMAL(10,2)`, `target_sessions INT`, `period_type TINYINT`, `legacy_type VARCHAR(50)`, `last_calculated_at DATETIME`, `achieved_at DATETIME` | `legacy_type=type`；`goal_type` 置 NULL（历史 type 不可靠）；**不隐藏旧目标** |
| 7 | `t_body_weight` | **新建**：record_date 可空、date_known、source、note | 回填 `t_user.weight` 非空用户一条：date=NULL/date_known=0/source=1，不伪造日期 |
| 8 | `t_training_reminder` | **新建**；含 `status`(0待处理/1完成/2关闭)、`handled_at` | 初始无数据 |
| 9 | 索引 | schedule(user_id,schedule_date/status)、session(user_id,session_date,status)、session(schedule_id)、plan_set(schedule_id,status)、goal(user_id,goal_type)、body(user_id,record_date/date_known)、reminder(user_id,status,remind_time) | 兼容 MySQL 5.6；session 无唯一约束 |
| 10 | 约束 | plan_set unique(schedule_item_id,set_no)、set_record unique(plan_set_id,attempt_no) | 稳定计划组/尝试 ID；plan_set_id 可空 |

**不新增**：目标历史表、会话删除表、旧 plan 迁移表；历史/派生数据由现有表计算。
**新增计划组表**：`t_training_plan_set` 是稳定计划组，不是历史记录；已执行组的 ID 不可重建。

### 10.3 迁移脚本与执行顺序

建议脚本：

1. `V6__stage4_architecture.sql`（幂等存储过程/IF NOT EXISTS，兼容 5.6）
2. `V6_1__backfill_body_weight.sql`（可独立重跑，防重复）
3. `V6_2__backfill_plan_sets_and_attempts.sql`（计划组回填 + 已有尝试 best-effort 映射；映射并校验 attempt_no 唯一后再创建唯一索引；正式库会话为 0，QA 测试数据验证）
4. `V6_verify.sql`（只读校验）
5. `V6_rollback_qa.sql`（仅 QA 回滚；正式库不执行 DROP）

执行：

```text
1. QA：mysqldump 备份 fitness_management_qa
2. QA 执行 V6/V6_1；执行 V6_verify；启动 8081 冒烟
3. QA 通过后：正式库 mysqldump 备份（保留时间戳）
4. 正式库执行 V6/V6_1；V6_verify；只读检查行数/状态分布/归档标记
5. 部署新代码（默认 8080）；前端构建/部署
6. 失败：停止服务 → 用备份恢复正式库 → 回退代码
```

### 10.4 状态迁移 SQL 逻辑（设计）

```sql
-- 1) 安排：先留存旧值
UPDATE t_training_schedule
SET legacy_status = status, status_changed_at = NOW()
WHERE legacy_status IS NULL AND schedule_type = 0;  -- 只处理旧周期数据，新数据不参与迁移

-- 2) 旧 4=已归档：独立归档，不映射为跳过
UPDATE t_training_schedule
SET is_archived = 1,
    archived_time = COALESCE(archived_time, NOW()),
    status = 0
WHERE legacy_status = 4 AND is_archived = 0;

-- 3) 其余旧状态映射（0/1/2/3；已归档行 status 已置 0，不再命中 4）
UPDATE t_training_schedule
SET status = CASE legacy_status
  WHEN 0 THEN 0   -- 草稿 -> 未开始
  WHEN 1 THEN 1   -- 进行中 -> 进行中
  WHEN 2 THEN 1   -- 暂停 -> 进行中
  WHEN 3 THEN 2   -- 旧3已完成 -> 新2已完成；严禁写新3
  WHEN 4 THEN 0   -- 旧4归档：基础状态置0，由 is_archived 表达（不映射为跳过/完成）
  ELSE 0 END
WHERE is_archived = 0 AND legacy_status IS NOT NULL;

-- 4) 会话：暂停标记 -> 四态
UPDATE t_training_session
SET status = 3
WHERE paused = 1 AND status = 0;

UPDATE t_training_session
SET total_seconds = COALESCE(duration_seconds,0) + COALESCE(paused_seconds,0)
WHERE total_seconds IS NULL;

-- 5) 目标：只保留旧值，不猜测分类
UPDATE t_goal SET legacy_type = type WHERE legacy_type IS NULL AND goal_type IS NULL;
-- goal_type 保持 NULL，等待用户分类

-- 5.1) 计划组回填：每个 schedule_item 按 planned_sets 生成 1..n 组
INSERT INTO t_training_plan_set
  (user_id, schedule_id, schedule_item_id, set_no, planned_weight, planned_reps, status)
SELECT s.user_id, s.id, i.id, n.n, i.planned_weight, i.planned_reps, 0
FROM t_training_schedule_item i
JOIN t_training_schedule s ON s.id = i.schedule_id
JOIN (
  SELECT 1 n UNION ALL SELECT 2 UNION ALL SELECT 3 UNION ALL SELECT 4 UNION ALL SELECT 5
  UNION ALL SELECT 6 UNION ALL SELECT 7 UNION ALL SELECT 8 UNION ALL SELECT 9 UNION ALL SELECT 10
  UNION ALL SELECT 11 UNION ALL SELECT 12 UNION ALL SELECT 13 UNION ALL SELECT 14 UNION ALL SELECT 15
  UNION ALL SELECT 16 UNION ALL SELECT 17 UNION ALL SELECT 18 UNION ALL SELECT 19 UNION ALL SELECT 20
) n ON n.n <= i.planned_sets
WHERE i.deleted = 0 AND s.deleted = 0
  AND NOT EXISTS (
    SELECT 1 FROM t_training_plan_set p
    WHERE p.schedule_item_id = i.id AND p.set_no = n.n
  );

-- 5.2) 已有会话/尝试 best-effort 映射（正式库当前会话为 0；QA 验证）
UPDATE t_training_set_record r
JOIN t_training_plan_set p
  ON p.schedule_item_id = r.schedule_item_id AND p.set_no = r.set_index
SET r.plan_set_id = p.id,
    r.attempt_no = r.id   -- 兼容旧数据：用原记录 ID 保证唯一；新会话用 max+1
WHERE r.plan_set_id IS NULL
  AND r.schedule_item_id IS NOT NULL
  AND r.completed IS NOT NULL;

-- 首次 completed 尝试成为有效；其余尝试保留但不再有效
UPDATE t_training_plan_set p
JOIN (
  SELECT plan_set_id, MIN(id) AS first_id
  FROM t_training_set_record
  WHERE plan_set_id IS NOT NULL AND completed = 1
  GROUP BY plan_set_id
) x ON x.plan_set_id = p.id
SET p.effective_set_record_id = x.first_id,
    p.status = 1
WHERE p.status = 0;

-- 6) 体重回填（示例，需防重复）
INSERT INTO t_body_weight(user_id, weight, record_date, date_known, source, note, deleted)
SELECT u.id, u.weight, NULL, 0, 1, '迁移自 t_user.weight，原日期未知', 0
FROM t_user u
WHERE u.weight IS NOT NULL
  AND NOT EXISTS (
    SELECT 1 FROM t_body_weight b WHERE b.user_id = u.id AND b.deleted = 0
  );

-- 7) 索引（示例）
-- CREATE INDEX idx_sched_user_date ON t_training_schedule(user_id, schedule_date);
-- CREATE INDEX idx_session_schedule ON t_training_session(schedule_id);
-- CREATE INDEX idx_session_user_date_status ON t_training_session(user_id, session_date, status);
-- CREATE INDEX idx_goal_user_type ON t_goal(user_id, goal_type);
-- CREATE INDEX idx_body_user_date ON t_body_weight(user_id, date_known, record_date);
-- CREATE INDEX idx_reminder_user_status ON t_training_reminder(user_id, status, remind_time);
```

> 实际脚本需幂等（重复执行不重复迁移/回填），并先备份。MySQL 5.6 不支持 `ADD COLUMN IF NOT EXISTS`，用 information_schema 判断的存储过程实现（沿用 V5 方式）。

### 10.5 回滚方案

- **QA 回滚**：`V6_rollback_qa.sql` 可删除新增表/字段；状态用 `legacy_status` 反向恢复；会话 3→0+paused=1；仅 QA 执行。
  ```sql
  UPDATE t_training_schedule
  SET status = legacy_status, is_archived = 0
  WHERE legacy_status IS NOT NULL;
  UPDATE t_training_session SET status = 0, paused = 1 WHERE status = 3;
  ```
- **正式库回滚**：不允许 DROP/TRUNCATE；以 V6 前完整备份恢复（数据库级），并回退应用版本。状态重映射不可逆，必须在迁移前备份。
- 回滚判定：迁移后出现接口 500/状态错乱/数据行数异常/归档被统计为跳过；立即停服恢复。
- 回滚验证：恢复后核对 13 表行数与迁移前一致、旧状态值恢复、应用可登录。

### 10.6 迁移验收 SQL（示例）

```sql
-- 旧数据未丢失
SELECT COUNT(*) FROM t_training_schedule;          -- 迁移前后一致
SELECT legacy_status, status, is_archived, COUNT(*) FROM t_training_schedule
GROUP BY legacy_status, status, is_archived;
SELECT status, COUNT(*) FROM t_training_session GROUP BY status;
-- 旧状态映射核对（全部应为 0）
SELECT COUNT(*) FROM t_training_schedule WHERE legacy_status=3 AND status<>2; -- 旧3必须已完成
SELECT COUNT(*) FROM t_training_schedule WHERE legacy_status=3 AND status=3;  -- 严禁新3
SELECT COUNT(*) FROM t_training_schedule WHERE legacy_status=2 AND status<>1; -- 旧暂停→进行中
SELECT COUNT(*) FROM t_training_schedule WHERE legacy_status=4 AND is_archived<>1; -- 旧归档必须归档
-- 归档未被当成跳过
SELECT COUNT(*) FROM t_training_schedule WHERE is_archived=1 AND status=4; -- 应为 0
-- 计划组：每个 item 的组数 = planned_sets
SELECT i.id, i.planned_sets, COUNT(p.id) AS plan_sets
FROM t_training_schedule_item i
LEFT JOIN t_training_plan_set p ON p.schedule_item_id=i.id
WHERE i.deleted=0 GROUP BY i.id, i.planned_sets
HAVING COUNT(p.id) <> i.planned_sets;             -- 应为空
-- 计划组状态/effective 一致性
SELECT status, COUNT(*) FROM t_training_plan_set GROUP BY status;
SELECT COUNT(*) FROM t_training_plan_set
WHERE status=1 AND effective_set_record_id IS NULL;  -- 应为 0
SELECT COUNT(*) FROM t_training_plan_set
WHERE status=0 AND effective_set_record_id IS NOT NULL; -- 应为 0
-- 体重迁移：无日期、来源=1；趋势只取 date_known=1
SELECT COUNT(*) FROM t_body_weight WHERE date_known=0 AND source=1;
SELECT COUNT(*) FROM t_body_weight WHERE date_known=1 AND record_date IS NULL; -- 应为 0
-- 新表
SELECT COUNT(*) FROM t_body_weight;                -- = 有体重用户数（防重复）
SELECT COUNT(*) FROM t_training_reminder;          -- 初始 0
-- 旧 plan 记录保留
SELECT COUNT(*) FROM t_training_record WHERE plan_id IS NOT NULL;
-- 多会话允许
SELECT schedule_id, COUNT(*) FROM t_training_session
WHERE schedule_id IS NOT NULL GROUP BY schedule_id HAVING COUNT(*)>1; -- 允许，不报错
```

---

### 10.7 QA 多活跃会话检测与测试隔离

```sql
-- 仅 QA 执行；正式库预期 0
SELECT user_id, COUNT(*) AS active_count, GROUP_CONCAT(id) AS session_ids
FROM t_training_session
WHERE status IN (0,3) AND deleted = 0
GROUP BY user_id HAVING COUNT(*) > 1;
```

- 迁移前在 QA 执行检测；若存在多活跃，仅清理/结束 QA 测试会话（记录为测试数据），**不修改正式库**。
- 正式库：上线前执行同一查询，预期 0；如非 0，只报告不自动处理，由业务确认。
- 测试数据隔离：
  - 自动化测试使用独立前缀用户（`s4_*`/`qa_*`），测试结束逻辑删除/结束会话；
  - 测试前检查当前用户活跃会话，结束后清理；不复用正式验收账号做并发会话测试；
  - QA 与正式库连接由 Profile/守卫隔离，测试脚本默认 8081；禁止对 8080 执行写操作。
- API 层：开始会话事务内锁 `t_user` 行/用户级锁并检查 `status IN (0,3)`，防并发多活跃；QA 数据异常不豁免。

### 10.8 V6 中断恢复与重复执行

- **前置**：完整备份（QA/正式）；记录迁移前 13 表行数、状态分布、旧 plan_id 数量、计划组预期数。
- **执行粒度**：加列/建表 → 状态/归档迁移 → 计划组回填 → 旧尝试映射 → 体重回填 → 索引/校验；每步幂等，可中断重跑。
- **中断恢复**：
  - 字段/表已存在：information_schema 判断跳过；
  - 状态迁移：仅处理 `legacy_status IS NULL AND schedule_type=0`；已迁移行不再重复；
  - 计划组：唯一键 + `NOT EXISTS` 防重复；
  - 旧尝试映射：仅 `plan_set_id IS NULL` 的行；
  - 体重：`NOT EXISTS` 防重复；
  - 索引：存在则跳过。
- **重复执行**：整套 V6 可重复运行，不应新增重复行/重复 status 变更；执行前后核对行数/归档标记/计划组数。
- **失败处理**：停止服务，保留日志；若数据已被部分改写，优先从备份恢复（正式库禁止 DROP/TRUNCATE）；QA 可用回滚脚本。
- **核对**：V6_verify 全部通过；`legacy_status/status/is_archived` 分布、计划组每 item 组数、体重迁移条数、旧 plan_id 记录数、会话活跃数。

---

## 11. 页面数据流与关键交互流程

### 11.1 开始训练

```text
今日训练/日历/安排详情
  → 检查全局 active session（有则 409 引导继续）
  → 有 scheduleId：
      校验归属/未归档/未跳过/未完成
      GET remaining（按所有历史会话的 completed 组扣减）
      若 remaining=0 → 409
      创建 session（仅剩余计划组）+ session_action + sets
      安排状态→进行中（同事务）
  → 无 scheduleId：自由训练选动作 → 创建 session
  → 跳转 /training-execution/{id}
```

- 首次会话按全部计划生成；后续会话按剩余组生成；已完成组不重复生成。
- 同一安排允许多个历史会话；中断后再次开始不覆盖旧会话。
- 同一用户同一时刻最多一个活跃会话。

### 11.2 逐组录入

```text
执行页加载 session（刷新恢复）
  → 每组输入 actualWeight/actualReps
  → 自动保存（PUT set）不置 completed
  → 点击“完成本组”→ 首次有效完成：completed=1 + plan_set.effective 指针
  → 组进度/训练量更新；动作全部完成→动作完成
  → “跳过本次”：本次 attempt skipped=1，plan_set 仍待执行，后续可补做
  → “永久放弃”：二次确认，plan_set.status=2，从 remaining 排除，后续不加载，不可恢复
  → 重复尝试保留历史，但只有 effective 尝试计入完成量/统计
```

### 11.3 结束训练（允许未完成组）

```text
点击结束 → 确认弹窗（本次完成组/未完成组）
  → POST finish（事务：状态1、时长、汇总记录、逐组保留、安排状态重算）
  → 展示训练总结（日期/时间/有效时长/动作/组数/训练量/本次计划完成）
  → 返回今日/历史
  → 若安排仍有剩余组：安排=部分完成，可再次开始新会话
```

### 11.4 中断训练

```text
点击中断 → 二次确认（说明不计完成次数）
  → POST interrupt（状态2，保留 completed/skipped 组）
  → 安排状态重算：有实际完成组/有会话 → 部分完成（或已完成条件满足）
  → 历史可见；可再次开始原安排的新会话
```

### 11.5 再次开始原安排

```text
安排详情/今日/日历
  → 安排状态=部分完成且 remaining>0、无活跃会话
  → POST /training-sessions {scheduleId}
  → 新会话仅包含剩余计划组（session_action.planned_sets=remaining）
  → 历史会话列表同时展示首次/中断/后续会话
  → 完成后按累计完成组重算安排状态
```

### 11.6 归档/取消归档

```text
安排详情/列表
  → 二次确认“归档后不参与统计，历史保留”
  → POST /archive（is_archived=1, archived_time）
  → 状态不变；默认列表/today 隐藏；日历灰色“已归档”标识；统计/完成率/跳过数排除
  → 取消归档 POST /unarchive 恢复可见
```

### 11.7 日历创建/调整

```text
日历点击日期 → 面板
  → 创建当天安排（预填日期）
  → 调整日期（仅无会话/未归档；PUT /date）
  → 开始训练（同 11.1）
```

---

## 12. 统计口径（必须统一）

### 12.1 分来源总原则

| 来源 | 识别 | 统计范围 | 禁止 |
|---|---|---|---|
| 新会话逐组 | 已完成会话：`status=1`；有效尝试：plan_set.effective_set_record_id 或自由/加练 plan_set_id=NULL | 正常统计：次数/时长/频率仅 status=1；实际组数/训练量/PR 可按需包含中断会话的 effective 组，并单独标注 | 计划重量、未打卡组、非 effective 重复尝试；不得把中断会话计为正常完成次数 |
| 新会话汇总记录 | `t_training_record.source_type=1` | 仅历史摘要/展示；不参与统计累加 | 与逐组重复相加 |
| 旧简化记录 | `t_training_record.source_type=0` | 基础：记录条数、有效日期分布、原始字段值展示（不聚合无法确认语义的字段） | 伪造成会话/逐组；不计算/不聚合 sets/reps/weight（语义未确认）；不补造训练量/完成次数/频率/PR |
| 旧手动记录 | `source_type=2`（如保留） | 同旧简化记录，标注手动 | 同上 |
| 归档安排 | `is_archived=1` | 仅在归档列表/日历灰色标识/详情可见 | 计入完成率/跳过数/训练统计 |

### 12.2 指标口径

| 指标 | 口径 |
|---|---|
| 训练次数（新） | `session.status=1` 的数量；中断/暂停/进行中不计 |
| 训练时长（新） | 已完成会话 `duration_seconds`（有效时长）；中断不计 |
| 正常训练量 | 已完成会话中 **effective 尝试**（`plan_set.effective_set_record_id=set.id` 或 plan_set_id=NULL 的自由/加练）的 `actual_weight × actual_reps` 之和 |
| 实际训练量（含中断） | 所有会话中 **effective 尝试** 的 `actual_weight × actual_reps` 之和；单独卡片/标注“含中断实际组”，不参与完成次数/频率 |
| 完成组数 | 有效计划组数（plan_set.status=1）+ 自由/加练有效组；重复非 effective 尝试不计 |
| 中断实际组 | 中断会话中 `completed=1` 的组数/训练量；历史可见，独立展示，不进入正常完成统计 |
| 周/月频率 | 已完成会话按自然周/月计数；中断不计 |
| 动作重量变化 | 已完成会话中 completed=1 的 actual_weight，按日期取最大/平均 |
| 肌群分布 | completed 组按动作 muscle_group 汇总训练量 |
| 个人最佳（PR） | 实际 completed 组最大 actual_weight（默认含中断实际组，标注来源；可按“仅正常”筛选） |
| 安排完成率 | `已完成安排 / (已完成+部分完成+进行中)`，排除未开始/已跳过/已归档，以及“全部计划组已放弃/已移除”的特殊部分完成；分母 0 显示 —；部分完成+部分放弃且无剩余按已完成计，并显示“放弃 N 组” |
| 会话完成率 | `已完成会话 / (已完成+已中断)`，排除进行中/暂停；安排归档后其历史会话默认不计入统计页聚合，仅历史详情可查看 |
| 旧记录基础统计 | 记录条数、有日期记录数、涉及日期数、原始字段非空计数/原值展示；不计算最大/平均/sets 合计；明确“旧数据字段语义未确认” |
| 旧记录完成次数 | **不计算**（旧记录不是会话，无法证明完成一次训练） |
| 旧记录训练量 | **不计算完整训练量**；字段语义不足时不使用 `reps×weight` 补造 |
| 计划组全部放弃 | 安排展示“全部计划组已放弃”，status=3 特殊展示；不计完成组/训练量/正常完成次数，不进完成率分子/分母 |
| 计划组全部移除且无完成 | 展示“全部计划组已移除”；不计正常完成；不进完成率 |
| 部分完成+部分永久放弃无剩余 | 安排 status=2，展示“已完成（放弃 N 组）”；完成组数/放弃组数必须同时展示；放弃组不计完成组/训练量 |
| 归档 | 不进入完成率、跳过数、训练统计；日历可显示灰色归档标识 |
| 跳过 | 仅 `status=4 AND is_archived=0` 计入跳过数；归档不算跳过 |

### 12.2.1 完成率边界（必须按此展示）

定义两个口径，避免把放弃/移除伪装成正常：

```text
有效计划完成率 = completedPlanSets / (completedPlanSets + remainingPlanSets)
原计划完成率   = completedPlanSets / totalPlanSets
```

| 场景 | 有效计划完成率 | 原计划完成率 | 展示 |
|---|---|---|---|
| 全部完成 | 100% | 100% | 已完成 |
| 部分完成 + 部分放弃 + 无剩余 | 100% | completed/total（<100%） | “已完成（放弃 N 组）”；同时展示完成/放弃组数，不能只显示 100% |
| 仍有剩余（部分完成/进行中） | completed/(completed+remaining) | completed/total | 正常计算，不得按 100% |
| 全部永久放弃（completed=0） | **--（不适用）** | **--（不适用）** | “全部计划组已放弃”；**不显示 100%**，不计正常完成 |
| 全部移除且无完成（completed=0） | **--（不适用）** | **--（不适用）** | “全部计划组已移除”；**不显示 100%**，不计正常完成 |
| 无任何计划组 | **--（不适用）** | **--（不适用）** | “暂无计划组”，不显示 0%/100% |

- API：`completionRate` 在不适用的场景返回 `null`（不是 0、不是 100）；前端显示 `--`。
- `completionRate` 字段语义必须注明“有效计划完成率”；`originalCompletionRate` 单独返回，供“放弃 N 组”场景展示。
- 全部放弃/全部移除不计入训练完成次数、完成组数、训练量，也不进入安排完成率分子/分母。
- 部分完成+部分放弃无剩余按“已完成（放弃 N 组）”计，但必须同时展示完成组数/放弃组数和原计划完成率，禁止只显示“100%”。

### 12.3 多会话去重与聚合

```text
新会话正常统计：
  COUNT(DISTINCT session.id) 仅 status=1
  effectiveAttempt = (set.plan_set_id IS NULL) OR (plan_set.effective_set_record_id = set.id)
  normalVolume = SUM(set.actual_weight * set.actual_reps)
                 WHERE effectiveAttempt AND completed=1 AND session.status=1
实际完成量：
  actualVolume = SUM(...) WHERE effectiveAttempt AND completed=1（含中断），单独展示
  按 set.id 聚合，不按 session 多次 join 累加；重复 attempts 只保留历史，非 effective 不计
安排完成度（基于 plan_set）：
  totalPlanSets = COUNT(plan_set)
  completedPlanSets = COUNT(plan_set.status=1)          -- 含已移除完成组的历史完成
  abandonedPlanSets = COUNT(plan_set.status=2)          -- 永久放弃，不计完成
  remainingPlanSets = COUNT(plan_set.status=0 AND is_removed=0)
  removedPendingSets = COUNT(plan_set.status=0 AND is_removed=1)
removedPlanSets = COUNT(plan_set.is_removed=1)
  effectivePlanned = completedPlanSets + remainingPlanSets
  计划完成率 = effectivePlanned>0 ? completedPlanSets/effectivePlanned : —（放弃/移除单列；不替代训练统计）
```

- 一个安排多个会话时，每个计划组只有一条 effective 尝试；非 effective 重复尝试历史保留但不计完成量/统计。
- 中断会话的实际完成组：不计入“训练次数/时长/频率”；实际完成量单列“含中断实际组”，可在历史详情查看；安排完成度计入“已完成组”，避免重复练；页面必须标注口径。
- 旧记录与新会话不使用同一 SUM 查询；统计响应分 `newStats/legacyStats`，前端分卡片展示。
- 导出同样分来源，旧记录缺失字段留空，不补造。

### 12.4 展示规则

- 数据统计页顶部：新会话完整统计卡片；下方“历史兼容基础统计”独立区块，标注数据质量；
- 趋势/肌群/PR 图仅用新会话逐组；旧数据不进入图表，避免误导；
- 历史页：新会话/旧记录分区；旧记录无逐组详情；
- 日历：归档安排灰色“已归档”；跳过安排红色“已跳过”；永久放弃组显示在安排详情“已放弃 N 组”，不改变安排本身的跳过/归档标识；
- 安排详情/列表：全部完成=已完成；部分完成+放弃/移除无剩余=已完成（放弃/移除 N 组）并展示完成组数；全部放弃/全部移除=特殊展示，不得显示普通“已完成”；
- 今日/计划列表默认排除归档；计划列表可筛选“已归档”。

---

## 13. 交互与视觉设计要点（与页面架构对应）

- 页面切换：普通模块淡入淡出；训练执行页运动感过渡；尊重 `prefers-reduced-motion`。
- 弹窗：淡入+轻微缩放+遮罩；训练结束/中断/删除二次确认。
- 按钮：悬停/按下颜色渐变；提交 loading+禁用。
- 卡片：悬停轻微上浮/阴影；列表行悬停背景渐变。
- 加载：首屏骨架屏；局部 loading；失败重试并保留表单。
- 空状态：插画/图形+说明+引导按钮（如“创建第一个安排”）。
- 日历：选中浅绿背景/边框；详情面板滑入；月/周淡入；归档灰色、跳过红色，颜色与文案不混用。
- 训练执行：进度条平滑增长；完成组勾选动画；动作完成轻量庆祝；整次完成总结动画；不使用影响录入效率的重动画。
- 拖拽排序：安排动作拖动后调用批量排序接口，后端持久化。
- 图表：ECharts 悬停高亮/数值；统一配色。
- 下拉/日期：淡入/自然展开；选项悬停渐变。
- Tooltip：图标按钮说明。
- 列表/表单/错误样式统一。
- 多会话历史：安排详情展示会话时间线（已完成/中断/暂停），点击查看逐组；不覆盖旧会话。
- 统计：新会话完整卡片与“历史兼容基础统计”分区，避免把旧记录伪装成新会话。

---

## 14. 风险、兼容与待确认事项

### 14.1 风险

| 风险 | 影响 | 应对 |
|---|---|---|
| 具体日期模型 vs 旧周重复 | 旧 3 条安排/1 条明细展示/开始逻辑 | `schedule_type` 兼容层；旧数据只读展开 |
| 五态映射 | 旧 3/4 数据语义 | `legacy_status` 留存；旧 4 独立归档；迁移前备份；QA 验证 |
| 会话四态 | 旧前端判断 status=0/1/2 | 后端兼容返回；前端统一改造；QA 回归 |
| 旧 plan/记录 | 8 条 plan_id、2 条旧计划 | 只读兼容；分来源统计；不补造；不删 |
| 无 Flyway | 环境不一致 | V6 幂等脚本+执行清单+校验 SQL |
| QA 数据污染 | 统计/测试干扰 | 仅 QA；正式库无测试数据 |
| 旧编码乱码 | 显示异常 | 不转换不删除；新数据 UTF-8 |
| 性能 | 日历/统计 N+1 | 批量查询/索引；分页 |
| 导出依赖 | POI 体积/兼容 | 仅后端依赖；CSV 兜底 |
| 多历史会话 | 剩余计划/去重/安排状态复杂 | set id 去重；剩余组生成；统一重算服务；QA 用例 |
| 归档语义 | 误当跳过/污染完成率 | is_archived 独立；统计/跳过过滤；日历独立标识 |
| 时间 | 全量改造大 | 分阶段交付；先核心链路 |

### 14.2 兼容原则

- 旧表/旧字段不删；旧路由重定向；旧 API 标记 deprecated，保留一个版本。
- 新代码不写 plan_id；旧记录只读。
- 状态迁移保留 `legacy_status`；旧归档保留 `is_archived/archived_time`；迁移前完整备份。
- 新旧记录分来源统计，不混算、不补造；中断不计正常完成。
- 8080 正式库只读测试；所有写操作 QA 8081。

### 14.3 审核意见落实状态

| 审核意见 | 落实 |
|---|---|
| 旧 4=已归档不能等同已跳过 | 增加 `is_archived` 独立生命周期；旧 4→status=0 + is_archived=1；不映射为跳过；保留 `legacy_status/archived_time`；归档不参与完成率/跳过数/训练统计；日历灰色“已归档”；增加 archive/unarchive API |
| 一个安排允许多个历史会话 | 移除“只能一个会话”限制；同一安排可多会话；同一时刻仅一个活跃会话；后续会话只加载 pending plan_set；中断不覆盖；计划组稳定/尝试独立/effective 指针；统计按 effective set 去重 |
| 计划组唯一/尝试/永久放弃 | 新增 `t_training_plan_set` 稳定 ID；set_record 独立尝试 ID/attempt_no；首完成 effective；本次跳过 vs 永久放弃分离；唯一键/事务锁；后续不重生成已完成组 |
| 全部/部分放弃完成状态 | 全部完成→已完成；部分完成+放弃无剩余→已完成（放弃 N 组）并展示两类组数；全部放弃→“全部计划组已放弃”特殊展示、不计正常完成/训练量/完成次数 |
| 首次完成后重复/纠错 | 完成后不再创建新尝试（409）；历史非 effective 仅展示；新增 actual 纠错接口/version/corrected_at；重算摘要但不重复完成量 |
| 计划组生命周期 | is_removed/removed_at；已执行不物理删除；新组新 ID；未执行可改 planned；已完成 actual 不可覆盖；事务/并发 |
| 旧体重迁移 | 无可靠日期不伪造；date=NULL/date_known=0/source=1；不进趋势；用户正式录入生成正常记录；user.weight 优先最新有日期/迁移快照 |
| 旧记录不能排除也不能伪造 | 分来源：新会话逐组完整统计；旧简化记录基础统计（记录数/有效日期分布/原始字段展示，不聚合未确认字段）；旧记录不补造训练量/完成次数；不混算；中断不计正常完成 |
| goal_type=NULL 不隐藏 | 旧目标继续展示并标“待重新分类”；保留 target/current/legacy_type；分类前不参与自动进度；新增 classify API；用户选择类型后计算 |
| 体重删除回退 | `t_user.weight` 明确为当前缓存（可空）；删除最新有日期→剩余有日期；否则迁移快照；都无→NULL；删除非最新不变；目标初始值存 `start_value`；删除后重算目标 |
| POI/提醒确认 | Excel 使用 Apache POI，保留 CSV；提醒一次性；支持完成/关闭/删除；Toast 普通、右侧面板重要；打开系统检查到期 |

### 14.4 仍需评审的实现细节与风险

| 项 | 风险/待确认 | 当前设计 |
|---|---|---|
| 旧归档基础状态 | 旧 4 置 status=0，仅用于基础状态，展示/统计以 is_archived 为准 | 如需显示“已归档+原状态”可在详情显示 legacy_status |
| 计划组回填/旧尝试 | 已有会话尝试映射 best-effort；正式库当前 0 会话 | V6_2 仅在 plan_set_id 为空时映射；QA 测试；正式库核对 |
| 并发/重复完成 | 两个请求同时完成同一计划组 | plan_set 行锁 + effective 只写一次 + 唯一尝试键；完成后再尝试不创建新记录/409 |
| 纠错一致性 | 修改 effective actual 后摘要/统计 | 锁 set/plan；version 乐观锁；update 摘要而非 insert；重算目标；不重复完成量 |
| 移除已完成组 | 完成组被移除后统计 | is_removed 仅移出当前计划；effective/历史/完成组数保留；remaining 排除 |
| 全部放弃状态 | 与跳过/归档区分 | status3 特殊展示；不计正常完成；不进完成率；不等于跳过 |
| 旧周期安排 | 兼容展示/误生成 | 旧周期只虚拟展示/只读/不可开始；不物化新安排/记录 |
| 旧体重无日期 | 趋势/目标 | date_known=0 不进趋势；历史标注；缓存优先有日期 |
| QA/V6 中断 | 多活跃/重复执行 | 10.7/10.8 检测、幂等、备份、核对；QA 隔离 |
| 全部组永久放弃 | 安排状态语义 | 全部放弃且无有效完成→部分完成/无有效计划；不计跳过；不重复开始 |
| 旧记录 sets 语义 | 旧 `sets/reps/weight` 可能为动作级/汇总级 | 仅记录数/有效日期/原始字段展示；不聚合 max/avg/sets 合计；不计算完整训练量 |
| `t_user.weight=NULL` | 前端资料/目标需处理空值 | 显示“未记录”；不伪造默认体重 |
| 9 条旧目标 | 分类前无自动进度 | 用户手动分类；不做猜测性映射 |
| 旧 3 条周期安排 | 具体日期兼容层 | 旧数据只读展开；新建走具体日期 |
| POI 依赖 | 体积/版本 | 仅后端；CSV 兜底；QA 验证导出 |
| 多会话测试数据 | 统计/安排状态 | 用 QA 新建数据验证，不依赖正式库 |

---

## 15. 对应测试用例设计

> 阶段三/六实施时按此矩阵落地；本阶段仅设计，不执行。

### 15.1 归档（A）

| 编号 | 用例 | 预期 |
|---|---|---|
| A1 | 旧 status=4 迁移 | is_archived=1、status=0、legacy_status=4、archived_time 保留；不计跳过 |
| A2 | 归档已完成安排 | status 仍=2；is_archived=1；统计/完成率排除；日历显示“已归档”灰色 |
| A3 | 归档未开始/部分完成 | 状态不变；默认列表/today 隐藏；日历 includeArchived 可见 |
| A4 | 归档有活跃会话 | 409；要求先结束/中断 |
| A5 | 取消归档 | is_archived=0；原状态恢复；统计重新纳入（按状态） |
| A6 | 归档不计跳过 | 跳过数不变；`status=4 AND is_archived=0` 才计跳过 |
| A7 | 归档不进入完成率 | 完成率分母/分子均排除归档 |
| A8 | 归档/取消归档状态恢复 | 取消归档后 is_archived=0；按会话重算状态；可见性恢复；不产生新安排/记录 |
| A9 | 归档目标有活动会话 | 409；活跃会话在别的安排时不影响本安排归档（按目标安排判断） |

### 15.2 多历史会话（B）

| 编号 | 用例 | 预期 |
|---|---|---|
| B1 | 首次开始安排 | 会话包含全部计划组；安排→进行中 |
| B2 | 中断后再次开始 | 新会话仅含剩余组；旧会话/组保留；安排仍部分完成→进行中 |
| B3 | 已完成部分后再次开始 | 新会话 planned=remaining；已完成组不重复生成 |
| B4 | 同一时刻第二个活跃会话 | 409；引导继续/结束 |
| B5 | 多会话完成后安排状态 | completedPlanSets≥effectivePlanned 且有 completed 会话→已完成 |
| B6 | 多会话统计去重 | 仅 effective set 计入完成量/统计；非有效尝试历史保留 |
| B7 | 中断不覆盖历史 | 旧会话状态/尝试不变；新会话独立 ID |
| B8 | 剩余为 0 再开始 | 409“剩余计划已完成” |
| B9 | 临时加练动作 | is_extra=1；plan_set_id=NULL；计入实际训练量，不计安排完成度 |
| B10 | 计划组稳定 ID | 跨会话/跨刷新同一 plan_set.id 不变；attempt 仍唯一 |
| B11 | 本次跳过 | 当前尝试 skipped=1；plan_set 仍待执行；后续会话重新加载 |
| B12 | 永久放弃 | plan_set.status=2；remaining 排除；后续会话不加载；不可恢复 |
| B13 | 重复尝试有效数据 | 首次 completed 成为 effective；后续尝试 409/历史保留，不重复计入 |
| B14 | 并发完成同一计划组 | 事务锁/唯一键；仅一次 effective，另一次回滚/409 |
| B15 | 自由训练/加练组 | plan_set_id=NULL；不进入 remaining/完成度；统计可选实际量 |
| B16 | 后续会话只加载剩余 | 已完成/已放弃组不生成新尝试；不重新生成已完成组 |

### 15.3 旧记录统计（C）

| 编号 | 用例 | 预期 |
|---|---|---|
| C1 | 新会话完整统计 | 次数/时长/组数/训练量/PR/肌群正确 |
| C2 | 旧记录基础统计 | 记录数/有效日期数/原始字段非空计数；不显示 max/avg、不显示假训练量/次数 |
| C3 | 新旧分开展示 | `newStats/legacyStats` 两区块；不混算 |
| C4 | 中断会话 | 不计正常完成次数/时长/频率；effective 实际组/训练量单列“含中断实际组”；历史可见；非 effective 尝试不计；不重复统计 |
| C5 | 旧记录导出 | 字段缺失留空；有来源标识；不补造 |
| C6 | 旧 plan_id 记录 | 只读；/record/list deprecated；不进入新统计 |

### 15.4 旧目标待分类（D）

| 编号 | 用例 | 预期 |
|---|---|---|
| D1 | 旧 goal_type=NULL | 列表显示；待分类标签；不隐藏 |
| D2 | 未分类自动进度 | 不参与任何类型计算；显示旧 target/current |
| D3 | 分类为体重 | 校验 start/target；分类后计算；保留 legacy_type |
| D4 | 分类为力量 | 必须 actionId；用已完成会话 completed 组最大重量 |
| D5 | 分类为频率 | 必须 target_sessions；按当前周 completed 会话 |
| D6 | 分类缺字段 | 400，明确字段 |
| D7 | 分类后历史值 | 原 target/current 不被覆盖（除 current 重算） |

### 15.5 体重删除与缓存（E）

| 编号 | 用例 | 预期 |
|---|---|---|
| E1 | 删除最新有日期记录且仍有有日期剩余 | user.weight=剩余最新有日期；趋势/目标更新 |
| E2 | 删除唯一有日期记录但存在迁移快照 | user.weight=迁移快照；dateKnown=false；不伪造日期；不进趋势 |
| E3 | 删除唯一记录且无迁移快照 | user.weight=NULL；页面“未记录”；目标无数据进度 |
| E4 | 删除非最新 | user.weight 不变 |
| E5 | Profile 改体重 | upsert 当天有日期记录；user.weight 同步 |
| E6 | 同日重复录入 | 更新同日记录，不产生重复历史 |
| E7 | 旧体重迁移 | 生成 date=NULL/date_known=0/source=1；不进趋势；历史标注“日期未知（迁移）” |
| E8 | 用户正式录入后 | 生成 date_known=1 记录；user.weight 优先取最新有日期记录 |

### 15.6 提醒（F）

| 编号 | 用例 | 预期 |
|---|---|---|
| F1 | 到期提醒 | due 返回；普通 Toast/重要右侧面板 |
| F2 | 展示一次 | 写 last_notified_at；不重复弹 |
| F3 | 完成/关闭 | status=1/2；不再出现在 due；幂等 |
| F4 | 删除提醒 | 逻辑删除；二次确认；不再出现 |
| F5 | 总开关关闭 | due 不返回 |
| F6 | 删除安排 | 关联提醒关闭/禁用，不误弹 |

### 15.7 状态/迁移/回归（G）

| 编号 | 用例 | 预期 |
|---|---|---|
| G1 | 安排旧状态映射 | 0→0、1→1、2→1、3→2、4→归档；legacy_status 保留 |
| G2 | 会话 paused 迁移 | status=3；paused=1；恢复逻辑 |
| G3 | V6 幂等 | 重复执行不重复字段/回填/映射 |
| G4 | 正式库只读 | 不写正式库；QA 验证 |
| G5 | 登录/隔离 | 401/404；跨用户不可见 |
| G6 | 页面/路由 | 旧路由重定向；无白屏；控制台无业务错误 |
| G7 | 开始训练入口 | 今日/日历/详情不跳动作库；无安排自由训练 |
| G8 | 导出 | Excel/CSV 中文正常；范围/权限校验；新旧来源分列 |
| G9 | QA 多活跃会话检测 | 查询 status IN (0,3) 按 user 分组；QA 测试数据隔离/清理；正式库应为 0 |
| G10 | 旧周期安排兼容 | 仅虚拟展示、不生成新安排/记录；不重复生成执行记录 |
| G11 | V6 中断后重跑 | 重复执行不重复迁移/回填；中断后按步骤继续 |
| G12 | 迁移前后数据核对 | 13 表行数、旧状态/legacy_status、归档标记、计划组数、旧 plan_id 一致 |
| G13 | 旧3映射硬约束 | legacy_status=3 → status=2；无 status=3；重复迁移不二次映射 |
| G14 | 旧2/旧4映射 | 旧2→1；旧4→status0+is_archived1；前后数量一致 |

---

### 15.8 计划组生命周期/纠错（H）

| 编号 | 用例 | 预期 |
|---|---|---|
| H1 | 全部计划组完成 | 安排 status=2；完成组数=total；放弃=0 |
| H2 | 部分完成+部分放弃，无剩余 | 安排 status=2；展示“已完成（放弃 N 组）”；完成组数/放弃组数正确 |
| H3 | 全部计划组放弃 | 安排特殊展示“全部计划组已放弃”；status=3 特殊；不计正常完成/完成次数/训练量 |
| H4 | 仍有待执行组 | 有活跃→进行中；否则部分完成；remaining 正确 |
| H5 | 永久放弃不计完成/训练量 | completedPlanSets 不含放弃；训练量仅 effective completed |
| H6 | 重复完成后再次 complete | 409；不创建新 attempt；effective 不变；统计不重复 |
| H7 | 纠错 effective actual | 更新 actual/corrected_at/version；摘要/统计重算；不新增完成量 |
| H8 | 纠错非 effective/已放弃 | 409/403；不改变有效数据 |
| H9 | 已执行计划组移除 | is_removed=1/removed_at；不物理删除；历史/effective 保留 |
| H10 | 未执行计划组移除 | remaining 排除；不计完成/放弃；无 attempt 可物理删除 |
| H11 | 新增计划组 | 生成新 ID，不复用已移除/放弃 ID；set_no=max+1 |
| H12 | 修改未执行计划参数 | planned 可改；已完成 actual 不被覆盖 |
| H13 | 编辑/开始并发 | 锁 schedule/plan_set；一方失败/串行；不产生重复尝试/脏 remaining |
| H14 | 安排编辑后 remaining/完成率 | 按 plan_set 重算；历史不变；放弃/移除单列 |
| H15 | 部分完成+部分移除无剩余 | status=2，展示“已完成（移除 N 组）”；完成组数/移除组数正确 |
| H16 | 完成后重复创建尝试 | 不生成新 attempt；直接 API 409；统计不变 |
| H17 | 全部计划组移除 | 特殊展示“全部计划组已移除”；不计正常完成/完成次数 |
| H18 | 全部永久放弃完成率 | completionRate=null，显示 --；不显示 100%/0%；原计划完成率 -- |
| H19 | 全部移除完成率 | completionRate=null，显示 --；不显示 100% |
| H20 | 无计划组完成率 | completionRate=null，显示 --；不显示 0% |
| H21 | 部分完成仍有剩余 | completionRate=completed/(completed+remaining)；正常计算，不按100% |
| H22 | 纠错一致性 | 单次训练量/动作历史/PR/力量目标/图表/总结全部重算；无新 set/record；无重复训练量 |
| H23 | 重复纠错/并发 | expectedVersion 冲突 409；仅一次生效；无重复汇总 |

## 16. 审核意见修订记录

> 第 1—8 行为第一轮修订；第 9—13 行为第二轮（跳过/永久放弃、计划组唯一性、旧记录字段、旧体重日期、QA/V6 检查）；第 14—16 行为第三轮（全部放弃状态、重复尝试/纠错、计划组生命周期）；第 17—19 行为第四轮（旧状态映射硬约束、纠错统计联动、完成率边界）。

| # | 修改位置 | 修改前 | 修改后 |
|---|---|---|---|
| 1 | 3.2/7/9.4/9.7/10/11.6/12 | 旧 4=已归档 → 新 4=已跳过；归档计入跳过风险 | 独立 `is_archived`；旧 4→status=0+归档；archive/unarchive API；日历灰色；统计/完成率/跳过数排除 |
| 2 | 2.1/2.3/3.2/3.3/3.4/9.5/10/11.5/12 | 一个安排至多一个主会话 | 允许同一安排多历史会话；同一时刻仅一个活跃；后续会话仅剩余组；状态/统计按全部会话聚合；中断不覆盖 |
| 3 | 2.3/7.1/9.6/9.13/12 | 旧记录不进入新统计主口径 | 分来源统计：新会话完整、旧简化记录基础字段；不补造、不混算、不伪装；导出分来源 |
| 4 | 5.1/5.2/5.4/9.6/10 | goal_type=NULL 隐藏/不参与 | 旧目标展示+待分类；保留原值/legacy_type；分类前不自动计算；新增 classify API |
| 5 | 6.1/9.6/10 | 删除最新后保留 user.weight 最后值 | user.weight 为可空缓存；删除最新→剩余最新；无剩余→NULL；非最新不变；目标重算 |
| 6 | 6.2/9.7/10 | 提醒仅 last_notified_at，未明确完成/关闭/删除 | 增加 status/handled_at；due/notified/complete/close/delete；Toast/右侧面板；一次性 |
| 7 | 15 | 无对应测试矩阵 | 新增归档/多会话/旧统计/目标分类/体重/提醒/迁移/回归用例 |
| 8 | 7/10 | V6 未含归档、is_extra、提醒状态 | V6 增加 `is_archived`、`session_action.is_extra`、`reminder.status/handled_at`；session 不建唯一约束 |
| 9 | 2.5/3.2/3.3/9.5/9.14/10/12 | 跳过/永久放弃混用 skipped；remaining=planned-completed | 新增 `t_training_plan_set`；本次跳只 skipped，永久放弃 plan_set.status=2；API 分离；remaining 基于 pending plan_set |
| 10 | 7/10/9.14 | 计划组无稳定 ID；重复尝试无唯一性 | plan_set 唯一(item,set_no)；set_record 唯一(plan_set,attempt_no)；effective 指针首完成锁定；事务/行锁 |
| 11 | 7.1/9.6/12/15.3 | 旧记录计算 max/avg/sets 合计 | 旧记录仅记录数/有效日期/原始字段展示；不聚合未确认字段；不补造 |
| 12 | 6.1/10/15.5 | 旧体重用保存时间伪造日期 | date=NULL/date_known=0/source=1；不进趋势；正式录入生成正常记录；user.weight 优先有日期 |
| 13 | 10.7/10.8/15.7 | 未覆盖活动会话检测/旧周期/V6中断 | QA 检测 SQL/隔离；旧周期虚拟只读；V6 幂等/中断恢复/前后核对 |
| 14 | 2.5/3.2/12/15.8 | 全部放弃/部分放弃完成状态不明确 | 明确全部完成/部分完成+放弃/全部放弃/全部移除四种展示；全部放弃不计正常完成；放弃/完成组数展示 |
| 15 | 2.5/9.5/9.14/10/12/15.8 | 重复尝试“保留历史”与“409”歧义；无纠错 | 完成后不创建新尝试/409；历史遗留非 effective 仅展示；新增 actual 纠错/version/corrected_at；重算摘要不重复 |
| 16 | 2.5/7.2/9.14/10/15.8 | 计划组移除/新增/编辑并发规则不完整 | is_removed/removed_at；已执行不物理删除；新组新 ID；未执行可改；锁/事务/version；remaining/完成率重算 |
| 17 | 3.2/10.4/10.6/15.7 | 旧3可能被误映射为新3/全部放弃 | 硬规则旧3→新2；新旧暂停→1；旧4→归档；核对 SQL/数量/幂等 |
| 18 | 9.15/12/15.8 | 纠错后统计未明确联动 | 纠错同步单次量/动作历史/PR/力量目标/图表/总结；UPDATE 不 INSERT；不重复 |
| 19 | 12.2.1/9.4/15.8 | 完成率边界不清 | 全部放弃/全部移除/无计划组 `--`；部分无剩余展示放弃组数+原计划完成率；部分剩余正常计算 |

**本次修订仍只修改设计文档**：未改业务代码，未执行数据库迁移，未写正式库。

---

## 17. 设计结论

- 四大模块与页面结构已明确；旧路由全部可重定向，不白屏。
- 核心业务关系、五态/四态状态机、多历史会话、自动重算规则、统计口径已定义。
- 归档为独立生命周期，不是跳过；旧归档不污染完成率/跳过数。
- 今日/日历/悬浮栏统一数据源，避免三套状态。
- 三类目标公式、旧目标待分类、体重历史、提醒、导出、V6 迁移均有可执行方案。
- 13 张旧表保留/扩展明确；旧 plan_id/记录只读兼容；新旧记录分来源统计；不删除历史。
- 7 个遗留问题均有对应修复页面/接口。
- 对应测试矩阵已补充（归档/多会话/旧统计/目标分类/体重/提醒/迁移/回归）。

**本阶段仅设计，未修改代码、未执行迁移、未写正式库。等待最终审核后进入阶段三（后端改造）。**
