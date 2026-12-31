/*
 * Tencent is pleased to support the open source community by making KuiklyUI
 * available.
 * Copyright (C) 2026 Tencent. All rights reserved.
 * Licensed under the License of KuiklyUI;
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 * https://github.com/Tencent-TDS/KuiklyUI/blob/main/LICENSE
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.tencent.kuikly.demo.pages.compose

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.tencent.kuikly.compose.ComposeContainer
import com.tencent.kuikly.compose.foundation.background
import com.tencent.kuikly.compose.foundation.clickable
import com.tencent.kuikly.compose.foundation.layout.Arrangement
import com.tencent.kuikly.compose.foundation.layout.Box
import com.tencent.kuikly.compose.foundation.layout.Column
import com.tencent.kuikly.compose.foundation.layout.PaddingValues
import com.tencent.kuikly.compose.foundation.layout.Row
import com.tencent.kuikly.compose.foundation.layout.RowScope
import com.tencent.kuikly.compose.foundation.layout.Spacer
import com.tencent.kuikly.compose.foundation.layout.fillMaxSize
import com.tencent.kuikly.compose.foundation.layout.fillMaxWidth
import com.tencent.kuikly.compose.foundation.layout.height
import com.tencent.kuikly.compose.foundation.layout.padding
import com.tencent.kuikly.compose.foundation.layout.width
import com.tencent.kuikly.compose.foundation.lazy.LazyColumn
import com.tencent.kuikly.compose.foundation.shape.RoundedCornerShape
import com.tencent.kuikly.compose.material3.Button
import com.tencent.kuikly.compose.material3.ButtonDefaults
import com.tencent.kuikly.compose.material3.LinearProgressIndicator
import com.tencent.kuikly.compose.material3.Text
import com.tencent.kuikly.compose.setContent
import com.tencent.kuikly.compose.ui.Alignment
import com.tencent.kuikly.compose.ui.Modifier
import com.tencent.kuikly.compose.ui.graphics.Color
import com.tencent.kuikly.compose.ui.platform.LocalActivity
import com.tencent.kuikly.compose.ui.unit.dp
import com.tencent.kuikly.compose.ui.unit.sp
import com.tencent.kuikly.compose.ui.window.Dialog
import com.tencent.kuikly.core.annotations.Page
import com.tencent.kuikly.core.datetime.DateTime
import com.tencent.kuikly.core.log.KLog
import com.tencent.kuikly.core.module.Capability
import com.tencent.kuikly.core.module.LiveStatusAlert
import com.tencent.kuikly.core.module.LiveStatusCapabilityResult
import com.tencent.kuikly.core.module.LiveStatusModule
import com.tencent.kuikly.core.module.LiveStatusResult
import com.tencent.kuikly.core.module.LiveStatusSnapshot
import com.tencent.kuikly.core.module.NotifyModule
import com.tencent.kuikly.core.module.Status
import com.tencent.kuikly.core.nvi.serialization.json.JSONObject
import com.tencent.kuikly.core.pager.IPagerEventObserver
import com.tencent.kuikly.core.pager.Pager
import kotlin.coroutines.resume
import kotlin.coroutines.suspendCoroutine
import kotlinx.coroutines.delay

/**
 * 实时活动（灵动岛 & 锁屏卡片）打车全视图测试页。
 *
 * 纯本地驱动 8 阶段全链路剧本、单步切换、能力配置（紧凑态/主题/隐私脱敏）、异常边界测试与分区点击展示。
 */
@Page("LiveStatusDemo")
internal class LiveStatusDemoPage : ComposeContainer() {

    override fun willInit() {
        super.willInit()
        setContent {
            ComposeNavigationBar("灵动岛 · 叫车全视图测试") {
                LiveStatusDemoContent()
            }
        }
    }
}

private const val DEMO_PAGE = "LiveStatusDemo"
private const val DEMO_SOURCE = "liveStatus"
private const val SHORT_EXPIRE_SECONDS = 60
private const val MAX_LOG_LINES = 14

private const val PHASE_IDLE = "IDLE"
private const val PHASE_DISPATCHING = "DISPATCHING"
private const val PHASE_DRIVER_EN_ROUTE = "DRIVER_EN_ROUTE"
private const val PHASE_DRIVER_APPROACHING = "DRIVER_APPROACHING"
private const val PHASE_DRIVER_ARRIVED = "DRIVER_ARRIVED"
private const val PHASE_IN_TRIP = "IN_TRIP"
private const val PHASE_TRIP_APPROACHING = "TRIP_APPROACHING"
private const val PHASE_AWAITING_PAYMENT = "AWAITING_PAYMENT"
private const val PHASE_COMPLETED = "COMPLETED"
private const val PHASE_CANCELLED = "CANCELLED"
private const val PHASE_OTHER = "OTHER"

private class RidePhaseSpec(
    val key: String,
    val label: String,
    val status: String,
    val progress: Double,
    val tint: String,
    val color: Color,
    val icon: String,
    val prefix: String,
    val distance: String,
    val eta: String,
    val suffix: String,
    val shortText: String,
    val countdownSec: Int,
    val tip: String,
    val alertTitle: String? = null,
    val alertBody: String? = null
)

