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

#import "KRTextMagnifierView.h"

// The size of the native iOS magnifier (elliptical).
static const CGFloat kMagnifierWidth = 127.0;
static const CGFloat kMagnifierHeight = 89.0;
#if !TARGET_OS_OSX
static const CGFloat kMagnifierScale = 1.2; // The magnification factor.
#endif

static const CGFloat kMagnifierBorderWidth = 1.0;
static const CGFloat kMagnifierShadowRadius = 4;
static const CGFloat kMagnifierShadowOpacity = 0.25;


@interface KRTextMagnifierView ()

/// The image view that displays the magnified content.
@property (nonatomic, strong) UIImageView *contentImageView;

/// Cached static background snapshot of the host view (with magnifier & viewToMagnify hidden),
/// covering `cachedSnapshotRectInHost` in `cachedSnapshotHost` coordinates.
@property (nonatomic, strong, nullable) UIImage *cachedBackgroundSnapshot;
@property (nonatomic, weak, nullable) UIView *cachedSnapshotHost;
@property (nonatomic, assign) CGRect cachedSnapshotRectInHost;
@property (nonatomic, assign) CGRect cachedTargetRectInHost;
@property (nonatomic, assign) NSInteger resolvedUserInterfaceStyle;

/// Coalescing state for touchPoint updates within the same runloop turn.
@property (nonatomic, assign) BOOL hasPendingUpdate;
@property (nonatomic, assign) CGPoint pendingTouchPoint;

@end

@implementation KRTextMagnifierView

- (instancetype)initWithFrame:(CGRect)frame {
    self = [super initWithFrame:frame];
    if (self) {
        // The size of the native iOS magnifier (elliptical): 127x89
        self.frame = CGRectMake(0, 0, kMagnifierWidth, kMagnifierHeight);
        self.backgroundColor = [UIColor clearColor];
        self.userInteractionEnabled = NO;
        
        // Use UIImageView to display the magnified content.
        _contentImageView = [[UIImageView alloc] initWithFrame:self.bounds];
        _contentImageView.contentMode = UIViewContentModeScaleToFill;
        _contentImageView.clipsToBounds = YES;
        _contentImageView.backgroundColor = [UIColor whiteColor];
#if !TARGET_OS_OSX
        _contentImageView.opaque = YES;
#endif
        
        // Elliptical corner (simulating the native iOS effect).
        _contentImageView.layer.cornerRadius = kMagnifierHeight / 2;
        _contentImageView.layer.masksToBounds = YES;
        
        // Border (simulating the native iOS effect).
        const UIColor *kMagnifierBorderColor = [UIColor colorWithWhite:0.7 alpha:1.0];
        _contentImageView.layer.borderWidth = kMagnifierBorderWidth;
        _contentImageView.layer.borderColor = kMagnifierBorderColor.CGColor;
        
        [self addSubview:_contentImageView];
        
        // Add shadow effect.
        const CGSize kMagnifierShadowOffset = CGSizeMake(0, 2);
        self.layer.shadowColor = [UIColor blackColor].CGColor;
        self.layer.shadowOffset = kMagnifierShadowOffset;
        self.layer.shadowRadius = kMagnifierShadowRadius;
        self.layer.shadowOpacity = kMagnifierShadowOpacity;
    }
    return self;
}

- (NSInteger)currentUserInterfaceStyleForView:(nullable UIView *)view {
#if TARGET_OS_OSX
    return 0;
#else
    if (@available(iOS 12.0, *)) {
        return (NSInteger)(view ? view.traitCollection.userInterfaceStyle : self.traitCollection.userInterfaceStyle);
    }
    return 0;
#endif
}

- (void)setViewToMagnify:(UIView *)viewToMagnify {
#if !TARGET_OS_OSX
    if (_viewToMagnify != viewToMagnify) {
        _viewToMagnify = viewToMagnify;
        self.cachedBackgroundSnapshot = nil;
        self.cachedSnapshotHost = nil;
        self.cachedSnapshotRectInHost = CGRectZero;
        self.cachedTargetRectInHost = CGRectZero;
    }
#else
    _viewToMagnify = viewToMagnify;
#endif
}

- (void)setTouchPoint:(CGPoint)touchPoint {
    _touchPoint = touchPoint;
    [self updateMagnification];
}

- (void)updateMagnification {
    if (!self.viewToMagnify) return;

#if TARGET_OS_OSX
    return;
#else
    // Coalesce multiple touchPoint updates within the same runloop turn,
    // and defer rendering to avoid recursive calls during `addSubview`.
    self.pendingTouchPoint = self.touchPoint;
    if (self.hasPendingUpdate) {
        return;
    }
    self.hasPendingUpdate = YES;

    __weak typeof(self) weakSelf = self;
    dispatch_async(dispatch_get_main_queue(), ^{
        __strong typeof(weakSelf) strongSelf = weakSelf;
        if (!strongSelf) return;
        strongSelf.hasPendingUpdate = NO;
        [strongSelf captureAndDisplayAtPoint:strongSelf.pendingTouchPoint];
    });
#endif
}

