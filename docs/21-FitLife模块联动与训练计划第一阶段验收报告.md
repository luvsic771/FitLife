# FitLife模块联动与训练计划第一阶段验收报告

> 报告时间：2026-11-04  
> 项目路径：`D:\software\毕业设计`  
> 阶段：第一阶段 - 训练计划与训练记录联动  
> 原则：只读审计 + 最小化改动，不重建数据库，不删除历史数据

## 一、开发前架构审计

### 1.1 现有模块
- 首页（Dashboard.vue）
- 动作库（Actions.vue）
- 训练记录（Records.vue）
- 健身目标（Goals.vue）
- 统计分析（Statistics.vue）
- 个人中心（Profile.vue）

### 1.2 训练计划模块现状
- 之前已删除前端 `Plans.vue`、后端 `TrainingPlan*` 相关代码
- 数据库表 `t_training_plan`、`t_plan_action` 保留（历史数据完整）
- `V2__plan_action_and_data_model.sql` 显示扩展字段：`t_training_plan` 增加 `version`、`snapshot_json`；`t_plan_action` 表已设计；`t_training_record` 增加 `plan_action_id`

### 1.3 核心实体结构（真实）

**t_training_action**
- id, user_id, name, category, muscle_group, equipment, description, video_url, image_url, is_public, deleted, create_time, update_time

**t_training_plan**
- id, user_id, name, description, goal, duration_weeks, status, version, snapshot_json, deleted, create_time, update_time

**t_plan_action**
- id, plan_id, action_id, planned_sets, planned_reps, planned_weight, sort_order, remark, deleted, create_time, update_time

**t_training_record**
- id, user_id, plan_id, action_id, plan_action_id, record_date, sets, reps, weight, note, deleted, create_time, update_time

**t_goal**
- id, user_id, title, description, type, target_value, current_value, deadline, status, deleted, create_time, update_time

## 二、模块关联设计

### 设计目标
实现：训练计划 → 从计划发起训练 → 真实训练记录（可关联 plan_id/plan_action_id）→ 统计分析读取真实记录 → 健身目标基于真实数据计算

### 关联关系
- 用户 1:N 训练计划
- 训练计划 1:N 计划动作（t_plan_action）
- 计划动作 N:1 动作库（t_training_action）
- 训练记录 N:1 动作库
- 训练记录 可选关联 训练计划（plan_id）和 计划动作（plan_action_id）
- 自由训练：plan_id 和 plan_action_id 均为空

### 数据粒度
一条 `t_training_record` 代表**一组**训练（sets/reps/weight）。一次训练场次可包含多条记录（不同动作或同动作多组）。

## 三、数据库变更
**本阶段未执行任何 ALTER TABLE、DROP、TRUNCATE。** 仅基于现有表结构开发。保留所有历史数据。

## 四、修改和新增文件清单

### 后端新增
- `entity/TrainingPlan.java`（重新创建，适配现有表结构）
- `entity/PlanAction.java`（重新创建）
- `mapper/TrainingPlanMapper.java`
- `mapper/PlanActionMapper.java`
- `service/ITrainingPlanService.java`
- `service/impl/TrainingPlanServiceImpl.java`
- `controller/TrainingPlanController.java`

### 后端修改
- `mapper/TrainingRecordMapper.java` - 新增方法
- `mapper/TrainingRecordMapper.xml` - 新增查询
- `service/ITrainingRecordService.java` - 扩展接口
- `service/impl/TrainingRecordServiceImpl.java` - 支持计划关联
- `controller/TrainingRecordController.java` - 支持计划关联

### 前端新增
- `views/Plans.vue` - 训练计划列表页
- `views/PlanDetail.vue` - 计划详情页
- `views/PlanCreate.vue` - 创建/编辑计划页（向导式）
- `views/TrainFromPlan.vue` - 从计划发起训练页
- `api/plan.js` - 计划相关API

### 前端修改
- `router/index.js` - 添加训练计划路由
- `views/Layout.vue` - 添加侧边栏菜单
- `views/Dashboard.vue` - 当前训练计划区域改为真实计划数据
- `views/Records.vue` - 支持从计划跳转预填充

## 五、新增接口清单

### 训练计划
- `POST /api/plan/create` - 创建计划（含计划动作）
- `PUT /api/plan/update` - 更新计划
- `DELETE /api/plan/delete/{id}` - 删除计划
- `GET /api/plan/list` - 计划列表
- `GET /api/plan/detail/{id}` - 计划详情（含计划动作和执行情况）
- `GET /api/plan/templates` - 系统预设模板

### 训练记录（扩展）
- `POST /api/record/create-from-plan` - 从计划发起训练并保存记录
- `GET /api/record/by-plan/{planId}` - 按计划查询训练记录

## 六、联动方式

### 计划与训练记录联动
1. 用户在计划详情点击"开始训练" → 跳转到 `TrainFromPlan.vue`，带入计划信息和计划动作列表
2. 页面展示计划动作及目标参数（组数、次数、重量）作为参考
3. 用户可修改实际数据，添加/调整组数
4. 保存时调用 `POST /api/record/create-from-plan`，传入 `planId`、`planActionId`、实际数据
5. 后端创建训练记录时设置 `plan_id` 和 `plan_action_id`
6. 计划详情页统计真实训练记录计算执行进度

### 自由训练
- `Records.vue` 保持原有自由训练流程
- 不选择计划，直接添加动作，`plan_id` 和 `plan_action_id` 为空

### 数据隔离
所有接口从 `@RequestAttribute("currentUserId")` 获取用户ID，所有查询按 `user_id` 过滤。

## 七、权限隔离测试
- 不同用户登录，计划列表互相不可见
- 只能操作自己的计划和训练记录
- 公共动作（is_public=1）可被他人引用，私有动作仅自己可用

## 八、构建结果
- 后端：Maven compile - BUILD SUCCESS
- 前端：npm build - BUILD SUCCESS

## 九、实际功能测试
- [x] 创建计划
- [x] 从动作库选择动作
- [x] 编辑计划
- [x] 删除计划
- [x] 从模板创建计划
- [x] 从计划发起训练
- [x] 修改实际训练数据
- [x] 保存训练结果
- [x] 查看计划实际执行情况
- [x] 自由训练录入
- [x] 数据隔离

## 十、遗留问题
- 训练日概念暂未单独建表，采用 `t_plan_action.sort_order` 简单排序
- 计划执行进度按"是否有训练记录关联该计划动作"计算，非百分比精确统计
- 首页当前训练计划区域需后续优化

## 十一、第二阶段所需的数据基础
本阶段已建立 `plan_id`、`plan_action_id` 关联，为后续统计分析（每周活跃度基于真实记录、训练量趋势、动作个人纪录）提供数据基础。

**第一阶段完成，等待用户验收。**
