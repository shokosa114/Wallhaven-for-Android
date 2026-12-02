# Wallhaven for Android

原生 Kotlin + Jetpack Compose 实现的 Wallhaven 壁纸客户端。
数据源 `https://wallhaven.clbug.com/`，功能对齐 Web 版，代理层按原生架构重新设计。

**当前版本：1.0.1**

---

## 快速开始

### 直接装 APK

```
dist/wallhaven-1.0.1-release.apk   ← 装这个（1.84 MB，已签名）
dist/wallhaven-1.0.1-debug.apk     ← 调试用（20 MB，含调试符号）
```

传到手机点安装，或 `adb install -r dist/wallhaven-1.0.1-release.apk`。

> 首次安装需在系统设置里允许「安装未知来源应用」。
> 用自签名证书，Play 商店不会认，侧载没问题。

### 重新构建

双击 **`build.bat`**。它会自动定位工具链、跑单元测试、产出 APK 到 `dist/`。

命令行等价：

```bat
gradle assembleRelease
```

---

## 相对 Web 版的变化

Web 版的 `server.js` 做四件事，原生端只剩两件需要保留：

| 代理层职责 | 原生端 | 原因 |
|---|---|---|
| CORS（上游不返回 `Access-Control-Allow-Origin`） | **删除** | 原生 HTTP 客户端没有同源策略 |
| 域名改写 `wallhaven.cc` → `clbug.com` | **保留** | 镜像可达性在手机上同样存在 |
| 429 限流：串行 + 指数退避 | **保留** | 上游按真实 IP 限流，不分客户端 |
| 图片转发 + 7 天缓存 | **删除** | Coil 自带内存 + 512MB 磁盘二级缓存 |

域名改写比 Web 版干净得多 —— 不再在 JSON 字符串上做替换，而是 OkHttp 拦截器改 host：

```kotlin
class MirrorInterceptor : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val req = chain.request()
        val rewritten = Mirror.rewrite(req.url)
        return chain.proceed(
            if (rewritten != req.url) req.newBuilder().url(rewritten).build() else req
        )
    }
}
```

限流用 `synchronized` + 最小间隔 700ms + 指数退避 4 次（2.2s → 4.4s → 8.8s → 12s），替代 Web 版的 `queueTail` promise 链。图片走独立的 Coil 通道，不进 API 队列。

---

## 技术栈

```
Kotlin 2.0.21 + Jetpack Compose (BOM 2024.12.01)
OkHttp 4.12 + kotlinx.serialization     网络与 JSON
Coil 2.7                                图片加载 + 二级缓存
Jsoup 1.18                              标签页 HTML 解析
DataStore Preferences                   收藏 / 历史 / 设置
Compose Pager + transformable           灯箱翻页与手势缩放
```

`minSdk 24` / `targetSdk 35`，R8 压缩后 **1.81 MB**。

---

## 功能

### 浏览

- **最新 / 热门 / 排行榜 / 随机 / 标签较少** —— 悬浮快捷条切换
- **排行榜 7 档时间范围**：一天 / 三天 / 一周 / 一月 / 三月 / 半年 / 一年
- **随机**：支持 seed 锁定，翻页不乱序
- **分页**：首页 / 上一页 / 页码 / 下一页 / 末页

### 布局与加载（v1.0.1 新增）

设置页里两个开关，独立生效：

| 设置 | 选项 | 说明 |
|---|---|---|
| **主页布局** | 瀑布流（默认）/ 等高网格 | 瀑布流用 `LazyVerticalStaggeredGrid`，按图片真实比例错落；等高网格固定 3:2 |
| **加载模式** | 无限滚动（默认）/ 上一页下一页 | 无限滚动滑到底自动续拉；分页模式把翻页控件浮到右上角筛选图标下方，尺寸压到 22dp 按钮 |

切换加载模式会自动回到第 1 页重建列表，不会残留多页数据。

### 收藏（v1.0.1 改）

- 缩略图上的收藏按钮**已移除**
- 改为**双击图片**收藏 / 取消
- 已收藏的壁纸在右上角显示一个小星标，仅作状态提示，不拦截点击
- 无文字提示弹出的情况下也能明确看到是否已收藏

