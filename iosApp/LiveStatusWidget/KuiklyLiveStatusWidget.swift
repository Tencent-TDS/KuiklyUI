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

import ActivityKit
import Foundation
import OSLog
import SwiftUI
import WidgetKit

// MARK: - 1. 宿主原生侧配置（演示如何在 Native 设置灵动岛属性与默认值）

/// 宿主原生定义的展示模板与默认视觉属性（完全由原生自主控制，不依赖框架硬编码）。
private enum NativeWidgetStyle: String {
    case singleLine
    case progress
    case twoLine
    case rideHailing = "ride_hailing"

    static func resolve(_ raw: String) -> NativeWidgetStyle {
        switch raw {
        case "singleLine", "compact": return .singleLine
        case "twoLine": return .twoLine
        case "ride_hailing": return .rideHailing
        default: return .progress
        }
    }
}

/// 将「KMP data 透传属性」与「Native 原生默认值/样式配置」结合的解析器。
/// 开发者可在此自由决定：哪些属性听 KMP 下发，哪些属性由原生直接兜底或覆写。
@available(iOS 16.1, *)
private struct LiveStatusPresentation {
    let state: KuiklyLiveStatusAttributes.ContentState
    let isStale: Bool

    // --- 来自 KMP 自由数据容器 `state.data` 的多类型属性 ---
    var style: NativeWidgetStyle { NativeWidgetStyle.resolve(state.string("style", default: "progress")) }
    var title: String { state.string("title") }
    var subtitle: String { state.string("subtitle") }
    var shortText: String { state.string("shortText") }
    var progress: Double? { state.double("progress") }
    var endTime: Date? { state.date("endTime") }
    var iconName: String { state.string("iconName") }
    var prefersCompactText: Bool { state.string("compactMode") == "text" }
    var isPrivacySensitive: Bool { state.bool("privacySensitive") }

    var ridePlateDisplay: String {
        let plate = state.string("plateNumber")
        guard !plate.isEmpty else { return "" }
        guard isPrivacySensitive else { return plate }
        if let dot = plate.firstIndex(of: "·") {
            return String(plate[...dot]) + "****"
        }
        return String(plate.prefix(2)) + "****"
    }

    var rideSummaryLine: String {
        let parts = [
            state.string("brand"),
            ridePlateDisplay,
            [state.string("carColor"), state.string("carModel")].joined()
        ].filter { !$0.isEmpty }
        return parts.joined(separator: " · ")
    }

    var rideTip: String {
        var text = state.string("tip", default: subtitle)
        guard isPrivacySensitive else { return text }
        let plate = state.string("plateNumber")
        if !plate.isEmpty {
            text = text.replacingOccurrences(of: plate, with: ridePlateDisplay)
        }
        let price = state.string("price")
        if !price.isEmpty {
            text = text.replacingOccurrences(of: price, with: "¥**.*")
        }
        return text
    }

    // --- KMP 属性 + Native 原生属性结合示例（颜色/主题/品牌配置） ---
    var isLightTheme: Bool {
        // 业务传了 theme 则按 KMP 配置；接送驾模板原生默认浅色
        let raw = state.string("theme")
        if !raw.isEmpty { return raw == "light" }
        return style == .rideHailing
    }

    var tintColor: Color {
        if isStale { return .gray }
        // 优先使用 KMP 传入的十六进制色值，未传时由原生按模板决定默认色
        if let custom = Color(hexString: state.string("tintColor")) {
            return custom
        }
        return style == .rideHailing ? Color(red: 1.0, green: 0.48, blue: 0.0) : .green
    }

    var lockScreenBackground: Color {
        isLightTheme ? Color.white.opacity(0.95) : Color.black.opacity(0.85)
    }

    var primaryTextColor: Color { isLightTheme ? .black : .white }
    var secondaryTextColor: Color { isLightTheme ? Color.black.opacity(0.6) : .gray }
}

// MARK: - 2. Widget Extension 渲染埋点

@available(iOS 16.1, *)
private enum KRLiveStatusWidgetLog {
    private static let logger = Logger(subsystem: "com.tencent.kuikly.liveStatus", category: "KRLiveStatus")
    private static let dedup = KRLiveStatusLogDedup()

