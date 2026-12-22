# FitLife 数据库详细设计

- **文档版本**：V1.0（总体设计稿）
- **编制日期**：2026-11-10
- **数据库**：`fitness_management`，MySQL **5.6.21**（InnoDB / utf8mb4）
- **依据**：现场数据库结构核查（2026-11-10）、`docs/12-数据库迁移执行报告.md`、`docs/design/FitLife 需求规格说明书.md`、`docs/design/FitLife 需求决策台账.md`
- **说明**：本文档仅设计，不执行任何 DDL。所有变更在对应开发阶段以独立迁移脚本落地，执行前用 `information_schema` 预检，禁止 DROP/TRUNCATE/删除历史数据。

---

## 1. 设计原则与 MySQL 5.6 约束

### 1.1 原则
1. **增量演进**：已有表不重建，只新增列/索引/新表；新列尽量可空或带默认值，保证旧数据可读。
2. **用户归属**：所有业务表直接或经关联链路具备 `user_id`，接口层强制按当前用户过滤。
3. **计划与实际分离**：模板/安排存计划值；会话/逐组/记录存实际值，两者不互相覆盖。
4. **逻辑删除优先**：新表统一 `deleted TINYINT DEFAULT 0`；删除安排不级联删除记录。
5. **快照可追溯**：历史记录/报告保存必要名称与输入快照，避免源数据变更导致历史失真。
6. **无外键**：沿用现有数据库风格（无 FK），一致性由应用层事务保障；仅建索引。
7. **金额/重量不用浮点**：新表重量统一 `DECIMAL(6,2)` + Java `BigDecimal`；旧 `t_training_record.weight` 保留 `DECIMAL(6,2)`（Java 侧 Double 映射，服务层转换）。
8. **时间语义**：日期用 `DATE`（训练日/开始结束日期），时刻用 `DATETIME`；统一 Asia/Shanghai；区间查询按自然日闭区间处理。

### 1.2 MySQL 5.6.21 硬性约束
- 支持：`CREATE TABLE IF NOT EXISTS`、`DATETIME DEFAULT CURRENT_TIMESTAMP`、`ON UPDATE CURRENT_TIMESTAMP`、InnoDB、utf8mb4、普通索引、`ALTER TABLE ... MODIFY`。
- **不支持**：`ALTER TABLE ... ADD COLUMN IF NOT EXISTS`、`CREATE INDEX IF NOT EXISTS`、`JSON` 列类型、窗口函数、`CHECK` 约束、`DEFAULT (表达式)`、生成列（部分）。
- 结论：迁移脚本一律“先查 `information_schema.COLUMNS / STATISTICS`，不存在再执行”；JSON 数据用 `TEXT`/`LONGTEXT` 字符串存储。

### 1.3 命名与类型规范
| 项 | 规范 |
|---|---|
| 表名 | `t_` 前缀 + 业务名，小写下划线 |
| 主键 | `id BIGINT AUTO_INCREMENT PRIMARY KEY` |
| 外键列 | `xxx_id BIGINT`（不建 FK，建索引） |
| 状态/枚举 | `TINYINT`，注释标注取值 |
| 金额/重量 | `DECIMAL(6,2)`（最大 9999.99kg，足够） |
| 文本 | 短文本 `VARCHAR(n)`，长文本 `TEXT`，快照 `LONGTEXT` |
| 时间 | `create_time DATETIME DEFAULT CURRENT_TIMESTAMP`、`update_time DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP` |
| 逻辑删除 | `deleted TINYINT DEFAULT 0`（0 正常 / 1 删除） |
| 索引命名 | `idx_<字段>` / `uk_<字段>` |

---

## 2. 现有表盘点（现场核查事实）

| 表 | 行数 | 现状 | 处理策略 |
|---|---:|---|---|
| `t_user` | 7 | 用户与身体资料 | 保留，扩展训练偏好字段 |
| `t_training_action` | - | 动作库（user_id/is_public） | 保留，扩展动作类型/重量类型/停用标记 |
| `t_training_plan` | 2 | 旧训练计划（含 snapshot_json） | **只读保留**，不再新增使用 |
| `t_plan_action` | 0 | 旧计划动作 | **只读保留** |
| `t_training_record` | 8 | 聚合级训练记录（plan_id 已可空，含 schedule_id/schedule_item_id） | 保留，新增会话/来源/快照字段 |
| `t_training_schedule` | 0 | 训练安排（最小字段） | 保留，扩展生命周期/周期/主安排/逻辑删除 |
| `t_training_schedule_item` | 0 | 安排动作（普通参数） | 保留，扩展组合参数/逻辑删除 |
| `t_goal` | - | 健身目标 | 保留不变 |

