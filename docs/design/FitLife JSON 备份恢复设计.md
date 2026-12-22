# FitLife JSON 备份恢复设计

## 文档元信息

| 项目 | 内容 |
|---|---|
| 文档编号 | FIT-DESIGN-BACKUP-001 |
| 文档名称 | FitLife JSON 备份恢复设计 |
| 文档版本 | V1.0（总体设计稿） |
| 编制日期 | 2026-11-11 |
| 项目 | FitLife 个人健身管理系统（本科毕业设计） |
| 当前阶段 | 总体设计（阶段 10 实现前置设计） |
| 文档状态 | 设计稿，待评审；**本阶段不修改业务代码、不执行数据库迁移、不导入/导出真实数据** |
| 上游依据 | 《FitLife 需求规格说明书》FR-BACKUP、《FitLife 需求决策台账》C-14/C-16、I-05/I-06、S-16、A-08、Q-07；`docs/12-数据库迁移执行报告.md`、`docs/13-接口测试验证报告.md`；现有 `t_training_schedule`、`t_training_schedule_item`、`t_training_record` 结构 |
| 技术约束 | Java 17、Spring Boot 2.7.18、MyBatis-Plus 3.5.5、MySQL 5.6.21、统一 `Result<T>`、JWT 裸 token、按 `user_id` 隔离 |
| 适用范围 | 个人模板、安排、训练日/动作参数、配置的导出与导入；会话/组/记录/PR 为设计建议，阶段 10 冻结 |

> 标记说明：“**设计建议**”为默认方案，尚未逐条确认；“**待阶段 10 冻结**”表示实现前必须拍板并在阶段报告记录；“现状”来自代码与数据库文档核查。

---

## 1. 目标与范围

### 1.1 目标

1. **数据可迁移**：用户可将个人训练模板、训练安排及参数、配置导出为单个 JSON 文件，并在同一账号或另一账号中恢复为**新数据**。
2. **绝不覆盖**：导入只做 `INSERT`，不更新/删除现有模板、安排、记录；同名自动重命名。
3. **关联可重建**：模板→模板动作、安排→安排动作、会话→会话动作→逐组、记录→安排/会话的引用，通过旧 ID→新 ID 映射重建。
4. **失败可回滚**：导入在单事务内完成；任一校验或写入失败整体回滚，不留下半套数据。
5. **安全可控**：限制文件大小与结构复杂度，仅接受 JSON，仅能导入到当前登录账号。
6. **兼容历史**：不触碰 `t_training_plan`、`t_plan_action`、`t_training_record` 的旧字段与 8 条历史记录；旧 `plan_id` 不强行恢复。

### 1.2 范围

**在范围内（V1）：**

- 个人训练模板（`template_type=2`，仅本人）。
- 模板动作明细（训练日、顺序、计划组/次/重量、休息、组合类型等）。
- 训练安排（含周期、频率、状态、来源模板）。
- 安排动作明细（训练日、顺序、计划参数）。
- 配置（重量单位、默认休息、目标、频率、时区等，导入默认不覆盖）。
- 导出/导入接口、校验、ID 重映射、冲突处理、事务、日志。
- 可选扩展：训练会话、会话动作、逐组记录、聚合训练记录、PR（**待阶段 10 冻结**）。

**不在范围内：**

- 账号、密码、JWT、手机号、邮箱、头像等身份数据。
- 系统预设模板（`template_type=1` / `user_id=NULL`，兼容历史 `0`）的导出与覆盖。
- 旧计划层 `t_training_plan` / `t_plan_action` 的导出与恢复。
- AI 报告正文与快照（体积大、隐私敏感；V1 不导出，元数据可选扩展）。
- 数据库物理备份、整库 dump、跨库迁移、定时自动备份。
- 图片/视频等二进制资源（只保留动作名称与分类，不导出媒体文件）。

### 1.3 设计原则

| 原则 | 落地 |
|---|---|
| 只增不改 | 导入过程不存在 `UPDATE` 现有业务行；仅 `INSERT` 新行与写日志 |
| 先校验后写入 | 解析、版本、字段、引用、权限全部通过后才开启事务 |
| 父先子后 | 按模板→模板动作→安排→安排动作→会话→会话动作→组→记录的固定顺序插入 |
| 映射不猜 | 动作按“ID 可见→同名可解析→新建私有动作”策略，歧义即报错 |
| 单事务 | V1 单事务；数据量超限直接拒绝，避免长事务与补偿复杂度 |
| 日志独立 | 导入日志用独立事务写入，失败也能留痕 |

---

## 2. 现状约束与兼容基线

### 2.1 已确认事实

| 事实 | 依据 |
|---|---|
| 现有表：`t_user`、`t_training_action`、`t_training_plan`、`t_plan_action`、`t_training_record`、`t_goal`、`t_training_schedule`、`t_training_schedule_item` | `database/schema_final.sql`、docs/12 |
| `t_training_record` 已含 `plan_id`（可空）、`plan_action_id`、`schedule_id`、`schedule_item_id` 及索引 | docs/12、docs/13、实体类 |
| `t_training_schedule_item` 现有字段：`schedule_id`、`action_id`、`training_day`、`planned_sets`、`planned_reps`、`planned_weight`、`sort_order` | docs/12 |
| 数据库无外键，一致性由应用维护 | 决策台账 I-09 |
| MyBatis-Plus 逻辑删除字段为 `deleted`（0/1） | `application.yml` |
| 用户数据按 `user_id` 隔离，`userId` 仅来自 JWT | 决策台账 I-03、C-26 |
| 系统模板当前为后端硬编码 3 套，模板持久化表尚未创建 | 决策台账 I-07；`TrainingTemplateController` |
| 会话/逐组/PR 缓存表当前不存在（仅设计） | 决策台账 S-08/S-09/S-14 |
| MySQL 5.6.21：无 JSON 列、无窗口函数、ALTER 不支持 `IF NOT EXISTS` | 需求规格与决策台账 S-17 |

### 2.2 对备份设计的影响

1. 模板表尚未落地：V1 导出时若模板持久化未实现，`templates` 与 `templateItems` 输出空数组，导入端必须接受空数组；**不得**从硬编码模板伪造个人模板。
2. 会话/逐组未落地：`sessions`、`sessionActions`、`setRecords` 输出空数组；`records` 仍可导出 `t_training_record` 的真实数据。
3. 旧计划不导出：`t_training_record.plan_id` 只作为追溯字段放入 JSON，导入不恢复，避免悬挂引用与旧计划冲突。
4. 无外键：引用完整性必须在应用层校验，不能依赖数据库报错。
5. JSON 存 `LONGTEXT`（备份日志的统计 JSON 用 `TEXT` 即可），解析在 Java 侧完成。

---

## 3. JSON 文件结构定义

### 3.1 顶层结构

```json
{
  "backupVersion": "1.0",
  "exportTime": "2026-11-11T10:30:00+08:00",
  "applicationVersion": "1.0.0",
  "userData": { },
  "templates": [],
  "templateItems": [],
  "schedules": [],
  "scheduleItems": [],
  "sessions": [],
  "sessionActions": [],
  "setRecords": [],
  "records": [],
  "configurations": { }
}
```

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `backupVersion` | string | 是 | 备份格式版本，当前 `"1.0"`；采用 `主版本.次版本` |
| `exportTime` | string | 是 | ISO-8601 带时区，导出时刻 |
| `applicationVersion` | string | 是 | 后端应用版本（如 `1.0.0`），用于排查兼容性 |
| `userData` | object | 是 | 用户训练背景信息，**仅展示/校验，导入不覆盖账号资料** |
| `templates` | array | 是 | 个人模板；无数据时为 `[]` |
| `templateItems` | array | 是 | 模板动作明细 |
| `schedules` | array | 是 | 训练安排；含历史/归档安排（逻辑删除除外） |
| `scheduleItems` | array | 是 | 安排动作明细 |
| `sessions` | array | 是 | 训练会话（待阶段 10 冻结；未实现时为空数组） |
| `sessionActions` | array | 是 | 会话内动作（同上） |
| `setRecords` | array | 是 | 逐组记录（同上） |
| `records` | array | 是 | 训练记录（聚合/会话汇总/自由训练） |
| `configurations` | object | 是 | 训练相关配置，导入默认不覆盖现有值 |

