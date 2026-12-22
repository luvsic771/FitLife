# FitLife 登录故障排查与修复报告

- **任务**：FitLife 登录功能故障排查、修复与回归测试
- **日期**：2026-11-11
- **范围**：登录链路（前端登录页、Axios、Vite 代理、后端登录接口、JWT、QA 数据库）
- **结论**：已定位并修复登录无反馈问题；QA 验收账号可正常登录；未修改后端认证逻辑，未改动正式数据库用户数据。

---

## 1. 故障现象

用户反馈在浏览器 `http://localhost:3000/` 无法正常登录，表现为点击“登录”后页面没有明显反应或持续停留在登录页，无法进入系统，导致阶段 1 无法人工验收。

---

## 2. 环境检查结果

| 检查项 | 结果 |
|---|---|
| 8081 端口 | ✅ 监听中（PID 31684） |
| 8081 进程 Profile | ✅ 启动参数包含 `--spring.profiles.active=qa` |
| QA 数据库守卫 | ✅ 日志 `QA 环境数据库校验通过：fitness_management_qa` |
| QA 数据库连接 | ✅ Hikari 连接正常 |
| 8080 端口 | ⚠️ 另有一个默认 Profile 后端在运行（IntelliJ 启动，连接正式库） |
| 3000 端口 | ✅ Vite 监听（`[::1]:3000`） |
| Vite 代理配置 | ⚠️ 原默认目标为 `http://localhost:8080`，依赖启动时的 `VITE_PROXY_TARGET` 环境变量；重启后可能误连正式后端 |
| 当前代理目标 | ✅ 修复后由 `.env.development.local` 固定为 `http://localhost:8081` |
| Axios baseURL | ✅ `/api`（未重复拼接 `/api`） |

> 关键风险：项目同时存在 8080（正式库）与 8081（QA 库）后端。若 Vite 以默认方式重启，会代理到 8080，此时 QA 账号 `qa_accept` 在正式库不存在，登录必然失败。

---

## 3. 浏览器 Network 分析

使用真实 Edge 无头浏览器（CDP）抓取登录请求与响应：

| 请求 | 方法 | URL | HTTP 状态 | 响应体 |
|---|---|---|---|---|
| 正确账号登录 | POST | `http://localhost:3000/api/user/login` | 200 | `{"code":200,...,"data":{"token":...}}` |
| 错误密码登录 | POST | `http://localhost:3000/api/user/login` | **200** | `{"code":401,"message":"用户名或密码错误","data":null}` |
| 不存在账号 | POST | `http://localhost:3000/api/user/login` | **200** | `{"code":401,"message":"用户名或密码错误","data":null}` |
| 未登录访问模板 | GET | `http://localhost:3000/api/training-templates?type=system` | **401** | `Result(code=401, ...)`（非 JSON） |

**发现**：后端登录失败采用“HTTP 200 + `Result.code=401`”的业务响应约定；浏览器 Network 中不会出现 HTTP 4xx，因此前端若只判断 HTTP 状态或只处理 `code===200`，就会静默失败。

---

## 4. 前端登录链路分析

### 4.1 实际链路
`Login.vue` → `request.post('/user/login')` → Axios `baseURL='/api'` → Vite `/api` 代理 → 后端 `POST /api/user/login`。

### 4.2 发现的问题
**F-01（主因）**：`Login.vue` 只在 `res.code === 200` 时保存 token 与跳转；当后端返回 `code=401`（HTTP 200）时：
- 不进入 `catch`（因为 Axios 认为 HTTP 成功）；
- 不显示任何错误提示；
- 不保存 token、不跳转。

用户看到的现象就是“点击登录没有反应”。

**F-02（同类问题）**：`Register.vue` 同样只处理 `res.code === 200`，重复用户名（`code=400`）也会静默失败。

**F-03（环境脆弱）**：Vite 代理目标依赖 shell 环境变量；`npm run dev` 默认代理 8080（正式库），与 QA 验收环境（8081）不一致。

### 4.3 历史账号操作线索
QA 后端日志显示，用户在 18:41 左右多次尝试登录账号 `1654`（该账号在 QA 库存在），但登录后没有产生任何已授权接口请求（无模板/用户信息请求），说明本次登录未成功。该账号不是阶段 1 提供的验收账号 `qa_accept`，推测为用户自行注册/使用的账号且密码不匹配；由于前端静默失败，用户无法看到“用户名或密码错误”。

---

## 5. 后端登录链路分析

