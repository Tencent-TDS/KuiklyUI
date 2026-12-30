# 实时活动与灵动岛接入指南（iOS）

:::tip 系统和版本要求

- **系统版本**：iOS 16.1+（`staleDate` 需 iOS 16.2+，`push-to-start` 需 iOS 17.2+）
- **平台支持**：当前已实现 iOS（Android / HarmonyOS 后续接入）

:::

本文档介绍 iOS 灵动岛与锁屏实时活动（Live Activity）的**系统能力边界**、**Kuikly 框架的适配方式与内置能力**、**业务接入与使用方式（含分区点击与深链跳转说明）**、**高阶能力**以及**注意事项**。

---

## 一、概述灵动岛及其能力

iOS 从 **16.1** 开始通过 **ActivityKit + WidgetKit（独立的 Widget Extension 进程）** 提供实时活动能力。无论 App 处于前台、后台或被杀进程，只要活动仍在存活期且设备解锁，系统就会在灵动岛和锁屏界面持续展示并更新状态。

### 1.1 四种展示区

| 展示区 | 英文 | 触发条件 | 可定制区域 |
|---|---|---|---|
| 紧凑式 | Compact | 当前只有 **1 个**活动时的默认胶囊 | `compactLeading`、`compactTrailing` |
| 极简式 | Minimal | **多个**活动并存时被折叠活动的独立圆标 | `minimal` |
| 扩展式 | Expanded | 用户**长按**紧凑式 / 极简式展开 | `.leading` / `.trailing` / `.center` / `.bottom` |
| 锁屏卡片 | Lock Screen | 锁屏界面与通知中心常驻卡片 | 全宽 SwiftUI 视图与底色/前景色 |

### 1.2 系统核心能力与硬约束

- **独立进程渲染**：Widget Extension 与主 App 分离，App 退后台或被终止后卡片仍可显示。
- **点击与分区点击**：支持通过 `.widgetURL` 设置整卡默认跳转 URL，也支持在展开态和锁屏卡片中使用 `Link(destination:)` 划分多个独立点击热区（如「查看详情」「联系司机」）。
- **倒计时与进度**：支持 `Text(timerInterval:countsDown:)` 等由系统时钟托管的倒计时，无需每秒唤醒主 App。
- **提醒与时效**：支持 `AlertConfiguration` 强提醒（亮屏横幅/声音）、`staleDate` 陈旧态（iOS 16.2+）、`relevanceScore` 多活动排序权重与 `privacySensitive()` 锁屏隐私脱敏。
- **远程推送**：支持 APNs `push-to-start`（iOS 17.2+）和 `pushTokenUpdates` 远程更新。
- **系统限制**：单次 `ContentState` 序列化 JSON 上限为 **4KB（4096 字节）**；单次活动最长存活 **8 小时**（结束态锁屏最多保留 4 小时）；系统会对高频更新进行节流，且用户可在系统设置中随时关闭 Live Activities。

---

## 二、框架如何适配及提供的能力

Kuikly 采用 **「精简跨端通道 + 自由业务数据」** 的分层设计：框架不绑定具体业务 UI 或宿主路由，只提供稳定的跨端通道、状态一致性保障和宿主页生命周期解耦。

```text
Kotlin (KMP) 业务页
  └─ LiveStatusModule（core/）：序列化快照、校验状态枚举、调用 Native、接收事件
        │  K ↔ N Bridge（ModuleConst.LIVE_STATUS = "KRLiveStatusModule"）
        ▼
iOS Render 层（core-render-ios/）
  └─ KRLiveStatusModule + KRLiveStatusStore
        ├─ revision 严格递增校验（CODE_STALE）
        ├─ 首个终态不可变（update / updatePatch / end 均返回 CODE_TERMINAL）
        ├─ 4KB 载荷校验（CODE_PAYLOAD_TOO_LARGE）与能力门限（KRFeatureKey["live_status"]）
        ├─ NSUserDefaults 持久化 + 独立待清理集合（_pendingCleanupIds）
        ├─ 前台到期定时器（到期自动置 EXPIRED、结束卡片并广播）
        ├─ 实时系统列表对账（reconcile）与双通路回写（syncStateWithActivityId）
        └─ 脱敏日志（仅记录操作名、版本、字节数、结果码，不记录令牌与业务正文）
        │  KRLiveStatusProtocol
        ▼
宿主 App（业务实现，参考 iosApp/）
  ├─ KuiklyLiveStatusHandler.swift：对接 ActivityKit、主线程监听管理、向 Store 上报状态/令牌
  ├─ LiveStatusShared/：ActivityAttributes、ContentState 与 KuiklyLiveStatusLink URL 编解码
  └─ LiveStatusWidget/：Widget Extension 与 SwiftUI 视图（含 .widgetURL 与分区 Link）
```

### 框架内置能力一览

