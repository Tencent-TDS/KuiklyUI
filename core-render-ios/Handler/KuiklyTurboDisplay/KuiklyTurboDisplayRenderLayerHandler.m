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

#import "KuiklyTurboDisplayRenderLayerHandler.h"
#import "KuiklyRenderLayerHandler.h"
#import "KuiklyRenderView.h"
#import "KRTurboDisplayNode.h"
#import "KuiklyRenderUIScheduler.h"
#import "KRTurboDisplayCacheManager.h"
#import "KRTurboDisplayShadow.h"
#import "KRMemoryCacheModule.h"
#import "KRTurboDisplayNodeMethod.h"
#import "KRTurboDisplayDiffPatch.h"
#import "KRLogModule.h"
#import "KRTurboDisplayDiffPatch.h"
#import "KuiklyRenderThreadManager.h"
#import "KRTurboDisplayModule.h"
#import "KRTurboDisplayStateRestorableProtocol.h"

#define ROOT_VIEW_NAME @"RootView"


@interface KuiklyTurboDisplayRenderLayerHandler()<KuiklyRenderLayerProtocol>
/** 原生渲染器 */
@property (nonatomic, strong) KuiklyRenderLayerHandler *renderLayerHandler;
/** turboDisplay缓存数据 */
@property (nonatomic, strong) KRTurboDisplayCacheData *turboDisplayCacheData;
/** 真视图树 */
@property (nonatomic, strong) NSMutableDictionary<NSNumber *, KRTurboDisplayNode *> *realNodeMap;
/** 真shadow树 */
@property (nonatomic, strong) NSMutableDictionary<NSNumber *, KRTurboDisplayShadow *> *realShadowMap;
/** 真渲染树根节点 */
@property (nonatomic, strong) KRTurboDisplayNode *realRootNode;
/** 处于懒渲染 */
@property (nonatomic, assign) BOOL lazyRendering;
/** 上下文环境参数 */
@property (nonatomic, strong) KuiklyContextParam *contextParam;
/** 缓存Key */
@property (nonatomic, strong) NSString *turboDisplayCacheKey;

/** 下次TurboDisplay首屏 */
@property (nonatomic, strong) KRTurboDisplayNode *nextTurboDisplayRootNode;
/** 标记更新下次TurboDisplay首屏 */
@property (nonatomic, assign) BOOL needUpdateNextTurboDisplayRootNode;

/** needSyncMainQueueOnNextRunLoop  */
@property (nonatomic, assign) BOOL needSyncMainQueueOnNextRunLoop;
/** nextLoopTaskOnMainQueue  */
@property (nonatomic, strong) NSMutableArray<dispatch_block_t> *nextLoopTaskOnMainQueue;
/** 根视图（弱引用，用于通知来源验证） */
@property (nonatomic, weak) UIView *rootView;
/** 挂起 diff 是否已执行完成标志位 */
@property (nonatomic, assign) BOOL diffSuspended;
/** 挂起 diff 是否已被业务触发标志位（幂等锁：覆盖「已触发 → diff异步完成」之间的重复触发窗口） */
@property (nonatomic, assign) BOOL diffExecuteTriggered;
/** 副作用属性暂存（tag -> {propKey: propValue}）：懒渲染窗口内拦截，接管diff完成后统一触发 */
@property (nonatomic, strong, nullable) NSMutableDictionary<NSNumber *, NSMutableDictionary<NSString *, id> *> *deferredProps;
/** 延迟生效副作用属性集合（Config.deferredPropKeys 的集合形式，init 时一次性转换，运行期只读） */
@property (nonatomic, copy) NSSet<NSString *> *deferredPropKeysSet;

@end

@implementation KuiklyTurboDisplayRenderLayerHandler {
    BOOL _didCloseTurboDisplayRenderingMode;
    NSString *_turboDisplayKey;
    BOOL _closeAutoUpdateTurboDisplay;      // 关闭自动更新TurboDisplay, 由业务来主动设置首屏更新时机
    NSString *_extraCacheContent;           // 额外缓存内容（JSON字符串）
    KRTurboDisplayConfig *_config;
    NSMutableSet<NSNumber *> *_dirtyNodeTags; // 待增量 Diff-DOM 的脏节点 tag
    NSMutableSet<NSNumber *> *_structuralDirtyNodeTags; // 子节点发生结构变更的父节点 tag
    BOOL _needInitialCacheWrite; // 首次无缓存进入时，快照树初始化后需保证至少落盘一次
}

#pragma mark - KuiklyRenderLayerProtocol

- (instancetype)initWithRootView:(UIView *)rootView contextParam:(KuiklyContextParam *)contextParam {
    return [self initWithRootView:rootView contextParam:contextParam turboDisplayKey:@"" turboDisplayConfig:nil];
}