### 详情

- **左右滑动切换上一张 / 下一张**（`HorizontalPager`）
- 双指缩放 1×–5×，单指滑动始终用于翻页 —— 手势分层，只在检测到第二根手指时才接管缩放
- 每页缩放状态独立，翻页不会串
- 翻页时若详情数据还属于上一张（按 id 比对），会先显示列表里的基础信息，不会闪错标签
- 底部叠层：标签（可点进标签页）、分辨率 / 大小 / 格式 / 浏览 / 收藏、主色板（可点跳转颜色筛选）、来源链接、相似推荐
- 顶部操作：收藏 / 下载 / 设为壁纸 / 分享

### 返回导航（v1.0.1 修）

三级 `BackHandler` 接管系统返回键：

```
1. 筛选面板打开  → 关面板
2. 在详情页      → 回列表（列表状态保留，不重新加载）
3. 在标签/收藏/设置 → 回浏览页
4. 在浏览页      → 才交给系统退出
```

之前点了返回直接回桌面，是因为没有任何 `BackHandler`，系统收到返回事件时 Activity 直接 finish。

### 原生能力（Web 版做不到的）

| 能力 | 实现 |
|---|---|
| **设为桌面壁纸** | `WallpaperManager.setBitmap()`，一次调用 |
| **保存到相册** | Android 10+ 走 MediaStore（`Pictures/Wallhaven`），低版本走公共目录 + 媒体扫描 |
| **分享** | 先下载到缓存 → `FileProvider` → `ACTION_SEND`，失败降级为分享链接 |
| **接收分享** | 其他 App 分享文本/链接进来，自动识别 `/w/{id}` 并搜索 |

### 其他

- 浏览记录（本机 DataStore，收藏最多 2000 条，历史 400 条）
- 深色 / 浅色 / 跟随系统
- 数据源开关：镜像（推荐）或直连 `wallhaven.cc`
- 标签库：5 种排序 + 搜索 + 9 个分类快捷
- 搜索支持 `@用户名`、`id:标签ID`、`like:壁纸ID`
- 底部导航改为**悬浮半透明胶囊**，缩小间距与图标尺寸，不再占满整条底边

---

## 筛选（对齐 Web 版全部维度）

| 控件 | 选项 |
|---|---|
| 分类 | General / Anime / People |
| 纯度 | SFW / Sketchy / NSFW（NSFW 需 API Key） |
| 分辨率 | 至少 / 精确 × 23 个预设 × 自定义宽高 |
| 比例 | 横向 / 纵向 / 16:9 / 16:10 / 21:9 / 32:9 / 48:9 / 9:16 / 10:16 / 9:18 / 1:1 / 3:2 / 4:3 / 5:4 |
| 颜色 | 29 色板 |
| 排序 | 相关度 / 随机 / 最新 / 浏览量 / 收藏数 / 排行榜 / 热门 |
| 升降序 | ✓ |

---

## 上游 `like:ID` 的处理

原站 `like:ID` 需要登录态，无 Key 时返回 **403**。App 在 `Repo.search` 层拦截：

```kotlin
val likeMatch = Regex("^like:([a-z0-9]{6,8})$", RegexOption.IGNORE_CASE).find(query.trim())
if (likeMatch != null) return similar(likeMatch.groupValues[1], page)
```

转为本地相似算法（主色 + 首个标签组合检索），结果与正常搜索同构，分页可用。

---

## 项目结构