**命名约定：**

- 集合名使用复数小驼峰；字段名小驼峰，与 Java DTO 对齐。
- ID 使用 JSON number（源自 MySQL BIGINT），导入后不保留旧值。
- 日期：`yyyy-MM-dd`；日期时间：`yyyy-MM-dd HH:mm:ss`（与现有前端/接口习惯一致）；`exportTime` 用 ISO-8601。
- 重量单位统一 kg，字段名带 `Kg` 或明确 `weight` 单位为 kg；不混用磅。
- 缺失值用 `null`，不用空字符串或 0 冒充；数值禁止 `NaN`/`Infinity`。

### 3.2 完整示例

```json
{
  "backupVersion": "1.0",
  "exportTime": "2026-11-11T10:30:00+08:00",
  "applicationVersion": "1.0.0",
  "userData": {
    "gender": "male",
    "age": 28,
    "heightCm": 178.0,
    "weightKg": 76.5,
    "trainingGoal": "muscle_gain",
    "experienceLevel": "intermediate"
  },
  "templates": [
    {
      "id": 101,
      "name": "我的四分化",
      "description": "胸背腿肩四分化，适合每周四练。",
      "trainingGoal": "muscle_gain",
      "experienceLevel": "intermediate",
      "equipment": "gym",
      "weeklyFrequency": 4,
      "difficulty": "moderate",
      "difficultyReason": "每周四练，单次约 60 分钟。",
      "templateType": 2,
      "source": "personal",
      "createTime": "2026-09-20 21:10:00"
    }
  ],
  "templateItems": [
    {
      "id": 1001,
      "templateId": 101,
      "actionId": 11,
      "actionName": "杠铃卧推",
      "trainingDay": 1,
      "sortOrder": 1,
      "plannedSets": 4,
      "plannedReps": 8,
      "plannedWeight": 70.0,
      "restSeconds": 120,
      "comboType": 0,
      "comboGroupId": null,
      "note": null
    },
    {
      "id": 1002,
      "templateId": 101,
      "actionId": 12,
      "actionName": "坐姿划船",
      "trainingDay": 2,
      "sortOrder": 1,
      "plannedSets": 4,
      "plannedReps": 10,
      "plannedWeight": 55.0,
      "restSeconds": 90,
      "comboType": 0,
      "comboGroupId": null,
      "note": null
    }
  ],
  "schedules": [
    {
      "id": 201,
      "scheduleName": "秋季增肌 4 周",
      "description": "国庆后开始，每周四练。",
      "trainingGoal": "muscle_gain",
      "startDate": "2026-10-14",
      "endDate": "2026-11-10",
      "periodWeeks": 4,
      "weeklyFrequency": 4,
      "status": 3,
      "isPrimary": 1,
      "sourceTemplateId": 101,
      "earlyEnd": 0,
      "earlyEndTime": null,
      "archivedTime": null,
      "createTime": "2026-10-13 20:00:00"
    }
  ],
  "scheduleItems": [
    {
      "id": 2001,
      "scheduleId": 201,
      "actionId": 11,
      "actionName": "杠铃卧推",
      "trainingDay": 1,
      "sortOrder": 1,
      "plannedSets": 4,
      "plannedReps": 8,
      "plannedWeight": 70.0,
      "restSeconds": 120,
      "comboType": 0,
      "comboGroupId": null
    },
    {
      "id": 2002,
      "scheduleId": 201,
      "actionId": 12,
      "actionName": "坐姿划船",
      "trainingDay": 3,
      "sortOrder": 1,
      "plannedSets": 4,
      "plannedReps": 10,
      "plannedWeight": 55.0,
      "restSeconds": 90,
      "comboType": 0,
      "comboGroupId": null
    }
  ],
  "sessions": [
    {
      "id": 301,
      "scheduleId": 201,
      "startTime": "2026-10-14 19:02:00",
      "endTime": "2026-10-14 20:05:00",
      "durationSeconds": 3780,
      "status": 2,
      "note": null,
      "sourceType": 1
    }
  ],
  "sessionActions": [
    {
      "id": 401,
      "sessionId": 301,
      "actionId": 11,
      "actionName": "杠铃卧推",
      "sortOrder": 1
    }
  ],
  "setRecords": [
    {
      "id": 501,
      "sessionId": 301,
      "sessionActionId": 401,
      "actionId": 11,
      "setIndex": 1,
      "plannedWeight": 70.0,
      "plannedReps": 8,
      "actualWeight": 70.0,
      "actualReps": 8,
      "weightType": 3,
      "completed": 1,
      "completedTime": "2026-10-14 19:18:00",
      "restSeconds": 120,
      "note": null
    }
  ],
  "records": [
    {
      "id": 601,
      "actionId": 11,
      "actionName": "杠铃卧推",
      "recordDate": "2026-10-14 20:05:00",
      "sets": 4,
      "reps": 8,
      "weight": 70.0,
      "scheduleId": 201,
      "scheduleItemId": 2001,
      "sessionId": 301,
      "sourceType": 1,
      "legacyPlanId": null,
      "legacyPlanActionId": null,
      "note": null
    }
  ],
  "configurations": {
    "weightUnit": "kg",
    "defaultRestSeconds": 90,
    "weeklyFrequency": 4,
    "trainingGoal": "muscle_gain",
    "timezone": "Asia/Shanghai",
    "exportScope": [
      "templates",
      "schedules",
      "sessions",
      "sets",
      "records",
      "configurations"
    ],
    "includeHistory": true
  }
}
```

### 3.3 可选扩展（待阶段 10 冻结）

| 可选集合 | 说明 | 默认 |
|---|---|---|
| `personalRecords[]` | PR 缓存（动作、PR 类型、值、达成时间、来源组） | V1 不导出；PR 由记录重新计算 |
| `aiReportMeta[]` | AI 报告元数据（不含正文/快照） | V1 不导出，遵循 Q-07 |
| `actions[]` | 用户私有动作定义（名称、肌群、器械、类型） | V1 不单独导出；动作通过名称/ID 解析，缺失时按 §7.3 处理 |

> 导入端对未知顶层字段**忽略**，保证未来新增字段的向后兼容；但 `backupVersion` 主版本不兼容时拒绝（§6.3）。

---

## 4. 字段级说明

### 4.1 `userData`（仅展示，导入不覆盖）

| 字段 | 类型 | 必填 | 说明/关联 |
|---|---|---|---|
| `gender` | string/null | 否 | `male` / `female` / `other` / `unknown` |
| `age` | integer/null | 否 | 0～120 |
| `heightCm` | number/null | 否 | 50～260，1 位小数 |
| `weightKg` | number/null | 否 | 20～400，1 位小数 |
| `trainingGoal` | string/null | 否 | 训练目标枚举 |
| `experienceLevel` | string/null | 否 | `beginner` / `intermediate` / `advanced` |

设计建议：`userData` 只用于导入预览与“资料为空时是否补齐”的可选提示；**默认不写 `t_user`**，避免跨账号导入覆盖身体资料与身份信息。

### 4.2 `templates`

| 字段 | 类型 | 必填 | 说明/关联 |
|---|---|---|---|
| `id` | number | 是 | 导出时旧 ID，导入后重映射 |
| `name` | string | 是 | 1～100 字符；导入时按 §8 去重 |
| `description` | string/null | 否 | ≤500 字符 |
| `trainingGoal` | string/null | 否 | 目标枚举 |
| `experienceLevel` | string/null | 否 | 经验枚举 |
| `equipment` | string/null | 否 | `gym` / `home` / `bodyweight` / `mixed` |
| `weeklyFrequency` | integer/null | 否 | 1～7 |
| `difficulty` | string/null | 否 | `easy` / `moderate` / `hard` |
| `difficultyReason` | string/null | 否 | ≤255 |
| `templateType` | integer | 是 | 必须为 `2`（个人）；`1` 系统模板拒绝导入 |
| `source` | string/null | 否 | `personal` / `copied_from_system` 等 |
| `createTime` | string/null | 否 | 仅记录，导入可重新生成或保留原时间（设计建议：保留原时间用于展示） |

### 4.3 `templateItems`

