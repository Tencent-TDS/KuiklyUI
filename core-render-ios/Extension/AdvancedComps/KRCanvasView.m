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

#import <CoreText/CoreText.h>

#import "KRCanvasView.h"
#import "KRComponentDefine.h"
#import "KRConvertUtil.h"
#import "NSObject+KR.h"
#import "KuiklyRenderView.h"
#import "NSObject+KR.h"
#import "KRRichTextView.h"
#import "KRMemoryCacheModule.h"

#define HOT_HEAP_GRIDENT_WIDTH 100

typedef void (^KRPathRenderAction)(CGContextRef context, CGMutablePathRef path);



@interface KRCanvasView()


@property (nonatomic, strong) NSMutableArray<KRPathRenderAction> *renderActions;
@property (nonatomic, assign) CGMutablePathRef path;
@property (nonatomic, strong) NSString *fillStyle;
@property (nonatomic, strong) NSString *strokeStyle;
@property (nonatomic, assign) CGFloat lineWidth;


@property (nonatomic, strong) NSString *fontStyle;
@property (nonatomic, strong) NSString *fontWeight;
@property (nonatomic, strong) NSNumber *fontSize;
@property (nonatomic, strong) NSNumber *fontFamily;
@property (nonatomic, strong) NSString *textAlign;
@property (nonatomic, strong) NSMutableArray<NSString *> *saveStack;
@end

@implementation KRCanvasView

@synthesize hr_rootView;
- (instancetype)initWithFrame:(CGRect)frame {
    if ([super initWithFrame:frame]) {
        self.backgroundColor = [UIColor clearColor];
        _path = CGPathCreateMutable();
        _saveStack = [NSMutableArray array];
#if TARGET_OS_OSX
        // macOS: 必须启用 layer-backed 才能使用 layer.mask
        self.wantsLayer = YES;
#endif
    }
    return self;
}

#if TARGET_OS_OSX // [macOS]
- (BOOL)isFlipped {
    // macOS 上使用 iOS 风格坐标系（左上角为原点），确保 clipPath/border 路径方向正确
    return YES;
}
#endif // [macOS]

- (void)hrv_callWithMethod:(NSString *)method params:(NSString *)params callback:(KuiklyRenderCallback)callback {
    KUIKLY_CALL_CSS_METHOD;
}


- (void)hrv_setPropWithKey:(NSString * _Nonnull)propKey propValue:(id _Nonnull)propValue {
    KUIKLY_SET_CSS_COMMON_PROP;
}

#if TARGET_OS_OSX // [macOS]
- (void)layoutSubviews {
    [super layoutSubviews];
    [self p_syncClipPathMaskIfNeed_macOS];
}

/**
 * macOS: layer-backed 视图在使用 drawRect: 时，系统可能在绘制周期中重置 layer.mask
 * 参照 KRImageView 的做法，在每次 layoutSubviews 中重新创建并设置 CSSClipPathLayer
 */
- (void)p_syncClipPathMaskIfNeed_macOS {
    
    if (CGSizeEqualToSize(self.frame.size, CGSizeZero)) {
        return;
    }
    
    // 检查是否已经有正确的 mask 类型
    if (self.layer.mask && [self.layer.mask isKindOfClass:NSClassFromString(@"CSSClipPathLayer")]) {
        if (CGRectEqualToRect(self.layer.mask.frame, self.bounds)) {
            return;
        }
    }
    
    if (self.css_clipPath.length > 0) {
        CSSClipPathLayer *clipLayer = [[CSSClipPathLayer alloc] initWithClipPath:self.css_clipPath hostView:self];
        clipLayer.frame = self.bounds;
        clipLayer.contentsScale = [NSScreen mainScreen].backingScaleFactor ?: 1.0;
        self.layer.mask = clipLayer;
    } else {
        self.layer.mask = nil;
    }
}
#endif // [macOS]

- (void)addRenderAction:(KRPathRenderAction)action {
    [self.renderActions addObject:action];
    [self setNeedsDisplay];
}

#pragma mark - KRCanvasLayerDelegate

- (void)layerDidDisplay {
  // nothing to do
}

#pragma mark - css method


- (void)css_reset:(NSDictionary *)args {
    self.renderActions = nil;
    if (_path) {
        CGPathRelease(_path);
    }
    _path = CGPathCreateMutable();
    [self.saveStack removeAllObjects];
    self.fillStyle = nil;
    self.strokeStyle = nil;
    self.lineWidth = 0;
    [self setNeedsDisplay];
}

