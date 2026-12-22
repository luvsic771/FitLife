# FitLife 需求决策台账

- **文档版本**：V1.0（总体设计稿）
- **编制日期**：2026-11-10
- **用途**：冻结总体设计阶段的**关键业务与数据决策**，作为数据库设计、API 设计、前端设计、AI/备份设计、测试与阶段开发的一致依据。
- **决策等级说明**：
  - **D-确认**：用户已明确确认或来自用户提供的设计方案原文，不得擅自更改。
  - **D-推断**：由现有代码/数据库/历史文档可验证推出，标注依据。
  - **D-建议**：历史记录不足或存在多种实现路径，按“历史数据安全、实际数据真实、业务一致”原则补全，标注为设计建议，后续可调整但需记录变更。
  - **D-待确认**：无法确认且影响面大，开发前必须由用户拍板（本阶段不阻塞，相关实现标注）。

---

## 一、已确认需求（D-确认，不得修改）

| 编号 | 决策 | 来源 |
|---|---|---|
| C-01 | 训练安排、训练模板、训练记录三者严格分离；模板提供内容、安排规定任务、记录保存事实 | 设计方案第四章 |
| C-02 | 支持自由训练；训练记录可关联安排也可不关联 | 设计方案第六章 |
| C-03 | 删除训练安排不得删除训练记录 | 设计方案 4.6 |
| C-04 | 修改模板不影响已生成安排；修改安排不影响历史训练记录 | 设计方案 3.3/4.6 |
| C-05 | 计划重量/次数不得自动作为实际训练数据 | 设计方案 5.3/6.1 |
| C-06 | 训练量口径：实际重量 × 实际次数 × 有效完成组数；计划数据不计入实际训练量 | 设计方案 8.2 |
| C-07 | 训练活跃度按自然日统计，不能以记录条数代替训练次数 | 设计方案 8.2 |
| C-08 | 日历区分：已完成/部分完成/未完成/休息日/尚未到期/已跳过；未完成≠已跳过 | 设计方案第九章 |
| C-09 | AI 由后端调用 DeepSeek，API Key 不得出现在前端；发送前脱敏 | 设计方案第十章 |
| C-10 | AI 报告必须保存生成时数据快照，历史报告不随后续数据变化 | 设计方案 10.4 |
| C-11 | AI 仅提建议，不直接改用户安排；应用需用户逐项选择并用事务执行；失败回滚 | 设计方案第十一章 |
| C-12 | AI 不可修改：已完成记录/组/会话、用户资料、训练目标；仅可改进行中安排的未完成内容 | 设计方案 11.3 |
| C-13 | 支持撤销单次 AI 应用，需检查当前数据是否仍满足撤销条件 | 设计方案 11.4 |
| C-14 | JSON 导入全部作为新数据，不覆盖现有；系统预设模板不参与覆盖 | 设计方案 12.3 |
| C-15 | 保留技术栈：Java 17 / Spring Boot 2.7.18 / MyBatis-Plus 3.5.5 / MySQL 5.6.21 / Vue 3 / Vite / Element Plus / ECharts | 设计方案 1.3 |
| C-16 | 旧表 `t_training_plan`、`t_plan_action` 与 `t_training_record` 原字段、8 条历史记录、2 条旧计划数据必须保留 | 设计方案 13.5 |
| C-17 | 周期支持 1—4 周；安排状态为草稿/进行中/暂停/已完成/已归档，另设提前结束标记 | 设计方案 4.2/4.3 |
| C-18 | 支持多套安排并行、同日合并展示且保留原安排归属、主安排优先展示 | 设计方案 4.4 |
| C-19 | 安排编辑两种模式：详情页快速编辑 + 独立完整编辑页 | 设计方案 4.5 |
| C-20 | 打卡支持动作级/逐组/整日完成三种粒度并存 | 设计方案 5.1 |
| C-21 | 逐组记录字段包含计划值与实际值，实际值由用户填写/确认 | 设计方案 5.3 |
| C-22 | 完成度用动作完成度与训练组完成度两套指标 | 设计方案 5.5 |
| C-23 | PR 重量口径区分单侧/双侧/杠铃/自重；1RM 用 Epley 估算并标注 | 设计方案第七章 |
| C-24 | 模板推荐为规则匹配（目标/经验/器械/频率），不做历史动态推荐 | 设计方案 3.4 |
| C-25 | 模板动作必须映射真实 action_id，不允许按名称猜测；失败提示；生成事务回滚 | 设计方案 3.6 |
| C-26 | 所有接口认证；userId 仅来自 JWT；所有数据操作验证归属 | 设计方案第十六章 |
| C-27 | 删除优先逻辑删除；历史记录保存必要快照；关键写操作用事务 | 设计方案 13.4 |

