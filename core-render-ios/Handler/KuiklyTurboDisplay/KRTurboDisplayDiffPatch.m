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

#import "KRTurboDisplayDiffPatch.h"
#import "KRTurboDisplayShadow.h"
#import "KRLogModule.h"
#import "UIView+CSS.h"
#import "KuiklyRenderThreadManager.h"
#import "KRTurboDisplayConfig.h"
#import <objc/runtime.h>

#define SCROLL_VIEW @"KRScrollContentView"

@implementation KRTurboDisplayDiffPatch

#pragma mark - TB 首屏Diff
+ (void)diffPatchToRenderingWithRenderLayer:(id<KuiklyRenderLayerProtocol>)renderLayer
                                oldNodeTree:(KRTurboDisplayNode *)oldNodeTree
                                newNodeTree:(KRTurboDisplayNode *)newNodeTree {
    // TB首屏diff，不启用延迟diff，使用默认的全量diff
    [self diffPatchToRenderingWithRenderLayer:renderLayer
                                  oldNodeTree:oldNodeTree
                                  newNodeTree:newNodeTree
                              diffPolicy:KRCacheFirstScreenDiff];
}


// 判断两个节点是否可以复用
+ (BOOL)canReuseNode:(KRTurboDisplayNode *)oldNode newNode:(KRTurboDisplayNode *)newNode fromUpdateNode:(BOOL)fromUpdateNode {
    if (!oldNode || !newNode) {
        return NO;
    }
    
    if (![oldNode.viewName isEqualToString:newNode.viewName]) {
        return NO;
    }
    
    if (oldNode.props.count != newNode.props.count) {
        return NO;
    }
    for (int i = 0; i < newNode.props.count; i++) {
        KRTurboDisplayProp *oldProp = oldNode.props[i];
        KRTurboDisplayProp *newProp = newNode.props[i];
        if (![oldProp.propKey isEqualToString:newProp.propKey]) {
            return NO;
        }
        if (oldProp.propType != newProp.propType) {
            return NO;
        }
        if (oldProp.propType == KRTurboDisplayPropTypeAttr) {
            if (!fromUpdateNode && ![self isBaseAttrKey:oldProp.propKey]) { // 非基础属性的话，如果propValue不一样就无法复用
                if (![self isEqualPropValueWithOldValue:oldProp.propValue newValue:newProp.propValue]) {
                    return NO;
                }
            }
        }
    }
    
  
    // 双指针原地跳过 Module 方法，避免每次校验都创建临时过滤数组
    if (oldNode.hasCallMethods || newNode.hasCallMethods) {
        NSArray<KRTurboDisplayNodeMethod *> *oldMethods = oldNode.callMethods;
        NSArray<KRTurboDisplayNodeMethod *> *newMethods = newNode.callMethods;
        NSUInteger oldIdx = 0;
        NSUInteger newIdx = 0;
        NSUInteger oldCount = oldMethods.count;
        NSUInteger newCount = newMethods.count;
        while (YES) {
            while (oldIdx < oldCount && oldMethods[oldIdx].type != KRTurboDisplayNodeMethodTypeView) {
                oldIdx++;
            }
            while (newIdx < newCount && newMethods[newIdx].type != KRTurboDisplayNodeMethodTypeView) {
                newIdx++;
            }
            BOOL oldEnd = (oldIdx >= oldCount);
            BOOL newEnd = (newIdx >= newCount);
            if (oldEnd != newEnd) {
                return NO;
            }
            if (oldEnd) {
                break;
            }
            KRTurboDisplayNodeMethod *oldMethod = oldMethods[oldIdx++];
            KRTurboDisplayNodeMethod *newMethod = newMethods[newIdx++];
            if (![oldMethod.method isEqualToString:newMethod.method]) {
                return NO;
            }
            if (![self isEqualPropValueWithOldValue:oldMethod.params newValue:newMethod.params]) {
                if (![oldMethod.method isEqualToString:@"contentOffset"]) {
                    return NO;
                }
            }
        }
    }

    
    return YES;
}

// 判断两个属性值是否相等
+ (BOOL)isEqualPropValueWithOldValue:(id)oldValue newValue:(id)newValue {
    if (oldValue == newValue) {
        return YES;
    }
    if ([oldValue isKindOfClass:[NSString class]]) {
        if (!newValue) return NO;
        return [oldValue isEqualToString:newValue];
    }
    if ([oldValue isKindOfClass:[NSNumber class]]) {
        if (!newValue) return NO;
        return [oldValue isEqual:newValue];
    }
    // deepCopy 会产生不同 Shadow 实例，需按内容比对避免 Diff-DOM 误判更新
    if ([oldValue isKindOfClass:[KRTurboDisplayShadow class]] && [newValue isKindOfClass:[KRTurboDisplayShadow class]]) {
        return [oldValue isEqual:newValue];
    }
    return oldValue == newValue;
}