- (void)css_beginPath:(NSDictionary *)args {
    KR_WEAK_SELF;
    [self addRenderAction:^(CGContextRef context, CGMutablePathRef path) {
        CGPathRelease(path);
        weakSelf.path = CGPathCreateMutable();
        CGContextBeginPath(context);
    }];
}

- (void)css_moveTo:(NSDictionary *)args {
    [self addRenderAction:^(CGContextRef context, CGMutablePathRef path) {
        NSDictionary *params = [args[KRC_PARAM_KEY] hr_stringToDictionary];
        CGFloat x = [params[@"x"] doubleValue];
        CGFloat y = [params[@"y"] doubleValue];
        CGPathMoveToPoint(path, NULL, x, y);
    }];
}

- (void)css_lineTo:(NSDictionary *)args {
    KR_WEAK_SELF
    [self addRenderAction:^(CGContextRef context, CGMutablePathRef path) {
        [weakSelf initDefaultInitPointIfNeed:context path:path];
        NSDictionary *params = [args[KRC_PARAM_KEY] hr_stringToDictionary];
        CGFloat x = [params[@"x"] doubleValue];
        CGFloat y = [params[@"y"] doubleValue];
        CGPathAddLineToPoint(path, NULL, x, y);
    }];
}

- (void)css_arc:(NSDictionary *)args {
    [self addRenderAction:^(CGContextRef context, CGMutablePathRef path) {
        NSDictionary *params = [args[KRC_PARAM_KEY] hr_stringToDictionary];
        CGFloat centerX = [params[@"x"] doubleValue];
        CGFloat centerY = [params[@"y"] doubleValue];
        CGFloat radius = [params[@"r"] doubleValue];
        CGFloat startAngle = [params[@"sAngle"] doubleValue];
        CGFloat endAngle = [params[@"eAngle"] doubleValue];
        BOOL counterclockwise = [params[@"counterclockwise"] boolValue];
        CGPathAddArc(path, NULL, centerX, centerY, radius, startAngle, endAngle, counterclockwise);
    }];
}

- (void)css_closePath:(NSDictionary *)args {
    [self addRenderAction:^(CGContextRef context, CGMutablePathRef path) {
        CGPathCloseSubpath(path);
    }];
   
}

- (void)css_stroke:(NSDictionary *)args {
    KR_WEAK_SELF
    [self addRenderAction:^(CGContextRef context, CGMutablePathRef path) {
           CGContextAddPath(context, path);
           CGContextSetLineWidth(context, weakSelf.lineWidth);
           [weakSelf applyStrokeStyle:context path:path];
           CGContextDrawPath(context, kCGPathStroke);
           CGContextAddPath(context, path);
    }];
}

- (void)css_fill:(NSDictionary *)args {
    KR_WEAK_SELF
    [self addRenderAction:^(CGContextRef context, CGMutablePathRef path) {
           CGContextAddPath(context, path);
           [weakSelf applyFillStyle:context path:path];
           CGContextDrawPath(context, kCGPathFill);
           CGContextAddPath(context, path);
    }];
}

- (void)css_textAlign:(NSDictionary*)args{
    NSString *params = args[KRC_PARAM_KEY];
    KR_WEAK_SELF
    [self addRenderAction:^(CGContextRef context, CGMutablePathRef path) {
        KR_STRONG_SELF_RETURN_IF_NIL
        strongSelf.textAlign = params;
    }];
}

- (void)css_font:(NSDictionary*)args{
    NSDictionary *params = [args[KRC_PARAM_KEY] hr_stringToDictionary];
    KR_WEAK_SELF
    [self addRenderAction:^(CGContextRef context, CGMutablePathRef path) {
        KR_STRONG_SELF_RETURN_IF_NIL
        strongSelf.fontFamily = params[@"family"];
        strongSelf.fontSize = params[@"size"];
        strongSelf.fontStyle = params[@"style"];
        strongSelf.fontWeight = params[@"weight"];
    }];
}

