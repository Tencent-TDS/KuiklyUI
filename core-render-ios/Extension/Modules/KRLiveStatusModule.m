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

#import "KRLiveStatusModule.h"
#import "NSObject+KR.h"

NSString *const KRLiveStatusCapabilityUnsupported = @"UNSUPPORTED";
NSString *const KRLiveStatusCapabilityDisabledByUser = @"DISABLED_BY_USER";
NSString *const KRLiveStatusCapabilityBaseline = @"BASELINE";
NSString *const KRLiveStatusCapabilityEnhanced = @"ENHANCED";

NSString *const KRLiveStatusActive = @"ACTIVE";
NSString *const KRLiveStatusPaused = @"PAUSED";
NSString *const KRLiveStatusCompleted = @"COMPLETED";
NSString *const KRLiveStatusCancelled = @"CANCELLED";
NSString *const KRLiveStatusFailed = @"FAILED";
NSString *const KRLiveStatusExpired = @"EXPIRED";
NSString *const KRLiveStatusDismissed = @"DISMISSED";

NSString *const KRLiveStatusChangedEventName = @"kuikly.liveStatus.changed";
NSString *const KRLiveStatusPushTokenEventName = @"kuikly.liveStatus.pushToken";
NSString *const KRLiveStatusErrorEventName = @"kuikly.liveStatus.error";

const NSUInteger KRLiveStatusMaxContentStateBytes = 4096;

const NSInteger KRLiveStatusCodeUnsupported = 2;
const NSInteger KRLiveStatusCodePayloadTooLarge = 6;
const NSInteger KRLiveStatusCodeNativeError = 7;

/// K↔N 通道日志，统一前缀便于过滤：控制台搜索 KRLiveStatus
#define KRLS_LOG(fmt, ...) NSLog(@"[KRLiveStatus]" fmt, ##__VA_ARGS__)

static NSString *const kStoreDefaultsKey = @"com.tencent.kuikly.liveStatus.store";
static NSString *const kPendingCleanupDefaultsKey = @"com.tencent.kuikly.liveStatus.pendingCleanup";
static NSString *const kKeyCode = @"code";
static NSString *const kKeyMessage = @"message";
static NSString *const kKeyCapability = @"capability";
static NSString *const kKeyActivityId = @"activityId";
static NSString *const kKeyRevision = @"revision";
static NSString *const kKeyStatus = @"status";
static NSString *const kKeyExpiresAt = @"expiresAt";
static NSString *const kKeySnapshots = @"snapshots";

// 与 Kotlin LiveStatusModule 的错误码保持一致
static const NSInteger kCodeOK = 0;
static const NSInteger kCodeInvalid = 1;
static const NSInteger kCodeUnsupported = KRLiveStatusCodeUnsupported;
static const NSInteger kCodeStale = 3;
static const NSInteger kCodeTerminal = 4;
static const NSInteger kCodeDismissed = 5;
static const NSInteger kCodePayloadTooLarge = KRLiveStatusCodePayloadTooLarge;

/// 估算与 iOS ActivityKit ContentState 一致的序列化字节数（UTF-8 JSON）
static NSInteger KRLiveStatusContentStateByteCount(NSDictionary *snapshot) {
    NSMutableDictionary<NSString *, NSString *> *normalizedData = [NSMutableDictionary dictionary];
    id rawData = snapshot[@"data"];
    if ([rawData isKindOfClass:[NSDictionary class]]) {
        [(NSDictionary *)rawData enumerateKeysAndObjectsUsingBlock:^(id key, id value, BOOL *stop) {
            if (![key isKindOfClass:[NSString class]] || [value isKindOfClass:[NSNull class]]) {
                return;
            }
            if ([value isKindOfClass:[NSString class]]) {
                normalizedData[key] = value;
            } else if ([value isKindOfClass:[NSNumber class]]) {
                if (CFGetTypeID((__bridge CFTypeRef)value) == CFBooleanGetTypeID()) {
                    normalizedData[key] = [value boolValue] ? @"true" : @"false";
                } else {
                    normalizedData[key] = [(NSNumber *)value stringValue];
                }
            } else {
                normalizedData[key] = [value description];
            }
        }];
    }
    NSDictionary *state = @{
        kKeyStatus: [snapshot[kKeyStatus] isKindOfClass:[NSString class]] ? snapshot[kKeyStatus] : KRLiveStatusActive,
        kKeyRevision: [snapshot[kKeyRevision] isKindOfClass:[NSNumber class]] ? snapshot[kKeyRevision] : @0,
        @"data": normalizedData,
    };
    if (![NSJSONSerialization isValidJSONObject:state]) {
        return -1;
    }
    NSError *error = nil;
    NSData *encoded = [NSJSONSerialization dataWithJSONObject:state options:0 error:&error];
    if (error || !encoded) {
        return -1;
    }
    return (NSInteger)encoded.length;
}

static BOOL KRLiveStatusIsTerminal(NSString *status) {
    return [status isEqualToString:KRLiveStatusCompleted] ||
           [status isEqualToString:KRLiveStatusCancelled] ||
           [status isEqualToString:KRLiveStatusFailed] ||
           [status isEqualToString:KRLiveStatusExpired] ||
           [status isEqualToString:KRLiveStatusDismissed];
}

static NSDictionary *KRLiveStatusResult(NSInteger code, NSString *message, NSString *capability) {
    return @{
        kKeyCode: @(code),
        kKeyMessage: message ?: @"",
        kKeyCapability: capability ?: KRLiveStatusCapabilityUnsupported,
    };
}

#pragma mark - Store

/**
 * 实时活动状态存储。
 *
 * 规则（与 spec 一致）：
 * - revision 必须严格大于已存值，否则忽略；
 * - 进入终态后忽略所有非终态更新；
 * - DISMISSED 之后不允许用同一 activityId 重建；
 * - 使用 NSUserDefaults 持久化，App 冷启动后可恢复。
 */
@interface KRLiveStatusStore : NSObject

@property (nonatomic, weak, nullable) id<KRLiveStatusProtocol> handler;

+ (instancetype)sharedInstance;

- (NSString *)capability;
- (NSDictionary *)start:(NSDictionary *)snapshot;
- (NSDictionary *)update:(NSDictionary *)snapshot;
- (NSDictionary *)end:(NSDictionary *)snapshot;
- (NSDictionary *)endAll:(NSDictionary *)params;
- (NSArray<NSDictionary *> *)activeSnapshots;