// 判断是否为基础属性（通过一次性预建 BaseAttr 集合实现 O(1) 查找，避免高频字符串拼接与反射调用）
+ (BOOL)isBaseAttrKey:(NSString *)propKey {
    if (!propKey.length) {
        return NO;
    }
    static NSSet<NSString *> *gBaseAttrKeySet = nil;
    static dispatch_once_t onceToken;
    dispatch_once(&onceToken, ^{
        NSMutableSet<NSString *> *keys = [NSMutableSet new];
        NSString *const prefix = @"setCss_";
        const NSUInteger prefixLen = prefix.length;
        Class cls = [UIView class];
        while (cls) {
            unsigned int methodCount = 0;
            Method *methods = class_copyMethodList(cls, &methodCount);
            if (methods) {
                for (unsigned int i = 0; i < methodCount; i++) {
                    const char *selName = sel_getName(method_getName(methods[i]));
                    if (!selName) {
                        continue;
                    }
                    NSString *name = [NSString stringWithUTF8String:selName];
                    if ([name hasPrefix:prefix] && [name hasSuffix:@":"] && name.length > prefixLen + 1) {
                        [keys addObject:[name substringWithRange:NSMakeRange(prefixLen, name.length - prefixLen - 1)]];
                    }
                }
                free(methods);
            }
            cls = class_getSuperclass(cls);
        }
        gBaseAttrKeySet = [keys copy];
    });
    return [gBaseAttrKeySet containsObject:propKey];
}

// 生成渲染视图
+ (void)createRenderViewWithNode:(KRTurboDisplayNode *)node renderLayer:(id<KuiklyRenderLayerProtocol>)renderLayer diffPolicy:(KRFirstScreenDiffPolicy)diffPolicy cacheRootNode:(nullable KRTurboDisplayNode *)cacheRootNode {
    if (!node) {
        return ;
    }
    if ([node.tag isEqual: KRV_ROOT_VIEW_TAG]) { // 根节点不需要创建渲染视图
        // 根节点需要同步Module方法调用（因为仅有根节点用来缓存记录module方法调用）
        for (KRTurboDisplayNodeMethod *method in node.callMethods) {
            if (method.type == KRTurboDisplayNodeMethodTypeModule) { // 仅有rootNode才会有这个module调用记录，这里为了统一
                [renderLayer callModuleMethodWithModuleName:method.name method:method.method params:method.params callback:method.callback];
            }
        }
    } else {
        [renderLayer createRenderViewWithTag:node.tag viewName:node.viewName];
    }
    // 递归给子孩子创建渲染
    [self updateRenderViewWithCurNode:nil newNode:node renderLayer:renderLayer hasParent:NO diffPolicy:diffPolicy cacheRootNode:cacheRootNode];
    // 递归给子孩子创建渲染
    if (node.hasChild) {
        for (KRTurboDisplayNode *subNode in node.children) {
            [self createRenderViewWithNode:subNode renderLayer:renderLayer diffPolicy:diffPolicy cacheRootNode:cacheRootNode];
        }
    }
}

// 删除渲染视图
+ (void)removeRenderViewWithNode:(KRTurboDisplayNode *)node renderLayer:(id<KuiklyRenderLayerProtocol>)renderLayer {
    if (!node) {
        return ;
    }
    [renderLayer removeRenderViewWithTag:node.tag];
    if (node.hasChild) {
        for (KRTurboDisplayNode *subNode in node.children) {
            [self removeRenderViewWithNode:subNode renderLayer:renderLayer];
        }
    }
}

// 创建shadow
+ (void)setShadowForViewToRenderLayerWithShadow:(KRTurboDisplayShadow *)shadow
                                           node:(KRTurboDisplayNode *)node
                                    renderLayer:(id<KuiklyRenderLayerProtocol>)renderLayer {
    // create shadow
    id<KuiklyRenderShadowProtocol> realShadow = [NSClassFromString(shadow.viewName) hrv_createShadow];
    
    // 向shadow增加ContextParam
    [renderLayer setContextParamToShadow:realShadow];
    
    if (!realShadow) {
#if !defined(NS_BLOCK_ASSERTIONS)
        NSString *assertMsg = [NSString stringWithFormat:@"create shadow failed:%@", shadow.viewName];
        NSAssert(NO, assertMsg);
#endif
        return ;
    }
    for (KRTurboDisplayProp *prop in shadow.props) {
        [realShadow hrv_setPropWithKey:prop.propKey propValue:prop.propValue];
    }
    [realShadow hrv_calculateRenderViewSizeWithConstraintSize:[((NSValue *)shadow.constraintSize) CGSizeValue]];
    dispatch_block_t task = nil;
     if ([realShadow respondsToSelector:@selector(hrv_taskToMainQueueWhenWillSetShadowToView)]) {
         task = [realShadow hrv_taskToMainQueueWhenWillSetShadowToView];
     }
    if (task) {
        task();
    }
    [renderLayer setShadowWithTag:node.tag shadow:realShadow];
}

