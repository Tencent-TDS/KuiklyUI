/*
 * Copyright 2021 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.tencent.kuikly.compose.foundation.text

import com.tencent.kuikly.compose.extension.scaleToDensity
import com.tencent.kuikly.compose.material3.EmptyInlineContent
import com.tencent.kuikly.compose.resources.toKuiklyFontFamily
import com.tencent.kuikly.compose.ui.geometry.Offset
import com.tencent.kuikly.compose.ui.graphics.Color
import com.tencent.kuikly.compose.ui.graphics.LinearGradient
import com.tencent.kuikly.compose.ui.graphics.Shadow
import com.tencent.kuikly.compose.ui.graphics.SolidColor
import com.tencent.kuikly.compose.ui.graphics.isSpecified
import com.tencent.kuikly.compose.ui.text.AnnotatedString
import com.tencent.kuikly.compose.ui.text.LinkAnnotation
import com.tencent.kuikly.compose.ui.text.SpanStyle
import com.tencent.kuikly.compose.ui.text.TextStyle
import com.tencent.kuikly.compose.ui.text.font.FontFamily
import com.tencent.kuikly.compose.ui.text.font.FontListFontFamily
import com.tencent.kuikly.compose.ui.text.font.FontStyle
import com.tencent.kuikly.compose.ui.text.font.FontWeight
import com.tencent.kuikly.compose.ui.text.font.GenericFontFamily
import com.tencent.kuikly.compose.ui.text.style.TextAlign
import com.tencent.kuikly.compose.ui.text.style.TextDecoration
import com.tencent.kuikly.compose.ui.text.style.TextIndent
import com.tencent.kuikly.compose.ui.text.style.TextOverflow
import com.tencent.kuikly.compose.ui.unit.Density
import com.tencent.kuikly.compose.ui.unit.TextUnit
import com.tencent.kuikly.compose.ui.unit.isSpecified
import com.tencent.kuikly.core.base.Attr
import com.tencent.kuikly.core.base.Attr.StyleConst
import com.tencent.kuikly.core.views.FontWeight as KuiklyFontWeight
import com.tencent.kuikly.core.views.ISpan
import com.tencent.kuikly.core.base.BoxShadow
import com.tencent.kuikly.core.collection.fastArrayListOf
import com.tencent.kuikly.core.collection.fastMutableSetOf
import com.tencent.kuikly.core.views.PlaceholderSpan
import com.tencent.kuikly.core.views.RichTextAttr
import com.tencent.kuikly.core.views.TextAttr
import com.tencent.kuikly.core.views.TextConst
import com.tencent.kuikly.core.views.TextSpan


// Returns platform-specific default font size
private fun TextAttr.defaultFontSize(): Float {
    val pagerData = getPager().pageData
    return when {
        pagerData.isIOS || pagerData.isMacOS || pagerData.isOhOs -> 15f
        pagerData.isAndroid -> 13f
        else -> 13f
    }
}

internal fun TextAttr.applyTextStyle(style: TextStyle, density: Density) {
    // Font properties
    applyFontSize(style.fontSize, density)
    applyFontWeight(style.fontWeight)
    applyFontStyle(style.fontStyle)
    applyFontFamily(style.fontFamily)

    // Layout properties
    applyLetterSpacing(style.letterSpacing, density)
    applyLineHeight(style.lineHeight, density)
    applyTextAlign(style.textAlign)
    applyTextIndent(style.textIndent)
}

// Handles font size with reuse optimization
internal fun TextAttr.applyFontSize(fontSize: TextUnit, density: Density) {
    if (fontSize.isSpecified) {
        val scaledFontSize = this.scaleToDensity(density, fontSize.value)
        if (!(fontSize.value == defaultFontSize() && getProp(TextConst.FONT_SIZE) == null)) {
            fontSize(scaledFontSize)
        }
    } else if (getProp(TextConst.FONT_SIZE) != null) {
        // Reset to default when changed to Unspecified
        fontSize(this.scaleToDensity(density, defaultFontSize()))
    }
}

// Handles letter spacing with reuse optimization
internal fun TextAttr.applyLetterSpacing(letterSpacing: TextUnit, density: Density) {
    if (letterSpacing.isSpecified) {
        val spacing = this.scaleToDensity(density, letterSpacing.value)
        if (!(spacing == 0f && getProp(TextConst.LETTER_SPACING) == null)) {
            letterSpacing(spacing)
        }
    } else if (getProp(TextConst.LETTER_SPACING) != null) {
        // Reset to 0 when changed to Unspecified
        letterSpacing(0f)
    }
}

// Handles line height with reuse optimization
internal fun TextAttr.applyLineHeight(lineHeight: TextUnit, density: Density) {
    if (lineHeight.isSpecified) {
        setProp(TextConst.LINE_HEIGHT, this.scaleToDensity(density, lineHeight.value))
    } else if (getProp(TextConst.LINE_HEIGHT) != null) {
        // Reset to 0 (auto) when changed to Unspecified
        setProp(TextConst.LINE_HEIGHT, 0f)
    }
}

// Handles text and background color with reuse optimization
internal fun TextAttr.applyStyleColor(style: SpanStyle) {
    when {
        style.brush is SolidColor -> {
            val color = (style.brush as SolidColor).value
            applyTextColorOptimized(color)
        }
        style.brush is LinearGradient -> {
            val linearGradient = style.brush as LinearGradient
            backgroundLinearGradient(
                linearGradient.direction,
                *linearGradient.resolveForText().colorStops.toTypedArray()
            )
        }
        else -> {
            if (style.color.isSpecified) {
                applyTextColorOptimized(style.color)
            } else if (getProp(TextConst.TEXT_COLOR) != null) {
                // Reset to black when changed to Unspecified
                applyTextColorOptimized(Color.Black)
            }
        }
    }

    if (style.background.isSpecified) {
        setProp(Attr.StyleConst.BACKGROUND_COLOR, style.background.toKuiklyColor().toString())
    }
}

// Skips setProp when color is black and has never been set
private fun TextAttr.applyTextColorOptimized(color: Color) {
    if (color == Color.Black && getProp(TextConst.TEXT_COLOR) == null) {
        return
    }
    setProp(TextConst.TEXT_COLOR, color.toKuiklyColor().toString())
}

// Handles font style with reuse optimization
internal fun TextAttr.applyFontStyle(fontStyle: FontStyle?) {
    val isDefault = (fontStyle == null || fontStyle == FontStyle.Normal)
    val value = if (fontStyle == FontStyle.Italic) "italic" else "normal"
    
    if (isDefault && getProp(TextConst.FONT_STYLE) == null) {
        return
    }
    setProp(TextConst.FONT_STYLE, value)
}

internal fun FontWeight?.toKuiklyFontWeight(): KuiklyFontWeight = when (this) {
    FontWeight.W100, FontWeight.W300 -> KuiklyFontWeight.LIGHT
    FontWeight.W200 -> KuiklyFontWeight.EXTRALIGHT
    FontWeight.W500 -> KuiklyFontWeight.MEDIUM
    FontWeight.W600 -> KuiklyFontWeight.SEMIBOLD
    FontWeight.W700, FontWeight.W800, FontWeight.W900 -> KuiklyFontWeight.BOLD
    else -> KuiklyFontWeight.NORMAL
}

internal fun TextAttr.applyFontWeight(fontWeight: FontWeight?) {
    val weightValue = fontWeight.toKuiklyFontWeight().value
    if (weightValue == "400" && getProp(TextConst.FONT_WEIGHT) == null) {
        return
    }
    setProp(TextConst.FONT_WEIGHT, weightValue)
}

internal fun TextAttr.applyFontFamily(fontFamily: FontFamily?) {
    when (fontFamily) {
        is GenericFontFamily -> setProp(TextConst.FONT_FAMILY, fontFamily.name)
        is FontListFontFamily -> setProp(TextConst.FONT_FAMILY, fontFamily.fonts.toKuiklyFontFamily())
        else -> if (this.getProp(TextConst.FONT_FAMILY) != null) {
            setProp(TextConst.FONT_FAMILY, "")
        }
    }
}

// Handles text shadow with reuse optimization
internal fun TextAttr.applyShadow(shadow: Shadow?) {
    val isNoOpShadow = shadow == null ||
        (shadow.color == Color.Black && shadow.offset == Offset.Zero && shadow.blurRadius == 0f)
    
    if (isNoOpShadow && getProp(TextConst.TEXT_SHADOW) == null) {
        return
    }
    
    if (shadow == null) {
        setProp(TextConst.TEXT_SHADOW, "0.0 0.0 0.0 0")
    } else if (shadow.color != Color.Unspecified || shadow.offset != Offset.Zero || shadow.blurRadius > 0) {
        setProp(
            TextConst.TEXT_SHADOW,
            BoxShadow(
                shadow.offset.x,
                shadow.offset.y,
                shadow.blurRadius,
                shadow.color.toKuiklyColor()
            ).toString()
        )
    }
}

internal fun TextAttr.applyTextAlign(textAlign: TextAlign?) {
    // Perf: skip when stays at native default (left) and has never been set
    val align = when (textAlign) {
        TextAlign.Left, TextAlign.Start, TextAlign.Unspecified, null ->
            com.tencent.kuikly.core.views.TextAlign.LEFT.value
        TextAlign.Center -> com.tencent.kuikly.core.views.TextAlign.CENTER.value
        TextAlign.Right, TextAlign.End -> com.tencent.kuikly.core.views.TextAlign.RIGHT.value
        TextAlign.Justify -> com.tencent.kuikly.core.views.TextAlign.JUSTIFY.value
        else -> com.tencent.kuikly.core.views.TextAlign.LEFT.value
    }
    if (align == com.tencent.kuikly.core.views.TextAlign.LEFT.value &&
        getProp(TextConst.TEXT_ALIGN) == null
    ) {
        return
    }
    setProp(TextConst.TEXT_ALIGN, align)
}

internal fun TextAttr.applyTextIndent(textIndent: TextIndent?) {
    // Perf: skip when stays at native default headIndent = 0 and has never been set
    val value = if (textIndent != null && textIndent.firstLine.isSpecified) {
        textIndent.firstLine.value
    } else {
        0f
    }
    if (value == 0f && getProp(TextConst.HEAD_INDENT) == null) {
        return
    }
    setProp(TextConst.HEAD_INDENT, value)
}


// Handles text decoration with reuse optimization
internal fun TextAttr.applyTextDecoration(decoration: TextDecoration?) {
    val value = when (decoration) {
        TextDecoration.Underline -> "underline"
        TextDecoration.LineThrough -> "line-through"
        else -> "none"
    }
    
    if (value == "none" && getProp(TextConst.TEXT_DECORATION) == null) {
        return
    }
    setProp(TextConst.TEXT_DECORATION, value)
}

/**
 * `softWrap` 只决定文本是否允许按词换行，不改写显式设置的溢出模式。
 *
 * 该属性与 [applyOverflow] 共用 `lineBreakMode`，调用方先应用 overflow 再应用 softWrap，
 * 因此这里不能无条件覆盖：显式设置的 `tail` / `clip` 必须保留。
 *
 * `TEXT_OVERFLOW` 为空时的兜底是防御性的：`TextStringRichNode.updateLayoutProperties`
 * 总是先调用 [applyOverflow]，溢出模式在到达这里之前就已写入，生产路径不会进入该分支；
 * 仅当调用方未先应用溢出模式而直接调用本函数时才会生效。
 */