> 历史数据红线：`t_training_plan` 2 行、`t_training_record` 8 行历史数据、旧字段 `plan_id`/`plan_action_id` 不得删除、清空或篡改。
>
> **行数基线（2026-11-11 现场 `COUNT(*)` 复核，决策 S-19）**：`t_training_record=10`（8 条历史 + 2 条 2026-11-09 接口测试写入 id 9/10）、`t_training_schedule=3`（均为测试写入）、`t_training_schedule_item=1`、`t_training_plan=2`、`t_plan_action=0`、`t_training_action=4`、`t_user=7`。迁移/测试一律以执行时 `COUNT(*)` 为准，不使用 `table_rows` 估算。

---

## 3. 新增与扩展表设计

### 3.1 训练模板

#### 3.1.1 `t_training_template`（新增）
| 字段 | 类型 | 空 | 默认 | 说明 |
|---|---|---|---|---|
| id | BIGINT | 否 | AUTO | 主键 |
| user_id | BIGINT | 是 | NULL | 个人模板归属；系统模板为 NULL |
| template_type | TINYINT | 否 | 2 | 1=系统预设，2=个人 |
| name | VARCHAR(100) | 否 | - | 模板名称 |
| description | VARCHAR(500) | 是 | NULL | 描述 |
| training_goal | VARCHAR(50) | 是 | NULL | 增肌/减脂/力量提升/综合体能/基础训练 |
| experience_level | TINYINT | 是 | NULL | 1=初学者，2=中级，3=高级 |
| equipment | VARCHAR(255) | 是 | NULL | 所需器械（逗号分隔或 JSON 文本） |
| weekly_frequency | TINYINT | 是 | NULL | 每周训练频率（天/周） |
| difficulty | TINYINT | 是 | NULL | 1=轻松，2=适中，3=较高 |
| difficulty_reason | VARCHAR(255) | 是 | NULL | 难度简述 |
| source_template_id | BIGINT | 是 | NULL | 复制来源模板 ID |
| is_system | TINYINT | 否 | 0 | 冗余标记，与 template_type 一致 |
| deleted | TINYINT | 否 | 0 | 逻辑删除 |
| create_time | DATETIME | 是 | CURRENT_TIMESTAMP | - |
| update_time | DATETIME | 是 | CURRENT_TIMESTAMP ON UPDATE | - |

索引：`idx_user_id(user_id)`、`idx_template_type(template_type)`、`idx_training_goal(training_goal)`。

#### 3.1.2 `t_training_template_item`（新增）
| 字段 | 类型 | 空 | 默认 | 说明 |
|---|---|---|---|---|
| id | BIGINT | 否 | AUTO | 主键 |
| template_id | BIGINT | 否 | - | 模板 ID |
| action_id | BIGINT | 否 | - | **必须为真实动作 ID**（映射失败不落库） |
| action_name_snapshot | VARCHAR(100) | 是 | NULL | 动作名称快照 |
| training_day | TINYINT | 否 | 1 | 1-7 周内训练日 |
| planned_sets | INT | 是 | 3 | 计划组数 |
| planned_reps | INT | 是 | 10 | 计划次数 |
| planned_weight | DECIMAL(6,2) | 是 | 0.00 | 建议重量 |
| sort_order | INT | 是 | 0 | 动作顺序 |
| combo_type | TINYINT | 否 | 0 | 0普通/1超级组/2递减组/3循环 |
| combo_group_id | BIGINT | 是 | NULL | 组合分组标识 |
| rest_seconds | INT | 是 | 0 | 组间休息秒 |
| combo_config_json | TEXT | 是 | NULL | 组合参数 JSON 文本 |
| deleted | TINYINT | 否 | 0 | 逻辑删除 |
| create_time / update_time | DATETIME | 是 | CURRENT_TIMESTAMP / ON UPDATE | - |

索引：`idx_template_id(template_id)`、`idx_action_id(action_id)`。

---

### 3.2 训练安排（扩展现有表）