- (instancetype)initWithRootView:(UIView *)rootView contextParam:(KuiklyContextParam *)contextParam turboDisplayKey:(nonnull NSString *)turboDisplayKey turboDisplayConfig:(KRTurboDisplayConfig * _Nullable)turboDisplayConfig{
    if (self = [super init]) {
        _turboDisplayKey = turboDisplayKey;
        _contextParam = contextParam;
        _rootView = rootView;
        _renderLayerHandler = [[KuiklyRenderLayerHandler alloc] initWithRootView:rootView contextParam:contextParam];
        _realNodeMap = [NSMutableDictionary new];
        _realShadowMap = [NSMutableDictionary new];
        _realRootNode = [[KRTurboDisplayNode alloc] initWithTag:KRV_ROOT_VIEW_TAG viewName:ROOT_VIEW_NAME];
        _realNodeMap[KRV_ROOT_VIEW_TAG] = _realRootNode;
        _dirtyNodeTags = [NSMutableSet new];
        _structuralDirtyNodeTags = [NSMutableSet new];
        
        // 如果未传入配置，创建默认配置
        _config = turboDisplayConfig ?: [[KRTurboDisplayConfig alloc] init];
        // 延迟生效副作用属性集合：Config 数组一次性转集合（运行期只读，未配置则为空集合即不拦截）
        _deferredPropKeysSet = [NSSet setWithArray:_config.deferredPropKeys];
        _closeAutoUpdateTurboDisplay = [_config isCloseAutoUpdateTurboDisplay];
        
        
        // 新增：在init时机，读取业务自定义的缓存内容；只读取不执行删除
        _extraCacheContent = [[KRTurboDisplayCacheManager sharedInstance] extraCacheContentWithCacheKey:self.turboDisplayCacheKey];

        // 提前标记 firstScreenTurboDisplay，让 Kotlin 侧 created() 中能拿到正确结果
        // init 早于 didInit（didInit 里 nodeWithCachKey 读完即删，之后文件不再存在），
        // 必须在 init 阶段用 hasNodeWithCacheKey 预判存在性（不会删除文件），
        // 再在 didInit 中通过 nodeWithCachKey 真正加载并删除。
        if ([[KRTurboDisplayCacheManager sharedInstance] hasNodeWithCacheKey:self.turboDisplayCacheKey]) {
            KRTurboDisplayModule *module = (KRTurboDisplayModule *)[_renderLayerHandler moduleWithName:NSStringFromClass([KRTurboDisplayModule class])];
            module.firstScreenTurboDisplay = YES;
            [KRLogModule logInfo:[NSString stringWithFormat:@"[TurboDisplay] init: 检测到缓存文件存在，提前标记 firstScreenTurboDisplay=YES"]];
        }

        // 更新 TurboDisplayModuleMethod 强制刷新TurboDispla缓存
        [[NSNotificationCenter defaultCenter] addObserver:self
                                                 selector:@selector(onReceiveSetCurrentUINotification:)
                                                     name:kSetCurrentUIAsFirstScreenForNextLaunchNotificationName object:rootView];
        // TurboDisplayModuleMethod 强制关闭本地TurboDispla缓存
        [[NSNotificationCenter defaultCenter] addObserver:self
                                                 selector:@selector(onReceiveCloseTurboDisplayNotification:)
                                                     name:kCloseTurboDisplayNotificationName object:rootView];
        // 新增：TurboDisplayModuleMethod 强制清除当前已有的TurboDispla缓存
        [[NSNotificationCenter defaultCenter] addObserver:self
                                                 selector:@selector(onReceiveClearCurrentPageCacheNotification:)
                                                     name:kClearCurrentPageCacheNotificationName object:rootView];
        // TurboDisplayModuleMethod 业务控制diff时机：执行diff（挂起由Config静态声明，见didInit）
        [[NSNotificationCenter defaultCenter] addObserver:self
                                                 selector:@selector(onReceiveExecuteDiffNotification:)
                                                     name:kExecuteTurboDisplayDiffNotificationName object:rootView];

        // 【日志】输出初始化信息
        [KRLogModule logInfo:[NSString stringWithFormat:@"[TurboDisplay] turboDisplayKey: %@", contextParam.pageName ?: @"unknown"]];
        // 【日志】输出 Config 配置
        [KRLogModule logInfo:[NSString stringWithFormat:@"[TurboDisplay] turboDisplayConfig details:"]];
        [KRLogModule logInfo:[NSString stringWithFormat:@"[TurboDisplay]   - 结构感知Diff-DOM: %@", [_config isStructureAwareDiffDOMEnabled] ? @"开启" : @"关闭"]];
        [KRLogModule logInfo:[NSString stringWithFormat:@"[TurboDisplay]   - 延迟Diff-View: %@", [_config isDelayedDiffEnabled] ? @"开启" : @"关闭"]];
        [KRLogModule logInfo:[NSString stringWithFormat:@"[TurboDisplay]   - 挂起Diff: %@", [_config isSuspendDiffEnabled] ? @"开启" : @"关闭"]];
        [KRLogModule logInfo:[NSString stringWithFormat:@"[TurboDisplay]   - 自动刷新缓存: %@", [_config isCloseAutoUpdateTurboDisplay] ? @"关闭" : @"开启"]];
        [KRLogModule logInfo:[NSString stringWithFormat:@"[TurboDisplay]   - 真实树持久更新: %@", [_config isPersistentRealTreeEnabled] ? @"开启" : @"关闭"]];
        if (_extraCacheContent.length > 0) {
            [KRLogModule logInfo:[NSString stringWithFormat:@"[TurboDisplay] turboDisplay extraCacheContent read successfully: %@", _extraCacheContent]];
        }

    }
    return self;
}

#pragma mark - public

