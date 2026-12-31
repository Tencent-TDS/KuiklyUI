## Context

KuiklyUI 的 `Module` 绑定页面 `pagerId`，`Pager` 销毁时会清理页面级 Module 和回调，因此系统级实时活动的长期状态不能放在页面 Module 里。此外三端都存在 SDK 门槛，决定了系统 API 不能直接写进 render 层：

| 平台 | render 层现状 | 系统能力要求 | 结论 |
|---|---|---|---|
| iOS | pod 只收 ObjC/C 源码，最低 iOS 12.0 | ActivityKit 只有 Swift API，需要 iOS 16.1+ 和 Widget Extension | 放到宿主 Swift 层，通过 Adapter 注入 |
| Android | compileSdk 34 | Live Updates 需要 API 36 | render 层不升级；基线用 ongoing notification，增强档在宿主中实现 |
| HarmonyOS | 宿主 compatibleSdk 5.0.0(12) | Live View Kit 需要权益申请 | 基线用 Notification Kit，Live View 作为增强档 |

框架里已有成熟的"render 层定义接口 + 宿主注入实现"模式（Android/OHOS 的 `KuiklyRenderAdapterManager`，iOS 的 `registerXxxHandler`），本设计沿用这一模式。

## Goals / Non-Goals

**Goals:**

- 统一状态协议、生命周期、revision 去重和终态规则，三端行为一致。
- render 层不提升任何 SDK 门槛；未注入 Adapter 时安全返回 `UNSUPPORTED`。
- 三端基线档可直接在 Demo 中交付并真机验证。
- 支持进程重建后的恢复、用户关闭，以及系统入口点击回到 Kuikly 页面。

**Non-Goals:**

- 远程推送更新、桌面卡片、macOS 系统展示、跨页面全局悬浮胶囊、自研 DSL 版 UI 组件（详见 proposal）。

## Decisions

### 1. 分层架构

```text
业务页面（Compose DSL Demo）
  │  LiveStatusModule（core，短调用）        ◀── 状态变化事件（Notify 通道）
  ▼
KRLiveStatusModule（render 内置，Android/iOS/OHOS）
  │
  ▼
KRLiveStatusStore（render 内置单例）
  │  状态机 / revision / 终态 / 持久化 / 对账 / 事件广播
  ▼
IKRLiveStatusAdapter（render 定义接口，由宿主注入）
  │  capability / present / update / end / activeIds
  ▼
宿主实现（androidApp / iosApp Swift / ohosApp）── 系统 API + 点击路由
```

- **Core**：只负责参数组装和字段校验；Web/miniApp 直接返回 `UNSUPPORTED`，不经过 Bridge。
- **Store 放在 render 层**：持久化只用平台原生存储（SharedPreferences / NSUserDefaults / `@ohos.data.preferences`），不依赖任何新 SDK。这样三端规则只实现一次，宿主只需实现展示，不重复实现状态机。
- **Adapter 只负责系统展示**，不持有业务状态，不感知 Pager。

### 2. 状态协议

```text
LiveStatusSnapshot {
  activityId: String        // 幂等键
  schemaVersion: Int
  revision: Long            // 单调递增
  type: String              // 业务场景标识
  status: ACTIVE | PAUSED | COMPLETED | CANCELLED | FAILED | EXPIRED | DISMISSED
  title, subtitle, shortText(≤7 字符), iconName
  progress: Float?          // 0..1
  startTime, endTime        // 系统自驱倒计时/计时器
  expiresAt
  deepLink: { pageName, pageData }
  actions: [{ actionId, title }] // ≤2
}
```

Store 规则：
- 同一 `activityId` 只保留一份；`revision ≤ 已存值` 的更新直接忽略。
- 进入终态（COMPLETED / CANCELLED / FAILED / EXPIRED / DISMISSED）后，首个终态即不可变：后续 `update` / `updatePatch` / `end` 一律返回 `CODE_TERMINAL`（不再允许终态间互相覆盖）。
- `DISMISSED` 只能由用户触发；之后必须用新的 `activityId` 才能重新开始。
- 未知字段忽略，`schemaVersion` 不匹配时返回错误码。

### 3. Bridge 方法

`KRLiveStatusModule` 方法：`queryCapability`、`start`、`update`、`end`、`list`。全部是同步或一次性回调，`keepCallbackAlive=false`。

状态变化（用户关闭、系统结束、过期）由 Store 通过现有 Notify 通道广播，事件名为 `kuikly.liveStatus.changed`，页面通过 `NotifyModule.addNotify` 订阅。订阅随页面销毁而移除，不存在跨 Pager 的回调。

