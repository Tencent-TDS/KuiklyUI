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

package com.tencent.kuikly.core.module

import com.tencent.kuikly.core.log.KLog
import com.tencent.kuikly.core.manager.PagerManager
import com.tencent.kuikly.core.nvi.serialization.json.JSONObject

/**
 * 跨端实时活动（Live Status）能力模块。
 *
 * 只负责：参数组装、字段校验、平台能力门限判断、把结果解析成强类型返回。
 * 长期状态（revision、终态、持久化、对账）由各端 render 层 Store 持有，
 * 因此这里所有调用都是短调用，不存在跨页面存活的 Kotlin callback。
 *
 * 平台系统展示由宿主注入的 Adapter 完成；未注入时返回 [Capability.UNSUPPORTED]。
 */
class LiveStatusModule : Module() {

    override fun moduleName(): String {
        return MODULE_NAME
    }

    /**
     * 查询当前平台/设备/用户设置下可用的系统展示能力。
     * 不支持的平台直接返回 [Capability.UNSUPPORTED]，不发起 Bridge 调用。
     */
    fun queryCapability(callback: (LiveStatusCapabilityResult) -> Unit) {
        invoke(METHOD_QUERY_CAPABILITY, "") {
            callback(LiveStatusCapabilityResult(parseCapability(it)))
        }
    }

    /**
     * 开始一条实时活动。[revision] 从 1 起递增。
     */
    fun start(snapshot: LiveStatusSnapshot, callback: (LiveStatusResult) -> Unit = {}) {
        invoke(METHOD_START, snapshot.toJsonString()) {
            callback(parseResult(it))
        }
    }

    /**
     * 更新一条实时活动（全量快照覆盖）。必须携带比已存值更大的 [LiveStatusSnapshot.revision]，否则被忽略。
     */
    fun update(
        snapshot: LiveStatusSnapshot,
        alert: LiveStatusAlert? = null,
        callback: (LiveStatusResult) -> Unit = {}
    ) {
        val json = snapshot.toJson()
        alert?.let { json.put(KEY_ALERT, it.toJson()) }
        invoke(METHOD_UPDATE, json.toString()) {
            callback(parseResult(it))
        }
    }

    /**
     * 局部增量更新：只传入本次发生变化的 [dataPatch] 键值对（可选同时变更 [status]、[staleAt]、[relevanceScore]、[alert]），
     * 由原生 Store 与已存快照的 [LiveStatusSnapshot.data] 按 Key 合并后再刷新系统展示。
     */
    fun updatePatch(
        activityId: String,
        revision: Long,
        dataPatch: JSONObject,
        status: String? = null,
        staleAt: Long? = null,
        relevanceScore: Double? = null,
        alert: LiveStatusAlert? = null,
        callback: (LiveStatusResult) -> Unit = {}
    ) {
        val payload = JSONObject()
            .put(KEY_ACTIVITY_ID, activityId)
            .put(KEY_REVISION, revision)
            .put(KEY_PATCH_MODE, true)
            .put(KEY_DATA, dataPatch)
        if (!status.isNullOrEmpty()) {
            payload.put(KEY_STATUS, status)
        }
        staleAt?.let { payload.put(KEY_STALE_AT, it) }
        relevanceScore?.let { payload.put(KEY_RELEVANCE_SCORE, it) }
        alert?.let { payload.put(KEY_ALERT, it.toJson()) }
        invoke(METHOD_UPDATE, payload.toString()) {
            callback(parseResult(it))
        }
    }

    /**
     * 结束一条实时活动，并写入终态。
     */
    fun end(
        activityId: String,
        status: String = Status.COMPLETED,
        revision: Long,
        callback: (LiveStatusResult) -> Unit = {}
    ) {
        val params = JSONObject()
            .put(KEY_ACTIVITY_ID, activityId)
            .put(KEY_REVISION, revision)
            .put(KEY_STATUS, status)
        invoke(METHOD_END, params.toString()) {
            callback(parseResult(it))
        }
    }

    /**
     * 结束当前 App 内所有进行中的实时活动（适用于退出登录、切换账号等清理场景）。
     * 仅作用于本 App 自身创建的活动，不影响其他 App。
     */
    fun endAll(
        status: String = Status.CANCELLED,
        callback: (LiveStatusResult) -> Unit = {}
    ) {
        val finalStatus = if (Status.isTerminal(status)) status else Status.CANCELLED
        val params = JSONObject().put(KEY_STATUS, finalStatus)
        invoke(METHOD_END_ALL, params.toString()) {
            callback(parseResult(it))
        }
    }