---

## 二、由现状可验证的推断决策（D-推断）

| 编号 | 决策 | 依据 |
|---|---|---|
| I-01 | 沿用 `Result<T>`（code/message/data）作为统一响应结构 | `dto/Result.java` 与全部现有 Controller |
| I-02 | 认证为 JWT；拦截器从 `Authorization` 头读取**裸 token**（无 Bearer 前缀）；密码 BCrypt | `LoginInterceptor`、`JwtUtil`、`UserServiceImpl`、`frontend/src/api/index.js` |
| I-03 | 用户数据隔离通过 `@RequestAttribute("currentUserId")` 注入 Controller | 全部现有 Controller |
| I-04 | MyBatis-Plus 逻辑删除全局字段为 `deleted`（0/1）；新表沿用 | `application.yml` global-config |
| I-05 | 现有新表 `t_training_schedule` / `t_training_schedule_item` 已在数据库实际存在，不得推倒重建，只做增量扩展 | 2026-11-10 现场 DESCRIBE 与 docs/12 |
| I-06 | 现有 `t_training_record` 已有 `plan_id`（已改可空）、`plan_action_id`、`schedule_id`、`schedule_item_id` 及索引 | 现场 DESCRIBE |
| I-07 | 现有模板为后端硬编码 3 套（`/api/templates`）+ 前端静态数据，无持久化表 | `TrainingTemplateController`、`TrainingTemplates.vue` |
| I-08 | 现有训练记录为聚合级（sets/reps/weight），无逐组、无会话 | 实体/表结构 |
| I-09 | 数据库无外键约束，靠应用层维护一致性；索引存在 | 现库 SHOW CREATE 所述结构 |
| I-10 | 前端 Axios `baseURL=/api`，Vite 代理 `/api → localhost:8080` | `api/index.js`、`vite.config.js` |
| I-11 | 现有 `t_training_action` 无动作类型/重量计算类型字段，需要扩展 | 现场 DESCRIBE |

---

## 三、总体设计阶段冻结的设计决策（D-建议，允许后续阶段按记录调整）

### 3.1 数据模型决策

