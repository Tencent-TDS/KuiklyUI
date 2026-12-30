## Why

KuiklyUI 当前只能承载 App 内页面和弹层，缺少统一的系统级实时活动能力。iOS（ActivityKit）、Android（ongoing notification / Live Updates）、HarmonyOS（Notification Kit / Live View Kit）都提供公开能力，但业务各端单独接入会导致状态模型、生命周期、点击跳转和降级策略不一致。

本变更提供一套"框架定协议 + 宿主注入系统能力"的跨端 Live Status 方案：框架统一状态、生命周期、持久化和事件；系统 API 由宿主通过 Adapter 注入；Demo 提供三端参考实现。

## What Changes

- `core`：新增 `LiveStatusModule` 和平台无关的状态模型（开始、更新、结束、取消、过期、用户关闭），Web / miniApp 直接返回 `UNSUPPORTED`。
- `core-render-android` / `core-render-ios` / `core-render-ohos`：新增内置 `KRLiveStatusModule`、`KRLiveStatusStore`（状态机、revision 去重、终态拦截、持久化、对账）和 `IKRLiveStatusAdapter` 注入接口；未注入 Adapter 时返回 `UNSUPPORTED`，不抛异常。
- 状态变化事件复用现有 Notify 通道下发给页面，不新增长期 Kotlin callback。
- `androidApp` / `iosApp` / `ohosApp`：提供 Adapter 参考实现，分为两档能力：
  - **基线（必须交付）**：Android ongoing notification、iOS ActivityKit Live Activity（iOS 16.1+）、HarmonyOS Notification Kit 进度通知。
  - **增强（满足条件后交付）**：Android Live Updates 提升（需 compileSdk 36）、HarmonyOS Live View Kit 实况窗（需华为权益申请）。
- 系统入口点击统一经过宿主路由，重新打开 Kuikly 页面（Android Intent、iOS URL、HarmonyOS Want）。
- `demo`：新增 Compose DSL 的实时活动示例页，使用标准组件实现 App 内 Compact / Expanded / Minimal 三态。

### Non-goals

- 不保证三端系统级 UI 的形态和位置一致；只保证状态和语义一致。
- 不使用悬浮窗权限或厂商私有接口模拟灵动岛。
- 不把 Kuikly View Tree 渲染进 Widget Extension、系统通知或实况窗模板。
- 不实现远程推送更新（APNs / 厂商 Push / Push Kit）；App 被杀后只依赖系统自驱的倒计时和计时器。远程推送作为后续扩展点。
- 不做跨页面的全局 App 内悬浮胶囊；App 内胶囊只在订阅了状态的页面内渲染。
- 不做桌面卡片 / Widget 降级，也不做 macOS 系统级展示。
- 本期不把 App 内胶囊沉淀为框架公共组件，也不提供自研 DSL 版本；API 稳定后再评估。

## Capabilities

### New Capabilities

- `cross-platform-live-status`：覆盖 `core` 的状态协议与 Module，`core-render-android` / `core-render-ios` / `core-render-ohos` 的内置 Module、Store 和 Adapter 接口，`demo` 的 Compose DSL App 内展示，以及三端宿主的参考 Adapter、恢复、路由和降级。

### Modified Capabilities

- 无。

## Impact

- **平台**：主要实现平台为 Android、iOS、HarmonyOS；Web、miniApp 在 Core 侧返回 `UNSUPPORTED`；macOS 复用 iOS render 层，未注入 Adapter 时返回 `UNSUPPORTED`。
- **模块**：`core/`、`core-render-android/`、`core-render-ios/`、`core-render-ohos/`、`demo/`、`androidApp/`、`iosApp/`、`ohosApp/`、`docs/`。`compose/` 不改动。
- **SDK 依赖**：render 层不提升 compileSdk / deployment target，不引入 Swift 和新 Kit；系统专属依赖只放在宿主层。
- **宿主配置**：iOS 新增 Widget Extension target 并开启 Live Activities；Android 新增通知渠道（增强档需要 compileSdk 36 和 `POST_PROMOTED_NOTIFICATIONS`）；HarmonyOS 需要通知权限，增强档另需 Live View 权益。
- **兼容性**：新 Core 运行在不带该 Module 的旧 render 上时，必须不崩溃（见 design 的版本门限）。
