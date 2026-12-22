# FitLife 现有系统兼容与迁移方案

- **文档版本**：V1.0（总体设计稿）
- **编制日期**：2026-11-11
- **项目**：FitLife 个人健身管理系统（本科毕业设计）
- **当前阶段**：总体设计。**本文只做设计与核查结论，不修改业务代码、不执行数据库迁移、不删除旧表/旧字段/历史数据。**
- **依据**：
  - `docs/design/FitLife 需求规格说明书.md`、`docs/design/FitLife 需求决策台账.md`
  - `docs/design/FitLife 数据库详细设计.md`、`docs/design/FitLife 数据库 ER 关系说明.md`
  - `docs/11-FitLife整体稳定性修复报告.md`、`docs/12-数据库迁移执行报告.md`、`docs/13-接口测试验证报告.md`
  - 2026-11-11 对 `backend/`、`frontend/`、`fitness_management` 的**只读**核查

> 标注“**设计建议**”的内容为默认方案，尚未经用户最终确认；标注“**待确认**”的内容不得静默当作已确认。

---

## 1. 现状清单（代码 / 数据库 / 文档核查结论）

### 1.1 数据库现状（2026-11-11 只读复核）

> **重要方法说明**：`information_schema.tables.table_rows` 在 InnoDB 下是估算值，本次复核发现其严重滞后（`t_training_record` 估算 8、实际 10；`t_user` 估算 6、实际 7；`t_goal` 估算 7、实际 9）。**迁移前后比对必须用 `COUNT(*)`，不得用 `table_rows`。**

| 表 | 实际行数 | 结构现状 | 处理方向 |
|---|---:|---|---|
| `t_user` | 7 | 基础资料；无训练偏好字段 | 保留，增量加偏好字段（可空） |
| `t_training_action` | 4 | 有 `user_id`/`is_public`/`deleted`；**无** `action_type`/`weight_type`/`is_active`；现有 4 条名称分别为 `1`、`2`、`3`、`4`，均私有 | 保留，增量加类型/停用字段；不批量改为公共 |
| `t_training_plan` | 2 | 旧计划；已有 `version`/`snapshot_json` | **只读保留**，不再新增写入 |
| `t_plan_action` | 0 | 旧计划动作；表存在 | **只读保留**，不自动补明细 |
| `t_training_record` | **10** | 聚合级 `sets/reps/weight`；`plan_id` 已可空；已有 `plan_action_id`、`schedule_id`、`schedule_item_id`、索引；**无** `session_id`/`source_type`/快照字段 | 保留，增量加会话/来源/快照字段 |
| `t_training_schedule` | 3 | 最小字段；**无** `deleted`/周期/主安排/生命周期字段 | 保留，增量扩展；存量 3 行回填默认值 |
| `t_training_schedule_item` | 1 | 普通参数；**无** `deleted`/组合参数字段 | 保留，增量扩展；存量 1 行回填默认值 |
| `t_goal` | 9 | 目标表 | 保留不变 |
| 外键 | 0 | 全库无 FK | 继续无 FK，应用层事务保障 |

**历史数据与测试数据区分**：

| 范围 | 行 | 说明 |
|---|---|---|
| 历史记录 | `t_training_record` ID 1—8（8 条） | 2026-10-31 至 2026-11-04；`plan_id` 均非空；属于 user 2/7；**必须逐字段保留** |
| 接口测试新增 | `t_training_record` ID 9—10（2 条） | 2026-11-09 测试新增；ID 10 关联 `schedule_id=1`/`schedule_item_id=1` |
| 旧计划 | `t_training_plan` 2 条、`t_plan_action` 0 条 | 只读 |
| 测试安排 | `t_training_schedule` 3 条、item 1 条 | 测试期数据，非业务历史；但仍按“不删除历史数据”原则保留 |

- 8 条历史记录中 `plan_id` 均非空；10 条中 `schedule_id` 非空仅 1 条（ID 10）。
- 历史 8 条 note 为 ASCII/数字，无中文；ID 9—10 的 note 已因编码问题变成 `0x3F` 问号（见第 11 节）。

### 1.2 文档口径与现场差异

| 文档口径 | 现场复核（2026-11-11） | 结论 |
|---|---|---|
| `docs/12`：`t_training_schedule`/item 为 0 行 | 实际 3 行 / 1 行 | 文档是 2026-11-09 快照，之后测试写入；**迁移基线必须重新快照** |
| `docs/12`/需求：`t_training_record` 8 行 | 实际 10 行（8 历史 + 2 测试） | “8 条历史”仍成立，但**总行数不是 8**；回填/校验要按 `COUNT(*)` |
| 数据库详细设计：`t_user` 7 行 | `COUNT(*)` 7，`table_rows` 显示 6 | 以 `COUNT(*)` 为准；`table_rows` 不可信 |
| `docs/12`：请求头 `Authorization: Bearer <token>` | 代码读取**裸 token**；`docs/13` 也确认无 Bearer | 接口测试/联调按裸 token；Bearer 兼容为 Q-10 待确认 |
| `docs/33`：趋势接口 500 已修复 | `TrainingRecordMapper.xml` 未实现 `selectByDateRange` | 文档结论不可直接采信；迁移/测试前需复核 |
| 数据库详细设计：安排/明细 0 行、无测试数据 | 实际 3/1 行，且无 `deleted` 列 | 结构扩展仍需做；存量行回填要覆盖这 3/1 行 |

### 1.3 代码现状（只读）

#### 1.3.1 后端模块与接口

| 模块 | 现有接口 | 实现程度 | 说明 |
|---|---|---|---|
| 用户 | `POST /api/user/register`、`POST /api/user/login`、`GET /api/user/info`、`PUT /api/user/profile` | 基本可用 | JWT；密码 BCrypt，兼容旧 MD5 校验；profile 从 token 取 userId |
| 动作库 | `POST /api/action/create`、`PUT /api/action/update`、`PUT /api/action/update/{id}`、`DELETE /api/action/delete/{id}`、`GET /api/action/list`、`GET /api/action/search` | 基本可用 | 有 `is_public` 过滤；无动作类型/重量类型 |
| 训练模板 | `GET /api/templates`、`GET /api/templates/{id}` | **硬编码返回** | 3 套模板写死在 Controller；无持久化表；无 `action_id` |
| 训练安排 | `GET/POST /api/training-schedules`、`GET/PUT/DELETE /{id}`、item 增删改、`GET /{id}/items-by-day` | **基础 CRUD** | 无生命周期/多安排/主安排/冲突/逻辑删除；`deleteSchedule` 物理删 item + 安排 |
| 训练记录 | `POST /api/record/create`、`PUT /api/record/update`、`DELETE /api/record/delete/{id}`、`GET /api/record/list/{planId}`、`GET /api/record/range` | **聚合级** | 无会话/逐组；`plan_id` 可空；未校验 `scheduleId` 归属 |
| 统计 | `GET /api/statistics/overview`、`/trend`、`/volume`、`/weekly-activity`、`/plan/completion`、`/plan/compare` | **部分/占位** | `plan/completion`、`plan/compare` 返回占位；`trend` 依赖的 mapper 语句缺失；`volume` 用记录 sets/reps/weight 计算 |
| 目标 | `POST/PUT/DELETE/GET /api/goal/*`、`PUT /api/goal/progress/{id}` | 基本可用 | **删除/进度更新未校验归属** |
| 旧计划 | 无 `TrainingPlanController`（已移除） | 已下线 | 旧表保留；前端 `/plans` 路由已移除 |

#### 1.3.2 前端现状

| 路由/页面 | 现状 | 与目标差距 |
|---|---|---|
| `/login`、`/register`、`/onboarding` | 可用 | — |
| `/dashboard` | 可用 | 硬编码 `/record/list/1` 取最近记录；统计口径未对齐 |
| `/actions` | 可用 | 无类型/重量口径展示 |
| `/templates` | 静态模板数据 + 预览 + “使用模板” | 未调用后端模板列表；模板动作无 `action_id` |
| `/training-schedule`、`/create`、`/:id` | 基础 CRUD | 创建页模板预加载路径多写 `/api`；不能复制模板动作；无生命周期/多安排/冲突 |
| `/records` | 自由/关联安排记录 | 聚合级，无逐组；结束日边界问题 |
| `/goals`、`/statistics`、`/profile` | 可用/部分 | 统计页请求 `/statistics/completion`（后端不存在） |
| `/calendar`、`/pr`、`/ai`、`/ai/reports/:id`、`/backup`、`/training-execution/:sessionId?` | **不存在** | 目标新增页面 |