| 字段 | 类型 | 必填 | 说明/关联 |
|---|---|---|---|
| `id` | number | 是 | 旧 ID |
| `templateId` | number | 是 | 必须存在于本文件 `templates[].id` |
| `actionId` | number | 是 | 旧动作 ID，仅作解析参考 |
| `actionName` | string | 是 | 动作名称，用于解析/新建；≤100 |
| `trainingDay` | integer | 是 | 1～7（1=周一） |
| `sortOrder` | integer | 是 | ≥0；同模板同训练日建议唯一 |
| `plannedSets` | integer | 是 | 1～20 |
| `plannedReps` | integer | 是 | 1～100 |
| `plannedWeight` | number | 否 | 0～999.99，kg |
| `restSeconds` | integer | 否 | 0～600 |
| `comboType` | integer | 否 | 0 普通 / 1 超级组 / 2 递减组 / 3 循环（S-07，设计建议） |
| `comboGroupId` | integer/null | 否 | 同模板内组合分组标识，导入后重映射为本地分组号 |
| `note` | string/null | 否 | ≤255；导入不参与 AI，仅展示 |

### 4.4 `schedules`

| 字段 | 类型 | 必填 | 说明/关联 |
|---|---|---|---|
| `id` | number | 是 | 旧 ID |
| `scheduleName` | string | 是 | 1～100；导入去重 |
| `description` | string/null | 否 | ≤500 |
| `trainingGoal` | string/null | 否 | 目标枚举 |
| `startDate` | string | 是 | `yyyy-MM-dd` |
| `endDate` | string | 是 | ≥ `startDate` |
| `periodWeeks` | integer | 是 | 1～4（C-17）；若与日期跨度不符以字段为准并校验范围 |
| `weeklyFrequency` | integer | 是 | 1～7 |
| `status` | integer | 是 | 0 草稿 / 1 进行中 / 2 暂停 / 3 已完成 / 4 已归档（S-04） |
| `isPrimary` | integer | 否 | 0/1；导入统一置 0（设计建议，避免多主安排） |
| `sourceTemplateId` | number/null | 否 | 必须存在于本文件 `templates[].id`，或 null |
| `earlyEnd` | integer | 否 | 0/1；导入重置为 0 |
| `earlyEndTime` | string/null | 否 | 导入置 null |
| `archivedTime` | string/null | 否 | 导入置 null |
| `createTime` | string/null | 否 | 保留原时间用于展示 |

### 4.5 `scheduleItems`

| 字段 | 类型 | 必填 | 说明/关联 |
|---|---|---|---|
| `id` | number | 是 | 旧 ID |
| `scheduleId` | number | 是 | 必须存在于本文件 `schedules[].id` |
| `actionId` | number | 是 | 旧动作 ID |
| `actionName` | string | 是 | 动作名称 |
| `trainingDay` | integer | 是 | 1～7 |
| `sortOrder` | integer | 是 | ≥0 |
| `plannedSets` | integer | 是 | 1～20 |
| `plannedReps` | integer | 是 | 1～100 |
| `plannedWeight` | number | 否 | 0～999.99 |
| `restSeconds` | integer | 否 | 0～600 |
| `comboType` | integer | 否 | 0～3 |
| `comboGroupId` | integer/null | 否 | 组合分组 |

### 4.6 `sessions`（待阶段 10 冻结）

| 字段 | 类型 | 必填 | 说明/关联 |
|---|---|---|---|
| `id` | number | 是 | 旧 ID |
| `scheduleId` | number/null | 否 | 必须存在于本文件 `schedules[].id`，或 null（自由训练） |
| `startTime` | string | 是 | `yyyy-MM-dd HH:mm:ss` |
| `endTime` | string/null | 否 | ≥ startTime |
| `durationSeconds` | integer | 否 | ≥0；与起止时间一致性校验（允许 ±60s） |
| `status` | integer | 是 | 1 进行中 / 2 已完成 / 3 已中断（枚举待冻结） |
| `note` | string/null | 否 | 导入保留，不进入 AI |
| `sourceType` | integer | 否 | 1 会话汇总 / 2 自由训练；默认 1 |

### 4.7 `sessionActions`（待阶段 10 冻结）

| 字段 | 类型 | 必填 | 说明/关联 |
|---|---|---|---|
| `id` | number | 是 | 旧 ID |
| `sessionId` | number | 是 | 必须存在于本文件 `sessions[].id` |
| `actionId` | number | 是 | 旧动作 ID |
| `actionName` | string | 是 | 动作名称 |
| `sortOrder` | integer | 是 | ≥0 |

### 4.8 `setRecords`（待阶段 10 冻结）

| 字段 | 类型 | 必填 | 说明/关联 |
|---|---|---|---|
| `id` | number | 是 | 旧 ID |
| `sessionId` | number | 是 | 必须存在 |
| `sessionActionId` | number | 是 | 必须存在且属于该 session |
| `actionId` | number | 是 | 与 sessionAction 的 action 一致 |
| `setIndex` | integer | 是 | 1～50，同 sessionAction 内唯一 |
| `plannedWeight` | number/null | 否 | 0～999.99 |
| `plannedReps` | integer/null | 否 | 0～100 |
| `actualWeight` | number/null | 否 | 0～999.99 |
| `actualReps` | integer/null | 否 | 0～100 |
| `weightType` | integer | 否 | 0 普通 / 1 单侧哑铃 / 2 双侧哑铃 / 3 杠铃 / 4 自重（S-12，待冻结） |
| `completed` | integer | 是 | 0/1；与有效组判定 S-13 一致 |
| `completedTime` | string/null | 否 | 完成时间 |
| `restSeconds` | integer/null | 否 | 0～600 |
| `note` | string/null | 否 | ≤255 |

### 4.9 `records`

| 字段 | 类型 | 必填 | 说明/关联 |
|---|---|---|---|
| `id` | number | 是 | 旧 ID |
| `actionId` | number | 是 | 旧动作 ID |
| `actionName` | string | 是 | 动作名称，用于解析与展示 |
| `recordDate` | string | 是 | `yyyy-MM-dd HH:mm:ss` |
| `sets` | integer/null | 否 | 1～100 |
| `reps` | integer/null | 否 | 1～1000 |
| `weight` | number/null | 否 | 0～999.99 |
| `scheduleId` | number/null | 否 | 文件内安排 ID 或 null |
| `scheduleItemId` | number/null | 否 | 文件内安排明细 ID 或 null |
| `sessionId` | number/null | 否 | 文件内会话 ID 或 null |
| `sourceType` | integer | 是 | 0 聚合旧记录 / 1 会话汇总 / 2 自由训练（S-10） |
| `legacyPlanId` | number/null | 否 | 原 `t_training_record.plan_id`，仅追溯，导入不写库 |
| `legacyPlanActionId` | number/null | 否 | 原 `plan_action_id`，同上 |
| `note` | string/null | 否 | ≤1000 |

### 4.10 `configurations`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `weightUnit` | string | 是 | `kg`（V1 仅支持 kg；其他值拒绝） |
| `defaultRestSeconds` | integer | 否 | 0～600 |
| `weeklyFrequency` | integer | 否 | 1～7 |
| `trainingGoal` | string/null | 否 | 目标枚举 |
| `timezone` | string | 否 | 默认 `Asia/Shanghai` |
| `exportScope` | string[] | 是 | 本次导出包含的集合，便于导入端提示 |
| `includeHistory` | boolean | 否 | 是否包含历史会话/记录 |

---

## 5. 导出流程

### 5.1 接口（设计建议）

| 方法 | 路径 | 说明 |
|---|---|---|
| GET | `/api/backup/export` | 导出当前用户数据，返回 JSON 文件下载 |
| GET | `/api/backup/logs` | 查看本人导出/导入日志（可选） |

导出响应：

- `Content-Type: application/json; charset=UTF-8`
- `Content-Disposition: attachment; filename="fitlife-backup-20261111-103000.json"`
- 响应体为 §3.2 的 JSON（UTF-8，不压缩，便于用户查看）。

**设计说明**：导出为文件下载，属于 `Result<T>` 的合理例外（二进制/附件无法包在 JSON 中）。若需保持统一响应，可另加 `GET /api/backup/export/preview` 返回 `Result<BackupFile>`（内容放入 `data`），但**大数据量不推荐**。该例外需在接口文档注明。

