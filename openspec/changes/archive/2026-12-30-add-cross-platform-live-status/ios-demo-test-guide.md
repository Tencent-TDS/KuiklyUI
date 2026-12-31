# iOS 灵动岛 Demo 全能力测试手册

> 目标：把 iOS 侧本期实时活动（Live Activity / 灵动岛）能力**全部测完**。
> 判定：每个用例同时用「页面 PASS/FAIL」和「埋点日志」双重证据；截图用于视觉与形态。
> 反馈：按第 7 节回传截图 + 日志，我来定位问题。
> 关系：`test-plan.md` 是三端通用用例表；本文是 **iOS 专项执行版**，补齐了形态模板 T01–T03 和 Widget Extension 渲染埋点。

---

## 0. 完成的定义

- 第 4 节矩阵 **A–H 共 8 组所有行**都有结论（通过 / 不通过 / 不适用并写明原因）
- 每个用例都能给出对应的日志片段
- 三档形态各有 **锁屏卡片 + 灵动岛展开态** 截图
- 全程无 `[K-skip]`、无 `FAIL`、无 `style` 链路不一致
- 第 5 节五个阶段按顺序跑完，没有跳过第 1 步的埋点自检

---

## 1. 环境与进入页面

| 项 | 说明 |
|---|---|
| 设备 | iPhone 16 Pro 模拟器（iOS 26，UDID `956C4C05-2C46-4AB2-A651-89BABCC71800`），有灵动岛 |
| 构建 | 已安装含全链路埋点的 Debug 构建（主 App + `LiveStatusWidget.appex`） |
| 系统开关 | 设置 → iosApp → 实时活动：开启（C02 会临时关闭再恢复） |
| 锁屏 | 模拟器菜单 `Device → Lock`（Cmd+L） |
| 日志 | 两个采集通道已在后台运行，见第 2 节 |

### 进入 Demo 页

1. **当前屏幕上有个系统确认框「在 "iosApp" 中打开?」→ 点「打开」**。这是 iOS 26 首次打开自定义 URL scheme 的确认，点过一次后不再弹。
2. 若已取消：首页输入框输入 `LiveStatusDemo` → 点「跳转」。
3. 命令行：`xcrun simctl openurl booted 'kuikly://liveStatus?pageName=LiveStatusDemo'`

### 如需重装

```bash
cd iosApp
xcodebuild -workspace iosApp.xcworkspace -scheme iosApp -configuration Debug \
  -destination 'platform=iOS Simulator,id=956C4C05-2C46-4AB2-A651-89BABCC71800' \
  build IPHONEOS_DEPLOYMENT_TARGET=15.2
xcrun simctl install booted \
  ~/Library/Developer/Xcode/DerivedData/iosApp-fudiwujbqtrvbcdfseifqomxzztx/Build/Products/Debug-iphonesimulator/iosApp.app
```

- **不要加 `CODE_SIGNING_ALLOWED=NO`**：iOS 26 会直接 SIGKILL 未签名代码。
- `IPHONEOS_DEPLOYMENT_TARGET=15.2` 是 Pods 历史问题，与本需求无关。
- **重装会终止进行中的系统活动**（Widget Extension 失效），Store 会自动对账为 `DISMISSED`，属预期。测 C20 杀进程恢复时**不要重装**。

---

## 2. 日志采集（两个通道，都要开）

| 通道 | 覆盖 | 文件 |
|---|---|---|
| **A** 主 App stdout | `[Page]` / `[K->N]` / `[N->K]` 等全部主 App 日志（KLog 经 `KRLogModule` → `NSLog`） | `logs/kuikly_live_status_console.log` |
| **B** 系统统一日志 | A 的全部 **+ Widget Extension 的 `[Widget]` 埋点** | `logs/kuikly_live_status_stream.log` |

Widget Extension 是独立进程，stdout 不进主 App 控制台，**只有通道 B 能看到它**。

```bash
SIM=956C4C05-2C46-4AB2-A651-89BABCC71800
BID=com.tencent.kuiklycore.demo.luoyibu
cd /Users/xubin/KuiklyProjetcts/KuiklyUI-placeholder-fix

# B：统一日志（关键）
xcrun simctl spawn $SIM log stream --level info --style compact \
  --predicate 'eventMessage CONTAINS[c] "KRLiveStatus"' \
  > logs/kuikly_live_status_stream.log 2>&1 &

# A：主 App 控制台
xcrun simctl launch --terminate-running-process --console-pty $SIM $BID \
  > logs/kuikly_live_status_console.log 2>&1 &
```

