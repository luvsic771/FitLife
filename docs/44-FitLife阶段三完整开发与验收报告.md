# FitLife 阶段三完整开发与验收报告

- **日期**：2026-11-13
- **依据**：`docs/42-FitLife整体架构与业务设计.md` v1.4
- **范围**：QA 环境（8081 + fitness_management_qa）实施；正式库 8080 **未迁移、未写入**
- **结论**：**核心训练闭环已落地并通过 QA API/页面冒烟；但阶段三尚未达到“全部完成”标准**，未完成项见第 12 节，需继续开发后再申请最终验收。

---

## 1. 实际完成的功能

### 1.1 数据库（仅 QA）

已执行 V6：
- 新增 `t_training_plan_set`（计划组稳定 ID、status/effective/abandoned/is_removed）。
- 新增 `t_body_weight`（日期未知兼容：record_date NULL/date_known=0）。
- 新增 `t_training_reminder`（status/handled_at）。
- 扩展：
  - `t_user`：训练档案四项、reminder_enabled。
  - `t_training_schedule`：schedule_type/schedule_date/is_archived/legacy_status/completed_at/skipped_at。
  - `t_training_session`：total_seconds/rest_seconds；paused→status3。
  - `t_training_session_action`：is_extra。
  - `t_training_set_record`：plan_set_id/attempt_no/skipped/actual_rest_seconds/corrected_at/correction_count/version。
  - `t_goal`：goal_type/action_id/start_value/target_sessions/legacy_type 等。
- 旧状态映射：0→0、1→1、2→1、3→2、4→0+is_archived=1；`legacy_status` 保留；旧 3 未被写为新 3。
- 计划组回填：QA 现有 635 条（含测试数据）。
- 体重迁移：无可靠日期，`date_known=0`；QA 当时无有效用户体重，故 0 条。
- QA 备份：`backup/fitness_management_qa_pre_v6_20261113_134758.sql`（105KB）。

### 1.2 后端

- 计划组：生成/查询/放弃/移除/完成 effective 锁定。
- 安排：具体日期创建、计划组摘要、归档/取消归档、跳过、状态重算。
- 会话：活跃会话唯一保护、暂停=status3、恢复、完成、中断、多会话、剩余计划组加载。
- 逐组：完成打卡、本次跳过、永久放弃、有效完成锁定、纠错（version/corrected_at，更新摘要不新增）。
- 今日聚合：`GET /today/overview`。
- 身体数据：增删改查/趋势/缓存回退。
- 提醒：CRUD/到期/完成/关闭。
- 训练档案：GET/PUT `/user/training-profile`。

### 1.3 前端

- 一级导航改为：今日训练、训练计划、训练日历、训练数据；底部个人资料/系统设置/退出登录。
- 新页面：`Today.vue`、`TrainingPlan.vue`、`DataCenter.vue`、`BodyData.vue`、`Settings.vue`。
- 路由重定向：旧 `/dashboard`、`/training-schedule/*`、`/templates`、`/records`、`/statistics`、`/goals` 等兼容。
- Layout 全局悬浮训练状态栏：显示活跃会话、返回/暂停/继续。
- 安排表单改为具体日期；新五态标签。
- 执行页增加“本次跳过/永久放弃”入口与状态显示。

## 2. 修改/新增文件

### 后端
- `backend/src/main/resources/db/migration/V6__stage3_architecture.sql`
- `entity/TrainingPlanSet.java`、`BodyWeight.java`、`TrainingReminder.java`
- `mapper/TrainingPlanSetMapper.java`、`BodyWeightMapper.java`、`TrainingReminderMapper.java`
- `service/impl/TrainingPlanSetService.java`
- `service/impl/TrainingScheduleServiceImpl.java`、`TrainingSessionServiceImpl.java`
- `controller/BodyWeightController.java`、`TrainingReminderController.java`、`TodayController.java`
- `controller/TrainingScheduleController.java`、`TrainingSessionController.java`、`UserController.java`
- 实体/DTO 扩展：TrainingSchedule/Session/SessionAction/SetRecord/User/Goal、ScheduleSaveDTO
- `service/ITrainingSessionService.java`

### 前端
- `router/index.js`
- `views/Layout.vue`、`Today.vue`、`TrainingPlan.vue`、`DataCenter.vue`、`BodyData.vue`、`Settings.vue`
- `views/TrainingExecution.vue`、`TrainingScheduleList.vue`
- `components/ScheduleForm.vue`
- `utils/training.js`

### 测试/脚本
- `scripts/stage3_api_test.py`
- `scripts/stage3_smoke_browser_test.py`

## 3. 数据库变更（QA）

见 1.1。**正式库未执行 V6**；8080 仍连接旧结构正式库，阶段三页面/接口在正式库上不可用。

## 4. API 变更

新增/调整：
- `POST /api/training-schedules` 支持 `scheduleDate`；创建时生成计划组。
- `GET /api/training-schedules/{id}` 返回 planSets/planSummary/displayStatus。
- `POST /api/training-schedules/{id}/archive|unarchive|skip`；旧 pause/resume/complete/early-end 返回 410。
- `GET /api/training-schedules/{id}/plan-sets`；`POST .../plan-sets/{id}/abandon|remove`。
- `POST /api/training-sessions` 按 pending plan_set 生成尝试；活跃会话保护。
- `POST /api/training-sessions/{id}/sets/{setId}/complete|skip|abandon`。
- `PATCH /api/training-sessions/{id}/sets/{setId}/actual` 纠错。
- `GET /api/today/overview`。
- `/api/body-weights`、`/api/reminders`、`/api/user/training-profile`。

## 5. 页面变更