#### 1.3.3 硬编码模板

- 后端 `TrainingTemplateController` 返回 `tpl-3day`、`tpl-4day`、`tpl-5day` 三套，动作数分别约 12/14/17。
- 模板动作只有**名称**（如“平板卧推”“杠铃深蹲”），没有 `action_id`。
- 前端 `TrainingTemplates.vue` 另有一份静态模板数据，与后端不一致。
- `TrainingScheduleCreate.vue` 只把模板名称/描述带入表单，**没有复制模板动作到安排**；因此“模板生成安排”目前只完成了页面跳转与预填，不满足 FR-TPL-07。
- 现有动作库只有 4 条，名称为 `1`—`4`，与硬编码模板的动作名完全不匹配；按名称映射会**全部失败**（第 7.5 节）。

#### 1.3.4 训练记录粒度

- 一条 `t_training_record` 是“某动作在某次训练中的聚合”（`sets/reps/weight`），不是逐组事实，也没有会话。
- 旧 8 条为历史聚合；新记录 9—10 为测试期聚合。
- 目标模型要新增会话/会话动作/逐组三表，并让记录表作为“会话汇总/历史兼容”，不能反过来用记录表冒充逐组事实。

#### 1.3.5 缺失模块

| 缺失/不足 | 影响 |
|---|---|
| 模板持久化与模板动作明细 | 无法真正生成安排；无法复制/编辑个人模板 |
| 安排生命周期、多安排、主安排、冲突、逻辑删除 | 不满足 C-17/C-18/FR-SCH |
| 单日调整/顺延/交换/跳过 | 不满足 FR-SCH-05/FR-CAL |
| 会话、会话动作、逐组记录 | 不满足 FR-EXEC；统计/PR 缺事实基础 |
| PR 计算与重量口径 | 不满足 FR-PR |
| 日历六态、真实完成率 | 统计占位 |
| AI 报告/建议/应用/撤销/授权/限流 | 完全缺失 |
| JSON 备份/恢复 | 完全缺失 |
| Dashboard 真实汇总 | 部分硬编码/占位 |
| 编码修复、权限补强、日期边界 | 现有缺陷，影响可信度 |

---

## 2. 兼容原则

| 编号 | 原则 | 落地要求 |
|---|---|---|
| P-01 | **不推倒重建** | 现有 8 张表、旧字段、旧接口、旧路由保留；新能力以新增表/新增列/新接口增量实现 |
| P-02 | **增量迁移** | 从 V3 起版本化脚本；每脚本可重复执行；不修改已执行脚本 |
| P-03 | **旧表旧字段旧数据保留** | 不删除 `t_training_plan`/`t_plan_action`/旧字段；不 UPDATE 历史 8 条；不 DROP/TRUNCATE |
| P-04 | **MySQL 5.6.21 兼容** | 不用 JSON 类型、窗口函数、`ADD COLUMN IF NOT EXISTS`、`CREATE INDEX IF NOT EXISTS`；JSON 用 TEXT/LONGTEXT |
| P-05 | **应用层一致性** | 不建 FK；归属/引用一致性由 Service 事务校验；关键写操作 `@Transactional` |
| P-06 | **计划与实际分离** | 模板/安排只存计划值；会话/逐组/记录存实际值；不得互相覆盖 |
| P-07 | **逻辑删除优先** | 新表/扩展表统一 `deleted`；安排删除不级联记录；旧代码物理删除需在对应阶段改为逻辑删除 |
| P-08 | **快照可追溯** | 记录保存动作/安排名称快照；AI 报告保存输入/输出快照；历史不随后续数据变化 |
| P-09 | **旧接口兼容** | `/api/templates`、`/api/record/list/{planId}` 等保留只读/兼容；新前缀并行，不突然下线 |
| P-10 | **编码先修后写** | 在字符集修复验证前，不大量写入中文业务数据；已损坏数据不尝试“转换修复” |

---

## 3. 旧数据兼容矩阵

| 对象 | 现状 | 处理方式 | 兼容/验证要点 |
|---|---|---|---|
| `t_training_plan`（2 行） | 旧计划，已有 `version`/`snapshot_json` | **保留/只读**；不再新增写入；不自动补 `t_plan_action` | 旧计划仍可按 ID 查询（若恢复只读接口）；统计不得因其无明细而报错 |
| `t_plan_action`（0 行） | 空表 | **保留/只读** | 不因空表阻塞旧计划展示；完成率需处理分母 0 |
| `t_training_record.plan_id` | 可空；旧 8 条非空 | **保留字段/兼容查询** | 旧记录仍可按 `plan_id` 查；新记录可为空；不得改旧值 |
| `t_training_record.plan_action_id` | 可空；旧记录为 NULL | **保留字段** | 旧记录通过 `plan_id + action_id` 兼容匹配；不虚构 |
| `t_training_record.sets/reps/weight` | 聚合字段；`weight DECIMAL(6,2)`，Java `Double` | **保留字段/只读兼容** | 旧记录按聚合口径参与统计；新会话汇总也写这些字段；不改变旧列类型 |
| `t_training_record.schedule_id/schedule_item_id` | 已有，可空；1 条测试数据使用 | **保留/新增校验** | 新写入必须校验安排属于当前用户、item 属于该安排且动作一致；旧值不回填 |
| `t_training_schedule`（3 行） | 最小字段，无 `deleted` | **保留 + 新增列** | 存量回填 `period_weeks=1`、`is_primary=0`、`early_end=0`、`deleted=0`；不改名称/日期/status |
| `t_training_schedule_item`（1 行） | 普通参数，无 `deleted` | **保留 + 新增列** | 回填 `combo_type=0`、`rest_seconds=0`、`deleted=0`；`action_name_snapshot` 按动作表回填 |
| `t_training_action`（4 行） | 有 `is_public`，无类型字段 | **保留 + 新增列** | 回填 `action_type=1`、`weight_type=0`、`is_active=1`；**不批量设 `is_public=1`**；系统动作种子另建 |
| `t_user`（7 行） | 基础资料 | **保留 + 新增偏好列（可空）** | 不回填敏感信息；AI 授权用独立表；密码不动 |
| `t_goal`（9 行） | 目标 | **保留不变** | 权限修复属于代码阶段，不改数据 |
| 旧接口 `/api/templates` | 硬编码 3 套 | **保留只读/标记 deprecated** | 新前端改用 `/api/training-templates`；旧接口至少保留一个阶段 |
| 旧接口 `/api/record/list/{planId}` | 存在 | **保留兼容** | `planId` 可空的历史问题已修正；旧调用不 500 |
| 旧接口 `/api/statistics/plan/completion`、`/plan/compare` | 占位 | **保留路径，替换实现** | 返回结构尽量不变；新增字段向后兼容 |
| 旧接口 `/api/plan/*` | 已移除 | **不恢复**（设计建议） | 旧表只读；若用户要求历史查看，另设只读兼容接口 |
| 旧前端路由 `/plans` | 已移除 | **不恢复**；如需访问旧计划，提供只读页或提示 | 避免把旧计划重新变成写入入口 |
| 旧前端路由 `/templates`、`/training-schedule*`、`/records`、`/statistics` | 保留 | **保留并升级** | 不改变用户可访问 URL；新页面按需增加 |
| JWT `Authorization` 裸 token | 现状 | **保持兼容** | 新接口沿用拦截器；Bearer 兼容为 Q-10，若做需同时兼容两种 |
| 逻辑删除字段 `deleted` | 旧表有；安排/明细无 | **新增列 + 代码适配** | 仅加列不够：实体/Service 必须改用逻辑删除；否则 `deleteById` 仍物理删 |

---

## 4. 迁移总体策略

### 4.1 版本与基线

- **V1/V2 已执行**（依据 `docs/12`、`docs/13` 与现场结构）：V1 建 `t_training_schedule`/item；V2 给 `t_training_record` 加 `schedule_id`/`schedule_item_id` 及索引；另有一份 V2 草案（`database/migration/V2__plan_action_and_data_model.sql`）对应的对象也已存在（`t_plan_action`、`is_public`、`plan_action_id`、`version`/`snapshot_json`）。
- **V3 起为本方案新增脚本**，编号接续，不重跑 V1/V2。
- **历史脚本不再修改**：V1/V2 保留原样作为历史；若发现缺陷，新增修复脚本，不改旧文件。
- **仓库中存在两个 V2**（`backend/src/main/resources/db/migration/V2__add_schedule_fields_to_training_record.sql` 与 `database/migration/V2__plan_action_and_data_model.sql`），且后者含 MySQL 5.6 不支持的 `ADD COLUMN IF NOT EXISTS` / `CREATE INDEX IF NOT EXISTS`。**结论：V2 不作为可重复基线，禁止重跑；V3 起统一规范。** 建议在迁移台账中明确“已执行脚本清单 + 校验和”，避免版本歧义。