| 编号 | 决策 | 理由/影响 |
|---|---|---|
| S-01 | 新增模板表：`t_training_template`、`t_training_template_item`；系统模板 `template_type=1` 且 `user_id=NULL`（冻结：统一用 NULL，不用 0；查询兼容两种），个人模板 `template_type=2` 且 `user_id=当前用户` | 系统/个人模板隔离 |
| S-02 | `t_training_template_item.action_id` 为 NOT NULL；系统模板通过种子脚本写入真实 action_id；现有 3 套硬编码模板迁移为系统模板数据 | 满足 C-25；种子动作名与现有动作库匹配，缺失项在迁移报告中列出并补建动作 |
| S-03 | 训练安排扩展字段：`training_goal`、`period_weeks`、`weekly_frequency`、`is_primary`、`source_template_id`、`source_schedule_id`、`early_end`、`early_end_time`、`archived_time`、`deleted` | 支撑 C-17/C-18/4.6；存量行回填 `period_weeks=1`、`status` 保持现值、`deleted=0` |
| S-04 | 安排状态枚举：`0=草稿, 1=进行中, 2=暂停, 3=已完成, 4=已归档`（沿用现有 status 字段，不回填破坏） | 兼容现有默认值 1 |
| S-05 | `training_day` 继续表示**周内第几天（1=周一…7=周日）**；具体日期由安排的 `start_date` + 周期 + 训练日偏移推导，不新增日期实例表 | 兼容现有数据；避免大表爆炸 |
| S-06 | 安排删除采用**逻辑删除**（新增 `deleted`），items 一并逻辑删除；训练记录不级联；记录中保留 `schedule_id` 原值，展示时若安排已删则显示“已删除安排（名称快照来自记录/安排残留）” | 满足 C-03；不物理删数据 |
| S-07 | 训练动作组合（超级组/递减组/循环）采用**扩展字段 + 组合分组**方案：`t_training_schedule_item` 增加 `combo_type`（0普通/1超级组/2递减组/3循环）、`combo_group_id`、`rest_seconds`、`combo_config_json`；模板 item 同构 | 避免为每种组合建表；MySQL 5.6 用 TEXT 存 JSON 字符串 |
| S-08 | 训练会话三张表：`t_training_session`（会话）、`t_training_session_action`（会话内动作）、`t_training_set_record`（逐组事实）；均含 `user_id` 与 `deleted` | 支撑第十章/第十一章数据来源 |
| S-09 | `t_training_set_record` 字段：id,user_id,session_id,session_action_id,action_id,schedule_id,schedule_item_id,set_index,planned_weight,planned_reps,actual_weight,actual_reps,weight_type,completed,completed_time,rest_seconds,note,deleted,create_time,update_time | 对应 5.3 |
| S-10 | 训练记录演进：**不删除/不改造旧表结构**，新增可选字段 `session_id`、`source_type`（0聚合/1会话汇总/2自由训练），旧 8 条回填 `source_type=0`；新会话完成时汇总写入 `t_training_record`（一次会话每动作一行聚合汇总，便于历史查询），逐组事实以 `t_training_set_record` 为准 | 兼容旧数据；避免推翻现有记录查询 |
| S-11 | 训练重量新表统一 `DECIMAL(6,2)` + Java `BigDecimal`；旧 `t_training_record.weight(Double)` 保留，服务层做 BigDecimal↔Double 转换 | 满足 13.4；旧数据不需改类型 |
| S-12 | 动作库扩展字段：`action_type`（0单侧/1双侧/2杠铃/3自重）、`weight_type`（0普通/1单侧哑铃/2双侧哑铃/3杠铃/4自重）、`is_active`（停用标记） | 支撑 PR/统计口径；不修改 name 等既有字段 |
| S-13 | 有效训练组判定：`completed=1 AND actual_reps>0 AND (weight_type=4(自重) OR actual_weight>0)`；自重动作计入“有效组数/训练次数”，不计入负重训练量 | 满足 C-06 且对自重动作合理 |
| S-14 | PR 采用**动态计算 + 可选缓存表** `t_training_pr`（action_id,pr_type,value,achieved_time,source_set_id,user_id）；默认实时计算，缓存表用于展示加速，可由修复任务重建 | 避免既成事实不可追溯；PR 必须可回溯（C-23） |
| S-15 | AI 相关三表：`t_ai_analysis_report`（快照 JSON 用 LONGTEXT/TEXT）、`t_ai_suggestion`、`t_ai_suggestion_apply_history`；另 `t_ai_user_consent` 记录首次授权 | 支撑第十章/十一章；MySQL 5.6 无 JSON 类型 |
| S-16 | 备份日志表 `t_data_backup_log`（可选实现）：记录导出/导入时间、文件名、结果 | 第十二章；不阻塞主流程 |
| S-17 | 所有新表 ENGINE=InnoDB DEFAULT CHARSET=utf8mb4；不使用外键、不使用 MySQL 5.7+ 特性（无 JSON 类型、无 `IF NOT EXISTS` 于 ALTER/INDEX、无窗口函数） | 兼容 MySQL 5.6.21 |
| S-18 | 训练会话状态冻结：`status` 三态 `0=进行中/1=已完成/2=已中断`；暂停用独立 `paused TINYINT DEFAULT 0` 与 `paused_seconds INT DEFAULT 0` 表示，不新增 status 值 | 对齐需求 5.2“进行中/已完成/已中断”并支持暂停/恢复；避免状态爆炸 |
| S-19 | 数据库行数基线（2026-11-11 复核）：`t_training_record=10`（其中 8 条历史 + 2 条 2026-11-09 接口测试写入 id 9/10）、`t_training_schedule=3`（1 条接口测试写入 + 2 条后续测试）、`t_training_schedule_item=1`、`t_training_plan=2`、`t_plan_action=0`、`t_training_action=4`、`t_user=7`。所有迁移/测试以 `COUNT(*)` 重新快照为准，废弃 `table_rows` 估算 | 防止“文档 8 条、实际 10 条”造成回填/验收误判 |
| S-20 | 阶段编号冻结：官方阶段 0—11（见《总体设计方案》第十七章）；架构文档 D0—D8 为历史工作包编号，全部映射到官方阶段；数据库脚本 V3 起；测试用例 T-xx 按官方阶段归属 | 消除三套阶段口径 |
| S-21 | 系统动作种子前置条件：阶段 1 若需系统模板真实生成，必须先确认并写入系统动作清单（当前动作库仅 4 条，名称为 `1`—`4`，与硬编码模板中文动作名无法映射）；未确认前 V3 只建表不插模板种子，禁止使用占位 action_id | 防止模板种子生成无效数据（X-09） |

