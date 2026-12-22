# FitLife 系统总体架构设计

## 文档元信息

| 项目 | 内容 |
|---|---|
| 文档名称 | FitLife 系统总体架构设计 |
| 文档编号 | FITLIFE-DESIGN-ARCH-001 |
| 文档版本 | V1.0 |
| 编制日期 | 2026-11-10 |
| 项目阶段 | 总体设计（不修改业务代码、不执行数据库迁移、不删除旧表/旧字段/历史数据） |
| 项目名称 | FitLife 个人健身管理系统（本科毕业设计） |
| 文档状态 | 总体设计基线草案，供后续数据库、接口、前端、AI、备份与测试设计共同引用 |
| 依据材料 | 《FitLife 需求规格说明书》V1.0、《FitLife 需求决策台账》V1.0、`docs/11-FitLife整体稳定性修复报告.md`、`docs/12-数据库迁移执行报告.md`、`docs/13-接口测试验证报告.md`、现有 `backend`/`frontend` 代码与 `database/schema_final.sql` |
| 约束声明 | 本文只描述目标架构与增量演进方案，**不包含任何代码修改、数据库迁移或数据删除操作**；所有新表/新字段均为规划，落地须另立迁移脚本并按阶段验收 |

### 修订记录

| 版本 | 日期 | 修订内容 | 修订人 |
|---|---|---|---|
| V1.0 | 2026-11-10 | 首版：分层架构、模块划分、横切设计、部署视图、非功能设计与复用边界 | 系统架构设计 |

---

## 1. 文档目的与范围

### 1.1 目的

本文用于冻结 FitLife 在“总体设计”阶段的系统架构基线，回答以下问题：

1. 系统由哪些层、哪些模块组成，模块之间如何依赖；
2. 现有代码如何在不推倒重建的前提下增量演进；
3. 认证、用户隔离、事务、逻辑删除、时间、字符集等横切规则如何统一；
4. 模板 → 安排 → 执行 → 记录 → 统计/PR → AI → 建议应用 → 备份的数据如何流动；
5. 本地开发与演示环境如何部署运行；
6. 已知技术约束与风险如何控制。

### 1.2 范围

**在范围内：**

- 单用户角色的个人健身管理系统：认证与资料、动作库、训练模板、训练安排、训练会话与逐组打卡、训练记录、PR、统计与日历、AI 分析、AI 建议应用/撤销、JSON 备份恢复、Dashboard。
- 后端 Java 17 + Spring Boot 2.7.18 + MyBatis-Plus 3.5.5 + MySQL 5.6.21。
- 前端 Vue 3 + Vite 5 + Element Plus + ECharts + Vue Router + Axios。
- 对现有表、现有接口、现有前端页面的兼容与增量扩展。

**不在范围内：**

- 多人协作、教练/管理员角色、社交、支付、移动原生 App。
- 生产级高可用、容器编排、Redis/消息队列等未在当前技术栈中确认的中间件。
- 复杂机器学习推荐、自动修改用户计划的“自主 Agent”能力。
- 本阶段实际编写业务代码、执行 SQL 迁移、变更数据。

### 1.3 术语

| 术语 | 含义 |
|---|---|
| 模板（Template） | 可复用的训练内容蓝图，分为系统预设模板与个人模板，不承载实际完成数据 |
| 安排（Schedule） | 用户在周期内计划执行的训练任务集合，属于“计划层” |
| 安排明细（Schedule Item） | 安排中某个训练日的某个动作及其计划组数/次数/重量 |
| 会话（Session） | 用户某次实际训练的执行实例，可关联安排，也可自由训练 |
| 会话动作（Session Action） | 会话内对某个动作的执行快照与汇总 |
| 逐组记录（Set Record） | 某会话某动作某一组的计划值与实际完成值，是实际训练事实的最小粒度 |
| 训练记录（Record） | 训练事实的聚合行；旧数据为聚合记录，新会话结束时按动作汇总写入 |
| 有效组（Effective Set） | 满足 S-13 判定规则的组：已完成、实际次数 > 0、且负重动作实际重量 > 0 或自重动作 |
| PR | Personal Record，个人最佳表现，基于有效组动态计算并可缓存 |
| 计划值/实际值 | 计划值来自模板/安排，仅作默认与对比；实际值只能来自用户填写或确认 |

### 1.4 架构原则

| 原则 | 说明 |
|---|---|
| 不推倒重建 | 保留现有可运行代码、表结构、接口路径与历史数据；新增能力以“增量字段 + 增量表 + 增量接口”实现 |
| 计划与实际分离 | 模板/安排是计划，会话/逐组/记录是事实；计划值不得自动写入实际值（C-05） |
| 事实可追溯 | 统计、PR、AI 输入必须能回溯到有效组或记录；AI 报告保存生成时快照（C-10） |
| 用户隔离优先 | 所有业务读写以 JWT 中的 userId 为唯一身份来源，禁止信任前端传入 userId（C-26） |
| 删除优先逻辑删除 | 业务删除不物理删除历史；删除安排不删记录（C-03、C-27） |
| 兼容 MySQL 5.6 | 不使用 JSON 类型、窗口函数、CTE、`ADD COLUMN IF NOT EXISTS` 等高版本特性（S-17） |
| 小事务、可重试 | 事务只包住必要的数据库写操作；AI 等外部调用不放在事务内；关键写操作具备幂等或唯一约束 |

---

## 2. 架构总览

### 2.1 逻辑分层

```text
┌──────────────────────────────────────────────────────────────────────┐
│ 前端展示层（Browser / Vue 3 SPA，开发端口 3000）                       │
│  Views 页面  │  Components 组件  │  Vue Router 路由  │  ECharts 图表  │
│  Axios 请求实例（baseURL=/api，Authorization 头携带 token）            │
└───────────────────────────────┬──────────────────────────────────────┘
                                │ HTTP/JSON，Vite 代理 /api → :8080
┌───────────────────────────────▼──────────────────────────────────────┐
│ 接口层（Spring MVC，端口 8080）                                        │
│  LoginInterceptor 登录拦截 → Controller → 参数校验 → Result 统一响应  │
│  GlobalExceptionHandler（规划） │ CORS │ 请求日志/错误日志             │
└───────────────────────────────┬──────────────────────────────────────┘
                                │ 方法调用（DTO / VO）
┌───────────────────────────────▼──────────────────────────────────────┐
│ 业务服务层（Service / ServiceImpl，@Transactional）                    │
│  auth │ action │ template │ schedule │ execution │ record │ pr        │
│  statistics │ calendar │ ai │ backup │ goal                           │
│  业务规则校验 │ 用户归属校验 │ 事务边界 │ 聚合与换算                     │
└───────────────┬───────────────────────────────────┬──────────────────┘
                │ Mapper 接口                        │ HTTPS（仅 AI 模块）
┌───────────────▼───────────────────┐   ┌───────────▼──────────────────┐
│ 数据访问层（MyBatis-Plus Mapper）  │   │ 外部服务层                    │
│  BaseMapper + 自定义 XML SQL       │   │ DeepSeek chat/completions     │
│  分页插件 PaginationInnerInterceptor│   │ 仅后端持有 DEEPSEEK_API_KEY   │
└───────────────┬───────────────────┘   └──────────────────────────────┘
                │ JDBC（mysql-connector-java 5.1.49）
┌───────────────▼──────────────────────────────────────────────────────┐
│ 数据存储层（MySQL 5.6.21，InnoDB，utf8mb4）                            │
│  t_user / t_training_action / t_training_plan / t_plan_action         │
│  t_training_record / t_training_schedule / t_training_schedule_item   │
│  t_goal + 规划中的模板/会话/逐组/PR/AI/备份表                          │
└──────────────────────────────────────────────────────────────────────┘
```

### 2.2 分层职责

| 层 | 职责 | 不做什么 |
|---|---|---|
| 前端展示层 | 页面渲染、表单交互、路由守卫、图表展示、调用后端接口、展示加载/空/错误状态 | 不计算权威统计口径、不直接拼接 SQL、不接触 AI Key、不信任本地 userId |
| 接口层 | 路由映射、JWT 解析与注入、参数格式校验、统一响应、异常转换、CORS | 不写复杂业务规则、不直接操作 Mapper、不开启大事务 |
| 业务服务层 | 业务规则、状态机、归属校验、事务边界、聚合换算、AI 调用编排、导入导出编排 | 不返回数据库实体给前端（建议 DTO/VO）、不在事务内做远程调用 |
| 数据访问层 | CRUD、条件查询、分页、聚合 SQL、逻辑删除过滤 | 不包含业务判断、不做跨模块编排 |
| 数据存储层 | 持久化、索引、字符集、事务 | 不依赖外键约束（现库无外键，I-09） |
| 外部服务层 | DeepSeek 调用、超时/重试/限流、响应解析 | 不把密钥、原始身份信息发送给外部 |

### 2.3 部署单元

| 部署单元 | 形态 | 说明 |
|---|---|---|
| `frontend` | 静态 SPA（开发时 Vite dev server） | 开发端口 3000，`/api` 代理到 8080；生产可构建 `dist` 由 Nginx 托管（本期不做生产部署） |
| `backend` | Spring Boot 可执行 JAR / `mvn spring-boot:run` | 端口 8080，内嵌 Tomcat |
| `MySQL` | 本地 MySQL 5.6.21 服务 | 数据库 `fitness_management`，端口 3306 |
| DeepSeek | 外部 HTTPS API | 仅 AI 分析流程调用，可降级为不可用 |

### 2.4 关键架构决策摘要

| 编号 | 决策 | 依据 |
|---|---|---|
| AD-01 | 保留现有分层与包结构，新增模块进入 `com.fitness.module.<module>` 子包，旧类不迁移 | 降低回归风险，符合“不推倒重建” |
| AD-02 | 统一响应继续使用 `Result<T>`（code/message/data），新增全局异常处理与错误码规范 | I-01 |
| AD-03 | 认证继续使用 JWT + 拦截器 + `currentUserId` 注入；兼容裸 token 与 Bearer 前缀 | I-02、I-03、Q-10 |
| AD-04 | 计划层（模板/安排）与事实层（会话/逐组/记录）分离；记录保留聚合兼容行 | C-01、S-08、S-10 |
| AD-05 | 删除采用逻辑删除；安排删除不级联记录；模板/安排变更不回溯历史 | C-03、C-04、S-06 |
| AD-06 | AI 由后端调用 DeepSeek，报告快照落库，建议应用走“校验 + 事务 + 历史 + 可撤销” | C-09 至 C-13 |
| AD-07 | 所有新增表使用 InnoDB + utf8mb4，不使用外键，不使用 MySQL 5.7+ 特性 | S-17 |
| AD-08 | 旧 `t_training_plan`/`t_plan_action` 只读保留；旧 8 条记录保留并标记为历史聚合记录 | C-16、S-10 |