#### 3.2.1 `t_training_schedule` 新增列
| 字段 | 类型 | 空 | 默认 | 说明 |
|---|---|---|---|---|
| training_goal | VARCHAR(50) | 是 | NULL | 训练目标 |
| period_weeks | TINYINT | 是 | 1 | 周期 1-4 周 |
| weekly_frequency | TINYINT | 是 | NULL | 每周训练频率 |
| is_primary | TINYINT | 否 | 0 | 是否主安排（0/1，后端保证唯一） |
| source_template_id | BIGINT | 是 | NULL | 来源模板 |
| source_schedule_id | BIGINT | 是 | NULL | 复制来源安排 |
| early_end | TINYINT | 否 | 0 | 是否提前结束（0/1） |
| early_end_time | DATETIME | 是 | NULL | 提前结束时间 |
| archived_time | DATETIME | 是 | NULL | 归档时间 |
| deleted | TINYINT | 否 | 0 | 逻辑删除 |
| remark | VARCHAR(255) | 是 | NULL | 备注 |

索引新增：`idx_is_primary(is_primary)`、`idx_deleted(deleted)`、`idx_source_template_id(source_template_id)`。
状态沿用 `status`：`0=草稿,1=进行中,2=暂停,3=已完成,4=已归档`（存量默认 1，不回填改值）。

#### 3.2.2 `t_training_schedule_item` 新增列
| 字段 | 类型 | 空 | 默认 | 说明 |
|---|---|---|---|---|
| action_name_snapshot | VARCHAR(100) | 是 | NULL | 动作名称快照 |
| combo_type | TINYINT | 否 | 0 | 0普通/1超级组/2递减组/3循环 |
| combo_group_id | BIGINT | 是 | NULL | 组合分组标识 |
| rest_seconds | INT | 是 | 0 | 组间休息秒 |
| combo_config_json | TEXT | 是 | NULL | 组合参数 JSON 文本 |
| deleted | TINYINT | 否 | 0 | 逻辑删除 |

索引新增：`idx_combo_group_id(combo_group_id)`、`idx_deleted(deleted)`。

#### 3.2.3 `t_training_schedule_day_override`（可选，阶段 4 冻结）
单日调整/顺延/跳过记录，避免修改原始周计划与历史。
| 字段 | 类型 | 说明 |
|---|---|---|
| id | BIGINT | 主键 |
| user_id | BIGINT | 归属 |
| schedule_id | BIGINT | 安排 |
| origin_date | DATE | 原训练日 |
| target_date | DATE | 调整后日期（跳过时为空） |
| change_type | TINYINT | 1顺延/2交换/3跳过/4手动指定 |
| status | TINYINT | 1生效/0撤销 |
| remark | VARCHAR(255) | 备注 |
| deleted | TINYINT | 逻辑删除 |
| create_time / update_time | DATETIME | - |

索引：`idx_schedule_id(schedule_id)`、`idx_origin_date(origin_date)`。

---

### 3.3 训练执行（新增）

#### 3.3.1 `t_training_session`
| 字段 | 类型 | 空 | 默认 | 说明 |
|---|---|---|---|---|
| id | BIGINT | 否 | AUTO | 主键 |
| user_id | BIGINT | 否 | - | 归属 |
| session_date | DATE | 否 | - | 训练日期（自然日） |
| schedule_id | BIGINT | 是 | NULL | 关联安排，可空（自由训练） |
| start_time | DATETIME | 是 | NULL | 开始时间 |
| end_time | DATETIME | 是 | NULL | 结束时间 |
| duration_seconds | INT | 是 | 0 | 训练时长（可手动修正） |
| rest_seconds_total | INT | 是 | 0 | 休息累计（辅助） |
| status | TINYINT | 否 | 0 | 0进行中/1已完成/2已中断（冻结 S-18） |
| paused | TINYINT | 否 | 0 | 暂停标记 0/1（暂停不改变 status） |
| paused_seconds | INT | 是 | 0 | 累计暂停秒数（辅助） |
| note | VARCHAR(500) | 是 | NULL | 备注 |
| end_reason | VARCHAR(255) | 是 | NULL | 提前结束原因（可选） |
| deleted | TINYINT | 否 | 0 | 逻辑删除 |
| create_time / update_time | DATETIME | 是 | CURRENT_TIMESTAMP / ON UPDATE | - |

索引：`idx_user_date(user_id, session_date)`、`idx_schedule_id(schedule_id)`、`idx_status(status)`。

