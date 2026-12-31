# 实时活动一期手动测试方案（iOS / 鸿蒙 / Android）

- 范围：iOS（ActivityKit + Widget Extension）、鸿蒙（Notification Kit 基线档）、Android（NotificationManager 基线档）。鸿蒙实况窗增强档（tasks 7.4）、Android Live Updates 增强档（tasks 9.11）不在本轮。
- 测试页：`LiveStatusDemo`，源码 `demo/src/commonMain/kotlin/com/tencent/kuikly/demo/pages/compose/LiveStatusDemoPage.kt`。
- Demo 按钮上的编号（C02、C03…）与本文用例 ID 一一对应。每次调用后，页面日志区自动给出 `PASS`（绿色）或 `FAIL(期望 code=x)`（红色）。
- **自动巡检（推荐先跑）**：打开页面时带 `auto=1`，自动执行 C01–C17 共 18 项通道用例并输出 `=== AUTO 自动巡检结束：PASS=x FAIL=y ===`。三端通用：
  - iOS 模拟器：`xcrun simctl openurl booted 'kuikly://liveStatus?pageName=LiveStatusDemo&pageData=%7B%22auto%22%3A%221%22%7D'`
  - 鸿蒙：`hdc shell aa start -a EntryAbility -b com.tencent.kuiklyohosdemo --ps pageName LiveStatusDemo --ps pageDataJson '{"auto":"1"}'`
  - Android：`adb shell am start -n com.tencent.kuikly.android.demo/.KuiklyRenderActivity --es pageName LiveStatusDemo --es pageData '{"auto":"1"}'`
- 文中路径均相对仓库根目录。

## 0.0 三端能力对齐

| 维度 | iOS（ActivityKit） | 鸿蒙（通知基线） | Android（通知基线） |
|---|---|---|---|
| 状态模型 / revision / 终态 / 恢复 | 框架 Store | 框架 Store | 框架 Store（完全一致） |
| App 内胶囊 UI | Kuikly | Kuikly | Kuikly（完全一致） |
| 系统展示 | 锁屏卡片 + 灵动岛三态 | 通知中心常驻 + 锁屏 | 通知栏常驻 + 锁屏 |
| 进度刷新 | 原地更新 | 原地更新 | 原地更新（`setOnlyAlertOnce`） |
| 系统驱动倒计时 | ✅ `Text(timerInterval:)` | ❌ | ❌ |
| 状态栏胶囊 / chip | ✅ 灵动岛 | ❌（需实况窗） | ❌（需 Live Updates，API 36） |
| 点击跳转 + 参数透传 | URL Scheme | WantAgent | PendingIntent |
| 划掉感知 | `activityStateUpdates` | `removalWantAgent` | `deleteIntent` |
| 杀进程后展示保留 | ✅ | ✅ | **❌ `am force-stop` 会清除应用全部通知**（实测 3→0），框架对账将 ACTIVE 记录标为 `DISMISSED`；这是 Android 平台行为，非框架缺陷 |
| 杀进程后继续更新 | ❌ 需推送 | ❌ 需 Push Kit | ❌ 需厂商推送 |
| 环境要求 | iOS 16.1+ | API 12 | **compileSdk 34 / AGP 7.4.2，零升级** |

> Android 的 C20 用例需要改用「按 Home 键退到后台再回前台」来验证状态恢复，不能用 `am force-stop`；后者等价于用户强停应用，系统通知必然消失。

自动巡检已在 iOS 模拟器与 Android14 模拟器验证 **PASS=18 FAIL=0**。

## 0. 阻塞项

| ID | 问题 | 修复 | 状态 |
|---|---|---|---|
| B1 | iOS render 层没有把 `feature.live_status` 写入 pageData，Core 侧全部短路 | `core-render-ios/View/KuiklyRenderView.m:514-517` 写入 `feature: { live_status: 1 }` | 已修复 |
| B2 | 鸿蒙通知默认点击即清除，跳转后被对账为 `DISMISSED` | `AppKRLiveStatusAdapter.ets` 设置 `tapDismissed: false` | 已修复 |

## 1. 前置条件