---

## 3. 现有技术栈清单与版本

> 以下版本以仓库中的 `backend/pom.xml`、`frontend/package.json` 为准；运行环境版本以 `docs/13-接口测试验证报告.md` 的现场记录为准。README 中个别版本已过期，不作为依据。

### 3.1 后端技术栈

| 组件 | 实际版本/配置 | 来源 | 说明 |
|---|---|---|---|
| Java | 17 | `pom.xml` `<java.version>17</java.version>` | 运行环境记录为 17.0.12 |
| Spring Boot | 2.7.18 | `spring-boot-starter-parent` | 提供 Spring MVC、Jackson、Tomcat、Validation |
| Spring Web | 由 Boot 2.7.18 管理 | `spring-boot-starter-web` | REST 接口 |
| Spring Validation | 由 Boot 2.7.18 管理 | `spring-boot-starter-validation` | DTO 参数校验（现有代码主要用 `Assert`） |
| Spring Security Crypto | 由 Boot 2.7.18 管理 | `spring-security-crypto` | BCrypt 密码编码，不引入完整 Spring Security 过滤链 |
| MyBatis-Plus | 3.5.5 | `pom.xml` 属性 | `mybatis-plus-boot-starter`、分页插件、逻辑删除 |
| MySQL Connector/J | 5.1.49 | `pom.xml` | 兼容 MySQL 5.6；驱动类 `com.mysql.jdbc.Driver` |
| JJWT | 0.11.5（api/impl/jackson） | `pom.xml` 依赖 | 注意：`pom.xml` 中 `jwt.version=0.9.1` 属性未被引用，实际为 0.11.5 |
| Lombok | 1.18.30 | `pom.xml` | `@Data`、`@Slf4j` |
| commons-codec | 1.15 | `pom.xml` | 通用编码工具 |
| JUnit | Spring Boot Test 管理 | `spring-boot-starter-test` | 现有测试覆盖较少，后续补充 |
| Maven | 3.6.3+（README） | `README.md` | 未在仓库锁定版本 |

### 3.2 前端技术栈

| 组件 | 声明版本 | 来源 | 说明 |
|---|---|---|---|
| Vue | `^3.4.21` | `package.json` | Composition API / SFC |
| Vue Router | `^4.4.0` | `package.json` | `createWebHistory` |
| Element Plus | `^2.7.0` | `package.json` | UI 组件库，按需自动导入 |
| Element Plus Icons | `^2.3.1` | `package.json` | 图标 |
| Axios | `^1.6.7` | `package.json` | 统一请求实例，`baseURL=/api` |
| ECharts | `^5.5.0` | `package.json` | 图表 |
| vue-echarts | `^6.1.0` | `package.json` | Vue 图表封装 |
| Vite | `^5.3.0` | `package.json` | 开发服务器与构建 |
| @vitejs/plugin-vue | `^5.1.0` | `package.json` | Vue 插件 |
| unplugin-vue-components | `^0.27.0` | `package.json` | Element Plus 组件自动导入 |
| unplugin-auto-import | `^0.18.0` | `package.json` | API 自动导入 |
| Node.js | 未在 `engines` 锁定 | `README.md` 记 16+ | **风险**：Vite 5 通常要求 Node 18+，以本机实际为准，后续建议锁定 |

### 3.3 数据与运行环境

| 项目 | 实际值 | 依据 |
|---|---|---|
| 数据库 | `fitness_management` | `application.yml`、`docs/12` |
| MySQL | 5.6.21 | `docs/12`、`docs/13` |
| 存储引擎 | InnoDB | 现有建表脚本 |
| 字符集 | utf8mb4 | `schema_final.sql`、`docs/12` |
| 数据库端口 | 3306 | JDBC URL |
| 后端端口 | 8080 | `application.yml` |
| 前端开发端口 | 3000 | `package.json`、`vite.config.js` |
| JDBC 时区 | `serverTimezone=Asia/Shanghai` | `application.yml` |
| 连接池 | HikariCP（Spring Boot 默认） | `docs/13` 记录正常 |

### 3.4 版本相关注意事项

1. `pom.xml` 中 `jwt.version` 属性值为 0.9.1，但依赖实际写死 0.11.5；文档与评审以 0.11.5 为准，建议后续清理无用属性（非本阶段）。
2. README 写 MyBatis-Plus 3.5.3.1，与 `pom.xml` 的 3.5.5 不一致；以 `pom.xml` 为准。
3. 现有前端 `package.json` 没有 Pinia、没有 jsPDF/html2canvas；PDF 导出、全局状态管理如后续引入，属于新增依赖，必须在阶段报告中记录。
4. 当前后端没有 Flyway/Liquibase，迁移脚本以 `backend/src/main/resources/db/migration/` 手工执行；后续迁移继续采用“版本化 SQL + 执行报告”，不擅自引入自动迁移框架。

---

## 4. 后端模块划分

### 4.1 包结构规划

**基线包（现有，保留不迁移）：**

```text
com.fitness
├─ FitnessApplication
├─ config            # JwtProperties / LoginInterceptor / McvConfig / MyBatisPlusConfig / PasswordConfig
├─ controller        # 现有 Controller
├─ service           # 现有 Service 接口
│  └─ impl           # 现有 Service 实现
├─ mapper            # 现有 Mapper
├─ entity            # 现有实体
├─ dto               # Result / LoginDTO 等
└─ utils             # JwtUtil / DateUtil
```

**增量包（规划，新增代码进入；不移动旧类）：**

```text
com.fitness
├─ common
│  ├─ result          # Result 复用/扩展、PageResult、ErrorCode
│  ├─ exception       # BizException、GlobalExceptionHandler
│  ├─ constant        # 状态枚举、来源类型、重量类型、AI 状态
│  └─ util            # 日期边界、脱敏、JSON 工具
├─ module
│  ├─ auth            # 认证与资料（新类；旧 UserController 保留）
│  ├─ action          # 动作库扩展
│  ├─ template        # 模板持久化、复制、推荐、替换
│  ├─ schedule        # 安排生命周期、冲突、主安排、漏练顺延
│  ├─ execution       # 会话、会话动作、逐组打卡、休息计时
│  ├─ record          # 记录查询、历史兼容、记录写入口
│  ├─ pr              # PR 计算与缓存
│  ├─ statistics      # 统计聚合
│  ├─ calendar        # 训练日历
│  ├─ ai              # 授权、分析、报告、建议、应用历史
│  ├─ backup          # JSON 导出/导入
│  └─ goal            # 目标
└─ integration
   └─ deepseek        # DeepSeek 客户端、请求/响应模型、超时与重试
```

每个 `module.<name>` 内部按需建立 `controller / service / service.impl / mapper / entity / dto / vo` 子包；若某模块只做只读聚合（如 calendar），可以只有 `service + vo`，不强行建全套。

**包路径规则：**

| 规则 | 说明 |
|---|---|
| 新功能只进 `module` | 不在旧 `controller/service` 包继续堆新类 |
| 旧类不移动 | 避免大范围 import、Bean 名称、Mapper XML namespace 变更引发回归 |
| 旧 Controller 可委托 | 旧路径保留，内部逐步委托到新模块 Service |
| 新路径不与旧路径冲突 | 旧 `/api/templates` 与新 `/api/training-templates` 并存（A-01） |
| Mapper XML namespace 与接口全限定名一致 | 新增 Mapper 放 `resources/mapper` 或按模块分目录，需同步 `mapper-locations`（设计建议） |

### 4.2 模块清单

| 模块 | 核心职责 | 依赖模块 | 增量包路径（设计建议） | 现状/落地方式 | 主要表 |
|---|---|---|---|---|---|
| **auth** | 注册、登录、JWT 签发与解析、BCrypt、当前用户资料、登录拦截、用户隔离基础 | 无（被所有模块依赖） | `com.fitness.module.auth.*`；现有 `UserController`、`UserServiceImpl`、`LoginInterceptor`、`JwtUtil` 保留 | 已具备；增量补 Bearer 兼容、资料扩展字段、异常统一 | `t_user` |
| **action** | 动作库 CRUD、搜索筛选、公共/个人动作、动作类型与重量计算类型、停用标记 | auth | `com.fitness.module.action.*`；现有 `TrainingActionController` 保留 | 已具备基础；增量字段 `action_type`、`weight_type`、`is_active`（S-12） | `t_training_action` |
| **template** | 系统/个人模板持久化、模板明细、复制、删除、规则推荐、动作替换、模板详情 | auth、action | `com.fitness.module.template.*` | 现状为硬编码 3 套（I-07）；新增持久化表与 `/api/training-templates`，旧接口保留只读 | `t_training_template`、`t_training_template_item`、`t_training_action` |
| **schedule** | 安排 CRUD、从模板生成、生命周期状态机、主安排、冲突检测、复制、归档、漏练顺延、到期提醒 | auth、template、action | `com.fitness.module.schedule.*`；现有 `TrainingScheduleController/ServiceImpl` 扩展 | 现有表已存在（I-05）；增量字段（S-03）与状态接口 | `t_training_schedule`、`t_training_schedule_item`、可选 `t_training_schedule_day_override`、`t_training_schedule_change_log` |
| **execution** | 会话创建/开始/暂停/恢复/结束、会话动作快照、逐组记录、自动保存、休息计时、中断恢复、完成度 | auth、schedule、action、record | `com.fitness.module.execution.*` | 全新模块；按 S-08/S-09 建表 | `t_training_session`、`t_training_session_action`、`t_training_set_record` |
| **record** | 记录创建（自由/安排/会话汇总）、查询筛选、历史兼容、删除/修改边界、动作名称快照 | auth、action、schedule、execution | `com.fitness.module.record.*`；现有 `TrainingRecordController/ServiceImpl` 扩展 | 已具备聚合记录；增量字段 `session_id`、`source_type`、可选 `schedule_name_snapshot`（S-10、Q-02） | `t_training_record`、`t_training_set_record`、`t_training_session` |
| **pr** | 有效组判定、重量类型换算、Epley 估算、PR 动态计算与缓存、可追溯来源 | auth、action、record、execution | `com.fitness.module.pr.*` | 全新模块；可选缓存表 | `t_training_pr`、`t_training_set_record`、`t_training_record`、`t_training_action` |
| **statistics** | 总次数、有效组、训练量、频率、连续天数、动作表现、肌群分布、计划 vs 实际、趋势 | auth、record、execution、schedule、action、pr | `com.fitness.module.statistics.*`；现有 `StatisticsController` 保留路径、重写实现 | 现有接口部分为占位（`/plan/completion`、`/plan/compare` 返回 0）；增量实现 | 只读：`t_training_record`、`t_training_set_record`、`t_training_session`、`t_training_schedule*`、`t_training_action` |
| **calendar** | 自然日状态、计划任务、实际训练、跳过标记、合并多安排 | auth、schedule、execution、record | `com.fitness.module.calendar.*` | 全新模块；只读聚合 | 同上 + `t_training_schedule_day_override` |
| **ai** | 授权、数据组装与脱敏、限流、DeepSeek 调用、解析校验、报告快照、建议生成、应用、撤销、历史 | auth、statistics、pr、record、schedule、execution | `com.fitness.module.ai.*`、`com.fitness.integration.deepseek.*` | 全新模块；密钥仅后端 | `t_ai_user_consent`、`t_ai_analysis_report`、`t_ai_suggestion`、`t_ai_suggestion_apply_history` |
| **backup** | JSON 导出、导入校验、ID 重映射、关联重建、事务回滚、备份日志 | auth、template、schedule、execution、record、pr、goal | `com.fitness.module.backup.*` | 全新模块；不覆盖现有数据 | `t_data_backup_log` + 各业务表只读/写入 |
| **goal** | 目标 CRUD、进度更新、目标进度展示 | auth | `com.fitness.module.goal.*`；现有 `GoalController` 保留 | 已具备；补归属校验（现有 delete/progress 仅按 id） | `t_goal` |

