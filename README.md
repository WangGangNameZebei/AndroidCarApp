<div align="center">

# ZBCarDemo · 充电桩查找 App

寻找附近充电桩并**实时标注使用情况**的 Android / AAOS 双端示例应用

**MVVM + Clean Architecture · 多 Gradle 模块 · 手机端 Java 与车机端 Kotlin 同构实现**

[![GitHub](https://img.shields.io/badge/GitHub-WangGangNameZebei%2FAndroidCarApp-181717?logo=github)](https://github.com/WangGangNameZebei/AndroidCarApp)
[![Stars](https://img.shields.io/github/stars/WangGangNameZebei/AndroidCarApp?logo=github)](https://github.com/WangGangNameZebei/AndroidCarApp/stargazers)
[![Issues](https://img.shields.io/github/issues/WangGangNameZebei/AndroidCarApp)](https://github.com/WangGangNameZebei/AndroidCarApp/issues)
[![License](https://img.shields.io/badge/License-MIT-green.svg)](LICENSE)
[![Platform](https://img.shields.io/badge/Android-API%2034%2B-brightgreen.svg)](https://developer.android.com)
[![AAOS](https://img.shields.io/badge/Android%20Automotive-Car%20App%20Library-blue.svg)](https://developer.android.com/training/cars)
[![Docs](https://img.shields.io/badge/架构详解-ARCHITECTURE.md-orange.svg)](ARCHITECTURE.md)

<sub>⭐ 如果这个项目对你有帮助，欢迎 Star；也欢迎通过文末「打赏与付费支持」鼓励作者持续更新。</sub>

</div>

---

## 📦 下载体验（APK）

> debug 构建**内置假数据源，无需后端**：安装后即可跑通「登录 → 附近充电桩 → 实时状态 → 续航过滤」完整链路。

| 端 | 下载 | 说明 |
| --- | --- | --- |
| 📱 手机端 | **[ZBCarDemo-mobile.apk](https://github.com/WangGangNameZebei/AndroidCarApp/releases/latest/download/ZBCarDemo-mobile.apk)** | 横屏布局，包名 `com.example.zbcardemo`，需 Android 14（API 34）及以上 |
| 🚗 车机端 | **[ZBCarDemo-automotive.apk](https://github.com/WangGangNameZebei/AndroidCarApp/releases/latest/download/ZBCarDemo-automotive.apk)** | AAOS 专用（声明 `android.hardware.type.automotive`），普通手机无法安装；包名 `com.example.zbcardemo.car` |

> 💡 两条链接是 `releases/latest/download/` 直链，指向**最新正式 Release（当前 v1.0.0）**里同名的资产文件。自己发新版时，只需在 [Releases](https://github.com/WangGangNameZebei/AndroidCarApp/releases) 新建 Release 并上传 `ZBCarDemo-mobile.apk` / `ZBCarDemo-automotive.apk`（资产名必须完全一致，否则又会 404）。

## 📸 效果预览

**车机自定义 Launcher 桌面**（`CarLauncherActivity` 注册 `CATEGORY_HOME`，可设为默认车机桌面；此图为桌面整体设计效果图）

<div align="center">

<img src="docs/screenshots/car-launcher.jpg" width="820" alt="车机自定义 Launcher 效果图" />

</div>

| 车机原生页（列表 + 地图） | 车机模板列表（Car App Library） |
| --- | --- |
| ![车机原生页](docs/screenshots/native-home.png) | ![车机模板列表](docs/screenshots/template-list.png) |
| **车机模板详情** | **车机模板地图版** |
| ![车机模板详情](docs/screenshots/template-detail.png) | ![车机模板地图](docs/screenshots/template-map.png) |

## ✨ 功能特性

### 充电桩业务
- **附近充电桩**：列表 + osmdroid 地图双向联动（点列表定位 Marker，点气泡进详情）
- **使用情况四色标注**：空闲充足 / 较为繁忙 / 已全部占用 / 暂停维护
- **实时刷新**：详情页 15 秒轮询，颜色随可用枪数变化
- **续航过滤**：按车辆剩余续航 × 80% 安全系数筛出「可达」充电桩，显示过滤提示
- **一键导航**：高德 > 百度 > 通用 geo 依次降级，无导航应用时提示

### 双端同构
- 手机端 `:mobile` 使用 **Java**，车机端 `:automotive` 使用 **Kotlin**，共用同一套 `:domain` / `:data` 链路
- 账号体系：本地注册 / 登录 / 修改凭据 / 登出（MMKV 持久化 + Token 注入）
- 个人中心侧边栏：模拟续航开关、模板地图开关、车辆信息 / SystemUI 实验室入口（车机端）

### 车机进阶能力（`android.car` 直读 VHAL）
- **真车续航**：`CarPropertyManager` 订阅 `RANGE_REMAINING` + `EV_BATTERY_LEVEL`，失败自动回落模拟值
- **车辆信息页**：品牌 / 型号 / 年款 / VIN、车速 / 档位 / 里程、分心驾驶限制（`CarUxRestrictions`）
- **Launcher 练习页**：注册 `CATEGORY_HOME` 可作为默认车机桌面运行
- **CarToast**：提示优先投放到副驾屏（`Presentation`），多级降级保证可见
- **Car App Library 模板页**：`ListTemplate` / `PlaceListMapTemplate` 双模板可切换
- **SystemUI 实验室**：App 内复刻 SystemUI 三大形态 —— QS 磁贴（`TileService`，Android 13+ QS Placement API 一键添加、副标题实时显示电量/续航）、常驻通知（前台服务 + `IMPORTANCE_LOW`）、可拖动悬浮面板（`TYPE_APPLICATION_OVERLAY`），统一经迷你 `CoreStartable` 骨架注册启停并 dump 状态

### 工程化
- **Clean Architecture**：`UI → domain ← data → network/utils` 严格单向依赖
- **缓存优先 + 网络刷新**：网络失败有缓存时静默降级，冷启动秒开
- **debug 假数据源**：无需后端即可演示四色状态切换与续航过滤
- **依赖集中管理**：`gradle/libs.versions.toml`（Version Catalog）
- **纯 JVM 单测**：领域层 `FilterReachableStationsUseCase` 边界用例全覆盖

## 🧩 模块结构

```
ZBCarDemo/
├── mobile/        手机端 UI（Java）           → com.example.zbcardemo
├── automotive/    车机端原生页（Kotlin）        → com.example.zbcardemo.car
├── shared/        车机模板页 + 车辆能量（Kotlin library）
├── domain/        领域层：Entity / Repository 接口 / UseCase
├── data/          数据层：RepositoryImpl / DataSource / Mapper / DI
├── network/       网络基础：Retrofit + OkHttp + RxJava2 + Gson
└── utils/         工具基础：MMKV / 时间 / Activity 栈 / 地图坐标
```

> 详细分层职责、完整数据链路与踩坑记录见 **[ARCHITECTURE.md](ARCHITECTURE.md)**。

## 🚀 快速开始

### 环境要求
- Android Studio（AGP 9.2.1）· JDK 11+（推荐 JBR 21）
- `compileSdk 36` / `minSdk 34`

### 构建命令（PowerShell）

```powershell
# 手机端
.\gradlew.bat :mobile:assembleDebug

# 车机端
.\gradlew.bat :automotive:assembleDebug

# 领域层单元测试
.\gradlew.bat :domain:testDebugUnitTest
```

### 安装与启动（车机）

```powershell
adb install -r automotive\build\outputs\apk\debug\automotive-debug.apk
adb shell am start -n com.example.zbcardemo.car/com.example.zbcardemo.activity.MainActivity

# 模板页入口
adb shell am start -n com.example.zbcardemo.car/androidx.car.app.activity.CarAppActivity

# 车辆信息页 / Launcher 练习页（--user 10：AAOS 的 UI 用户，可用 am get-current-user 确认）
adb shell am start -n com.example.zbcardemo.car/com.example.zbcardemo.activity.car_info_activity.CarInfoActivity
adb shell cmd package set-home-activity --user 10 com.example.zbcardemo.car/com.example.zbcardemo.activity.launcher_activity.CarLauncherActivity

# SystemUI 实验室（QS 磁贴 / 常驻通知 / 悬浮面板）
adb shell am start -n com.example.zbcardemo.car/com.example.zbcardemo.activity.systemui_lab_activity.SystemUiLabActivity
# 「能耗守护」磁贴优先在页内点「一键添加磁贴」（Android 13+ QS Placement API）
# 车机 SystemUI 不支持自动添加时，再用 adb 把磁贴加入面板
adb shell cmd statusbar add-tile com.example.zbcardemo.car/com.example.zbcardemo.systemui.qs.EnergyTileService
```

> 无车机环境可用 **AAOS 模拟器**（Android Studio SDK Manager → Automotive with Play Store）体验全部车机功能。

## 🛠 技术栈

| 领域 | 选型 |
| --- | --- |
| 架构 | MVVM + Clean Architecture，多模块，ServiceLocator 组合根 |
| 异步 | RxJava2 2.2.21 · RxAndroid 2.0.2 |
| 网络 | Retrofit 2.11.0 · OkHttp 4.12.0 · Gson 2.11.0 |
| 存储 | 腾讯 MMKV 1.3.9 |
| 列表 | BaseRecyclerViewAdapterHelper 3.0.11（JitPack） |
| 地图 | osmdroid 6.1.20（高德路网瓦片，WGS-84 → GCJ-02 转换） |
| 车机 | Car App Library（app-automotive 1.7.0）· `android.car`（useLibrary）· TileService / 前台服务 / `TYPE_APPLICATION_OVERLAY` 悬浮窗 |
| UI | Material Components 1.10.0 · DrawerLayout · ConstraintLayout |

## 💰 打赏与付费支持

本项目以 **MIT 协议免费开源**，代码可自由学习、修改与商用。如果它帮你节省了时间，欢迎**自愿打赏**支持作者持续维护 👇

<div align="center">

<img src="docs/donate/wechat-pay.jpg" width="280" alt="微信赞赏码" />

**微信扫一扫 · 赞赏作者**

</div>

> 打赏完全自愿、金额随意，属于**无偿赠与**，不包含技术支持、定制开发或商业授权。Star ⭐、分享给同事、提 Issue 同样是支持。

📮 联系作者：邮箱 **1039102967@qq.com**（标题请注明「GitHub 车机」）· 或提 [Issue](https://github.com/WangGangNameZebei/AndroidCarApp/issues)。

## ❓ 常见问题

**Q：普通手机能装车机端 APK 吗？**
不能。`:automotive` 在 Manifest 中声明了 `android.hardware.type.automotive`，只有真车机或 **AAOS 模拟器** 能安装；手机端与车机端包名不同（`com.example.zbcardemo` / `com.example.zbcardemo.car`），可以同装一台车机对比。

**Q：为什么车机端读不到真实续航？**
`android.car` 是平台共享库：`useLibrary` 只补编译期 classpath，运行时必须有 `<uses-library android:name="android.car" android:required="false"/>`。此外部分 OEM 把 `CAR_ENERGY` 设为签名权限，第三方 APK 拿不到数据时会自动回落到模拟续航，可用个人中心的「模拟续航」开关演示过滤链路。

**Q：模板页一片空白 / 没有日志？**
先确认日志出现 `Host received new template`，说明 `CarAppService` 已被车机宿主发现；再用 `adb shell am start -n com.example.zbcardemo.car/androidx.car.app.activity.CarAppActivity` 单独拉起模板页排查。

**Q：下拉面板里找不到「能耗守护」磁贴？**
实验室页点「一键添加磁贴」即可：Android 13+ 的 QS Placement API 会弹系统确认框，添加成功后磁贴状态实时回显；系统不支持自动添加时会弹出 adb 兜底命令。手动添加：`adb shell cmd statusbar add-tile com.example.zbcardemo.car/com.example.zbcardemo.systemui.qs.EnergyTileService`。注意部分 AAOS 原生 SystemUI 没有下拉 QS 面板，磁贴添加后不会显示在通知栏，可用实验室页的「磁贴效果预览」查看开关与电量效果；带 QS 面板的手机/车机下拉可见，展开面板才订阅能量、收起即停，长按磁贴会打开实验室页。

**Q：悬浮面板显示不出来？**
悬浮面板需要 `SYSTEM_ALERT_WINDOW` 特殊权限。实验室页点「显示面板」会弹出授权方式：可复制 `adb shell appops set --user 10 com.example.zbcardemo.car SYSTEM_ALERT_WINDOW allow`（`--user` 用 `adb shell am get-current-user` 确认，AAOS 模拟器为 10）到电脑终端执行，或尝试跳系统设置授权；授权后回到本页状态会自动刷新。

**Q：地图点位置偏了几百米？**
osmdroid 用 WGS-84，而高德路网瓦片为 GCJ-02，`:utils` 里做了坐标偏移转换；自行替换图层时需保留该转换。

**Q：一定要有后端吗？**
不需要。debug 构建内置假数据源，登录、附近列表、实时状态、续航过滤全部可跑通；接真实服务只需改 `NetworkConfig.BASE_URL` 并实现/替换 `ChargingStationApi`。

**Q：构建报 JDK 版本错误？**
AGP 9.2.1 建议用 Android Studio 内置 JBR（21）构建，`compileSdk 36` / `minSdk 34`。

## 🤝 贡献与反馈

- **问题反馈**：提 [Issue](https://github.com/WangGangNameZebei/AndroidCarApp/issues)，请注明设备（真机 / AAOS 模拟器版本）并附 `adb logcat` 关键日志，便于复现；
- **代码贡献**：Fork → 新建 `feature/xxx` 分支 → 提交 PR，请保持既有分层（`UI → domain ← data → network/utils`）与"手机 Java / 车机 Kotlin"双端约定；

## 📄 License

[MIT](LICENSE) © 2026 wanggang

- 💬 打赏属于自愿赠与，与授权无关

> 本项目仅用于学习与演示：内置数据均为假数据，车机权限行为因 OEM 而异（部分 OEM 将 `CAR_ENERGY` 设为签名权限，第三方 APK 会自动回落模拟续航）。