+ (NSArray *)sortScrollIndexWithList:(NSArray *)list {
    return  [list sortedArrayUsingComparator:^NSComparisonResult(KRTurboDisplayNode *  _Nonnull obj1, KRTurboDisplayNode *  _Nonnull obj2) {
        if ([obj1.scrollIndex intValue] < [obj2.scrollIndex intValue]) {
            return NSOrderedAscending;
        } else if ([obj1.scrollIndex intValue] > [obj2.scrollIndex intValue]) {
            return NSOrderedDescending;
        }
        CGFloat index1 = obj1.renderFrame.origin.x + obj1.renderFrame.origin.y;
        CGFloat index2 = obj2.renderFrame.origin.x + obj2.renderFrame.origin.y;
        return index1 < index2 ? NSOrderedAscending: (index1 > index2 ? NSOrderedDescending : NSOrderedSame ) ;
    }];
}

#pragma mark diff-DOM 基于真实树更新快照树，用于将最新的节点状态存入TB收首屏

/**
 * @brief Diff-DOM 实现函数，支持结构变化捕捉时，真实树全量更新快照树；不支持结构变化捕捉时，只对快照树现有的节点覆盖上真实树此些节点的最新状态
 * @param targetNodeTree 被更新的快照树
 * @param fromNodeTree 真实树
 * @return 是否有发生更新
 * @note 根据 KRTurboDisplayConfig.diffDOMMode 决定是否支持结构变化
 * @note 每执行一次 onlyUpdateWithTargetNodeTree 都可以保证当前「快照树」节点及其子树 与 「真实树」同tag（同位置）的节点及其子树一致，因此无需再递归其子树
 */
+ (BOOL)onlyUpdateWithTargetNodeTree:(KRTurboDisplayNode *)targetNodeTree
                        fromNodeTree:(KRTurboDisplayNode *)fromNodeTree
                              config:(nonnull KRTurboDisplayConfig *)config {
    NSMutableSet<NSNumber *> *allTags = [NSMutableSet new];
    if (fromNodeTree) {
        NSMutableArray<KRTurboDisplayNode *> *queue = [NSMutableArray arrayWithObject:fromNodeTree];
        for (NSUInteger i = 0; i < queue.count; i++) {
            KRTurboDisplayNode *node = queue[i];
            if (node.tag) {
                [allTags addObject:node.tag];
            }
            if (node.hasChild) {
                [queue addObjectsFromArray:node.children];
            }
        }
    }
    return [self onlyUpdateWithTargetNodeTree:targetNodeTree
                                 fromNodeTree:fromNodeTree
                                       config:config
                                    dirtyTags:allTags
                          structuralDirtyTags:allTags
                            dirtyAncestorTags:allTags];
}

