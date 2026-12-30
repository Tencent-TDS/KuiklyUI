# iOS 灵动岛（Live Activity）形态与能力全集 · 现状对照

> **用途**：供多方评审确认「灵动岛所有能力是否已满足」。
> **本文件只做梳理，不含任何实现改动**；代码现状以当前工作区为准。
> 状态标记：✅ 已实现 / ⚠️ 部分实现 / ❌ 未实现 / ➖ 由系统负责、无需实现 / ❓ 需以 Apple 最新文档或真机实测确认

---

## 0. 先回答那个疑问：三形态与 App 前/后台无关

**问**：是不是 App 进入后台后，屏幕上的灵动岛才会有三种形态？

**答**：不是。灵动岛的三种展示形态由 **「同时存在的活动数量」+「用户交互」** 决定，与 App 在前台还是后台**没有关系**。iPhone 处于解锁状态时，无论在主屏幕、其他 App 里，还是就在我们自己的 App 里，灵动岛都会显示。

| 形态（Apple 官方中文） | 英文 | 触发条件 | 由谁决定 |
|---|---|---|---|
| **紧凑式** | Compact | 系统只有 **1 个**实时活动时，默认形态 | 系统 |
| **极简式** | Minimal | 系统有 **多个**实时活动并存时，被折叠的那个显示为小圆点 | 系统 |
| **扩展式** | Expanded | **长按**紧凑式或极简式展示区时展开 | 用户交互 |
| **锁屏** | Lock Screen | 锁屏界面常驻卡片 | 系统位置决定 |

> Apple HIG 原文：系统会选取展示区样式或样式组合构成实时活动外观，实时活动**必须支持**紧凑式、极简式、扩展式、锁屏。
> 你截图里的说明「按住紧凑式或极简式展示区中的实时活动时，系统会显示扩展式展示区」正是第三条。

**「后台」真正的意义在别处**：Live Activity 的 UI 由 **Widget Extension 独立进程**渲染，数据由系统持有，所以 **App 退到后台、甚至被杀掉，展示仍然在，倒计时仍会走**。这才是与生命周期相关的能力点，而不是"后台才出现三形态"。

### 0.1 我们代码里被混用的三层概念（重点，容易评审时吵起来）

| 层 | 名称 | 谁决定 | 作用 | 当前代码位置 |
|---|---|---|---|---|
| **L1 系统展示区** | 紧凑式 / 极简式 / 扩展式 / 锁屏 | **系统**（活动数量 + 长按） | 灵动岛/锁屏上给用户看哪一种"外壳" | `KuiklyLiveStatusWidget.swift` 的 `compactLeading/compactTrailing/minimal/expanded` 四个闭包 + `LockScreenView` |
| **L2 业务内容模板** | `compact` / `progress` / `twoLine` | **业务**（Kotlin 侧选 ID） | 决定**在每种展示区里画什么内容**（有无副标题、进度条怎么摆） | `PresentationStyle`（Core）+ Widget 里三套 `switch` |
| **L3 App 内胶囊三态** | `PresentationMode.MINIMAL/COMPACT/EXPANDED` | **Demo 页面**（点击切换） | 纯 Kuikly UI 模拟，用于不开锁屏也能对照，**不是系统形态** | `LiveStatusDemoPage.kt` 的 `AppInternalCapsule` |

三层**正交**：L2 的模板会同时作用于 L1 的锁屏卡片和扩展式区域；L1 由系统切换，业务无法强制指定；L3 只是页面里的一个模拟控件。

### 0.2 ⚠️ 命名撞车（建议多方确认后改名，本轮不动）

`PresentationStyle.COMPACT`（L2 的"极简内容模板"）与系统「紧凑式 Compact」（L1）**同名但完全不同**，评审时极易被误解成"我们做了系统的紧凑式形态"。

建议后续把 L2 改为不与系统术语冲突的名字，例如 `singleLine` / `progress` / `twoLine`，或统一加前缀 `content*`。**这是命名问题，不是能力缺失。**

---

## 1. L1 系统展示区：全集与现状

