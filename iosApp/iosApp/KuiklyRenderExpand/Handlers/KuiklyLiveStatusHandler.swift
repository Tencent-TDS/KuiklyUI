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

import Foundation
import UIKit
#if canImport(ActivityKit)
import ActivityKit
#endif

/// KRLiveStatusProtocol 的 ActivityKit 参考实现。
///
/// - iOS 16.1 以下返回 UNSUPPORTED；
/// - 用户关闭 Live Activities 返回 DISABLED_BY_USER；
/// - 用户在锁屏划掉活动时回调 KRLiveStatusModule.notifyDismissed；
/// - App 回到前台时刷新系统活动列表并对账（处理后台期间过期 / 被移除的活动）；
/// - 不持有任何 Kuikly 页面对象。
@objc final class KuiklyLiveStatusHandler: NSObject, KRLiveStatusProtocol {

    @objc static let shared = KuiklyLiveStatusHandler()

    /// 已在 ActivityKit 中运行的 activityId 集合，供子线程查询
    private let lock = NSLock()
    private var knownIds = Set<String>()
    private var observers: [String: Task<Void, Never>] = [:]
    private var tokenObservers: [String: Task<Void, Never>] = [:]
    private var contentObservers: [String: Task<Void, Never>] = [:]
    private var backgroundTaskId: UIBackgroundTaskIdentifier = .invalid
    private var installed = false

    /// 在 App 启动时调用：注册 handler、与系统对账，并在每次回到前台时重新对账
    @objc static func install() {
        guard !shared.installed else { return }
        shared.installed = true
        shared.refreshKnownIds()
        KRLiveStatusModule.registerLiveStatusHandler(shared)
        shared.observeExistingActivities()
        NotificationCenter.default.addObserver(
            forName: UIApplication.didBecomeActiveNotification,
            object: nil,
            queue: .main
        ) { _ in
            let handler = KuiklyLiveStatusHandler.shared
            handler.endBackgroundKeepAliveIfNeeded()
            handler.refreshKnownIds()
            handler.observeExistingActivities()
            KuiklyLiveStatusHandler.log("[Reconcile] trigger=foreground")
            KRLiveStatusModule.reconcile()
        }
        NotificationCenter.default.addObserver(
            forName: UIApplication.didEnterBackgroundNotification,
            object: nil,
            queue: .main
        ) { _ in
            KuiklyLiveStatusHandler.shared.beginBackgroundKeepAliveIfNeeded()
        }
    }

    private func beginBackgroundKeepAliveIfNeeded() {
        guard !liveStatusActiveIds().isEmpty else { return }
        guard backgroundTaskId == .invalid else { return }
        backgroundTaskId = UIApplication.shared.beginBackgroundTask(withName: "KuiklyLiveStatusTicker") { [weak self] in
            self?.endBackgroundKeepAliveIfNeeded()
        }
        Self.log("[Adapter] beginBackgroundTask id=\(backgroundTaskId.rawValue)")
    }

    private func endBackgroundKeepAliveIfNeeded() {
        guard backgroundTaskId != .invalid else { return }
        let id = backgroundTaskId
        backgroundTaskId = .invalid
        UIApplication.shared.endBackgroundTask(id)
        Self.log("[Adapter] endBackgroundTask id=\(id.rawValue)")
    }

    static func log(_ message: String) {
        KRLiveStatusModule.log(message)
    }

    // MARK: - KRLiveStatusProtocol