private val RIDE_PHASES = listOf(
    RidePhaseSpec(
        key = PHASE_DISPATCHING, label = "呼叫派单中", status = Status.ACTIVE, progress = 0.05,
        tint = "#8E8E93", color = Color(0xFF8E8E93), icon = "antenna.radiowaves.left.and.right",
        prefix = "正在呼叫", distance = "附近3辆", eta = "派单中", suffix = "", shortText = "派单中",
        countdownSec = 0, tip = "正在为您匹配附近快车，预计15秒内接单"
    ),
    RidePhaseSpec(
        key = PHASE_DRIVER_EN_ROUTE, label = "已接单·赶来中", status = Status.ACTIVE, progress = 0.25,
        tint = "#FF7A00", color = Color(0xFFFF7A00), icon = "car.fill",
        prefix = "距上车点", distance = "1.2公里", eta = "4分钟", suffix = "到达", shortText = "4分钟",
        countdownSec = 240, tip = "司机正在赶来，请留意车牌"
    ),
    RidePhaseSpec(
        key = PHASE_DRIVER_APPROACHING, label = "即将到达", status = Status.ACTIVE, progress = 0.42,
        tint = "#FF9500", color = Color(0xFFFF9500), icon = "car.fill",
        prefix = "距上车点", distance = "220米", eta = "1分钟", suffix = "到达", shortText = "1分钟",
        countdownSec = 60, tip = "司机即将到达上车点，请提前下楼",
        alertTitle = "司机即将到达", alertBody = "约1分钟后到达上车点，请准备上车"
    ),
    RidePhaseSpec(
        key = PHASE_DRIVER_ARRIVED, label = "司机已到达", status = Status.ACTIVE, progress = 0.50,
        tint = "#FF3B30", color = Color(0xFFFF3B30), icon = "mappin.and.ellipse",
        prefix = "已到达", distance = "0米", eta = "等3分", suffix = "", shortText = "已到达",
        countdownSec = 180, tip = "司机已到达上车点，免费等待倒计时 03:00",
        alertTitle = "司机已到达上车点", alertBody = "车辆已在路边等候，请核对车牌后上车"
    ),
    RidePhaseSpec(
        key = PHASE_IN_TRIP, label = "行程中", status = Status.ACTIVE, progress = 0.68,
        tint = "#007AFF", color = Color(0xFF007AFF), icon = "location.fill",
        prefix = "距终点", distance = "4.6公里", eta = "11分钟", suffix = "到达", shortText = "11分钟",
        countdownSec = 660, tip = "前往腾讯滨海大厦，当前路况畅通"
    ),
    RidePhaseSpec(
        key = PHASE_TRIP_APPROACHING, label = "即将到达终点", status = Status.ACTIVE, progress = 0.90,
        tint = "#34C759", color = Color(0xFF34C759), icon = "flag.checkered",
        prefix = "距终点", distance = "350米", eta = "1分钟", suffix = "到达", shortText = "1分钟",
        countdownSec = 60, tip = "即将到达目的地，请留意随身物品",
        alertTitle = "即将到达终点", alertBody = "距目的地约350米，下车请带好随身物品"
    ),
    RidePhaseSpec(
        key = PHASE_AWAITING_PAYMENT, label = "待支付", status = Status.ACTIVE, progress = 1.0,
        tint = "#5856D6", color = Color(0xFF5856D6), icon = "creditcard.fill",
        prefix = "行程结束", distance = "应付", eta = "¥26.80", suffix = "", shortText = "待支付",
        countdownSec = 0, tip = "已到达目的地，请完成订单支付"
    ),
    RidePhaseSpec(
        key = PHASE_COMPLETED, label = "已完成", status = Status.COMPLETED, progress = 1.0,
        tint = "#248A3D", color = Color(0xFF248A3D), icon = "checkmark.circle.fill",
        prefix = "已完成", distance = "实付", eta = "¥26.80", suffix = "", shortText = "已完成",
        countdownSec = 0, tip = "感谢乘坐阳光出行，期待再次为您服务"
    ),
    RidePhaseSpec(
        key = PHASE_CANCELLED, label = "已取消", status = Status.CANCELLED, progress = 0.0,
        tint = "#8E8E93", color = Color(0xFF8E8E93), icon = "xmark.circle.fill",
        prefix = "订单已取消", distance = "", eta = "", suffix = "", shortText = "已取消",
        countdownSec = 0, tip = "本次行程已取消，未产生取消费用"
    )
)

private val PHASE_SPEC_MAP = RIDE_PHASES.associateBy { it.key }

private class DriverProfile(val name: String, val plate: String, val carModel: String, val carColor: String)
private class EndedActivity(val activityId: String, val revision: Long, val status: String)
private class AlertNotice(val title: String, val detail: String, val isWarning: Boolean = true)

private val DRIVER_A = DriverProfile("张师傅", "粤B·D12345", "SUV", "白色")
private val DRIVER_B = DriverProfile("李师傅", "粤B·F88990", "轿车", "黑色")