#### 3.3.2 `t_training_session_action`
| 字段 | 类型 | 空 | 默认 | 说明 |
|---|---|---|---|---|
| id | BIGINT | 否 | AUTO | 主键 |
| user_id | BIGINT | 否 | - | 归属 |
| session_id | BIGINT | 否 | - | 会话 |
| action_id | BIGINT | 否 | - | 动作 |
| schedule_item_id | BIGINT | 是 | NULL | 来源安排动作 |
| sort_order | INT | 是 | 0 | 顺序 |
| planned_sets | INT | 是 | NULL | 计划组数快照 |
| planned_reps | INT | 是 | NULL | 计划次数快照 |
| planned_weight | DECIMAL(6,2) | 是 | NULL | 计划重量快照 |
| rest_seconds | INT | 是 | 0 | 计划休息秒 |
| status | TINYINT | 否 | 0 | 0未开始/1进行中/2已完成 |
| deleted | TINYINT | 否 | 0 | 逻辑删除 |
| create_time / update_time | DATETIME | 是 | CURRENT_TIMESTAMP / ON UPDATE | - |

索引：`idx_session_id(session_id)`、`idx_action_id(action_id)`。

#### 3.3.3 `t_training_set_record`（逐组事实）
| 字段 | 类型 | 空 | 默认 | 说明 |
|---|---|---|---|---|
| id | BIGINT | 否 | AUTO | 主键 |
| user_id | BIGINT | 否 | - | 归属 |
| session_id | BIGINT | 否 | - | 会话 |
| session_action_id | BIGINT | 否 | - | 会话动作 |
| action_id | BIGINT | 否 | - | 动作（冗余便于统计） |
| schedule_id | BIGINT | 是 | NULL | 安排 |
| schedule_item_id | BIGINT | 是 | NULL | 安排动作 |
| set_index | INT | 否 | 1 | 组序号（从 1 开始） |
| planned_weight | DECIMAL(6,2) | 是 | NULL | 计划重量 |
| planned_reps | INT | 是 | NULL | 计划次数 |
| actual_weight | DECIMAL(6,2) | 是 | NULL | 实际重量（用户填写） |
| actual_reps | INT | 是 | NULL | 实际次数（用户填写） |
| weight_type | TINYINT | 否 | 0 | 0普通/1单侧哑铃/2双侧哑铃/3杠铃/4自重（快照） |
| completed | TINYINT | 否 | 0 | 是否完成（仅用户确认可置 1） |
| completed_time | DATETIME | 是 | NULL | 完成时间 |
| rest_seconds | INT | 是 | 0 | 本组后实际休息 |
| note | VARCHAR(255) | 是 | NULL | 备注 |
| deleted | TINYINT | 否 | 0 | 逻辑删除 |
| create_time / update_time | DATETIME | 是 | CURRENT_TIMESTAMP / ON UPDATE | - |

索引：`idx_session_id(session_id)`、`idx_session_action_id(session_action_id)`、`idx_user_action(user_id, action_id)`、`idx_completed(completed)`。

> 有效训练组（设计决策 S-13）：`completed=1 AND actual_reps>0 AND (weight_type=4 OR actual_weight>0)`。

---

### 3.4 训练记录扩展（现有表）

#### 3.4.1 `t_training_record` 新增列
| 字段 | 类型 | 空 | 默认 | 说明 |
|---|---|---|---|---|
| session_id | BIGINT | 是 | NULL | 关联训练会话（聚合来源） |
| source_type | TINYINT | 否 | 0 | 0历史聚合/1会话汇总/2自由训练 |
| schedule_name_snapshot | VARCHAR(100) | 是 | NULL | 安排名称快照（安排删除后仍可展示） |
| action_name_snapshot | VARCHAR(100) | 是 | NULL | 动作名称快照 |
| weight_type | TINYINT | 否 | 0 | 重量口径快照 |
| completed | TINYINT | 是 | 1 | 聚合是否完成（旧数据默认 1） |
| duration_seconds | INT | 是 | NULL | 会话汇总时长（可选） |

索引新增：`idx_session_id(session_id)`、`idx_source_type(source_type)`、`idx_user_date(user_id, record_date)`。
> 旧 8 条记录回填：`source_type=0`、`completed=1`；不改动 `plan_id`/`plan_action_id`。

---

### 3.5 动作库扩展（现有表）

