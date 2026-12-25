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

/// Cached opaque background color resolved from viewToMagnify and its ancestors.
@property (nonatomic, strong, nullable) UIColor *resolvedBackgroundColor;
@property (nonatomic, assign) NSInteger resolvedUserInterfaceStyle;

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
    NSInteger currentStyle = [self currentUserInterfaceStyleForView:viewToMagnify];
    BOOL needsResolve = (_viewToMagnify != viewToMagnify ||
                         !self.resolvedBackgroundColor ||
                         self.resolvedUserInterfaceStyle != currentStyle);
    _viewToMagnify = viewToMagnify;
    if (needsResolve) {
        self.resolvedUserInterfaceStyle = currentStyle;
        self.resolvedBackgroundColor = [self resolvedOpaqueBackgroundColor];
        self.contentImageView.backgroundColor = self.resolvedBackgroundColor;
        self.contentImageView.opaque = YES;
    }
#else
    _viewToMagnify = viewToMagnify;
#endif
}

- (UIColor *)resolvedOpaqueBackgroundColor {
#if TARGET_OS_OSX
    return [UIColor whiteColor];
#else
    NSMutableArray<UIColor *> *translucentLayers = [NSMutableArray array];
    UIColor *opaqueBase = nil;

    UIView *cur = self.viewToMagnify;
    while (cur && ![cur isKindOfClass:[UIWindow class]]) {
        UIColor *bg = cur.backgroundColor;
        if (bg) {
            UIColor *resolved = bg;
            if (@available(iOS 13.0, *)) {
                resolved = [bg resolvedColorWithTraitCollection:cur.traitCollection];
            }
            CGFloat r = 0, g = 0, b = 0, a = 0;
            if ([resolved getRed:&r green:&g blue:&b alpha:&a] && a > 0.001) {
                if (a >= 0.999) {
                    opaqueBase = [UIColor colorWithRed:r green:g blue:b alpha:1.0];
                    break;
                } else {
                    [translucentLayers addObject:[UIColor colorWithRed:r green:g blue:b alpha:a]];
                }
            }
        }
        cur = cur.superview;
    }

    if (!opaqueBase) {
        opaqueBase = [UIColor whiteColor];
    }

    CGFloat baseR = 1.0, baseG = 1.0, baseB = 1.0, baseA = 1.0;
    [opaqueBase getRed:&baseR green:&baseG blue:&baseB alpha:&baseA];

    // 从外层底色向内层半透明逐层 alpha 合成，保证最终输出完全不透明
    for (NSInteger i = (NSInteger)translucentLayers.count - 1; i >= 0; i--) {
        CGFloat lr = 0, lg = 0, lb = 0, la = 0;
        if ([translucentLayers[i] getRed:&lr green:&lg blue:&lb alpha:&la]) {
            baseR = lr * la + baseR * (1.0 - la);
            baseG = lg * la + baseG * (1.0 - la);
            baseB = lb * la + baseB * (1.0 - la);
        }
    }

    return [UIColor colorWithRed:baseR green:baseG blue:baseB alpha:1.0];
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
    // Capture the current touchPoint value before async scheduling.
    CGPoint capturedPoint = self.touchPoint;

    // Capture the screenshot asynchronously on the main thread
    // to avoid recursive calls during `addSubview`.
    dispatch_async(dispatch_get_main_queue(), ^{
        [self captureAndDisplayAtPoint:capturedPoint];
    });
#endif
}

- (void)captureAndDisplayAtPoint:(CGPoint)point {
#if TARGET_OS_OSX
    #pragma unused(point)
    return;
#else
    if (!self.viewToMagnify || !self.superview) return;

    NSInteger currentStyle = [self currentUserInterfaceStyleForView:self.viewToMagnify];
    if (!self.resolvedBackgroundColor || self.resolvedUserInterfaceStyle != currentStyle) {
        self.resolvedUserInterfaceStyle = currentStyle;
        self.resolvedBackgroundColor = [self resolvedOpaqueBackgroundColor];
        self.contentImageView.backgroundColor = self.resolvedBackgroundColor;
        self.contentImageView.opaque = YES;
    }
    UIColor *resolvedBg = self.resolvedBackgroundColor;

    UIGraphicsImageRendererFormat *format = [[UIGraphicsImageRendererFormat alloc] init];
    format.scale = [UIScreen mainScreen].scale;
    format.opaque = YES;

    UIGraphicsImageRenderer *renderer = [[UIGraphicsImageRenderer alloc] initWithSize:self.bounds.size format:format];

    UIImage *image = [renderer imageWithActions:^(UIGraphicsImageRendererContext * _Nonnull rendererContext) {
        CGContextRef ctx = rendererContext.CGContext;

        // 先填充不透明底色，防止 viewToMagnify 透明导致底层文字透出重影
        [resolvedBg setFill];
        UIRectFill(self.bounds);

        // Translate and scale to center the point and magnify.
        CGContextTranslateCTM(ctx, self.bounds.size.width / 2, self.bounds.size.height / 2);
        CGContextScaleCTM(ctx, kMagnifierScale, kMagnifierScale);
        CGContextTranslateCTM(ctx, -point.x, -point.y);

        // Use drawViewHierarchyInRect
        [self.viewToMagnify drawViewHierarchyInRect:self.viewToMagnify.bounds afterScreenUpdates:NO];
    }];

    self.contentImageView.image = image;
#endif
}

@end