| 项 | iOS | 鸿蒙 | Android |
|---|---|---|---|
| 设备 | iOS 16.1+。灵动岛需 iPhone 14 Pro 及之后机型（模拟器选 iPhone 15/16 Pro 也可看到），其他机型只有锁屏卡片 | 真机，HAP 在 DevEco 中签名 | 真机或模拟器（已用 Android14 AVD 验证） |
| 签名 | 主 App 和 `<主 bundle id>.LiveStatusWidget` 都要签名，且使用同一 Team | DevEco 自动签名（仓库未配置，需 IDE 操作一次） | debug APK 直接安装 |
| 编译 | Xcode 27.1 需加 `IPHONEOS_DEPLOYMENT_TARGET=15.2`（Pods 历史问题，与本需求无关） | `2.0_ohos_demo_build.sh` + `hvigorw assembleHap` | `./gradlew :androidApp:assembleDebug` |
| 系统开关 | 设置 → Demo App → 实时活动：开启 | 首次启动弹出通知授权，选择允许 | Android 13+ 首次启动申请通知权限；或 `adb shell pm grant com.tencent.kuikly.android.demo android.permission.POST_NOTIFICATIONS` |
| 进入页面 | Demo 首页输入 `LiveStatusDemo` | 同左，或 `hdc shell aa start -a EntryAbility -b com.tencent.kuiklyohosdemo --ps pageName LiveStatusDemo` | 同左，或 `adb shell am start -n com.tencent.kuikly.android.demo/.KuiklyRenderActivity --es pageName LiveStatusDemo` |
| 抓日志 | Xcode Console 或"控制台.app"，过滤 `KRLiveStatus` | `hdc hilog \| grep KRLiveStatus` | `adb logcat -d \| grep KRLiveStatus` |

## 2. K↔N 通道日志

所有日志都包含 `KRLiveStatus`，一个过滤条件即可看到全链路。Kotlin 侧日志经 KLog 输出，带 `[KLog][KRLiveStatus]:` 前缀。

| 阶段 | 位置 | 日志样例 |
|---|---|---|
| P 页面操作 | Demo `log()` | `[Page] C03 start order_xxx -> code=0 [BASELINE] PASS` |
| K0 Kotlin 短路 | `LiveStatusModule.invoke` | `[K-skip] start reason=no_feature platform=iOS` |
| K1 Kotlin 发起 | `LiveStatusModule.invoke` | `[K->N] start params={...}` |
| N1 Native 收到 | iOS `KRLiveStatusModule.m` / 鸿蒙 `KRLiveStatusModule.ets` | `[N-recv] start id=order_xxx rev=1` |
| N2 Store 决策 | Store 的 start / update / end / list | `[Store] update id=.. rev=5 stored=5 -> code=3` |
| N3 系统展示 | iOS `KuiklyLiveStatusHandler.swift` / 鸿蒙 `AppKRLiveStatusAdapter.ets` | `[Adapter] request ok` / `update ok` / `end ok policy=after15m` / `publish ok notifId=..` / 失败时带 error |
| N4 状态广播 | Store `broadcast` | `[N->K event] id=.. status=DISMISSED rev=6` |
| N5 系统回调 / 对账 | iOS `activityStateUpdates`、鸿蒙删除事件、reconcile | `[System] state id=.. state=dismissed` / `[Reconcile] trigger=foreground` |
| K2 Kotlin 收到回包 | `invoke` 回调 | `[N->K] start code=0 cap=BASELINE` |
| K3 页面收到事件 | Demo `addNotify` | `[Page] event -> order_xxx DISMISSED rev=6` |

判定规则：

- 成功调用（code=0）：K1、N1、N2、N3、K2 都要出现。iOS 的 N3 在主线程异步执行，顺序不做要求。
- 被拒绝的调用（code≠0）：日志停在 N2，不应出现 N3 和 N4。
- 出现 K0：Core 侧短路，没有走 Bridge。iOS / 鸿蒙上出现 K0 即为缺陷。

## 3. 通道测试用例

建议按表格顺序执行，前置依赖会自然满足。

