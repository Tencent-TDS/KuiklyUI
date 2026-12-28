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

#import <Foundation/Foundation.h>
#import "KRUIKit.h" // [macOS]
#if TARGET_OS_OSX
#import <QuartzCore/QuartzCore.h> // CAGradientLayer
#endif
@class CAGradientLayer; // forward decl to satisfy header


NS_ASSUME_NONNULL_BEGIN

/// 渐变方向值
typedef NS_ENUM(NSInteger, CSSGradientDirection) {
    CSSGradientDirectionUnknown = -1,
    CSSGradientDirectionToTop = 0, // to top is 0deg
    CSSGradientDirectionToBottom = 1, // to bottom is 180deg
    CSSGradientDirectionToLeft = 2,  // to left is 270deg
    CSSGradientDirectionToRight = 3,  // to right is 90deg
    CSSGradientDirectionToTopLeft = 4,
    CSSGradientDirectionToTopRight = 5,
    CSSGradientDirectionToBottomLeft = 6,
    CSSGradientDirectionToBottomRight = 7,
};

typedef NS_ENUM(NSInteger, KRBorderStyle) {
    KRBorderStyleUnset = 0,
    KRBorderStyleSolid,
    KRBorderStyleDotted,
    KRBorderStyleDashed,
};

typedef NS_ENUM(NSInteger, KRTextDecorationLineType) {
    KRTextDecorationLineTypeNone = 0,
    KRTextDecorationLineTypeUnderline,
    KRTextDecorationLineTypeStrikethrough,
    KRTextDecorationLineTypeUnderlineStrikethrough,
};


@interface KRConvertUtil : NSObject

+ (CGFloat)CGFloat:(id)value;
+ (NSUInteger)NSUInteger:(id)value;
+ (NSInteger)NSInteger:(id)value;
+ (UIFont *)UIFont:(id)json;
+ (UIColor *)UIColor:(id)json;
+ (UIUserInterfaceStyle)KRUserInterfaceStyle:(NSString *)style API_AVAILABLE(ios(12.0));
#if (__IPHONE_OS_VERSION_MAX_ALLOWED >= 260000) || (__MAC_OS_X_VERSION_MAX_ALLOWED >= 260000)
+ (UIGlassEffectStyle)KRGlassEffectStyle:(nullable NSString *)style API_AVAILABLE(ios(26.0), macos(26.0));
#endif
+ (KRBorderStyle)KRBorderStyle:(NSString *)stringValue;
+ (NSTextAlignment)NSTextAlignment:(NSString *)stringValue;
+ (KRTextDecorationLineType)KRTextDecorationLineType:(NSString *)value;
+ (NSLineBreakMode)NSLineBreakMode:(NSString *)stringValue;
+ (UIViewContentMode)UIViewContentMode:(NSString *)stringValue ;


+ (void)hr_setStartPointAndEndPointWithLayer:(CAGradientLayer *)layer direction:(CSSGradientDirection)direction;

/// 归一化线性渐变中的全透明色标（alpha == 0），使 iOS/macOS 非预乘 Alpha 插值效果与 Android/Web 的预乘插值对齐。
/// 目的：消除透明黑（如 0x00000000）向可见色过渡时因 RGB(0,0,0) 参与线性插值造成的发暗/灰黑带；
///       放在 Render 层解析颜色后执行，可同时覆盖宿主扩展颜色 token，且不改动 core/ 与 Android/Web。
/// 思路：分段线性插值中每个区间 [n, n+1] 仅依赖相邻两端点，故仅检查紧邻色标（i - 1 / i + 1）：
/// - 单侧可见（alpha > 0）：将当前全透明色标 RGB 替换为该侧 RGB（不向更远处扫描，连续全透明段恒不可见）；
/// - 两侧可见且 RGB 相同：原地替换为该 RGB（不拆分）；
/// - 两侧可见且 RGB 不同：在同一 location 拆分为两个透明色标，分别继承左右可见色 RGB。
/// 已知边界：区间两端均为可见色（alpha > 0）、RGB 不同且 alpha 不相同时，仍受平台预乘/非预乘插值策略影响，归一化不覆盖。
+ (void)hr_normalizeTransparentGradientCGColors:(NSMutableArray *)cgColors
                                      locations:(NSMutableArray<NSNumber *> *)locations;