/// TurboDisplay机制 入口函数
- (void)didInit {
    // 1.TB缓存读取
    double readBeginTime = CFAbsoluteTimeGetCurrent();
    [self fireLifecycleEvent:@"onInitLayerReadCacheStart" data:@{}];
    
    _turboDisplayCacheData = [[KRTurboDisplayCacheManager sharedInstance] nodeWithCachKey:self.turboDisplayCacheKey];
    if ([_turboDisplayCacheData.turboDisplayNode isKindOfClass:[KRTurboDisplayNode class]]) {
        _lazyRendering = YES;                                               // 存在TB缓存，更新懒渲染标志
        _turboDisplayCacheData.extraCacheContent = _extraCacheContent;      // 业务自定义缓存，与TB缓存存储于同一对象

        [self fireLifecycleEvent:@"onInitLayerReadCacheFinish" data:@{
            @"succ": @YES,
            @"bytes": @(self.turboDisplayCacheData.turboDisplayNodeData.length),
            @"children": @(self.turboDisplayCacheData.turboDisplayNode.children.count),
        }];
        [KRLogModule logInfo:[NSString stringWithFormat:@"[TurboDisplay] turboDisplay file read successfully"]];
        

        // 挂起diff：didInit静态挂起（早于一切Kotlin渲染与UI批次，免疫sync事件插队竞态；
        // Config在init传入零时序依赖，framework/JS动态化两种加载模式下均可靠），结构捕捉联动由enableSuspendDiff内保证
        if ([_config isSuspendDiffEnabled]) {
            self.diffSuspended = YES;
        }

    } else {
        [KRLogModule logError:[NSString stringWithFormat:@"[TurboDisplay] Error: turboDisplay file read fail"]];
        [self fireLifecycleEvent:@"onInitLayerReadCacheFinish" data:@{@"succ": @NO}];
        [_uiScheduler setIsInTurboDisplayLazyRendering:NO];                  // 无TB缓存，确保标志位不残留
    }
    double readTurboFileCostTime = (CFAbsoluteTimeGetCurrent() - readBeginTime) * 1000.0;
    
    // 2.注入业务真实首屏diff任务，viewDidLoad时机后执行第二次diff-View
    KR_WEAK_SELF
    [_uiScheduler performWhenViewDidLoadWithTask:^{
        // 启用挂起diff，优先提早执行一次当前缓存的兜底回写
        if (weakSelf.diffSuspended) {
            [weakSelf rewriteTurboDisplayRootNodeIfNeed];
            return;
        }
        // 首帧之后去diff两棵树patch差量渲染指令更新到渲染器
        [weakSelf diffPatchToRenderLayer];
    }];
    
    // 3.懒加载TB首屏，在viewDidLoad时机之前，通过第一次diff-view执行TB首屏渲染
    if (_lazyRendering) {
        [_uiScheduler markViewDidLoad];
        double renderBeginTime = CFAbsoluteTimeGetCurrent();
        
        [self fireLifecycleEvent:@"onInitLayerRenderCacheStart" data:@{}];
        [self renderTurboDisplayNodeToRenderLayerWithNode:self.turboDisplayCacheData.turboDisplayNode];     // 加载TB首屏
        [self applyExtraCacheContentToViews];       // 应用额外缓存内容到对应View（如ListView的offset）
        
        UIView *view = (UIView *)[_renderLayerHandler viewWithTag:self.turboDisplayCacheData.turboDisplayNode.children.firstObject.tag];
        [view.superview layoutIfNeeded];            // 为了触发contentViewDidLoad首屏渲染完成
        [_uiScheduler setIsInTurboDisplayLazyRendering:NO];                  // 第一次TB缓存上屏完成，恢复sync事件立即flush
        [self fireLifecycleEvent:@"onInitLayerRenderCacheFinish" data:@{@"succ": @YES}];

        double renderCostTime = (CFAbsoluteTimeGetCurrent() - renderBeginTime) * 1000.0f;
        NSString *log = [NSString stringWithFormat:@"[TurboDisplay] Summary：page_name:%@ turbo_display render cost_time %.2lfms readTurboFileCostTime: %.2lfms :%d", _contextParam.pageName, renderCostTime, readTurboFileCostTime, _lazyRendering];
        [KRLogModule logInfo:log];
        
    } else {
        [KRLogModule logInfo:[NSString stringWithFormat:@"[TurboDisplay] Error: %@ has not turboDisplay file", _contextParam.pageName]];
    }
}
   


#pragma mark - KuiklyRenderLayerProtocol

- (void)createRenderViewWithTag:(NSNumber *)tag
                       viewName:(NSString *)viewName {
    if (_lazyRendering || [_config isPersistentRealTreeEnabled]) {
        if (_realNodeMap) {
            KRTurboDisplayNode *node = [[KRTurboDisplayNode alloc] initWithTag:tag viewName:viewName];
            _realNodeMap[tag] = node;
            [self markDirtyNodeWithTag:tag structural:NO];
            [self addTaskOnNextLoopMainQueueWihTask:^{
                node.addViewMethodDisable = YES;
            }];
        }
    }
    if (!_lazyRendering) {
        [_renderLayerHandler createRenderViewWithTag:tag viewName:viewName];
    }
}

- (void)removeRenderViewWithTag:(NSNumber *)tag {
    if (_lazyRendering || [_config isPersistentRealTreeEnabled]) {
        if (_realNodeMap) {
            KRTurboDisplayNode *node = _realNodeMap[tag];
            // 【修复】添加 nil 检查
            if (node) {
                // 【修复】parentTag 可能为 nil（根节点），需要检查
                if (node.parentTag) {
                    NSNumber *parentTag = node.parentTag;
                    KRTurboDisplayNode *parentNode = _realNodeMap[parentTag];
                    if (parentNode) {
                        [node removeFromParentNode:parentNode];
                        [self markDirtyNodeWithTag:parentTag structural:YES];
                    }
                }
                [_realNodeMap removeObjectForKey:tag];
            }
        }
    }
    if (!_lazyRendering) {
        [_renderLayerHandler removeRenderViewWithTag:tag];
    }
}

- (void)insertSubRenderViewWithParentTag:(NSNumber *)parentTag
                                childTag:(NSNumber *)childTag
                                 atIndex:(NSInteger)index {
    if (_lazyRendering || [_config isPersistentRealTreeEnabled]) {
        if (_realNodeMap) {
            KRTurboDisplayNode *parentNode = _realNodeMap[parentTag];
            KRTurboDisplayNode *subNode = _realNodeMap[childTag];

            // 【修复】添加 nil 检查，确保节点存在才操作
            if (parentNode && subNode) {
                [parentNode insertSubNode:subNode index:index];
                [self markDirtyNodeWithTag:parentTag structural:YES];
                if (childTag) {
                    [_dirtyNodeTags addObject:childTag]; // 同步标记新插入子节点本身为脏
                }
            }
        }
    }
    if (!_lazyRendering) {
        [_renderLayerHandler insertSubRenderViewWithParentTag:parentTag childTag:childTag atIndex:index];
    }
    
}

