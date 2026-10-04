# Blog-APK

lyrnox 博客（blog.lyrnox.com）的 Android 壳。**私有仓库** —— 代码里内置了网站访问密码，不要公开。

## 功能

- **浏览**：WebView 直接加载线上博客，启动自动登录密码网关；站外链接调起系统浏览器
- **原生离线写作**（✍️ 写文章）：
  - 文章存本地 SQLite，离线可写
  - 有网自动同步：打开列表、保存后、断网重连都会触发
  - 推送用服务端 sha 乐观锁，409 冲突时本地优先重试一次
  - frontmatter 规则与网页写作台一致（标题/简介/发布日期/草稿；已发布文章重存才写 modDatetime）
  - 实时字数统计

## 同步逻辑

`sync/SyncManager.java`：推送本地改动（增/改/删）→ 拉取服务端最新 → 本地已删跟随。写操作带 `Origin` + `X-Lyrnox-Request: 1` 头（服务端 `authorize(context, true)` 要求）。

## 构建

```bash
# 先起 Maven 拉取代理（沙箱直连被拦截时用）
python3 ~/workspace/socktest/pullthrough.py 18999 &
export JAVA_HOME=~/workspace/apk-build/jdk-17.0.20.1+1
export ANDROID_HOME=~/workspace/apk-build/android-sdk
export GRADLE_USER_HOME=$HOME/.gradle
gradle assembleDebug --no-daemon
```

产物：`app/build/outputs/apk/debug/app-debug.apk`

## 注意

- 包名 `com.lyrnox.blog`，纯原生（无 Compose），零第三方依赖
- 对网站零改动：只调现有的 `/__auth` 和 `/api/admin/articles` 接口