### 4.2 幂等性设计（MySQL 5.6 无 IF NOT EXISTS）

MySQL 5.6.21 支持 `CREATE TABLE IF NOT EXISTS`，但**不支持** `ALTER TABLE ... ADD COLUMN IF NOT EXISTS`、`CREATE INDEX IF NOT EXISTS`。因此：

1. **建表**：可直接 `CREATE TABLE IF NOT EXISTS`，执行后仍用 `information_schema.TABLES` 复核。
2. **加列**：先查 `information_schema.COLUMNS`，不存在再 `ALTER TABLE ... ADD COLUMN`。
3. **加索引**：先查 `information_schema.STATISTICS`，不存在再 `CREATE INDEX`。
4. **数据回填**：使用 `WHERE 目标列 IS NULL` 或按明确范围，重复执行不改变结果。
5. **禁止**在脚本中写 `DROP`/`TRUNCATE`/无 `WHERE` 的 `DELETE`/`UPDATE`。

**MySQL 5.6 兼容的幂等模板（示例，不是执行脚本）**：

```sql
-- 加列：存在则跳过
SET @db  = 'fitness_management';
SET @tbl = 't_training_schedule';
SET @col = 'period_weeks';
SET @exists = (
  SELECT COUNT(*) FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = @db AND TABLE_NAME = @tbl AND COLUMN_NAME = @col
);
SET @sql = IF(@exists = 0,
  'ALTER TABLE t_training_schedule ADD COLUMN period_weeks TINYINT NULL DEFAULT 1 COMMENT ''周期（周）''',
  'SELECT ''skip: period_weeks exists''');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;
```

```sql
-- 加索引：存在则跳过
SET @idx_exists = (
  SELECT COUNT(*) FROM information_schema.STATISTICS
  WHERE TABLE_SCHEMA = 'fitness_management'
    AND TABLE_NAME = 't_training_schedule'
    AND INDEX_NAME = 'idx_is_primary'
);
SET @sql2 = IF(@idx_exists = 0,
  'CREATE INDEX idx_is_primary ON t_training_schedule (is_primary)',
  'SELECT ''skip: idx_is_primary exists''');
PREPARE stmt2 FROM @sql2; EXECUTE stmt2; DEALLOCATE PREPARE stmt2;
```

> 说明：`PREPARE/EXECUTE` 在 MySQL 5.6 可用；需确认执行账号有相应权限。若目标环境不允许动态 SQL，则退化为“先 SELECT 预检 → 人工确认 → 执行 ALTER”，并在台账记录预检结果。

### 4.3 执行方式与限制

- 当前项目**未配置 Flyway/Liquibase**（`pom.xml` 无相关依赖），脚本由人工在 MySQL 客户端执行；因此必须配套“预检 SQL + 执行记录 + 验证 SQL”。
- **DDL 自动提交**：MySQL 的 `ALTER/CREATE` 不能回滚；一个脚本中途失败会留下部分对象。因此每个语句都必须幂等，失败后“修复前进/重跑”，而不是假设事务回滚。
- **DML 回填**可放事务，但不要与 DDL 混在一个事务期望里。
- 执行窗口：低峰期；先备份；先测试库演练；生产库执行时记录开始/结束时间与执行人。
- **不在业务代码启动时自动执行迁移**；不引入 `spring.sql.init` 自动跑脚本（避免误执行）。

### 4.4 执行记录

每个脚本执行后记录：

| 字段 | 内容 |
|---|---|
| 版本/脚本 | V3__create_training_template.sql |
| SHA256 | `Get-FileHash` 结果 |
| 执行人/时间 | — |
| 目标库/实例 | `fitness_management` @127.0.0.1:3306 |
| 执行前基线 | 8 表 `COUNT(*)`、关键行校验和 |
| 预检结果 | 对象是否已存在 |
| 执行结果 | 成功/失败/跳过 |
| 验证结果 | 表/列/索引/数据校验 |
| 回滚/补救 | 无（新增）；失败处理说明 |
| 备注 | 差异与待确认 |

**设计建议**：可在 V3 中附带创建 `t_schema_migration`（version、script、checksum、executed_at、result、remark）作为机器可读台账；若 Lead 不希望新增管理表，则使用 `docs/design/` 下的 Markdown 台账。该表本身也必须 `CREATE TABLE IF NOT EXISTS`，不占用新版本号。

### 4.5 回滚原则

- **新增优先，不回滚已有数据**：新增表/列/索引默认保留；功能回退用代码开关/停用，不删列。
- **禁止 DROP/TRUNCATE**：包括“回滚时删除新表”。如确实需要清理，必须单独评审并获得用户书面确认，且只针对本次新增对象。
- **失败处理**：停止后续脚本 → 记录失败语句与已生效对象 → 用预检查明部分状态 → 修复脚本（幂等）→ 重跑 → 验证。不得用 `DELETE` 清表“重来”。
- **整库恢复**：仅当数据被污染且无法修复时，使用迁移前备份恢复到**新库**验证，经用户确认后再切换；恢复过程不得覆盖正式库。

---

## 5. 阶段迁移计划（阶段 1—10）

> 阶段 11 为全链路验收，无 DDL。阶段编号与《数据库详细设计》第 4 节对齐；阶段 3/9 是否引入新表存在待确认点（Q-01）。
>
> **设计建议**：阶段 3 只做“执行交互 + 会话 API 契约”，V7 仍在阶段 5；若要求阶段 3 即持久化逐组，则 V7 提前，V8—V11 版本号顺延，并同步更新本表与测试方案。

| 阶段 | 脚本 | 新增表 | 新增字段 | 新增索引 | 数据回填 | 依赖 |
|---|---|---|---|---|---|---|
| 1 模板/动作库 | `V3__create_training_template.sql` | `t_training_template`、`t_training_template_item` | 见 5.1 | `idx_user_id`、`idx_template_type`、`idx_training_goal`；item `idx_template_id`、`idx_action_id` | 系统模板种子 + 动作种子/映射；个人模板无 | 动作库可读；建议先 V4 再加种子字段 |
| 1 模板/动作库 | `V4__extend_training_action.sql` | 无 | `action_type`、`weight_type`、`is_active` | `idx_action_type`、`idx_is_active` | 存量 4 条：`action_type=1`、`weight_type=0`、`is_active=1` | 无 |
| 2 安排/记录扩展 | `V5__extend_training_schedule.sql` | 无 | 安排：`training_goal`、`period_weeks`、`weekly_frequency`、`is_primary`、`source_template_id`、`source_schedule_id`、`early_end`、`early_end_time`、`archived_time`、`deleted`、`remark`；item：`action_name_snapshot`、`combo_type`、`combo_group_id`、`rest_seconds`、`combo_config_json`、`deleted`；记录：`session_id`、`source_type`、`schedule_name_snapshot`、`action_name_snapshot`、`weight_type`、`completed`、`duration_seconds` | 安排 `idx_is_primary`、`idx_deleted`、`idx_source_template_id`；item `idx_combo_group_id`、`idx_deleted`；记录 `idx_session_id`、`idx_source_type`、`idx_user_date` | 安排 3 行：`period_weeks=1`、`is_primary=0`、`early_end=0`、`deleted=0`；item 1 行：`combo_type=0`、`rest_seconds=0`、`deleted=0`、动作名快照；记录 10 行：`source_type=0`、`completed=1`、`session_id=NULL` | V3 无强依赖；建议 V3/V4 先完成 |
| 3 执行交互 | 无（设计建议） | 无 | 无 | 无 | 无 | 依赖阶段 2 安排/记录可读 |
| 4 日程/日历 | `V6__create_schedule_day_override.sql` | `t_training_schedule_day_override` | 见 5.4 | `idx_schedule_id`、`idx_origin_date` | 无（新表） | V5 |
| 5 会话/逐组 | `V7__create_training_session.sql` | `t_training_session`、`t_training_session_action`、`t_training_set_record` | 见 5.5 | `idx_user_date`、`idx_schedule_id`、`idx_status`；`idx_session_id`、`idx_action_id`；`idx_session_action_id`、`idx_user_action`、`idx_completed` | 无（新表） | V5 |
| 6 记录兼容 | `V8__extend_training_record_session.sql` | 无 | 记录相关字段已在 V5 添加；V8 只做快照/来源回填（**设计建议**） | 复核 `idx_session_id`/`idx_source_type` | 回填 `action_name_snapshot`/`schedule_name_snapshot`；`source_type` 复核；不虚构会话 | V5/V7 |
| 7 PR/统计 | `V9__create_training_pr.sql` | `t_training_pr`（可选缓存） | 见 5.7 | `uk_user_action_type`、`idx_achieved_time` | 可由修复任务重建；不要求一次性回填 | V7 |
| 8 AI 报告 | `V10__create_ai_tables.sql` | `t_ai_user_consent`、`t_ai_analysis_report`、`t_ai_suggestion`、`t_ai_suggestion_apply_history` | 见 5.8 | 见 5.8 | 无 | V7（报告引用安排/记录，但无 FK） |
| 9 AI 建议 | 无（复用 V10） | 无 | 无 | 无 | 无 | V10 |
| 10 备份 | `V11__create_backup_log.sql` | `t_data_backup_log`（可选） | 见 5.9 | `idx_user_id`、`idx_create_time` | 无 | 无 |