> 说明：Dashboard 不单设后端模块，由前端聚合调用 schedule/record/statistics/pr/goal/ai 接口；如后续需要减少请求，可增加只读 `/api/dashboard` 聚合接口（设计建议，非本期必须）。

### 4.3 模块依赖关系

```text
                         ┌──────────┐
                         │   auth   │  （所有模块依赖：currentUserId / 拦截器）
                         └────┬─────┘
                              │
        ┌─────────────────────┼──────────────────────────┐
        │                     │                          │
   ┌────▼────┐          ┌─────▼─────┐              ┌─────▼─────┐
   │ action  │◄─────────│ template  │              │   goal    │
   └────┬────┘          └─────┬─────┘              └───────────┘
        │                     │
        │               ┌─────▼─────┐
        └──────────────►│ schedule  │
                        └─────┬─────┘
                              │
                        ┌─────▼─────┐
                        │ execution │
                        └─────┬─────┘
                              │ 汇总
                        ┌─────▼─────┐
        ┌──────────────►│  record   │◄──────────────┐
        │               └─────┬─────┘               │
        │                     │                     │
   ┌────▼────┐          ┌─────▼─────┐         ┌─────▼─────┐
   │   pr    │◄─────────│statistics │         │ calendar  │
   └────┬────┘          └─────┬─────┘         └───────────┘
        │                     │
        └──────────┬──────────┘
                   │
             ┌─────▼─────┐        ┌──────────────────┐
             │    ai     │───────►│ DeepSeek（外部）  │
             └─────┬─────┘        └──────────────────┘
                   │ 建议应用
             ┌─────▼─────┐
             │  backup   │（可读所有业务模块）
             └───────────┘
```

**依赖规则：**

1. 依赖方向自上而下，不允许 `action` 反向依赖 `template/schedule`。
2. `statistics/calendar/pr` 为只读聚合，不写业务表（PR 缓存表除外）。
3. `ai` 只通过 `statistics/pr/record/schedule` 的 Service 获取数据，不直接跨模块写表；建议应用通过 `schedule` 的受控方法执行。
4. `backup` 通过各模块的导入/导出服务协作，不直接拼 SQL 写多表。
5. 禁止循环依赖；如出现，抽公共 `common` 或事件/回调，不用 `@Lazy` 掩盖设计问题。

### 4.4 分阶段落地建议

> **阶段编号口径（已冻结）**：以用户《总体设计方案》第十七章为准，共 **阶段 0—11**；本节早期曾使用 D1—D8 工作包编号，现统一映射如下，后续所有文档/报告只使用官方阶段号，D 编号仅作历史备注。

| 官方阶段 | 目标 | 本架构工作包（历史编号） | 涉及模块 | 备注 |
|---|---|---|---|---|
| 阶段 0 | 现状审查与总体设计 | D0 | 全模块 | 本阶段，不修改代码/数据 |
| 阶段 1 | 训练模板模块 | D1 | template、schedule、action | 先解决硬编码模板与 action_id 映射（S-02） |
| 阶段 2 | 训练安排数据模型与后端接口 | D2 | schedule、record | 状态接口后端控制（A-05）、逻辑删除落地 |
| 阶段 3 | 训练安排前端 | D2 | schedule（前端） | 快速编辑/完整编辑/多安排展示 |
| 阶段 4 | 多安排、日程调整与生命周期 | D3 | schedule、calendar | 依赖 override/变更记录 |
| 阶段 5 | 训练会话与逐组打卡 | D4 | execution、record | 事实层核心，优先保证不伪造实际数据 |
| 阶段 6 | 训练记录与历史查询 | D4 | record | 自由训练、历史兼容、动作名称展示 |
| 阶段 7 | PR、统计与训练日历 | D5 | pr、statistics、calendar | 依赖逐组数据与日期边界修复 |
| 阶段 8 | AI 智能分析 | D6 | ai | 依赖统计/PR/记录稳定 |
| 阶段 9 | AI 建议应用与撤销 | D6 | ai、schedule | 后端校验 + 单事务 + 撤销条件 |
| 阶段 10 | JSON 备份与恢复 | D7 | backup | 依赖前面数据模型冻结 |
| 阶段 11 | 全流程回归与毕业设计演示 | D8 | 全模块 | 兼容清理、旧接口 deprecated、不删除历史数据 |

---

## 5. 前端模块划分与路由规划

### 5.1 目录规划

**前端模块划分：**

| 前端模块 | 主要页面/组件 | 职责 | 依赖 API（现有/规划） |
|---|---|---|---|
| 认证 | `Login`、`Register`、`Onboarding`、`Profile` | 登录注册、首次引导、资料维护、token 状态 | `/api/user/*` |
| 总览 | `Layout`、`Dashboard` | 导航、今日任务、主安排、本周汇总、PR/AI 入口 | schedule/record/statistics/pr/goal/ai |
| 动作 | `Actions` | 动作 CRUD、搜索筛选、公共/个人动作 | `/api/action/*` |
| 模板 | `TrainingTemplates`、`TemplateItemEditor` | 模板列表/详情、创建编辑复制删除、推荐、动作替换 | `/api/templates`（旧）、`/api/training-templates`（新） |
| 安排 | `TrainingScheduleList/Create/Edit/Detail`、`ScheduleConflictDialog` | 安排 CRUD、从模板生成、状态操作、冲突/负荷提示、顺延入口 | `/api/training-schedules*` |
| 执行 | `TrainingExecution`、`SetEditor`、`RestTimer` | 会话开始/暂停/恢复/结束、逐组打卡、自动保存、休息计时 | `/api/training-sessions*` |
| 记录 | `Records` | 记录查询/筛选/详情、自由记录、历史标记 | `/api/record/*`、`/api/training-records`（规划） |
| 日历/统计 | `Calendar`、`Statistics` | 日历状态、趋势/分布/计划对比 | `/api/calendar`、`/api/statistics/*` |
| PR | `PersonalRecords` | PR 卡片、趋势、来源追溯 | `/api/pr` |
| AI | `AiAnalysis`、`AiReportDetail`、`AiSuggestionDiff` | 授权、生成分析、报告快照、建议选择/应用/撤销 | `/api/ai/*` |
| 备份 | `Backup` | JSON 导出/导入、结果与历史 | `/api/backup/*` |
| 目标 | `Goals` | 目标 CRUD、进度 | `/api/goal/*` |

```text
frontend/src
├─ api
│  ├─ index.js          # 保留现有 Axios 实例（baseURL=/api、token 注入、401 处理）
│  ├─ auth.js
│  ├─ action.js
│  ├─ template.js
│  ├─ schedule.js
│  ├─ execution.js
│  ├─ record.js
│  ├─ pr.js
│  ├─ statistics.js
│  ├─ calendar.js
│  ├─ ai.js
│  ├─ backup.js
│  └─ goal.js
├─ components
│  ├─ PageHeader.vue / EmptyState.vue / ErrorState.vue
│  ├─ ScheduleConflictDialog.vue
│  ├─ TemplateItemEditor.vue
│  ├─ SetEditor.vue / RestTimer.vue
│  ├─ AiSuggestionDiff.vue
│  └─ charts/…
├─ composables
│  ├─ useAsyncState.js
│  ├─ useRestTimer.js
│  └─ useConfirm.js
├─ router/index.js      # 扩展现有路由，保留守卫
├─ utils
│  ├─ auth.js           # 现有 token/首次登录
│  ├─ format.js         # 日期、重量、时长格式化
│  └─ constants.js      # 状态/来源/重量类型枚举与文案
├─ views                # 现有 + 新增页面
└─ styles
```

**前端约束：**

- 保留单一 Axios 实例 `api/index.js`，新增模块 API 文件复用它，避免多实例导致 token/401 行为不一致。
- 枚举文案集中到 `constants.js`，页面不散落魔法数字（状态 0–4、source_type、weight_type）。
- 所有危险操作（删除安排、删除模板、提前结束、批量应用 AI 建议、导入备份）必须二次确认。
- 页面必须覆盖加载、空、错误、成功四态；AI 页面额外覆盖“未授权/限流/超时/解析失败”。

### 5.2 路由规划

| 路径 | 名称 | 组件 | 状态 | 说明 |
|---|---|---|---|---|
| `/login` | Login | `Login.vue` | 现有 | 登录 |
| `/register` | Register | `Register.vue` | 现有 | 注册 |
| `/onboarding` | Onboarding | `Onboarding.vue` | 现有 | 首次登录引导 |
| `/` | Layout | `Layout.vue` | 现有 | 重定向 `/dashboard` |
| `/dashboard` | Dashboard | `Dashboard.vue` | 现有 | 今日任务、主安排、本周汇总、最近记录、PR、目标、AI 入口 |
| `/actions` | Actions | `Actions.vue` | 现有 | 动作库 |
| `/templates` | Templates | `TrainingTemplates.vue` | 现有，升级 | 模板管理：系统/个人、复制、推荐、动作替换 |
| `/training-schedule` | TrainingScheduleList | `TrainingScheduleList.vue` | 现有 | 安排列表 |
| `/training-schedule/create` | TrainingScheduleCreate | `TrainingScheduleCreate.vue` | 现有 | 创建安排（可带模板） |
| `/training-schedule/edit/:id` | TrainingScheduleEdit | `TrainingScheduleEdit.vue` | **新增** | 完整编辑模式（F-01） |
| `/training-schedule/:id` | TrainingScheduleDetail | `TrainingScheduleDetail.vue` | 现有 | 详情/快速编辑 |
| `/training-execution/:sessionId?` | TrainingExecution | `TrainingExecution.vue` | **新增** | 会话执行：逐组打卡、休息计时、暂停/恢复/结束 |
| `/records` | Records | `Records.vue` | 现有，升级 | 记录查询、筛选、历史标记、详情 |
| `/calendar` | Calendar | `Calendar.vue` | **新增** | 月/周日历、状态图例、补录/跳过入口 |
| `/pr` | PersonalRecords | `PersonalRecords.vue` | **新增** | PR 卡片、趋势、来源 |
| `/ai` | AiAnalysis | `AiAnalysis.vue` | **新增** | 授权、生成分析、报告列表 |
| `/ai/reports/:id` | AiReportDetail | `AiReportDetail.vue` | **新增** | 报告详情、快照信息、建议选择/应用 |
| `/backup` | Backup | `Backup.vue` | **新增** | JSON 导出/导入、结果与历史 |
| `/goals` | Goals | `Goals.vue` | 现有 | 目标 |
| `/statistics` | Statistics | `Statistics.vue` | 现有，升级 | 趋势/分布/对比 |
| `/profile` | Profile | `Profile.vue` | 现有 | 资料 |
| `/:pathMatch(.*)*` | NotFound | `NotFound.vue` | 建议新增 | 404 |

