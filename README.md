# PhiView

一款第三方 Android 应用，通过 TapTap 云存档读取 Phigros 成绩，并在本地完成 RKS 计算、Best 30 展示、成长曲线与谱面标签分析。

![logo](logo.png)

> 本项目与 Pigeon Games / Phigros 官方无关，成绩数据版权归游戏官方所有，最终结果请以游戏内显示为准。

## 项目简介

`PhiView` 使用 Kotlin + Jetpack Compose 开发，界面基于 Miuix，并可选启用「液态玻璃」视觉风格。应用不保存 TapTap 账号密码，只使用扫码登录后获得的 `Session Token`（或手动填入的 Token）直接访问 TapTap / LeanCloud 云存档。

主要能力：

- 扫码登录 TapTap，自动获取并保存 Session Token
- 读取最近一次云存档，解析全部谱面成绩
- 展示 RKS、Best 30、φ（All Perfect）数量、FC 数量与难度统计
- 根据历史云存档绘制 RKS 增长曲线
- 基于社区标签数据生成 B30 能力雷达与单谱 RKS 分布
- 曲目详情页新增「谱面预览」：下载官方谱面 JSON，查看判定线、音符分布与物量
- 曲目详情页点开曲绘后，可双指连续缩放并拖动查看细节
- 将概览页一键导出为高清长图
- 自定义主题、字体颜色、背景图与液态玻璃参数

## 功能特性

### 查分与成绩

- **TapTap 扫码登录**：设备码（device code）授权流程，扫码确认后自动换取 LeanCloud `sessionToken`，全程不接触账号密码。
- **云存档解析**：下载云存档 zip，提取并 AES-256-CBC 解密 `gameRecord`、`gameProgress`，还原每首曲目的难度、分数、准确率与 FC 状态。
- **官方数据优先**：存档 `summary` 中带有官方 RKS 时优先展示；缺失时按官方规则本地计算。
- **国服 / 国际服**：可在设置中切换 TapTap 服务器端点。
- **自动查分**：打开应用时自动读取云存档，可在设置中关闭。

### 成绩展示

- **首页**：玩家头像 / 昵称、RKS、挑战模式段位、Best 30 平均、已游玩 / AP 数量、数据（Data）数量，以及 RKS 增长曲线。
- **概览页**：
  - 玩家概要卡片
  - 按 EZ / HD / IN / AT 分组的通关、FC、φ 统计表
  - Best 30 列表（P1–P3 为 φ 曲目，B1–B27 为常规最佳，B28–B30 仅作展示）
  - B30 数据分析（能力维度雷达 + 单谱 RKS 分布）
- **长图导出**：将概览页逐屏截图并拼接为长图（最高 2 倍分辨率），保存到系统相册。
- **曲绘加载**：从 phi-plugin-ill 镜像按可用性依次尝试，带内存 / 磁盘缓存。
- **曲绘查看器**：点开曲绘进入全屏查看；双指连续缩放（最高 32×），放大后可拖动，支持难度差分曲绘左右切换。

### 谱面预览

- **曲目详情页新增一个 Tab**：概览与谱面预览之间切换，不影响原有的定数、谱师与标签信息。
- **官方谱面数据**：按曲目 key 与难度下载游戏原始谱面 JSON（7aGiven/Phigros_Resource 的 `chart` 分支），首次查看某难度时下载一次并缓存到本地，之后离线可看。
- **可滚动的谱面画面**：按 BPM 与流动速度事件还原判定线位置、旋转与显隐，绘制 Tap / Drag / Hold / Flick 的位置与长度。
- **官方音符材质**：Tap / Drag / Flick / Hold 使用游戏原生贴图（PigeonGames），屏幕可视区域以边框标出、框外压暗。
- **4.0.0 噪域**：解析 `blockAreaList`，按四个时间点与移动 / 缩放 / 旋转关键帧还原遮挡视线的噪域方块。
- **时间轴**：上下拖动浏览谱面、拖动进度条定位、播放键按真实速度滚动，附带物量与 BPM 信息。