| 展示区 | 系统提供的可填充区域 | 我们当前填充内容 | 状态 | 备注 |
|---|---|---|---|---|
| 紧凑式 Compact | `compactLeading` + `compactTrailing` | 状态圆点 + 绿色系统倒计时 | ✅ | 单活动时系统自动选它 |
| 极简式 Minimal | `minimal` | 单个状态圆点 | ✅ | 多活动并存时系统自动折叠；**未在多活动场景实测**（Demo 限制同一 `type` 同时 1 个） |
| 扩展式 Expanded | `.leading` / `.trailing` / `.center` / `.bottom` 四区 | leading 状态点、trailing 倒计时、center 标题（或标题+副标题两行）、bottom 副标题/进度条/短文本 | ✅ | 四个区域都用了；内容随 L2 模板变化 |
| 锁屏 Lock Screen | 全宽卡片 | 标题 + 状态点 + 倒计时 + 副标题 + 进度条（三套模板） | ✅ | `.activityBackgroundTint`、`.activitySystemActionForegroundColor` 已设置 |
| 非灵动岛设备 | 系统降级为锁屏卡片 / 横幅 | 同上 LockScreenView | ✅ | 由系统处理，无需额外代码 |
| 待机显示 StandBy（iOS 17+） | 系统投放 | 未单独适配/未验证 | ❓ | HIG 列为系统位置之一，需真机确认 |
| Mac 菜单栏 / Apple Watch 智能叠放 / CarPlay | 系统跨设备投放 | 未适配/未验证 | ❓ | HIG 列为系统位置；是否在本期范围待定 |
| 灵动岛最多同时显示的活动数 | 系统决定（较新系统版本支持更多并存） | 未做多活动管理 | ❓ | 需以当前 iOS 版本文档确认上限 |

**样式约束（系统强制）**：灵动岛区域背景色固定为黑色，不可自定义；需适配深色模式与全天候显示（Always On）下的可读性。我们用的是系统语义色 + 固定黑色背景卡片，✅ 未违反约束，但**暗光/Always On 未专项验证**。

---

## 2. 能力全集清单（按维度）

### A. 展示区与位置

见第 1 节。核心结论：**L1 四种展示区的代码入口都已提供**，缺的是多活动并存、跨设备位置的实测与适配。

### B. 布局与视觉

| 能力 | 系统提供 | 现状 | 备注 |
|---|---|---|---|
| 扩展式四区域布局 | `DynamicIslandExpandedRegion` | ✅ | 四区都填了 |
| `keylineTint` | 灵动岛描边色 | ✅ `.green` | |
| `activityBackgroundTint` | 锁屏背景色 | ✅ 黑色 0.85 | |
| `activitySystemActionForegroundColor` | 系统操作按钮前景色 | ⚠️ 已设置但**没有可点的系统按钮** | 依赖 C 组 App Intents |
| SwiftUI 动画 / 转场 | 隐式动画、`Text(timerInterval:)` 转场 | ⚠️ 仅系统默认 | 未定制 |
| 深色模式 / Always On | 系统语义色 | ⚠️ 未专项验证 | |
| 敏感信息遮蔽 | 锁屏可见数据需自行处理 | ❌ 未处理 | 框架侧仅注释提醒"不要放敏感数据" |
| 数据大小限制 | **每次更新 ≤ 4KB** | ❌ 未校验 | 目前 snapshot 字段少，未触及；需在框架层加约束 |
| UI 运行时下发 | ❌ 不允许（Widget 编译期静态 SwiftUI） | ➖ | 这正是 L2 只能"选模板 ID"的原因 |

### C. 交互