**路由顺序注意：**

- `/training-schedule/create`、`/training-schedule/edit/:id` 必须放在 `/training-schedule/:id` **之前**，否则 `create`/`edit` 会被当作 `id` 匹配。
- 新增路由挂在 `Layout` 子路由下，统一使用现有守卫。
- 守卫保持：未登录 → `/login`；已登录访问登录/注册 → `/`；首次登录 → `/onboarding`。
- 建议在 `meta` 中增加 `title`、`requiresAuth`、`keepAlive`，便于面包屑与页面标题；不改变现有守卫语义。

### 5.3 页面与接口对应

| 页面 | 主要接口（现有/规划） | 关键组件 |
|---|---|---|
| Dashboard | `GET /api/training-schedules`、`/api/record/range`、`/api/statistics/*`、`/api/pr`（规划）、`/api/goal/list`、`/api/ai/reports`（规划） | 今日任务卡片、周趋势图、PR 卡片 |
| Actions | `/api/action/list`、`/search`、`/create`、`/update`、`/delete/{id}` | 动作表单、筛选器 |
| Templates | 旧 `/api/templates`（兼容）；新 `/api/training-templates`（规划） | 模板卡片、明细编辑、复制/推荐/替换对话框 |
| Schedule List | `/api/training-schedules`、状态操作（规划）、复制（规划） | 状态标签、主安排标记、冲突提示 |
| Schedule Create/Edit | `/api/training-templates/{id}`、`/api/training-schedules`、`/items`（现有） | 模板预加载、训练日选择、冲突检测 |
| Schedule Detail | `/api/training-schedules/{id}`、`/items-by-day`、状态操作 | 快速编辑、逐日动作、开始训练 |
| Training Execution | `/api/training-sessions`（规划）、`/sets`（规划）、结束汇总（规划） | 逐组表格、休息计时、暂停/恢复 |
| Records | `/api/record/range`、`/api/record/create`、`/update`、`/delete/{id}`；新查询接口（规划） | 筛选器、来源标签、详情抽屉 |
| Calendar | `/api/calendar`（规划） | 月历、状态图例、日详情 |
| PR | `/api/pr`（规划） | PR 卡片、ECharts 趋势、来源跳转 |
| AI | `/api/ai/consent`、`/analyze`、`/reports`（规划） | 授权对话框、生成进度、报告列表 |
| AI Report | `/api/ai/reports/{id}`、`/suggestions/{id}/apply`、`/applies/{id}/undo`（规划） | 5 段报告、数据依据、建议逐项选择、前后对比 |
| Backup | `/api/backup/export`、`/import`（规划） | 导出按钮、文件选择、导入结果报告 |
| Goals | `/api/goal/*` | 目标卡片、进度条 |
| Statistics | `/api/statistics/overview`、`/trend`、`/volume`、`/weekly-activity`、`/plan/*` | 趋势、分布、计划对比 |

### 5.4 前端状态与错误处理

- **认证状态**：继续使用 `localStorage` 保存 token 与用户信息，`utils/auth.js` 统一读写；401 清除并跳转登录。
- **请求错误**：现有拦截器只按 HTTP 状态处理；由于后端业务错误常以 HTTP 200 + `code != 200` 返回，**设计建议**在响应拦截器中增加业务码判断，并统一提示；401 仍走特殊分支。
- **并发 401**：现有 `isHandling401` 防重复处理保留。
- **加载/空/错误**：抽 `useAsyncState`，统一 `loading/error/empty`；AI、导入等长任务显示进度与取消/重试说明。
- **表单校验**：前端做格式与必填校验，后端做权威校验；前端校验不能替代后端归属与状态校验。
- **危险操作**：`ElMessageBox.confirm` 二次确认；删除安排提示“不会删除训练记录”，删除模板提示“不影响已生成安排”。

---

## 6. 关键横切设计

### 6.1 统一 Result 响应

现有 `com.fitness.dto.Result<T>` 结构为：

```json
{
  "code": 200,
  "message": "success",
  "data": {}
}
```

| 场景 | HTTP 状态（建议） | Result.code | 说明 |
|---|---|---|---|
| 成功 | 200 | 200 | `Result.success(data)` |
| 参数错误 | 400 | 400 | 字段缺失、格式错误、范围非法 |
| 未登录/过期 | 401 | 401 | 拦截器直接写 JSON（现有行为） |
| 无权限 | 403 | 403 | 非本人数据、AI 未授权可用 40301 |
| 不存在 | 404 | 404 | 资源不存在或已逻辑删除 |
| 状态冲突 | 409 | 409 | 安排状态不允许、会话已结束、重复分析进行中 |
| 限流 | 429 | 42901 | AI 频率超限 |
| 服务器错误 | 500 | 500 | 未预期异常，不暴露堆栈 |
| AI 上游失败/超时 | 502/504 | 50201/50401 | 统一转换为用户可读提示 |

**兼容策略：**

- 现有 Controller 多数在业务失败时仍返回 HTTP 200 + `Result.error(...)`；短期不强制改 HTTP 状态，避免破坏现有前端。
- 新接口建议 HTTP 状态与 `code` 对齐；前端拦截器同时判断 HTTP 状态与 `code`。
- 分页响应建议新增 `PageResult<T>`（`total`、`page`、`size`、`records`）放在 `data` 中，不改变 `Result` 外层。

### 6.2 全局异常处理建议

现状问题：大量 `Assert.notNull/hasText` 抛 `IllegalArgumentException`，没有全局异常处理时可能返回 500/HTML，前端提示不统一。

**设计建议（后续阶段实现）：**

| 异常 | 处理 |
|---|---|
| `BizException`（新增） | 返回业务码与消息，HTTP 400/403/409 等 |
| `IllegalArgumentException`（兼容现有 Assert） | 映射 400，消息取异常 message |
| `MethodArgumentNotValidException` / `BindException` | 400，拼接字段错误 |
| `ConstraintViolationException` | 400 |
| `HttpMessageNotReadableException` | 400，提示请求体格式错误 |
| `DuplicateKeyException` | 409，提示重复数据 |
| `NoHandlerFoundException` | 404 |
| `Exception` | 500，记录日志与 traceId，返回“系统繁忙”，不返回堆栈/SQL |
| AI 上游异常 | 502/504，单独错误码 |

实现位置：`com.fitness.common.exception.GlobalExceptionHandler`，`@RestControllerAdvice`；日志需带 `userId`、`path`、`traceId`（可由 MDC 生成），但不得记录密码、token、API Key。

### 6.3 JWT 认证与用户隔离

**现状（I-02、I-03）：**

- 前端 `api/index.js` 将 `localStorage.token` 直接放入 `Authorization` 头，**无 Bearer 前缀**。
- `LoginInterceptor` 读取 `Authorization`，调用 `JwtUtil.isExpired`、`parseToken`，把 `userId` 放入 `request.setAttribute("currentUserId", userId)`。
- 拦截 `/api/**`，排除 `/api/user/login`、`/api/user/register`。
- `JwtUtil` 使用 HS256，claim `userId`，过期时间默认 86400000ms（24h）。

**设计规则：**

1. 所有 `/api/**` 业务接口必须认证（含模板列表，当前 `/api/templates` 也会被拦截）。
2. `currentUserId` 只来自 JWT；Controller 不得从 `@RequestBody`、`@RequestParam` 接收 `userId` 作为权限依据。现有 Controller 已在写操作中覆盖 `userId`，新接口必须沿用。
3. 所有按 id 访问的资源必须做“归属校验”：先查资源，再比对 `resource.userId == currentUserId`；不能只靠前端隐藏。
4. 嵌套资源校验链：安排 → 明细 → 会话 → 会话动作 → 组记录，每一级都要校验父级归属。
5. **Bearer 兼容（Q-10，设计建议）**：拦截器先判断是否以 `Bearer ` 开头，是则截断；否则按裸 token 解析。前端现状不变，后续可平滑切换。
6. 401 响应继续使用 `Result.error(401, "...")` JSON；`Content-Type: application/json;charset=UTF-8`（现有仅 `application/json`，建议补 charset）。
7. JWT Secret 从 `JWT_SECRET` 环境变量读取，默认值仅用于本地开发；生产/演示环境必须显式设置，长度不少于 32 字节。
8. 暂不实现 refresh token、服务端 token 黑名单；退出登录由前端清除 token（设计建议：如后续需要强制失效，再引入版本号/黑名单）。
9. 密码使用 BCrypt（`PasswordConfig`），禁止明文/可逆加密；登录失败提示不区分“用户不存在/密码错误”。
10. CORS 现状 `allowedOriginPatterns("*") + allowCredentials(true)` 风险较高；**设计建议**开发环境限制为 `http://localhost:3000`，通过配置项切换，生产使用明确域名。

### 6.4 事务边界

| 场景 | 事务范围 | 说明 |
|---|---|---|
| 模板创建/编辑/复制/删除 | 模板主表 + 明细表 | 一次事务；编辑明细建议“逻辑删旧 + 插新”或逐条更新，需保证原子性 |
| 模板生成安排 | 安排主表 + 安排明细 | 一次事务；任一 action 映射失败整体回滚（C-25） |
| 安排状态流转 | 安排主表（+ 主安排清除其他标记） | 一次事务；设置主安排时 `UPDATE ... SET is_primary=0 WHERE user_id=?` 与目标设置同事务 |
| 安排删除 | 安排主表 + 明细逻辑删除 | 不级联记录；同事务内完成 |
| 会话开始/结束 | 会话 + 会话动作 + 组记录 + 汇总记录 | 结束时一次事务写汇总；逐组保存用短事务 |
| 逐组保存 | 单条/单组 upsert | 小事务；避免整会话长事务导致锁等待 |
| AI 报告落库 | 报告 + 建议（如一次生成） | 外部调用在事务外；解析成功后再短事务落库 |
| AI 建议应用 | 本次选中且通过校验的安排明细变更 + 应用历史 | 一次事务；任一失败回滚（C-11） |
| AI 撤销 | 恢复变更 + 更新撤销标记 | 一次事务；先校验可撤销条件 |
| JSON 导入 | 全部导入数据 | 单事务；大批量时分批插入但仍在同一事务，失败整体回滚 |
| 备份日志 | 独立短事务 | 不因日志失败影响主流程（设计建议） |