- (void)drawText:(NSDictionary*)params
         context:(CGContextRef)context
            path:(CGMutablePathRef)path isStroke:(bool)isStroke{
    float x = ((NSNumber*)params[@"x"]).floatValue;
    float y = ((NSNumber*)params[@"y"]).floatValue;

    KRRichTextShadow* shadow = [[KRRichTextShadow alloc] init];
    [shadow hrv_setPropWithKey:@"text" propValue:params[@"text"]];
    [shadow hrv_setPropWithKey:@"fontSize" propValue:self.fontSize];
    [shadow hrv_setPropWithKey:@"fontStyle" propValue:self.fontStyle];
    [shadow hrv_setPropWithKey:@"fontWeight" propValue:self.fontWeight];
    [shadow hrv_setPropWithKey:@"fontFamily" propValue:self.fontFamily];
    [shadow hrv_setPropWithKey:@"textAlign" propValue:self.textAlign];
    [shadow hrv_setPropWithKey:@"contextParam" propValue:self.hr_rootView.contextParam];
    shadow.strokeAndFill = false;
    
    if(isStroke){
        [shadow hrv_setPropWithKey:@"strokeColor" propValue:self.strokeStyle];
        [shadow hrv_setPropWithKey:@"strokeWidth" propValue:@(self.lineWidth)];
    }else{
        [shadow hrv_setPropWithKey:@"color" propValue:self.fillStyle];
    }
    
    NSAttributedString *attributedString = [shadow buildAttributedString];
    CFRange textRange = CFRangeMake(0, attributedString.length);
    CTFramesetterRef frameSetter = CTFramesetterCreateWithAttributedString((__bridge CFAttributedStringRef)attributedString);
    // A fallback font can require more frame height than the label's measured line box.
    CGSize frameSize = CTFramesetterSuggestFrameSizeWithConstraints(frameSetter, textRange, NULL,
                                                                    CGSizeMake(CGFLOAT_MAX, CGFLOAT_MAX), NULL);
    CGRect bounds = CGRectMake(0, 0, ceil(frameSize.width) + 1, ceil(frameSize.height) + 1);
    // Core Text aligns each line within the full frame, including its extra point.
    if ([self.textAlign isEqualToString:@"center"]) {
        x -= bounds.size.width / 2;
    } else if ([self.textAlign isEqualToString:@"right"]) {
        x -= bounds.size.width;
    }
    CGPathRef framePath = CGPathCreateWithRect(bounds, NULL);
    CTFrameRef frame = CTFramesetterCreateFrame(frameSetter, textRange, framePath, NULL);
    if (CFArrayGetCount(CTFrameGetLines(frame)) > 0) {
        // The first line origin is Core Text's baseline in the frame's y-up coordinates.
        CGPoint firstLineOrigin;
        CTFrameGetLineOrigins(frame, CFRangeMake(0, 1), &firstLineOrigin);
        CGContextSaveGState(context);
        CGContextTranslateCTM(context, x, y + firstLineOrigin.y);
        CGContextScaleCTM(context, 1.0, -1.0);
        CTFrameDraw(frame, context);
        CGContextRestoreGState(context);
    }
    CFRelease(frame);
    CFRelease(framePath);
    CFRelease(frameSetter);
}

- (void)css_strokeText:(NSDictionary*)args{
    NSDictionary *params = [args[KRC_PARAM_KEY] hr_stringToDictionary];
    KR_WEAK_SELF
    [self addRenderAction:^(CGContextRef context, CGMutablePathRef path) {
        KR_STRONG_SELF_RETURN_IF_NIL
        [strongSelf drawText:params context:context path:path isStroke:true];
    }];
}

- (void)css_fillText:(NSDictionary*)args{
    NSDictionary *params = [args[KRC_PARAM_KEY] hr_stringToDictionary];
    KR_WEAK_SELF
    [self addRenderAction:^(CGContextRef context, CGMutablePathRef path) {
        KR_STRONG_SELF_RETURN_IF_NIL
        
        [strongSelf drawText:params context:context path:path isStroke:false];
    }];

}