### 5.0 与交付阶段（D1—D8）的映射

《FitLife 系统总体架构设计》采用 **8 个交付阶段**，本表采用 **10 个迁移阶段 + 阶段 11 验收**，两者不是同一编号体系：

| 交付阶段（总体架构） | 本表迁移阶段 | 脚本 |
|---|---|---|
| D1 模板持久化与生成安排 | 1 | V3、V4 |
| D2 安排生命周期/多安排/冲突 | 2 | V5 |
| D3 会话、逐组、自由训练、记录 | 3、5、6 | V7、V8（3 无 DDL） |
| D4 漏练顺延/日历/统计 | 4 | V6（统计无 DDL） |
| D5 PR | 7 | V9 |
| D6 AI 分析/建议应用撤销 | 8、9 | V10（9 无 DDL） |
| D7 JSON 备份恢复 | 10 | V11 |
| D8 兼容清理/验收 | 11 | 无 |

> **执行要求**：阶段报告必须同时标注“交付阶段 Dx / 迁移阶段 y / 脚本 Vz”，禁止只写“阶段 1”造成歧义。API 设计文档中的“阶段 1”多指首批修复（权限、逻辑删除、日期格式、统计接口），不等同于本表阶段 1。

### 5.1 V3：模板表（建议字段）

`t_training_template`：`id, user_id(NULL=系统), template_type(1系统/2个人), name, description, training_goal, experience_level, equipment, weekly_frequency, difficulty, difficulty_reason, source_template_id, is_system, deleted, create_time, update_time`。
`t_training_template_item`：`id, template_id, action_id(NOT NULL), action_name_snapshot, training_day, planned_sets, planned_reps, planned_weight, sort_order, combo_type, combo_group_id, rest_seconds, combo_config_json, deleted, create_time, update_time`。

- `action_id` 必须真实；映射失败不落库。
- 系统模板 `user_id` 为 NULL 还是 0：S-01 写“0 或 NULL”，数据库详细设计写“NULL”；**待确认/统一为 NULL（设计建议）**，并在查询中同时兼容 `IS NULL`。
- 种子模板必须与动作种子/映射一起提交，不能只插模板。

### 5.2 V4：动作库扩展

- `action_type TINYINT NOT NULL DEFAULT 1`（0单侧/1双侧/2杠铃/3自重）
- `weight_type TINYINT NOT NULL DEFAULT 0`（0普通/1单侧哑铃/2双侧哑铃/3杠铃/4自重）
- `is_active TINYINT NOT NULL DEFAULT 1`
- 索引：`idx_action_type`、`idx_is_active`
- 存量 4 条回填默认值；不批量改 `is_public`；自重等语义需用户后续修正。

### 5.3 V5：安排/明细/记录扩展（最大脚本）

- 安排字段：`training_goal VARCHAR(50) NULL`、`period_weeks TINYINT NULL DEFAULT 1`、`weekly_frequency TINYINT NULL`、`is_primary TINYINT NOT NULL DEFAULT 0`、`source_template_id BIGINT NULL`、`source_schedule_id BIGINT NULL`、`early_end TINYINT NOT NULL DEFAULT 0`、`early_end_time DATETIME NULL`、`archived_time DATETIME NULL`、`deleted TINYINT NOT NULL DEFAULT 0`、`remark VARCHAR(255) NULL`。
- item 字段：`action_name_snapshot VARCHAR(100) NULL`、`combo_type TINYINT NOT NULL DEFAULT 0`、`combo_group_id BIGINT NULL`、`rest_seconds INT NOT NULL DEFAULT 0`、`combo_config_json TEXT NULL`、`deleted TINYINT NOT NULL DEFAULT 0`。
- 记录字段：`session_id BIGINT NULL`、`source_type TINYINT NOT NULL DEFAULT 0`、`schedule_name_snapshot VARCHAR(100) NULL`、`action_name_snapshot VARCHAR(100) NULL`、`weight_type TINYINT NOT NULL DEFAULT 0`、`completed TINYINT NULL DEFAULT 1`、`duration_seconds INT NULL`。
- 索引：安排 `idx_is_primary`、`idx_deleted`、`idx_source_template_id`；item `idx_combo_group_id`、`idx_deleted`；记录 `idx_session_id`、`idx_source_type`、`idx_user_date`。
- **注意**：V5 语句多，建议按“安排列 → item 列 → 记录列 → 索引 → 回填”分段执行，每段验证；版本号仍为一个 V5。若拆成 V5a/V5b，需在台账中登记，避免与后续版本冲突。

### 5.4 V6：单日调整表

`t_training_schedule_day_override`：`id, user_id, schedule_id, origin_date, target_date(NULL=跳过), change_type(1顺延/2交换/3跳过/4手动指定), status(1生效/0撤销), remark, deleted, create_time, update_time`；索引 `idx_schedule_id`、`idx_origin_date`。

### 5.5 V7：会话/会话动作/逐组

- `t_training_session`：`id, user_id, session_date, schedule_id(NULL), start_time, end_time, duration_seconds, rest_seconds_total, status(0进行中/1已完成/2已中断), note, end_reason, deleted, create_time, update_time`；索引 `idx_user_date(user_id, session_date)`、`idx_schedule_id`、`idx_status`。
- `t_training_session_action`：`id, user_id, session_id, action_id, schedule_item_id, sort_order, planned_sets, planned_reps, planned_weight, rest_seconds, status, deleted, create_time, update_time`；索引 `idx_session_id`、`idx_action_id`。
- `t_training_set_record`：`id, user_id, session_id, session_action_id, action_id, schedule_id, schedule_item_id, set_index, planned_weight, planned_reps, actual_weight, actual_reps, weight_type, completed, completed_time, rest_seconds, note, deleted, create_time, update_time`；索引 `idx_session_id`、`idx_session_action_id`、`idx_user_action(user_id, action_id)`、`idx_completed`。
- 有效组判定（S-13）：`completed=1 AND actual_reps>0 AND (weight_type=4 OR actual_weight>0)`。

### 5.6 V8：记录回填/快照

- V5 已加字段；V8 **只做数据回填与校验**，不重复加列（避免“两处都加”导致脚本冲突）。
- 回填 `action_name_snapshot`（关联动作表，名称为空才填）、`schedule_name_snapshot`（关联安排表）；不覆盖已有快照。
- `source_type` 默认 0；`completed` 默认 1；`session_id` 保持 NULL；不虚构会话/逐组。
- **文档需同步**：数据库详细设计把“记录字段”列在 V5，V8 又写“记录表回填 source_type=0”；本方案明确 V8 不重复 DDL，避免执行时因列已存在而失败。

### 5.7 V9：PR 缓存表（可选）

`t_training_pr`：`id, user_id, action_id, pr_type(1最大重量/2同重量最大次数/3单组训练量/4单次训练总量/5估算1RM), pr_value DECIMAL(10,2), weight_type, achieved_time, source_set_id, source_record_id, deleted, create_time, update_time`；索引 `uk_user_action_type(user_id, action_id, pr_type)`、`idx_achieved_time`。
- PR 默认实时计算；缓存可重建；不作为唯一事实来源。

### 5.8 V10：AI 四表

