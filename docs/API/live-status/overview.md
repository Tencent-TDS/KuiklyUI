# 实时活动与灵动岛（LiveStatus）

:::tip 平台文档

- **总览与跨端 API**：当前页面
- **各平台接入**：[iOS 灵动岛](ios.md)（已实现；Android / HarmonyOS 暂未实现）

:::

`LiveStatusModule` 是 KuiklyUI 提供的实时活动（iOS Live Activity / 灵动岛与锁屏卡片）跨端通道模块。

框架采用 **「精简通道 + 自由业务数据」** 的设计原则：
- **框架通道层**只负责活动生命周期管理、`revision` 防乱序幂等校验、深链跳转参数透传、状态对账与局部增量更新；
- **业务数据与 UI 表现**完全交给业务方通过 `data` 自由定义，并在 Native Widget Extension 中结合平台原生能力自由排版。

---

## 一、Kotlin（KMP）侧可以指定什么

在 Kotlin 侧通过 `pager.acquireModule<LiveStatusModule>(LiveStatusModule.MODULE_NAME)` 获取模块实例。

### 1.1 `LiveStatusSnapshot` 通道字段与自由数据

`LiveStatusSnapshot` 包含两部分内容：

| 字段 | 类型 | 作用 | 说明 |
|---|---|---|---|
| `activityId` | `String` | 活动唯一标识 | 必填，用于区分、更新和结束同一实时活动 |
| `revision` | `Long` | 版本号（必须 `>= 1`） | 必填且严格递增，Native 侧会自动拒绝旧版本或重复版本（`CODE_STALE`） |
| `status` | `String` | 活动生命周期状态 | 默认 `Status.ACTIVE`；支持 `Status.PAUSED`、`COMPLETED`、`CANCELLED`、`FAILED` |
| `expiresAt` | `Long` | 过期时间戳（毫秒） | 可选，超过该时间系统与本地 Store 会自动判定过期（`EXPIRED`） |
| `staleAt` | `Long` | 内容陈旧时间戳（毫秒） | 可选（iOS 16.2+），到达后系统将卡片标记为 `stale`，Widget 可通过 `context.isStale` 切换提示样式 |
| `relevanceScore` | `Double?` | 多活动排序权重 | 可选（iOS 16.2+），同 App 存在多个活动时，分值最高者优先显示在灵动岛 |
| `enableRemoteUpdates` | `Boolean` | 是否开启远端 APNs Token | 默认 `false`；设为 `true` 时（需开启 Push Notifications 权限），系统分配 `pushToken` 并通过 `EVENT_PUSH_TOKEN` 透传 |
| `pageName` | `String` | 深链跳转页面名 | 点击灵动岛或锁屏卡片拉起 App 时打开的 Kuikly 页面名 |
| `pageData` | `JSONObject?` | 深链跳转参数 | 随 `pageName` 透传的页面参数（如 `from=liveStatus`） |
| `data` | `JSONObject?` | **自由多类型业务数据** | 业务自定义 KV 容器，支持链式 `.put(key, value)` 写入字符串、数字、布尔值、时间戳等 |

示例：构建一个包含多类型业务数据的快照

```kotlin
val now = DateTime.currentTimestamp()
val snapshot = LiveStatusSnapshot(
    activityId = "ride_$now",
    revision = 1L,
    status = Status.ACTIVE,
    expiresAt = now + 8 * 3_600_000L,
    pageName = "LiveStatusDemo",
    pageData = JSONObject().put("from", "liveStatus")
)
    // 以下字段均由业务自由定义，框架不做强绑定
    .put("style", "ride_hailing")
    .put("brand", "阳光出行")
    .put("distance", "1.8公里")
    .put("eta", "5分钟")
    .put("progress", 0.2)                  // Double：进度条
    .put("endTime", now + 5 * 60_000L)     // Long(ms)：供原生系统级倒计时使用
    .put("theme", "light")                 // String：浅/深色主题标记
    .put("tintColor", "#FF7A00")           // String：主色调
    .put("compactMode", "text")            // String：灵动岛紧凑态显示偏好
```

### 1.2 核心操作 API

| 方法 | 说明 |
|---|---|
| `queryCapability(callback)` | 查询当前设备/系统能力与用户授权状态（`ENHANCED` / `BASELINE` / `DISABLED_BY_USER` / `UNSUPPORTED`） |
| `start(snapshot, callback)` | 启动一个新的实时活动；内部自动校验系统能力，未开启或不支持直接返回 `CODE_UNSUPPORTED`；终态 `activityId` 不可复用 |
| `update(snapshot, alert?, callback)` | 全量更新活动快照（需传入递增后的 `revision` 和完整的 `data`），可选携带 `LiveStatusAlert` 强提醒 |
| `updatePatch(activityId, revision, dataPatch, status?, staleAt?, relevanceScore?, alert?, callback)` | **局部增量更新**：仅传递变更的 `dataPatch`（按键合并到已有 `data` 中）与可选的状态/调度/提醒配置 |
| `end(activityId, status, revision, callback)` | 结束指定活动（`Status.COMPLETED` / `CANCELLED` / `FAILED`） |
| `endAll(status, callback)` | 结束当前所有进行中的实时活动 |
| `list(callback)` | 查询当前仍处于活跃状态的活动列表（常用于 App 重启后的状态恢复） |