- (void)setPropWithTag:(NSNumber *)tag propKey:(NSString *)propKey propValue:(id)propValue {
    
    // 副作用属性（Deferred Prop，由 Config.deferredPropKeys 声明，如宿主自定义的上报类属性）统一处理：
    // 1. 采集排除：不写入节点树（缓存树与真实树两侧一致排除，diff 按下标对齐不受干扰，缓存文件不含副作用配置）
    // 2. 延迟分发：懒渲染窗口内不直接分发（暂存，待接管 diff 完成后统一触发，避免缓存回放触发副作用）
    // 3. 窗口外（首次打开无缓存 / 接管完成后业务更新）照常直通分发
    if ([self.deferredPropKeysSet containsObject:propKey]) {
        if (_lazyRendering) {
            if (!_deferredProps) {
                _deferredProps = [NSMutableDictionary new];
            }
            NSMutableDictionary *props = _deferredProps[tag];
            if (!props) {
                props = [NSMutableDictionary new];
                _deferredProps[tag] = props;
            }
            props[propKey] = propValue;
        } else {
            [_renderLayerHandler setPropWithTag:tag propKey:propKey propValue:propValue];
        }
        return;
    }
    
    // ToDo 1：增加 view 粒度的结构变化捕捉的开关
    if ([propKey isEqualToString:@"turboDisplayAutoUpdateEnable"]) {
        if (propValue && [propValue isKindOfClass:[NSNumber class]]) {
            int value = [(NSNumber *)propValue intValue];
            KRTurboDisplayNode *node = _realNodeMap[tag];
            if (node) {
                node.nodePersistentChangedEnable = (value == 1);
            }
        }
    }

    if (_lazyRendering || [_config isPersistentRealTreeEnabled]) {
        if (_realNodeMap) {
            KRTurboDisplayNode *node = _realNodeMap[tag];
            // 【修复】添加 nil 检查
            if (node) {
                [node setPropWithKey:propKey propValue:propValue];
                [self markDirtyNodeWithTag:tag structural:NO];
                if ([propKey isEqualToString:KR_SCROLL_INDEX] && node.parentTag) { // scrollIndex 变更影响父容器子序
                    [self markDirtyNodeWithTag:node.parentTag structural:YES];
                }
            }
        }
    }
    if (!_lazyRendering) {
        [_renderLayerHandler setPropWithTag:tag propKey:propKey propValue:propValue];
    }
}

/*
 * 新增：向shadow注入ContextParam
 */
- (void)setContextParamToShadow:(id<KuiklyRenderShadowProtocol>)shadow {
    [_renderLayerHandler setContextParamToShadow:shadow];
}


- (void)setShadowWithTag:(NSNumber *)tag shadow:(id<KuiklyRenderShadowProtocol>)shadow {
    [self markDirtyNodeWithTag:tag structural:NO];
    if (!_lazyRendering) {
        [_renderLayerHandler setShadowWithTag:tag shadow:shadow];
    }
}

- (void)setRenderViewFrameWithTag:(NSNumber *)tag frame:(CGRect)frame {
    if (_lazyRendering || [_config isPersistentRealTreeEnabled]) {
        if (_realNodeMap) {
            KRTurboDisplayNode *node = _realNodeMap[tag];
            // 【修复】添加 nil 检查
            if (node) {
                [node setFrame:frame];
                [self markDirtyNodeWithTag:tag structural:NO];
            }
        }
    }
    if (!_lazyRendering) {
        [_renderLayerHandler setRenderViewFrameWithTag:tag frame:frame];
    }
}

- (CGSize)calculateRenderViewSizeWithTag:(NSNumber *)tag constraintSize:(CGSize)constraintSize {
    if (_realShadowMap) {
        KRTurboDisplayShadow *shadow = _realShadowMap[tag];
        [shadow calculateWithConstraintSize:constraintSize];
    }
    return [_renderLayerHandler calculateRenderViewSizeWithTag:tag constraintSize:constraintSize];
}

- (void)callViewMethodWithTag:(NSNumber *)tag
                       method:(NSString *)method
                       params:(NSString * _Nullable)params
                     callback:(KuiklyRenderCallback _Nullable)callback {
    if (_realNodeMap) {
        KRTurboDisplayNode *node = _realNodeMap[tag];
        // 【修复】添加 nil 检查
        if (node && !node.addViewMethodDisable) {
            [node addViewMethodWithMethod:method params:params callback:callback];
            [self markDirtyNodeWithTag:tag structural:NO];
        }
    }
    if (!_lazyRendering) {
        [_renderLayerHandler callViewMethodWithTag:tag method:method params:params callback:callback];
    }
}

- (NSString * _Nullable)callModuleMethodWithModuleName:(NSString *)moduleName
                                                method:(NSString *)method
                                                params:(NSString * _Nullable)params
                                              callback:(KuiklyRenderCallback _Nullable)callback {
    if ([moduleName isEqualToString:NSStringFromClass([KRMemoryCacheModule class])]) {
        [_realRootNode addModuleMethodWithModuleName:moduleName method:method params:params callback:callback];
    }
    return [_renderLayerHandler callModuleMethodWithModuleName:moduleName method:method params:params callback:callback];
}

- (NSString * _Nullable)callTDFModuleMethodWithModuleName:(NSString *)moduleName
                                                   method:(NSString *)method
                                                   params:(NSString * _Nullable)params
                                           succCallbackId:(NSString *)succCallbackId
                                          errorCallbackId:(NSString *)errorCallbackId {
    return [_renderLayerHandler callTDFModuleMethodWithModuleName:moduleName
                                                           method:method
                                                           params:params
                                                   succCallbackId:succCallbackId
                                                  errorCallbackId:errorCallbackId];
}