### 5.2 流程

```text
1. 鉴权：LoginInterceptor 解析 JWT → currentUserId
2. 收集数据（全部带 user_id 条件）：
   a. t_user：仅取性别/年龄/身高/体重/目标（用于 userData，不取 username/phone/email/avatar）
   b. t_training_template：user_id=当前用户 AND template_type=2 AND deleted=0
   c. t_training_template_item：template_id IN (b)，deleted=0
   d. t_training_schedule：user_id=当前用户 AND deleted=0（含草稿/进行中/暂停/完成/归档）
   e. t_training_schedule_item：schedule_id IN (d)（若有逻辑删除字段则 deleted=0）
   f. t_training_session/session_action/set_record：user_id=当前用户 AND deleted=0（未实现则跳过）
   g. t_training_record：user_id=当前用户 AND deleted=0（含 source_type=0 的历史聚合记录）
   h. 配置：从用户扩展字段/配置表读取；无则给默认值
3. 按用户过滤复核：所有集合的归属字段必须等于 currentUserId，否则剔除并告警
4. 组装：按固定顺序生成对象；ID 保持数据库原值（仅文件内引用）
5. 脱敏/去身份：
   - 不写 username/password/phone/email/avatar/nickname
   - 不写 user_id、JWT、IP、设备信息
   - 自由文本（描述/备注）按原样导出（属于用户自己的数据），但不进入 AI
6. 序列化：Jackson，UTF-8，缩进 2 空格；日期格式化；数值保留 1～2 位小数
7. 生成文件名：fitlife-backup-{yyyyMMdd-HHmmss}.json（不含用户名）
8. （可选）写 t_data_backup_log：operation_type=1，结果、条数、文件大小、耗时
9. 返回文件流；不落地服务器临时文件（内存组装，受大小限制）
```

### 5.3 过滤与排序规则

| 集合 | 过滤 | 排序 |
|---|---|---|
| 模板 | `user_id=当前`、`template_type=2`、`deleted=0` | `id ASC` |
| 模板动作 | 属于导出模板 | `template_id, training_day, sort_order, id` |
| 安排 | `user_id=当前`、`deleted=0` | `start_date DESC, id ASC` |
| 安排动作 | 属于导出安排 | `schedule_id, training_day, sort_order, id` |
| 会话 | `user_id=当前`、`deleted=0`；`includeHistory=false` 时仅最近 90 天 | `start_time ASC` |
| 逐组 | 属于导出会话 | `session_id, set_index ASC` |
| 记录 | `user_id=当前`、`deleted=0`；`includeHistory=false` 时仅最近 90 天 | `record_date ASC` |

**排除项**：

- 逻辑删除的数据（`deleted=1`）不导出；如需“回收站备份”另立需求。
- 系统模板（`template_type=1` 或 `user_id=NULL`，兼容历史 `0`）不导出。
- 旧计划 `t_training_plan` / `t_plan_action` 不导出。
- AI 报告正文/快照不导出（V1）。

### 5.4 导出完整性校验

导出前执行：

1. 统计各集合条数，若超过导出上限（模板 200、安排 200、明细 5000、会话 5000、组 50000、记录 50000）→ 返回 `41311`，提示缩小范围或分批导出（设计建议：V1 直接拒绝，避免超大文件）。
2. 校验引用：每个模板动作的 `templateId` 在模板集合中；每个安排动作的 `scheduleId` 在安排集合中；记录引用的安排/会话在集合中（若不存在则置 null 并记录警告）。
3. 校验完成后序列化；序列化后计算 SHA-256，用于日志与重复导入判断（可选）。

---

## 6. 导入流程

### 6.1 接口（设计建议）

| 方法 | 路径 | 请求 | 响应 |
|---|---|---|---|
| POST | `/api/backup/import` | `multipart/form-data`，字段名 `file` | `Result<ImportResult>` |

要求：

- 仅接受 `.json` 文件或 `Content-Type: application/json` / `application/octet-stream`；multipart 由 Spring 解析。
- 文件大小 ≤ 5MB；需在 `application.yml` 增加 `spring.servlet.multipart.max-file-size: 5MB`、`max-request-size: 6MB`（**阶段 10 新增，本阶段不修改**）。
- 导入目标用户**只能是当前登录用户**；忽略文件中的任何用户 ID。
- 不使用服务器临时目录保存上传文件；以流/字节数组解析。

### 6.2 流程

```text
1. 鉴权 → currentUserId
2. 文件基础校验：非空、≤5MB、扩展名/内容类型、UTF-8（去 BOM）
3. 重复提交检查：SHA-256 + user_id，60 秒内相同文件 → 40910
4. JSON 解析：
   - 仅接受 JSON 对象（非数组/标量）
   - 嵌套深度 ≤20，字段数上限保护
   - 解析失败 → 40010
5. 版本校验：
   - backupVersion 必填，格式 x.y；主版本必须为 1，次版本 ≤ 当前支持
   - 不兼容 → 42210
6. 结构校验：
   - 必填顶层字段齐全（§3.1）
   - 集合类型必须为数组；configurations 必须为对象
   - 单集合条数上限、总条数上限
7. 字段级校验：
   - 必填、类型、长度、枚举、数值范围、日期格式
   - 集合内 ID 唯一；禁止负数/0 ID
8. 引用完整性校验（内存图）：
   - templateItems.templateId ∈ templates.id
   - scheduleItems.scheduleId ∈ schedules.id
   - schedules.sourceTemplateId ∈ templates.id 或 null
   - sessions.scheduleId ∈ schedules.id 或 null
   - sessionActions.sessionId ∈ sessions.id
   - setRecords.sessionId/sessionActionId ∈ 对应集合，且 action 一致
   - records.scheduleId/scheduleItemId/sessionId ∈ 对应集合或 null
   - 任一断裂 → 42212，返回具体位置（集合+旧ID+字段）
9. 动作解析（只读查询）：
   - 旧 actionId 对当前用户可见（本人或公共）→ 复用
   - 否则按 actionName 精确匹配本人/公共动作 → 复用
   - 仍无 → 标记“待新建私有动作”（事务内插入）
   - 同名多义 → 42212（要求用户先整理动作库）
10. 名称预去重：查询当前用户现有模板名/安排名，计算新名称（§8）
11. 开启事务（单事务）：
    a. 新建缺失的私有动作（如需）
    b. 插入 templates → 获取新 ID，记录映射
    c. 插入 templateItems（templateId 用新 ID；comboGroupId 重映射）
    d. 插入 schedules（sourceTemplateId 用新 ID 或 null；status 规范化）
    e. 插入 scheduleItems
    f. 插入 sessions / sessionActions / setRecords（若启用）
    g. 插入 records（plan_id/plan_action_id 置 null；schedule/session 用新 ID）
    h. 可选配置补齐（默认不做）
    i. 提交
12. 失败：回滚全部插入；独立事务写失败日志
13. 成功：独立事务写成功日志；返回 ImportResult
```

### 6.3 版本兼容策略

| 文件版本 | 当前支持 | 处理 |
|---|---|---|
| `1.0` | 是 | 正常导入 |
| `1.x`（x>0） | 视情况 | 若仅新增可选字段，忽略未知字段后导入；否则拒绝 |
| `0.x` | 否 | `42210`，提示“备份版本过旧，请使用新版导出” |
| `2.x` 及以上 | 否 | `42210`，提示升级系统 |
| 缺失/非法 | 否 | `42210` |

原则：**主版本不兼容即拒绝**；次版本向后兼容，未知字段忽略，缺失的可选集合按空数组处理；必填集合缺失仍拒绝。

### 6.4 校验清单

| 层级 | 检查项 | 失败码 |
|---|---|---|
| 文件 | 空文件、非 JSON、非对象、编码错误 | 40010 |
| 文件 | 超过 5MB | 41310 |
| 文件 | 集合/总条数超限 | 41311 |
| 版本 | 缺失、格式错、主版本不支持 | 42210 |
| 结构 | 必填顶层字段缺失、类型错误 | 42211 |
| 字段 | 必填缺失、长度/范围/枚举/日期错误 | 42211 |
| 引用 | 父记录不存在、动作不一致、循环/自引用 | 42212 |
| 动作 | 同名多义、无法解析且不允许新建 | 42212 |
| 安全 | 重复文件、越权用户字段 | 40910 / 40301 |
| 事务 | DB 异常、超时、唯一键冲突 | 50010（已回滚） |