- (void)css_drawImage:(NSDictionary*)args{
    NSDictionary *params = [args[KRC_PARAM_KEY] hr_stringToDictionary];
    NSString *imageCacheKey = params[@"cacheKey"];
    float dx = [params[@"dx"] floatValue];
    float dy = [params[@"dy"] floatValue];
    NSNumber* sx = params[@"sx"];
    NSNumber* sy = params[@"sy"];
    NSNumber* sWidth = params[@"sWidth"];
    NSNumber* sHeight = params[@"sHeight"];
    NSNumber* dWidth =  params[@"dWidth"];
    NSNumber* dHeight = params[@"dHeight"];
    
    KuiklyRenderView *rootView =  self.hr_rootView;
    KRMemoryCacheModule *module = (KRMemoryCacheModule *)[rootView moduleWithName:NSStringFromClass([KRMemoryCacheModule class])];
    UIImage* image = [module imageWithKey:imageCacheKey];
    
    KR_WEAK_SELF
    [self addRenderAction:^(CGContextRef context, CGMutablePathRef path) {
        KR_STRONG_SELF_RETURN_IF_NIL
        
        UIImage* sourceImage = image;
        if(sx != nil && sy != nil && sWidth != nil && sHeight != nil){
            CGRect sourceRect =  CGRectMake([sx floatValue], [sy floatValue],
                                            [sWidth floatValue], [sHeight floatValue]);
            CGImageRef cgImage = CGImageCreateWithImageInRect(image.CGImage, sourceRect);
            sourceImage = [UIImage imageWithCGImage:cgImage];
        }
        
        CGRect destRect;
        if(dWidth != nil && dHeight != nil){
            destRect = CGRectMake(dx, dy, [dWidth floatValue], [dHeight floatValue]);
        }else{
            CGSize imageSize = image.size;
            destRect = CGRectMake(dx, dy, imageSize.width, imageSize.height);
        }
        
        [sourceImage drawInRect:destRect];
    }];
}

- (void)css_strokeStyle:(NSDictionary *)args {
    KR_WEAK_SELF
    NSDictionary *params = [args[KRC_PARAM_KEY] hr_stringToDictionary];
    [self addRenderAction:^(CGContextRef context, CGMutablePathRef path) {
        weakSelf.strokeStyle = params[@"style"];
    }];
}

- (void)css_fillStyle:(NSDictionary *)args {
    KR_WEAK_SELF
    NSDictionary *params = [args[KRC_PARAM_KEY] hr_stringToDictionary];
    [self addRenderAction:^(CGContextRef context, CGMutablePathRef path) {
        weakSelf.fillStyle = params[@"style"];
    }];
}

- (void)css_lineWidth:(NSDictionary *)args {
    KR_WEAK_SELF
    NSDictionary *params = [args[KRC_PARAM_KEY] hr_stringToDictionary];
    CGFloat width = [params[@"width"] doubleValue];
    [self addRenderAction:^(CGContextRef context, CGMutablePathRef path) {
        weakSelf.lineWidth = width;
    }];
}

// 实现虚线效果
- (void)css_lineDash:(NSDictionary *)args {
    KR_WEAK_SELF
    NSDictionary *params = [args[KRC_PARAM_KEY] hr_stringToDictionary];
    NSArray <NSNumber *> *intervals = params[@"intervals"];

    // 检查 intervals 是否为 NSNull  nil 或空数组
    if (![intervals isKindOfClass:[NSArray class]] || [(NSArray * ) intervals count] == 0) {
        // 绘制默认的实线效果
        [self addRenderAction:^(CGContextRef context, CGMutablePathRef path) {
            KR_STRONG_SELF_RETURN_IF_NIL
            CGContextSetLineDash(context, 0, NULL, 0);
        }];

        return;
    }
    // 基于参数绘制虚线
    [self addRenderAction:^(CGContextRef context, CGMutablePathRef path) {
        KR_STRONG_SELF_RETURN_IF_NIL
        CGFloat *dashPattern = malloc(intervals.count * sizeof(CGFloat));
        for (NSUInteger i = 0; i < intervals.count; i++) {
            dashPattern[i] = [intervals[i] floatValue];
        }
        CGContextSetLineDash(context, 0, dashPattern, intervals.count);
        free(dashPattern);
    }];
}

- (void)css_lineCap:(NSDictionary *)args {
    NSDictionary *params = [args[KRC_PARAM_KEY] hr_stringToDictionary];
       NSString *style = params[@"style"];
       CGLineCap lineCap = kCGLineCapButt;
       if ([style isEqualToString:@"round"]) {
           lineCap = kCGLineCapRound;
       } else if ([style isEqualToString:@"butt"]) {
           lineCap = kCGLineCapButt;
       } else if ([style isEqualToString:@"square"]) {
           lineCap = kCGLineCapSquare;
       }
       [self addRenderAction:^(CGContextRef context, CGMutablePathRef path) {
           CGContextSetLineCap(context, lineCap);
       }];
}

