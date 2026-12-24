# Looki-13T

极简的 Android 桌面漫画卡片 App，为一加 13T（ColorOS / Android 17）设计，零第三方依赖、直连 Looki API、无常驻后台。

## 核心能力

- **全类型漫画拉取**：自动同步 `DIARY`（分段事件漫画）、`COMIC_PAGE`（每日综合漫画）、`PLOG`（多图故事拼贴）。
- **自动存独立相册**：通过 `MediaStore` 自动保存至 `Pictures/Looki漫画/`，按 `journalId + mediaIndex` 严格去重。
- **极简桌面卡片**：无左右按钮、无角标、无页码；大尺寸仅底部一行短标题，小尺寸（2×2）纯图展示。点击图片进详情页左右滑翻看或跳 Looki App。
- **低功耗定时**：使用原生 `JobScheduler` 每 **20 分钟**（可配置，最小 15 分钟）检查一次，有新图才下载。

## 隐私边界

- `X-API-Key` 仅存储在 App 私有 `SharedPreferences`（`MODE_PRIVATE`），禁止自动重定向携带凭据。
- 本仓库不包含任何 API Key、签名密钥或用户数据。

## 构建

复用本机已有的 JDK 17 / Android SDK 34 / Gradle 8.9 环境：

```bash
D="$HOME/Projects/mac-control/.state/cleanyourtv-build"
JAVA_HOME="$D/jdk/jdk-17.0.16+8/Contents/Home" \
ANDROID_HOME="$D/sdk" \
GRADLE_USER_HOME="$D/gradle-home" \
ANDROID_USER_HOME="$D/android-user-home" \
"$D/gradle/gradle-8.9/bin/gradle" --no-daemon --offline assembleDebug
```
