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

#import "KRScrollView.h"
#import "KRComponentDefine.h"
#import "KuiklyRenderView.h"
#import "KRWrapperView.h"
#import "KRMultiDelegateProxy.h"
#import "KRConvertUtil.h"
#import "KRScrollViewOffsetAnimator.h"
#import "KRScrollView+NestedScroll.h"
#import "NestedScrollCoordinator.h"
#import "NSObject+KR.h"
#import "KRContentOffsetAnimator.h"

typedef NS_ENUM(NSUInteger, KRSetContentOffsetAnimation) {
    KRSetContentOffsetAnimationSpring = 0,
    KRSetContentOffsetAnimationLinear = 1,
};

/*
 * @brief 暴露给Kotlin侧调用的Scoller组件
 */
@interface KRScrollView()<UIScrollViewDelegate, KRScrollViewOffsetAnimatorDelegate, UIGestureRecognizerDelegate>

/** attr is bouncesEnable  */
@property (nonatomic, strong) NSNumber *KUIKLY_PROP(bouncesEnable);
/** attr is pagingEnabled  */
@property (nonatomic, strong) NSNumber *KUIKLY_PROP(pagingEnabled);
/** attr is isComposePager  */
@property (nonatomic, strong) NSNumber *KUIKLY_PROP(isComposePager);
/** attr is scrollEnabled  */
@property (nonatomic, strong) NSNumber *KUIKLY_PROP(scrollEnabled);
/** attr is showScrollerIndicator  */
@property (nonatomic, strong) NSNumber *KUIKLY_PROP(showScrollerIndicator);
/** attr is directionRow  */
@property (nonatomic, strong) NSNumber *KUIKLY_PROP(directionRow);
/** attr is css_dynamicSyncScrollDisable */
@property (nonatomic, strong) NSNumber *KUIKLY_PROP(dynamicSyncScrollDisable);
/** attr is minContentOffset */
@property (nonatomic, strong) NSNumber *KUIKLY_PROP(limitHeaderBounces);
/** attr is flingEnable */
@property (nonatomic, strong) NSNumber *KUIKLY_PROP(flingEnable);
/** attr is hideTopScrollEdgeEffect (iOS 26+) */
@property (nonatomic, strong) NSNumber *KUIKLY_PROP(hideTopScrollEdgeEffect);
/** attr is hideBottomScrollEdgeEffect (iOS 26+) */
@property (nonatomic, strong) NSNumber *KUIKLY_PROP(hideBottomScrollEdgeEffect);
/** attr nestedScroll */
@property (nonatomic, strong) NSString *KUIKLY_PROP(nestedScroll);
/** event is scroll  */
@property (nonatomic, strong) KuiklyRenderCallback KUIKLY_PROP(scroll);
/** event is dragBegin  */
@property (nonatomic, strong) KuiklyRenderCallback KUIKLY_PROP(dragBegin);
/** event is dragEnd  */
@property (nonatomic, strong) KuiklyRenderCallback KUIKLY_PROP(dragEnd);
/** event is willDragEnd  */
@property (nonatomic, strong) KuiklyRenderCallback KUIKLY_PROP(willDragEnd);
/** event is scrollEnd  */
@property (nonatomic, strong) KuiklyRenderCallback KUIKLY_PROP(scrollEnd);
/** event is scrollToTop  */
@property (nonatomic, strong) KuiklyRenderCallback KUIKLY_PROP(scrollToTop);


@end

@implementation KRScrollView {
    /** scrollEventCallback */
    KuiklyRenderCallback _scrollEventCallback;
    /** 松手时offsetY小于insetTop设置该contentInset for 下拉刷新组件 */
    UIEdgeInsets _contentInsetWhenEndDrag;
    /**
     * 业务通过 contentInset / contentInsetWhenEndDrag 属性声明的基础 inset。
     * contentInset 只由业务显式决定，不随 contentOffset 越界而隐式扩张；
     * 否则「inset 撑大 → UIScrollView 允许更负 offset → 再撑大」形成正反馈累积。
     */
    UIEdgeInsets _baseContentInset;
    /* wrapper self view*/
    __weak KRWrapperView *_wrapperView;
    /* 一对多代理转发 */
    KRMultiDelegateProxy *_delegateProxy;
    /** 松手时吸附位置 */
    CGPoint *_targetContentOffset;
    /** is first layout */
    BOOL _didLayout;
    /** 下次列表滚动动画结束回调 */
    dispatch_block_t _nextEndScrollingAnimationCallback;
    /**是否正在拖拽中，因系统isDragging不准，所以独立维护**/
    BOOL _isCurrentlyDragging;
    /** displaylink驱动的offset动画器 */
    KRScrollViewOffsetAnimator *_offsetAnimator;
    /**忽略分发ScrollEvent**/
    BOOL _ignoreDispatchScrollEvent;
    KRContentOffsetAnimator *_ku_coreAnimator;
}
@synthesize hr_rootView;
@synthesize lastContentOffset = _lastContentOffset;
KUIKLY_NESTEDSCROLL_PROTOCOL_PROPERTY_IMP

#pragma mark - init

- (instancetype)initWithFrame:(CGRect)frame {
    if (self = [super initWithFrame: frame]) {
        #if !TARGET_OS_OSX // [macOS]
        if (@available(iOS 13.0, *)) {
            self.automaticallyAdjustsScrollIndicatorInsets = NO;
        }
        self.contentInsetAdjustmentBehavior = UIScrollViewContentInsetAdjustmentNever;
        self.delaysContentTouches = NO;
        #else // [macOS]
        // macOS: 启用 layer-backed 支持 clipPath
        self.wantsLayer = YES;
        #endif // [macOS]
        self.alwaysBounceVertical = YES;
        #if !TARGET_OS_OSX // [macOS]
        // 横滑 Scroller 边界让位：接管 pan 的手势仲裁参与权（见 gestureRecognizer:shouldRequireFailureOfGestureRecognizer:）。
        // UIScrollView 的 pan 默认无 delegate（实测设置后系统也不会覆写），接管不覆盖任何既有逻辑。
        self.panGestureRecognizer.delegate = self;
        #endif // [macOS]
        _delegateProxy = [KRMultiDelegateProxy alloc];
        [_delegateProxy addDelegate:self];
        self.delegate = (id<UIScrollViewDelegate>)_delegateProxy;
    }
    return self;
    
}

#if !TARGET_OS_OSX // [macOS]

