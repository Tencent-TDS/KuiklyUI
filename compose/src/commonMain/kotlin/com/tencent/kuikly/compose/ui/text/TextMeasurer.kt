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

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.tencent.kuikly.compose.foundation.text.toKuiklyFontWeight
import com.tencent.kuikly.compose.resources.toKuiklyFontFamily
import com.tencent.kuikly.compose.ui.KuiklyCanvasFont
import com.tencent.kuikly.compose.ui.platform.LocalActivity
import com.tencent.kuikly.compose.ui.platform.LocalDensity
import com.tencent.kuikly.compose.ui.text.font.FontListFontFamily
import com.tencent.kuikly.compose.ui.text.font.FontStyle
import com.tencent.kuikly.compose.ui.text.font.GenericFontFamily
import com.tencent.kuikly.compose.ui.text.style.TextAlign
import com.tencent.kuikly.compose.ui.unit.IntSize
import com.tencent.kuikly.core.base.PagerScope
import com.tencent.kuikly.core.views.FontStyle as KuiklyFontStyle
import com.tencent.kuikly.core.views.shadow.TextShadow
import kotlin.math.ceil
import kotlin.math.max

internal class MeasuredCanvasLine(
    val text: String,
    var widthPx: Float,
    val topPx: Float,
    val bottomPx: Float,
    val baselineOffsetY: Float,
    val startOffset: Int,
    val endOffset: Int,
    val visibleEndOffset: Int
)

/**
 * Measured text bounds, baselines, and per-line metrics in pixels.
 *
 * Every line shares the height and baseline of the first non-empty line. With [TextStyle.TextAlign]
 * Start or Left, the widths of the other lines are measured lazily by the first [size], [getLineLeft]
 * or [getLineRight] query; that query measures on the Kuikly thread, so read [size] while the pager
 * that produced this result is still alive and outside performance-critical drawing.
 */
