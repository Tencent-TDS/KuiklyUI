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

package com.tencent.kuikly.compose.ui.text

import com.tencent.kuikly.compose.ui.KuiklyCanvas
import com.tencent.kuikly.compose.ui.geometry.Offset
import com.tencent.kuikly.compose.ui.graphics.Color
import com.tencent.kuikly.compose.ui.graphics.KuiklyPaint
import com.tencent.kuikly.compose.ui.graphics.Paint
import com.tencent.kuikly.compose.ui.graphics.PaintingStyle
import com.tencent.kuikly.compose.ui.graphics.drawscope.DrawScope
import com.tencent.kuikly.compose.ui.graphics.drawscope.DrawStyle
import com.tencent.kuikly.compose.ui.graphics.drawscope.Fill
import com.tencent.kuikly.compose.ui.graphics.drawscope.Stroke
import com.tencent.kuikly.compose.ui.graphics.isSpecified
import com.tencent.kuikly.compose.ui.text.style.TextAlign
import com.tencent.kuikly.core.views.TextAlign as KuiklyTextAlign

/** Draws text with the top-left of its measured box at [topLeft], in pixels. */
fun DrawScope.drawText(
    textMeasurer: TextMeasurer,
    text: String,
    topLeft: Offset = Offset.Zero,
    style: TextStyle = TextStyle.Default,
    alpha: Float = 1f,
    drawStyle: DrawStyle = Fill
) {
    if (text.isEmpty()) return
    drawText(textMeasurer.measure(text, style), topLeft = topLeft, alpha = alpha, drawStyle = drawStyle)
}

/** Draws an existing layout without measuring it again. [color] can override its original color. */
fun DrawScope.drawText(
    textLayoutResult: CanvasTextLayoutResult,
    color: Color = Color.Unspecified,
    topLeft: Offset = Offset.Zero,
    alpha: Float = 1f,
    drawStyle: DrawStyle = Fill
) {
    val canvas = drawContext.canvas as? KuiklyCanvas ?: return
    if (textLayoutResult.lines.isEmpty()) return
    val paint = textPaint(if (color.isSpecified) color else textLayoutResult.style.color, alpha, drawStyle)
    for (index in textLayoutResult.lines.indices) {
        val line = textLayoutResult.lines[index]
        if (line.text.isEmpty()) continue
        val lineX = topLeft.x + textLayoutResult.getLineLeft(index)
        val lineY = topLeft.y + textLayoutResult.getLineBaseline(index)
        canvas.drawText(
            line.text,
            Offset(lineX, lineY),
            textLayoutResult.font,
            KuiklyTextAlign.LEFT,
            paint
        )
    }
}

/**
 * Draws [text] with its first-line baseline anchored at [origin] in pixels, without measuring.
 * [TextStyle.textAlign] selects the left, center or right anchor on that baseline.
 *
 * Hard line breaks are honoured, with each following baseline one font size below the previous
 * one. That is tighter than the measured line height [drawText] uses, so prefer [drawText] for
 * multi-line text.
 */
@ExperimentalTextApi
fun DrawScope.drawTextAtBaseline(
    text: String,
    origin: Offset,
    style: TextStyle = TextStyle.Default,
    alpha: Float = 1f,
    drawStyle: DrawStyle = Fill
) {
    if (text.isEmpty()) return
    val canvas = drawContext.canvas as? KuiklyCanvas ?: return
    val align = when (style.textAlign) {
        TextAlign.Center -> KuiklyTextAlign.CENTER
        TextAlign.End, TextAlign.Right -> KuiklyTextAlign.RIGHT
        else -> KuiklyTextAlign.LEFT
    }
    val font = style.canvasFont(density)
    val paint = textPaint(style.color, alpha, drawStyle)
    text.lines().forEachIndexed { index, line ->
        if (line.isNotEmpty()) {
            canvas.drawText(
                line,
                Offset(origin.x, origin.y + index * font.sizePx),
                font,
                align,
                paint
            )
        }
    }
}

private fun textPaint(color: Color, alpha: Float, drawStyle: DrawStyle): Paint =
    KuiklyPaint().apply {
        this.color = if (color.isSpecified) color else Color.Black
        this.alpha = alpha
        if (drawStyle is Stroke) {
            style = PaintingStyle.Stroke
            strokeWidth = drawStyle.width
            strokeCap = drawStyle.cap
            pathEffect = drawStyle.pathEffect
        }
    }