**规则：**

- 写方法使用 `@Transactional(rollbackFor = Exception.class)`；只读查询可用 `@Transactional(readOnly = true)`。
- 禁止在事务内调用 DeepSeek、HTTP、文件系统等外部资源；AI 调用完成后再开短事务落库。
- 避免同类自调用导致事务失效；跨 Service 调用走 Spring 代理。
- 大事务拆小：逐组保存不要包住整个会话；导入按批 `flush` 但事务不提前提交。
- 事务内不做耗时计算/大对象序列化；快照 JSON 可在事务外组装。
- 现有 `TrainingRecordServiceImpl.addRecord` 未加事务，后续涉及“记录 + 关联校验 + 汇总”时应补事务。

### 6.5 逻辑删除

- MyBatis-Plus 全局配置已指定 `logic-delete-field: deleted`、`logic-delete-value: 1`、`logic-not-delete-value: 0`。
- 现有 `t_user`、`t_training_action`、`t_training_plan`、`t_plan_action`、`t_training_record`、`t_goal` 已有 `deleted`；`t_training_schedule`、`t_training_schedule_item` 当前**没有** `deleted`，需按 S-03/S-06 增量添加。
- 新表统一带 `deleted TINYINT DEFAULT 0`；实体加 `@TableLogic`。
- 自定义 XML 查询必须手写 `deleted = 0`（MyBatis-Plus 只自动处理 BaseMapper 的通用方法）；现有 `TrainingRecordMapper.xml` 已这样做，新 SQL 必须遵守。
- 唯一索引与逻辑删除冲突：新业务表不要对“可删除业务键”建唯一索引；需要幂等时用“查询 + 更新”或唯一键包含 `deleted`（但删除后重建会冲突），推荐用业务状态控制。
- 删除安排：安排 + 明细逻辑删除；`t_training_record.schedule_id` 保留原值，展示时若安排已删，使用记录中的名称快照或显示“已删除安排”（Q-02）。
- 删除模板：只逻辑删除模板与明细；已生成安排保留 `source_template_id` 与参数副本，不回溯（C-04）。
- 删除记录：逻辑删除；会话汇总记录与逐组事实的删除边界需在流程设计中明确（建议会话汇总随会话删除，逐组不单独物理删）。
- 不使用物理 `DELETE` 清理业务数据；运维级清理必须单独审批并备份。

### 6.6 时间与时区

| 规则 | 说明 |
|---|---|
| 统一时区 | `Asia/Shanghai`；JDBC URL 已带 `serverTimezone=Asia/Shanghai`；建议 JVM 启动参数 `-Duser.timezone=Asia/Shanghai` |
| 数据库类型 | 自然日使用 `DATE`；时刻使用 `DATETIME`（不用 TIMESTAMP 规避时区转换差异） |
| API 日期格式 | `yyyy-MM-dd`；日期时间建议 `yyyy-MM-dd HH:mm:ss`，由 Jackson 统一配置 |
| 日期范围 | 后端统一转换为左闭右开 `[start 00:00:00, end+1 00:00:00)`，避免 `DATE(record_date)` 导致索引失效 |
| 周口径 | 周一为 1，周日为 7；`training_day` 表示周内第几天（S-05） |
| 周期锚点 | 设计建议：以 `start_date` 所在自然周的周一为第 1 周起点，到期日 = 周一 + `period_weeks*7 - 1`；早于 `start_date` 的训练日不生成。该公式需在阶段 1 冻结（关联 Q-03） |
| 统计边界 | 统计“含结束日当天”；连续天数按自然日集合计算，今日未训练时从昨日回溯 |
| 暂停时长 | 会话时长建议排除暂停时长；需在会话表增量记录暂停累计秒数（设计建议字段 `pause_total_seconds`） |
| 到期判断 | 以服务端当前日期为准，不信任前端时间 |

### 6.7 字符集

- 数据库/表统一 `utf8mb4`，排序规则建议 `utf8mb4_unicode_ci`（MySQL 5.6 可用）。
- JDBC 连接建议显式：`useUnicode=true&characterEncoding=UTF-8&connectionCollation=utf8mb4_unicode_ci`；现有 URL 使用 `characterEncoding=utf-8`，在 Connector/J 5.1.49 下通常映射到 utf8mb4，但需现场验证。
- 连接建立后执行 `SET NAMES utf8mb4`（可在连接池配置或初始化 SQL 中）；确保 MySQL 服务端 `character_set_server` 为 utf8mb4。
- HTTP 响应 `Content-Type: application/json;charset=UTF-8`；Spring 编码配置 `server.servlet.encoding.charset=UTF-8`、`force=true`（设计建议）。
- **已知问题**：`docs/13` 记录训练安排中文写入出现 `????`，说明连接/服务端字符集仍有不一致风险。该问题优先级高，需在阶段 1 前用“建表字符集 + 连接串 + 服务端变量 + 实际写入回读”四项验证闭环；本阶段只记录，不执行修复。
- MySQL 5.6 InnoDB 默认单列索引前缀 767 字节；utf8mb4 下 `VARCHAR(255)` 约 1020 字节，若需索引应使用 `VARCHAR(191)` 或前缀索引，避免 `Specified key was too long`。

### 6.8 MySQL 5.6 兼容约束

| 约束 | 影响 | 规避方式 |
|---|---|---|
| 无 `JSON` 类型 | AI 快照、建议、组合参数无法用 JSON 列 | 用 `TEXT`/`LONGTEXT` 存 JSON 字符串，应用层 Jackson 校验（S-15） |
| 无 `ADD COLUMN IF NOT EXISTS` | 迁移脚本重复执行报错 | 先查 `information_schema.COLUMNS`，存在则跳过；脚本分步执行（参考 docs/11 的 V2 修复） |
| 无 `CREATE INDEX IF NOT EXISTS` | 重复建索引报错 | 先查 `information_schema.STATISTICS`；或接受“失败可忽略”的分步脚本 |
| 无窗口函数/CTE | 复杂排名、连续区间统计难写 | Java 侧聚合，或自连接/临时表；数据量小可接受 |
| 无生成列 | 派生字段不能落库自动算 | 应用层计算，或统计时实时算 |
| `CHECK` 不生效 | 数据库层约束不可靠 | 后端参数校验 + 业务规则校验 |
| TEXT/BLOB 不能有默认值 | 建表默认值报错 | 允许 NULL，应用层补默认 |
| 索引前缀 767 字节 | 长 utf8mb4 字符串索引失败 | 控制长度/前缀索引 |
| 无 `utf8mb4_0900_ai_ci` | 排序规则不可用 | 使用 `utf8mb4_unicode_ci` |
| 无 `ALTER TABLE ... RENAME COLUMN` | 改列名麻烦 | 不做破坏性改名；必要时新增列 + 双写过渡 |
| 无 `DROP COLUMN IF EXISTS` | 清理脚本易报错 | 本阶段不删列；未来清理需存在性检查 |

### 6.9 日志、审计与可观测性

- 现有 `application.yml` 打开 MyBatis SQL 标准输出（`StdOutImpl`），开发期可接受；演示/生产建议改为日志框架输出并控制级别，避免 SQL 与参数泄露。
- 关键写操作记录：userId、资源 id、动作类型、结果；AI 调用记录耗时、状态、token 用量（不记录完整请求中的身份信息）。
- 错误日志带 traceId；前端提示文案与后端错误码分离。
- 备份/导入记录到 `t_data_backup_log`（可选表，S-16）。
- 当前无 Actuator；不建议为演示引入额外依赖，健康检查可用登录/模板接口冒烟。

---

## 7. 数据流设计

### 7.1 端到端数据流

```text
[系统模板/个人模板]
   │ 1. 选择模板、设置开始日期/周期/训练日
   ▼
[训练安排 Schedule + 安排明细 Item]  ←── 冲突检测/主安排/生命周期
   │ 2. 到训练日，创建会话（可关联安排）
   ▼
[训练会话 Session]
   │ 3. 按安排明细快照生成会话动作 SessionAction
   ▼
[会话动作 SessionAction]
   │ 4. 用户逐组填写实际重量/次数/完成
   ▼
[逐组记录 SetRecord] ──► 有效组判定（S-13）
   │ 5. 结束会话，按动作汇总
   ▼
[训练记录 Record]（source_type=1 会话汇总；旧记录 source_type=0；自由训练 source_type=2）
   │
   ├─► 6. 统计 Statistics（训练量/频率/肌群/完成度）
   ├─► 7. PR（最大重量/次数/单组量/1RM）
   └─► 8. 日历 Calendar（计划 vs 实际、跳过）
             │
             ▼
       9. AI 分析（授权→组装脱敏→限流→调用→解析→快照）
             │
             ▼
       10. AI 建议（逐项选择→对比→后端校验→事务应用→历史）
             │
             ▼
       11. 撤销（校验当前值=应用后值→事务恢复）
             │
             ▼
       12. JSON 备份/恢复（导出快照；导入新 ID + 关联重建）
```

### 7.2 关键数据流说明

| 编号 | 流向 | 触发 | 写入/读取 | 一致性要点 |
|---|---|---|---|---|
| DF-01 | 模板 → 安排 | 用户点击“使用模板” | 读模板/明细/动作；写安排/明细 | action_id 必须解析成功；整体事务；冲突提示不阻断确认 |
| DF-02 | 安排 → 会话 | 用户开始训练 | 读安排/明细；写会话/会话动作/计划组 | 安排必须属于当前用户且状态允许；计划值只作默认 |
| DF-03 | 逐组 → 记录 | 会话结束 | 读会话/组；写记录汇总 | 只汇总已完成且有效的组；一次会话每动作一行 |
| DF-04 | 记录/组 → 统计 | 查询统计 | 只读 | 会话汇总记录不得再用 `sets*reps*weight` 重复计算训练量；以逐组为准 |
| DF-05 | 组/记录 → PR | 查询 PR 或组保存后 | 读有效组；写/读 PR 缓存 | PR 必须带 `source_set_id`；缓存可重建 |
| DF-06 | 安排/会话/记录 → 日历 | 打开日历 | 只读 | 自然日状态；跳过与未完成区分 |
| DF-07 | 统计/PR/记录 → AI | 用户触发分析 | 读聚合数据；写报告/建议 | 发送前脱敏；快照不可变；限流 |
| DF-08 | AI 建议 → 安排 | 用户确认应用 | 读建议；写安排明细/历史 | 仅进行中安排的未完成内容；事务；前后值记录 |
| DF-09 | 撤销 → 安排 | 用户撤销 | 读历史/当前值；写安排明细/历史 | 当前值必须等于应用后值；事务 |
| DF-10 | 全量业务 → JSON | 导出/导入 | 读/写多表 | 导入全部新 ID；不覆盖；失败回滚 |