+ (BOOL)onlyUpdateWithTargetNodeTree:(KRTurboDisplayNode *)targetNodeTree
                        fromNodeTree:(KRTurboDisplayNode *)fromNodeTree
                              config:(nonnull KRTurboDisplayConfig *)config
                           dirtyTags:(NSSet<NSNumber *> *)dirtyTags
                 structuralDirtyTags:(NSSet<NSNumber *> *)structuralDirtyTags
                   dirtyAncestorTags:(NSSet<NSNumber *> *)dirtyAncestorTags {
    // 当前节点不支持「Attr以及结构」的变化，直接返回
    if (!fromNodeTree.nodePersistentChangedEnable) {
        return NO;
    }

    NSNumber *tag = fromNodeTree.tag;
    BOOL isSelfDirty = tag ? [dirtyTags containsObject:tag] : NO;
    BOOL hasDirtyDescendant = tag ? [dirtyAncestorTags containsObject:tag] : NO;
    // 剪枝：自身未脏且无脏后代的子树与快照完全一致，直接跳过
    if (!isSelfDirty && !hasDirtyDescendant) {
        return NO;
    }

    BOOL hasUpdate = NO;
    // 业务开启是否捕捉 首屏的DOM结构变化
    BOOL isStructureAwareEnabled = [config isStructureAwareDiffDOMEnabled];
    BOOL isStructDirty = tag ? [structuralDirtyTags containsObject:tag] : NO;

    // 仅当节点自身变脏时，才校验复用并同步自身属性
    if (isSelfDirty) {
        if ([self canReuseNode:targetNodeTree newNode:fromNodeTree fromUpdateNode:YES]) {
            if ([self updateNodeWithTargetNode:targetNodeTree fromNode:fromNodeTree]) {
                hasUpdate = YES;
            }
        } else {
            if (isStructureAwareEnabled) {
                // 新增：结构不同，全量替换「快照树」此位置节点的内容
                [self structReplaceNodeContentWithTargetNode:targetNodeTree fromNode:fromNodeTree];
                return YES;
            }
            // 旧模式：不可复用则不更新（保持原有行为）
            return NO;
        }
    }

    // 既无子节点结构变更也无脏后代，无需继续下钻子树
    if (!isStructDirty && !hasDirtyDescendant) {
        return hasUpdate;
    }

    BOOL targetNodeHasChild = targetNodeTree.hasChild;
    BOOL fromNodeHasChild = fromNodeTree.hasChild;

    // 父节点发生结构变更（增删子节点/重排/scrollIndex），按结构模式更新 children
    if (isStructDirty) {
        if (targetNodeHasChild && fromNodeHasChild) {
            if (isStructureAwareEnabled) {
                // 新增：更新「快照树」当前节点的children（支持结构变化），目的在于确保 「快照树」从根节点开始每层都和「真实树」结构一致，节点的tag也全部一致 => 直接扭正「快照树」的异常节点
                if ([self structUpdateChildrenWithTargetNode:targetNodeTree fromNode:fromNodeTree config:config dirtyTags:dirtyTags structuralDirtyTags:structuralDirtyTags dirtyAncestorTags:dirtyAncestorTags]) {
                    hasUpdate = YES;
                }
            } else {
                // 仅递归更新已有的子节点属性，不处理结构变化，使用的原始逻辑
                if ([self legacyUpdateChildrenWithTargetNode:targetNodeTree fromNode:fromNodeTree config:config dirtyTags:dirtyTags structuralDirtyTags:structuralDirtyTags dirtyAncestorTags:dirtyAncestorTags]) {
                    hasUpdate = YES;
                }
            }
        } else if (isStructureAwareEnabled) {
            // 新增：支持结构变化时，处理子节点数量变化的边界情况
            if (!targetNodeHasChild && fromNodeHasChild) {
                // 快照树无子节点，真实树有子节点 -> 添加子节点
                targetNodeTree.children = [NSMutableArray new];
                for (KRTurboDisplayNode *child in fromNodeTree.children) {
                    KRTurboDisplayNode *copyChild = [child deepCopy];
                    copyChild.parentTag = targetNodeTree.tag;
                    [targetNodeTree.children addObject:copyChild];
                }
                hasUpdate = YES;
            } else if(targetNodeHasChild && !fromNodeHasChild) {
                // 快照树有子节点，真实树无子节点 -> 清空子节点
                [targetNodeTree.children removeAllObjects];
                hasUpdate = YES;
            }
        }
    // 仅后代有脏节点时，跳过无关兄弟节点并直接按 tag 匹配下钻脏分支
    } else if (hasDirtyDescendant && targetNodeHasChild && fromNodeHasChild) {
        if (!isStructureAwareEnabled && [targetNodeTree.viewName isEqualToString:SCROLL_VIEW]) {
            if ([self legacyUpdateChildrenWithTargetNode:targetNodeTree fromNode:fromNodeTree config:config dirtyTags:dirtyTags structuralDirtyTags:structuralDirtyTags dirtyAncestorTags:dirtyAncestorTags]) {
                hasUpdate = YES;
            }
        } else {
            NSArray<KRTurboDisplayNode *> *targetChildren = targetNodeTree.children;
            NSArray<KRTurboDisplayNode *> *fromChildren = fromNodeTree.children;
            NSUInteger targetCount = targetChildren.count;
            NSMutableDictionary<NSNumber *, KRTurboDisplayNode *> *targetMap = nil;
            for (NSUInteger i = 0; i < fromChildren.count; i++) {
                KRTurboDisplayNode *fromChild = fromChildren[i];
                NSNumber *childTag = fromChild.tag;
                if (!childTag || (![dirtyTags containsObject:childTag] && ![dirtyAncestorTags containsObject:childTag])) {
                    continue;
                }
                // 优先同下标 O(1) 命中目标子节点，失配时再懒建 tag 索引兜底
                KRTurboDisplayNode *targetChild = nil;
                if (i < targetCount && [targetChildren[i].tag isEqual:childTag]) {
                    targetChild = targetChildren[i];
                } else {
                    if (!targetMap) {
                        targetMap = [NSMutableDictionary dictionaryWithCapacity:targetCount];
                        for (KRTurboDisplayNode *tc in targetChildren) {
                            if (tc.tag) targetMap[tc.tag] = tc;
                        }
                    }
                    targetChild = targetMap[childTag];
                }
                if (targetChild && [self onlyUpdateWithTargetNodeTree:targetChild fromNodeTree:fromChild config:config dirtyTags:dirtyTags structuralDirtyTags:structuralDirtyTags dirtyAncestorTags:dirtyAncestorTags]) {
                    hasUpdate = YES;
                }
            }
        }
    }
    return hasUpdate;
}

/**
 * @brief 旧模式：仅递归更新已有的子节点属性，不处理结构变化
 */