### 3.2 接口与安全决策

| 编号 | 决策 | 理由 |
|---|---|---|
| A-01 | 模板接口前缀采用 `/api/training-templates`（与既有 `/api/templates` 并存保留，新前端改用新前缀；旧接口标记 deprecated 但保留以兼容） | 设计方案第十四章；不破坏旧前端 |
| A-02 | 所有新接口从 `currentUserId` 取用户；不接收前端传入的 userId 作为权限依据；计划/安排/会话/组记录查询均带 `user_id` 条件 | C-26 |
| A-03 | 训练记录创建时校验：action 存在且可见；若传 `scheduleId` 则安排属于当前用户；若传 `scheduleItemId` 则必属于该 schedule 且 action 一致 | 设计方案 16.4 |
| A-04 | 逐组记录写入校验：session 属于当前用户；session_action 属于该 session；set 属于该 session_action；未完成组不得标记 completed=1 | 设计方案 16.5 |
| A-05 | 安排状态流转仅后端接口控制（pause/resume/archive/complete/early-end），前端不直接写 status | 4.3 |
| A-06 | AI 授权：`t_ai_user_consent` 记录 user_id、consent_time、version；首次调用前检查，未授权返回明确错误码，前端弹授权框 | 10.2 |
| A-07 | AI 限流：同一用户同一训练周期（或近 24 小时）成功分析最多 3 次/小时；以 `t_ai_analysis_report` 成功记录计数；失败不计数 | 10.5 |
| A-08 | JSON 导入/导出使用 `application/json`，文件包含 `backupVersion`；导入接口接收文件内容，事务执行 | 第十二章 |

### 3.3 前端决策

| 编号 | 决策 | 理由 |
|---|---|---|
| F-01 | 新增页面路由：`/templates`（升级为模板管理）、`/training-schedule/edit/:id`（完整编辑）、`/training-execution/:sessionId?`、`/calendar`、`/pr`、`/ai`、`/ai/reports/:id`、`/backup`；保留现有路由兼容 | 第十五章 |
| F-02 | 训练记录列表展示动作名称（后端返回 actionName 快照或联查），不再仅显示 actionId | 6.3 |
| F-03 | 训练执行页支持逐组勾选完成/填写实际值、休息倒计时、暂停/恢复/结束；离开页面时保存草稿（后端逐组自动保存） | 第五章 |
| F-04 | PDF 导出：**设计建议**前端使用 html2canvas + jsPDF 生成（避免后端引入 PDF 依赖）；若后续改为后端生成需记录变更 | 10.5 未指定技术 |
| F-05 | 统一加载/空/错误/成功状态；危险操作二次确认；移动端基础适配 | 第十五章 |

### 3.4 AI 决策