| ID | 前置 | 操作 | 期望返回 | 期望日志 | 结果 |
|---|---|---|---|---|---|
| C01 | — | 进入页面 | capability=`BASELINE`，list 0 条 | K1 N1 K2 | |
| C03 | — | 「C03 开始」 | code=0 | 全链路 | |
| C04 | C03 | 「C04 进度+20%」连续 5 次 | 每次 code=0，rev 递增 | 全链路 ×5 | |
| C05 | C03 | 「C05 暂停」→「C05 恢复」 | code=0，status 依次为 PAUSED / ACTIVE | 全链路 ×2 | |
| C06 | C03 | 「C06 重复rev」 | code=3 | 停在 N2 | |
| C09 | C03 | 「C09 重复start」 | code=3 | 停在 N2 | |
| C16 | C03 | 「C16 查询列表」 | 1 条，rev / status 与页面一致 | K1 N1 N2 K2 | |
| C20 | C03 | **按 Home 退到后台再回前台**（iOS/鸿蒙可另测杀进程），再点「C04」 | list 返回 1 条且 rev 不变；update code=0，系统里只有一个展示 | N5、全链路 | |
| C22 | C03 | 点击灵动岛 / 锁屏卡片 / 通知（热启动、冷启动各一次） | 打开 LiveStatusDemo，顶部显示「页面来源：系统入口（from=liveStatus）」 | `[Route]`（iOS）、`[Page] C01/C22 页面打开 from=liveStatus` | |
| C10 | C03 | 「C10 送达结束」 | code=0 | 全链路 | |
| C17 | C10 | 「C16 查询列表」 | 0 条 | K1 N1 N2 K2 | |
| C13 | C10 | 「C13 终态后update」 | code=4 | 停在 N2 | |
| C14 | C10 | 「C14/15 旧id重建」 | code=4 | 停在 N2 | |
| C11 | 新活动（C03） | 「C11 取消结束」 | code=0 | 全链路 | |
| C12 | 新活动（C03） | 「C12 失败结束」 | code=0 | 全链路 | |
| C19 | 新活动（C03） | 在系统界面关闭（见 V11），回到 App | 页面日志出现 `event -> .. DISMISSED`，rev+1 | N5 N4 K3 | |
| C15 | C19 | 「C14/15 旧id重建」 | code=5 | 停在 N2 | |
| C07 | — | 「C07 未开始update」 | code=1 | 停在 N2 | |
| C08 | — | 「C08 非法start」 | code=1 | 停在 N2 | |
| C18 | 无进行中活动 | 「C18 短过期开始」，等 60 秒以上；切后台再回前台，然后「C16 查询列表」 | 回前台后收到 `EXPIRED` 事件，系统展示结束；list 0 条 | N5 N3 N4 | |
| C02 | 关闭实时活动（iOS）/ 通知（鸿蒙） | 回到 App，点「C02 查询能力」 | `DISABLED_BY_USER`；恢复开关后再查询为 `BASELINE` | K1 N1 K2 | |
| C21（可选） | **H5 / Web / miniApp**（不含 Android） | 进入页面并点开始 | `UNSUPPORTED` | 只有 K0 | |

## 4. 视觉测试用例

App 内胶囊用 Kuikly 标准组件实现，**三端应完全一致**；系统展示由各端原生实现，Android 列为本轮补充。

| ID | 操作 | App 内胶囊（三端一致） | iOS 灵动岛 | iOS 锁屏 | 鸿蒙通知 | Android 通知 | 结果 |
|---|---|---|---|---|---|---|
| V01 | 进入页面，无活动 | 黑色胶囊"暂无进行中的活动"；能力文字为绿色 `BASELINE` | 无 | 无 | 无（首次启动有通知授权弹窗） | 无（首次启动有通知权限弹窗） | |
| V02 | 开始 | Expanded 卡片：绿点 + "外卖配送中" + 绿色 mm:ss 实时倒计时；灰色副标题"骑手已取餐"；绿色进度条 10%；`rev=1 · ACTIVE` | Compact：左侧绿点，右侧倒计时约 19:59，每秒递减。长按展开：标题、倒计时、副标题和 10% 进度条 | 深色卡片：绿点 + 标题 + 倒计时，灰色副标题，10% 进度条 | 通知中心新增 1 条。支持 downloadTemplate 时显示进度；不支持时显示文本"骑手已取餐  20分钟"（见 D5） | 通知栏（Silent 分组）新增 1 条：标题「外卖配送中」、文本「骑手已取餐 20分钟」、进度条 10%；`flags=0xa`（ONGOING + ONLY_ALERT_ONCE）。**已实测** | |
| V03 | 进度+20% 连续多次 | 进度条递增，倒计时按 endTime 每秒递减；进度 ≥90% 后副标题变为"即将送达" | 进度条原地增长，倒计时不受影响（见 D1） | 同灵动岛 | 同一条通知原地刷新，不新增、不重复提醒 | 同一条通知原地刷新、`android.progress` 递增、不新增不响铃。**已实测**（3 次点击 → progress=50，仍 1 条） | |
| V04 | 暂停 | 状态点变橙，副标题"商家出餐慢，已暂停计时"，显示 `PAUSED` | 橙点；倒计时停止，改为静态 shortText | 同灵动岛 | 文本"商家出餐慢，已暂停计时"，不再追加"（已暂停）" | 文本带"暂停"，进度条停在最后一次值 | |
| V05 | 恢复 | 状态点变绿，副标题"骑手配送中" | 绿点，倒计时恢复，按原 endTime 计算（见 D2） | 同灵动岛 | 文本恢复 | 文本恢复 | |
| V06 | 连续点击 App 内胶囊 | Expanded → Minimal（36dp 黑圆 + 状态点）→ Compact（状态点 + 标题 + shortText）→ Expanded | — | — | — | — | |
| V07 | 活动进行中，在"时钟"App 再启动一个计时器 | — | 两个实时活动并存，本活动可能显示为 Minimal：只有一个状态点 | — | — | — | |
| V08 | 送达结束 | 回到"暂无进行中的活动" | 立即消失 | 卡片最多保留 15 分钟，内容停在最后一次快照（见 D4） | 通知立即消失 | 通知立即 cancel | |
| V09 | 取消结束 / 失败结束 | 回到"暂无进行中的活动" | 立即消失 | 卡片立即消失 | 通知立即消失 | 通知立即 cancel | |
| V10 | 被拒绝的调用（C06–C09、C13–C15） | 只在日志区出现对应 code，其他无变化 | 无变化 | 无变化 | 无变化 | 无变化 | |
| V11 | 用户关闭：iOS 在锁屏左滑卡片并清除；鸿蒙/Android 滑动删除通知 | 回到页面后显示"暂无"，日志出现 `DISMISSED` | 消失（灵动岛上左右轻扫只是临时收起，不算关闭） | 卡片消失 | 通知消失 | 通知消失，页面收到 `DISMISSED`。**已实测** | |
| V12 | 热启动跳转：App 在后台时点击灵动岛 / 锁屏卡片 / 通知 | 新开 LiveStatusDemo，顶部蓝字"页面来源：系统入口"，胶囊显示当前活动 | App 回到前台 | 同灵动岛 | 跳转后通知仍保留 | 跳转后通知仍保留，页面来源变蓝字。**已实测** | |
| V13 | 冷启动跳转：杀进程后点击 | App 启动后自动跳到 LiveStatusDemo | 同 V12 | 同 V12 | 同 V12 | 同 V12（注意 `am force-stop` 会清通知，见 A07） | |
| V14 | 杀进程 | 重进页面后胶囊恢复，rev 不变 | 保持显示，倒计时继续走 | 保持显示 | 通知保持 | **`am force-stop` 下通知被系统清除**，改按 A07 验证 | |
| V15 | 关闭系统开关后点开始 | 能力文字变橙色 `DISABLED_BY_USER`；start 返回 code=0（见 G2） | 无 | 无 | 无 | 无 | |
| V16 | 短过期开始（无进度） | 不显示进度条；过期后回前台，胶囊消失 | 不显示进度条；回前台后消失 | 同灵动岛 | 纯文本通知；回前台后消失 | 纯文本通知；回前台后消失 | |