`t_ai_user_consent`（`uk_user_id`）、`t_ai_analysis_report`（快照 `LONGTEXT`、状态、模型、可信度；`idx_user_id`、`idx_user_status`、`idx_create_time`）、`t_ai_suggestion`（`idx_report_id`、`idx_user_id`）、`t_ai_suggestion_apply_history`（`idx_user_id`、`idx_schedule_id`）。
- MySQL 5.6 无 JSON 类型，统一 TEXT/LONGTEXT 存 JSON 字符串。
- 限流依赖 `t_ai_analysis_report` 成功记录计数，不建额外限流表。

### 5.9 V11：备份日志（可选）

`t_data_backup_log`：`id, user_id, operation(1导出/2导入), file_name, file_size, backup_version, result, message, create_time`；索引 `idx_user_id`、`idx_create_time`。

---

## 6. 迁移脚本清单与依赖顺序

### 6.1 执行顺序（建议）

```text
V4 (动作库字段)
  └─> V3 (模板表 + 动作种子 + 模板种子)
        └─> V5 (安排/明细/记录扩展 + 回填)
              ├─> V6 (单日调整)
              ├─> V7 (会话/会话动作/逐组)
              │     ├─> V8 (记录快照/回填校验)
              │     ├─> V9 (PR 缓存，可选)
              │     └─> V10 (AI 四表)
              └─> (V11 备份日志，可独立)
```

- **V4 在 V3 前**的理由：V3 的动作种子可带 `action_type/weight_type`；若先 V3 后 V4，种子仍可插但类型取默认值，后续需再回填。**设计建议：V4 → V3 → V5**；若团队坚持 V3→V4，必须在 V3 种子中不依赖新字段，并在 V4 后补一次回填。
- V6/V7/V8/V9/V10 均依赖 V5；V9 还依赖 V7（来源组记录）；V10 建议在 V7 之后（报告引用会话/组）。
- V11 与业务表无强依赖，可在阶段 10 执行。

### 6.2 每个脚本的固定检查清单

| 步骤 | 内容 |
|---|---|
| 1 | 确认目标库/实例/版本（`SELECT VERSION(), DATABASE()`），确认不在错误库执行 |
| 2 | 读取脚本 SHA256，登记版本 |
| 3 | 执行 `information_schema` 预检（表/列/索引是否存在） |
| 4 | 记录 8 表 `COUNT(*)` 与历史 8 条校验和 |
| 5 | 分段执行；每段后验证对象存在、类型/默认值正确 |
| 6 | 执行回填；验证受影响行数与预期一致（安排 3、item 1、记录 10） |
| 7 | 验证历史数据未变（`t_training_plan` 2、`t_training_record` ID 1—8 逐字段） |
| 8 | 记录执行结果与异常；失败则停止并进入修复流程 |
| 9 | 更新迁移台账与阶段报告 |

### 6.3 脚本文件规范

- 位置：`backend/src/main/resources/db/migration/`（与 V1/V2 一致）；若希望与代码解耦，可另建 `database/migration/`，但**同一版本只能有一份权威脚本**，避免再次出现两个 V2。
- 命名：`V<序号>__<动作>_<对象>.sql`；序号连续；不跳号。
- 头部注释：目的、依赖、影响表、是否回填、执行前置、验证 SQL、作者/日期。
- 禁止：`DROP`、`TRUNCATE`、无 `WHERE` 的 `DELETE/UPDATE`、`ALTER ... IF NOT EXISTS`、`CREATE INDEX IF NOT EXISTS`、MySQL 5.7+ JSON/窗口函数。
- 每个脚本末尾附**只读验证 SQL**（`information_schema` + `COUNT(*)`），不附清理语句。

---

## 7. 数据回填方案

### 7.1 旧训练记录（当前 10 行；历史 8 行）

| 字段 | 回填值 | 范围/条件 | 注意 |
|---|---|---|---|
| `source_type` | `0`（历史聚合） | 所有存量行（V5 加列默认 0 即生效） | 当前 10 行都会是 0；其中 9—10 是测试聚合，也按聚合处理 |
| `completed` | `1` | 所有存量行 | 旧记录视为已完成聚合；不据此生成会话/逐组 |
| `session_id` | `NULL` | 所有存量行 | 不虚构会话 |
| `schedule_name_snapshot` | 按 `schedule_id` 关联安排名回填；为空则 NULL | 仅 `schedule_id` 非空且快照为空 | 名称可能已损坏（如 `????`），不要“修复”为编造名称 |
| `action_name_snapshot` | 按 `action_id` 关联动作名回填 | 仅快照为空 | 现有动作名为 `1`—`4`，快照即原值 |
| `weight_type` | `0` | 所有存量行 | 旧记录无类型信息；统计按普通口径，报告中说明局限 |
| `duration_seconds` | `NULL` | 所有存量行 | 旧记录无会话时长 |
| `plan_id`/`plan_action_id` | **不改** | 所有行 | 历史兼容核心；禁止 UPDATE |

**验证**：

```sql
SELECT COUNT(*) FROM t_training_record;                       -- 期望 10
SELECT COUNT(*) FROM t_training_record WHERE source_type=0;   -- 期望 10
SELECT COUNT(*) FROM t_training_record WHERE plan_id IS NOT NULL; -- 期望 8
SELECT COUNT(*) FROM t_training_record WHERE session_id IS NOT NULL; -- 期望 0（回填后）
SELECT id, plan_id, plan_action_id, record_date, sets, reps, weight
FROM t_training_record WHERE id <= 8 ORDER BY id;             -- 与基线逐字段一致
```

### 7.2 训练安排（当前 3 行）

| 字段 | 回填值 | 注意 |
|---|---|---|
| `period_weeks` | `1` | 不推断原周期；设计默认 1 周 |
| `is_primary` | `0` | 不擅自指定主安排 |
| `early_end` | `0` | 存量不标提前结束 |
| `early_end_time`/`archived_time` | `NULL` | — |
| `deleted` | `0` | 存量均视为有效 |
| `training_goal`/`weekly_frequency` | `NULL` | 无可靠来源，不编造 |
| `schedule_name`/`start_date`/`end_date`/`status` | **不改** | 即使名称为 `????` 也不改 |

验证：`SELECT COUNT(*) FROM t_training_schedule;` 期望 3；`SELECT COUNT(*) WHERE period_weeks=1 AND is_primary=0 AND early_end=0 AND deleted=0;` 期望 3。

### 7.3 安排动作（当前 1 行）

- `combo_type=0`、`combo_group_id=NULL`、`rest_seconds=0`、`combo_config_json=NULL`、`deleted=0`。
- `action_name_snapshot`：关联 `t_training_action.name` 回填；不改 `planned_*`/`training_day`/`sort_order`。
- 验证：`COUNT(*)=1`；`COUNT(*) WHERE combo_type=0 AND deleted=0` = 1。

### 7.4 动作库（当前 4 行）

- `action_type=1`（双侧，默认）、`weight_type=0`（普通）、`is_active=1`。
- **不批量设置 `is_public=1`**；现有 4 条仍为私有。
- 若后续建系统动作种子，使用 `user_id=0` + `is_public=1`（注意：动作表 `user_id` 为 NOT NULL，故系统动作用 0；模板表系统模板用 NULL，二者口径不同），并单独验证不影响现有 4 条。

### 7.5 旧系统模板 → `t_training_template` 种子（重点风险）

**目标**：把后端硬编码的 3 套模板（`tpl-3day`/`tpl-4day`/`tpl-5day`）迁移为系统模板（`template_type=1`、`user_id=NULL` 或 0），动作明细必须映射到真实 `action_id`。

**现状障碍**：

- 硬编码模板的动作名是“平板卧推/哑铃飞鸟/杠铃深蹲/引体向上/硬拉……”等。
- 现有动作库只有 4 条，名称为 `1`、`2`、`3`、`4`，且均为用户私有。
- 因此按名称匹配**没有任何一条能命中**；若 `action_id` 为 NOT NULL，模板种子会全部失败。

**建议方案（设计建议，需用户确认动作种子清单）**：

