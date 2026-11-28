<div align="center">

# lyrnox 博客 Android 客户端

**lyrnox 博客的原生 Android 客户端 · 离线阅读 + 原生 Markdown 写作**

[![Platform](https://img.shields.io/badge/Platform-Android-3DDC84?logo=android&logoColor=white)](#)
[![Language](https://img.shields.io/badge/Language-Java-007396?logo=openjdk&logoColor=white)](#)
[![minSdk](https://img.shields.io/badge/minSdk-26-blue)](#)
[![Version](https://img.shields.io/badge/version-2.2.0-blue)](#)

</div>

## 简介

lyrnox 博客（blog.lyrnox.com）的 Android 原生客户端，采用纯原生 View 体系实现文章阅览与写作全流程。文章数据落入本地 SQLite，断网也能阅读与写作；联网后自动与站点后台双向同步。全站零改动，客户端只调用站点现有的鉴权与文章 / 媒体接口。

## ✨ 功能特性

- **原生文章列表**：本地数据库驱动，离线可浏览；顶部 ↻ 手动同步，长按条目可编辑或删除，条目显示「草稿 / 待上传」状态与字数。
- **原生 Markdown 阅读器**：基于 Markwon 渲染正文，支持删除线、表格与图片；图片按 URL 磁盘缓存，离线也能看图；`<video>` 转为可点击链接占位。
- **原生 Markdown 编辑器**：标题、简介、标签、草稿、置顶与正文分栏编辑，实时字数统计；支持图片（≤8MB）与视频（≤25MB）上传。
- **离线优先 + 自动同步**：文章先存本地 SQLite，断网可写；打开列表、保存后、断网重连均会自动触发同步。
- **乐观锁同步**：推送携带服务端 `sha`，遇到 `409` 冲突时以本地优先、重取 `sha` 再推一次；单例防重入，结果回主线程。
- **frontmatter 规则一致**：标题 / 简介 / 发布日期 / 草稿解析与网页写作台保持一致，已发布文章重存才写 `modDatetime`。
- **免手工登录**：启动时 `POST /__auth` 换取 `__Host-lyrnox_session` 会话 Cookie。
- **全面屏适配**：Android 15+ 强制 edge-to-edge，统一为系统栏补内边距。

## 🧱 技术栈与架构

- **语言 / 平台**：Java 17，纯原生 View（无 Compose、无 WebView）；`minSdk 26` / `targetSdk 36` / `compileSdk 36`，`versionName 2.2.0`（`versionCode 11`）。
- **构建**：Gradle（Kotlin DSL），Android Gradle Plugin `9.4.0`。
- **依赖**：Markwon `4.6.2`（`core` / `ext-strikethrough` / `ext-tables` / `image`）。
- **存储**：SQLite（`SQLiteOpenHelper`，`blog.db` v2）+ 图片磁盘缓存（按 URL 的 SHA-1 命名）。
- **网络**：`HttpURLConnection` 直连；文章走 `/api/admin/articles`，媒体走 `/api/admin/media`；写操作必带 `Origin` 与 `X-Lyrnox-Request: 1` 头。
- **分层**：UI（`HomeActivity` / `ReaderActivity` / `EditorActivity`）→ 同步（`SyncManager`）→ 网络（`Api` / `Auth`）→ 存储（`ArticleDb` / `Frontmatter` / `ImageCache`）。

## 🚀 快速开始与构建

准备 JDK 17、Android SDK（`compileSdk 36`）与 Gradle + AGP `9.4.0`。仓库未内置 Gradle Wrapper，使用本机已安装的 `gradle`。

```bash
export JAVA_HOME=/path/to/jdk-17
export ANDROID_HOME=/path/to/android-sdk
export GRADLE_USER_HOME=$HOME/.gradle

gradle assembleDebug --no-daemon
# 产物：app/build/outputs/apk/debug/app-debug.apk
```

> 构建前须知：`settings.gradle.kts` 把 Maven 仓库指向本地拉取代理（`http://127.0.0.1:18999/...`），`app/build.gradle.kts` 的 `debug` 签名使用固定 keystore 绝对路径。请按本机环境准备代理与签名文件（或改为自有配置），否则依赖解析或签名会失败。

## 📂 目录结构

```text
Blog-APK/
├── README.md
└── android/
    ├── build.gradle.kts / settings.gradle.kts   # 根构建与 Maven 仓库配置
    └── app/
        ├── build.gradle.kts                     # SDK / 版本 / 签名 / 依赖
        └── src/main/
            ├── AndroidManifest.xml
            ├── java/com/lyrnox/blog/            # Home·Reader·Editor + db / net / sync / util
            └── res/                             # 布局 / drawable / values / 图标
```

## 📄 许可与致谢

本仓库为 lyrnox 的私有项目，未附带开源许可证（仓库内无 `LICENSE` 文件），请勿公开分发。

- 代码中内置站点访问凭据，请勿公开或外传。
- 对站点零改动：仅调用现有的 `/__auth`、`/api/admin/articles` 与 `/api/admin/media` 接口。
- 感谢 [Markwon](https://github.com/noties/Markwon) 提供原生 Markdown 渲染能力。

## 构建

站点口令不再硬编码在仓库中。构建时通过环境变量 `BLOG_SITE_PASSWORD`（或 Gradle 属性 `-PBLOG_SITE_PASSWORD=`）注入，经 `BuildConfig.SITE_PASSWORD` 读取：

```bash
BLOG_SITE_PASSWORD=你的口令 ./gradlew assembleRelease
```