    static func render(surface: String, presentation: LiveStatusPresentation) {
        let state = presentation.state
        let style = presentation.style.rawValue
        let keys = state.data.keys.sorted().joined(separator: ",")
        let dedupKey = "\(state.revision)|\(style)|\(state.status)|\(keys)"
        guard dedup.shouldLog(surface: surface, key: dedupKey) else { return }
        logger.info("[KRLiveStatus][Widget] surface=\(surface, privacy: .public) style=\(style, privacy: .public) rev=\(state.revision) status=\(state.status, privacy: .public) dataKeys=[\(keys, privacy: .public)]")
    }
}

private final class KRLiveStatusLogDedup: @unchecked Sendable {
    private let lock = NSLock()
    private var logged: [String: String] = [:]

    func shouldLog(surface: String, key: String) -> Bool {
        lock.lock()
        defer { lock.unlock() }
        if logged[surface] == key { return false }
        logged[surface] = key
        return true
    }
}

// MARK: - 3. Live Activity 入口（锁屏 + 灵动岛四形态）

@available(iOS 16.1, *)
struct KuiklyLiveStatusWidget: Widget {

    var body: some WidgetConfiguration {
        ActivityConfiguration(for: KuiklyLiveStatusAttributes.self) { context in
            let p = LiveStatusPresentation(state: context.state, isStale: Self.isStale(context))
            let _ = KRLiveStatusWidgetLog.render(surface: "lockScreen", presentation: p)
            LockScreenView(p: p)
                .activityBackgroundTint(p.lockScreenBackground)
                .activitySystemActionForegroundColor(p.primaryTextColor)
                .widgetURL(Self.url(context))
        } dynamicIsland: { context in
            let p = LiveStatusPresentation(state: context.state, isStale: Self.isStale(context))
            return DynamicIsland {
                DynamicIslandExpandedRegion(.leading) {
                    let _ = KRLiveStatusWidgetLog.render(surface: "islandExpanded", presentation: p)
                    StatusIcon(iconName: p.iconName, status: p.state.status, tint: p.tintColor, size: 16)
                        .padding(.leading, 4)
                }
                DynamicIslandExpandedRegion(.trailing) {
                    CountdownText(p: p)
                        .font(.callout.monospacedDigit().weight(.semibold))
                        .foregroundColor(p.tintColor)
                        .padding(.trailing, 4)
                }
                DynamicIslandExpandedRegion(.center) {
                    ExpandedCenter(p: p)
                }
                DynamicIslandExpandedRegion(.bottom) {
                    ExpandedBottom(p: p, activityId: context.attributes.activityId)
                }
            } compactLeading: {
                let _ = KRLiveStatusWidgetLog.render(surface: "islandCompact", presentation: p)
                StatusIcon(iconName: p.iconName, status: p.state.status, tint: p.tintColor, size: 14)
            } compactTrailing: {
                CompactTrailingView(p: p)
            } minimal: {
                let _ = KRLiveStatusWidgetLog.render(surface: "islandMinimal", presentation: p)
                StatusIcon(iconName: p.iconName, status: p.state.status, tint: p.tintColor, size: 12)
            }
            .widgetURL(Self.url(context))
            .keylineTint(p.tintColor)
        }
    }

    private static func isStale(_ context: ActivityViewContext<KuiklyLiveStatusAttributes>) -> Bool {
        if #available(iOS 16.2, *) {
            return context.isStale
        }
        return false
    }

    private static func url(_ context: ActivityViewContext<KuiklyLiveStatusAttributes>) -> URL? {
        context.attributes.deepLink.isEmpty ? nil : URL(string: context.attributes.deepLink)
    }
}

// MARK: - 4. 锁屏卡片（KMP data 属性 + Native 布局组合）

@available(iOS 16.1, *)
private struct LockScreenView: View {
    let p: LiveStatusPresentation