### 埋点自检（正式开测前必做）

```bash
grep -a "KRLiveStatus" logs/kuikly_live_status_stream.log | tail -5
```

1. 应看到 `[Register] handler=...` —— 说明通道 B 正常。
2. 进入 Demo 页后应看到 `[Page] C01/C22 页面打开`、`[Page] ui mode=EXPANDED style=progress activity=none`。
3. **点一次「C03 开始」后，必须出现 `[Widget] surface=...` 行**。若没有，先反馈给我，不要继续做形态/视觉用例——说明 Widget Extension 未被系统加载或采集通道异常。

> 为什么 `[Widget]` 是硬门槛：主 App 的 `[Adapter] request ok` 只证明调用了 `Activity.request`，不能证明系统侧真的渲染，更不能证明用了哪个模板。Widget 埋点补上的正是这一段黑盒。

---

## 3. 埋点字典

所有日志都含 `KRLiveStatus`，一个过滤条件看全链路。

| 前缀 | 位置 | 关键字段 | 证明什么 / 缺失说明什么 |
|---|---|---|---|
| `[Page] <ID> begin ...` | Demo | caseId、style、活动 id | 用例开始，按 caseId 切日志的锚点 |
| `[Page] <ID> ... PASS/FAIL` | Demo `check()` | code、capability、verdict | 用例自动判定结果 |
| `[Page] ui` | Demo `LaunchedEffect` | mode、style、activity | App 内胶囊当前渲染的形态与折叠态 |
| `[K-skip]` | Core | reason | **出现即为缺陷**：Core 侧短路，没走 Bridge |
| `[K->N] <method> params=` | Core | 完整 JSON，含 `presentationStyle` | 字段是否下发 |
| `[K-error]` | Core | 异常信息 | Bridge 调用异常 |
| `[N-resp]` | Store Module | code、cap | Native 回包 |
| `[N->K] <method> code=` | Core | code、cap | Kotlin 收到回包 |
| `[Adapter] capability=` | Swift Handler | capability、activitiesEnabled | 系统实时活动开关的真实状态 |
| `[N-recv]` | Store Module | id、rev、status、**style** | Native 是否收到形态字段 |
| `[Store]` | Store | 决策、stored、code、**style** | 状态机判定（rev / 终态 / DISMISSED） |
| `[Store->Adapter]` | Store | id、rev、status、**style** | 转交宿主时形态是否还在 |
| `[Adapter] request/update/end ok` | Swift Handler | **style**、policy、systemId | 系统 API 调用结果 |
| `[System] state=` | Swift Handler | state（active/ended/dismissed/stale） | 系统状态回调 |
| `[Reconcile]` | Handler + Store | trigger、changes | 回前台 / 启动时对账 |
| `[N->K event]` | Store | id、status、rev | 事件广播到页面 |
| `[Route]` | iOSApp.swift | pageName、pageData、attempt | 系统入口点击后的路由（含冷启动重试） |
| **`[Widget]`** | **Widget Extension** | **surface、style、rev、status、timer、progress** | **系统实际用哪个模板渲染了哪个 surface** |

`[Widget]` 字段含义：

- `surface`：`lockScreen` / `islandExpanded` / `islandCompact` / `islandMinimal`
- `style`：`compact` / `progress` / `twoLine`（已归一化，未知值回落 `progress`）
- `timer`：`systemTimer`（走 `Text(timerInterval:)` 系统自驱）/ `staticText`（暂停、终态、已过期显示 shortText）
- 同一 surface 下 `rev/style/status` 不变时去重，不会因倒计时重绘刷屏

> **caveat**：`[Widget]` 记录的是「系统为该 surface 构建了哪个模板的视图树」，屏幕上最终显示哪个形态仍以截图为准（例如多活动并存时系统可能选 Minimal）。两者结合才能判定。

### 「全链路」缩写

下文用例里的「全链路」指按时间顺序出现：

```text
[Page] <ID> begin → [K->N] → [N-recv] → [Store] → [Store->Adapter]
  → [Adapter] ... ok → [Widget] surface=... → [N-resp] → [N->K] → [Page] <ID> ... PASS
```

- 成功调用（code=0）：以上都要出现（`[Widget]` 异步，顺序不严格要求）。
- 被拒绝的调用（code≠0）：**停在 `[Store]`**，不应有 `[Store->Adapter]`、`[Adapter]`、`[Widget]`。

---

## 4. 全能力覆盖矩阵