### 7.3 数据真相源（Source of Truth）

| 数据 | 真相源 | 派生/兼容数据 | 规则 |
|---|---|---|---|
| 计划内容 | `t_training_schedule_item` | 会话动作中的计划快照 | 安排修改不影响已完成会话/记录 |
| 实际训练事实 | `t_training_set_record` | `t_training_record` 聚合行 | 会话类记录的统计/PR 以逐组为准 |
| 历史聚合事实 | `t_training_record`（source_type=0） | 无逐组 | 保留原值，不虚构逐组/会话 |
| PR | 有效组动态计算 | `t_training_pr` 缓存 | 缓存可重建，不作为唯一事实 |
| AI 报告 | `t_ai_analysis_report.snapshot_json` | 页面展示 | 历史报告不随新数据变化 |
| 模板 | `t_training_template(_item)` | 旧硬编码模板接口 | 新前端以持久化模板为准；旧接口兼容只读 |
| 用户身份 | JWT `userId` | 前端 localStorage 用户信息 | 前端信息仅展示，权限以后端解析为准 |

---

## 8. 部署与运行视图

### 8.1 本地开发拓扑

```text
┌──────────────────────────┐        ┌──────────────────────────┐
│ 浏览器                    │        │ Vite Dev Server :3000     │
│ http://localhost:3000     │───────►│ /api 代理 → :8080         │
└──────────────────────────┘        └────────────┬─────────────┘
                                                   │
                                      ┌────────────▼─────────────┐
                                      │ Spring Boot :8080         │
                                      │ JWT 拦截 / REST / 事务     │
                                      └───────┬──────────┬───────┘
                                              │          │ HTTPS
                                   ┌──────────▼───┐  ┌───▼────────────────┐
                                   │ MySQL :3306   │  │ DeepSeek API        │
                                   │ fitness_manage│  │ api.deepseek.com    │
                                   └───────────────┘  └────────────────────┘
```

### 8.2 环境变量

| 变量 | 必填 | 用途 | 说明 |
|---|---|---|---|
| `DB_PASSWORD` | 是 | 数据库密码 | `application.yml` 使用 `${DB_PASSWORD}`；禁止写死在代码/文档/仓库 |
| `JWT_SECRET` | 建议必填 | JWT 签名密钥 | 默认值仅供本地；长度 ≥ 32 字节；更换后旧 token 全部失效 |
| `JWT_EXPIRATION` | 否 | token 有效期（ms） | 默认 86400000（24h） |
| `DEEPSEEK_API_KEY` | AI 功能必填 | DeepSeek 密钥 | 仅后端读取；缺失时 AI 接口返回明确错误，不影响其他功能 |
| `DEEPSEEK_BASE_URL` | 否 | DeepSeek 地址 | 设计建议默认 `https://api.deepseek.com`，便于测试环境切换 |
| `TZ` / `-Duser.timezone` | 建议 | 时区 | `Asia/Shanghai` |

### 8.3 启动方式

**1）启动 MySQL（Windows 服务方式示例）：**

```powershell
# 以本机实际服务名为准；不要执行任何迁移/删除脚本
net start MySQL
```

**2）启动后端：**

```powershell
$env:DB_PASSWORD = "<本地数据库密码>"
$env:JWT_SECRET = "<至少32字节随机字符串>"
$env:DEEPSEEK_API_KEY = "<DeepSeek API Key，可留空则 AI 不可用>"

cd "D:\software\毕业设计\backend"
mvn spring-boot:run
```

**3）启动前端：**

```powershell
cd "D:\software\毕业设计\frontend"
npm install
npm run dev
```

**4）访问：**

- 前端：`http://localhost:3000`
- 后端：`http://localhost:8080`
- 数据库：`127.0.0.1:3306/fitness_management`

### 8.4 启动顺序与冒烟验证

| 步骤 | 操作 | 期望 |
|---|---|---|
| 1 | MySQL 启动 | 3306 可连接，`fitness_management` 存在 |
| 2 | 后端启动 | 8080 监听，无数据库连接异常 |
| 3 | `POST /api/user/login` | 返回 `code=200`、`token`、`user` |
| 4 | 带 `Authorization: <token>` 调 `GET /api/templates` | 返回模板列表（该接口也受拦截器保护） |
| 5 | `GET /api/training-schedules` | 返回当前用户安排列表 |
| 6 | 前端登录 | 进入 Dashboard，无 401 循环 |
| 7 | 创建安排/记录冒烟 | 中文不乱码、归属正确、历史记录仍可查 |

**注意：**

- 不要在生产/演示环境使用默认 JWT Secret。
- 不要把 `DB_PASSWORD`、`DEEPSEEK_API_KEY` 写入 `application.yml` 或前端代码。
- 当前为单实例部署；AI 去重/限流若依赖内存锁，仅适用于单实例；多实例需数据库锁或 Redis（未在技术栈确认，标记为后续设计）。

### 8.5 生产部署（不在本期实施，仅设计建议）

- 前端 `npm run build` 生成 `dist`，Nginx 托管静态资源，`/api` 反向代理到后端。
- 后端以 JAR 运行，环境变量注入密钥；限制 CORS 域名；开启 HTTPS。
- MySQL 独立账号最小权限；定期备份（`mysqldump`），**不得**用应用接口做数据库级覆盖恢复。
- 生产日志脱敏、分级；AI Key 使用密钥管理，不落盘明文。

---

## 9. 非功能设计

### 9.1 安全

| 项 | 设计 |
|---|---|
| 密码 | BCrypt；登录失败统一提示；不返回密码字段（现有 `User` 返回需过滤，设计建议 VO） |
| 认证 | JWT HS256；拦截器统一 401；token 不放 URL |
| 授权 | 全链路 `userId` 归属校验；嵌套资源逐级校验；不信任前端 userId |
| 输入 | 后端参数校验（`@Valid` + 业务校验）；长度/范围/枚举白名单；防 SQL 注入（MyBatis `#{}`，禁用 `${}` 拼接用户输入） |
| 输出 | 错误不暴露堆栈/SQL/密钥；用户资料接口不返回 password |
| AI | Key 仅后端；发送前脱敏；日志不记录完整敏感 payload；模型输出当不可信数据校验 |
| 文件 | JSON 导入限制大小/深度/字段；不使用 `ObjectMapper` 默认多态类型；不执行导入内容中的任何代码 |
| CORS | 开发限制 localhost:3000；生产白名单；避免 `*` + credentials |
| 前端 | localStorage token 有 XSS 风险；通过转义、CSP（生产）、依赖审计降低；不引入不可信第三方脚本 |
| 限流 | AI 3 次/小时成功；登录/导入可加简单限流（设计建议，未确认） |

### 9.2 性能

| 项 | 设计 |
|---|---|
| 索引 | 现有 `user_id`、`plan_id`、`action_id`、`record_date`、`schedule_id`、`training_day` 等保留；新表按查询路径建复合索引（见下表） |
| 分页 | 使用 MyBatis-Plus `PaginationInnerInterceptor`；列表默认分页，`size` 上限 100；统计接口不分页但限制时间范围 |
| 避免 N+1 | 记录列表批量查动作名称（`IN` + Map）；日历按范围一次查安排/会话/记录；统计用聚合 SQL 或一次性内存聚合 |
| 统计 | 优先数据库聚合；MySQL 5.6 无窗口函数时用多条聚合 SQL + Java 合并；限制最大查询跨度（如 2 年） |
| AI | 输入限制最近 8–12 周或最近 N 条有效组；超出截断并在报告标注；避免超大 JSON |
| 缓存 | 系统模板数量少，可应用内缓存；PR 缓存表按需刷新；不引入未确认的 Redis |
| 写入 | 逐组保存单条 upsert；批量导入分批 `flush`；避免长事务锁表 |
| 前端 | 路由懒加载（现有已是动态 import）；图表按需渲染；大列表虚拟化（设计建议） |

**建议索引清单（规划，落地前需结合 `EXPLAIN` 调整）：**

| 表 | 建议索引 | 用途 |
|---|---|---|
| `t_training_template` | `(user_id, template_type, deleted)`、`(template_type, user_id, deleted)` | 我的模板/系统模板列表 |
| `t_training_template_item` | `(template_id, sort_order)`、`(action_id)` | 模板明细、动作引用检查 |
| `t_training_schedule` | `(user_id, status, deleted)`、`(user_id, start_date, end_date)`、`(user_id, is_primary)` | 列表、日历范围、主安排 |
| `t_training_schedule_item` | `(schedule_id, training_day, sort_order)`、`(action_id)` | 按日取动作、动作引用 |
| `t_training_session` | `(user_id, session_date)`、`(user_id, status)`、`(schedule_id, session_date)` | 历史会话、未完成会话、安排执行 |
| `t_training_session_action` | `(session_id, sort_order)`、`(action_id)` | 会话详情 |
| `t_training_set_record` | `(session_id, set_index)`、`(session_action_id, set_index)`、`(user_id, action_id, completed_time)` | 逐组恢复、PR/统计 |
| `t_training_pr` | `(user_id, action_id, pr_type)`、`(user_id, achieved_time)` | PR 查询/趋势 |
| `t_ai_analysis_report` | `(user_id, create_time)`、`(user_id, period_start, period_end)`、`(user_id, status)` | 报告列表、限流计数 |
| `t_ai_suggestion` | `(report_id)`、`(user_id, status)` | 建议列表 |
| `t_ai_suggestion_apply_history` | `(user_id, apply_time)`、`(suggestion_id)` | 应用历史/撤销 |
| `t_training_schedule_day_override` | `(schedule_id, original_date)`、`(user_id, new_date)` | 漏练顺延/跳过 |
| `t_goal` | `(user_id, status)` | 目标列表 |

### 9.3 可靠性

