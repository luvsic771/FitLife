# FitLife 健身管理系统

> 面向个人训练管理的全栈毕业设计项目：训练计划、逐组执行、日历、数据统计、目标与体重管理一体化。

![Vue 3](https://img.shields.io/badge/Vue-3.4-42b883)
![Spring Boot](https://img.shields.io/badge/Spring%20Boot-2.7.18-6db33f)
![Java](https://img.shields.io/badge/Java-17-orange)
![MySQL](https://img.shields.io/badge/MySQL-5.6.21-4479a1)
![License](https://img.shields.io/badge/license-Educational-lightgrey)

## 1. 项目简介

FitLife 是一个前后端分离的个人健身管理系统，围绕“今日训练 → 训练计划 → 训练执行 → 历史与统计”构建完整训练闭环：

- 以**具体日期安排**组织训练，支持动作、组数、次数、计划重量与组间休息；
- 训练执行以**计划组（Plan Set）**为稳定对象，支持逐组完成、本次跳过、永久放弃、自由加练、纠错、暂停/继续、中断与正常结束；
- 日历提供月/周视图、日期详情与拖拽改期；
- 数据模块提供训练历史、训练量/肌群/力量统计、体重趋势、三类健身目标与 CSV/Excel 导出；
- 提供提醒、训练档案、深色主题、全局训练状态栏与统一确认弹窗。

项目为**本科毕业设计 / 求职展示**用途，当前仅在本地与 QA 环境完成测试，**未正式上线**。

## 2. 背景与设计目标

传统健身记录工具通常只记录“练了什么”，难以区分计划、尝试、跳过、放弃与纠错后的有效数据。FitLife 的设计目标：

1. **训练数据真实可信**：只统计真实完成的有效组；跳过、永久放弃、中断会话不冒充完成；旧兼容记录不推算虚假训练量/PR。
2. **业务状态清晰**：安排五态、会话四态、计划组状态与有效完成指针分离。
3. **操作可恢复、可纠错**：暂停可恢复，纠错保留版本与修正记录，删除以软删除/归档为主。
4. **产品化体验**：统一橙色主题、响应式布局、居中确认弹窗、移动端可用。

## 3. 技术栈

| 层 | 技术 |
|---|---|
| 后端 | Java 17、Spring Boot 2.7.18、MyBatis-Plus 3.5.5、JWT、BCrypt、Apache POI 3.16 |
| 数据库 | MySQL 5.6.21（InnoDB / utf8mb4） |
| 前端 | Vue 3.4、Vite 5、Vue Router 4、Element Plus 2.7、ECharts 5、Axios |
| 工程 | Maven、npm、手动 SQL 迁移（V1–V6，无 Flyway） |

## 4. 系统架构

```text
浏览器 (Vue 3 + Element Plus + ECharts)
        │  Axios /api
        ▼
Vite Dev Server :3000  ── proxy /api ──►  Spring Boot :8080(默认/正式) / :8081(QA)
                                              │
                                   Controller → Service → Mapper
                                              │
                                        MySQL 5.6 (fitness_management / fitness_management_qa)
```

- 认证：登录返回 JWT，前端存 `localStorage.token`，请求头 `Authorization: <token>`（当前实现为裸 token，非 `Bearer` 前缀）。
- 统一响应：`{ code, message, data }`；业务失败也可能返回 HTTP 200 + 非 200 code。
- QA 安全：`QaDatabaseGuard` 在 `qa` profile 下校验连接库名必须是 `fitness_management_qa`。

## 5. 功能模块

### 5.1 今日训练 `/today`
- 今日安排、活跃会话、近期训练与快捷入口
- 全局悬浮训练栏：进行中/暂停会话直达
- 开始自由训练 / 创建安排

### 5.2 训练计划 `/plan`
- 安排列表：五态（未开始/进行中/已完成/部分完成/已跳过）、归档、筛选、复制、删除
- 创建/编辑安排：具体日期、训练目标、动作明细（组数/次数/重量/休息/排序）
- 计划组管理：新增、编辑未执行组、移除、永久放弃、拖拽排序
- 训练动作：系统动作 + 个人自定义动作，肌群/器械/动作类型
- 训练模板：系统模板、个人模板 CRUD、复制、推荐、从模板生成安排、动作替换

### 5.3 训练执行 `/training-execution/:sessionId`
- 逐组录入实际重量/次数并完成；本次跳过；永久放弃
- 纠错（版本/次数校验，保留修正痕迹）；自由加练
- 组间休息计时；暂停/继续（暂停时间不计入有效时长）
- 结束前检查未填重量/次数/未完成组；正常结束生成总结；中断不生成正常完成记录
- 动作替换候选与替换

### 5.4 训练日历 `/calendar`
- 月/周视图、日期详情面板、当天创建安排、详情/编辑/开始训练
- 任务拖拽改期（已有会话/归档安排不可改期）

### 5.5 训练数据 `/data`
- 训练历史：会话状态、时长、逐组详情
- 数据统计：完成次数、有效时长、训练量、趋势、肌群分布、力量 PR、新旧来源对照
- 体重：记录、趋势（7/30/全部，仅有效日期）、删除回退
- 健身目标：体重/力量/频率三类，自动进度、旧目标待分类、完成成果
- 导出：训练历史/统计/体重 CSV 与 Excel（`.xlsx`）

### 5.6 其他
- 个人资料/训练档案、系统设置、训练提醒（待处理/完成/关闭/到期）
- 深色模式（圆形扩散切换）、统一确认弹窗、响应式布局

## 6. 核心业务流程

```text
创建安排（具体日期 + 动作明细，自动生成计划组）
   → 开始训练（活跃会话保护，生成尝试与逐组记录）
   → 逐组完成 / 跳过 / 永久放弃 / 加练 / 纠错
   → 暂停（冻结计时，可继续）或 中断（保留记录、不生成正常完成）
   → 正常结束（未完成提醒 → 有效完成组写入/总结）
   → 训练历史 / 统计（仅统计真实完成的有效组）
```

业务规则要点：
- 计划组一旦有效完成不可覆盖；已完成/有效组 ID 与指针稳定；
- 永久放弃不参与完成率分子，也不计入训练量；本次跳过只影响当前会话，可后续补做；
- 全放弃/全移除/无计划组时完成率返回 `null` 并展示特殊状态；
- 旧兼容记录只展示原始字段，不推算逐组训练量。

## 7. 数据库设计概述

核心表（以 `database/schema_final.sql` 与 `backend/src/main/resources/db/migration` 为准）：

| 表 | 作用 |
|---|---|
| `t_user` | 用户、训练档案、体重缓存 |
| `t_training_action` | 训练动作（公共/个人） |
| `t_training_schedule` / `t_training_schedule_item` | 训练安排与动作明细 |
| `t_training_plan_set` | 计划组：稳定 ID、set_no、有效完成指针、放弃/移除 |
| `t_training_session` / `t_training_session_action` | 训练会话与动作快照 |
| `t_training_set_record` | 逐组记录：计划/实际、完成/跳过、attempt、纠错版本 |
| `t_training_template` / `t_training_template_item` | 训练模板 |
| `t_training_record` | 旧兼容训练记录（source_type 区分来源） |
| `t_goal` | 健身目标（体重/力量/频率） |
| `t_body_weight` | 体重历史（含日期是否已知） |
| `t_training_reminder` | 一次性训练提醒 |

> 详细字段与状态机见 `docs/42-FitLife整体架构与业务设计.md`。

## 8. 目录结构

```text
.
├─ backend/                     Spring Boot 后端
│  ├─ src/main/java/com/fitness
│  │  ├─ controller/ service/ mapper/ entity/ dto/ config/ utils/
│  │  └─ module/template/       训练模板模块
│  └─ src/main/resources
│     ├─ application.yml        默认/正式配置（端口 8080）
│     ├─ application-qa.yml     QA 配置（端口 8081）
│     ├─ application.example.yml 配置模板
│     └─ db/migration/          V1–V6 手动迁移 SQL
├─ frontend/                    Vue 3 前端
│  ├─ src/views/ components/ router/ api/ utils/ styles/
│  └─ .env.example              代理配置模板
├─ database/                    基础建表脚本与早期迁移
├─ docs/                        设计、阶段报告、验收报告与截图
├─ scripts/                     API/浏览器自动化测试脚本（凭据走环境变量）
├─ backup/                      本地数据库备份（已忽略，不提交）
└─ README.md
```

## 9. 环境要求

- JDK 17
- Maven 3.8+
- Node.js 18+ / npm 9+
- MySQL 5.6.21（建议本地 3306）
- 浏览器：Chrome/Edge

## 10. 数据库初始化

> 所有 SQL 均为幂等/可重复执行的初始化或迁移脚本；**不要对正式库执行未确认的 V6 迁移**。

1. 启动 MySQL，创建数据库：

```sql
CREATE DATABASE fitness_management DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
-- QA 环境另建：
CREATE DATABASE fitness_management_qa DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
```

2. 导入基础表：

```bat
mysql -h 127.0.0.1 -P 3306 -u root -p fitness_management < database\schema_final.sql
```

3. 按顺序执行迁移（当前无 Flyway，需手动/脚本执行）：

```text
backend/src/main/resources/db/migration/V1__create_training_schedule.sql
V2__add_schedule_fields_to_training_record.sql
V3__create_training_template.sql
V4__extend_training_action.sql
V4_1__seed_system_actions_templates.sql
V5__stage2_schedule_execution.sql
V5_1__add_session_pause_start.sql
V6__stage3_architecture.sql
```

- 新环境初始化时 V1–V5 为阶段二结构演进；**V6 为阶段三结构**（计划组、体重、提醒、目标类型、具体日期安排等）。
- QA 库可先导入 `backup/` 中对应备份（备份不随仓库提交）；V6 仅已在 QA 验证，**正式库默认未迁移**。
- `database/schema.sql` 为早期建表脚本，新环境请以 `schema_final.sql` + 迁移为准。

## 11. 后端启动

### QA 环境（推荐演示，端口 8081）

**CMD：**

```bat
cd /d D:\software\毕业设计\backend
set QA_DB_PASSWORD=你的QA数据库密码
set JWT_SECRET=至少32位的随机字符串
mvn spring-boot:run -Dspring-boot.run.profiles=qa
```

**PowerShell：**

```powershell
cd D:\software\毕业设计\backend
$env:QA_DB_PASSWORD="你的QA数据库密码"
$env:JWT_SECRET="至少32位的随机字符串"
mvn spring-boot:run "-Dspring-boot.run.profiles=qa"
```

- QA 数据库：`fitness_management_qa`，默认用户 `fitqa`（可在 `application-qa.yml` 或环境变量覆盖）。
- 启动会经过 `QaDatabaseGuard` 校验库名。

### 正式/本地默认环境（端口 8080）

```bat
cd /d D:\software\毕业设计\backend
set DB_PASSWORD=你的数据库密码
set JWT_SECRET=至少32位的随机字符串
mvn spring-boot:run
```

默认连接 `fitness_management`，**未迁移 V6 时仅适合阶段二旧功能**；阶段三演示请使用 QA 8081。

### 打包

```bat
mvn -o clean package -DskipTests
```

## 12. 前端启动

```bat
cd /d D:\software\毕业设计\frontend
npm install
npm run dev
```

访问 `http://localhost:3000`。

代理配置（`frontend/vite.config.js`）：读取 `VITE_PROXY_TARGET`，默认 `http://localhost:8080`；QA 联调在 `frontend/.env.development.local` 中设置：

```text
VITE_PROXY_TARGET=http://localhost:8081
```

模板见 `frontend/.env.example`。构建：

```bat
npm run build
```

## 13. 环境变量

| 变量 | 所属 | 说明 |
|---|---|---|
| `DB_PASSWORD` | 后端默认 | 正式/本地数据库密码 |
| `QA_DB_PASSWORD` | 后端 QA | QA 数据库密码 |
| `DB_USERNAME` / `QA_DB_USER` | 可选 | 数据库用户 |
| `JWT_SECRET` | 后端 | JWT 签名密钥；**必须通过环境变量提供** |
| `SPRING_PROFILES_ACTIVE` | 后端 | `qa` 启用 8081 + QA 库 |
| `VITE_PROXY_TARGET` | 前端 | Vite `/api` 代理目标 |
| `QA_ACCEPT_PASSWORD` / `QA_FULLTEST_PASSWORD` | 测试脚本 | 测试账号密码，不写入仓库 |
| `QA_TEST_PASSWORD` | 旧测试脚本 | 阶段一/二测试用户密码 |

> `application.yml` 与 `application-qa.yml` 中的数据库/JWT 均已改为环境变量；仓库不包含任何真实密码、Token 或密钥。若历史文档中出现 `<...>` 占位符，请使用本地环境变量值。

## 14. 接口说明

- 基础路径：`http://localhost:8081/api`（QA）或 `http://localhost:8080/api`
- 登录：`POST /api/user/login` `{ "username": "...", "password": "..." }`
- 注册：`POST /api/user/register` `{ "username": "...", "password": "...", "nickname": "..." }`
- 认证：请求头 `Authorization: <token>`（裸 token）
- 主要接口分组：
  - `/api/today/*` 今日聚合
  - `/api/training-schedules/*` 安排、计划组、日历、改期、排序
  - `/api/training-sessions/*` 会话、逐组、暂停/恢复/结束/中断、替换
  - `/api/training-templates/*` 模板 CRUD/推荐/生成安排/替换
  - `/api/data/statistics/*` 新统计
  - `/api/goal/*`、`/api/body-weights/*`、`/api/reminders/*`
  - `/api/export/*` CSV / Excel 导出
- 详细接口约定见 `docs/42-FitLife整体架构与业务设计.md` 第 9 节。

## 15. 项目截图

> 截图来自 QA 测试数据（使用自动测试账号），不含真实用户隐私。

| 今日训练 | 训练计划 |
|---|---|
| ![今日训练](docs/screenshots/uiux/today_1280x800.png) | ![训练计划](docs/screenshots/uiux/plan_1280x800.png) |

| 训练执行 | 训练日历 |
|---|---|
| ![训练执行](docs/screenshots/uiux/execution_1280x800.png) | ![训练日历](docs/screenshots/uiux/calendar_1280x800.png) |

| 数据统计 | 健身目标 |
|---|---|
| ![数据统计](docs/screenshots/fulltest_statistics_1440.png) | ![健身目标](docs/screenshots/uiux/goals_1280x800.png) |

更多截图位于 `docs/screenshots/uiux/`（8 页面 × 4 分辨率）与 `docs/screenshots/`。

## 16. 自动化测试

测试脚本位于 `scripts/`，凭据全部通过环境变量读取：

```bat
set QA_ACCEPT_PASSWORD=...
set QA_FULLTEST_PASSWORD=...
set QA_TEST_PASSWORD=...
python scripts\fulltest_api_test.py
python scripts\fulltest_browser_test.py
```

说明：
- 浏览器测试默认使用 `http://localhost:3000`、QA 后端 `http://127.0.0.1:8081`、Edge headless CDP；需要先启动后端/前端。
- `scripts/fulltest_seed.py` 会在 QA 库生成带 `[AUTO_TEST]` 标识的测试数据；请不要在正式库运行。
- 测试报告与已知缺口见 `docs/50`–`docs/55`。

## 17. 当前开发状态

### 已完成并经过 QA 验证
- 阶段三核心训练闭环：安排 → 计划组 → 会话 → 逐组/跳过/放弃/加练/纠错 → 暂停/继续/结束/中断 → 历史/统计
- 具体日期安排、日历月/周视图、拖拽改期、计划组排序/编辑/移除、动作排序
- 训练模板 CRUD/推荐/生成、动作库、目标三类/自动进度/完成成果
- 体重历史/趋势、提醒、训练档案、CSV 与 Excel 导出
- 统一设计系统、深色主题、确认弹窗、拖拽排序、响应式与多分辨率截图
- API、浏览器与状态/排序/确认弹窗回归测试（详见 `docs/50`–`docs/55`，测试数据与正式库隔离）

### 开发中 / 有限制
- 正式库 V6 迁移尚未执行；8080 仅适合阶段二旧功能，阶段三请使用 QA 8081
- 计划组独立排序仅支持未执行组；已完成组受保护
- 基础旧页面仍保留兼容重定向，未彻底移除
- 导出仅训练历史在浏览器下载场景验证；统计/体重 Excel 通过 API 下载与 openpyxl 校验
- 无生产级部署、压测、并发与多租户验证
- 旧兼容记录不参与逐组/肌群/PR 推算

### 计划中
- 正式环境迁移脚本审批与备份/回滚流程
- 模板 UI 全流程自动化、更多小屏/真机回归
- 统计查询进一步批量化与缓存、生产级监控/日志脱敏
- 训练动作视频/图片资源与更丰富的数据导出

## 18. 后续优化方向

1. 引入 Flyway/Liquibase 管理迁移版本，区分 QA/正式环境执行清单。
2. 计划组与动作排序支持跨设备同步与冲突提示；补充触摸拖拽。
3. 训练统计使用聚合 SQL/缓存，降低大历史数据下的查询开销。
4. 完整 E2E 流程（模板→安排→执行→总结→导出）自动化与小屏真机测试。
5. 增加 Docker Compose 本地一键环境（MySQL + 后端 + 前端）。
6. 生产化：HTTPS、密钥管理、审计日志、限流与备份恢复演练。

## 19. 文档索引

- [整体架构与业务设计](docs/42-FitLife整体架构与业务设计.md)
- [阶段三完整开发与验收](docs/44-FitLife阶段三完整开发与验收报告.md)
- [阶段三收尾与最终验收](docs/45-FitLife阶段三收尾与最终验收报告.md)
- [UI/UX 优化报告](docs/46-FitLife全局UI与交互体验优化报告.md)
- [UI 收尾报告](docs/47-FitLife全局UI收尾与最终验收报告.md)
- [全功能与自动造数验收](docs/51-FitLife自动造数与全功能验收报告.md)
- [阶段收尾与自动化验收](docs/53-FitLife阶段性功能收尾与自动化验收报告.md)
- [全站确认弹窗统一报告](docs/55-FitLife全站确认弹窗统一优化报告.md)

## 20. 许可证与声明

本项目为个人本科毕业设计/学习展示项目，未正式上线，不构成生产级交付承诺。使用请遵循学校与开源社区规范；第三方依赖遵循各自许可证。
