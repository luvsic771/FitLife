# FitLife 健身管理平台 - 设计规范

## 1. 整体设计风格

**Modern Fitness Dashboard + Bento Grid + Warm Cream + Vibrant Orange**

- 现代健身管理平台设计语言
- 简洁、温暖、有活力，具备专业数据分析产品质感
- 响应式 Web 设计（PC / 平板 / 手机浏览器）

---

## 2. 颜色规范（CSS Variables）

```css
:root {
  /* 页面背景 */
  --bg-color: #F9F7F2;

  /* 卡片背景 */
  --card-bg: #FFFFFF;

  /* 品牌主色（活力橙） */
  --primary: #FF8A00;
  --primary-hover: #E67A00;
  --primary-light: #FFF0DD;

  /* 辅助色 */
  --secondary-green: #91A984;
  --secondary-blue: #82A9C6;

  /* 深色卡片（用于数据分析） */
  --dark-card: #242424;
  --dark-card-text: #FFFFFF;
  --dark-card-muted: #B3B3B3;

  /* 文字层级 */
  --text-main: #242424;
  --text-secondary: #8E8E93;
  --text-light: #B3B3B3;

  /* 边框与分割线 */
  --border: #F0EDE7;

  /* 状态色 */
  --success: #91A984;
  --warning: #FF8A00;
  --error: #C07B5D;

  /* 阴影 */
  --shadow-sm: 0 4px 20px rgba(0, 0, 0, 0.04);
  --shadow-md: 0 8px 30px rgba(0, 0, 0, 0.06);
  --shadow-lg: 0 12px 40px rgba(0, 0, 0, 0.08);
}
```

---

## 3. 字体规范

| 类别 | 字号 | 粗细 | 颜色 | 场景 |
|------|------|------|------|------|
| H1 页面标题 | 24px | 700 | --text-main | 页面大标题 |
| H2 卡片标题 | 18px | 600 | --text-main | 卡片顶部标题 |
| H3 小标题 | 16px | 600 | --text-main | 卡片内小标题 |
| 正文 | 14px | 400 | --text-main | 一般正文 |
| 次要文本 | 12px | 400 | --text-secondary | 辅助说明 |
| 弱化文本 | 12px | 400 | --text-light | 时间、标签 |
| 大号数字 | 32px | 800 | --text-main | 核心统计数字 |

字体族：'Inter', 'PingFang SC', 'Microsoft YaHei', -apple-system, BlinkMacSystemFont, 'Segoe UI', sans-serif

---

## 4. 卡片规范

| 属性 | 普通卡片 | 重点卡片 | 深色卡片 |
|------|----------|----------|----------|
| 背景色 | --card-bg (#FFFFFF) | --card-bg (#FFFFFF) | --dark-card (#242424) |
| 圆角 | 20px | 24px | 20px |
| 阴影 | --shadow-sm | --shadow-md | --shadow-md |
| 边框 | 1px solid --border | 无 | 无 |
| 内边距 | 24px | 24px | 24px |
| 卡片间距 | 16-24px | 16-24px | 16-24px |

---

## 5. 按钮规范

| 类型 | 背景色 | 文字色 | 圆角 | 场景 |
|------|--------|--------|------|------|
| 主按钮 | --primary (#FF8A00) | #FFFFFF | 12px | 主要操作 |
| 次按钮 | 透明 | --primary (#FF8A00) | 12px | 次要操作 |
| 危险按钮 | #F5E9E0 | #C07B5D | 12px | 删除等危险操作 |
| 幽灵按钮 | 透明 | --text-secondary | 10px | 轻量操作 |

按钮 Hover：颜色加深 10%，轻微上浮 2px

---

## 6. 输入框与表单规范

- 输入框圆角：10px
- 输入框边框：1px solid --border
- 输入框背景：#FFFFFF
- 标签文字：--text-main，14px，500 粗细
- 表单项间距：16px

---

## 7. 响应式断点

| 断点 | 范围 | 布局策略 |
|------|------|----------|
| 桌面 | ≥1440px | 四列统计卡片，完整 Bento Grid |
| 平板大 | 1024px ~ 1439px | 两列主网格，统计卡片并排 |
| 平板小 | 768px ~ 1023px | 单列统计卡片，主网格单列 |
| 手机 | <768px | 紧凑单列，Sidebar 折叠 |

---

## 8. 图表风格规范

- 图表库：ECharts 5 + vue-echarts
- 深色卡片图表：背景 #242424，白色文字，橙色 (#FF8A00) 主高亮，绿色/蓝色辅助
- 浅色卡片图表：背景 #FFFFFF，深色文字，主色 (#FF8A00) 高亮
- 必须包含：坐标轴、网格、数据点、Tooltip
- 不得使用静态直线冒充真实图表

---

## 9. 页面布局规范

### Sidebar
- 背景：--card-bg (#FFFFFF)
- 宽度：240px（桌面），移动端折叠/抽屉
- 顶部：Logo + 系统名称
- 菜单项：首页、训练计划、动作库、训练记录、健身目标、统计分析、个人中心
- 选中状态：浅橙色背景 --primary-light，橙色图标 --primary

### Topbar
- 背景：--card-bg (#FFFFFF)
- 高度：64px
- 左侧：页面标题
- 右侧：用户头像、姓名、个人中心、退出登录
- 不添加无业务支撑的搜索/通知按钮

### Main Content
- 背景：--bg-color (#F9F7F2)
- 内边距：32px 48px（桌面）

---

## 10. 空状态与加载状态

- 空状态：居中展示图标 + 提示文字 + 主按钮入口
- 加载状态：el-skeleton 或加载动画
- 异常状态：友好的错误提示 + 重试按钮

---

## 11. 首页 Dashboard 模块说明

| 模块 | 数据来源 | 说明 |
|------|----------|------|
| 欢迎 Banner | 本地 user 数据 | 欢迎语、健身提示、创建计划入口 |
| 累计训练次数 | /statistics/overview → totalRecords | 真实 API |
| 累计训练时长 | /statistics/overview → 无直接字段 | 需计算或空状态 |
| 累计训练量 | /statistics/volume → totalVolume | 真实 API |
| 训练计划完成率 | /statistics/plan/completion → completionRate | 需 planId 参数 |
| 训练数据分析图表 | /statistics/trend → 记录列表 | 真实 ECharts 图表 |
| 当前训练计划 | /plan/list → 第一条计划 | 真实 API，进度条橙色 |
| 健身目标 | /goal/list → 目标列表 | 真实 API |
| 最近训练记录 | /record/list/1 → 记录列表 | 真实 API |
| 训练日历 | 无直接接口 | 预留，暂无数据展示空状态 |

**注意**：累计训练时长、训练计划完成率（需 planId）、训练日历 等模块在当前接口下无直接真实数据或需额外参数，暂展示优雅空状态，不编造数据。