- (void)css_quadraticCurveTo:(NSDictionary *)args {
    KR_WEAK_SELF;
    NSDictionary *params = [args[KRC_PARAM_KEY] hr_stringToDictionary];
       CGFloat cpx = [params[@"cpx"] doubleValue];
       CGFloat cpy = [params[@"cpy"] doubleValue];
       CGFloat x = [params[@"x"] doubleValue];
       CGFloat y = [params[@"y"] doubleValue];
       [self addRenderAction:^(CGContextRef context, CGMutablePathRef path) {
           [weakSelf initDefaultInitPointIfNeed:context path:path];
           CGPathAddQuadCurveToPoint(path, NULL, cpx, cpy, x, y);
       }];
}

- (void)css_bezierCurveTo:(NSDictionary *)args {
    KR_WEAK_SELF;
    NSDictionary *params = [args[KRC_PARAM_KEY] hr_stringToDictionary];
       CGFloat cp1x = [params[@"cp1x"] doubleValue];
       CGFloat cp1y = [params[@"cp1y"] doubleValue];
       CGFloat cp2x = [params[@"cp2x"] doubleValue];
       CGFloat cp2y = [params[@"cp2y"] doubleValue];
       CGFloat x = [params[@"x"] doubleValue];
       CGFloat y = [params[@"y"] doubleValue];
       [self addRenderAction:^(CGContextRef context, CGMutablePathRef path) {
           [weakSelf initDefaultInitPointIfNeed:context path:path];
           CGPathAddCurveToPoint(path, NULL, cp1x, cp1y, cp2x, cp2y, x, y);
       }];
}

- (void)css_clip:(NSDictionary *)args {
    NSDictionary *params = [args[KRC_PARAM_KEY] hr_stringToDictionary];
    BOOL intersect = [params[@"intersect"] boolValue];
    [self addRenderAction:^(CGContextRef context, CGMutablePathRef path) {
        CGContextAddPath(context, path);
        if (intersect) {
            CGContextClip(context);
        } else {
            CGContextEOClip(context);
        }
    }];
}

- (void)css_createLinearGradient:(NSDictionary *)args {
    NSDictionary *params = [args[KRC_PARAM_KEY] hr_stringToDictionary];
    CGFloat x0 = [params[@"x0"] doubleValue];
    CGFloat y0 = [params[@"y0"] doubleValue];
    CGFloat x1 = [params[@"x1"] doubleValue];
    CGFloat y1 = [params[@"y1"] doubleValue];
    NSString *colorStopStr = params[@"colorStops"] ?: @"";
    NSArray<NSString *>* splits = [colorStopStr componentsSeparatedByString:@","];
    NSMutableArray *colors = [NSMutableArray new];
    NSMutableArray<NSNumber *> *locations = [NSMutableArray new];
    for (int i = 0; i < splits.count; i++) {
        NSString *colorStopStr = splits[i];
        if (!colorStopStr.length) {
            continue;
        }
        NSArray<NSString *> *colorAndStop = [colorStopStr componentsSeparatedByString:@" "];
        UIColor *color = [UIView css_color:(NSString *)colorAndStop.firstObject];
        [colors addObject:(__bridge id)color.CGColor];
        [locations addObject:@([colorAndStop.lastObject floatValue])];
    }
    // 目的：对齐历史独立 createLinearGradient 指令入口的线性渐变效果（当前 core 侧 fillStyle/strokeStyle 实际走 gradientWithColorStopsStr）
    // 思路：在 CGGradientCreateWithColors 前复用同一归一化工具规避非预乘插值发暗，避免该入口遗漏
    [KRConvertUtil hr_normalizeTransparentGradientCGColors:colors locations:locations];
    [self addRenderAction:^(CGContextRef context, CGMutablePathRef path) {
        CGColorSpaceRef colorSpace = CGColorSpaceCreateDeviceRGB();
        CGFloat locationsC[locations.count];
        for (NSInteger i = 0; i < locations.count; i++) {
            locationsC[i] = [locations[i] floatValue];
        }
        CGGradientRef gradient = CGGradientCreateWithColors(colorSpace, (__bridge CFArrayRef)colors, locations.count > 0 ? locationsC : NULL);
        CGContextDrawLinearGradient(context, gradient, CGPointMake(x0, y0), CGPointMake(x1, y1), 0);
        CGGradientRelease(gradient);
        CGColorSpaceRelease(colorSpace);
    }];
}