/// 用户从系统界面关闭时由宿主调用
- (void)markDismissed:(NSString *)activityId;

/// 宿主在检测到系统侧状态已推进（如 APNs 直推）时同步回 Store
- (BOOL)syncStateWithActivityId:(NSString *)activityId
                         status:(NSString *)status
                       revision:(long long)revision
                           data:(nullable NSDictionary<NSString *, NSString *> *)data;

/// 宿主异步系统调用失败时由宿主调用（start 失败会回滚 Store 记录）
- (void)handleFailureWithActivityId:(NSString *)activityId
                          operation:(NSString *)operation
                               code:(NSInteger)code
                            message:(NSString *)message
                           revision:(long long)revision;

/// 进程重建或回到前台后对账：清理已消失的系统展示，标记过期活动
- (void)reconcile;

@end

@implementation KRLiveStatusStore {
    NSMutableDictionary<NSString *, NSMutableDictionary *> *_records;
    NSMutableSet<NSString *> *_pendingCleanupIds;
    dispatch_source_t _expiryTimer;
    NSRecursiveLock *_lock;
}

+ (instancetype)sharedInstance {
    static KRLiveStatusStore *instance = nil;
    static dispatch_once_t onceToken;
    dispatch_once(&onceToken, ^{
        instance = [[KRLiveStatusStore alloc] init];
    });
    return instance;
}

- (instancetype)init {
    self = [super init];
    if (self) {
        _lock = [[NSRecursiveLock alloc] init];
        [self loadRecords];
    }
    return self;
}

- (void)loadRecords {
    _records = [NSMutableDictionary dictionary];
    _pendingCleanupIds = [NSMutableSet set];
    NSArray *pendingList = [[NSUserDefaults standardUserDefaults] arrayForKey:kPendingCleanupDefaultsKey];
    for (id item in pendingList) {
        if ([item isKindOfClass:[NSString class]] && [(NSString *)item length] > 0) {
            [_pendingCleanupIds addObject:item];
        }
    }
    NSString *stored = [[NSUserDefaults standardUserDefaults] stringForKey:kStoreDefaultsKey];
    NSData *data = [stored dataUsingEncoding:NSUTF8StringEncoding];
    if (!data) {
        KRLS_LOG(@"[Store] loaded records=0 pendingCleanup=%lu", (unsigned long)_pendingCleanupIds.count);
        return;
    }
    id parsed = [NSJSONSerialization JSONObjectWithData:data options:0 error:nil];
    if (![parsed isKindOfClass:[NSDictionary class]]) {
        KRLS_LOG(@"[Store] load failed: invalid json pendingCleanup=%lu", (unsigned long)_pendingCleanupIds.count);
        return;
    }
    [(NSDictionary *)parsed enumerateKeysAndObjectsUsingBlock:^(id key, id value, BOOL *stop) {
        if ([key isKindOfClass:[NSString class]] && [value isKindOfClass:[NSDictionary class]]) {
            self->_records[key] = [value mutableCopy];
        }
    }];
    [_lock lock];
    [self scheduleNextExpiryLocked];
    [_lock unlock];
    KRLS_LOG(@"[Store] loaded records=%lu pendingCleanup=%lu",
             (unsigned long)_records.count, (unsigned long)_pendingCleanupIds.count);
}

- (void)persistPendingCleanupIdsLocked {
    if (_pendingCleanupIds.count == 0) {
        [[NSUserDefaults standardUserDefaults] removeObjectForKey:kPendingCleanupDefaultsKey];
    } else {
        [[NSUserDefaults standardUserDefaults] setObject:_pendingCleanupIds.allObjects forKey:kPendingCleanupDefaultsKey];
    }
}

- (void)scheduleNextExpiryLocked {
    if (_expiryTimer) {
        dispatch_source_cancel(_expiryTimer);
        _expiryTimer = nil;
    }
    NSTimeInterval nowMs = [[NSDate date] timeIntervalSince1970] * 1000.0;
    double earliestMs = 0;
    for (NSDictionary *record in _records.allValues) {
        if (KRLiveStatusIsTerminal(record[kKeyStatus])) {
            continue;
        }
        NSNumber *expiresAt = record[kKeyExpiresAt];
        if (![expiresAt isKindOfClass:[NSNumber class]]) {
            continue;
        }
        double exp = [expiresAt doubleValue];
        if (exp <= 0) {
            continue;
        }
        if (earliestMs <= 0 || exp < earliestMs) {
            earliestMs = exp;
        }
    }
    if (earliestMs <= 0) {
        return;
    }
    double delaySec = MAX(0.0, (earliestMs - nowMs) / 1000.0);
    // 单次可取消主线程定时器，确保前台空闲到点自动过期
    dispatch_source_t timer = dispatch_source_create(DISPATCH_SOURCE_TYPE_TIMER, 0, 0, dispatch_get_main_queue());
    if (!timer) {
        return;
    }
    __weak typeof(self) weakSelf = self;
    dispatch_time_t fireTime = dispatch_time(DISPATCH_TIME_NOW, (int64_t)(delaySec * NSEC_PER_SEC));
    dispatch_source_set_timer(timer, fireTime, DISPATCH_TIME_FOREVER, (uint64_t)(0.1 * NSEC_PER_SEC));
    dispatch_source_set_event_handler(timer, ^{
        __strong typeof(weakSelf) strongSelf = weakSelf;
        if (!strongSelf) {
            return;
        }
        [strongSelf expireDueRecords];
    });
    _expiryTimer = timer;
    dispatch_resume(timer);
}

- (void)expireDueRecords {
    NSMutableArray<NSDictionary *> *expiredSnapshots = [NSMutableArray array];
    NSTimeInterval now = [[NSDate date] timeIntervalSince1970] * 1000.0;
    BOOL hasHandler = (self.handler != nil);
    [_lock lock];
    for (NSMutableDictionary *record in _records.allValues) {
        NSDictionary *expiredSnapshot = nil;
        if ([self expireRecordIfNeededLocked:record now:now outSnapshot:&expiredSnapshot]) {
            if (expiredSnapshot) {
                [expiredSnapshots addObject:expiredSnapshot];
                if ([expiredSnapshot[kKeyActivityId] isKindOfClass:[NSString class]]) {
                    [_pendingCleanupIds addObject:expiredSnapshot[kKeyActivityId]];
                }
            }
        }
    }
    if (expiredSnapshots.count > 0) {
        [self persistPendingCleanupIdsLocked];
        [self persistRecords];
    }
    [self scheduleNextExpiryLocked];
    [_lock unlock];
    for (NSDictionary *snapshot in expiredSnapshots) {
        KRLS_LOG(@"[Store] timer expired id=%@ rev=%@ hasHandler=%d",
                 snapshot[kKeyActivityId], snapshot[kKeyRevision], hasHandler);
        if (hasHandler) {
            [self endSnapshot:snapshot];
        }
        [self broadcast:snapshot];
    }
}