    func liveStatusCapability() -> String {
        var capability = KRLiveStatusCapabilityUnsupported
        var enabled = false
        #if canImport(ActivityKit)
        if #available(iOS 16.1, *) {
            enabled = ActivityAuthorizationInfo().areActivitiesEnabled
            capability = enabled ? KRLiveStatusCapabilityBaseline : KRLiveStatusCapabilityDisabledByUser
        }
        #endif
        Self.log("[Adapter] capability=\(capability) activitiesEnabled=\(enabled)")
        return capability
    }

    func liveStatusPresent(_ snapshot: [AnyHashable: Any]) {
        guard let activityId = snapshot["activityId"] as? String else { return }
        let revision = (snapshot["revision"] as? NSNumber)?.int64Value ?? 0
        let explicitOperation = (snapshot["operation"] as? String).flatMap { $0.isEmpty ? nil : $0 }
        #if canImport(ActivityKit)
        guard #available(iOS 16.1, *) else {
            Self.log("[Adapter] skip present: iOS < 16.1")
            KRLiveStatusModule.notifyFailed(
                withActivityId: activityId,
                operation: explicitOperation ?? (revision > 1 ? "update" : "start"),
                code: KRLiveStatusCodeUnsupported,
                message: "iOS < 16.1",
                revision: revision
            )
            return
        }
        let state = Self.contentState(from: snapshot)
        if let byteCount = Self.encodedByteCount(of: state), byteCount > Int(KRLiveStatusMaxContentStateBytes) {
            let operation = explicitOperation ?? ((Self.activity(for: activityId) != nil || state.revision > 1) ? "update" : "start")
            let message = "ContentState exceeds \(KRLiveStatusMaxContentStateBytes) bytes (actual=\(byteCount))"
            Self.log("[Adapter] reject \(operation) id=\(activityId) rev=\(state.revision): \(message)")
            KRLiveStatusModule.notifyFailed(
                withActivityId: activityId,
                operation: operation,
                code: KRLiveStatusCodePayloadTooLarge,
                message: message,
                revision: state.revision
            )
            return
        }
        let staleDate = Self.staleDate(from: snapshot)
        let relevanceScore = (snapshot["relevanceScore"] as? NSNumber)?.doubleValue
        let alertConfig = Self.alertConfiguration(from: snapshot)
        let enableRemoteUpdates = (snapshot["enableRemoteUpdates"] as? NSNumber)?.boolValue ?? false

        if let activity = Self.activity(for: activityId) {
            Task {
                if #available(iOS 16.2, *) {
                    let currentContent = activity.content
                    let content = ActivityContent(
                        state: state,
                        staleDate: staleDate ?? currentContent.staleDate,
                        relevanceScore: relevanceScore ?? currentContent.relevanceScore
                    )
                    await activity.update(content, alertConfiguration: alertConfig)
                } else {
                    await activity.update(using: state, alertConfiguration: alertConfig)
                }
                Self.log("[Adapter] update ok id=\(activityId) rev=\(state.revision) status=\(state.status) alert=\(alertConfig != nil) dataKeys=[\(state.data.keys.sorted().joined(separator: ","))]")
            }
            return
        }
        let isUpdate = (explicitOperation == "update") || (explicitOperation == nil && state.revision > 1)
        if isUpdate {
            Self.log("[Adapter] skip update id=\(activityId) rev=\(state.revision): no active system activity")
            setKnown(activityId, false)
            KRLiveStatusModule.notifyFailed(
                withActivityId: activityId,
                operation: "update",
                code: KRLiveStatusCodeNativeError,
                message: "no active system activity",
                revision: state.revision
            )
            return
        }
        guard ActivityAuthorizationInfo().areActivitiesEnabled else {
            Self.log("[Adapter] skip request id=\(activityId): Live Activities disabled by user")
            KRLiveStatusModule.notifyFailed(
                withActivityId: activityId,
                operation: "start",
                code: KRLiveStatusCodeUnsupported,
                message: "Live Activities disabled by user",
                revision: state.revision
            )
            return
        }
        let attributes = KuiklyLiveStatusAttributes(
            activityId: activityId,
            deepLink: Self.deepLink(from: snapshot)
        )
        let pushType: PushType? = enableRemoteUpdates ? .token : nil
        do {
            let activity: Activity<KuiklyLiveStatusAttributes>
            if #available(iOS 16.2, *) {
                let content = ActivityContent(
                    state: state,
                    staleDate: staleDate,
                    relevanceScore: relevanceScore ?? 0.0
                )
                activity = try Activity.request(attributes: attributes, content: content, pushType: pushType)
            } else {
                activity = try Activity.request(attributes: attributes, contentState: state, pushType: pushType)
            }
            setKnown(activityId, true)
            observe(activity)
            Self.log("[Adapter] request ok id=\(activityId) systemId=\(activity.id) rev=\(state.revision) push=\(enableRemoteUpdates) dataKeys=[\(state.data.keys.sorted().joined(separator: ","))] hasDeepLink=\(!attributes.deepLink.isEmpty)")
        } catch {
            Self.log("[Adapter] request failed id=\(activityId) error=\(error)")
            KRLiveStatusModule.notifyFailed(
                withActivityId: activityId,
                operation: "start",
                code: KRLiveStatusCodeNativeError,
                message: error.localizedDescription,
                revision: state.revision
            )
        }
        #else
        KRLiveStatusModule.notifyFailed(
            withActivityId: activityId,
            operation: explicitOperation ?? (revision > 1 ? "update" : "start"),
            code: KRLiveStatusCodeUnsupported,
            message: "ActivityKit unavailable",
            revision: revision
        )
        #endif
    }

    func liveStatusEnd(_ snapshot: [AnyHashable: Any]) {
        #if canImport(ActivityKit)
        guard #available(iOS 16.1, *) else { return }
        guard let activityId = snapshot["activityId"] as? String else { return }
        guard let activity = Self.activity(for: activityId) else {
            Self.log("[Adapter] end skipped id=\(activityId): no system activity")
            return
        }
        var state = Self.contentState(from: snapshot)
        if let byteCount = Self.encodedByteCount(of: state), byteCount > Int(KRLiveStatusMaxContentStateBytes) {
            let message = "ContentState exceeds \(KRLiveStatusMaxContentStateBytes) bytes on end (actual=\(byteCount)); ending with empty data"
            Self.log("[Adapter] \(message) id=\(activityId)")
            KRLiveStatusModule.notifyFailed(
                withActivityId: activityId,
                operation: "end",
                code: KRLiveStatusCodePayloadTooLarge,
                message: message,
                revision: state.revision
            )
            state = KuiklyLiveStatusAttributes.ContentState(
                status: state.status,
                revision: state.revision,
                data: [:]
            )
        }
        // 完成态在锁屏保留一段时间供用户查看，其余终态立即移除
        let status = snapshot["status"] as? String ?? ""
        let keepOnLockScreen = status == "COMPLETED"
        let policy: ActivityUIDismissalPolicy = keepOnLockScreen
            ? .after(Date().addingTimeInterval(15 * 60))
            : .immediate
        Task { [weak self] in
            await activity.end(using: state, dismissalPolicy: policy)
            self?.setKnown(activityId, false)
            Self.log("[Adapter] end ok id=\(activityId) status=\(status) policy=\(keepOnLockScreen ? "after15m" : "immediate")")
        }
        #endif
    }

    func liveStatusActiveIds() -> [String] {
        #if canImport(ActivityKit)
        if #available(iOS 16.1, *) {
            // 对账直接读取 ActivityKit 实时列表，避免因内存缓存提前移除导致待清理编号误删
            refreshKnownIds()
        }
        #endif
        lock.lock()
        defer { lock.unlock() }
        return Array(knownIds)
    }

    // MARK: - private

    private func setKnown(_ activityId: String, _ known: Bool) {
        lock.lock()
        if known {
            knownIds.insert(activityId)
        } else {
            knownIds.remove(activityId)
        }
        lock.unlock()
    }

    private func refreshKnownIds() {
        #if canImport(ActivityKit)
        guard #available(iOS 16.1, *) else { return }
        // 只排除已结束和已移除的；iOS 16.2+ 的 stale 状态仍在展示，视为存活
        let ids = Activity<KuiklyLiveStatusAttributes>.activities
            .filter { $0.activityState != .ended && $0.activityState != .dismissed }
            .map { $0.attributes.activityId }
        lock.lock()
        knownIds = Set(ids)
        lock.unlock()
        Self.log("[Adapter] system activities=\(ids)")
        #endif
    }

    private func runOnMain(_ block: @escaping () -> Void) {
        if Thread.isMainThread {
            block()
        } else {
            DispatchQueue.main.async(execute: block)
        }
    }

    private func cleanupObservers(for activityId: String) {
        runOnMain { [weak self] in
            guard let self else { return }
            self.observers.removeValue(forKey: activityId)?.cancel()
            self.tokenObservers.removeValue(forKey: activityId)?.cancel()
            self.contentObservers.removeValue(forKey: activityId)?.cancel()
        }
    }

    private func observeExistingActivities() {
        #if canImport(ActivityKit)
        guard #available(iOS 16.1, *) else { return }
        runOnMain { [weak self] in
            guard let self else { return }
            Activity<KuiklyLiveStatusAttributes>.activities.forEach { activity in
                if self.observers[activity.attributes.activityId] == nil {
                    self.observe(activity)
                }
            }
        }
        #endif
    }

    #if canImport(ActivityKit)
    @available(iOS 16.1, *)
    private func observe(_ activity: Activity<KuiklyLiveStatusAttributes>) {
        let activityId = activity.attributes.activityId
        runOnMain { [weak self] in
            guard let self else { return }
            self.observers[activityId]?.cancel()
            self.observers[activityId] = Task { [weak self] in
                for await state in activity.activityStateUpdates {
                    Self.log("[System] state id=\(activityId) state=\(state)")
                    if state == .dismissed {
                        // 用户在锁屏/灵动岛上手动移除
                        self?.setKnown(activityId, false)
                        await MainActor.run { [weak self] in
                            self?.cleanupObservers(for: activityId)
                            KRLiveStatusModule.notifyDismissed(withActivityId: activityId)
                        }
                        break
                    }
                    if state == .ended {
                        self?.setKnown(activityId, false)
                        await MainActor.run { [weak self] in
                            self?.cleanupObservers(for: activityId)
                        }
                        break
                    }
                }
            }
            self.observePushTokens(activity)
            if #available(iOS 16.2, *) {
                self.observeContentUpdates(activity)
            }
        }
    }

    /// 双通路（如 APNs 直推 + Kotlin updatePatch）辅助：将系统侧推进的新状态同步回 KRLiveStatusStore
    @available(iOS 16.2, *)
    private func observeContentUpdates(_ activity: Activity<KuiklyLiveStatusAttributes>) {
        let activityId = activity.attributes.activityId
        runOnMain { [weak self] in
            guard let self else { return }
            self.contentObservers[activityId]?.cancel()
            self.contentObservers[activityId] = Task {
                for await content in activity.contentUpdates {
                    let state = content.state
                    await MainActor.run {
                        _ = KRLiveStatusModule.syncState(
                            withActivityId: activityId,
                            status: state.status,
                            revision: state.revision,
                            data: state.data
                        )
                    }
                }
            }
        }
    }

    @available(iOS 16.1, *)
    private func observePushTokens(_ activity: Activity<KuiklyLiveStatusAttributes>) {
        let activityId = activity.attributes.activityId
        if let existing = activity.pushToken {
            let hex = existing.map { String(format: "%02x", $0) }.joined()
            if !hex.isEmpty {
                Self.log("[System] pushToken(init) id=\(activityId) len=\(hex.count)")
                DispatchQueue.main.async {
                    KRLiveStatusModule.notifyPushToken(hex, forActivityId: activityId)
                }
            }
        }
        runOnMain { [weak self] in
            guard let self else { return }
            self.tokenObservers[activityId]?.cancel()
            self.tokenObservers[activityId] = Task {
                for await tokenData in activity.pushTokenUpdates {
                    let hex = tokenData.map { String(format: "%02x", $0) }.joined()
                    guard !hex.isEmpty else { continue }
                    Self.log("[System] pushToken(update) id=\(activityId) len=\(hex.count)")
                    await MainActor.run {
                        KRLiveStatusModule.notifyPushToken(hex, forActivityId: activityId)
                    }
                }
            }
        }
    }

    @available(iOS 16.1, *)
    private static func staleDate(from snapshot: [AnyHashable: Any]) -> Date? {
        guard let ms = (snapshot["staleAt"] as? NSNumber)?.doubleValue, ms > 0 else { return nil }
        return Date(timeIntervalSince1970: ms / 1000.0)
    }

    @available(iOS 16.1, *)
    private static func alertConfiguration(from snapshot: [AnyHashable: Any]) -> AlertConfiguration? {
        guard let alert = snapshot["alert"] as? [AnyHashable: Any],
              let title = alert["title"] as? String, !title.isEmpty,
              let body = alert["body"] as? String else {
            return nil
        }
        let soundName = alert["sound"] as? String
        let sound: AlertConfiguration.AlertSound = (soundName != nil && !soundName!.isEmpty)
            ? .named(soundName!)
            : .default
        return AlertConfiguration(
            title: LocalizedStringResource(stringLiteral: title),
            body: LocalizedStringResource(stringLiteral: body),
            sound: sound
        )
    }

    @available(iOS 16.1, *)
    private static func activity(for activityId: String) -> Activity<KuiklyLiveStatusAttributes>? {
        Activity<KuiklyLiveStatusAttributes>.activities.first {
            $0.attributes.activityId == activityId && $0.activityState != .dismissed
        }
    }

    @available(iOS 16.1, *)
    private static func encodedByteCount(of state: KuiklyLiveStatusAttributes.ContentState) -> Int? {
        guard let data = try? JSONEncoder().encode(state) else {
            return nil
        }
        return data.count
    }

    @available(iOS 16.1, *)
    private static func contentState(from snapshot: [AnyHashable: Any]) -> KuiklyLiveStatusAttributes.ContentState {
        // 1. 从 KMP 透传的自由数据容器 data 读取多类型键值
        var data = parseDataMap(snapshot["data"])
        // 2. 宿主原生也可在此按需注入/覆盖原生侧属性（如原生版本号、本地配置等）
        // data["nativeHost"] = "iosApp"
        return KuiklyLiveStatusAttributes.ContentState(
            status: snapshot["status"] as? String ?? "ACTIVE",
            revision: (snapshot["revision"] as? NSNumber)?.int64Value ?? 0,
            data: data
        )
    }

    private static func parseDataMap(_ raw: Any?) -> [String: String] {
        guard let dict = raw as? [String: Any], !dict.isEmpty else {
            return [:]
        }
        var result: [String: String] = [:]
        for (key, value) in dict {
            if let str = value as? String {
                result[key] = str
            } else if value is NSNull {
                continue
            } else if let num = value as? NSNumber {
                // 区分 Bool 与普通数字，避免 Bool 被转成 "1"/"0" 后丢失语义
                if CFGetTypeID(num) == CFBooleanGetTypeID() {
                    result[key] = num.boolValue ? "true" : "false"
                } else {
                    result[key] = num.stringValue
                }
            } else {
                result[key] = "\(value)"
            }
        }
        return result
    }
    #endif

    private static func deepLink(from snapshot: [AnyHashable: Any]) -> String {
        guard let link = snapshot["deepLink"] as? [String: Any],
              let pageName = link["pageName"] as? String, !pageName.isEmpty else {
            return ""
        }
        return KuiklyLiveStatusLink.make(pageName: pageName, pageData: link["pageData"] as? [String: Any])
    }
}