/// 横滑 Scroller 边界让位。
///
/// 问题：占满屏幕的横向滚动容器（横滑 Scroller / 横向 List / PageList）的 pan 在
/// 手势互斥竞争中总是先于宿主返回手势进入 Began，把返回手势无声挤死，侧滑返回失效；
/// 且滚到边界后 pan 依然保持识别（alwaysBounce 橡皮筋），表现为「滚不动也不放行」。
///
/// 方案：满足「横向滚动 + 处于左边界（无法继续向右滚） + 拖动方向朝右（返回方向）」时
/// 返回 YES，声明本 pan 必须等对方（宿主返回手势）先分出胜负：
/// - 对方开始（用户向右拖）→ 本 pan 被强制失败，触摸交还宿主侧滑返回；
/// - 对方判负（方向不符、导航栈在底等）→ 本 pan 照常开始，正常滚动不受影响。
/// 其余情况（纵向滚动、非左边界、向左拖）一律返回 NO，行为与未设置 delegate 时完全一致。
///
/// 刻意不做触摸起点位置判定，保证规则与业务布局无关（贴边 10pt 或 100pt 同一规则）：
/// - 边缘型返回手势宿主（系统 interactivePopGestureRecognizer）：激活带由系统手势自身
///   执行（仅跟踪左缘约 20pt 内开始的触摸），中部起滑不进入仲裁，无需重复判定；
/// - 全屏型返回手势宿主（如 FDFullscreenPopGesture）：契约本就是任意位置可返回，
///   起点判定反而与宿主语义冲突；且让位前提是「滚不动」，滚得动时 pan 永远优先，
///   不存在误让位。
///
/// 通道选择：iOS 18 实测 scroll pan 进入 Began 前不咨询 gestureRecognizerShouldBegin:
/// （delegate 版与 UIView 实例方法版均零调用），本依赖询问是唯一可验证生效的通道。
/// 若未来 iOS 仲裁机制变化导致本方法不再被咨询，让位将静默退化为修复前的拦截状态
/// （不崩溃、滚动不受影响），可用回归页 BugReproIosEdgePanConflictTargetPage 验证。
- (BOOL)gestureRecognizer:(UIGestureRecognizer *)gestureRecognizer shouldRequireFailureOfGestureRecognizer:(UIGestureRecognizer *)otherGestureRecognizer {
    if (gestureRecognizer != self.panGestureRecognizer) {
        return NO;
    }
    // 只与「挂在自身或祖先容器上的 pan/边缘 pan」建立依赖（宿主返回手势的形态；
    // 排除挂在滚动容器上的内部识别器与内容区子视图的手势，避免破坏嵌套滚动/子控件拖动）
    BOOL otherIsPan = [otherGestureRecognizer isKindOfClass:[UIPanGestureRecognizer class]] ||
                      [otherGestureRecognizer isKindOfClass:[UIScreenEdgePanGestureRecognizer class]];
    if (!otherIsPan) {
        return NO;
    }
    UIView *otherView = otherGestureRecognizer.view;
    if (otherView != self && ![self isDescendantOfView:otherView]) {
        return NO;
    }
    // 仅处理横向 Scroller；纵向滚动行为保持默认
    if (![_css_directionRow boolValue]) {
        return NO;
    }
    // 不处于左边界（内容还能向右滚回去）时正常识别——此时滚回上一屏才是正确响应，而非触发返回
    if (self.contentOffset.x > 0.01f) {
        return NO;
    }
    UIPanGestureRecognizer *pan = (UIPanGestureRecognizer *)self.panGestureRecognizer;
    // 拖动方向已可判且向左（可滚方向）时不建立依赖，避免多余等待；
    // 方向未定（依赖询问早于阈值）时先建立，返回 pan 会因方向不符快速判负，代价仅数 pt 延迟
    if ([pan translationInView:self].x < 0) {
        return NO;
    }
    return YES;
}

#endif // [macOS]

#pragma mark - KuiklyRenderViewExportProtocol

- (void)hrv_setPropWithKey:(NSString *)propKey propValue:(id)propValue {
    KUIKLY_SET_CSS_COMMON_PROP;
}

- (void)hrv_callWithMethod:(NSString *)method params:(NSString *)params callback:(KuiklyRenderCallback)callback {
    if ([method isEqualToString:@"contentOffset"]) {
        [self css_contentOffsetWithParams:params];
    } else if ([method isEqualToString:@"contentInset"]) {
        [self css_contentInsetWithParams:params];
    } else if ([method isEqualToString:@"contentInsetWhenEndDrag"]) {
        [self css_contentInsetWhenEndDragWithParams:params];
    } else if ([method isEqualToString:@"abortContentOffsetAnimate"]) {
        [self css_abortContentOffsetAnimate];
    } else if ([method isEqualToString:@"prepareForComposeReuse"]) {
        [self css_prepareForComposeReuse];
    }
}

#pragma mark - abort animate

- (void)css_abortContentOffsetAnimate {
    // 停止 KRContentOffsetAnimator 动画
    [_ku_coreAnimator stop];
    _ku_coreAnimator = nil;

    // 停止 KRScrollViewOffsetAnimator 动画
    [_offsetAnimator cancel];
    _offsetAnimator = nil;

    _ignoreDispatchScrollEvent = NO;
    
    CGPoint currentOffset = self.contentOffset;
    [self setContentOffset:currentOffset animated:NO];
    
    _nextEndScrollingAnimationCallback = nil;
}

// Clear transient state for Compose DSL reuse. Kotlin side overwrites contentSize/contentOffset immediately after.
- (void)css_prepareForComposeReuse {
    // Required: ensures dispatchScrollEventWithCurOffset: fires on restored offset,
    // otherwise ignoreScrollOffset gets stuck and blocks all subsequent scrolling.
    _lastContentOffset = CGPointMake(-CGFLOAT_MAX, -CGFLOAT_MAX);
    // Defensive: clear pull-to-refresh residual from previous owner.
    if (!UIEdgeInsetsEqualToEdgeInsets(self.contentInset, UIEdgeInsetsZero)) {
        self.autoAdjustContentOffsetDisable = YES;
        self.contentInset = UIEdgeInsetsZero;
        self.autoAdjustContentOffsetDisable = NO;
    }
    _contentInsetWhenEndDrag = UIEdgeInsetsZero;
    _baseContentInset = UIEdgeInsetsZero;
    // Reset nested scroll transient state.
    [self.nestedScrollCoordinator prepareForComposeReuse];
    self.shouldHaveActiveInner = NO;
    self.activeInnerScrollView = nil;
    self.activeOuterScrollView = nil;
    self.cascadeLockForNestedScroll = NO;
    self.isLockedInNestedScroll = NO;
    self.tempLastContentOffsetForMultiLayerNested = nil;
}