| 编号 | 决策 | 理由 |
|---|---|---|
| AI-01 | 使用 DeepSeek `chat/completions`，模型 `deepseek-chat`；API Key 从环境变量 `DEEPSEEK_API_KEY` 读取，后端配置类持有 | C-09 |
| AI-02 | 请求超时 60s，重试 1 次（仅网络/5xx），失败返回明确错误码；同一请求做去重（进行中标记） | 10.5 |
| AI-03 | 报告内容结构固定 5 部分（概况/表现/优势/问题/建议），要求模型输出 JSON（`response_format={"type":"json_object"}`），后端解析并校验字段；解析失败视为调用失败，不落库 | 10.3/10.5 |
| AI-04 | 输入数据组装为脱敏 JSON（不含 username/phone/email/avatar 等）；包含身高体重年龄性别、目标、周期、实际训练聚合、PR、频率、肌群分布 | 10.2 |
| AI-05 | 建议应用历史记录原始建议 JSON、选中项 JSON、应用前后参数 JSON、应用时间、可撤销标记与撤销时间 | 11.4 |
| AI-06 | 撤销策略：仅当目标对象 current 值与“应用后值”一致时才允许撤销，否则提示“数据已变更，无法撤销”；撤销本身用事务 | 11.4 |

---

## 四、待确认事项（D-待确认，不阻塞总体设计，阶段实现前需拍板）

| 编号 | 事项 | 影响 | 当前处理 |
|---|---|---|---|
| Q-01 | 历史问卷问题 14—17、21、25—54（部分）、64 的最终答案 | 可能影响细节交互与字段 | 现有代码/文档/库中无可追溯答案；按设计方案合理补全并标注设计建议 |
| Q-02 | 安排删除后训练记录展示策略：显示“已删除安排”还是保留安排名称快照 | 记录展示文案与查询实现 | 设计建议：记录表保存 `schedule_name_snapshot`（新增可空字段），删除时回填；若无则显示“已删除安排” |
| Q-03 | `training_day` 是否需支持“具体日期”调整（漏练顺延到指定日） | 日程模型复杂度 | 设计建议：先按周内日推导 + 新增 `t_training_schedule_day_override`（可选）记录单日调整；阶段 4 冻结 |
| Q-04 | 是否允许同一用户存在多个 `is_primary=1` 安排 | 主安排展示 | 设计建议：后端强制唯一，设置主安排时清除其他主标记（事务） |
| Q-05 | AI 报告 PDF 导出方案（前端/后端） | 依赖与实现量 | 设计建议：前端 html2canvas+jsPDF；若用户要求后端生成再调整 |
| Q-06 | 系统预设模板是否允许用户“复制后编辑”（已确认可复制）与系统模板是否可见于推荐 | 推荐范围 | 设计建议：系统模板参与推荐，个人模板也参与但按匹配度排序 |
| Q-07 | 备份是否包含训练记录/会话/PR/AI 报告 | 导出体积与恢复复杂度 | 设计方案 12.1 为“建议同时支持”；设计建议 V1 导出模板+安排+配置+会话/组/记录（不含 AI 报告正文，含元数据），阶段 10 冻结 |
| Q-08 | 现有 `/api/templates` 旧接口是否下线 | 兼容旧前端 | 设计建议：保留只读兼容，前端逐步迁移；阶段 1 完成后标记 deprecated |
| Q-09 | 训练记录 `weight` 是否统一改 BigDecimal | 改造范围 | 设计建议：旧字段保留 Double 映射，新表 BigDecimal；不迁改旧列，避免风险 |
| Q-10 | JWT 是否兼容 `Bearer ` 前缀 | 联调兼容 | 设计建议：拦截器同时兼容裸 token 与 Bearer（代码层增强，不改前端现状） |

---

## 五、决策执行约束

1. 本台账中 D-确认 决策在任何阶段不得擅自更改；如需变更必须记录变更原因、影响范围与用户确认。
2. D-推断 决策若与后续代码核查冲突，以“历史数据安全 + 现状可运行”为准，并在阶段报告中记录。
3. D-建议 决策为总体设计默认实现方案；开发中如调整，必须在阶段报告与本文档更新记录中同步。
4. D-待确认 事项不得静默假设为已确认；阶段实现涉及时必须先明确处理方式（可由用户确认或按设计建议并在报告中标注）。
5. 所有数据库变更必须提供独立迁移脚本、执行前检查存在性、不得使用 DROP/TRUNCATE、不得修改/删除历史数据。