### 4. 能力结果

```text
UNSUPPORTED               平台无 Adapter、Web/miniApp、旧 render
DISABLED_BY_USER          通知或 Live Activities 被用户关闭
BASELINE                  ongoing notification / Live Activity / 进度通知可用
ENHANCED                  Android Live Updates 已提升 / HarmonyOS Live View 可用
```

页面根据结果决定只显示 App 内 UI，还是同时显示 App 内 UI 和系统展示。

### 5. 各平台参考实现（宿主层）

| 平台 | 基线（已交付） | 增强（下一期） | 点击路由 |
|---|---|---|---|
| Android | `NotificationCompat` + `setOngoing(true)` + `setProgress` + `setOnlyAlertOnce`，同一 `activityId` 映射到固定 `tag`/`notificationId`；`deleteIntent` 感知划掉，`setAutoCancel(false)` 保证点击后通知保留 | compileSdk 36 → AGP 8.9.1 + Gradle 8.11.1 + JDK 17，或独立 Gradle 工程隔离后接 Live Updates | `PendingIntent` → `KuiklyRenderActivity`（`pageName` / `pageData` extra，`from=liveStatus`） |
| iOS | ActivityKit + Widget Extension（锁屏、Dynamic Island），`@available(iOS 16.1, *)`；低版本返回 `UNSUPPORTED` | — | `widgetURL` → SwiftUI `onOpenURL` → 打开 Kuikly 页面 |
| HarmonyOS | Notification Kit 进度/普通通知 + WantAgent | Live View Kit（拿到权益后启用） | WantAgent → `EntryAbility.onCreate` / `onNewWant` 读取 `pageName` |

**系统自驱倒计时只有 iOS 具备**（`Text(timerInterval:)`）。Android / HarmonyOS 基线档展示静态 `shortText` + 进度条，App 内胶囊的倒计时由 Kuikly 侧按 `endTime` 每秒刷新；两端均不做 `setUsesChronometer` / 通知时间字段，避免给用户"两端也有系统倒计时"的错觉。App 被杀后不推更新，系统展示保留但不刷新。

### 5.1 Android 基线档落地记录（不升级环境配置）

在 compileSdk 34 / AGP 7.4.2 / Gradle 7.6.3 原样保留的前提下完成：

- 框架层：`KRLiveStatusContract`（跨端常量）、`KRLiveStatusSnapshot`、`IKRLiveStatusAdapter` 接口，`KuiklyRenderAdapterManager.krLiveStatusAdapter` 注入点，`KRLiveStatusStore`（SharedPreferences 持久化、对账、`kuikly.liveStatus.changed` 广播）、`KRLiveStatusModule`，注册到 `KuiklyRenderViewBaseDelegator`，`KuiklyRenderView` 下发 `feature.live_status`。
- 宿主层：`KRLiveStatusAdapter`（通知渠道 `IMPORTANCE_LOW`、进度条、`contentIntent`、`deleteIntent`、`activeIds()` 对账）、`KRLiveStatusDismissReceiver`、`KRApplication` 注入与冷启动恢复、`KuiklyRenderActivity` 通知权限申请 / `onNewIntent` / 回前台对账、Manifest 的 `POST_NOTIFICATIONS` 与 Receiver。
- **Core 侧零改动**：`unsupportedReason()` 仅排 Web/miniApp 并检查 `feature`，Android 下发开关后自然解锁。
- 验证：`:androidApp:assembleDebug` 通过；Android14 模拟器 `auto=1` 自动巡检 `PASS=18 FAIL=0`，通知发布/取消、事件广播、杀进程恢复均已在 logcat 验证。

### 6. 进程恢复与对账

宿主初始化 Adapter 时（Application / AppDelegate / AbilityStage）调用 `Store.reconcile(adapter.activeIds())`：
- Store 中有、系统中没有 → 标记 `DISMISSED` 或 `EXPIRED`；
- 系统中有、Store 中没有 → 由 Adapter 结束该系统展示；
- 已过 `expiresAt` → 标记 `EXPIRED` 并结束。

### 7. 版本兼容门限

Android 和 Web 的 render 层找不到 Module 时会抛异常。因此：
- Web/miniApp：Core 侧直接短路，不调用 Bridge。
- Android/iOS/OHOS：使用 `pageData.hasFeature("live_status")` 作为门限，不使用 `nativeBuild`。