#pragma mark - pubilc

 
/*
 * 添加滚动监听
 */
- (void)addScrollViewDelegate:(id<UIScrollViewDelegate>)scrollViewDelegate {
    [_delegateProxy addDelegate:scrollViewDelegate];
}
/*
 * 删除滚动监听
 */
- (void)removeScrollViewDelegate:(id<UIScrollViewDelegate>)scrollViewDelegate {
    [_delegateProxy removeDelegate:scrollViewDelegate];
}

#pragma mark - override

- (void)layoutSubviews {
    [super layoutSubviews];
    if (!_didLayout && [self.hr_rootView isKindOfClass:[KuiklyRenderView class]]) {
        _didLayout = YES;
        KuiklyRenderView *renderView = (KuiklyRenderView*)self.hr_rootView;
        if ([renderView.delegate respondsToSelector:@selector(scrollViewDidLayout:renderView:)]) {
            [renderView.delegate scrollViewDidLayout:self renderView:renderView];
        }
    }
}

- (void)didMoveToSuperview {
    [super didMoveToSuperview];
    if (self.superview && self.superview != _wrapperView) {
        [_wrapperView moveToSuperview:self.superview];
    }
}

- (void)insertSubview:(UIView *)view atIndex:(NSInteger)index {
    [super insertSubview:view atIndex:index];
}

- (void)removeFromSuperview {
    [super removeFromSuperview];
    if (_wrapperView.superview) {
        [_wrapperView removeFromSuperview];
    }
}

- (void)setContentOffset:(CGPoint)contentOffset {
    if (self.autoAdjustContentOffsetDisable) {
        return ;
    }
    if ([_css_limitHeaderBounces boolValue]) { // 禁止顶部回弹
        if ([_css_directionRow boolValue]) {
            contentOffset = CGPointMake(MAX(contentOffset.x, 0), contentOffset.y);
        } else {
            contentOffset = CGPointMake(contentOffset.x, MAX(contentOffset.y, 0));
        }
    }
    [super setContentOffset:contentOffset];
    [self p_dispatchScrollEventIfNeed];
}

- (void)setContentOffset:(CGPoint)contentOffset animated:(BOOL)animated {
    [_ku_coreAnimator stop];
    _ku_coreAnimator = nil;
    [super setContentOffset:contentOffset animated:animated];
}

- (void)setUserInteractionEnabled:(BOOL)userInteractionEnabled {
    [super setUserInteractionEnabled:userInteractionEnabled];
    [_wrapperView setUserInteractionEnabled:userInteractionEnabled];
}

#if !TARGET_OS_OSX // [macOS]
- (BOOL)touchesShouldCancelInContentView:(UIView *)view {
    BOOL cancel = [super touchesShouldCancelInContentView:view];
    if ([view isKindOfClass:[UIControl class]] || view.kr_canCancelInScrollView) {
        return YES;
    }
    return cancel;
}
#endif // [macOS]


#pragma mark - UIScrollViewDelegate

#if !TARGET_OS_OSX // [macOS]
- (void)touchesBegan:(NSSet<UITouch *> *)touches withEvent:(UIEvent *)event {
    [super touchesBegan:touches withEvent:event];
    [_ku_coreAnimator stop];
    _ku_coreAnimator = nil;
}
#else
- (void)mouseDown:(NSEvent *)event {
    [_ku_coreAnimator stop];
    _ku_coreAnimator = nil;
}
#endif // [macOS]

- (BOOL)scrollViewShouldScrollToTop:(UIScrollView *)scrollView {
    if (_css_scrollToTop) {
        _css_scrollToTop(nil);
        return NO; // Handled by Kotlin side
    }
    return YES;
}
    
- (void)scrollViewWillBeginDragging:(UIScrollView *)scrollView {
    self.skipNestScrollLock = NO;
    self.lContentOffset = scrollView.contentOffset;

    _isCurrentlyDragging = YES;
    [_ku_coreAnimator stop];
    _ku_coreAnimator = nil;
    if (_css_dragBegin) {
       _css_dragBegin([self p_generateEventBaseParams]);
    }
}

- (void)scrollViewDidEndDragging:(UIScrollView *)scrollView willDecelerate:(BOOL)decelerate {
    _isCurrentlyDragging = NO;
    if (!decelerate) { // 滑动结束
        BOOL animating = [_ku_coreAnimator isAnimating];
        if (_css_scrollEnd && !animating) {
            _css_scrollEnd([self p_generateEventBaseParams]);
        }
    }
    if (_css_dragEnd) {
        _css_dragEnd([self p_generateEventBaseParams]);
    }
    if (!UIEdgeInsetsEqualToEdgeInsets(_contentInsetWhenEndDrag, UIEdgeInsetsZero)
        && scrollView.contentOffset.y < -_contentInsetWhenEndDrag.top
        ) {
        UIEdgeInsets insets = _contentInsetWhenEndDrag;
        // 下拉刷新只改变 top，其余方向保持业务声明的基础值，避免冲掉横向/底部 inset。
        // 该值是业务声明的「松手后应保持」的新基准，同步更新 base，
        // 否则后续 contentOffset 回写会把刷新 inset 打回旧基准。
        UIEdgeInsets newBase = UIEdgeInsetsMake(insets.top, _baseContentInset.left,
                                                _baseContentInset.bottom, _baseContentInset.right);
        _baseContentInset = newBase;
        self.contentInset = newBase;
    }
    
}

- (void)scrollViewDidEndDecelerating:(UIScrollView *)scrollView {
    BOOL animating = [_ku_coreAnimator isAnimating];
    if (_css_scrollEnd && !animating) {
        _css_scrollEnd([self p_generateEventBaseParams]);
    }
}

- (void)scrollViewDidScroll:(UIScrollView *)scrollView {
    #if !TARGET_OS_OSX // [macOS]
    // iOS: 用户滚动会触发 setContentOffset:，已在那里分发事件，这里保持空实现避免重复
    #else // [macOS]
    // macOS: 用户滚动不会调用 setContentOffset:，必须通过此 delegate 回调分发事件
    [self p_dispatchScrollEventIfNeed];
    #endif // macOS]
}

- (void)scrollViewDidEndScrollingAnimation:(UIScrollView *)scrollView {
    if (_css_scrollEnd) {
        _css_scrollEnd([self p_generateEventBaseParams]);
    }
    if (_nextEndScrollingAnimationCallback) {
        _nextEndScrollingAnimationCallback();
        _nextEndScrollingAnimationCallback = nil;
    }
}