@Composable
private fun LiveStatusDemoContent() {
    val pager = LocalActivity.current.getPager() as Pager
    val liveStatus = remember { pager.acquireModule<LiveStatusModule>(LiveStatusModule.MODULE_NAME) }
    val notify = remember { pager.acquireModule<NotifyModule>(NotifyModule.MODULE_NAME) }
    val pageSource = remember { pager.pageData.params.optString("from", "") }
    val entryZone = remember { pager.pageData.params.optString("zone", "") }
    val entryOrderId = remember { pager.pageData.params.optString("orderId", "") }

    var capability by remember { mutableStateOf(Capability.UNSUPPORTED) }
    var current by remember { mutableStateOf<LiveStatusSnapshot?>(null) }
    var lastEnded by remember { mutableStateOf<EndedActivity?>(null) }
    var driver by remember { mutableStateOf(DRIVER_A) }
    var compactModeState by remember { mutableStateOf("timer") }
    var themeModeState by remember { mutableStateOf("light") }
    var privacyState by remember { mutableStateOf(false) }
    var latestRev by remember { mutableStateOf(0L) }
    var scriptRunning by remember { mutableStateOf(false) }
    var showAdvanced by remember { mutableStateOf(false) }
    var alertNotice by remember { mutableStateOf<AlertNotice?>(null) }
    var lastPushToken by remember { mutableStateOf("") }
    var lastError by remember { mutableStateOf("") }
    var eventLogs by remember { mutableStateOf<List<String>>(emptyList()) }
    var entryZoneHandled by remember { mutableStateOf(false) }

    fun appendLog(line: String) {
        KLog.i(LiveStatusModule.LOG_TAG, "[Page] $line")
        eventLogs = (listOf(line) + eventLogs).take(MAX_LOG_LINES)
    }

    fun nextRevision(base: Long): Long {
        val next = maxOf(latestRev, base) + 1
        latestRev = next
        return next
    }

    fun warn(title: String, detail: String) {
        KLog.e(LiveStatusModule.LOG_TAG, "[DemoWarn] $title - $detail")
        alertNotice = AlertNotice(title = title, detail = detail, isWarning = true)
    }

    fun info(title: String, detail: String) {
        KLog.i(LiveStatusModule.LOG_TAG, "[DemoInfo] $title - $detail")
        alertNotice = AlertNotice(title = title, detail = detail, isWarning = false)
    }

    fun handleEntryZone() {
        if (entryZoneHandled || entryZone.isEmpty()) return
        entryZoneHandled = true
        when (entryZone) {
            "contact" -> info(
                "分区点击：联系司机",
                "订单 ${entryOrderId.ifEmpty { "unknown" }} 触发展开态右侧 Link（zone=contact）。"
            )
            "detail" -> appendLog("分区点击：订单详情 (orderId=${entryOrderId.ifEmpty { "unknown" }})")
        }
    }

    fun check(caseId: String, action: String, result: LiveStatusResult, expected: Int = 0): Boolean {
        capability = result.capability
        val ok = result.code == expected
        val verdict = if (ok) "PASS" else "FAIL(期望 code=$expected)"
        appendLog("$caseId [$action] -> code=${result.code} $verdict ${result.message}".trim())
        if (!ok && expected == 0) {
            warn(
                title = "框架拦截/告警 (code=${result.code})",
                detail = "操作：$caseId ($action)\n系统能力：${result.capability}\n原因：${result.message.ifEmpty { "被原生通道拦截" }}"
            )
        }
        return result.isSuccess
    }

    fun syncFromSnapshot(snapshot: LiveStatusSnapshot?) {
        current = snapshot
        if (snapshot == null) {
            compactModeState = "timer"
            themeModeState = "light"
            privacyState = false
            scriptRunning = false
            latestRev = 0L
            return
        }
        compactModeState = snapshot.dataString("compactMode", "timer")
        themeModeState = snapshot.dataString("theme", "light")
        privacyState = snapshot.dataBool("privacySensitive", false)
        val plate = snapshot.dataString("plateNumber", "")
        if (plate == DRIVER_B.plate) driver = DRIVER_B else if (plate == DRIVER_A.plate) driver = DRIVER_A
        latestRev = maxOf(latestRev, snapshot.revision)
    }

    fun refreshList() {
        liveStatus.list { snapshots ->
            val target = if (entryOrderId.isNotEmpty()) {
                snapshots.firstOrNull { it.activityId == entryOrderId }
            } else {
                snapshots.firstOrNull()
            }
            if (entryOrderId.isNotEmpty() && target == null) {
                appendLog("入口订单未在活跃列表中（已结束或已关闭）: $entryOrderId")
            }
            syncFromSnapshot(target)
        }
    }

    fun startNew(caseId: String, snapshot: LiveStatusSnapshot, onDone: (LiveStatusResult) -> Unit = {}) {
        if (entryOrderId.isNotEmpty() && snapshot.activityId != entryOrderId) {
            appendLog("当前页面绑定订单 $entryOrderId，已阻止创建/切换至其他订单 ${snapshot.activityId}")
            info("订单页已绑定", "当前页面已绑定订单 $entryOrderId，请返回普通演示页创建新的测试订单。")
            return
        }
        liveStatus.start(snapshot) { result ->
            if (check(caseId, "start ${snapshot.activityId}", result, 0)) {
                syncFromSnapshot(snapshot)
            }
            onDone(result)
        }
    }

    fun applyLocalPhase(phaseKey: String, overrideDriver: DriverProfile = driver) {
        val spec = PHASE_SPEC_MAP[phaseKey] ?: return
        val active = current
        if (active == null) {
            if (entryOrderId.isNotEmpty()) {
                appendLog("入口订单 $entryOrderId 已结束或未活跃，已阻止新建测试订单")
                info("订单已结束", "入口订单 $entryOrderId 已结束或已关闭，请返回普通演示页创建新订单。")
                return
            }
            if (spec.status == Status.ACTIVE) {
                val snap = newRidePhaseSnapshot(phaseKey, overrideDriver, compactModeState, themeModeState, privacyState)
                startNew("阶段:${spec.label}", snap)
            }
            return
        }
        val nextRev = nextRevision(active.revision)
        if (Status.isTerminal(spec.status)) {
            liveStatus.end(active.activityId, spec.status, nextRev) { res ->
                if (check("阶段:${spec.label}", "end ${spec.status}", res, 0)) {
                    lastEnded = EndedActivity(active.activityId, nextRev, spec.status)
                    syncFromSnapshot(null)
                }
            }
            return
        }
        val patch = buildRidePhaseData(
            spec = spec,
            driver = overrideDriver,
            startTime = active.dataLong("startTime", DateTime.currentTimestamp()),
            compactMode = compactModeState,
            themeMode = themeModeState,
            privacySensitive = privacyState
        )
        val alert = if (spec.alertTitle != null && spec.alertBody != null) {
            LiveStatusAlert(title = spec.alertTitle, body = "${overrideDriver.plate} · ${spec.alertBody}")
        } else {
            null
        }
        liveStatus.updatePatch(
            activityId = active.activityId,
            revision = nextRev,
            dataPatch = patch,
            status = spec.status,
            staleAt = DateTime.currentTimestamp() + 180_000L,
            relevanceScore = 100.0,
            alert = alert
        ) { res ->
            if (check("阶段:${spec.label}", "phase=$phaseKey", res, 0)) {
                driver = overrideDriver
                current = (current ?: active).copyWithDataPatch(revision = nextRev, status = spec.status, dataPatch = patch)
            }
        }
    }

    LaunchedEffect(Unit) {
        val zoneSuffix = if (entryZone.isNotEmpty()) " zone=$entryZone orderId=$entryOrderId" else ""
        appendLog("页面打开 from=${pageSource.ifEmpty { "manual" }}$zoneSuffix")
        handleEntryZone()
        liveStatus.queryCapability {
            capability = it.capability
            if (it.capability == Capability.UNSUPPORTED || it.capability == Capability.DISABLED_BY_USER) {
                warn("系统实时活动受限", "当前能力状态为 ${it.capability}，请检查 iOS 版本 (>=16.1) 或在系统设置中开启 Live Activities。")
            }
        }
        refreshList()
    }

    // 本地 8 阶段自动剧本
    LaunchedEffect(scriptRunning) {
        if (!scriptRunning) return@LaunchedEffect
        val steps = listOf(
            PHASE_DISPATCHING,
            PHASE_DRIVER_EN_ROUTE,
            PHASE_DRIVER_APPROACHING,
            PHASE_DRIVER_ARRIVED,
            PHASE_IN_TRIP,
            PHASE_TRIP_APPROACHING,
            PHASE_AWAITING_PAYMENT,
            PHASE_COMPLETED
        )
        for (phaseKey in steps) {
            if (!scriptRunning) break
            applyLocalPhase(phaseKey)
            delay(2500)
        }
        scriptRunning = false
    }

    // 兼容 auto=1 无 UI 巡检脚本
    val autoRun = remember { pager.pageData.params.optString("auto", "") == "1" }
    LaunchedEffect(autoRun) {
        if (!autoRun || entryOrderId.isNotEmpty()) return@LaunchedEffect
        suspend fun awaitResult(block: ((LiveStatusResult) -> Unit) -> Unit): LiveStatusResult =
            suspendCoroutine { cont -> block { cont.resume(it) } }
        suspend fun awaitList(block: ((List<LiveStatusSnapshot>) -> Unit) -> Unit): List<LiveStatusSnapshot> =
            suspendCoroutine { cont -> block { cont.resume(it) } }
        suspend fun awaitCapability(block: ((LiveStatusCapabilityResult) -> Unit) -> Unit): LiveStatusCapabilityResult =
            suspendCoroutine { cont -> block { cont.resume(it) } }

        delay(1500)
        val capResult = awaitCapability { liveStatus.queryCapability(it) }
        capability = capResult.capability
        val snap = newRidePhaseSnapshot(PHASE_DRIVER_EN_ROUTE, DRIVER_A, "timer", "light", false)
        awaitResult { liveStatus.start(snap, it) }
        awaitResult { liveStatus.updatePatch(snap.activityId, 2, JSONObject().put("progress", 0.5), callback = it) }
        awaitList { liveStatus.list(it) }
        awaitResult { liveStatus.end(snap.activityId, Status.COMPLETED, 3, it) }
        current = null
        lastEnded = EndedActivity(snap.activityId, 3, Status.COMPLETED)
    }

    DisposableEffect(Unit) {
        val pagerObserver = object : IPagerEventObserver {
            override fun onPagerEvent(pagerEvent: String, eventData: JSONObject) {
                if (pagerEvent == Pager.PAGER_EVENT_DID_APPEAR) {
                    refreshList()
                }
            }
        }
        pager.addPagerEventObserver(pagerObserver)
        val stateRef = notify.addNotify(LiveStatusModule.EVENT_CHANGED) { data ->
            val activityId = data?.optString("activityId", "") ?: ""
            val status = data?.optString("status", "") ?: ""
            val revision = data?.optLong("revision", 0L) ?: 0L
            appendLog("EVENT_CHANGED id=$activityId status=$status rev=$revision")
            val snapshot = current
            if (snapshot != null && snapshot.activityId == activityId && revision >= snapshot.revision) {
                if (Status.isTerminal(status)) {
                    syncFromSnapshot(null)
                } else {
                    current = snapshot.copyWith(revision = revision, status = status)
                }
            }
            val affectsCurrentPage = entryOrderId.isEmpty() || activityId == entryOrderId
            if (Status.isTerminal(status) && affectsCurrentPage) {
                lastEnded = EndedActivity(activityId, revision, status)
            }
        }
        val tokenRef = notify.addNotify(LiveStatusModule.EVENT_PUSH_TOKEN) { data ->
            val activityId = data?.optString("activityId", "") ?: ""
            val pushToken = data?.optString("pushToken", "") ?: ""
            lastPushToken = "$activityId -> len=${pushToken.length}"
            appendLog("EVENT_PUSH_TOKEN id=$activityId len=${pushToken.length}")
        }
        val errorRef = notify.addNotify(LiveStatusModule.EVENT_ERROR) { data ->
            val activityId = data?.optString("activityId", "") ?: ""
            val op = data?.optString("operation", "") ?: ""
            val code = data?.optInt("code", -1) ?: -1
            val msg = data?.optString("message", "") ?: ""
            val rolledBack = data?.optBoolean("rolledBack", false) ?: false
            lastError = "$op code=$code rolledBack=$rolledBack $msg"
            appendLog("EVENT_ERROR id=$activityId $lastError")
            if (rolledBack && current?.activityId == activityId) {
                syncFromSnapshot(null)
            }
        }
        onDispose {
            pager.removePagerEventObserver(pagerObserver)
            notify.removeNotify(LiveStatusModule.EVENT_CHANGED, stateRef)
            notify.removeNotify(LiveStatusModule.EVENT_PUSH_TOKEN, tokenRef)
            notify.removeNotify(LiveStatusModule.EVENT_ERROR, errorRef)
        }
    }

    val snapshot = current
    val hasActive = snapshot != null
    val isPaused = snapshot?.status == Status.PAUSED
    val phase = snapshot?.dataString("phase", PHASE_OTHER) ?: PHASE_IDLE

    LazyColumn(modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 8.dp)) {
        item {
            RideStatusPanel(
                snapshot = snapshot,
                lastEnded = lastEnded,
                phase = phase,
                driver = driver,
                scriptRunning = scriptRunning,
                capability = capability,
                pageSource = pageSource,
                lastError = lastError
            )
            Spacer(Modifier.height(10.dp))
            IslandCapabilityPanel(
                snapshot = snapshot,
                compactMode = compactModeState,
                themeMode = themeModeState,
                privacySensitive = privacyState,
                lastPushToken = lastPushToken,
                enabled = hasActive,
                onToggleCompact = {
                    val active = snapshot ?: return@IslandCapabilityPanel
                    val nextMode = if (compactModeState == "text") "timer" else "text"
                    compactModeState = nextMode
                    val nextRev = nextRevision(active.revision)
                    val patch = JSONObject().put("compactMode", nextMode)
                    liveStatus.updatePatch(active.activityId, nextRev, patch) { res ->
                        if (check("切换紧凑态", "compactMode=$nextMode", res, 0)) {
                            current = (current ?: active).copyWithDataPatch(revision = nextRev, dataPatch = patch)
                        }
                    }
                },
                onToggleTheme = {
                    val active = snapshot ?: return@IslandCapabilityPanel
                    val nextTheme = if (themeModeState == "light") "dark" else "light"
                    themeModeState = nextTheme
                    val nextRev = nextRevision(active.revision)
                    val patch = JSONObject().put("theme", nextTheme)
                    liveStatus.updatePatch(active.activityId, nextRev, patch) { res ->
                        if (check("切换主题", "theme=$nextTheme", res, 0)) {
                            current = (current ?: active).copyWithDataPatch(revision = nextRev, dataPatch = patch)
                        }
                    }
                },
                onTogglePrivacy = {
                    val active = snapshot ?: return@IslandCapabilityPanel
                    val nextPrivacy = !privacyState
                    privacyState = nextPrivacy
                    val nextRev = nextRevision(active.revision)
                    val patch = JSONObject().put("privacySensitive", nextPrivacy)
                    liveStatus.updatePatch(active.activityId, nextRev, patch) { res ->
                        if (check("隐私脱敏", "privacy=$nextPrivacy", res, 0)) {
                            current = (current ?: active).copyWithDataPatch(revision = nextRev, dataPatch = patch)
                        }
                    }
                }
            )
            Spacer(Modifier.height(12.dp))
        }

        // 8 阶段全链路控制
        item {
            SectionTitle("打车 8 阶段全链路控制（本地模式）")
            ActionRow {
                DemoButton(
                    text = if (scriptRunning) "停止自动剧本" else "一键跑8阶段剧本",
                    enabled = hasActive || entryOrderId.isEmpty() || scriptRunning,
                    accent = Color(0xFFFF7A00)
                ) {
                    scriptRunning = !scriptRunning
                }
                DemoButton(
                    text = if (isPaused) "恢复计时" else "暂停计时",
                    enabled = hasActive
                ) {
                    val active = snapshot ?: return@DemoButton
                    val nextStatus = if (isPaused) Status.ACTIVE else Status.PAUSED
                    val nextRev = nextRevision(active.revision)
                    val patch = JSONObject().put("tip", if (isPaused) "已恢复计时" else "订单暂停，计时冻结")
                    liveStatus.updatePatch(active.activityId, nextRev, patch, status = nextStatus) { res ->
                        if (check("暂停/恢复", nextStatus, res, 0)) {
                            current = (current ?: active).copyWithDataPatch(revision = nextRev, status = nextStatus, dataPatch = patch)
                        }
                    }
                }
                DemoButton(
                    text = "全部结束",
                    enabled = hasActive
                ) {
                    scriptRunning = false
                    liveStatus.endAll(Status.CANCELLED) { res ->
                        if (check("全部结束", "endAll", res, 0)) {
                            current?.let { lastEnded = EndedActivity(it.activityId, it.revision + 1, Status.CANCELLED) }
                            syncFromSnapshot(null)
                        }
                    }
                }
            }
            ActionRow {
                DemoButton("1.派单中", accent = if (phase == PHASE_DISPATCHING) PHASE_SPEC_MAP[PHASE_DISPATCHING]?.color else null) {
                    applyLocalPhase(PHASE_DISPATCHING)
                }
                DemoButton("2.赶来中", accent = if (phase == PHASE_DRIVER_EN_ROUTE) PHASE_SPEC_MAP[PHASE_DRIVER_EN_ROUTE]?.color else null) {
                    applyLocalPhase(PHASE_DRIVER_EN_ROUTE)
                }
                DemoButton("3.即将到达", accent = if (phase == PHASE_DRIVER_APPROACHING) PHASE_SPEC_MAP[PHASE_DRIVER_APPROACHING]?.color else null) {
                    applyLocalPhase(PHASE_DRIVER_APPROACHING)
                }
            }
            ActionRow {
                DemoButton("4.已到达", accent = if (phase == PHASE_DRIVER_ARRIVED) PHASE_SPEC_MAP[PHASE_DRIVER_ARRIVED]?.color else null) {
                    applyLocalPhase(PHASE_DRIVER_ARRIVED)
                }
                DemoButton("5.行程中", accent = if (phase == PHASE_IN_TRIP) PHASE_SPEC_MAP[PHASE_IN_TRIP]?.color else null) {
                    applyLocalPhase(PHASE_IN_TRIP)
                }
                DemoButton("6.快到终点", accent = if (phase == PHASE_TRIP_APPROACHING) PHASE_SPEC_MAP[PHASE_TRIP_APPROACHING]?.color else null) {
                    applyLocalPhase(PHASE_TRIP_APPROACHING)
                }
            }
            ActionRow {
                DemoButton("7.待支付", accent = if (phase == PHASE_AWAITING_PAYMENT) PHASE_SPEC_MAP[PHASE_AWAITING_PAYMENT]?.color else null) {
                    applyLocalPhase(PHASE_AWAITING_PAYMENT)
                }
                DemoButton("8.已完成", enabled = hasActive, accent = Color(0xFF248A3D)) {
                    applyLocalPhase(PHASE_COMPLETED)
                }
                DemoButton("取消订单", enabled = hasActive) {
                    applyLocalPhase(PHASE_CANCELLED)
                }
            }
            Spacer(Modifier.height(10.dp))
        }

        // 高级边界与异常测试
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFFF2F3F5), RoundedCornerShape(10.dp))
                    .clickable { showAdvanced = !showAdvanced }
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    if (showAdvanced) "▼ 异常与边界测试（点击收起）" else "▶ 异常与边界测试（点击展开）",
                    fontSize = 13.sp,
                    color = Color(0xFF444444)
                )
            }
            if (showAdvanced) {
                Spacer(Modifier.height(6.dp))
                ActionRow {
                    DemoButton("司机改派", enabled = hasActive) {
                        val nextDriver = if (driver.plate == DRIVER_A.plate) DRIVER_B else DRIVER_A
                        applyLocalPhase(PHASE_DRIVER_EN_ROUTE, overrideDriver = nextDriver)
                    }
                    DemoButton("4KB超限拦截", enabled = hasActive) {
                        val active = snapshot ?: return@DemoButton
                        val nextRev = nextRevision(active.revision)
                        val patch = JSONObject().put("overflowBlob", "X".repeat(4300))
                        liveStatus.updatePatch(active.activityId, nextRev, patch) { res ->
                            check("4KB超限", "payload>4096B", res, LiveStatusModule.CODE_PAYLOAD_TOO_LARGE)
                        }
                    }
                    DemoButton("强提醒更新", enabled = hasActive) {
                        val active = snapshot ?: return@DemoButton
                        val nextRev = nextRevision(active.revision)
                        val alert = LiveStatusAlert(title = "行程强提醒", body = "${driver.plate} 提醒您关注当前行程进度")
                        val patch = JSONObject().put("tip", alert.body)
                        liveStatus.updatePatch(active.activityId, nextRev, patch, alert = alert) { res ->
                            if (check("强提醒更新", "alert", res, 0)) {
                                current = (current ?: active).copyWithDataPatch(revision = nextRev, dataPatch = patch)
                            }
                        }
                    }
                }
                ActionRow {
                    DemoButton("短过期(60s)", enabled = !hasActive) {
                        startNew("短过期", newShortExpireSnapshot())
                    }
                    DemoButton("短陈旧(10s)", enabled = !hasActive) {
                        startNew("短陈旧", newShortStaleSnapshot())
                    }
                    DemoButton("PushToken测试", enabled = !hasActive) {
                        startNew("PushToken测试", newRemotePushSnapshot())
                    }
                }
                ActionRow {
                    DemoButton("重复rev拦截", enabled = hasActive) {
                        val active = snapshot ?: return@DemoButton
                        liveStatus.update(active.copyWith()) {
                            check("重复rev", "update same rev", it, LiveStatusModule.CODE_STALE)
                        }
                    }
                    DemoButton("未开始拦截") {
                        val fake = LiveStatusSnapshot(
                            activityId = "never_started_${DateTime.currentTimestamp()}",
                            revision = 1
                        ).put("title", "未开始的活动")
                        liveStatus.update(fake) {
                            check("未开始", "update unknown id", it, LiveStatusModule.CODE_INVALID)
                        }
                    }
                    DemoButton("终态更新拦截", enabled = lastEnded != null) {
                        val ended = lastEnded ?: return@DemoButton
                        val after = LiveStatusSnapshot(
                            activityId = ended.activityId,
                            revision = ended.revision + 10,
                            status = Status.ACTIVE
                        ).put("title", "终态后更新")
                        liveStatus.update(after) {
                            check("终态更新", "update after ${ended.status}", it, LiveStatusModule.CODE_TERMINAL)
                        }
                    }
                }
                ActionRow {
                    DemoButton("查询列表") { refreshList() }
                    DemoButton("查询能力") {
                        liveStatus.queryCapability {
                            capability = it.capability
                            appendLog("queryCapability -> ${it.capability}")
                        }
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
        }

        // 事件日志面板
        item {
            EventLogPanel(logs = eventLogs, onClear = { eventLogs = emptyList() })
            Spacer(Modifier.height(16.dp))
        }
    }

    alertNotice?.let { notice ->
        Dialog(onDismissRequest = { alertNotice = null }) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp)
                    .background(Color.White, RoundedCornerShape(16.dp))
                    .padding(20.dp)
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        notice.title,
                        fontSize = 16.sp,
                        color = if (notice.isWarning) Color(0xFFD93025) else Color(0xFF15803D)
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(notice.detail, fontSize = 13.sp, color = Color(0xFF333333))
                    Spacer(Modifier.height(16.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        Button(onClick = { alertNotice = null }) {
                            Text("我知道了", fontSize = 13.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RideStatusPanel(
    snapshot: LiveStatusSnapshot?,
    lastEnded: EndedActivity?,
    phase: String,
    driver: DriverProfile,
    scriptRunning: Boolean,
    capability: String,
    pageSource: String,
    lastError: String
) {
    val spec = PHASE_SPEC_MAP[phase]
    val (badgeText, badgeColor) = when {
        snapshot == null && lastEnded?.status == Status.COMPLETED -> "已完成" to Color(0xFF248A3D)
        snapshot == null && lastEnded?.status == Status.CANCELLED -> "已取消" to Color(0xFF8E8E93)
        snapshot == null -> "未打车" to Color(0xFF8E8E93)
        snapshot.status == Status.PAUSED -> "已暂停" to Color(0xFFFF9500)
        spec != null -> spec.label to spec.color
        else -> snapshot.status to Color(0xFF5856D6)
    }
    val progress = snapshot?.dataDouble("progress", spec?.progress ?: 0.0)?.toFloat()?.coerceIn(0f, 1f) ?: 0f

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xFF1C1C1E), RoundedCornerShape(14.dp))
            .padding(14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .background(badgeColor, RoundedCornerShape(6.dp))
                    .padding(horizontal = 8.dp, vertical = 3.dp)
            ) {
                Text(badgeText, fontSize = 12.sp, color = Color.White)
            }
            if (scriptRunning) {
                Spacer(Modifier.width(8.dp))
                Text("8阶段自动中", fontSize = 11.sp, color = Color(0xFFFFD60A))
            }
            Spacer(Modifier.weight(1f))
            Text(
                "能力: $capability",
                fontSize = 11.sp,
                color = if (capability == Capability.BASELINE || capability == Capability.ENHANCED) Color(0xFF34C759) else Color(0xFFFF9500)
            )
        }
        Spacer(Modifier.height(10.dp))
        if (snapshot != null) {
            val plate = snapshot.dataString("plateNumber", driver.plate)
            val title = snapshot.dataString("title", spec?.prefix ?: "进行中")
            val eta = snapshot.dataString("eta", spec?.eta ?: "")
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("$plate · $title", fontSize = 17.sp, color = Color.White)
                Spacer(Modifier.weight(1f))
                Text(eta, fontSize = 17.sp, color = badgeColor)
            }
            Spacer(Modifier.height(6.dp))
            Text(
                snapshot.dataString("tip", spec?.tip ?: "实时活动进行中"),
                fontSize = 12.sp,
                color = Color(0xFFAEAEB2)
            )
            Spacer(Modifier.height(8.dp))
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier.fillMaxWidth(),
                color = badgeColor,
                trackColor = Color(0xFF3A3A3C)
            )
            Spacer(Modifier.height(6.dp))
            Text(
                "ID: ${snapshot.activityId} · rev=${snapshot.revision} · ${snapshot.status}",
                fontSize = 11.sp,
                color = Color(0xFF8E8E93)
            )
        } else {
            Text(
                if (lastEnded != null) "上次行程已结束 (${lastEnded.activityId} · ${lastEnded.status})" else "点击下方 8 阶段按钮或一键运行剧本，预览灵动岛与锁屏卡片",
                fontSize = 13.sp,
                color = Color(0xFFAEAEB2)
            )
        }
        if (pageSource == DEMO_SOURCE) {
            Spacer(Modifier.height(4.dp))
            Text("来源：点击系统灵动岛 / 锁屏卡片深链跳回", fontSize = 11.sp, color = Color(0xFF64D2FF))
        }
        if (lastError.isNotEmpty()) {
            Spacer(Modifier.height(4.dp))
            Text("最近错误: $lastError", fontSize = 11.sp, color = Color(0xFFFF6961))
        }
    }
}