static const NSUInteger kMaxTerminalRecords = 20;

// 以 JSON 字符串持久化：快照来自 JSON，可能含 NSNull，直接写 plist 会崩溃
- (void)persistRecords {
    [self pruneTerminalRecordsIfNeeded];
    NSDictionary *records = [_records copy];
    if (![NSJSONSerialization isValidJSONObject:records]) {
        KRLS_LOG(@"[Store] persist skipped: invalid json object");
        return;
    }
    NSData *data = [NSJSONSerialization dataWithJSONObject:records options:0 error:nil];
    NSString *json = data ? [[NSString alloc] initWithData:data encoding:NSUTF8StringEncoding] : nil;
    if (json) {
        [[NSUserDefaults standardUserDefaults] setObject:json forKey:kStoreDefaultsKey];
    }
}

/// 限制已终结历史记录的存储上限，避免长期运行导致 NSUserDefaults 膨胀
- (void)pruneTerminalRecordsIfNeeded {
    NSMutableArray<NSString *> *terminalIds = [NSMutableArray array];
    for (NSString *activityId in _records.allKeys) {
        NSDictionary *record = _records[activityId];
        if (KRLiveStatusIsTerminal(record[kKeyStatus])) {
            [terminalIds addObject:activityId];
        }
    }
    if (terminalIds.count <= kMaxTerminalRecords) {
        return;
    }
    // 已知取舍：为控制持久化上限，超出 20 条的终态记录按「非 DISMISSED 优先、expiresAt 升序」淘汰；
    // 若 DISMISSED 记录本身也超过 20 条，最早的 DISMISSED 记录仍会被清理，届时对应 activityId 的防重建拦截失效。
    [terminalIds sortUsingComparator:^NSComparisonResult(NSString *idA, NSString *idB) {
        BOOL dismissedA = [self->_records[idA][kKeyStatus] isEqualToString:KRLiveStatusDismissed];
        BOOL dismissedB = [self->_records[idB][kKeyStatus] isEqualToString:KRLiveStatusDismissed];
        if (dismissedA != dismissedB) {
            return dismissedA ? NSOrderedDescending : NSOrderedAscending;
        }
        long long expA = [self->_records[idA][kKeyExpiresAt] longLongValue];
        long long expB = [self->_records[idB][kKeyExpiresAt] longLongValue];
        if (expA == expB) {
            return [idA compare:idB];
        }
        return expA < expB ? NSOrderedAscending : NSOrderedDescending;
    }];
    NSUInteger removeCount = terminalIds.count - kMaxTerminalRecords;
    for (NSUInteger i = 0; i < removeCount; i++) {
        [_records removeObjectForKey:terminalIds[i]];
    }
}

- (NSString *)capability {
    id<KRLiveStatusProtocol> handler = self.handler;
    if (!handler) {
        return KRLiveStatusCapabilityUnsupported;
    }
    NSString *capability = [handler liveStatusCapability];
    return capability.length > 0 ? capability : KRLiveStatusCapabilityUnsupported;
}

#pragma mark public（带决策日志）

- (NSDictionary *)start:(NSDictionary *)snapshot {
    NSString *stored = [self storedDescription:snapshot[kKeyActivityId]];
    NSDictionary *result = [self p_start:snapshot];
    [self logDecision:@"start" snapshot:snapshot stored:stored result:result];
    return result;
}

- (NSDictionary *)update:(NSDictionary *)snapshot {
    NSString *stored = [self storedDescription:snapshot[kKeyActivityId]];
    NSDictionary *result = [self p_update:snapshot];
    [self logDecision:@"update" snapshot:snapshot stored:stored result:result];
    return result;
}

- (NSDictionary *)end:(NSDictionary *)snapshot {
    NSString *stored = [self storedDescription:snapshot[kKeyActivityId]];
    NSDictionary *result = [self p_end:snapshot];
    [self logDecision:@"end" snapshot:snapshot stored:stored result:result];
    return result;
}

- (BOOL)expireRecordIfNeededLocked:(NSMutableDictionary *)record
                               now:(NSTimeInterval)now
                       outSnapshot:(NSDictionary * _Nullable * _Nullable)outSnapshot {
    NSString *status = record[kKeyStatus];
    if (KRLiveStatusIsTerminal(status)) {
        return NO;
    }
    NSNumber *expiresAt = record[kKeyExpiresAt];
    BOOL expired = [expiresAt isKindOfClass:[NSNumber class]] && [expiresAt longLongValue] > 0 && [expiresAt longLongValue] < now;
    if (!expired) {
        return NO;
    }
    record[kKeyStatus] = KRLiveStatusExpired;
    record[kKeyRevision] = @([record[kKeyRevision] longLongValue] + 1);
    if (outSnapshot) {
        *outSnapshot = [record copy];
    }
    return YES;
}

- (NSDictionary *)endAll:(NSDictionary *)params {
    NSString *requestedStatus = params[kKeyStatus];
    NSString *finalStatus = KRLiveStatusIsTerminal(requestedStatus) ? requestedStatus : KRLiveStatusCancelled;
    NSMutableArray<NSDictionary *> *endedSnapshots = [NSMutableArray array];
    BOOL hasHandler = (self.handler != nil);
    NSUInteger pendingCount = 0;

    [_lock lock];
    for (NSString *activityId in _records.allKeys) {
        NSMutableDictionary *record = _records[activityId];
        if (KRLiveStatusIsTerminal(record[kKeyStatus])) {
            continue;
        }
        record[kKeyRevision] = @([record[kKeyRevision] longLongValue] + 1);
        record[kKeyStatus] = finalStatus;
        [endedSnapshots addObject:[record copy]];
        // 无论当前是否有 handler，都先持久化待清理编号，确认系统移除后才在 reconcile 中清除
        [_pendingCleanupIds addObject:activityId];
    }
    if (endedSnapshots.count > 0) {
        [self persistPendingCleanupIdsLocked];
        [self persistRecords];
    }
    pendingCount = _pendingCleanupIds.count;
    [self scheduleNextExpiryLocked];
    [_lock unlock];

    KRLS_LOG(@"[Store] endAll status=%@ ended=%lu hasHandler=%d pendingCleanup=%lu",
             finalStatus, (unsigned long)endedSnapshots.count, hasHandler, (unsigned long)pendingCount);
    for (NSDictionary *snapshot in endedSnapshots) {
        if (hasHandler) {
            [self endSnapshot:snapshot];
        }
        [self broadcast:snapshot];
    }
    if (!hasHandler && pendingCount > 0) {
        return KRLiveStatusResult(kCodeUnsupported,
                                  @"no live status handler; pending system cleanup saved",
                                  [self capability]);
    }
    return KRLiveStatusResult(kCodeOK, @"", [self capability]);
}

