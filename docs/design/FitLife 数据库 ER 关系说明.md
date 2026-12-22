# FitLife 数据库 ER 关系说明

- **文档版本**：V1.0（总体设计稿）
- **编制日期**：2026-11-10
- **数据库**：`fitness_management`（MySQL 5.6.21 / InnoDB / utf8mb4）
- **配套文档**：`FitLife 数据库详细设计.md`（字段字典与 DDL 设计）
- **说明**：本文描述实体关系、基数、归属链路与一致性约束。数据库**不建物理外键**，关系由应用层事务维护；图中箭头表示引用方向（子 → 父）。

---

## 1. 实体总览

### 1.1 实体清单与归属

| 域 | 实体（表） | 归属字段 | 说明 |
|---|---|---|---|
| 用户 | `t_user` | 自身 | 账号与身体资料 |
| 动作 | `t_training_action` | `user_id`（+`is_public`） | 系统公共动作 + 用户动作 |
| 目标 | `t_goal` | `user_id` | 健身目标 |
| 模板 | `t_training_template` | `user_id`（系统模板为 NULL） | 系统/个人模板 |
| 模板动作 | `t_training_template_item` | 经 `template_id` 归属 | 模板动作参数 |
| 安排 | `t_training_schedule` | `user_id` | 训练计划任务 |
| 安排动作 | `t_training_schedule_item` | 经 `schedule_id` 归属 | 安排动作参数 |
| 单日调整 | `t_training_schedule_day_override` | `user_id` | 顺延/交换/跳过（阶段4） |
| 会话 | `t_training_session` | `user_id` | 实际训练实例 |
| 会话动作 | `t_training_session_action` | `user_id` + `session_id` | 会话内动作 |
| 逐组记录 | `t_training_set_record` | `user_id` + `session_id` | 实际完成事实 |
| 训练记录 | `t_training_record` | `user_id` | 历史/汇总记录（兼容旧数据） |
| PR | `t_training_pr` | `user_id` | 个人纪录缓存（可选） |
| AI 授权 | `t_ai_user_consent` | `user_id` | 首次授权 |
| AI 报告 | `t_ai_analysis_report` | `user_id` | 分析报告与快照 |
| AI 建议 | `t_ai_suggestion` | `user_id` + `report_id` | 结构化建议 |
| AI 应用历史 | `t_ai_suggestion_apply_history` | `user_id` | 应用/撤销审计 |
| 备份日志 | `t_data_backup_log` | `user_id` | 导出导入记录 |

### 1.2 遗留实体（只读保留）
- `t_training_plan`（旧计划，2 行）与 `t_plan_action`（0 行）：不再参与新业务写入，仅兼容查询；`t_training_record.plan_id/plan_action_id` 保留。

---

## 2. 核心关系图（文字 ER）

```
t_user (1)
 ├─< t_goal (N)
 ├─< t_training_action (N)            [user_id + is_public]
 ├─< t_training_template (N)          [系统模板 user_id IS NULL]
 │     └─< t_training_template_item (N)   [template_id]
 ├─< t_training_schedule (N)
 │     ├─< t_training_schedule_item (N)   [schedule_id]
 │     ├─< t_training_schedule_day_override (N) [schedule_id]
 │     └─< t_training_session (N)         [schedule_id 可空=自由训练]
 │            ├─< t_training_session_action (N) [session_id]
 │            │      └─< t_training_set_record (N) [session_action_id]
 │            └─< t_training_set_record (N)        [session_id 直接归属]
 ├─< t_training_record (N)            [session_id 可空, 旧 plan_id 兼容]
 ├─< t_training_pr (N)                [action_id, source_set_id/source_record_id]
 ├─< t_ai_user_consent (1:1)
 ├─< t_ai_analysis_report (N)
 │     └─< t_ai_suggestion (N)        [report_id]
 ├─< t_ai_suggestion_apply_history (N) [report_id, schedule_id]
 └─< t_data_backup_log (N)

t_training_action (1) <── (N) t_training_template_item.action_id
t_training_action (1) <── (N) t_training_schedule_item.action_id
t_training_action (1) <── (N) t_training_session_action.action_id
t_training_action (1) <── (N) t_training_set_record.action_id
t_training_action (1) <── (N) t_training_record.action_id
t_training_action (1) <── (N) t_training_pr.action_id
```

---

## 3. 关系明细表