- (void)scrollViewWillEndDragging:(UIScrollView *)scrollView withVelocity:(CGPoint)velocity targetContentOffset:(inout CGPoint *)targetContentOffset {

    // flingEnable: cancel system deceleration when disabled (default is YES)
    if (_css_flingEnable && ![_css_flingEnable boolValue] && targetContentOffset) {
        *targetContentOffset = scrollView.contentOffset;
    }

    BOOL isCompose = self.hr_rootView.contextParam.isCompose;
    if (isCompose && targetContentOffset && ![self.css_isComposePager boolValue]) {
        CGPoint proposed = *targetContentOffset;
        BOOL isHorizontal = [_css_directionRow boolValue];
        CGFloat startPrimary = isHorizontal ? scrollView.contentOffset.x : scrollView.contentOffset.y;

        // 计算边界，用于限制自定义动画（根据方向）
        UIEdgeInsets insets = scrollView.contentInset;
        CGFloat minPrimary = isHorizontal ? -insets.left : -insets.top;
        CGFloat maxPrimary = 0;
        if (isHorizontal) {
            maxPrimary = MAX(-insets.left, scrollView.contentSize.width - scrollView.bounds.size.width + insets.right);
        } else {
            maxPrimary = MAX(-insets.top, scrollView.contentSize.height - scrollView.bounds.size.height + insets.bottom);
        }
        CGFloat proposedPrimary = isHorizontal ? proposed.x : proposed.y;
        BOOL isCurrentlyBouncing = (startPrimary < minPrimary) || (startPrimary > maxPrimary);
        BOOL willOvershootBounds = (proposedPrimary < minPrimary) || (proposedPrimary > maxPrimary);

        CGFloat deltaPrimary = fabs(proposedPrimary - startPrimary);
        if (deltaPrimary > KRMaxAllowedDistance && !isCurrentlyBouncing && !willOvershootBounds) {
            CGFloat newPrimary = proposedPrimary;

            // 限制最大单次动画距离，避免远跳
            CGFloat distance = deltaPrimary;
            CGFloat maxDistance = KRMaxAllowedDistance;
            if (distance > maxDistance) {
                newPrimary = (newPrimary > startPrimary) ? (startPrimary + maxDistance) : (startPrimary - maxDistance);
            }

            // 取消系统惯性
            *targetContentOffset = isHorizontal ? CGPointMake(startPrimary, proposed.y) : CGPointMake(proposed.x, startPrimary);

            if (_ku_coreAnimator == nil) {
                _ku_coreAnimator = [[KRContentOffsetAnimator alloc] initWithScrollView:self];
            }
            CAMediaTimingFunction *tf = [[CAMediaTimingFunction alloc] initWithControlPoints:KRContentOffsetAnimatorP1x
                    :KRContentOffsetAnimatorP1y
                    :KRContentOffsetAnimatorP2x
                    :KRContentOffsetAnimatorP2y];
            __weak typeof(self) weakSelf = self;
            CGPoint target = isHorizontal ? CGPointMake(newPrimary, self.contentOffset.y) : CGPointMake(self.contentOffset.x, newPrimary);
            [_ku_coreAnimator animateToOffset:target
                                     duration:3.2
                               timingFunction:tf
                                   onProgress:^(CGFloat progress) { } completion:^(BOOL finished){
                        __strong typeof(weakSelf) strongSelf = weakSelf;
                        if (!strongSelf) return;
                        if (finished && strongSelf->_css_scrollEnd) {
                            strongSelf->_css_scrollEnd([strongSelf p_generateEventBaseParams]);
                        }
                    }];
        }
    }

    if (_css_willDragEnd) {
        if ([_css_isComposePager boolValue]) {
            // 这里将惯性滑动最大距离限制为300
            CGPoint currentOffset = scrollView.contentOffset;
            CGPoint proposedOffset = *targetContentOffset;
            CGFloat maxDistance = 300.0;
            CGFloat dx = proposedOffset.x - currentOffset.x;
            CGFloat dy = proposedOffset.y - currentOffset.y;
            if (fabs(dx) > maxDistance) {
                proposedOffset.x = currentOffset.x + (dx > 0 ? maxDistance : -maxDistance);
            } else if (fabs(dy) > maxDistance) {
                proposedOffset.y = currentOffset.y + (dy > 0 ? maxDistance : -maxDistance);
            }
            // iOS 18会偶现出现大距离跳变，限制下最大的距离
            *targetContentOffset = proposedOffset;
        }

        _targetContentOffset = targetContentOffset;
        NSMutableDictionary *params = [[self p_generateEventBaseParams] mutableCopy];
        params[@"velocityX"] = @(velocity.x);
        params[@"velocityY"] = @(velocity.y);
        params[@"targetContentOffsetX"] = @((*targetContentOffset).x);
        params[@"targetContentOffsetY"] = @((*targetContentOffset).y);
        _css_willDragEnd(params); /// setContentOffset ()
        _targetContentOffset = nil;
    }
}


#pragma mark - css method

- (void)css_contentOffsetWithParams:(NSString *)params {
    NSArray<NSString *> *points = [params componentsSeparatedByString:@" "];
    BOOL animated = [points count] > 2 ? [points[2] boolValue] : NO;
    CGFloat duration = [points count] > 3 ? [points[3] floatValue] : 0;
    CGFloat damping = [points count] > 4 ? [points[4] floatValue] : 0;
    CGFloat velocity = [points count] > 5 ? [points[5] floatValue] : 0;
    BOOL curveSpecified = [points count] > 6;
    int curve = curveSpecified ? [points[6] intValue] : 0;
    CGPoint contentOffset = CGPointMake([points.firstObject doubleValue], [points[1] doubleValue]);
    [self p_setTargetContentOffsetIfNeed:contentOffset];
    self.skipNestScrollLock = YES;
    if (damping || curveSpecified) {
        [self p_springAnimationWithContentOffset:contentOffset duration:duration damping:damping velocity:velocity curve:curve];
        return ;
    }
    UIEdgeInsets newContentInsets = [self maxEdgeInsetsWithContentOffset:contentOffset];
    if (!UIEdgeInsetsEqualToEdgeInsets(self.contentInset, newContentInsets)) {
        self.contentInset = newContentInsets;
    }
    [self setContentOffset:contentOffset animated:animated];
}

