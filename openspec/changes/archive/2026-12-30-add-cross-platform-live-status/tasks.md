## 1. M0 Spike（已完成）

- [x] 1.1 确认版本门限机制（结论：`feature.live_status`，不用 `nativeBuild`）
- [x] 1.2 验证 Android compileSdk 36（结论：AGP 7.4.2 不支持，Android 整期搁置）
- [x] 1.3 验证 iOS Widget Extension 工具链（Xcode 27.1、xcodeproj gem 1.28.1、Swift 5 已就绪；实际编译并入 8.x）
- [x] 1.4 确认 HarmonyOS Notification Kit 可用（Live View 权益申请属外部流程）
- [x] 1.5 确定验收场景（订单配送倒计时，每个 type 1 个活动）

## 2. core

- [x] 2.1 新增 `LiveStatusModule`：状态/能力枚举、快照序列化、`queryCapability`/`start`/`update`/`end`/`list`
- [x] 2.2 Web/miniApp 和缺 `feature.live_status` 时返回 `UNSUPPORTED`，不调用 Bridge
- [x] 2.3 新增 `ModuleConst.LIVE_STATUS`，并在 `Pager.initCoreModules` 注册

## 3. core-render-ios

- [x] 3.1 新增 `KRLiveStatusModule.h/.m`：`registerLiveStatusHandler:` 注入、5 个方法分发、未注入返回 `UNSUPPORTED`
- [x] 3.2 实现 Store：revision 去重、终态拦截、`DISMISSED` 禁止重建、`NSUserDefaults` 持久化、过期清理
- [x] 3.3 状态变化通过 `NSNotificationCenter`（`kuikly.liveStatus.changed`）广播
- [x] 3.4 `KuiklyRenderView.m` 下发 `feature: { live_status: 1 }`（B1 已修复）

## 4. core-render-ohos（未随本 PR 交付，后续接入）

- [ ] 4.1 新增 `IKRLiveStatusAdapter.ets`，并在 `KuiklyRenderAdapterManager` 增加 `krLiveStatusAdapter`、`export.ets` 导出
- [ ] 4.2 新增 `KRLiveStatusModule.ets`（含 Store）：revision、终态、`DISMISSED`、`@ohos.data.preferences` 持久化、过期清理
- [ ] 4.3 状态变化通过 `emitter`（`kuikly.liveStatus.changed`）广播
- [ ] 4.4 在 `ModulesRegisterEntry` 注册，`KRNativeRenderController.ets` 下发 `feature.live_status`

## 5. demo（手动测试入口）

- [x] 5.1 新增 `LiveStatusDemoPage`：能力结果、开始/进度+20%/暂停/恢复/结束/重复 revision/查询按钮、事件日志
- [x] 5.2 用标准组件实现 Compact / Expanded / Minimal 三态，由 `list()` 和事件驱动
- [x] 5.3 页面销毁时移除 `kuikly.liveStatus.changed` 订阅

## 6. iosApp 参考 Adapter（Swift）

- [x] 6.1 新增 Widget Extension：`ActivityAttributes`/`ContentState`、锁屏与灵动岛三态布局、`Text(timerInterval:)`
- [x] 6.2 Swift handler：`request`/`update`/`end`、`areActivitiesEnabled`、`activeIds()`，`@available(iOS 16.1, *)` 守卫
- [x] 6.3 监听 `activityStateUpdates` 回传关闭/结束；Widget 提供 `.widgetURL` 与展开态分区 `Link` 模板（宿主 `iOSApp` 不内置 `.onOpenURL`，由业务按 `docs/API/live-status/ios.md` 3.4 可选接入）
- [x] 6.4 配置 `NSSupportsLiveActivities`、URL Scheme，启动时注册 handler 并 reconcile

## 7. ohosApp 参考 Adapter（未随本 PR 交付，后续接入）

- [ ] 7.1 基线 Adapter：`SERVICE_INFORMATION` 常驻通知、`downloadTemplate` 进度模板、固定通知 id、`isNotificationEnabled`
- [ ] 7.2 WantAgent 携带 pageName/pageData；`EntryAbility` 增加 `onNewWant` 热启动跳转
- [ ] 7.3 启动时注入 Adapter 并 reconcile；`removalWantAgent` 公共事件回传用户关闭；回前台重新对账
- [ ] 7.4 （增强，需权益）接入 Live View Kit，上报 `ENHANCED`

## 8. 编译与手动验证