| 能力 | 实现位置 | 说明 |
|---|---|---|
| 跨端模块 API | `LiveStatusModule.kt` | 提供 `queryCapability`、`start`、`update`、`updatePatch`、`end`、`endAll`、`list` |
| 能力开关下发 | `KuiklyRenderView.m` | 通过 `KRFeatureKey` 下发 `"live_status": 1`，Core 侧据此判断是否支持，避免硬编码版本 |
| 乱序与终态保护 | `KRLiveStatusModule.m` | `revision` 必须严格递增；**首个终态即不可变**，后续 `update` / `updatePatch` / `end` 均拦截并返回 `CODE_TERMINAL` |
| 到期自动清理 | `KRLiveStatusModule.m` | 统一通过单一可取消主线程定时器在 `expiresAt` 到点自动置 `EXPIRED`、结束系统卡片并广播；`list()` 与 `update` 复用同一过期逻辑 |
| 残留卡片补清 | `KRLiveStatusModule.m` + 宿主 | 所有结束入口均先持久化 `_pendingCleanupIds`（不受 20 条终态历史裁剪影响）；`reconcile` 直接查询 ActivityKit 实时列表，确认系统已移除后才删除待清理编号；编号待清理期间拒绝同 ID 重建 |
| 事件广播 | `NotifyModule` | 派发 `EVENT_CHANGED`（状态变化）、`EVENT_PUSH_TOKEN`（推送令牌）、`EVENT_ERROR`（原生错误与回滚标记） |
| 路由解耦 | 宿主侧自行决定 | 框架不拦截 URL、不修改宿主原有 `routerPage` 或 VC 跳转逻辑 |

---

## 三、用户如何使用

### 3.1 宿主接入最小步骤

1. 在主 App 的 `Info.plist` 中开启 `NSSupportsLiveActivities = true`（如使用自定义 URL 深链，同时配置 `CFBundleURLTypes`）。
2. 新建 **Widget Extension** Target，共享 `LiveStatusShared/` 中的 `ActivityAttributes` 与 `ContentState` 定义；参考示例工程 `iosApp/LiveStatusWidget/KuiklyLiveStatusWidget.swift` 定制视图。
3. 在主 App 启动时注入宿主处理器（如示例 `iOSApp.init()` 中调用 `KuiklyLiveStatusHandler.install()`），并在桥接头文件暴露 `KRLiveStatusModule.h`。

### 3.2 Kotlin（KMP）侧基本调用

```kotlin
val liveStatus = pager.acquireModule<LiveStatusModule>(LiveStatusModule.MODULE_NAME)

// 1. 查询能力（UNSUPPORTED / DISABLED_BY_USER / BASELINE / ENHANCED）
liveStatus.queryCapability { cap -> /* ... */ }

// 2. 启动实时活动（data 为自由业务字段，pageName/pageData 供深链协议打包）
val snapshot = LiveStatusSnapshot(
    activityId = "order_1001",
    revision = 1L,
    status = Status.ACTIVE,
    expiresAt = DateTime.currentTimestamp() + 8 * 3_600_000L,
    pageName = "OrderDetail",
    pageData = JSONObject().put("orderId", "order_1001")
).put("title", "司机正在赶来").put("eta", "4分钟")
liveStatus.start(snapshot) { res -> /* 校验 res.code */ }

// 3. 局部增量更新（revision 必须严格递增）
liveStatus.updatePatch(
    activityId = "order_1001",
    revision = 2L,
    dataPatch = JSONObject().put("eta", "2分钟")
) { res -> /* ... */ }

// 4. 结束活动（如需展示终态文案，请先 updatePatch 再 end）
liveStatus.end("order_1001", Status.COMPLETED, 3L) { res -> /* ... */ }
```

### 3.3 点击与分区点击（Widget 模板）

示例 `iosApp/LiveStatusWidget/KuiklyLiveStatusWidget.swift` 已同时演示两种点击能力，业务可按需保留、修改或删减：

- **整卡默认点击**：锁屏卡片与灵动岛整体挂载 `.widgetURL(Self.url(context))`，点击默认携带 `pageName`、`pageData`（含 `orderId`）生成统一 URL（`kuikly://liveStatus?pageName=...&pageData=...`）。
- **展开态分区点击**：在 `ExpandedBottom` 的 `.rideHailing` 布局中使用 SwiftUI `Link(destination:)` 将底部拆分为独立热区，例如左侧摘要带 `zone=detail`、右侧「联系司机」带 `zone=contact`（终态自动隐藏「联系司机」），并复用 `KuiklyLiveStatusLink.make` 组装 URL。

### 3.4 宿主接收深链（`.onOpenURL` 精简接入指引）

Kuikly 框架本身及当前 Demo 宿主 `iOSApp.swift` **不再内置 `.onOpenURL` 与自定义 VC push 路由**，避免干扰业务原有的 `routerPage` 和导航栈。

如果业务需要实现「冷启动 / 其他页面点击灵动岛后自动跳转目标页」或「区分分区点击热区」，可在业务宿主按以下精简流程接入：