internal fun TextAttr.applySoftWrap(softWrap: Boolean) {
    if (softWrap) {
        // 允许换行：不干预已设置的溢出模式，未设置时保持不设置，交由渲染层默认处理。
        return
    }

    if (getProp(TextConst.TEXT_OVERFLOW) == null) {
        setProp(TextConst.TEXT_OVERFLOW, "clip")
    }
    if ((getProp(TextConst.LINES) as? Int) != 1) {
        setProp(TextConst.LINES, 1)
    }
}

/**
 * 写入显式溢出模式；`clip` 也必须写入，不能因属性为空而跳过。
 *
 * iOS 的 `KRConvertUtil.NSLineBreakMode` 与 OHOS 的 `ConvertToTextBreakMode` 都把「未设置」
 * 兜底为 `tail`，跳过写入会让 `TextOverflow.Clip` 在这两个平台上静默变成省略号。
 */
internal fun TextAttr.applyOverflow(overflow: TextOverflow) {
    val mode = when (overflow) {
        TextOverflow.Clip -> "clip"
        TextOverflow.Ellipsis -> "tail"
        else -> "clip"
    }
    val current = getProp(TextConst.TEXT_OVERFLOW) as? String
    if (current == mode) return
    setProp(TextConst.TEXT_OVERFLOW, mode)
}