---

## 六、阶段 1 启动前六项最终裁决（2026-11-11，用户确认）

| 编号 | 事项 | **最终裁决** | 状态 |
|---|---|---|---|
| R6-01 | 历史问卷 Q-01 | 无法恢复的历史选项，以现行《需求规格说明书》与总体设计建议为实施依据；**不得虚构用户曾经选择过的历史选项**；原始问卷不可恢复答案标记为“历史不可追溯”，实际实施规则记录为“设计补全”；后续不再要求用户回答 | ✅ 已确认 |
| R6-02 | 系统动作种子 S-21/C-02 | 批准新增 **17 个**系统公共动作（胸部：杠铃卧推/哑铃卧推/俯卧撑；背部：引体向上/高位下拉/坐姿划船/单臂哑铃划船；腿部：杠铃深蹲/高脚杯深蹲/罗马尼亚硬拉/哑铃弓步蹲；肩部：哑铃肩推/哑铃侧平举；手臂：哑铃弯举/哑铃锤式弯举/哑铃过顶臂屈伸；核心：平板支撑）。系统动作 `user_id=0`、`is_public=1`；系统模板 `user_id=NULL`，查询兼容历史 `0`；动作种子脚本必须幂等；现有名称 1/2/3/4 的四条动作数据不得删除、覆盖或修改 | ✅ 已确认 |
| R6-03 | PDF 导出 Q-05 | 采用**前端 html2canvas + jsPDF**；中文字体、分页、ECharts 图表导出纳入 AI 报告阶段测试；本阶段仅记录设计决定，不提前开发 | ✅ 已确认 |
| R6-04 | 备份范围 DT-X-15 | V1 JSON 备份范围：个人模板、训练安排、安排明细、日程调整、训练会话、会话动作、逐组记录、汇总训练记录、个人配置；**AI 报告仅备份元数据，不备份完整分析内容**；不包含系统预设模板；本阶段仅更新台账，不提前开发 | ✅ 已确认 |
| R6-05 | 重量类型 Q-09 | 旧 `t_training_record.weight` **不修改数据库列**；旧实体暂保留 `Double` 映射；新逐组记录采用 `DECIMAL + BigDecimal`；统计统一用 `BigDecimal`；旧 Double 用 `BigDecimal.valueOf()` 转换；汇总写旧记录按两位小数转换；本阶段不重构旧记录模块 | ✅ 已确认 |
| R6-06 | 独立 QA 数据库 | 批准 `fitness_management_qa`：独立数据库、独立账号、独立 Spring Profile、合成测试数据；测试写操作不得连接正式库；启动时检查数据库名；正式库只做必要只读核查；**禁止在正式库执行本阶段接口写入测试** | ✅ 已确认 |

### 6.1 受影响的待确认项状态更新

| 原编号 | 状态 | 说明 |
|---|---|---|
| Q-01 | ✅ 已关闭 | 按 R6-01 处理 |
| Q-02（删除安排展示） | 维持设计建议 | 阶段 1 不涉及；记录名称快照方案保留 |
| Q-03（training_day 具体日期） | 维持设计建议 | 阶段 1 生成安排按周内日复制，不实现单日调整 |
| Q-04（主安排唯一） | 维持设计建议 | 阶段 2 实现 |
| Q-05 | ✅ 已关闭 | 按 R6-03 |
| Q-06（系统模板推荐范围） | ✅ 按设计建议 | 系统模板参与推荐；个人模板按匹配度参与 |
| Q-07 | ✅ 已关闭 | 按 R6-04 |
| Q-08（旧模板接口） | ✅ 按设计建议 | `/api/templates` 只读兼容；新能力走 `/api/training-templates` |
| Q-09 | ✅ 已关闭 | 按 R6-05 |
| Q-10（Bearer 兼容） | 维持设计建议 | 阶段 1 不改拦截器；接口测试按裸 token |

### 6.2 阶段 1 实施补充约定