@Composable
private fun IslandCapabilityPanel(
    snapshot: LiveStatusSnapshot?,
    compactMode: String,
    themeMode: String,
    privacySensitive: Boolean,
    lastPushToken: String,
    enabled: Boolean,
    onToggleCompact: () -> Unit,
    onToggleTheme: () -> Unit,
    onTogglePrivacy: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xFFF5F6F8), RoundedCornerShape(14.dp))
            .padding(12.dp)
    ) {
        Text("灵动岛能力配置面板（KMP data 透传）", fontSize = 13.sp, color = Color(0xFF222222))
        Spacer(Modifier.height(6.dp))
        CapabilityLine("紧凑态 (compactMode)", if (compactMode == "timer") "倒计时" else "短文本")
        CapabilityLine("主题 (theme)", if (themeMode == "light") "浅色卡片" else "深色卡片")
        CapabilityLine("隐私脱敏 (privacySensitive)", if (privacySensitive) "已开启（金额/地址预留脱敏）" else "未开启")
        CapabilityLine("调度属性", "staleAt=+3m · relevance=${snapshot?.relevanceScore ?: 100.0}")
        if (lastPushToken.isNotEmpty()) {
            CapabilityLine("APNs PushToken", lastPushToken)
        }
        Spacer(Modifier.height(8.dp))
        ActionRow {
            DemoButton(if (compactMode == "timer") "紧凑态:切短文" else "紧凑态:切倒计时", enabled = enabled, onClick = onToggleCompact)
            DemoButton(if (themeMode == "light") "主题:切深色" else "主题:切浅色", enabled = enabled, onClick = onToggleTheme)
            DemoButton(if (privacySensitive) "隐私:关脱敏" else "隐私:开脱敏", enabled = enabled, onClick = onTogglePrivacy)
        }
    }
}