/****  shadow 相关 ***/
- (void)createShadowWithTag:(NSNumber *)tag
                   viewName:(NSString *)viewName {
    if (_realShadowMap) {
        _realShadowMap[tag] = [[KRTurboDisplayShadow alloc] initWithTag:tag viewName:viewName];
    }
    [_renderLayerHandler createShadowWithTag:tag viewName:viewName];
}

- (void)removeShadowWithTag:(NSNumber *)tag {
    if (_realShadowMap) {
        [_realShadowMap removeObjectForKey:tag];
    }
    [_renderLayerHandler removeShadowWithTag:tag];
}

- (void)setShadowPropWithTag:(NSNumber *)tag propKey:(NSString *)propKey propValue:(id)propValue {
    if (_realShadowMap) {
        KRTurboDisplayShadow *shadow = _realShadowMap[tag];
        [shadow setPropWithKey:propKey propValue:propValue];
    }
    [_renderLayerHandler setShadowPropWithTag:tag propKey:propKey propValue:propValue];
}

- (NSString * _Nullable)callShadowMethodWithTag:(NSNumber *)tag method:(NSString * _Nonnull)method
                                         params:(NSString * _Nullable)params {
    if (_realShadowMap) {
        KRTurboDisplayShadow *shadow = _realShadowMap[tag];
        [shadow addMethodWithName:method params:params];
    }
    return [_renderLayerHandler callShadowMethodWithTag:tag method:method params:params];
}

- (id<KuiklyRenderShadowProtocol>)shadowWithTag:(NSNumber *)tag {
    id shadow = [_renderLayerHandler shadowWithTag:tag];
    if (_realShadowMap) {
        KRTurboDisplayShadow *viewShadow = [_realShadowMap[tag] deepCopy];
        KR_WEAK_SELF;
        [_uiScheduler addTaskToMainQueueWithTask:^{
            if (weakSelf.realNodeMap) {
                KRTurboDisplayNode *node = weakSelf.realNodeMap[tag];
                if (node) {
                    [node setShadow:viewShadow];
                    node.renderShadow = shadow;
                    [weakSelf markDirtyNodeWithTag:tag structural:NO];
                }
            }
        }];
    }
    return shadow;
   
}

- (id<TDFModuleProtocol>)moduleWithName:(NSString *)moduleName {
    return [_renderLayerHandler moduleWithName:moduleName];
}

- (id<KuiklyRenderViewExportProtocol>)viewWithTag:(NSNumber *)tag {
    return [_renderLayerHandler viewWithTag:tag];
}

- (void)updateViewTagWithCurTag:(NSNumber *)curTag newTag:(NSNumber *)newTag {
    [_renderLayerHandler updateViewTagWithCurTag:curTag newTag:newTag];
}

- (void)willDealloc {
    if (!_nextTurboDisplayRootNode) {
        [self rewriteTurboDisplayRootNodeIfNeed];
    }
    [self updateNextTurboDisplayRootNodeIfNeed];
}

/**
 * @brief 收到手势响应时调用
 */
- (void)didHitTest {
    // 收到手势，关闭自动更新
    if (_nextTurboDisplayRootNode) {
        // 关闭自动更新之前，执行一次Diff-DOM
        [self updateNextTurboDisplayRootNodeIfNeed];
        
        _closeAutoUpdateTurboDisplay = YES;
        [_config closeAutoUpdateTurboDisplay];
        
        // 【修复】不再丢弃快照树：保留基础状态参照，使手势后的手动刷新
        // setCurrentUIAsFirstScreenForNextLaunch 仍走受 turboDisplayAutoUpdateEnable
        // 节点级过滤的 diff 路径（此前置 nil 会使手动刷新落入全量缓存真实树的兜底分支，过滤失效）。
        // 自动更新已由 _closeAutoUpdateTurboDisplay 关闭，保留快照树不会触发额外写盘。
    }
}

#pragma mark - notification
// 强制刷新TB缓存
- (void)onReceiveSetCurrentUINotification:(NSNotification *)notification {
    
    // 验证通知来源是否为当前实例关联的 rootView
    if (notification.object != _rootView) {
        return;
    }
    
    if (!_realRootNode) {
        return;
    }
    // 真实树持续更新关闭，强制刷新没有全量渲染的页面的状态，强制刷新没有意义，直接返回
    if (![_config isPersistentRealTreeEnabled]) {
        return;
    }
    // 【修复】先基于快照树做一次 diff-DOM（受 turboDisplayAutoUpdateEnable 节点级过滤）：
    // 未被禁用采集的子树同步到最新状态，被禁用的子树保持基础状态。
    // 直接调用 DiffPatch，绕过 updateNextTurboDisplayRootNodeIfNeed 的
    // _closeAutoUpdateTurboDisplay 守卫与 _needUpdateNextTurboDisplayRootNode 标志位守卫（手动刷新需无条件 diff）
    if (_nextTurboDisplayRootNode) {
        // 手动强制刷新保留全量 Diff-DOM 兜底，确保快照树与真实树 100% 对齐
        [KRTurboDisplayDiffPatch onlyUpdateWithTargetNodeTree:_nextTurboDisplayRootNode
                                                 fromNodeTree:_realRootNode
                                                       config:_config];
        [_dirtyNodeTags removeAllObjects];
        [_structuralDirtyNodeTags removeAllObjects];
    } else {
        // 兜底：快照树尚未初始化（viewDidLoad 前 diffPatchToRenderLayer 未执行时极早期调用），
        // 无基础状态参照，以当前真实树为快照（保持原手动采集当前 UI 语义）
        _nextTurboDisplayRootNode = [_realRootNode deepCopy];
        // 快照树全量拷贝自当前真实树，清空历史脏标记
        [_dirtyNodeTags removeAllObjects];
        [_structuralDirtyNodeTags removeAllObjects];
    }

    // 业务手动强制刷新，与自动刷新相斥，因此默认执行自动刷新关闭
    _closeAutoUpdateTurboDisplay = YES;
    [_config closeAutoUpdateTurboDisplay];
    
    
    // 获取额外缓存内容
    NSString *extraCacheContent = nil;
    if (notification.userInfo && [notification.userInfo isKindOfClass:[NSDictionary class]]) {
        NSString *paramStr = notification.userInfo[@"param"];
        NSDictionary *dict = [paramStr hr_stringToDictionary];
        id content = dict[@"extraCacheContent"];
        
        if ([content isKindOfClass:[NSString class]] && [(NSString *)content length] > 0) {
            extraCacheContent = (NSString *)content;
        }
    }

    // 【修复】缓存快照树而非真实树
    [[KRTurboDisplayCacheManager sharedInstance] cacheWithViewNode:[_nextTurboDisplayRootNode deepCopy]
                                                          cacheKey:self.turboDisplayCacheKey
                                                 extraCacheContent:extraCacheContent];
    
}