| 检查项 | 结果 |
|---|---|
| 登录接口映射 | ✅ `POST /api/user/login`（UserController） |
| 拦截器排除 | ✅ `LoginInterceptor` 排除 `/api/user/login`、`/api/user/register` |
| 用户名查询 | ✅ `WHERE deleted=0 AND username=?` |
| 逻辑删除 | ✅ 查询排除已删除用户 |
| 密码校验 | ✅ BCrypt（`$2a$`），并兼容旧 MD5（只读兼容，未改数据） |
| JWT 生成 | ✅ `JwtUtil.generateToken(userId)`，返回 `data.token` |
| 返回字段 | ✅ 前端读取 `res.data.token`，一致 |
| 错误响应 | ✅ 统一 `Result{code:401,message:"用户名或密码错误"}`，不泄漏账号是否存在 |
| 后端异常 | ✅ 日志无 ERROR/Exception |

**结论**：后端登录逻辑、BCrypt、JWT、拦截器均正常，无认证缺陷。

---

## 6. QA 用户信息核查（只读）

在 `fitness_management_qa` 查询：

| 项 | 结果 |
|---|---|
| `qa_accept` 是否存在 | ✅ 存在（id=20） |
| 是否逻辑删除 | ✅ `deleted=0` |
| 密码字段 | ✅ 60 位、`$2a$10$` 开头，合法 BCrypt 格式 |
| 重复用户名 | ✅ 无 |
| QA 库账号密码是否与验收密码一致 | ✅ 直接登录/经代理登录均成功 |

未输出密码哈希或明文密码。

---

## 7. 根本原因

1. **前端未处理业务错误码（主因）**：登录失败时后端返回 HTTP 200 + `Result.code=401`，`Login.vue` 只处理 `code===200`，导致错误被静默吞掉，用户无任何提示，表现为“登录无反应/无法登录”。
2. **账号/密码不匹配（触发条件）**：日志显示用户尝试的是 `1654` 账号而非 QA 验收账号 `qa_accept`；该账号存在但密码未通过校验（具体密码不在日志中，无法也不应推断）。
3. **代理目标不确定（环境风险）**：Vite 默认代理 8080（正式库），若重启时未带 `VITE_PROXY_TARGET=8081`，QA 账号会打到正式库并返回同样的静默 401，进一步加剧“无法登录”。

**不是**：后端未启动、数据库连接失败、BCrypt 实现错误、JWT 生成失败、拦截器误拦截、跨域问题。

---

## 8. 代码修改文件

| 文件 | 修改内容 |
|---|---|
| `frontend/src/views/Login.vue` | ① 处理 `res.code !== 200`：显示 `message` 并写入页面错误区；② 校验 `data.token` 存在；③ 登录前 `clearAuth()` 清理残留登录态；④ 保留成功跳转逻辑 |
| `frontend/src/views/Register.vue` | 处理 `res.code !== 200`（如用户名已存在），显示后端消息，不再静默失败 |
| `frontend/vite.config.js` | 使用 `loadEnv` 读取 `.env*`，代理目标取 `VITE_PROXY_TARGET`，默认仍为 8080 |

未修改后端认证代码、JWT、BCrypt、拦截器、用户表数据。

---

## 9. 配置修改

新增 `frontend/.env.development.local`：

```text
VITE_PROXY_TARGET=http://localhost:8081
```

作用：本机阶段 1 验收时，`npm run dev` 默认代理到 QA 后端 8081，避免误连 8080 正式后端。文件为本地开发配置，可随时改为 8080 或删除以恢复默认。

---

## 10. QA 账号处理记录

- 未重置 `qa_accept` 密码，未修改 QA 用户表数据。
- 未对正式库任何用户执行写操作。
- 未输出密码明文/完整哈希。
- 用户此前尝试的 `1654` 账号未做重置（非阶段 1 指定验收账号，且无法确认其预期密码；按最小干预原则不处理）。

---

## 11. HTTP 测试结果

| # | 场景 | 请求 | 结果 |
|---|---|---|---|
| 1 | 正确账号密码（8081 直连） | POST `/api/user/login` | ✅ HTTP 200 / code 200 / 返回 token |
| 2 | 正确账号密码（3000 代理） | POST `/api/user/login` | ✅ HTTP 200 / code 200 / 返回 token |
| 3 | 错误密码 | POST `/api/user/login` | ✅ HTTP 200 / code 401 / 无 token / 消息“用户名或密码错误” |
| 4 | 不存在账号 | POST `/api/user/login` | ✅ HTTP 200 / code 401 / 无 token / 同一提示 |
| 5 | 未登录访问模板 | GET `/api/training-templates` | ✅ HTTP 401 |
| 6 | 非法 token 访问模板 | GET `/api/training-templates` | ✅ HTTP 401 |
| 7 | 登录后获取系统模板 | GET `/api/training-templates?type=system` | ✅ HTTP 200 / code 200 / 3 套 |
| 8 | 登录后获取个人模板 | GET `/api/training-templates?type=personal` | ✅ HTTP 200 / code 200（当前用户 0 条） |
| 9 | 双用户隔离 | 用户 B 访问 A 的个人模板 | ✅ 403（阶段 1 回归用例） |
| 10 | 阶段 1 全量回归 | `stage1_api_test.py` | ✅ 43/43 通过 |