### 外观与个性化

- 主题模式：跟随系统 / 日间 / 夜间
- 字体颜色：反色 / 白色 / 黑色
- 自定义背景图：支持裁剪、高斯模糊与黑色蒙版调节
- 液态玻璃：Android 13+ 可用，可对各场景（首页卡片、设置卡片、子页面、底栏、分段选择器）单独开关，并提供参数调校实验室
- 不支持液态玻璃的系统会保持实心样式；低内存设备自动应用省电玻璃预设

### 缓存管理

- 设置页新增「缓存管理」子页面，分别显示谱面缓存、曲绘缓存与更新安装包的占用大小。
- 支持按类别清除或一键清除全部缓存，清除只删文件，不影响已保存的成绩与设置。

## 页面结构

```
AppRoot
├── HomeScreen            首页（RKS、概览入口、增长曲线）
├── OverviewScreen        成绩概览（Best 30、统计、分析、长图导出）
├── CapsuleBottomBar      胶囊底栏：首页 / 概览 + 设置入口
└── 子页面（页面栈）
    ├── SettingsScreen    设置
    ├── GlassLabScreen    液态玻璃调校实验室
    ├── BackgroundScreen  背景图选择与裁剪
    ├── RulesScreen       计算规则说明
    └── AboutScreen       关于、开源许可、使用的 API
```

## 技术栈