internal fun TextAttr.applyMaxLines(maxLines: Int) {
    if (maxLines == Int.MAX_VALUE && getProp(TextConst.LINES) == null) {
        return
    }
    val current = getProp(TextConst.LINES) as? Int
    if (current == maxLines) return
    setProp(TextConst.LINES, maxLines)
}

internal fun RichTextAttr.applyAnnotatedString(
    annoText: AnnotatedString,
    inlineContent: Map<String, InlineTextContent> = EmptyInlineContent,
    density: Density
) {
    val spans = fastArrayListOf<ISpan>()

    // Collect all style change positions
    val positions = fastMutableSetOf<Int>()
    positions.add(0)
    positions.add(annoText.text.length)

    // Collect SpanStyle positions
    annoText.spanStyles.forEach { range ->
        positions.add(range.start)
        positions.add(range.end)
    }

    // Collect ParagraphStyle positions
    annoText.paragraphStyles.forEach { range ->
        positions.add(range.start)
        positions.add(range.end)
    }

    // Collect LinkAnnotation positions
    val linkAnnotations = annoText.getLinkAnnotations(0, annoText.length)
    linkAnnotations.forEach { range ->
        positions.add(range.start)
        positions.add(range.end)
    }

    // Collect placeholder info and positions
    val (placeholders, _) = if (annoText.hasInlineContent()) {
        annoText.resolveInlineContent(inlineContent)
    } else {
        Pair(null, null)
    }

    // Add placeholder positions
    placeholders?.forEach { range ->
        positions.add(range.start)
        positions.add(range.end)
    }

    val sortedPositions = positions.sorted()

    // Process segments by positions
    for (i in 0 until sortedPositions.size - 1) {
        val start = sortedPositions[i]
        val end = sortedPositions[i + 1]

        // Check if this range is a placeholder
        val placeholder = placeholders?.find { it.start == start && it.end == end }

        if (placeholder != null) {
            // Create PlaceholderSpan
            spans.add(PlaceholderSpan().apply {
                placeholderSize(
                    this@applyAnnotatedString.scaleToDensity(density, placeholder.item.width.value),
                    this@applyAnnotatedString.scaleToDensity(density, placeholder.item.height.value),
                )
                description(annoText.text.substring(placeholder.start, placeholder.end))
            })
        } else if (start < end) {
            // Create TextSpan for normal text
            spans.add(TextSpan().apply {
                this.pagerId = this@applyAnnotatedString.pagerId
                text(annoText.text.substring(start, end))

                // Apply SpanStyle
                annoText.spanStyles
                    .filter { range -> !(end <= range.start || start >= range.end) }
                    .forEach { range -> applySpanStyle(range.item, density) }

                // Apply ParagraphStyle
                annoText.paragraphStyles
                    .filter { range -> !(end <= range.start || start >= range.end) }
                    .forEach { range ->
                        range.item.let { style ->
                            applyTextAlign(style.textAlign)
                            setProp(TextConst.LINE_HEIGHT, style.lineHeight.value)
                            applyTextIndent(style.textIndent)
                        }
                    }

                // Handle LinkAnnotation for current range
                val linkAnnotation = linkAnnotations
                    .firstOrNull { range -> !(end <= range.start || start >= range.end) }

                // Apply LinkAnnotation styles if found
                linkAnnotation?.let { range ->
                    // A link without styles only carries interaction metadata.
                    // Applying an empty SpanStyle would reset font props that
                    // were inherited from enclosing spans (for example a custom
                    // fontFamily under a whole-paragraph click annotation).
                    range.item.styles?.style?.let { spanStyle ->
                        applySpanStyle(spanStyle, density)
                    }

                    // Add click event handler
                    click { _ ->
                        range.item.linkInteractionListener?.onClick(range.item)
                    }

                    // Call applyLinkStyle for future extensions
                    applyLinkStyle(range.item)
                }
            })
        }
    }

    if (spans.isEmpty()) {
        spans.add(TextSpan().apply {
            pagerId = this@applyAnnotatedString.pagerId
            text(annoText.text)
        })
    }

    this.spans(ArrayList(spans))
}