1. **先建系统动作种子**：从 3 套硬编码模板提取去重动作名（约 17 个，具体以代码为准），以 `user_id=0`、`is_public=1`、`is_active=1` 插入 `t_training_action`；`action_type/weight_type` 按动作语义给出默认值（如杠铃动作 `weight_type=3`、自重动作 `weight_type=4`）。
2. 幂等插入：`WHERE NOT EXISTS (SELECT 1 FROM t_training_action WHERE name=? AND is_public=1 AND user_id=0 AND deleted=0)`；避免重复。
3. **再插系统模板 + item**：按名称查刚建的系统动作 ID；所有 item 的 `action_id` 必须非空；任一失败则**整个模板种子事务回滚**，不插入半套模板。
4. 若用户不同意新增系统动作，则 V3 只建表，不插模板；在迁移报告中列出“模板种子未完成”，阶段 1 的 T-01/T-02 用测试模板验证，不能宣称“3 套模板已迁移”。
5. 禁止用 `action_id=1` 之类的占位值硬凑；禁止按名称模糊匹配（如“卧推”匹配到“上斜卧推”）。

**验收**：

```sql
SELECT COUNT(*) FROM t_training_template WHERE template_type=1 AND deleted=0; -- 期望 3（若执行种子）
SELECT COUNT(*) FROM t_training_template_item i
LEFT JOIN t_training_action a ON a.id=i.action_id
WHERE i.deleted=0 AND a.id IS NULL; -- 期望 0
```

### 7.6 用户/目标/旧计划

- `t_user`：只加可空偏好列，不回填敏感信息；AI 授权用独立表。
- `t_goal`：不改结构；权限修复在代码阶段。
- `t_training_plan`/`t_plan_action`：不回填、不补明细、不迁移为模板/安排；保持只读。

---

## 8. 风险清单与缓解

| 编号 | 风险 | 可能性/影响 | 触发信号 | 缓解措施 |
|---|---|---|---|---|
| R-01 | 字符集不一致导致中文/emoji 继续损坏 | 高/高 | 新数据 HEX 出现 `3F`；页面 `????` | 迁移前按第 11 节修连接配置；T-24 验证；已损坏数据不转换 |
| R-02 | 模板种子动作映射全部失败 | 高/高 | V3 插入 item 时 `action_id` 为空/0 条模板 | 先建系统动作种子；事务回滚；无映射则只建表不插种子 |
| R-03 | MySQL 5.6 不支持 `IF NOT EXISTS` 导致脚本中断 | 高/中 | `ERROR 1064` | 统一 `information_schema` 预检 + `PREPARE` 模板；禁止旧写法 |
| R-04 | 两个 V2 / 版本漂移，重复执行加列失败 | 高/中 | `Duplicate column name` | 固定权威脚本清单；V3 起不重跑旧脚本；台账记录校验和 |
| R-05 | DDL 自动提交，失败留下半套结构 | 中/高 | 执行中途报错 | 分段执行、每段幂等、先测试库演练；失败修复前进，不删表 |
| R-06 | 安排逻辑删除只加列、代码仍物理删 | 高/高 | 删除安排后行消失/记录仍在但安排不可查 | 阶段 2 同步改实体/Service；T-03/T-10 验证；未改前不宣称满足 S-06 |
| R-07 | 日期边界漏结束日 | 高/中 | 结束日 08:00 记录查不到 | 改为 `>= start 00:00 AND < end+1天`；T-23 回归 |
| R-08 | 重量类型/Double↔BigDecimal 转换误差 | 中/中 | 统计小数偏差、1RM 不一致 | 新表 `DECIMAL(6,2)` + BigDecimal；旧字段保留 Double；服务层统一转换；T-12/T-13 |
| R-09 | `plan_id` 可空兼容被破坏 | 中/高 | 新记录插入失败/旧查询 500 | 不改旧列约束；新代码允许 null；T-09/T-22 |
| R-10 | 并发下主安排不唯一/AI 重复应用 | 中/高 | 两个 `is_primary=1`；重复应用 | 后端事务内清除其他主标记；AI 应用加锁/状态校验；不依赖 DB 唯一索引 |
| R-11 | AI Key 缺失/超时/费用/限流失效 | 中/中 | 401/超时/账单异常 | Key 只放环境变量；60s 超时+1 次重试；限流按成功报告计数；测试用 Mock |
| R-12 | 大 JSON 导入内存/包大小/事务过大 | 中/高 | `max_allowed_packet` 错误、OOM、锁等待 | 限制文件大小；分批解析；事务边界；MySQL 5.6 调整 `max_allowed_packet` 需运维评审；T-20 大文件用例 |
| R-13 | 无 FK 导致孤儿数据 | 中/中 | item 指向不存在安排/记录指向不存在会话 | 应用层校验 + 定期一致性 SQL；不靠 FK |
| R-14 | 统计 mapper 缺失/前端 404 造成“测试假失败” | 高/中 | `/statistics/trend` 500；`/statistics/completion` 404 | 测试前修 B-01/B-02；报告中区分已知缺陷 |
| R-15 | 前端多写 `/api` 前缀造成 404 | 高/中 | 请求 `/api/api/...` | 统一 baseURL `/api`；代码审查；404 排查清单（第 10 节） |
| R-16 | 备份恢复误用 DROP 脚本破坏数据 | 低/致命 | 恢复 dump 含 `DROP TABLE` | `mysqldump --skip-add-drop-table`；恢复到新库验证；禁止直接覆盖正式库 |
| R-17 | 测试数据污染历史基线 | 高/中 | 历史 8 条被改/删 | 专用测试用户/独立测试库；测试前后 `COUNT(*)` + 逐行校验；禁止无 WHERE 操作 |
| R-18 | 动作库 4 条名称 `1`—`4` 无业务语义 | 高/中 | 模板/统计/PR 展示不可读 | 建系统动作种子；用户私有数据保留；不要批量改名旧数据 |

---

## 9. 回滚与备份策略

### 9.1 迁移前备份（必须）

```powershell
$ts = Get-Date -Format "yyyyMMdd_HHmmss"
$dump = "D:\software\毕业设计\backup\fitness_management_$ts.sql"
& "D:\database\mysql-5.6.21-winx64\bin\mysqldump.exe" `
  --user=root --password=$env:DB_PASSWORD --host=127.0.0.1 --port=3306 `
  --single-transaction --skip-add-drop-table --no-create-db `
  --default-character-set=utf8mb4 --routines --triggers `
  fitness_management > $dump
Get-FileHash $dump -Algorithm SHA256
```

- `--single-transaction`：InnoDB 一致性快照，减少锁表。
- `--skip-add-drop-table`：**备份文件不包含 `DROP TABLE`**，避免恢复时误删；这是本项目“不删旧表”的关键。
- `--no-create-db`：避免恢复时切库/建库；恢复到新库时手工 `CREATE DATABASE`（由 DBA/用户执行）。
- 备份文件放在 `backup/`，命名含时间；记录大小/SHA256；至少保留迁移前、每阶段前、验收前三个版本。
- 备份后做一次**恢复演练**：恢复到 `fitness_management_restore_<ts>` 新库，校验 8 表 `COUNT(*)` 与历史 8 条；验证后保留该库，不执行 `DROP`（清理由用户决定）。

### 9.2 失败处理流程

1. 立即停止后续脚本，不执行“再跑一次”直到查明失败语句。
2. 记录：脚本版本、失败语句、错误码、已生效对象、当前表结构、行数。
3. 判断：是“对象已存在”这类幂等可跳过错误，还是类型/数据/锁问题。
4. 修复：新增修复脚本（幂等）或调整执行顺序；**不修改已执行脚本**，不 `DROP` 已建对象。
5. 重跑：先预检，再执行；验证历史数据未变。
6. 若数据被污染：用备份恢复到新库比对，经用户确认后切换；不得直接覆盖正式库。

### 9.3 回滚说明（新增优先）

| 场景 | 回滚方式 |
|---|---|
| 新增表/列/索引 | **不回滚**；保留但代码不启用（feature flag/阶段开关）；确认无影响后再评估是否清理（需审批，禁止 DROP） |
| 回填数据错误 | 用备份中的对应行做**精确对照**，写修复脚本按主键更新回正确值；不整表重刷 |
| 脚本部分成功 | 依据 `information_schema` 查明已生效对象；补幂等语句继续，不删表重来 |
| 功能上线后异常 | 回退代码版本；数据库保持新增结构（旧代码通常可忽略新列）；不删列 |
| 数据严重污染 | 备份恢复到新库 → 校验 → 用户确认 → 切换；全程记录 |

### 9.4 禁止事项

- 禁止 `DROP TABLE/DATABASE`、`TRUNCATE`、无 `WHERE` 的 `DELETE/UPDATE`。
- 禁止用 `mysqldump` 默认的 `DROP TABLE` 语句直接恢复正式库。
- 禁止删除/修改 `t_training_plan`、`t_plan_action`、`t_training_record` 历史 8 条及旧字段。
- 禁止在业务启动时自动执行迁移脚本。