- (NSArray<NSDictionary *> *)activeSnapshots {
    [_lock lock];
    NSMutableArray<NSDictionary *> *result = [NSMutableArray array];
    NSMutableArray<NSDictionary *> *expiredSnapshots = [NSMutableArray array];
    NSMutableArray<NSString *> *summary = [NSMutableArray array];
    NSTimeInterval now = [[NSDate date] timeIntervalSince1970] * 1000.0;
    for (NSMutableDictionary *record in _records.allValues) {
        if (KRLiveStatusIsTerminal(record[kKeyStatus])) {
            continue;
        }
        NSDictionary *expiredSnapshot = nil;
        if ([self expireRecordIfNeededLocked:record now:now outSnapshot:&expiredSnapshot]) {
            if (expiredSnapshot) {
                [expiredSnapshots addObject:expiredSnapshot];
            }
            continue;
        }
        [result addObject:[record copy]];
        [summary addObject:[NSString stringWithFormat:@"%@@%@/%@", record[kKeyActivityId], record[kKeyRevision], record[kKeyStatus]]];
    }
    if (expiredSnapshots.count > 0) {
        for (NSDictionary *snapshot in expiredSnapshots) {
            if ([snapshot[kKeyActivityId] isKindOfClass:[NSString class]]) {
                [_pendingCleanupIds addObject:snapshot[kKeyActivityId]];
            }
        }
        [self persistPendingCleanupIdsLocked];
        [self persistRecords];
        [self scheduleNextExpiryLocked];
    }
    NSUInteger total = _records.count;
    BOOL hasHandler = (self.handler != nil);
    [_lock unlock];
    for (NSDictionary *snapshot in expiredSnapshots) {
        KRLS_LOG(@"[Store] list expired id=%@ rev=%@ hasHandler=%d",
                 snapshot[kKeyActivityId], snapshot[kKeyRevision], hasHandler);
        if (hasHandler) {
            [self endSnapshot:snapshot];
        }
        [self broadcast:snapshot];
    }
    KRLS_LOG(@"[Store] list records=%lu active=%lu expired=%lu [%@]",
             (unsigned long)total, (unsigned long)result.count, (unsigned long)expiredSnapshots.count,
             [summary componentsJoinedByString:@","]);
    return result;
}

- (void)markDismissed:(NSString *)activityId {
    if (activityId.length == 0) {
        return;
    }
    [_lock lock];
    NSMutableDictionary *record = _records[activityId];
    if (!record || KRLiveStatusIsTerminal(record[kKeyStatus])) {
        NSString *current = record ? record[kKeyStatus] : @"none";
        [_lock unlock];
        KRLS_LOG(@"[System] dismissed id=%@ ignored (record=%@)", activityId, current);
        return;
    }
    NSString *from = record[kKeyStatus];
    record[kKeyStatus] = KRLiveStatusDismissed;
    record[kKeyRevision] = @([record[kKeyRevision] longLongValue] + 1);
    NSDictionary *snapshot = [record copy];
    [self persistRecords];
    [_lock unlock];

    KRLS_LOG(@"[System] dismissed id=%@ %@->DISMISSED rev=%@", activityId, from, snapshot[kKeyRevision]);
    [self broadcast:snapshot];
}

- (BOOL)syncStateWithActivityId:(NSString *)activityId
                         status:(NSString *)status
                       revision:(long long)revision
                           data:(nullable NSDictionary<NSString *, NSString *> *)data {
    if (activityId.length == 0 || status.length == 0 || revision <= 0) {
        return NO;
    }
    [_lock lock];
    NSMutableDictionary *record = _records[activityId];
    if (!record || KRLiveStatusIsTerminal(record[kKeyStatus])) {
        [_lock unlock];
        return NO;
    }
    long long storedRev = [record[kKeyRevision] longLongValue];
    if (revision <= storedRev) {
        [_lock unlock];
        return NO;
    }
    record[kKeyStatus] = status;
    record[kKeyRevision] = @(revision);
    if ([data isKindOfClass:[NSDictionary class]]) {
        record[@"data"] = [data mutableCopy];
    }
    NSDictionary *snapshot = [record copy];
    [self persistRecords];
    [_lock unlock];

    KRLS_LOG(@"[System] syncState id=%@ status=%@ rev=%lld (prev=%lld) dataKeys=%lu",
             activityId, status, revision, storedRev, (unsigned long)data.count);
    [self broadcast:snapshot];
    return YES;
}

- (void)handleFailureWithActivityId:(NSString *)activityId
                          operation:(NSString *)operation
                               code:(NSInteger)code
                            message:(NSString *)message
                           revision:(long long)revision {
    if (activityId.length == 0) {
        return;
    }
    NSString *op = operation.length > 0 ? operation : @"unknown";
    BOOL rolledBack = NO;
    if ([op isEqualToString:@"start"]) {
        [_lock lock];
        NSMutableDictionary *record = _records[activityId];
        if (record && !KRLiveStatusIsTerminal(record[kKeyStatus])) {
            [_records removeObjectForKey:activityId];
            [self persistRecords];
            rolledBack = YES;
        }
        [_lock unlock];
    }
    NSDictionary *payload = @{
        kKeyActivityId: activityId,
        @"operation": op,
        kKeyCode: @(code),
        kKeyMessage: message ?: @"",
        kKeyRevision: @(revision),
        @"rolledBack": @(rolledBack),
    };
    KRLS_LOG(@"[System] failed id=%@ op=%@ code=%ld rev=%lld rolledBack=%@ msg=%@",
             activityId, op, (long)code, revision, rolledBack ? @"YES" : @"NO", message ?: @"");
    dispatch_async(dispatch_get_main_queue(), ^{
        [[NSNotificationCenter defaultCenter] postNotificationName:KRLiveStatusErrorEventName
                                                            object:nil
                                                          userInfo:payload];
    });
}