「截图」列：✓ = 需要截图，— = 日志即可。

### A 组：能力查询与权限

| ID | 操作 | 页面预期 | 日志判定 | 截图 |
|---|---|---|---|---|
| A1 / C01 | 进入 Demo 页 | 绿色 `BASELINE`；`系统形态：progress`；胶囊「暂无进行中的活动」 | `[Page] C01 queryCapability -> BASELINE` + `[Adapter] capability=BASELINE activitiesEnabled=true` + `[Page] ui ... style=progress` | ✓ |
| A2 / C02 | 设置里关闭「实时活动」→ 回 App 点「C02 查询能力」→ 恢复开关再查一次 | 橙色 `DISABLED_BY_USER` → 恢复为绿色 `BASELINE` | `[Adapter] capability=DISABLED_BY_USER activitiesEnabled=false`，恢复后 `...=BASELINE activitiesEnabled=true` | ✓ |
| A3 / G2 | 保持开关关闭时点「C03 开始」 | code=0（当前设计，见第 8 节），系统不展示 | 全链路但**无** `[Widget]`；回前台后 `[Reconcile]` 把活动标 `DISMISSED` | — |

### B 组：5 个 API 与生命周期

| ID | 操作 | 页面预期 | 日志判定 | 截图 |
|---|---|---|---|---|
| B1 / C03 | 「C03 开始」 | `PASS`，胶囊出现、rev=1、progress 10% | 全链路；`[Widget]` 至少一条 `style=progress timer=systemTimer progress=10%` | ✓ |
| B2 / C04 | 「C04 进度+20%」连续 5 次 | 每次 `PASS`，rev 严格递增，进度条 10→30→50→70→90→100%，≥90% 副标题「即将送达」 | 全链路 ×5；每次 rev 变化 `[Widget]` 重新打点，`progress` 同步递增 | ✓ |
| B3 / C05 | 「C05 暂停」 | 橙点、`PAUSED`、副标题「商家出餐慢，已暂停计时」 | 全链路 `status=PAUSED`；`[Widget] ... timer=staticText` | ✓ |
| B4 / C05 | 「C05 恢复」 | 绿点、`ACTIVE`、倒计时继续 | 全链路 `status=ACTIVE`；`[Widget] ... timer=systemTimer` | ✓ |
| B5 / C16 | 进行中「C16 查询列表」 | 1 条，rev/status/style 与页面一致 | `[Store] list records=N active=1` + `[N->K] list ... snapshots=1` | — |
| B6 / C17 | 结束后「C16 查询列表」 | 0 条 | `[Store] list ... active=0` | — |
| B7 / C10 | 「C10 送达结束」 | `PASS`，胶囊回「暂无」 | 全链路 `end`；`[Adapter] end ok status=COMPLETED policy=after15m` | ✓ |
| B8 / C11 | 新活动 →「C11 取消结束」 | `PASS`，系统展示立即消失 | `[Adapter] end ok status=CANCELLED policy=immediate` | ✓ |
| B9 / C12 | 新活动 →「C12 失败结束」 | `PASS`，系统展示立即消失 | `[Adapter] end ok status=FAILED policy=immediate` | ✓ |

### C 组：错误码与状态机（全部应被拒绝）

| ID | 操作 | 期望 code | 日志判定 | 截图 |
|---|---|---|---|---|
| C06 | 「C06 重复rev」 | 3 | 停在 `[Store]`，`code=3 stale revision` | — |
| C07 | 「C07 未开始update」 | 1 | 停在 `[Store]`，`code=1 activity not started` | — |
| C08 | 「C08 非法start」 | 1 | 停在 `[Store]`，`code=1 invalid snapshot` | — |
| C09 | 「C09 重复start」 | 3 | 停在 `[Store]`，`code=3` | — |
| C13 | 结束后「C13 终态后update」 | 4 | 停在 `[Store]`，`code=4 already terminal` | — |
| C14 | 结束后「C14/15 旧id重建」 | 4 | 停在 `[Store]`，`code=4` | — |
| C15 | 用户划掉（G1）后「C14/15 旧id重建」 | 5 | 停在 `[Store]`，`code=5 activity was dismissed` | — |
| C18 | 「C18 短过期开始」→ 等 60s 以上 → 切后台回前台 →「C16 查询列表」 | 收到 `EXPIRED` 事件，list 0 条 | `[Reconcile] id=... ACTIVE->EXPIRED` + `[N->K event] ... EXPIRED` + `[Adapter] end ok` | ✓ |