- (void)css_contentInsetWithParams:(NSString *)params {
    NSArray<NSString *> *points = [params componentsSeparatedByString:@" "];
    BOOL animated = [points count] > 4 ? [points[4] boolValue] : NO;
    UIEdgeInsets contentInset = UIEdgeInsetsMake([points[0] doubleValue], [points[1] doubleValue], [points[2] doubleValue], [points[3] doubleValue]);
    // 记录业务声明的基础 inset（必须在 skip unchanged 之前赋值）。
    // 后续 contentOffset 路径会以该值复位 contentInset，确保 inset 只由业务决定。
    _baseContentInset = contentInset;
    // Skip if inset unchanged — avoids spurious animated setContentOffset that conflicts
    // with a subsequent inset change (e.g. PullToRefresh REFRESHING→IDLE within same frame)
    if (UIEdgeInsetsEqualToEdgeInsets(self.contentInset, contentInset)) {
        return;
    }
    if (animated) {
        CGPoint maxContentOffset = [self p_maxContentOffsetInContentInset:contentInset];
        if (!CGPointEqualToPoint(self.contentOffset, maxContentOffset)) {
            [self setContentOffset:maxContentOffset animated:YES];
            __weak typeof(self) weakSelf = self;
            _nextEndScrollingAnimationCallback = ^{
                weakSelf.contentInset = contentInset;
            };
        } else {
            self.contentInset = contentInset;
        }
    } else {
        self.autoAdjustContentOffsetDisable = YES;
        self.contentInset = contentInset;
        self.autoAdjustContentOffsetDisable = NO;
    }
}
    

- (void)css_contentInsetWhenEndDragWithParams:(NSString *)params {
    NSArray<NSString *> *points = [params componentsSeparatedByString:@" "];
    UIEdgeInsets contentInset = UIEdgeInsetsMake([points[0] doubleValue], [points[1] doubleValue], [points[2] doubleValue], [points[3] doubleValue]);
    _contentInsetWhenEndDrag = contentInset;
}


#pragma mark - setter (css property)

- (void)setCss_bouncesEnable:(NSNumber *)css_bouncesEnable {
    if (self.css_bouncesEnable != css_bouncesEnable) {
        _css_bouncesEnable = css_bouncesEnable;
        self.bounces = _css_bouncesEnable ? [css_bouncesEnable boolValue] : YES;
    }
}

- (void)setCss_pagingEnabled:(NSNumber *)css_pagingEnabled {
    if (self.css_pagingEnabled != css_pagingEnabled) {
        _css_pagingEnabled = css_pagingEnabled;
        self.pagingEnabled = [css_pagingEnabled boolValue];
    }
}

- (void)setCss_scrollEnabled:(NSNumber *)css_scrollEnabled {
    if (self.css_scrollEnabled != css_scrollEnabled) {
        _css_scrollEnabled = css_scrollEnabled;
        self.scrollEnabled = [css_scrollEnabled boolValue];
        #if !TARGET_OS_OSX // [macOS]
        // scrollEnabled=NO 只禁止内容滚动，pan 识别器仍参与互斥竞争、持续抢占宿主侧滑返回手势
        // （AppTabPage 的 scrollEnable(false) PageList 即此场景：业务已禁手势切页，
        // 内容却仍拦返回）。同步禁用 pan，让「禁滚」语义真正释放手势；
        // 不影响代码驱动的 setContentOffset / scrollToPageIndex。
        self.panGestureRecognizer.enabled = self.scrollEnabled;
        #endif // [macOS]
    }
}

- (void)setCss_isComposePager:(NSNumber *)css_isComposePager {
    if (self.css_isComposePager != css_isComposePager) {
        _css_isComposePager = css_isComposePager;
    }
}

- (void)setCss_flingEnable:(NSNumber *)css_flingEnable {
    if (self.css_flingEnable != css_flingEnable) {
        _css_flingEnable = css_flingEnable;
    }
}

- (void)setCss_showScrollerIndicator:(NSNumber *)css_showScrollerIndicator {
    if (self.css_showScrollerIndicator != css_showScrollerIndicator) {
        _css_showScrollerIndicator = css_showScrollerIndicator;
        self.showsVerticalScrollIndicator = [css_showScrollerIndicator boolValue];
        self.showsHorizontalScrollIndicator = [css_showScrollerIndicator boolValue];
    }
}

- (void)setCss_hideTopScrollEdgeEffect:(NSNumber *)css_hideTopScrollEdgeEffect {
    if (self.css_hideTopScrollEdgeEffect != css_hideTopScrollEdgeEffect) {
        _css_hideTopScrollEdgeEffect = css_hideTopScrollEdgeEffect;
#if __IPHONE_OS_VERSION_MAX_ALLOWED >= 260000
        if (@available(iOS 26.0, *)) {
            self.topEdgeEffect.hidden = css_hideTopScrollEdgeEffect.boolValue;
        }
#endif
    }
}

- (void)setCss_hideBottomScrollEdgeEffect:(NSNumber *)css_hideBottomScrollEdgeEffect {
    if (self.css_hideBottomScrollEdgeEffect != css_hideBottomScrollEdgeEffect) {
        _css_hideBottomScrollEdgeEffect = css_hideBottomScrollEdgeEffect;
#if __IPHONE_OS_VERSION_MAX_ALLOWED >= 260000
        if (@available(iOS 26.0, *)) {
            self.bottomEdgeEffect.hidden = css_hideBottomScrollEdgeEffect.boolValue;
        }
#endif
    }
}

- (void)setCss_directionRow:(NSNumber *)css_directionRow {
    if (self.css_directionRow != css_directionRow) {
        _css_directionRow = css_directionRow;
        self.alwaysBounceHorizontal = [_css_directionRow boolValue];
        self.alwaysBounceVertical = !self.alwaysBounceHorizontal;
    }
}

- (void)parseScrollMode:(NSString *)modeStr forward:(BOOL)isForward {
    NestedScrollPriority pri = NestedScrollPriorityUndefined;
    if ([modeStr isEqualToString:@"SELF_ONLY"]) {
        pri = NestedScrollPrioritySelfOnly;
    } else if ([modeStr isEqualToString:@"SELF_FIRST"]) {
        pri = NestedScrollPrioritySelf;
    } else if ([modeStr isEqualToString:@"PARENT_FIRST"]) {
        pri = NestedScrollPriorityParent;
    }
    // 垂直
    if (isForward && ![self horizontal]) {
        [self setNestedScrollTopPriority:pri];
    } else if (isForward && [self horizontal]) {
        [self setNestedScrollLeftPriority:pri];
    } else if (!isForward && ![self horizontal]) {
        [self setNestedScrollBottomPriority:pri];
    } else if (!isForward && [self horizontal]) {
        [self setNestedScrollRightPriority:pri];
    }
}

