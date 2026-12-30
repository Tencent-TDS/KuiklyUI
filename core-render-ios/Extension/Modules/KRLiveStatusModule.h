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

#import "KRBaseModule.h"

NS_ASSUME_NONNULL_BEGIN

/// 系统展示能力分档，与 Kotlin 侧 Capability 常量保持一致
FOUNDATION_EXTERN NSString *const KRLiveStatusCapabilityUnsupported;
FOUNDATION_EXTERN NSString *const KRLiveStatusCapabilityDisabledByUser;
FOUNDATION_EXTERN NSString *const KRLiveStatusCapabilityBaseline;
FOUNDATION_EXTERN NSString *const KRLiveStatusCapabilityEnhanced;

/// 生命周期状态，与 Kotlin 侧 Status 常量保持一致
FOUNDATION_EXTERN NSString *const KRLiveStatusActive;
FOUNDATION_EXTERN NSString *const KRLiveStatusPaused;
FOUNDATION_EXTERN NSString *const KRLiveStatusCompleted;
FOUNDATION_EXTERN NSString *const KRLiveStatusCancelled;
FOUNDATION_EXTERN NSString *const KRLiveStatusFailed;
FOUNDATION_EXTERN NSString *const KRLiveStatusExpired;
FOUNDATION_EXTERN NSString *const KRLiveStatusDismissed;

/// 状态变化广播事件名，页面通过 KRNotifyModule 订阅
FOUNDATION_EXTERN NSString *const KRLiveStatusChangedEventName;
/// APNs Push Token 广播事件名（MVP 透传），携带 activityId 与 pushToken
FOUNDATION_EXTERN NSString *const KRLiveStatusPushTokenEventName;
/// 异步系统调用失败广播事件名，携带 activityId、operation、code、message、revision、rolledBack
FOUNDATION_EXTERN NSString *const KRLiveStatusErrorEventName;

/// ActivityKit ContentState 序列化体积上限（字节）
FOUNDATION_EXTERN const NSUInteger KRLiveStatusMaxContentStateBytes;

/// 常见错误码（与 Kotlin LiveStatusModule 保持一致）
FOUNDATION_EXTERN const NSInteger KRLiveStatusCodeUnsupported;
FOUNDATION_EXTERN const NSInteger KRLiveStatusCodePayloadTooLarge;
FOUNDATION_EXTERN const NSInteger KRLiveStatusCodeNativeError;

@protocol KRLiveStatusProtocol;

/**
 * 跨端实时活动 Module。
 *
 * Store（revision 去重、终态拦截、持久化、对账）在本类内部实现；
 * 系统展示（ActivityKit / 通知）由实现 KRLiveStatusProtocol 的宿主注入。
 * 未注入 handler 时所有方法返回 UNSUPPORTED，不抛异常。
 */
@interface KRLiveStatusModule : KRBaseModule

/**
 * 注入宿主实现。传 nil 可撤销，用于测试或权限被回收的场景。
 */
+ (void)registerLiveStatusHandler:(nullable id<KRLiveStatusProtocol>)handler;

/**
 * 宿主在系统界面检测到用户关闭（如 ActivityKit activityStateUpdates == .dismissed）时调用。
 * 之后同一 activityId 不允许重建。
 */
+ (void)notifyDismissedWithActivityId:(NSString *)activityId;

/**
 * 宿主监听到 ActivityKit pushTokenUpdates 后调用，透传给 Kotlin 侧（MVP）。
 */
+ (void)notifyPushToken:(NSString *)pushToken forActivityId:(NSString *)activityId;

/**
 * 宿主在异步系统展示调用（start / update / end）失败时调用。
 * - operation 为 @"start" 时，Store 会回滚尚未终结的活跃记录，允许调用方重试；
 * - 所有失败都会通过 KRLiveStatusErrorEventName 广播给 Kotlin 侧。
 */
+ (void)notifyFailedWithActivityId:(NSString *)activityId
                         operation:(NSString *)operation
                              code:(NSInteger)code
                           message:(nullable NSString *)message
                          revision:(long long)revision;

/**
 * 宿主在检测到系统侧状态已推进（例如 APNs 直推更新了 ActivityKit ContentState）时调用，
 * 仅在传入 revision 严格大于本地 Store 记录且本地未处于终态时同步覆盖并广播。
 * - 返回 YES 表示 Store 已更新并广播；NO 表示被忽略（未知活动、已终态或 revision 不大于本地）。
 */
+ (BOOL)syncStateWithActivityId:(NSString *)activityId
                         status:(NSString *)status
                       revision:(long long)revision
                           data:(nullable NSDictionary<NSString *, NSString *> *)data;

/**
 * 主动对账：App 回到前台或系统展示状态变化时调用。
 */
+ (void)reconcile;

/**
 * 输出统一前缀 [KRLiveStatus] 的通道日志，供宿主 Adapter 复用，便于联调过滤。
 */
+ (void)log:(NSString *)message;

@end

/**
 * 宿主系统能力实现。
 * - liveStatusPresent / liveStatusEnd 在主线程回调；
 * - liveStatusPresent 传入的 snapshot 会额外携带 @"operation"（@"start" 或 @"update"），
 *   宿主应据此上报 notifyFailedWithActivityId:operation:...，避免按 revision 推断。
 * - liveStatusCapability / liveStatusActiveIds 可能在子线程调用，实现需线程安全；
 * - 实现方不要持有 Kuikly 页面对象。
 */
@protocol KRLiveStatusProtocol <NSObject>

@required

/// 当前设备/系统/用户设置下的能力分档
- (NSString *)liveStatusCapability;

/// 创建或刷新系统展示。snapshot 中的 revision 由 Store 保证单调递增
- (void)liveStatusPresent:(NSDictionary *)snapshot;

/// 结束系统展示，final snapshot 的 status 为终态
- (void)liveStatusEnd:(NSDictionary *)snapshot;

/// 系统中当前仍存在的 activityId 列表，用于进程重建后对账
- (NSArray<NSString *> *)liveStatusActiveIds;

@end

NS_ASSUME_NONNULL_END