- (void)css_createRadialGradient:(NSDictionary *)args {
    [self addRenderAction:^(CGContextRef context, CGMutablePathRef path) {
        NSDictionary *params = [args[KRC_PARAM_KEY] hr_stringToDictionary];
        CGFloat x0 = [params[@"x0"] doubleValue];
        CGFloat y0 = [params[@"y0"] doubleValue];
        CGFloat r0 = [params[@"r0"] doubleValue];
        CGFloat x1 = [params[@"x1"] doubleValue];
        CGFloat y1 = [params[@"y1"] doubleValue];
        CGFloat r1 = [params[@"r1"] doubleValue];
        CGFloat globalAlpha = [params[@"alpha"] doubleValue];
        NSString *colorStopStr = params[@"colors"] ?: @"";
        NSArray<NSString *>* splits = [colorStopStr componentsSeparatedByString:@","];
        NSMutableArray *colors = [NSMutableArray new];
        for (int i = 0; i < splits.count; i++) {
            NSString *colorStr = splits[i];
            UIColor *color = [UIView css_color:(NSString *)colorStr];
            [colors addObject:(__bridge id)color.CGColor];
        }
        CGColorSpaceRef colorSpace = CGColorSpaceCreateDeviceRGB();
        CGGradientRef gradient = CGGradientCreateWithColors(colorSpace, (__bridge CFArrayRef)colors, NULL);
        CGContextSetAlpha(context, globalAlpha);
        CGContextDrawRadialGradient(context, gradient, CGPointMake(x0, y0), r0, CGPointMake(x1, y1), r1, 0);
      
        CGGradientRelease(gradient);
        CGColorSpaceRelease(colorSpace);
    }];
    [self.layer setNeedsDisplay];
}

- (void)css_save:(NSDictionary *)args {
    __weak typeof(self) weakSelf = self;
    [self addRenderAction:^(CGContextRef context, CGMutablePathRef path) {
        __strong typeof(weakSelf) strongSelf = weakSelf;
        if (!strongSelf) return;
        CGContextSaveGState(context);
        [strongSelf.saveStack addObject:@"gstate"];
    }];
}

- (void)css_restore:(NSDictionary *)args {
    __weak typeof(self) weakSelf = self;
    [self addRenderAction:^(CGContextRef context, CGMutablePathRef path) {
        __strong typeof(weakSelf) strongSelf = weakSelf;
        if (!strongSelf) return;
        NSString *type = strongSelf.saveStack.lastObject;
        if (type) {
            [strongSelf.saveStack removeLastObject];
            if ([type isEqualToString:@"layer"]) {
                CGContextEndTransparencyLayer(context);
                CGContextRestoreGState(context);
            } else {
                CGContextRestoreGState(context);
            }
        }
    }];
}

- (void)css_saveLayer:(NSDictionary *)args {
    NSDictionary *params = [args[KRC_PARAM_KEY] hr_stringToDictionary];
    CGFloat x = [params[@"x"] floatValue];
    CGFloat y = [params[@"y"] floatValue];
    CGFloat width = [params[@"width"] floatValue];
    CGFloat height = [params[@"height"] floatValue];
    __weak typeof(self) weakSelf = self;
    [self addRenderAction:^(CGContextRef context, CGMutablePathRef path) {
        __strong typeof(weakSelf) strongSelf = weakSelf;
        if (!strongSelf) return;
        CGContextSaveGState(context);
        CGContextBeginTransparencyLayer(context, NULL);
        CGContextClipToRect(context, CGRectMake(x, y, width, height));
        [strongSelf.saveStack addObject:@"layer"];
    }];
}

- (void)css_translate:(NSDictionary *)args {
    NSDictionary *params = [args[KRC_PARAM_KEY] hr_stringToDictionary];
    CGFloat dx = [params[@"x"] floatValue];
    CGFloat dy = [params[@"y"] floatValue];
    [self addRenderAction:^(CGContextRef context, CGMutablePathRef path) {
        CGContextTranslateCTM(context, dx, dy);
    }];
}

- (void)css_scale:(NSDictionary *)args {
    NSDictionary *params = [args[KRC_PARAM_KEY] hr_stringToDictionary];
    CGFloat sx = [params[@"x"] floatValue];
    CGFloat sy = [params[@"y"] floatValue];
    [self addRenderAction:^(CGContextRef context, CGMutablePathRef path) {
        CGContextScaleCTM(context, sx, sy);
    }];
}