```
wallhaven-android/
├── build.bat                        一键构建
├── settings.gradle.kts
├── build.gradle.kts
├── gradle.properties
├── keystore/
│   ├── debug.keystore
│   └── wallhaven.jks                release 签名
├── dist/
│   ├── wallhaven-1.0.0-release.apk
│   └── wallhaven-1.0.0-debug.apk
└── app/src/
    ├── main/
    │   ├── AndroidManifest.xml
    │   ├── java/dev/wallhaven/app/
    │   │   ├── MainActivity.kt            入口、分享意图
    │   │   ├── WallhavenApp.kt            Application、Coil 配置
    │   │   ├── data/
    │   │   │   ├── Models.kt              数据模型 + Filters
    │   │   │   ├── Network.kt             镜像拦截器 / 限流 / OkHttp
    │   │   │   ├── Repo.kt                仓库层 + Jsoup 解析
    │   │   │   └── Prefs.kt               DataStore 持久化
    │   │   ├── ui/
    │   │   │   ├── ViewModels.kt          5 个 ViewModel + Factory
    │   │   │   ├── theme/Theme.kt         配色与主题
    │   │   │   ├── components/
    │   │   │   │   ├── WallpaperCard.kt   缩略图卡片
    │   │   │   │   └── FilterSheet.kt     筛选面板
    │   │   │   └── screens/
    │   │   │       ├── AppRoot.kt         导航与骨架
    │   │   │       ├── ListingScreen.kt   网格列表
    │   │   │       ├── DetailScreen.kt    灯箱详情
    │   │   │       ├── TagsScreen.kt      标签库
    │   │   │       ├── LibraryScreen.kt   收藏 / 历史
    │   │   │       └── SettingsScreen.kt  设置
    │   │   └── util/
    │   │       └── WallpaperActions.kt    下载 / 设壁纸 / 分享
    │   └── res/                           图标、主题、网络安全配置
    └── test/
        ├── java/dev/wallhaven/app/
        │   ├── CoreLogicTest.kt           26 项纯逻辑
        │   ├── HtmlParseTest.kt           3 项真实 HTML 解析
        │   └── LiveApiTest.kt             6 项真实联网
        └── resources/
            └── tags_popular.html          真实上游快照
```

---

## 测试

```bat
gradle testDebugUnitTest
```

**53 项全部通过**：

| 组 | 数量 | 覆盖 |
|---|---|---|
| `CoreLogicTest` | 26 | 镜像域名改写（含 JSON 转义形态）、分类/纯度位掩码顺序、筛选参数拼装、分辨率互斥、比例/颜色拼接、seed、常量表完整性、模型派生属性、JSON 反序列化 |
| `HtmlParseTest` | 3 | 用**真实抓取的 78KB 标签页**验证 Jsoup 选择器、分类解析、HTML 实体 |
| `LiveApiTest` | 6 | 真实请求 7 个端点、图片可下载（4.7s 实测）、上游 `like:` 确实 403 |
| `WaterfallLayoutTest` | 8 | 瀑布流分列不丢项不重复、索引保真、两列高度均衡、极端比例夹取、零尺寸容错、1/3 列模式 |
| `InteractionTest` | 10 | 布局/加载模式取值、双击收藏幂等性、收藏按 id 而非位置、筛选持久化往返、脏数据回落、分页边界 |

`LiveApiTest` 用 `assumeTrue` 跳过断网情况，不会造成误报。

---

## 已知限制

- **无模拟器验证**：本机 Hypervisor 未启用，无法跑 Android 模拟器。UI 通过编译 + 单元测试 + 真实 API 集成验证，但**未在真机/模拟器上做过实际点击测试**。首次装到手机上时请留意布局与交互。
- **NSFW 需自备 API Key**：设置里填入，只存本机 DataStore。
- **上传与论坛**：需要原站账号体系，未实现（Web 版也只是入口跳转）。
- **上游 429**：拦截器会自动退避重试，极端情况下可能等十几秒。

---

## 签名

Release 用项目内 `keystore/wallhaven.jks`（自签名，有效期 10000 天）。

```bash
keytool -list -v -keystore keystore/wallhaven.jks -storepass wallhaven
```

SHA-256: `d2f55d2e9db3d6d14076c8641ba83bbcf5f640600d8e30249d172d73e174a715`

可通过环境变量覆盖：`WH_KEYSTORE` / `WH_STORE_PASS` / `WH_KEY_ALIAS` / `WH_KEY_PASS`。

---

## 版权

所有图片版权归原作者所有。本应用仅做浏览、检索与下载转发，不存储、不二次分发图片内容。