- (void)onReceiveCloseTurboDisplayNotification:(NSNotification *)notification {
    // 验证通知来源
    if (notification.object != _rootView) {
        return;
    }
    [[KRTurboDisplayCacheManager sharedInstance] removeCacheWithKey:self.turboDisplayCacheKey];
    self.turboDisplayCacheData = nil;
}

- (void)onReceiveClearCurrentPageCacheNotification:(NSNotification *)notification {
    // 验证通知来源
    if (notification.object != _rootView) {
        return;
    }
    // 【修复】清除缓存 = 仅抹除已存在的缓存（磁盘文件 + 内存副本），不改采集机制状态：
    // 快照树与自动更新保持运行，后续状态变化由自动采集重建新缓存，
    // 使业务可将 clearCurrentPageCache 作为"重新开始存储"的先行处理手段。
    [[KRTurboDisplayCacheManager sharedInstance] removeCacheWithKey:self.turboDisplayCacheKey];
    self.turboDisplayCacheData = nil;
}

#pragma mark - suspend diff (挂起diff：由业务executeTurboDisplayDiff触发执行)

// TurboDisplay生命周期事件（6个，onInitLayer系列）：
- (void)fireLifecycleEvent:(NSString *)event data:(NSDictionary *)data {
    [(KuiklyRenderView *)self.rootView sendWithEvent:event data:data];
}

// 业务执行diff：数据就绪，真实页面接管缓存首屏
- (void)onReceiveExecuteDiffNotification:(NSNotification *)notification {
    // 验证通知来源是否为当前实例关联的 rootView
    if (notification.object != _rootView) {
        return;
    }
    // 幂等保护：未挂起（非挂起模式/无缓存未置位/diff已执行清位）直接忽略
    // 注：不能用config判断 —— 静态声明无法区分"未执行"与"已执行"
    // 注：diffSuspended 只在 diff 完成（延迟diff的completion）时清位，触发到完成之间存在异步窗口
    //     （延迟diff需等待跨端渲染指令全部到达），期间连续触发会重复进入 diffPatchToRenderLayer，
    //     故用 diffExecuteTriggered 作为幂等锁；该锁只管重复触发，不影响 diffSuspended 的语义
    if (!self.diffSuspended || self.diffExecuteTriggered) {
        return;
    }
    self.diffExecuteTriggered = YES;    // 先加锁再执行，避免窗口内重复进入
    // 执行 Diff
    [self diffPatchToRenderLayer];
}

#pragma mark - TurboDisplay rendering
// TurboDisplay首屏渲染到渲染器
- (void)renderTurboDisplayNodeToRenderLayerWithNode:(KRTurboDisplayNode *)node {
    if (!node) {
        return ;
    }
    // 第一次diff-view，执行默认diff，非延迟diff，作用是上屏TB首屏
    [KRTurboDisplayDiffPatch diffPatchToRenderingWithRenderLayer:_renderLayerHandler oldNodeTree:nil newNodeTree:node];
}

/**
 * @brief 应用额外缓存内容到对应的View（恢复状态）
 * extraCacheContent 格式：{ "tag": { "viewName": "xxx", "propKey": propValue, ... } }
 * 注意：extraCacheContent 中的 tag 是业务原始 tag（正数），需要格式化为负数才能匹配 TB 首屏的 View
 */
- (void)applyExtraCacheContentToViews {
    if (!_extraCacheContent.length) {
        return;
    }
    
    @try {
        NSDictionary *extraDict = [_extraCacheContent hr_stringToDictionary];
        if (![extraDict isKindOfClass:[NSDictionary class]]) {
            return;
        }
        
        for (NSString *tagStr in extraDict.allKeys) {
            NSDictionary *viewProps = extraDict[tagStr];
            if (![viewProps isKindOfClass:[NSDictionary class]]) {
                continue;
            }
            
            // 业务原始 tag（正数）需要格式化为负数，与 TB 缓存的 tag 格式保持一致
            NSInteger originalTag = [tagStr integerValue];
            NSNumber *formattedTag;
            if (originalTag >= 0) {
                formattedTag = @(-(originalTag + 2));
            } else {
                formattedTag = @(originalTag);
            }
            
            UIView *view = (UIView *)[_renderLayerHandler viewWithTag:formattedTag];
            if (!view) {
                continue;
            }
            // 端侧恢复页面退出时的状态量，如List恢复offset
            if ([view conformsToProtocol:@protocol(KRTurboDisplayStateRestorableProtocol)]) {
                NSMutableDictionary *props = [viewProps mutableCopy];
                [props removeObjectForKey:@"viewName"];
                [(id<KRTurboDisplayStateRestorableProtocol>)view applyTurboDisplayExtraCacheContent:props];
            } else {
                [KRLogModule logError:[NSString stringWithFormat:@"[TurboDisplay] Error：view not realize KRTurboDisplayStateRestorableProtocol"]];
            }
        }
    } @catch (NSException *exception) {
        [KRLogModule logError:[NSString stringWithFormat:@"[TurboDisplay] Error: view restore error: %@", exception]];
    }
}