- (void)css_rotate:(NSDictionary *)args {
    NSDictionary *params = [args[KRC_PARAM_KEY] hr_stringToDictionary];
    CGFloat angle = [params[@"angle"] floatValue];
    [self addRenderAction:^(CGContextRef context, CGMutablePathRef path) {
        CGContextRotateCTM(context, angle);
    }];
}

- (void)css_skew:(NSDictionary *)args {
    NSDictionary *params = [args[KRC_PARAM_KEY] hr_stringToDictionary];
    CGFloat sx = [params[@"x"] floatValue];
    CGFloat sy = [params[@"y"] floatValue];
    [self addRenderAction:^(CGContextRef context, CGMutablePathRef path) {
        CGAffineTransform transform = CGAffineTransformMake(1, sy, sx, 1, 0, 0);
        CGContextConcatCTM(context, transform);
    }];
}

#pragma mark - override

- (void)drawRect:(CGRect)rect {
    [super drawRect:rect];
    
    CGContextRef context = UIGraphicsGetCurrentContext();
    if (!context) {
        return;
    }
    for (KRPathRenderAction action in self.renderActions) {
        action(context, self.path);
    }
}



- (void)setFrame:(CGRect)frame {
    [super setFrame:frame];
    [self setNeedsDisplay];
}

#pragma mark - getter


- (NSMutableArray<KRPathRenderAction> *)renderActions {
    if (!_renderActions) {
        _renderActions = [[NSMutableArray alloc] init];
    }
    return _renderActions;
}

// 在ios中，首次绘制图案，默认原点(0, 0)未生效，需要手动设置一次move到该原点，对齐安卓
- (void)initDefaultInitPointIfNeed:(CGContextRef)context path:(CGMutablePathRef) path {
    CGPoint point = CGPathGetCurrentPoint(path);
    if (CGPointEqualToPoint(point, CGPointZero)) {
        CGPathMoveToPoint(path, NULL, 0, 0);
    }
}

- (CGGradientRef)gradientWithColorStopsStr:(NSString *)colorStopStr {
    NSArray<NSString *>* splits = [colorStopStr componentsSeparatedByString:@","];
    NSMutableArray *colors = [NSMutableArray new];
    NSMutableArray<NSNumber *> *locations = [NSMutableArray new];
    for (int i = 0; i < splits.count; i++) {
        NSString *colorStopStr = splits[i];
        if (!colorStopStr.length) {
            continue;
        }
        NSArray<NSString *> *colorAndStop = [colorStopStr componentsSeparatedByString:@" "];
        if (colorAndStop.count < 2) {
            continue;
        }
        UIColor *color = [UIView css_color:(NSString *)colorAndStop.firstObject];
        if (!color) {
            continue;
        }
        NSScanner *scanner = [NSScanner scannerWithString:colorAndStop[1]];
        float stop = 0;
        if (![scanner scanFloat:&stop] || ![scanner isAtEnd] || !isfinite(stop)) {
            continue;
        }
        [colors addObject:(__bridge id)color.CGColor];
        [locations addObject:@(stop)];
    }
    if (colors.count == 0) {
        return NULL;
    }
    // 目的：对齐 Canvas fillStyle / strokeStyle 共用线性渐变在多端的过渡效果（applyFillStyle 与 applyStrokeStyle 均调用此方法）
    // 思路：在创建 CGGradient 前复用同一归一化工具处理全透明色标
    [KRConvertUtil hr_normalizeTransparentGradientCGColors:colors locations:locations];
    CGColorSpaceRef colorSpace = CGColorSpaceCreateDeviceRGB();
    CGFloat locationsC[locations.count];
    for (NSInteger i = 0; i < locations.count; i++) {
        locationsC[i] = [locations[i] floatValue];
    }
    CGGradientRef gradient = CGGradientCreateWithColors(colorSpace, (__bridge CFArrayRef)colors, locations.count > 0 ? locationsC : NULL);
    dispatch_async(dispatch_get_main_queue(), ^{
        // 释放资源
        CGGradientRelease(gradient);
        CGColorSpaceRelease(colorSpace);
    });
    return gradient;
}

/**
 * 绘制渐变样式（linear-gradient / radial-gradient）。
 * 返回 YES 表示已按渐变处理（调用方将纯色置透明，不再按纯色绘制）。
 */
