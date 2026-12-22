# FitLife 自动造数与全功能验收报告

- 日期：2026-11-21
- 依据：`docs/42`、`docs/47`、`docs/50`
- 环境：QA 后端 8081、前端 3000、QA 库 `fitness_management_qa`
- 账号：`qa_fulltest / <QA_TEST_PASSWORD>`
- **正式库 `fitness_management` 未被写入、未执行 V6；8080 未用于本轮。**

## 一、自动生成的数据与关键 ID

所有自动数据名称均带 `[AUTO_TEST]`，归属 `qa_fulltest`（user_id=81）。

### 动作（10 个，覆盖肌群/器械）

| 动作 | ID |
|---|---:|
| [AUTO_TEST] 杠铃卧推 | 25 |
| [AUTO_TEST] 哑铃飞鸟 | 26 |
| [AUTO_TEST] 高位下拉 | 27 |
| [AUTO_TEST] 单臂哑铃划船 | 28 |
| [AUTO_TEST] 杠铃深蹲 | 29 |
| [AUTO_TEST] 腿举 | 30 |
| [AUTO_TEST] 哑铃肩推 | 31 |
| [AUTO_TEST] 绳索下压 | 32 |
| [AUTO_TEST] 悬垂举腿 | 33 |
| [AUTO_TEST] 跑步机间歇 | 34 |

### 模板

| 模板 | ID |
|---|---:|
| [AUTO_TEST] 胸背推拉模板 | 25 |
| [AUTO_TEST] 腿肩模板 | 26 |

### 训练安排

| 安排 | ID | 状态 |
|---|---:|---|
| [AUTO_TEST] 未来安排-胸 | 184 | 未开始/未来 |
| [AUTO_TEST] 已完成-腿 | 185 | 已完成 |
| [AUTO_TEST] 部分完成-背 | 186 | 部分完成 |
| [AUTO_TEST] 已跳过-肩 | 187 | 已跳过 |
| [AUTO_TEST] 中断会话-手臂 | 188 | 进行中/已中断会话 |
| [AUTO_TEST] 暂停会话-核心 | 189 | 进行中/暂停会话 |

### 训练会话与逐组

| 会话 | ID | 状态 |
|---|---:|---|
| 已完成-腿 | 65 | 已完成（status=1） |
| 部分完成-背 | 66 | 已完成/部分（status=1） |
| 中断-手臂 | 67 | 已中断（status=2） |
| 暂停-核心 | 68 | 已暂停（status=3） |

逐组共 21 条（含完成、本次跳过、永久放弃、自由加练、纠错后的有效记录）；加练记录 ID `163`。

### 目标、体重、提醒

| 数据 | ID |
|---|---|
| 体重目标 | 26 |
| 力量目标 | 27 |
| 频率目标 | 28 |
| 体重记录 | 11、12、13、14、15（72.5→70.8） |
| 训练前提醒（待处理） | 9 |
| 已完成提醒 | 10 |
| 已关闭提醒 | 11 |

### 本轮临时数据清理

API 测试临时创建的动作 35、模板 27、安排 190/191/192/193/194 等均已删除；浏览器创建安排同轮删除。**未删除其他账号数据。**

## 二、各模块测试结果

| 模块 | API | 浏览器 | 结论 |
|---|---|---|---|
| 今日训练 | 通过 | `/today` 加载、暂停会话/悬浮栏 | 通过 |
| 训练计划 | 通过 | 列表、状态覆盖、创建含动作安排 | 通过 |
| 训练模板 | 通过 | 页面加载、模板列表 | 通过 |
| 训练日历 | 通过 | 月/周视图、自动数据、任务/日期面板 | 通过（新增编辑入口） |
| 训练历史 | 通过 | 加载、状态显示 | 通过 |
| 数据统计 | 通过 | 真实数据、2 个 canvas、体重趋势卡 | 通过 |
| 健身目标 | 通过 | 三类目标、完成状态 | 通过 |
| 身体数据 | 通过 | 体重记录 70.8 | 通过 |
| 系统设置/提醒 | 通过 | 页面加载 | 通过 |
| 导出 | 通过 | CSV HTTP 200 | 页面按钮已存在，未逐一下载验证 |

### 核心训练闭环

API 造数实际执行：

登录 → 读取动作 → 创建安排 → 开始会话 → 逐组完成 → 纠错 → 加练 → 跳过/放弃 → 暂停/恢复 → 结束 → 历史 → 统计。

其中已完成会话 2 个、训练量 3848kg；暂停会话可通过 `/training-sessions/active` 查询。

## 三、训练会话/动作库故障根因与修复

### 训练会话加载失败

- 本轮对 4 个会话（完成、部分、中断、暂停）调用 `/api/training-sessions/{id}`，全部返回 200，`session` 与 `actions` 均存在。
- 暂停会话此前存在“活跃列表查不到暂停状态”的根因，已在上一轮修复：`getActiveSession` 由仅 `status=0` 改为 `status IN (0,3)`；本轮验证 active 返回 status=3。
- 本轮未复现新的会话加载失败；未发现需要修改会话服务的缺陷。