+ (BOOL)legacyUpdateChildrenWithTargetNode:(KRTurboDisplayNode *)targetNode
                                  fromNode:(KRTurboDisplayNode *)fromNode
                                    config:(nonnull KRTurboDisplayConfig *)config
                                 dirtyTags:(NSSet<NSNumber *> *)dirtyTags
                       structuralDirtyTags:(NSSet<NSNumber *> *)structuralDirtyTags
                         dirtyAncestorTags:(NSSet<NSNumber *> *)dirtyAncestorTags {
    BOOL hasUpdate = NO;
    
    NSArray *targetChildren = targetNode.children;
    NSArray *fromChildren = fromNode.children;
    
    if ([targetNode.viewName isEqualToString:SCROLL_VIEW]) {
        targetChildren = [self sortScrollIndexWithList:targetChildren];
        fromChildren = [self sortScrollIndexWithList:fromChildren];
        
        if (targetChildren.count && fromChildren.count >= targetChildren.count
            && fromNode.renderFrame.size.height > fromNode.renderFrame.size.width) { // 纵向列表 可滚动容器直接替换内容（keep原有节点个数）
            NSMutableArray *newTargetChildren = [[[fromChildren mutableCopy] subarrayWithRange:NSMakeRange(0, targetChildren.count)] mutableCopy];;
            for (KRTurboDisplayNode *node in newTargetChildren) {
                node.parentTag = targetNode.tag;
            }
            targetNode.children = newTargetChildren;
            return YES;
        }
    }
    
    int fromIndex = 0;
    for (int i = 0; i < targetChildren.count; i++) {
        KRTurboDisplayNode *targetChild = targetChildren[i];
        KRTurboDisplayNode *fromChild = [self nextNodeForUpdateWithChildern:fromChildren fromIndex:&fromIndex targetNode:targetChild];
        // 保持 fromIndex 同步推进的同时，仅对命中脏分支的子节点递归更新
        if (fromChild && fromChild.tag &&
            ([dirtyTags containsObject:fromChild.tag] || [dirtyAncestorTags containsObject:fromChild.tag]) &&
            [self onlyUpdateWithTargetNodeTree:targetChild fromNodeTree:fromChild config:config dirtyTags:dirtyTags structuralDirtyTags:structuralDirtyTags dirtyAncestorTags:dirtyAncestorTags]) {
            hasUpdate = YES;
        }
        fromIndex++;
    }
    
    return hasUpdate;
}

+ (KRTurboDisplayNode *)nextNodeForUpdateWithChildern:(NSArray *)fromChildern fromIndex:(int *)fromIndex targetNode:(KRTurboDisplayNode *)targetNode {
    for (int i = *fromIndex; i < fromChildern.count; i++) {
        KRTurboDisplayNode *nextTargetNode = fromChildern[i];
        if ([nextTargetNode.tag isEqual:targetNode.tag]) {
            *fromIndex = i;
            return nextTargetNode;
        }
     }
    return fromChildern.count > (*fromIndex) ? fromChildern[*fromIndex] : nil;;
}

+ (BOOL)updateNodeWithTargetNode:(KRTurboDisplayNode *)node fromNode:(KRTurboDisplayNode *)fromNode {
    BOOL hasUpdate = NO;
    if (node.viewName != fromNode.viewName && ![node.viewName isEqualToString:fromNode.viewName]) {
        node.viewName = fromNode.viewName;
        hasUpdate = YES;
    }
    if (node.props.count == fromNode.props.count) {
        for (int i = 0; i < node.props.count; i++) {
            if ([self updatePropWithTargetProp:node.props[i] fromNode:fromNode.props[i]]) {
                hasUpdate = YES;
            }
        }
    }
    return hasUpdate;
}

+ (BOOL)updatePropWithTargetProp:(KRTurboDisplayProp *)prop fromNode:(KRTurboDisplayProp *)fromProp {
    BOOL hasUpdate = NO;
    
    if (prop.propType != fromProp.propType) {
        prop.propType = fromProp.propType;
        hasUpdate = YES;
    }
    
    if (prop.propKey != fromProp.propKey && ![prop.propKey isEqualToString:fromProp.propKey]) {
        prop.propKey = fromProp.propKey;
        hasUpdate = YES;
    }
    
    if (![self isEqualPropValueWithOldValue:prop.propValue newValue:fromProp.propValue]) {
        if (prop.propType == KRTurboDisplayPropTypeFrame) {
            
        }
        prop.propValue = fromProp.propValue;
        hasUpdate = YES;
    }
    return hasUpdate;
}


/**
 * @brief 结构感知更新子节点（支持增删改）
 * @param targetNode 目标节点（快照树）
 * @param fromNode 来源节点（真实树）
 * @return 是否有发生更新
 * @note 新模式方法，在旧方法名前加 struct 前缀
 */