- (void)setCss_nestedScroll:(NSString *)css_nestedScroll {
    if (![self.css_nestedScroll isEqualToString:css_nestedScroll]) {
        _css_nestedScroll = css_nestedScroll;
        NSDictionary *dic = [css_nestedScroll kr_stringToDictionary];
        NSString *forwardStr = [dic objectForKey:@"forward"];
        NSString *backwardStr = [dic objectForKey:@"backward"];
        [self parseScrollMode:forwardStr forward:YES];
        [self parseScrollMode:backwardStr forward:NO];
    }
}

- (void)setCss_dynamicSyncScrollDisable:(NSNumber *)css_dynamicSyncScrollDisable {
    if (self.css_dynamicSyncScrollDisable != css_dynamicSyncScrollDisable) {
        _css_dynamicSyncScrollDisable = css_dynamicSyncScrollDisable;
    }
}

- (void)setCss_frame:(NSValue *)css_frame {
    self.skipNestScrollLock = YES;
    [super setCss_frame:css_frame];
    self.skipNestScrollLock = NO;
    _wrapperView.frame = self.frame;
}


- (NSString *)css_borderRadius {
    if (_wrapperView.css_borderRadius) {
        return _wrapperView.css_borderRadius;
    }
    return [super css_borderRadius];
}

- (void)setCss_borderRadius:(NSString *)css_borderRadius {
    if (_wrapperView) { // 垫一层wrapperview来设置圆角，避免scrollView的layer.mask过裁内容
        _wrapperView.css_borderRadius = css_borderRadius;
    } else {
        [super setCss_borderRadius:css_borderRadius];
        if (self.layer.mask) {
            [super setCss_borderRadius:nil];
            [self p_generateWrapperViewIfNeed];
            _wrapperView.css_borderRadius = css_borderRadius;
        }
    }
}

#pragma mark - KRScrollViewOffsetAnimatorDelegate


- (void)animateContentOffsetDidChanged:(CGPoint)contentOffset {
    [self dispatchScrollEventWithCurOffset:contentOffset];
}

#pragma mark - private
/// 是否有足够多的可见内容视图
- (BOOL)p_hasEnoughVisibleContentViews {
    UIView *contentView = self.subviews.firstObject;
    if (!contentView
        || MAX(CGRectGetHeight(contentView.frame), CGRectGetWidth(contentView.frame))
        <=  MAX(CGRectGetHeight(self.frame), CGRectGetWidth(self.frame))) {
        return YES;
    }
    CGPoint offset = self.contentOffset;
    BOOL hasTopViewInVisibleFrame = NO;
    BOOL hasBottomViewInVisibleFrame = NO;
    CGRect visibleFrame = CGRectMake(0, 0, CGRectGetWidth(self.frame), CGRectGetHeight(self.frame));
    for (UIView *subView in contentView.subviews) {
        CGRect subViewFrame = subView.frame;
        subViewFrame.origin.x -= offset.x;
        subViewFrame.origin.y -= offset.y;
        
        if (CGRectGetWidth(contentView.frame) < CGRectGetHeight(contentView.frame)) { // 纵向布局
            CGRect topAreaRect = CGRectMake(1, 1, CGRectGetWidth(visibleFrame) - 2, CGRectGetHeight(visibleFrame) * 0.3);
            CGRect bottomAreaRect = CGRectMake(1,
                                               CGRectGetHeight(visibleFrame) * 0.5 - 1,
                                               CGRectGetWidth(visibleFrame) - 2,
                                               CGRectGetHeight(visibleFrame) * 0.5);
            
            if (CGRectContainsRect(subViewFrame, topAreaRect) || CGRectContainsRect(topAreaRect, subViewFrame)
                || CGRectIntersectsRect(subViewFrame, topAreaRect)){
                hasTopViewInVisibleFrame = YES;
            }
            if (CGRectContainsRect(subViewFrame, bottomAreaRect) || CGRectContainsRect(bottomAreaRect, subViewFrame)
                || CGRectIntersectsRect(subViewFrame, bottomAreaRect)){
                hasBottomViewInVisibleFrame = YES;
            }
            if (hasTopViewInVisibleFrame && hasBottomViewInVisibleFrame) {
                return YES;
            }
        } else { // 横向布局
            return YES;
        }
    }
    
    return hasTopViewInVisibleFrame && hasBottomViewInVisibleFrame;
}

// 生成wrapper view
- (void)p_generateWrapperViewIfNeed {
    if (!_wrapperView) {
        KRWrapperView *wrapperView = [[KRWrapperView alloc] initWithHostView:self];
        _wrapperView = wrapperView;
        dispatch_async(dispatch_get_main_queue(), ^{
            [wrapperView description]; // strong one loop
        });
    }
}
// 分发scroll变化事件到kotlin
- (void)p_dispatchScrollEventIfNeed {
    if (self.isLockedInNestedScroll) {
        self.isLockedInNestedScroll = NO; // reset
        return;
    }
    
    if (_ignoreDispatchScrollEvent) {
        return ;
    }
    
    if ([self p_shouldIgnoreScrollEventDuringAnimation]) {
        return;
    }
    
    [self dispatchScrollEventWithCurOffset:self.contentOffset];
}

/// Check if scroll event should be ignored during animation when setContentSize is called.
/// When setContentSize triggers UIKit to internally set offset directly to animation target position,
/// we should ignore this erroneous callback to prevent page flashing back.
- (BOOL)p_shouldIgnoreScrollEventDuringAnimation {
    if (!self.setContentSizeing) {
        return NO;
    }
    
    CGPoint animationTargetOffset;
    BOOL hasActiveAnimation = NO;
    
    // Check KRScrollViewOffsetAnimator (spring/damping animation from Kotlin side, e.g. animateScrollToPage)
    if (_offsetAnimator != nil) {
        animationTargetOffset = _offsetAnimator.toOffset;
        hasActiveAnimation = YES;
    }
    // Check KRContentOffsetAnimator (inertia animation after user gesture)
    else if ([_ku_coreAnimator isAnimating]) {
        animationTargetOffset = _ku_coreAnimator.targetOffset;
        hasActiveAnimation = YES;
    }
    
    if (!hasActiveAnimation) {
        return NO;
    }
    
    // Only ignore when current offset equals animation target position (allow 1px tolerance)
    CGFloat currentOffset = [_css_directionRow boolValue] ? self.contentOffset.x : self.contentOffset.y;
    CGFloat targetOffset = [_css_directionRow boolValue] ? animationTargetOffset.x : animationTargetOffset.y;
    
    return fabs(currentOffset - targetOffset) < 1.0;
}