| 能力 | 系统提供 | 现状 | 备注 |
|---|---|---|---|
| 点击整体跳转 App | `widgetURL` / `Link` | ✅ | `kuikly://liveStatus?pageName=...&pageData=...` |
| 冷启动路由（根导航未挂载时重试） | 需宿主自己处理 | ➖ | 不在框架与 `iOSApp.swift` 内置路由；由业务宿主按 `docs/API/live-status/ios.md` 接入 |
| 热启动路由 + pageData 透传 | 需宿主自己处理 | ➖ | 宿主在 URL 入口解析 `KuiklyLiveStatusLink.parse(url)` 后决定复用栈顶或走现有路由 |
| 长按展开 / 轻扫收起 | 系统手势 | ➖ | 由系统处理；框架不监听手势 |
| **分区点击**（不同区域跳不同页面） | `Link` 放在指定区域 | ✅ | Widget 模板 `ExpandedBottom` 已拆分 `zone=detail` 与 `zone=contact` 两个 `Link` 热区 |
| **系统按钮 / 开关**（不打开 App 直接执行动作） | iOS 17+ App Intents `Button` / `Toggle` | ❌ | 本期明确搁置；这是"灵动岛交互能力"最大缺口 |
| 用户清除（锁屏左滑 / 灵动岛清除） | `activityState = dismissed` | ✅ | 回传 `[System] → [Store] DISMISSED → [N->K event]` |
| 交互事件回传业务 | 需自己搭桥 | ⚠️ | 现有事件只带 `activityId/status/revision`，**不带 actionId**；加系统按钮时需扩展 |

### D. 更新机制

| 能力 | 系统提供 | 现状 | 备注 |
|---|---|---|---|
| App 内本地更新 | `activity.update(using:)` | ✅ | `start/update/end` 全链路 |
| **系统自驱倒计时** | `Text(timerInterval:)` | ✅ | App 被杀仍走；暂停/终态切静态 shortText |
| **远程推送更新**（App 被杀后继续更新） | APNs Live Activity push，`pushType: .token` | ❌ | 当前 `Activity.request(..., pushType: nil)`；本期非目标 |
| 远程推送的 token 管理 / 上报服务端 | `pushTokenUpdates` | ❌ | 同上 |
| `staleDate` / `isStale` 标记过期数据 | `ActivityContent.staleDate` | ❌ | 框架用自己的 `expiresAt` 兜底，未用系统 stale |
| 频繁更新节流 / 更新预算 | 系统限制 + `areFrequentUpdatesEnabled` | ❌ | 框架无节流，由调用方自行控制 |
| 更新数据 ≤ 4KB 校验 | 系统硬限制 | ❌ | 见 B 组 |
| 后台期间继续更新 | 需前台服务/推送 | ❌ | 三端本期一致不支持 |

### E. 生命周期与状态

| 能力 | 系统提供 | 现状 | 备注 |
|---|---|---|---|
| 创建 / 更新 / 结束 | `request` / `update` / `end` | ✅ | |
| 结束后锁屏保留策略 | `.immediate` / `.default` / `.after(date)` | ✅ | `COMPLETED` → 15 分钟，其余立即移除 |
| 系统状态四态 | active / ended / dismissed / stale | ✅ 前三者 | `stale` 在对账里视为仍存活，未单独处理 |
| **活跃最长 8 小时** | 系统硬限制 | ⚠️ | Demo `expiresAt = now + 8h`，Store 对账标 `EXPIRED`；未与系统 8h 上限做精确对齐 |
| **结束后锁屏最多保留 4 小时** | 系统硬限制 | ➖ | 我们 15 分钟策略在其内 |
| 用户设置开关 | 设置 → App → 实时活动 | ✅ | `areActivitiesEnabled` |
| 多活动并存 | 系统管理 | ❌ | Demo 主动限制同一 `type` 同时 1 个；框架未暴露多活动管理 API |
| 活动优先级 / 展示排序 | 系统决定（较新版本提供更多控制） | ❌ / ❓ | 需确认当前 iOS 版本是否提供优先级 API |
| 跨设备 / 跨会话恢复 | 系统持久化 | ✅ | Store 用 NSUserDefaults 持久化 + 启动/回前台对账 |

### F. 权限与能力档位

| 能力 | 现状 |
|---|---|
| `areActivitiesEnabled` → `BASELINE` / `DISABLED_BY_USER` | ✅ |
| 未注入宿主 Adapter → `UNSUPPORTED` | ✅ |
| iOS < 16.1 → `UNSUPPORTED` | ✅ |
| 增强档 `ENHANCED` | ⚠️ 枚举存在，iOS 侧未使用（预留给其他端/未来能力） |
| `feature.live_status` 门限（Core 短路） | ✅ |
| 频繁更新权限（frequent updates） | ❌ / ❓ 待确认 API 与是否纳入 |

