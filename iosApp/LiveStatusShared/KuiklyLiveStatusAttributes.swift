/*
 * Tencent is pleased to support the open source community by making KuiklyUI
 * available.
 * Copyright (C) 2025 Tencent. All rights reserved.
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
#if canImport(ActivityKit)
import ActivityKit
#endif

/// 主 App 与 Widget Extension 共享的 Live Activity 通道模型。
/// 本文件同时属于 iosApp 和 LiveStatusWidget 两个 target。
///
/// 仅包含通道必需字段（activityId / deepLink / status / revision）与自由业务数据容器 `data`。
/// 业务在 KMP 侧通过 `snapshot.put(key, value)` 传入任意多类型属性，
/// 宿主原生 Widget 在 Swift 侧按约定 Key 读取并结合原生属性自由排版。
#if canImport(ActivityKit)
@available(iOS 16.1, *)
struct KuiklyLiveStatusAttributes: ActivityAttributes {

    /// 动态状态：每次 update / updatePatch 下发
    public struct ContentState: Codable, Hashable {
        var status: String
        var revision: Int64
        /// 自由业务数据容器：承载 KMP 侧传入的字符串、数值、布尔、时间戳等多类型属性
        var data: [String: String]
    }

    /// 固定属性：创建后不可变
    var activityId: String
    /// 点击灵动岛/锁屏卡片后的 deep link
    var deepLink: String
}

@available(iOS 16.1, *)
extension KuiklyLiveStatusAttributes.ContentState {
    var isPaused: Bool { status == "PAUSED" }
    var isTerminal: Bool {
        ["COMPLETED", "CANCELLED", "FAILED", "EXPIRED", "DISMISSED"].contains(status)
    }

    /// 读取字符串属性
    func string(_ key: String, default defaultValue: String = "") -> String {
        guard let value = data[key], !value.isEmpty else {
            return defaultValue
        }
        return value
    }

    /// 读取数值属性（如 progress: 0.55）；拒绝 NaN / Infinity
    func double(_ key: String) -> Double? {
        guard let raw = data[key], !raw.isEmpty, let value = Double(raw), value.isFinite else { return nil }
        return value
    }

    /// 读取布尔属性
    func bool(_ key: String, default defaultValue: Bool = false) -> Bool {
        guard let raw = data[key]?.lowercased() else { return defaultValue }
        if raw == "true" || raw == "1" { return true }
        if raw == "false" || raw == "0" { return false }
        return defaultValue
    }

    /// 读取毫秒时间戳属性并转为 Date（如 endTime）；限制在合理时间范围内避免 UI 转换溢出
    func date(_ key: String) -> Date? {
        guard let ms = double(key), ms > 0 else { return nil }
        let seconds = ms / 1000.0
        guard seconds.isFinite, seconds > 0, seconds < 4_102_444_800.0 else { return nil }
        return Date(timeIntervalSince1970: seconds)
    }
}
#endif

/// deep link 约定：kuikly://liveStatus?pageName=xxx&pageData=<urlencoded json>
enum KuiklyLiveStatusLink {
    static let scheme = "kuikly"
    static let host = "liveStatus"

    static func make(pageName: String, pageData: [String: Any]?) -> String {
        var components = URLComponents()
        components.scheme = scheme
        components.host = host
        var items = [URLQueryItem(name: "pageName", value: pageName)]
        if let pageData = pageData,
           let data = try? JSONSerialization.data(withJSONObject: pageData),
           let json = String(data: data, encoding: .utf8) {
            items.append(URLQueryItem(name: "pageData", value: json))
        }
        components.queryItems = items
        return components.url?.absoluteString ?? ""
    }

    static func parse(_ url: URL) -> (pageName: String, pageData: [String: Any])? {
        guard url.scheme == scheme, url.host == host,
              let components = URLComponents(url: url, resolvingAgainstBaseURL: false) else {
            return nil
        }
        let items = components.queryItems ?? []
        guard let pageName = items.first(where: { $0.name == "pageName" })?.value, !pageName.isEmpty else {
            return nil
        }
        var pageData: [String: Any] = [:]
        if let json = items.first(where: { $0.name == "pageData" })?.value,
           let data = json.data(using: .utf8),
           let object = try? JSONSerialization.jsonObject(with: data) as? [String: Any] {
            pageData = object
        }
        return (pageName, pageData)
    }
}