### D 组：展示形态模板（本期新增能力）

| ID | 操作 | 页面预期 | 日志判定 | 截图 |
|---|---|---|---|---|
| D1 / T01 | 活动进行中点「T01 紧凑型」 | `PASS`；顶部 `系统形态：compact`；App 内胶囊变扁（无副标题、无进度条） | `[Page] T01 begin` → 全链路每跳 `style=compact` → `[Page] ui ... style=compact` → `[Widget] ... style=compact` → `[Page] T01 ... PASS` | ✓ 锁屏 + 灵动岛 |
| D2 / T02 | 点「T02 进度型」 | 恢复副标题 + 全宽进度条 | 同上，`style=progress` | ✓ 锁屏 + 灵动岛 |
| D3 / T03 | 点「T03 双行型」 | 副标题升为大字第二行 + 右侧短文本，进度条收窄 | 同上，`style=twoLine` | ✓ 锁屏 + 灵动岛 |
| D4 | 结束活动 → 先点「T03 双行型」→ 再「C03 开始」 | 新活动一开始就是双行型 | `[K->N] start params=` 含 `"presentationStyle":"twoLine"`；`[Widget] style=twoLine`（证明 start 路径也生效，不只是 update） | ✓ |
| D5 | 在 D4 的活动上依次点 C04 / C05 | 形态始终保持 twoLine | 每次 update 的 `[N-recv]` / `[Store]` / `[Store->Adapter]` / `[Adapter]` / `[Widget]` **style 全为 twoLine**（证明 `copyWith` 不丢字段） | — |
| D6 | 未知模板 ID 回落 | 由代码保证（`KuiklyLiveStatusStyle.resolve` 回落 `progress`），本期不注入非法值 | 不适用：无 Demo 入口，代码路径已覆盖 | — |

### E 组：系统展示与视觉

| ID | 操作 | App 内胶囊 | 灵动岛 | 锁屏 | 截图 |
|---|---|---|---|---|---|
| E1 / V01 | 无活动 | 黑色胶囊「暂无进行中的活动」 | 无 | 无 | ✓ |
| E2 / V02 | C03 开始 | Expanded：绿点 + 标题 + 绿色 mm:ss 倒计时 + 灰副标题 + 10% 进度条 | Compact：左绿点、右倒计时约 19:59 每秒递减；长按 Expanded：标题 / 倒计时 / 副标题 / 进度条 | 深色卡片：绿点 + 标题 + 倒计时 + 副标题 + 进度条 | ✓ |
| E3 / V03 | 连续进度更新 | 进度条递增，倒计时独立递减 | 进度条原地增长，倒计时不受影响 | 同一卡片原地刷新，不新增 | ✓ |
| E4 | 静置 10 秒观察 | mm:ss 每秒递减 | 系统倒计时每秒递减（与 App 内同源，±1s） | 同灵动岛 | 录屏 |
| E5 / V04 | 暂停 | 橙点、`PAUSED` | 橙点；倒计时停止，改静态 shortText | 同灵动岛 | ✓ |
| E6 / V05 | 恢复 | 绿点、`ACTIVE` | 倒计时按原 endTime 恢复 | 同灵动岛 | ✓ |
| E7 / V07 | 活动进行中，在「时钟」App 再开一个计时器 | 不变 | 两个实时活动并存，本活动可能显示为 Minimal（只有一个点） | 两张卡片 | ✓ |
| E8 / V08 | 送达结束 | 「暂无进行中的活动」 | 立即消失 | 卡片保留最多 15 分钟，内容停在结束前最后快照 | ✓ |
| E9 / V09 | 取消 / 失败结束 | 「暂无进行中的活动」 | 立即消失 | 立即消失 | ✓ |
| E10 / V16 | C18 短过期（无进度） | 不显示进度条 | 不显示进度条 | 不显示进度条 | ✓ |
| E11 | 灵动岛三态：Compact → 长按 Expanded → 轻扫收起 / 多活动 Minimal | — | 三态布局都符合当前模板 | — | ✓ |

### F 组：交互与路由

