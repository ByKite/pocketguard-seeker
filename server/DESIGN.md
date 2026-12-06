# PocketGuard（Seeker Mobile Apps）商业级设计系统与视觉蓝图（DESIGN.md）

## 1. 商业产品原型定位（唯一路线，不混搭）

- **选定标杆**：**Linear + Stripe Workbench + Phantom Mobile** 暗色精密金融安全终端。
- **双端一致视觉世界观**：
  - **Android 原生端（Kotlin + Jetpack Compose + Glance）**：深炭黑战情底面 `#080B0F`、次级层 `#10151D`、`1dp` 边界 `#1E2736`，主色 Signal Emerald `#10B981`，语义警示 Amber `#F59E0B` / Danger `#EF4444`，全数字启用 `FontFeatureSettings = "tnum"`。
  - **后端实时网关页（`https://pocketguard.thecode.blog`）**：Minimalism & Swiss Style 暗色精密控制台，打开即进入实时 CoinGecko Solana 长尾池风控态势与交互式深度/风险矩阵，零营销落地页废话、零登录墙、零卡套卡。

## 2. 色彩与字族令牌

- **画布与边界**：
  - `--bg: #080b0f`（主画布）
  - `--surface: #0f141c`（数据台面）
  - `--surface-elevated: #151c27`（悬停与交互聚焦层）
  - `--border: #1e2736`（`1px solid` 精密分隔线）
- **文字与对比度（WCAG AA ≥ 4.5:1）**：
  - `--text: #f1f5f9`（主文字）
  - `--muted: #94a3b8`（次级说明与表头）
- **语义与品牌强调色**：
  - `--accent: #10b981`（Signal Emerald，唯一品牌主色与健康通过态）
  - `--warn: #f59e0b`（警戒 WATCH / DEGRADED）
  - `--danger: #ef4444`（抽干红警 CRITICAL）
- **字族与字阶**：
  - 仅使用 2 套字体族：系统无衬线 UI 字体（Inter / system-ui）与等宽数据字体（JetBrains Mono / ui-monospace），全部数字启用 `font-variant-numeric: tabular-nums`。
  - 标题 `<h1>` 为 `36px`（桌面），正文基准 `15px–16px`（字阶比 `≥ 2.25x`），首屏零 `< 13px` 微缩文字，UI 标签使用 Sentence case。

## 3. 首屏视觉锚点与布局纪律

- **首屏 `1440×900` 核心视觉锚点**：实时数据驱动的 **Pool Depth vs. Guard Score Matrix**（SVG 对数坐标风险矩阵图，高亮锚定 Seeker 原生 `$SKR` 并标出长尾薄池与高危卖压区，点击任意点或列表行即时触发 `/api/v1/token/:mint/audit` 实时核验）。
- **无横向溢出保证**：数据表全部包裹在 `overflow-x: auto` 容器中，移动端 `390×844` 自动切换单列堆叠与可滚动表格，零横向溢出。
- **反模板红线**：零装饰性眉标、零药丸标签墙、零圆角卡套卡、零 emoji 图标、零 `innerHTML` 动态拼接、显式保留可点击的 `Data by CoinGecko API` 归因。
- **动效纪律**：仅显式过渡 `color / background-color / border-color / transform`（`160ms cubic-bezier(0.23, 1, 0.32, 1)`），禁 `transition: all`，内置 `@media (prefers-reduced-motion: reduce)` 与 `@media (hover: hover)`。