+ (BOOL)structUpdateChildrenWithTargetNode:(KRTurboDisplayNode *)targetNode
                                  fromNode:(KRTurboDisplayNode *)fromNode
                                    config:(nonnull KRTurboDisplayConfig *)config
                                 dirtyTags:(NSSet<NSNumber *> *)dirtyTags
                       structuralDirtyTags:(NSSet<NSNumber *> *)structuralDirtyTags
                         dirtyAncestorTags:(NSSet<NSNumber *> *)dirtyAncestorTags {
    BOOL hasUpdate = NO;
    
    NSMutableArray *targetChildren = targetNode.children;   // 快照树当前节点的子节点数组
    NSArray *fromChildren = fromNode.children;              // 真实树当前节点的子节点数组
    
    // 1. ScrollView 仅做排序，不做特殊替换处理
    if ([targetNode.viewName isEqualToString:SCROLL_VIEW]) {
        targetChildren = [[self sortScrollIndexWithList:targetChildren] mutableCopy];
        fromChildren = [self sortScrollIndexWithList:fromChildren];
    }
    
    // 2. 基于真实树（新树）更新快照树（旧树）当前节点的children
    // 构建快照树子节点的tag索引
    NSMutableDictionary<NSNumber *, KRTurboDisplayNode *> *targetChildrenMap = [NSMutableDictionary new];
    for (KRTurboDisplayNode *child in targetChildren) {
        if (child.tag) {
            targetChildrenMap[child.tag] = child;
        }
    }
    
    // 按照真实树的顺序重建快照树的children数组
    NSMutableArray *newTargetChildren = [NSMutableArray new];
    
    for (KRTurboDisplayNode *fromChild in fromChildren) {
        if (!fromChild.tag) {
            continue;
        }
        
        KRTurboDisplayNode *existingTargetChild = targetChildrenMap[fromChild.tag];
        if (existingTargetChild) {
            // 情况1：有新有旧 - 仅当子节点自身或后代为脏时才递归更新
            if (([dirtyTags containsObject:fromChild.tag] || [dirtyAncestorTags containsObject:fromChild.tag]) &&
                [self onlyUpdateWithTargetNodeTree:existingTargetChild fromNodeTree:fromChild config:config dirtyTags:dirtyTags structuralDirtyTags:structuralDirtyTags dirtyAncestorTags:dirtyAncestorTags]) {
                hasUpdate = YES;
            }
            [newTargetChildren addObject:existingTargetChild];  // 按照位置依次的加入
            [targetChildrenMap removeObjectForKey:fromChild.tag];
        } else {
            // 情况2：有新无旧 - 从真实树deepCopy节点，插入到对应位置
            KRTurboDisplayNode *newNode = [fromChild deepCopy];
            newNode.parentTag = targetNode.tag;
            [newTargetChildren addObject:newNode];
            hasUpdate = YES;
        }
    }
    
    // 处理情况3：无新有旧 - 删除快照树中存在但真实树中不存在的节点
    // targetChildrenMap中剩余的节点就是需要删除的,这些节点不会被加入newTargetChildren
    if (targetChildrenMap.count > 0) {
        hasUpdate = YES;
    }
    
    targetNode.children = newTargetChildren;
    return hasUpdate;
}

/**
 * @brief 结构感知全量替换节点内容（节点不可复用时执行）
 * @param targetNode 目标节点（快照树）
 * @param fromNode 来源节点（真实树）
 * @note 新模式方法，在旧方法名前加 struct 前缀
 */
+ (void)structReplaceNodeContentWithTargetNode:(KRTurboDisplayNode *)targetNode fromNode:(KRTurboDisplayNode *)fromNode {
    
    // 不用补充异常检查，targetNode 和 fromNode 二者不会为nil，原因是递归执行 onlyUpdate 的节点，始终是新旧节点同时不为nil，除了根节点
    NSNumber *originParentTag = targetNode.parentTag;
    targetNode.viewName = [fromNode.viewName copy];
    targetNode.parentTag = originParentTag;     // 保持原有的父子关系
    
    // 复制props
    [targetNode.props removeAllObjects];
    for (KRTurboDisplayProp *prop in fromNode.props) {
        [targetNode.props addObject:[prop deepCopy]];
    }
    
    // 复制callMethods
    [targetNode.callMethods removeAllObjects];
    for (KRTurboDisplayNodeMethod *method in fromNode.callMethods) {
        [targetNode.callMethods addObject:[method deepCopy]];
    }
    
    // 复制children
    [targetNode.children removeAllObjects];
    for (KRTurboDisplayNode *child in fromNode.children) {
        KRTurboDisplayNode *copyChild = [child deepCopy];
        copyChild.parentTag = targetNode.tag;
        [targetNode.children addObject:copyChild];
    }
    
}



#pragma mark - Delayed Diff Implementation (延迟模式 - 新机制)

/// 延迟 Diff：分阶段执行，当前帧执行事件回放，渲染指令延迟到跨端侧渲染指令全部到达后执行
+ (void)delayedDiffPatchToRenderingWithRenderLayer:(id<KuiklyRenderLayerProtocol>)renderLayer
                                       oldNodeTree:(KRTurboDisplayNode *)oldNodeTree
                                       newNodeTree:(KRTurboDisplayNode *)newNodeTree
                                        completion:(dispatch_block_t)completion {
    // 第二次diff-view - 阶段1：仅当懒渲染期间捕获过待回放事件时执行，无事件直接跳过整树遍历
    if (oldNodeTree.hasPendingLazyEvents) {
        [self diffPatchToRenderingWithRenderLayer:renderLayer
                                      oldNodeTree:oldNodeTree
                                      newNodeTree:newNodeTree
                                       diffPolicy:KRRealFirstScreenDiffEventReplay];
    }
    
    // 第二次diff-view - 阶段2：在 Kuikly 线程队列末尾添加任务，等待跨端侧渲染指令全部到达后执行延迟渲染
    [KuiklyRenderThreadManager performOnContextQueueWithBlock:^{
        // 第二次diff-view - 阶段3：回到主线程执行 Tag 置换 + 属性更新
        [KuiklyRenderThreadManager performOnMainQueueWithTask:^{
            [self diffPatchToRenderingWithRenderLayer:renderLayer
                                          oldNodeTree:oldNodeTree
                                          newNodeTree:newNodeTree
                                           diffPolicy:KRRealFirstScreenDiffPropUpdate];
            
            if (completion) {
                completion();
            }
        } sync:NO];
    }];
}