---

## 7. ID 重映射策略

### 7.1 映射表结构

导入过程在内存维护：

```java
Map<String, Long> idMap = new HashMap<>();
// key 形如 "templates:101"、"templateItems:1001"、
//        "schedules:201"、"scheduleItems:2001"、
//        "sessions:301"、"sessionActions:401"、"setRecords:501"、"records:601"
// value 为新插入的自增 ID
```

使用“集合名:旧ID”作为 key，避免不同集合 ID 相同导致覆盖。每个集合插入后立即写入映射；子表插入前断言父映射存在。

### 7.2 插入顺序与关联重建

| 顺序 | 集合 | 父引用 | 处理 |
|---|---|---|---|
| 1 | 动作（按需新建） | — | 生成 `actionIdMap`：旧 actionId → 目标 actionId |
| 2 | `templates` | — | 新 ID 写入 `templates:{oldId}` |
| 3 | `templateItems` | `templateId` | 用 `templates:{oldId}`；`actionId` 用 `actionIdMap`；`comboGroupId` 按模板内顺序重编号 |
| 4 | `schedules` | `sourceTemplateId` | 用 `templates:{oldId}`，缺失则 null |
| 5 | `scheduleItems` | `scheduleId` | 用 `schedules:{oldId}`；动作同理 |
| 6 | `sessions` | `scheduleId` | 用 `schedules:{oldId}` 或 null |
| 7 | `sessionActions` | `sessionId` | 用 `sessions:{oldId}` |
| 8 | `setRecords` | `sessionId`、`sessionActionId` | 双父映射；动作必须与 sessionAction 一致 |
| 9 | `records` | `scheduleId`、`scheduleItemId`、`sessionId` | 全部映射；旧 plan 字段置 null |

### 7.3 动作解析规则

动作是跨账号导入最容易断裂的引用，规则如下（**设计建议，阶段 10 冻结**）：

1. **ID 优先**：若 `actionId` 对当前用户可见（`is_public=1` 或 `user_id=当前` 且未删除）→ 直接复用。
2. **名称匹配**：否则按 `actionName` 精确匹配（去首尾空格，区分大小写按数据库排序规则）：
   - 先找当前用户私有动作；
   - 再找公共动作；
   - 唯一命中 → 复用。
3. **新建私有动作**：仍无命中 → 在事务内新建 `t_training_action`：
   - `user_id=当前用户`、`is_public=0`；
   - `name=actionName`（按 §8 做名称去重）；
   - `category`/`muscle_group`/`equipment` 从文件可选快照读取，缺失则 null；
   - `deleted=0`。
4. **歧义拒绝**：同名命中多条且无法区分（例如本人和公共各一条、参数不同）→ `42212`，提示“动作‘XX’存在多个同名记录，请先整理动作库后重试”，不做任意选择。
5. **系统动作只读**：不修改任何已有动作（包括公共动作）；需要不同参数时新建私有动作。

> 设计建议：在 `templateItems`/`scheduleItems`/`records` 中已带 `actionName`，无需额外 `actions[]` 集合；若阶段 10 认为需要保留动作肌群/器械，可增加可选 `actionSnapshot` 字段（向后兼容）。

### 7.4 名称去重规则

适用于个人模板名、安排名、新建动作名：

```text
输入 baseName（去首尾空格，截断到列宽上限）
若 baseName 未被当前用户使用且不在本次导入已生成名称集合中 → 直接使用
否则：
  n = 1
  candidate = baseName + " (导入" + n + ")"
  若 candidate 仍冲突 → n++，直到不冲突
  若 candidate 超过列宽（模板/安排 100）→ 截断 baseName，保留后缀
```

示例：

| 原名称 | 现有同名 | 导入后 |
|---|---|---|
| 我的四分化 | 无 | 我的四分化 |
| 我的四分化 | 有 | 我的四分化 (导入1) |
| 我的四分化 | 有，且已有“我的四分化 (导入1)” | 我的四分化 (导入2) |
| 一个非常长的模板名称…（接近 100 字） | 有 | 截断原名 + “ (导入1)”，总长 ≤100 |

规则细节：

- 去重范围：当前用户现有数据 + 本次导入已生成名称；不跨用户。
- 大小写与空格：按数据库 `utf8mb4_unicode_ci` 比较（与现有排序规则一致），避免仅大小写不同的“重名”。
- 不修改原文件内容；重命名结果在 `ImportResult.renamed[]` 返回，前端展示。
- 模板与安排分别去重，互不影响。

### 7.5 组合分组重映射

若 `comboType != 0`：

- 同一模板/安排内，`comboGroupId` 相同的明细属于同一组合；
- 导入时为每个旧 `comboGroupId` 分配新的本地分组号（可用递增整数或新明细 ID 派生），保证同组关系不丢；
- 组合内动作顺序按 `sortOrder` 保持；
- 若 `comboType` 字段尚未落地（阶段 10 前），忽略该字段并记录警告，不阻断导入。

---

## 8. 冲突处理

| 冲突类型 | 处理 | 说明 |
|---|---|---|
| 模板同名 | 自动重命名 `(导入N)` | 不覆盖、不合并 |
| 安排同名 | 自动重命名 `(导入N)` | 不覆盖、不合并 |
| 动作同名 | 复用（唯一命中）或新建私有动作；歧义报错 | 不修改公共动作 |
| 同一文件重复导入 | 60 秒内相同 SHA-256 → `40910` | 避免双击/网络重试造成重复数据 |
| 同一用户多次导入同一文件（超过 60 秒） | 允许，全部作为新数据并重命名 | 这是用户明确操作；结果中提示“可能与已有数据重复” |
| 安排日期与现有安排重叠 | **允许**（多安排并行，C-18） | 不自动合并/取消；导入后 `is_primary=0`，避免抢主安排 |
| 导入安排状态 | 统一置 `0 草稿`（设计建议） | 避免把历史“进行中”安排直接激活；用户确认后手动启动 |
| `is_primary` | 统一置 `0` | 保证当前主安排唯一（Q-04） |
| `earlyEnd`/`archivedTime` | 重置为 0/null | 导入对象是新安排，不继承结束标记 |
| 配置冲突 | 默认不导入；用户勾选“补齐空配置”时仅填空值 | 不覆盖现有配置 |
| 训练记录重复 | 不查重，全部插入 | 记录是事实数据；重复由用户负责；结果中提示记录数 |
| 已有 AI 报告 | 不导入、不修改 | V1 不含 AI 报告 |

**明确禁止：**

- 禁止 `UPDATE` 现有模板/安排/明细/记录。
- 禁止 `DELETE`/`TRUNCATE` 任何表。
- 禁止按名称“合并”到现有模板/安排。
- 禁止导入系统预设模板（`templateType=1` 直接 `42211`）。

---

## 9. 事务边界与一致性

### 9.1 结论：V1 单事务

**设计要求：V1 采用单事务导入。**

理由：

1. 文件上限 5MB，集合条数有上限（模板 200、安排 200、明细 5000、会话 5000、组 50000、记录 50000），单事务可控。
2. 单事务天然满足“失败整体回滚”，无需补偿逻辑，适合毕设演示与验收。
3. 现有业务写操作已使用事务；新增导入不引入分布式事务。

实现要求：

- 入口方法 `@Transactional(rollbackFor = Exception.class, timeout = 120)`。
- 所有校验在事务开启前完成（只读查询动作解析、名称预去重可在事务外；最终插入前可在事务内复核名称冲突）。
- 事务内只执行 `INSERT`，不执行 `UPDATE`/`DELETE`（除动作解析只读）。
- 若任一步失败，抛出受检/运行时异常触发回滚；Controller 捕获后返回 `50010`。
- 日志写入使用**独立事务**（`REQUIRES_NEW`）或在事务回滚后写入，确保失败留痕；日志不包含文件内容。

### 9.2 大批量场景（设计建议，不默认实现）

若未来文件上限提高或数据量增大：