@Composable
private fun EventLogPanel(logs: List<String>, onClear: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xFF14181F), RoundedCornerShape(12.dp))
            .padding(10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("事件日志（最新 ${logs.size} 条）", fontSize = 12.sp, color = Color(0xFFE5E7EB))
            Spacer(Modifier.weight(1f))
            Text("清空", fontSize = 11.sp, color = Color(0xFF60A5FA), modifier = Modifier.clickable { onClear() })
        }
        Spacer(Modifier.height(6.dp))
        if (logs.isEmpty()) {
            Text("暂无日志", fontSize = 11.sp, color = Color(0xFF6B7280))
        } else {
            logs.forEach { line ->
                Text(line, fontSize = 10.sp, color = Color(0xFFD1D5DB), modifier = Modifier.padding(vertical = 1.dp))
            }
        }
    }
}

@Composable
private fun CapabilityLine(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
        Text(label, fontSize = 11.sp, color = Color(0xFF666666), modifier = Modifier.width(160.dp))
        Text(value, fontSize = 11.sp, color = Color(0xFF111111))
    }
}

private fun buildRidePhaseData(
    spec: RidePhaseSpec,
    driver: DriverProfile,
    startTime: Long,
    compactMode: String,
    themeMode: String,
    privacySensitive: Boolean
): JSONObject {
    val now = DateTime.currentTimestamp()
    val endTime = if (spec.countdownSec > 0) now + spec.countdownSec * 1_000L else 0L
    return JSONObject()
        .put("style", "ride_hailing")
        .put("phase", spec.key)
        .put("phaseLabel", spec.label)
        .put("brand", "阳光出行")
        .put("plateNumber", driver.plate)
        .put("carModel", driver.carModel)
        .put("carColor", driver.carColor)
        .put("driverName", driver.name)
        .put("price", "¥26.80")
        .put("privacySensitive", privacySensitive)
        .put("title", "${spec.prefix} ${spec.distance}".trim())
        .put("subtitle", spec.tip)
        .put("shortText", spec.shortText)
        .put("iconName", spec.icon)
        .put("carIcon", "car.side.fill")
        .put("progress", spec.progress)
        .put("startTime", startTime)
        .put("endTime", endTime)
        .put("tintColor", spec.tint)
        .put("theme", themeMode)
        .put("compactMode", compactMode)
        .put("prefix", spec.prefix)
        .put("distance", spec.distance)
        .put("eta", spec.eta)
        .put("suffix", spec.suffix)
        .put("tip", "${driver.plate} ${driver.carColor}${driver.carModel} · ${spec.tip}")
}