    /**
     * 列出 Store 中仍然有效的活动快照，用于 App 内 UI 首帧恢复。
     */
    fun list(callback: (List<LiveStatusSnapshot>) -> Unit) {
        invoke(METHOD_LIST, "") { json ->
            val snapshots = mutableListOf<LiveStatusSnapshot>()
            val array = json?.optJSONArray(KEY_SNAPSHOTS)
            if (array != null) {
                for (index in 0 until array.length()) {
                    array.optJSONObject(index)?.let { snapshots.add(LiveStatusSnapshot.fromJson(it)) }
                }
            }
            callback(snapshots)
        }
    }

    /**
     * 不具备调用条件的原因；返回 null 表示可以调用 Bridge。
     * Web/小程序无系统实时活动；render 层未下发 feature 时视为旧版本。
     */
    private fun unsupportedReason(): String? {
        val pagerData = try {
            PagerManager.getCurrentPager().pageData
        } catch (e: Throwable) {
            return "no_pager"
        }
        if (pagerData.isWeb || pagerData.isMiniApp) {
            return "platform=${pagerData.platform}"
        }
        if (!pagerData.hasFeature(FEATURE_LIVE_STATUS)) {
            return "no_feature platform=${pagerData.platform}"
        }
        return null
    }

    private fun invoke(method: String, params: String, callback: (JSONObject?) -> Unit) {
        val reason = unsupportedReason()
        if (reason != null) {
            // 不支持时返回与原生一致的错误包，调用方无需区分来源。
            log("[K-skip] $method reason=$reason")
            callback(unsupportedResult())
            return
        }
        log(if (params.isEmpty()) "[phase1][K->N] $method" else "[phase1][K->N] $method bytes=${params.length}")
        try {
            toNative(
                keepCallbackAlive = false,
                methodName = method,
                param = params,
                callback = { json ->
                    val code = json?.optInt(KEY_CODE, CODE_OK) ?: CODE_OK
                    if (code != CODE_OK) {
                        val msg = json?.optString(KEY_MESSAGE, "") ?: ""
                        KLog.e(LOG_TAG, "[Warn] $method rejected: code=$code (${codeHint(code)}) msg=$msg")
                    } else {
                        log("[N->K] $method ${describe(json)}")
                    }
                    callback(json)
                }
            )
        } catch (e: Throwable) {
            log("[K-error] $method ${e.message}")
            callback(unsupportedResult())
        }
    }

    private fun unsupportedResult(): JSONObject {
        return JSONObject()
            .put(KEY_CODE, CODE_UNSUPPORTED)
            .put(KEY_CAPABILITY, Capability.UNSUPPORTED)
    }

    private fun describe(json: JSONObject?): String {
        if (json == null) {
            return "null"
        }
        val builder = StringBuilder()
            .append("code=").append(json.optInt(KEY_CODE, CODE_OK))
            .append(" cap=").append(json.optString(KEY_CAPABILITY, ""))
        val message = json.optString(KEY_MESSAGE, "")
        if (message.isNotEmpty()) {
            builder.append(" msg=").append(message)
        }
        json.optJSONArray(KEY_SNAPSHOTS)?.let { builder.append(" snapshots=").append(it.length()) }
        return builder.toString()
    }

    private fun codeHint(code: Int): String = when (code) {
        CODE_STALE -> "STALE: revision 必须严格大于当前值"
        CODE_INVALID -> "INVALID: 参数不合法或活动未启动"
        CODE_TERMINAL -> "TERMINAL: 活动已处于终态，不可更新或重启"
        CODE_DISMISSED -> "DISMISSED: 活动已被用户关闭，不可再使用旧 activityId"
        CODE_UNSUPPORTED -> "UNSUPPORTED: 当前平台/版本不支持或用户关闭了实时活动权限"
        CODE_PAYLOAD_TOO_LARGE -> "PAYLOAD_TOO_LARGE: ContentState 序列化体积超过 4KB 上限"
        CODE_NATIVE_ERROR -> "NATIVE_ERROR: 原生系统展示调用失败"
        else -> "ERROR"
    }

    /** K↔N 通道日志，tag 统一为 KRLiveStatus，便于在控制台 / hilog 中过滤 */
    private fun log(message: String) {
        KLog.i(LOG_TAG, message)
    }

    private fun parseCapability(json: JSONObject?): String {
        return json?.optString(KEY_CAPABILITY, Capability.UNSUPPORTED) ?: Capability.UNSUPPORTED
    }

    private fun parseResult(json: JSONObject?): LiveStatusResult {
        return LiveStatusResult(
            code = json?.optInt(KEY_CODE, CODE_UNSUPPORTED) ?: CODE_UNSUPPORTED,
            message = json?.optString(KEY_MESSAGE, "") ?: "",
            capability = parseCapability(json)
        )
    }