| 场景 | 设计 |
|---|---|
| AI 超时 | 连接超时 5s、读取超时 60s（AI-02）；超时返回 50401，不落成功报告 |
| AI 重试 | 仅网络异常/5xx 重试 1 次；4xx 不重试；重试仍失败则返回失败 |
| AI 限流 | 同一用户滚动 1 小时成功分析 ≤ 3 次（A-07）；失败不计；超限 42901 |
| AI 去重 | 同一用户同一周期存在“处理中”报告时拒绝并发请求（409）；单实例可用应用锁，多实例需 DB 锁（设计建议） |
| AI 解析失败 | 视为调用失败，不落库、不计数、不生成虚假报告（AI-03） |
| 事务 | 关键写操作事务 + `rollbackFor`；模板生成、建议应用、导入失败整体回滚 |
| 幂等 | 逐组保存按 `(session_action_id, set_index)` upsert；重复创建会话返回已有会话或 409；导入每次新 ID |
| 并发 | 主安排设置用事务/行锁；AI 应用用版本号或 `update_time` 乐观校验；安排状态流转后端校验当前状态 |
| 数据完整性 | 无外键，应用层保证；删除父资源不级联删事实；定期一致性检查（设计建议） |
| 备份 | 导入前提示先导出；导入失败回滚；数据库级备份由运维执行，应用不做覆盖恢复 |
| 降级 | AI 不可用不影响模板/安排/记录/统计；前端明确提示“AI 暂不可用” |

### 9.4 可维护性

- 分层与模块边界清晰；新增代码进 `module` 包，旧代码不迁移。
- DTO/VO 与实体分离，避免直接暴露 `password`、`deleted` 等字段；当前项目未引入 MapStruct，使用手写转换或 Spring `BeanUtils`（注意性能与字段名一致性）。
- 枚举与常量集中（状态、来源、重量类型、AI 状态），禁止魔法数字散落。
- SQL 统一放 Mapper XML 或注解，复杂统计 SQL 附注释与口径说明。
- 迁移脚本版本化（V3、V4…），每次执行前检查存在性，执行后出报告；禁止 `DROP/TRUNCATE`。
- 接口文档以 Markdown 维护，标注“现有/规划/deprecated”；后续可选引入 springdoc（新增依赖需记录）。
- 测试：优先覆盖状态机、有效组、PR 换算、限流、导入回滚、权限隔离；当前 `spring-boot-starter-test` 已具备。
- 日志规范：统一级别、traceId、关键业务字段；避免打印完整 token/密码/AI Key。

### 9.5 兼容性

- 旧表/旧字段/旧 8 条记录/2 条旧计划保留（C-16）。
- 旧接口 `/api/templates`、`/api/record/*` 保留；新接口并存，旧接口标记 deprecated（A-01、Q-08）。
- 旧前端路由保留；新增路由不改变现有路径语义。
- 旧聚合记录 `source_type=0`，不虚构逐组/会话；展示标记“历史简化记录”。
- MySQL 5.6 兼容（见 6.8）；JDK 17 与 Spring Boot 2.7.18 不升级。

---

## 10. 风险与约束清单

| 编号 | 风险/约束 | 影响 | 可能性 | 应对 | 阶段 |
|---|---|---|---|---|---|
| R-01 | MySQL 5.6 不支持 JSON/窗口函数/`IF NOT EXISTS` | 迁移失败、统计 SQL 不可用 | 高 | 按 6.8 规避；脚本先查 `information_schema`；分步执行 | 全程 |
| R-02 | 中文乱码（docs/13 已观察到 `????`） | 名称/描述不可读，演示失败 | 高 | 建表/连接/服务端/回读四步验证；统一 utf8mb4 | 阶段 1 前 |
| R-03 | 旧硬编码模板按名称匹配动作，无真实 action_id | 生成安排失败或错配（C-25） | 高 | 种子迁移时建立名称→action_id 映射；缺失动作补建；失败明确提示 | 阶段 1 |
| R-04 | `t_training_record` 聚合行与逐组事实重复统计 | 训练量虚高、PR 错误 | 高 | 统计/PR 对 `source_type=1` 以 `t_training_set_record` 为准；旧聚合行单独口径 | 阶段 3/4 |
| R-05 | 无外键，删除/导入可能产生孤儿数据 | 查询异常、统计偏差 | 中 | 应用层归属/存在性校验；导入两阶段映射；一致性巡检 | 全程 |
| R-06 | 安排只有周内 `training_day`，无日期实例表 | 漏练顺延、单日调整复杂（Q-03） | 高 | 用 `day_override` 只记录例外；不建全量实例表（S-05） | 阶段 4 |
| R-07 | 主安排唯一性未在 DB 约束 | 多主安排、首页展示不确定（Q-04） | 中 | 后端事务强制唯一；设置主安排时清除其他 | 阶段 2 |
| R-08 | JWT 裸 token 与 Bearer 混用 | 联调 401 | 中 | 拦截器兼容两种格式（Q-10）；文档标注 | 阶段 1 |
| R-09 | AI Key 缺失/额度/延迟/JSON 解析失败 | AI 功能不可用或报错不友好 | 中 | 明确错误码；超时/重试/限流；失败不落报告；可降级 | 阶段 6 |
| R-10 | AI 建议应用并发/部分失败 | 数据不一致 | 中 | 单事务、乐观锁、逐项校验、历史记录、可撤销 | 阶段 6 |
| R-11 | JSON 导入动作无法映射（跨库/删动作） | 导入失败或错配 | 中 | 失败即回滚并列出缺失动作；不按名称静默猜测（C-25）；可选用户确认后建动作 | 阶段 7 |
| R-12 | 逻辑删除 + 唯一索引冲突 | 重复插入失败 | 中 | 新表避免业务唯一索引；幂等用查询/状态控制 | 全程 |
| R-13 | CORS `*` + credentials | 安全风险 | 中 | 白名单配置化 | 阶段 1 |
| R-14 | 前端 Node 版本未锁定（Vite 5） | 构建失败 | 中 | 锁定 Node 18+；README 更新 | 阶段 1 |
| R-15 | 现有测试少、统计接口占位 | 回归风险 | 高 | 先补关键单测/接口测试；占位接口逐步实现 | 全程 |
| R-16 | PDF 导出依赖未引入 | AI 报告导出无法实现 | 低 | 前端 html2canvas+jsPDF（F-04，设计建议），引入前评审 | 阶段 6 |
| R-17 | 数据增长（逐组记录） | 查询变慢 | 低 | 索引、分页、按会话/日期归档查询；不物理删历史 | 阶段 8 |
| R-18 | 单实例内存锁 | 多实例 AI 去重失效 | 低 | 当前单实例可接受；多实例改 DB 锁/Redis | 后续 |
| R-19 | 旧接口/旧前端并存 | 维护成本 | 中 | 标记 deprecated；阶段 8 评估下线，不破坏兼容 | 阶段 8 |
| R-20 | 时区/日期边界不一致 | 统计跨日错误 | 中 | 统一 Asia/Shanghai + 左闭右开 + 服务端日期 | 全程 |

---

## 11. 与现有代码的复用与改造边界

### 11.1 总原则

**不推倒重建。** 现有可运行的用户、动作、安排、记录、目标、统计骨架继续保留；新能力以“加字段、加表、加接口、加页面”的方式增量实现。任何“重写/替换”必须先证明现有实现无法扩展，并在阶段报告中记录原因、影响与回滚方案。

### 11.2 后端复用与改造清单

| 现有资产 | 现状 | 处理方式 | 禁止 |
|---|---|---|---|
| `dto/Result.java` | code/message/data | 保留；新增 `PageResult`、`ErrorCode`；不改变外层结构 | 不改变现有字段名/类型 |
| `config/LoginInterceptor.java` | 裸 token、401 JSON | 保留；增量兼容 Bearer、补 charset、可选白名单配置 | 不绕过认证 |
| `utils/JwtUtil.java` | HS256、userId claim | 保留；补异常分类/日志；不改变 token 结构以免旧 token 失效 | 不引入不兼容算法 |
| `config/McvConfig.java` | CORS `*` + 拦截器 | 保留拦截器；CORS 改为可配置白名单（设计建议） | 不移除认证拦截 |
| `config/MyBatisPlusConfig.java` | 分页插件 | 保留；分页上限在 Service 控制 | 不关闭逻辑删除 |
| `UserController/UserServiceImpl` | 注册/登录/资料 | 保留；补 VO 脱敏、资料扩展字段、异常统一 | 不返回 password |
| `TrainingActionController/ServiceImpl` | 动作 CRUD/搜索 | 保留；增量字段与筛选；删除改逻辑/停用检查引用 | 不物理删除被引用动作 |
| `TrainingTemplateController` | 3 套硬编码模板 | 保留为 deprecated 只读兼容；新增持久化模板接口（A-01） | 不直接删除旧接口/旧前端引用 |
| `TrainingScheduleController/ServiceImpl` | 基础 CRUD + 明细 | 扩展状态机、复制、冲突、主安排、顺延；保留现有路径与方法 | 不重建表、不改旧字段语义 |
| `TrainingRecordController/ServiceImpl` | 聚合记录、自由/关联 | 保留；补归属校验、分页、source_type、session_id、名称快照；汇总接口 | 不删除旧 8 条记录、不改旧字段类型 |
| `StatisticsController` | 部分占位/按记录聚合 | 保留路径；重写实现，区分 source_type；新增统计接口 | 不用 `sets*reps*weight` 重复计算会话汇总 |
| `GoalController/GoalServiceImpl` | 目标 CRUD | 保留；补 delete/progress 的归属校验 | 不允许跨用户改目标 |
| `PasswordConfig` | BCrypt | 保留 | 不降级为 MD5/明文 |
| `application.yml` | DB/JWT/MP 配置 | 保留；补编码、Jackson 时区、AI 配置（环境变量） | 不写死密钥 |
| `TrainingRecordMapper.xml` | 手写 SQL + `deleted=0` | 保留；新增查询同样手写过滤 | 不用 `${}` 拼接 |
| 现有 8 条记录/2 条旧计划 | 历史数据 | 只读保留；`source_type` 回填 0（后续迁移） | 不删除/不篡改 |

### 11.3 前端复用与改造清单

| 现有资产 | 处理方式 |
|---|---|
| `api/index.js` | 保留唯一 Axios 实例；新增模块 API 复用；补业务码判断（设计建议） |
| `router/index.js` | 保留现有路由与守卫；新增路由；调整静态路由顺序 |
| `views/Layout.vue` | 保留导航；新增日历/PR/AI/备份入口 |
| `Dashboard.vue` | 增量接入真实统计/PR/当前安排；不重写布局除非必要 |
| `TrainingTemplates.vue` | 升级为模板管理；旧硬编码数据切换到新接口，保留降级提示 |
| `TrainingScheduleList/Create/Detail.vue` | 增量加状态操作、完整编辑、冲突提示、开始训练入口 |
| `Records.vue` | 保留自由/关联录入；增加筛选、来源标签、历史标记、详情 |
| `Statistics.vue` | 保留图表骨架；按新口径接后端 |
| `utils/auth.js` | 保留 token/首次登录逻辑；401 清理复用 |
| 现有静态模板数据 | 阶段 1 后由后端持久化模板替代；不立即删除，留回退 |

### 11.4 数据库复用与改造边界