private fun newRidePhaseSnapshot(
    phaseKey: String,
    driver: DriverProfile,
    compactMode: String,
    themeMode: String,
    privacySensitive: Boolean
): LiveStatusSnapshot {
    val now = DateTime.currentTimestamp()
    val spec = PHASE_SPEC_MAP[phaseKey] ?: RIDE_PHASES.first()
    val activityId = "ride_$now"
    return LiveStatusSnapshot(
        activityId = activityId,
        revision = 1,
        status = spec.status,
        expiresAt = now + 8 * 3_600_000L,
        staleAt = now + 3 * 60_000L,
        relevanceScore = 100.0,
        pageName = DEMO_PAGE,
        pageData = JSONObject().put("from", DEMO_SOURCE).put("orderId", activityId),
        data = buildRidePhaseData(spec, driver, now, compactMode, themeMode, privacySensitive)
    )
}

private fun newShortExpireSnapshot(): LiveStatusSnapshot {
    val now = DateTime.currentTimestamp()
    val activityId = "short_$now"
    return LiveStatusSnapshot(
        activityId = activityId,
        revision = 1,
        expiresAt = now + SHORT_EXPIRE_SECONDS * 1_000L,
        pageName = DEMO_PAGE,
        pageData = JSONObject().put("from", DEMO_SOURCE).put("orderId", activityId)
    )
        .put("style", "twoLine")
        .put("phase", PHASE_OTHER)
        .put("title", "短时过期测试")
        .put("subtitle", "${SHORT_EXPIRE_SECONDS}秒后自动过期")
        .put("shortText", "60s")
        .put("iconName", "timer")
        .put("endTime", now + SHORT_EXPIRE_SECONDS * 1_000L)
}