---

## 10. `/api/training-schedules` 404 历史问题复核清单

> 现有文档未记录该 404 的**唯一**根因；以下为逐层复核清单，不预设结论。历史上曾出现“数据库表未建/后端未重启/路径多前缀/代理配置”等多种表现，必须逐项排除。

| 层 | 检查项 | 命令/证据 | 正常表现 | 异常处理 |
|---|---|---|---|---|
| 1 进程/端口 | 8080 是否有后端监听 | `Get-NetTCPConnection -LocalPort 8080 -State Listen`；`Get-Process java` | 有 LISTENING | 启动后端；确认不是旧进程 |
| 2 启动日志 | Tomcat 端口与 context path | 日志 `Tomcat started on port(s): 8080 (http) with context path ''` | context path 为空 | 若配置了 `server.servlet.context-path`，所有 URL 要加前缀；当前 `application.yml` 未配置 |
| 3 Controller 映射 | 类/方法路径是否精确 | `@RequestMapping("/api/training-schedules")`；`@GetMapping` 等 | 运行时映射 `/api/training-schedules` | 检查是否重复 `/api`、大小写、尾斜杠、方法不匹配（405 不是 404） |
| 4 组件扫描 | Controller 是否在 `com.fitness` 包下 | `FitnessApplication` 的 `@SpringBootApplication` 扫描范围 | 能扫描到 | 包路径错误则整类不注册；看启动日志是否有映射 |
| 5 拦截器 | `/api/**` 是否拦截、是否误判 | `McvConfig.addInterceptors`；无 token 请求 | 无 token 返回 **401** | 401 不是 404；若 OPTIONS 预检被拦截，浏览器可能显示 CORS/网络错误 |
| 6 前端 baseURL | Axios `baseURL='/api'` | `frontend/src/api/index.js` | 代码里写 `/training-schedules` | 写 `/api/training-schedules` 会变成 `/api/api/...` → 404；**现有 `TrainingScheduleCreate.vue` 的模板请求即此问题** |
| 7 Vite 代理 | `/api` → `localhost:8080` | `vite.config.js` | 3000 与 8080 行为一致 | 检查 target、changeOrigin、是否 rewrite；后端若只监听 127.0.0.1，`localhost` 解析 IPv6 可能失败 |
| 8 直连对照 | 绕过前端直打后端 | `Invoke-WebRequest http://127.0.0.1:8080/api/training-schedules`（无 token） | 401 | 若 404：路由/上下文/进程问题；若 500：进入业务但 SQL 异常 |
| 9 数据库 | 表是否存在 | `SHOW TABLES LIKE 't_training_schedule';` | 存在 | 表不存在会导致 500（不是 404）；V1 未执行是历史原因之一 |
| 10 方法/路径 | HTTP 方法、尾斜杠、参数 | `GET` 集合；`POST` 创建；`/{id}` 详情 | 方法匹配 | `PUT` 打集合、`GET` 打创建路径会 405/404；`trainingDay` 必填缺失会 400 |
| 11 反向代理 | 是否有 nginx/其他网关 | `netstat`、浏览器 Network 面板 | 无额外前缀 | 若有网关，检查 `proxy_pass` 是否保留 `/api` |
| 12 浏览器缓存/旧包 | 前端是否为最新构建 | 强制刷新、看 Network 的 URL/文件名 | 请求路径正确 | 旧 `dist`/缓存可能仍请求旧路径 |

**最小排查顺序（建议）**：

```text
直连 8080 无 token -> 期望 401
  ├─ 404：查 context-path / Controller 映射 / 进程是否最新
  ├─ 500：查表是否存在 / Mapper / SQL
  └─ 401：后端路由正常 -> 带 token 再试
        └─ 200：后端正常 -> 查 3000 代理/前端 baseURL/多前缀
```

**结论**：当前代码中 `/api/training-schedules` 本身映射正确；历史 404 更可能来自“后端未启动/旧进程”“表未建导致 500 被误读”“前端多前缀（模板请求）”“代理/上下文”四类。复核时必须用“直连 8080 + 无 token 401”作为第一分叉点。

---

## 11. 字符编码问题复核与修复建议

### 11.1 现场证据（2026-11-11 只读）

| 项 | 值 |
|---|---|
| `@@character_set_server` / `@@collation_server` | `latin1` / `latin1_swedish_ci` |
| `@@character_set_database` / `@@collation_database` | `latin1` / `latin1_swedish_ci` |
| 表排序规则 | `utf8mb4_general_ci`（8 张表均如此） |
| `t_training_schedule.id=1.schedule_name` | `????`（HEX `3F3F3F3F`） |
| `t_training_record.id=9/10.note` | `??????`（HEX `3F3F3F3F3F3F`） |
| `t_user.id=1.username` | `测试1`（HEX `E6B58BE8AF9531`，正常 UTF-8） |
| 历史 8 条 note | ASCII/数字，无中文丢失 |

**结论**：

- 数据库/表本身是 `utf8mb4`，但**服务器/库默认是 `latin1`**；应用写入链路发生了不可逆的“转成 `?`”转换（`0x3F`）。
- 历史 8 条记录没有中文备注，**不受本次损坏影响**；损坏集中在测试期新增的 schedule 1 与 record 9/10。
- `0x3F` 是信息丢失后的问号，**无法通过 `CONVERT`/`UPDATE` 还原**；禁止尝试“修复”这些行。
- 根因尚未唯一确认：可能是 JDBC 连接字符集、Connector/J 5.1.49 行为、服务端默认字符集、或客户端工具；需按 11.2 逐项验证。

### 11.2 复核清单

| 层 | 检查 | 方法 | 期望 |
|---|---|---|---|
| JDBC URL | `characterEncoding`/`useUnicode`/`connectionCollation` | 检查 `application.yml`；当前为 `useUnicode=true&characterEncoding=utf-8` | 建议 `characterEncoding=UTF-8`；确认驱动版本支持 `connectionCollation`（5.1.49 需实测） |
| 驱动 | `com.mysql.jdbc.Driver`（5.1.x） | `pom.xml` `mysql.version=5.1.49` | 与 MySQL 5.6 兼容；注意 5.1 与 8.x 属性差异 |
| 连接会话 | 应用实际会话的 `character_set_client/connection/results` | 临时开启 MySQL general log，或加只读诊断接口（代码阶段，不在本阶段） | 应为 `utf8mb4` 或至少 `utf8`；不能是 `latin1` |
| 服务端 | `character_set_server` | `SHOW VARIABLES` | 当前 `latin1`；可改启动配置（需重启，非迁移脚本），但应先确保连接字符集正确 |
| 库/表 | 默认字符集/列字符集 | `information_schema` | 表已 `utf8mb4`；库默认 `latin1` 可后续评估改 `utf8mb4`（需备份与审批） |
| HTTP | 请求/响应 Content-Type | `application/json; charset=utf-8` | 前端 Axios 默认 JSON UTF-8；后端 Spring Boot 2.7 默认 UTF-8 |
| 前端 | `index.html` meta、构建编码 | 已有 `<meta charset="UTF-8">` | 保持 UTF-8；避免编辑器以 GBK 保存 |
| 数据 | 新写入 HEX 校验 | `SELECT HEX(name), CHAR_LENGTH(name), LENGTH(name)` | 中文 3 字节/字、emoji 4 字节；不能出现 `3F` |

### 11.3 修复建议（按优先级）

1. **先修连接配置（代码/配置阶段，不在本阶段执行）**：
   - JDBC URL 建议：`jdbc:mysql://127.0.0.1:3306/fitness_management?useUnicode=true&characterEncoding=UTF-8&connectionCollation=utf8mb4_general_ci&useSSL=false&serverTimezone=Asia/Shanghai&allowPublicKeyRetrieval=true`。
   - `connectionCollation` 在 Connector/J 5.1.49 的支持情况需实测；若不支持，至少确保 `characterEncoding=UTF-8`，并通过会话变量验证。
   - 增加显式编码配置（设计建议）：`server.servlet.encoding.charset=UTF-8`、`server.servlet.encoding.force=true`（Spring Boot 2.7 默认已 UTF-8，显式化便于排查）。