| ID | 操作 | 页面预期 | 日志判定 | 截图 |
|---|---|---|---|---|
| F1 / C22 | App 在后台时点击灵动岛 / 锁屏卡片 | 新开 Demo 页，顶部蓝字「页面来源：系统入口（from=liveStatus）」，胶囊显示当前活动 | `[Route] open url pageName=LiveStatusDemo ...` + `[Page] C01/C22 页面打开 from=liveStatus` | ✓ |
| F2 / C22 | 杀进程后点击锁屏卡片（冷启动） | App 启动后自动跳到 Demo 页 | `[Route] pushed pageName=... attempt=N`（冷启动重试） + 同上 `from=liveStatus` | ✓ |
| F3 | 检查 pageData 透传 | 页面顶部「系统入口」蓝字，日志区可看到 from 参数 | `[Route] ... pageData=[...]` | — |
| F4 | 命令行直接跳转 | `xcrun simctl openurl booted 'kuikly://liveStatus?pageName=LiveStatusDemo&pageData=%7B%22from%22%3A%22liveStatus%22%7D'` | 同 F1 | — |

### G 组：健壮性、对账与恢复

| ID | 操作 | 页面预期 | 日志判定 | 截图 |
|---|---|---|---|---|
| G1 / C19 | 活动进行中，锁屏左滑卡片 → 清除 → 回 App | 胶囊回「暂无」，日志出现 `event -> ... DISMISSED`，rev+1 | `[System] state id=... state=dismissed` → `[Store] dismissed ... ACTIVE->DISMISSED` → `[N->K event] ... DISMISSED` → `[Page] event ->` | ✓ |
| G2 / C20 | 活动进行中从 App 切换器**上划杀进程**（不要重装）→ 重开 App 进 Demo 页 | list 恢复 1 条且 rev 不变 | `[Store] loaded records=N` + `[Adapter] system activities=[...]` 含该 id + `[Reconcile] done ... changes=0` | ✓ |
| G3 / V14 | 杀进程期间观察锁屏 | 系统展示保留，倒计时继续走（系统自驱） | `[Widget] timer=systemTimer` | 录屏 |
| G4 | 任意时刻按 Home 退后台再回前台 | 状态不变 | `[Reconcile] trigger=foreground`；后台期间过期 / 被划掉的活动被正确标记 | — |
| G5 | 全程观察 `[Adapter] system activities=` | 同一 `activityId` 只对应一个系统活动 | 数组中该 id 只出现一次，开始新活动时旧记录已被清理 | — |
| G6 / C20 补充 | 恢复后点「C04 进度+20%」 | code=0，系统展示原地更新而非新建 | `[Adapter] update ok`（不是 `request ok`） | — |

### H 组：App 内胶囊

| ID | 操作 | 页面预期 | 日志判定 | 截图 |
|---|---|---|---|---|
| H1 / V06 | 连续点击 App 内胶囊 | Expanded → Minimal（36dp 黑圆 + 状态点）→ Compact（点 + 标题 + 倒计时）→ Expanded | 每次一条 `[Page] ui mode=...` | ✓ |
| H2 / V10 | 执行 C06–C09、C13–C15 被拒绝的调用 | 胶囊内容无变化 | 只有 `[Page] ... PASS` 与停在 `[Store]` 的日志，无 `[Adapter]` / `[Widget]` | — |
| H3 | 任意时刻对比 | 顶部「系统形态」与胶囊底部 `rev · status · style` 一致 | `[Page] ui ... style=` 与 `[Widget] ... style=` 相同 | ✓ |
| H4 | 静置观察 App 内倒计时 | mm:ss 每秒递减，不因连点 C04 卡住 | 无需日志 | 录屏 |

---

## 5. 推荐执行顺序（一次连贯跑完）

### 阶段 0：埋点自检
按第 2 节执行三步自检。**若 `[Widget]` 不出现，先反馈，不要往下做。**

### 阶段 1：能力 + 主流程 + 错误码
`A1 → B1 → B2 → B3 → B4 → B5 → C06/C07/C08/C09 → B7 → B6 → C13/C14`
结束后应无进行中活动，Store 有多条终态记录。

### 阶段 2：形态模板（本期重点）
`B1（重新开始）→ D1 → D2 → D3 → B7（结束）→ D4 → D5`
每个 T 用例都要同时留截图与日志；D5 重点核对每跳 `style` 不丢。

### 阶段 3：系统展示 / 视觉 / 交互
`E1 → E2 → E3 → E4 → E5 → E6 → E7 → E8/E9 → E10 → E11 → F1 → F2 → F3 → F4`
锁屏相关用例请用 `Device → Lock`；F2 冷启动前先杀进程。

### 阶段 4：健壮性与恢复
`B1（重新开始）→ G1 → C15 → G2 → G3 → G4 → G6 → C18 → A2 → A3`

### 阶段 5：App 内胶囊收尾
`H1 → H2 → H3 → H4`

---

## 6. 判定规则速查

