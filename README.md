# ETF Flow Radar · 港股创新药 / 国家队宽基 / 南北向资金追踪系统

基于交易所每日盘后公开披露的 ETF 一级市场净申购/赎回份额与单位净值、沪深港通南北向数据以及盘中实时放量对照构建的双端资金追踪工具（**零服务器成本架构：Python ETL + Cloudflare Pages + Android 原生 App**）。

## 核心特性

1. **重点置顶：港股创新药（`hk_biopharma`）大资金流出流入**
   - 首屏置顶聚焦，自动匹配 `513120`、`159567`、`159570` 等 40+ 只港股创新药/医药 ETF，基准挂钩中证香港创新药指数（`931787`）。
2. **南向资金 & 北向资金专项看板**
   - **南向资金**：支持日/周/月/季/年净买入柱状图、沪市/深市港股通拆分、历史累计净流入、叠加港股创新药/恒生科技/恒生指数基准。
   - **北向资金（2024-08-19 监管口径切换）**：`2024-08-18` 前展示历史日频净买入 + 总成交额；`2024-08-19` 起自动切换为每日总成交额 + 20日均额活跃度倍数 + 沪/深股通成交拆分，并用虚线标明口径切换点。
3. **1:1 复刻核心投研模块**
   - 7 大核心宽基（沪深300 / 上证50 / 中证500 / 中证1000 / 中证A500 / 科创50 / 创业板指）+ 可配置行业/跨境篮子（`config/baskets.yaml`）。
   - K 线 + MA30/60/250 + 资金净流入柱联动图，滑块/双指缩放毫秒级重算可见区间累计。
   - 跨篮子日/周/月/季/年汇总表 + 单篮子 ETF 份额追踪矩阵（含 1拆2/合并 折算自动清洗）+ SheetJS 一键导出 `.xlsx`。
   - 全市场 ETF 净流入/净赎回 TOP 12 榜单（支持分类筛选）。
4. **盘中头部 ETF 实时放量对照 & Android 晚间原生通知**
   - 盘中实时计算时间进度折算量比（`>= 1.8x` 高亮「放量异动」）。
   - Android 端内置 `WorkManager`（工作日 `23:30 / 23:55 / 08:45` 自动核验），触发阈值时弹出原生系统通知并支持点击直达对应看板。

---

## 目录结构

```text
etf-flow-radar/
├── config/baskets.yaml          # 可配置篮子、盘中监控与告警阈值
├── etl/                         # Python 数据管线（uv 管理）
├── web/                         # React + TypeScript + ECharts + SheetJS + Cloudflare Pages Function
├── android/                     # Kotlin + Jetpack Compose 原生 Android 客户端
└── .github/workflows/           # daily-etl.yml + android-build.yml
```

---

## 本地快速运行

### 1. Python ETL（`etl/`）
```powershell
cd etl
uv sync
uv run pytest -v

# 增量更新最近 10 天并导出静态 JSON 到 web/public/data/
uv run etf-etl daily
uv run etf-etl verify

# 可选：一键回填 2016 年以来的 10 年早期历史
uv run etf-etl backfill --start-date 2016-01-05
uv run etf-etl verify
```

### 2. Web 看板（`web/`）
```powershell
cd web
npm install
npm run dev      # 本地开发（含 /api/intraday 实时行情代理中间件）
npm run build    # TypeScript 检查 + 生产打包至 dist/
```

---

## 零成本云端部署指南

### A. 托管 Web 与静态数据到 Cloudflare Pages（免费）
1. 将本项目推送到你的 GitHub 仓库（注意 `etl/data/etf_flow.sqlite*` 已在 `.gitignore` 中忽略，仅提交 `web/public/data/*.json`，体积约 4.5MB）。
2. 登录 Cloudflare Dashboard → **Workers & Pages** → **Create** → **Pages** → **Connect to Git**，选择本仓库：
   - **Build command**: `cd web && npm ci && npm run build`
   - **Build output directory**: `web/dist`
   - 根目录保持默认或按提示设置后，`web/functions/api/intraday.ts` 会自动作为 Cloudflare Pages Function 部署到 `/api/intraday`。
3. 启用仓库 GitHub Actions（`.github/workflows/daily-etl.yml`），每晚交易日 `23:15`、`23:45` 与次日 `08:30` 自动抓数更新 `web/public/data/` 并自动触发 Cloudflare Pages 重新部署。
   - 若要补齐 2016 早期历史，直接在 GitHub Actions → **Daily ETF Flow ETL & Deploy** → **Run workflow**，在 `backfill_start_date` 填入 `2016-01-05` 即可。

### B. 云端构建并安装 Android 原生 App（无需本地安装 Android Studio）
1. 推送代码到 GitHub 后，GitHub Actions → **Android APK Build & Unit Tests**（`.github/workflows/android-build.yml`）会自动运行 Kotlin 单元测试并构建 APK。
2. 在 Actions 运行详情页底部下载 `etf-flow-radar-debug-apk` 并传输到安卓手机安装。
3. 打开 App → **设置**：
   - 将「静态数据源托管地址」改为你的 Cloudflare Pages 域名（如 `https://你的项目.pages.dev`），点击「测试并保存」。
   - 根据个人习惯微调港股创新药/宽基/南向异动通知阈值，点击「立即测试通知」验证弹窗。
   - 建议点击「防杀后台：前往电池优化白名单」，将本 App 设为「无限制/不优化」，以确保晚间 `23:30` 定时提醒稳定触发。