#if !TARGET_OS_OSX
- (BOOL)isRect:(CGRect)a closeToRect:(CGRect)b tolerance:(CGFloat)tol {
    return fabs(a.origin.x - b.origin.x) <= tol &&
           fabs(a.origin.y - b.origin.y) <= tol &&
           fabs(a.size.width - b.size.width) <= tol &&
           fabs(a.size.height - b.size.height) <= tol;
}

// 选择用于截取底层背景的宿主视图：
// 优先取包含 viewToMagnify 的 window.rootViewController.view，因为放大镜自身直接挂在 window 上，
// 这样做可以从层级上彻底隔离放大镜自身，避免被截入背景缓存；若无法命中再回退到 window 或 superview。
- (nullable UIView *)resolveSnapshotHost {
    UIWindow *window = self.window;
    if (window) {
        if (window.rootViewController.view &&
            [self.viewToMagnify isDescendantOfView:window.rootViewController.view]) {
            return window.rootViewController.view;
        }
        return window;
    }
    return self.superview;
}

// 检查 viewToMagnify 祖先链是否存在毛玻璃 / LiquidGlass（UIVisualEffectView），用于决定底层快照的刷新方式。
- (BOOL)hasVisualEffectAncestorForView:(UIView *)view {
    UIView *cur = view.superview;
    while (cur) {
        if ([cur isKindOfClass:[UIVisualEffectView class]]) {
            return YES;
        }
        cur = cur.superview;
    }
    return NO;
}

// 分层缓存核心：在拖拽首次或环境变化时截取一次“不含放大镜与目标文本容器”的纯净底层静态背景并缓存。
// 后续拖拽每帧只需直接贴入该缓存位图，再单独重绘 viewToMagnify，从而避免每帧遍历整棵页面视图树。
- (void)refreshBackgroundSnapshotIfNeededWithHost:(UIView *)snapshotHost
                                           style:(NSInteger)currentStyle {
    CGRect targetRectInHost = [self.viewToMagnify convertRect:self.viewToMagnify.bounds toView:snapshotHost];
    // 失效条件：无缓存 / 宿主视图变化 / 深浅色模式变化 / 目标容器相对宿主发生位移或尺寸变化（如滚动）。
    // 注：单次拖拽期间（1~2s）若底层发生不改变布局的异步内容刷新（如图片刚加载完成），松手重按即会重建，此处不额外监听全页面重绘。
    BOOL needsRefresh = (!self.cachedBackgroundSnapshot ||
                         self.cachedSnapshotHost != snapshotHost ||
                         self.resolvedUserInterfaceStyle != currentStyle ||
                         CGRectIsEmpty(self.cachedSnapshotRectInHost) ||
                         ![self isRect:targetRectInHost closeToRect:self.cachedTargetRectInHost tolerance:0.5]);
    if (!needsRefresh) {
        return;
    }

    // 仅截取 viewToMagnify 周围带边距的局部区域，避免整屏大尺寸离屏位图开销（长文本大容器场景后续可进一步改为围绕触点的滑动窗口缓存）
    CGRect paddedRect = CGRectInset(targetRectInHost, -kMagnifierWidth, -kMagnifierHeight);
    CGRect snapshotRectInHost = CGRectIntersection(paddedRect, snapshotHost.bounds);
    if (CGRectIsEmpty(snapshotRectInHost)) {
        snapshotRectInHost = snapshotHost.bounds;
    }

    UIGraphicsImageRendererFormat *bgFormat = [[UIGraphicsImageRendererFormat alloc] init];
    bgFormat.scale = [UIScreen mainScreen].scale;
    bgFormat.opaque = YES;

    UIGraphicsImageRenderer *bgRenderer = [[UIGraphicsImageRenderer alloc] initWithSize:snapshotRectInHost.size format:bgFormat];

    BOOL prevSelfHidden = self.hidden;
    BOOL prevTargetHidden = self.viewToMagnify.hidden;
    // 若外层包含 UIVisualEffectView（如毛玻璃/LiquidGlass），需用 drawViewHierarchyInRect:afterScreenUpdates:YES 让系统刷新其离屏采样；
    // 常规场景（纯色/渐变/图片/同级铺底）直接用 CALayer renderInContext:，会同步严格遵守 layer.hidden = YES，避免截入旧选区与旧游标。
    BOOL useViewHierarchyWithUpdate = [self hasVisualEffectAncestorForView:self.viewToMagnify];
    UIImage *bgImage = nil;
    @try {
        self.hidden = YES;
        self.viewToMagnify.hidden = YES;

        bgImage = [bgRenderer imageWithActions:^(UIGraphicsImageRendererContext * _Nonnull rendererContext) {
            CGContextRef ctx = rendererContext.CGContext;
            [[UIColor whiteColor] setFill];
            UIRectFill((CGRect){CGPointZero, snapshotRectInHost.size});
            CGContextTranslateCTM(ctx, -snapshotRectInHost.origin.x, -snapshotRectInHost.origin.y);

            if (useViewHierarchyWithUpdate) {
                if (snapshotHost == self.window) {
                    for (UIView *subview in snapshotHost.subviews) {
                        if (subview == self || subview.hidden || subview.alpha <= 0.001) {
                            continue;
                        }
                        [subview drawViewHierarchyInRect:subview.frame afterScreenUpdates:YES];
                    }
                } else {
                    [snapshotHost drawViewHierarchyInRect:snapshotHost.bounds afterScreenUpdates:YES];
                }
            } else {
                if (snapshotHost == self.window) {
                    for (UIView *subview in snapshotHost.subviews) {
                        if (subview == self || subview.hidden || subview.alpha <= 0.001) {
                            continue;
                        }
                        CGContextSaveGState(ctx);
                        CGContextTranslateCTM(ctx, subview.frame.origin.x, subview.frame.origin.y);
                        [subview.layer renderInContext:ctx];
                        CGContextRestoreGState(ctx);
                    }
                } else {
                    [snapshotHost.layer renderInContext:ctx];
                }
            }
        }];
    } @finally {
        self.viewToMagnify.hidden = prevTargetHidden;
        self.hidden = prevSelfHidden;
    }

    self.cachedBackgroundSnapshot = bgImage;
    self.cachedSnapshotHost = snapshotHost;
    self.cachedSnapshotRectInHost = snapshotRectInHost;
    self.cachedTargetRectInHost = targetRectInHost;
    self.resolvedUserInterfaceStyle = currentStyle;
}
#endif