- (void)dispatchScrollEventWithCurOffset:(CGPoint)curOffset {
    if (!CGPointEqualToPoint(curOffset, _lastContentOffset)) {
        _lastContentOffset = curOffset;
        if (_css_scroll) {
            dispatch_block_t block = ^{
                BOOL syncCallback = NO;
                if (![self.css_dynamicSyncScrollDisable boolValue] && !self.setContentSizeing) {
                    syncCallback = ![self p_hasEnoughVisibleContentViews];
                }
                NSMutableDictionary *param = [[self p_generateEventBaseParams] mutableCopy];
                param[KR_SYNC_CALLBACK_KEY] = @(syncCallback ? 1 : 0); // 同步加载
                if (self.css_scroll) {
                    self.css_scroll(param);
                }
            };
            if (CGRectEqualToRect(self.frame, CGRectZero)) {
                // 首次setContentOffset->等自身frame在下一个runloop设置
                dispatch_async(dispatch_get_main_queue(), block);
            } else {
                block();
            }
           
        }
    }
}

// 在该contentInset下的列表最大可滚动偏移
- (CGPoint)p_maxContentOffsetInContentInset:(UIEdgeInsets)contentInset {
    // Check if content is smaller than frame (non-scrollable case)
    CGFloat frameSize = [_css_directionRow boolValue] ? CGRectGetWidth(self.frame) : CGRectGetHeight(self.frame);
    CGFloat contentSizeValue = [_css_directionRow boolValue] ? self.contentSize.width : self.contentSize.height;
    
    // If content is smaller than frame, no need to adjust offset
    if (contentSizeValue <= frameSize) {
        return CGPointZero;
    }
    
    CGFloat offsetTop = [_css_directionRow boolValue] ? self.contentOffset.x + contentInset.left : self.contentOffset.y + contentInset.top;
    CGFloat offsetBottom = [_css_directionRow boolValue]
        ? self.contentOffset.x + CGRectGetWidth(self.frame) - (self.contentSize.width + contentInset.right)
        : self.contentOffset.y + CGRectGetHeight(self.frame) - (self.contentSize.height + contentInset.bottom);
    if (offsetTop < 0) {
        if ([_css_directionRow boolValue]) {
            return CGPointMake(self.contentOffset.x - offsetTop, 0);
        } else {
            return CGPointMake(0, self.contentOffset.y - offsetTop);
        }
    } else if (offsetBottom > 0) {
        if ([_css_directionRow boolValue]) {
            return CGPointMake(self.contentOffset.x - offsetBottom, 0);
        } else {
            return CGPointMake(0, self.contentOffset.y - offsetBottom);
        }
    }
    return self.contentOffset;
}

- (UIEdgeInsets)maxEdgeInsetsWithContentOffset:(CGPoint)contentOffset {
    // contentInset 只能由业务通过 contentInset / contentInsetWhenEndDrag 属性声明。
    // 不再因收到负 contentOffset 就自动扩张 inset：contentInset 会放大 UIScrollView 的
    // 合法越界范围，若随 offset 撑大，则「撑大→允许更负 offset→再撑大」形成正反馈，
    // 反复左右滑动会让 inset.left/top 无限累积（左侧白色间隙越来越大）。
    // 越界回弹交由 UIScrollView bounces 原生处理；需负 offset 常驻的刷新/吸顶场景
    // 必须由业务显式 setContentInset 声明（RefreshView.beginRefresh / Compose
    // PullToRefresh 的 REFRESHING），不依赖此处的隐式扩张。
    // 保留 contentOffset 形参以统一所有写入点的调用签名，当前实现不依赖其值。
    return _baseContentInset;
}


- (NSDictionary *)p_generateEventBaseParams {
    
    NSMutableArray *touchesParam = [NSMutableArray new];
    #if !TARGET_OS_OSX // [macOS]
    for (int i = 0; i < self.panGestureRecognizer.numberOfTouches; i++) {
        CGPoint pagePoint = [self.panGestureRecognizer locationOfTouch:i inView:self.hr_rootView];
        [touchesParam addObject:@{
            @"pageX" : @(pagePoint.x),
            @"pageY" : @(pagePoint.y)
        }];
    }
    #else // [macOS
    // On macOS, get mouse location to simulate single touch point
    CGPoint mousePoint = [self kr_mouseLocationInView:self.hr_rootView];
    [touchesParam addObject:@{
        @"pageX" : @(mousePoint.x),
        @"pageY" : @(mousePoint.y)
    }];
    #endif // macOS]
    
    return @{
        @"offsetX":@(_lastContentOffset.x),
        @"offsetY":@(_lastContentOffset.y),
        @"contentWidth": @(self.contentSize.width),
        @"contentHeight": @(self.contentSize.height),
        @"viewWidth": @(self.frame.size.width),
        @"viewHeight": @(self.frame.size.height),
        @"isDragging":@(_isCurrentlyDragging ? 1 : 0),
        @"touches": touchesParam,
    };
}

- (void)p_setTargetContentOffsetIfNeed:(CGPoint)contentOffset {
    if (_targetContentOffset) {
        *_targetContentOffset = contentOffset;
    }
}

