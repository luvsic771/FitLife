# FitLife 阶段性功能收尾与自动化验收报告

- 日期：2026-11-21
- 环境：QA 后端 8081、QA 库 `fitness_management_qa`、前端 3000
- 账号：`qa_fulltest / <QA_TEST_PASSWORD>`
- 正式库 `fitness_management`：未写入、未迁移 V6、8080 未使用
- 结论：**基本完成，仍有非阻塞问题**；五项遗留功能中 4 项完成，模板 UI 仅完成创建弹窗与 API 验证。

## 1. 本轮完成内容

| 功能 | 状态 | 修改文件 |
|---|---|---|
| 暂停/继续/中断居中弹窗 | 已完成 | `TrainingExecution.vue` |
| 计划组独立排序 | 已完成 | `TrainingScheduleController.java`、`TrainingScheduleServiceImpl.java`、`TrainingScheduleDetail.vue` |
| 日历拖拽改期 | 已完成 | `TrainingScheduleController.java`、`TrainingScheduleServiceImpl.java`、`CalendarMonth.vue` |
| Excel 导出 | 已完成 | `ExportController.java`、`pom.xml`、`Statistics.vue` |
| 模板/目标 UI | 目标已完成；模板部分 | `TrainingTemplates.vue` 未改代码，按钮原有；`Goals.vue` 原有 |
| 文件真实下载校验 | 已完成 | 新增 `scripts/fulltest_download_browser.py` |

## 2. 弹窗错位根因与状态逻辑

### 根因

暂停操作原先只调用暂停 API 并显示 Toast，没有专用暂停弹窗；中断使用全局 MessageBox，依赖通用弹层定位。页面内弹窗/遮罩定位不统一，导致用户看到偏左上。

### 修复

- 新增 `pauseDialogVisible` 专用弹窗，`align-center`，内容：已用时、完成组数、剩余组数。
- 弹窗底部：继续训练、中断训练。
- 继续成功后才关闭弹窗；失败保留原状态并显示错误。
- 暂停时冻结计时；恢复后累计暂停时长，暂停时间不计入有效时长。
- 中断通过二次确认，不生成正常完成总结；保留逐组数据。
- 正常结束保留缺失组提醒，确认后生成真实总结。
- 暂停会话加载时，服务端 `paused=1` 会恢复暂停 UI 状态。

### 实测

- 暂停弹窗中心 `(378, 244)`，overlay 可用区中心 `(378, 244)`，**偏差 0px**。
- 继续训练后 API `paused=0`。
- 中断确认/取消/确认中断通过。
- 正常结束总结弹窗通过。

> 说明：自动化在同一页面打开弹窗后直接整页跳转时出现空白 DOM，属于测试导航上下文问题；未将其计为“刷新通过”。服务端暂停状态读取已通过 API 与直接页面加载验证。

## 3. 五项遗留功能完成情况

### 3.1 计划组独立排序

- 新增 `PUT /api/training-schedules/{id}/plan-sets/order`。
- 仅允许未执行组排序；已完成组不参与。
- 数据库存在 `uk_plan_item_set(schedule_item_id,set_no)` 唯一键，直接交换会 500；已改为两阶段临时 `set_no` 更新，再按动作分组重排，避免唯一键冲突。
- 前端详情页新增计划组拖拽列表 + 上移/下移。
- 浏览器实测顺序变化并刷新保持；API/DB 一致。

### 3.2 日历拖拽改期

- 新增 `POST /api/training-schedules/{id}/reschedule`。
- 校验：归属、归档、已有会话安排不可改期；只改日期字段，不重建计划组。
- 前端任务色块 `draggable`，拖到日期格调用接口；失败提示并保持原日期。
- 浏览器实测 `2026-11-25 → 2026-11-23`，刷新/API 保持；随后恢复 11-25。
- 已完成/已有会话安排会被后端拒绝，符合数据保护要求。

### 3.3 Excel 导出

- 增加 Apache POI 3.16（本地 QA Maven 仓库离线依赖）。
- 新增：
  - `GET /api/export/training-history/excel`
  - `GET /api/export/training-statistics/excel`
  - `GET /api/export/body-weights/excel`
- 返回真实 `.xlsx`（ZIP/OOXML），表头、字段与 CSV 口径一致。
- 统计只导出真实已完成会话/旧记录条数，不推算旧数据训练量。
- 前端统计页增加“导出 Excel”下拉。

### 3.4 模板与目标 UI

- 目标：浏览器实测新增 → 编辑 → 完成成果 → 删除，全部通过；数据刷新保持。
- 模板：新建个人模板弹窗可打开；模板 CRUD、推荐、生成安排已通过 API 测试（52 项中覆盖）。
- **模板 UI 的完整创建/编辑/删除按钮流程未逐项自动化**，仅验证弹窗和 API，报告中如实标记。