`t_training_action` 新增列：
| 字段 | 类型 | 空 | 默认 | 说明 |
|---|---|---|---|---|
| action_type | TINYINT | 否 | 1 | 0单侧/1双侧/2杠铃/3自重 |
| weight_type | TINYINT | 否 | 0 | 0普通/1单侧哑铃/2双侧哑铃/3杠铃/4自重 |
| is_active | TINYINT | 否 | 1 | 1启用/0停用（删除前先停用） |

索引新增：`idx_action_type(action_type)`、`idx_is_active(is_active)`。

---

### 3.6 用户扩展（现有表）

`t_user` 新增列（训练偏好，用于模板推荐与 AI）：
| 字段 | 类型 | 空 | 默认 | 说明 |
|---|---|---|---|---|
| training_goal | VARCHAR(50) | 是 | NULL | 训练目标 |
| experience_level | TINYINT | 是 | NULL | 1初学者/2中级/3高级 |
| available_equipment | VARCHAR(255) | 是 | NULL | 可用器械 |
| weekly_frequency | TINYINT | 是 | NULL | 每周可训练天数 |
| ai_consent | TINYINT | 否 | 0 | 是否已授权 AI（也可用独立表） |
| ai_consent_time | DATETIME | 是 | NULL | 授权时间 |

> 也可采用独立 `t_ai_user_consent` 表；本文档按独立表设计（S-15），`t_user` 仅存训练偏好，避免授权版本与用户资料耦合。

---

### 3.7 PR 与统计辅助（新增）

#### 3.7.1 `t_training_pr`（可选缓存表）
| 字段 | 类型 | 说明 |
|---|---|---|
| id | BIGINT | 主键 |
| user_id | BIGINT | 归属 |
| action_id | BIGINT | 动作 |
| pr_type | TINYINT | 1最大重量/2同重量最大次数/3单组训练量/4单次训练总量/5估算1RM |
| pr_value | DECIMAL(10,2) | 纪录值 |
| weight_type | TINYINT | 重量口径 |
| achieved_time | DATETIME | 达成时间 |
| source_set_id | BIGINT | 来源组记录（可追溯） |
| source_record_id | BIGINT | 来源聚合记录（旧数据） |
| deleted | TINYINT | 逻辑删除 |
| create_time / update_time | DATETIME | - |

索引：`uk_user_action_type(user_id, action_id, pr_type)`（如启用缓存可用唯一索引）、`idx_achieved_time`。
> 设计决策 S-14：默认实时计算；缓存表可由修复任务重建，不作为唯一事实来源。

---

### 3.8 AI 模块（新增）

#### 3.8.1 `t_ai_user_consent`
| 字段 | 类型 | 说明 |
|---|---|---|
| id | BIGINT | 主键 |
| user_id | BIGINT | 归属（唯一） |
| consent | TINYINT | 1同意/0拒绝 |
| consent_version | VARCHAR(20) | 授权条款版本 |
| consent_time | DATETIME | 授权时间 |
| create_time / update_time | DATETIME | - |

索引：`uk_user_id(user_id)`。

#### 3.8.2 `t_ai_analysis_report`
| 字段 | 类型 | 说明 |
|---|---|---|
| id | BIGINT | 主键 |
| user_id | BIGINT | 归属 |
| report_no | VARCHAR(40) | 报告编号（可选） |
| period_start | DATE | 数据范围开始 |
| period_end | DATE | 数据范围结束 |
| schedule_id | BIGINT | 关联安排（可空） |
| data_from | DATE | 实际覆盖起始 |
| data_to | DATE | 实际覆盖结束 |
| record_count | INT | 有效记录数 |
| session_count | INT | 会话数 |
| effective_sets | INT | 有效组数 |
| credibility | TINYINT | 1较低/2一般/3较高 |
| credibility_reason | VARCHAR(255) | 低可信度原因 |
| model | VARCHAR(50) | 模型名 |
| status | TINYINT | 0生成中/1成功/2失败 |
| error_msg | VARCHAR(500) | 失败原因 |
| input_snapshot | LONGTEXT | 输入数据快照（脱敏 JSON） |
| report_json | LONGTEXT | AI 返回结构化报告 |
| report_markdown | LONGTEXT | 渲染文本（可选） |
| duration_ms | INT | 调用耗时 |
| deleted | TINYINT | 逻辑删除 |
| create_time / update_time | DATETIME | - |

索引：`idx_user_id(user_id)`、`idx_user_status(user_id, status)`、`idx_create_time(create_time)`。