- (void)reconcile {
    // 统一在主队列排队执行，保证与 presentSnapshot: 的主队列派发严格 FIFO，消除新建活动未入系统列表的竞态窗口
    dispatch_async(dispatch_get_main_queue(), ^{
        id<KRLiveStatusProtocol> handler = self.handler;
        if (!handler) {
            KRLS_LOG(@"[Reconcile] skip: no handler");
            return;
        }
        NSArray<NSString *> *systemIds = [handler liveStatusActiveIds] ?: @[];
        NSSet<NSString *> *activeIds = [NSSet setWithArray:systemIds];
        NSTimeInterval now = [[NSDate date] timeIntervalSince1970] * 1000.0;
        NSMutableArray<NSDictionary *> *changes = [NSMutableArray array];
        NSMutableArray<NSDictionary *> *staleSystemTerminals = [NSMutableArray array];
        NSMutableSet<NSString *> *cleanupIdsSeen = [NSMutableSet set];

        [self->_lock lock];
        // 1. 先处理独立持久化的待清理队列（不受 20 条终态裁剪影响）
        BOOL pendingChanged = NO;
        for (NSString *pendingId in self->_pendingCleanupIds.allObjects) {
            if ([activeIds containsObject:pendingId]) {
                NSDictionary *existing = self->_records[pendingId];
                NSDictionary *cleanupSnapshot = existing ? [existing copy] : @{
                    kKeyActivityId: pendingId,
                    kKeyStatus: KRLiveStatusCancelled,
                    kKeyRevision: @0,
                };
                [staleSystemTerminals addObject:cleanupSnapshot];
                [cleanupIdsSeen addObject:pendingId];
            } else {
                [self->_pendingCleanupIds removeObject:pendingId];
                pendingChanged = YES;
            }
        }
        if (pendingChanged) {
            [self persistPendingCleanupIdsLocked];
        }
        // 2. 再遍历本地记录，检查终态残留、到期和系统侧已划掉
        for (NSString *activityId in self->_records.allKeys) {
            NSMutableDictionary *record = self->_records[activityId];
            NSString *status = record[kKeyStatus];
            if (KRLiveStatusIsTerminal(status)) {
                if ([activeIds containsObject:activityId] && ![cleanupIdsSeen containsObject:activityId]) {
                    [staleSystemTerminals addObject:[record copy]];
                    [cleanupIdsSeen addObject:activityId];
                }
                continue;
            }
            NSDictionary *expiredSnapshot = nil;
            if ([self expireRecordIfNeededLocked:record now:now outSnapshot:&expiredSnapshot]) {
                if (expiredSnapshot) {
                    if ([activeIds containsObject:activityId]) {
                        [self->_pendingCleanupIds addObject:activityId];
                        [self persistPendingCleanupIdsLocked];
                    }
                    [changes addObject:expiredSnapshot];
                    KRLS_LOG(@"[Reconcile] id=%@ %@->%@ rev=%@",
                             activityId, status, KRLiveStatusExpired, record[kKeyRevision]);
                }
                continue;
            }
            if (![activeIds containsObject:activityId]) {
                // Store 中有、系统中没有：视为用户已关闭
                record[kKeyStatus] = KRLiveStatusDismissed;
                record[kKeyRevision] = @([record[kKeyRevision] longLongValue] + 1);
                [changes addObject:[record copy]];
                KRLS_LOG(@"[Reconcile] id=%@ %@->%@ rev=%@",
                         activityId, status, KRLiveStatusDismissed, record[kKeyRevision]);
            }
        }
        NSUInteger total = self->_records.count;
        NSUInteger pendingLeft = self->_pendingCleanupIds.count;
        if (changes.count > 0) {
            [self persistRecords];
        }
        [self scheduleNextExpiryLocked];
        [self->_lock unlock];
        KRLS_LOG(@"[Reconcile] done records=%lu system=%lu changes=%lu cleanup=%lu pendingLeft=%lu",
                 (unsigned long)total, (unsigned long)systemIds.count,
                 (unsigned long)changes.count, (unsigned long)staleSystemTerminals.count,
                 (unsigned long)pendingLeft);

        for (NSDictionary *snapshot in changes) {
            NSString *status = snapshot[kKeyStatus];
            if ([status isEqualToString:KRLiveStatusExpired]) {
                [self endSnapshot:snapshot];
            }
            [self broadcast:snapshot];
        }
        for (NSDictionary *snapshot in staleSystemTerminals) {
            KRLS_LOG(@"[Reconcile] cleanup stale system activity id=%@ status=%@ rev=%@",
                     snapshot[kKeyActivityId], snapshot[kKeyStatus], snapshot[kKeyRevision]);
            [self endSnapshot:snapshot];
        }
    });
}

#pragma mark private（规则实现）

- (NSDictionary *)p_start:(NSDictionary *)snapshot {
    if (!self.handler) {
        return KRLiveStatusResult(kCodeUnsupported, @"no live status handler", KRLiveStatusCapabilityUnsupported);
    }
    NSString *cap = [self capability];
    if (![cap isEqualToString:KRLiveStatusCapabilityBaseline] &&
        ![cap isEqualToString:KRLiveStatusCapabilityEnhanced]) {
        KRLS_LOG(@"[Store] start blocked by capability gate: %@", cap);
        return KRLiveStatusResult(kCodeUnsupported, @"live status disabled or unsupported", cap);
    }
    NSString *activityId = snapshot[kKeyActivityId];
    NSNumber *revision = snapshot[kKeyRevision];
    if (![activityId isKindOfClass:[NSString class]] || activityId.length == 0 ||
        ![revision isKindOfClass:[NSNumber class]] || [revision longLongValue] <= 0) {
        return KRLiveStatusResult(kCodeInvalid, @"invalid snapshot", [self capability]);
    }
    [_lock lock];
    if ([_pendingCleanupIds containsObject:activityId]) {
        [_lock unlock];
        return KRLiveStatusResult(kCodeTerminal, @"activity pending system cleanup", [self capability]);
    }
    NSMutableDictionary *record = _records[activityId];
    if (record) {
        NSString *status = record[kKeyStatus];
        [_lock unlock];
        if ([status isEqualToString:KRLiveStatusDismissed]) {
            return KRLiveStatusResult(kCodeDismissed, @"activity was dismissed", [self capability]);
        }
        if (KRLiveStatusIsTerminal(status)) {
            return KRLiveStatusResult(kCodeTerminal, @"activity already terminal", [self capability]);
        }
        // 已存在且仍活跃：按 update 处理，保证幂等
        return [self p_update:snapshot];
    }
    NSInteger byteCount = KRLiveStatusContentStateByteCount(snapshot);
    if (byteCount < 0) {
        [_lock unlock];
        return KRLiveStatusResult(kCodeInvalid, @"content state is not serializable", [self capability]);
    }
    if ((NSUInteger)byteCount > KRLiveStatusMaxContentStateBytes) {
        [_lock unlock];
        NSString *msg = [NSString stringWithFormat:@"content state exceeds %lu bytes (actual=%ld)",
                         (unsigned long)KRLiveStatusMaxContentStateBytes, (long)byteCount];
        return KRLiveStatusResult(kCodePayloadTooLarge, msg, [self capability]);
    }
    _records[activityId] = [snapshot mutableCopy];
    [self persistRecords];
    [self scheduleNextExpiryLocked];
    [_lock unlock];

    [self presentSnapshot:snapshot operation:@"start"];
    [self broadcast:snapshot];
    return KRLiveStatusResult(kCodeOK, @"", [self capability]);
}