- (BOOL)applyGradientStyle:(NSString *)style context:(CGContextRef)context stroke:(BOOL)stroke {
    BOOL isRadial = [style hasPrefix:@"radial-gradient"];
    if (!isRadial && ![style hasPrefix:@"linear-gradient"]) {
        return NO;
    }
    NSString *prefix = isRadial ? @"radial-gradient" : @"linear-gradient";
    NSDictionary *params = [[style substringFromIndex:prefix.length] kr_stringToDictionary];
    CGFloat x0 = [params[@"x0"] doubleValue];
    CGFloat y0 = [params[@"y0"] doubleValue];
    CGFloat x1 = [params[@"x1"] doubleValue];
    CGFloat y1 = [params[@"y1"] doubleValue];
    NSString *colorStopStr = params[@"colorStops"] ?: @"";
    if (!colorStopStr.length) {
        return YES; // 无颜色停点，无需绘制
    }
    CGFloat r0 = isRadial ? [params[@"r0"] doubleValue] : 0;
    CGFloat r1 = isRadial ? [params[@"r1"] doubleValue] : 0;
    if (isRadial && (r0 < 0 || r1 <= 0 || !isfinite(x0) || !isfinite(y0) || !isfinite(r0) ||
                     !isfinite(x1) || !isfinite(y1) || !isfinite(r1))) {
        return YES; // 参数非法，避免 CoreGraphics 报错
    }
    CGGradientRef gradient = [self gradientWithColorStopsStr:colorStopStr];
    if (!gradient) {
        return YES;
    }
    // 保存当前图形状态
    CGContextSaveGState(context);
    if (stroke) {
        CGContextReplacePathWithStrokedPath(context);
    }
    // 将上下文裁剪为路径
    CGContextClip(context);
    // 绘制渐变；选项表示渐变色在起点之前 / 终点之后继续延伸
    if (isRadial) {
        CGContextDrawRadialGradient(context, gradient, CGPointMake(x0, y0), r0,
                                    CGPointMake(x1, y1), r1,
                                    kCGGradientDrawsBeforeStartLocation | kCGGradientDrawsAfterEndLocation);
    } else {
        CGContextDrawLinearGradient(context, gradient, CGPointMake(x0, y0), CGPointMake(x1, y1),
                                    kCGGradientDrawsBeforeStartLocation | kCGGradientDrawsAfterEndLocation);
    }
    // 恢复先前的图形状态（包括裁剪状态）
    CGContextRestoreGState(context);
    return YES;
}

- (void)applyStrokeStyle:(CGContextRef)context path:(CGMutablePathRef) path {
    if (self.strokeStyle.length) {
        if ([self applyGradientStyle:self.strokeStyle context:context stroke:YES]) {
            CGContextSetStrokeColorWithColor(context, [UIColor clearColor].CGColor);
        } else {
            UIColor *color = [UIView css_color:self.strokeStyle];
            CGContextSetStrokeColorWithColor(context, color.CGColor);
        }
    } else {
        CGContextSetStrokeColorWithColor(context, [UIColor clearColor].CGColor);
    }
}
- (void)applyFillStyle:(CGContextRef)context path:(CGMutablePathRef) path {
    if (self.fillStyle.length) {
        if ([self applyGradientStyle:self.fillStyle context:context stroke:NO]) {
            CGContextSetFillColorWithColor(context, [UIColor clearColor].CGColor);
        } else {
            UIColor *color = [UIView css_color:self.fillStyle];
            CGContextSetFillColorWithColor(context, color.CGColor);
        }
    } else {
        CGContextSetFillColorWithColor(context, [UIColor clearColor].CGColor);
    }
}


#pragma mark - dealloc

- (void)css_batchDraw:(NSDictionary *)args {
    NSString *paramsStr = args[KRC_PARAM_KEY];
    if (paramsStr.length == 0) return;
    NSData *data = [paramsStr dataUsingEncoding:NSUTF8StringEncoding];
    NSArray *arr = [NSJSONSerialization JSONObjectWithData:data options:0 error:nil];
    if (![arr isKindOfClass:[NSArray class]]) return;
    for (NSDictionary *item in arr) {
        if (![item isKindOfClass:[NSDictionary class]]) continue;
        NSString *method = item[@"m"];
        NSString *p = item[@"p"] ?: @"";
        if (method.length > 0) {
            [self hrv_callWithMethod:method params:p callback:nil];
        }
    }
}

- (void)dealloc {

    if (_path) {
        CGPathRelease(_path);
    }
}


@end