#pragma mark - diff to rendering
// diff两棵树patch差量渲染指令更新到渲染器 （第二次diff-view执行）
- (void)diffPatchToRenderLayer {
    // 自动刷新任务注册，开启后续的diff-DOM
    if (_realRootNode && !_nextTurboDisplayRootNode) {
        _nextTurboDisplayRootNode = [_realRootNode deepCopy];
        if (!_lazyRendering) {
            _needInitialCacheWrite = YES;
        }
        // 快照树刚与真实树对齐，清空此前累计的脏标记
        [_dirtyNodeTags removeAllObjects];
        [_structuralDirtyNodeTags removeAllObjects];
        [self setNeedUpdateNextTurboDisplayRootNode];
    }
    
    // 执行业务首屏的 diff-view，根据开关选择模式
    if (self.turboDisplayCacheData.turboDisplayNode && _realRootNode) {
        // 缓存视图与真实视图都就绪：关键更替开始（生命周期事件）
        [self fireLifecycleEvent:@"onInitLayerRealViewDiffStart" data:@{}];

        if ([_config isDelayedDiffEnabled] || [_config isSuspendDiffEnabled]) {
            // 延迟diff
            [KRTurboDisplayDiffPatch delayedDiffPatchToRenderingWithRenderLayer:_renderLayerHandler
                                                                    oldNodeTree:self.turboDisplayCacheData.turboDisplayNode
                                                                    newNodeTree:_realRootNode
                                                                     completion:^{
                // 回调关闭懒加载标志，挂起态同点解除
                self->_lazyRendering = NO;
                self.diffSuspended = NO;
                // 【副作用属性】接管diff完成，触发暂存的副作用属性真实绑定
                [self flushDeferredProps];

                // 缓存写入通道按来源严格区分：挂起来源触发diff-DOM采集，普通来源走rewrite兜底
                if ([self->_config isSuspendDiffEnabled]) {
                    self.needUpdateNextTurboDisplayRootNode = YES;
                    [self updateNextTurboDisplayRootNodeIfNeed];
                } else {
                    [self rewriteTurboDisplayRootNodeIfNeed];
                }
                [self fireLifecycleEvent:@"onInitLayerRealViewDiffFinish" data:@{@"succ": @YES}];
                self.turboDisplayCacheData = nil;
            }];
        } else {
            // 经典模式（旧机制）：使用带 diffPolicy 的方法，传入 KRCacheFirstScreenDiff 表示全量 diff
            [KRTurboDisplayDiffPatch diffPatchToRenderingWithRenderLayer:_renderLayerHandler
                                                             oldNodeTree:self.turboDisplayCacheData.turboDisplayNode
                                                             newNodeTree:_realRootNode
                                                              diffPolicy:KRCacheFirstScreenDiff];
            // 同步关闭懒加载标志
            _lazyRendering = NO;
            self.diffSuspended = NO;
            // 【副作用属性】接管diff完成，触发暂存的副作用属性真实绑定
            [self flushDeferredProps];
            [self rewriteTurboDisplayRootNodeIfNeed];
            [self fireLifecycleEvent:@"onInitLayerRealViewDiffFinish" data:@{@"succ": @YES}];
            self.turboDisplayCacheData = nil;
        }
    } else {
        // 兜底
        _lazyRendering = NO;
        self.diffSuspended = NO;
        // 【副作用属性】兜底路径同样收口：窗口已关，触发暂存的副作用属性（若有）
        [self flushDeferredProps];
        [self rewriteTurboDisplayRootNodeIfNeed];
        self.turboDisplayCacheData = nil;
    }
}

- (void)rewriteTurboDisplayRootNodeIfNeed {
    // 回写本地读取到的TB缓存作为下一次启动的兜底
    KRTurboDisplayNode *node  = self.turboDisplayCacheData.turboDisplayNode;
    if (node) {
        if (![[KRTurboDisplayCacheManager sharedInstance] hasNodeWithCacheKey:self.turboDisplayCacheKey]) {
            NSLog(@"[缓存写入] rewriteTurboDisplayRootNodeIfNeed 所触发");
            [[KRTurboDisplayCacheManager sharedInstance] cacheWithViewNode:[node deepCopy]
                                                                  cacheKey:self.turboDisplayCacheKey
                                                         extraCacheContent:@""];
        
        }
    }
}

// 记录脏节点并触发限频更新
- (void)markDirtyNodeWithTag:(NSNumber *)tag structural:(BOOL)structural {
    if (tag) {
        [_dirtyNodeTags addObject:tag];
        if (structural) {
            [_structuralDirtyNodeTags addObject:tag];
        }
    }
    [self setNeedUpdateNextTurboDisplayRootNode];
}

// 标记更新TurboDisplay首屏， 限频(0.5s内最多一次)
- (void)setNeedUpdateNextTurboDisplayRootNode {
    if (!_needUpdateNextTurboDisplayRootNode) {
        _needUpdateNextTurboDisplayRootNode = YES;
        KR_WEAK_SELF
        [KuiklyRenderThreadManager performOnMainQueueWithTask:^{
            [weakSelf updateNextTurboDisplayRootNodeIfNeed];
        } delay:0.5];
    }
}