private fun newShortStaleSnapshot(): LiveStatusSnapshot {
    val now = DateTime.currentTimestamp()
    val activityId = "stale_$now"
    return LiveStatusSnapshot(
        activityId = activityId,
        revision = 1,
        expiresAt = now + 10 * 60_000L,
        staleAt = now + 10_000L,
        relevanceScore = 80.0,
        pageName = DEMO_PAGE,
        pageData = JSONObject().put("from", DEMO_SOURCE).put("orderId", activityId)
    )
        .put("style", "progress")
        .put("phase", PHASE_OTHER)
        .put("title", "陈旧态测试 (10s)")
        .put("subtitle", "10秒无更新将自动变灰 (isStale)")
        .put("shortText", "10s")
        .put("iconName", "clock.badge.exclamationmark")
        .put("progress", 0.4)
        .put("endTime", now + 5 * 60_000L)
}

private fun newRemotePushSnapshot(): LiveStatusSnapshot {
    val now = DateTime.currentTimestamp()
    val activityId = "push_$now"
    return LiveStatusSnapshot(
        activityId = activityId,
        revision = 1,
        expiresAt = now + 10 * 60_000L,
        enableRemoteUpdates = true,
        pageName = DEMO_PAGE,
        pageData = JSONObject().put("from", DEMO_SOURCE).put("orderId", activityId)
    )
        .put("style", "progress")
        .put("phase", PHASE_OTHER)
        .put("title", "APNs PushToken 测试")
        .put("subtitle", "观察顶部能力面板 PushToken 回调")
        .put("shortText", "Push")
        .put("iconName", "bell.badge.fill")
        .put("progress", 0.2)
        .put("endTime", now + 5 * 60_000L)
}