- 方案 A：分批事务 + 导入批次标记 + 失败清理（删除本次批次已插入数据）；
- 方案 B：先写 staging 表，校验通过后一次性转正；
- 方案 C：异步任务 + 进度查询。

V1 不实现；当预估行数超过 50000 或事务超过 120s 时，直接返回 `41311`，提示用户拆分导出（按时间范围）。**不允许**在未实现补偿的情况下使用多事务。

### 9.3 一致性保障

| 风险 | 保障 |
|---|---|
| 父子引用错乱 | 固定插入顺序 + 映射断言；引用校验在写入前完成 |
| 部分成功 | 单事务回滚 |
| 并发导入同一用户 | 应用内按 `user_id` 加锁（`ConcurrentHashMap` / `synchronized` 分段）；重复文件哈希拦截 |
| 名称并发冲突 | 事务内插入前重新查询一次名称；若仍冲突，捕获唯一键/重复并重试重命名（最多 3 次）或回滚 |
| 事务超时 | `timeout=120`；超时回滚并返回 `50010` |
| 日志丢失 | 独立事务写日志；日志失败不影响主流程，但记录应用日志 |
| 数据被篡改 | 导入只新增；导出文件可附 SHA-256（可选）供用户校验 |

---

## 10. 安全与限制

### 10.1 文件与解析限制

| 项目 | 限制 |
|---|---|
| 文件大小 | ≤5MB（服务端 multipart 限制 + 应用二次校验） |
| 文件类型 | 仅 `.json`；内容必须是 JSON 对象 |
| 编码 | UTF-8；允许 BOM，解析前去除 |
| 嵌套深度 | ≤20 |
| 顶层字段数 | ≤50 |
| 单集合条数 | 模板 200、模板动作 5000、安排 200、安排动作 5000、会话 5000、会话动作 20000、逐组 50000、记录 50000 |
| 总条数 | ≤100000 |
| 字符串长度 | 按字段表；超长拒绝，不静默截断（名称去重除外） |
| 数值 | 拒绝 `NaN`/`Infinity`/科学计数法溢出；范围校验 |
| 日期 | 严格格式校验，拒绝非法日期（如 2026-02-30） |

### 10.2 身份与权限

- `user_id` 只来自 JWT；文件中若含 `userId`/`user_id` 字段一律忽略，不参与写入。
- 导入只能写入当前用户；动作解析只查当前用户可见动作。
- 导出只能导出当前用户；所有查询强制 `user_id=currentUserId`。
- 越权/未登录由现有拦截器处理；不新增“管理员导入他人数据”能力。

### 10.3 注入与 XSS

- SQL 全部使用 MyBatis-Plus 参数绑定/`#{}`，不拼接文件名、名称、备注。
- 名称/描述/备注按纯文本存储；前端使用文本插值渲染，不使用 `v-html`。
- 拒绝 `javascript:`、`<script>` 等标签不是导入端主要职责（存储原样），但前端展示必须转义；导出 PDF 时同样按文本处理。
- 不解析文件中的 URL 并自动请求（防 SSRF）；`videoUrl`/`imageUrl` 不在备份范围。
- 不使用 `eval`/动态类加载/脚本引擎解析 JSON。

### 10.4 重复提交与滥用

- 文件 SHA-256 + `user_id`：60 秒内重复 → `40910`。
- 同一用户同一时间只允许一个导入任务（应用内锁）；并发第二个 → `40910`。
- 导入频率建议 ≤5 次/小时（设计建议，可配置）；超过返回 `42910`。
- 失败日志保留错误摘要，不保留文件内容。

### 10.5 隐私

- 导出文件包含用户训练数据与自由文本，提示用户妥善保管。
- 导出不包含账号、密码、手机号、邮箱、头像、JWT。
- 导入日志只记录条数、大小、哈希、结果，不记录文件内容。
- 备份文件默认下载到用户本地，不在服务器留存（**设计建议**；如需临时文件，必须导入完成后立即删除）。

---

## 11. 错误码与提示

| 错误码 | 场景 | 前端提示 | 后端动作 |
|---|---|---|---|
| 40010 | 文件为空/非 JSON/非对象/编码错误 | “文件不是有效的 JSON 备份，请重新选择” | 不解析、不写库 |
| 40301 | 未授权/未登录（沿用） | 跳转登录 | 拦截器处理 |
| 40910 | 60 秒内重复提交/导入进行中 | “该备份正在导入或刚刚已导入，请勿重复提交” | 不写库 |
| 41310 | 文件超过 5MB | “备份文件过大（上限 5MB），请缩小导出范围” | 不解析 |
| 41311 | 集合/总条数超限 | “备份数据量过大，请按时间范围分批导出” | 不写库 |
| 42210 | backupVersion 缺失/不支持 | “备份版本不兼容，请使用当前版本重新导出” | 不写库 |
| 42211 | 必填字段缺失/类型/范围/枚举错误 | “备份文件字段不完整或格式错误：{位置}” | 返回 `errors[]`，不写库 |
| 42212 | 引用断裂/动作歧义/系统模板 | “备份数据关联不完整：{位置}” | 返回 `errors[]`，不写库 |
| 42910 | 导入频率超限 | “导入过于频繁，请稍后再试” | 不写库 |
| 50010 | 事务失败/数据库异常/超时 | “导入失败，已回滚，未修改现有数据” | 回滚；写失败日志 |
| 50011 | 日志写入失败（非致命） | 不影响成功提示 | 记录应用日志 |

错误响应示例：

```json
{
  "code": 42212,
  "message": "备份数据关联不完整，共 2 处问题",
  "data": {
    "errors": [
      {"collection": "templateItems", "id": 1003, "field": "templateId", "reason": "模板 999 不存在于备份文件"},
      {"collection": "records", "id": 605, "field": "scheduleItemId", "reason": "安排明细 2999 不属于安排 201"}
    ]
  }
}
```

---

## 12. 导入结果返回结构

### 12.1 成功

```json
{
  "code": 200,
  "message": "导入成功",
  "data": {
    "success": true,
    "backupVersion": "1.0",
    "importBatchNo": "IMP-20261111-104500-6-7f3a",
    "durationMs": 1840,
    "imported": {
      "actions": 1,
      "templates": 1,
      "templateItems": 2,
      "schedules": 1,
      "scheduleItems": 2,
      "sessions": 1,
      "sessionActions": 1,
      "setRecords": 1,
      "records": 1
    },
    "renamed": [
      {"collection": "templates", "oldName": "我的四分化", "newName": "我的四分化 (导入1)"},
      {"collection": "schedules", "oldName": "秋季增肌 4 周", "newName": "秋季增肌 4 周 (导入1)"}
    ],
    "skipped": [],
    "warnings": [
      "导入安排已统一设为草稿状态，请在安排页确认后启动。",
      "训练记录中的旧 plan_id 未恢复，已按自由/聚合记录导入。"
    ]
  }
}
```

字段说明：

| 字段 | 说明 |
|---|---|
| `success` | 是否成功 |
| `importBatchNo` | 批次号，写入 `t_data_backup_log`，便于追溯 |
| `durationMs` | 服务端耗时 |
| `imported` | 各集合实际插入条数（以数据库为准） |
| `renamed` | 自动重命名清单；无则为空数组 |
| `skipped` | 被跳过的可选数据及原因（如组合字段未落地） |
| `warnings` | 非阻断提示（状态规范化、旧 plan_id 未恢复、重复风险等） |

### 12.2 失败

```json
{
  "code": 42212,
  "message": "导入失败，已回滚，未修改现有数据",
  "data": {
    "success": false,
    "importBatchNo": "IMP-20261111-104500-6-7f3a",
    "rolledBack": true,
    "errors": [
      {"collection": "setRecords", "id": 501, "field": "sessionActionId", "reason": "会话动作 499 不存在"}
    ]
  }
}
```

前端展示要求：

- 成功：展示各集合条数、重命名清单、警告；提供“查看模板/安排”跳转。
- 失败：红色提示“导入失败，已回滚”，逐条展示错误位置；不展示堆栈、SQL、文件内容。
- 不自动重试；用户修正文件后重新上传。

---

## 13. 与训练记录/旧 `plan_id` 的兼容说明