2. **验证应用会话**：不要只查 mysql 客户端会话；必须查应用连接池实际会话（general log/诊断接口）。客户端 `SHOW VARIABLES` 正常不代表应用正常。
3. **库/服务端默认字符集**：将 `character_set_server`/库默认改为 `utf8mb4` 属于运维变更，需评估重启、备份、其他库影响；**不纳入 V3—V11 迁移脚本**，单独审批执行。
4. **前端**：保持 `Content-Type: application/json; charset=utf-8`；避免手工拼接 GBK 字符串；导出 JSON 明确 UTF-8。
5. **数据修复策略**：
   - 历史 8 条：无需修复（无中文）。
   - schedule 1 / record 9—10：已损坏，保留并标记为测试数据；**不转换、不编造原名**。
   - 新数据：配置修复后重新造数验证；不要用旧损坏行做等值断言。
6. **回归**：T-24 使用中文 + emoji；验证 HTTP 响应、DB HEX、JSON 导出三处一致。

---

## 12. 迁移验收清单

### 12.1 每个脚本执行后

- [ ] 目标库/版本正确（`SELECT VERSION(), DATABASE()`）。
- [ ] 表/列/索引与设计一致（`information_schema`）。
- [ ] 类型/可空/默认值正确（尤其 `DECIMAL`、`TINYINT`、`DATETIME`）。
- [ ] 字符集/引擎正确（`utf8mb4`/InnoDB）。
- [ ] 回填行数与预期一致（安排 3、item 1、记录 10）。
- [ ] 历史数据未变（旧计划 2、记录 ID 1—8 逐字段）。
- [ ] 脚本可重复执行（再跑一次全部 skip/无变化）。
- [ ] 执行记录/校验和/验证 SQL 已归档。

### 12.2 阶段验收

| 阶段 | 必须通过 |
|---|---|
| 1 | 模板表/动作字段存在；动作种子与模板种子映射 0 孤儿；T-01/T-02/T-03/T-24 |
| 2 | 安排/明细/记录新列与索引；回填正确；逻辑删除代码适配；T-04/T-05/T-10/T-11 |
| 3 | 执行交互/契约；无结构变更 |
| 4 | override 表；T-06/T-14/T-15 |
| 5 | 会话三表；T-07/T-08 |
| 6 | 记录来源/快照；T-09/T-10/T-22 |
| 7 | PR 表/统计口径；T-12/T-13/T-23 |
| 8 | AI 四表；T-16/T-17 |
| 9 | 建议/撤销；T-18/T-19 |
| 10 | 备份日志；T-20 |
| 11 | 全链路/权限/历史；T-21 + 全量回归 |

### 12.3 迁移结论模板

```markdown
## 迁移执行结论（V<N>）
- 执行时间/执行人：
- 备份文件/SHA256：
- 执行前基线：t_training_record=__，t_training_plan=__，...
- 执行后基线：t_training_record=__，t_training_plan=__，...
- 新增对象：表__个、列__个、索引__个
- 回填行数：安排__、item__、记录__
- 历史数据：未变化 / 异常（说明）
- 失败/跳过：无 / 说明
- 验证 SQL 结果：通过 / 不通过
- 结论：通过 / 有条件通过 / 不通过
```

---

## 13. 待确认事项（阻塞/影响迁移）

| 编号 | 事项 | 影响 | 当前处理 |
|---|---|---|---|
| Q-01 | 阶段编号三套口径（D1—D8 / 迁移 1—10 / 测试 1—11）如何冻结；阶段 3 是否引入 V7（会话表） | 脚本顺序/版本号/测试阶段/任务分派 | 设计建议：D1—D8 为交付口径、T1—T11 为测试细分；V7 留迁移阶段 5；待 Lead 确认 |
| Q-02 | 系统模板 `user_id` 用 NULL 还是 0 | 种子/查询/唯一性 | 设计建议：NULL（与数据库详细设计一致），查询兼容两种 |
| Q-03 | 是否允许新增系统动作种子（约 17 个）及其名称/类型 | 模板种子能否成立 | 待用户确认清单；不确认则只建表不插模板 |
| Q-04 | 跳过在完成率分母的处理 | 统计/测试 | 设计建议：分子分母均剔除 |
| Q-05 | 备份范围是否含会话/组/PR/AI 元数据 | V11/导入导出 | 设计建议：V1 含模板+安排+会话/组/记录+配置，AI 仅元数据；阶段 10 冻结 |
| Q-06 | Bearer 前缀是否兼容 | 接口/联调 | 设计建议：拦截器同时兼容裸 token 与 Bearer；当前按裸 token |
| Q-07 | 是否建 `t_schema_migration` 台账表 | 执行记录方式 | 设计建议：建表（V3 内）或 Markdown 台账；二选一 |
| Q-08 | 库/服务端默认字符集是否改为 utf8mb4 | 编码修复范围/重启 | 设计建议：先修连接，再评估服务端；单独审批 |
| Q-09 | 已损坏测试数据是否保留 | 展示/基线 | 设计建议：保留并标记，不修复、不删除 |
| Q-10 | 是否允许测试使用独立 QA 库 | 测试安全/迁移验证 | 设计建议：允许；正式库只做只读/冒烟 |

---

## 14. 附：MySQL 5.6 迁移脚本骨架（示例）

```sql
-- V3__create_training_template.sql（示例骨架，不直接执行）
-- 目标：建模板表 + 系统模板种子（动作种子需先确认）
-- 兼容：MySQL 5.6.21；仅新增；无 DROP/TRUNCATE

CREATE TABLE IF NOT EXISTS t_training_template (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  user_id BIGINT NULL COMMENT '系统模板为NULL',
  template_type TINYINT NOT NULL DEFAULT 2 COMMENT '1系统/2个人',
  name VARCHAR(100) NOT NULL,
  description VARCHAR(500) NULL,
  training_goal VARCHAR(50) NULL,
  experience_level TINYINT NULL,
  equipment VARCHAR(255) NULL,
  weekly_frequency TINYINT NULL,
  difficulty TINYINT NULL,
  difficulty_reason VARCHAR(255) NULL,
  source_template_id BIGINT NULL,
  is_system TINYINT NOT NULL DEFAULT 0,
  deleted TINYINT NOT NULL DEFAULT 0,
  create_time DATETIME DEFAULT CURRENT_TIMESTAMP,
  update_time DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  INDEX idx_user_id (user_id),
  INDEX idx_template_type (template_type),
  INDEX idx_training_goal (training_goal)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS t_training_template_item (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  template_id BIGINT NOT NULL,
  action_id BIGINT NOT NULL,
  action_name_snapshot VARCHAR(100) NULL,
  training_day TINYINT NOT NULL DEFAULT 1,
  planned_sets INT NULL DEFAULT 3,
  planned_reps INT NULL DEFAULT 10,
  planned_weight DECIMAL(6,2) NULL DEFAULT 0.00,
  sort_order INT NULL DEFAULT 0,
  combo_type TINYINT NOT NULL DEFAULT 0,
  combo_group_id BIGINT NULL,
  rest_seconds INT NOT NULL DEFAULT 0,
  combo_config_json TEXT NULL,
  deleted TINYINT NOT NULL DEFAULT 0,
  create_time DATETIME DEFAULT CURRENT_TIMESTAMP,
  update_time DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  INDEX idx_template_id (template_id),
  INDEX idx_action_id (action_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 动作种子/模板种子：先用 information_schema/WHERE NOT EXISTS 幂等插入；
-- 任一 action 映射失败则整体回滚，不插入半套模板。
-- 验证：
-- SELECT COUNT(*) FROM t_training_template WHERE template_type=1 AND deleted=0;
-- SELECT COUNT(*) FROM t_training_template_item i LEFT JOIN t_training_action a
--   ON a.id=i.action_id WHERE i.deleted=0 AND a.id IS NULL;  -- 期望 0
```

> 正式脚本必须补充：头部元信息、逐语句预检、回填、验证 SQL、执行记录；不得直接复制本骨架到生产执行。

---

## 15. 结论

1. 现有系统**可以增量演进**：8 张表、旧字段、旧 8 条记录/2 条旧计划均可保留；无需推倒重建。
2. 主要风险不在“加表加列”，而在：**模板种子动作映射、逻辑删除代码未适配、字符集已损坏、日期边界、统计 mapper 缺失、权限缺口**。
3. V3 起必须统一“预检 + 幂等 + 执行记录 + 验证 + 不 DROP”的脚本规范；V1/V2 不重跑。
4. 迁移前必须重新快照（当前实际 10 条记录/3 条安排，不是文档里的 8/0），并以 `COUNT(*)` 为准。
5. 本方案不执行任何 DDL/DML；所有变更待阶段任务与用户确认后，以独立脚本落地。