| 分类 | 使用方案 |
| --- | --- |
| 语言 | Kotlin 2.4.10 |
| UI | Jetpack Compose + Material3 + [Miuix](https://github.com/Yukonga/miuix) |
| 视觉 | `io.github.kyant0:backdrop`（背景采样）、`io.github.kyant0:shapes`（连续圆角） |
| 二维码 | ZXing Core |
| 协程 | kotlinx-coroutines-android |
| 构建 | Gradle 9.3.1 / AGP 9.1.1 / JDK 17 |
| 最低版本 | Android 8.0（API 26） |
| 目标版本 | Android 16（API 36），compileSdk 37 |

核心依赖见 [app/build.gradle.kts](app/build.gradle.kts)。

## 项目结构

```
.
├── app/
│   ├── build.gradle.kts
│   └── src/
│       ├── main/
│       │   ├── AndroidManifest.xml
│       │   ├── java/com/phigros/query/
│       │   │   ├── MainActivity.kt          应用入口
│       │   │   ├── AppViewModel.kt          全局状态、登录与查分调度
│       │   │   ├── data/
│       │   │   │   ├── PhigrosClient.kt     云存档查询主流程
│       │   │   │   ├── TapTapLoginClient.kt TapTap 设备码登录
│       │   │   │   ├── SaveParser.kt        存档解压 / AES 解密 / 二进制解析
│       │   │   │   ├── SongDatabase.kt      曲目与定数数据（内置 + 远程补齐）
│       │   │   │   ├── ChartTags.kt         标签数据与 B30 分析算法
│       │   │   │   ├── ChartPreview.kt      官方谱面 JSON 解析与预览数据模型
│       │   │   │   ├── ChartRepository.kt   谱面文件下载、镜像回退与缓存
│       │   │   │   ├── CoverRepository.kt   曲绘下载与缓存
│       │   │   │   ├── SettingsStore.kt     偏好设置
│       │   │   │   ├── Models.kt            数据模型
│       │   │   │   └── QrCode.kt            登录二维码生成
│       │   │   ├── glass/                   液态玻璃能力探测、参数与场景
│       │   │   └── ui/                      各页面与通用组件（StorageScreen 缓存管理、ChartPreviewTab 谱面预览）
│       │   └── res/
│       │       ├── raw/songinfo.tsv         内置曲目定数表
│       │       ├── raw/chart_tags.json      社区标签快照
│       │       ├── assets/avatars/          内置头像
│       │       └── font/                    内置西文字体
│       └── test/                            存档解析与登录签名单元测试
├── gradle/                                  Gradle Wrapper
├── build.gradle.kts
├── settings.gradle.kts
└── logo.png
```

## 工作原理

### 数据流

```
TapTap 扫码登录
      │  device/code → 轮询 token → account/profile
      ▼
LeanCloud authData 登录 → sessionToken（本地保存）
      │
      ▼
gameRecord / summary 查询
      │  users/me → gamesaves（含 summary、gameFile）
      ▼
下载云存档 zip ──► 提取 gameRecord / gameProgress
      │              AES-256-CBC 解密
      ▼
二进制解析（varint / little-endian）
      │
      ▼
曲目 key + 难度 + 分数 + ACC + FC
      │  结合 songinfo 定数
      ▼
单谱 RKS → 排序 → Top 27 + Top 3 φ → 总 RKS
      │  结合标签快照 / 曲绘
      ▼
QueryResult → Compose UI 渲染
```

### 云存档解析

`gameRecord` 的结构为「1 字节版本号 + AES-256-CBC 加密的二进制段」，解密后按如下顺序读取：

1. 曲目数量（varint）
2. 每首曲目：key（字符串）、跳过一层 varint、难度掩码、FC 掩码
3. 对掩码中置位的难度依次读取：分数（int32 LE）、准确率（float32 LE）
4. `fullCombo` 由 FC 掩码或「1000000 分 + 100% ACC」判定

`gameProgress` 用于读取游戏内货币 Data（KiB / MiB / GiB / TiB / PiB）。

解析实现见 [SaveParser.kt](app/src/main/java/com/phigros/query/data/SaveParser.kt)，格式参考 7aGiven/PhigrosLibrary 与 catrong/phi-plugin。

## RKS 计算规则

### 单谱 RKS

```
单谱 RKS = ((100 × ACC - 55) / 45)² × 谱面定数
```

- ACC 低于 70% 时记 0
- ACC 达到 100%（φ / All Perfect）时等于谱面定数

### 总 RKS

自 Phigros 3.11.0 起，官方规则为：

```
总 RKS = (Top 27 单谱 RKS 之和 + Top 3 φ 单谱 RKS 之和) / 30
```

- **Top 27**：所有常规难度与 AT 谱面中单谱 RKS 最高的 27 个成绩
- **Top 3 φ**：All Perfect 评级中谱面定数最高的 3 个成绩
- 一首 φ 曲目可能同时出现在 P1–P3 与 B1–B27 中
- 应用中的 Best 30 还会额外展示 B28–B30，但它们不参与 RKS 计算
- 存档自带官方 RKS 时优先使用官方值

### B30 标签分析

基于内置的社区标签快照（kyou.net.cn / phib19.top）：

- 单谱系数 = 某标签票数 / 该谱面最高标签票数
- 标签贡献 = 单谱 RKS × 系数
- 有效标签需至少覆盖 3 个谱面，且最高估算定数不低于玩家 RKS − 0.5
- 维度得分按标签谱面数加权平均；数据稀疏的维度会标注为估算值

## 数据与资源

| 数据 | 来源 | 说明 |
| --- | --- | --- |
| 曲目定数 | 内置 `songinfo.tsv` | 构建时生成；缺失新曲时从 phi-plugin `info.csv` 远程补齐并缓存 |
| 谱面标签 | 内置 `chart_tags.json` | 社区投票快照，随版本更新 |
| 曲绘 | Catrong/phi-plugin-ill | 多镜像按可用性回退，本地磁盘缓存 |
| 谱面文件 | 7aGiven/Phigros_Resource（`chart` 分支） | 曲目详情页预览用；首次查看某难度时下载并缓存，单文件约 0.2–1.5 MB |
| 存档 | TapTap 云存档 | 经 Session Token 直接读取 |

## 构建与运行

### 环境要求

- JDK 17
- Android SDK Platform 37（compileSdk）
- Android Studio 或命令行 Gradle

### 构建 Debug 包

```bash
# 先创建 local.properties 指向本地 SDK（Android Studio 会自动生成）
echo "sdk.dir=/path/to/Android/sdk" > local.properties

./gradlew assembleDebug
# 产物：app/build/outputs/apk/debug/app-debug.apk
```

### 运行单元测试

```bash
./gradlew test
```

### 签名说明

若项目根目录存在 `keystore/phigros.jks`，Debug 与 Release 都会自动使用该签名；否则构建保持默认未签名状态。密钥与密码请勿提交到仓库。

### 基本使用

1. 安装并打开应用
2. 进入设置，点击「TapTap 登录」扫码授权，或手动粘贴 `Session Token`
3. 返回首页点击查分（开启自动查分时启动即查）
4. 在概览页查看 Best 30、统计与分析，可导出长图

## 权限与隐私

- 仅申请 `INTERNET` 权限
- Token 保存在本机 SharedPreferences，不上传到任何第三方服务器
- 所有网络请求（TapTap、LeanCloud、曲绘 CDN、谱面文件、标签/定数数据）均由设备直接发起
- 应用不收集、不上报任何统计数据
- `android:allowBackup="false"`，避免云备份泄露 Token

## 致谢

本应用在开发中参考或使用了以下项目与数据，感谢各位作者：

- [catrong/phi-plugin](https://github.com/Catrong/phi-plugin)：存档解析、标签分析与曲库数据参考（GPL-3.0）
- [7aGiven/PhigrosLibrary](https://github.com/7aGiven/PhigrosLibrary)：存档结构与解析参考（GPL-3.0）
- [7aGiven/Phigros_Resource](https://github.com/7aGiven/Phigros_Resource)：官方谱面 JSON 文件（GPL-3.0）
- [lchzh3473/sim-phi](https://github.com/lchzh3473/sim-phi)：谱面流动速度、判定线定位与旋转算法参考（GPL-3.0）
- [BigCamper68/PhiStudio-Rust](https://github.com/BigCamper68/PhiStudio-Rust)：谱面预览使用的官方音符材质（版权归 Pigeon Games 所有）
- [Yukonga/miuix](https://github.com/Yukonga/miuix)：界面框架与组件库（Apache-2.0）
- [Kyant0/AndroidLiquidGlass](https://github.com/Kyant0/AndroidLiquidGlass) / shapes：液态玻璃与连续圆角（Apache-2.0）
- ZXing：二维码生成（Apache-2.0）
- Saira 字体、曲绘资源及社区标签数据，版权归各自作者与 Pigeon Games 所有

完整许可信息与 API 列表可在应用内「设置 → 关于」查看。

## 开源许可

PhiView 原创应用代码以 [GNU Affero General Public License v3.0（AGPL-3.0-only）](LICENSE) 发布。依赖及参考项目的许可、版权声明和资源来源见 [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md) 与 `LICENSES/`；对应许可文本也随 Android 包放在 `app/src/main/assets/licenses/`。

**该许可证不覆盖所有仓库文件。** Phigros 曲绘、头像、音符贴图、击打音效/特效和部分游戏数据属于游戏或相应创作者的内容，不因本项目开源而获得再分发许可；部分曲绘镜像仓库也未声明开源许可证。打包、托管或再分发这些文件前，必须单独确认权利并取得必要授权。Pigeon Games 于 2026-09-01 发布的[第三方项目规范](https://www.bilibili.com/opus/1243010548197490696)也明确要求第三方工具不得未经授权内置或分发受保护的游戏素材。

## 版本信息

- 当前版本：`1.6.11`（versionCode 124）
- 包名：`com.phigros.query`
- 项目名：`PhiView`

## 免责声明

本项目为个人学习与交流用途的非官方工具，与 Pigeon Games、TapTap 无隶属关系。使用本工具产生的任何后果由使用者自行承担，请遵守游戏用户协议与相关服务条款。