| 现象 | 判定 |
|---|---|
| 出现 `[K-skip]` | **缺陷**：B1 门限回归，Core 侧短路 |
| 成功调用缺 `[N-recv]` 或 `[Store]` | **缺陷**：Bridge / Module 注册异常 |
| 成功调用缺 `[Adapter] ... ok` | **缺陷**：宿主 Adapter 未注册或未执行 |
| 成功调用缺 `[Widget]` | **缺陷/环境问题**：Widget Extension 未加载、签名不一致或采集通道错误 |
| 被拒绝的调用出现 `[Adapter]` 或 `[Widget]` | **缺陷**：Store 拦截规则失效 |
| 全链路中任一跳 `style` 与 `[Page] ui` 不一致 | **缺陷**：形态字段透传丢失 |
| `[Widget] style=progress` 但按钮是 T01/T03 | **缺陷**：Widget 未消费模板或回落逻辑误触发 |
| `timer=staticText` 出现在 ACTIVE 且未过期时 | **缺陷**：倒计时分支判定错误 |
| `[Reconcile] done ... changes>0` 且状态变 `DISMISSED` | **预期**：重装 / 系统展示消失后的对账 |
| `PASS` 但截图与预期不符 | **视觉缺陷**：以截图为准，日志只证明链路 |

---

## 7. 反馈格式

### 每轮回传

| 用例 ID | 结果（通过/不通过/部分/不适用） | 页面判定 | 关键日志片段 | 截图 | 备注 |
|---|---|---|---|---|---|

### 截图命名

`<用例ID>_<surface>.png`，例如 `D1_lockScreen.png`、`D1_islandExpanded.png`、`E2_lockScreen.png`。
动态效果（倒计时、原地刷新、形态切换）请附**录屏**或连续 2 张间隔 3 秒的截图。

### 日志片段截取

按 caseId 切片（把 `D1` 换成你的用例 ID）：

```bash
cd /Users/xubin/KuiklyProjetcts/KuiklyUI-placeholder-fix
grep -a -E "\[Page\] D1|style=|\[Widget\]" logs/kuikly_live_status_stream.log | tail -60
```

或直接回传完整过滤结果：

```bash
grep -a "KRLiveStatus" logs/kuikly_live_status_stream.log > /tmp/live_status_feedback.log
grep -a "KRLiveStatus" logs/kuikly_live_status_console.log >> /tmp/live_status_feedback.log
```

把 `/tmp/live_status_feedback.log` 发我即可，我按 `[Page] <ID> begin` 分段定位。

---

## 8. 已知预期差异（别误判成 bug）

| ID | 现象 | 原因 |
|---|---|---|
| D1（旧编号差异） | App 内倒计时与灵动岛可能差 ±1s | 系统 `Text(timerInterval:)` 自驱 vs Kuikly 每秒刷新，同源 `endTime` |
| D2（旧编号差异） | 暂停不改 `endTime`，恢复后倒计时跳到真实剩余时间 | Demo 设计 |
| D4（旧编号差异） | `COMPLETED` 后锁屏卡片保留最多 15 分钟，内容停在最后快照 | `ActivityUIDismissalPolicy.after(15min)` |
| G2（旧编号差异） | 关闭系统开关后 `start` 仍返回 code=0，系统不展示 | 语义待产品确认；下次对账标 `DISMISSED` |
| V07 | 多活动并存时灵动岛显示 Minimal（只有一个点） | 系统布局策略 |
| 重装 | 重装会把进行中活动标为 `DISMISSED` | Widget Extension 随包替换失效，框架对账正确兜底 |
| `[Widget]` caveat | 某 surface 打了日志但屏幕没显示该形态 | 埋点记录「系统构建了该视图树」，最终显示由系统布局决定，以截图为准 |

---

## 9. 覆盖勾选

| 组 | 内容 | 用例数 | 完成 |
|---|---|---|---|
| A | 能力查询与权限 | 3 | ☐ |
| B | 5 个 API 与生命周期 | 9 | ☐ |
| C | 错误码与状态机 | 8 | ☐ |
| D | 展示形态模板 | 5 测 + 1 代码保证 | ☐ |
| E | 系统展示与视觉 | 11 | ☐ |
| F | 交互与路由 | 4 | ☐ |
| G | 健壮性、对账与恢复 | 6 | ☐ |
| H | App 内胶囊 | 4 | ☐ |

全部勾选且无未解释的 `FAIL` / `[K-skip]`，即视为 iOS 本期灵动岛能力测试完成。