- (void)p_springAnimationWithContentOffset:(CGPoint)contentOffset duration:(CGFloat)duration damping:(CGFloat)damping velocity:(CGFloat)velocity curve:(int)curve{
    [self setContentOffset:self.contentOffset animated:NO];
    [_offsetAnimator cancel];
    _offsetAnimator = [[KRScrollViewOffsetAnimator alloc] initWithScrollView:self delegate:self];
    [_offsetAnimator animateToOffset:contentOffset withVelocity:CGPointZero];
    KRScrollViewOffsetAnimator *animator = _offsetAnimator;
    _ignoreDispatchScrollEvent = YES;
    
    switch (curve) {
        // linear animation curve
        case KRSetContentOffsetAnimationLinear:{
            [UIView animateWithDuration:duration / 1000.0
                                  delay:0 options:(UIViewAnimationOptionCurveLinear | UIViewAnimationOptionAllowUserInteraction)
                             animations:^{
                                            if (contentOffset.y < 0 || contentOffset.x < 0) {
                                               // 与主路径共用同一套 inset 计算，避免只修一处漏一处
                                               self.contentInset = [self maxEdgeInsetsWithContentOffset:contentOffset];
                                            }
                                            [self setContentOffset:contentOffset];
                                        }
                             completion:^(BOOL finished) {
                                            // OffsetAnimator samples presentationLayer via DisplayLink and is cancelled here
                                            // without a final callback. Flush model contentOffset so Compose/Kotlin reaches target.
                                            if (finished) {
                                                [self dispatchScrollEventWithCurOffset:self.contentOffset];
                                            }
                                            [animator cancel];
                                        }];
        }
            break;
        
        // defaults to spring animation
        case KRSetContentOffsetAnimationSpring:
        default: {
            [UIView animateWithDuration:duration / 1000.0 delay:0
                 usingSpringWithDamping:damping
                  initialSpringVelocity:velocity
                                options:(UIViewAnimationOptionCurveEaseOut | UIViewAnimationOptionAllowUserInteraction)
                             animations:^{
                    if (contentOffset.y < 0 || contentOffset.x < 0) {
                       // 与主路径共用同一套 inset 计算，避免只修一处漏一处
                       self.contentInset = [self maxEdgeInsetsWithContentOffset:contentOffset];
                    }
                    [self setContentOffset:contentOffset];
            } completion:^(BOOL finished) {
                // OffsetAnimator samples presentationLayer via DisplayLink and is cancelled here
                // without a final callback. Flush model contentOffset so Compose/Kotlin reaches target.
                if (finished) {
                    [self dispatchScrollEventWithCurOffset:self.contentOffset];
                }
                [animator cancel];
            }];
        }
            break;
    }

    _ignoreDispatchScrollEvent = NO;
}

- (void)dealloc {
    [_offsetAnimator cancel];
}

#pragma mark - KRTurboDisplayStateRestorableProtocol

- (void)applyTurboDisplayExtraCacheContent:(NSDictionary *)extraCacheProps {
    // 恢复 contentOffset
    if (extraCacheProps[@"contentOffsetX"] || extraCacheProps[@"contentOffsetY"]) {
        CGFloat offsetX = [extraCacheProps[@"contentOffsetX"] doubleValue];
        CGFloat offsetY = [extraCacheProps[@"contentOffsetY"] doubleValue];
        [self setContentOffset:CGPointMake(offsetX, offsetY) animated:NO];
    }
}

@end


@interface KRScrollContentView ()
@property (nonatomic, weak) id<KRScrollContentViewDelegate> delegate;
@end

@implementation KRScrollContentView {
    /* 一对多代理转发 */
    KRMultiDelegateProxy *_delegateProxy;
}


- (instancetype)initWithFrame:(CGRect)frame {
    if (self = [super initWithFrame:frame]) {
        _delegateProxy = [KRMultiDelegateProxy alloc];
        [_delegateProxy addDelegate:self];
        self.delegate = (id<KRScrollContentViewDelegate>)_delegateProxy;
    }
    return self;
}

#pragma mark - KuiklyRenderViewExportProtocol

- (void)hrv_setPropWithKey:(NSString *)propKey propValue:(id)propValue {
    KUIKLY_SET_CSS_COMMON_PROP
}

- (void)setFrame:(CGRect)frame {
#if TARGET_OS_OSX // [macOS]
    KRScrollView *scrollView = nil;
    // macOS: documentView.superview is NSClipView, need to find KRScrollView
    NSView *currentView = self.superview;
    while (currentView) {
        if ([currentView isKindOfClass:[KRScrollView class]]) {
            scrollView = (KRScrollView *)currentView;
            break;
        }
        currentView = currentView.superview;
    }
#else
    KRScrollView *scrollView = (KRScrollView *)self.superview;
#endif
    
    if (scrollView) {
        scrollView.skipNestScrollLock = YES;
    }
    [super setFrame:frame];
    [self syncScrollViewContentSize];
    if (scrollView && [NestedScrollCoordinator multiLevelNestedScrollFixEnabled]) {
        scrollView.skipNestScrollLock = NO;
    }
}
- (void)didMoveToSuperview {
    [super didMoveToSuperview];
    [self syncScrollViewContentSize];
}

- (void)syncScrollViewContentSize {
    if (self.superview) {
        #if TARGET_OS_OSX // [macOS]
        // On macOS, KRScrollContentView is added to documentView, not directly to KRScrollView
        // Need to traverse up the view hierarchy to find the scroll view
        KRScrollView *scrollView = nil;
        KRPlatformView *view = self.superview;
        while (view) {
            if ([view isKindOfClass:[KRScrollView class]]) {
                scrollView = (KRScrollView *)view;
                break;
            }
            view = view.superview;
        }
        #else // iOS
        // On iOS, KRScrollContentView is directly added to KRScrollView
        KRScrollView *scrollView = (KRScrollView *)self.superview;
        #endif // [macOS]
        
        if ([scrollView isKindOfClass:[KRScrollView class]]) {
            if (scrollView.isDragging) {
                scrollView.autoAdjustContentOffsetDisable = YES;
            }
            scrollView.setContentSizeing = YES;
            scrollView.contentSize = CGSizeMake(CGRectGetWidth(self.frame), CGRectGetHeight(self.frame));
            scrollView.setContentSizeing = NO;
            scrollView.autoAdjustContentOffsetDisable = NO;
        }
    }
}

#pragma mark - pubilc

 
/*
 * 添加滚动监听
 */
- (void)addScrollContentViewDelegate:(id<KRScrollContentViewDelegate>)scrollContentViewDelegate {
    [_delegateProxy addDelegate:scrollContentViewDelegate];
}
/*
 * 删除滚动监听
 */
- (void)removeScrollContentViewDelegate:(id<KRScrollContentViewDelegate>)scrollContentViewDelegate {
    [_delegateProxy removeDelegate:scrollContentViewDelegate];
}

#pragma mark - override

- (BOOL)pointInside:(CGPoint)point withEvent:(UIEvent *)event {
    BOOL result = [super pointInside:point withEvent:event];
    KRScrollView *scrollView = (KRScrollView *)self.superview;
    if ([scrollView isKindOfClass:[KRScrollView class]]) {
        UIEdgeInsets insets = scrollView.contentInset;
        result = CGRectContainsPoint([KRConvertUtil hr_rectInset:self.bounds insets:insets], point);
    }
    return result;
}

- (void)insertSubview:(UIView *)view atIndex:(NSInteger)index {
    [super insertSubview:view atIndex:index];
    if ([self.delegate respondsToSelector:@selector(contentViewDidInsertSubview)]) {
        [self.delegate contentViewDidInsertSubview];
    }
}

@end




