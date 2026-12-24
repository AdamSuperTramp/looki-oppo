# looki-oppo

极简的 Android 桌面漫画卡片 App，为一加 / OPPO（ColorOS / Android）设计。零第三方依赖、直连 Looki API、无常驻后台。

## 核心能力

- **全类型漫画拉取**：自动同步 `DIARY`（分段事件漫画）、`COMIC_PAGE`（每日综合漫画）、`PLOG`（多图故事拼贴）。
- **阅后即焚（仅留最新 1 张）**：默认不自动存相册，每次新漫画更新后立刻删除前一张私有缓存图片，手机里永远只保留当前最新 1 张。详情页提供手动「存相册」按钮（保存至 `Pictures/Looki漫画/`）。
- **满幅极简桌面卡片**：
  - 自动裁掉原图自带的近纯白画框边，漫画画面直接铺满整个卡片（`24dp` 圆角 + `0.5dp` 自适应极细描边）。
  - 底部叠加同色系平滑渐变，单行居中展示时间（暖琥珀色 `13sp` `medium`）与配文（自动按底栏亮度切换深/浅文字色）。
  - 时间短格式（今天 `HH:mm`、昨天 `昨天 HH:mm`、更早 `M/d`），1 小时内刚生成的新图前带微暖色圆点提示。
  - 点击卡片直接进入全屏详情页（存相册、分享、跳转 Looki App `ai.looki.lifelog`）。
- **低功耗定时**：使用原生 `JobScheduler` 每 **20 分钟**（可配置，最小 15 分钟）检查一次，有新图才下载。

## 隐私边界

- `X-API-Key` 仅存储在 App 私有 `SharedPreferences`（`MODE_PRIVATE`），带凭据请求禁用自动重定向。
- 本仓库不包含任何 API Key、签名密钥、构建产物或用户数据。

## 构建

```bash
export JAVA_HOME=/path/to/jdk-17
export ANDROID_HOME=/path/to/android-sdk
gradle --no-daemon assembleDebug
```