internal fun TextSpan.applyLinkStyle(link: LinkAnnotation) {
    // TODO: Support pressed state
}

// Helper method to apply SpanStyle
internal fun TextSpan.applySpanStyle(spanStyle: SpanStyle, density: Density) {
    // Apply font styles
    if (spanStyle.fontSize.isSpecified) {
        fontSize(scaleToDensity(density, spanStyle.fontSize.value))
    }
    // Overlapping spans are lowered onto the same TextSpan in order, so an
    // unset property on an inner span means "inherit the enclosing span",
    // not "reset to the default". The TextAttr appliers below implement the
    // whole-text TextStyle contract, where null does mean reset, so only call
    // them for values the span actually sets. Explicit values such as
    // FontFamily.Default or FontWeight.Normal still reach the reset branch.
    // (textDecoration and letterSpacing already follow this rule.)
    spanStyle.fontFamily?.let { applyFontFamily(it) }
    spanStyle.fontWeight?.let { applyFontWeight(it) }
    spanStyle.fontStyle?.let { applyFontStyle(it) }
    spanStyle.shadow?.let { applyShadow(it) }

    when (val brush = spanStyle.brush) {
        is SolidColor -> color(brush.value.toKuiklyColor())
        is LinearGradient -> backgroundLinearGradient(
            brush.direction,
            *brush.resolveForText().colorStops.toTypedArray()
        )
        else -> if (spanStyle.color.isSpecified) {
            color(spanStyle.color.toKuiklyColor())
        }
    }
    if (spanStyle.background.isSpecified) {
        setProp(Attr.StyleConst.BACKGROUND_COLOR, spanStyle.background.toKuiklyColor().toString())
    }

    // Apply text decoration
    spanStyle.textDecoration?.let { applyTextDecoration(it) }

    // Apply letter spacing
    if (spanStyle.letterSpacing.isSpecified) {
        letterSpacing(spanStyle.letterSpacing.value)
    }
}