1. 在主 App 的 URL 入口（SwiftUI 的 `.onOpenURL` 或 UIKit 的 `scene(_:openURLContexts:)`）调用 `KuiklyLiveStatusLink.parse(url)`，解析出 `pageName` 与 `pageData`（含 `zone`、`orderId` 等分区参数）。
2. 判断当前导航栈顶状态：
   - **冷启动或当前不在目标页**：交给业务现有路由（如 `KRRouterHandler` / `routerPage`）打开目标页；冷启动时若根导航尚未挂载，需短暂重试后再跳。
   - **当前栈顶已是同一目标页**：不要重复新建 VC，直接通过事件通知（如 `NotifyModule`）将 `zone` / `orderId` 派发给当前页面处理，避免页面状态重建。
3. 热启动且退后台前本身就停留在目标页时，即使不接入 `.onOpenURL`，点击灵动岛唤起 App 后也会直接回到原页面。

---

## 四、高阶能力

- **APNs 远程更新与双通路回写**：业务侧将 `enableRemoteUpdates` 设为 `true` 并配置 Push Notifications Capability 后，可通过 `EVENT_PUSH_TOKEN` 获取活动级令牌交由后端按 Apple APNs Live Activity 协议推送（iOS 17.2+ 另支持 `push-to-start`）。App 回到前台后，宿主监听 `activity.contentUpdates` 并调用 `KRLiveStatusModule.syncState(withActivityId:status:revision:data:)` 将远端推进的状态同步回 Store，避免本地旧 `revision` 覆盖远端新状态；同时仍建议同一活动保持单一写入方。
- **陈旧态与多活动排序**：在快照上设置 `staleAt`（毫秒时间戳，iOS 16.2+）可在超时未更新时触发 Widget 的 `context.isStale` 样式降级；设置 `relevanceScore` 可影响多活动并存时的系统排序权重。
- **锁屏隐私脱敏**：在 `data` 中透传 `privacySensitive = true`，Widget 模板可对敏感金额、车牌或文案应用系统脱敏与隐藏逻辑。
- **多活动并存与订单绑定**：系统支持同时展示多个实时活动（以 `activityId` 区分）。点击回跳时应始终在 `pageData` 中携带唯一 `orderId`，目标页展示、状态监听过滤与操作均绑定该订单，避免串单。
- **App Intents 交互按钮（可选扩展）**：iOS 17+ 可在 Widget Extension 中使用 SwiftUI `Button(intent:)` 配合 `AppIntent`，实现无需拉起主 App 的后台快捷操作（如「已上车」「静音提醒」）。

---

## 五、注意事项

1. **4KB 载荷上限**：`ContentState` 序列化为 UTF-8 JSON 后不得超过 `4096` 字节，超限会被框架直接拒绝（`CODE_PAYLOAD_TOO_LARGE`）。图片、长文本列表等大对象不要放入 `data`。
2. **首个终态不可变**：活动进入 `COMPLETED`、`CANCELLED`、`FAILED`、`EXPIRED` 或 `DISMISSED` 任一终态后，在本地终态历史保留窗口内（当前最多保留 **20 条**，优先保留 `DISMISSED`）框架会拒绝后续 `update`、`updatePatch`、`end` 及同 `activityId` 的 `start` 重建（如需在终态卡片上显示「已完成」文案，请先 `updatePatch` 再 `end`）。该窗口仅用于防止短期误重建/重入，业务与服务端在收到终态或 `DISMISSED` 事件后仍应主动停止下发。
3. **退出账号与宿主注销**：调用 `endAll()` 时即使当前宿主处理器已注销，待清理编号也会被持久化保存并在处理器重新注入后的 `reconcile` 中补清；在系统确认结束之前，不要复用同一 `activityId` 调用 `start`。
4. **SwiftUI 倒计时布局**：在 Live Activity 中直接对 `Text(timerInterval:)` 使用 `.fixedSize()` 可能导致宽度计算异常（卡片空白）。参考 `KuiklyLiveStatusWidget.swift` 中 `CountdownText` 的做法，用隐藏静态占位文本固定宽度并配合 `.overlay` 叠加真实倒计时。
5. **APNs 证书与签名**：无 Push Entitlements 的本地模拟器工程无法使用 `enableRemoteUpdates = true`（`Activity.request` 会报错并回滚）；真机调试远程推送需主 App 与 Widget Extension 同时具备正确的签名、Team 与 Push 权限。
6. **日志与隐私**：框架与示例宿主默认不向普通日志打印完整业务参数、路由参数或完整 `pushToken`；业务侧自定义日志也请遵循同样脱敏原则，避免在锁屏脱敏开启时通过日志泄漏原始数据。
7. **系统频率限制**：Apple 会对后台及推送更新频率进行系统级节流，请合并高频变化字段，优先把连续读秒类展示交给系统倒计时控件。