// 带有不同策略的diff-view
+ (void)diffPatchToRenderingWithRenderLayer:(id<KuiklyRenderLayerProtocol>)renderLayer
                                oldNodeTree:(KRTurboDisplayNode *)oldNodeTree
                                newNodeTree:(KRTurboDisplayNode *)newNodeTree
                                 diffPolicy:(KRFirstScreenDiffPolicy)diffPolicy {
    KRTurboDisplayNode *cacheRootNode = (diffPolicy == KRCacheFirstScreenDiff && !oldNodeTree) ? newNodeTree : nil;
    // 逐层比较，属性和事件key不一样，就删除该节点，如果仅属性值变化就update该属性
    // 能否复用
    if ([self canReuseNode:oldNodeTree newNode:newNodeTree fromUpdateNode:NO]) {
        // 更新渲染视图
        [self updateRenderViewWithCurNode:oldNodeTree newNode:newNodeTree renderLayer:renderLayer hasParent:YES diffPolicy:diffPolicy cacheRootNode:cacheRootNode];
        
        NSArray *aChilden = oldNodeTree.children;
        NSArray *bChilden = newNodeTree.children;
        
        if ([oldNodeTree.viewName isEqualToString:SCROLL_VIEW]) { // 可滚动容器节点孩子需要排序
            aChilden = [self sortScrollIndexWithList:aChilden];
            bChilden = [self sortScrollIndexWithList:bChilden];
         }
        
        for (int i = 0; i < MAX(aChilden.count, bChilden.count); i++) {
            KRTurboDisplayNode *oldNode = aChilden.count > i ? aChilden[i] : nil;
            KRTurboDisplayNode *newNode = bChilden.count > i ? bChilden[i] : nil;
            [self diffPatchToRenderingWithRenderLayer:renderLayer oldNodeTree:oldNode newNodeTree:newNode diffPolicy:diffPolicy];
        }
    } else {
        // 仅事件回放模式下，不执行删除和创建操作
        if (diffPolicy == KRRealFirstScreenDiffEventReplay) {
            return;
        }
        // 删除渲染视图
        [self removeRenderViewWithNode:oldNodeTree renderLayer:renderLayer];
        // 新建渲染视图
        [self createRenderViewWithNode:newNodeTree renderLayer:renderLayer diffPolicy:diffPolicy cacheRootNode:cacheRootNode];
    }
}

