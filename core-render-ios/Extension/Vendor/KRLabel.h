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

#import "KRUIKit.h" // [macOS]
#import <QuartzCore/QuartzCore.h>


NS_ASSUME_NONNULL_BEGIN
@class KRTextRender;


extern NSString *const KRHighlightAttributeKey;
extern NSString *const KRBGAttributeKey;


@interface KRLabel : UILabel

@property (nonatomic, strong, nullable) KRTextRender *textRender;
@property (nonatomic, assign) BOOL displaysAsynchronously;

@property (nonatomic, assign) NSRange selectedRange;
@property (nonatomic, strong, nullable) UIColor *selectionColor;

/**
 * 获取富文本的对应尺寸大小
 * note：任意线程都可以调用该方法，一般用于 子线程 执行
 */
+ (CGSize)sizeThatFits:(CGSize)size attributedString:(NSAttributedString *)attString numberOfLines:(NSUInteger)lines lineBreakMode:(NSLineBreakMode)mode;
+ (CGSize)sizeThatFits:(CGSize)size attributedString:(NSAttributedString *)attString numberOfLines:(NSUInteger)lines lineBreakMode:(NSLineBreakMode)mode lineBreakMarin:(CGFloat)marin;
+ (CGSize)sizeThatFits:(CGSize)size attributedString:(NSAttributedString *)attString numberOfLines:(NSUInteger)lines lineBreakMode:(NSLineBreakMode)mode lineBreakMarin:(CGFloat)marin lineHeight:(CGFloat)lineHeight;

@end



//------KRLayoutManager类分割线-----

@interface KRLayoutManager : NSLayoutManager

@property (nonatomic, assign) NSRange highlightRange;


@end




typedef NS_ENUM(NSInteger, KRTextVerticalAlign) {
    KRTextVerticalAlignNone = 0,
    KRTextVerticalAlignBaseline,
    KRTextVerticalAlignTop,
    KRTextVerticalAlignCenter,
    KRTextVerticalAlignBottom
};

FOUNDATION_EXPORT KRTextVerticalAlign KRTextVerticalAlignFromString(NSString * _Nullable value);

//---------KRTextRender类分割线------------
@interface KRTextRender : NSObject

@property (nonatomic, strong, nullable) NSTextStorage *textStorage;
@property (nonatomic, strong, readonly) KRLayoutManager * layoutManager;
@property (nonatomic, strong, readonly) NSTextContainer *textContainer;
@property (nonatomic, assign) CGSize size;
@property (nonatomic, assign) CGFloat lineFragmentPadding;
@property (nonatomic, assign) NSLineBreakMode lineBreakMode;
@property (nonatomic, assign) NSUInteger maximumNumberOfLines;
@property (nonatomic, assign, readonly) CGRect textBound;
@property (nonatomic, assign) BOOL isBreakLine;//是否被截断

@property (nonatomic, assign) CGFloat lineBreakMargin;//截断边距
@property (nonatomic, assign) CGFloat lineHeight; 
@property (nonatomic, assign) KRTextVerticalAlign verticalAlign;

// initialize
- (instancetype)initWithAttributedText:(NSAttributedString *)attributedText;
- (instancetype)initWithTextStorage:(NSTextStorage *)textStorage;
- (instancetype)initWithTextStorage:(NSTextStorage *)textStorage lineHeight:(CGFloat)lineHeight;

@property (nonatomic, strong, readonly, nullable) NSArray<NSTextAttachment *> *attachmentViews;
@property (nonatomic, strong, readonly, nullable) NSSet<NSTextAttachment *> *attachmentViewSet;

- (NSRange)visibleGlyphRange ;
- (NSRange)visibleCharacterRange ;
- (CGRect)boundingRectForCharacterRange:(NSRange)characterRange;
- (CGRect)boundingRectForGlyphRange:(NSRange)glyphRange ;
- (CGSize)textSizeWithRenderWidth:(CGFloat)renderWidth;
- (NSInteger)characterIndexForPoint:(CGPoint)point;

/**
 draw text at point
 */
- (void)drawTextAtPoint:(CGPoint)point isCanceled:(BOOL (^__nullable)(void))isCanceled;

@end





// ------- 类分割线--------

@interface NSAttributedString(MIJAsync)
@property(nullable, nonatomic, strong) KRTextRender * hr_textRender;
@property(nonatomic, assign) CGSize hr_size;
/// CoreText 测量修复：测量元数据（lineHeight/lines/mode/margin/isBreakLine），
/// 渲染树主线程惰性构建时还原。键见 KRLabel.m 的 KRMasureMeta* 常量。
@property(nullable, nonatomic, strong) NSDictionary * hr_measureMeta;
@property(nonatomic, assign) KRTextVerticalAlign hr_verticalAlign;
/// 惰性构建渲染树（主线程调用），CoreText 测量后渲染前使用
+ (KRTextRender *)kr_ensureTextRenderForAttributedString:(NSAttributedString *)attString;
@end


typedef NS_ENUM(NSUInteger, KRAttachmentAlignment) {
    KRAttachmentAlignmentBaseline,
    KRAttachmentAlignmentCenter,
    KRAttachmentAlignmentBottom
};
// ------- 类分割线--------
@interface KRTextAttachment : NSTextAttachment

@property (nonatomic, strong, nullable) UIView *view;
@property (nonatomic,assign) CGSize size;
@property (nonatomic,assign) CGFloat baseline;
@property (nonatomic,assign) KRAttachmentAlignment verticalAlignment;

@end
// ------- 类分割线--------
@interface KRTextAttachment (Display)
@property (nonatomic, assign, readonly) NSRange range;
@property (nonatomic, assign, readonly) CGPoint position;
- (void)setFrame:(CGRect)frame;
- (void)addToSuperView:(UIView *)superView;
- (void)removeFromSuperView:(UIView *)superView;
@end
// ------- 类分割线--------
@interface NSAttributedString (KRTextAttachment)
@property(nonatomic, assign) BOOL hr_hasAttachmentViews;
- (NSArray<KRTextAttachment *> *)hr_viewAttachments;

@end

NS_ASSUME_NONNULL_END