- (void)captureAndDisplayAtPoint:(CGPoint)point {
#if TARGET_OS_OSX
    #pragma unused(point)
    return;
#else
    if (!self.viewToMagnify || !self.superview) return;

    UIView *snapshotHost = [self resolveSnapshotHost];
    NSInteger currentStyle = [self currentUserInterfaceStyleForView:self.viewToMagnify];
    if (snapshotHost) {
        [self refreshBackgroundSnapshotIfNeededWithHost:snapshotHost style:currentStyle];
    }

    UIImage *bgSnapshot = self.cachedBackgroundSnapshot;
    CGRect bgRectInTarget = CGRectZero;
    if (bgSnapshot && snapshotHost) {
        bgRectInTarget = [snapshotHost convertRect:self.cachedSnapshotRectInHost toView:self.viewToMagnify];
    }

    UIGraphicsImageRendererFormat *format = [[UIGraphicsImageRendererFormat alloc] init];
    format.scale = [UIScreen mainScreen].scale;
    // 保持 format.opaque = NO：避免 viewToMagnify(opaque=YES, bg=nil) 在无 alpha 画布上被 drawViewHierarchyInRect: 填成纯黑
    format.opaque = NO;

    UIGraphicsImageRenderer *renderer = [[UIGraphicsImageRenderer alloc] initWithSize:self.bounds.size format:format];

    UIImage *image = [renderer imageWithActions:^(UIGraphicsImageRendererContext * _Nonnull rendererContext) {
        CGContextRef ctx = rendererContext.CGContext;

        // 兜底白色底色（防止极端边界露出透明像素）
        [[UIColor whiteColor] setFill];
        UIRectFill(self.bounds);

        // Translate and scale to center the point and magnify.
        CGContextTranslateCTM(ctx, self.bounds.size.width / 2, self.bounds.size.height / 2);
        CGContextScaleCTM(ctx, kMagnifierScale, kMagnifierScale);
        CGContextTranslateCTM(ctx, -point.x, -point.y);

        // 1. 贴入缓存的底层静态背景快照（覆盖纯色/渐变/兄弟节点/图片/毛玻璃等所有底层视觉）
        if (bgSnapshot && !CGRectIsEmpty(bgRectInTarget)) {
            [bgSnapshot drawInRect:bgRectInTarget];
        }

        // 2. 实时绘制目标文本容器（保证拖拽过程中选区高亮与游标实时更新）
        // 使用 CALayer renderInContext: 而非 drawViewHierarchyInRect:bounds，
        // 避免首行/末行超出 viewToMagnify.bounds 的手柄圆头被强制裁剪，同时仍遵守 masksToBounds。
        // 注：此处采用“底层背景 + 前景选区容器”两层合成模型；若业务存在盖在可划词文本上方的半透明遮罩，镜内文本会绘制于其上。
        [self.viewToMagnify.layer renderInContext:ctx];
    }];

    self.contentImageView.image = image;
#endif
}

@end