    companion object {
        const val MODULE_NAME = ModuleConst.LIVE_STATUS

        const val METHOD_QUERY_CAPABILITY = "queryCapability"
        const val METHOD_START = "start"
        const val METHOD_UPDATE = "update"
        const val METHOD_END = "end"
        const val METHOD_END_ALL = "endAll"
        const val METHOD_LIST = "list"

        /** render 层在 pageData.feature 中下发的能力开关 */
        const val FEATURE_LIVE_STATUS = "live_status"

        /** 状态变化广播事件名，页面通过 NotifyModule.addNotify 订阅 */
        const val EVENT_CHANGED = "kuikly.liveStatus.changed"

        /** APNs Push Token 广播事件名（MVP 透传），携带 activityId 与 pushToken */
        const val EVENT_PUSH_TOKEN = "kuikly.liveStatus.pushToken"

        /** 异步系统调用失败广播事件名，携带 activityId、operation、code、message、revision、rolledBack */
        const val EVENT_ERROR = "kuikly.liveStatus.error"

        /** iOS ActivityKit ContentState 序列化体积上限（字节） */
        const val MAX_CONTENT_STATE_BYTES = 4096

        /** 通道日志 tag */
        const val LOG_TAG = "KRLiveStatus"

        const val KEY_CODE = "code"
        const val KEY_MESSAGE = "message"
        const val KEY_CAPABILITY = "capability"
        const val KEY_ACTIVITY_ID = "activityId"
        const val KEY_REVISION = "revision"
        const val KEY_STATUS = "status"
        const val KEY_EXPIRES_AT = "expiresAt"
        const val KEY_STALE_AT = "staleAt"
        const val KEY_RELEVANCE_SCORE = "relevanceScore"
        const val KEY_ENABLE_REMOTE_UPDATES = "enableRemoteUpdates"
        const val KEY_ALERT = "alert"
        const val KEY_DEEP_LINK = "deepLink"
        const val KEY_PAGE_NAME = "pageName"
        const val KEY_PAGE_DATA = "pageData"
        const val KEY_DATA = "data"
        const val KEY_PATCH_MODE = "patchMode"
        const val KEY_SNAPSHOTS = "snapshots"

        const val CODE_OK = 0
        /** 参数非法（缺字段、revision 非正数等） */
        const val CODE_INVALID = 1
        /** 平台无 Adapter 或未达到 feature 门限 */
        const val CODE_UNSUPPORTED = 2
        /** revision 不大于已存值，更新被忽略 */
        const val CODE_STALE = 3
        /** 活动已进入终态，非终态更新被忽略 */
        const val CODE_TERMINAL = 4
        /** 活动已被用户关闭，不允许用同一 activityId 重建 */
        const val CODE_DISMISSED = 5
        /** ContentState 序列化体积超过系统 4KB 上限 */
        const val CODE_PAYLOAD_TOO_LARGE = 6
        /** 原生系统展示调用异步失败（如超过数量上限或系统拒绝） */
        const val CODE_NATIVE_ERROR = 7
    }
}

/** 生命周期状态。终态集合见 [Status.isTerminal]。 */
object Status {
    const val ACTIVE = "ACTIVE"
    const val PAUSED = "PAUSED"
    const val COMPLETED = "COMPLETED"
    const val CANCELLED = "CANCELLED"
    const val FAILED = "FAILED"
    const val EXPIRED = "EXPIRED"
    const val DISMISSED = "DISMISSED"

    fun isTerminal(status: String): Boolean {
        return status == COMPLETED || status == CANCELLED || status == FAILED ||
            status == EXPIRED || status == DISMISSED
    }
}

/** 系统展示能力分档。 */
object Capability {
    /** 平台无系统实时活动，或 render 版本未达标 */
    const val UNSUPPORTED = "UNSUPPORTED"
    /** 用户关闭了通知或 Live Activities */
    const val DISABLED_BY_USER = "DISABLED_BY_USER"
    /** 基础档：常驻通知 / Live Activity / 进度通知 */
    const val BASELINE = "BASELINE"
    /** 增强档：预留给高阶系统能力 */
    const val ENHANCED = "ENHANCED"
}

/**
 * 更新强提醒配置（对应 iOS ActivityKit `AlertConfiguration`），
 * 在关键节点更新时触发亮屏横幅与提示音。
 */
class LiveStatusAlert(
    val title: String,
    val body: String,
    val sound: String? = null
) {
    fun toJson(): JSONObject {
        val json = JSONObject()
            .put("title", title)
            .put("body", body)
        if (!sound.isNullOrEmpty()) {
            json.put("sound", sound)
        }
        return json
    }
}

/**
 * 实时活动通道快照：仅包含生命周期控制字段与自由业务数据容器 [data]。
 *
 * 灵动岛展示的文案、图标、进度、倒计时、样式模板等一切业务属性，
 * 均由业务方自由写入 [data]（支持字符串、数值、布尔、时间戳等多类型信息），
 * 框架不做字段限制，原样透传至宿主原生 Widget 消费。
 */