M0 结论（门限选型）：
- `nativeBuild` 三端取值不同（Android 8、iOS 2、OHOS 3），且已被多个能力共用。例如 `FontModule` 用 `nativeBuild < 3` 判断，iOS 从 2 升到 3 会顺带改变字体缩放行为，所以不适合给单一能力做门限。
- `pageData.feature` 是现成的按能力开关的机制（Core 侧 `hasFeature`），Android 和 OHOS 已在下发 `box_shadow_fill`。旧 render 没有这个 key，自然得到 `UNSUPPORTED`。
- iOS render 目前不下发 `feature` 字典，需要在 `KuiklyRenderView.m` 补充 `feature: { live_status: 1 }`。

### 9. M0 Spike 结论

| 项 | 结论 | 依据 |
|---|---|---|
| 版本门限 | 采用 `feature.live_status`（见第 7 节） | `PagerData.kt:108,131,183-185`；Android `KuiklyRenderView.kt:492,498-501`；iOS `KuiklyRenderView.m:489`；OHOS `KRNativeRenderController.ets:861,865-867` |
| Android 基线档 | **已交付且零环境升级**。ongoing notification + 进度 + 点击跳转 + 划掉感知 + 对账，全部使用 API 33 及以下能力；Core 无需改动，只需 render 下发 `feature.live_status`。Android14 模拟器自动巡检 18/18 PASS。 | `IKRLiveStatusAdapter.kt`；`KRLiveStatusStore.kt`；`KRLiveStatusAdapter.kt`；`KuiklyRenderView.kt:498-501` |
| Android 增强档 | **下一期**。AGP 7.4.2 + Gradle 7.6.3 不支持 compileSdk 36；升级链为 compileSdk 36 → AGP 8.9.1+ → Gradle 8.11.1+ → JDK 17。本机 android-36（rev 2）只有 `FLAG_PROMOTED_ONGOING`、`setShortCriticalText`、`canPostPromotedNotifications`，`setRequestPromotedOngoing` / `POST_PROMOTED_NOTIFICATIONS` 属 36.1 平台。可选路径：独立 Gradle 工程隔离增强档 AAR，主仓库不动。 | `build.2.1.21.gradle.kts:4`；`gradle-wrapper.properties:3`；`javap android-36/android.jar` |
| iOS Widget Extension | 工具链具备：Xcode 27.1、xcodeproj gem 1.28.1、工程 objectVersion 54、已有 Swift 5 和 Bridging Header；Podfile 只作用于 `iosApp` target，Extension 不依赖 Pods。实际编译验证放到 8.1。 | `iosApp/Podfile:5-12`；`project.pbxproj:6,567-569` |
| HarmonyOS 基线 | 可用：`notificationManager`（含 `downloadTemplate` 进度模板、`getActiveNotifications`、`isNotificationEnabled`）和 `wantAgent` 都在本机 SDK（API 26）中，宿主 compatibleSdk 12 满足要求。 | `sdk/default/openharmony/ets/api/@ohos.notificationManager.d.ts:501,603,700`；`notificationTemplate.d.ts:34-47` |
| HarmonyOS 增强 | `liveViewManager` 自 4.1.0(11) 起提供，API 已具备；**权益申请是外部流程，需要业务方在华为后台完成**。 | `sdk/default/hms/ets/api/@hms.core.liveview.liveViewManager.d.ts:153-256` |
| 验收场景 | 默认采用订单配送倒计时，每个 `type` 同时 1 个活动 | 决策（待产品确认） |
| 测试基础设施 | `core` 没有 commonTest 配置，`core-render-android` 没有单元测试依赖。2.5 和 3.5 需要先补测试依赖，或者改为 Demo 内自检用例 | `core/build.2.1.21.gradle.kts`；`core-render-android/build.2.1.21.gradle.kts:49` |

### 8. App 内 UI

Demo 中新增一个 Compose DSL 页面，使用标准组件（Row/Column/Text/Image/进度/点击）实现 Compact / Expanded / Minimal 三态，由 `list()` 和 `kuikly.liveStatus.changed` 驱动。本期不沉淀为框架组件。

## 代码依据