- [x] 8.1 编译验证：`:core:compileDebugKotlinAndroid`、`:core:compileKotlinJs`、`:demo:compileDebugKotlinAndroid`、iosApp xcodebuild（含 Widget Extension）、`2.0_ohos_demo_build.sh` + `hvigorw assembleHap`
- [x] 8.0 输出手动测试方案 `test-plan.md`（API 覆盖、K↔N 日志约定、通道用例 C01–C21、视觉用例 V01–V16、回传格式）
- [x] 8.1a 修复 B2：鸿蒙通知设置 `tapDismissed: false`，避免点击跳转后被对账为 `DISMISSED`
- [x] 8.1b K↔N 通道日志：Kotlin `[K-skip]/[K->N]/[N->K]`，iOS/鸿蒙 `[N-recv]/[Store]/[Adapter]/[N->K event]/[System]/[Reconcile]`，Demo `[Page]`
- [x] 8.1c Demo 补齐测试入口（C02–C22，按钮带用例编号，自动 PASS/FAIL），并修复 G1/G3/D3
- [x] 8.1d iOS 自动巡检在模拟器验证：C01–C17 共 18 项 PASS=18 FAIL=0
- [x] 8.1e Demo 新增 `auto=1` 自动巡检模式（三端通用，页面日志自动 PASS/FAIL）
- [ ] 8.2 iOS 手动测试：按 test-plan C01–C22、V01–V16 执行并回传
- [ ] 8.3 鸿蒙手动测试：按 test-plan C01–C22、V01–V16 执行并回传
- [ ] 8.4 Android 手动测试：按 test-plan C01–C22、V01–V16 执行并回传
- [ ] 8.5 汇总测试结果与日志，输出一期能力评估

## 9. Android 基线档（未随本 PR 交付，后续接入）

- [ ] 9.1 `IKRLiveStatusAdapter` 接口 + `KRLiveStatusContract` 契约 + `KRLiveStatusSnapshot`，接入 `KuiklyRenderAdapterManager.krLiveStatusAdapter`
- [ ] 9.2 `KRLiveStatusStore`：revision 去重、终态拦截、DISMISSED 禁止重建、SharedPreferences 持久化、回前台/进程恢复对账、`kuikly.liveStatus.changed` 广播
- [ ] 9.3 `KRLiveStatusModule`：5 个方法分发、K↔N 通道日志、注册到 `KuiklyRenderViewBaseDelegator`
- [ ] 9.4 `KuiklyRenderView.generateWithParams` 下发 `feature.live_status`（Core 侧零改动即可解锁）
- [ ] 9.5 宿主 `KRLiveStatusAdapter`：ongoing 通知 + 进度条 + 点击跳转 + `setAutoCancel(false)` + `deleteIntent` 划掉感知 + `activeIds()` 对账
- [ ] 9.6 宿主 `KRLiveStatusDismissReceiver`、`KRApplication` 注入/恢复、`KuiklyRenderActivity` 权限申请与 `onNewIntent`、Manifest 权限与 Receiver
- [ ] 9.7 全量编译 `:androidApp:assembleDebug` 通过；Android14 模拟器自动巡检 PASS=18 FAIL=0
- [ ] 9.8 系统级交互实测（2026-11-05）：通知真实出现在通知栏（`NotificationRecord` 带正确 tag/channel/标题/进度）、进度原地刷新只保留 1 条通知且 progress 与点击次数一致、划掉通知触发 `[System] dismissed` → `DISMISSED` → 页面事件、点击通知跳转并透传 `from=liveStatus`、点击后通知保留不被误判
- [ ] 9.9 修复 C22：`contentIntent` 补 `CLEAR_TOP | SINGLE_TOP`，解决系统只切 task 不投递新 Intent 导致页面来源不更新的问题（修复前后均已实测）
- [ ] 9.10 记录平台差异：`am force-stop` 会清除应用全部通知（实测 3→0），Android 的 C20 用例改用 Home 键退后台回前台验证；已同步到 test-plan / design / 接入文档
- [ ] 9.11 （下一期）Android Live Updates 增强档：需 compileSdk 36 → AGP 8.9.1 + Gradle 8.11.1 + JDK 17，或独立 Gradle 工程隔离
- [x] 9.12 单元测试基础设施：改为 Demo 手动验证，不引入测试依赖

## 10. 文档

- [x] 10.1 新增接入文档 `docs/API/live-status/overview.md` 与 `docs/API/live-status/ios.md`（API、iOS 能力/适配/接入/高阶/注意事项），在 `docs/API/modules/overview.md` 添加入口并注册到 `docs/sidebar/zh.ts`「实时消息（LiveStatus）」分组（Android / HarmonyOS 暂未交付，不随本 PR 提交）
- [x] 10.2 `design.md` 同步 Android 基线档落地事实（去掉未实现的 `setUsesChronometer` 描述、补充零环境升级实现记录、调整 M4 里程碑）