- 今日训练：今日安排/活跃会话/近期训练/快捷操作。
- 训练计划：安排/模板双 Tab。
- 训练数据：历史/统计/目标/身体四 Tab。
- 训练日历沿用周视图页面（月视图未完成）。
- 全局悬浮栏。
- 设置页训练档案。

## 6. 迁移执行结果

- QA V6 执行成功；计划组 635 条；状态映射完成。
- 迁移前 QA 备份存在。
- 正式库未迁移。
- 迁移幂等性：V6 脚本已在 QA **重复执行成功**；计划组仍为 635 条，未重复回填/映射。

## 7. Maven 编译结果

`mvn -o -q compile` 成功；`mvn -o package -DskipTests` **BUILD SUCCESS**（3.68s）。

## 8. npm 构建结果

`npm run build` 成功（15.77s；仅既有 chunk 体积警告）。

## 9. QA 测试结果

### 9.1 API 验收 `scripts/stage3_api_test.py`

**20/20 通过**，覆盖：
- 登录、创建具体日期安排、计划组生成、开始训练、加载计划组尝试；
- 完成逐组、纠错、本次跳过、正常结束；
- 跳过组仍剩余、多会话再次开始、永久放弃、中断、放弃不计完成；
- 体重录入/查询、提醒创建、今日首页、训练档案、未登录拦截。

### 9.2 页面冒烟 `scripts/stage3_smoke_browser_test.py`

**10/10 通过**（Edge Headless CDP）：
- `/today`、`/plan/schedules`、`/plan/templates`、`/calendar`、`/data/history`、`/data/body`、`/profile` 正常加载；
- 四大一级导航存在；
- 无页面 JS 异常。

### 9.3 既有阶段三套件

`scripts/stage3_browser_test.py` 在旧路由/旧表单假设下为 **20/24**，4 项失败为测试脚本路径/重复提交假设，不等同业务失败；本轮未重写该套件。

## 10. 核心流程测试结果

已验证 API 闭环：创建安排→开始→完成/纠错/跳过→结束→多会话→永久放弃→中断→放弃不计完成→今日/身体/提醒/档案。

**未验证**：完整 UI 的逐组跳过/放弃/纠错交互、月历、目标自动进度、导出、提醒 UI、正式库迁移。

## 11. 用户数据隔离

- 既有/新增接口均通过 `currentUserId` 与归属校验；API 未登录 401 已验证。
- 本轮未新增跨用户专项测试套件；沿用既有阶段测试结论，需补阶段三隔离回归。

## 12. 未完成事项

1. **目标自动进度/分类 UI**：字段已加，`goalType` 自动计算与待分类交互未完成。
2. **数据导出** Excel/CSV 未实现。
3. **训练日历月视图/日期详情面板**：仍为旧周视图页面。
4. **提醒前端 UI/到期面板**：后端 API 已有，页面未接入。
5. **统计数据新旧分来源/完整图表口径**：后端旧统计接口仍存在，未完成 v1.4 改造。
6. **计划组新增/修改 API/UI**：仅完成查询/放弃/移除；训练中新增/替换动作、组排序未完整接入。
7. **计划组编辑与开始会话互斥的完整前端**、安排编辑后 remaining UI。
8. **纠错前端入口**：API 已实现，执行页未提供纠错弹窗。
9. **月历、导出、提醒、目标等浏览器流程未验证**。
10. **正式库迁移未授权/未执行**；8080 不具备阶段三结构。
11. 阶段三旧浏览器套件未按新路由重写；V6 幂等重跑已验证通过，但仍需正式迁移前完整演练。
12. 报告中的 20/20 仅代表当前 API 脚本覆盖范围，不代表 v1.4 全部需求。

## 13. 遗留风险

- 正式库未迁移：8080 页面可能 500/字段不存在；不得直接演示阶段三正式环境。
- QA 有大量旧测试数据，状态/计划组混合；测试新账号隔离未全面覆盖。
- 后端 `GET schedule` 每次 ensurePlanSets/summary，列表有 N+1/性能风险。
- 前端旧页面（Dashboard/Statistics/Goals 等）仍调用旧接口/字段，部分数据口径未改造。
- 训练日历/统计/目标未达到 v1.4 展示口径。
- 旧安排 type=0 只读，详情页仍可能显示开始按钮（后端 409）。
- 正式库旧状态映射虽设计明确，但未演练；正式迁移需备份+人工授权。
- 前端 Layout 新增样式块重复 scoped style，后续可整理。

## 14. 启动和使用说明

```text
# QA 后端（必须 8081，禁止写正式库）
cd D:\software\毕业设计\backend
set QA_DB_PASSWORD=***
mvn spring-boot:run -Dspring-boot.run.profiles=qa

# 前端
cd D:\software\毕业设计\frontend
npm run dev
```

- 访问：http://localhost:3000/today
- 测试账号：`qa_accept`（密码见阶段1交付报告）
- 正式后端 8080 未迁移 V6，暂不可用于阶段三页面。
- QA 备份：`backup/fitness_management_qa_pre_v6_20261113_134758.sql`

## 15. 毕业答辩演示流程（当前可演示）

1. 登录 → 今日训练首页。
2. 训练计划 → 新建具体日期安排 → 添加动作。
3. 开始训练 → 逐组完成/本次跳过/永久放弃 → 结束。
4. 再次开始同一安排 → 剩余计划组 → 中断。
5. 训练数据 → 历史/身体数据（体重录入/删除）。
6. 训练日历周视图。
7. 系统设置 → 训练档案。
8. 悬浮训练栏（有活跃会话时）。

> 演示必须使用 QA 8081；正式 8080 未迁移。

---

**阶段三结论：核心训练闭环已完成并通过 QA API/页面冒烟，但未达到“全部完成”验收标准；不得声明阶段三全部完成。需继续完成第 12 节未完成项后重新验收。**