#### 3.8.3 `t_ai_suggestion`
| 字段 | 类型 | 说明 |
|---|---|---|
| id | BIGINT | 主键 |
| user_id | BIGINT | 归属 |
| report_id | BIGINT | 来源报告 |
| suggestion_type | TINYINT | 1组数/2次数/3重量/4替换动作/5训练日/6频率 |
| target_type | TINYINT | 1安排/2安排动作 |
| target_id | BIGINT | 目标对象 ID |
| before_json | TEXT | 修改前参数 |
| after_json | TEXT | 修改后参数 |
| reason | VARCHAR(500) | 建议理由 |
| status | TINYINT | 0待选择/1已应用/2已忽略/3不合法 |
| invalid_reason | VARCHAR(255) | 不合法原因 |
| deleted | TINYINT | 逻辑删除 |
| create_time / update_time | DATETIME | - |

索引：`idx_report_id(report_id)`、`idx_user_id(user_id)`。

#### 3.8.4 `t_ai_suggestion_apply_history`
| 字段 | 类型 | 说明 |
|---|---|---|
| id | BIGINT | 主键 |
| user_id | BIGINT | 归属 |
| report_id | BIGINT | 报告 |
| schedule_id | BIGINT | 应用目标安排 |
| applied_items_json | TEXT | 实际调整项（含前后值） |
| raw_suggestion_json | TEXT | AI 原始建议快照 |
| apply_time | DATETIME | 应用时间 |
| undo_status | TINYINT | 0可撤销/1已撤销/2不可撤销 |
| undo_time | DATETIME | 撤销时间 |
| create_time / update_time | DATETIME | - |

索引：`idx_user_id(user_id)`、`idx_schedule_id(schedule_id)`。

---

### 3.9 备份日志（可选，新增）

`t_data_backup_log`：
| 字段 | 类型 | 说明 |
|---|---|---|
| id | BIGINT | 主键 |
| user_id | BIGINT | 归属 |
| operation | TINYINT | 1导出/2导入 |
| file_name | VARCHAR(255) | 文件名 |
| file_size | BIGINT | 字节数 |
| backup_version | VARCHAR(20) | 备份版本 |
| result | TINYINT | 1成功/0失败 |
| message | VARCHAR(500) | 结果说明 |
| create_time | DATETIME | 时间 |

索引：`idx_user_id(user_id)`、`idx_create_time(create_time)`。

---

## 4. 迁移脚本规划（阶段对应）

> 版本号接续已有 V1（建安排表）、V2（记录加 schedule 字段）。每个脚本必须：①执行前 `information_schema` 预检；②只做新增；③记录执行结果；④附验证 SQL。

| 阶段 | 脚本（建议命名） | 内容 | 依赖 |
|---|---|---|---|
| 阶段1 | `V3__create_training_template.sql` | 建 `t_training_template`、`t_training_template_item`；种子系统模板数据（动作按名称匹配真实 action_id） | 动作库已有数据 |
| 阶段1 | `V4__extend_training_action.sql` | 动作表加 `action_type/weight_type/is_active` 及索引；回填默认值 | - |
| 阶段2 | `V5__extend_training_schedule.sql` | 安排表加生命周期/周期/主安排/逻辑删除等列与索引；安排动作表加组合参数/逻辑删除；`t_training_record` 加 session/source/snapshot 列 | V3 无需 |
| 阶段4 | `V6__create_schedule_day_override.sql` | 建单日调整表 | V5 |
| 阶段5 | `V7__create_training_session.sql` | 建会话/会话动作/逐组记录三表 | V5 |
| 阶段6 | `V8__extend_training_record_session.sql` | 记录表回填 `source_type=0`、历史快照（可选） | V5/V7 |
| 阶段7 | `V9__create_training_pr.sql` | 建 PR 缓存表（可选） | V7 |
| 阶段8 | `V10__create_ai_tables.sql` | 建授权/报告/建议/应用历史表 | V7 |
| 阶段10 | `V11__create_backup_log.sql` | 建备份日志表 | - |

> 注：阶段编号与《总体设计方案》第十七章一致；若阶段合并/调整，脚本版本号顺延并更新本文档。

---

## 5. 数据回填与兼容