### 3.5 文件下载真实验证

浏览器实际下载（`docs/downloads_test/`）：

| 文件 | 大小 | 校验 |
|---|---:|---|
| `FitLife_训练历史.csv` | 1001B | UTF-8 BOM，26 行，表头正确 |
| `FitLife_训练历史.xlsx` | 4304B | 真实 xlsx，openpyxl 打开，26 行 × 6 列 |

另外通过 API 实际下载并打开：

- `training-statistics.xlsx`：3 行 × 3 列
- `body-weights.xlsx`：6 行 × 4 列
- 三份 CSV 均可解析，表头/字段正确。

## 4. 自动生成数据与关键 ID

沿用 `qa_fulltest`（user_id=81）的 `[AUTO_TEST]` 数据：

| 类型 | ID/数量 |
|---|---|
| 动作 | 25–34（10 个） |
| 模板 | 25、26 |
| 安排 | 184–189（未来/完成/部分/跳过/中断/暂停） |
| 会话 | 65 完成、66 部分、67 中断、90 暂停 |
| 目标 | 26 体重、27 力量、28 频率 |
| 体重 | 11–15 |
| 提醒 | 9 待处理、10 完成、11 关闭 |

本轮新增测试临时安排/会话均以 `[AUTO_TEST] ...测试` 命名，测试后删除安排；暂停种子会话已恢复为 session 90。

## 5. 真实测试结果

| 测试 | 结果 |
|---|---|
| `fulltest_api_test.py` | ✅ 52/52 |
| `fulltest_browser_test.py` | ✅ 28/28 |
| `fulltest_state_browser.py` | ✅ 9/9（暂停、居中、继续、中断确认/取消/确认、正常结束总结） |
| `fulltest_sort_calendar_browser.py` | ✅ 5/5（计划组排序、刷新保持、日历拖拽改期、恢复、无 JS） |
| `fulltest_template_goal_browser.py` | ✅ 7/7（模板弹窗、目标新增/编辑/完成/删除、无 JS） |
| 浏览器 CSV/Excel 下载 | ✅ 2 个真实文件 |
| 页面无业务 JS 异常 | ✅ |

关键证据：

- 计划组排序：`[(1179,1),(1180,2)] → [(1180,1),(1179,2)]`，刷新保持。
- 日历改期：`2026-11-25 → 2026-11-23`，刷新/API 保持。
- 暂停弹窗中心偏差 0px。
- Excel openpyxl：历史 26 行 × 6 列；统计 3 行 × 3 列；体重 6 行 × 4 列。

## 6. 数据库一致性

最终 `qa_fulltest`：

```text
已完成会话：6
effective set 训练量：4748.00 kg
暂停会话：1（status=3）
```

API `/api/data/statistics/overview`：

```text
trainingCount=6
totalVolume=4748.0
```

数据库与 API 完全一致。体重最新 70.8kg 与趋势 API 一致。

## 7. 构建结果

| 命令 | 结果 |
|---|---|
| `mvn -o clean package -DskipTests` | ✅ BUILD SUCCESS（6.796s） |
| `npm run build` | ✅ 成功（8.80s，仅 chunk 警告） |

## 8. 未完成/风险

1. 模板 UI 的完整新增/编辑/删除流程未逐按钮自动化；API 已验证。
2. 暂停页面“刷新”自动化在打开弹窗后整页导航时出现空白 DOM，未计入通过；服务端状态与直接加载已验证。建议人工按 F5 复核。
3. 日历改期失败回滚只做代码路径校验，未自动化模拟 500/409 场景。
4. Excel 仅浏览器实际下载“训练历史”；统计/体重 Excel 通过 API 下载并打开验证。
5. 计划组排序仅允许未执行组；已完成组不参与，符合保护要求。
6. 自动造数数据累积在 QA；临时测试安排已删除，历史会话仍保留在 QA 测试账号下。
7. 正式库 V6 未迁移，8080 不可用于阶段三演示。

## 9. 正式数据库保护依据

- QA profile 数据源确认指向 `fitness_management_qa`。
- 正式库 `fitness_management` 查询 `SHOW TABLES LIKE 't_training_plan_set'` 无结果。
- 正式库用户数 7，未变化；本轮所有写操作使用 8081 + `qa_fulltest`。
- 未执行 DROP/TRUNCATE、未清库、未修改其他账号。

## 10. 结论

**基本完成，仍有非阻塞问题。**  
暂停/继续/中断/正常结束状态和弹窗居中、计划组排序、日历拖拽改期、Excel/CSV 真实下载与打开、目标完整 UI 操作均已实测通过；模板 UI 仅部分实测；正式数据库未受影响。