| 编号 | 父实体 | 子实体 | 关系 | 引用键 | 删除规则 | 说明 |
|---|---|---|---|---|---|---|
| R-01 | t_user | t_goal | 1:N | user_id | 逻辑删除用户时保留目标 | 目标独立模块 |
| R-02 | t_user | t_training_action | 1:N | user_id | 动作停用优先，不物理删 | 公共动作 is_public=1 |
| R-03 | t_user | t_training_template | 1:N | user_id（系统模板 NULL） | 模板逻辑删除，不影响安排 | 系统模板不可改原件 |
| R-04 | t_training_template | t_training_template_item | 1:N | template_id | 模板逻辑删除时 item 同步逻辑删除 | 动作必须真实 action_id |
| R-05 | t_user | t_training_schedule | 1:N | user_id | **逻辑删除**，不级联记录 | 多安排并行 |
| R-06 | t_training_schedule | t_training_schedule_item | 1:N | schedule_id | 随安排逻辑删除，不物理删 | 计划参数层 |
| R-07 | t_training_schedule | t_training_schedule_day_override | 1:N | schedule_id | 逻辑删除 | 单日调整/跳过 |
| R-08 | t_training_schedule | t_training_session | 1:N | schedule_id（可空） | 会话独立，不随安排删除 | 自由训练 schedule_id=NULL |
| R-09 | t_training_session | t_training_session_action | 1:N | session_id | 会话逻辑删除时保留事实 | 会话内动作 |
| R-10 | t_training_session_action | t_training_set_record | 1:N | session_action_id | 会话删除不物理删组记录 | 逐组事实 |
| R-11 | t_training_session | t_training_set_record | 1:N | session_id | 同上 | 便于按会话聚合 |
| R-12 | t_training_session | t_training_record | 1:N（可选） | session_id | 记录独立，不级联 | 会话完成后汇总写入记录 |
| R-13 | t_user | t_training_record | 1:N | user_id | 逻辑删除，保留历史 | 旧 plan_id 兼容 |
| R-14 | t_user | t_training_pr | 1:N | user_id | 可重建缓存 | 来源可追溯到组/记录 |
| R-15 | t_user | t_ai_user_consent | 1:1 | user_id（唯一） | 保留审计 | 首次授权 |
| R-16 | t_user | t_ai_analysis_report | 1:N | user_id | 报告不可变快照 | 历史报告不漂移 |
| R-17 | t_ai_analysis_report | t_ai_suggestion | 1:N | report_id | 报告删除时建议保留或逻辑删除 | 建议状态机 |
| R-18 | t_user | t_ai_suggestion_apply_history | 1:N | user_id | 审计记录保留 | 应用/撤销 |
| R-19 | t_training_action | t_training_set_record | 1:N | action_id | 动作停用不删记录 | 统计/PR 溯源 |
| R-20 | t_training_plan（旧） | t_training_record（旧数据） | 1:N | plan_id | 只读保留 | 8 条历史记录 |

---

## 4. 关键归属链路（权限校验用）

```text
训练记录 t_training_record.user_id = currentUserId
训练记录 → schedule_id → t_training_schedule.user_id = currentUserId（可选关联时校验）
训练记录 → session_id → t_training_session.user_id = currentUserId（可选关联时校验）
安排动作 → schedule_id → 安排.user_id = currentUserId
会话 → user_id = currentUserId；会话动作 → session_id → 会话.user_id
逐组 → session_action_id → 会话动作.session_id → 会话.user_id
模板 → user_id = currentUserId 或 template_type=1（系统模板只读）
AI 报告/建议/应用历史 → user_id = currentUserId
```

**校验规则（后端强制执行）**
1. 任何按 ID 读取/更新的接口先校验 `user_id` 归属，不信任前端传入的 userId。
2. 记录写入若携带 `scheduleId`：安排必须存在且属于当前用户；若携带 `scheduleItemId`：必须属于该安排且动作一致。
3. 会话动作/逐组写入：父级链路必须全部属于当前用户且状态允许。
4. AI 建议应用：目标安排必须属于当前用户、状态为进行中、目标训练日未完成。

---

## 5. 删除与生命周期规则

### 5.1 删除规则矩阵