| 对象 | 回填规则 | 说明 |
|---|---|---|
| `t_training_schedule` 存量行 | `period_weeks=1`、`is_primary=0`、`early_end=0`、`deleted=0` | 不修改 status/名称/日期 |
| `t_training_schedule_item` 存量行 | `combo_type=0`、`rest_seconds=0`、`deleted=0`；`action_name_snapshot` 按动作表回填 | 不改参数 |
| `t_training_record` 存量 8 行 | `source_type=0`、`completed=1`、`session_id=NULL`；`action_name_snapshot`/`schedule_name_snapshot` 按现有动作/安排可回填 | 不虚构逐组/会话；保留 plan_id |
| `t_training_action` 存量行 | `action_type=1`（默认双侧）、`weight_type=0`（普通）、`is_active=1` | 允许用户后续修正 |
| 系统模板种子 | 由硬编码 3 套模板生成 `t_training_template` + item；动作名称 → action_id 映射 | 映射失败动作列入迁移报告，建议补建或人工确认 |

---

## 6. 索引与查询设计要点

1. 记录查询：`idx_user_id + idx_record_date`；范围查询按 `record_date >= start AND record_date < end+1天` 避免漏结束日。
2. 会话：`idx_user_date(user_id, session_date)` 支撑日历/最近训练。
3. 逐组：`idx_user_action(user_id, action_id)` 支撑 PR/动作历史；`idx_session_action_id` 支撑会话详情。
4. 安排：`idx_user_id`、`idx_status`、`idx_is_primary`；按日查询走 `training_day` 与日期推导，必要时 `idx_training_day`。
5. AI 报告：`idx_user_status` 支撑报告列表与限流计数。
6. 模板推荐：`idx_training_goal`、`idx_template_type`。

---

## 7. 安全与一致性约束（数据库层配合）

- 不使用外键；应用层在写操作中校验归属与引用一致性（安排属于用户、item 属于 schedule、session_action 属于 session、set 属于 session_action、action 存在）。
- 删除安排：只 `UPDATE deleted=1`，items 同步逻辑删除；记录表不级联；记录保留 `schedule_id` 与名称快照。
- 已完成数据锁定：会话 `status=1` 后，逐组/汇总记录不允许被安排编辑覆盖；仅允许用户显式修正本人记录（单独接口与审计）。
- AI 快照不可变：`input_snapshot`/`report_json` 落库后不随训练数据变化；撤销应用只回写目标安排参数，不回写报告。
- 备份导入：新 ID 重新生成，不覆盖现有行；失败事务回滚。

---

## 8. 验证 SQL 清单（迁移后使用，仅查询）

```sql
-- 版本与库
SELECT VERSION(); SELECT DATABASE();

-- 表存在性
SHOW TABLES LIKE 't_training_template%';
SHOW TABLES LIKE 't_training_session%';
SHOW TABLES LIKE 't_training_set_record';
SHOW TABLES LIKE 't_ai_%';
SHOW TABLES LIKE 't_data_backup_log';

-- 字段存在性（示例）
SELECT COLUMN_NAME, COLUMN_TYPE, IS_NULLABLE, COLUMN_DEFAULT
FROM information_schema.COLUMNS
WHERE TABLE_SCHEMA='fitness_management' AND TABLE_NAME='t_training_schedule'
  AND COLUMN_NAME IN ('period_weeks','is_primary','early_end','deleted');

-- 索引存在性
SELECT INDEX_NAME, COLUMN_NAME, NON_UNIQUE
FROM information_schema.STATISTICS
WHERE TABLE_SCHEMA='fitness_management' AND TABLE_NAME='t_training_record'
  AND INDEX_NAME IN ('idx_session_id','idx_source_type');

-- 历史数据完整性
SELECT COUNT(*) FROM t_training_plan;          -- 期望 2
SELECT COUNT(*) FROM t_training_record;        -- 期望 >= 8
SELECT COUNT(*) FROM t_training_record WHERE plan_id IS NOT NULL; -- 旧数据仍在
```

---

## 9. 与决策台账的对应

| 本文设计 | 决策编号 |
|---|---|
| 新表/扩展字段/删除策略 | S-01 ~ S-17 |
| 重量类型与有效组 | S-12、S-13 |
| PR 可追溯 | S-14 |
| AI 表与快照 | S-15 |
| MySQL 5.6 兼容 | S-17 |
| 逻辑删除/快照/事务 | C-27、A-02~A-08 |

> 本文为总体设计冻结稿；任何与现有数据库实际结构冲突之处，以现场核查结果为准，并在阶段迁移报告中记录差异。