class LiveStatusSnapshot(
    /** 唯一活动标识（如订单号），进入 DISMISSED 后不可复用 */
    var activityId: String = "",
    /** 严格递增版本号（从 1 起），用于防乱序覆盖 */
    var revision: Long = 0L,
    /** 生命周期状态，见 [Status] */
    var status: String = Status.ACTIVE,
    /** 可选过期时间戳（ms），用于前后台对账自动清理 */
    var expiresAt: Long = 0L,
    /** 可选：内容陈旧时间戳（ms），iOS 16.2+ 到达后系统将卡片标记为 stale */
    var staleAt: Long = 0L,
    /** 可选：同 App 多活动权重（默认 null/0.0），分值最高者优先显示在灵动岛 */
    var relevanceScore: Double? = null,
    /** 可选：是否请求 APNs 远端更新 Push Token（需宿主配置 Push Notifications 权限） */
    var enableRemoteUpdates: Boolean = false,
    /** 可选：点击系统入口后打开的 Kuikly 页面及参数 */
    var pageName: String = "",
    var pageData: JSONObject? = null,
    /** 自由业务数据容器：业务可指定任意 Key 与多类型 Value，透传给原生 Widget */
    var data: JSONObject? = null
) {

    fun put(key: String, value: Any): LiveStatusSnapshot {
        val target = data ?: JSONObject().also { data = it }
        target.put(key, value)
        return this
    }

    fun isValid(): Boolean {
        return activityId.isNotEmpty() && revision > 0
    }

    fun toJson(): JSONObject {
        val json = JSONObject()
            .put(LiveStatusModule.KEY_ACTIVITY_ID, activityId)
            .put(LiveStatusModule.KEY_REVISION, revision)
            .put(LiveStatusModule.KEY_STATUS, status)
            .put(LiveStatusModule.KEY_EXPIRES_AT, expiresAt)
        if (staleAt > 0L) {
            json.put(LiveStatusModule.KEY_STALE_AT, staleAt)
        }
        relevanceScore?.let { json.put(LiveStatusModule.KEY_RELEVANCE_SCORE, it) }
        if (enableRemoteUpdates) {
            json.put(LiveStatusModule.KEY_ENABLE_REMOTE_UPDATES, true)
        }
        data?.let { json.put(LiveStatusModule.KEY_DATA, it) }
        if (pageName.isNotEmpty()) {
            val deepLink = JSONObject().put(LiveStatusModule.KEY_PAGE_NAME, pageName)
            pageData?.let { deepLink.put(LiveStatusModule.KEY_PAGE_DATA, it) }
            json.put(LiveStatusModule.KEY_DEEP_LINK, deepLink)
        }
        return json
    }

    fun toJsonString(): String = toJson().toString()

    companion object {
        fun fromJson(json: JSONObject): LiveStatusSnapshot {
            return LiveStatusSnapshot(
                activityId = json.optString(LiveStatusModule.KEY_ACTIVITY_ID, ""),
                revision = json.optLong(LiveStatusModule.KEY_REVISION, 0L),
                status = json.optString(LiveStatusModule.KEY_STATUS, Status.ACTIVE),
                expiresAt = json.optLong(LiveStatusModule.KEY_EXPIRES_AT, 0L),
                staleAt = json.optLong(LiveStatusModule.KEY_STALE_AT, 0L),
                relevanceScore = if (json.has(LiveStatusModule.KEY_RELEVANCE_SCORE)) {
                    json.optDouble(LiveStatusModule.KEY_RELEVANCE_SCORE)
                } else {
                    null
                },
                enableRemoteUpdates = json.optBoolean(LiveStatusModule.KEY_ENABLE_REMOTE_UPDATES, false),
                pageName = json.optJSONObject(LiveStatusModule.KEY_DEEP_LINK)
                    ?.optString(LiveStatusModule.KEY_PAGE_NAME, "") ?: "",
                pageData = json.optJSONObject(LiveStatusModule.KEY_DEEP_LINK)
                    ?.optJSONObject(LiveStatusModule.KEY_PAGE_DATA),
                data = json.optJSONObject(LiveStatusModule.KEY_DATA)
            )
        }
    }
}

/** 能力查询结果。 */
class LiveStatusCapabilityResult(
    val capability: String = Capability.UNSUPPORTED
) {
    val isSupported: Boolean
        get() = capability == Capability.BASELINE || capability == Capability.ENHANCED
}

/** start/update/end 的结果。 */
class LiveStatusResult(
    val code: Int = LiveStatusModule.CODE_OK,
    val message: String = "",
    val capability: String = Capability.UNSUPPORTED
) {
    val isSuccess: Boolean
        get() = code == LiveStatusModule.CODE_OK
}