- (NSDictionary *)p_update:(NSDictionary *)snapshot {
    NSString *activityId = snapshot[kKeyActivityId];
    NSNumber *revision = snapshot[kKeyRevision];
    if (![activityId isKindOfClass:[NSString class]] || activityId.length == 0 ||
        ![revision isKindOfClass:[NSNumber class]]) {
        return KRLiveStatusResult(kCodeInvalid, @"invalid snapshot", [self capability]);
    }
    [_lock lock];
    NSMutableDictionary *record = _records[activityId];
    if (!record) {
        [_lock unlock];
        return KRLiveStatusResult(kCodeInvalid, @"activity not started", [self capability]);
    }
    NSTimeInterval now = [[NSDate date] timeIntervalSince1970] * 1000.0;
    NSDictionary *expiredSnapshot = nil;
    if ([self expireRecordIfNeededLocked:record now:now outSnapshot:&expiredSnapshot]) {
        BOOL hasHandler = (self.handler != nil);
        if ([expiredSnapshot[kKeyActivityId] isKindOfClass:[NSString class]]) {
            [_pendingCleanupIds addObject:expiredSnapshot[kKeyActivityId]];
            [self persistPendingCleanupIdsLocked];
        }
        [self persistRecords];
        [self scheduleNextExpiryLocked];
        [_lock unlock];
        if (expiredSnapshot) {
            if (hasHandler) {
                [self endSnapshot:expiredSnapshot];
            }
            [self broadcast:expiredSnapshot];
        }
        return KRLiveStatusResult(kCodeTerminal, @"activity already expired", [self capability]);
    }
    if ([revision longLongValue] <= [record[kKeyRevision] longLongValue]) {
        [_lock unlock];
        return KRLiveStatusResult(kCodeStale, @"stale revision", [self capability]);
    }
    NSString *status = record[kKeyStatus];
    BOOL isPatch = [snapshot[@"patchMode"] boolValue];
    NSMutableDictionary *nextRecord;
    if (isPatch) {
        nextRecord = [record mutableCopy];
        [snapshot enumerateKeysAndObjectsUsingBlock:^(id key, id obj, BOOL *stop) {
            if ([key isEqualToString:@"patchMode"]) {
                return;
            }
            if ([key isEqualToString:@"data"] &&
                [obj isKindOfClass:[NSDictionary class]] &&
                [nextRecord[key] isKindOfClass:[NSDictionary class]]) {
                NSMutableDictionary *mergedDict = [nextRecord[key] mutableCopy];
                [mergedDict addEntriesFromDictionary:(NSDictionary *)obj];
                nextRecord[key] = mergedDict;
            } else {
                nextRecord[key] = obj;
            }
        }];
    } else {
        nextRecord = [snapshot mutableCopy];
        // 全量更新若未显式重传 deepLink / expiresAt / relevanceScore / enableRemoteUpdates，
        // 保留首次 start 时的配置，避免 list() 恢复首帧时丢失路由与调度权重
        if (!nextRecord[@"deepLink"] && record[@"deepLink"]) {
            nextRecord[@"deepLink"] = record[@"deepLink"];
        }
        if ((![nextRecord[kKeyExpiresAt] isKindOfClass:[NSNumber class]] || [nextRecord[kKeyExpiresAt] longLongValue] <= 0) &&
            record[kKeyExpiresAt]) {
            nextRecord[kKeyExpiresAt] = record[kKeyExpiresAt];
        }
        if (!nextRecord[@"relevanceScore"] && record[@"relevanceScore"]) {
            nextRecord[@"relevanceScore"] = record[@"relevanceScore"];
        }
        if (!nextRecord[@"enableRemoteUpdates"] && record[@"enableRemoteUpdates"]) {
            nextRecord[@"enableRemoteUpdates"] = record[@"enableRemoteUpdates"];
        }
    }
    if (KRLiveStatusIsTerminal(status)) {
        [_lock unlock];
        return KRLiveStatusResult(kCodeTerminal, @"activity already terminal", [self capability]);
    }
    NSString *newStatus = nextRecord[kKeyStatus] ?: KRLiveStatusActive;
    if (!KRLiveStatusIsTerminal(newStatus)) {
        NSInteger byteCount = KRLiveStatusContentStateByteCount(nextRecord);
        if (byteCount < 0) {
            [_lock unlock];
            return KRLiveStatusResult(kCodeInvalid, @"content state is not serializable", [self capability]);
        }
        if ((NSUInteger)byteCount > KRLiveStatusMaxContentStateBytes) {
            [_lock unlock];
            NSString *msg = [NSString stringWithFormat:@"content state exceeds %lu bytes (actual=%ld)",
                             (unsigned long)KRLiveStatusMaxContentStateBytes, (long)byteCount];
            return KRLiveStatusResult(kCodePayloadTooLarge, msg, [self capability]);
        }
    }
    NSDictionary *transientAlert = [snapshot[@"alert"] isKindOfClass:[NSDictionary class]] ? snapshot[@"alert"] : nil;
    [nextRecord removeObjectForKey:@"alert"];
    _records[activityId] = nextRecord;
    NSMutableDictionary *presentPayload = [nextRecord mutableCopy];
    if (transientAlert) {
        presentPayload[@"alert"] = transientAlert;
    }
    NSDictionary *finalSnapshot = [nextRecord copy];
    BOOL isEnding = KRLiveStatusIsTerminal(newStatus);
    BOOL hasHandler = (self.handler != nil);
    if (isEnding) {
        [_pendingCleanupIds addObject:activityId];
        [self persistPendingCleanupIdsLocked];
    }
    [self persistRecords];
    [self scheduleNextExpiryLocked];
    [_lock unlock];

    if (isEnding) {
        if (hasHandler) {
            [self endSnapshot:finalSnapshot];
        }
        [self broadcast:finalSnapshot];
        if (!hasHandler) {
            return KRLiveStatusResult(kCodeUnsupported,
                                      @"no live status handler; pending system cleanup saved",
                                      [self capability]);
        }
    } else {
        [self presentSnapshot:[presentPayload copy] operation:@"update"];
        [self broadcast:finalSnapshot];
    }
    return KRLiveStatusResult(kCodeOK, @"", [self capability]);
}