### G. 框架层（Kuikly 抽象，与系统能力正交）

| 能力 | 现状 |
|---|---|
| 5 个 API：`queryCapability` / `start` / `update` / `end` / `list` | ✅ |
| 强类型 `LiveStatusSnapshot` + 序列化 | ✅ |
| revision 严格递增去重、终态拦截、DISMISSED 后禁止同 id 重建 | ✅ |
| 错误码 0/1/2/3/4/5 | ✅ |
| 状态持久化 + 冷启动恢复 + 回前台对账 | ✅ |
| 状态变化广播 `kuikly.liveStatus.changed` | ✅ |
| K↔N 全链路埋点（含 Widget 渲染埋点） | ✅ |
| **业务内容模板 ID**（L2 三档，update 可实时切换） | ✅ |
| 跨端一致性（鸿蒙/Android 通知基线） | ⚠️ 基线档已实现，增强档未实现；L2 模板**仅 iOS 生效** |
| Web / miniApp 短路返回 UNSUPPORTED | ✅ |

### H. 工程与平台约束

| 能力 | 现状 |
|---|---|
| iOS 16.1+ / 灵动岛机型（iPhone 14 Pro 及之后） | ✅ 可用；HIG 机型约束由系统决定 |
| Widget Extension 独立 target + 独立签名（与主 App 同 Team） | ✅ |
| `Info.plist`：`NSSupportsLiveActivities` + URL Scheme | ✅ |
| 主 App / Widget 共享数据模型（双 target） | ✅ `KuiklyLiveStatusAttributes.swift` |
| Widget 独立沙盒、不能联网/定位 | ➖ 系统约束，我们未依赖 |
| Widget 编译期静态 UI、不能运行时下发 View | ➖ 系统约束，L2 模板即此约束下的产物 |
| 构建：`IPHONEOS_DEPLOYMENT_TARGET=15.2`、禁用 `CODE_SIGNING_ALLOWED=NO` | ✅ 已记录 |
| APNs Live Activity 推送证书 / 服务端 | ❌ 依赖 D 组远程推送 |

---

## 3. 现状总览

| 分组 | 已实现 | 部分/待验证 | 未实现 |
|---|---|---|---|
| A 展示区与位置 | 紧凑式、极简式、扩展式、锁屏、非灵动岛降级 | 多活动并存、StandBy / Mac / Watch / CarPlay 位置 | — |
| B 布局与视觉 | 四区域、tint/keyline、三套内容模板 | 动画、深色/Always On、4KB 校验 | 敏感信息遮蔽 |
| C 交互 | 点击跳转（冷/热启动）、pageData、用户清除 | 事件 payload 不带 actionId | 分区点击、**App Intents 系统按钮** |
| D 更新 | 本地更新、系统自驱倒计时 | — | **远程推送更新**、staleDate、节流、4KB |
| E 生命周期 | request/update/end、dismissalPolicy、状态回调、持久化对账 | 8h 上限对齐 | 多活动管理、优先级 |
| F 权限 | areActivitiesEnabled、UNSUPPORTED 门限 | ENHANCED 预留 | 频繁更新权限 |
| G 框架 | 5 API、状态机、错误码、事件、埋点、L2 模板 | 跨端一致性 | — |
| H 工程 | Widget target、签名、共享模型、Info.plist | — | 推送证书/服务端 |

**一句话**：系统四种展示区的**代码入口都已提供**，框架的生命周期/状态机/事件/跳转/对账齐备；**真正的空白集中在「远程推送更新」「App Intents 系统按钮」「多活动管理/优先级」「跨设备位置适配」** 四块，以及若干系统硬限制的对齐（4KB、8h、stale、节流）。

---

## 4. 本期明确不做（需多方确认是否纳入）