    var body: some View {
        Group {
            switch p.style {
            case .singleLine:
                HStack(spacing: 8) {
                    StatusIcon(iconName: p.iconName, status: p.state.status, tint: p.tintColor, size: 16)
                    Text(p.title)
                        .font(.headline)
                        .foregroundColor(p.primaryTextColor)
                        .lineLimit(1)
                    Spacer()
                    CountdownText(p: p)
                        .font(.title3.monospacedDigit())
                        .foregroundColor(p.tintColor)
                }
            case .progress:
                VStack(alignment: .leading, spacing: 8) {
                    HStack {
                        StatusIcon(iconName: p.iconName, status: p.state.status, tint: p.tintColor, size: 16)
                        Text(p.title)
                            .font(.headline)
                            .foregroundColor(p.primaryTextColor)
                        Spacer()
                        CountdownText(p: p)
                            .font(.title3.monospacedDigit())
                            .foregroundColor(p.tintColor)
                    }
                    Text(p.subtitle)
                        .font(.subheadline)
                        .foregroundColor(p.secondaryTextColor)
                    if let progress = p.progress {
                        SimpleProgressBar(value: progress, tint: p.tintColor)
                    }
                }
            case .twoLine:
                HStack(alignment: .center, spacing: 12) {
                    StatusIcon(iconName: p.iconName, status: p.state.status, tint: p.tintColor, size: 18)
                    VStack(alignment: .leading, spacing: 4) {
                        Text(p.title)
                            .font(.headline)
                            .foregroundColor(p.primaryTextColor)
                            .lineLimit(2)
                            .minimumScaleFactor(0.9)
                        Text(p.subtitle)
                            .font(.subheadline)
                            .foregroundColor(p.secondaryTextColor)
                            .lineLimit(2)
                            .minimumScaleFactor(0.9)
                    }
                    .layoutPriority(1)
                    Spacer(minLength: 8)
                    VStack(alignment: .trailing, spacing: 2) {
                        CountdownText(p: p)
                            .font(.title3.monospacedDigit())
                            .foregroundColor(p.tintColor)
                        Text(p.shortText)
                            .font(.caption)
                            .foregroundColor(p.secondaryTextColor)
                            .lineLimit(1)
                            .fixedSize(horizontal: true, vertical: false)
                    }
                }
            case .rideHailing:
                RideHailingLockScreenView(p: p)
            }
        }
        .padding(16)
    }
}

// MARK: - 5. 灵动岛紧凑态 & 展开态

@available(iOS 16.1, *)
private struct CompactTrailingView: View {
    let p: LiveStatusPresentation

    var body: some View {
        if p.prefersCompactText && !p.shortText.isEmpty {
            Text(p.shortText)
                .font(.caption.monospacedDigit())
                .foregroundColor(p.tintColor)
                .lineLimit(1)
                .frame(maxWidth: 58)
        } else {
            CountdownText(p: p)
                .font(.caption.monospacedDigit())
                .foregroundColor(p.tintColor)
                .frame(maxWidth: 52, alignment: .trailing)
        }
    }
}

@available(iOS 16.1, *)
private struct ExpandedCenter: View {
    let p: LiveStatusPresentation

    var body: some View {
        switch p.style {
        case .twoLine:
            VStack(alignment: .leading, spacing: 2) {
                Text(p.title)
                    .font(.headline)
                    .lineLimit(1)
                Text(p.subtitle)
                    .font(.subheadline)
                    .foregroundColor(.secondary)
                    .lineLimit(1)
            }
        case .rideHailing:
            RideHailingHeadlineText(p: p, baseColor: .white)
                .font(.headline)
                .lineLimit(1)
                .minimumScaleFactor(0.8)
                .multilineTextAlignment(.center)
                .frame(maxWidth: .infinity, alignment: .center)
        case .singleLine, .progress:
            Text(p.title)
                .font(.headline)
                .lineLimit(1)
        }
    }
}

@available(iOS 16.1, *)
private struct ExpandedBottom: View {
    let p: LiveStatusPresentation
    let activityId: String

    private func zoneURL(_ zone: String) -> URL? {
        URL(string: KuiklyLiveStatusLink.make(
            pageName: "LiveStatusDemo",
            pageData: ["from": "liveStatus", "zone": zone, "orderId": activityId]
        ))
    }