class CanvasTextLayoutResult internal constructor(
    private val totalHeightPx: Int,
    val firstBaseline: Float,
    val lastBaseline: Float,
    internal val style: TextStyle,
    internal val font: KuiklyCanvasFont,
    internal val lines: List<MeasuredCanvasLine>,
    private val lineWidthMeasurer: ((String) -> Float)? = null
) {
    private var cachedSize: IntSize? = if (lines.all { !it.widthPx.isNaN() }) {
        val maxWidth = lines.fold(0f) { acc, line -> max(acc, line.widthPx) }
        IntSize(ceil(maxWidth).toInt(), totalHeightPx)
    } else {
        null
    }

    init {
        // Centered and right-aligned lines need their widths to be positioned, so measure them
        // here instead of during the first draw.
        if (needsLineWidth()) size
    }

    /** Total bounds of the measured text in pixels. Measures remaining lines on demand if needed. */
    val size: IntSize
        get() {
            cachedSize?.let { return it }
            var maxWidth = 0f
            for (line in lines) {
                maxWidth = max(maxWidth, ensureLineWidth(line))
            }
            return IntSize(ceil(maxWidth).toInt(), totalHeightPx).also { cachedSize = it }
        }

    /** Returns the number of lines of this text layout. */
    val lineCount: Int
        get() = lines.size

    /**
     * Returns the start offset of the given line, inclusive.
     *
     * The start offset represents a position in text before the first character in the given line.
     */
    fun getLineStart(lineIndex: Int): Int {
        requireLineIndexInRange(lineIndex)
        return lines[lineIndex].startOffset
    }

    /**
     * Returns the exclusive end offset of the given line.
     *
     * @param lineIndex the line number
     * @param visibleEnd if true, the returned line end will not count trailing whitespaces or
     * linefeed characters. Otherwise, this function will return the logical line end.
     */
    fun getLineEnd(lineIndex: Int, visibleEnd: Boolean = false): Int {
        requireLineIndexInRange(lineIndex)
        val line = lines[lineIndex]
        return if (visibleEnd) line.visibleEndOffset else line.endOffset
    }

    /** Returns the top y coordinate of the given line. */
    fun getLineTop(lineIndex: Int): Float {
        requireLineIndexInRange(lineIndex)
        return lines[lineIndex].topPx
    }

    /**
     * Returns the distance in pixels from the top of the text layout to the alphabetic baseline of
     * the line at index [lineIndex].
     */
    fun getLineBaseline(lineIndex: Int): Float {
        requireLineIndexInRange(lineIndex)
        return lines[lineIndex].baselineOffsetY
    }

    /** Returns the bottom y coordinate of the given line. */
    fun getLineBottom(lineIndex: Int): Float {
        requireLineIndexInRange(lineIndex)
        return lines[lineIndex].bottomPx
    }

    /** Returns the left x coordinate of the given line. */
    fun getLineLeft(lineIndex: Int): Float {
        requireLineIndexInRange(lineIndex)
        if (!needsLineWidth()) return 0f
        val lineWidth = ensureLineWidth(lines[lineIndex])
        return if (style.textAlign == TextAlign.Center) (size.width - lineWidth) / 2f else size.width - lineWidth
    }

    /** Returns the right x coordinate of the given line. */
    fun getLineRight(lineIndex: Int): Float {
        requireLineIndexInRange(lineIndex)
        val line = lines[lineIndex]
        return getLineLeft(lineIndex) + ensureLineWidth(line)
    }

    /**
     * Returns the 0-based line number on which the specified text [offset] appears.
     *
     * If you ask for a position before 0, you get 0; if you ask for a position
     * beyond the end of the text, you get the last line.
     */
    fun getLineForOffset(offset: Int): Int {
        if (lines.isEmpty() || offset <= 0) return 0
        val lastLine = lines.last()
        if (offset >= lastLine.startOffset) return lines.lastIndex
        for (index in lines.indices) {
            if (offset < lines[index].endOffset) return index
        }
        return lines.lastIndex
    }

    /**
     * Returns the 0-based line number closest to the given graphical [vertical] position.
     *
     * If you ask for a vertical position before 0, you get 0; if you ask for a vertical position
     * beyond the last line, you get the last line.
     */
    fun getLineForVerticalPosition(vertical: Float): Int {
        if (lines.isEmpty() || vertical <= 0f) return 0
        if (vertical >= lines.last().bottomPx) return lines.lastIndex
        for (index in lines.indices) {
            if (vertical < lines[index].bottomPx) return index
        }
        return lines.lastIndex
    }

    private fun needsLineWidth(): Boolean = when (style.textAlign) {
        TextAlign.Center, TextAlign.End, TextAlign.Right -> true
        else -> false
    }

    private fun ensureLineWidth(line: MeasuredCanvasLine): Float {
        if (line.widthPx.isNaN()) {
            line.widthPx = lineWidthMeasurer?.invoke(line.text) ?: 0f
        }
        return line.widthPx
    }

    private fun requireLineIndexInRange(lineIndex: Int) {
        require(lineIndex in 0 until lineCount) {
            "lineIndex($lineIndex) is out of bounds [0, $lineCount)"
        }
    }
}

/** Remembers a [TextMeasurer]. Set [cacheSize] to zero to disable caching. */
@Composable
fun rememberTextMeasurer(cacheSize: Int = 8): TextMeasurer {
    val pager = LocalActivity.current
    val density = LocalDensity.current.density
    val pageDensity = pager.pagerDensity()
    return remember(pager, density, pageDensity, cacheSize) {
        TextMeasurer(pager, density, pageDensity, cacheSize)
    }
}