- (NSDictionary *)p_end:(NSDictionary *)snapshot {
    NSString *activityId = snapshot[kKeyActivityId];
    if (![activityId isKindOfClass:[NSString class]] || activityId.length == 0) {
        return KRLiveStatusResult(kCodeInvalid, @"invalid snapshot", [self capability]);
    }
    [_lock lock];
    NSMutableDictionary *record = _records[activityId];
    if (!record) {
        [_lock unlock];
        return KRLiveStatusResult(kCodeInvalid, @"activity not started", [self capability]);
    }
    if (KRLiveStatusIsTerminal(record[kKeyStatus])) {
        [_lock unlock];
        return KRLiveStatusResult(kCodeTerminal, @"activity already terminal", [self capability]);
    }
    NSNumber *revision = snapshot[kKeyRevision];
    if ([revision isKindOfClass:[NSNumber class]] && [revision longLongValue] <= [record[kKeyRevision] longLongValue]) {
        [_lock unlock];
        return KRLiveStatusResult(kCodeStale, @"stale revision", [self capability]);
    }
    NSMutableDictionary *finalSnapshot = [record mutableCopy];
    if ([revision isKindOfClass:[NSNumber class]]) {
        finalSnapshot[kKeyRevision] = revision;
    }
    NSString *status = snapshot[kKeyStatus];
    finalSnapshot[kKeyStatus] = KRLiveStatusIsTerminal(status) ? status : KRLiveStatusCompleted;
    _records[activityId] = finalSnapshot;
    BOOL hasHandler = (self.handler != nil);
    [_pendingCleanupIds addObject:activityId];
    [self persistPendingCleanupIdsLocked];
    [self persistRecords];
    [self scheduleNextExpiryLocked];
    [_lock unlock];

    if (hasHandler) {
        [self endSnapshot:finalSnapshot];
    }
    [self broadcast:finalSnapshot];
    if (!hasHandler) {
        return KRLiveStatusResult(kCodeUnsupported,
                                  @"no live status handler; pending system cleanup saved",
                                  [self capability]);
    }
    return KRLiveStatusResult(kCodeOK, @"", [self capability]);
}

- (NSString *)storedDescription:(id)activityId {
    if (![activityId isKindOfClass:[NSString class]]) {
        return @"none";
    }
    [_lock lock];
    NSDictionary *record = _records[activityId];
    NSString *desc = record ? [NSString stringWithFormat:@"%@/%@", record[kKeyRevision], record[kKeyStatus]] : @"none";
    [_lock unlock];
    return desc;
}

- (void)logDecision:(NSString *)action snapshot:(NSDictionary *)snapshot stored:(NSString *)stored result:(NSDictionary *)result {
    NSDictionary *data = [snapshot[@"data"] isKindOfClass:[NSDictionary class]] ? snapshot[@"data"] : nil;
    KRLS_LOG(@"[Store] %@ id=%@ rev=%@ status=%@ dataKeys=%lu stored=%@ -> code=%@ %@", action, snapshot[kKeyActivityId],
             snapshot[kKeyRevision], snapshot[kKeyStatus], (unsigned long)data.count, stored,
             result[kKeyCode], result[kKeyMessage]);
}

- (void)presentSnapshot:(NSDictionary *)snapshot operation:(NSString *)operation {
    id<KRLiveStatusProtocol> handler = self.handler;
    if (!handler) {
        return;
    }
    NSMutableDictionary *payload = [snapshot mutableCopy];
    if (operation.length > 0) {
        payload[@"operation"] = operation;
    }
    NSDictionary *finalPayload = [payload copy];
    NSDictionary *data = [finalPayload[@"data"] isKindOfClass:[NSDictionary class]] ? finalPayload[@"data"] : nil;
    KRLS_LOG(@"[Store->Adapter] present op=%@ id=%@ rev=%@ status=%@ dataKeys=[%@]",
             operation ?: @"", finalPayload[kKeyActivityId], finalPayload[kKeyRevision], finalPayload[kKeyStatus],
             [data.allKeys componentsJoinedByString:@","] ?: @"");
    dispatch_async(dispatch_get_main_queue(), ^{
        [handler liveStatusPresent:finalPayload];
    });
}

- (void)endSnapshot:(NSDictionary *)snapshot {
    id<KRLiveStatusProtocol> handler = self.handler;
    if (!handler) {
        return;
    }
    KRLS_LOG(@"[Store->Adapter] end id=%@ rev=%@ status=%@", snapshot[kKeyActivityId], snapshot[kKeyRevision],
             snapshot[kKeyStatus]);
    dispatch_async(dispatch_get_main_queue(), ^{
        [handler liveStatusEnd:snapshot];
    });
}

- (void)broadcast:(NSDictionary *)snapshot {
    NSDictionary *payload = @{
        kKeyActivityId: snapshot[kKeyActivityId] ?: @"",
        kKeyStatus: snapshot[kKeyStatus] ?: KRLiveStatusActive,
        kKeyRevision: snapshot[kKeyRevision] ?: @0,
    };
    KRLS_LOG(@"[N->K event] id=%@ status=%@ rev=%@", payload[kKeyActivityId], payload[kKeyStatus], payload[kKeyRevision]);
    dispatch_async(dispatch_get_main_queue(), ^{
        [[NSNotificationCenter defaultCenter] postNotificationName:KRLiveStatusChangedEventName
                                                            object:nil
                                                          userInfo:payload];
    });
}