模拟器上测 C22 / V12：

```bash
xcrun simctl openurl booted 'kuikly://liveStatus?pageName=LiveStatusDemo&pageData=%7B%22from%22%3A%22liveStatus%22%7D'
```

## 5. 已知差异与风险（遇到时先对照这里）

| ID | 类型 | 描述 | 状态 |
|---|---|---|---|
| D1 | Demo 设计 | App 内 shortText 与灵动岛倒计时均按 `endTime` 折算（曾按进度计算，已统一）；iOS 系统倒计时是系统自驱，App 内是 Kuikly 每秒刷新，秒级可能有 ±1s 差异 | 预期 |
| D2 | Demo 设计 | 暂停时不改 endTime，恢复后倒计时会跳到真实剩余时间 | 预期 |
| D3 | 文案 | 鸿蒙暂停文案重复"已暂停" | 已修复：副标题已含"暂停"时不再追加 |
| D4 | 实现选择 | iOS COMPLETED 在锁屏保留 15 分钟，内容停在结束前最后一次快照 | 预期 |
| D5 | 待实测 | 鸿蒙 downloadTemplate 下 shortText 是否显示取决于系统模板 | 待实测 |
| G1 | 缺口 | 鸿蒙能力档位运行中不刷新 | 已修复：回前台时刷新通知权限（只查询不弹窗） |
| G2 | 语义待定 | `DISABLED_BY_USER` 时 start 仍返回 code=0，系统不展示，下次对账标为 `DISMISSED` | 待产品确认 |
| G3 | 缺口 | iOS 只在启动时对账 | 已修复：回前台时刷新系统活动并对账 |
| G4 | 平台限制 | 鸿蒙 SDK 标注 `isOngoing` 当前不支持，通知总能被用户划掉 | 平台限制 |
| G5 | 本期预期 | 鸿蒙没有实况窗权益，因此没有状态栏胶囊和系统驱动倒计时 | tasks 7.4 |

## 6. 结果回传格式

| 用例 ID | 平台 | 结果（通过 / 不通过 / 部分） | 现象 | 截图 / 录屏 | 日志片段 |
|---|---|---|---|---|---|

- iOS：回传过滤 `KRLiveStatus` 后的完整控制台输出。
- 鸿蒙：回传 `hdc hilog | grep KRLiveStatus` 的输出。
- Android：回传 `adb logcat -d | grep KRLiveStatus` 的输出。
- 视觉问题请附截图；倒计时、原地刷新这类动态效果请附录屏。