| 删除对象 | 自身处理 | 子对象处理 | 历史数据 |
|---|---|---|---|
| 用户 | 逻辑删除（不在本期范围） | 不级联 | 保留 |
| 动作 | 先 `is_active=0`；仅在无引用时允许逻辑删除 | 模板/安排/记录引用保留快照 | 记录不受影响 |
| 模板 | `deleted=1` | item 逻辑删除 | 已生成安排与记录不受影响 |
| 训练安排 | `deleted=1`（优先）或归档 | item 逻辑删除；override 逻辑删除 | **训练记录不删除**；记录保留 schedule_id 与名称快照 |
| 训练会话 | `deleted=1` | 动作/组记录保留（可查询） | 记录不删除 |
| 逐组记录 | 逻辑删除（仅本人、且会话未完成或用户显式修正） | 无 | 汇总记录需同步修正或保留审计（阶段 5 冻结） |
| AI 报告 | `deleted=1` | 建议/应用历史保留审计 | 快照不参与删除 |
| 备份日志 | 逻辑删除/保留 | 无 | 保留审计 |

### 5.2 状态与事实锁定
- 会话 `status=1（已完成）` 后，其组记录与汇总训练记录视为事实数据，安排编辑不得覆盖。
- 安排 `status=3/4` 或 `early_end=1` 时，AI 建议不可应用。
- AI 报告生成时冻结 `input_snapshot`，后续训练数据变化不更新历史报告。

---

## 6. 冗余与快照字段说明

| 字段 | 所在表 | 目的 |
|---|---|---|
| `action_name_snapshot` | 模板动作/安排动作/记录 | 动作改名/停用后仍可展示历史名称 |
| `schedule_name_snapshot` | 训练记录 | 安排删除后记录可读 |
| `planned_*` | 会话动作/组记录 | 保存生成时的计划值，用于计划实际对比 |
| `weight_type` | 组记录/记录 | PR/统计口径稳定，不随动作属性变化 |
| `input_snapshot` / `report_json` | AI 报告 | 报告不可变，可追溯 |
| `applied_items_json` / `raw_suggestion_json` | AI 应用历史 | 支持撤销与审计 |

---

## 7. 与旧模型的兼容关系

```
旧模型（只读）                     新模型（使用中）
t_training_plan ──< t_training_record.plan_id      （兼容查询，不再新增）
t_plan_action  ──< t_training_record.plan_action_id（兼容查询）
                                   t_training_schedule ──< 记录.schedule_id
                                   t_training_session  ──< 记录.session_id
```

- 旧记录 `source_type=0`（历史聚合），可参与统计其可信字段（日期、动作、sets/reps/weight），但不虚构逐组/会话。
- 旧计划表保留用于历史查看，不做关联扩展。

---

## 8. 索引与关系查询对应

| 查询场景 | 主要关系路径 | 建议索引 |
|---|---|---|
| 我的安排列表 | user → schedule | `idx_user_id` |
| 某日训练任务（合并多安排） | schedule × item（按期推导） | `idx_user_id`、`idx_training_day` |
| 会话详情 | session → session_action → set_record | `idx_session_id`、`idx_session_action_id` |
| 动作历史/PR | user + action → set_record | `idx_user_action` |
| 训练记录范围 | user + record_date | `idx_user_date` |
| 报告列表/限流 | user + status + time | `idx_user_status`、`idx_create_time` |
| 模板推荐 | template_type + goal + frequency | `idx_template_type`、`idx_training_goal` |

---

## 9. 一致性检查清单（开发/测试使用）

1. 不存在“属于用户 A 的安排被用户 B 引用”的数据。
2. 不存在 `schedule_item_id` 指向不属于该 `schedule_id` 的 item。
3. 不存在 `session_action_id` 指向其他会话的组记录。
4. 删除安排后：`t_training_schedule.deleted=1`，记录仍存在且可查。
5. 修改模板后：已有安排的 item 参数不变化（除显式“同步模板”功能外）。
6. AI 报告生成后：训练数据变化不改变报告快照。
7. JSON 导入后：所有新数据 user_id=当前用户，ID 全为新生成，无覆盖。
8. 旧 8 条记录、2 条旧计划仍可查询。

---

## 10. 关系设计决策索引

| 关系设计 | 决策编号 |
|---|---|
| 系统/个人模板分离 | S-01 |
| 模板动作真实 action_id | S-02 |
| 安排逻辑删除、记录不级联 | S-06 |
| 会话/会话动作/逐组三层 | S-08、S-09 |
| 记录保留旧结构 + 新字段 | S-10 |
| PR 缓存可重建 | S-14 |
| AI 四表 | S-15 |
| 无外键、应用层一致性 | S-17 |