@Composable
private fun SectionTitle(text: String) {
    Text(text, fontSize = 13.sp, color = Color(0xFF555555), modifier = Modifier.padding(top = 4.dp, bottom = 4.dp))
}

@Composable
private fun ActionRow(content: @Composable RowScope.() -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        content()
    }
}

@Composable
private fun RowScope.DemoButton(
    text: String,
    enabled: Boolean = true,
    accent: Color? = null,
    onClick: () -> Unit
) {
    val colors = if (accent != null) {
        ButtonDefaults.buttonColors(
            containerColor = accent,
            disabledContainerColor = Color(0xFFE5E5EA),
            disabledContentColor = Color(0xFF9E9EA6)
        )
    } else {
        ButtonDefaults.buttonColors(
            disabledContainerColor = Color(0xFFE5E5EA),
            disabledContentColor = Color(0xFF9E9EA6)
        )
    }
    Button(
        onClick = onClick,
        enabled = enabled,
        colors = colors,
        modifier = Modifier.weight(1f),
        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 9.dp)
    ) {
        Text(text, fontSize = 11.sp)
    }
}

private fun LiveStatusSnapshot.dataString(key: String, default: String = ""): String =
    data?.optString(key, default) ?: default

private fun LiveStatusSnapshot.dataLong(key: String, default: Long = 0L): Long =
    if (data?.has(key) == true) data?.optLong(key, default) ?: default else default

private fun LiveStatusSnapshot.dataDouble(key: String, default: Double = 0.0): Double =
    if (data?.has(key) == true) data?.optDouble(key, default) ?: default else default

private fun LiveStatusSnapshot.dataBool(key: String, default: Boolean = false): Boolean =
    if (data?.has(key) == true) data?.optBoolean(key, default) ?: default else default

private fun LiveStatusSnapshot.copyWith(
    revision: Long = this.revision,
    status: String = this.status,
    data: JSONObject? = this.data?.let { JSONObject(it.toString()) }
): LiveStatusSnapshot = LiveStatusSnapshot(
    activityId = activityId,
    revision = revision,
    status = status,
    expiresAt = expiresAt,
    staleAt = staleAt,
    relevanceScore = relevanceScore,
    enableRemoteUpdates = enableRemoteUpdates,
    pageName = pageName,
    pageData = pageData,
    data = data
)

private fun LiveStatusSnapshot.copyWithDataPatch(
    revision: Long,
    status: String = this.status,
    dataPatch: JSONObject
): LiveStatusSnapshot {
    val merged = JSONObject((this.data ?: JSONObject()).toString())
    dataPatch.keys().forEach { key ->
        merged.put(key, dataPatch.opt(key))
    }
    return copyWith(revision = revision, status = status, data = merged)
}