局部增量更新示例（推荐用于行程推进、进度刷新等高频场景）：

```kotlin
val patch = JSONObject()
    .put("progress", 0.55)
    .put("distance", "1.2公里")
    .put("eta", "3分钟")
    .put("endTime", DateTime.currentTimestamp() + 3 * 60_000L)

liveStatus.updatePatch(
    activityId = snapshot.activityId,
    revision = snapshot.revision + 1,
    dataPatch = patch,
    status = Status.ACTIVE
) { result ->
    // result.isSuccess / result.code / result.message
}
```

### 1.3 监听系统侧状态变化事件

当用户在锁屏界面**左滑清除**卡片（`Status.DISMISSED`），或活动超过 `expiresAt` **自动过期**（`Status.EXPIRED`）时，Native 会通过 `NotifyModule` 派发 `LiveStatusModule.EVENT_CHANGED` 事件：

```kotlin
val ref = notify.addNotify(LiveStatusModule.EVENT_CHANGED) { data ->
    val activityId = data?.optString("activityId", "") ?: ""
    val status = data?.optString("status", "") ?: ""
    val revision = data?.optLong("revision", 0L) ?: 0L
    // 同步页面本地状态
}
```

---

## 二、Native（iOS Swift）侧怎么用

在 iOS 侧，数据流向为：
`KMP (LiveStatusModule)` -> `KRLiveStatusModule`（生命周期校验与 Patch 合并） -> `KuiklyLiveStatusHandler`（调用 ActivityKit） -> `KuiklyLiveStatusAttributes` -> `KuiklyLiveStatusWidget`（Widget Extension 渲染）。

### 2.1 在 `ContentState` 中读取 KMP 多类型属性

`KuiklyLiveStatusAttributes.ContentState` 将 KMP 的 `data` 映射为 `[String: String]`，并提供了类型安全的便捷读取方法：

```swift
public struct ContentState: Codable, Hashable {
    public var status: String
    public var revision: Int64
    public var data: [String: String]

    public func string(_ key: String, default fallback: String = "") -> String
    public func double(_ key: String) -> Double?
    public func bool(_ key: String, default fallback: Bool = false) -> Bool
    public func date(_ key: String) -> Date?   // 将毫秒时间戳自动转为 Swift Date
}
```

### 2.2 将 KMP 数据与 Native 原生配置结合

在 Widget Extension（如 `KuiklyLiveStatusWidget.swift`）中，推荐定义一个 `Presentation` 解析层，**自由决定哪些属性听从 KMP 下发，哪些属性由原生预设或兜底**：

```swift
private struct LiveStatusPresentation {
    let state: KuiklyLiveStatusAttributes.ContentState

    // 1. 直接读取 KMP 透传的业务数据
    var title: String { state.string("title") }
    var progress: Double? { state.double("progress") }
    var endTime: Date? { state.date("endTime") }

    // 2. KMP 配置 + Native 原生默认值结合
    var style: NativeWidgetStyle {
        NativeWidgetStyle.resolve(state.string("style", default: "progress"))
    }

    var isLightTheme: Bool {
        let raw = state.string("theme")
        if !raw.isEmpty { return raw == "light" }
        return style == .rideHailing // 接送驾模板原生默认浅色
    }

    var tintColor: Color {
        if let custom = Color(hexString: state.string("tintColor")) {
            return custom
        }
        return style == .rideHailing ? Color(red: 1.0, green: 0.48, blue: 0.0) : .green
    }
}
```

---

## 三、Native 天然支持在灵动岛内调整与设置什么

由于 `KuiklyLiveStatusWidget` 是标准的 SwiftUI + ActivityKit Widget Extension，原生侧拥有完整的灵动岛和锁屏定制能力，不受跨端框架字段限制：

### 3.1 灵动岛四区域与三态布局

在 `DynamicIsland { ... } compactLeading: { ... } compactTrailing: { ... } minimal: { ... }` 中，开发者可以分别定制：

| 形态/区域 | 适用场景 | 可自由设置的内容 |
|---|---|---|
| `compactLeading` | App 在后台且仅有 1 个实时活动时的左侧胶囊 | 品牌图标、SF Symbols、状态圆点、自定义小徽标 |
| `compactTrailing` | 同上，右侧胶囊 | 系统级实时倒计时 `Text(timerInterval:)`、短文本（如 `"5分钟"`）、环形进度 `Gauge` |
| `minimal` | 多个 App 同时开启灵动岛时的独立小圆标 | 精简图标、状态色点或环形微进度 |
| `DynamicIslandExpandedRegion(.leading / .trailing / .center / .bottom)` | 长按灵动岛展开后的大卡片 | 四区独立 SwiftUI 视图：顶部图标+倒计时、中间主标题、底部进度条/副标题/多段富文本 |

### 3.2 锁屏卡片原生外观与交互能力