    var body: some View {
        switch p.style {
        case .singleLine:
            EmptyView()
        case .progress:
            VStack(alignment: .leading, spacing: 6) {
                Text(p.subtitle)
                    .font(.subheadline)
                    .foregroundColor(.secondary)
                    .lineLimit(1)
                if let progress = p.progress {
                    SimpleProgressBar(value: progress, tint: p.tintColor)
                }
            }
        case .twoLine:
            HStack(spacing: 8) {
                Text(p.shortText)
                    .font(.subheadline)
                    .foregroundColor(.secondary)
                    .lineLimit(1)
                Spacer(minLength: 8)
                if let progress = p.progress {
                    SimpleProgressBar(value: progress, tint: p.tintColor)
                        .frame(maxWidth: 90)
                }
            }
        case .rideHailing:
            VStack(spacing: 8) {
                HStack(spacing: 12) {
                    let summary = Text(p.rideSummaryLine.isEmpty ? p.subtitle : p.rideSummaryLine)
                        .font(.caption)
                        .foregroundColor(.secondary)
                        .lineLimit(1)
                        .minimumScaleFactor(0.85)
                    if let detailURL = zoneURL("detail") {
                        Link(destination: detailURL) { summary }
                    } else {
                        summary
                    }
                    if !p.state.isTerminal, let contactURL = zoneURL("contact") {
                        Text("·")
                            .font(.caption)
                            .foregroundColor(.secondary.opacity(0.6))
                        Link(destination: contactURL) {
                            Text("联系司机")
                                .font(.caption.bold())
                                .foregroundColor(p.tintColor)
                                .lineLimit(1)
                                .fixedSize(horizontal: true, vertical: false)
                        }
                    }
                }
                .frame(maxWidth: .infinity, alignment: .center)
                if let progress = p.progress {
                    SimpleProgressBar(value: progress, tint: p.tintColor)
                        .padding(.horizontal, 12)
                }
            }
            .padding(.top, 2)
        }
    }
}

// MARK: - 6. 业务自定义卡片示例（KMP data 业务属性 + Native 视觉样式）

@available(iOS 16.1, *)
private struct RideHailingLockScreenView: View {
    let p: LiveStatusPresentation

    private var phaseLabel: String {
        let label = p.state.string("phaseLabel")
        if !label.isEmpty { return label }
        return p.state.string("brand", default: "出行服务")
    }

    var body: some View {
        VStack(alignment: .leading, spacing: 10) {
            HStack(spacing: 8) {
                Text(phaseLabel)
                    .font(.caption.bold())
                    .foregroundColor(.white)
                    .padding(.horizontal, 8)
                    .padding(.vertical, 3)
                    .background(p.tintColor)
                    .cornerRadius(6)
                Text(p.state.string("brand", default: "出行服务"))
                    .font(.caption.bold())
                    .foregroundColor(p.secondaryTextColor)
                Spacer()
                CountdownText(p: p)
                    .font(.title3.monospacedDigit().bold())
                    .foregroundColor(p.tintColor)
            }
            HStack(alignment: .center, spacing: 12) {
                VStack(alignment: .leading, spacing: 6) {
                    RideHailingHeadlineText(p: p, baseColor: p.primaryTextColor)
                        .font(.headline)
                        .lineLimit(2)
                    Text(p.rideTip)
                        .font(.subheadline)
                        .foregroundColor(p.secondaryTextColor)
                        .lineLimit(1)
                }
                .layoutPriority(1)
                Spacer(minLength: 8)
                Image(systemName: p.state.string("carIcon", default: "car.side.fill"))
                    .resizable()
                    .scaledToFit()
                    .frame(width: 48, height: 28)
                    .foregroundColor(p.isLightTheme ? Color(white: 0.25) : .white)
            }
            if let progress = p.progress {
                SimpleProgressBar(value: progress, tint: p.tintColor)
            }
        }
    }
}

@available(iOS 16.1, *)
private struct RideHailingHeadlineText: View {
    let p: LiveStatusPresentation
    let baseColor: Color

    var body: some View {
        let distance = p.state.string("distance")
        let rawEta = p.state.string("eta")
        let eta = (p.isPrivacySensitive && rawEta.contains("¥")) ? "¥**.*" : rawEta
        let suffix = p.state.data["suffix"] ?? "到达"
        let connector = suffix.isEmpty ? " · " : " · 约"
        if !distance.isEmpty && !eta.isEmpty {
            Text(p.state.string("prefix", default: "距终点"))
                .foregroundColor(baseColor)
            + Text(distance)
                .foregroundColor(p.tintColor)
            + Text(connector)
                .foregroundColor(baseColor)
            + Text(eta)
                .foregroundColor(p.tintColor)
            + Text(suffix)
                .foregroundColor(baseColor)
        } else {
            Text(p.title)
                .foregroundColor(baseColor)
        }
    }
}

// MARK: - 7. 公共组件

private struct SimpleProgressBar: View {
    let value: Double
    let tint: Color

    var body: some View {
        let clamped = value.isFinite ? min(max(value, 0.0), 1.0) : 0.0
        let filledSteps = Int((clamped * 20.0).rounded())
        HStack(spacing: 2) {
            ForEach(0..<20, id: \.self) { index in
                RoundedRectangle(cornerRadius: 2)
                    .fill(index < filledSteps ? tint : tint.opacity(0.22))
                    .frame(height: 5)
            }
        }
    }
}