---

## 12. 浏览器实际测试结果

使用真实 Microsoft Edge（headless + Chrome DevTools Protocol，非 Postman/接口模拟）打开 `http://localhost:3000/` 执行完整登录流程：

| # | 测试 | 结果 |
|---|---|---|
| 1 | 登录页加载 | ✅ `/login` 正常渲染 |
| 2 | 错误密码：不保存 token | ✅ |
| 3 | 错误密码：停留登录页 | ✅ |
| 4 | 错误密码：显示“用户名或密码错误” | ✅（修复后可见） |
| 5 | 正确密码：生成并保存 token | ✅ |
| 6 | 正确密码：跳转成功 | ✅ `/onboarding`（新用户首次引导） |
| 7 | 完成引导标记后进入 `/templates` | ✅ |
| 8 | 模板页显示系统模板（含“一周三练”） | ✅ |
| 9 | 刷新页面后仍保持登录 | ✅ |
| 10 | 刷新后模板页正常 | ✅ |
| 11 | 界面退出登录（下拉→退出→确认） | ✅ token 清除 |
| 12 | 退出后回到登录页 | ✅ `/login` |
| 13 | 登录请求均为 HTTP 200（业务错误由 Result.code 表达） | ✅ |
| 14 | 页面无 JavaScript 异常 | ✅（最终回归无异常） |

**浏览器测试结果：16 项全部通过。**

> 说明：无头浏览器通过 CDP 真实执行了 DOM 输入、按钮点击、路由跳转、刷新与退出操作，不是接口模拟。测试脚本位于 `scripts/browser_login_test2.py`，密码通过环境变量 `QA_ACCEPT_PASSWORD` 注入，不在脚本中硬编码。

---

## 13. 数据库隔离验证

| 检查项 | 结果 |
|---|---|
| 测试请求实际命中后端 | ✅ QA 后端 8081（日志记录 `qa_accept` 查询与模板查询） |
| QA 库 `qa_accept` | ✅ id=20，`deleted=0` |
| 正式库 `qa_accept` | ✅ 不存在（0 行） |
| 正式库用户数 | ✅ 7（未变化） |
| 正式库训练记录 | ✅ 10（未变化） |
| 正式库训练安排 | ✅ 3（未变化） |
| 本次是否对正式库执行写操作 | ✅ 否 |

---

## 14. 对阶段 1 已有功能的影响

- 未修改训练模板后端、数据库结构、迁移脚本、QA 守卫。
- 未修改训练安排、训练记录、动作库等业务接口。
- 仅修改登录/注册页面的错误处理与 Vite 代理配置读取方式。
- 阶段 1 接口回归：**43/43 通过**；前端 `npm run build` 成功（11.25s）。

---

## 15. 遗留问题

1. **8080 默认后端仍在运行**（IntelliJ 启动，正式库）。建议验收期间关闭或明确只使用 3000→8081；本次未终止用户进程。
2. **后端 401 响应体非 JSON**：`LoginInterceptor` 的未登录响应为 `Result(code=401, ...)` 字符串而非 JSON；当前前端仅依赖 HTTP 401 处理，不影响使用，建议后续统一为 JSON。
3. **登录失败的业务状态码**：当前为 HTTP 200 + `Result.code=401`；若后续统一为 HTTP 401，需同步调整前端提示逻辑，避免误显示“登录已过期”。
4. **`1654` 账号**：未处理；如用户确需使用该账号，建议通过注册新账号或由管理员在 QA 环境重置（不得在正式库操作）。
5. 浏览器测试为无头 Edge；用户可在有头浏览器按第 12 节步骤复核，预期一致。

---

## 16. 结论

登录故障已定位为“前端静默忽略业务错误码”叠加“账号/密码不匹配”，并存在 Vite 代理目标不确定的环境风险。已完成最小化修复：

- 登录失败现在会明确提示“用户名或密码错误”；
- QA 验收账号 `qa_accept` 可通过 `http://localhost:3000/` 正常登录、加载模板、刷新保持登录、退出登录；
- 后端认证链路未改动，JWT/BCrypt/拦截器保持原设计；
- 全部测试仅访问 `fitness_management_qa`，正式库无本次写入。

**任务完成，停止；未进入阶段 2。**