1. **QA 环境**：`application-qa.yml` 使用 `fitness_management_qa`，账号 `fitqa`，密码通过 `QA_DB_PASSWORD` 环境变量注入，不在代码/报告/终端输出中明文记录。
2. **正式库写入边界**：阶段 1 的 V3/V4 迁移与种子先在 QA 执行并验证；验证通过后，**正式库仅执行 V3/V4 结构迁移与已批准的 17 个系统动作/3 套系统模板种子（部署迁移，非测试数据）**，不写入任何接口测试数据。接口写入测试仍全部只在 QA 执行。
3. **模板生成安排字段范围**：阶段 1 生成 `t_training_schedule` + `t_training_schedule_item`，使用现有字段；`period_weeks` 等生命周期字段属阶段 2 的 V5，不在阶段 1 迁移中提前添加。
4. **模板推荐输入**：阶段 1 推荐接口支持显式传入 goal/experience/equipment/weeklyFrequency；未传时使用中性默认并返回匹配说明，不新增 `t_user` 偏好列（避免超出 V3/V4 迁移范围）。

---

## 七、阶段 2 实施裁决（2026-11-11，任务授权扩展）

> 用户任务书将“训练执行”并入阶段2范围，故对设计阶段划分与脚本编号作以下裁决，已按此实施。

| 编号 | 决策 | 说明 |
|---|---|---|
| R7-01 | **V5 合并迁移**：`V5__stage2_schedule_execution.sql` 同时包含设计 V5（安排生命周期）、V7（会话/逐组）、V8（记录兼容）内容 | 用户明确阶段2包含训练执行；单脚本 + 存储过程实现幂等；设计原 V6（单日调整）、V9（PR）仍留后续 |
| R7-02 | 训练会话状态保持三态 `0进行中/1已完成/2已中断`，暂停使用独立 `paused` + `paused_seconds` | 与 S-18 一致，不新增状态值 |
| R7-03 | 安排逻辑删除：`t_training_schedule.deleted` + 明细同步 `deleted=1`；不级联删除会话/记录 | B-06 关闭 |
| R7-04 | 会话完成后按“一次会话、每个动作一行”写入 `t_training_record`：`source_type=1`、`sets=完成组数`、`reps=平均次数`、`weight=平均重量`；精确训练量以逐组记录为准 | 兼容旧记录查询与后续统计；避免 sets*reps*weight 严重偏差 |
| R7-05 | 旧记录字段不改：`plan_id/plan_action_id` 保留；新字段 `session_id/source_type/schedule_name_snapshot/action_name_snapshot/weight_type/completed/duration_seconds` 只做增量 | 兼容要求 |
| R7-06 | 日期请求/响应：Jackson 时区 `Asia/Shanghai`、输出 `yyyy-MM-dd HH:mm:ss`，并增加灵活反序列化（`yyyy-MM-dd` 等）；日期区间查询统一左闭右开 | 修复结束日边界与日期反序列化 400 |
| R7-07 | 正式库部署迁移：QA 验证通过、备份后执行 V5；正式库只做结构与系统种子迁移，不写入测试数据 | 与阶段1一致 |
| R7-08 | B-07 补齐：目标删除/进度、记录关联安排/动作、安排动作可见性、会话归属校验 | P0 关闭 |
| R7-09 | B-06/B-07 测试：逻辑删除以 `deleted=1` 验证；越权请求返回 403/404；记录关联非法返回 400 | 见 `scripts/stage1_residual_test.py` |
| R7-10 | 安排明细 `sortOrder` 在单条新增/编辑接口中持久化；新增未传时自动 max+1，编辑未传时保留原值 | 修复前端排序回显问题 |
| R7-11 | 新增 V5.1 `t_training_session.pause_start_time`，暂停时记录、恢复/结束/中断时累计 `paused_seconds` 并清零语义 | 避免依赖空的 `update_time` |
| R8-01 | 阶段3编辑路由采用 `/training-schedule/:id/edit`，保留 `/training-schedule/edit/:id` 作为别名兼容 | 对齐任务建议路由，旧链接不失效 |
| R8-02 | 创建/编辑/添加动作按钮在请求进行中禁用，页面提交函数增加重复调用保护 | 处理重复提交，后端不新增重复创建约束 |
| R8-03 | 阶段3不改后端接口与数据库；仅复用阶段2 API | 本阶段为前端接入与页面完善 |