### 13.1 旧数据结构现状

- `t_training_record` 现有字段：`id`、`user_id`、`plan_id`（已改可空）、`action_id`、`plan_action_id`、`schedule_id`、`schedule_item_id`、`record_date`、`sets`、`reps`、`weight`、`note`、`deleted`、时间戳。
- 旧 8 条记录与 2 条旧计划必须保留，不因备份/恢复被改写或删除（C-16）。
- 旧 `plan_id`/`plan_action_id` 指向 `t_training_plan`/`t_plan_action`；这两张表**不参与导出/导入**。

### 13.2 导出策略

| 数据 | 处理 |
|---|---|
| 旧聚合记录（`source_type=0`） | 正常导出到 `records`，保留 `sets/reps/weight/record_date`；`legacyPlanId`/`legacyPlanActionId` 记录原值（仅追溯） |
| 关联安排的记录 | 同时导出 `scheduleId`/`scheduleItemId`，导入时重映射 |
| 关联会话的记录 | 导出 `sessionId`；会话模型未实现时该字段为 null |
| 旧计划本身 | 不导出（`t_training_plan`/`t_plan_action` 不在备份范围） |
| 逻辑删除记录 | 不导出 |

### 13.3 导入策略

1. **不恢复旧计划引用**：导入记录一律 `plan_id=NULL`、`plan_action_id=NULL`。原因：
   - 旧计划不在备份文件内，恢复会形成悬挂引用；
   - 目标账号可能不存在对应计划；
   - 现有 `plan_id` 已可空（docs/13），无需伪造计划。
2. **保留事实字段**：`record_date`、`sets`、`reps`、`weight`、`note`、`sourceType` 原样导入；`user_id` 使用当前登录用户。
3. **重映射新引用**：`scheduleId`/`scheduleItemId`/`sessionId` 只映射到本次导入新建的对象；文件中引用不存在时校验失败（不静默置 null，除非导出时已置 null）。
4. **历史简化记录标记**：`sourceType=0` 的记录导入后仍为聚合记录，不虚构逐组/会话（FR-REC-04）；前端展示“历史简化记录”。
5. **统计口径不变**：导入记录参与统计时仍按有效组/自然日口径；聚合记录无逐组明细，AI 可信度会降级（与 AI 设计一致）。
6. **不触碰旧表数据**：导入不读写 `t_training_plan`/`t_plan_action`，不修改现有 8 条记录；若目标账号已有相同记录，按“全部作为新数据”再插入一份（用户明确导入的后果），结果中提示记录数。

### 13.4 会话/逐组未实现时的降级

| 情况 | 导出 | 导入 |
|---|---|---|
| `t_training_session` 等表不存在 | `sessions`/`sessionActions`/`setRecords` 输出 `[]` | 接受空数组；`records.sessionId` 为 null |
| 表已存在但无数据 | 输出 `[]` | 同上 |
| 表已存在且有数据 | 正常导出 | 正常重映射 |
| 文件含会话数据但当前系统未启用 | — | 返回 `42211`（“当前版本不支持会话数据，请升级后再导入”），不静默丢弃 |

**设计建议**：阶段 10 冻结开关 `backup.include-session-data`；未启用时导出空数组并在 `configurations.exportScope` 中标注，导入端按版本能力拒绝或忽略（需在阶段报告明确）。

---

## 14. 表结构 `t_data_backup_log` DDL（MySQL 5.6 兼容，仅文档，不执行）

```sql
CREATE TABLE IF NOT EXISTS t_data_backup_log (
  id BIGINT NOT NULL AUTO_INCREMENT,
  user_id BIGINT NOT NULL COMMENT '用户ID',
  operation_type TINYINT NOT NULL COMMENT '1导出 2导入',
  file_name VARCHAR(200) DEFAULT NULL COMMENT '文件名（不含路径）',
  file_size BIGINT DEFAULT NULL COMMENT '文件字节数',
  file_hash CHAR(64) DEFAULT NULL COMMENT '文件SHA-256，用于重复提交判断',
  backup_version VARCHAR(20) DEFAULT NULL COMMENT '备份格式版本',
  application_version VARCHAR(30) DEFAULT NULL COMMENT '应用版本',
  result_status TINYINT NOT NULL DEFAULT 0 COMMENT '0进行中 1成功 2失败 3已回滚',
  imported_counts TEXT DEFAULT NULL COMMENT '各集合插入条数JSON',
  renamed_count INT NOT NULL DEFAULT 0 COMMENT '自动重命名数量',
  error_code VARCHAR(20) DEFAULT NULL,
  error_message VARCHAR(500) DEFAULT NULL COMMENT '失败摘要，不含文件内容',
  duration_ms INT DEFAULT NULL COMMENT '耗时ms',
  client_ip VARCHAR(64) DEFAULT NULL COMMENT '可选，脱敏/不展示',
  create_time DATETIME DEFAULT CURRENT_TIMESTAMP,
  update_time DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  KEY idx_user_created (user_id, create_time),
  KEY idx_user_hash (user_id, file_hash),
  KEY idx_operation (operation_type, result_status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='数据备份导出/导入日志';
```

说明：

- `imported_counts` 使用 `TEXT` 存 JSON 字符串（MySQL 5.6 无 JSON 列）；仅存条数，不存业务内容。
- `file_hash` 用于 60 秒重复提交判断与审计；`CHAR(64)` 存十六进制 SHA-256。
- `client_ip` 为可选字段；若不采集可删除，避免额外隐私面。
- 日志为“可选实现”（S-16），不阻塞导出/导入主流程；写日志失败只记录应用日志。
- 不建外键；不修改任何现有表。

---

## 15. 时序图（文字）

### 15.1 导出

```text
用户前端              BackupController          BackupExportService          DB
   │                       │                          │                       │
   │ GET /api/backup/export│                          │                       │
   │──────────────────────>│                          │                       │
   │                       │ currentUserId            │                       │
   │                       │─────────────────────────>│                       │
   │                       │                          │ 查模板/动作/安排/记录 │
   │                       │                          │──────────────────────>│
   │                       │                          │<──────────────────────│
   │                       │                          │ 归属复核、组装、脱敏  │
   │                       │                          │ 引用完整性检查        │
   │                       │                          │ 序列化                │
   │                       │                          │（可选）写导出日志     │
   │                       │<─────────────────────────│                       │
   │<──────────────────────│ 200 application/json     │                       │
   │  Content-Disposition  │                          │                       │
```

### 15.2 导入（成功）

```text
用户前端            BackupController        BackupImportService              DB
   │                       │                        │                          │
   │ POST multipart(file)  │                        │                          │
   │──────────────────────>│                        │                          │
   │                       │ 大小/类型/哈希         │                          │
   │                       │───────────────────────>│                          │
   │                       │                        │ 解析JSON                 │
   │                       │                        │ 版本/结构/字段校验       │
   │                       │                        │ 引用完整性校验           │
   │                       │                        │ 动作解析（只读）         │
   │                       │                        │─────────────────────────>│
   │                       │                        │ 名称预去重（只读）       │
   │                       │                        │─────────────────────────>│
   │                       │                        │ 开启事务                 │
   │                       │                        │ 插入动作/模板/明细/安排  │
   │                       │                        │ 插入会话/组/记录         │
   │                       │                        │─────────────────────────>│
   │                       │                        │ 提交                     │
   │                       │                        │ 独立事务写成功日志       │
   │                       │<───────────────────────│                          │
   │<──────────────────────│ Result<ImportResult>   │                          │
```

### 15.3 导入（失败回滚）

```text
用户前端            BackupController        BackupImportService              DB
   │                       │                        │                          │
   │ POST multipart(file)  │                        │                          │
   │──────────────────────>│                        │                          │
   │                       │                        │ 校验发现引用断裂         │
   │                       │                        │ 返回42212（未开事务）    │
   │                       │<───────────────────────│                          │
   │<──────────────────────│ Result.error           │                          │
   │                       │                        │                          │
   │  或：事务内插入第3步失败│                        │                          │
   │                       │                        │ 抛出异常 → 回滚          │
   │                       │                        │─────────────────────────>│
   │                       │                        │ 独立事务写失败日志       │
   │                       │<───────────────────────│                          │
   │<──────────────────────│ 50010 + rolledBack=true│                          │
```