| 表/字段 | 处理 |
|---|---|
| `t_user`、`t_training_action`、`t_goal` | 保留；仅增量加字段（动作类型/重量类型/停用） |
| `t_training_plan`、`t_plan_action` | 只读保留；不再新增写入；旧 2 条计划不迁移/不删除 |
| `t_training_record` | 保留旧字段与 8 条数据；增量加 `session_id`、`source_type`、可选 `schedule_name_snapshot`；`plan_id` 已可空（docs/13） |
| `t_training_schedule`、`t_training_schedule_item` | **已存在，不推倒重建**（I-05）；仅增量加 S-03/S-06/S-07 字段；存量行回填安全默认值 |
| 新增模板/会话/逐组/PR/AI/备份表 | 新建；InnoDB + utf8mb4；无外键；带 `deleted`；字段命名与现有风格一致 |
| 迁移脚本 | 新增 V3+；执行前查存在性；禁止 `DROP/TRUNCATE`；不修改历史行（除明确回填 `source_type=0` 等安全默认值，需单独评审） |

### 11.5 明确不做的改造

- 不把现有表整体重命名、不重建 `t_training_schedule`。
- 不删除旧表、旧字段、旧记录、旧计划。
- 不引入 Spring Security 完整过滤链替换现有拦截器（除非后续有明确安全需求并单独评审）。
- 不把前端改为 SSR/重写为其他框架。
- 不在本阶段执行任何 SQL 迁移或数据回填。

---

## 12. 演进路线与验收衔接

| 里程碑 | 验收重点 | 对应文档 |
|---|---|---|
| M1 模板与生成 | 模板持久化、action_id 映射、生成事务回滚、旧接口兼容 | 训练业务流程设计 流程 1/2 |
| M2 安排生命周期 | 状态机、主安排唯一、冲突提醒、删除保记录 | 流程 3/4 |
| M3 执行与记录 | 会话/逐组、自由训练、汇总不伪造、历史兼容 | 流程 6/7/8 |
| M4 统计/日历/PR | 自然日、有效组、训练量口径、跳过不计分母、Epley | 流程 9/10 |
| M5 AI | 授权、脱敏、限流、快照、失败处理 | 流程 11 |
| M6 AI 应用/撤销 | 逐项校验、事务、历史、撤销条件 | 流程 12 |
| M7 备份 | 导出范围、导入新 ID、关联重建、回滚 | 流程 13 |
| M8 收尾 | 旧接口 deprecated、文档、回归、演示 | 全文档 |

**总体验收原则：**

1. 任何阶段不得破坏旧数据与旧接口可用性。
2. 计划数据与实际数据不得混淆；统计/PR 可追溯到事实。
3. 所有用户数据操作通过归属校验。
4. 迁移脚本可重复执行/可检查，失败可回滚，有执行报告。
5. 关键流程有正常/异常/权限/事务测试记录。

---

## 附录 A：模块—接口—表 对应关系

> “现状”表示仓库已有；“规划”表示本文设计、后续阶段实现；“deprecated”表示保留兼容但新前端不再使用。

| 模块 | 接口（现有/规划） | 主要表 | 状态 |
|---|---|---|---|
| auth | `POST /api/user/register`、`POST /api/user/login`、`GET /api/user/info`、`PUT /api/user/profile` | `t_user` | 现有 |
| action | `POST /api/action/create`、`PUT /api/action/update`、`PUT /api/action/update/{id}`、`DELETE /api/action/delete/{id}`、`GET /api/action/list`、`GET /api/action/search` | `t_training_action` | 现有，增量字段 |
| template | `GET /api/templates`、`GET /api/templates/{id}` | `t_training_template`、`t_training_template_item` | deprecated 兼容 |
| template | `GET/POST /api/training-templates`、`GET/PUT/DELETE /api/training-templates/{id}`、`POST /api/training-templates/{id}/copy`、`GET /api/training-templates/recommend`、`POST /api/training-templates/{id}/replace-action` | 同上 + `t_training_action` | 规划（A-01） |
| schedule | `GET/POST /api/training-schedules`、`GET/PUT/DELETE /api/training-schedules/{id}`、`POST/PUT/DELETE /api/training-schedules/{id}/items...`、`GET /api/training-schedules/{id}/items-by-day` | `t_training_schedule`、`t_training_schedule_item` | 现有 |
| schedule | `POST /api/training-schedules/{id}/start`、`/pause`、`/resume`、`/complete`、`/early-end`、`/archive`、`/copy`、`PUT /api/training-schedules/{id}/primary`、`GET /api/training-schedules/conflicts`、`POST /api/training-schedules/{id}/reschedule` | 同上 + `day_override`、`change_log` | 规划 |
| execution | `POST /api/training-sessions`、`GET /api/training-sessions/{id}`、`POST /api/training-sessions/{id}/start`、`/pause`、`/resume`、`/end`、`POST /api/training-sessions/{id}/sets`、`PUT /api/training-sessions/{id}/sets/{setId}`、`GET /api/training-sessions/unfinished` | `t_training_session`、`t_training_session_action`、`t_training_set_record` | 规划 |
| record | `POST /api/record/create`、`PUT /api/record/update`、`DELETE /api/record/delete/{id}`、`GET /api/record/list/{planId}`、`GET /api/record/range` | `t_training_record` | 现有 |
| record | `GET /api/training-records`（分页/筛选）、`GET /api/training-records/{id}`（含会话/组详情） | 同上 + 会话/组 | 规划 |
| pr | `GET /api/pr`、`GET /api/pr/trend`、`POST /api/pr/rebuild`（管理/修复用途） | `t_training_pr`、`t_training_set_record`、`t_training_record`、`t_training_action` | 规划 |
| statistics | `GET /api/statistics/overview`、`/trend`、`/volume`、`/weekly-activity`、`/plan/completion`、`/plan/compare` | 只读：记录/组/会话/安排/动作/PR | 现有（部分占位），增量实现 |
| calendar | `GET /api/calendar?startDate=&endDate=` | 只读：安排/明细/会话/记录/override | 规划 |
| ai | `GET/POST /api/ai/consent`、`POST /api/ai/analyze`、`GET /api/ai/reports`、`GET /api/ai/reports/{id}`、`POST /api/ai/reports/{id}/retry`、`GET /api/ai/reports/{id}/suggestions` | `t_ai_user_consent`、`t_ai_analysis_report`、`t_ai_suggestion` | 规划 |
| ai（应用） | `POST /api/ai/suggestions/{id}/apply`、`POST /api/ai/applies/{id}/undo`、`GET /api/ai/applies` | `t_ai_suggestion_apply_history` + 安排明细 | 规划 |
| backup | `GET /api/backup/export`、`POST /api/backup/import`、`GET /api/backup/logs` | `t_data_backup_log` + 各业务表 | 规划 |
| goal | `POST /api/goal/create`、`PUT /api/goal/update`、`DELETE /api/goal/delete/{id}`、`GET /api/goal/list`、`PUT /api/goal/progress/{id}` | `t_goal` | 现有，补归属校验 |
| dashboard | 前端组合调用上述接口；可选 `GET /api/dashboard` | 只读聚合 | 前端现有，后端可选 |

---

## 附录 B：错误码建议

| 错误码 | 含义 | 场景 |
|---|---|---|
| 200 | 成功 | 正常 |
| 400 | 参数/业务校验失败 | 字段缺失、范围非法、模板动作为空 |
| 401 | 未登录/过期 | 无 token、token 无效 |
| 403 | 无权限 | 访问他人安排/记录/会话 |
| 40301 | AI 未授权 | 首次使用未同意 |
| 404 | 资源不存在 | 安排/记录/报告不存在或已删 |
| 409 | 状态冲突 | 安排状态不允许、会话已结束、重复进行中分析 |
| 40901 | 会话/安排状态冲突 | 已结束会话继续写组 |
| 422 | 业务语义不合法 | 建议项目标已完成、参数越界 |
| 429 | 请求过频 | 通用限流 |
| 42901 | AI 频率超限 | 1 小时成功分析 > 3 |
| 500 | 服务器错误 | 未预期异常 |
| 50201 | AI 上游失败 | DeepSeek 5xx/网络 |
| 50401 | AI 超时 | 读取超时 |

> 错误码为设计建议；实现时集中在 `ErrorCode`，前端按 code 映射文案，不直接展示后端原始异常。

---

## 附录 C：待确认事项与本文处理

| 编号 | 事项 | 本文处理 |
|---|---|---|
| Q-01 | 历史问卷答案缺失 | 不擅自固化；相关实现标“设计建议” |
| Q-02 | 删除安排后记录展示 | 设计建议：记录保存 `schedule_name_snapshot`，无快照显示“已删除安排” |
| Q-03 | `training_day` 是否支持具体日期调整 | 设计建议：新增 `t_training_schedule_day_override` 记录单日例外，不建全量实例表；阶段 4 冻结 |
| Q-04 | 是否允许多个主安排 | 设计建议：后端强制唯一，设置时清除其他 |
| Q-05 | AI 报告 PDF 导出 | 设计建议：前端 html2canvas + jsPDF；引入依赖前评审 |
| Q-06 | 系统模板是否参与推荐 | 设计建议：系统 + 个人均参与，按匹配度排序，系统模板只读 |
| Q-07 | 备份是否含会话/组/PR/AI 报告 | 设计建议：V1 含模板/安排/会话/组/记录/目标 + AI 报告元数据，不含报告正文；阶段 7 冻结 |
| Q-08 | 旧 `/api/templates` 是否下线 | 设计建议：保留只读兼容，标记 deprecated，阶段 8 再评估 |
| Q-09 | 记录 `weight` 是否统一 BigDecimal | 设计建议：旧字段保留，新表 BigDecimal，服务层转换 |
| Q-10 | JWT 是否兼容 Bearer | 设计建议：拦截器兼容两种格式，前端现状不变 |

---

## 附录 D：架构决策与需求决策映射

| 架构决策 | 对应需求/台账 |
|---|---|
| 计划/实际分离、事实可追溯 | C-01、C-05、C-06、S-08、S-10、S-13 |
| 删除逻辑化、不删记录 | C-03、C-04、C-27、S-06 |
| 用户隔离、JWT | C-26、A-02、I-02、I-03 |
| 模板持久化与 action_id 校验 | C-25、S-01、S-02、A-01 |
| 安排状态机/多安排/主安排 | C-17、C-18、S-03、S-04、A-05 |
| 会话/逐组 | C-20、C-21、S-08、S-09 |
| 统计/PR 口径 | C-06、C-07、C-23、S-11、S-13、S-14 |
| 日历状态 | C-08、S-05、Q-03 |
| AI 快照/建议/撤销 | C-09 至 C-13、S-15、A-06、A-07、AI-01 至 AI-06 |
| 备份导入不覆盖 | C-14、A-08、S-16 |
| MySQL 5.6 兼容 | C-15、S-17 |
| 历史数据保留 | C-16、I-05、I-06 |

---

**（本文完）**