// 更新渲染视图（核心修改：新增 diffPolicy 参数）
+ (void)updateRenderViewWithCurNode:(KRTurboDisplayNode *)curNode
                            newNode:(KRTurboDisplayNode *)newNode
                        renderLayer:(id<KuiklyRenderLayerProtocol>)renderLayer
                          hasParent:(BOOL)hasParent
                         diffPolicy:(KRFirstScreenDiffPolicy)diffPolicy
                      cacheRootNode:(nullable KRTurboDisplayNode *)cacheRootNode {
    
    // 事件回放不执行tag置换
    if (diffPolicy != KRRealFirstScreenDiffEventReplay) {
        if (curNode.tag && newNode.tag && ![newNode.tag isEqual:curNode.tag]) {
            [renderLayer updateViewTagWithCurTag:curNode.tag newTag:newNode.tag];
        }
    }
    // 属性全量更新
    for (int i = 0; i < MAX(curNode.props.count, newNode.props.count) ; i++) {
        KRTurboDisplayProp *curProp = curNode.props.count > i ? curNode.props[i] : nil;
        KRTurboDisplayProp *newProp = newNode.props.count > i ? newNode.props[i] : nil;
        
        // 优先执行事件的回放，把原本的diff-view的工作延后到事件回放执行结束之后再执行
        if (newProp.propType == KRTurboDisplayPropTypeEvent) {
            // 事件处理：分为事件回放和事件绑定两部分
            switch (diffPolicy) {
                case KRCacheFirstScreenDiff:
                    // 经典模式：执行事件回放 + 绑定新事件
                    if (curProp) {
                        // 回放缓存的事件到业务真实的 callback【根据事件类型获取回放策略】
                        KREventReplayPolicy policy = [KRTurboDisplayProp replayPolicyForEventKey:newProp.propKey];
                        [curProp performLazyEventToCallback:newProp.propValue withPolicy:policy];
//                        [curProp performLazyEventToCallback:newProp.propValue];     // 旧逻辑，所有事件全部全量回放
                    } else {
                        // 构建临时 callback（用于延迟回放）
                        [newProp lazyEventIfNeedWithRootNode:cacheRootNode];
                    }
                    [renderLayer setPropWithTag:newNode.tag propKey:newProp.propKey propValue:newProp.propValue];
                    break;
                case KRRealFirstScreenDiffEventReplay:
                    // 延迟模式阶段1：仅执行事件回放
                    if (curProp) {
                        KREventReplayPolicy policy = [KRTurboDisplayProp replayPolicyForEventKey:newProp.propKey];
                        [curProp performLazyEventToCallback:newProp.propValue withPolicy:policy];
                    }
                    break;
                case KRRealFirstScreenDiffPropUpdate:
                    // 兜底事件回放：回放阶段1~阶段3之间临时Block新捕获的事件（阶段1已回放的事件已从队列清除，不会重复）
                    if (curProp) {
                        KREventReplayPolicy policy = [KRTurboDisplayProp replayPolicyForEventKey:newProp.propKey];
                        [curProp performLazyEventToCallback:newProp.propValue withPolicy:policy];
                    }
                    // 延迟模式阶段3：绑定业务真实的 Event
                    [renderLayer setPropWithTag:newNode.tag propKey:newProp.propKey propValue:newProp.propValue];
                    break;
            }
        } else if (diffPolicy == KRCacheFirstScreenDiff || diffPolicy == KRRealFirstScreenDiffPropUpdate) {
            // 非事件类型的属性：仅在 TB首屏 或 属性更新阶段 执行
            if (newProp.propType == KRTurboDisplayPropTypeAttr) {
                if (![self isEqualPropValueWithOldValue:curProp.propValue newValue:newProp.propValue]) {
                    [renderLayer setPropWithTag:newNode.tag propKey:newProp.propKey propValue:newProp.propValue];
                }
            } else if (newProp.propType == KRTurboDisplayPropTypeFrame) {
                if (curProp.propValue && CGRectEqualToRect([((NSValue *)curProp.propValue) CGRectValue],
                                                           [((NSValue *)newProp.propValue) CGRectValue])) {
                    // nothing to do
                } else {
                   [renderLayer setRenderViewFrameWithTag:newNode.tag frame:[((NSValue *)newProp.propValue) CGRectValue]];
                }
            } else if (newProp.propType == KRTurboDisplayPropTypeShadow) {
                if (newNode.renderShadow) {
                    [renderLayer setShadowWithTag:newNode.tag shadow:newNode.renderShadow];
                } else {
                    [self setShadowForViewToRenderLayerWithShadow:(KRTurboDisplayShadow *)newProp.propValue node:newNode renderLayer:renderLayer];
                }
            } else if (newProp.propType == KRTurboDisplayPropTypeInsert) {
                if (!hasParent) {
                    [renderLayer insertSubRenderViewWithParentTag:newNode.parentTag childTag:newNode.tag atIndex:[newProp.propValue intValue]];
                }
            }
        }
    }
    
    // ========== 阶段3：View 方法调用（仅在非事件回放模式下执行）==========
    if (diffPolicy == KRRealFirstScreenDiffEventReplay) {
        return;
    }
    
    // 同步View方法调用（双指针原地匹配共同前缀，消除临时数组分配）
    if (newNode.hasCallMethods) {
        NSArray<KRTurboDisplayNodeMethod *> *newMethods = newNode.callMethods;
        NSArray<KRTurboDisplayNodeMethod *> *curMethods = curNode.hasCallMethods ? curNode.callMethods : nil;
        NSUInteger curIdx = 0;
        NSUInteger newIdx = 0;
        NSUInteger curCount = curMethods.count;
        NSUInteger newCount = newMethods.count;
        while (newIdx < newCount) {
            if (newMethods[newIdx].type != KRTurboDisplayNodeMethodTypeView) {
                newIdx++;
                continue;
            }
            while (curIdx < curCount && curMethods[curIdx].type != KRTurboDisplayNodeMethodTypeView) {
                curIdx++;
            }
            if (curIdx >= curCount) {
                break;
            }
            KRTurboDisplayNodeMethod *curMethod = curMethods[curIdx];
            KRTurboDisplayNodeMethod *newMethod = newMethods[newIdx];
            if (![curMethod.method isEqualToString:newMethod.method]
                || ![self isEqualPropValueWithOldValue:curMethod.params newValue:newMethod.params]) {
                break;
            }
            curIdx++;
            newIdx++;
        }
        for (; newIdx < newCount; newIdx++) {
            KRTurboDisplayNodeMethod *method = newMethods[newIdx];
            if (method.type == KRTurboDisplayNodeMethodTypeView) {
                [renderLayer callViewMethodWithTag:newNode.tag method:method.method params:method.params callback:method.callback];
            }
        }
    }
}


@end