---

## 16. 测试要点

| 编号 | 测试项 | 前置/操作 | 预期 |
|---|---|---|---|
| BK-T01 | 空数据导出 | 新用户无数据 | 生成合法 JSON，各集合 `[]`，可再次导入 |
| BK-T02 | 完整导出 | 有模板/安排/记录 | 字段完整、引用一致、无身份字段 |
| BK-T03 | 导入不覆盖 | 已有同名模板/安排，导入 | 新增数据，原数据不变；名称 `(导入1)` |
| BK-T04 | 重名递增 | 已有 `(导入1)` | 新名 `(导入2)`，长度不超限 |
| BK-T05 | ID 重映射 | 模板→动作、安排→动作、记录→安排 | 新 ID 正确关联，无旧 ID 残留 |
| BK-T06 | 引用断裂 | 删除 `templates` 中父项后导入 | `42212`，逐条位置，未写库 |
| BK-T07 | 版本不符 | `backupVersion=2.0` | `42210`，不写库 |
| BK-T08 | 字段缺失 | 删除 `templates[].name` | `42211`，不写库 |
| BK-T09 | 事务回滚 | 构造第 4 个集合插入失败 | 前 3 个集合也无数据；`rolledBack=true` |
| BK-T10 | 重复提交 | 60 秒内同一文件两次 | 第二次 `40910`，只导入一次 |
| BK-T11 | 大文件 | >5MB | `41310`；不解析 |
| BK-T12 | 条数超限 | 模板 201 条 | `41311` |
| BK-T13 | 非 JSON | 上传 txt/损坏 JSON | `40010` |
| BK-T14 | 系统模板 | `templateType=1` | `42211`，拒绝 |
| BK-T15 | 动作缺失 | 文件动作名不存在 | 自动新建私有动作，导入成功；结果 `imported.actions=1` |
| BK-T16 | 动作歧义 | 同名多条 | `42212`，提示整理动作库 |
| BK-T17 | 越权 | 文件中伪造 userId | 忽略，仍导入当前用户 |
| BK-T18 | 旧 plan_id | 导出含旧记录 | 导入后 `plan_id=NULL`，记录事实字段保留 |
| BK-T19 | 会话空数组 | 系统未启用会话 | 导入成功，`records.sessionId=null` |
| BK-T20 | 配置不覆盖 | 现有配置与文件不同 | 默认保持现有；勾选补齐时只填空值 |
| BK-T21 | 多安排并行 | 导入日期重叠安排 | 允许，`is_primary=0`，状态草稿 |
| BK-T22 | 日志 | 成功/失败导入 | 两种都写日志；失败日志含错误码，无文件内容 |
| BK-T23 | 大文件性能 | 接近上限的合法文件 | 事务 <120s，内存占用可接受；否则返回 `41311` |

测试数据要求：

- 使用独立测试账号（新建），不碰历史 8 条记录与 2 条旧计划。
- 导入测试在测试库执行；每次用例前记录目标用户现有数据量，结束后按测试清理（逻辑删除或删测试账号），不执行 `TRUNCATE`。
- UI 测试覆盖：上传、进度/禁用按钮、成功统计、失败逐条错误、重命名提示、跳转查看。

---

## 17. 与阶段 10 的交付对应

| 交付物 | 内容 |
|---|---|
| 数据库 | 新增 `t_data_backup_log`（可选）；若模板/会话表尚未落地，阶段 10 需先完成对应表，否则备份范围降级 |
| 后端 | 导出服务、导入服务、解析/校验、ID 映射、名称去重、动作解析、事务、日志、接口 |
| 前端 | `/backup` 页面：导出按钮、导入上传、范围说明、成功统计/重命名/警告、失败逐条错误、二次确认 |
| 文档 | 阶段 10 实现报告、导入导出接口文档、备份格式版本说明、测试记录 |
| 配置 | `spring.servlet.multipart.max-file-size`、`backup.*` 开关（是否含会话/记录、文件上限） |
| 测试 | BK-T01～T23；至少覆盖“不覆盖现有、重名、关联重建、失败回滚、大文件”五类必测项 |
| 验收 | 导入后现有数据条数不变；新数据可正常查看/统计；失败无残留；旧记录/旧计划未被修改 |

阶段 10 冻结清单：

1. 是否包含会话/逐组/记录/PR（Q-07）。
2. 动作缺失时是否允许自动新建私有动作（设计建议：允许）。
3. 导入安排是否统一置草稿（设计建议：是）。
4. 配置是否允许“仅补齐空值”（设计建议：默认不导入）。
5. 文件大小与条数上限。
6. 是否启用备份日志表。

---

## 18. 风险与待确认

| 编号 | 事项 | 影响 | 当前处理 |
|---|---|---|---|
| R-01 | 模板持久化表尚未创建 | 备份无模板可导 | 阶段 1/10 先落地；未落地时导出空数组，不伪造 |
| R-02 | 会话/逐组表尚未创建 | 无法完整迁移训练事实 | V1 空数组；阶段 10 冻结是否启用 |
| R-03 | 动作库跨账号差异 | 引用断裂/新建动作过多 | ID→名称→新建三级策略；歧义拒绝 |
| R-04 | 5MB 限制 | 大用户无法一次导出 | 分时间范围导出；不提高上限以免长事务 |
| R-05 | 单事务长事务 | 锁等待/超时 | 预校验 + 条数上限 + `timeout=120`；超限拒绝 |
| R-06 | 重复导入 | 数据重复 | 60 秒哈希拦截 + 结果提示；超过 60 秒允许（用户选择） |
| R-07 | 旧 plan_id 不恢复 | 历史关联丢失 | 文件保留 `legacyPlanId` 追溯；DB 置 null；文档说明 |
| R-08 | 配置覆盖风险 | 影响现有训练 | 默认不导入；仅显式勾选且只补空值 |
| Q-01 | 是否包含会话/组/记录/PR | 格式与实现量 | 设计建议包含记录，会话/组/PR 阶段 10 冻结（Q-07） |
| Q-02 | 导入后安排状态 | 是否立即生效 | 设计建议统一草稿，用户确认后启动 |
| Q-03 | 是否允许自动新建动作 | 动作库污染 | 设计建议允许并标记来源；待确认 |
| Q-04 | 备份文件是否包含备注/描述 | 隐私与可用性 | 设计建议包含（属于用户数据），但不进入 AI；导出前提示 |
| Q-05 | 日志是否记录 IP | 隐私 | 设计建议不记录或脱敏；字段可空 |

---

## 19. 附：导入校验伪代码（设计说明，非实现代码）

```text
ImportResult importBackup(userId, bytes):
  assert size <= 5MB
  hash = sha256(bytes)
  if exists(log(userId, hash, now-60s)): return 40910
  json = parseObject(bytes)                 // 失败 40010
  checkVersion(json.backupVersion)          // 失败 42210
  checkRequiredCollections(json)            // 失败 42211
  validateFields(json)                      // 失败 42211
  graph = buildReferenceGraph(json)
  graph.validate()                          // 失败 42212
  actionPlan = resolveActions(userId, json) // 失败 42212
  names = precomputeNames(userId, json)

  try:
    tx.begin()
      actionMap = createMissingActions(actionPlan)
      idMap = {}
      insertTemplates(json.templates, names, idMap)
      insertTemplateItems(json.templateItems, idMap, actionMap)
      insertSchedules(json.schedules, names, idMap)
      insertScheduleItems(json.scheduleItems, idMap, actionMap)
      insertSessions(json.sessions, idMap)
      insertSessionActions(json.sessionActions, idMap, actionMap)
      insertSetRecords(json.setRecords, idMap, actionMap)
      insertRecords(json.records, idMap, actionMap)
    tx.commit()
    writeLog(REQUIRES_NEW, success)
    return ImportResult.success(...)
  catch e:
    tx.rollback()
    writeLog(REQUIRES_NEW, failure, e.code)
    return 50010 (rolledBack=true)
```

---

> 本文为总体设计文档，DDL、接口、限制均为设计建议；阶段 10 评审通过后以独立迁移脚本与代码实现。本阶段未修改任何业务代码、未执行数据库操作、未导入或导出真实数据。