// 添加任务到下一个runloop统一执行
- (void)addTaskOnNextLoopMainQueueWihTask:(dispatch_block_t)task {
    if (!_needSyncMainQueueOnNextRunLoop) {
        _needSyncMainQueueOnNextRunLoop = YES;
        if (!_nextLoopTaskOnMainQueue) {
            _nextLoopTaskOnMainQueue = [NSMutableArray new];
        }
        [_nextLoopTaskOnMainQueue addObject:task];
        dispatch_async(dispatch_get_main_queue(), ^{
            self.needSyncMainQueueOnNextRunLoop = NO;
            NSMutableArray *queue = self.nextLoopTaskOnMainQueue;
            self.nextLoopTaskOnMainQueue = nil;
            for (dispatch_block_t block  in queue) {
                block();
            }
        });
    }
}

// 消费脏节点集合并对目标快照树执行增量 Diff-DOM
- (BOOL)applyDirtyDiffDOMToTargetTree:(KRTurboDisplayNode *)targetTree {
    if (!targetTree || !_realRootNode || _dirtyNodeTags.count == 0) {
        return NO;
    }
    // 拷贝并清空当前批次脏集合，避免 Diff 期间新增标记被误清
    NSSet<NSNumber *> *dirtyTags = [_dirtyNodeTags copy];
    NSSet<NSNumber *> *structuralDirtyTags = [_structuralDirtyNodeTags copy];
    [_dirtyNodeTags removeAllObjects];
    [_structuralDirtyNodeTags removeAllObjects];

    // 沿真实树父链向上收集脏祖先，供 Diff-DOM 自顶向下剪枝直达脏分支
    NSMutableSet<NSNumber *> *dirtyAncestorTags = [NSMutableSet setWithCapacity:dirtyTags.count * 4];
    for (NSNumber *dirtyTag in dirtyTags) {
        KRTurboDisplayNode *cur = _realNodeMap[dirtyTag];
        while (cur && cur.parentTag) {
            NSNumber *pTag = cur.parentTag;
            if ([dirtyAncestorTags containsObject:pTag]) {
                break;
            }
            [dirtyAncestorTags addObject:pTag];
            cur = _realNodeMap[pTag];
        }
    }

    return [KRTurboDisplayDiffPatch onlyUpdateWithTargetNodeTree:targetTree
                                                    fromNodeTree:_realRootNode
                                                          config:_config
                                                       dirtyTags:dirtyTags
                                             structuralDirtyTags:structuralDirtyTags
                                               dirtyAncestorTags:dirtyAncestorTags];
}

// 更新TurboDisplay首屏
- (void)updateNextTurboDisplayRootNodeIfNeed {
    if (!self.needUpdateNextTurboDisplayRootNode) {
        return ;
    }
    assert([NSThread isMainThread]);
    self.needUpdateNextTurboDisplayRootNode = NO;

    // 挂起diff：挂起期间，真实树为中间态（如loading），且快照树尚未就位，禁止diff-DOM刷新缓存
    if (self.diffSuspended) {
        return;
    }

    if (_closeAutoUpdateTurboDisplay) {
        return ;
    }
    // TB首屏之外，真实树就不支持更新了，那么diff-DOM不执行，直接返回
    if (![_config isPersistentRealTreeEnabled]) {
        return;
    }


    if (_realRootNode && _nextTurboDisplayRootNode) {
        // 限制更新频率，0.5s一次&&delloc兜底更新
        double beginTime = CFAbsoluteTimeGetCurrent();
        BOOL didUpdated = [self applyDirtyDiffDOMToTargetTree:_nextTurboDisplayRootNode];

        double deepCopyCostTime = 0;
        if (didUpdated || _needInitialCacheWrite) {
            _needInitialCacheWrite = NO;
            // copy后异步线程缓存到磁盘持久化
            double beginTime = CFAbsoluteTimeGetCurrent();
            NSLog(@"[缓存写入] diff-DOM 所触发");
            [[KRTurboDisplayCacheManager sharedInstance] cacheWithViewNode:[_nextTurboDisplayRootNode deepCopy]
                                                                  cacheKey:self.turboDisplayCacheKey
                                                         extraCacheContent:@""];
            deepCopyCostTime = (CFAbsoluteTimeGetCurrent() - beginTime) * 1000.0;
        }
        double endTime = CFAbsoluteTimeGetCurrent();
        NSString *log = [NSString stringWithFormat:@"[TurboDisplay] updateNextTurboDisplayRootNode: %.2lfms deepCopyCostTime:%.2lf didUpdated:%d page:%@",(endTime - beginTime) * 1000.0, deepCopyCostTime, didUpdated, _contextParam.pageName];
        [KRLogModule logInfo:log];
    }
}


#pragma mark - 副作用属性（Deferred Prop）延迟生效

/// 接管diff完成后统一触发暂存的副作用属性：走正常 setProp 分发链，宿主 setter 正常执行（副作用每页面实例仅真实触发一次）
- (void)flushDeferredProps {
    if (_deferredProps.count == 0) {
        return;
    }
    NSDictionary<NSNumber *, NSMutableDictionary<NSString *, id> *> *targetProps = _deferredProps;
    _deferredProps = nil;
    [targetProps enumerateKeysAndObjectsUsingBlock:^(NSNumber *tag, NSMutableDictionary<NSString *, id> *props, BOOL *stop) {
        [props enumerateKeysAndObjectsUsingBlock:^(NSString *propKey, id value, BOOL *innerStop) {
            [_renderLayerHandler setPropWithTag:tag propKey:propKey propValue:value];
        }];
    }];
}


#pragma mark - getter

- (NSString *)extraCacheContent {
    return _extraCacheContent;
}

- (NSString *)turboDisplayCacheKey {
    if (!_turboDisplayCacheKey) {
        _turboDisplayCacheKey = [[KRTurboDisplayCacheManager sharedInstance] cacheKeyWithTurboDisplayKey:_turboDisplayKey
                                                                                                pageName:_contextParam.pageName];
    }
    return _turboDisplayCacheKey;
}



#pragma mark - delloc

- (void)dealloc {
    [[NSNotificationCenter defaultCenter] removeObserver:self];
}


@end