| 编号 | 能力 | 不做的理由 | 若纳入的代价 |
|---|---|---|---|
| N1 | 远程推送更新（App 被杀后继续更新） | 一期定位为前台活动；需要 APNs 证书 + 服务端 | 服务端改造 + token 管理 + 三端推送基建 |
| N2 | App Intents 系统按钮 / Toggle | 用户本轮明确「交互可以等一等」 | Widget 加 Intent 定义 + 主 App 响应 + 事件 payload 扩展 `actionId` |
| N3 | 分区点击（Link） | 当前只需整卡片跳一个页面 | 每个区域配 deeplink，页面路由扩展 |
| N4 | 多活动并存 / 优先级 | Demo 主动限制同 type 1 个 | 框架放开 id 管理 + 系统 Minimal 形态实测 |
| N5 | StandBy / Mac / Watch / CarPlay 适配 | 需真机/多设备验证 | 多设备测试环境 |
| N6 | 三端形态一致性 | 用户本轮明确「iOS 率先，暂不考虑三端一致」 | 鸿蒙实况窗（权益审批）、Android Live Updates（compileSdk 36 工具链升级） |
| N7 | L2 模板改名 | 命名问题，非能力 | 小改动，但需同步 Core/Widget/Demo/文档 |

---

## 5. 拿去问多方的问题清单

1. **范围**：本期"灵动岛能力全部"是指 Apple HIG 要求的**四种展示区**（紧凑/极简/扩展/锁屏）都支持，还是也包含跨设备位置（StandBy / Mac / Watch / CarPlay）？
2. **交互**：是否需要系统按钮（App Intents）？如果需要，按钮动作是否要回传到 Kuikly 业务侧（`actionId`）？
3. **更新**：App 被杀后是否必须继续更新（= 必须上 APNs 远程推送）？还是"系统自驱倒计时 + 回来后对账"就够？
4. **多活动**：是否允许同一业务同时存在多条活动？多条时框架要不要暴露优先级？
5. **系统硬限制**：4KB 数据上限、8h 活跃上限、stale 标记、频繁更新节流，是否要框架统一兜底，还是交给业务自觉遵守？
6. **视觉**：深色模式 / Always On / 动画是否要达到 HIG 建议的细节标准？
7. **隐私**：锁屏可见字段是否需要在框架层做遮蔽/白名单？
8. **命名**：L2 模板 `compact` 与系统「紧凑式」撞名，是否改名？
9. **跨端**：L2 模板是长期只做 iOS，还是后续要对齐鸿蒙/Android？
10. **验收**：以"四种展示区截图 + 全链路埋点日志"作为完成标准是否足够？

---

## 6. 术语表

| 术语 | 含义 |
|---|---|
| Live Activity（实时活动） | iOS 16.1+ 由 ActivityKit 管理、WidgetKit 渲染的进行中任务卡片 |
| 展示区 / Presentation | Apple HIG 的分类：紧凑式、极简式、扩展式、锁屏 |
| Compact / Minimal / Expanded | 灵动岛三种形态；分别对应单活动、多活动折叠、长按展开 |
| `ActivityAttributes` | 创建后不可变的固定属性（我们的 activityId / deepLink） |
| `ContentState` | 每次 update 下发的动态状态（我们的 status / 倒计时 / 模板 ID） |
| `dismissalPolicy` | 结束后锁屏卡片的保留策略（immediate / after(date)） |
| App Intents | iOS 17+ 让锁屏/灵动岛上的按钮不打开 App 直接执行动作 |
| L2 业务模板 | 我们自定义的 `presentationStyle`（compact/progress/twoLine），**不是**系统形态 |

## 7. 参考

- Apple HIG《实时活动》（中文）：https://developer.apple.com/cn/design/human-interface-guidelines/live-activities/
- Apple 支持《在 iPhone 上的灵动岛中查看实时活动》：https://support.apple.com/guide/iphone/view-live-activities-in-the-dynamic-island-iph28f50d10d/ios
- 本仓库实现：`iosApp/LiveStatusWidget/KuiklyLiveStatusWidget.swift`、`iosApp/LiveStatusShared/KuiklyLiveStatusAttributes.swift`、`iosApp/iosApp/KuiklyRenderExpand/Handlers/KuiklyLiveStatusHandler.swift`、`core-render-ios/Extension/Modules/KRLiveStatusModule.m`、`core/src/commonMain/kotlin/com/tencent/kuikly/core/module/LiveStatusModule.kt`
- 测试手册（已另行交付）：`ios-demo-test-guide.md`