+ (UIBezierPath *)hr_bezierPathWithRoundedRect:(CGRect)rect
                           topLeftCornerRadius:(CGFloat)topLeftCornerRadius
                           topRightCornerRadius:(CGFloat)topRightCornerRadius
                           bottomLeftCornerRadius:(CGFloat)bottomLeftCornerRadius
                       bottomRightCornerRadius:(CGFloat)bottomRightCornerRadius;

+ (NSArray *)hr_arrayWithJSONString:(NSString *)JSONString;

+ (UIViewAnimationOptions)hr_viewAnimationOptions:(NSString *)value rawCurve:(nullable NSString *)rawCurve;
+ (UIViewAnimationCurve)hr_viewAnimationCurve:(NSString *)value rawCurve:(nullable NSString *)rawCurve;
+ (UIKeyboardType)hr_keyBoardType:(id)value ;
+ (UIReturnKeyType)hr_toReturnKeyType:(id)value ;
+ (NSString *)hr_base64Decode:(NSString *)string;
+ (CGRect)hr_rectInset:(CGRect)rect insets:(UIEdgeInsets)inset;
+ (NSString *)hr_dictionaryToJSON:(NSDictionary *)dict;
+ (void)hr_alertWithTitle:(NSString *)title message:(NSString *)message;
+ (NSString *)hr_md5StringWithString:(NSString *)string;
+ (CGFloat)statusBarHeight;
+ (NSString *)stringWithInsets:(UIEdgeInsets)insets;
+ (UIEdgeInsets)currentSafeAreaInsets;
+ (CGFloat)toSafeFloat:(CGFloat)value;
+ (CGRect)toSafeRect:(CGRect)rect;
+ (NSString *)sizeStrWithSize:(CGSize)size;
+ (UIAccessibilityTraits)kr_accessibilityTraits:(id)value;
+ (BOOL)hr_isJsonArray:(id)value;
+ (id)nativeObjectToKotlinObject:(id)ocObject;
+ (UIBezierPath *)hr_parseClipPath:(NSString *)pathData density:(CGFloat)density;
+ (UIWindow *)keyWindow;

/// 选中高亮色 alpha 上限（0x66/255 ≈ 40%），避免高亮完全覆盖文字，多端统一
extern const CGFloat KRSelectionColorMaxAlpha;

/// 限制选中色 alpha 不超过 KRSelectionColorMaxAlpha，避免高亮完全覆盖文字，多端统一
+ (UIColor *)clampSelectionColorAlpha:(UIColor *)color;

#if TARGET_OS_OSX

/// 手动转换 BezierPath 为CGPath 作为  macOS 14.0 之下ClipPath的实现
+ (CGPathRef)hr_convertNSBezierPathToCGPath:(NSBezierPath *)bezierPath;

/// 在 CGContext 中绘制线性渐变
/// @param ctx 目标绘制上下文
/// @param gradientStr 渐变字符串（如 "linear-gradient(180,#ffffff00 0,#ffffffff 1)"）
/// @param size 绘制区域大小（point 单位）
+ (void)hr_drawLinearGradientInContext:(CGContextRef)ctx withGradientStr:(NSString *)gradientStr size:(CGSize)size;

/// 计算渐变的起点和终点（归一化坐标 0-1）
/// @param startPoint 输出参数，渐变起点
/// @param endPoint 输出参数，渐变终点
/// @param direction 渐变方向
/// @param size 绘制区域大小
+ (void)hr_calculateGradientStartPoint:(CGPoint *)startPoint endPoint:(CGPoint *)endPoint direction:(CSSGradientDirection)direction size:(CGSize)size;

#endif

@end

NS_ASSUME_NONNULL_END