- 页面 Module 生命周期：`/Users/xubin/KuiklyProjetcts/KuiklyUI/core/src/commonMain/kotlin/com/tencent/kuikly/core/pager/Pager.kt:94-108`（销毁清理），`:338-414`（内置 Module 注册入口）。
- iOS pod 门槛：`/Users/xubin/KuiklyProjetcts/KuiklyUI/OpenKuiklyIOSRender.podspec:11,16`。
- Android render compileSdk：`/Users/xubin/KuiklyProjetcts/KuiklyUI/core-render-android/build.2.1.21.gradle.kts:43-47`；Demo 宿主：`/Users/xubin/KuiklyProjetcts/KuiklyUI/androidApp/build.gradle.kts:7-12`。
- 找不到 Module 时抛异常：Android `/Users/xubin/KuiklyProjetcts/KuiklyUI/core-render-android/src/main/java/com/tencent/kuikly/core/render/android/KuiklyRenderView.kt:1092-1094`；Web `/Users/xubin/KuiklyProjetcts/KuiklyUI/core-render-web/base/src/jsMain/kotlin/com/tencent/kuikly/core/render/web/KuiklyRenderView.kt:540-544`。
- 宿主可直接发 Notify 事件：`/Users/xubin/KuiklyProjetcts/KuiklyUI/core-render-android/src/main/java/com/tencent/kuikly/core/render/android/expand/module/KRNotifyModule.kt:173-175`。
- 页面订阅 Notify：`/Users/xubin/KuiklyProjetcts/KuiklyUI/core/src/commonMain/kotlin/com/tencent/kuikly/core/module/NotifyModule.kt:38-54`。
- Adapter 注入模式：Android `/Users/xubin/KuiklyProjetcts/KuiklyUI/core-render-android/src/main/java/com/tencent/kuikly/core/render/android/adapter/KuiklyRenderAdapterManager.kt:61`；iOS `/Users/xubin/KuiklyProjetcts/KuiklyUI/core-render-ios/Extension/Modules/KRRouterModule.m:23`；OHOS `/Users/xubin/KuiklyProjetcts/KuiklyUI/ohosApp/entry/src/main/ets/entryability/EntryAbility.ets:41`。
- 路由入口：Android `/Users/xubin/KuiklyProjetcts/KuiklyUI/androidApp/src/main/java/com/tencent/kuikly/android/demo/KuiklyRenderActivity.kt:264-272`；OHOS `/Users/xubin/KuiklyProjetcts/KuiklyUI/ohosApp/entry/src/main/ets/entryability/EntryAbility.ets:27-32`；iOS SwiftUI 宿主 `/Users/xubin/KuiklyProjetcts/KuiklyUI/iosApp/iosApp/iOSApp.swift:18-25`。

## Risks / Trade-offs

- **[Android Live Updates 需要 compileSdk 36]** → 本期不升级主仓库工具链（AGP/Gradle/JDK 连锁升级影响所有接入方），基线档用 ongoing notification 交付且已验证；增强档留到下一期，优先评估"独立 Gradle 工程产出可选 AAR"的隔离方案。
- **[HarmonyOS Live View 权益审批]** → 基线档用 Notification Kit 交付；权益获批后再接增强档。
- **[iOS Widget Extension 增加工程复杂度]** → Extension 只读 ActivityKit 状态，不依赖 Kuikly；最低版本 16.1。
- **[三端 Store 各实现一份]** → 规则以 spec 为准，三端共用同一套用例清单验证。
- **[新 Core 运行在旧 render 上]** → 版本门限 + Web 短路，保证不崩溃。
- **[系统限频/延迟]** → 不承诺实时性；倒计时类场景依赖系统自驱。
- **[隐私]** → 系统展示只放摘要；`pageData` 不放敏感信息。

## Migration Plan

各里程碑独立可交付，任一平台受阻时，该平台只返回 `UNSUPPORTED` 或停留在基线档，不回滚 Core：

- **M0 Spike**：Android compileSdk 36 可行性、iOS Widget Extension 编译、HarmonyOS Live View 权益与 Notification Kit、render 版本门限字段。
- **M1 框架骨架**：Core Module + 三端 render Module/Store/Adapter 接口 + Demo App 内 UI。未注入 Adapter 时 Demo 可运行。
- **M2 三端基线系统展示**：三端各自完成 start/update/end（iOS / 鸿蒙 / Android 均已完成）。
- **M3 生命周期**：持久化、对账、用户关闭、点击跳转（三端均已完成）。
- **M4 增强与文档**：接入文档（已完成）；Android Live Updates、HarmonyOS Live View 延后到下一期。

## Open Questions

- 第一阶段验收场景：建议用"订单配送倒计时"（有进度、有结束时间、可系统自驱）。
- HarmonyOS Live View 权益由谁申请、需要多长周期。
- 是否需要多活动并发；本期默认每个 `type` 同时只有 1 个活动。