### 训练动作显示无数据

- `/api/action/list` 对 `qa_fulltest` 返回 27 条（含 10 条自动动作 + 公共动作）。
- 动作记录均有 `muscleGroup`、`equipment`、`actionType`。
- 浏览器“创建安排 → 添加动作 → 选择 [AUTO_TEST] 杠铃卧推 → 创建”成功；API 确认新安排 items=1。
- 本轮未复现动作空数据；动作库接口与前端过滤正常。

### 本轮实际修复

- `CalendarMonth.vue`：日历任务新增“编辑”按钮，已跳过安排禁用“开始训练”。
- 未发现需要在后端修改的业务代码缺陷。

## 四、修改文件

| 文件 | 内容 |
|---|---|
| `frontend/src/views/CalendarMonth.vue` | 日历任务编辑入口；跳过安排禁止开始 |
| `scripts/fulltest_seed.py` | QA 自动造数 |
| `scripts/fulltest_api_test.py` | 52 项 API 验收 |
| `scripts/fulltest_browser_test.py` | 28 项浏览器验收 |
| `scripts/fulltest_create_action_browser.py` | 创建含动作安排验收 |
| `scripts/fulltest_seed_result.json` | 造数 ID/结果 |
| `docs/screenshots/fulltest_plan_1440.png` | 计划页截图 |
| `docs/screenshots/fulltest_statistics_1440.png` | 统计页截图 |

## 五、构建结果

| 命令 | 结果 |
|---|---|
| `mvn -o clean package -DskipTests` | ✅ BUILD SUCCESS（6.461s） |
| `npm run build` | ✅ 成功（8.31s，仅 chunk 警告） |

## 六、自动化测试结果

| 测试 | 结果 |
|---|---|
| `fulltest_api_test.py` | ✅ **52 passed / 0 failed** |
| `fulltest_browser_test.py` | ✅ **28 passed / 0 failed** |
| 浏览器创建含动作安排 | ✅ 弹窗、动作选中、创建跳转、API items=1 |
| 页面无 JS 异常 | ✅ 9 个页面均无业务 JS 异常（过滤浏览器扩展异常） |
| 月/周视图 | ✅ |
| 暂停/继续 | ✅ API 与浏览器 |

浏览器截图：

- ![训练计划](<D:\software\毕业设计\docs\screenshots\fulltest_plan_1440.png>)
- ![数据统计](<D:\software\毕业设计\docs\screenshots\fulltest_statistics_1440.png>)

## 七、数据库一致性

### 最终数据量（qa_fulltest）

| 数据 | 数量 |
|---|---:|
| 自动安排 | 6 |
| 训练会话 | 4（完成 2、中断 1、暂停 1） |
| 逐组记录 | 21（完成 7、跳过 2） |
| 目标 | 3 |
| 体重记录 | 5 |
| 提醒 | 3 |

### 统计一致性

数据库：

```text
已完成会话 2
effective set 训练量 3848.00kg
```

API `/api/data/statistics/overview`：

```text
trainingCount=2
totalVolume=3848.0
```

**数据库与 API 完全一致。**

体重趋势 API 返回 5 条，最新 70.8kg，与数据库 `t_body_weight` 一致。

## 八、正式数据库保护验证

- QA 数据源确认：`application-qa.yml` 指向 `fitness_management_qa`。
- 正式库 `fitness_management`：`SHOW TABLES LIKE 't_training_plan_set'` 无结果，正式库未执行 V6。
- 本轮所有写操作均使用 8081 + `qa_fulltest`，未写 8080。
- 未执行 DROP/TRUNCATE，未清空数据库，未删除其他账号数据。

## 九、未完成与风险

1. 计划组独立排序未实现（只实现动作排序）。
2. 日历拖拽改期未实现，使用编辑页调整日期。
3. Excel 导出未实现，CSV 已完成。
4. 模板/目标的全部 UI 编辑按钮未逐项自动化；API 已覆盖增删改。
5. 导出按钮只验证 HTTP/CSV，未在浏览器中执行下载并校验文件内容。
6. 无多用户并发压测；仅验证 qa_fulltest 账号隔离。
7. 正式 8080/V6 未迁移，阶段三页面仅 QA 可用。
8. 自动造数脚本重复执行可能产生同名新数据；本轮固定 ID 已记录，后续测试应按 ID 清理。

## 十、结论

**基本完成，仍有非阻塞问题。**

四大模块主流程、训练核心闭环、模板、安排、会话、计划组、目标、体重、提醒、统计与 CSV 导出均已在 QA 用真实自动数据验证；API 52/52、浏览器 28/28、构建通过，数据库与统计一致。  
未完成项主要是计划组独立排序、日历拖拽改期、Excel 导出和部分 UI 按钮级验证，不影响当前核心演示。正式数据库未被修改。