/** Measures text for Canvas drawing. */
class TextMeasurer internal constructor(
    private val pagerScope: PagerScope,
    private val density: Float,
    private val pageDensity: Float,
    private val cacheSize: Int
) {
    init {
        require(cacheSize >= 0) { "cacheSize must be non-negative" }
    }

    private val layouts = linkedMapOf<Pair<String, TextStyle>, CanvasTextLayoutResult>()

    /** Synchronously measures [text] on a cache miss; prefer caching results across frames. */
    fun measure(text: String, style: TextStyle = TextStyle.Default): CanvasTextLayoutResult {
        val key = text to style
        layouts.remove(key)?.let {
            layouts[key] = it
            return it
        }

        val font = style.canvasFont(density)
        val layout = if (text.isEmpty()) {
            CanvasTextLayoutResult(
                0, 0f, 0f, style, font,
                listOf(MeasuredCanvasLine("", 0f, 0f, 0f, 0f, 0, 0, 0))
            )
        } else {
            val fontSizeDp = font.sizePx / pageDensity
            val rawLines = splitCanvasLines(text)
            // Every line takes the height and baseline of the first non-empty line.
            val firstTextLine = rawLines.firstOrNull { it.text.isNotEmpty() }
            var firstLineWidthPx = 0f
            val lineHeightPx: Float
            val lineAscentPx: Float
            if (firstTextLine == null) {
                lineHeightPx = font.sizePx
                lineAscentPx = font.sizePx
            } else {
                val sizeDp = TextShadow.measureOnce(
                    pagerScope, firstTextLine.text, fontSizeDp, font.style, font.weight, font.family
                )
                firstLineWidthPx = sizeDp.width * pageDensity
                lineHeightPx = sizeDp.height * pageDensity
                val descentDp = (sizeDp.height - fontSizeDp) / 2f
                lineAscentPx = (sizeDp.height - descentDp) * pageDensity
            }
            val measuredLines = rawLines.mapIndexed { index, rawLine ->
                val topPx = index * lineHeightPx
                val widthPx = when {
                    rawLine.text.isEmpty() -> 0f
                    rawLine === firstTextLine -> firstLineWidthPx
                    // Measured on demand because left-aligned drawing never needs this width.
                    else -> Float.NaN
                }
                MeasuredCanvasLine(
                    rawLine.text, widthPx, topPx, topPx + lineHeightPx, topPx + lineAscentPx,
                    rawLine.startOffset, rawLine.endOffset, rawLine.visibleEndOffset
                )
            }
            CanvasTextLayoutResult(
                totalHeightPx = ceil(measuredLines.size * lineHeightPx).toInt(),
                firstBaseline = measuredLines.first().baselineOffsetY,
                lastBaseline = measuredLines.last().baselineOffsetY,
                style = style,
                font = font,
                lines = measuredLines,
                lineWidthMeasurer = { lineText ->
                    TextShadow.measureOnce(
                        pagerScope, lineText, fontSizeDp, font.style, font.weight, font.family
                    ).width * pageDensity
                }
            )
        }
        if (cacheSize > 0) {
            if (layouts.size == cacheSize) layouts.remove(layouts.keys.first())
            layouts[key] = layout
        }
        return layout
    }
}

private class RawCanvasLine(
    val text: String,
    val startOffset: Int,
    val endOffset: Int,
    val visibleEndOffset: Int
)

private fun splitCanvasLines(text: String): List<RawCanvasLine> {
    val result = ArrayList<RawCanvasLine>()
    var lineStart = 0
    var i = 0
    while (i <= text.length) {
        if (i == text.length) {
            result.add(
                RawCanvasLine(
                    text = text.substring(lineStart, i),
                    startOffset = lineStart,
                    endOffset = i,
                    visibleEndOffset = trimTrailingWhitespace(text, lineStart, i)
                )
            )
            break
        }
        val ch = text[i]
        if (ch == '\n' || ch == '\r') {
            val contentEnd = i
            val lineBreakEnd = if (ch == '\r' && i + 1 < text.length && text[i + 1] == '\n') {
                i + 2
            } else {
                i + 1
            }
            result.add(
                RawCanvasLine(
                    text = text.substring(lineStart, contentEnd),
                    startOffset = lineStart,
                    endOffset = lineBreakEnd,
                    visibleEndOffset = trimTrailingWhitespace(text, lineStart, contentEnd)
                )
            )
            lineStart = lineBreakEnd
            i = lineBreakEnd
        } else {
            i++
        }
    }
    return result
}

private fun trimTrailingWhitespace(text: String, start: Int, end: Int): Int {
    var index = end
    while (index > start && text[index - 1].isWhitespace()) {
        index--
    }
    return index
}

internal fun TextStyle.canvasFont(density: Float): KuiklyCanvasFont {
    val sizeDp = when {
        fontSize.isSp -> fontSize.value
        fontSize.isEm -> 15f * fontSize.value
        else -> 15f
    }
    val family = when (val family = fontFamily) {
        is GenericFontFamily -> family.name
        is FontListFontFamily -> family.fonts.toKuiklyFontFamily()
        else -> ""
    }
    return KuiklyCanvasFont(
        sizePx = sizeDp * density,
        weight = fontWeight.toKuiklyFontWeight(),
        style = if (fontStyle == FontStyle.Italic) KuiklyFontStyle.ITALIC else KuiklyFontStyle.NORMAL,
        family = family
    )
}