@end

#pragma mark - Module

static id<KRLiveStatusProtocol> gLiveStatusHandler; // 强持有宿主实现，Store 内为弱引用

@implementation KRLiveStatusModule

+ (void)registerLiveStatusHandler:(id<KRLiveStatusProtocol>)handler {
    gLiveStatusHandler = handler;
    [KRLiveStatusStore sharedInstance].handler = handler;
    KRLS_LOG(@"[Register] handler=%@", handler ? NSStringFromClass([handler class]) : @"nil");
    if (handler) {
        // 注册即对账一次，处理进程重建后残留的系统展示
        KRLS_LOG(@"[Reconcile] trigger=register");
        [[KRLiveStatusStore sharedInstance] reconcile];
    }
}

+ (void)notifyDismissedWithActivityId:(NSString *)activityId {
    [[KRLiveStatusStore sharedInstance] markDismissed:activityId];
}

+ (void)notifyPushToken:(NSString *)pushToken forActivityId:(NSString *)activityId {
    if (pushToken.length == 0 || activityId.length == 0) {
        return;
    }
    NSDictionary *payload = @{
        kKeyActivityId: activityId,
        @"pushToken": pushToken,
    };
    KRLS_LOG(@"[N->K pushToken] id=%@ tokenLen=%lu", activityId, (unsigned long)pushToken.length);
    dispatch_async(dispatch_get_main_queue(), ^{
        [[NSNotificationCenter defaultCenter] postNotificationName:KRLiveStatusPushTokenEventName
                                                            object:nil
                                                          userInfo:payload];
    });
}

+ (void)notifyFailedWithActivityId:(NSString *)activityId
                         operation:(NSString *)operation
                              code:(NSInteger)code
                           message:(NSString *)message
                          revision:(long long)revision {
    [[KRLiveStatusStore sharedInstance] handleFailureWithActivityId:activityId
                                                          operation:operation
                                                               code:code
                                                            message:message
                                                           revision:revision];
}

+ (BOOL)syncStateWithActivityId:(NSString *)activityId
                         status:(NSString *)status
                       revision:(long long)revision
                           data:(nullable NSDictionary<NSString *, NSString *> *)data {
    return [[KRLiveStatusStore sharedInstance] syncStateWithActivityId:activityId
                                                                status:status
                                                              revision:revision
                                                                  data:data];
}

+ (void)reconcile {
    [[KRLiveStatusStore sharedInstance] reconcile];
}

+ (void)log:(NSString *)message {
    KRLS_LOG(@"%@", message);
}

// Kotlin 侧为异步调用：结果必须通过 callback 回传；同时返回 JSON 字符串以兼容同步调用
- (NSString *)respond:(NSDictionary *)result method:(NSString *)method args:(NSDictionary *)args {
    KuiklyRenderCallback callback = args[KR_CALLBACK_KEY];
    KRLS_LOG(@"[N-resp] %@ code=%@ cap=%@ hasCallback=%@", method, result[kKeyCode], result[kKeyCapability],
             callback ? @"YES" : @"NO");
    if (callback) {
        callback(result);
    }
    return [self jsonStringWithDictionary:result];
}

- (NSDictionary *)receiveSnapshot:(NSString *)method args:(NSDictionary *)args {
    NSDictionary *snapshot = [args[KR_PARAM_KEY] hr_stringToDictionary];
    if (!snapshot) {
        KRLS_LOG(@"[N-recv] %@ params invalid (len=%lu)",
                 method, (unsigned long)[[args[KR_PARAM_KEY] description] length]);
        return @{};
    }
    KRLS_LOG(@"[N-recv] %@ id=%@ rev=%@ status=%@ fields=%lu", method, snapshot[kKeyActivityId], snapshot[kKeyRevision],
             snapshot[kKeyStatus], (unsigned long)snapshot.count);
    return snapshot;
}

- (NSString *)queryCapability:(NSDictionary *)args {
    KRLS_LOG(@"[N-recv] queryCapability");
    NSDictionary *result = KRLiveStatusResult(kCodeOK, @"", [[KRLiveStatusStore sharedInstance] capability]);
    return [self respond:result method:@"queryCapability" args:args];
}

- (NSString *)start:(NSDictionary *)args {
    NSDictionary *snapshot = [self receiveSnapshot:@"start" args:args];
    return [self respond:[[KRLiveStatusStore sharedInstance] start:snapshot] method:@"start" args:args];
}

- (NSString *)update:(NSDictionary *)args {
    NSDictionary *snapshot = [self receiveSnapshot:@"update" args:args];
    return [self respond:[[KRLiveStatusStore sharedInstance] update:snapshot] method:@"update" args:args];
}

- (NSString *)end:(NSDictionary *)args {
    NSDictionary *param = [self receiveSnapshot:@"end" args:args];
    return [self respond:[[KRLiveStatusStore sharedInstance] end:param] method:@"end" args:args];
}

- (NSString *)endAll:(NSDictionary *)args {
    NSDictionary *param = [self receiveSnapshot:@"endAll" args:args];
    return [self respond:[[KRLiveStatusStore sharedInstance] endAll:param] method:@"endAll" args:args];
}

- (NSString *)list:(NSDictionary *)args {
    KRLS_LOG(@"[N-recv] list");
    NSArray<NSDictionary *> *snapshots = [[KRLiveStatusStore sharedInstance] activeSnapshots];
    NSDictionary *result = @{
        kKeyCode: @(kCodeOK),
        kKeyMessage: @"",
        kKeyCapability: [[KRLiveStatusStore sharedInstance] capability],
        kKeySnapshots: snapshots,
    };
    return [self respond:result method:@"list" args:args];
}

- (NSString *)jsonStringWithDictionary:(NSDictionary *)dictionary {
    if (![NSJSONSerialization isValidJSONObject:dictionary]) {
        return @"{\"code\":1,\"message\":\"invalid\",\"capability\":\"UNSUPPORTED\"}";
    }
    NSData *data = [NSJSONSerialization dataWithJSONObject:dictionary options:0 error:nil];
    if (!data) {
        return @"{\"code\":1,\"message\":\"invalid\",\"capability\":\"UNSUPPORTED\"}";
    }
    return [[NSString alloc] initWithData:data encoding:NSUTF8StringEncoding] ?: @"";
}

@end