在 `ActivityConfiguration(for: KuiklyLiveStatusAttributes.self)` 的锁屏闭包中，原生天然支持：
- **背景与系统按钮色调**：`.activityBackgroundTint(color)` 控制锁屏卡片底色，`.activitySystemActionForegroundColor(color)` 控制右上角系统关闭按钮颜色；
- **点击深链跳转**：通过 `.widgetURL(url)` 绑定 `context.attributes.deepLink`，点击锁屏卡片或灵动岛直接拉起 App 并路由至 `pageName`；
- **丰富 SwiftUI 排版**：自定义字体、渐变色、SF Symbols 图标（如 `car.side.fill`）、`AttributedString` 局部高亮拼接（如突出显示距离和到达时间）、`ProgressView` / `Gauge` 进度条等；
- **多字体/自适应防截断**：通过 `.lineLimit(...)`、`.minimumScaleFactor(...)`、`.layoutPriority(...)` 与 `.monospacedDigit()` 控制不同尺寸机型的排版细节。

### 3.3 系统级实时倒计时 vs 主动刷新机制

在开发灵动岛时，需特别区分两种刷新机制：
1. **系统级硬件定时器（无需 App 唤醒）**：
   使用 SwiftUI 的 `Text(timerInterval: Date()...endTime, countsDown: true)`，系统会在锁屏和灵动岛上**每秒自动递减渲染**（例如 `04:59 -> 04:58`），即使 App 在后台挂起也会持续走字。
2. **静态文案与进度刷新（需显式推送更新）**：
   iOS Widget Extension 沙盒不允许运行自定义 `Timer` 来不断重绘视图。对于进度条 `progress`、距离 `"1.8公里"`、静态预计时间 `"5分钟"` 等字段：
   - **App 在前台或活跃态时**：由业务调用 `liveStatus.update` / `updatePatch` 触发本地刷新；
   - **App 退至后台被挂起后**：若需要在无用户交互时持续更新静态文案/进度，线上业务需配合 **APNs Live Activity Push Notification**（开启 `enableRemoteUpdates = true`，通过 `NotifyModule.addNotify(LiveStatusModule.EVENT_PUSH_TOKEN)` 监听 `{ activityId, pushToken }` 上报至业务服务端）。

### 3.4 本地与网络图片共享指引（Native 侧）

iOS Widget Extension 是独立进程，**不支持在渲染时使用 `AsyncImage` 异步拉取网络图片**。业务如需展示图片，建议按以下方式处理：
1. **静态图标 / 品牌 Logo**：直接放入 Widget Extension 的 `Assets.xcassets`（或使用 SF Symbols），Kotlin 侧通过 `data` 传入图标名即可，无需任何共享目录。
2. **动态网络图片（如骑手头像、商家 Logo）**：
   - 在主 App（宿主 Native 侧）和 Widget Extension 同时开启相同的 **App Group Capability**（如 `group.com.yourapp.liveactivity`）；
   - 主 App 下载并压缩图片（建议尺寸 `<= 150x150`）写入共享容器：`FileManager.default.containerURL(forSecurityApplicationGroupIdentifier: "group.xxx")?.appendingPathComponent("avatar_123.png")`；
   - `snapshot.data` 中只传递文件名（如 `.put("avatarFile", "avatar_123.png")`）；
   - Widget 侧读取共享目录中的文件并用 `Image(uiImage: UIImage(contentsOfFile: ...))` 渲染。

---

## 四、工程集成检查清单与已知约定（iOS）

1. **开启权限**：宿主 App 的 `Info.plist` 中需配置 `NSSupportsLiveActivities = YES`；若需使用 APNs 远端更新（`enableRemoteUpdates = true`），还需开启 `Push Notifications` Capability；
2. **Widget Extension Target**：确保主 App 与 Widget Extension 均包含同一份 `KuiklyLiveStatusAttributes.swift`（`ActivityAttributes` 结构体类型名与模块归属必须一致，否则 `Activity.request` 会失败）；
3. **包体积与载荷上限**：ActivityKit 对单次 `ContentState` 序列化大小有严格限制（约 4KB），建议仅在 `snapshot.data` 中传递必要展示字段，高频更新优先使用 `updatePatch`；
4. **复杂结构透传（数组 / 嵌套对象）**：受限于 Swift `ActivityAttributes.ContentState` 需同时遵守 `Codable` 与 `Hashable`，`ContentState.data` 统一以 `[String: String]` 承载。如需传递多段行程数组或嵌套对象，Kotlin 侧可直接通过 `.put("segments", jsonArray.toString())` 传入 JSON 字符串，Swift 侧使用 `JSONDecoder` 解码即可；
5. **`revision` 递增责任与终态停留策略**：框架不代维护自增计数器，业务侧（或与服务端同步时）需自行保证每次更新传入严格递增的 `revision`；`COMPLETED` 终态卡片默认在锁屏保留 15 分钟，业务可在宿主 `KuiklyLiveStatusHandler.liveStatusEnd` 中按需调整 `ActivityUIDismissalPolicy`。