@available(iOS 16.1, *)
private struct CountdownText: View {
    let p: LiveStatusPresentation

    private static let maxCountdownSeconds: TimeInterval = 86_400.0 * 365.0

    private static func placeholder(for remainingSeconds: TimeInterval) -> String {
        guard remainingSeconds.isFinite, remainingSeconds >= 0 else { return "0:00" }
        let bounded = min(remainingSeconds, maxCountdownSeconds)
        let secs = max(0, Int(ceil(bounded)))
        if secs >= 36_000 { return "00:00:00" }
        if secs >= 3_600 { return "0:00:00" }
        if secs >= 600 { return "00:00" }
        return "0:00"
    }

    var body: some View {
        let now = Date()
        if p.state.isPaused || p.state.isTerminal {
            Text(p.shortText)
                .lineLimit(1)
                .fixedSize(horizontal: true, vertical: false)
        } else if let end = p.endTime, end > now,
                  end.timeIntervalSince(now).isFinite,
                  end.timeIntervalSince(now) <= Self.maxCountdownSeconds {
            // Live Activity 中 Text(timerInterval:) 没有固有理想宽度：
            // 直接配合 .fixedSize() 在 iOS 26/27 上会算出 NaN 宽度，导致整张锁屏卡片空白；
            // 不加 fixedSize 又会撑满整行。用隐藏占位文本固定测量宽度，再用 overlay 叠加真实倒计时。
            Text(Self.placeholder(for: end.timeIntervalSince(now)))
                .lineLimit(1)
                .fixedSize(horizontal: true, vertical: false)
                .hidden()
                .accessibilityHidden(true)
                .overlay(alignment: .trailing) {
                    Text(timerInterval: now...end, countsDown: true)
                        .lineLimit(1)
                        .multilineTextAlignment(.trailing)
                }
        } else {
            Text(p.shortText)
                .lineLimit(1)
                .fixedSize(horizontal: true, vertical: false)
        }
    }
}

private struct StatusIcon: View {
    let iconName: String
    let status: String
    let tint: Color
    let size: CGFloat

    var body: some View {
        if !iconName.isEmpty, let uiImage = UIImage(named: iconName) {
            Image(uiImage: uiImage)
                .resizable()
                .scaledToFit()
                .frame(width: size, height: size)
        } else if !iconName.isEmpty, UIImage(systemName: iconName) != nil {
            Image(systemName: iconName)
                .resizable()
                .scaledToFit()
                .frame(width: size, height: size)
                .foregroundColor(effectiveColor)
        } else {
            StatusDot(status: status, tint: tint, size: min(size, 12))
        }
    }

    private var effectiveColor: Color {
        switch status {
        case "ACTIVE": return tint
        case "PAUSED": return .orange
        default: return .gray
        }
    }
}

private struct StatusDot: View {
    let status: String
    var tint: Color = .green
    var size: CGFloat = 12

    var body: some View {
        Circle()
            .fill(color)
            .frame(width: size, height: size)
    }

    private var color: Color {
        switch status {
        case "ACTIVE": return tint
        case "PAUSED": return .orange
        default: return .gray
        }
    }
}

private extension Color {
    init?(hexString: String?) {
        guard let raw = hexString?.trimmingCharacters(in: .whitespacesAndNewlines), !raw.isEmpty else {
            return nil
        }
        let hex = raw.hasPrefix("#") ? String(raw.dropFirst()) : raw
        guard hex.count == 6 || hex.count == 8, let value = UInt64(hex, radix: 16) else {
            return nil
        }
        if hex.count == 6 {
            let r = Double((value >> 16) & 0xFF) / 255.0
            let g = Double((value >> 8) & 0xFF) / 255.0
            let b = Double(value & 0xFF) / 255.0
            self.init(.sRGB, red: r, green: g, blue: b, opacity: 1.0)
        } else {
            let a = Double((value >> 24) & 0xFF) / 255.0
            let r = Double((value >> 16) & 0xFF) / 255.0
            let g = Double((value >> 8) & 0xFF) / 255.0
            let b = Double(value & 0xFF) / 255.0
            self.init(.sRGB, red: r, green: g, blue: b, opacity: a)
        }
    }
}
