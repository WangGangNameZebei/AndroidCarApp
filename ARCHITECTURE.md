# ZBCarDemo · 充电桩查找 App

> 寻找附近充电桩并实时标注**当前使用情况**的 Android / AAOS 双端应用。
> 采用 **MVVM + Clean Architecture**，按分层拆分为多个 Gradle 模块；手机端 Java 与车机端 Kotlin 同构实现。

**📦 下载体验 APK**（debug 构建内置假数据，无需后端，安装即跑通完整链路）：

- 手机端：[ZBCarDemo-mobile.apk](https://github.com/WangGangNameZebei/AndroidCarApp/releases/latest/download/ZBCarDemo-mobile.apk)（`com.example.zbcardemo`，API 34+）
- 车机端：[ZBCarDemo-automotive.apk](https://github.com/WangGangNameZebei/AndroidCarApp/releases/latest/download/ZBCarDemo-automotive.apk)（`com.example.zbcardemo.car`，AAOS 专用）

> 开源协议 [MIT](LICENSE)；项目门户、效果截图与打赏入口见仓库 [README.md](README.md)。

---

## 1. 总览

```mermaid
graph TD
    MOBILE[":mobile 手机端 UI (Java)"] --> DOMAIN["domain 层 (:domain · UseCase / Repository 接口 / Entity)"]
    AUTO[":automotive 车机原生页 (Kotlin)"] --> DOMAIN
    SHARED[":shared 车机模板页 + 车辆数据"] --> DOMAIN
    AUTO --> SHARED
    DOMAIN -.实现注入.-> DATA["data 层 (:data · RepositoryImpl / DataSource / Mapper / DI)"]
    DATA --> NETWORK[":network 网络基础模块 (Retrofit+OkHttp+RxJava2+Gson)"]
    DATA --> UTILS[":utils 工具基础模块 (时间/MMKV)"]
    MOBILE -.-> UTILS
    AUTO -.-> UTILS
    SHARED -.-> DATA
```

**依赖方向（严格向内）**：`UI(:mobile / :automotive / :shared) → domain ← data → network/utils`。
`domain` 不感知 Android、网络与存储实现；`data` 实现 `domain` 的契约并聚合基础设施。

### 模块一览

| 模块 | 类型 | 职责 | 关键依赖 |
| --- | --- | --- | --- |
| `:mobile` | application | 手机端展示层：Activity 容器 + 列表 Fragment（`home_activity`）+ 详情页（`detail_activity`）+ 登录/注册（`user_model`）；applicationId `com.example.zbcardemo`；续航过滤直接读 `VehicleStateSimulator` | domain, data, utils, shared, BRVAH, osmdroid |
| `:automotive` | application | 车机端原生页：首页列表+地图、详情、账号、**车辆信息页 `CarInfoActivity`**、**Launcher 练习页 `CarLauncherActivity`**、**SystemUI 实验室 `SystemUiLabActivity`**（QS 磁贴 / 常驻通知 / 悬浮面板）；applicationId `com.example.zbcardemo.car`（与手机端区分，可同装一机）；`AutomotiveEnergySource` / `AutomotiveVehicleInfoSource` 直读 VHAL；`CarToast` 优先投副驾屏 | domain, data, utils, shared, BRVAH, osmdroid, `android.car`（useLibrary） |
| `:shared` | library | 车机模板页（Car App Library）+ 车辆能量 `CarEnergyMonitor` / `CarFormat` + 模板设置；代码/manifest/资源合并进两个 APK | domain, data, utils, androidx.car.app |
| `:domain` | library | 领域层：Entity、Repository 接口、UseCase、业务规则（纯 JVM，可单测） | RxJava2 |
| `:data` | library | 数据层：Repository 实现、远端/本地/调试数据源、Mapper、组装根 | domain, network, utils |
| `:network` | library | 网络基础：Retrofit + OkHttp + RxJava2 + Gson、拦截器、异常归一、Rx 扩展 | Retrofit/OkHttp/Rx/Gson |
| `:utils` | library | 工具基础：时间管理、腾讯 MMKV 存储封装、Activity 栈管理、地图坐标转换 / 瓦片源 | MMKV, osmdroid |

---

## 2. 各层职责与关键类

### 2.1 `:network` — 网络基础模块

| 类 | 作用 |
| --- | --- |
| `NetworkManager` | 单例持有 `OkHttpClient` / `Retrofit`，`createService()` 创建 API；`installAuth()` 注入 token |
| `NetworkConfig` | 域名、超时、重试次数、日志开关等集中配置 |
| `CommonHeaderInterceptor` / `AuthInterceptor` / `RetryInterceptor` | 公共请求头 / 鉴权 / 幂等 GET 重试 |
| `BaseResponse<T>` | 统一服务端信封（`code` / `message` / `data`） |
| `ApiException` + `ExceptionHandle` | 将任意 `Throwable` 归一为统一异常 |
| `SchedulerTransformer` / `RxExt` | `applyScheduler()` 线程调度；`unwrap()` 拆信封 + 异常归一；`addTo()` 释放管理 |

> 依赖以 `api` 透出（Retrofit/RxJava2/Gson），上层可直接使用 `Observable`、注解等类型。

### 2.2 `:utils` — 工具基础模块

| 类 | 作用 |
| --- | --- |
| `TimeUtils` | 格式化 / 解析 / 友好相对时间（"更新于 x 分钟前"）/ 充电时长 / 日期判断，基于 `java.time` |
| `KV` | 腾讯 MMKV 全类型封装（基础类型 / StringSet / Parcelable / 多实例） |
| `MMKVInitProvider` | 通过 `ContentProvider` 免侵入自动初始化 MMKV |
| `AppManager` | Activity 栈管理单例（静态 `Stack<Activity>`）：入栈/出栈、查找页面、连续关闭多页、保留首页/当前页、清除指定页、退出应用 |

`AppManager` 用法（页面只需继承 `BaseActivity` / `BaseFragment`，入栈出栈已由基类完成）：
``kotlin
AppManager.getAppManager().finishCurrentActivity()   // 关闭当前页（返回上一页）
AppManager.getAppManager().finishLast(3)             // 连续返回 3 页
AppManager.getAppManager().finishMiddle()            // 只保留最底层 + 当前页
AppManager.getAppManager().finishAllExceptBottom()   // 只保留最底层（首页）
AppManager.getAppManager().finishActivity(clazz)     // 清除指定页面
AppManager.getAppManager().exitApp()                 // 退出应用
```

### 2.3 `:domain` — 领域层

| 类 | 作用 |
| --- | --- |
| `ChargingStationEntity` | 领域实体，含 `usageStatus`（使用情况）、`availableRatio` 等业务计算 |
| `UsageStatus` | `AVAILABLE / BUSY / FULL / OFFLINE` 四态，直接驱动 UI 颜色 |
| `DataSourceType` | `NETWORK / CACHE`，区分实时与缓存来源 |
| `ChargingStationRepository` | 仓库接口（契约），返回 `Observable` |
| `GetNearbyStationsUseCase` | 查询附近充电桩（含经纬度/半径校验） |
| `ObserveStationRealtimeUseCase` | 订阅单个充电桩实时状态（轮询间隔） |
| `FilterReachableStationsUseCase` | 按车辆剩余续航筛出可达充电桩（默认只用到 80% 续航，续航未知/距离未知时不过滤） |

### 2.4 `:data` — 数据层

| 类 | 作用 |
| --- | --- |
| `ChargingStationRepositoryImpl` | 实现 `ChargingStationRepository`，聚合远端 + 缓存 + 调试数据源 |
| `ChargingStationRemoteDataSource` | 薄封装 Retrofit API |
| `ChargingStationLocalDataSource` | 基于 MMKV 的坐标分桶缓存 |
| `ChargingStationMapper` | 网络 DTO → 领域 Entity |
| `ChargingStationDebugDataSource` | **仅 debug**：无需后端的假数据（见 §5） |
| `ChargingDataModule` | 轻量组装根（ServiceLocator），可无缝替换为 Hilt/Koin |

### 2.5 `:mobile` — 手机端（Java 实现，与 `:automotive` 同构）

| 类 | 作用 |
| --- | --- |
| `base/BaseActivity` | 页面基类（唯一）：`layoutId()` 加载布局、统一 `AppManager` 入栈/出栈、`subscribeOnMain` / `subscribeOnMainLoading` 主线程订阅自动释放、`showLoading/hideLoading` 全屏遮罩 |
| `base/BaseFragment` | Fragment 基类（唯一）：统一 inflate、`findViewById` 封装、视图订阅释放 |
| `activity/MainActivity` | 首页容器（启动页），承载 `home_activity/ChargingStationListFragment`，处理系统栏 inset |
| `activity/home_activity/ChargingStationListFragment` | 左列表（BRVAH，四色标注）+ 右地图（osmdroid），列表与 Marker 双向联动 |
| `activity/detail_activity/ChargingStationDetailActivity` | 详情页：15s 实时刷新 + 返回 / 导航按钮 |
| `activity/user_model/LoginActivity` / `RegisterActivity` | 登录 / 注册页（账号 + 密码），注册成功回填账号 |
| `adapter/ChargingStationListAdapter` | 基于 **BaseRecyclerViewAdapterHelper 3.x**，`UsageStatus → 颜色/文案` |
| `viewmodel/ChargingStationViewModel` | 持有 UseCase，暴露 `uiState: Observable<ChargingUiState>`（BehaviorSubject） |
| `viewmodel/ChargingUiState` | `Loading / Success(stations, fromCache) / Error` 单一 UI 状态 |
| `viewmodel/AuthViewModel` | 登录 / 注册 / 修改凭据 / 登出用例转发（Java 实现） |
| `widget/ChargingStationInfoWindow` | 地图气泡：复用库内置 `bonuspack_bubble` 布局，点击进入详情页 |
| `navigation/ChargingStationNavigator` | 导航调起器：高德 > 百度 > 通用 geo，无导航应用时 Toast 提示 |

> 手机端横屏使用（Manifest `screenOrientation="sensorLandscape"`）：首页固定为左列表（38%）+ 右地图分栏，登录 / 注册表单限宽居中。

> 实现语言：`:mobile` 应用层（基类、页面、适配器、ViewModel）全部使用 **Java**；账号页面 `user_model/LoginActivity` / `RegisterActivity` / `AuthViewModel` 同样为 Java，详见 §10。与之同构的 `:automotive` 应用层使用 Kotlin。

> **包组织约定**：业务页面按功能分子包（`activity/home_activity/`、`activity/detail_activity/`、`activity/user_model/` …），Activity 以 `Activity` 结尾、Fragment 以 `Fragment` 结尾；基类统一收敛在 `base/`。

### 2.6 `:automotive` — 车机端原生页面（Kotlin 实现）

| 类 | 作用 |
| --- | --- |
| `base/BaseActivity` | 页面基类（唯一）：`layoutId()` 加载布局、统一 `AppManager` 入栈/出栈、`subscribeOnMain` / `subscribeOnMainLoading` 主线程订阅自动释放、`showLoading/hideLoading` 全屏遮罩、`showMessage()` 交给 `CarToast` |
| `base/BaseFragment` | Fragment 基类（唯一）：统一 inflate、`findViewById` 封装、视图订阅释放 |
| `activity/MainActivity` | 首页容器（`MAIN+LAUNCHER`），承载 `home_activity/ChargingStationListFragment`；侧边栏提供模板页入口 / **车辆信息入口** / 模拟续航开关 / 模板地图开关 |
| `activity/home_activity/ChargingStationListFragment` | 充电桩列表（BRVAH，四色标注 + osmdroid 地图联动），点击进入详情 |
| `activity/detail_activity/ChargingStationDetailActivity` | 详情页：15s 实时刷新 + 返回 / 导航按钮 |
| `activity/user_model/LoginActivity` / `RegisterActivity` | 登录 / 注册页（`user_model` 子包） |
| `activity/car_info_activity/CarInfoActivity` | **车辆信息页**：展示 VHAL 身份 / 实时状态 / UX 限制（详见 §11.1） |
| `activity/launcher_activity/CarLauncherActivity` | **车机 Launcher 练习页**：注册 `CATEGORY_HOME`，可作为默认桌面（详见 §11.2） |
| `activity/systemui_lab_activity/SystemUiLabActivity` | **SystemUI 实验室**：QS 磁贴 / 常驻通知 / 悬浮面板三张练习卡片 + `CoreStartable` dump 诊断区（详见 §11.4） |
| `adapter/ChargingStationListAdapter` | 列表适配器，`UsageStatus → 颜色/文案` |
| `viewmodel/ChargingStationViewModel` | 复用 `:domain` UseCase 与 `:data` 链路 |
| `viewmodel/AuthViewModel` | 登录 / 注册 / 修改凭据 / 登出用例转发 |
| `source/AutomotiveEnergySource` | 原生页真车续航：`CarPropertyManager` 订阅 `RANGE_REMAINING` + `EV_BATTERY_LEVEL`，失败自动回落模拟值（见 §5.3） |
| `source/AutomotiveVehicleInfoSource` | 车辆信息页数据源：合并读取 VHAL 身份（`INFO_*`）+ 实时状态 + `CarUxRestrictionsManager`，输出 `VehicleSnapshot`（详见 §11.1） |
| `widget/CarToast` | 车机端提示条：优先副驾屏 `Presentation` → 悬浮窗 → 应用内浮层 → 系统 Toast（详见 §11.3） |
| `widget/ChargingStationInfoWindow` | 地图气泡：复用库内置 `bonuspack_bubble` 布局，点击进入详情页 |
| `shared/CarEnergyMonitor` | 原生页注入 `AutomotiveEnergySource` 取真实续航，模拟值优先（详见 §2.7 / §5.3） |
| `systemui/CoreStartable` / `SystemUiDependency` / `SystemUiLabApplication` | 迷你 SystemUI 骨架：模块契约（`start/stop/dump`）、启动表（Dagger 多绑定的等价物）、在 `Application.onCreate` **只注册不启动** |
| `systemui/qs/EnergyTileService` | QS 磁贴：能量订阅严格跟随 `onStartListening/onStopListening`，点击切换守护开关，长按经 `QS_TILE_PREFERENCES` 打开实验室页 |
| `systemui/statusbar/EnergyStatusService` + `EnergyNotifierStartable` | 前台服务 + 低打扰常驻通知：`IMPORTANCE_LOW` + `setOnlyAlertOnce`，能量回调静默刷新，通知按钮直接停止 |
| `systemui/overlay/OverlayPanelService` + `OverlayPanelStartable` | `TYPE_APPLICATION_OVERLAY` 悬浮面板：时间每秒刷新、能量订阅、头部拖动、空调/座椅两态开关 |
| `systemui/EnergyText` | 电量/续航文案：复用 `CarFormat` 与 Launcher 同款字符串，全工程展示口径一致 |

`activity` 包规范：业务页面类按功能放在 `activity/<功能>_activity/` 子包（`home_activity` / `detail_activity` / `user_model` / `car_info_activity` / `launcher_activity` / `systemui_lab_activity`），Activity 以 `Activity` 结尾；基类统一收敛在 `base/` 包（`BaseActivity` / `BaseFragment`），所有页面必须继承基类。`systemui/` 包按 SystemUI 源码的子域拆分（`qs` / `statusbar` / `overlay`），与 `activity` 平级。

**车机端有四套 UI，入口不同（容易踩坑）**：

| 入口 | 页面 | 启动方式 |
| --- | --- | --- |
| 桌面图标 / 默认启动 | `activity/MainActivity`（原生页：osmdroid 地图 + RecyclerView） | `MAIN` + `LAUNCHER` 意图过滤器在 `MainActivity` 上 |
| 侧边栏「车机模板版」按钮 / `adb shell am start -n com.example.zbcardemo.car/androidx.car.app.activity.CarAppActivity` | `shared/MyCarAppService` → `StationListScreen` / `StationDetailScreen`（Car App Library 模板页） | `CarAppActivity` 绑定模板宿主渲染 |
| Home 键（需先 `adb shell cmd package set-home-activity com.example.zbcardemo.car/.activity.launcher_activity.CarLauncherActivity`） | `activity/launcher_activity/CarLauncherActivity`（车机 Launcher 练习页） | `MAIN` + `HOME` + `DEFAULT` 意图过滤器 |
| 侧边栏「SystemUI 实验室」/ QS 磁贴长按 / 常驻通知点击 | `activity/systemui_lab_activity/SystemUiLabActivity`（SystemUI 练习页） | 显式 `Intent` / `QS_TILE_PREFERENCES` intent-filter（系统 QS 长按打开）/ 通知 `PendingIntent` |

模板页不会被桌面图标直接拉起：桌面只会命中带 `LAUNCHER` 的 Activity，所以 `MainActivity` 侧边栏里保留了显式入口；Launcher 练习页与 `MainActivity` 都注册了 `MAIN`，通过 `HOME` / `LAUNCHER` category 区分；SystemUI 实验室页不注册 `LAUNCHER`，只能从侧边栏、磁贴长按或通知进入。

> 模板对行有运行时硬校验：`PlaceListMapTemplate` 中每个非 browsable 行必须带 `DistanceSpan`，否则 `setItemList` 抛 `IllegalArgumentException`、宿主直接杀掉应用进程（编译期无法发现）。

### 2.7 `:shared` — 车机模板页与车辆数据（Kotlin 实现）

| 类 | 作用 |
| --- | --- |
| `MyCarAppService` | 模板页入口（Car App Library 要求 Service，不是 Activity）；声明 `CarAppService` intent-filter 与 `POI` 分类 |
| `MyCarAppSession` | 创建 `StationListScreen`，处理 `onNewIntent` |
| `StationListScreen` | 模板列表：`ListTemplate`（默认）/ `PlaceListMapTemplate`（开关控制），汇总行 + 续航提示 |
| `StationDetailScreen` | 模板详情：使用情况、续航余量、`ACTION_NAVIGATE` 导航 |
| `CarEnergyMonitor` | 车辆续航/电量统一入口：`HardwareSource` 双实现 + 模拟值优先 + 关模拟回放真实快照 |
| `CarFormat` | 续航格式化（<10 km 一位小数，否则取整），模板页与原生页共用 |
| `TemplateUiSettings` | 「模板页使用地图」开关的 MMKV 读写（双端侧边栏共用） |

> `:shared` 是 library：`:mobile` 与 `:automotive` 都依赖它，模板服务、权限与 `@xml/automotive_app_desc` 通过 manifest 合并进入两个 APK；运行期由车机模板宿主发现 `CarAppService` 并绑定。

---

## 3. 完整数据链路

```
sequenceDiagram
    participant MA as MainActivity
    participant VM as ViewModel
    participant UC as UseCase(:domain)
    participant Repo as RepositoryImpl(:data)
    participant Remote as RemoteDataSource
    participant Api as ChargingStationApi(:network)
    participant Local as LocalDataSource
    participant KV as KV(:utils)

    MA->>VM: loadNearbyStations(lat, lng)
    VM->>UC: invoke(Param)
    UC->>Repo: getNearbyStations(...)
    Repo->>Local: 读取缓存(source=CACHE)
    Local-->>Repo: List<Entity>
    Repo-->>VM: 先发射缓存
    Repo->>Remote: 请求网络
    Remote->>Api: Observable<BaseResponse<DTO>>
    Api-->>Remote: DTO
    Remote-->>Repo: unwrap()+异常归一
    Repo->>Local: 写入缓存(KV)
    Repo-->>VM: 发射最新(source=NETWORK)
    VM-->>MA: ChargingUiState.Success
    MA->>MA: Adapter.setList() 按 UsageStatus 上色
```

**策略**：缓存优先 + 网络刷新。网络失败但已有缓存时静默降级，无缓存时透传 `ApiException`。

---

## 4. 快速开始

### 4.1 环境要求
- Android Studio（AGP 9.2.1）· JDK 11+（构建用 JBR 21）
- `compileSdk 36` / `minSdk 34`

### 4.2 配置后端地址
编辑 `network/.../NetworkConfig.kt`：
```
const val BASE_URL = "https://你的域名/"
```
并实现/替换 `ChargingStationApi` 的接口路径。

### 4.3 调用示例（展示层）

> 以下为 Kotlin 写法（`:automotive`）；`:mobile` 同构实现使用 Java（见 `ChargingStationViewModel.java` / `AuthViewModel.java`）。

```
class ChargingStationViewModel : ViewModel() {
    private val getNearby = ChargingDataModule.getNearbyStationsUseCase
    private val observeRealtime = ChargingDataModule.observeStationRealtimeUseCase
    private val disposables = CompositeDisposable()

    fun load(lat: Double, lng: Double) {
        getNearby(GetNearbyStationsUseCase.Param(lat, lng, radiusMeters = 5000))
            .subscribe(
                { list /* List<ChargingStationEntity> */ -> uiState.onNext(Success(list, false)) },
                { err -> uiState.onNext(Error((err as? ApiException)?.message ?: "失败")) }
            ).addTo(disposables)
    }

    fun observeRealtimeStatus(id: String) {
        observeRealtime(id, intervalSeconds = 15)
            .subscribe({ station /* 实时状态，颜色会变 */ -> /* ... */ }, { /* ... */ })
            .addTo(disposables)
    }

    override fun onCleared() { disposables.dispose() }
}
```

### 4.4 直接使用网络层
```
NetworkManager.installAuth { KV.getString("token") }        // 登录后注入 token
val api = NetworkManager.createService(ChargingStationApi::class.java)
api.getNearbyStations(39.9087, 116.3975)
   .unwrap()            // 拆 BaseResponse + 异常归一
   .applyScheduler()    // IO -> 主线程
   .subscribe({ dtos -> /* ... */ }, { e -> /* e is ApiException */ })
```

---

## 5. Debug 假数据源（无需后端）

为方便 UI 联调，`:data` 内置 `ChargingStationDebugDataSource`：

- 通过 `data/build.gradle.kts` 的 `buildFeatures { buildConfig = true }` 生成 `BuildConfig`。
- `ChargingStationRepositoryImpl` 中三个方法均以 `if (BuildConfig.DEBUG) return debug.xxx()` 分支：
  - **debug 构建**：返回内置 6 个充电站，覆盖 `空闲/繁忙/满位/离线` 四色；自增 `tick` 让"可用枪数"随刷新/轮询变化，从而在 UI 上**看到颜色切换**。
  - **release 构建**：`BuildConfig.DEBUG == false`，走真实网络 + 缓存，逻辑不变。

> 假数据同样经过 `ChargingStationMapper`，与真实链路一致，切换回真实接口零改动。

### 5.1 模拟车辆续航（车机端演示用）

除真车外很难拿到 EV 数据：Android Auto 没有硬件 API；AAOS 模拟器的 VHAL 不提供 `RANGE_REMAINING`
（读值与回调都为 null）；`cmd car_service inject-vhal-event` 又要求 non-user 构建。

因此 `:data` 提供 `debug/VehicleStateSimulator`（MMKV 持久化，release 下所有 getter 恒为 null）：

- **入口**：手机端与车机端一样，都在「个人中心」侧边栏顶部（`switchSimulateRange` + 续航输入框，默认 4 km）；
  两端共用同一份 MMKV 开关值，在哪端开启都会影响另一端；
- **车机端生效**：模板页与原生页共用 `shared/CarEnergyMonitor`。`CarEnergyMonitor` 读到模拟值后优先于真实数据 →
  模板标题变「附近充电桩 · 4 个 · 可达 3.2 km · 电量 60%」；原生列表顶部显示
  「可达 3.2 km · 已过滤 2 个超续航充电站」，列表与地图 Marker 同步按 `4km × 0.8` 安全系数过滤
  （假数据 6 个桩 → 4 个，拉下两个被隐藏）；
- **车机原生页取数**：`CarEnergyMonitor` 通过 `HardwareSource` 抽象数据来源：模板页注入 `CarHardwareManager` 版，
  原生页注入 `:automotive` 的 `AutomotiveEnergySource`（`CarPropertyManager` 订阅 `RANGE_REMAINING` + `EV_BATTERY_LEVEL`）；
  非 AAOS / 车型不支持 / 无 `CAR_ENERGY` 权限时返回 false，自动回落到模拟值；
  原生列表在 `onResume` 与侧边栏开关/输入变化时调 `refreshSimulation()`（关掉模拟时回放最近一次真实快照，没有则清空），
  与模板页口径一致；
- **手机端生效**：手机没有 VHAL，`home_activity/ChargingStationListFragment.applyReachability()` 直接读 `VehicleStateSimulator.rangeMeters`
  过滤列表与地图 Marker，列表顶部显示「可达 3.2 km（模拟续航 4.0 km）· 已过滤 2 个超续航充电站」；开关/输入框改动后立即重算；
- **格式统一**：两端展示续航都用 `shared/CarFormat.km()`（<10km 一位小数，否则取整）；
- **刷新生效**：模板下拉刷新或重新进入模板页即可，原生页开关/输入变化即时生效，无需重启应用。

> 实测：开关关闭时车机模板渲染 6 行、开启后 4 行（宿主日志 `row is half list` 计数）；
> 手机端同时从 6 个桩剩 4 个（国贸/大望路/CBD/双井）并显示过滤提示。
>
> 真车续航接入：`:automotive` 用 `useLibrary("android.car")` + manifest `<uses-library android:name="android.car" android:required="false" />`
> + `android.car.permission.CAR_ENERGY`；`AutomotiveEnergySource` 用 `CarPropertyManager` 读 `RANGE_REMAINING` / `EV_BATTERY_LEVEL`。
> 模拟器实测日志 `AutomotiveEnergySource: 已订阅 VHAL 能量属性：range=null battery=null`（属性无数据），页面回落到模拟值正常渲染。

### 5.2 车机模板页（Car App Library）

模板页（`MyCarAppService → MyCarAppSession → StationListScreen / StationDetailScreen`）的**地图由模板宿主绘制**，
应用侧既拿不到瓦片、也收不到「地图不可用」回调。宿主没有 GAS、连不上 Google 地图瓦片或镜像未集成地图渲染时，
`PlaceListMapTemplate` 的地图区只有一块空白底图（实测 AAOS 模拟器连 Google Maps 自己打开都是灰屏）。

**处理方式**：默认用 `ListTemplate`（不依赖宿主地图、行数更多）；车机端与手机端侧边栏都提供「模板页使用地图」开关
（共用同一份 MMKV），可随时切回地图版；`TemplateUiSettings.mapEnabled` 写入后下次进入模板页生效。

模板页信息与原生页对齐：

| 位置 | 原生页 | 模板页 |
| --- | --- | --- |
| 列表行 | 名称 / 状态色条 / 地址 / 空闲 x/共 y / 距离 / 价格 / 更新于 · 实时缓存 | 标题（状态符号 + 名称）/ 地址 / 距离 · 状态文案 · 空闲 x/y / 价格 · 更新时间 · 来源 |
| 列表顶部 | （手机端 / 车机原生页）可达与过滤提示，车机原生为「可达 3.2 km · 已过滤 2 个超续航充电站」 | 列表版汇总行：「共 6 个充电桩 · 可达 3.2 km · 已过滤 2 个超续航」 |
| 详情页 | 使用情况 / 空闲枪数 / 价格 / 距离 / 更新于 | 使用情况 / 续航余量 / 导航到此 / 空闲枪数 / 占用枪数 / 价格 / **距离** / 地址 / 更新时间 / 来源 |

**宿主硬约束（踩过的坑，改模板文案/颜色前先看）**：

- `Row.setTitle` 使用 `CarTextConstraints.TEXT_AND_ICON`，**不允许 `ForegroundCarColorSpan`**，带了宿主直接
  `IllegalArgumentException: CarSpan type is not allowed` 并杀进程；颜色只能放在 `addText`（允许 `TEXT_WITH_COLORS_AND_ICON`）。
- `CarColor` 只能用 `GREEN / YELLOW / RED / SECONDARY` 这类预设色；`createCustom` 会报
  `Car color type is not allowed: [type: CUSTOM...]`，整份模板被丢弃。
- 地图版行必须有 `DistanceSpan`，否则 `ModelUtils.validateAllNonBrowsableRowsHaveDistance` 抛异常；
  因此在 `onGetTemplate` 外包了一层 `runCatching`，任何模板构造失败都降级成列表版，不让宿主杀进程。

> 实测（AAOS 模拟器 + uiautomator 截图 OCR）：列表版渲染出标题「附近充电桩 · 4 个 · 可达 3.2 km · 电量 60%」、
> 汇总行与 4 行站点（含 `¥1.80/kWh`、`更新于 刚刚 · 实时`）；详情页可见「距离 400 m」；
> 开关打开后日志变为 `Host received new template (type: PlaceListMapTemplate)`，地图区仍为宿主空白底图（宿主侧限制）。

### 5.3 原生页真车续航（CarPropertyManager）

模板页与原生页走两条官方通道，UI 与过滤规则共用同一套：

| 页面 | 数据来源 | 说明 |
| --- | --- | --- |
| 模板页 | `androidx.car.app.hardware.CarHardwareManager`（`CarAppHardwareSource`） | 宿主代读，应用不需要 `android.car` 权限；Car API < 3 或 Android Auto 时不可用 |
| 原生页 | `android.car.hardware.property.CarPropertyManager`（`AutomotiveEnergySource`） | 直接读 VHAL：`VehiclePropertyIds.RANGE_REMAINING`（米）+ `EV_BATTERY_LEVEL`（%） |

**接入配置（`:automotive`）**：

- `build.gradle.kts`：`useLibrary("android.car")`（平台可选库，只加编译 classpath，**不打包进 APK**）；
- `AndroidManifest.xml`：`<uses-permission android:name="android.car.permission.CAR_ENERGY"/>`
  + `<uses-library android:name="android.car" android:required="false"/>`；
  注意 `useLibrary` 在 AGP 9.2.1 下不会自动生成 `uses-library`，缺了会在运行时类加载失败；
- 读取流程：`Car.createCar` → `getCarManager(PROPERTY_SERVICE)` → `getFloatProperty` 读初值 → `registerCallback` 订阅变化；
  回调在 Binder 线程，切主线程后交给 `CarEnergyMonitor`。

**降级链（任一步失败都不崩）**：`createCar` / 取服务 / 注册回调 / 读值失败 → 打 `AutomotiveEnergySource` 日志 → 返回 false，
列表只使用模拟续航（或“续航未知”，不做过滤）；关掉模拟且没有真实快照时发 `EvSnapshot.UNKNOWN`，提示条隐藏。

**模拟优先**：侧边栏开启「模拟车辆续航」时模拟值覆盖真实值，便于在模拟器 / 无 EV 数据的车上演示；
关闭后回放最近一次真实快照，真实数据缺失则清空（避免停留在上一次模拟续航）。

> 实测（AAOS 14 模拟器）：`AutomotiveEnergySource: 已订阅 VHAL 能量属性：range=null battery=null`（模拟器 VHAL 无这两个属性值），
> 原生页仍按模拟值渲染「可达 3.2 km · 已过滤 2 个超续航充电站」；关/开模拟、force-stop 重启均无崩溃。
> 真车需 VHAL 支持 `RANGE_REMAINING`/`EV_BATTERY_LEVEL` 且 OEM 允许 `CAR_ENERGY`（部分 OEM 设为签名权限，第三方 APK 会自动回落）。

---

## 6. 使用情况颜色标注

`ChargingStationListAdapter` 将领域层 `UsageStatus` 映射为颜色与文案：

| UsageStatus | 触发条件（`ChargingStationEntity`） | 颜色 | 文案 |
| --- | --- | --- | --- |
| `AVAILABLE` | 营业中且空闲比例 ≥ 0.3 | 绿 `@color/usage_available` | 空闲充足 |
| `BUSY` | 营业中且空闲比例 < 0.3 | 橙 `@color/usage_busy` | 较为繁忙 |
| `FULL` | 营业中但可用为 0 | 红 `@color/usage_full` | 已全部占用 |
| `OFFLINE` | 维护 / 关闭 | 灰 `@color/usage_offline` | 暂停/维护 |

列表项左侧色条与"空闲 x / 共 y"文案同步着色，并显示"更新于 x 分钟前 · 实时/缓存"。

---

## 7. 构建命令（PowerShell）

```
# 设置构建 JDK（若 JAVA_HOME 未配置）
$env:JAVA_HOME="D:\Program Files\Android\Android Studio2\jbr"

# 编译两个基础模块
.\gradlew.bat :network:assembleDebug :utils:assembleDebug

# 整包（debug，含假数据）
.\gradlew.bat :mobile:assembleDebug

# 车机端（debug）
.\gradlew.bat :automotive:assembleDebug
```

### 7.1 车机端安装与验证

> automotive `applicationId = com.example.zbcardemo.car`（与 mobile 的 `com.example.zbcardemo` 区分，两者可同装一台设备互不覆盖）。

```
adb install -r automotive\build\outputs\apk\debug\automotive-debug.apk
adb shell am start -n com.example.zbcardemo.car/.activity.MainActivity
adb logcat -s AutomotiveEnergySource        # 是否订阅到 VHAL 能量属性（range/battery）
adb shell uiautomator dump /sdcard/ui.xml   # 查看顶部「可达 X km」提示条

# 模板页入口（日志确认 Host received new template）
adb shell am start -n com.example.zbcardemo.car/androidx.car.app.activity.CarAppActivity

# 车辆信息页入口（详见 §11.1）
adb shell am start -n com.example.zbcardemo.car/.activity.car_info_activity.CarInfoActivity
adb logcat -s AutomotiveVehicleInfo         # VHAL INFO_* / UX 限制订阅情况

# 将 CarLauncherActivity 设为默认桌面（详见 §11.2）
adb shell cmd package set-home-activity com.example.zbcardemo.car/.activity.launcher_activity.CarLauncherActivity

# SystemUI 实验室入口 / 添加 QS 磁贴（详见 §11.4）
adb shell am start -n com.example.zbcardemo.car/.activity.systemui_lab_activity.SystemUiLabActivity
adb shell cmd statusbar add-tile com.example.zbcardemo.car/com.example.zbcardemo.systemui.qs.EnergyTileService

# CarToast 副驾屏 / 悬浮窗回落路径调试（详见 §11.3）
adb shell settings put global overlay_display_devices "1280x720/160"      # 模拟副驾屏
adb shell appops set com.example.zbcardemo.car SYSTEM_ALERT_WINDOW allow  # 授权悬浮窗
```

---

## 8. 关键依赖（集中管理于 `gradle/libs.versions.toml`）

| 用途 | 依赖 |
| --- | --- |
| 网络 | Retrofit 2.11.0 · OkHttp 4.12.0 · Gson 2.11.0 |
| 异步/调度 | RxJava2 2.2.21 · RxAndroid 2.0.2 |
| 存储 | 腾讯 MMKV 1.3.9 |
| 列表 UI | BaseRecyclerViewAdapterHelper 3.0.11（JitPack）· androidx.recyclerview 1.3.2 |
| 架构 | androidx.lifecycle:lifecycle-viewmodel-ktx 2.7.0 |
| 车机平台库 | `android.car`（`useLibrary("android.car")` + manifest `<uses-library>`，运行期由系统提供，不打包） |

> `com.github.*` 依赖来自 JitPack，已在 `settings.gradle.kts` 的 `dependencyResolutionManagement` 中加入 `maven("https://jitpack.io")`。

---

## 9. 扩展指引

- **新增接口**：在 `:network` 定义 `@GET/@POST` 方法 → `:data` 加 RemoteDataSource 方法 → `ChargingStationMapper` 映射 → `:domain` 扩 Repository/UseCase → ViewModel 调用。
- **引入依赖注入**：用 Hilt Module 替换 `ChargingDataModule`，调用方无需改动。
- **切换真实/假数据**：默认按构建类型自动切换；如需运行时开关，可在 `RepositoryImpl` 增加布尔参数或读取 `KV` 设置。
- **实时推送**：将 `observeStationRealtime` 的轮询实现替换为 WebSocket/长连接即可，上层无感。

---

## 10. 本地账号体系与个人中心（:mobile / :automotive）

手机端与车机端同构实现：启动时若本地无会话，会先跳转**登录页**；登录成功后按“时间戳 + 随机串”生成 Token、随机生成用户 ID，并进入首页。首页右上角“个人中心”悬浮图标打开右侧边栏（DrawerLayout），边栏内展示账号 / 用户 ID / Token，支持修改账号密码与退出登录；车机端侧边栏额外提供「车辆信息」入口（`CarInfoActivity`，见 §11.1）、「SystemUI 实验室」入口（见 §11.4）与模板页地图开关。车机端适配 MaterialComponents 主题并保留 ActionBar（登录/注册页标题、注册页返回箭头）。

实现语言：**`:mobile` 使用 Java，`:automotive` 使用 Kotlin**；共享层（`:domain` / `:data` / `:network` / `:utils` / `:shared`）保持 Kotlin，两端通过同一套用例与仓库复用。

| 层 | 关键类 | 职责 |
| --- | --- | --- |
| `:mobile / :automotive` | `activity/user_model/LoginActivity` / `RegisterActivity` | 登录、注册（账号 + 密码），注册成功回填账号 |
| `:mobile / :automotive` | `viewmodel/AuthViewModel` | 转发登录 / 注册 / 修改凭据 / 登出用例 |
| `:domain` | `AuthSession` / `AuthRepository` | 会话模型与账号仓库契约 |
| `:domain` | `Login / Register / UpdateCredentials / Logout / GetCurrentSession UseCase` | 账号操作与入参校验 |
| `:data` | `AuthRepositoryImpl` | 校验凭据、生成 Token / 用户 ID、维护账号表与会话 |
| `:data` | `AuthLocalDataSource` / `AuthDataModule` | MMKV 持久化与组装根 |

**本地存储（MMKV，经 `KV`）**：已注册账号表 `auth_accounts`（JSON：account → password）；当前会话 `auth_account` / `auth_password` / `auth_token` / `auth_user_id`。登出仅清除会话，账号表保留；修改账号密码会同步更新账号表。

---

## 11. 车机端进阶能力（:automotive 独有）

以下能力是“车机原生页区别于手机 / Android Auto 投屏”的核心，多数依赖 `android.car` 平台库。

### 11.1 车辆信息页（`CarInfoActivity` + `AutomotiveVehicleInfoSource`）

从首页侧边栏「车辆信息」进入，展示手机端拿不到的车辆数据：

| 类别 | 数据 | 来源 |
| --- | --- | --- |
| 静态身份 | 品牌 / 型号 / 年款 / VIN | VHAL `INFO_MAKE` / `INFO_MODEL` / `INFO_MODEL_YEAR` / `INFO_VIN` |
| 实时状态 | 车速 / 档位 / 里程 / 续航 / 电量 | VHAL `PERF_VEHICLE_SPEED` / `GEAR_SELECTION` / `PERF_ODOMETER` / `RANGE_REMAINING` / `EV_BATTERY_LEVEL` |
| 驾驶限制 | 驻车 / 行驶中受限（禁键盘、禁视频、限内容…） | `CarUxRestrictionsManager` |

要点：

- **不用 `CarInfoManager`**：Android 16（API 36）已废弃且方法改名，统一改读 VHAL `INFO_*` 属性，跨版本更稳；
- **单属性失败不影响其余**：每个属性 `registerCallback` 独立 `runCatching`，读不到显示「暂不可用」，页面不崩；
- **续航 / 电量与列表页同口径**：侧边栏「模拟车辆续航」开启时模拟值优先（页面显示角标）；
- **运行期权限**：SDK 36 已移除 `Car.requestPermissions`，dangerous 权限（`CAR_SPEED` / `CAR_MILEAGE_3P`）走标准 `ActivityCompat.requestPermissions`，授权成功后重新 `start()` 让此前被 `SecurityException` 挡掉的属性生效；
- **VIN 恒为 null**：`INFO_VIN` 需要系统级 `CAR_IDENTIFICATION`，第三方 APK 读不到，页面给出明确说明。

### 11.2 车机 Launcher 练习页（`CarLauncherActivity`）

Manifest 注册 `MAIN` + `CATEGORY_HOME` + `CATEGORY_DEFAULT`，三方应用即可被选为默认桌面：

```
adb shell cmd package set-home-activity com.example.zbcardemo.car/.activity.launcher_activity.CarLauncherActivity
```

- 顶部状态条：时间（RxJava `interval` 每秒刷新）+ 电量 / 续航（复用 `CarEnergyMonitor` 原生链路，缺失显示「--」占位）；
- 左侧快捷入口（导航 / 音乐 / 电话）+ 底部导航建议卡片 + 功能卡片行（空调 / 座椅 / 能耗 / 泊车）；
- 卡片图标两态切换：`ic_xxx`（开启高亮）/ `ic_xxx_white`（关闭），状态记录在 `Map<ImageView.id, Boolean>`；
- 桌面语义：空白返回回调拦截 Back 键、隐藏 ActionBar、`singleTask` + `stateNotNeeded`；
- `onDestroy` 必须 `energyMonitor.stop()`，与模板页 / 原生列表页同一约定。

### 11.3 副驾屏提示（`CarToast`）

系统 Toast 固定在主驾 default display，部分 AAOS SystemUI 甚至不绘制（只打 `ToastUI: Attempt to hide non-current toast` 日志）。`BaseActivity.showMessage()` 全量改用 `CarToast`，按优先级降级：

1. **副驾屏 `Presentation`**（`FLAG_PRESENTATION` 屏幕，无需权限）→ 2. 副屏 `TYPE_APPLICATION_OVERLAY` → 3. 主屏悬浮窗（需 `SYSTEM_ALERT_WINDOW`）→ 4. 挂到当前 Activity 内容视图（无权限兜底，跨页跳转时迁移）→ 5. 系统 Toast。

副驾屏识别：先走 `CarOccupantZoneManager` 乘员区配置（AAOS 标准，不依赖 OEM 屏名），失败再按屏名模糊匹配（`passenger` / `co-driver` / `copilot` / `副驾`）。调试命令：

```
adb shell settings put global overlay_display_devices "1280x720/160"      # 模拟副驾屏
adb shell appops set com.example.zbcardemo.car SYSTEM_ALERT_WINDOW allow  # 授权悬浮窗
```

### 11.4 SystemUI 实验室（`SystemUiLabActivity`）

在 App 内复刻 SystemUI 的核心形态，入口在首页侧边栏「SystemUI 实验室」：

| 实验室实现 | 真实 SystemUI 对应 | 说明 |
| --- | --- | --- |
| `CoreStartable`（`start/stop/dump`） | `com.android.systemui.CoreStartable` | 所有模块统一契约；`dump()` 对应 `dumpsys` 诊断输出 |
| `SystemUiDependency`（`LinkedHashMap`） | `Dependency`（Dagger `@IntoMap @ClassKey` 多绑定） | `register / start / stop / startAll / stopAll / dump` |
| `SystemUiLabApplication` | `SystemUIApplication` | `android:name` 指向它；`onCreate` **只注册不启动**，启停交给实验室页，避免一启动就弹通知 / 悬浮窗 |
| `EnergyNotifierStartable` / `OverlayPanelStartable` | 各 SystemUI 模块的 startable | 包装 Service 启停，运行状态进入 dump |

**三个练习**：

| 练习 | 类 | 关键点 |
| --- | --- | --- |
| ① QS 磁贴 | `systemui/qs/EnergyTileService` | 磁贴不能由 App 自行添加，需 `adb shell cmd statusbar add-tile <pkg>/<service>`（实验室页可一键复制）；订阅严格跟随 `onStartListening` / `onStopListening`；`onClick` 走「改状态 → `renderTile` → `updateTile`」；长按由 Manifest 的 `QS_TILE_PREFERENCES` intent-filter 命中实验室页 |
| ② 常驻通知 | `systemui/statusbar/EnergyStatusService` | 前台服务 + `IMPORTANCE_LOW` + `setOnlyAlertOnce`：能量回调静默刷新、点击进实验室、通知按钮直接停止；Android 14+ 必须 `foregroundServiceType="specialUse"` + `<property>` 子类型，`startForeground` 显式传类型；未授予 `POST_NOTIFICATIONS` 时 `notify()` 静默跳过，服务照常运行 |
| ③ 悬浮面板 | `systemui/overlay/OverlayPanelService` | `TYPE_APPLICATION_OVERLAY` + `FLAG_NOT_FOCUSABLE`；按住头部改 `LayoutParams.x/y` 后 `updateViewLayout` 实现拖动；未授权时 `addView` 会抛 `BadTokenException`，先 `Settings.canDrawOverlays` 自检；隐藏时同时移除时钟回调与能量订阅 |

**能量口径统一**：三者都复用 `shared/CarEnergyMonitor` + `AutomotiveEnergySource`，文案统一走 `systemui/EnergyText`（`CarFormat.km()` + Launcher 同款字符串），与 Launcher 顶部、模板页一致；Service / Tile 销毁时必须 `monitor.stop()`。

**调试**：

```powershell
# 入口
adb shell am start -n com.example.zbcardemo.car/.activity.systemui_lab_activity.SystemUiLabActivity

# 添加 QS 磁贴（App 无 API 可自行注册）
adb shell cmd statusbar add-tile com.example.zbcardemo.car/com.example.zbcardemo.systemui.qs.EnergyTileService

# 悬浮面板授权（无设置入口的环境）
adb shell appops set com.example.zbcardemo.car SYSTEM_ALERT_WINDOW allow

# 常驻通知运行时权限
adb shell pm grant com.example.zbcardemo.car android.permission.POST_NOTIFICATIONS
```

> 坑：QS 磁贴由系统 QS 面板绑定，不进 `SystemUiDependency` 启动表，因此 `dump()` 末尾单独列出 `[QsTile]` 说明；实验室页底部 dump 区与 `SystemUiDependency.dump()` 同源。

### 11.5 车机权限清单（automotive Manifest）

| 权限 | 级别 | 用途 |
| --- | --- | --- |
| `android.car.permission.CAR_ENERGY` | normal | 续航 / 电量（`AutomotiveEnergySource`、`CarInfoActivity`） |
| `android.car.permission.CAR_INFO` | normal | 品牌 / 型号 / 年款 |
| `android.car.permission.CAR_POWERTRAIN` | normal | 档位 |
| `android.car.permission.CAR_SPEED` | dangerous | 车速（运行期申请） |
| `android.car.permission.CAR_MILEAGE_3P` | dangerous | 总里程（运行期申请） |
| `android.permission.SYSTEM_ALERT_WINDOW` | 特殊（`Settings.canDrawOverlays`） | `CarToast` 悬浮窗回落路径 · 悬浮面板（`OverlayPanelService`） |
| `android.permission.POST_NOTIFICATIONS` | dangerous（运行时） | SystemUI 实验室常驻通知（Android 13+） |
| `android.permission.FOREGROUND_SERVICE` / `FOREGROUND_SERVICE_SPECIAL_USE` | normal | `EnergyStatusService` 前台服务（`specialUse` 类型） |
| `android.permission.SET_WALLPAPER` | normal | Launcher 壁纸入口 |

> 部分 OEM 将 `CAR_ENERGY` 设为签名权限，第三方 APK 会自动回落到模拟续航；`android.car` 为平台共享库：`useLibrary` 只补编译 classpath，运行时必须有 `<uses-library android:name="android.car" android:required="false"/>`（缺了会类加载失败）。
